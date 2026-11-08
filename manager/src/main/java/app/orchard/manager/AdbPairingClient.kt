package app.orchard.manager

import android.os.Build
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import javax.net.ssl.SSLSocket

/**
 * Android 11+ 无线调试的配对（AOSP 客户端流程）。
 *
 * 链路：TLS 1.3（客户端证书 = 现有 ADB 密钥）→ 双方各算口令 → 交换 SPAKE2 消息 →
 * 客户端用派生密钥加密自己的 PeerInfo 发过去 → 电视解密成功即记住这台手机。
 *
 * 帧格式（`pairing_connection/pairing_connection.cpp`）：
 *   version: u8 = 1
 *   type:    u8  (1 = SPAKE2_MSG, 2 = PEER_INFO, 3 = FAILURE)
 *   length:  u32 大端（AOSP 用 htonl）
 *   payload: length 字节
 *
 * 口令不是配对码本身，而是「配对码 + TLS exporter 64 字节」，见 [TlsExporter]。
 * PeerInfo 也不是 protobuf：固定 8192 字节，第 0 字节是类型，后面是公钥字符串，见 [AndroidPubkey]。
 */
internal class AdbPairingClient(
    private val context: android.content.Context? = null,
    private val host: String,
    private val port: Int,
    private val onLog: AdbLogCallback = {},
    /** 测试/复用用：直接指定 ADB 密钥，不从 App 私有目录读。 */
    private val keyMaterial: (() -> Pair<java.security.PrivateKey, ByteArray>)? = null,
) {

    data class PairingResult(val host: String)

    private data class Packet(val type: Int, val payload: ByteArray)

    fun pair(code: String): PairingResult {
        require(code.matches(Regex("\\d{6}"))) { "配对码必须是 6 位数字" }
        onLog("配对：正在和电视建立加密通道 $host:$port")
        val (privateKey, publicKeyDer) = keyMaterial?.invoke()
            ?: AdbClient.keyMaterial(requireNotNull(context) { "缺少 context" })
        val rsaKey = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(publicKeyDer)) as RSAPublicKey
        val sslContext = AdbClientCertificate.sslContext(privateKey, publicKeyDer)
        val socket = sslContext.socketFactory.createSocket() as SSLSocket
        socket.use { ssl ->
            ssl.soTimeout = 20_000
            try {
                ssl.enabledProtocols = arrayOf("TLSv1.3")
                ssl.connect(InetSocketAddress(host, port), 8_000)
                ssl.startHandshake()
            } catch (error: SocketTimeoutException) {
                onLog("配对失败：连接电视超时")
                throw AdbException("配对超时：请确认电视还停在配对页面，配对码没过期", error)
            } catch (error: javax.net.ssl.SSLException) {
                onLog("配对失败：TLS 握手失败（${error.message ?: "证书被拒"}）")
                throw AdbException("配对 TLS 失败：这台电视可能不支持无线调试配对", error)
            }
            val protocol = ssl.session.protocol
            onLog("配对：加密通道已建立（$protocol）")
            if (protocol != "TLSv1.3") {
                throw AdbException("电视没走 TLS 1.3（$protocol），无法配对：请确认电视是 Android 11 以上")
            }

            // AOSP：password = 6 位配对码 + TLS exporter 64 字节
            val exporter = TlsExporter.export(ssl)
            val password = code.toByteArray(Charsets.US_ASCII) + exporter
            val session = Spake2.Session(password)

            val input = DataInputStream(ssl.inputStream)
            val output = DataOutputStream(ssl.outputStream)

            writePacket(output, TYPE_SPAKE2_MSG, session.generateMessage())
            val first = readPacket(input)
            if (first.type == TYPE_FAILURE) throw AdbException("配对被电视拒绝：${first.payload.toString(Charsets.UTF_8)}")
            if (first.type != TYPE_SPAKE2_MSG) throw AdbException("配对失败：电视返回了未知消息类型 ${first.type}")
            val peerMessage = first.payload

            // 先派生密钥，再加密 PeerInfo。
            val sessionKey = session.processMessage(peerMessage)
            val encryption = PairingCipher(sessionKey)

            val user = "adb"
            val peerInfo = peerInfo(rsaKey, user)
            writePacket(output, TYPE_PEER_INFO, encryption.encrypt(peerInfo))
            onLog("配对：密钥交换完成（${sessionKey.size} 字节密钥），正在确认配对")

            val result = readPacket(input)
            if (result.type == TYPE_FAILURE) throw AdbException("配对码不对，或者电视拒绝了这次配对")
            if (result.type != TYPE_PEER_INFO) throw AdbException("配对失败：电视没有确认配对（返回类型 ${result.type}）")
            val theirInfo = encryption.decrypt(result.payload)
            if (theirInfo.size != PEER_INFO_SIZE) {
                throw AdbException("电视回的信息长度不对（${theirInfo.size} 字节，应为 $PEER_INFO_SIZE）")
            }

            onLog("配对成功：电视已记住这台手机")
            return PairingResult(host)
        }
    }

    /** PeerInfo 是 8192 字节定长结构：第 0 字节 = 类型，其余补 0。 */
    private fun peerInfo(key: RSAPublicKey, user: String): ByteArray {
        val info = ByteArray(PEER_INFO_SIZE)
        info[0] = PEER_INFO_TYPE_RSA_KEY.toByte()
        val publicKey = AndroidPubkey.encode(key, user, hostName())
        val bytes = publicKey.toByteArray(Charsets.UTF_8)
        require(bytes.size < PEER_INFO_SIZE) { "公钥太长，放不进 PeerInfo" }
        bytes.copyInto(info, 1)
        return info
    }

    private fun hostName(): String = runCatching { Build.MODEL.ifBlank { "device" } }.getOrDefault("device")

    private fun writePacket(output: DataOutputStream, type: Int, payload: ByteArray) {
        output.writeByte(1)
        output.writeByte(type)
        writeBigEndianInt(output, payload.size)
        output.write(payload)
        output.flush()
    }

    private fun readPacket(input: DataInputStream): Packet {
        val version = input.readUnsignedByte()
        if (version != 1) throw AdbException("配对协议版本不兼容：电视用的是 $version")
        val type = input.readUnsignedByte()
        val length = readBigEndianInt(input)
        if (length < 0 || length > MAX_PAYLOAD) throw AdbException("配对消息长度异常：$length")
        val payload = ByteArray(length)
        input.readFully(payload)
        return Packet(type, payload)
    }

    // AOSP 的 PairingPacketHeader.payload 用 htonl，即大端序。
    private fun writeBigEndianInt(output: DataOutputStream, value: Int) {
        output.write((value shr 24) and 0xff)
        output.write((value shr 16) and 0xff)
        output.write((value shr 8) and 0xff)
        output.write(value and 0xff)
    }

    private fun readBigEndianInt(input: DataInputStream): Int {
        val b3 = input.readUnsignedByte()
        val b2 = input.readUnsignedByte()
        val b1 = input.readUnsignedByte()
        val b0 = input.readUnsignedByte()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private companion object {
        // 包类型对齐 AOSP pairing.proto 的枚举，从 0 开始（不是 1）：
        //   SPAKE2_MSG = 0, PEER_INFO = 1, PAIRING_ERROR = 2
        // 之前写成 1/2/3，模拟服务端也用同一套错常量，所以自测永远是绿的；
        // 真电视第一步 CheckHeaderType 就会拒绝。
        const val TYPE_SPAKE2_MSG = 0
        const val TYPE_PEER_INFO = 1
        const val TYPE_FAILURE = 2
        const val MAX_PAYLOAD = 1 shl 20
        const val PEER_INFO_SIZE = 8192
        const val PEER_INFO_TYPE_RSA_KEY = 0 // ADB_RSA_PUB_KEY
    }
}

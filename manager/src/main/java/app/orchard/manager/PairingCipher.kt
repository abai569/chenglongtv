package app.orchard.manager

import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * adb 配对用的消息加密，对齐 AOSP `adb/pairing/aes_128_gcm.cpp`：
 *
 *   key  = HKDF-SHA256(key_material = SPAKE2 派生的 64 字节密钥,
 *                      salt = 空, info = "adb pairing_auth aes-128-gcm key", 输出 16 字节)
 *   nonce = 12 字节，前 8 字节是本机字节序的序号（收发各自从 0 开始，每用一次 +1），后 4 字节为 0
 *   输出 = 密文 + 16 字节 GCM tag（EVP_AEAD 默认 tag 长度）
 *
 * 只要这里和电视的序号/字节序不一致，电视就解不开 PeerInfo，配对直接失败。
 */
internal class PairingCipher(keyMaterial: ByteArray) {

    private val key = hkdfSha256(
        ikm = keyMaterial,
        info = "adb pairing_auth aes-128-gcm key".toByteArray(Charsets.US_ASCII),
        length = 16,
    )

    private var encryptSequence = 0L
    private var decryptSequence = 0L

    fun encrypt(plain: ByteArray): ByteArray {
        val sequence = encryptSequence
        encryptSequence++
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce(sequence)))
        return cipher.doFinal(plain)
    }

    fun decrypt(cipherText: ByteArray): ByteArray {
        val sequence = decryptSequence
        decryptSequence++
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce(sequence)))
        return try {
            cipher.doFinal(cipherText)
        } catch (error: javax.crypto.AEADBadTagException) {
            throw AdbException("电视的配对消息解不开：配对码不正确", error)
        }
    }

    /** AOSP 把 uint64 序号直接 memcpy 到 nonce 开头；ARM/x86 都是小端。 */
    private fun nonce(sequence: Long): ByteArray =
        ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putLong(sequence).putInt(0).array()

    private fun hkdfSha256(ikm: ByteArray, info: ByteArray, length: Int): ByteArray {
        // RFC 5869：salt 缺省时用 HashLen 个 0。
        val prk = hmacSha256(ByteArray(32), ikm)
        val out = ByteArray(length)
        var block = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(block)
            mac.update(info)
            mac.update(counter.toByte())
            block = mac.doFinal()
            val take = minOf(block.size, length - offset)
            block.copyInto(out, offset, 0, take)
            offset += take
            counter++
        }
        return out
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }
}

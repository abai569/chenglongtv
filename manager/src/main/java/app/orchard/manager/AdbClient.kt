package app.orchard.manager

import android.content.Context
import android.os.Looper
import android.util.Base64
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.ArrayDeque
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import javax.crypto.Cipher
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec

internal data class DeviceInfo(
    val model: String,
    val deviceCode: String,
    val brand: String,
    val androidVersion: String,
    val sdk: Int,
    val abi: String,
    val ip: String,
    val launcher: String,
    val launcherPackage: String,
    val availableBytes: Long?,
)

/** 电视上一个已装应用：名称 / 版本 / 是否系统应用 / base64 PNG 图标（helper 返回）。 */
internal data class AppLabel(
    val packageName: String,
    val label: String,
    val versionCode: Long,
    val isSystem: Boolean,
    val iconBase64: String,
)

internal class AdbException(
    message: String,
    cause: Throwable? = null,
    /** 失败落在哪一段：建 TCP / 发 CNXN 后等第一帧 / 发公钥等授权。重试策略和提示都按它分。 */
    val stage: Stage = Stage.OTHER,
) : Exception(message, cause) {
    enum class Stage { TCP, HANDSHAKE, AUTH, OTHER }
}

/** 连接被对端断掉时统一用这句话，界面和日志都直接能看懂。 */
private const val DISCONNECTED_MESSAGE = "连接已断开（电视那边断开了调试连接），请重新连接"

/** 同一次会话里最多自动重连几次：电视反复掉线时停手，免得界面卡在重连上。 */
private const val MAX_LINK_REPAIRS = 3

internal typealias AdbLogCallback = (String) -> Unit

internal class AdbClient private constructor(
    private val context: Context,
    private val host: String,
    private val port: Int,
    private val onLog: AdbLogCallback,
    private val tls: Boolean = false,
) : Closeable {
    // 无线调试（_adb-tls-connect 端口）必须带客户端证书，就是配对时那把自己的 ADB 密钥；
    // 用默认 SSLSocketFactory 不带证书，adbd 会当陌生客户端。明文端口则用普通 Socket。
    private var socket: Socket = newSocket()

    private fun newSocket(): Socket = if (tls) {
        val (privateKey, publicKeyDer) = keyMaterial(context)
        AdbClientCertificate.sslContext(privateKey, publicKeyDer).socketFactory.createSocket()
    } else {
        Socket()
    }
    private lateinit var input: BufferedInputStream
    private lateinit var output: BufferedOutputStream
    private var maxData = 4096
    private var nextLocalId = 1
    /**
     * ADB 是单 socket 上的多路通道：并发发命令会让两条命令抢同一个 localId、写帧交错，
     * 表现为固定长度串话、随机超时、断连。所有命令入口统一串行；可重入（push/shell 会互相调用）。
     */
    private val commandLock = ReentrantLock()
    /** 最近一次有真实命令活动的时间戳，心跳据此判断电视是否空闲。 */
    @Volatile private var lastCommandAt = System.currentTimeMillis()
    /** 空闲保活线程：电视 adbd 会清理空闲会话，隔几秒发一条 echo 让它保持活跃。切后台也照发。 */
    @Volatile private var keepAlive: Thread? = null
    @Volatile private var keepAliveStop = false
    private val channelQueues = mutableMapOf<Int, ArrayDeque<Frame>>()
    private val channelLock = Any()
    private val router = ChannelRouter(context)
    /** 通道记忆的键：优先 ro.product.device，其次型号，都没有退回 IP。readDeviceInfo 里填。 */
    private var deviceKey = host
    /** 电视的 Android SDK 版本，会话安装要按它判断是否跳过（<23 的老固件 pm install-create 不可靠）。 */
    private var deviceSdk = 0
    /** 本次连接内各通道判死次数：同一次连接里超时两次以上的通道直接跳过，不再浪费 15 秒。 */
    private val sessionDeadCount = mutableMapOf<PushChannel, Int>()

    /** 「电视自取」按目标目录记失败：/data 写不进不代表 /sdcard 不行，不能整体拉黑。 */
    private val pullDirBlacklist = mutableSetOf<String>()
    /** exec 通道能力探测结果：同一次连接内缓存，避免每条通道都重探一次。 */
    private var execProbeResult: Boolean? = null
    /** 目录可写性探测结果缓存（touch/ls/rm 小样），一次连接内只探一次。 */
    private val dirWritableCache = mutableMapOf<String, Boolean>()
    /** 挑出来的可写推送目录，一次连接内缓存。 */
    private var writableDir: String? = null
    /** 本次会话里自动重连过几次（电视反复掉线就停手，别无限重试）。 */
    private var linkRepairs = 0
    /** 「不再自动重连」提示只打一次，后面每条失败命令别再刷同一句。 */
    private var repairExhaustedLogged = false

    private data class Frame(val command: Int, val arg0: Int, val arg1: Int, val payload: ByteArray)

    fun connect() {
        // 记着 TCP 有没有建成：只有「端口就没通」才值得重连，
        // 已经进了 ADB 协议还失败，重连只会把电视上那次授权等待打断。
        var tcpConnected = false
        val startedAt = System.nanoTime()
        var stage = "TCP 连接"
        try {
            log("TCP 连接 $host:$port")
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            tcpConnected = true
            log("TCP 已连接（耗时 ${(System.nanoTime() - startedAt) / 1_000_000}ms）")
            if (tls) {
                stage = "TLS 握手"
                val ssl = socket as? javax.net.ssl.SSLSocket ?: throw AdbException("TLS 连接未建立")
                ssl.enabledProtocols = arrayOf("TLSv1.3", "TLSv1.2")
                ssl.startHandshake()
                log("配对设备 TLS 握手成功")
            }
            stage = "发送 CNXN"
            socket.soTimeout = IO_TIMEOUT_MS
            input = BufferedInputStream(socket.getInputStream())
            output = BufferedOutputStream(socket.getOutputStream())
            log("发送 ADB CNXN（协议 1.0，最大包 4080B）")
            sendFrame(CNXN, 0x01000000, 4080, "host::\u0000".toByteArray())
            stage = "ADB 握手/认证"
            authenticate()
            log("ADB 连接完成（总耗时 ${(System.nanoTime() - startedAt) / 1_000_000}ms）")
            startKeepAlive()
        } catch (error: AdbException) {
            log("ADB 连接失败（阶段=$stage，耗时 ${(System.nanoTime() - startedAt) / 1_000_000}ms，异常=${error.javaClass.simpleName}，原因=${error.message}，底层=${error.cause?.javaClass?.simpleName ?: "无"}）")
            close()
            throw error
        } catch (error: Exception) {
            close()
            log("TCP/握手异常（阶段=$stage，耗时 ${(System.nanoTime() - startedAt) / 1_000_000}ms，异常=${error.javaClass.simpleName}）：${error.message ?: error.javaClass.simpleName}")
            val hint = when {
                error is java.io.EOFException || (error is AdbException && error.cause is EOFException) ->
                    "；电视只允许一条调试连接，多半是上一条还没被它释放：把电视上的「USB 调试」关掉再打开，或重启电视后重连"
                error.message.orEmpty().contains("Connection reset", true) ->
                    "；连接被电视重置：多半是另一台设备/另一个 App 正占着调试通道，先断开它再连"
                error is java.net.ConnectException || error.message.orEmpty().contains("Connection refused", true) ->
                    "；电视的调试端口没在监听：刚把 ADB 开关打开时常见，等十几秒再试，或在设置里把 ADB 开关关一次再打开"
                error is java.net.SocketTimeoutException ->
                    "；电视一直没应答：确认手机和电视在同一个 Wi-Fi（别连访客网络），电视别在待机"
                else -> ""
            }
            throw AdbException(
                "连接 ADB 失败：${error.message ?: error.javaClass.simpleName}$hint",
                error,
                if (tcpConnected) AdbException.Stage.HANDSHAKE else AdbException.Stage.TCP,
            )
        }
    }

    fun shell(command: String, timeoutMs: Int = IO_TIMEOUT_MS): String = commandLock.withLock {
        warnIfMainThread("shell")
        // 心跳不算真实活动，不更新 lastCommandAt（否则电视一直"忙"，心跳永远不发）
        if (!isHeartbeat(command)) lastCommandAt = System.currentTimeMillis()
        // 连接已经被对端关了（上一轮操作断的）：先重连，别让后面每条命令都撞「ADB 尚未连接」。
        if (!linkAlive() && !repairLink()) throw AdbException("ADB 尚未连接")
        // 慢机型上 pm install 可能要几十秒，全程一个静默期；给单条命令开个更长的读超时，
        // 否则会被 15 秒的 IO_TIMEOUT_MS 打断成"Read timed out"。
        val previousTimeout = socket.soTimeout
        if (timeoutMs != previousTimeout) socket.soTimeout = timeoutMs
        try {
            return shellInternal(command)
        } catch (error: Exception) {
            // 半路断的：先修好连接；但装包类命令不能盲目重放，否则可能重复安装、重复提交会话。
            if (!isLinkLost(error) || !repairLink()) throw error
            if (!isSafeToReplay(command)) {
                log("· 这条命令中途断线，未重放（安装类命令不能重复执行）：${command.take(60)}")
                throw AdbException("安装命令中途断线，已跳过重放；先核对电视上的安装结果再决定（$REPLAY_UNSAFE_HINT）", error)
            }
            log("· 已重连，重放这条命令：${command.take(60)}")
            socket.soTimeout = timeoutMs
            return shellInternal(command)
        } finally {
            runCatching { socket.soTimeout = previousTimeout }
        }
    }

    private fun shellInternal(command: String): String {
        val startedAt = System.currentTimeMillis()
        val localId = nextLocalId++
        sendFrame(OPEN, localId, 0, "shell:$command\u0000".toByteArray())
        var remoteId = 0
        val output = ByteArrayOutput()
        try {
            while (true) {
                val frame = readChannelFrame(localId)
                when (frame.command) {
                    OKAY -> {
                        if (remoteId == 0) remoteId = frame.arg0
                    }
                    WRTE -> {
                        if (remoteId == 0) remoteId = frame.arg0
                        output.write(frame.payload)
                        sendFrame(OKAY, localId, remoteId, ByteArray(0))
                    }
                    CLSE -> {
                        if (remoteId != 0) sendFrame(CLSE, localId, remoteId, ByteArray(0))
                        val result = output.toStringUtf8()
                        val cost = System.currentTimeMillis() - startedAt
                        if (cost > SLOW_SHELL_MS) log("ADB shell 完成（${result.length} 字符，${cost}ms）")
                        return result
                    }
                    FAIL -> throw AdbException("电视拒绝 shell 命令：${frame.payload.toString(Charsets.UTF_8)}")
                    else -> throw AdbException("收到未知 ADB 响应：${frame.command.toString(16)}")
                }
            }
        } catch (timeout: java.net.SocketTimeoutException) {
            // 老固件的 adbd 常常「命令跑完了却不关流」，以前这里直接判失败；
            // 只要已经收到输出，就按「静默即结束」收尾，别把好数据扔掉。
            val partial = output.toStringUtf8()
            if (partial.isNotEmpty()) {
                log("· 电视没关流，按静默收尾（已收 ${partial.length} 字符，${System.currentTimeMillis() - startedAt}ms）")
                return partial
            }
            log("ADB shell 超时（${System.currentTimeMillis() - startedAt}ms）：${command.take(60)}")
            throw AdbException("执行电视命令超时：${command.take(60)}", timeout)
        } catch (error: AdbException) {
            log("ADB shell 失败（${System.currentTimeMillis() - startedAt}ms）：${command.take(60)}")
            throw error
        } catch (error: Exception) {
            log("ADB shell 失败（${System.currentTimeMillis() - startedAt}ms）：${command.take(60)}")
            throw AdbException("执行电视命令失败：${error.message ?: error.javaClass.simpleName}", error)
        }
    }

    /**
     * 边写 stdin 边收 stdout 的 shell：用于 `pm install-write ... -` 这种流式安装。
     *
     * 会话安装（install-create / install-write / install-commit）不走 sync 通道，
     * 也就不受 /data/local/tmp 的 SELinux 限制、不受慢电视的 sync 时序影响 —— 这是最稳的一条路。
     */
    fun shellWithInput(command: String, input: ByteArray): String = commandLock.withLock {
        lastCommandAt = System.currentTimeMillis()
        return try {
            sendInput(command, input)
        } catch (error: Exception) {
            if (!isLinkLost(error) || !repairLink()) throw error
            // 流式装包（install-write / pm install -）断了以后重放，会把同一份字节再写一遍：
            // 轻则会话报错，重则装出半个包。这类命令一律不重放，交上层回查结果。
            if (!isSafeToReplay(command)) {
                log("· 流式命令中途断线，未重放：${command.take(60)}")
                throw AdbException("流式安装中途断线，已跳过重放；先核对电视上的安装结果（$REPLAY_UNSAFE_HINT）", error)
            }
            log("· 已重连，重放这条命令：${command.take(60)}")
            sendInput(command, input)
        }
    }

    private fun sendInput(command: String, input: ByteArray): String {
        // 二进制必须走 exec：shell: 会套一层 PTY，把 \r\n 和字节改坏，
        // 大包流到 pm 就成了「读到半截 / 校验不过」。exec 不通再退回 shell（老固件）。
        return try {
            shellWithInputOn("exec", command, input)
        } catch (error: Exception) {
            if (isLinkLost(error)) throw error
            // install-write and the LD_LIBRARY_PATH `cat >` fallback both carry APK bytes:
            // shell: wraps a PTY and corrupts them, so retrying only feeds bad data into the
            // session (or the remote file) and burns another ack timeout. Let the caller
            // abandon the session / fall back to the next push channel instead.
            val binaryStream = command.contains("install-write", ignoreCase = true) ||
                (command.contains("sh -c", ignoreCase = true) && command.contains("cat >", ignoreCase = true))
            if (binaryStream) {
                log("· exec 通道没走通（${error.message?.take(60) ?: error.javaClass.simpleName}），二进制写入不退回 shell，交给上层换通道")
                throw error
            }
            log("· exec 通道没走通（${error.message?.take(60) ?: error.javaClass.simpleName}），改用 shell 通道重试")
            shellWithInputOn("shell", command, input)
        }
    }

    private fun shellWithInputOn(service: String, command: String, input: ByteArray): String {
        checkConnected()
        val startedAt = System.currentTimeMillis()
        val localId = nextLocalId++
        sendFrame(OPEN, localId, 0, "$service:$command\u0000".toByteArray())
        val remoteId = awaitOpenOkay(localId)
        val output = java.io.ByteArrayOutputStream()
        // sendFrame writes the payload as-is: never exceed the maxData negotiated in CNXN
        // (4080B on TCL/FFalcon), or adbd drops the WRTE frame and never sends OKAY.
        val chunk = maxData.coerceIn(512, 64 * 1024)
        try {
            var offset = 0
            var sent = 0
            while (offset < input.size) {
                val count = minOf(chunk, input.size - offset)
                sendFrame(WRTE, localId, remoteId, input.copyOfRange(offset, offset + count))
                offset += count
                sent++
                // 流控：必须等 adbd 回 OKAY 再发下一块，否则缓冲区一满就丢数据，
                // 表现出来就是 pm 读到半截、命令返回空（"会话写入失败：无输出"）。
                if (!waitExecAck(localId, remoteId, output, 10_000)) {
                    throw AdbException("会话写入第 $sent 块没等到电视确认（共 ${input.size} 字节，已发 $offset），通道可能被限流")
                }
            }
            // 关掉写端：adbd 会把子进程的 stdin 关掉，pm 才会结束读取
            sendFrame(CLSE, localId, remoteId, ByteArray(0))
            while (true) {
                val frame = readChannelFrame(localId)
                when (frame.command) {
                    OKAY -> Unit
                    WRTE -> {
                        output.write(frame.payload)
                        sendFrame(OKAY, localId, remoteId, ByteArray(0))
                    }
                    CLSE -> {
                        sendFrame(CLSE, localId, remoteId, ByteArray(0))
                        return output.toString("UTF-8")
                    }
                    FAIL -> throw AdbException("电视拒绝执行：${frame.payload.toString(Charsets.UTF_8)}")
                    else -> return output.toString("UTF-8")
                }
            }
        } catch (error: Exception) {
            log("· 流式命令失败（${System.currentTimeMillis() - startedAt}ms）：${command.take(50)}")
            throw error
        } finally {
            runCatching { sendFrame(CLSE, localId, remoteId, ByteArray(0)) }
        }
    }

    /**
     * 等对端"有数据可读"，而不是用读超时去探测。
     * 长连接上用短超时读帧，一旦超时就会把帧读断，之后整条连接全是乱码。
     */
    private fun waitForData(timeoutMs: Int): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { input.available() }.getOrDefault(0) >= 24) return true
            runCatching { Thread.sleep(20) }
            if (socket.isClosed) return false
        }
        return false
    }

    /**
     * 读走已经到达的输出，顺手把流控 ack 处理掉。
     *
     * 关键：**不能在这里用短超时**。这是长连接，读到一半超时会把帧读断，
     * 之后整条连接的数据流就全乱了（表现为 ls 读回垃圾、文件"不存在"）。
     * 所以只在 input.available() 确认有数据时才读，绝不靠超时来"探测"。
     */
    private fun drainSomeOutput(localId: Int, remoteId: Int, output: java.io.ByteArrayOutputStream) {
        while (true) {
            val available = runCatching { input.available() }.getOrDefault(0)
            if (available < 24) return   // 连帧头都还没到，放着
            val frame = readChannelFrame(localId)
            when (frame.command) {
                WRTE -> {
                    output.write(frame.payload)
                    sendFrame(OKAY, localId, remoteId, ByteArray(0))
                }
                CLSE -> return
                else -> Unit
            }
        }
    }

    /**
     * 推送的主入口：按设备记住的顺序把 5 条通道挨个试，每条传完都比大小 + md5，
     * 核对不过就算这条失败、换下一条，绝对不在没核对前报「送到电视了」。
     * 返回最终用上的通道 label；全挂就抛异常。
     */
    fun pushLadder(bytes: ByteArray, remotePath: String): String = commandLock.withLock {
        lastCommandAt = System.currentTimeMillis()
        warnIfMainThread("pushLadder")
        // 连接已经被对端关了：先重连，别让推送一开始就撞「ADB 尚未连接」。
        if (!linkAlive() && !repairLink()) throw AdbException("ADB 尚未连接")
        log("开始推送 ${bytes.size / 1024} KB → $remotePath")
        try {
            return pushLadderOnce(bytes, remotePath)
        } catch (error: Exception) {
            // 传到一半连接被掐：重连一次，整个文件重推（落盘会重写，不会留半截）。
            if (!isLinkLost(error) || !repairLink()) throw error
            log("· 已重连，重推这个文件：$remotePath")
            return pushLadderOnce(bytes, remotePath)
        }
    }

    private fun pushLadderOnce(bytes: ByteArray, remotePath: String): String {
        return try {
            tryLadder(bytes, remotePath)
        } catch (error: AdbException) {
            // 连接死亡换路径也没用，直接上抛让外层重连。
            if (error.message?.contains("连接已断开") == true) throw error
            // /data 写不进：自动换 /sdcard 试一轮，成功就把实际路径返回给调用方。
            if (remotePath.startsWith("/data/local/tmp/")) {
                val sdcard = "/sdcard/Download/manager-tmp.apk"
                log("· /data 写不进（${error.message}），改推 /sdcard 再试一轮")
                return tryLadder(bytes, sdcard)
            }
            throw error
        }
    }

    /** 跑一遍通道梯形：成功返回实际落盘路径，全挂抛 AdbException。 */
    private fun tryLadder(bytes: ByteArray, remotePath: String): String {
        // 「电视自取」成败取决于目标目录（/sdcard 能用、/data 不能用很常见），
        // 而且它是很多老电视唯一能走的通道，绝不进持久黑名单。
        val persistentBlack = router.blacklisted(deviceKey) - PushChannel.PULL
        val octalTooBig = bytes.size > OCTAL_MAX_BYTES
        // 本次连接内判死过的通道（含持久化黑名单）排最后，避免同一连接里反复踩刚超时的通道。
        val dead = persistentBlack + sessionDeadCount.keys
        // 判死两次以上的通道本次连接里直接跳过，不再浪费 15 秒。
        fun hardSkipped(c: PushChannel) = (sessionDeadCount[c] ?: 0) >= 2
        fun softSkipped(c: PushChannel) = (c in persistentBlack) || (c == PushChannel.OCTAL && octalTooBig)
        val baseOrder = router.order(deviceKey).sortedBy { if (it in dead) 1 else 0 }
        // 大文件（>4MB）exec 会丢数据、sync 常超时：直接把 base64 提到最前。
        val ordered = if (bytes.size > EXEC_MAX_BYTES) {
            baseOrder.filter { it == PushChannel.BASE64 } + baseOrder.filter { it != PushChannel.BASE64 }
        } else {
            baseOrder
        }
        // 候选全在黑名单/全被跳过时，就无视黑名单按默认顺序硬试一遍，避免 12 小时死锁。
        val allSoftSkipped = ordered.all(::softSkipped)

        var lastProblem = "所有通道都没成功"
        // 通道账本：结束时把「哪条不通、为什么、下次跳不跳」汇总成一段结论。
        val ledger = ChannelLedger { line -> log(line) }
        for (channel in ordered) {
            if (hardSkipped(channel)) {
                log("· 跳过「${channel.label}」：本次已超时两次以上，不再试")
                ledger.record(channel, ChannelResult.SKIPPED, "本次连接里已超时两次以上")
                continue
            }
            val skip = softSkipped(channel)
            if (skip && !allSoftSkipped) {
                val why = if (channel == PushChannel.OCTAL && octalTooBig) {
                    "文件超过 1MB，八进制只给小文件用"
                } else {
                    "12 小时内刚卡死过，先不踩"
                }
                log(
                    if (channel == PushChannel.OCTAL && octalTooBig) "· 跳过「八进制保底」：文件超过 1MB，八进制只给小文件用"
                    else "· 跳过「${channel.label}」：12 小时内刚卡死过，先不踩",
                )
                ledger.record(
                    channel,
                    if (channel != PushChannel.OCTAL && channel in persistentBlack) ChannelResult.BLACKLISTED else ChannelResult.SKIPPED,
                    why,
                    blacklisted = channel in persistentBlack,
                )
                continue
            }
            try {
                when (channel) {
                    PushChannel.SYNC -> pushSync(bytes, remotePath)
                    PushChannel.EXEC -> pushExec(bytes, remotePath)
                    PushChannel.BASE64 -> pushBase64(bytes, remotePath)
                    PushChannel.PULL -> pushPull(bytes, remotePath)
                    PushChannel.MULTI -> pushMulti(bytes, remotePath)
                    PushChannel.LIBPATH -> pushLibPath(bytes, remotePath)
                    PushChannel.OCTAL -> pushOctal(bytes, remotePath)
                }
                val problem = verifyUpload(bytes, remotePath)
                if (problem == null) {
                    router.markGood(deviceKey, channel)
                    sessionDeadCount.remove(channel)
                    if (allSoftSkipped) router.clearBlacklist(deviceKey)
                    log("✓ 用「${channel.label}」传完并核对无误")
                    ledger.record(channel, ChannelResult.OK)
                    ledger.summarize("推送 ${bytes.size / 1024} KB", channel)
                    return remotePath
                }
                log("· 「${channel.label}」传完但核对不通过：$problem，换下一条通道")
                dumpPushScene(remotePath)
                // 「电视自取」是电视侧命令，成败取决于目标目录：/sdcard 能用、/data 不能用很常见，
                // 所以只按目录记失败，不整体拉黑这个通道。
                if (channel == PushChannel.PULL || channel == PushChannel.MULTI) {
                    val dir = remotePath.substringBeforeLast('/').ifBlank { "/" }
                    pullDirBlacklist.add(dir)
                    log("· 「${channel.label}」在 $dir 这个目录不通过，换个目录还会再试")
                    ledger.record(channel, ChannelResult.MISMATCH, "$dir 目录不放行：$problem")
                } else {
                    router.markBad(deviceKey, channel)
                    sessionDeadCount[channel] = (sessionDeadCount[channel] ?: 0) + 1
                    ledger.record(channel, ChannelResult.MISMATCH, problem, blacklisted = true)
                }
                lastProblem = problem
            } catch (error: Exception) {
                // 连接类异常（Broken pipe / Connection reset / socket 关闭）：连接已经死了，
                // 后面的探测/通道全在死 socket 上跑，只会谎报「没有工具」。立刻中止梯形上抛，交给外层重连。
                if (isTransportDeath(error)) {
                    log("· 「${channel.label}」连接断了（${error.message ?: error.javaClass.simpleName}），中止推送先重连")
                    ledger.record(channel, ChannelResult.FAILED, "连接断了：${error.message ?: error.javaClass.simpleName}")
                    ledger.summarize("推送中断")
                    throw AdbException("连接已断开：${error.message ?: error.javaClass.simpleName}", error)
                }
                log("· 「${channel.label}」没传过去：${error.message ?: error.javaClass.simpleName}，换下一条通道")
                // 超时只是「这次慢了」，不代表通道坏了（老电视 sync 慢是正常现象）。
                // 只记一次失败、不参与「两次就跳过」的计数，也不拉黑，免得下一轮把唯一能用的路也跳过。
                val timedOut = error is SocketTimeoutException ||
                    (error.message ?: "").contains("timed out", true) ||
                    (error.message ?: "").contains("没进展", true)
                if (channel == PushChannel.PULL || channel == PushChannel.MULTI) {
                    val dir = remotePath.substringBeforeLast('/').ifBlank { "/" }
                    log("· 「${channel.label}」在 $dir 没成，不拉黑，换目录还会再试")
                    ledger.record(channel, if (timedOut) ChannelResult.TIMEOUT else ChannelResult.FAILED, error.message ?: error.javaClass.simpleName)
                } else if (timedOut) {
                    log("· 「${channel.label}」这次是超时，不算通道失败（下次还会再试）")
                    ledger.record(channel, ChannelResult.TIMEOUT, error.message ?: "超时")
                } else {
                    router.markBad(deviceKey, channel)
                    sessionDeadCount[channel] = (sessionDeadCount[channel] ?: 0) + 1
                    ledger.record(channel, ChannelResult.FAILED, error.message ?: error.javaClass.simpleName, blacklisted = true)
                }
                lastProblem = error.message ?: error.javaClass.simpleName
            }
        }
        ledger.summarize("推送失败")
        throw AdbException("安装包没能完整传到电视上：$lastProblem")
    }

    /** 通道校验失败时抓现场：ls / wc / df / id 原样写日志（每行前缀「· 现场：」），最多 8 行。 */
    private fun dumpPushScene(remotePath: String) {
        var budget = 8
        for (cmd in listOf("ls -l $remotePath 2>&1", "wc -c < $remotePath 2>&1", "echo EXIT=\$?", "df /data 2>&1 | tail -2", "id 2>&1")) {
            if (budget <= 0) break
            val out = runCatching { shell(cmd, PROBE_TIMEOUT_MS) }.getOrDefault("")
            for (line in out.lineSequence()) {
                if (budget <= 0) break
                log("· 现场：$line")
                budget--
            }
        }
    }

    /** 探目录可写性：touch + ls + rm 一个小样，ls 能列出才算可写。结果缓存。 */
    private fun dirWritable(dir: String): Boolean {
        dirWritableCache[dir]?.let { return it }
        val probe = "$dir/.orchard-probe"
        // 目录可能压根不存在（/sdcard/Download 在老固件上经常没有），先创建再探。
        runCatching { shell("mkdir -p $dir 2>&1", PROBE_TIMEOUT_MS) }
        var out = ""
        var ok = false
        // 空输出 = 这条 shell 根本没跑起来（连接抖动/设备忙），不能当成"不可写"下结论，重试一次再说。
        for (attempt in 0..1) {
            out = runCatching { shell("touch $probe 2>&1; ls -l $probe 2>&1; rm -f $probe 2>&1", PROBE_TIMEOUT_MS) }.getOrDefault("")
            ok = out.contains(".orchard-probe") &&
                !out.contains("denied", true) && !out.contains("No such", true) &&
                !out.contains("Permission", true) && !out.contains("Read-only", true)
            if (ok || out.isNotBlank()) break
            if (attempt == 0) {
                log("· $dir 探测没输出（shell 没跑起来），400ms 后重试一次")
                runCatching { Thread.sleep(400) }
            }
        }
        if (!ok) {
            log("· $dir 不可写：${out.trim().take(120).ifBlank { "无输出" }}")
            // 取证：原样写 ls -ld / touch / ls -l，让 Permission denied 这种 SELinux 证据直接露出来。
            for (cmd in listOf("ls -ld $dir 2>&1", "touch $probe 2>&1", "ls -l $probe 2>&1")) {
                val ev = runCatching { shell(cmd, PROBE_TIMEOUT_MS) }.getOrDefault("")
                ev.lineSequence().take(3).forEach { line -> if (line.isNotBlank()) log("· 现场：$line") }
            }
        }
        dirWritableCache[dir] = ok
        return ok
    }

    /** 挑一个能写的推送目录：优先 /data/local/tmp（SELinux 放行时），不行就 /sdcard/Download。一次连接只探一次。 */
    fun pickWritableDir(): String {
        writableDir?.let { return it }
        val dir = if (dirWritable("/data/local/tmp")) {
            "/data/local/tmp"
        } else {
            runCatching { shell("mkdir -p /sdcard/Download", PROBE_TIMEOUT_MS) }
            dirWritable("/sdcard/Download")
            "/sdcard/Download"
        }
        writableDir = dir
        log(if (dir == "/data/local/tmp") "· 推送目录：/data/local/tmp" else "· 推送目录：/sdcard/Download（/data/local/tmp 不可写）")
        return dir
    }

    /** exec/base64 写之前确认目标目录可写，不可写就跳过这条通道，别浪费 15 秒。 */
    private fun ensureDirWritable(remotePath: String, label: String) {
        val dir = remotePath.substringBeforeLast('/').ifBlank { "/" }
        if (!dirWritable(dir)) {
            log("· 目标目录 $dir 不可写，跳过「$label」通道")
            throw AdbException("目标目录 $dir 不可写")
        }
    }

    /**
     * 连接类异常判断：只有明确的 socket 断开才算连接级（才中止梯形）。
     * Read timed out / SocketTimeoutException 是通道级失败（sync 15 秒超时很正常），不算连接死亡。
     */
    private fun isTransportDeath(error: Throwable): Boolean {
        val text = (error.message ?: "") + " " + (error.cause?.message ?: "")
        return listOf(
            "Broken pipe", "Connection reset", "Stream closed",
            "Socket closed", "Socket is closed", "pipe closed", "reset by peer", "EPIPE",
        ).any { it in text }
    }

    /** sync 直推：连续发 DATA（不逐块等回复，靠 TCP 背压），只在最后等 DONE。 */
    private fun pushSync(bytes: ByteArray, remotePath: String) {
        pushChannel(bytes, remotePath)
    }

    /**
     * sync 拉取（RECV）：把电视上的单个文件读回手机。
     * 只为解析电视上已装应用的图标/应用名用，不是下载器：超过 [maxBytes] 直接放弃。
     * 返回实际写入的字节数，失败抛 AdbException（调用方 catch 后回退，不影响别的功能）。
     */
    fun pullFile(remotePath: String, dest: java.io.File, maxBytes: Int = 30 * 1024 * 1024, timeoutMs: Int = 120_000): Int {
        // 读文件走的是 sync 通道，连接死了同样先重连一次再拉。
        if (!linkAlive() && !repairLink()) throw AdbException("ADB 尚未连接")
        return try {
            pullFileOnce(remotePath, dest, maxBytes, timeoutMs)
        } catch (error: Exception) {
            if (!isLinkLost(error) || !repairLink()) throw error
            log("· 已重连，重拉这个文件：$remotePath")
            pullFileOnce(remotePath, dest, maxBytes, timeoutMs)
        }
    }

    private fun pullFileOnce(remotePath: String, dest: java.io.File, maxBytes: Int, timeoutMs: Int): Int {
        val localId = nextLocalId++
        val previousTimeout = socket.soTimeout
        socket.soTimeout = IO_TIMEOUT_MS
        sendFrame(OPEN, localId, 0, "sync:\u0000".toByteArray())
        val remoteId = awaitOpenOkay(localId)
        try {
            socket.soTimeout = timeoutMs
            val pathBytes = remotePath.toByteArray(Charsets.UTF_8)
            sendFrame(WRTE, localId, remoteId, "RECV".toByteArray(Charsets.US_ASCII) + leInt(pathBytes.size))
            sendFrame(WRTE, localId, remoteId, pathBytes)
            dest.parentFile?.mkdirs()
            java.io.FileOutputStream(dest).use { out ->
                while (true) {
                    val frame = readChannelFrame(localId)
                    when (frame.command) {
                        OKAY -> Unit
                        CLSE -> throw AdbException("拉取 $remotePath 失败：电视关闭了通道")
                        FAIL -> throw AdbException("拉取 $remotePath 失败：电视拒绝 sync")
                        WRTE -> {
                            sendFrame(OKAY, localId, remoteId, ByteArray(0))
                            val payload = frame.payload
                            val tag = if (payload.size >= 4) String(payload, 0, 4, Charsets.US_ASCII) else ""
                            val size = if (payload.size >= 8) {
                                ByteBuffer.wrap(payload, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                            } else {
                                0
                            }
                            when (tag) {
                                "DATA" -> {
                                    if (size > 0) {
                                        if (size > maxBytes) {
                                            throw AdbException("拉取 $remotePath 失败：文件太大")
                                        }
                                        out.write(payload, 8, size)
                                    }
                                }
                                "DONE" -> return out.channel.size().toInt()
                                "FAIL" -> {
                                    val reason = if (size > 0 && payload.size >= 8 + size) {
                                        String(payload, 8, size, Charsets.UTF_8).trim()
                                    } else {
                                        ""
                                    }
                                    throw AdbException("拉取 $remotePath 失败：${reason.ifBlank { "电视没返回原因" }}")
                                }
                                else -> Unit
                            }
                        }
                        else -> Unit
                    }
                }
            }
        } finally {
            socket.soTimeout = previousTimeout
            runCatching { sendFrame(CLSE, localId, remoteId, ByteArray(0)) }
        }
    }

    /**
     * sync 写入。老设备（Android 4.4 / 海信 VIDAA）每个响应要 1 秒左右，
     * 以前逐块等确认，1MB 要等 250 秒，必然超过 socket 读超时。
     * 官方 adb 的做法是连续发 DATA、只等最后的 DONE，这里照做：
     * 每 512KB 做一次非阻塞检查（有数据才读），全部发完再等 DONE（60 秒）。
     */
    private fun pushChannel(bytes: ByteArray, remotePath: String) {
        val started = System.currentTimeMillis()
        val totalLimit = syncTotalLimitMs(bytes.size)
        val localId = nextLocalId++
        // 关键：sync 期间 socket 读超时必须按文件大小放长。老电视处理 SEND 就要十几秒，
        // 用 15 秒的全局 IO 超时会在「发送文件头」阶段就 Read timed out，4MB 永远传不完。
        val previousSoTimeout = socket.soTimeout
        socket.soTimeout = totalLimit.coerceAtLeast(IO_TIMEOUT_MS)
        sendFrame(OPEN, localId, 0, "sync:\u0000".toByteArray())
        var remoteId = 0
        try {
            remoteId = awaitOpenOkay(localId)
            log("· sync 通道已建立，发送文件头（总超时 ${totalLimit / 1000} 秒）")
            val pathBytes = "$remotePath,420".toByteArray(Charsets.UTF_8)
            sendFrame(WRTE, localId, remoteId, "SEND".toByteArray(Charsets.US_ASCII) + leInt(pathBytes.size))
            sendFrame(WRTE, localId, remoteId, pathBytes)
            // 建文件这一步必须确认（路径错、没权限都在这暴露），之后才批量灌数据。
            // 单独给 25 秒：有的电视 SEND 根本不回，不能让它占满整个总超时才失败。
            socket.soTimeout = SYNC_SEND_TIMEOUT_MS
            try {
                if (!waitForData(SYNC_PROGRESS_TIMEOUT_MS)) throw SocketTimeoutException("等 SEND 回复 ${SYNC_PROGRESS_TIMEOUT_MS}ms 没进展")
                readSyncReply(localId, remoteId, "创建文件 $remotePath")
            } catch (timeout: java.net.SocketTimeoutException) {
                throw SocketTimeoutException("sync 通道 25 秒没回应 SEND（这台电视的 sync 不工作）")
            } finally {
                runCatching { socket.soTimeout = totalLimit.coerceAtLeast(IO_TIMEOUT_MS) }
            }

            var offset = 0
            val chunkSize = (maxData - 8).coerceIn(512, 64 * 1024)
            var nextReport = 2 * 1024 * 1024
            var nextCheck = SYNC_CHECK_BYTES
            while (offset < bytes.size) {
                checkDeadline(started, totalLimit, "sync")
                val count = minOf(chunkSize, bytes.size - offset)
                val payload = ByteArray(8 + count)
                putSyncHeader(payload, "DATA", count)
                bytes.copyInto(payload, 8, offset, offset + count)
                sendFrame(WRTE, localId, remoteId, payload)
                offset += count
                // 非阻塞：只读已经到达的回复，没数据就继续发，绝不在这里等。
                if (offset >= nextCheck) {
                    drainSyncRepliesNonBlocking(localId, remoteId, remotePath)
                    nextCheck = offset + SYNC_CHECK_BYTES
                }
                if (offset >= nextReport || offset >= bytes.size) {
                    logProgress(offset, bytes.size)
                    nextReport += 2 * 1024 * 1024
                }
            }
            // 发 DONE 前把 DATA 的回复清干净，否则可能把某块的 OKAY 当成 DONE 的回复。
            drainSyncRepliesNonBlocking(localId, remoteId, remotePath)
            Thread.sleep(150)
            drainSyncRepliesNonBlocking(localId, remoteId, remotePath)
            sendFrame(WRTE, localId, remoteId, "DONE".toByteArray(Charsets.US_ASCII) + leInt(0))
            if (!waitForData(SYNC_DONE_TIMEOUT_MS)) throw SocketTimeoutException("等 DONE 回复 ${SYNC_DONE_TIMEOUT_MS / 1000} 秒没进展")
            readSyncReply(localId, remoteId, "收尾 $remotePath")
            log("· sync 通道写入完成")
        } finally {
            if (remoteId != 0) runCatching {
                sendFrame(CLSE, localId, remoteId, ByteArray(0))
                drainReplies(localId, remoteId, 600)
            }
            runCatching { socket.soTimeout = previousSoTimeout }
        }
    }

    /** exec 裸管道：OPEN exec:cat > path，字节直接走 WRTE，不经过 sync 层，不依赖电视端任何工具。 */
    private fun pushExec(bytes: ByteArray, remotePath: String) {
        // 大文件 exec 没流控会丢数据（Android 9 / 5.1.1 都验证过）：超过 4MB 直接跳过，交给 base64。
        if (bytes.size > EXEC_MAX_BYTES) {
            log("· 文件 ${bytes.size / 1024 / 1024} MB 超过 exec 通道上限（4 MB），跳过 exec")
            throw AdbException("超过 exec 通道上限（4 MB）")
        }
        // 先探 exec 服务会不会真执行命令并返回输出：有些 adbd OPEN 成功、立刻 CLSE，其实是假的。
        if (!execChannelWorks()) {
            log("· 这台电视的 exec 服务不返回输出，跳过 exec 通道")
            throw AdbException("exec 服务不返回输出")
        }
        ensureDirWritable(remotePath, "exec 裸管道")
        val started = System.currentTimeMillis()
        val localId = nextLocalId++
        sendFrame(OPEN, localId, 0, "exec:cat > $remotePath\u0000".toByteArray())
        val remoteId = awaitOpenOkay(localId)
        val sink = java.io.ByteArrayOutputStream()
        // Same rule as shellWithInputOn: keep every WRTE payload within the negotiated maxData.
        val chunk = maxData.coerceIn(512, 64 * 1024)
        try {
            log("· exec 裸管道已建立，直接灌字节")
            var offset = 0
            var nextReport = 2 * 1024 * 1024
            var ackMisses = 0
            while (offset < bytes.size) {
                checkDeadline(started, EXEC_TOTAL_LIMIT_MS, "exec")
                val count = minOf(chunk, bytes.size - offset)
                sendFrame(WRTE, localId, remoteId, bytes.copyOfRange(offset, offset + count))
                offset += count
                // 流控：每块等 adbd 的 OKAY（最多 5 秒），收到再发下一块；连续 3 块等不到就判失败。
                if (waitExecAck(localId, remoteId, sink, EXEC_ACK_TIMEOUT_MS)) {
                    ackMisses = 0
                } else {
                    ackMisses++
                    if (ackMisses >= 3) throw AdbException("exec 通道连续 3 块等不到 ack，判失败（写到 ${offset / 1024} KB）")
                }
                if (offset >= nextReport || offset >= bytes.size) {
                    logProgress(offset, bytes.size)
                    nextReport += 2 * 1024 * 1024
                }
            }
            // 关写端让 cat 收完落盘，然后等 adbd 回 CLSE
            sendFrame(CLSE, localId, remoteId, ByteArray(0))
            while (true) {
                val frame = readChannelFrame(localId)
                when (frame.command) {
                    CLSE -> { sendFrame(CLSE, localId, remoteId, ByteArray(0)); break }
                    WRTE -> { sink.write(frame.payload); sendFrame(OKAY, localId, remoteId, ByteArray(0)) }
                    FAIL -> throw AdbException("电视拒绝了 exec 写入：${frame.payload.toString(Charsets.UTF_8)}")
                    else -> Unit
                }
            }
            log("· exec 裸管道写入完成")
        } finally {
            if (remoteId != 0) runCatching { sendFrame(CLSE, localId, remoteId, ByteArray(0)) }
        }
    }

    /** 等 exec 通道的 ack（OKAY 或输出），最多 timeoutMs。收到返回 true，超时返回 false。 */
    private fun waitExecAck(localId: Int, remoteId: Int, sink: java.io.ByteArrayOutputStream, timeoutMs: Int): Boolean {
        val previous = socket.soTimeout
        socket.soTimeout = timeoutMs
        return try {
            val frame = readChannelFrame(localId)
            when (frame.command) {
                OKAY -> true
                WRTE -> { sink.write(frame.payload); sendFrame(OKAY, localId, remoteId, ByteArray(0)); true }
                CLSE -> throw AdbException("exec 通道被电视提前关闭")
                FAIL -> throw AdbException("电视拒绝 exec 写入：${frame.payload.toString(Charsets.UTF_8)}")
                else -> true
            }
        } catch (e: java.net.SocketTimeoutException) {
            false
        } finally {
            runCatching { socket.soTimeout = previous }
        }
    }

    /** 探 exec 服务会不会真执行命令：OPEN exec:echo __EXEC_OK__，读回含 __EXEC_OK__ 才算通。结果本次连接内缓存。 */
    private fun execChannelWorks(): Boolean {
        execProbeResult?.let { return it }
        val ok = runCatching {
            val localId = nextLocalId++
            sendFrame(OPEN, localId, 0, "exec:echo __EXEC_OK__\u0000".toByteArray())
            val remoteId = awaitOpenOkay(localId)
            val out = StringBuilder()
            try {
                sendFrame(CLSE, localId, remoteId, ByteArray(0))
                while (true) {
                    val frame = readChannelFrame(localId)
                    when (frame.command) {
                        CLSE -> break
                        WRTE -> { out.append(String(frame.payload, Charsets.UTF_8)); sendFrame(OKAY, localId, remoteId, ByteArray(0)) }
                        FAIL -> break
                        else -> Unit
                    }
                }
            } finally {
                runCatching { sendFrame(CLSE, localId, remoteId, ByteArray(0)) }
            }
            out.toString().contains("__EXEC_OK__")
        }.getOrDefault(false)
        execProbeResult = ok
        return ok
    }

    /**
     * base64 分段：每片大小按 adbd 的 maxData 算，echo '<b64>' | base64 -d >> path。
     * 关键：一条 shell 命令整体不能超过 maxData —— 老固件（Android 6/7，maxData 只有 4096）
     * 收到超长命令会直接把连接断掉，表现就是「ADB shell 失败（35ms）+ 连接已断开」。
     * 之前写死 16KB，在这些机器上一次都传不动，还会把整条通道判死。
     */
    private fun pushBase64(bytes: ByteArray, remotePath: String) {
        val decoder = probeBase64Decoder() ?: throw AdbException("这台电视没有可用的 base64 -d")
        ensureDirWritable(remotePath, "base64 分段")

        // 快路径：一条 exec 命令，base64 文本从 stdin 流式灌入，电视端解码落盘。
        // 逐片方案每片一条 shell（起 shell + decoder 两个进程，外加一次命令往返）：
        // maxData=4080 的固件上 10MB≈3600 片，实测要十几分钟。流式只有一次进程 +
        // N 个 WRTE 块（每块等 OKAY，走 exec 不套 PTY 不改字节），往返压到最低。
        // exec 流式曾在大文件上丢数据，故这里写完必过 verifyUpload（大小 + md5）；
        // 不走通或校验不过就回退下面的逐片逻辑，老固件行为完全不变。
        runCatching { shell("rm -f $remotePath") }
        val b64Bytes = Base64.encodeToString(bytes, Base64.NO_WRAP).toByteArray(Charsets.US_ASCII)
        val streamed = runCatching { shellWithInputOn("exec", "$decoder > $remotePath", b64Bytes) }
        streamed.exceptionOrNull()?.let { e ->
            if (isTransportDeath(e)) throw e
        }
        if (streamed.isSuccess && verifyUpload(bytes, remotePath) == null) {
            log("· base64 流式写入成功（一条命令 / ${b64Bytes.size / 1024} KB 编码数据）")
            return
        }
        val streamWhy = streamed.exceptionOrNull()?.message?.take(80)
            ?: streamed.getOrNull()?.trim()?.take(80)?.ifBlank { "解码后校验不过" }
            ?: "解码后校验不过"
        log("· base64 流式没走通（$streamWhy），回退逐片")

        // 命令模板开销：echo '' | <decoder> > <path>，再留 256B 给 shell 包装和转义余量。
        val overhead = 10 + decoder.length + 3 + remotePath.length + 256
        val b64Budget = (maxData - overhead).coerceAtLeast(512)
        // base64 编码膨胀 4/3，反推原始分片大小。
        val chunkBytes = ((b64Budget * 3) / 4).coerceIn(64, 64 * 1024)
        log("· 用 base64 分段（$decoder），每片 ${chunkBytes / 1024.0} KB（按最大包 ${maxData}B 算）")
        val started = System.currentTimeMillis()
        var offset = 0
        var piece = 0
        var nextReport = 2 * 1024 * 1024
        while (offset < bytes.size) {
            checkDeadline(started, BASE64_TOTAL_LIMIT_MS, "base64")
            val count = minOf(chunkBytes, bytes.size - offset)
            val b64 = Base64.encodeToString(bytes, offset, count, Base64.NO_WRAP)
            val op = if (offset == 0) ">" else ">>"
            val cmd = "echo '$b64' | $decoder $op $remotePath"
            val out = runCatching { shell(cmd, WRITE_TIMEOUT_MS) }
            piece++
            // 连接被打断时不要当成「这一片失败」继续往下走，直接抛给上层换通道 + 重连。
            out.exceptionOrNull()?.let { e ->
                val msg = e.message ?: e.javaClass.simpleName
                if (isTransportDeath(e)) throw AdbException("第 $piece 片把连接写断了（命令 ${cmd.length} 字符 / 最大包 $maxData）：$msg")
            }
            val outText = out.getOrDefault("")
            val badOutput = outText.isNotBlank() && (outText.contains("error", true) || outText.contains("No such", true) || outText.contains("not found", true))
            // 第一片写完后抽查一次文件大小：没涨说明 decoder 静默失败（输出为空但根本没写进去）。
            if (piece == 1 && (fileSizeOnDevice(remotePath) ?: 0L) <= 0L) {
                throw AdbException("第 1 片写完文件没涨（decoder 没生效），命令=${cmd.take(48)}…")
            }
            if (badOutput) {
                throw AdbException("第 $piece 片失败（命令 ${cmd.length} 字符，输出=${outText.trim().take(80).ifBlank { "空" }}）")
            }
            offset += count
            if (offset >= nextReport || offset >= bytes.size) {
                logProgress(offset, bytes.size)
                nextReport += 2 * 1024 * 1024
            }
        }
        log("· base64 分段写完，共 ${bytes.size / 1024} KB（$piece 片）")
    }

    /**
     * 电视自取：手机起一个临时 ServerSocket，电视用 wget/nc/curl 把文件拉过去。
     * 这是竞品在雷鸟上唯一走通的路（busybox nc），优先留给「sync 也不行」的电视。
     */
    private fun pushPull(bytes: ByteArray, remotePath: String) {
        val tools = pullTools()
        if (tools.isEmpty()) throw AdbException("这台电视没有可用的 wget/nc/curl 拉文件")
        val phoneIp = (socket.localAddress as? java.net.Inet4Address)?.hostAddress
        // 小样也要落在真正可写的目录：/data/local/tmp 在不少国产固件上被 SELinux 拒写。
        val probePath = "${pickWritableDir()}/manager-pull-probe.bin"
        fun probe(tool: String, viaReverse: Boolean): Boolean {
            runCatching { shell("rm -f $probePath") }
            val sample = "ok".toByteArray(Charsets.US_ASCII)
            val out = if (viaReverse) serveAndPullReverse(tool, sample, probePath)
                      else serveAndPull(tool, sample, probePath, phoneIp)
            val ok = fileSizeOnDevice(probePath) == 2L
            runCatching { shell("rm -f $probePath") }
            if (ok) return true
            val hint = when {
                out.contains("timed out", true) || out.contains("timeout", true) || out.contains("超时") ->
                    "· 电视连不到手机（$phoneIp），可能是路由器 AP 隔离"
                out.contains("not found", true) || out.contains("No such", true) -> "· $tool 命令不存在"
                out.contains("404", true) -> "· 电视拿到了 404"
                out.contains("refused", true) || out.contains("reject", true) || out.contains("拒绝") -> "· 连接被拒绝（电视侧防火墙可能拦了手机）"
                else -> ""
            }
            log("· $tool 小样没拉通（${out.trim().take(120).ifBlank { "无输出" }}）${if (hint.isNotBlank()) "；$hint" else ""}")
            return false
        }
        var working: String? = null
        var viaReverse = false
        for (tool in tools) if (probe(tool, false)) { working = tool; break }
        if (working == null) {
            // 直连拉不通（AP 隔离/不同网段）时，让电视走它自己的 127.0.0.1，
            // 经 adbd 的反向隧道回到手机的本地端口 —— 不需要电视能连到手机。
            log("· 电视连不到手机，改试 ADB 反向隧道（电视走 127.0.0.1）")
            for (tool in tools) if (probe(tool, true)) { working = tool; viaReverse = true; break }
        }
        val chosen = working ?: throw AdbException("这台电视的 wget/nc/curl 都没拉通小样（直连和反向隧道都试过）")
        log("· 电视自取选定 $chosen${if (viaReverse) "（ADB 反向隧道）" else ""}（小样已验证）")
        // 是否完整交给 verifyUpload 兜底，不靠 join 判成功。
        if (viaReverse) serveAndPullReverse(chosen, bytes, remotePath)
        else serveAndPull(chosen, bytes, remotePath, phoneIp)
        log("· 电视自取写入完成")
    }

    /**
     * 多屏互动推送：手机起一个临时 HTTP 服务，让电视用它自己的下载/推送接收端把包拉走。
     * 走的是电视应用层网络，不依赖电视有没有 wget/nc，也不受 shell 目录权限和设备节点限制。
     * 电视下到自家下载目录后，再 cp 到目标路径，最后交给 verifyUpload 判生死。
     */
    private fun pushMulti(bytes: ByteArray, remotePath: String) {
        val phoneIp = (socket.localAddress as? java.net.Inet4Address)?.hostAddress
            ?: throw AdbException("拿不到手机的局域网 IP，多屏互动推送用不了")
        val name = remotePath.substringAfterLast('/').ifBlank { "manager-multi.apk" }
        val server = java.net.ServerSocket(0)
        server.reuseAddress = true
        val port = server.localPort
        val served = java.util.concurrent.atomic.AtomicInteger(0)
        val serveError = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        val thread = Thread {
            try {
                server.soTimeout = 20_000
                val deadline = System.currentTimeMillis() + PULL_TIMEOUT_MS
                // 电视的下载器/浏览器可能先发 HEAD 再发 GET，也可能重试几次，所以循环接到底。
                while (System.currentTimeMillis() < deadline) {
                    val conn = runCatching { server.accept() }.getOrNull() ?: break
                    conn.soTimeout = 20_000
                    runCatching {
                        val reader = conn.getInputStream().bufferedReader()
                        val head = reader.readLine().orEmpty()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val out = conn.getOutputStream()
                        if (head.contains("GET") && head.contains(name)) {
                            out.write(
                                ("HTTP/1.0 200 OK\r\n" +
                                    "Content-Type: application/vnd.android.package-archive\r\n" +
                                    "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray(),
                            )
                            out.write(bytes)
                            out.flush()
                            served.incrementAndGet()
                        } else {
                            out.write("HTTP/1.0 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            out.flush()
                        }
                        runCatching { conn.close() }
                    }
                }
            } catch (e: Exception) {
                serveError.set(e)
            } finally {
                runCatching { server.close() }
            }
        }
        thread.isDaemon = true
        thread.start()
        try {
            val url = "http://$phoneIp:$port/$name"
            log("· 多屏互动推送：$url（手机起临时服务，让电视自己下载）")
            // Resolve the implicit VIEW link before starting it. Seen on FFalcon 65S585C Pro
            // (tcl_mt5879_cn, Android 11): com.tcl.browser claims http links but has no download
            // support, so it pops a system "cannot download" dialog and the wait below is wasted.
            // A browser or no handler at all cannot deliver a file here.
            val resolved = runCatching {
                shell("cmd package resolve-activity --brief -a android.intent.action.VIEW -d \"$url\" 2>&1", PROBE_TIMEOUT_MS)
            }.getOrDefault("")
            val handler = resolved.lineSequence().map { it.trim() }
                .lastOrNull { it.contains('/') && it.substringBefore('/').matches(PACKAGE_PATTERN) }
                .orEmpty()
            val handlerPkg = handler.substringBefore('/').lowercase()
            if (handlerPkg.isEmpty() || handlerPkg.contains("browser") || handlerPkg.contains("chrome")) {
                throw AdbException("电视没有能接推送链接的下载器（${handlerPkg.ifBlank { "解析不到接收应用" }}），跳过这条通道")
            }
            log("· 推送链接接收方：$handler")
            val started = runCatching { shell("am start -a android.intent.action.VIEW -d \"$url\"", PROBE_TIMEOUT_MS) }
                .getOrDefault("")
            if (started.contains("Error", true) || started.contains("does not exist", true) ||
                started.contains("Permission Denial", true)
            ) {
                throw AdbException("电视上没有能接这个链接的推送/下载应用（${started.trim().take(80).ifBlank { "无输出" }}）")
            }
            val dirs = listOf("/sdcard/Download", "/storage/emulated/0/Download", "/mnt/sdcard/Download")
            var landed: String? = null
            val deadline = System.currentTimeMillis() + 90_000
            while (System.currentTimeMillis() < deadline && landed == null) {
                for (d in dirs) {
                    val p = "$d/$name"
                    if (fileSizeOnDevice(p) == bytes.size.toLong()) {
                        landed = p
                        break
                    }
                }
                if (landed == null) Thread.sleep(1500)
            }
            val got = landed
                ?: throw AdbException("电视没把包下下来（等了 90 秒，下载目录里没有 $name）")
            if (got != remotePath) {
                runCatching { shell("cp -f $got $remotePath 2>&1 || cat $got > $remotePath 2>&1", PROBE_TIMEOUT_MS) }
                runCatching { shell("chmod 644 $remotePath 2>/dev/null", PROBE_TIMEOUT_MS) }
            }
            log("· 多屏互动推送写入完成（电视落在 $got）")
        } finally {
            runCatching { server.close() }
            runCatching { thread.interrupt() }
        }
        serveError.get()?.let { log("· 多屏互动推送服务端异常：${it.message ?: it.javaClass.simpleName}") }
    }

    /**
     * 补库路径：部分厂商固件把 /system/lib 从默认搜索路径里砍掉，sh/cat/dd 一跑就
     * 「CANNOT LINK EXECUTABLE」，看着像「这台电视传不进去」，其实只是缺库目录。
     * 这条通道先补 LD_LIBRARY_PATH 再写文件，专给老固件和被裁过运行层的机器用。
     */
    private fun pushLibPath(bytes: ByteArray, remotePath: String) {
        ensureDirWritable(remotePath, PushChannel.LIBPATH.label)
        val dirs = libSearchDirs()
        val probe = runCatching { shell("LD_LIBRARY_PATH=$dirs sh -c 'printf ok' 2>&1", PROBE_TIMEOUT_MS) }
            .getOrDefault("")
        if (!probe.contains("ok")) {
            throw AdbException("补库路径没生效（电视的 sh 不认 LD_LIBRARY_PATH：${probe.trim().take(80).ifBlank { "无输出" }}）")
        }
        log("· 补库路径生效：LD_LIBRARY_PATH=$dirs")
        val out = runCatching { shellWithInput("LD_LIBRARY_PATH=$dirs sh -c 'cat > $remotePath'", bytes) }
            .getOrElse { error -> throw AdbException("补库路径写入失败：${error.message ?: error.javaClass.simpleName}") }
        if (out.contains("No such", true) || out.contains("denied", true)) {
            throw AdbException("补库路径写不进去：${out.trim().take(100)}")
        }
        log("· 补库路径写入完成")
    }

    /** 电视实际的库搜索路径。缺目录的固件补上默认值，至少把系统库目录带全。 */
    private fun libSearchDirs(): String {
        val fallback = "/system/lib:/system/lib64:/vendor/lib:/vendor/lib64"
        val guess = runCatching { shell("ls -d /system/lib /system/lib64 /vendor/lib /vendor/lib64 2>/dev/null", PROBE_TIMEOUT_MS) }
            .getOrDefault("")
        val dirs = guess.lineSequence().map { it.trim() }.filter { it.startsWith("/") }.toList()
        return if (dirs.isEmpty()) fallback else dirs.joinToString(":")
    }

    /** 建/删 ADB 反向隧道：电视的 tcp:port 转发到手机的 tcp:port。 */
    private fun reverseForward(port: Int): Boolean = reverseRequest("forward", port)

    private fun reverseRemove(port: Int): Boolean = reverseRequest("remove", port)

    private fun reverseRequest(action: String, port: Int): Boolean {
        return try {
            val localId = nextLocalId++
            sendFrame(OPEN, localId, 0, "reverse:$action:tcp:$port;tcp:$port".toByteArray() + 0.toByte())
            var remoteId = 0
            val text = StringBuilder()
            var failed = false
            loop@ while (true) {
                val frame = readChannelFrame(localId)
                when (frame.command) {
                    OKAY -> if (remoteId == 0) remoteId = frame.arg0
                    WRTE -> {
                        if (remoteId == 0) remoteId = frame.arg0
                        text.append(frame.payload.toString(Charsets.UTF_8))
                        sendFrame(OKAY, localId, remoteId, ByteArray(0))
                    }
                    FAIL -> {
                        failed = true
                        log("· 电视拒绝了反向隧道（$action tcp:$port）：${frame.payload.toString(Charsets.UTF_8).take(80)}")
                        break@loop
                    }
                    CLSE -> {
                        if (remoteId != 0) sendFrame(CLSE, localId, remoteId, ByteArray(0))
                        break@loop
                    }
                    else -> break@loop
                }
            }
            !failed && text.contains("OKAY", true)
        } catch (error: Exception) {
            log("· 反向隧道没建成（$action tcp:$port）：${error.message ?: error.javaClass.simpleName}")
            false
        }
    }

    /**
     * 起一个临时 HTTP 服务把 bytes 喂给电视端命令，同步等命令返回。
     * 命令本身超时/失败都吞掉，靠调用方比大小兜底，这里只负责"服务端把字节吐干净"。
     * 返回命令的 stdout+stderr（探测失败时写日志用）。
     */
    private fun serveAndPull(tool: String, bytes: ByteArray, remotePath: String, phoneIp: String?): String {
        val ip = phoneIp ?: throw AdbException("拿不到手机的局域网 IP，没法让电视自取")
        val server = java.net.ServerSocket(0)
        server.reuseAddress = true
        return serveOnServer(tool, bytes, remotePath, ip, server)
    }

    /** 反向隧道版：电视访问 127.0.0.1:port，adbd 把连接转回手机。 */
    private fun serveAndPullReverse(tool: String, bytes: ByteArray, remotePath: String): String {
        val server = java.net.ServerSocket(0)
        server.reuseAddress = true
        val port = server.localPort
        if (!reverseForward(port)) {
            runCatching { server.close() }
            throw AdbException("ADB 反向隧道没建成（电视拒绝，或是老 adbd 不支持 reverse）")
        }
        try {
            return serveOnServer(tool, bytes, remotePath, "127.0.0.1", server)
        } finally {
            runCatching { reverseRemove(port) }
            runCatching { server.close() }
        }
    }

    private fun serveOnServer(tool: String, bytes: ByteArray, remotePath: String, ip: String, server: java.net.ServerSocket): String {
        val port = server.localPort
        val cmd = pullCommand(tool, remotePath, ip, port)
        val serveError = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        val thread = Thread {
            try {
                server.soTimeout = PULL_TIMEOUT_MS
                val conn = server.accept()
                conn.soTimeout = PULL_TIMEOUT_MS
                val out = conn.getOutputStream()
                var offset = 0
                val chunk = 32 * 1024
                while (offset < bytes.size) {
                    val count = minOf(chunk, bytes.size - offset)
                    out.write(bytes, offset, count)
                    offset += count
                }
                out.flush()
                conn.close()
            } catch (e: Exception) {
                serveError.set(e)
            } finally {
                runCatching { server.close() }
            }
        }
        thread.start()
        var output = ""
        try {
            log("· 电视自取（$tool）：$cmd")
            output = runCatching { shell(cmd, PULL_TIMEOUT_MS + 10_000) }.getOrDefault("")
            thread.join(3000)
        } finally {
            runCatching { server.close() }
            runCatching { thread.interrupt() }
        }
        serveError.get()?.let { log("· 电视自取服务端没跑完整：${it.message ?: it.javaClass.simpleName}") }
        return output
    }

    /**
     * 拉文件候选工具，按 toybox wget → busybox → wget → curl → nc 排序。
     * 检测不能只靠 `command -v`：Android 6 的 sh 不认这个内建，全部返回空，
     * 结果电视上明明有 busybox/wget/curl 也被判成「一个都没有」，整条 PULL 通道白白废掉。
     * 所以先按路径找，找不到再退回 command -v；两样都不中才排除。最终仍是 pushPull 里真拉小样定生死。
     */
    private fun pullTools(): List<String> {
        fun exists(cmd: String): Boolean {
            val byPath = runCatching {
                shell("ls /system/bin/$cmd /system/xbin/$cmd /sbin/$cmd /vendor/bin/$cmd 2>/dev/null")
            }.getOrDefault("")
            if (byPath.isNotBlank()) return true
            val byCommand = runCatching { shell("command -v $cmd 2>/dev/null") }.getOrDefault("")
            return byCommand.isNotBlank()
        }
        val result = mutableListOf<String>()
        if (exists("toybox")) result += "toybox-wget"
        if (exists("busybox")) result += "busybox-nc"
        if (exists("wget")) result += "wget"
        if (exists("curl")) result += "curl"
        if (exists("nc")) result += "nc"
        if (result.isEmpty()) {
            // 连路径都查不到时干脆全试一遍，让真拉小样来筛（比直接判死强）。
            log("· 认不出电视上的下载工具，按顺序全部实测一遍")
            result += listOf("toybox-wget", "busybox-nc", "wget", "curl", "nc")
        }
        log("· 电视自取候选：${result.joinToString(" / ")}")
        return result
    }

    private fun pullCommand(tool: String, path: String, ip: String, port: Int): String = when (tool) {
        // stderr 要在重定向之前接回 shell 的 stdout（我们读得到），正文照常写文件；
        // 否则 `> path 2>&1` 会把 "Connection refused" 这类错误写进文件，日志里什么都看不到。
        "toybox-wget" -> "toybox wget -q -O $path http://$ip:$port/x 2>&1"
        "busybox-nc" -> "busybox nc $ip $port 2>&1 > $path"
        "wget" -> "wget -q -O $path http://$ip:$port/x 2>&1"
        "nc" -> "nc $ip $port 2>&1 > $path"
        "curl" -> "curl -s -o $path http://$ip:$port/x 2>&1"
        else -> throw AdbException("未知的拉取工具 $tool")
    }

    /** 八进制保底：printf '\0ooo' 追加，2KB 一片，只在前面全挂时用（很慢）。 */
    private fun pushOctal(bytes: ByteArray, remotePath: String) {
        // 先探电视的 printf 认不认 \0ooo 这种八进制转义；不认直接放弃，别等 4MB 跑一半才发现。
        if (!probeOctalFormat()) throw AdbException("这台电视的 printf 不认八进制转义，跳过八进制通道")
        log("· 走八进制保底通道（最慢，每片 2KB，别急）")
        runCatching { shell("rm -f $remotePath") }
        val started = System.currentTimeMillis()
        val chunkBytes = 2 * 1024
        var offset = 0
        var nextReport = 2 * 1024 * 1024
        while (offset < bytes.size) {
            checkDeadline(started, OCTAL_TOTAL_LIMIT_MS, "八进制")
            val count = minOf(chunkBytes, bytes.size - offset)
            val sb = StringBuilder(count * 5 + 40)
            sb.append("printf '")
            for (i in 0 until count) {
                val b = bytes[offset + i].toInt() and 0xff
                // \0 + 3 位八进制：mksh/toybox 认这种形式，且每字节固定 3 位不会串位。
                sb.append('\\').append('0').append('0' + ((b shr 6) and 7)).append('0' + ((b shr 3) and 7)).append('0' + (b and 7))
            }
            sb.append("' ").append(if (offset == 0) ">" else ">>").append(' ').append(remotePath)
            shell(sb.toString(), WRITE_TIMEOUT_MS)
            offset += count
            if (offset >= nextReport || offset >= bytes.size) {
                logProgress(offset, bytes.size)
                nextReport += 2 * 1024 * 1024
            }
        }
        log("· 八进制通道写完，共 ${bytes.size / 1024} KB")
    }

    /** 探 printf 认不认 \0ooo 八进制转义：`printf '\0101'` 应输出 "A"。 */
    private fun probeOctalFormat(): Boolean {
        val out = runCatching { shell("printf '\\0101' 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
        return out.contains("A")
    }

    /** 推完必须比大小 + md5；没有 md5 工具就只比大小并注明。返回 null 表示完全一致。 */
    fun verifyUpload(bytes: ByteArray, remotePath: String): String? {
        val size = fileSizeOnDevice(remotePath)
        if (size == null) return "电视上没有这个文件"
        if (size != bytes.size.toLong()) return "大小不对：应为 ${bytes.size} 字节，电视上是 $size 字节"
        val remoteMd5 = remoteMd5(remotePath)
        if (remoteMd5 == null) {
            log("· 这台电视没有 md5 工具，只比了大小")
            return null
        }
        val local = md5Bytes(bytes)
        if (remoteMd5 != local) return "md5 不一致：电视 $remoteMd5，本地 $local"
        return null
    }

    private fun checkDeadline(started: Long, limitMs: Int, label: String) {
        if (System.currentTimeMillis() - started > limitMs) throw AdbException("$label 通道总时长超过 ${limitMs / 1000} 秒，判死换路")
    }

    private fun logProgress(done: Int, total: Int) {
        val percent = (done * 100L / total).toInt()
        val doneText = if (total >= 1024 * 1024) "${done / 1024 / 1024} MB / ${total / 1024 / 1024} MB" else "${done / 1024} KB / ${total / 1024} KB"
        log("已推送 $doneText（$percent%）")
    }

    private fun fileSizeOnDevice(remotePath: String): Long? {
        // 优先 wc -c，任何大小都能取准；toybox stat 次之；ls -l 只在两者都没有时兜底。
        val wc = runCatching { shell("wc -c < $remotePath 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
        Regex("(\\d+)").find(wc)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
        val stat = runCatching { shell("toybox stat -c %s $remotePath 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
        Regex("(\\d+)").find(stat)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
        val listing = runCatching { shell("ls -l $remotePath 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
        if (listing.isBlank() || !listing.contains(remotePath)) return null
        // ls -l 里大小字段在日期之前、且一定大于链接数(1)/日期里的天(1~31)；>1024 能稳定取到字节数。
        return Regex("(\\d+)").findAll(listing).mapNotNull { it.groupValues[1].toLongOrNull() }.firstOrNull { it > 1024 }
    }

    private fun remoteMd5(remotePath: String): String? {
        for (cmd in listOf("md5sum", "toybox md5sum", "busybox md5sum")) {
            val out = runCatching { shell("$cmd $remotePath 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
            Regex("([0-9a-fA-F]{32})").find(out)?.groupValues?.getOrNull(1)?.let { return it.lowercase() }
        }
        return null
    }

    private fun md5Bytes(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun probeBase64Decoder(): String? {
        for (decoder in listOf("base64 -d", "toybox base64 -d", "openssl base64 -d -A", "busybox base64 -d")) {
            val out = runCatching { shell("echo aGk= | $decoder 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
            if (out.contains("hi")) return decoder
        }
        return null
    }

    /** 连接后的轻量能力探测，给一行结论：哪些工具在、sync 能不能用。 */
    fun probeTransport(): String {
        val base64 = runCatching { shell("echo aGk= | base64 -d 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        val md5 = runCatching { shell("echo -n hi | md5sum 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
        val tools = runCatching { shell("for t in toybox busybox wget nc curl; do command -v \$t 2>/dev/null; done", PROBE_TIMEOUT_MS) }.getOrDefault("")
        fun has(n: String) = tools.lineSequence().any { it.contains(n) }
        return "传输能力：sync✓ base64${if (base64.contains("hi")) "✓" else "✗"} md5sum${if (Regex("[0-9a-f]{32}").containsMatchIn(md5)) "✓" else "✗"} toybox${if (has("toybox")) "✓" else "✗"} busybox${if (has("busybox")) "✓" else "✗"} wget${if (has("wget")) "✓" else "✗"} nc${if (has("nc")) "✓" else "✗"} curl${if (has("curl")) "✓" else "✗"}"
    }

    /** 传输体检：能力探测 + 2KB 小样走一遍通道梯形回环，落一个明确结论。 */
    fun healthCheck(): String {
        val probe = probeTransport()
        val sample = ByteArray(2048) { (it * 31 and 0xff).toByte() }
        // 体检必须按「实际会用的目录」测：/data/local/tmp 不可写时写这里，会把唯一能用的通道判死。
        val dir = runCatching { pickWritableDir() }.getOrDefault("/sdcard/Download")
        val path = "$dir/manager-health.bin"
        var pushed = path
        val ok = runCatching {
            pushed = pushLadder(sample, path)
            verifyUpload(sample, pushed) == null
        }.getOrDefault(false)
        runCatching { shell("rm -f $pushed") }
        runCatching { shell("rm -f $path") }
        return "$probe；小样回环${if (ok) "通过" else "失败"}（目录 $dir）"
    }

    /**
     * 读 sync 层的答复：adbd 用 WRTE 帧承载 4 字节 "OKAY"；出错时是 "FAIL" + 长度 + 原因。
     * 传输层的 OKAY（流控）直接跳过，继续等真正的 sync 回复。
     */
    private fun readSyncReply(localId: Int, remoteId: Int, label: String) {
        while (true) {
            val frame = readChannelFrame(localId)
            when (frame.command) {
                OKAY -> Unit
                WRTE -> {
                    sendFrame(OKAY, localId, remoteId, ByteArray(0))
                    val payload = frame.payload
                    val tag = if (payload.size >= 4) String(payload, 0, 4, Charsets.US_ASCII) else ""
                    when (tag) {
                        "OKAY" -> return
                        "FAIL" -> {
                            val len = if (payload.size >= 8) ByteBuffer.wrap(payload, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int else 0
                            val reason = if (len > 0 && payload.size >= 8 + len) String(payload, 8, len, Charsets.UTF_8).trim() else ""
                            throw AdbException("$label 失败：${reason.ifBlank { "电视没返回原因" }}")
                        }
                        else -> Unit
                    }
                }
                CLSE -> throw AdbException("$label 失败：电视关闭了文件传输通道")
                FAIL -> throw AdbException("$label 失败：电视拒绝文件传输 ${frame.payload.toString(Charsets.UTF_8).trim()}")
                else -> Unit
            }
        }
    }

    private fun leInt(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    /** 尽力读取 sync 通道剩下的回复；超时或流结束都视为正常。 */
    private fun drainReplies(localId: Int, remoteId: Int, timeoutMs: Int, onPayload: (ByteArray) -> Unit = {}) {
        val previous = socket.soTimeout
        socket.soTimeout = timeoutMs
        try {
            while (true) {
                val frame = readChannelFrame(localId)
                when (frame.command) {
                    OKAY -> Unit
                    WRTE -> { runCatching { onPayload(frame.payload) }; sendFrame(OKAY, localId, remoteId, ByteArray(0)) }
                    else -> return
                }
            }
        } catch (error: Exception) {
            // 超时或断开都算结束
        } finally {
            socket.soTimeout = previous
        }
    }

    /**
     * sync 总超时按大小算：基础 20 秒 + 每 50KB 加 1 秒（1MB→40 秒，5MB→120 秒）。
     * 老电视逐块处理慢，但连续发送后不用等往返，这个额度够用且不会让现代电视变慢。
     */
    private fun syncTotalLimitMs(size: Int): Int = 20_000 + (size / (50 * 1024)) * 1000

    /**
     * 非阻塞读走已经到达的 sync 回复：FAIL/CLSE 立刻抛错，OKAY 丢掉，没数据直接返回。
     * 批量发 DATA 时每 512KB 调一次，避免回复堆积；也用于发 DONE 前清场。
     */
    private fun drainSyncRepliesNonBlocking(localId: Int, remoteId: Int, remotePath: String) {
        while (true) {
            val available = runCatching { input.available() }.getOrDefault(0)
            if (available < 24) return
            val frame = readChannelFrame(localId)
            when (frame.command) {
                OKAY -> Unit
                WRTE -> {
                    sendFrame(OKAY, localId, remoteId, ByteArray(0))
                    val tag = if (frame.payload.size >= 4) String(frame.payload, 0, 4, Charsets.US_ASCII) else ""
                    if (tag == "FAIL") {
                        val len = if (frame.payload.size >= 8) ByteBuffer.wrap(frame.payload, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int else 0
                        val reason = if (len > 0 && frame.payload.size >= 8 + len) String(frame.payload, 8, len, Charsets.UTF_8).trim() else ""
                        throw AdbException("写入 $remotePath 失败：${reason.ifBlank { "电视没返回原因" }}")
                    }
                }
                CLSE -> throw AdbException("写入 $remotePath 失败：电视关闭了文件传输通道")
                FAIL -> throw AdbException("写入 $remotePath 失败：电视拒绝文件传输 ${frame.payload.toString(Charsets.UTF_8).trim()}")
                else -> Unit
            }
        }
    }

    private fun awaitOpenOkay(localId: Int): Int {
        while (true) {
            val frame = readChannelFrame(localId)
            when (frame.command) {
                OKAY -> return frame.arg0
                CLSE -> throw AdbException("电视关闭了文件传输通道")
                FAIL -> throw AdbException("电视拒绝 sync：${frame.payload.toString(Charsets.UTF_8)}")
                else -> throw AdbException("sync 握手收到未知响应：${frame.command.toString(16)}")
            }
        }
    }

    fun installedVersion(packageName: String): String? = installedVersionInfo(packageName).first

    /**
     * 一次 dumpsys 同时拿 versionName 和 versionCode。
     * 新旧必须按 versionCode 判断：桌面 1.4.0 正式版的 versionCode(142) 比 1.4.1-test5(141) 更高，
     * 只比 versionName 会把新包误判成旧包，进而挡住升级。
     */
    fun installedVersionInfo(packageName: String): Pair<String?, Long?> {
        val safe = safePackage(packageName)
        val output = shell("dumpsys package $safe")
        var name: String? = null
        var code: Long? = null
        for (raw in output.lineSequence()) {
            val t = raw.trimStart()
            if (name == null && t.startsWith("versionName=")) name = t.substringAfter("versionName=").trim()
            if (code == null && t.startsWith("versionCode=")) {
                code = Regex("versionCode=(\\d+)").find(t)?.groupValues?.getOrNull(1)?.toLongOrNull()
            }
            if (name != null && code != null) break
        }
        return name to code
    }

    /** 电视的 Android SDK 版本（readDeviceInfo 后可用；没读到返回 0）。 */
    fun sdkInt(): Int = deviceSdk

    /** 包是否真的装上了：pm list packages <pkg> 有结果才算。用于识别「pm 报成功其实没装上」的假成功。 */
    fun isPackageInstalled(packageName: String): Boolean {
        val safe = safePackage(packageName)
        return shell("pm list packages $safe").contains(safe)
    }

    /**
     * 电视上已装包的签名指纹：sha256 前 16 位。
     * 只用于「升级前先说清会不会因为签名不一致而卸载重装」，读不到就返回 null，调用方按未知处理、不阻断。
     */
    fun signatureDigest(packageName: String): String? {
        val safe = safePackage(packageName)
        val out = runCatching { shell("dumpsys package $safe | grep -A2 -i signatures", PROBE_TIMEOUT_MS) }.getOrDefault("")
        val hex = Regex("[0-9a-fA-F]{64}").find(out)?.value ?: return null
        return hex.lowercase().take(16)
    }

    /** 清掉这台电视的传输通道黑名单（重连成功后用，避免死连接上误判的拉黑影响后续）。 */
    fun clearChannelBlacklist() {
        router.clearBlacklist(deviceKey)
    }

    /** 卸载前把 APK 备份到 /sdcard/Download，方便装坏了滚回去。返回备份路径，拿不到返回 null。 */
    fun backupApk(packageName: String): String? {
        val safe = safePackage(packageName)
        val pathOut = runCatching { shell("pm path $safe 2>&1").trim() }.getOrDefault("")
        val apkPath = pathOut.lineSequence().map { it.trim() }
            .firstOrNull { it.startsWith("package:") }?.removePrefix("package:")?.trim()
            ?.takeIf { it.isNotBlank() }
        if (apkPath == null) {
            log("· 备份失败：pm path 读不到 $safe 的 APK 路径（${pathOut.take(60).ifBlank { "无输出" }}）")
            return null
        }
        val backup = "/sdcard/Download/backup-$safe.apk"
        val cp = runCatching { shell("cp $apkPath $backup 2>&1", PROBE_TIMEOUT_MS) }
        if (cp.isSuccess) return backup
        log("· 备份失败：cp $apkPath 到 $backup 没成功（${cp.exceptionOrNull()?.message ?: "权限不足或磁盘满"}）")
        return null
    }

    /**
     * 电视上装的橙龙桌面是不是 guard 变体（versionName 带 -guard，manifest 没有 HOME 声明）。
     * G 版包名有两个：新包 app.chenglong.tv（app/build.gradle.kts:46），老 G 包仍是 app.orchard.tv。
     * 只查 app.orchard.tv 会让新 G 包的电视判成标准版，「开启守护」按钮直接不显示。
     */
    fun isGuardVariant(): Boolean {
        for (pkg in DESKTOP_PACKAGES) {
            val out = runCatching { shell("dumpsys package $pkg 2>/dev/null | grep -m1 versionName") }.getOrDefault("")
            if (out.isBlank()) continue          // 这个包没装，看下一个
            return out.contains("-guard")        // 第一个装着的桌面包说话
        }
        return false
    }

    /**
     * 电视上实际装着的桌面包名：新 G 包 app.chenglong.tv 优先，其次标准/老 G 包 app.orchard.tv，
     * 都没有就返回 null。写 setting / appops / am start 之前一律先问这个，不能写死。
     */
    fun installedDesktopPackage(): String? = DESKTOP_PACKAGES.firstOrNull { pkg ->
        runCatching { isPackageInstalled(pkg) }.getOrDefault(false)
    }

    /** 包现在有没有 HOME 桌面身份。 */
    fun hasHomeIdentity(packageName: String): Boolean {
        val safe = safePackage(packageName)
        return homeComponents().any { it.startsWith("$safe/") }
    }

    /** 当前前台组件（dumpsys window mCurrentFocus），接管实测用。 */
    fun foregroundComponent(): String = runCatching {
        shell("dumpsys window | grep -m1 mCurrentFocus").trim()
    }.getOrDefault("").substringAfter("mCurrentFocus=", "").substringBefore("}").trim().take(120)

    /** 当前 resumed activity（dumpsys activity mResumedActivity），guard 模式验证前台用。 */
    fun resumedActivity(): String = runCatching {
        shell("dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity").trim()
    }.getOrDefault("").substringAfter("mResumedActivity").trim().take(160)

    fun homeComponents(): List<String> = shell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
        .lineSequence().map { it.trim() }.filter { it.contains('/') && it.substringBefore('/').matches(PACKAGE_PATTERN) }.distinct().toList()

    fun homePackages(): List<String> = homeComponents().map { it.substringBefore('/') }.distinct()

    fun installedPackages(): Set<String> = shell("pm list packages").lineSequence()
        .map { it.trim().removePrefix("package:") }.filter { it.matches(PACKAGE_PATTERN) }.toSet()

    /**
     * 读电视上已装应用的名称/版本/图标：推 label-helper.jar 上电视用 app_process 跑。
     * 跑不起来、或一条 JSON 都解析不出来就返回空列表（调用方退回 pm list packages 兜底），不抛错。
     */
    fun appLabels(all: Boolean = true, packages: List<String>? = null): List<AppLabel> {
        val remote = "${pickWritableDir()}/app-orchard-labels.jar"
        try {
            val bytes = context.assets.open("label-helper.jar").use { it.readBytes() }
            val pushed = pushLadder(bytes, remote)
            val cmd = buildString {
                append("CLASSPATH=$pushed app_process /system/bin app.orchard.helper.Labels")
                when {
                    packages != null && packages.isNotEmpty() -> append(" --pkg ").append(packages.joinToString(","))
                    else -> append(" --all")
                }
            }
            val out = shell(cmd, 25_000)
            val list = out.lineSequence().mapNotNull { parseAppLabel(it) }.toList()
            if (list.isEmpty()) log("这台电视的 app_process 跑不了 helper，退回只显示包名")
            return list
        } catch (error: Exception) {
            log("· app_process 读应用列表失败：${error.message ?: error.javaClass.simpleName}，退回只显示包名")
            return emptyList()
        } finally {
            runCatching { shell("rm -f $remote") }
        }
    }

    /**
     * 遥控：推 remote-helper.dex 到电视，用 app_process 反射注入按键。
     * 一次调用一条命令（单次模式），复用 appLabels 的推送通道；dex 每次用完即删。
     * 返回 helper 输出（OK / ERR:xxx），失败返回空串由调用方提示。
     */
    fun remoteKey(keyCode: Int, holdMs: Long = 60L): String {
        val remote = "${pickWritableDir()}/app-orchard-remote.dex"
        return try {
            val bytes = context.assets.open("remote-helper.dex").use { it.readBytes() }
            val pushed = pushLadder(bytes, remote)
            val cmd = "CLASSPATH=$pushed app_process /system/bin app.orchard.helper.Remote TAP:$keyCode:$holdMs"
            shell(cmd, 10_000).trim().lineSequence().firstOrNull { it == "OK" || it.startsWith("ERR:") }.orEmpty()
        } catch (error: Exception) {
            log("· 遥控注入失败：${error.message ?: error.javaClass.simpleName}")
            ""
        } finally {
            runCatching { shell("rm -f $remote") }
        }
    }

    private fun parseAppLabel(line: String): AppLabel? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val obj = org.json.JSONObject(trimmed)
            val pkg = obj.optString("p")
            if (pkg.isBlank()) null else AppLabel(
                packageName = pkg,
                label = obj.optString("l"),
                versionCode = obj.optLong("v"),
                isSystem = obj.optInt("s") == 1,
                iconBase64 = obj.optString("i"),
            )
        }.getOrNull()
    }

    fun inputMethodPackages(): Set<String> = shell("ime list -a").lineSequence()
        .mapNotNull { Regex("([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)/").find(it)?.groupValues?.getOrNull(1) }.toSet()

    /* removed APK pull workflow
    */
    fun disabledPackages(): List<String> = shell("pm list packages -d").lineSequence()
        .map { it.trim().removePrefix("package:") }.filter { it.matches(PACKAGE_PATTERN) }.toList()

    fun launchPackage(packageName: String) {
        val safe = safePackage(packageName)
        shell("monkey -p $safe -c android.intent.category.LAUNCHER 1")
    }

    /** 把橙龙输入法设为默认，并回读电视的默认输入法确认是否真的生效。 */
    fun enableIme(): String {
        log("· 正在把橙龙输入法设为默认输入法")
        // TCL 的系统只认短格式 .IMEService，全名会报 Unknown input method；两种都试。
        val components = listOf(
            "com.android.tvremoteime/.IMEService",
            "com.android.tvremoteime/com.android.tvremoteime.IMEService",
        )
        var lastError = ""
        for (component in components) {
            val enabled = runCatching { shell("ime enable $component") }.getOrDefault("")
            val applied = runCatching { shell("ime set $component") }.getOrDefault("")
            val current = runCatching { shell("settings get secure default_input_method").trim() }.getOrDefault("")
            if (current.contains("com.android.tvremoteime")) return "✓ 默认输入法已设为橙龙输入法"
            lastError = applied.ifBlank { enabled }.trim()
        }
        val current = runCatching { shell("settings get secure default_input_method").trim() }.getOrDefault("")
        return "✗ 没设上：${lastError.take(80).ifBlank { "电视当前的默认输入法是 ${current.ifBlank { "未知" }}" }}"
    }

    fun setOrchardHome(packageName: String = "app.orchard.tv", activity: String = "app.orchard.tv.MainActivity") {
        val component = "$packageName/$activity"
        // 先把原厂桌面记下来：万一之后原厂桌面被停用，query-activities 就查不到它了，
        // 「恢复电视原样」还得靠这条记录把电视救回来。
        runCatching {
            val previous = currentHomeComponent()
            if (previous.isNotBlank() && !previous.startsWith("app.orchard.tv/") && !previous.startsWith("app.chenglong.tv/") && !previous.startsWith("com.ts.launcher/")) {
                context.getSharedPreferences("manager_prefs", Context.MODE_PRIVATE)
                    .edit().putString("original_home", previous).apply()
            }
        }
        // Android 5.1（SDK<23）没有 cmd package set-home-activity，也没有 pm set-home-activity；
        // 只能打开系统「主屏幕」设置页，让用户用遥控器选。
        if (deviceSdk in 1..22) {
            log("· 这台是老 Android（SDK $deviceSdk），没有设默认桌面的命令，打开系统主屏幕设置页：请用遥控器选「$packageName」并点「始终」")
            runCatching { shell("am start -a android.settings.HOME_SETTINGS") }
            return
        }
        // Android 6+ 才有 cmd package set-home-activity。
        val output = runCatching { shell("cmd package set-home-activity --user 0 $component") }.getOrElse { "" }
        val home = runCatching { currentHomeComponent() }.getOrDefault("")
        if (!home.startsWith("$packageName/")) {
            log("· 设默认桌面的命令没生效：${output.trim().take(100).ifBlank { "电视没有返回原因" }}")
        }
    }

    /** 读电视上某个文件的 md5（toybox/busybox 都有 md5sum）；读不到返回 null。 */
    fun md5Of(remotePath: String): String? {
        val out = runCatching { shell("md5sum $remotePath 2>/dev/null", PROBE_TIMEOUT_MS) }.getOrDefault("")
        return Regex("([0-9a-fA-F]{32})").find(out)?.groupValues?.getOrNull(1)?.lowercase()
    }

    /**
     * 在电视上拉起系统安装器（自动装不上时的兜底）。
     * 输入法和桌面都走这里：包已经在 /sdcard、chmod 644 过，这里只负责把安装器界面拉起来。
     * 顺序固定：恢复安装器 → 校验已启用 → 确认文件可读 → 拉安装器。
     * 返回是否真打开了安装器界面，am start 输出和前台组件都原样写日志。
     */
    fun openInstaller(apkPath: String): Boolean {
        val uri = "file://$apkPath"
        val name = apkPath.substringAfterLast('/')

        fun inEnabledList(): Boolean = runCatching {
            shell("pm list packages -e 2>/dev/null | grep packageinstaller").trim().isNotBlank()
        }.getOrDefault(false)
        fun inDisabledList(): Boolean = runCatching {
            shell("pm list packages -d 2>/dev/null | grep packageinstaller").trim().isNotBlank()
        }.getOrDefault(false)

        // ① 安装器必须是启用状态。TCL 装包时会临时禁用系统安装器，pm enable 有延迟，
        //    在禁用窗口期里 am start 会「静默不弹」——输入法能弹、桌面弹不出来就是这个差异。
        if (!inEnabledList() || inDisabledList()) {
            log("· 安装器状态：disabled（先启用再拉）")
            runCatching { shell("pm enable com.android.packageinstaller 2>&1") }
            if (inDisabledList()) runCatching { shell("pm enable --user 0 com.android.packageinstaller 2>&1") }
            Thread.sleep(500) // 启用有延迟，立刻拉拉不起来
            val ok = inEnabledList() && !inDisabledList()
            log(if (ok) "· 安装器状态：enabled（已重新启用并回查）" else "· 安装器状态：还是 disabled，安装器可能弹不出来")
        } else {
            log("· 安装器状态：enabled")
        }

        // ② 确认电视真能读到这个包（属主/权限不对时安装器「静默不弹」）。
        runCatching { shell("chmod 644 $apkPath 2>&1") }
        val ls = runCatching { shell("ls -l $apkPath 2>&1").trim() }.getOrDefault("")
        log("· 安装包：${ls.ifBlank { "ls -l 没输出，可能文件不在" }}")
        if (ls.contains("No such file", true)) {
            log("✗ 电视上找不到 $apkPath，先把包装上去再拉安装器")
            return false
        }

        fun frontNow(): String = runCatching { resumedActivity() }.getOrDefault("")
        fun isInstaller(fg: String): Boolean {
            val lower = fg.lowercase()
            return lower.contains("install") || lower.contains("packageinstaller") || lower.contains("packages")
        }
        fun reportFront(fg: String) = log("· 前台 2 秒后：${fg.ifBlank { "读不到" }}")
        // am start 明确报错才算「没拉起来」；空输出也当已发起（宁可判成功，也不重复弹窗）。
        fun startedOk(out: String): Boolean = out.isBlank() ||
            !(out.contains("Error", true) || out.contains("does not exist", true) ||
                out.contains("unable to resolve", true) || out.contains("Activity class", true))

        // 已经发起过一次安装器界面就不再发起第二次：前台判定词不匹配会误判「没打开」，
        // 这时候再拉一遍就会弹两次安装窗。只有 am start 明确报错才允许换一种方式重试。
        var launched = false

        // ③ 先解析这台电视实际用哪个组件处理 APK（TCL 有自己的安装器
        //    com.tcl.packageinstaller.service.renew），解析到就按组件拉一次，别写死包名。
        val resolvedOut = runCatching {
            shell("cmd package resolve-activity --brief -a android.intent.action.VIEW -d $uri -t application/vnd.android.package-archive 2>&1").trim()
        }.getOrDefault("")
        val resolved = resolvedOut.lineSequence().map { it.trim() }
            .lastOrNull { it.contains('/') && it.substringBefore('/').matches(PACKAGE_PATTERN) }
        if (resolved != null) {
            log("· 安装器组件：$resolved")
            val out = runCatching {
                shell("am start --user 0 -n $resolved -a android.intent.action.VIEW -d $uri -t application/vnd.android.package-archive 2>&1").trim()
            }.getOrDefault("")
            log("· 安装器启动输出：${out.take(200).ifBlank { "无输出" }}")
            if (startedOk(out)) launched = true
            Thread.sleep(2000)
            val fg = frontNow()
            reportFront(fg)
            if (isInstaller(fg)) return true
        } else {
            log("· 没解析出安装器组件：${resolvedOut.take(120).ifBlank { "无输出" }}")
        }

        // ④ 通用 VIEW（最简形式，不加 --activity-clear-top / -f，TCL 安装器对这两个参数不响应）。
        //    只有还没发起过、或上一步明确报错时才发。
        if (!launched) {
            val out = runCatching { shell("am start --user 0 -a android.intent.action.VIEW -d $uri -t application/vnd.android.package-archive 2>&1").trim() }.getOrDefault("")
            log("· 安装器启动输出：${out.take(200).ifBlank { "无输出" }}")
            if (startedOk(out)) launched = true
            Thread.sleep(2000)
            val fg = frontNow()
            reportFront(fg)
            if (isInstaller(fg)) return true
            // am 这条脚本入口被固件拦时，换底层 cmd activity 再试一次（只有 am 明确报错才走到这）。
            if (!launched) {
                val outCmd = runCatching { shell("cmd activity start-activity --user 0 -a android.intent.action.VIEW -d $uri -t application/vnd.android.package-archive 2>&1").trim() }.getOrDefault("")
                log("· cmd activity 启动输出：${outCmd.take(200).ifBlank { "无输出" }}")
                if (startedOk(outCmd)) launched = true
                Thread.sleep(2000)
                val fgCmd = frontNow()
                reportFront(fgCmd)
                if (isInstaller(fgCmd)) return true
            }
        }

        // ⑤ 老路子 INSTALL_PACKAGE：只在前面的 am start 明确报错（确定没弹出来）时才试，避免弹两遍。
        if (!launched) {
            val out = runCatching { shell("am start --user 0 -a android.intent.action.INSTALL_PACKAGE -d $uri 2>&1").trim() }.getOrDefault("")
            log("· 拉安装器（INSTALL_PACKAGE）：${out.take(200).ifBlank { "无输出" }}")
            if (startedOk(out)) launched = true
            Thread.sleep(2000)
            val fg = frontNow()
            reportFront(fg)
            if (isInstaller(fg)) return true
        } else {
            log("· 已经拉过一次安装器，不再重复弹窗（前台不是安装器可能只是判定词不匹配）")
        }

        // ⑥ 最后试一次进程内安装（Android 9+ 才有 cmd package）。
        val out4 = runCatching { shell("cmd package install -r $apkPath 2>&1", INSTALL_TIMEOUT_MS).trim() }.getOrDefault("")
        log("· cmd package install：${out4.take(160).ifBlank { "无输出" }}")
        if (out4.contains("Success", true)) return true

        log("✗ 打不开电视安装器：这台固件不接手机发起的安装请求；安装包在 Download/$name，可在电视文件管理里打开，或用电视上的橙龙桌面「传送文件」发一次")
        return false
    }

    fun restoreHome(component: String): String {
        val safe = component.trim()
        if (!safe.contains('/') || !safe.substringBefore('/').matches(PACKAGE_PATTERN)) throw AdbException("未读到有效的原厂桌面组件")
        // Android 5.1（SDK<23）没有 cmd package set-home-activity；打开系统「主屏幕」设置页让用户选，不假装设置成功。
        if (deviceSdk in 1..22) {
            log("· 这台是老 Android（SDK $deviceSdk），没有设默认桌面的命令：请在弹出的系统页里选「主页替身」")
            runCatching { shell("am start -a android.settings.HOME_SETTINGS") }
            return ""
        }
        return shell("cmd package set-home-activity --user 0 $safe")
    }

    fun setPackageEnabled(packageName: String, enabled: Boolean): String = shell(if (enabled) "pm enable ${safePackage(packageName)}" else "pm disable-user --user 0 ${safePackage(packageName)}")

    fun currentHomeComponent(): String {
        // 连接阶段要快：TCL 等固件不支持 resolve-activity，每条变体都返回一大段 usage，
        // 以前连试 5 条各等 1 秒多、白烧 6 秒才放弃。这里只试最有代表性的 2 条，
        // 都不认就直接走下面的 dumpsys 兜底，不再逐条试错。
        val commands = listOf(
            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME -c android.intent.category.DEFAULT",
            "pm resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
        )
        for (command in commands) {
            val output = runCatching { shell(command) }.getOrDefault("")
            val hit = output.lineSequence().map { it.trim() }
                .firstOrNull { it.contains('/') && it.substringBefore('/').matches(PACKAGE_PATTERN) }
            if (!hit.isNullOrBlank()) return hit
        }
        val dump = runCatching {
            shell("dumpsys activity activities 2>/dev/null | grep -m1 -E 'mHomeActivity|mCurrentHome|HomeActivity'")
        }.getOrDefault("")
        return Regex("([A-Za-z0-9_.]+/[A-Za-z0-9_.]+)").find(dump)?.value
            ?.takeIf { it.substringBefore('/').matches(PACKAGE_PATTERN) }
            .orEmpty()
    }

    fun rawShell(command: String): String = shell(command)

    private fun safePackage(packageName: String): String {
        if (!packageName.matches(PACKAGE_PATTERN)) throw AdbException("无效的包名：$packageName")
        return packageName
    }

    fun readDeviceInfo(): DeviceInfo {
        log("读取设备信息：系统属性")
        val props = parseProperties(shell("getprop"))
        val abiList = listOfNotNull(
            props["ro.product.cpu.abilist"],
            props["ro.product.cpu.abi"],
            props["ro.product.cpu.abi2"],
        ).joinToString(",")
        val abi = abiList.split(',').map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: "未知"
        log("读取当前 HOME 桌面")
        val launcherOutput = runCatching {
            shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
        }.getOrElse {
            shell("pm resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
        }
        val component = launcherOutput.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.contains('/') && !it.startsWith("priority", true) }
            .orEmpty()
        val launcherPackage = component.substringBefore('/').takeIf { it.isNotBlank() } ?: "未知"
        val launcher = when (launcherPackage) {
            "app.orchard.tv" -> "橙龙桌面"
            "未知" -> "未知"
            else -> "原厂桌面"
        }
        val deviceCode = props["ro.product.device"].orEmpty().trim()
        val genericModels = setOf("smart tv", "smarttv", "android tv", "google tv", "googletv", "tv", "未知")
        val modelName = listOf(
            "ro.product.marketname", "ro.product.vendor.marketname", "ro.product.model", "ro.product.vendor.model", "ro.product.name",
        ).firstNotNullOfOrNull { key -> props[key]?.trim()?.takeIf { it.isNotEmpty() && it.lowercase() !in genericModels } }.orEmpty()
        deviceKey = listOf(deviceCode, modelName).firstOrNull { it.isNotBlank() && it != "未知" }?.let {
            it.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        } ?: host
        deviceSdk = props["ro.build.version.sdk"]?.toIntOrNull() ?: 0
        return DeviceInfo(
            model = modelName.ifBlank { deviceCode }.ifBlank { "未知" },
            deviceCode = deviceCode,
            brand = props["ro.product.brand"].orEmpty().ifBlank { "未知" },
            androidVersion = props["ro.build.version.release"].orEmpty().ifBlank { "未知" },
            sdk = props["ro.build.version.sdk"]?.toIntOrNull() ?: 0,
            abi = abi,
            ip = host,
            launcher = launcher,
            launcherPackage = launcherPackage,
            availableBytes = run {
                log("读取 /data 可用存储")
                parseAvailableBytes(shell("df -k /data"))
            },
        )
    }

    internal val appContext: Context get() = context

    override fun close() {
        stopKeepAlive()
        runCatching { socket.close() }
    }

    private fun isHeartbeat(command: String): Boolean = command == "echo __ka__"

    /**
     * 启动空闲保活。adbd 会清理长时间没有流量的会话（表现为连上后几十秒突然全命令超时），
     * 空闲超过 3 秒就发一条 echo 保住会话；有真实命令时不打扰。命令走 commandLock，
     * 所以正在装包/推送时心跳会排队，不会和真实操作抢通道。
     */
    fun startKeepAlive() {
        if (keepAlive != null) return
        keepAliveStop = false
        lastCommandAt = System.currentTimeMillis()
        val thread = Thread {
            while (!keepAliveStop) {
                try {
                    Thread.sleep(2_000)
                    if (keepAliveStop) break
                    if (System.currentTimeMillis() - lastCommandAt >= 3_000 && linkAlive()) {
                        runCatching { shell("echo __ka__", 5_000) }
                    }
                } catch (_: InterruptedException) { break }
                catch (_: Throwable) { /* 心跳失败不影响主流程，下轮再试 */ }
            }
        }.apply { isDaemon = true; name = "adb-keepalive" }
        keepAlive = thread
        thread.start()
    }

    private fun stopKeepAlive() {
        keepAliveStop = true
        runCatching { keepAlive?.interrupt() }
        keepAlive = null
    }

    private fun authenticate() {
        val keys = AdbKeyStore(context, ::log)
        var signatureSent = false
        var publicKeySent = false
        var tokenCount = 0
        var publicKeyCount = 0
        val startedAt = System.nanoTime()
        fun authState(): String = "耗时 ${(System.nanoTime() - startedAt) / 1_000_000}ms，AUTH_TOKEN=${tokenCount}次，签名=${if (signatureSent) 1 else 0}次，公钥=${publicKeyCount}次"
        log("ADB 握手中，等待电视回应（先等 ${HANDSHAKE_TIMEOUT_MS / 1000} 秒，之后 90 秒）")
        try {
            var firstFrame = true
            while (true) {
                // 第一帧只需 10 秒：盒子的 adbd 同一时间只服务一个客户端，被占用时根本不回包。
                socket.soTimeout = if (firstFrame) HANDSHAKE_TIMEOUT_MS else AUTH_TIMEOUT_MS
                val frame = readFrame()
                firstFrame = false
                log("收到 ADB ${frameName(frame.command)}（arg0=${frame.arg0}, arg1=${frame.arg1}, payload=${frame.payload.size}B）")
                when (frame.command) {
                    CNXN -> {
                        maxData = frame.arg1.coerceIn(1024, 1024 * 1024)
                        socket.soTimeout = IO_TIMEOUT_MS
                        log("ADB 握手完成，最大包 ${maxData}B（${authState()}）")
                        return
                    }
                    AUTH -> when (frame.arg0) {
                        AUTH_TOKEN -> {
                            // 无线调试（TLS）端口的授权只认配对结果，不走 USB 调试那套"签名/弹窗允许"，
                            // 所以这里直接给结论，别让用户白等 90 秒。
                            if (tls) throw AdbException("这台电视还不认识这台手机：请先用「配对」完成无线调试配对")
                            tokenCount++
                            if (tokenCount > MAX_AUTH_TOKENS) throw AdbException("电视重复要求 AUTH 鉴权（${tokenCount} 次），已停止重试")
                            if (!signatureSent) {
                                log("收到 AUTH_TOKEN，发送 RSA 签名（${frame.payload.size}B token）")
                                sendFrame(AUTH, AUTH_SIGNATURE, 0, keys.sign(frame.payload))
                                signatureSent = true
                            } else {
                                log(if (publicKeySent) "再次收到 AUTH_TOKEN，重发本机公钥；请在电视授权对话框中点「允许」" else "签名未获接受，发送本机公钥；请在电视授权对话框中点「允许」")
                                // adbd 要求 AUTH_RSAPUBLICKEY 的 payload 必须是 \0 结尾的字符串，否则直接丢弃。
                                val keyBytes = keys.publicKeyText().toByteArray(Charsets.US_ASCII) + 0.toByte()
                                sendFrame(AUTH, AUTH_RSAPUBLICKEY, 0, keyBytes)
                                publicKeySent = true
                                publicKeyCount++
                            }
                            log("ADB 认证进度（${authState()}）")
                        }
                        else -> throw AdbException("ADB 返回未知 AUTH 类型：${frame.arg0}")
                    }
                    FAIL -> throw AdbException("ADB 连接被电视拒绝：${frame.payload.toString(Charsets.UTF_8)}")
                    else -> {
                        // 无线调试端口说的是 TLS，不是裸 ADB：看到这种非 ADB 的字节就直接给结论。
                        val raw = (frame.command shr 24) and 0xff
                        if (raw == 0x16 || raw == 0x53 || raw == 0x15) {
                            throw AdbException("这个端口是「无线调试」的加密通道，不能直连 ADB：请在电视上打开「使用配对码配对设备」，拿到 6 位配对码后用 App 里的「配对」入口")
                        }
                        throw AdbException("ADB 握手收到未知帧：${frameName(frame.command)}（端口可能不是 ADB 调试端口）")
                    }
                }
            }
        } catch (error: java.net.SocketTimeoutException) {
            if (tokenCount == 0 && !signatureSent && !publicKeySent) {
                log("ADB 握手超时：发出 CNXN 后没有收到任何帧（${authState()}）")
                throw AdbException(
                    "电视没有回应 ADB 握手：要么 adbd 服务正在重启，要么已被别的调试连接占用（同一时间只服务一个客户端）",
                    error,
                    AdbException.Stage.HANDSHAKE,
                )
            }
            val state = when {
                publicKeySent -> "公钥已发送，等待电视确认授权"
                signatureSent -> "签名已发送，尚未收到设备确认"
                else -> "尚未收到 AUTH_TOKEN"
            }
            log("AUTH 超时：$state（${authState()}）")
            throw AdbException(
                "ADB 鉴权超时：$state。首次连接请在电视上允许 USB 调试；若已点允许仍超时，请检查电视端是否接受了本机密钥",
                error,
                AdbException.Stage.AUTH,
            )
        } catch (error: AdbException) {
            log("ADB 鉴权失败（${authState()}，异常=${error.javaClass.simpleName}，底层=${error.cause?.javaClass?.simpleName ?: "无"}）：${error.message}")
            throw error
        } catch (error: Exception) {
            log("ADB 鉴权异常（${authState()}，异常=${error.javaClass.simpleName}）：${error.message}")
            throw error
        }
    }

    /** Reads the transport once and routes every channel frame by its local ID in arg1. */
    private fun readChannelFrame(localId: Int): Frame = synchronized(channelLock) {
        val queued = channelQueues[localId]
        if (queued != null && queued.isNotEmpty()) return@synchronized queued.removeFirst()

        while (true) {
            val frame = readFrame()
            val targetLocalId = frame.arg1
            if (targetLocalId == localId) return@synchronized frame
            if (targetLocalId <= 0) {
                log("丢弃无效通道帧 ${frameName(frame.command)} localId=$targetLocalId")
                continue
            }
            val queue = channelQueues.getOrPut(targetLocalId) { ArrayDeque() }
            if (queue.size >= MAX_QUEUED_FRAMES_PER_CHANNEL) {
                throw AdbException("ADB 通道 $targetLocalId 的待处理帧过多")
            }
            queue.addLast(frame)
        }
        throw AdbException("ADB 通道 $localId 读取意外结束")
    }

    private fun sendFrame(command: Int, arg0: Int, arg1: Int, payload: ByteArray) {
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(payload.size)
        header.putInt(payload.sumOf { it.toInt() and 0xff })
        header.putInt(command xor -1)
        // 电视那边断了调试连接（休眠、被别的 adb 顶掉）时这里会抛 IOException；
        // 以前它直接冒到协程里把 App 崩了（SocketException: Software caused connection abort），
        // 现在统一转成我们自己的错误，让界面提示「重新连接」。
        try {
            output.write(header.array())
            output.write(payload)
            output.flush()
        } catch (error: IOException) {
            close()
            throw AdbException(DISCONNECTED_MESSAGE, error)
        }
    }

    private fun readFrame(): Frame {
        val header = ByteArray(24)
        readFully(header)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val length = buffer.int
        val checksum = buffer.int
        val magic = buffer.int
        if (magic != (command xor -1) || length < 0 || length > 1024 * 1024 * 16) {
            throw AdbException("ADB 响应头无效")
        }
        val payload = ByteArray(length)
        readFully(payload)
        if (payload.sumOf { it.toInt() and 0xff } != checksum) throw AdbException("ADB 响应校验失败")
        return Frame(command, arg0, arg1, payload)
    }

    private fun readFully(target: ByteArray) {
        var offset = 0
        try {
            while (offset < target.size) {
                val count = input.read(target, offset, target.size - offset)
                if (count < 0) throw EOFException("ADB 连接已断开")
                offset += count
            }
        } catch (error: java.net.SocketTimeoutException) {
            // 读超时不算断连：握手/命令超时各自有专门的提示，别被吞掉。
            throw error
        } catch (error: IOException) {
            close()
            throw AdbException(DISCONNECTED_MESSAGE, error)
        }
    }

    private fun checkConnected() {
        if (!linkAlive()) throw AdbException("ADB 尚未连接")
    }

    /** socket 还能发命令吗（握手过的连接才算活着）。 */
    private fun linkAlive(): Boolean = runCatching { socket.isConnected && !socket.isClosed }.getOrDefault(false)

    /** 这次失败是不是「电视把调试连接掐了」或「连接早已关闭」。 */
    private fun isLinkLost(error: Throwable): Boolean {
        if (error !is AdbException) return false
        val text = error.message.orEmpty()
        if (text == DISCONNECTED_MESSAGE || text == "ADB 尚未连接") return true
        // 推送/流式通道断开时抛的是「连接已断开：xxx」，不是上面那句原文，也得算断线。
        if (text.startsWith("连接已断开")) return true
        if (text.contains("Broken pipe", true) ||
            text.contains("Connection reset", true) ||
            text.contains("Socket closed", true) ||
            text.contains("Stream closed", true)
        ) return true
        val cause = error.cause
        return cause is java.io.EOFException || cause is java.net.SocketException
    }

    /**
     * 断线后能不能原样重放。装包类命令不能：
     * pm install / cmd package install 可能已经落地，重放会再装一遍；
     * install-create / install-write / install-commit 重放会撞已有会话，甚至把半个包写进同一次提交。
     * 其余查询、settings、appops、chmod 这类重放无副作用，继续保留重试能力。
     */
    private val replayUnsafeCommand = Regex(
        "(?:^|[\\s;&|])(?:pm\\s+install(?!-)|pm\\s+uninstall|cmd\\s+package\\s+(?:install|uninstall)|pm\\s+install-(?:create|write|commit))",
        RegexOption.IGNORE_CASE,
    )

    private fun isSafeToReplay(command: String): Boolean = !replayUnsafeCommand.containsMatchIn(command)

    /**
     * 同一台电视、同一个端口，用同一把密钥重新握手一次。
     * 断线后 adbd 那边通常已经把旧会话回收，重连就通；不通也别无限重试。
     * 新连接等于新会话：通道判死计数和能力探测缓存要清掉，别把旧连接的黑名单带过来。
     */
    private fun repairLink(): Boolean {
        if (linkRepairs >= MAX_LINK_REPAIRS) {
            // 达到上限后每条失败命令都会走到这里，以前每条都刷一句、刷几十行。
            // 只提示一次，后续静默失败。
            if (!repairExhaustedLogged) {
                repairExhaustedLogged = true
                log("· 这台电视一直断，本次不再自动重连（已重连 $linkRepairs 次）：到电视上把「USB 调试」关掉再打开，然后手动重连")
            }
            return false
        }
        linkRepairs++
        log("· 连接断了，正在重连电视…（第 $linkRepairs 次）")
        return runCatching {
            runCatching { socket.close() }
            socket = newSocket()
            sessionDeadCount.clear()
            execProbeResult = null
            connect()
            log("✓ 已重连，继续操作")
            true
        }.getOrElse { error ->
            log("✗ 重连失败：${error.message ?: error.javaClass.simpleName}")
            false
        }
    }

    internal fun log(message: String) = onLog(message)

    /** 阻塞网络入口的主线程检查：调试期把主线程调网络暴露成 warn（生产不崩），帮定位 NetworkOnMainThreadException。 */
    private fun warnIfMainThread(what: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            android.util.Log.w("AdbClient", "在主线程调用 $what（网络/阻塞操作），应切到 Dispatchers.IO")
        }
    }

    private fun frameName(command: Int): String = when (command) {
        CNXN -> "CNXN"
        AUTH -> "AUTH"
        OPEN -> "OPEN"
        OKAY -> "OKAY"
        WRTE -> "WRTE"
        CLSE -> "CLSE"
        FAIL -> "FAIL"
        else -> "0x${command.toString(16)}"
    }

    private class ByteArrayOutput {
        private var data = ByteArray(0)
        fun write(value: ByteArray) { data += value }
        fun toStringUtf8(): String = data.toString(Charsets.UTF_8)
        fun toByteArray(): ByteArray = data.copyOf()
    }

    companion object {
        /** 橙龙桌面的包名，按优先级排：新版 S/G 共用 app.chenglong.tv，旧版 app.orchard.tv 兼容。 */
        val DESKTOP_PACKAGES = listOf("app.chenglong.tv", "app.orchard.tv")

    /** Lite 桌面：新版 app.chenglong.tv.lite，旧版 app.orchard.tv.lite（老电视上装的是这个，必须一起认）。 */
    val LITE_PACKAGES = listOf("app.chenglong.tv.lite", "app.orchard.tv.lite")

        private const val CONNECT_TIMEOUT_MS = 5_000
        /** 端口没监听时的重试次数与间隔：整体约 2 秒，和同类工具等 adbd 起来的时间同量级。 */
        private const val TCP_ATTEMPTS = 4
        private const val TCP_RETRY_DELAY_MS = 600L
        /** 端口通了但没回应（adbd 正在重启）时，重新握手前等多久。 */
        private const val HANDSHAKE_RETRY_DELAY_MS = 1_500L
        private const val IO_TIMEOUT_MS = 15_000
        /** 装包类命令断线未重放时，告诉用户该去哪儿核对结果。 */
        const val REPLAY_UNSAFE_HINT = "包在不在用 pm path 看，装上的版本用 dumpsys package 看"
        /** 装包/卸包这种重命令单独放宽，慢电视上 pm install 跑三十秒很常见。 */
        const val INSTALL_TIMEOUT_MS = 180_000
        /** 只是探测，给不起眼的慢电视一点余量。 */
        const val PROBE_TIMEOUT_MS = 30_000
        /** 每片写入的超时（base64/八进制每片一条 shell），写不进去就换片/换路，别用 30 秒拖死体检。 */
        private const val WRITE_TIMEOUT_MS = 10_000
        /** 八进制只给小文件用：超过 1MB 直接跳过（2KB 一片 + 10 分钟上限跑不完 4MB）。 */
        private const val OCTAL_MAX_BYTES = 1024 * 1024
        /** sync 直推：5 秒没进展就判死换路。 */
        private const val SYNC_PROGRESS_TIMEOUT_MS = 5_000

        /** sync 的 SEND（建文件）阶段单独超时：有的电视根本不回，别占满总超时。 */
        private const val SYNC_SEND_TIMEOUT_MS = 25_000
        /** 发完 DONE 之后等电视收尾：老电视落盘慢，给 60 秒。 */
        private const val SYNC_DONE_TIMEOUT_MS = 60_000
        /** 批量发 DATA 时每 512KB 做一次非阻塞回复检查。 */
        private const val SYNC_CHECK_BYTES = 512 * 1024
        /** exec 裸管道总时长上限。 */
        private const val EXEC_TOTAL_LIMIT_MS = 120_000
        /** exec 通道只给小文件用：超过 4MB 没流控会丢数据（5.1.1/Android 9 都验证过）。 */
        private const val EXEC_MAX_BYTES = 4 * 1024 * 1024
        /** exec 每发一块后等 adbd OKAY 的超时。 */
        private const val EXEC_ACK_TIMEOUT_MS = 5_000
        /** base64 分段总时长上限（每片一条 shell，慢电视给足时间）。 */
        private const val BASE64_TOTAL_LIMIT_MS = 300_000
        /** 电视自取：等电视连上来 / 传输 / 命令返回的窗口。 */
        private const val PULL_TIMEOUT_MS = 60_000
        /** 八进制保底总时长上限（2KB 一片，最慢，给足时间）。 */
        private const val OCTAL_TOTAL_LIMIT_MS = 600_000
        /** 发完 CNXN 后等电视第一帧的时间：adbd 被别的客户端占用时永远没有这一帧。 */
        private const val HANDSHAKE_TIMEOUT_MS = 10_000
        private const val AUTH_TIMEOUT_MS = 90_000
        private const val SLOW_SHELL_MS = 600L
        private const val CNXN = 0x4e584e43
        private const val AUTH = 0x48545541
        private const val OPEN = 0x4e45504f
        private const val OKAY = 0x59414b4f
        private const val WRTE = 0x45545257
        private const val CLSE = 0x45534c43
        private const val FAIL = 0x4c494146
        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_RSAPUBLICKEY = 3
        private const val MAX_AUTH_TOKENS = 8
        private const val MAX_QUEUED_FRAMES_PER_CHANNEL = 256
        private val PACKAGE_PATTERN = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

        /** 配对要用同一把 ADB 密钥：返回私钥和它的 SubjectPublicKeyInfo（DER），用于自签证书。 */
        fun keyMaterial(context: Context): Pair<java.security.PrivateKey, ByteArray> {
            val store = AdbKeyStore(context, {})
            val spec = java.security.spec.RSAPublicKeySpec(store.modulusValue(), BigInteger.valueOf(65537))
            val publicKey = KeyFactory.getInstance("RSA").generatePublic(spec)
            return store.privateKeyValue() to publicKey.encoded
        }

        fun open(context: Context, host: String, port: Int = 5555, onLog: AdbLogCallback = {}, tls: Boolean = false): AdbClient {
            // 有些固件的调试端口不是 5555，主端口连不上时再探几个常见端口；
            // 一旦是「协议/授权」类失败就不再换端口，那种情况换端口只会让人更糊涂。
            val candidates = if (tls) listOf(port) else listOf(port, 5556, 5557, 5558).distinct()
            var last: AdbException? = null
            for (candidate in candidates) {
                // 刚把 ADB 开关打开时，adbd 往往还没把端口监听起来——粉丝说「重启一下才能连」就是这么回事。
                // 同类工具（应用管家）的做法是等 2 秒左右轮询重连；这里只在「TCP 都没通」时照做，
                // 已经发出 CNXN 或公钥的失败不重放，免得反复打断电视上那次授权等待。
                val portAttempts = if (tls) 1 else TCP_ATTEMPTS
                var handshakeRetried = false
                var attempt = 0
                while (attempt < portAttempts) {
                    attempt++
                    val client = AdbClient(context.applicationContext, host.trim(), candidate, onLog, tls)
                    try {
                        client.connect()
                        if (candidate != port) onLog("· 换到 $candidate 端口连上了")
                        return client
                    } catch (error: AdbException) {
                        last = error
                        val why = error.message.orEmpty()
                        val portIsRight = why.contains("加密通道") || why.contains("鉴权") || why.contains("允许") ||
                            why.contains("配对")
                        if (portIsRight) throw error
                        if (error.stage == AdbException.Stage.TCP && isPortNotListening(error) && attempt < portAttempts) {
                            onLog("· $candidate 端口还没监听，${TCP_RETRY_DELAY_MS}ms 后再试（第 ${attempt + 1}/$portAttempts 次）")
                            Thread.sleep(TCP_RETRY_DELAY_MS)
                            continue
                        }
                        // 端口通了但没有一帧回应：adbd 可能正在重启，给它一次重新握手的机会。
                        if (error.stage == AdbException.Stage.HANDSHAKE && !handshakeRetried) {
                            handshakeRetried = true
                            onLog("· 握手没回应，可能 adbd 正在重启：${HANDSHAKE_RETRY_DELAY_MS}ms 后再试一次")
                            Thread.sleep(HANDSHAKE_RETRY_DELAY_MS)
                            continue
                        }
                        if (candidate != candidates.last()) onLog("· $candidate 端口没连上：${why.take(70)}，换下一个端口")
                        break
                    }
                }
            }
            throw last ?: AdbException("连接 ADB 失败：电视没有应答")
        }

        /** 端口是不是「没在监听」：只有 Connection refused 算服务没起来，超时不算（那多半是网络不通）。 */
        private fun isPortNotListening(error: AdbException): Boolean {
            var cause: Throwable? = error
            while (cause != null) {
                if (cause is java.net.ConnectException) return true
                cause = cause.cause
            }
            return false
        }

        private fun parseProperties(raw: String): Map<String, String> = raw.lineSequence()
            .mapNotNull { line ->
                val start = line.indexOf('[')
                val middle = line.indexOf("]: [")
                if (start < 0 || middle <= start) null
                else line.substring(start + 1, middle) to line.substring(middle + 4).removeSuffix("]")
            }
            .toMap()

        private fun parseAvailableBytes(raw: String): Long? = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("Filesystem", true) }
            .mapNotNull { line ->
                val fields = line.split(Regex("\\s+")).filter { it.isNotBlank() }
                fields.getOrNull(3)?.toLongOrNull()?.times(1024)
            }
            .firstOrNull()

        private fun putSyncHeader(target: ByteArray, command: String, value: Int) {
            command.toByteArray(Charsets.US_ASCII).copyInto(target, 0)
            ByteBuffer.wrap(target, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(value)
        }
    }
}

private class AdbKeyStore(
    private val context: Context,
    private val onLog: AdbLogCallback,
) {
    private val preferences = context.getSharedPreferences("adb_keys", Context.MODE_PRIVATE)
    private val privateKey: PrivateKey
    private val modulus: BigInteger
    private val exponent: BigInteger

    init {
        var stored = preferences.getString("private", null)
        var loaded: Triple<PrivateKey, BigInteger, BigInteger>? = if (stored == null) null else parseStored(stored)
        if (loaded == null) {
            if (stored != null) onLog("· 保存的密钥用不了，重新生成一把（需要在电视上重新点允许）")
            else onLog("生成新的 RSA-2048 ADB 密钥（首次连接）")
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            loaded = Triple(pair.private, (pair.public as RSAPublicKey).modulus, (pair.public as RSAPublicKey).publicExponent)
            preferences.edit()
                .putString("private", Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP))
                .apply()
        } else {
            onLog("复用已保存的 ADB 密钥")
        }
        privateKey = loaded.first
        modulus = loaded.second
        exponent = loaded.third
    }

    /** 依次尝试 CRT 参数、RSAKey 接口、PKCS#8 解析；全都不行返回 null，由调用方重新生成密钥。 */
    private fun parseStored(stored: String): Triple<PrivateKey, BigInteger, BigInteger>? = runCatching {
        val encoded = Base64.decode(stored, Base64.DEFAULT)
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(encoded))
        (key as? RSAPrivateCrtKey)?.let { return@runCatching Triple(key, it.modulus, it.publicExponent) }
        // Android 14+ 的 Conscrypt 密钥是 OpenSSLRSAPrivateKey，不实现 RSAPrivateCrtKey
        val fromInterface = (key as? java.security.interfaces.RSAKey)?.modulus
        val parsed = readRsaPublicParts(encoded)
        val modulusValue = fromInterface ?: parsed?.first ?: return@runCatching null
        val exponentValue = parsed?.second ?: BigInteger.valueOf(65537)
        onLog("· 密钥不是 CRT 格式，已从密钥本身取出公钥参数")
        Triple(key, modulusValue, exponentValue)
    }.getOrNull()

    /** 从 PKCS#8 里取出 RSAPrivateKey 的 modulus 和 publicExponent，不依赖 RSAPrivateCrtKey。 */
    private fun readRsaPublicParts(pkcs8: ByteArray): Pair<BigInteger, BigInteger>? = runCatching {
        var pos = 0
        fun readLength(bytes: ByteArray, at: IntArray): Int {
            var len = bytes[at[0]++].toInt() and 0xff
            if (len and 0x80 != 0) {
                var count = len and 0x7f
                len = 0
                while (count-- > 0) len = (len shl 8) or (bytes[at[0]++].toInt() and 0xff)
            }
            return len
        }
        fun readInteger(bytes: ByteArray, at: IntArray): BigInteger {
            if (bytes[at[0]].toInt() != 0x02) error("非 INTEGER")
            at[0]++
            val len = readLength(bytes, at)
            val value = BigInteger(bytes.copyOfRange(at[0], at[0] + len))
            at[0] += len
            return value
        }
        val outer = intArrayOf(pos)
        if ((pkcs8[outer[0]].toInt() and 0xff) != 0x30) error("非 SEQUENCE")
        outer[0]++
        readLength(pkcs8, outer)
        readInteger(pkcs8, outer) // version
        if ((pkcs8[outer[0]].toInt() and 0xff) != 0x30) error("非 AlgorithmIdentifier")
        outer[0]++
        outer[0] += readLength(pkcs8, outer)
        if ((pkcs8[outer[0]].toInt() and 0xff) != 0x04) error("非 OCTET STRING")
        outer[0]++
        val octetLength = readLength(pkcs8, outer)
        val inner = pkcs8.copyOfRange(outer[0], outer[0] + octetLength)
        val cursor = intArrayOf(0)
        if ((inner[cursor[0]].toInt() and 0xff) != 0x30) error("非 RSAPrivateKey")
        cursor[0]++
        readLength(inner, cursor)
        readInteger(inner, cursor) // version
        val modulus = readInteger(inner, cursor)
        val exponent = readInteger(inner, cursor)
        modulus to exponent
    }.getOrNull()

    fun privateKeyValue(): java.security.PrivateKey = privateKey
    fun modulusValue(): BigInteger = modulus

    fun sign(token: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("RSA/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, privateKey)
        // ADB expects PKCS#1 v1.5 over DigestInfo(SHA-1) whose digest field is the raw token.
        val digestInfo = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
        )
        val body = digestInfo + token
        val size = (modulus.bitLength() + 7) / 8
        val padded = ByteArray(size)
        padded[0] = 0
        padded[1] = 1
        padded.fill(0xff.toByte(), 2, size - body.size - 1)
        padded[size - body.size - 1] = 0
        body.copyInto(padded, size - body.size)
        return cipher.doFinal(padded)
    }

    fun publicKeyText(): String {
        val modulusWords = littleEndianWords(modulus, 64)
        val n0 = modulusWords[0].toLong() and 0xffffffffL
        val n0Inverse = (-inverseMod32(n0)).toInt()
        val rr = BigInteger.ONE.shiftLeft(2048).mod(modulus).pow(2).mod(modulus)
        val rrWords = littleEndianWords(rr, 64)
        val data = ByteBuffer.allocate(4 + 4 + 256 + 256 + 4).order(ByteOrder.LITTLE_ENDIAN)
        data.putInt(64)
        data.putInt(n0Inverse)
        modulusWords.forEach(data::putInt)
        rrWords.forEach(data::putInt)
        data.putInt(exponent.toInt())
        onLog("发送 ADB 公钥（${data.capacity()}B，指纹 ${fingerprint(modulus)}）")
        return Base64.encodeToString(data.array(), Base64.NO_WRAP) + " adb@orchard"
    }

    private fun fingerprint(value: BigInteger): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray())
        .take(6)
        .joinToString(":") { "%02X".format(it) }

    private fun littleEndianWords(value: BigInteger, words: Int): IntArray {
        val bytes = value.toByteArray()
        val result = IntArray(words)
        for (index in 0 until words) {
            var word = 0
            for (byteIndex in 0 until 4) {
                val sourceIndex = bytes.size - 1 - (index * 4 + byteIndex)
                if (sourceIndex >= 0) word = word or ((bytes[sourceIndex].toInt() and 0xff) shl (byteIndex * 8))
            }
            result[index] = word
        }
        return result
    }

    private fun inverseMod32(value: Long): Long {
        var x = value
        repeat(5) { x = (x * (2L - value * x)) and 0xffffffffL }
        return x and 0xffffffffL
    }
}

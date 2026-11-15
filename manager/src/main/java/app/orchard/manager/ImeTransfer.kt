package app.orchard.manager

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * 橙龙输入法自带的传送通道（电视端 NanoHTTPD，端口 9988）。
 *
 * 为什么还需要它：桌面（8899）只有装过橙龙桌面才存在；输入法更轻、可以先于桌面装上，
 * 而且输入法进程只要被系统绑定着（设成当前输入法或正在用）就一直在，安装包发过去它会自己
 * 用 FileProvider 的 content:// + 读取授权拉起系统安装器，Android 7 以上照样弹得出来。
 *
 * 电视端接口（IMEService/src/main/java/com/android/tvremoteime/server/）：
 *  - GET  /                       探活，返回输入法控制页
 *  - POST /upload                 表单 file（原始文件名，决定是否当 APK 装）+ autoInstall=true
 * 上传的是 .apk 且 autoInstall=true 时，输入法会拷到自己的 FileProvider 目录后立刻拉起安装器。
 */
internal object ImeTransfer {
    private const val PORT = 9988
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 300_000

    sealed class Result {
        /** 输入法收下了包并且已经拉起安装器（遥控器点「安装」即可）。 */
        object Launched : Result()

        /** 端口连不上：输入法没在运行、被系统回收了，或电视和手机不在同一网段。 */
        object Unreachable : Result()

        /** 连上了但不是这个接口。 */
        object NotSupported : Result()

        /** 输入法回了失败，detail 是它给的原因。 */
        data class Failed(val detail: String) : Result()
    }

    fun hostOf(address: String): String = address.trim().substringBefore(':').ifBlank { address.trim() }

    /** GET /：输入法进程活着且 HTTP 服务起来了才继续。 */
    fun probe(host: String): Boolean = runCatching {
        val conn = (URL("http://$host:$PORT/").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = CONNECT_TIMEOUT_MS
            setRequestProperty("Connection", "close")
        }
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val text = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                // 输入法控制页里有输入区；顺手排除别的服务占了 9988。
                text.isNotBlank() && (text.contains("ime", ignoreCase = true) || text.contains("input", ignoreCase = true))
            } else {
                false
            }
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    /**
     * 把安装包发给电视上的橙龙输入法，并让它立刻拉起安装器。
     * [onProgress] 是 0..100 的字节进度，用来打日志。
     */
    fun uploadApk(host: String, name: String, bytes: ByteArray, onProgress: (Int) -> Unit): Result {
        val boundary = "----OrangeIme${UUID.randomUUID().toString().replace("-", "")}"
        val safeName = name.ifBlank { "orange-app.apk" }
        val head = (
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"autoInstall\"\r\n\r\n" +
                "true\r\n" +
                "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n" +
                "Content-Type: application/vnd.android.package-archive\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val total = head.size + bytes.size + tail.size

        return try {
            val conn = (URL("http://$host:$PORT/upload").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Content-Length", total.toString())
                setRequestProperty("Connection", "close")
                setFixedLengthStreamingMode(total)
            }
            try {
                conn.outputStream.use { out ->
                    out.write(head)
                    var sent = 0
                    var lastPct = -1
                    val chunk = 64 * 1024
                    while (sent < bytes.size) {
                        val n = minOf(chunk, bytes.size - sent)
                        out.write(bytes, sent, n)
                        sent += n
                        val pct = (sent * 100L / bytes.size).toInt()
                        if (pct >= lastPct + 10) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                    out.write(tail)
                    out.flush()
                }
                val code = conn.responseCode
                val body = runCatching {
                    (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        .orEmpty()
                }.getOrDefault("")
                when {
                    code == HttpURLConnection.HTTP_NOT_FOUND || code >= 500 -> Result.NotSupported
                    code !in 200..299 -> Result.Failed("HTTP $code")
                    body.contains("\"success\":true") -> Result.Launched
                    body.contains("\"success\":false") -> Result.Failed("输入法没接收这个包")
                    else -> Result.Launched
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            if (isConnectFailure(e)) Result.Unreachable else Result.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun isConnectFailure(e: Exception): Boolean {
        val msg = (e.message ?: "").lowercase()
        return e is java.net.ConnectException ||
            e is java.net.NoRouteToHostException ||
            e is java.net.UnknownHostException ||
            e is java.net.SocketTimeoutException ||
            msg.contains("econnrefused") ||
            msg.contains("refused") ||
            msg.contains("unreachable") ||
            msg.contains("timed out")
    }

    @Suppress("unused")
    private fun parseJson(text: String): JSONObject? = runCatching { JSONObject(text) }.getOrNull()
}

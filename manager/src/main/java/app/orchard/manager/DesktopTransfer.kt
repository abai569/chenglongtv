package app.orchard.manager

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.UUID

/**
 * 桌面自带的传送通道（电视端 PhoneServer，端口 8899）。
 *
 * 为什么需要它：manager 经 ADB 拉安装器时只能用 `am start -d file://...`，而 Android 7 以上
 * 不允许把 file:// 交给别的应用，TCL 等固件收到后静默不弹。桌面 App 自己是应用进程，
 * 用 FileProvider 的 content:// + 读取授权拉起 ACTION_VIEW，安装器能正常弹。
 *
 * 桌面端接口（app/src/main/java/app/orchard/tv/wallpaper/PhoneServer.kt）：
 *  - GET  /api/state             探活，返回 JSON
 *  - POST /api/files/upload      表单 file + name（+ auto=1），APK 会立即交给安装器
 * Lite 版是 8790 且没有这两个接口。
 */
internal object DesktopTransfer {
    private const val PORT = 8899
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 300_000

    sealed class Result {
        /** 电视上已经弹出安装器（遥控器点「安装」即可）。 */
        object Launched : Result()

        /** 桌面在、但它说没拉起安装器；detail 是它给的原因。 */
        data class NotLaunched(val detail: String) : Result()

        /** 端口连不上：桌面没运行、电视和手机不在同一网段，或被路由器隔离。 */
        object Unreachable : Result()

        /** 404/连上了但不是这个接口：多半是 Lite 版桌面。 */
        object NotSupported : Result()

        /** 电视开了儿童/长辈模式，手机侧改不了。 */
        object KidsLocked : Result()
    }

    fun hostOf(address: String): String = address.trim().substringBefore(':').ifBlank { address.trim() }

    /** GET /api/state：桌面进程活着且这个接口在，才继续。 */
    fun probe(host: String): Boolean = runCatching {
        val conn = (URL("http://$host:$PORT/api/state").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = CONNECT_TIMEOUT_MS
            setRequestProperty("Connection", "close")
        }
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val text = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                text.trimStart().startsWith("{")
            } else {
                false
            }
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    /**
     * 上传安装包并让桌面立刻拉起安装器（auto=1）。
     * [onProgress] 是 0..100 的字节进度，用来打日志。
     */
    fun uploadApk(host: String, name: String, bytes: ByteArray, onProgress: (Int) -> Unit): Result {
        val boundary = "----OrangeManager${UUID.randomUUID().toString().replace("-", "")}"
        val safeName = name.ifBlank { "orange-desktop.apk" }
        val head = (
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"name\"\r\n\r\n" +
                "$safeName\r\n" +
                "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"auto\"\r\n\r\n" +
                "1\r\n" +
                "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n" +
                "Content-Type: application/vnd.android.package-archive\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val total = head.size + bytes.size + tail.size

        return try {
            val conn = (URL("http://$host:$PORT/api/files/upload").openConnection() as HttpURLConnection).apply {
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
                parse(code, body)
            } finally {
                conn.disconnect()
            }
        } catch (e: SocketTimeoutException) {
            Result.NotLaunched("上传超时（电视没接住）")
        } catch (e: UnknownHostException) {
            Result.Unreachable
        } catch (e: Exception) {
            if (isConnectFailure(e)) Result.Unreachable else Result.NotLaunched(e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * 老版桌面的上传接口不认 auto：包收下了但没交给安装器，需要再点一次 /api/files/open。
     */
    fun open(host: String, name: String): Result {
        val form = "name=" + java.net.URLEncoder.encode(name, "UTF-8")
        val body = form.toByteArray(Charsets.UTF_8)
        return try {
            val conn = (URL("http://$host:$PORT/api/files/open").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 30_000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                setRequestProperty("Content-Length", body.size.toString())
                setRequestProperty("Connection", "close")
            }
            try {
                conn.outputStream.use { it.write(body) }
                val code = conn.responseCode
                val text = runCatching {
                    (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        .orEmpty()
                }.getOrDefault("")
                parse(code, text)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            if (isConnectFailure(e)) Result.Unreachable else Result.NotLaunched(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun parse(code: Int, body: String): Result {        if (code == HttpURLConnection.HTTP_NOT_FOUND) return Result.NotSupported
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return if (code in 200..299) Result.NotLaunched("电视回的不是 JSON") else Result.NotLaunched("HTTP $code")
        if (json.optBoolean("kidsLocked", false)) return Result.KidsLocked
        if (json.optBoolean("opened", false)) return Result.Launched
        val reason = json.optString("reason").orEmpty()
        val detail = json.optString("detail").orEmpty()
        return Result.NotLaunched(
            when {
                reason == "too_large" -> "电视说文件超过它接收上限"
                reason == "install" -> "桌面收到了包，但拉安装器没成功"
                reason == "error" -> detail.ifBlank { "电视处理上传时出错" }
                reason.isNotBlank() -> reason
                detail.isNotBlank() -> detail
                else -> "电视没回结果"
            },
        )
    }

    private fun isConnectFailure(e: Exception): Boolean {
        val text = (e.message ?: "") + e.javaClass.simpleName
        return e is java.net.ConnectException ||
            e is java.net.NoRouteToHostException ||
            e is java.net.SocketException && text.contains("refused", true) ||
            text.contains("ECONNREFUSED", true) ||
            text.contains("unreachable", true)
    }
}

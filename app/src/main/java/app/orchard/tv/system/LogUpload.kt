package app.orchard.tv.system

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import javax.net.ssl.HttpsURLConnection

/**
 * One-tap bug report: send the already-anonymised [Diagnostics.report] to the log-only chfs share
 * and hand the user a six-digit code to quote on WeChat. The share holds nothing but these files,
 * so even though the endpoint is anonymous it cannot touch the release APKs.
 */
sealed interface LogUploadResult {
    data class Ok(val code: String) : LogUploadResult
    data class Fail(val reason: String) : LogUploadResult
}

object LogUpload {

    /** Log-only instance on the router, published through the log.abai.eu.org tunnel. */
    private const val ENDPOINT = "https://log.abai.eu.org/upload"
    private const val CONNECT_MS = 15_000
    private const val READ_MS = 25_000
    private const val MAX_BYTES = 2 * 1024 * 1024

    /** Six digits, 100000-999999, no separators — easy to read out and to type. */
    private fun code(): String = (100_000 + SecureRandom().nextInt(900_000)).toString()

    suspend fun upload(context: Context): LogUploadResult = withContext(Dispatchers.IO) {
        val code = code()
        runCatching {
            // report() masks IPs, MACs, the phone-page token and log lines already; mask() once
            // more so a future change to report() cannot leak a fresh address through this path.
            val text = Diagnostics.report(context).lineSequence().map(Diagnostics::mask).joinToString("\n")
            val body = multipart(code, text)
            val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
            conn.connectTimeout = CONNECT_MS
            conn.readTimeout = READ_MS
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setFixedLengthStreamingMode(body.size)
            if (conn is HttpsURLConnection) conn.setRequestProperty("Connection", "close")
            try {
                conn.outputStream.use { it.write(body) }
                val status = conn.responseCode
                if (status in 200..399) LogUploadResult.Ok(code)
                else LogUploadResult.Fail("HTTP $status")
            } finally {
                conn.disconnect()
            }
        }.getOrElse { LogUploadResult.Fail(it.message ?: it.javaClass.simpleName) }
    }

    private val boundary: String = "----ChenglongLog" + System.currentTimeMillis().toString(36)

    private fun part(name: String, value: String): ByteArray =
        "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray(Charsets.UTF_8)

    private fun multipart(code: String, text: String): ByteArray {
        val data = text.toByteArray(Charsets.UTF_8)
        // Keep the payload bounded; a pathological logcat should not stall an upload.
        val payload = if (data.size > MAX_BYTES) data.copyOf(MAX_BYTES) else data
        val name = "$code.txt"
        val out = ByteArrayOutputStream()
        out.write(part("path", ""))
        out.write("--$boundary\r\nContent-Disposition: form-data; name=\"files\"; filename=\"$name\"\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n".toByteArray(Charsets.UTF_8))
        out.write(payload)
        out.write("\r\n".toByteArray(Charsets.UTF_8))
        out.write(part("rels", name))
        out.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        return out.toByteArray()
    }
}

package app.orchard.manager

import java.lang.reflect.InvocationTargetException
import javax.net.ssl.SSLSocket

/**
 * 从 TLS 1.3 会话里导出 keying material（RFC 8446 exporter）。
 *
 * AOSP 的 adb 配对口令不是「6 位配对码」本身，而是配对码后面拼上一段从 TLS 会话导出的材料：
 *
 *   // packages/modules/adb/tls/tls_connection.cpp
 *   SSL_export_keying_material(ssl, out, 64, "adb-label", sizeof("adb-label"), nullptr, 0, false)
 *   // packages/modules/adb/pairing_connection/pairing_connection.cpp
 *   pswd_.insert(pswd_.end(), exportedKeyMaterial.begin(), exportedKeyMaterial.end());
 *
 * 两个坑：
 *  1. AOSP 传给 BoringSSL 的是 `sizeof("adb-label")`，含结尾 NUL，共 10 字节；
 *  2. exporter 长度是 64 字节。
 * 少一个字节或长度不对，SPAKE2 两端算出来的密钥就不一样，电视只会回「配对失败」。
 *
 * JSSE 没有导出器 API，Android 的 Conscrypt 有（com.android.org.conscrypt.Conscrypt），走反射。
 */
internal object TlsExporter {

    /** 含结尾 NUL，对齐 AOSP 的 sizeof("adb-label")。 */
    private const val LABEL = "adb-label\u0000"

    const val EXPORTED_LENGTH = 64

    fun export(socket: SSLSocket, length: Int = EXPORTED_LENGTH): ByteArray {
        val reasons = StringBuilder()
        for (className in arrayOf("com.android.org.conscrypt.Conscrypt", "org.conscrypt.Conscrypt")) {
            try {
                val type = Class.forName(className)
                val method = type.getMethod(
                    "exportKeyingMaterial",
                    SSLSocket::class.java,
                    String::class.java,
                    ByteArray::class.java,
                    Integer.TYPE,
                )
                val exported = method.invoke(null, socket, LABEL, null, length) as? ByteArray
                    ?: throw AdbException("TLS 会话还没握手完，取不出配对口令")
                if (exported.size != length) {
                    throw AdbException("TLS 导出的配对口令长度不对：${exported.size} 字节（应为 $length）")
                }
                return exported
            } catch (e: ClassNotFoundException) {
                reasons.append(className).append(" 不存在；")
            } catch (e: NoSuchMethodException) {
                reasons.append(className).append(" 没有导出器；")
            } catch (e: NoClassDefFoundError) {
                reasons.append(className).append(" 加载失败；")
            } catch (e: IllegalAccessException) {
                reasons.append(className).append(" 被系统拦住；")
            } catch (e: InvocationTargetException) {
                val cause = e.cause ?: e
                throw AdbException(
                    "从 TLS 会话导出配对口令失败：${cause.message ?: cause.javaClass.simpleName}",
                    cause,
                )
            }
        }
        throw AdbException("这台电视的系统不支持无线调试配对：系统 TLS 没有导出器（$reasons）")
    }
}

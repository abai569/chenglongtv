package app.orchard.manager

import android.content.Context
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * 自签 X.509 证书 + TLS 客户端证书。
 *
 * Android 没有现成的「用任意 RSA 私钥生成自签证书」的 API（KeyStore 只认自己生成的密钥），
 * 所以这里手写 DER：TBSCertificate 用 SHA256withRSA 自签，证书 CN=adb，只用于向电视证明
 * 「这台手机持有这把 ADB 密钥」。
 */
internal object AdbClientCertificate {

    /** 用给定的 RSA 密钥对生成自签证书（DER 编码）。 */
    fun selfSigned(privateKey: PrivateKey, publicKeyBytes: ByteArray): ByteArray {
        val serial = BigInteger(64, java.security.SecureRandom()).abs().max(BigInteger.ONE)
        val tbs = tbsCertificate(serial, publicKeyBytes)
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(privateKey)
            update(tbs)
            sign()
        }
        val algorithm = sha256WithRsa()
        return derSequence(tbs, algorithm, derBitString(signature))
    }

    private fun tbsCertificate(serial: BigInteger, publicKeyBytes: ByteArray): ByteArray {
        val name = derSequence(
            derSet(
                derSequence(
                    derOid(byteArrayOf(0x55, 0x04, 0x03)), // 2.5.4.3 commonName
                    derUtf8("adb"),
                ),
            ),
        )
        val validity = derSequence(derUtcTime(offsetDays(-1)), derUtcTime(offsetDays(3650)))
        return derSequence(
            derContext(0, derInteger(BigInteger.valueOf(2))), // version v3
            derInteger(serial),
            sha256WithRsa(),
            name, // issuer
            validity,
            name, // subject
            publicKeyBytes, // SubjectPublicKeyInfo 已经是 DER
        )
    }

    private fun offsetDays(days: Int): Date = Date(System.currentTimeMillis() + days * 24L * 3600 * 1000)

    private fun sha256WithRsa(): ByteArray = derSequence(
        derOid(byteArrayOf(0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x01, 0x0b)),
        byteArrayOf(0x05, 0x00), // NULL
    )

    private fun derUtcTime(date: Date): ByteArray {
        val format = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val bytes = format.format(date).toByteArray(Charsets.US_ASCII)
        return der(0x17, bytes)
    }

    private fun derUtf8(text: String): ByteArray = der(0x0c, text.toByteArray(Charsets.UTF_8))

    private fun derOid(encoded: ByteArray): ByteArray = der(0x06, encoded)

    fun derInteger(value: BigInteger): ByteArray = der(0x02, value.toByteArray())

    fun derBitString(bytes: ByteArray): ByteArray = der(0x03, byteArrayOf(0) + bytes)

    fun derSet(content: ByteArray): ByteArray = der(0x31, content)

    fun derSequence(vararg parts: ByteArray): ByteArray = der(0x30, parts.reduce { acc, bytes -> acc + bytes })

    fun derContext(tag: Int, content: ByteArray): ByteArray = der(0xa0 + tag, content)

    fun der(tag: Int, content: ByteArray): ByteArray {
        val header = ByteArrayOutputStream()
        header.write(tag)
        val length = content.size
        when {
            length < 0x80 -> header.write(length)
            length < 0x100 -> { header.write(0x81); header.write(length) }
            length < 0x10000 -> { header.write(0x82); header.write(length shr 8); header.write(length and 0xff) }
            else -> { header.write(0x83); header.write(length shr 16); header.write((length shr 8) and 0xff); header.write(length and 0xff) }
        }
        return header.toByteArray() + content
    }

    /** 把 ADB 密钥装进 SSLContext，作为 TLS 客户端证书；服务端证书不校验（安全靠 SPAKE2）。 */
    fun sslContext(privateKey: PrivateKey, publicKeyBytes: ByteArray): SSLContext {
        val certificate = selfSigned(privateKey, publicKeyBytes)
        val factory = java.security.cert.CertificateFactory.getInstance("X.509")
        val x509 = factory.generateCertificate(certificate.inputStream()) as X509Certificate
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("adb", privateKey, CharArray(0), arrayOf(x509))
        }
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(store, CharArray(0))
        }.keyManagers
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        return SSLContext.getInstance("TLS").apply { init(keyManagers, trustAll, java.security.SecureRandom()) }
    }
}

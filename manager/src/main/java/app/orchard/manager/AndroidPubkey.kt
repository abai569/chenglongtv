package app.orchard.manager

import android.util.Base64
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.interfaces.RSAPublicKey

/**
 * 把 RSA 公钥编码成 adb 认的字符串（对齐 `system/core/libcrypto_utils/android_pubkey.cpp`
 * 的 `android_pubkey_encode` + `adb/crypto/rsa_2048_key.cpp` 的 `CalculatePublicKey`）。
 *
 * PeerInfo.data 里放的不是 X.509 / SubjectPublicKeyInfo，而是这段「Android 自定义二进制」：
 *
 *   struct RSAPublicKey {          // 524 字节，小端
 *       uint32_t modulus_size_words;   // 固定 64
 *       uint32_t n0inv;                // -1 / (n mod 2^32) mod 2^32
 *       uint8_t  modulus[256];         // n，小端
 *       uint8_t  rr[256];              // (2^2048)^2 mod n，小端
 *       uint32_t exponent;             // 65537
 *   };
 *
 * 再 base64，后面跟空格和「用户@主机」，就是这个 App 存进电视 adb_keys 的那一行。
 */
internal object AndroidPubkey {

    private const val MODULUS_SIZE = 256
    private const val MODULUS_SIZE_WORDS = MODULUS_SIZE / 4
    private const val ENCODED_SIZE = 3 * 4 + 2 * MODULUS_SIZE // 524

    /** 返回 "base64 … user@host"，长度约 710 字节。 */
    fun encode(key: RSAPublicKey, user: String, host: String): String {
        val modulus = key.modulus
        require(modulus.bitLength() <= 2048) { "ADB 密钥必须是 2048 位 RSA" }
        val buffer = ByteBuffer.allocate(ENCODED_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(MODULUS_SIZE_WORDS)

        val r32 = BigInteger.ONE.shiftLeft(32)
        val inverse = modulus.mod(r32).modInverse(r32)
        val n0inv = r32.subtract(inverse).mod(r32)
        buffer.putInt(n0inv.toLong().toInt())

        buffer.put(littleEndianPadded(modulus, MODULUS_SIZE))
        // rr = (2^2048)^2 mod n
        buffer.put(littleEndianPadded(BigInteger.ONE.shiftLeft(MODULUS_SIZE * 8 * 2).mod(modulus), MODULUS_SIZE))
        buffer.putInt(key.publicExponent.toLong().toInt())

        val base64 = Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
        return "$base64 $user@$host"
    }

    private fun littleEndianPadded(value: BigInteger, length: Int): ByteArray {
        val bigEndian = value.toByteArray()
        val out = ByteArray(length)
        // BigInteger.toByteArray() 是带符号的大端，可能多一个 0x00 前缀，按字节倒序拷进去。
        var source = bigEndian.size - 1
        var target = 0
        while (source >= 0 && target < length) {
            out[target] = bigEndian[source]
            source--
            target++
        }
        return out
    }
}

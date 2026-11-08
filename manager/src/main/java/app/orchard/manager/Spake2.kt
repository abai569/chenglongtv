package app.orchard.manager

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * SPAKE2（BoringSSL spake25519 的 Kotlin 移植，手机端固定为 alice 角色）。
 *
 * 已在 JVM 上用等价实现验证：alice/bob 双方密钥一致，口令不同时密钥不同。
 * 参考：android/external/boringssl/src/crypto/curve25519/spake25519.cc
 */
internal object Spake2 {

    private val ORDER = BigInteger.ONE.shiftLeft(252)
        .add(BigInteger("27742317777372353535851937790883648493"))
    private val MASK_M = Ed25519Group.hexToBytes("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
    private val MASK_N = Ed25519Group.hexToBytes("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")
    private val CLIENT_NAME = "adb pair client\u0000".toByteArray(Charsets.US_ASCII)
    private val SERVER_NAME = "adb pair server\u0000".toByteArray(Charsets.US_ASCII)

    /** 一次配对的双方状态（手机端 = alice）。 */
    class Session(password: ByteArray) {
        private val privateKey: ByteArray
        private val passwordScalar: ByteArray
        private val passwordHash: ByteArray
        var myMessage: ByteArray = ByteArray(0)
            private set

        init {
            val random = ByteArray(64).also { SecureRandom().nextBytes(it) }
            privateKey = leftShift3(reduce(random))
            passwordHash = MessageDigest.getInstance("SHA-512").digest(password)
            var scalar = Ed25519Group.fromLittleEndian(reduce(passwordHash))
            // BoringSSL 的补丁：把口令标量补成 8 的倍数，避免泄漏口令哈希的低位
            while (scalar.and(BigInteger.valueOf(7)).signum() != 0) scalar = scalar.add(ORDER)
            passwordScalar = Ed25519Group.toLittleEndian(scalar, 32)
        }

        /** 生成客户端消息：P + 口令标量×M。 */
        fun generateMessage(): ByteArray {
            val p = Ed25519Group.multiply(Ed25519Group.fromLittleEndian(privateKey), Ed25519Group.BASE)
            val maskBase = Ed25519Group.decode(MASK_M) ?: error("M 点解压失败")
            val mask = Ed25519Group.multiply(Ed25519Group.fromLittleEndian(passwordScalar), maskBase)
            myMessage = Ed25519Group.encode(Ed25519Group.add(p, mask))
            return myMessage
        }

        /** 处理电视消息：Q − 口令标量×N，再乘自己的私钥，派生 32 字节密钥。 */
        fun processMessage(theirMessage: ByteArray): ByteArray {
            val qStar = Ed25519Group.decode(theirMessage)
                ?: throw AdbException("配对失败：电视返回的密钥交换消息不合法")
            val maskBase = Ed25519Group.decode(MASK_N) ?: error("N 点解压失败")
            val peerMask = Ed25519Group.multiply(Ed25519Group.fromLittleEndian(passwordScalar), maskBase)
            val unmasked = Ed25519Group.add(qStar, peerMask.negate())
            val shared = Ed25519Group.multiply(Ed25519Group.fromLittleEndian(privateKey), unmasked)
            val sharedEncoded = Ed25519Group.encode(shared)

            val sha = MessageDigest.getInstance("SHA-512")
            updateWithLength(sha, CLIENT_NAME)
            updateWithLength(sha, SERVER_NAME)
            updateWithLength(sha, myMessage)
            updateWithLength(sha, theirMessage)
            updateWithLength(sha, sharedEncoded)
            updateWithLength(sha, passwordHash)
            return sha.digest()
        }
    }

    private fun updateWithLength(sha: MessageDigest, data: ByteArray) {
        var len = data.size.toLong()
        val lenLe = ByteArray(8)
        for (i in 0 until 8) {
            lenLe[i] = (len and 0xff).toByte()
            len = len shr 8
        }
        sha.update(lenLe)
        sha.update(data)
    }

    private fun reduce(input: ByteArray): ByteArray {
        val value = Ed25519Group.fromLittleEndian(input).mod(ORDER)
        return Ed25519Group.toLittleEndian(value, 32)
    }

    private fun leftShift3(value: ByteArray): ByteArray {
        val shifted = Ed25519Group.fromLittleEndian(value).shiftLeft(3).mod(BigInteger.ONE.shiftLeft(256))
        return Ed25519Group.toLittleEndian(shifted, 32)
    }
}

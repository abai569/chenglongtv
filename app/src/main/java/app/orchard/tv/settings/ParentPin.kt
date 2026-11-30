package app.orchard.tv.settings

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Salted parental PIN storage with separate TV and phone attempt lanes. */
internal object ParentPin {
    private const val ROUNDS = 60_000
    private const val MAX_COOLDOWN_MS = 15 * 60 * 1000L
    private val random = SecureRandom()
    @Volatile private var boot = ""

    fun init(context: Context) {
        if (boot.isEmpty()) boot = java.util.UUID.randomUUID().toString()
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ROUNDS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encoded(pin: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        return "v1:" + Base64.encodeToString(salt, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(derive(pin, salt), Base64.NO_WRAP)
    }

    @Synchronized
    fun set(prefs: SharedPreferences, pin: String?, arrows: Boolean) {
        prefs.edit()
            .putString("pin_hash", pin?.let(::encoded))
            .putBoolean("pin_arrows", pin != null && arrows)
            .remove("pin_misses_tv").remove("pin_until_tv")
            .remove("pin_elapsed_tv").remove("pin_boot_tv")
            .remove("pin_misses_phone").remove("pin_until_phone")
            .remove("pin_elapsed_phone").remove("pin_boot_phone")
            .commit()
    }

    private fun cooling(prefs: SharedPreferences, lane: String, now: Long, elapsed: Long): Boolean {
        val left = if (prefs.getString("pin_boot_$lane", null) == boot) {
            prefs.getLong("pin_elapsed_$lane", 0L) - elapsed
        } else {
            prefs.getLong("pin_until_$lane", 0L) - now
        }
        return left in 1..MAX_COOLDOWN_MS
    }

    @Synchronized
    fun matches(
        prefs: SharedPreferences,
        pin: String,
        remote: Boolean,
        now: Long = System.currentTimeMillis(),
        elapsed: Long = SystemClock.elapsedRealtime(),
    ): Boolean {
        if (pin.length !in 4..6) return false
        val stored = prefs.getString("pin_hash", null) ?: return false
        val lane = if (remote) "phone" else "tv"
        if (cooling(prefs, lane, now, elapsed)) return false

        val legacy = !stored.startsWith("v1:")
        val matches = runCatching {
            if (legacy) {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest("aerial:$pin".toByteArray(Charsets.UTF_8))
                digest.size * 2 == stored.length && MessageDigest.isEqual(
                    digest,
                    ByteArray(digest.size) {
                        stored.substring(2 * it, 2 * it + 2).toInt(16).toByte()
                    },
                )
            } else {
                val parts = stored.split(':')
                parts.size == 3 && MessageDigest.isEqual(
                    derive(pin, Base64.decode(parts[1], Base64.NO_WRAP)),
                    Base64.decode(parts[2], Base64.NO_WRAP),
                )
            }
        }.getOrDefault(false)

        val missesKey = "pin_misses_$lane"
        val untilKey = "pin_until_$lane"
        val until = prefs.getLong(untilKey, 0L)
        val misses = prefs.getInt(missesKey, 0)
        if (matches) {
            if (legacy || misses > 0 || until != 0L) {
                val edit = prefs.edit()
                    .remove(missesKey).remove(untilKey)
                    .remove("pin_elapsed_$lane").remove("pin_boot_$lane")
                if (legacy) edit.putString("pin_hash", encoded(pin))
                edit.commit()
            }
        } else {
            val next = (misses + 1).coerceAtMost(25)
            val edit = prefs.edit().putInt(missesKey, next)
            if (next >= 5) {
                val delay = (60_000L shl ((next / 5) - 1)).coerceAtMost(MAX_COOLDOWN_MS)
                edit.putLong(untilKey, now + delay)
                    .putLong("pin_elapsed_$lane", elapsed + delay)
                    .putString("pin_boot_$lane", boot)
            }
            edit.commit()
        }
        return matches
    }
}

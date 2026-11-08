package app.orchard.manager

import android.content.Context

/** 推文件的通道梯形：按顺序试，坏一个换下一个。日志里用 label 说清楚走的是哪条。 */
internal enum class PushChannel(val label: String) {
    SYNC("sync 直推"),
    EXEC("exec 裸管道"),
    BASE64("base64 分段"),
    PULL("电视自取"),
    OCTAL("八进制保底"),
}

/**
 * 按设备记住哪条通道好用、哪条刚卡死过。
 * 卡死/校验不过的通道进 12 小时黑名单，这 12 小时内跳过，避免反复踩同一台电视的坑。
 */
internal class ChannelRouter(context: Context) {
    private val prefs = context.getSharedPreferences("transfer_channels", Context.MODE_PRIVATE)
    private val blacklistMs = 12L * 3600 * 1000

    private fun k(deviceKey: String) = deviceKey.ifBlank { "default" }.replace(Regex("[^A-Za-z0-9_.-]"), "_")

    /** 上次好用的排最前，黑名单里的排最后（还允许试，因为到期自动解除）。OCTAL 永远固定最后，不参与偏好提升。 */
    fun order(deviceKey: String): List<PushChannel> {
        val preferred = prefs.getString("pref_${k(deviceKey)}", null)
        val list = PushChannel.values().toMutableList()
        list.remove(PushChannel.OCTAL)
        if (preferred != null && preferred != PushChannel.OCTAL.name) {
            PushChannel.values().firstOrNull { it.name == preferred && it != PushChannel.OCTAL }?.let {
                list.remove(it)
                list.add(0, it)
            }
        }
        val black = blacklisted(deviceKey)
        val sorted = list.sortedBy { if (it in black) 1 else 0 }.toMutableList()
        sorted.add(PushChannel.OCTAL)
        return sorted
    }

    fun markGood(deviceKey: String, channel: PushChannel) {
        prefs.edit()
            .putString("pref_${k(deviceKey)}", channel.name)
            .remove("bad_${k(deviceKey)}_${channel.name}")
            .apply()
    }

    fun markBad(deviceKey: String, channel: PushChannel) {
        prefs.edit().putLong("bad_${k(deviceKey)}_${channel.name}", System.currentTimeMillis()).apply()
    }

    fun blacklisted(deviceKey: String): Set<PushChannel> {
        val now = System.currentTimeMillis()
        return PushChannel.values().filter { c ->
            val t = prefs.getLong("bad_${k(deviceKey)}_${c.name}", 0L)
            t > 0 && now - t < blacklistMs
        }.toSet()
    }

    /** 只清这台设备的黑名单（不动偏好），用于「全在黑名单里时无视黑名单硬试成功」之后的恢复。 */
    fun clearBlacklist(deviceKey: String) {
        val e = prefs.edit()
        PushChannel.values().forEach { c -> e.remove("bad_${k(deviceKey)}_${c.name}") }
        e.apply()
    }

    fun clear(deviceKey: String) {
        val e = prefs.edit().remove("pref_${k(deviceKey)}")
        PushChannel.values().forEach { c -> e.remove("bad_${k(deviceKey)}_${c.name}") }
        e.apply()
    }
}

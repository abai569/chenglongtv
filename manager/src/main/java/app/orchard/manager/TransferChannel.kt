package app.orchard.manager

import android.content.Context

/**
 * 推文件的通道梯形：按顺序试，坏一个换下一个。日志里用 label 说清楚走的是哪条。
 * OCTAL 必须留在最后一个（ChannelRouter.order 里是靠「移除 OCTAL 再追加到末尾」保底排序的）。
 */
internal enum class PushChannel(val label: String) {
    SYNC("sync 直推"),
    EXEC("exec 裸管道"),
    BASE64("base64 分段"),
    PULL("电视自取"),
    MULTI("多屏互动推送"),
    LIBPATH("补库路径"),
    OCTAL("八进制保底"),
}

/** 一条通道这一轮的结局，最后汇总成「哪条不通、为什么、下次跳不跳」。 */
internal enum class ChannelResult(val text: String) {
    OK("通了"),
    TIMEOUT("超时"),
    MISMATCH("传完但核对不过"),
    FAILED("失败"),
    SKIPPED("跳过（本地规则）"),
    BLACKLISTED("跳过（12 小时黑名单里）"),
}

internal data class ChannelAttempt(
    val channel: PushChannel,
    val result: ChannelResult,
    val detail: String = "",
    val blacklisted: Boolean = false,
)

/**
 * 一次推送/安装里所有通道的账本，结束时打一段结论。
 * 只记事实：走没走、为什么没成、有没有进黑名单、下一轮会不会被跳过。
 */
internal class ChannelLedger(private val log: (String) -> Unit) {
    private val attempts = mutableListOf<ChannelAttempt>()

    fun record(channel: PushChannel, result: ChannelResult, detail: String = "", blacklisted: Boolean = false) {
        attempts += ChannelAttempt(channel, result, detail, blacklisted)
    }

    val isEmpty: Boolean get() = attempts.isEmpty()

    /** 汇总成一段结论写进日志：先一句总账，再一行一条通道。 */
    fun summarize(title: String, usedChannel: PushChannel? = null) {
        if (attempts.isEmpty()) return
        val failed = attempts.count { it.result != ChannelResult.OK && it.result != ChannelResult.SKIPPED }
        val head = when {
            usedChannel != null -> "$title：走「${usedChannel.label}」成功"
            failed == 0 -> "$title：没有通道真正试过（全被跳过）"
            else -> "$title：${attempts.size} 条通道都试过了，没有一条成"
        }
        log("── 通道结论 ── $head")
        for (a in attempts) {
            val why = a.detail.take(120).ifBlank { a.result.text }
            val tail = when {
                a.channel in setOf(PushChannel.OCTAL, PushChannel.PULL) -> "；这条不拉黑（目录/大小问题居多）"
                a.blacklisted -> "；已进 12 小时黑名单，下次先跳过"
                a.result == ChannelResult.TIMEOUT -> "；只算这次慢，不算通道坏，下次还试"
                else -> ""
            }
            log("· ${a.channel.label}：${a.result.text} — $why$tail")
        }
        val black = attempts.filter { it.blacklisted }.map { it.channel.label }
        if (black.isNotEmpty()) log("· 下次会先跳过：${black.joinToString("、")}")
        log("── 通道结论结束 ──")
    }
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

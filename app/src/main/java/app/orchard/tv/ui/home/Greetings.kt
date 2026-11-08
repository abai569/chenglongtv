package app.orchard.tv.ui.home

/**
 * 按时段显示的问候语：9 段覆盖 24 小时，文案可以在手机页里改（电视上没有好用的输入法）。
 *
 * 时间是固定的（改时段容易留出空档），用户只改句子；某句留空就是那个时段不显示。
 */
object Greetings {

    /** 一段问候：从当天第 [from] 分钟到第 [to] 分钟（不含），配一句 [text]。 */
    data class Slot(val from: Int, val to: Int, val text: String) {
        /** 手机上显示的时段文字，例如 00:00–04:59。 */
        val label: String get() = "${clock(from)}–${clock(to - 1)}"

        private fun clock(minute: Int): String =
            "%02d:%02d".format(minute / 60, minute % 60)
    }

    /** 默认的 9 段，户主给的文案（含表情）。 */
    val DEFAULTS: List<Slot> = listOf(
        Slot(0 * 60, 5 * 60, "夜深了，晚安，愿好梦相伴🌙"),
        Slot(5 * 60, 6 * 60 + 30, "黎明将至，新的一天快要开始啦"),
        Slot(6 * 60 + 30, 9 * 60, "早安，清晨愉快，记得吃早餐☀️"),
        Slot(9 * 60, 11 * 60 + 30, "上午好，愿你诸事顺利，元气满满"),
        Slot(11 * 60 + 30, 14 * 60, "中午好，好好吃饭，抽空歇一歇🍚"),
        Slot(14 * 60, 17 * 60, "下午好，打起精神，继续加油"),
        Slot(17 * 60, 18 * 60 + 30, "傍晚好，忙碌一天，慢慢放松下来"),
        Slot(18 * 60 + 30, 21 * 60, "晚上好，享受属于自己的时光✨"),
        Slot(21 * 60, 24 * 60, "夜深，早点休息，祝你一夜好眠"),
    )

    /** 用 [texts]（和 [DEFAULTS] 一一对应，空串表示该时段不显示）拼出时段表。 */
    fun slots(texts: List<String>): List<Slot> =
        DEFAULTS.mapIndexed { i, base -> base.copy(text = texts.getOrElse(i) { base.text }) }

    /** 当天第 [minuteOfDay] 分钟该显示哪句；空串或没有匹配时返回 null。 */
    fun at(slots: List<Slot>, minuteOfDay: Int): String? =
        slots.firstOrNull { minuteOfDay >= it.from && minuteOfDay < it.to }?.text?.takeIf { it.isNotBlank() }

    /** 缺省文案（手机页「恢复默认」用）。 */
    val defaultTexts: List<String> get() = DEFAULTS.map { it.text }
}

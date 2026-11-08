package app.orchard.manager

/**
 * 「开 ADB」引导数据。
 *
 * 让电视自己打开 ADB，没有无 root 的银弹：所有工具做的都是把用户带到正确的菜单，
 * 所以这里按品牌把真实路径写清楚，别让用户在设置里乱翻。
 *
 * 路径都来自各品牌的常见固件；同一品牌不同年份可能略有差异，所以每条都补了兜底找法。
 */
internal data class AdbGuide(
    val brand: String,
    val keywords: List<String>,
    val steps: List<String>,
    val note: String,
)

internal val adbGuides: List<AdbGuide> = listOf(
    AdbGuide(
        brand = "TCL / 雷鸟",
        keywords = listOf("tcl", "ffalcon", "雷鸟"),
        steps = listOf(
            "设置 → 系统 → 系统信息（有的机型叫「关于」）",
            "在「版本号 / 系统版本」上连续按遥控器确定键 7 次，直到提示「已进入开发者模式」",
            "返回 设置 → 系统，这时会多出「开发者选项」",
            "进去打开「USB 调试」；安卓 11 及以上同时打开「无线调试」",
        ),
        note = "TCL 的无线调试端口每次开机都会变，连的时候看屏幕上显示的端口，或者直接用「配对」。",
    ),
    AdbGuide(
        brand = "小米 / Redmi",
        keywords = listOf("xiaomi", "redmi", "小米", "mitv"),
        steps = listOf(
            "设置 → 关于 → 在产品型号上连按确定键 7 次",
            "返回 设置 → 账号与安全（有的机型在 更多设置）",
            "找到「ADB 调试」，打开它，同时打开「允许网络调试」",
        ),
        note = "小米电视打开 ADB 后会自动弹「是否允许 USB 调试」，第一次连接记得用遥控器点允许。",
    ),
    AdbGuide(
        brand = "创维 / 酷开",
        keywords = listOf("skyworth", "coocaa", "创维", "酷开"),
        steps = listOf(
            "设置 → 关于本机 → 在版本号上连按确定键 5～7 次",
            "返回 设置 → 系统（或更多设置），进入「开发者选项」",
            "打开「USB 调试」",
        ),
        note = "部分创维机型把开关藏在工厂菜单：在主页按「菜单」+「信源」组合键，或音量减 + 信源，不同批次不一样。",
    ),
    AdbGuide(
        brand = "海信 / VIDAA",
        keywords = listOf("hisense", "vidaa", "海信"),
        steps = listOf(
            "设置 → 系统设置 → 关于",
            "在版本号上连按确定键 7 次",
            "进入 开发者选项，打开「USB 调试」和「网络调试」",
        ),
        note = "海信有些机型需要先去「系统设置 → 通用 → 安全」里关掉「应用安装限制」，否则装不上。",
    ),
    AdbGuide(
        brand = "索尼",
        keywords = listOf("sony", "索尼", "bravia"),
        steps = listOf(
            "设置 → 关于 → 版本号连按 7 次",
            "返回 设置 → 开发者选项",
            "打开「USB 调试」，需要无线调试就打开「网络调试」",
        ),
        note = "索尼的系统比较标准，打开后端口通常固定 5555。",
    ),
    AdbGuide(
        brand = "华为 / 智慧屏",
        keywords = listOf("huawei", "honor", "华为", "荣耀"),
        steps = listOf(
            "设置 → 关于 → 版本号连按 7 次",
            "返回上一级进入「开发者选项」",
            "打开「USB 调试」",
        ),
        note = "部分华为智慧屏不提供 ADB，连不上就先确认开发者选项里有没有这个开关。",
    ),
    AdbGuide(
        brand = "其它品牌 / 通用",
        keywords = emptyList(),
        steps = listOf(
            "设置里找「关于 / 关于本机 / 系统信息」",
            "在「版本号」或「系统版本」上连按确定键 7 次，直到出现「开发者选项」",
            "回到上一级进入「开发者选项」，打开「USB 调试」",
            "安卓 11 以上：同时打开「无线调试」，配对码和端口都在那页显示",
        ),
        note = "三星（Tizen）和 LG（webOS）不是安卓系统，用不了 ADB，这个工具对它们无效。",
    ),
)

/** 按品牌关键字挑一条引导；认不出来就给通用那条。 */
internal fun guideFor(brand: String, model: String = ""): AdbGuide {
    val text = (brand + " " + model).lowercase()
    return adbGuides.firstOrNull { guide -> guide.keywords.any { it in text } } ?: adbGuides.last()
}

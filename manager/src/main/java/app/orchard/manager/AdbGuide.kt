package app.orchard.manager

/**
 * 「开 ADB」引导数据。
 *
 * 让电视自己打开 ADB，没有无 root 的银弹：所有工具做的都是把用户带到正确的菜单，
 * 所以这里按品牌把真实路径写清楚，别让用户在设置里乱翻。
 *
 * 步骤文案按用户提供的网页方法逐字整理，不自行发挥、不改措辞。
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
            "我的应用 → 设置 → 关于本机 → 本机信息",
            "在本机信息页按遥控器「上、下、左、右」",
            "打开出现的 ADB 开关",
        ),
        note = "打开后如果手机连不上，先确认电视和手机在同一个 Wi-Fi；TCL 的 ADB 端口一般是 5555。",
    ),
    AdbGuide(
        brand = "小米 / Redmi",
        keywords = listOf("xiaomi", "redmi", "小米", "mitv"),
        steps = listOf(
            "方法一：设置 → 账号与安全 → 打开「ADB 调试」",
            "方法二：我的应用 → 设置 → 关于电视 → 连续点击「版本号」7 次，激活开发者模式；返回 → 更多设置 → 开发者选项 → 开启「USB 调试」+「网络调试」",
            "方法三：设置 → 关于产品 → 型号，连续点击确认键进入调试模式，再到「账号和安全」里打开 ADB",
        ),
        note = "打开 ADB 后电视会弹「是否允许 USB 调试」，第一次连接用遥控器点允许。",
    ),
    AdbGuide(
        brand = "长虹",
        keywords = listOf("changhong", "长虹"),
        steps = listOf(
            "菜单 → 设置 → 关于电视",
            "连续点击「版本号 / 构建号」7 次，开启开发者选项",
            "在开发者选项里打开 ADB / USB 调试",
        ),
        note = "",
    ),
    AdbGuide(
        brand = "康佳",
        keywords = listOf("konka", "康佳"),
        steps = listOf(
            "在电视界面按遥控器「菜单」键",
            "用遥控器输入数字 2008",
            "进入 FactoryMenu 工厂菜单，在里面打开 ADB 开关",
        ),
        note = "",
    ),
    AdbGuide(
        brand = "海信 / VIDAA",
        keywords = listOf("hisense", "vidaa", "海信"),
        steps = listOf(
            "方法一：菜单 → 声音设置 → 平衡 → 输入 0532 进入工厂模式",
            "方法二：设置 → 关于 → 连续按数字键 7 次（或确认键 7 次）开启开发者模式 → 打开 USB 调试",
        ),
        note = "部分海信机型还要去「系统设置 → 通用 → 安全」关掉「应用安装限制」，否则装不上第三方应用。",
    ),
    AdbGuide(
        brand = "创维 / 酷开",
        keywords = listOf("skyworth", "coocaa", "创维", "酷开"),
        steps = listOf(
            "方法一：本机信息界面 → 遥控器输入「上、上、下、下、左、右、左、右」→ 打开工厂菜单 → 通用设置 → ADB 开关",
            "方法二：系统设置 → 关于电视 → 连续点击「软件版本号」7 次 → 开发者选项 → 打开 USB 调试",
        ),
        note = "不同批次入口可能不一样，两个方法都试一遍。",
    ),
    AdbGuide(
        brand = "海尔",
        keywords = listOf("haier", "海尔"),
        steps = listOf(
            "进入信源界面",
            "依次按「信源键 + 左、左、右、右」",
            "出现 ADB 开关后打开",
        ),
        note = "",
    ),
    AdbGuide(
        brand = "微鲸",
        keywords = listOf("whaley", "微鲸"),
        steps = listOf(
            "设置 → 安全 → ADB 调试",
            "打开开关",
        ),
        note = "",
    ),
    AdbGuide(
        brand = "索尼",
        keywords = listOf("sony", "索尼", "bravia"),
        steps = listOf(
            "设置 → 安全和限制 → 开启「未知来源」",
            "开发者选项 → 开启 ADB 调试",
        ),
        note = "索尼系统比较标准，打开后端口通常固定 5555。",
    ),
    AdbGuide(
        brand = "华为 / 荣耀智慧屏",
        keywords = listOf("huawei", "honor", "华为", "荣耀"),
        steps = listOf(
            "设置 → 关于本机 → 连续点击「版本号」7 次，激活开发者模式",
            "设置 → 系统和更新 → 开发人员选项",
            "开启「USB 调试」+「启用 ADB」",
        ),
        note = "部分华为智慧屏不提供 ADB 开关，找不到就是机型不支持。",
    ),
    AdbGuide(
        brand = "乐视",
        keywords = listOf("letv", "乐视"),
        steps = listOf(
            "信号源 → 输入 2580 进入工程模式",
            "其他 → 页面底部「ADB 调试」→ 开启并重启电视",
        ),
        note = "",
    ),
    AdbGuide(
        brand = "其它品牌 / 通用",
        keywords = emptyList(),
        steps = listOf(
            "设置里找「关于电视 / 关于本机」，连续点击版本号 7 次开启开发者选项",
            "开发者选项里打开 USB 调试 / 网络调试 / ADB 调试",
            "找不到的话，试遥控器输入 0532、2008、2580 这类工厂菜单密码",
        ),
        note = "三星（Tizen）和 LG（webOS）不是安卓系统，用不了 ADB，这个工具对它们无效。",
    ),
)

/** 按品牌关键字挑一条引导；认不出来就给通用那条。 */
internal fun guideFor(brand: String, model: String = ""): AdbGuide {
    val text = (brand + " " + model).lowercase()
    return adbGuides.firstOrNull { guide -> guide.keywords.any { it in text } } ?: adbGuides.last()
}

package app.orchard.manager

/**
 * 「开 ADB」引导数据。
 *
 * 让电视自己打开 ADB，没有无 root 的银弹：所有工具做的都是把用户带到正确的菜单，
 * 所以这里按品类 + 品牌把真实路径写清楚，别让用户在设置里乱翻。
 *
 * 五类：电视 / 盒子 / 投影 / 不支持 / 通用。
 * 每条除了步骤还给两样附加信息：
 *  - note：这个品牌跟别家不一样的地方（一句话比步骤更省事）；
 *  - mouseHint：遥控器点不动时怎么办（创维 JUOS 那批必须接鼠标）。
 */
internal enum class GuideCategory(val label: String) {
    TV("电视"),
    BOX("盒子"),
    PROJECTOR("投影"),
    UNSUPPORTED("不支持"),
    GENERAL("通用"),
}

internal data class AdbGuide(
    val brand: String,
    val keywords: List<String>,
    val steps: List<String>,
    val note: String = "",
    val category: GuideCategory = GuideCategory.TV,
    val mouseHint: String = "",
)

internal val adbGuides: List<AdbGuide> = listOf(
    // ── 电视 ──────────────────────────────────────────────
    AdbGuide(
        brand = "TCL",
        keywords = listOf("tcl"),
        steps = listOf(
            "我的应用 → 设置 → 关于本机 → 本机信息",
            "在本机信息页按遥控器「上、下、左、右」",
            "打开出现的 ADB 开关",
        ),
        note = "TCL 自研系统里这个开关叫「ADB 开关」，在系统信息里而不在开发者选项里；端口一般 5555。",
    ),
    AdbGuide(
        brand = "雷鸟",
        keywords = listOf("ffalcon", "雷鸟"),
        steps = listOf(
            "设置 → 关于 → 本机信息",
            "按遥控器「上、下、左、右」调出工厂菜单",
            "工厂菜单里打开 ADB，再回开发者选项开「USB 调试」",
        ),
        note = "雷鸟早期批次跟 TCL 同路径但菜单文字不同；部分批次方向键之后还要输 123456 或 0000 才进得去。",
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
    ),
    AdbGuide(
        brand = "康佳",
        keywords = listOf("konka", "康佳"),
        steps = listOf(
            "在电视界面按遥控器「菜单」键",
            "用遥控器输入数字 2008",
            "进入 FactoryMenu 工厂菜单，在里面打开 ADB 开关",
        ),
    ),
    AdbGuide(
        brand = "海信 / VIDAA",
        keywords = listOf("hisense", "vidaa", "海信"),
        steps = listOf(
            "方法一（通用，先试这个）：菜单 → 声音设置 → 平衡 → 输入 0532 进入工厂模式，在里面打开 ADB / 调试开关",
            "方法二（普通 Android 海信）：设置 → 关于本机 / 本机信息 → 找到「版本号 / Build」，用遥控器连续按数字键或确认键 7 次 → 进开发者选项 → 打开「USB 调试」或「无线调试」",
            "方法三（仅部分 VIDAA 固件，MT9603 实测；打不开就回方法一）：按「菜单 → 声音设置 → 平衡」，停在平衡滑条上按 OK → 菜单(≡) → OK → 菜单(≡) → OK → 菜单(≡)，出现黄色 M 后再按一次菜单进工厂菜单",
            "方法三续：工厂菜单里记下「To Fac」原值（常见为 U），临时改成 M，关机再开机；重启后进「设置 → 关于 / 本机信息」，用 USB 鼠标点「版本号 / Build」7 次，再打开 USB / 无线调试",
            "方法三收尾：连上后回工厂菜单，把「To Fac」恢复成刚才记下的原值，不要改其他工厂参数",
        ),
        note = "三条方法按机型/固件三选一，不要连着全做；只有方法三要动工厂参数。部分海信机型还要去「系统设置 → 通用 → 安全」关掉「应用安装限制」，否则装不上第三方应用。",
        mouseHint = "遥控器点不动时再用 USB 鼠标：VIDAA 原生设置里遥控器通常只能移动焦点，确认键经常失效。",
    ),
    AdbGuide(
        brand = "创维 / 酷开",
        keywords = listOf("skyworth", "coocaa", "创维", "酷开"),
        steps = listOf(
            "方法一：本机信息界面 → 遥控器输入「上、上、下、下、左、右、左、右」→ 打开工厂菜单 → 通用设置 → ADB 开关（弹密码框时输 123456，不行再试 1234 / 0000 / 6888）",
            "方法二：系统设置 → 关于电视 → 连续点击「软件版本号」7 次 → 开发者选项 → 打开 USB 调试",
        ),
        note = "部分批次单纯连点版本号无效，工厂菜单法最稳；弹密码框这步别漏。",
        mouseHint = "创维/酷开这批遥控焦点经常跳不走、勾不上，接 OTG 或蓝牙鼠标直接点。",
    ),
    AdbGuide(
        brand = "海尔",
        keywords = listOf("haier", "海尔"),
        steps = listOf(
            "进入信源界面",
            "依次按「信源键 + 左、左、右、右」",
            "出现 ADB 开关后打开",
        ),
    ),
    AdbGuide(
        brand = "微鲸",
        keywords = listOf("whaley", "微鲸"),
        steps = listOf(
            "设置 → 安全 → ADB 调试",
            "打开开关",
        ),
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
        brand = "华为智慧屏（鸿蒙）",
        keywords = listOf("huawei", "华为", "harmony", "鸿蒙"),
        steps = listOf(
            "设置 → 关于本机 → 连续点击「版本号」7 次，激活开发者模式",
            "设置 → 系统和更新 → 开发人员选项",
            "打开「无线调试」（鸿蒙里不叫网络调试）",
        ),
        note = "鸿蒙智慧屏叫「无线调试」，屏幕上会给出 IP 和端口，那个端口不是 5555，别硬填 5555，照屏幕上的填。部分机型根本不提供开关，找不到就是没开放。",
    ),
    AdbGuide(
        brand = "荣耀智慧屏",
        keywords = listOf("honor", "荣耀"),
        steps = listOf(
            "设置 → 系统和更新 → 开发人员选项（路径以机型实际为准）",
            "打开无线调试 / ADB 调试，记下屏幕上的端口",
        ),
        note = "荣耀独立之后菜单跟华为不一样了，别照搬华为路径；也有的机型走「设置 → 关于 → 连点版本号」。",
    ),
    AdbGuide(
        brand = "东芝",
        keywords = listOf("toshiba", "东芝"),
        steps = listOf(
            "国内东芝多为海信代工：菜单 → 声音设置 → 平衡 → 输入 0532 进工厂模式",
            "工厂模式里打开 ADB，回设置开 USB 调试",
        ),
        note = "按海信那条试，不行再看「设置 → 关于」连点版本号。",
    ),
    AdbGuide(
        brand = "飞利浦 / 松下 / 夏普",
        keywords = listOf("philips", "飞利浦", "panasonic", "松下", "sharp", "夏普"),
        steps = listOf(
            "设置 → 关于 → 连续点击版本号 / 构建号 7 次",
            "回上一级找「开发者选项」，打开 USB 调试 / ADB 调试",
        ),
        note = "这几个牌子的安卓款路径接近原生安卓；国内型号多是代工，找不到就在设置里搜「开发」。",
    ),
    AdbGuide(
        brand = "乐视",
        keywords = listOf("letv", "乐视"),
        steps = listOf(
            "信号源 → 输入 2580 进入工程模式",
            "其他 → 页面底部「ADB 调试」→ 开启并重启电视",
        ),
    ),

    // ── 盒子 ──────────────────────────────────────────────
    AdbGuide(
        brand = "天猫魔盒",
        keywords = listOf("tmall", "天猫", "m13", "m17", "m19"),
        steps = listOf(
            "设置 → 关于 → 连续点击「版本号」7 次（部分固件是点「系统信息」里的版本号）",
            "回设置找「开发者选项」→ 打开 USB 调试 / ADB 调试",
        ),
        note = "魔盒固件把开发者选项藏得比较深，有的要在「通用设置 → 系统信息」里连点；端口通常 5555。",
    ),
    AdbGuide(
        brand = "小米盒子",
        keywords = listOf("mitv", "小米盒子", "mibox", "mdz"),
        steps = listOf(
            "设置 → 账号与安全 → 「ADB 调试」打开",
            "或者：设置 → 关于 → 连点版本号 7 次 → 开发者选项 → USB 调试",
        ),
        note = "小米盒子跟小米电视同一套系统，路径一样；第一次连接要在电视上点允许。",
    ),
    AdbGuide(
        brand = "当贝盒子",
        keywords = listOf("dangbei", "当贝", "dbx"),
        steps = listOf(
            "设置 → 关于本机 → 连续点击「版本号」7 次",
            "回设置找「开发者选项」→ 打开 ADB 调试",
        ),
        note = "当贝盒子多数型号可以直接开；打开后端口一般是 5555。",
    ),
    AdbGuide(
        brand = "腾讯极光盒子",
        keywords = listOf("tencent", "腾讯", "极光", "lb"),
        steps = listOf(
            "设置 → 关于 → 连点「版本号」7 次开启开发者模式",
            "开发者选项 → 打开 USB 调试 / 网络调试",
        ),
        note = "极光盒子部分型号重启后会关掉网络调试，装完就别让盒子断电。",
    ),
    AdbGuide(
        brand = "创维盒子 / 企鹅极光",
        keywords = listOf("skyworth box", "创维盒子", "企鹅极光"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项里打开 ADB；找不到就按创维电视那套方向键组合进工厂菜单（密码 123456）",
        ),
        note = "跟创维电视一个系统，电视上那条工厂菜单方法在这里也适用。",
        mouseHint = "遥控点不动的批次接 OTG 鼠标。",
        category = GuideCategory.BOX,
    ),
    AdbGuide(
        brand = "海信盒子",
        keywords = listOf("hisense box", "海信盒子"),
        steps = listOf(
            "设置 → 关于 → 连续按数字键 / 确认键 7 次",
            "开发者选项 → 打开 USB 调试",
        ),
        note = "海信盒子的开发者选项在「系统 → 高级」里，跟海信电视一致。",
        category = GuideCategory.BOX,
    ),
    AdbGuide(
        brand = "华为盒子",
        keywords = listOf("huawei box", "华为盒子", "荣耀盒子"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项 → 打开 USB 调试 / 无线调试",
        ),
        note = "老款华为盒子多数是 Android 系统，可以开；鸿蒙新款按智慧屏那条走，端口不是 5555。",
        category = GuideCategory.BOX,
    ),
    AdbGuide(
        brand = "百度影棒",
        keywords = listOf("baidu", "百度", "影棒"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项 → 打开 USB 调试",
        ),
        note = "影棒系统很老（Android 4.x），只支持老式 ADB，部分固件没有网络调试，只能 USB。",
        category = GuideCategory.BOX,
    ),
    AdbGuide(
        brand = "运营商 IPTV 盒子",
        keywords = listOf("iptv", "移动盒子", "电信盒子", "联通盒子", "cmcc", "zte", "华为悦盒"),
        steps = listOf(
            "先进设置 → 关于，连点版本号 7 次看有没有开发者选项",
            "没有的话进工程模式：设置页按遥控器输入密码，常见 10086 / 6321 / 10010 / 10000（各家不同）",
            "工程模式里找「ADB 调试 / 本地调试」打开",
        ),
        note = "运营商盒子大多被锁，工程模式密码各家不同，开不出来的情况很常见，不保证能开；能开的话端口一般还是 5555。",
        category = GuideCategory.BOX,
    ),
    AdbGuide(
        brand = "外贸盒子（X96 / H96 / T95）",
        keywords = listOf("x96", "h96", "t95", "tx3", "外贸"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项 → 打开 USB 调试 / 网络调试（有的叫 ADB over network）",
        ),
        note = "外贸盒子端口经常不是 5555，开了调试后用「发现」让它扫，或者用端口扫描找；系统多为原生安卓，最省事的一类。",
        category = GuideCategory.BOX,
    ),
    AdbGuide(
        brand = "杂牌公版盒子",
        keywords = listOf("android box", "公版", "杂牌"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项 → 打开 USB 调试；找不到就去「更多设置」里翻",
        ),
        note = "公版固件基本是原生安卓路径；端口不确定就扫描。",
        category = GuideCategory.BOX,
    ),

    // ── 投影 ──────────────────────────────────────────────
    AdbGuide(
        brand = "极米（GMUI）",
        keywords = listOf("xgimi", "极米", "gmui"),
        steps = listOf(
            "设置 → 关于 → 连续点击「版本号」7 次",
            "回设置找「开发者选项」→ 打开 ADB 调试",
        ),
        note = "极米 GMUI 的开发者选项在「系统设置」里；打开后端口一般 5555。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "坚果（JMGO）",
        keywords = listOf("jmgo", "坚果"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项 → 打开 USB 调试",
        ),
        note = "坚果部分型号把 ADB 开关放在「系统 → 高级设置」；找不到就在设置里搜「开发」。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "当贝投影",
        keywords = listOf("dangbei projector", "当贝投影"),
        steps = listOf(
            "设置 → 关于本机 → 连点版本号 7 次",
            "开发者选项 → 打开 ADB 调试",
        ),
        note = "跟当贝盒子同一套系统。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "峰米 / 光峰",
        keywords = listOf("fengmi", "峰米", "appotronics", "光峰"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项 → 打开 USB 调试 / 网络调试",
        ),
        note = "峰米用的是自家的 FengOS，部分型号没有开放 ADB 开关，找不到就换 USB 试。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "小米投影",
        keywords = listOf("xiaomi projector", "小米投影", "米家投影"),
        steps = listOf(
            "设置 → 账号与安全 → 打开「ADB 调试」",
            "或者设置 → 关于 → 连点版本号 7 次 → 开发者选项 → USB 调试",
        ),
        note = "跟小米电视同一个系统，路径一样。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "创维投影（JUOS）",
        keywords = listOf("juos", "创维投影", "酷开投影"),
        steps = listOf(
            "设置 → 声音 → 声音平衡，停在这一项别动",
            "连按遥控器「菜单」键，进工程设置",
            "把其中一项的值改成字母 M",
            "重启投影",
            "设置 → 系统管理 → 用 OTG / 蓝牙鼠标把「开发者模式」点开（遥控器点不动）",
            "回开发者选项打开 ADB / USB 调试",
        ),
        note = "这条是实测唯一能开的路径，遥控器在「开发者模式」那一步基本点不动，必须鼠标。",
        mouseHint = "全程建议接 OTG 鼠标：遥控焦点跳不走、勾选框勾不上是 JUOS 的常态。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "爱普生 / 明基 / 优派 / 宏碁（安卓款）",
        keywords = listOf("epson", "爱普生", "benq", "明基", "viewsonic", "优派", "acer", "宏碁"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "开发者选项 → 打开 USB 调试 / ADB",
        ),
        note = "只对安卓款有效；这四个牌子的非安卓型号（自家系统）用不了，判断口径见「不支持」那一类。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "激光电视",
        keywords = listOf("激光电视", "laser tv"),
        steps = listOf(
            "先看系统是不是安卓：设置里有没有「应用」列表、能不能装 APK",
            "是安卓就按对应品牌走（海信 → 0532，长虹 → 连点版本号，极米/坚果 → 开发者选项）",
        ),
        note = "激光电视只是显示方式不同，系统还是各家电视系统，按品牌套。",
        category = GuideCategory.PROJECTOR,
    ),
    AdbGuide(
        brand = "投影通用",
        keywords = listOf("投影", "projector"),
        steps = listOf(
            "设置 → 关于 → 连点版本号 7 次",
            "回设置找「开发者选项 / 高级设置」→ 打开 USB 调试或网络调试",
            "遥控点不动就接 OTG / 蓝牙鼠标",
        ),
        category = GuideCategory.PROJECTOR,
    ),

    // ── 不支持 ────────────────────────────────────────────
    AdbGuide(
        brand = "三星（Tizen）",
        keywords = listOf("samsung", "三星", "tizen"),
        steps = listOf(
            "三星电视用的是 Tizen 系统，不是安卓",
            "没有 ADB、装不了安卓 APK，这个工具对它无效",
        ),
        note = "判断口径：设置里没有「应用」列表、不能安装 APK，就不是安卓。",
        category = GuideCategory.UNSUPPORTED,
    ),
    AdbGuide(
        brand = "LG（webOS）",
        keywords = listOf("lg", "webos"),
        steps = listOf(
            "LG 电视用的是 webOS 系统，不是安卓",
            "没有 ADB、装不了安卓 APK，这个工具对它无效",
        ),
        note = "webOS 有自己的开发者模式，但跟 ADB 无关，本工具用不上。",
        category = GuideCategory.UNSUPPORTED,
    ),
    AdbGuide(
        brand = "非安卓老电视",
        keywords = listOf("老电视", "非安卓"),
        steps = listOf(
            "看设置里有没有「应用 / 应用商店」并且能装 APK",
            "没有就是非智能或非安卓系统，装不了橙龙桌面",
        ),
        note = "这种电视只能外接一个安卓盒子（天猫魔盒、小米盒子、当贝盒子等），把我们装到盒子上。",
        category = GuideCategory.UNSUPPORTED,
    ),

    // ── 通用 ──────────────────────────────────────────────
    AdbGuide(
        brand = "其它品牌 / 通用",
        keywords = emptyList(),
        steps = listOf(
            "设置里找「关于电视 / 关于本机」，连续点击版本号 7 次开启开发者选项",
            "开发者选项里打开 USB 调试 / 网络调试 / ADB 调试",
            "找不到的话，试遥控器输入 0532、2008、2580、123456 这类工厂菜单密码",
        ),
        note = "遥控器点不动就接 OTG / 蓝牙鼠标。",
        category = GuideCategory.GENERAL,
    ),
    AdbGuide(
        brand = "不知道自己是什么系统",
        keywords = listOf("unknown", "未知"),
        steps = listOf(
            "打开设置，看有没有「应用」或「应用商店」，能不能装第三方 APK",
            "能装 = 安卓，按上面品牌找；不能装 = 非安卓，装不了",
        ),
        note = "实在判断不了，就试一次安装：安装失败且提示「不是安卓包」就是非安卓系统。",
        category = GuideCategory.GENERAL,
    ),
)

/** 连不上排查清单：一条症状对一条处置，别只报「连不上」。 */
internal data class GuideTroubleshoot(val title: String, val detail: String)

internal val adbTroubleshoot: List<GuideTroubleshoot> = listOf(
    GuideTroubleshoot(
        "电视已经开了 ADB，工具还是连不上",
        "先把电视重启一次（关机再开机，或拔电源等 10 秒），开机后再点「连接」。粉丝反馈这条最常解决问题：开关虽然打开了，" +
            "但调试服务（adbd）没真正起来，重启等于让它随开机重新拉起。重启后若 ADB 开关复位，去开发者选项重新打开即可。",
    ),
    GuideTroubleshoot(
        "电视上没有弹「是否允许 USB 调试」",
        "先到开发者选项里「撤销 USB 调试授权」，再关掉再打开 USB 调试；还不行就在工程模式/开发者选项里找 adbd 重启，或者重启电视。",
    ),
    GuideTroubleshoot(
        "只开了 USB 调试，没开网络调试",
        "USB 调试只管接线，无线连必须要「网络调试 / 无线调试 / ADB over network」也打开，两个都要开。",
    ),
    GuideTroubleshoot(
        "手机连 5G Wi-Fi、电视连 2.4G",
        "两个 SSID 常见被路由器隔离成两个网段，把手机也切到电视那个 2.4G，或反过来。",
    ),
    GuideTroubleshoot(
        "路由器开了 AP 隔离 / 访客网络",
        "AP 隔离会让同 Wi-Fi 的设备互相不可达：关掉「AP 隔离 / 无线隔离 / 访客网络隔离」，别连访客 SSID。",
    ),
    GuideTroubleshoot(
        "接了二级路由，两台设备不同网段",
        "电视在 192.168.0.x、手机在 192.168.1.x 这种连不上：把电视接到主路由，或把二级路由改成 AP 模式。",
    ),
    GuideTroubleshoot(
        "电视 IP 被 DHCP 换了",
        "路由器里给电视绑静态 IP（DHCP 保留），以后地址不变；工具里也记住上次能连的地址。",
    ),
    GuideTroubleshoot(
        "电视里的安全软件拦了 5555",
        "部分电视自带安全中心会拦调试端口，先把「安全防护 / 端口保护」关掉再连。",
    ),
    GuideTroubleshoot(
        "重启电视后 ADB 又关了",
        "部分 ROM 重启就复位 ADB 开关，每次开机都要去开发者选项重新打开。",
    ),
    GuideTroubleshoot(
        "外贸盒子 / 老公版端口不是 5555",
        "这类设备端口随机，用工具里的「发现」扫一遍，或者用端口扫描找开着的调试端口。",
    ),
    GuideTroubleshoot(
        "运营商 IPTV 盒子开不了调试",
        "运营商盒子大多被锁：进工程模式（密码常见 10086 / 6321 / 10010 / 10000）找「ADB 调试 / 本地调试」，不保证能开。",
    ),
    GuideTroubleshoot(
        "开发者选项里根本没有 ADB 开关",
        "说明这个固件没开放 ADB，只能换思路：USB 线连（如果支持）、或者把桌面装到外接盒子上。",
    ),
    GuideTroubleshoot(
        "android 11+ 电视提示要配对码",
        "这是「无线调试」新协议：电视上点「使用配对码配对设备」，把屏幕给的 IP:端口 和 6 位码填到工具的「配对」里。" +
            "注意：Android 14 的电视（TCL MT9655、小米 MFTR0/MFFU0、极米 RS20 等）配对这一步很可能直接失败（协议对不上，报 protocol fault），" +
            "这时用双公头 USB 线把电视和电脑接上，在电视弹窗点允许调试，再 adb tcpip 5555，之后就能正常连。" +
            "配对成功也还有一道：从屏幕给的端口要换成无线调试页里的「IP:端口」，配对端口不能直接连。",
    ),
    GuideTroubleshoot(
        "连上了但一会儿就断",
        "电视进待机/息屏会掐掉调试连接：关掉自动待机与省电，或连上后先别关电视。",
    ),
    GuideTroubleshoot(
        "手机连不上但电脑 adb 能连",
        "说明电视没问题、是手机侧被限：检查手机是否开了「限制后台数据 / 省电模式」，关掉后重连。",
    ),
)

/** 按品牌关键字挑一条引导；认不出来就给通用那条。 */
internal fun guideFor(brand: String, model: String = ""): AdbGuide {
    val text = (brand + " " + model).lowercase()
    val hit = adbGuides.firstOrNull { guide -> guide.keywords.any { it in text } }
    if (hit != null) return hit
    return adbGuides.last { it.category == GuideCategory.GENERAL }
}

/** 搜索：品牌名、步骤、备注、鼠标提示任一命中就算。 */
internal fun searchGuides(query: String, category: GuideCategory? = null): List<AdbGuide> {
    val q = query.trim().lowercase()
    return adbGuides.filter { g ->
        (category == null || g.category == category) &&
            (q.isEmpty() || g.brand.lowercase().contains(q) ||
                g.steps.any { it.lowercase().contains(q) } ||
                g.note.lowercase().contains(q) || g.mouseHint.lowercase().contains(q))
    }
}

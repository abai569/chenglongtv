package app.orchard.manager

/**
 * 连接失败排障：把「连不上」拆成四类真实原因，各给一套能照着做的引导。
 *
 * 四类（都按现场事实判，不猜）：
 *  - 无线调试端口是随机的：Android 11+ 的无线调试每次开关都换端口，5555 根本没监听；
 *  - 配对码新协议：同一类固件要求先配对（6 位码 + 屏幕上的 IP:端口），直接连会被拒；
 *  - 路由器设备隔离：手机和电视在同一 Wi-Fi 但互相不可达（AP 隔离 / 访客网络 / 不同网段）；
 *  - 待机断连：已经连上了，电视待机/省电策略把调试连接掐掉。
 */
internal enum class ConnectSymptom(val label: String) {
    RANDOM_PORT("调试端口是随机的（不是 5555）"),
    ADBD_NOT_READY("调试服务还没起来（端口没在监听）"),
    PAIRING_REQUIRED("这是无线调试的配对端口，要先配对"),
    AP_ISOLATION("手机连不到电视：路由器把两台设备隔开了"),
    STANDBY_DROP("连上又断了：电视待机把调试连接掐掉了"),
    UNKNOWN("认不出具体是哪一类，按通用步骤排查"),
}

internal data class ConnectFacts(
    /** 用户填的地址，如 10.0.0.191:5555。 */
    val address: String,
    /** 目标端口。 */
    val port: Int,
    /** 是不是已经按加密（TLS）方式连。 */
    val tlsMode: Boolean,
    /** 失败原因原文。 */
    val reason: String,
    /** 目标端口现在还通不通（null = 没测）。 */
    val portOpen: Boolean? = null,
    /** 5555 通不通（只在不等于目标端口时测）。 */
    val legacyPortOpen: Boolean? = null,
    /** 连接过程中曾经连上过（后面又断了）。 */
    val connectedThenDropped: Boolean = false,
    /** mDNS 里看见过 _adb-tls-pairing 服务。 */
    val pairingServiceSeen: Boolean = false,
)

internal object ConnectDiagnosis {

    fun judge(f: ConnectFacts): Pair<ConnectSymptom, List<String>> {
        val r = f.reason.lowercase()
        val pairingWord = listOf("加密", "无线调试", "配对", "pairing", "tls").any { it in f.reason } ||
            listOf("pairing", "tls", "auth").any { it in r }

        // ① 连上过又断：待机/省电。
        if (f.connectedThenDropped) {
            return ConnectSymptom.STANDBY_DROP to listOf(
                "电视连上之后又断开了：多半是电视进了待机/息屏，把调试连接一起掐了。",
                "电视设置里把「自动待机 / 休眠 / 省电」关掉或调长，插电用；",
                "用遥控器按一下让电视醒着，再点一次「连接」；",
                "如果必须让它待机，就连上后先别关电视，装完再关。",
            )
        }

        // ② 配对端口 / 无线调试新协议。
        if (f.pairingServiceSeen || pairingWord) {
            return ConnectSymptom.PAIRING_REQUIRED to listOf(
                "电视上的调试是「无线调试」新协议：要先用 6 位配对码配对，再连它的「IP:端口」。",
                "电视上：设置 → 开发者选项 → 无线调试 → 「使用配对码配对设备」，屏幕会给出 IP:端口 和 6 位码；",
                "手机上：点连接卡右边的「配对」，把那个 IP:端口 和 6 位码填进去；",
                "配对成功后端口会变，点「连接」让它自动找（或点「发现」用 mDNS 搜）。",
                "如果配对一直失败：Android 14 的电视（TCL MT9655、小米 MFTR0/MFFU0、极米 RS20）这一步常见报 protocol fault，" +
                    "换成双公头 USB 线连电视和电脑，电视弹窗点允许，再 adb tcpip 5555，之后按普通 IP:5555 连。",
            )
        }

        // ③ 端口随机：目标端口不通，但 5555 通/或者 5555 也不通且端口不是 5555。
        if (f.port != 5555 && f.portOpen == false && !pairingWord) {
            if (f.legacyPortOpen == true) {
                return ConnectSymptom.RANDOM_PORT to listOf(
                    "你填的 $f.port 端口现在没人监听，但 5555 是通的。",
                    "把地址改成 ${hostOf(f.address)}:5555 再点「连接」；",
                    "新款电视每次开关调试后端口会变，端口以电视「无线调试」页上显示的为准。",
                )
            }
            return ConnectSymptom.RANDOM_PORT to listOf(
                "你填的 $f.port 端口不通，5555 也不通：这台电视的调试端口每次开机都可能变。",
                "电视上打开「无线调试」，里面显示的「IP 地址和端口」就是这次要填的；",
                "点「发现」让它自动搜（走 mDNS，能躲开随机端口）。",
            )
        }

        // ③b 端口没监听，但主机是通的：ADB 开关开了，调试服务（adbd）还没起来。
        // 和「路由器隔离」是两回事——隔离是不通/超时；refused 说明主机可达，只是没人监听这个端口。
        // 粉丝反馈「开了 ADB 要重启电视才能连」就是这一类。
        val refused = "refused" in r || f.reason.contains("拒绝") || f.reason.contains("没在监听")
        if (f.port == 5555 && refused) {
            return ConnectSymptom.ADBD_NOT_READY to listOf(
                "电视的调试端口 5555 没在监听：ADB 开关是打开了，但调试服务（adbd）还没起来。",
                "先等十几秒再点一次「连接」，刚打开开关时它需要一点时间；",
                "还是不行：在电视设置里把「USB 调试 / ADB」关一次再打开，等于让调试服务重启，不用重启整台电视；",
                "都不行就把电视重启一次（关机再开机，或拔电源等 10 秒），开机后再点「连接」——重启等于让调试服务随开机重新拉起；重启后开关若复位，去开发者选项重新打开即可。",
            )
        }

        // ④ 设备隔离：端口不通 + 超时/不可达。
        val timeout = listOf("timed out", "超时", "unreachable", "No route", "connect failed").any { it in r }
        if (f.portOpen == false && timeout) {
            return ConnectSymptom.AP_ISOLATION to listOf(
                "电视这个端口连不上（${f.reason.take(60)}）。",
                "确认手机和电视连的是同一个 Wi-Fi（不是访客网络、不是 5G/2.4G 两套隔离的 SSID）；",
                "路由器里关掉「AP 隔离 / 无线隔离 / 访客网络隔离」，或把手机和电视放到同一网段；",
                "手机上用浏览器打开 http://${hostOf(f.address)} 试试，打不开基本就是被隔离了。",
            )
        }

        // ⑤ 兜底。
        return ConnectSymptom.UNKNOWN to listOf(
            "确认电视 IP 和调试端口（新款电视端口随机，以电视「无线调试」页为准）；",
            "电视上第一次连接会弹「是否允许 USB 调试」，用遥控器点允许；",
            "电视和手机要在同一个 Wi-Fi，路由器别开设备隔离。",
        )
    }

    private fun hostOf(address: String): String =
        address.trim().substringBefore(':').ifBlank { address.trim() }
}

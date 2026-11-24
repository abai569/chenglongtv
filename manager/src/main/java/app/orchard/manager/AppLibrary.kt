package app.orchard.manager

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * 应用识别资料库：电视上的包名 → 「中文名 + 这是什么 + 要不要留着」。
 *
 * 三层，一层比一层旧，永远不空转：
 *  1. 在线 `app-labels.json`（gitee / gh-proxy / raw.githubusercontent 三个源依次试），拉到就写缓存；
 *  2. 本地缓存（上次拉到的原文，断网时继续用）；
 *  3. 内置表 [builtin]（我们自己维护，跟 APK 一起发，离线也有）。
 * 另外还有一层「机型库说明」兜底：[readProfileNotes] 把 assets 里 device_profiles 的英文说明
 * 按包名汇总，内置表里没有的包至少能显示一句这是什么。
 *
 * 只做展示，不改任何清理/保护判定：真正的保护仍在 cleanupProtectedReason 那套规则里，
 * 这里的「建议保留」只是提前告诉用户停掉会失去什么。
 */
internal data class AppInfo(
    val name: String,
    val usage: String = "",
    /** 非空 = 建议保留，值为原因（例如「原厂桌面，停用会黑屏」）。 */
    val protectReason: String = "",
)

internal object AppLibrary {

    /** 内置表：我们自己的中文名与用途，离线也能用。按包名字母序。 */
    private val builtin: Map<String, AppInfo> = mapOf(
        "android" to AppInfo("Android 系统框架", "", ""),
        "android.autoinstalls.config.hisense.xiaoyushan" to AppInfo("出厂预装配置", "出厂自动装应用的配置器", ""),
        "app.chenglong.tv" to AppInfo("橙龙桌面", "我们的桌面", "我们自己的应用"),
        "app.chenglong.tv.lite" to AppInfo("橙龙桌面 Lite", "我们的轻量桌面", "我们自己的应用"),
        "app.orchard.manager" to AppInfo("橙龙桌面工具", "手机端工具（一般不在电视上）", "我们自己的应用"),
        "app.orchard.tv" to AppInfo("橙龙桌面", "我们的桌面", "我们自己的应用"),
        "app.orchard.tv.lite" to AppInfo("橙龙桌面 Lite", "我们的轻量桌面", "我们自己的应用"),
        "com.aispeech.dui.dds.tvassistant" to AppInfo("思必驰语音助手", "第三方语音后台", ""),
        "com.amazon.amazonvideo.livingroom" to AppInfo("Prime Video", "", ""),
        "com.android.bluetooth" to AppInfo("蓝牙", "蓝牙遥控器、蓝牙音箱都靠它", "蓝牙服务，停了蓝牙遥控器和蓝牙音箱都用不了"),
        "com.android.chrome" to AppInfo("Chrome 浏览器", "", ""),
        "com.android.managedprovisioning" to AppInfo("系统组件 · 设备管理", "企业/家长管控模式", "系统关键组件，停用会影响电视基础功能"),
        "com.android.packageinstaller" to AppInfo("系统安装器", "安装应用用", ""),
        "com.android.pacprocessor" to AppInfo("系统组件 · 代理脚本", "网络代理脚本处理", "系统关键组件，停用会影响电视基础功能"),
        "com.android.permissioncontroller" to AppInfo("权限管理", "应用授权", ""),
        "com.android.providers.downloads" to AppInfo("系统下载服务", "下载文件用它", ""),
        "com.android.providers.settings" to AppInfo("系统配置库", "保存电视的所有设置项", ""),
        "com.android.provision" to AppInfo("首次开机引导", "新机首次开机时的配对/引导页", ""),
        "com.android.proxyhandler" to AppInfo("系统组件 · 代理处理", "网络代理", "系统关键组件，停用会影响电视基础功能"),
        "com.android.settings" to AppInfo("系统设置", "电视的设置菜单", ""),
        "com.android.shell" to AppInfo("系统调试外壳", "ADB 命令的执行者", ""),
        "com.android.systemui" to AppInfo("系统界面", "状态栏、音量条等系统界面", ""),
        "com.android.tv.settings" to AppInfo("电视设置", "电视的设置菜单", ""),
        "com.android.vending" to AppInfo("Play 商店", "装应用、更新应用", ""),
        "com.android.webview" to AppInfo("网页组件", "内置网页视图，很多应用要用", ""),
        "com.android.wechathci" to AppInfo("微信电视", "电视版微信互联，用不到删", ""),
        "com.apple.atve.androidtv.appletv" to AppInfo("Apple TV", "", ""),
        "com.coocaa.activecenter" to AppInfo("激活中心", "会员激活入口", ""),
        "com.coocaa.app_browser" to AppInfo("酷开浏览器", "内置浏览器", ""),
        "com.coocaa.factory" to AppInfo("工厂菜单", "售后维修菜单，别动", ""),
        "com.coocaa.guide" to AppInfo("新手引导", "开机引导，装完就不用了", ""),
        "com.coocaa.mall" to AppInfo("酷开商城", "购物入口", ""),
        "com.coocaa.os.customerservice" to AppInfo("在线客服", "客服入口", ""),
        "com.coocaa.screensaver" to AppInfo("电视画报", "屏保/画报广告", ""),
        "com.coocaa.sky.ccapi" to AppInfo("支付中心", "电视内购付款用", ""),
        "com.coocaa.sysreport" to AppInfo("酷开数据上报", "使用数据回传", ""),
        "com.coocaa.teampresent" to AppInfo("帮助与反馈", "客服入口", ""),
        "com.coocaa.tvmanager" to AppInfo("电视管家", "创维自带清理/加速", ""),
        "com.crunchyroll.crunchyroid" to AppInfo("Crunchyroll", "", ""),
        "com.dangbei.tvlauncher" to AppInfo("当贝桌面", "第三方电视桌面", "第三方桌面（声明了 HOME），停用会黑屏"),
        "com.dianshijia.tv" to AppInfo("电视家", "第三方电视直播应用", ""),
        "com.disney.disneyplus" to AppInfo("Disney+", "", ""),
        "com.duokan.airkan.tvbox" to AppInfo("多看投屏", "投屏接收端，不用投屏可删", ""),
        "com.duokan.videodaily" to AppInfo("视频画报", "屏保推广告视频", ""),
        "com.google.android.apps.mediashell" to AppInfo("Chromecast 内置接收端", "停用后手机投屏到电视就用不了", "停用后手机投屏到电视就用不了"),
        "com.google.android.apps.tv.launcherx" to AppInfo("Google TV 原厂桌面", "", ""),
        "com.google.android.gms" to AppInfo("Google 基础服务", "账号、投屏、商店都依赖它", ""),
        "com.google.android.gsf" to AppInfo("Google 服务框架", "", ""),
        "com.google.android.inputmethod.latin" to AppInfo("Gboard 输入法", "", ""),
        "com.google.android.packageinstaller" to AppInfo("Google 安装器", "安装应用用", ""),
        "com.google.android.play.games" to AppInfo("Google Play 游戏", "", ""),
        "com.google.android.tts" to AppInfo("Google 语音朗读", "", ""),
        "com.google.android.tv.remote.service" to AppInfo("Android TV 手机遥控服务", "", ""),
        "com.google.android.tvlauncher" to AppInfo("Android TV 原厂桌面", "", ""),
        "com.google.android.webview" to AppInfo("网页组件", "内置网页视图，很多应用要用", ""),
        "com.google.android.youtube.tv" to AppInfo("YouTube", "", ""),
        "com.google.android.youtube.tvkids" to AppInfo("YouTube Kids", "", ""),
        "com.google.android.youtube.tvmusic" to AppInfo("YouTube Music", "", ""),
        "com.hisense.app.logreport" to AppInfo("日志上报", "日志收集服务，纯后台", ""),
        "com.hisense.ar.baike" to AppInfo("AR 百科", "预装小功能", ""),
        "com.hisense.autotest" to AppInfo("出厂自动测试", "生产线测试工具，对用户没用", ""),
        "com.hisense.business.ad" to AppInfo("海信广告 SDK", "开机/桌面广告", ""),
        "com.hisense.childlock" to AppInfo("儿童锁", "家长控制，家里有小孩别删", ""),
        "com.hisense.demonstrate" to AppInfo("卖场演示模式", "商场演示用，家用可删", ""),
        "com.hisense.electronictutorial" to AppInfo("电子说明书", "说明书 App", ""),
        "com.hisense.hitv.das" to AppInfo("数据上报", "使用数据上报（DasApp），纯后台", ""),
        "com.hisense.hitv.hicloud.account" to AppInfo("会员中心", "会员营销/续费弹窗来源", ""),
        "com.hisense.hitv.payment" to AppInfo("支付中心", "电视内购付款用", ""),
        "com.hisense.hotelmenu" to AppInfo("酒店模式", "酒店定制功能，家用可删", ""),
        "com.hisense.logupload" to AppInfo("日志上传", "日志回传", ""),
        "com.hisense.msvoicetome" to AppInfo("语音听写", "语音转文字", ""),
        "com.hisense.myapplication" to AppInfo("海信屏保", "DayDream 屏保，用 Aerial 后可删", ""),
        "com.hisense.platformreport" to AppInfo("海信数据上报", "使用数据回传", ""),
        "com.hisense.remoteupgrade" to AppInfo("遥控器监测/升级", "管遥控器状态和固件", "系统关键组件，停用会影响电视基础功能"),
        "com.hisense.service.ad" to AppInfo("海信广告服务", "广告下发", ""),
        "com.hisense.service.message" to AppInfo("通知中心", "系统营销弹窗/通知", ""),
        "com.hisense.smartimages" to AppInfo("小聚识图", "截图/画面识别，用不到可删", ""),
        "com.hisense.storemode" to AppInfo("卖场模式", "商场演示模式", ""),
        "com.hisense.tv.customerlauncher" to AppInfo("客户桌面组件", "桌面相关组件，别删", "系统关键组件，停用会影响电视基础功能"),
        "com.hisense.tv.familyalbum" to AppInfo("家庭相册", "亲人圈照片共享，不用可删", ""),
        "com.hisense.tv.fitmirror" to AppInfo("健身镜", "预装健身", ""),
        "com.hisense.tv.foodmanage" to AppInfo("菜谱", "预装菜谱", ""),
        "com.hisense.tv.hisremotenow" to AppInfo("RemoteNOW遥控", "手机当遥控器/投屏，不用可删", ""),
        "com.hisense.tv.ota" to AppInfo("系统在线升级", "固件更新", ""),
        "com.hisense.tv.smartsense" to AppInfo("智能感知", "系统感知服务，别删", "系统关键组件，停用会影响电视基础功能"),
        "com.hisense.tv.videochat.social" to AppInfo("视频通话", "预装视频聊天", ""),
        "com.hisense.tv.videoconference" to AppInfo("视频会议", "预装会议 App", ""),
        "com.hisense.tv.weather" to AppInfo("天气", "预装天气", ""),
        "com.hisense.usbupgrade" to AppInfo("U 盘升级", "插 U 盘刷固件用", ""),
        "com.icoolme.tv.weather" to AppInfo("天气", "预装天气", ""),
        "com.iflytek.xiri" to AppInfo("讯飞语音", "语音识别后台", ""),
        "com.intelligent.speech" to AppInfo("智能语音", "语音识别服务", ""),
        "com.iplayer.android.webview" to AppInfo("com.iplayer.android.webview", "内置网页组件（其他厂商），停用后部分应用的网页打不开", "内置网页组件（其他厂商），停用后部分应用的网页打不开"),
        "com.jamdeo.calendar" to AppInfo("日历", "预装日历，没用", ""),
        "com.jamdeo.screensaver" to AppInfo("聚好看屏保", "待机屏保，用 Aerial 后可删", ""),
        "com.jamdeo.tv.fte" to AppInfo("天气/景色组件", "预装小组件", ""),
        "com.jamdeo.tv.mediacenter" to AppInfo("媒体中心", "读 U 盘视频/图片/音乐", ""),
        "com.jamdeo.tv.vod" to AppInfo("聚好看（海信首页）", "VIDAA 的桌面本体", "系统关键组件，停用会影响电视基础功能"),
        "com.keylab.speech.core.vidaa" to AppInfo("语音识别引擎", "语音核心", ""),
        "com.keylab.speech.view.vidaa" to AppInfo("VIDAA 语音界面", "语音助手 UI", ""),
        "com.mediatek.speakerservice" to AppInfo("com.mediatek.speakerservice", "电视自带扬声器靠它出声，停用后声音可能变小或没声音", "电视自带扬声器靠它出声，停用后声音可能变小或没声音"),
        "com.mediatek.support.webview" to AppInfo("com.mediatek.support.webview", "电视内置网页组件，停用后部分应用的网页打不开", "电视内置网页组件，停用后部分应用的网页打不开"),
        "com.mipay.wallet.tv" to AppInfo("小米钱包", "电视钱包", ""),
        "com.mitv.alarmcenter" to AppInfo("定时提醒", "定时关机/提醒，基本没人用", ""),
        "com.mitv.gallery" to AppInfo("米家相册", "看本地图片视频，可用第三方替代", ""),
        "com.mitv.mivideoplayer" to AppInfo("米家视频播放器", "本地播放核心组件", "系统关键组件，停用会影响电视基础功能"),
        "com.mitv.screensaver" to AppInfo("米家屏保", "待机屏保", ""),
        "com.mitv.shoplugin" to AppInfo("购物插件", "电视购物广告插件", ""),
        "com.mitv.videoplayer" to AppInfo("米家播放器", "本地视频播放组件", "系统关键组件，停用会影响电视基础功能"),
        "com.miui.tv.analytics" to AppInfo("数据统计上报", "偷偷上传你的使用习惯，纯后台", ""),
        "com.netflix.ninja" to AppInfo("Netflix", "", ""),
        "com.plexapp.android" to AppInfo("Plex", "", ""),
        "com.seraphic.browser" to AppInfo("海信浏览器", "VIDAA 内置浏览器", ""),
        "com.shafa.market" to AppInfo("沙发管家", "第三方应用市场", ""),
        "com.skyworth.skymarket" to AppInfo("创维应用市场", "装软件用", ""),
        "com.skyworth.smarthome_tv" to AppInfo("小维智联", "智能家居联动", ""),
        "com.sohu.inputmethod.sogou.tv" to AppInfo("搜狗电视输入法", "输入文字用", "系统关键组件，停用会影响电视基础功能"),
        "com.spocky.projengmenu" to AppInfo("Projectivy 桌面", "", ""),
        "com.spotify.tv.android" to AppInfo("Spotify", "", ""),
        "com.tcl.MultiScreenInteraction_TV" to AppInfo("多屏互动", "手机投屏/互联", ""),
        "com.tcl.android.webview" to AppInfo("com.tcl.android.webview", "TCL 内置网页组件，停用后部分应用的网页打不开", "TCL 内置网页组件，停用后部分应用的网页打不开"),
        "com.tcl.appreciate.art" to AppInfo("艺生活", "预装内容 App", ""),
        "com.tcl.audioplayer" to AppInfo("音乐播放器", "预装播放器", ""),
        "com.tcl.bi" to AppInfo("数据统计", "埋点统计", ""),
        "com.tcl.bootadservice" to AppInfo(
            "TCL/雷鸟 开机广告服务",
            "开机时推送广告、开机自启",
            "粉丝实测：停用后有的 TCL/雷鸟 机型卡在开机 logo 进不去系统，只能恢复出厂或刷机；判断不了就先别停",
        ),
        "com.tcl.browser" to AppInfo("TCL 浏览器", "内置浏览器", ""),
        "com.tcl.dashboard" to AppInfo("仪表盘", "预装工具页", ""),
        "com.tcl.esticker" to AppInfo("贴纸功能", "预装小功能", ""),
        "com.tcl.exhibit" to AppInfo("展台模式", "商场演示", ""),
        "com.tcl.factory.view" to AppInfo("工厂菜单", "售后菜单，别动", ""),
        "com.tcl.ffkaraoke" to AppInfo("全民 K 歌（TCL 版）", "预装 K 歌", ""),
        "com.tcl.gallery" to AppInfo("相册", "预装相册", ""),
        "com.tcl.gamecenter" to AppInfo("T2 游戏中心", "预装游戏", ""),
        "com.tcl.guard" to AppInfo("电视卫士", "所谓杀毒", ""),
        "com.tcl.hearaid" to AppInfo("com.tcl.hearaid", "TCL 听力测试与音量自适应，停用后声音可能变小", "TCL 听力测试与音量自适应，停用后声音可能变小"),
        "com.tcl.initsetup" to AppInfo("开机引导", "首次开机设置，装完就不用了", "首次开机引导，停了可能卡在开机画面"),
        "com.tcl.magiconnectfree" to AppInfo("多屏互联", "手机互联", ""),
        "com.tcl.micmanager" to AppInfo("遥控器麦克风管理", "语音遥控的麦克风开关", ""),
        "com.tcl.miracast" to AppInfo("Miracast 投屏", "安卓投屏", ""),
        "com.tcl.notereminder" to AppInfo("记事提醒", "预装小工具", ""),
        "com.tcl.ocean.instructions" to AppInfo("电子说明书", "说明书 App", ""),
        "com.tcl.partnercustomizer" to AppInfo("运营商定制", "合作方定制入口", ""),
        "com.tcl.smartalexa" to AppInfo("Alexa 集成", "海外版语音助手", ""),
        "com.tcl.t_solo" to AppInfo("预装内容应用", "海外预装", ""),
        "com.tcl.tclmusic" to AppInfo("QQ 音乐（TCL 版）", "预装音乐", ""),
        "com.tcl.tliveplay" to AppInfo("轮播频道", "预装轮播", ""),
        "com.tcl.tshop" to AppInfo("T 惠购", "购物商城", ""),
        "com.tcl.tvweishi" to AppInfo("电视卫士服务", "所谓杀毒后台", ""),
        "com.tcl.ui_mediaCenter" to AppInfo("U 盘文件管理", "读 U 盘用", ""),
        "com.tcl.usercenter" to AppInfo("用户中心", "账号/会员入口", ""),
        "com.tcl.versionUpdateApp" to AppInfo("系统版本更新", "固件更新", ""),
        "com.tcl.videoplayer" to AppInfo("视频播放器", "预装播放器", ""),
        "com.tcl.vod" to AppInfo("TCL 影视", "预装影视入口", ""),
        "com.tcl.waterfall.overseas" to AppInfo("瀑布流推荐", "首页推荐流", ""),
        "com.tcl.wholenetsearch" to AppInfo("全局搜索", "预装搜索", ""),
        "com.teamsmart.videomanager.tv" to AppInfo("SmartTube", "", ""),
        "com.tianci.ad" to AppInfo("酷开开机广告", "开机广告", ""),
        "com.tianci.appstore" to AppInfo("酷开应用商店", "装软件用", ""),
        "com.tianci.autoinstaller" to AppInfo("自动安装服务", "电视自己装应用用", ""),
        "com.tianci.localmedia" to AppInfo("U 盘播放", "读 U 盘视频", ""),
        "com.tianci.push" to AppInfo("酷开推送", "营销消息推送", ""),
        "com.tianci.user" to AppInfo("用户中心", "账号/会员入口", ""),
        "com.ts.launcher" to AppInfo("主页替身", "Home 键替身，把 Home 键直接交回橙龙桌面", "我们自己的应用"),
        "com.vision.aibook" to AppInfo("AI 绘本", "儿童绘本 App", ""),
        "com.vt.ambiencephoto" to AppInfo("氛围照片屏保", "预装屏保", ""),
        "com.xiaomi.account" to AppInfo("小米账号", "登录小米账号", ""),
        "com.xiaomi.account.auth" to AppInfo("小米账号授权", "跟着小米账号服务走", ""),
        "com.xiaomi.gamecenter.sdk.service.mibox" to AppInfo("游戏服务框架", "游戏中心的后台服务", ""),
        "com.xiaomi.mibox.lockscreen" to AppInfo("待机锁屏", "待机时推广告海报", ""),
        "com.xiaomi.mimusic2" to AppInfo("小米音乐", "自带音乐播放器", ""),
        "com.xiaomi.miplay" to AppInfo("米联投屏", "投屏服务", ""),
        "com.xiaomi.mitv.appstore" to AppInfo("小米应用商店", "装软件用的", ""),
        "com.xiaomi.mitv.calendar" to AppInfo("日历", "看日期，用不到可删", ""),
        "com.xiaomi.mitv.handbook" to AppInfo("玩机手册", "说明书电子版", ""),
        "com.xiaomi.mitv.karaoke.service" to AppInfo("K 歌服务", "卡拉 OK 后台，不唱可删", ""),
        "com.xiaomi.mitv.mediaexplorer" to AppInfo("媒体浏览器", "U 盘/文件浏览，用得上别删", ""),
        "com.xiaomi.mitv.pay" to AppInfo("小米支付服务", "同上，支付后台", ""),
        "com.xiaomi.mitv.payment" to AppInfo("小米支付", "电视上买东西付款", ""),
        "com.xiaomi.mitv.remotecontroller.service" to AppInfo("遥控服务", "手机遥控电视/遥控器配对", "系统关键组件，停用会影响电视基础功能"),
        "com.xiaomi.mitv.shop" to AppInfo("小米商城", "卖东西的", ""),
        "com.xiaomi.mitv.smartshare" to AppInfo("小米快传/投屏", "手机投屏到电视的核心，不用可删", ""),
        "com.xiaomi.mitv.tvmanager" to AppInfo("小米电视管家", "清理/加速/应用管理，可用本 App 替代；删了还丢应用商店", ""),
        "com.xiaomi.mitv.tvpush.tvpushservice" to AppInfo("电视推送服务", "推送通知（多为广告）", ""),
        "com.xiaomi.mitv.upgrade" to AppInfo("系统升级", "系统更新", ""),
        "com.xiaomi.screenrecorder" to AppInfo("录屏", "电视录屏工具", ""),
        "com.xiaomi.smarthome.tv" to AppInfo("米家", "控制智能家居，不用米家可删", ""),
        "com.xiaomi.statistic" to AppInfo("统计服务", "数据上报，纯后台", ""),
        "com.xiaomi.tv.gallery" to AppInfo("电视画报", "待机壁纸+广告", ""),
        "com.xiaomi.tweather" to AppInfo("天气", "桌面天气组件的数据源", ""),
        "com.xiaomi.voicecontrol" to AppInfo("小爱同学", "语音助手", ""),
        "com.xm.webcontent" to AppInfo("内容推广服务", "网页广告推送，纯后台", ""),
        "fusion.android.tv.demo" to AppInfo("卖场演示", "零售展示用", ""),
        "mitv.service" to AppInfo("米家底层服务", "系统底层服务，别动", "系统关键组件，停用会影响电视基础功能"),
        "org.droidtv.eum" to AppInfo("飞利浦信号源与遥控服务", "", "飞利浦信号源与遥控服务，停用后遥控和信号源可能失灵"),
        "org.droidtv.settings" to AppInfo("飞利浦系统设置", "", "飞利浦系统设置，停用后改不了电视设置"),
        "org.jellyfin.androidtv" to AppInfo("Jellyfin", "", ""),
        "org.videolan.vlc" to AppInfo("VLC", "", ""),
        "org.xbmc.kodi" to AppInfo("Kodi", "第三方媒体播放器", ""),
        "tv.twitch.android.app" to AppInfo("Twitch", "", ""),
    )

    private const val CACHE_NAME = "app-labels.json"

    private val urls = listOf(
        "https://gitee.com/abai569/orchard-manager-updates/raw/master/app-labels.json",
        "https://gh-proxy.org/https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/app-labels.json",
        "https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/app-labels.json",
    )

    /** 合并后的表：内置为底，在线覆盖名称与说明，保护原因永远保留（在线没写就沿用内置的）。 */
    @Volatile private var merged: Map<String, AppInfo> = builtin
    /** 当前数据来自哪儿，只用于日志：「在线」「缓存」「内置」。 */
    @Volatile private var source = "内置"
    @Volatile private var profileNotes: Map<String, String> = emptyMap()
    @Volatile private var started = false

    /** 开机调一次：读缓存 + 汇总机型库说明。都很快，同步做，界面立刻就能拿到名字。 */
    fun init(context: Context) {
        if (started) return
        started = true
        val cached = runCatching { parseLabels(readCache(context)) }.getOrDefault(emptyMap())
        if (cached.isNotEmpty()) {
            merged = merge(cached)
            source = "缓存"
        }
        profileNotes = runCatching { readProfileNotes(context) }.getOrDefault(emptyMap())
    }

    /** 拉在线版：成功就覆盖内存 + 写缓存；全部失败保留缓存/内置，安静降级。 */
    suspend fun refresh(context: Context, onLog: (String) -> Unit = {}): Unit = withContext(Dispatchers.IO) {
        init(context)
        urls.forEachIndexed { index, url ->
            try {
                val text = OnlineCatalog.fetchSmallText(url)
                val parsed = parseLabels(text)
                if (parsed.isEmpty()) {
                    onLog("· 识别资料第 ${index + 1} 个源解析为空，换下一个")
                    return@forEachIndexed
                }
                merged = merge(parsed)
                source = "在线"
                runCatching { cacheFile(context).writeText(text) }
                onLog("✓ 识别资料库已更新：在线 ${parsed.size} 条，可用 ${merged.size} 个包")
                return@withContext
            } catch (e: Exception) {
                onLog("· 识别资料第 ${index + 1} 个源拉不到：${e.message ?: e.javaClass.simpleName}")
            }
        }
        onLog("· 识别资料库用${source}版：${merged.size} 个包")
        return@withContext
    }

    /** 中文名；没有返回 null（界面回退包名）。 */
    fun nameOf(packageName: String): String? = merged[packageName]?.name?.takeIf { it.isNotBlank() }

    /** 「这是什么」：内置/在线 → 机型库英文说明 → 空串。 */
    fun usageOf(packageName: String): String {
        val own = merged[packageName]?.usage
        if (!own.isNullOrBlank()) return own
        return profileNotes[packageName].orEmpty()
    }

    /** 建议保留的原因；空 = 资料库没标保护。 */
    fun protectReasonOf(packageName: String): String? = merged[packageName]?.protectReason?.takeIf { it.isNotBlank() }

    /** 一条完整资料，界面直接用。查不到返回 null。 */
    fun lookup(packageName: String): AppInfo? {
        val hit = merged[packageName] ?: return null
        val usage = hit.usage.ifBlank { profileNotes[packageName].orEmpty() }
        return hit.copy(usage = usage)
    }

    /** 日志用：这批包里有多少个能叫出中文名。 */
    fun coverage(packages: Collection<String>): String {
        if (packages.isEmpty()) return "识别资料库 ${merged.size} 个包"
        val named = packages.count { nameOf(it) != null }
        return "识别资料库命中 $named/${packages.size} 个中文名（库 ${merged.size} 个包，来自$source）"
    }

    fun size(): Int = merged.size

    fun sourceName(): String = source

    /** 在线表覆盖内置：同名包里在线的名称/说明优先，保护原因在线没写就沿用内置。 */
    private fun merge(online: Map<String, AppInfo>): Map<String, AppInfo> {
        if (online.isEmpty()) return builtin
        val out = HashMap<String, AppInfo>(builtin.size + online.size)
        out.putAll(builtin)
        online.forEach { (pkg, info) ->
            val base = builtin[pkg]
            out[pkg] = AppInfo(
                name = info.name.ifBlank { base?.name.orEmpty() },
                usage = info.usage.ifBlank { base?.usage.orEmpty() },
                protectReason = info.protectReason.ifBlank { base?.protectReason.orEmpty() },
            )
        }
        return out
    }

    /**
     * 解析 `{"version":1,"apps":{"包名":["名称","用途","保留原因"]}}`。
     * 也认对象写法 `{"n":..,"u":..,"p":..}`，方便以后手改；坏条目跳过不抛。
     */
    private fun parseLabels(text: String): Map<String, AppInfo> {
        if (text.isBlank()) return emptyMap()
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
        val apps = root.optJSONObject("apps") ?: return emptyMap()
        val out = HashMap<String, AppInfo>(apps.length())
        val keys = apps.keys()
        while (keys.hasNext()) {
            val pkg = keys.next().trim()
            if (pkg.isEmpty()) continue
            val value = apps.opt(pkg)
            val info = when (value) {
                is JSONArray -> AppInfo(
                    name = value.optString(0).trim(),
                    usage = value.optString(1).trim(),
                    protectReason = value.optString(2).trim(),
                )
                is JSONObject -> AppInfo(
                    name = value.optString("n").trim(),
                    usage = value.optString("u").trim(),
                    protectReason = value.optString("p").trim(),
                )
                is String -> AppInfo(name = value.trim())
                else -> continue
            }
            if (info.name.isBlank()) continue
            out[pkg] = info
        }
        return out
    }

    private fun cacheFile(context: Context): File = File(context.filesDir, CACHE_NAME)

    private fun readCache(context: Context): String {
        val file = cacheFile(context)
        if (!file.isFile || file.length() <= 0L) return ""
        return runCatching { file.readText() }.getOrDefault("")
    }

    /**
     * 机型库里的英文说明按包名汇总（同一个包在多个机型里出现，取最长的一条），
     * 只在启动时读一次。读不到就当没有，不影响别的层。
     */
    private fun readProfileNotes(context: Context): Map<String, String> {
        val text = runCatching {
            val gz = context.assets.open("device_profiles.json.gz").use { it.readBytes() }
            GZIPInputStream(gz.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return emptyMap()
        val devices = runCatching { JSONObject(text).optJSONArray("devices") }.getOrNull() ?: return emptyMap()
        val out = HashMap<String, String>(2048)
        for (i in 0 until devices.length()) {
            val pkgs = devices.optJSONObject(i)?.optJSONArray("pkgs") ?: continue
            for (j in 0 until pkgs.length()) {
                val item = pkgs.optJSONObject(j) ?: continue
                val pkg = item.optString("p").trim()
                val note = item.optString("n").trim()
                if (pkg.isEmpty() || note.isEmpty()) continue
                val old = out[pkg]
                if (old == null || note.length > old.length) out[pkg] = note
            }
        }
        return out
    }
}

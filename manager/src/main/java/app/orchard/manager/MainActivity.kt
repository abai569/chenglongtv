package app.orchard.manager

import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Orange = Color(0xFFF97316)
private val Background = Color(0xFFF6F7F9)
private val Title = Color(0xFF111827)
private val Secondary = Color(0xFF6B7280)
private val Muted = Color(0xFF9CA3AF)
private val Line = Color(0xFFE5E7EB)
private val Danger = Color(0xFFEF4444)
private val Success = Color(0xFF22C55E)
private val ConsoleText = Color(0xFF9CA3AF)
private val LightScheme = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    background = Background,
    surface = Color.White,
    onSurface = Title,
    onBackground = Title,
    outline = Line,
    error = Color(0xFFDC2626),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 崩一次就没了现场：把堆栈存下来，下次打开直接打在日志里。
        runCatching {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching {
                    getSharedPreferences("crash", MODE_PRIVATE).edit()
                        .putString("last", android.util.Log.getStackTraceString(error).take(4000))
                        .commit()
                }
                previous?.uncaughtException(thread, error)
            }
        }
        setContent { ManagerScreen() }
    }
}

/**
 * 干净合并 secure 的冒号分隔列表：split/filter/distinct，已有不加，空则 delete，写完回查。返回是否含 item。
 * 放顶层：守护配置和「G 版守护体检」都要用，避免两处各写一份。
 */
private suspend fun mergeSecureList(active: AdbClient, key: String, item: String): Boolean = withContext(Dispatchers.IO) {
    val raw = runCatching { active.shell("settings get secure $key") }.getOrDefault("null").trim().removePrefix("null").trim()
    val list = raw.split(':').map { it.trim() }.filter { it.isNotBlank() }.distinct().toMutableList()
    if (item !in list) list.add(item)
    if (list.isEmpty()) {
        runCatching { active.shell("settings delete secure $key") }
    } else {
        runCatching { active.shell("settings put secure $key '${list.joinToString(":")}'") }
    }
    runCatching { active.shell("settings get secure $key") }.getOrDefault("").contains(item)
}

/**
 * 电视上实际装着的桌面包：新 G（app.chenglong.tv）优先，旧包 app.orchard.tv 兼容。
 * 一个都没装着（或读不到）时返回旧包名兜底，跟历史行为一致。
 * 放顶层：诊断、守护、安装多条流程都要用，局部函数只能引用前面声明过的，容易踩坑。
 */
private suspend fun actualDesktopPackage(active: AdbClient): String =
    withContext(Dispatchers.IO) { runCatching { active.installedDesktopPackage() }.getOrDefault(null) }
        ?: "app.orchard.tv"

/** 橙龙桌面的启动 Activity 名（Lite 版不一样）。纯函数，放顶层供各处复用。 */
private fun orchardActivityName(packageName: String): String =
    if (packageName.endsWith(".lite")) "app.chenglong.tv.lite.HomeActivity" else "app.orchard.tv.MainActivity"

private enum class Page { HOME, DESKTOP, SERIES, LAUNCHERS, ADB_GUIDE, TOOLBOX, ACCESSIBILITY, UNINSTALL }

/** ADB 教程页里「步骤卡」在二级页 LazyColumn 中的固定下标：
 *  0 标题 · 1 连接状态 · 2 日志条 · 3 顶部提示卡 · 4 搜索/品类/品牌 · 5 步骤卡 · 6 排查入口。
 *  在它前面加 item 一定要同步改这个数，否则点品牌滚不到步骤。 */
private const val GUIDE_STEPS_ITEM = 2

/** 在线清单状态：IDLE=还没拉，LOADING=拉取中，READY=可用，FAILED=拉不到（可重试）。 */
private enum class OnlineState { IDLE, LOADING, READY, FAILED }

/** 电视（遥控器）环境：系统 UI 模式是 TV，或设备声明了 Leanback；手机/平板返回 false，尺寸保持原样。 */
@Composable
private fun isTvMode(): Boolean {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val tvUiMode = (config.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    val leanback = runCatching { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }.getOrDefault(false)
    return tvUiMode || leanback
}

/**
 * 遥控器能选中的点击：clickable + focusable + 聚焦时 2dp 橙色描边 + 自动滚进可见区。
 * 触摸场景和原来的 clickable 一样，只是多一层焦点样式；电视模式下行高 +8dp、最小高度 48dp。
 */
@Composable
private fun Modifier.tvClickable(
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(12.dp),
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
): Modifier {
    val tv = isTvMode()
    var focused by remember { mutableStateOf(false) }
    val bringer = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()
    var result = this
    if (tv) result = result.padding(vertical = 4.dp).defaultMinSize(minHeight = 48.dp)
    result = result
        .onFocusChanged {
            focused = it.isFocused
            if (it.isFocused) coroutineScope.launch { runCatching { bringer.bringIntoView() } }
        }
        .bringIntoViewRequester(bringer)
    if (focusRequester != null) result = result.focusRequester(focusRequester)
    // 焦点：显式 focusable，进得来、停得住。
    // 确认键：自己处理（遥控器 OK=DPAD_CENTER，键盘 Enter），不再指望 clickable 内部把按键翻成点击——
    // 之前「能选中、按 OK 没反应」就是这一环断了。350ms 去抖，防止和 clickable 各触发一次。
    var lastFireAt by remember { mutableStateOf(0L) }
    val fire: () -> Unit = {
        val now = android.os.SystemClock.elapsedRealtime()
        if (enabled && now - lastFireAt > 350L) {
            lastFireAt = now
            onClick()
        }
    }
    return result
        .focusable(enabled = enabled)
        .onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.DirectionCenter)) {
                fire()
                true
            } else false
        }
        .clickable(enabled = enabled, onClick = fire)
        // 焦点样式：淡橙底 + 2dp 橙边，纯文字控件（配对/历史）也能一眼看出选中。
        .then(if (focused) Modifier.background(Orange.copy(alpha = 0.14f), shape).border(2.dp, Orange, shape) else Modifier)
}
/**
 * Material3 按钮（Button / OutlinedButton）在遥控器下的焦点描边。
 * 它们自带 focusable 和确认键触发，但默认只有很淡的波纹，电视上几乎看不出焦点停在哪。
 */
@Composable
private fun Modifier.tvFocusRing(shape: Shape = RoundedCornerShape(12.dp)): Modifier {
    var ring by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { ring = it.isFocused }
        .then(if (ring) Modifier.border(2.dp, Orange, shape) else Modifier)
}

private data class Confirm(val title: String, val message: String, val action: suspend () -> Unit)

/**
 * 动作的阶段追踪：每一步开始前 enter("阶段名")，心跳/看门狗靠它判断「现在停在哪」「是不是一步都没进去」。
 * 只做记录，不持有业务状态，读写都在内存里。
 */
private class StageTracker {
    @Volatile var name: String = "准备"
    @Volatile var at: Long = System.currentTimeMillis()
    /** 是否已经进入过任何一个真实阶段（用于「8 秒都没进取包就判卡死」）。 */
    @Volatile var entered: Boolean = false
    fun reset() { name = "准备"; at = System.currentTimeMillis(); entered = false }
    fun enter(stage: String) { name = stage; at = System.currentTimeMillis(); entered = true }
}
private data class Feature(val title: String, val subtitle: String, val glyph: String, val color: Color)

private val features = listOf(
    Feature("安装/卸载橙龙桌面", "装、卸、被抢回一键修、诊断日志，都在这", "launcher", Color(0xFFF97316)),
    Feature("安装橙龙系列软件", "橘果TV、橙龙输入法，点进去装", "series", Color(0xFF8B5CF6)),
    Feature("电视原生系统管理", "清理预装、开关原厂桌面、防黑屏还原", "native", Color(0xFF10B981)),
    Feature("推送软件到电视", "选手机里的安装包，点一个就装", "apk", Color(0xFF6366F1)),
    Feature("电视应用卸载", "识别预装应用，勾选即删", "uninstall", Color(0xFFEF4444)),
    Feature("怎么在电视上打开 ADB", "各大品牌设置路径 + 开完回不来怎么办", "adb", Color(0xFF0EA5E9)),
    // 电视工具：功能已在 Page.TOOLBOX + ToolboxPage.kt 里做好，首页入口等用户点头再放开，先不放进列表。
    // Feature("电视工具", "控件点选、一键优化、命令中心、权限、批量", "fix", Color(0xFF0EA5E9)),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ManagerScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val logs = remember { mutableStateListOf<String>() }
    // 协程里没兜住的异常（例如往已经断开的 socket 写帧）不许再崩到系统：统一转成一条日志。
    val scope = rememberCoroutineScope {
        CoroutineExceptionHandler { _, error ->
            val text = "✗ 内部异常：" + (error.message ?: error.javaClass.simpleName).take(140)
            handler.post {
                if (logs.size > MAX_LOG_LINES) logs.removeAt(0)
                logs.add(text)
            }
        }
    }
    var waitingManualInstall by remember { mutableStateOf(false) }
    /** 未连接时点了「恢复电视原生系统」：自动连一次，连上后补弹确认卡。 */
    var pendingRestore by remember { mutableStateOf(false) }
    /**
     * 未连接时点了某个功能操作：记下要继续做的事，自动连接（有 IP 直连、没 IP 自动查找让用户选），
     * 连上后接着做。这样二级页不连接也能打开，真要点操作时才连。
     */
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val history = remember { mutableStateListOf<String>().apply { addAll(loadHistory(prefs)) } }
    val installed = remember { mutableStateMapOf<String, String?>() }
    /** 电视上各包的真实 versionCode：新旧以它为准，versionName 的 test 序号只在拿不到 code 时兜底。 */
    val installedCodes = remember { mutableStateMapOf<String, Long?>() }
    val launchers = remember { mutableStateListOf<String>() }
    val found = remember { mutableStateListOf<String>() }
    var page by remember { mutableStateOf(Page.HOME) }
    var currentHome by remember { mutableStateOf("") }
    // 实测发现「按主页键 还是先回原厂桌面」时，记下那个包名，页面上给用户两个选择（停用原厂桌面 / 先算了）。
    var vendorHomeOffer by remember { mutableStateOf<String?>(null) }
    var ip by remember { mutableStateOf(prefs.getString(KEY_LAST_IP, "").orEmpty()) }
    var status by remember { mutableStateOf("未连接") }
    var device by remember { mutableStateOf<DeviceInfo?>(null) }
    var client by remember { mutableStateOf<AdbClient?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pickingFile by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var showDevicePicker by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var cleanupCandidate by remember { mutableStateOf<DeviceMatch?>(null) }
    /** 清理预装逐项勾选：默认只勾安全项，桌面/输入法/关键包不勾也不让勾。 */
    var cleanupSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cleanupHomes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cleanupShowAll by remember { mutableStateOf(false) }
    var historyExpanded by remember { mutableStateOf(false) }
    var showPairing by remember { mutableStateOf(false) }
    /** 遥控面板：连上电视后从连接卡片右上角「遥控」进入。 */
    var showRemote by remember { mutableStateOf(false) }
    /** 电视应用卸载：机型档案匹配结果、勾选、执行中。 */
    var uninstallMatch by remember { mutableStateOf<UninstallMatch?>(null) }
    var uninstallSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var uninstallBusy by remember { mutableStateOf(false) }
    var guideBrand by remember { mutableStateOf("") }
    // 二级页列表状态：点品牌后要把步骤卡滚进视野，否则看起来像没反应
    val subListState = rememberLazyListState()
    // 教程页：品类筛选 + 搜索 + 连不上排查页
    var guideCategory by remember { mutableStateOf<GuideCategory?>(null) }
    var guideQuery by remember { mutableStateOf("") }
    var showTroubleshoot by remember { mutableStateOf(false) }
    var pairingAddress by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var lastBackAt by remember { mutableStateOf(0L) }
    var healthChecked by remember { mutableStateOf(false) }
    var guardMode by remember { mutableStateOf(false) }
    var desktopHasHome by remember { mutableStateOf(false) }
    /** 上一次 TCL 安装流程里，禁用系统安装器是否回查成功。guard 兜底判断要用。 */
    var lastInstallerDisableOk by remember { mutableStateOf(false) }
    var standinInstalled by remember { mutableStateOf(false) }
    var showStandinDialog by remember { mutableStateOf(false) }
    var showDiagnoseDialog by remember { mutableStateOf(false) }

    /** 桌面页默认只给结论：更多操作和详情都收起来，用户点开才看。 */
    var desktopMore by remember { mutableStateOf(false) }
    var desktopDetail by remember { mutableStateOf(false) }
    /** 详情里守护三态的读数（点开详情时才去电视上读一次）。 */
    var detailAcc by remember { mutableStateOf("") }
    var detailNotif by remember { mutableStateOf("") }
    var detailUsage by remember { mutableStateOf("") }
    var detailLoading by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var fgRecording by remember { mutableStateOf(false) }
    var fgJob by remember { mutableStateOf<Job?>(null) }
    val fgEvents = remember { mutableStateListOf<String>() }
    /** 在线清单（进「橙龙系列软件」页时后台拉一次，拉不到就回退内置）。 */
    var onlinePackages by remember { mutableStateOf<List<OnlinePackage>>(emptyList()) }
    /** 在线清单三态：还没拉 / 正在拉 / 就绪 / 拉失败。 */
    var onlineState by remember { mutableStateOf(OnlineState.IDLE) }
    /** 工具自身升级：发现的新版本 + 更新卡片/下载状态。 */
    var updateFound by remember { mutableStateOf<ManagerUpdate?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var showUpdateCard by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf<Float?>(null) }
    // 当前下载走的通道（Gitee / gh-proxy / monlor / GitHub 直连 / 网盘兜底），下载时显示在标题旁。
    var updateChannel by remember { mutableStateOf("") }
    var updateFile by remember { mutableStateOf<File?>(null) }
    /** Avoid repeating the automatic prompt for the same version during this session. */
    var updatePromptedVersion by remember { mutableStateOf(0L) }
    var lastDownloadLog by remember { mutableStateOf(0L) }
    /** 正在下载在线安装包的那条协程：日志条上有「停止」，取消它就是停下载（不会动电视）。 */
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    /** 动作阶段追踪：心跳与 8 秒看门狗都读它，卡住时能看出停在哪一步。 */
    val stageTracker = remember { StageTracker() }
    /** 只在电视上主动把焦点放到首页第一个可点元素；手机不抢焦点，保持原样。 */
    val pageFocusRequester = remember { FocusRequester() }
    val homeStartFocus = remember { FocusRequester() }
    val tvMode = isTvMode()
    var adPlan by remember { mutableStateOf<AdPlan?>(null) }
    var adSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSystemTune by remember { mutableStateOf(false) }

    BackHandler {
        if (page == Page.TOOLBOX) page = Page.LAUNCHERS
        else if (page == Page.ACCESSIBILITY) page = Page.LAUNCHERS
        else if (page != Page.HOME) page = Page.HOME
        else {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastBackAt < 2000L) (context as? android.app.Activity)?.finish()
            else { lastBackAt = now; Toast.makeText(context, "再按一次退出", Toast.LENGTH_SHORT).show() }
        }
    }

    /** 连接/探测/逐条命令的过程噪音——只在诊断导出里留证据，界面日志不显示。 */
    fun isNoiseLog(message: String): Boolean {
        val noisePrefixes = listOf(
            "TCP 连接 ", "TCP 已连接（", "发送 ADB CNXN", "ADB 连接完成（",
            "ADB shell 完成", "ADB shell：",
            "ADB 握手中", "ADB 握手完成", "ADB 认证进度",
            "收到 ADB", "收到 AUTH_TOKEN", "签名未获接受", "公钥已发送", "配对设备 TLS 握手成功",
            "读取设备信息", "读取当前 HOME 桌面", "读取 /data 可用存储",
            "正在比对这台电视", "识别为", "未识别到该机型",
            "配对：", "配对 TLS 失败",
        )
        if (noisePrefixes.any { message.startsWith(it) }) return true
        // 带耗时的连接进度行（如 "ADB 认证进度（耗时 11ms…"）也是噪音
        if (message.contains("耗时 ") && (message.contains("ms）") || message.contains("ms,"))) return true
        return false
    }

    fun log(message: String) {
        // 内部进度噪音不显示给用户：握手细节、耗时统计、逐条 shell、探测步骤。
        // 这些对排障有用但刷屏、显得不专业；完整证据仍由「设备诊断包」单独采集。
        if (isNoiseLog(message)) return
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val friendly = when {
            message.startsWith("TCP 连接 ") -> message.replaceFirst("TCP 连接 ", "正在连接 ") + " …"
            message == "TCP 已连接" -> "✓ 已连上设备通道"
            message.startsWith("ADB shell：") -> "· 正在和电视沟通"
            message.startsWith("ADB shell 完成") -> "· 电视响应有点慢" + message.substringAfter("（").let { if (it.isBlank()) "" else "（$it" }
            message.startsWith("开始推送") -> "· 正在发送安装包"
            message.startsWith("已推送") -> "· 安装包发送中 ${message.substringAfter("已推送 ")}"
            message == "APK 推送完成" -> "✓ 安装包送到电视了"
            message == "读取设备信息：系统属性" -> "· 正在看看电视是什么型号"
            message == "读取当前 HOME 桌面" -> "· 正在确认现在用的是哪个桌面"
            message == "读取 /data 可用存储" -> "· 正在看看电视剩余空间"
            message.startsWith("ADB 握手中") -> "· 正在和电视握手"
            message.startsWith("收到 ADB") -> "· 收到电视响应"
            message.startsWith("ADB 握手完成") -> "✓ 握手完成，通道已建立"
            message.startsWith("收到 AUTH_TOKEN") -> "· 收到电视安全令牌，正在签名"
            message.startsWith("签名未获接受") -> "· 电视需要确认这台手机，请用遥控器点允许"
            message.startsWith("公钥已发送后再次收到") -> "· 电视还在确认，继续尝试连接"
            message.startsWith("识别为") -> message.replaceFirst("识别为", "· 已识别机型：").replace("，命中", "（命中").replace("个可清理预装", "个可清理预装）")
            message == "未识别到该机型" -> "· 暂无本机型专属档案（内置库含 442 台电视 / 10040 条标注）"
            message.startsWith("正在比对这台电视") -> "· 正在比对电视已装应用"
            message.startsWith("清理结束：") -> message.replace("清理结束：", "✓ 已停用 ").replace(" 个，跳过", " 个预装，跳过").replace(" 个，失败", " 个，失败")
            message.startsWith("已停用 ") -> "✓ $message"
            message.startsWith("停用失败") -> "✗ $message"
            message.startsWith("操作没成功") -> "✗ $message"
            message.startsWith("发现 ") -> "· $message"
            message.startsWith("扫描 ") -> "· 正在电视附近找设备"
            message.startsWith("未发现开放") -> "· 没找到电视，确认同一 Wi-Fi 并开启网络 ADB"
            message.startsWith("ADB 鉴权超时") -> "✗ 等电视确认超时：请看电视屏幕并点允许"
            message.startsWith("连接失败：") -> "✗ 连接失败：${message.substringAfter("连接失败：")}"
            message.startsWith("失败：") -> "✗ 操作没成功：${message.substringAfter("失败：")}"
            message.startsWith("已连接 ") -> "✓ $message"
            message.startsWith("已安装橙龙桌面") -> message.replaceFirst("已安装橙龙桌面", "✓ 橙龙桌面").replace(" ", " ") + " 装好了 · 老铁可以用了"
            message.startsWith("已安装 ") -> "✓ $message 装好了"
            message.startsWith("已启用 ") -> "✓ $message"
            message.startsWith("还原后 HOME：") -> "✓ 桌面已还原：${message.substringAfter("还原后 HOME：")}"
            message.startsWith("操作失败：") -> "✗ 操作没成功：${message.substringAfter("操作失败：")}"
            message.startsWith("✗") || message.startsWith("✓") || message.startsWith("·") || message.startsWith("→") || message.startsWith("   ") -> message
            listOf("失败", "错误", "拒绝", "超时").any { it in message } -> "✗ $message"
            listOf("完成", "已启用").any { it in message } -> "✓ $message"
            else -> "· $message"
        }
        handler.post {
            logs.add("$stamp  $friendly")
            if (logs.size > MAX_LOG_LINES) logs.removeAt(0)
        }
    }

    /** 读一次当前默认桌面写进界面状态；读不到就明确记「读不到」，不让界面一直停在「读取中…」。 */
    suspend fun refreshDefaultHome(active: AdbClient) {
        currentHome = withContext(Dispatchers.IO) { runCatching { active.currentHomeComponent() }.getOrDefault("") }
        log(if (currentHome.isBlank()) "· 读不到当前默认桌面（这台固件的 resolve-activity 没返回）" else "· 默认桌面：$currentHome")
    }

    /**
     * 设备诊断包：先给「最小摘要」，再附完整原始证据。
     * 对齐 docs/电视设备信息与守护诊断-工具交接.md：设备身份、候选 HOME、守护状态、
     * 前台/按键片段、崩溃文件、采集失败原因都要有，不许把命令失败静默成「没有」。
     */
    suspend fun collectTvLog(active: AdbClient): String = buildString {
        fun add(text: String) { if (text.isNotBlank()) appendLine(text) }
        val pkg = actualDesktopPackage(active)
        val guardService = "$pkg/app.orchard.tv.guard.HomeGuardService"
        val errors = mutableListOf<String>()
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val zone = java.util.TimeZone.getDefault().id

        // 所有命令走这里：失败或空输出都记进 errors，报告最后统一列出。
        fun sh(cmd: String): String {
            val out = runCatching { active.shell(cmd) }.getOrElse {
                errors += "$cmd → ${it.message ?: it.javaClass.simpleName}"
                return ""
            }
            if (out.isBlank()) errors += "$cmd → 无输出（可能没权限或路径不存在）"
            return out.trim()
        }
        fun brief(cmd: String, lines: Int = 40): String =
            sh(cmd).lineSequence().take(lines).joinToString("\n").trim()

        val props = listOf(
            "ro.product.manufacturer", "ro.product.brand", "ro.product.model", "ro.product.device",
            "ro.product.name", "ro.hardware", "ro.board.platform", "ro.build.id", "ro.build.display.id",
            "ro.build.version.release", "ro.build.version.sdk", "ro.build.version.incremental",
            "ro.build.fingerprint", "ro.boot.serialno", "ro.product.cpu.abi", "ro.product.cpu.abilist",
        )
        val propMap = props.associateWith { sh("getprop $it") }

        val verLine = brief("dumpsys package $pkg 2>/dev/null | grep -E 'versionName|versionCode|primaryCpuAbi'")
        val launcherVersion = Regex("versionName=(\\S+)").find(verLine)?.groupValues?.get(1).orEmpty()
        val launcherFlavor = when {
            launcherVersion.contains("guard", ignoreCase = true) || guardMode -> "G"
            else -> "S"
        }
        val accRaw = sh("settings get secure enabled_accessibility_services")
        val accEnabled = sh("settings get secure accessibility_enabled")
        val pid = sh("pidof $pkg")
        val homeComponent = withContext(Dispatchers.IO) { runCatching { active.currentHomeComponent() }.getOrDefault("") }
        val fgNow = runCatching {
            sh("dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -4")
        }.getOrDefault("")
        val filterKeysRaw = sh("dumpsys accessibility 2>/dev/null | grep -i -A6 'orchard' | grep -iE 'flags|filter' | head -8")

        // ——— 最小摘要（交接文档第六节）———
        add("=== 橙龙设备诊断包 ===")
        add("采集时间：$now（时区 $zone）")
        appendLine()
        add("--- 最小摘要 ---")
        add("manufacturer=${propMap["ro.product.manufacturer"]}")
        add("brand=${propMap["ro.product.brand"]}")
        add("model=${propMap["ro.product.model"]}")
        add("device=${propMap["ro.product.device"]}")
        add("androidRelease=${propMap["ro.build.version.release"]}")
        add("sdk=${propMap["ro.build.version.sdk"]}")
        add("buildId=${propMap["ro.build.id"]}")
        add("fingerprint=${propMap["ro.build.fingerprint"]}")
        add("abi=${propMap["ro.product.cpu.abi"]}")
        add("resolution=${sh("wm size").replace("\n", " / ")}  density=${sh("wm density").replace("\n", " / ")}")
        add("ram=${brief("dumpsys meminfo 2>/dev/null | grep -E 'Total RAM|Total PSS' | head -2", 2).replace("\n", " / ")}")
        add("launcherVersion=${launcherVersion.ifBlank { "未读到" }}")
        add("launcherFlavor=$launcherFlavor")
        add("homeComponent=${homeComponent.ifBlank { "读不到" }}")
        add("frontBeforeHome=未采集（先点「前台记录」跑一遍主页键问题）")
        add("frontAfterHome=未采集（同上）")
        add("guardRunning=${if (pid.isNotBlank()) "是 pid=$pid" else "否（pidof 没返回）"}")
        add("accessibilityEnabled=$accEnabled")
        add("filterKeys=${filterKeysRaw.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "未读到标志位" }}")
        add("issueTime=$now")
        add("issue=")
        appendLine()

        // ——— 设备身份原始值 ———
        add("--- 设备身份（原始 prop）---")
        props.forEach { add("$it=${propMap[it]}") }
        add("serialno 读不到多半是系统限制，属正常")
        appendLine()

        // ——— 屏幕 / 内存 / 网络 / 类型 ———
        add("--- 屏幕 / 内存 / 网络 ---")
        add("wm size：${sh("wm size")}")
        add("wm density：${sh("wm density")}")
        add("内存：${brief("cat /proc/meminfo | head -3", 3)}")
        add("设备类型：${if (sh("pm list features 2>/dev/null | grep -i leanback").isNotBlank()) "电视/盒子（声明 leanback）" else "未知（没声明 leanback）"}")
        add("ADB 连接：${ip}（网络 ADB）")
        add("网络：${brief("ip addr show 2>/dev/null | grep -E 'inet ' | head -4", 4)}")
        add("默认网络：${brief("dumpsys connectivity 2>/dev/null | grep -E 'Active default network|NetworkAgentInfo' | head -3", 3)}")
        add("采集时区：$zone")
        appendLine()

        // ——— 橙龙桌面 ———
        add("--- 橙龙桌面 ---")
        add("包名：$pkg")
        add(verLine.ifBlank { "· 没读到包信息（可能没装）" })
        add("前台组件：${fgNow.ifBlank { "读不到" }}")
        add("工具版本：${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
        appendLine()

        // ——— 默认 HOME 与候选 HOME ———
        add("--- 默认 HOME 与候选 HOME ---")
        add("resolve-activity：${brief("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>&1", 6)}")
        val homeList = brief("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>&1", 40)
        add("HOME 候选：${if (homeList.isBlank()) "读不到" else ""}")
        homeList.lineSequence().filter { it.isNotBlank() }.forEach { add("  $it") }
        val leanback = brief("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER 2>&1", 30)
        add("LEANBACK 候选：${if (leanback.isBlank()) "读不到" else ""}")
        leanback.lineSequence().filter { it.isNotBlank() }.forEach { add("  $it") }
        appendLine()

        // ——— 守护状态 ———
        add("--- 守护状态 ---")
        add("enabled_accessibility_services 完整值：${accRaw.ifBlank { "空" }}")
        add("accessibility_enabled：$accEnabled")
        add("橙龙守护服务在启用表里：${if (accRaw.contains(guardService)) "是" else "否"}")
        add("pidof $pkg：${pid.ifBlank { "没有进程" }}")
        add("系统认到的守护服务：${brief("dumpsys accessibility 2>/dev/null | grep -c -E 'label=(Aerial Home Guard|app\\\\.orchard\\\\.tv)'", 2)}")
        add("按键过滤标志（原文）：${filterKeysRaw.ifBlank { "没读到（服务没绑定时这里就是空）" }}")
        add("悬浮窗：${brief("appops get $pkg SYSTEM_ALERT_WINDOW", 3)}")
        add("用量访问：${brief("appops get $pkg GET_USAGE_STATS", 3)}")
        add("WRITE_SECURE_SETTINGS：${brief("dumpsys package $pkg 2>/dev/null | grep -i WRITE_SECURE_SETTINGS | head -2", 2)}")
        add("守护配置通道（工具最后一次下发值，不是电视回读）：${prefs.getString("guardcfg_$ip", "还没下发过")}")
        add("最近绑定/断开时间：见下方 logcat「守护与无障碍」片段")
        appendLine()

        // ——— 前台与按键片段 ———
        add("--- 前台与按键片段（logcat）---")
        add("【前台窗口】")
        add(brief("logcat -d -t 3000 2>/dev/null | grep -iE 'mCurrentFocus|mFocusedApp|ActivityTaskManager.*START|WindowManager.*ime' | tail -40", 40).ifBlank { "没抓到前台窗口日志" })
        add("【按键（KEYCODE_HOME）】")
        add(brief("logcat -d -b events -t 2000 2>/dev/null | grep -iE 'key|home' | tail -20", 20).ifBlank { "events 缓冲区没抓到按键" })
        add("【守护与无障碍】")
        add(brief("logcat -d -t 3000 2>/dev/null | grep -iE 'HomeGuardService|AccessibilityService|app\\\\.orchard' | tail -40", 40).ifBlank { "没抓到守护日志" })
        add("【崩溃与权限】")
        add(brief("logcat -d -t 3000 2>/dev/null | grep -iE 'FATAL|AndroidRuntime|ANR in|avc: denied' | tail -40", 40).ifBlank { "没抓到崩溃/权限日志" })
        appendLine()

        // ——— 崩溃缓冲区 ———
        add("--- 崩溃缓冲区 ---")
        add(sh("logcat -d -b crash -t 200").ifBlank { "crash 缓冲区为空" })
        appendLine()

        // ——— 桌面崩溃文件（4 条路径，逐条记录结果）———
        add("--- 桌面崩溃文件 ---")
        listOf(
            "/sdcard/orchard-crash.txt",
            "/storage/emulated/0/orchard-crash.txt",
            "/sdcard/Android/data/$pkg/files/orchard-crash.txt",
            "/storage/emulated/0/Android/data/$pkg/files/orchard-crash.txt",
        ).forEach { path ->
            val ls = sh("ls -l $path 2>&1")
            val body = runCatching { active.shell("cat $path 2>&1") }.getOrDefault("")
            when {
                body.contains("No such file") -> add("· $path：不存在")
                body.contains("Permission denied") -> add("· $path：读不到（Permission denied）")
                body.isBlank() -> add("· $path：读不到（ls 结果：${ls.ifBlank { "无输出" }}）")
                else -> {
                    add("· $path（有内容）：")
                    body.lineSequence().take(80).forEach { add("   $it") }
                }
            }
        }
        appendLine()

        // ——— 存储与权限 ———
        add("--- 存储与权限 ---")
        add("df：${brief("df /data /sdcard 2>&1 | head -4", 4)}")
        add("id：${sh("id 2>&1")}")
        add("推送目录：${brief("ls -ld /data/local/tmp /sdcard/Download 2>&1", 4)}")
        appendLine()

        // ——— 采集错误 ———
        add("--- 采集错误（命令失败/空输出）---")
        if (errors.isEmpty()) add("· 无") else errors.distinct().take(60).forEach { add("· $it") }
        add("=== 结束 ===")
    }

    /** 启动诊断：装上了但打开就闪退时，抓包信息 + 启动 + crash/logcat，返回整段文本。 */
    suspend fun collectLaunchDiagnosis(active: AdbClient): String = buildString {
        fun add(text: String) { if (text.isNotBlank()) appendLine(text) }
        val pkg = actualDesktopPackage(active)
        add("=== 启动诊断开始 ===")
        val info = runCatching { active.shell("dumpsys package $pkg 2>/dev/null | grep -E 'versionName|versionCode|codePath|primaryCpuAbi'").trim() }.getOrDefault("")
        info.lineSequence().forEach { add(it) }
        val flags = runCatching { active.shell("dumpsys package $pkg 2>/dev/null | grep -A3 'pkgFlags'").trim() }.getOrDefault("")
        flags.lineSequence().forEach { add(it) }

        runCatching { active.shell("am force-stop $pkg") }
        val start = runCatching { active.shell("am start -W -n $pkg/app.orchard.tv.MainActivity 2>&1").trim() }.getOrDefault("")
        add("· am start -W 输出：${start.take(240).ifBlank { "无" }}")
        if (start.contains("Error type 3") || start.contains("does not exist") || start.contains("Unable to start")) {
            log("✗ 图标条目失效，换桌面/重启电视")
        } else if (!start.contains(pkg)) {
            val monkey = runCatching { active.shell("monkey -p $pkg -c android.intent.category.LAUNCHER 1 2>&1").trim() }.getOrDefault("")
            add("· am start 没起来，改 monkey 输出：${monkey.take(240).ifBlank { "无" }}")
        }
        kotlinx.coroutines.delay(3000)

        val crash = runCatching { active.shell("logcat -d -b crash -t 300").trim() }.getOrDefault("")
        add(if (crash.isBlank()) "· crash 缓冲区为空（没有崩溃记录）" else crash)
        val wide = runCatching { active.shell("logcat -d -t 800 2>/dev/null | grep -iE 'app\\.orchard|AndroidRuntime|FATAL|NoClassDef|VerifyError'").trim() }.getOrDefault("")
        add(if (wide.isBlank()) "· 宽窗 logcat 为空" else wide)
        add("=== 结束 ===")
    }

    /** appops get 的输出是不是 allow。各电视格式不一样：`OP: allow`、`allow; time=…`、`No operations.`。 */
    fun opAllowed(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty() || text.contains("No operations", true)) return false
        // 有的固件回 `default`：那等于没设置，也算没放行。
        if (text.contains("ignore", true) || text.contains("deny", true) || text.contains("default", true)) return false
        return text.contains("allow", true)
    }

    /** 自启自查：逐项回读 appops，列出被电视卫士拦掉的项（装完、开机后都能看）。 */
    suspend fun collectAutoStartReport(active: AdbClient): String = buildString {
        appendLine("=== 自启自查 ===")
        appendLine("读的是电视上的真实状态（appops get），不是我们设过的记录。")
        val ops = listOf("APP_AUTO_START", "APP_ASSOC_START", "BOOT_COMPLETED", "RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND")
        val installed = runCatching { active.installedPackages() }.getOrDefault(emptySet())
        val targets = (AdbClient.DESKTOP_PACKAGES + AdbClient.LITE_PACKAGES + listOf("app.orchard.manager")).distinct().filter { it in installed }
        if (targets.isEmpty()) {
            appendLine("· 电视上没找到橙龙系列的包，先装一个再自查")
            return@buildString
        }
        for (pkg in targets) {
            appendLine()
            appendLine(pkg)
            var blocked = 0
            for (op in ops) {
                val raw = runCatching { active.shell("appops get $pkg $op", AdbClient.PROBE_TIMEOUT_MS).trim() }.getOrDefault("")
                val ok = opAllowed(raw)
                if (!ok) blocked++
                appendLine("  ${if (ok) "通过" else "被拦"}  $op：${raw.ifBlank { "读不到（这台电视可能不认这个 op）" }.take(70)}")
            }
            appendLine(if (blocked == 0) "  → 自启没被拦" else "  → 有 $blocked 项被拦：到电视「设置 → 应用 → 自启管理」把它允许，否则开机不会自动起")
        }
        appendLine()
        appendLine("说明：TCL/雷鸟 的电视卫士会在装完后把 APP_AUTO_START 改回 ignore；工具装完会回读并补设一次，这里仍显示被拦就是被卫士锁住了，只能到电视设置里手动允许。")
    }

    /**
     * 读桌面诊断版写下的崩溃文件。四条路径都试（根目录 / storage 别名 / 桌面外部目录），
     * 每条记录「不存在 / 读不到（原因）/ 有内容」，不能统一显示成「没有日志」。
     */
    suspend fun collectDesktopCrashLog(active: AdbClient): String = buildString {
        val pkg = actualDesktopPackage(active)
        appendLine("=== 桌面崩溃日志 ===")
        runCatching { active.shell("am force-stop $pkg") }
        runCatching { active.shell("am start -W -n $pkg/app.orchard.tv.MainActivity 2>&1") }
        kotlinx.coroutines.delay(2500)
        var found = false
        listOf(
            "/sdcard/orchard-crash.txt",
            "/storage/emulated/0/orchard-crash.txt",
            "/sdcard/Android/data/$pkg/files/orchard-crash.txt",
            "/storage/emulated/0/Android/data/$pkg/files/orchard-crash.txt",
        ).forEach { path ->
            val body = runCatching { active.shell("cat $path 2>&1") }
            val text = body.getOrElse { "${it.message ?: it.javaClass.simpleName}" }.trim()
            when {
                text.contains("No such file") -> appendLine("· $path：不存在")
                text.contains("Permission denied") -> appendLine("· $path：读不到（Permission denied，可能是 SELinux 或应用目录权限）")
                text.isBlank() -> appendLine("· $path：读不到（cat 没输出）")
                else -> {
                    found = true
                    appendLine("· $path（有内容）：")
                    text.lineSequence().forEach { line -> if (line.isNotBlank()) appendLine(line) }
                }
            }
        }
        if (!found) appendLine("结论：四条路径都没有崩溃内容。若客户确实闪退了，多半是桌面那版没带崩溃记录，或应用数据被清过。")
        appendLine("=== 结束 ===")
    }

    /** 传输通道体检文本（装不上包时看这条，能定位哪条通道通、哪条不通）。 */
    suspend fun collectTransportHealth(active: AdbClient): String = "=== 传输通道体检 ===\n" + active.healthCheck()

    /**
     * G 版守护体检：客户点一下就跑完，不用敲命令。
     * 依次查无障碍绑定 / 悬浮窗权限 / 守护进程，再实测按主页键；缺的自动修，最后给出人话结论。
     * 全程只读 + 必要修复（写无障碍、放行悬浮窗、拉起进程），不卸载、不改默认桌面、不动其他 App。
     * 返回报告文本，adb 原文附在最后。
     */
    suspend fun runGuardCheckup(active: AdbClient): String = buildString {
        val pkg = actualDesktopPackage(active)
        val guardService = "$pkg/app.orchard.tv.guard.HomeGuardService"
        fun add(text: String) { if (text.isNotBlank()) appendLine(text) }
        fun nowText() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        val isGuard = withContext(Dispatchers.IO) { runCatching { active.isGuardVariant() }.getOrDefault(guardMode) }
        val verInfo = withContext(Dispatchers.IO) { runCatching { active.installedVersionInfo(pkg) }.getOrNull() }

        add("=== G 版守护体检 ===")
        add("时间：${nowText()}")
        add("电视：${device?.brand.orEmpty()} ${device?.model.orEmpty()}（Android ${device?.androidVersion ?: "未知"} / SDK ${device?.sdk ?: 0}）")
        add("工具：${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
        add("橙龙桌面：${verInfo?.first ?: "没读到版本"}${if (isGuard) " · G 版守护模式" else " · 不是 G 版模式"}")
        appendLine()

        var accOk = false
        var accRaw = ""
        var overlayOk = false
        var overlayRaw = ""
        var pidOk = false
        var pidRaw = ""
        var homeOk = false
        var fgBefore = ""
        var fgAfter = ""

        // ① 无障碍绑定：缺了就合并写入（保留电视上其他无障碍服务），写完回查。
        log("· 体检 1/4：查无障碍绑定")
        add("【1/4 无障碍绑定】")
        accRaw = withContext(Dispatchers.IO) {
            runCatching { active.shell("settings get secure enabled_accessibility_services").trim() }.getOrDefault("")
        }
        if (accRaw.removePrefix("null").contains(guardService)) {
            accOk = true
            log("✓ 无障碍已绑定")
            add("✓ 无障碍已绑定")
        } else {
            log("· 无障碍没绑定，正在合并写入")
            add("· 还没绑定，正在合并写入（保留电视上其他无障碍服务）")
            val merged = mergeSecureList(active, "enabled_accessibility_services", guardService)
            runCatching { active.shell("settings put secure accessibility_enabled 1") }
            if (merged) {
                accOk = true
                log("✓ 无障碍已绑定（已写入并回查）")
                add("✓ 无障碍已绑定（已写入并回查确认）")
            } else {
                val after = withContext(Dispatchers.IO) {
                    runCatching { active.shell("settings get secure enabled_accessibility_services").trim() }.getOrDefault("")
                }
                log("✗ 无障碍写不进去")
                add("✗ 写不进去：${after.ifBlank { "读不到当前值" }}")
                add("  请到电视「设置 → 无障碍」里手动打开「橙龙桌面守护」，再点一次体检")
            }
        }
        val accEnabled = withContext(Dispatchers.IO) {
            runCatching { active.shell("settings get secure accessibility_enabled").trim() }.getOrDefault("")
        }
        add("  无障碍总开关 accessibility_enabled=${accEnabled.ifBlank { "读不到" }}")
        // settings 里写着不等于系统真绑上了：再问一次系统，看它认到几个守护服务。
        val boundCount = withContext(Dispatchers.IO) {
            runCatching {
                active.shell("dumpsys accessibility 2>/dev/null | grep -c -E 'label=(Aerial Home Guard|app\\.orchard\\.tv)'").trim()
            }.getOrDefault("")
        }
        add("  系统认到的守护服务数=${boundCount.ifBlank { "读不到" }}（0 表示只是写进了设置，系统没真绑上）")
        appendLine()

        // ② 悬浮窗权限：Android 14 的后台拉起 Activity 只有这条豁免最硬。
        log("· 体检 2/4：查悬浮窗权限")
        add("【2/4 悬浮窗权限】")
        overlayRaw = withContext(Dispatchers.IO) {
            runCatching { active.shell("appops get $pkg SYSTEM_ALERT_WINDOW", AdbClient.PROBE_TIMEOUT_MS).trim() }.getOrDefault("")
        }
        if (overlayRaw.contains("allow", ignoreCase = true)) {
            overlayOk = true
            log("✓ 悬浮窗已放行")
            add("✓ 已经是 allow")
        } else {
            add("· 当前不是 allow：${overlayRaw.ifBlank { "没读到（这台可能没这个 op）" }}")
            runCatching { active.shell("appops set $pkg SYSTEM_ALERT_WINDOW allow") }
            overlayRaw = withContext(Dispatchers.IO) {
                runCatching { active.shell("appops get $pkg SYSTEM_ALERT_WINDOW", AdbClient.PROBE_TIMEOUT_MS).trim() }.getOrDefault("")
            }
            overlayOk = overlayRaw.contains("allow", ignoreCase = true)
            if (overlayOk) {
                log("✓ 悬浮窗已放行（回查通过）")
                add("✓ 已设为 allow（回查通过）")
            } else {
                log("✗ 悬浮窗没放行成功")
                add("✗ 放行没生效：${overlayRaw.ifBlank { "读不到结果" }}")
            }
        }
        add("  实际值：${overlayRaw.ifBlank { "空" }}")
        appendLine()

        // ③ 守护进程：不在就拉起一次，等 1 秒再查。
        log("· 体检 3/4：查守护进程")
        add("【3/4 守护进程】")
        pidRaw = withContext(Dispatchers.IO) { runCatching { active.shell("pidof $pkg").trim() }.getOrDefault("") }
        if (pidRaw.isNotBlank()) {
            pidOk = true
            add("✓ 进程在跑：pid=$pidRaw")
        } else {
            log("· 守护进程不在，正在拉起橙龙桌面")
            add("· 进程不在，正在拉起橙龙桌面")
            withContext(Dispatchers.IO) {
                runCatching { active.shell("am start -a android.intent.action.MAIN -c android.intent.category.HOME") }
                runCatching { active.shell("am start -n $pkg/${orchardActivityName(pkg)}") }
            }
            kotlinx.coroutines.delay(1500)
            pidRaw = withContext(Dispatchers.IO) { runCatching { active.shell("pidof $pkg").trim() }.getOrDefault("") }
            pidOk = pidRaw.isNotBlank()
            if (pidOk) {
                log("✓ 守护进程已拉起（pid=$pidRaw）")
                add("✓ 已拉起：pid=$pidRaw")
            } else {
                log("✗ 守护进程拉不起来")
                add("✗ 拉不起来（pidof 还是空）")
            }
        }
        appendLine()

        // ③.5 桌面候选名单：停用预检用同一份数据，先在这里亮出来。
        val homeCandidates = withContext(Dispatchers.IO) {
            runCatching { active.homePackages().filterNot { it == "com.ts.launcher" } }.getOrDefault(emptyList())
        }
        log(if (homeCandidates.isEmpty()) "· 桌面候选：固件没报出别的桌面（只有橙龙/替身）" else "· 桌面候选：${homeCandidates.joinToString("、")}")
        add("【桌面候选】" + (if (homeCandidates.isEmpty()) "查不出别的桌面" else homeCandidates.joinToString("、")))

        // ④ 实测按主页键：用窗口焦点判断（比 mResumedActivity 准），等 8 秒再看。
        // 有的固件原桌面要停几秒、守护才把橙龙拉回来（OPPO ColorOS 约 5 秒），等太短会误判成没顶住。
        log("· 体检 4/4：实测按主页键 键")
        add("【4/4 实测按主页键】")
        suspend fun currentFocus(): String = withContext(Dispatchers.IO) {
            runCatching {
                val win = active.shell("dumpsys window 2>/dev/null | grep -m1 mCurrentFocus").trim()
                win.ifBlank { active.shell("dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity").trim() }
            }.getOrDefault("")
        }
        fgBefore = currentFocus()
        add("按主页键 前：${fgBefore.ifBlank { "读不到前台" }}")
        runCatching { active.shell("input keyevent KEYCODE_HOME") }
        kotlinx.coroutines.delay(8000)
        fgAfter = currentFocus()
        homeOk = fgAfter.contains(pkg)
        if (!homeOk) {
            log("· 8 秒还没回橙龙桌面，再等 5 秒重查一次")
            kotlinx.coroutines.delay(5000)
            val second = currentFocus()
            if (second.isNotBlank()) { fgAfter = second; homeOk = second.contains(pkg) }
        }
        add("按主页键 后：${fgAfter.ifBlank { "读不到前台" }}")
        if (homeOk) {
            log("✓ 按主页键 能回橙龙桌面")
            add("✓ 守护正常：按主页键 回到了橙龙桌面")
        } else {
            log("✗ 按主页键 没回橙龙桌面")
            add("✗ 守护没顶住：按主页键 后是 ${fgAfter.ifBlank { "读不到前台" }}")
        }
        appendLine()

        // ⑤ 结论：三项检查 + 实测，直接告诉客户卡在哪。
        add("=== 体检结论 ===")
        val causes = mutableListOf<String>()
        if (!accOk) causes += "无障碍没绑定（守护服务没被系统启用）"
        if (!overlayOk) causes += "悬浮窗被拒（Android 14 后台拉起桌面要靠它）"
        if (!pidOk) causes += "守护进程没起来"
        if (homeOk) {
            add("✓ 守护正常：按主页键 能回橙龙桌面")
        } else if (causes.isEmpty()) {
            add("✗ 三项检查都正常，但按主页键 还是没顶住")
            add("  可能是固件拦了后台拉起，或者桌面刚被系统杀掉。先把电视重启一次再点一次体检；还不行把这份报告发给我。")
        } else {
            add("✗ 卡在：${causes.joinToString("；")}")
            add("  上面标 ✗ 的项已经自动尝试修过，修完请再点一次「G 版守护体检」确认。")
        }
        if (!homeOk && fgAfter.isNotBlank() && !fgAfter.contains(pkg)) {
            add("  按主页键 后前台：${fgAfter.take(160)}")
        }
        appendLine()

        // 原始数据：客户发回来我们直接看。
        val accFinal = withContext(Dispatchers.IO) {
            runCatching { active.shell("settings get secure enabled_accessibility_services").trim() }.getOrDefault("")
        }
        add("=== 原始数据 ===")
        add("enabled_accessibility_services（写入前）=${accRaw.ifBlank { "空" }}")
        add("enabled_accessibility_services（当前）=${accFinal.ifBlank { "空" }}")
        add("accessibility_enabled=${accEnabled.ifBlank { "空" }}")
        add("SYSTEM_ALERT_WINDOW=${overlayRaw.ifBlank { "空" }}")
        add("pidof $pkg=${pidRaw.ifBlank { "空" }}")
        add("mResumedActivity（按主页键 前）=${fgBefore.ifBlank { "空" }}")
        add("mResumedActivity（按主页键 后）=${fgAfter.ifBlank { "空" }}")
        add("=== 结束 ===")
    }

    /** 把抓到的文本丢进日志弹窗，同时往运行日志写一行「已抓取（N 行）」。 */
    fun runExportActionOn(active: AdbClient, title: String, verb: String, action: suspend (AdbClient) -> String) {
        scope.launch {
            busy = true
            try {
                val text = withContext(Dispatchers.IO) { action(active) }
                val lines = text.lineSequence().count { it.isNotBlank() }
                exportDialog = title to text
                log("· 已${verb}（$lines 行），见弹窗")
            } catch (error: Exception) {
                log("✗ ${verb}失败：${error.message ?: error.javaClass.simpleName}")
            } finally { busy = false }
        }
    }

    fun runExportAction(title: String, verb: String, action: suspend (AdbClient) -> String) {
        val active = client ?: return
        runExportActionOn(active, title, verb, action)
    }

    /**
     * 前台记录：每 1.2 秒抓一次前台组件，变化就打一行带时间戳；顺手捞 主页键事件。
     * 用来复现「开机被抢回桌面」「按主页键没回拉」这类时序问题，导出后直接发回来。
     */
    fun startForegroundRecording() {
        val active = client ?: return
        if (fgRecording) return
        fgRecording = true
        fgEvents.clear()
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        fgEvents.add("[$stamp] 开始记录：每 1.2 秒采一次前台组件，按主页键 键时别关工具")
        log("· 开始记录前台（点「停止并导出」结束）")
        fgJob = scope.launch(Dispatchers.IO) {
            var lastFocus = ""
            var lastKeyLines = emptyList<String>()
            var tick = 0
            while (isActive && fgRecording) {
                val now = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
                val focusRaw = runCatching {
                    active.shell("dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -2").trim()
                }.getOrDefault("")
                val focus = focusRaw.lineSequence().firstOrNull { it.contains("mCurrentFocus") }
                    ?: focusRaw.lineSequence().firstOrNull().orEmpty()
                if (focus.isNotBlank() && focus != lastFocus) {
                    lastFocus = focus
                    val line = "[$now] 前台：${focus.trim().take(180)}"
                    withContext(Dispatchers.Main) { if (fgEvents.size < 4000) fgEvents.add(line) }
                }
                // 每 5 拍捞一次按键事件，按行去重，避免重复刷屏。
                if (tick % 5 == 0) {
                    val keyRaw = runCatching {
                        active.shell("logcat -d -b events -t 200 2>/dev/null | grep -iE 'KEYCODE_HOME|key_home' | tail -3").trim()
                    }.getOrDefault("")
                    val keyLines = keyRaw.lineSequence().filter { it.isNotBlank() }.toList()
                    val fresh = keyLines.filter { it !in lastKeyLines }
                    if (fresh.isNotEmpty() && keyLines.isNotEmpty()) {
                        lastKeyLines = keyLines
                        val stampKey = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
                        withContext(Dispatchers.Main) {
                            fresh.forEach { if (fgEvents.size < 4000) fgEvents.add("[$stampKey] 按键：${it.trim().take(160)}") }
                        }
                    }
                }
                tick++
                delay(1200)
            }
        }
    }

    fun stopForegroundRecording(export: Boolean = true) {
        fgRecording = false
        fgJob?.cancel()
        fgJob = null
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        fgEvents.add("[$stamp] 停止记录，共 ${fgEvents.size} 行")
        log("· 已停止前台记录，共 ${fgEvents.size} 行")
        if (export) {
            val text = buildString {
                appendLine("=== 前台记录（${fgEvents.size} 行）===")
                fgEvents.forEach { appendLine(it) }
                appendLine("=== 结束 ===")
            }
            exportDialog = "前台记录" to text
        }
    }

    LaunchedEffect(Unit) {
        log("· 橙龙桌面工具 ${BuildConfig.VERSION_NAME}")
        val crashPrefs = context.getSharedPreferences("crash", Context.MODE_PRIVATE)
        val crash = crashPrefs.getString("last", null)
        if (!crash.isNullOrBlank()) {
            crashPrefs.edit().remove("last").apply()
            val lines = crash.split('\n').filter { it.isNotBlank() }
            log("✗ 上次崩溃：${lines.firstOrNull()?.trim()?.take(140)}")
            lines.drop(1).take(5).forEach { log("   ${it.trim().take(140)}") }
        }
        // 工具自身升级：后台静默查一次，没网/拉不到就当没这回事，绝不弹错误。
        runCatching {
            val update = OnlineCatalog.loadUpdate()
            val skipped = prefs.getLong(KEY_UPDATE_SKIP, 0L)
            if (update != null && update.versionCode > BuildConfig.VERSION_CODE && update.versionCode != skipped) {
                updateFound = update
                if (updatePromptedVersion != update.versionCode) {
                    updatePromptedVersion = update.versionCode
                    showUpdateCard = true
                }
                log("· 发现新版本 ${update.versionName}，已显示更新提示")
            }
        }
        // 应用识别资料库：先读缓存 + 机型库说明（读盘，放 IO），再拉一次在线版，拉不到就继续用缓存。
        try {
            withContext(Dispatchers.IO) { AppLibrary.init(context) }
        } catch (_: Exception) {
        }
        log("· " + AppLibrary.coverage(emptyList()))
        // 机型库：24 小时内只查一次在线版，拉到新的下一轮清理就用新的那 492+ 台。
        try {
            ProfileSync.refresh(context, onLog = ::log)
        } catch (error: Exception) {
            log("· 机型库在线更新没成功，继续用${ProfileSync.sourceName(context)}：${error.message ?: error.javaClass.simpleName}")
        }
        try {
            AppLibrary.refresh(context, ::log)
        } catch (error: Exception) {
            log("· 识别资料库没拉到在线版，用${AppLibrary.sourceName()}版：${error.message ?: error.javaClass.simpleName}")
        }
        // 在线清单在下面 LaunchedEffect 里开机就拉：不连电视也要能看到最新版本。
    }

    /** 拉在线清单：进系列页自动拉；失败后由「重试」再拉。桌面三件套不依赖它。 */
    suspend fun loadOnlineCatalog() {
        onlineState = OnlineState.LOADING
        log("· 正在拉在线清单")
        val list = runCatching { OnlineCatalog.loadCatalog(::log) }.getOrDefault(emptyList())
        if (list.isNotEmpty()) {
            onlinePackages = list
            onlineState = OnlineState.READY
            log("✓ 在线清单已就绪：${list.size} 个版本可选")
        } else {
            onlineState = OnlineState.FAILED
            log("· 在线清单没拉到：桌面和系列软件都装不了（第一次装机必须先联网拉一次清单），检查网络后点「重试」")
        }
    }

    fun retryOnlineCatalog() {
        if (onlineState == OnlineState.LOADING) return
        scope.launch { loadOnlineCatalog() }
    }

    // 开机就拉一次在线清单：没连电视也能看到桌面/系列软件的最新版本，用户自己判断装不装。
    LaunchedEffect(Unit) {
        if (onlineState == OnlineState.IDLE) loadOnlineCatalog()
    }

    // 只有电视上才主动抢焦点；手机上不抢，避免出现不该有的焦点框。
    // 首页不再把焦点丢给日志框（以前一开就停在日志条上，往下按又直接跳到输入框），
    // 直接落在「自动查找」（已连接则落「连接」），方向键从这里开始走。
    LaunchedEffect(page, tvMode) {
        if (tvMode) {
            kotlinx.coroutines.delay(200)
            if (page == Page.HOME) runCatching { homeStartFocus.requestFocus() }
            else runCatching { pageFocusRequester.requestFocus() }
        }
    }

    // 进「桌面」或「橙龙系列软件」页时后台拉在线清单；没连电视也要能看最新版本。
    LaunchedEffect(page) {
        val needCatalog = page == Page.SERIES || page == Page.DESKTOP
        if (needCatalog && onlineState != OnlineState.LOADING && onlinePackages.isEmpty()) {
            loadOnlineCatalog()
        }
    }

    fun rememberAddress(address: String) {
        val next = loadHistory(prefs).filter { it != address }.toMutableList()
        next.add(0, address)
        val trimmed = next.take(MAX_HISTORY)
        prefs.edit().putString(KEY_LAST_IP, address).putString(KEY_HISTORY, trimmed.joinToString("\n")).apply()
        history.clear()
        history.addAll(trimmed)
    }

    fun isConnectionError(error: Throwable): Boolean {
        val text = (error.message ?: "") + " " + (error.cause?.message ?: "")
        // 读超时不是"连接断了"：慢电视上 pm install 跑十几秒很正常。当成连接错误会把
        // 后面的"改成系统安装器手动装"兜底直接跳掉，用户就看到一行失败日志收场。
        if (text.contains("timed out", ignoreCase = true) || text.contains("超时")) return false
        return listOf("Broken pipe", "Socket closed", "Connection reset", "连接 ADB 失败", "执行电视命令失败", "Stream closed", "连接已断开").any { it in text }
    }

    /** 支持 host、host:port，以及误粘成 host:port:port 的情况；没写端口就用 5555。 */
    fun splitAddress(raw: String): Pair<String, Int> {
        val parts = raw.trim().split(':').filter { it.isNotBlank() }
        val host = parts.firstOrNull().orEmpty()
        val port = parts.drop(1).mapNotNull { it.trim().toIntOrNull() }.firstOrNull { it in 1..65535 } ?: ADB_PORT
        return host to port
    }


    /** 详情用：去电视上读一次三道守护的真实状态。读不到就写「读不到」，不猜。 */
    fun loadGuardDetail() {
        val active = client ?: return
        scope.launch {
            detailLoading = true
            detailAcc = ""
            detailNotif = ""
            detailUsage = ""
            try {
                val pkg = runCatching {
                    val guard = "app.chenglong.tv"
                    if (active.shell("pm list packages $guard").contains("package:$guard")) guard else "app.orchard.tv"
                }.getOrDefault("app.orchard.tv")
                detailAcc = runCatching {
                    AccessibilityTools.stateOf(active, "$pkg/app.orchard.tv.guard.HomeGuardService").label
                }.getOrDefault("读不到")
                detailNotif = runCatching {
                    val raw = active.shell("settings get secure enabled_notification_listeners")
                    if (raw.contains(pkg)) "已开启" else "未开启"
                }.getOrDefault("读不到")
                detailUsage = runCatching {
                    val dump = active.shell("dumpsys activity services $pkg")
                    if (dump.contains("UsageGuardService")) "运行中" else "未运行"
                }.getOrDefault("读不到")
            } finally {
                detailLoading = false
            }
        }
    }

    fun deviceAliases(): List<String> = listOfNotNull(device?.deviceCode, device?.model).filter { it.isNotBlank() && it != "未知" }

    fun disabledRecordKey(): String = "disabled_byus_$ip"

    /** 这台电视的固件是否已知禁止安装第三方桌面类应用（按 IP 持久化），下次直接跳过替身。 */
    fun launcherBlockedKey(): String = "launcher_blocked_$ip"

    fun launcherBlocked(): Boolean = prefs.getBoolean(launcherBlockedKey(), false)

    fun markLauncherBlocked() {
        prefs.edit().putBoolean(launcherBlockedKey(), true).apply()
    }

    /** 这台电视是否已知有「桌面白名单」固件（homewhitelist，如 Skyworth/FFalcon），按 IP 持久化。 */
    fun homeWhitelistKey(): String = "home_whitelist_$ip"

    fun homeWhitelist(): Boolean = prefs.getBoolean(homeWhitelistKey(), false)

    fun markHomeWhitelist() {
        prefs.edit().putBoolean(homeWhitelistKey(), true).apply()
    }

    /** 两个固件策略 flag 命中任意一个，都走纯守护（不装替身、不引导设默认桌面）。 */
    fun pureGuardOnly(): Boolean = launcherBlocked() || homeWhitelist()

    /**
     * 小米/红米/POCO 电视：ROM 忽略标准默认桌面设置，只有它们需要主页替身。
     * 判断的是被连接的电视（device），不是运行桌面工具的手机——用小米手机连 TCL 时，
     * Build.BRAND 是 xiaomi 会把 TCL 误判成小米、给它装上替身。
     */
    fun isXiaomi(): Boolean {
        val brand = (device?.brand.orEmpty() + " " + device?.model.orEmpty()).lowercase()
        return brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") ||
            brand.contains("mitv") || brand.contains("mibox")
    }

    fun disabledByUs(): Set<String> = prefs.getStringSet(disabledRecordKey(), emptySet())?.toSet() ?: emptySet()

    fun recordDisabled(packageName: String) {
        prefs.edit().putStringSet(disabledRecordKey(), disabledByUs() + packageName).apply()
    }

    fun clearDisabledByUs() {
        prefs.edit().remove(disabledRecordKey()).apply()
    }

    /**
     * 原厂桌面被停用后，query-activities 就查不到它了（已停用组件不在结果里）。
     * 这里从「被停用的包」里逐个看 dumpsys，谁能声明 HOME 就试着启用它，再读组件名。
     * 试错成本可控：不是桌面的包会立刻被重新停用。
     */
    suspend fun findLauncherAmongDisabled(active: AdbClient): String? {
        val disabled = withContext(Dispatchers.IO) { runCatching { active.disabledPackages() }.getOrDefault(emptyList()) }
        if (disabled.isEmpty()) return null
        val hints = listOf("home", "launcher", "desktop", "cyberui", "tvhome", "mitv", "wall")
        val ordered = disabled.sortedByDescending { pkg -> hints.any { it in pkg.lowercase() } }
        log("· 桌面列表里没有原厂桌面，这 ${disabled.size} 个被停用的包里有可能是它，逐个确认")
        for (pkg in ordered) {
            val dump = withContext(Dispatchers.IO) {
                runCatching { active.shell("dumpsys package $pkg", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("")
            }
            if (!dump.contains("android.intent.category.HOME")) continue
            withContext(Dispatchers.IO) { runCatching { active.setPackageEnabled(pkg, true) } }
            val component = withContext(Dispatchers.IO) {
                runCatching { active.homeComponents().firstOrNull { it.startsWith("$pkg/") } }.getOrNull()
            }
            if (component != null) {
                log("✓ 找到被停用的原厂桌面：$component")
                return component
            }
            withContext(Dispatchers.IO) { runCatching { active.setPackageEnabled(pkg, false) } }
        }
        return null
    }

    /** 找这台电视的原厂桌面：当前系统里的 → 装机时记下的 → 被停用的包里翻。 */
    suspend fun findOriginalHome(active: AdbClient): String? {
        val homes = withContext(Dispatchers.IO) {
            active.homeComponents().filterNot {
                it.startsWith("app.orchard.tv") || it.startsWith("app.chenglong.tv") || it.startsWith("com.ts.launcher/")
            }
        }
        homes.firstOrNull { it.startsWith("com.tcl.cyberui") }?.let { return it }
        homes.firstOrNull()?.let { return it }
        val remembered = prefs.getString(KEY_ORIGINAL_HOME, "").orEmpty()
        if (remembered.isNotBlank()) {
            val alive = withContext(Dispatchers.IO) {
                runCatching { remembered.substringBefore('/') in active.installedPackages() }.getOrDefault(false)
            }
            if (alive) return remembered
        }
        return findLauncherAmongDisabled(active)
    }

    /** 关掉橙龙桌面的无障碍开机守护（只动我们自己那一条，别人的服务留着）。 */
    suspend fun turnOffOrchardGuard(active: AdbClient) {
        withContext(Dispatchers.IO) {
            runCatching {
                val current = active.shell("settings get secure enabled_accessibility_services").trim().removePrefix("null").trim()
                // 新 G 包 app.chenglong.tv 的组件是 app.chenglong.tv/app.orchard.tv.guard.*，前缀按包名过滤两套都要覆盖。
                val rest = current.split(':').filter {
                    it.isNotBlank() && !it.startsWith("app.orchard.tv") && !it.startsWith("app.chenglong.tv")
                }
                if (rest.isEmpty()) active.shell("settings delete secure enabled_accessibility_services")
                else active.shell("settings put secure enabled_accessibility_services '${rest.joinToString(":")}'")
            }
        }
    }

    /** 只把被我们停用过的预装重新启用：不动桌面、不卸载、不改别的设置。 */
    fun reenableCleanupPackages() {
        confirm = Confirm(
            "重新启用清理项",
            "只把之前清理预装时停用的包重新启用（pm enable）。不动默认桌面、不卸载橙龙桌面、不改其它设置。关机/语音关机失灵，或者某个功能突然没了，先用这个救。",
            suspend {
                val active = client ?: throw AdbException("未连接")
                val ourRecord = disabledByUs()
                val targets = if (ourRecord.isNotEmpty()) {
                    ourRecord.toList()
                } else {
                    val keepEnabled = setOf("android", "com.android.systemui", "com.android.settings", "app.orchard.tv", "app.chenglong.tv.lite", "app.orchard.tv.lite", "app.chenglong.tv", "com.ts.launcher")
                    withContext(Dispatchers.IO) { runCatching { active.disabledPackages() }.getOrDefault(emptyList()) }
                        .filter { it !in keepEnabled }
                        .also { log("· 没有本机的清理记录，按电视上当前被停用的 ${it.size} 个包恢复") }
                }
                var ok = 0
                var fail = 0
                if (targets.isEmpty()) log("· 没有被停用的预装，不用恢复")
                targets.distinct().forEach { packageName ->
                    val result = runCatching { withContext(Dispatchers.IO) { active.setPackageEnabled(packageName, true) } }
                    if (result.isSuccess) { ok++; log("已启用 $packageName") } else fail++
                }
                clearDisabledByUs()
                log("✓ 已重新启用 $ok 个预装，失败 $fail 个")
                Toast.makeText(context, "已重新启用 $ok 个", Toast.LENGTH_SHORT).show()
            },
        )
    }

    /** 唯一桌面保护：停用/卸载前确认还有别的桌面兜底，否则会黑屏。 */
    suspend fun hasFallbackHome(active: AdbClient, excluding: String): Boolean {
        val orchardInstalled = withContext(Dispatchers.IO) {
            runCatching { "app.orchard.tv" in active.installedPackages() || AdbClient.LITE_PACKAGES.any { it in active.installedPackages() } }.getOrDefault(false)
        }
        if (orchardInstalled) return true
        val others = withContext(Dispatchers.IO) {
            runCatching { active.homePackages().filterNot { it == excluding || it == "com.ts.launcher" } }.getOrDefault(emptyList())
        }
        return others.isNotEmpty()
    }

    /**
     * 停用前的桌面预检（竞品那条「停掉后还有谁能接主页键」）。
     * 先看声明了 HOME 的候选名单；名单查不出就按一次主页键实测前台落到哪个包，
     * 因为有的固件根本不报候选（dumpsys 里没有 HOME 解析项），只看名单会误判成「没人接」。
     */
    data class HomeFallback(
        val candidates: List<String>,
        val measured: String?,
        val verdict: String,
        val safeToDisable: Boolean,
    )

    suspend fun homeFallbackCheck(active: AdbClient, excluding: String): HomeFallback = withContext(Dispatchers.IO) {
        val candidates = runCatching {
            active.homePackages().filterNot { it == excluding || it == "com.ts.launcher" || it.startsWith("app.orchard.") }
        }.getOrDefault(emptyList())
        if (candidates.isNotEmpty()) {
            return@withContext HomeFallback(
                candidates = candidates,
                measured = null,
                verdict = "停用 $excluding 后还有 ${candidates.size} 个桌面能接主页键：${candidates.joinToString("、")}",
                safeToDisable = true,
            )
        }
        // 名单是空的：按一次主页键，看前台到底落到哪。
        runCatching { active.shell("input keyevent KEYCODE_HOME") }
        kotlinx.coroutines.delay(1200)
        val fg = runCatching {
            val win = active.shell("dumpsys window 2>/dev/null | grep -m1 mCurrentFocus").trim()
            win.ifBlank { active.shell("dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity").trim() }
        }.getOrDefault("")
        val fgPkg = Regex("([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/").find(fg)?.groupValues?.get(1).orEmpty()
        val safe = fgPkg.isNotBlank() && fgPkg != excluding
        HomeFallback(
            candidates = emptyList(),
            measured = fgPkg.ifBlank { null },
            verdict = when {
                safe -> "名单里查不到别的桌面，按主页键实测前台是 $fgPkg（能接住，但不确定长期）"
                fgPkg == excluding -> "名单是空的，按主页键还是回到 $excluding —— 停掉它电视就没有桌面了"
                else -> "名单是空的，按主页键读不到前台，无法确认还有桌面兜底"
            },
            safeToDisable = safe,
        )
    }

    /** 给日志用的一行结论；不阻断流程，只让人看清风险。 */
    suspend fun logHomeFallback(active: AdbClient, excluding: String): Boolean {
        val report = homeFallbackCheck(active, excluding)
        log(if (report.safeToDisable) "· 停用预检：${report.verdict}" else "· 停用预检：${report.verdict}（这一项已跳过）")
        return report.safeToDisable
    }

    suspend fun isTclDevice(active: AdbClient, brand: String): Boolean {
        if (brand.contains("TCL", ignoreCase = true)) return true
        if (device?.model?.contains("TCL", ignoreCase = true) == true) return true
        if (device?.deviceCode?.contains("tcl", ignoreCase = true) == true) return true
        val packages = runCatching { active.installedPackages() }.getOrDefault(emptySet())
        if (listOf("com.tcl.cyberui", "com.tcl.tv", "com.tcl.settings", "com.tcl.systemserver", "com.tcl.ffalcon").any { it in packages }) return true
        return runCatching { active.homePackages().any { it.startsWith("com.tcl.") } }.getOrDefault(false)
    }

    /** TCL 开机直启：让固件开机就拉起橙龙桌面，原厂桌面根本不出现（比守护去抢更彻底）。
     *  只对「声明了 HOME 且是当前默认桌面」的标准版有效；guard 版没有 HOME 声明，写了也不生效。 */
    suspend fun applyTclBootLaunch(active: AdbClient, pkg: String): String? = withContext(Dispatchers.IO) {
        if (pkg.endsWith(".lite")) return@withContext null
        if (!isTclDevice(active, device?.brand.orEmpty())) return@withContext null
        val declaresHome = runCatching { active.homePackages().any { it.startsWith("$pkg/") } }.getOrDefault(false)
        if (!declaresHome) {
            log("· 这个包没声明成桌面（G 版），TCL 开机直启不生效，跳过")
            return@withContext null
        }
        val home = runCatching { active.currentHomeComponent() }.getOrDefault("")
        if (!home.startsWith("$pkg/")) {
            log("· 当前默认桌面不是橙龙桌面，TCL 开机直启先不写（避免开机黑屏）")
            return@withContext null
        }
        val modeBefore = runCatching { active.shell("settings get system boot_app_mode").trim() }.getOrDefault("null")
        val compBefore = runCatching { active.shell("settings get system boot_app_componentname").trim() }.getOrDefault("null")
        prefs.edit().putString(KEY_TCL_BOOT_BEFORE, "$modeBefore|$compBefore").apply()
        runCatching { active.shell("settings put system boot_app_componentname $pkg/${orchardActivityName(pkg)}") }
        runCatching { active.shell("settings put system boot_app_mode boot_to_launch") }
        val modeAfter = runCatching { active.shell("settings get system boot_app_mode").trim() }.getOrDefault("")
        val compAfter = runCatching { active.shell("settings get system boot_app_componentname").trim() }.getOrDefault("")
        if (modeAfter == "boot_to_launch" && compAfter.startsWith("$pkg/")) {
            log("✓ TCL 开机直启已设置：开机直接进橙龙桌面（原厂桌面不出现）")
            "已开启"
        } else {
            log("· TCL 开机直启没写进去（mode=$modeAfter，component=$compAfter）；不影响守护兜底")
            null
        }
    }

    /** 还原 TCL 开机项：优先写回开前的原值，没记录就回到原厂桌面。 */
    suspend fun restoreTclBootLaunch(active: AdbClient, originalHome: String?) = withContext(Dispatchers.IO) {
        if (!isTclDevice(active, device?.brand.orEmpty())) return@withContext
        val saved = prefs.getString(KEY_TCL_BOOT_BEFORE, null).orEmpty()
        val mode = saved.substringBefore('|', "")
        val comp = saved.substringAfter('|', "")
        val targetComp = when {
            comp.isNotBlank() && comp != "null" -> comp
            !originalHome.isNullOrBlank() -> originalHome
            else -> null
        }
        val targetMode = when {
            mode.isNotBlank() && mode != "null" -> mode
            else -> "boot_launcher"
        }
        if (targetComp == null) {
            log("· 复原 TCL 开机项：读不到原厂桌面，跳过")
            return@withContext
        }
        runCatching { active.shell("settings put system boot_app_mode $targetMode") }
        runCatching { active.shell("settings put system boot_app_componentname $targetComp") }
        prefs.edit().remove(KEY_TCL_BOOT_BEFORE).apply()
        log("✓ TCL 开机项已复原：$targetMode / $targetComp")
    }

    /** 卸载橙龙桌面：必须先把原厂桌面设回去，否则卸完黑屏。 */
    fun uninstallOrchard() {
        confirm = Confirm(
            "卸载橙龙桌面",
            "按安全顺序：① 确认原厂桌面可用（被停用过会自动启用）② 默认桌面设回原厂 ③ 关掉橙龙桌面开机守护 ④ 卸载橙龙桌面。做完电视回到原厂桌面。",
            suspend {
                val active = client ?: throw AdbException("未连接")
                val original = findOriginalHome(active)
                    ?: throw AdbException("这台电视没有可用的原厂桌面，先别卸橙龙桌面（会黑屏）。请先去「电视原生系统管理」启用原厂桌面")
                withContext(Dispatchers.IO) { runCatching { active.setPackageEnabled(original.substringBefore('/'), true) } }
                withContext(Dispatchers.IO) { active.restoreHome(original) }
                log("✓ 默认桌面已设回：$original")
                withContext(Dispatchers.IO) { runCatching { restoreTclBootLaunch(active, original) } }
                refreshDefaultHome(active)
                turnOffOrchardGuard(active)
                log("· 橙龙桌面开机守护已关闭")
                // 新 G 包 app.chenglong.tv、标准版老 G 包 app.orchard.tv、Lite 都可能装着，全卸。卸载前先备份 APK，装坏了能滚回去。
                var anySuccess = false
                for (pkg in listOf("app.chenglong.tv", "app.orchard.tv", "app.chenglong.tv.lite", "app.orchard.tv.lite")) {
                    val present = withContext(Dispatchers.IO) { runCatching { pkg in active.installedPackages() }.getOrDefault(false) }
                    if (!present) continue
                    val backup = withContext(Dispatchers.IO) { runCatching { active.backupApk(pkg) }.getOrNull() }
                    if (backup != null) log("· $pkg 已备份到 $backup")
                    val result = withContext(Dispatchers.IO) {
                        runCatching { active.shell("pm uninstall $pkg", AdbClient.INSTALL_TIMEOUT_MS).trim() }.getOrDefault("")
                    }
                    if (result.contains("Success", true)) {
                        anySuccess = true
                        log("✓ $pkg 已卸载")
                    } else {
                        log("· $pkg 卸载没成功：${result.take(60).ifBlank { "电视没返回原因" }}")
                    }
                    val vInfo = withContext(Dispatchers.IO) { runCatching { active.installedVersionInfo(pkg) }.getOrNull() }
                    installed[pkg] = vInfo?.first
                    installedCodes[pkg] = vInfo?.second
                }
                if (!anySuccess) throw AdbException("卸载没成功：电视上没找到可卸载的橙龙桌面")
                Toast.makeText(context, "橙龙桌面已卸载", Toast.LENGTH_SHORT).show()
            },
        )
    }

    fun restoreOriginalSystem() {
        val active = client ?: return
        confirm = Confirm(
            "恢复电视原样",
            "按顺序做：① 默认桌面设回原厂桌面 ② 移除 主页键替身 ③ 关掉橙龙桌面的开机守护 ④ 撤掉给橙龙桌面的 ADB 授权 ⑤ 启用所有被停用的预装 ⑥ 确保系统安装器启用 ⑦ 卸载橙龙桌面。做完电视回到我们动手之前的样子。",
            suspend {
                // 原厂桌面可能被我们自己停用过，这时 query-activities 查不到它（已停用的组件不返回）。
                val original = findOriginalHome(active)
                    ?: throw AdbException("没读到原厂桌面，先别继续，避免黑屏")
                withContext(Dispatchers.IO) { runCatching { active.setPackageEnabled(original.substringBefore('/'), true) } }
                withContext(Dispatchers.IO) { active.restoreHome(original) }
                log("✓ 默认桌面已设回：$original")

                if (withContext(Dispatchers.IO) { runCatching { "com.ts.launcher" in active.installedPackages() }.getOrDefault(false) }) {
                    withContext(Dispatchers.IO) { runCatching { active.shell("pm uninstall --user 0 com.ts.launcher", AdbClient.INSTALL_TIMEOUT_MS) } }
                    log("· 主页键替身已移除")
                }

                // 守护 + relay 一起摘掉（1.4.5 起支持）：必须先于关守护/卸包，避免卸包时守护还在拉前台。
                // 回读 data= 才算数（result=0 只代表广播发得出去）；读不到只记一笔，不阻断还原。
                val resetOut = withContext(Dispatchers.IO) {
                    runCatching {
                        active.shell("am broadcast -a app.orchard.tv.CONFIG -n app.orchard.tv/.guard.ConfigReceiver --ez reset true", AdbClient.PROBE_TIMEOUT_MS)
                    }.getOrDefault("")
                }
                val resetCfg = resetOut.lineSequence().firstOrNull { it.contains("data=") }?.trim().orEmpty()
                if (resetCfg.contains("guard=off") || resetCfg.contains("filter_home=false")) {
                    log("✓ 守护配置通道已摘掉守护：$resetCfg")
                } else {
                    log("· 没确认到守护通道回读（固件可能禁了接收器），继续走后面的还原步骤")
                }

                turnOffOrchardGuard(active)
                log("· 橙龙桌面开机守护已关闭")

                // 还原屏保 + ADB：在 revoke WRITE_SECURE_SETTINGS 之前先发广播，
                // 否则用户恢复原样后，桌面 App 还会继续抢屏保、继续保 ADB。
                withContext(Dispatchers.IO) {
                    runCatching {
                        active.shell("am broadcast -a app.orchard.tv.CONFIG -n app.orchard.tv/.guard.ConfigReceiver --ez own_screensaver false --ez keep_adb false", AdbClient.PROBE_TIMEOUT_MS)
                    }
                }
                log("· 已通知橙龙桌面停止抢屏保、停止保 ADB")

                withContext(Dispatchers.IO) {
                    listOf(
                        "pm revoke app.orchard.tv android.permission.WRITE_SECURE_SETTINGS",
                        "appops set app.orchard.tv SYSTEM_ALERT_WINDOW default",
                        "appops set app.orchard.tv WRITE_SETTINGS default",
                        "appops set app.orchard.tv REQUEST_INSTALL_PACKAGES default",
                        "appops set app.orchard.tv GET_USAGE_STATS default",
                        "appops set app.orchard.tv android:get_usage_stats default",
                        "appops set app.orchard.tv APP_AUTO_START default",
                        "appops set app.orchard.tv APP_ASSOC_START default",
                    ).forEach { command -> runCatching { active.shell(command) } }
                }
                log("· 橙龙桌面的自启动授权已撤销")

                val keepEnabled = setOf(
                    "android", "com.android.systemui", "com.android.settings",
                )
                val disabled = withContext(Dispatchers.IO) { runCatching { active.disabledPackages().toSet() }.getOrDefault(emptySet()) }
                val targets = (disabledByUs() + disabled)
                    .filter {
                        it !in keepEnabled && !it.startsWith("app.orchard.tv") &&
                            !it.startsWith("app.chenglong.tv") && it != "com.ts.launcher"
                    }
                    .distinct()
                var ok = 0
                var fail = 0
                targets.forEach { packageName ->
                    val result = runCatching { withContext(Dispatchers.IO) { active.setPackageEnabled(packageName, true) } }
                    if (result.isSuccess) ok++ else fail++
                }
                log("✓ 已重新启用 $ok 个预装，失败 $fail 个")

                withContext(Dispatchers.IO) { runCatching { active.shell("pm enable com.android.packageinstaller") } }
                log("✓ 系统安装器已启用")

                var uninstalledAny = false
                for (pkg in listOf("app.chenglong.tv", "app.orchard.tv", "app.chenglong.tv.lite", "app.orchard.tv.lite")) {
                    val present = withContext(Dispatchers.IO) { runCatching { pkg in active.installedPackages() }.getOrDefault(false) }
                    if (!present) continue
                    val backup = withContext(Dispatchers.IO) { runCatching { active.backupApk(pkg) }.getOrNull() }
                    if (backup != null) log("· $pkg 已备份到 $backup")
                    val out = withContext(Dispatchers.IO) { runCatching { active.shell("pm uninstall $pkg", AdbClient.INSTALL_TIMEOUT_MS).trim() }.getOrDefault("") }
                    if (out.contains("Success", true)) { uninstalledAny = true; log("✓ $pkg 已卸载") } else log("· $pkg 卸载没成功：${out.take(60)}")
                    val vInfo = withContext(Dispatchers.IO) { runCatching { active.installedVersionInfo(pkg) }.getOrNull() }
                    installed[pkg] = vInfo?.first
                    installedCodes[pkg] = vInfo?.second
                }
                if (!uninstalledAny) log("· 电视上没有橙龙桌面可卸载")

                refreshDefaultHome(active)
                clearDisabledByUs()
                log("✓ 已恢复原样")
            },
        )
    }

    fun disconnect() {
        client?.close()
        client = null
        device = null
        installed.clear()
        launchers.clear()
        status = "未连接"
    }

    /** 探测这台电视是否有「桌面白名单」固件（homewhitelist，如 Skyworth/FFalcon）。命中持久化。 */
    /** 电视应用卸载：按本机品牌/型号/SDK 匹配机型档案，和电视已装包求交集。 */
    suspend fun scanUninstallApps(active: AdbClient) = withContext(Dispatchers.IO) {
        uninstallBusy = true
        try {
            val installed = active.installedPackages()
            val result = UninstallProfiles.match(
                context, device?.brand, device?.model, device?.sdk, installed,
            )
            withContext(Dispatchers.Main) {
                uninstallMatch = result
                // 默认只勾"建议删"（等级 0），锁定/保护不勾。
                uninstallSelected = result?.apps?.filter { it.level == 0 }?.map { it.packageName }?.toSet().orEmpty()
            }
            if (result == null) log("· 这台电视在卸载库里没有对应机型档案，无法给出中文名和建议")
            else log("· 卸载扫描：机型 ${result.profileId}，识别 ${result.apps.size} 个预装（建议删 ${result.apps.count { it.level == 0 }}）")
        } catch (e: Exception) {
            log("✗ 卸载扫描失败：${e.message ?: e.javaClass.simpleName}")
        } finally {
            withContext(Dispatchers.Main) { uninstallBusy = false }
        }
    }

    /** 批量卸载选中的应用：pm uninstall -k --user 0，保护项一律跳过。 */
    suspend fun uninstallSelectedApps() = withContext(Dispatchers.IO) {
        val active = client ?: return@withContext
        val targets = uninstallSelected.toList()
        if (targets.isEmpty()) return@withContext
        withContext(Dispatchers.Main) { uninstallBusy = true }
        var ok = 0
        for (pkg in targets) {
            // 保护/锁定项不许删（即便 UI 勾上了，这里再兜一层）。
            val level = UninstallProfiles.protectedLevel(pkg)
            if (level == 1 || level == 2) {
                log("· 跳过受保护应用：$pkg")
                continue
            }
            val result = runCatching { active.shell("pm uninstall -k --user 0 $pkg", 20_000).trim() }.getOrDefault("")
            if (result.contains("Success", ignoreCase = true)) {
                ok++
                log("✓ 已卸载 $pkg")
            } else {
                log("✗ 卸载失败 $pkg：${result.ifBlank { "无返回" }}")
            }
        }
        withContext(Dispatchers.Main) {
            uninstallBusy = false
            uninstallSelected = emptySet()
        }
        // 卸载后重扫一次，列表刷新。
        scanUninstallApps(active)
        log("· 卸载完成：成功 $ok / ${targets.size}")
    }

    suspend fun detectHomeWhitelist(active: AdbClient, packageList: String? = null) {
        if (homeWhitelist()) return
        // 连接阶段已经拿过一次 pm list packages，传进来复用，别为白名单检测再跑一遍（慢）。
        val pkgs = packageList ?: withContext(Dispatchers.IO) { runCatching { active.shell("pm list packages 2>/dev/null").trim() }.getOrDefault("") }
        var hit = pkgs.contains("com.xiaopaitech.wallpaperlauncher") ||
            pkgs.contains("com.xiaopaitech.supportsdk") ||
            pkgs.contains("xiaopai", ignoreCase = true)
        if (!hit) {
            val prop = withContext(Dispatchers.IO) { runCatching { active.shell("getprop 2>/dev/null | grep -i homewhitelist").trim() }.getOrDefault("") }
            hit = prop.isNotBlank()
        }
        if (!hit) {
            val lc = withContext(Dispatchers.IO) { runCatching { active.shell("logcat -d -t 500 2>/dev/null | grep -i homewhitelist | head -3").trim() }.getOrDefault("") }
            hit = lc.isNotBlank()
        }
        if (hit) {
            markHomeWhitelist()
            log("· 这台电视有桌面白名单（homewhitelist），只用守护模式")
        }
    }

    fun refreshVersions(active: AdbClient) {
        scope.launch {
            (OrangeInstaller.catalog + OrangeInstaller.desktopLite).forEach { spec ->
                val vInfo = withContext(Dispatchers.IO) {
                    runCatching { active.installedVersionInfo(spec.packageName) }.getOrDefault(null to null)
                }
                val version = vInfo.first
                // 读不到版本不等于没装：电视待机掐断 ADB 时 shell 会静默失败，
                // 这时只写日志会把装着的应用显示成「未安装」。用 pm list 复核一次。
                val present = if (version == null) {
                    withContext(Dispatchers.IO) { runCatching { active.isPackageInstalled(spec.packageName) }.getOrDefault(false) }
                } else true
                installed[spec.packageName] = if (version != null) version else if (present) "已安装" else null
                installedCodes[spec.packageName] = vInfo.second
                if (version == null && present) log("· ${spec.name} 装上了但读不到版本号（ADB 可能断了），界面按已安装显示")
            }
            // G 版新包名 app.chenglong.tv 不在 catalog 里（catalog 的桌面条目都是 app.orchard.tv），
            // 单独读一次版本，卡片才能按电视上实际装的那个包显示版本号。
            val altGuard = withContext(Dispatchers.IO) { runCatching { active.installedVersionInfo("app.chenglong.tv") }.getOrDefault(null to null) }
            installed["app.chenglong.tv"] = altGuard.first
            installedCodes["app.chenglong.tv"] = altGuard.second
            // 变体识别：guard 版（versionName 带 -guard）还是标准版，以及现在有没有桌面身份。
            guardMode = withContext(Dispatchers.IO) { runCatching { active.isGuardVariant() }.getOrDefault(false) }
            val desktopPkg = withContext(Dispatchers.IO) { runCatching { active.installedDesktopPackage() }.getOrDefault(null) }
            desktopHasHome = withContext(Dispatchers.IO) {
                runCatching {
                    if (desktopPkg != null) active.hasHomeIdentity(desktopPkg)
                    else active.hasHomeIdentity("app.orchard.tv")
                }.getOrDefault(false)
            }
        }
    }

    /** 在线清单里找和这个 spec 对应的在线版本（桌面三件套按 variant 区分：standard/guard/lite）。 */
    fun onlineFor(spec: SoftwareSpec): OnlinePackage? {
        val wantVariant = spec.variant ?: when {
            spec.assetName.contains("lite", true) -> "lite"
            spec.assetName.contains("guard", true) -> "guard"
            spec.assetName.contains("standard", true) -> "standard"
            else -> null
        }
        return onlinePackages.firstOrNull { p ->
            // 桌面包按「变体 + 身份包名」匹配：guard 变体线上可能已经改成新包 app.chenglong.tv，
            // 本地 spec 仍写着 app.orchard.tv，只比字符串会永远匹配不到。
            val sameVariant = wantVariant == null || p.variant == wantVariant
            sameVariant && OrangeInstaller.acceptsPackage(spec, p.packageName)
        }
    }

    /** 这个包是不是只有在线版（assets 里没有任何安装包了：桌面三件套和系列软件全是在线取包）。 */
    fun isOnlineOnly(spec: SoftwareSpec): Boolean = spec.onlineOnly

    fun sizeText(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / 1024.0 / 1024 / 1024)
        bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024)
        else -> "%.0f KB".format(bytes / 1024.0)
    }

    /** 下载进度日志：最多 800ms 打一条，避免刷屏。 */
    fun reportDownload(label: String, done: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (done < total && now - lastDownloadLog < 800) return
        lastDownloadLog = now
        log(if (total > 0) "· 正在下载 $label ${sizeText(done)} / ${sizeText(total)}" else "· 正在下载 $label ${sizeText(done)}")
    }

    /** 下载彻底失败时的手动安装指引：直链 + 网盘，别让用户只看到一句「下载失败」。 */
    fun logManualInstall(spec: SoftwareSpec, online: OnlinePackage, error: Exception) {
        val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        log("✗ ${spec.name} ${online.versionName} 下载没成功：$reason")
        online.file.urls.firstOrNull()?.let { direct ->
            log("→ 手动装：浏览器打开这个直链下载，再传到电视安装 $direct")
        }
        // 清单的 fileName 是 GitHub Release 上的名字（ChenglongTV-…），不是网盘上的；
        // 照着它找会找不到。用 CHFS 实际存的中文名。
        val chfsName = OnlineCatalog.chfsDesktopFileName(online.versionName, spec.variant ?: online.variant)
            ?: online.file.fileName
        log("→ 或者打开网盘 ${OnlineCatalog.CHFS_BASE} 找 $chfsName，下载后拷到 U 盘插电视装")
    }

    /**
     * 取安装计划：桌面包一律在线取（assets 里不再内置），系列软件在线版本更高时也走下载。
     * 下载顺序：清单里的源（gitee → gh-proxy → github → ghfast）→ CHFS 兜底；
     * 缓存按「包名-sha前8位」存，命中就复用；失败给手动安装指引，不只报一句错。
     */
    suspend fun readPlanSmart(spec: SoftwareSpec): InstallPlan {
        stageTracker.enter("取安装包（${spec.name}）")
        val online = onlineFor(spec)
        if (online != null && (isOnlineOnly(spec) || online.versionCode > spec.bundledCode)) {
            val cacheDir = OnlineCatalog.apkCacheDir(context)
            val cacheName = OnlineCatalog.apkCacheName(spec.packageName, online.file.sha256)
            val cached = File(cacheDir, cacheName)
            if (cached.exists() && (online.file.size <= 0 || cached.length() == online.file.size)) {
                log("· 本地已经有 ${spec.name} ${online.versionName} 的安装包，直接用缓存（不重新下载）")
            } else {
                val builtIn = if (spec.bundledVersion.isBlank()) "" else "（内置 ${spec.bundledVersion}）"
                log("· 在线有 ${spec.name} ${online.versionName}$builtIn，开始下载")
            }
            // 四个正式源全挂以后才试 CHFS；别名规则 clTV-<版本>[-G|-L].apk，只有桌面三件套有。
            val chfs = listOfNotNull(OnlineCatalog.chfsDesktopUrl(online.versionName, spec.variant ?: online.variant))
            val file = try {
                // 日志里按网盘的叫法显示：guard 版的 versionName 是 2.0.4-guard，写 2.0.4-G 更好认。
                stageTracker.enter("下载安装包（${spec.name} ${online.versionName.replace("-guard", "-G")}）")
                downloadJob = kotlinx.coroutines.currentCoroutineContext()[Job]
                OnlineCatalog.download(
                    online.file,
                    cacheDir,
                    onProgress = { done, total -> reportDownload(spec.name, done, total) },
                    cacheName = cacheName,
                    extraUrls = chfs,
                )
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                log("· 已停止下载 ${spec.name}，还没有往电视上装任何东西")
                throw e
            } catch (e: Exception) {
                logManualInstall(spec, online, e)
                throw AdbException("${spec.name} 下载失败：${e.message ?: "网络不通"}")
            } finally {
                downloadJob = null
            }
            log("✓ ${spec.name} 下载完成（${sizeText(file.length())}）${
                if (online.file.sha256.isBlank()) "；清单没写 SHA-256，只按大小核对，未做完整性校验"
                else "并校验通过"
            }")
            stageTracker.enter("校验安装包（${spec.name}）")
            val onlineSpec = spec.copy(
                bundledVersion = if (online.variant == "guard") "${online.versionName}-guard" else online.versionName,
                bundledCode = online.versionCode,
            )
            val plan = withContext(Dispatchers.IO) { OrangeInstaller.readPlanFromBytes(context, onlineSpec, file.readBytes()) }
            if (!OrangeInstaller.acceptsPackage(spec, plan.packageName)) throw AdbException("下载的包不是${spec.name}（实际 ${plan.packageName}）")
            return plan
        }
        if (isOnlineOnly(spec)) {
            throw AdbException("${spec.name}是在线安装的，现在还没拉到在线清单。检查手机网络后点「重试」")
        }
        return withContext(Dispatchers.IO) { OrangeInstaller.readPlan(context, spec) }
    }

    /** 点底部版本号手动查一次更新：不管当前有没有查到新版本，都必须给出结果。 */
    suspend fun checkUpdateNow() {
        if (updateChecking) return
        updateChecking = true
        log("· 正在检查新版本…")
        try {
            val update = withContext(Dispatchers.IO) { OnlineCatalog.loadUpdate() }
            when {
                update == null -> log("· 检查更新失败：连不上更新服务器，检查手机网络后再点一次")
                update.versionCode <= BuildConfig.VERSION_CODE -> log("✓ 已经是最新版本 ${BuildConfig.VERSION_NAME}")
                else -> {
                    updateFound = update
                    log("· 发现新版本 ${update.versionName}，更新内容在下面这张卡片里")
                    showUpdateCard = true
                }
            }
        } finally {
            updateChecking = false
        }
    }

    /** 记住这个版本「以后再说」：同一版本不再提示，更高版本还会提示。 */
    fun skipUpdate(versionCode: Long) {
        prefs.edit().putLong(KEY_UPDATE_SKIP, versionCode).apply()
        showUpdateCard = false
    }

    /** 下载工具自身升级包；下载完按钮变「安装」。 */
    fun startSelfUpdate(update: ManagerUpdate) {
        if (updateDownloading) return
        scope.launch {
            updateDownloading = true
            updateProgress = 0f
            try {
                log("· 正在下载橙龙桌面工具 ${update.versionName}（${sizeText(update.file.size)}）")
                val file = OnlineCatalog.download(update.file, OnlineCatalog.updateDir(context), onProgress = { done, total ->
                    handler.post { updateProgress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null }
                    reportDownload("橙龙桌面工具 ${update.versionName}", done, total)
                }, onSource = { channel ->
                    handler.post { updateChannel = channel }
                    log("· 正在从 ${channel} 下载橙龙桌面工具 ${update.versionName}")
                })
                updateFile = file
                updateProgress = null
                updateChannel = ""
                log("✓ 下载完成，点「安装」就能装（原来的数据都在）")
            } catch (error: Exception) {
                updateProgress = null
                updateChannel = ""
                log("✗ 工具更新没下下来：${error.message ?: error.javaClass.simpleName}")
            } finally {
                updateDownloading = false
            }
        }
    }

    /** 在手机上拉起安装器装新版本工具（Android 8+ 先确认「安装未知应用」已允许）。 */
    fun openLocalInstaller(file: File) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                log("· 手机还没允许「安装未知应用」，先打开设置页；允许后回来点「安装」")
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                return@runCatching
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            log("→ 手机上已经弹出安装器：点「安装」覆盖装就行，原来的数据都在")
        }.onFailure {
            log("✗ 打不开手机安装器：${it.message ?: it.javaClass.simpleName}（安装包在 ${file.absolutePath}）")
        }
    }

    /** 版本比较：负数=电视旧，0=相同，正数=电视新（电视高于内置绝不能降级）。解析不了按相等并记日志。 */
    fun compareVersions(installed: String?, bundled: String): Int {
        val r = compareVersionsPure(installed, bundled)
        if (r == null) {
            log("· 版本号解析失败，按相等处理（电视 ${installed ?: "无"} / 内置 $bundled）")
            return 0
        }
        return r
    }

    /**
     * 带 versionCode 的版本比较：负数=电视旧，0=相同，正数=电视新。
     * 先比真实 versionCode —— 这是唯一可靠的新旧依据；code 拿不到（老固件 dumpsys 没这行）才退回比 versionName。
     * 例：内置 1.4.0 的 versionCode 是 142，电视上的 1.4.1-test5 是 141，按名字比会判反、挡住升级，按 code 比才对。
     */
    /** 界面上该显示的「最新版本」：桌面包只认在线清单，系列软件在线比内置新就显示在线。 */
    fun bestLabel(spec: SoftwareSpec): Pair<String, Boolean> {
        val online = onlineFor(spec)
        return when {
            online == null -> if (spec.onlineOnly) "在线清单没拉到" to false else spec.bundledVersion to false
            spec.onlineOnly || online.versionCode > spec.bundledCode -> online.versionName.removeSuffix("-guard") to true
            else -> spec.bundledVersion to false
        }
    }

    fun compareInstalled(installedName: String?, installedCode: Long?, spec: SoftwareSpec): Int {
        // 在线版本更高时以在线为准，界面上的「可更新到」才和点下去装的一致。
        val online = onlineFor(spec)
        val bestCode = if (spec.onlineOnly) online?.versionCode ?: 0L else maxOf(spec.bundledCode, online?.versionCode ?: 0L)
        val bestName = when {
            spec.onlineOnly -> online?.versionName ?: ""
            (online?.versionCode ?: 0L) > spec.bundledCode -> online!!.versionName
            else -> spec.bundledVersion
        }
        if (installedCode != null && installedCode > 0 && bestCode > 0) {
            val byCode = installedCode.compareTo(bestCode)
            // 版本号相同但一方是 test 包时，编号比不出版本关系：
            // 1.4.6-test1 与 1.4.6 同为 148，得靠名字里的 testN 判（test 包按「后出的」算）。
            if (byCode != 0 || installedName.isNullOrBlank()) return byCode
            return compareVersions(installedName, bestName) ?: 0
        }
        return compareVersions(installedName, bestName)
    }

    fun refreshLaunchers(active: AdbClient) {
        scope.launch {
            launchers.clear()
            launchers.addAll(withContext(Dispatchers.IO) {
                active.homePackages().filterNot { it.startsWith("app.orchard.tv") || it.startsWith("app.chenglong.tv") }
            })
        }
    }

    /**
     * 自启自查：橙龙桌面装好了、但自启被电视卫士拦着，开机就不会自己起。
     * 全通过返回 null（正常不刷日志），有被拦的才返回一句话。
     */
    suspend fun checkAutoStartBlocked(active: AdbClient): String? = withContext(Dispatchers.IO) {
        val pkg = active.installedDesktopPackage() ?: return@withContext null
        val result = AutoStartRepair.inspect(active, pkg, repair = true, log = ::log)
        if (result.state == AutoStartRepair.State.Allowed) {
            val enabled = active.shell("settings get secure enabled_accessibility_services")
            if (enabled.contains("$pkg/") && !AutoStartRepair.boundInDump(active.shell("dumpsys accessibility"), pkg)) {
                AutoStartRepair.reloadAndVerify(active, pkg, ::log)
            }
            null
        } else result.detail
    }

    fun connect(target: String = ip, tlsMode: Boolean = false, keepLogs: Boolean = false) {
        val address = target.trim()
        if (address.isEmpty() || busy) return
        scope.launch {
            busy = true
            disconnect()
            if (!keepLogs) logs.clear()
            found.clear()
            ip = address
            rememberAddress(address)
            val (host, port) = splitAddress(address)
            status = "连接中…"
            log("正在连接 $host:$port …")
            log("（电视屏幕上若弹「允许 USB 调试」，用遥控器点「允许」）" )
            var candidate: AdbClient? = null
            var retryAsTls = false
            try {
                val info = withContext(Dispatchers.IO) {
                    candidate = AdbClient.open(context, host, port, onLog = ::log, tls = tlsMode)
                    candidate!!.readDeviceInfo()
                }
                client = candidate
                device = info
                status = "已连接"
                healthChecked = false
                log("✓ 连接成功 · 老铁上线了")
                log("· 橙龙桌面工具 ${BuildConfig.VERSION_NAME}")
                // 连上就主动查一次工具更新：有新版本直接弹卡片，不看「以后再说」。
                runCatching {
                    val update = OnlineCatalog.loadUpdate()
                    if (update != null && update.versionCode > BuildConfig.VERSION_CODE) {
                        updateFound = update
                        if (updatePromptedVersion != update.versionCode &&
                            prefs.getLong(KEY_UPDATE_SKIP, 0L) != update.versionCode
                        ) {
                            updatePromptedVersion = update.versionCode
                            showUpdateCard = true
                            log("· 发现新版本 ${update.versionName}，已弹出更新提示")
                        }
                    }
                }
                log("   稳稳的 ✓")
                log("✓ ${info.brand} ${info.model} · Android ${info.androidVersion}（SDK ${info.sdk}）")
                val activeNow = candidate!!
                // 连接阶段只做最少探测（就 2 条命令）：variant + 包列表。
                // 自启核验/传输探测/默认桌面/前台/机型匹配等重命令全部延后到真正用它的页面，
                // 否则一连上就连发十几条命令，adbd 会在命令间隙把会话当空闲清理，随后全命令超时掉线。
                guardMode = withContext(Dispatchers.IO) { runCatching { activeNow.isGuardVariant() }.getOrDefault(false) }
                val pkgSet = withContext(Dispatchers.IO) { runCatching { activeNow.installedPackages() }.getOrDefault(emptySet()) }
                standinInstalled = "com.ts.launcher" in pkgSet
                if (guardMode) log("· 已装橙龙桌面是 guard 版（守护模式，无桌面身份，原厂桌面保留）")
                refreshVersions(candidate!!)
                log("→ 可以「安装橙龙桌面」或「清理预装」了")
                if (pendingRestore) {
                    pendingRestore = false
                    log("· 已连上，恢复原样的确认卡这就弹出来（只弹确认，不自动动手）")
                    restoreOriginalSystem()
                }
                // 未连接时点功能触发的自动连接：连上后接着做刚才那件事。
                pendingAction?.let { action ->
                    pendingAction = null
                    log("· 已连上，继续刚才的操作")
                    action()
                }
            } catch (error: Exception) {
                val reason = error.message ?: error.javaClass.simpleName
                // 连上过后面才断（candidate 非空）= 待机断连，不是地址问题。
                val wasConnected = candidate != null
                candidate?.close()
                status = "连接失败"
                log("✗ 连接失败：$reason")
                if (pendingRestore) {
                    pendingRestore = false
                    log("· 自动连接没成功，恢复原样先不动手，手填地址连上再点")
                }
                if (pendingAction != null) {
                    pendingAction = null
                    log("· 自动连接没成功，刚才的操作先不做了；手填地址连上再点")
                }
                // 先判是哪一类问题，再给对应引导；配对类不需要再测端口，省一次等待。
                val pairingLike = reason.contains("加密") || reason.contains("无线调试") || reason.contains("配对")
                val portNowOpen = if (pairingLike) null else withContext(Dispatchers.IO) { isPortOpen(host, port) }
                val legacyOpen = if (pairingLike || port == 5555) null else withContext(Dispatchers.IO) { isPortOpen(host, 5555) }
                val (symptom, guide) = ConnectDiagnosis.judge(
                    ConnectFacts(
                        address = "$host:$port",
                        port = port,
                        tlsMode = tlsMode,
                        reason = reason,
                        portOpen = portNowOpen,
                        legacyPortOpen = legacyOpen,
                        connectedThenDropped = wasConnected,
                        pairingServiceSeen = pairingLike,
                    )
                )
                log("· 判断：${symptom.label}")
                guide.forEach { line -> log("  $line") }
                if (!tlsMode && symptom == ConnectSymptom.PAIRING_REQUIRED) {
                    // 这是无线调试的加密端口：换加密方式再连一次是唯一正确连法，
                    // 自动做，不弹配对窗（已经配对过的电视会直接连上）。
                    log("· 这就改用加密方式重连一次（从来没配过对的话，先点「配对」填 6 位码）")
                    retryAsTls = true
                }
            } finally {
                busy = false
            }
            if (retryAsTls) connect(address, tlsMode = true, keepLogs = true)
        }
    }

    /** 用 mDNS 找无线调试服务：Android 11+ 的电视会广播 _adb-tls-connect._tcp，端口是随机的。 */
    fun startMdnsDiscovery(
        onFound: (String) -> Unit,
        types: List<String> = listOf("_adb-tls-connect._tcp", "_adb._tcp", "_adb-tls-pairing._tcp"),
        timeoutMs: Long = 6000,
    ) {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? android.net.nsd.NsdManager ?: return
        val listeners = mutableListOf<android.net.nsd.NsdManager.DiscoveryListener>()
        types.forEach { type ->
            val listener = object : android.net.nsd.NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onServiceFound(info: android.net.nsd.NsdServiceInfo) {
                    runCatching {
                        nsd.resolveService(info, object : android.net.nsd.NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: android.net.nsd.NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(serviceInfo: android.net.nsd.NsdServiceInfo) {
                                val host = serviceInfo.host?.hostAddress ?: return
                                val port = serviceInfo.port
                                if (port in 1..65535) onFound("$host:$port")
                            }
                        })
                    }
                }
                override fun onServiceLost(serviceInfo: android.net.nsd.NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            listeners += listener
            runCatching { nsd.discoverServices(type, android.net.nsd.NsdManager.PROTOCOL_DNS_SD, listener) }
        }
        scope.launch {
            kotlinx.coroutines.delay(timeoutMs)
            listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
        }
    }

    /** 配对成功后，等电视广播 _adb-tls-connect 端口，优先取刚配对那台。 */
    suspend fun findTlsConnectAddress(pairHost: String): String? {
        val hits = java.util.Collections.synchronizedList(mutableListOf<String>())
        startMdnsDiscovery(
            onFound = { address -> if (address !in hits) hits += address },
            types = listOf("_adb-tls-connect._tcp"),
            timeoutMs = 7000,
        )
        repeat(14) {
            kotlinx.coroutines.delay(500)
            hits.firstOrNull { it.substringBefore(':') == pairHost }?.let { return it }
        }
        return hits.firstOrNull()
    }

    fun discover() {
        if (scanning || busy) return
        val prefix = localIpv4Prefix()
        if (prefix == null) {
            log("自动查找失败：没有可用局域网")
            return
        }
        scope.launch {
            scanning = true
            found.clear()
            // 异常也要把 scanning 归位，否则「自动查找」按钮会一直禁用、遥控器再也选不中它。
            try {
                // 两条腿一起找：mDNS 认无线调试（端口随机的那种），再加 5555 网段扫描。
                val mdnsHits = mutableListOf<String>()
                startMdnsDiscovery(onFound = { address ->
                    if (address !in mdnsHits) {
                        mdnsHits += address
                        found.add(address)
                        log("· 发现无线调试：$address")
                    }
                })
                log("扫描 $prefix.1-254 的 5555 端口，同时找无线调试广播")
                val results = withContext(Dispatchers.IO) {
                    (1..254).map { host -> async { if (isPortOpen("$prefix.$host", ADB_PORT)) "$prefix.$host" else null } }.awaitAll().filterNotNull()
                }
                kotlinx.coroutines.delay(1500)
                val all = (results + mdnsHits).distinct()
                found.clear()
                found.addAll(all)
                if (all.isNotEmpty()) {
                    showDevicePicker = true
                    log("发现 ${all.size} 台设备，等待选择")
                } else {
                    status = "未找到设备"
                    Toast.makeText(context, "未找到电视，请确认同一 Wi-Fi 并开启网络 ADB", Toast.LENGTH_LONG).show()
                    log("没找到开放 5555 的电视，也没收到无线调试广播")
                }
            } catch (error: Exception) {
                status = "查找失败"
                log("✗ 自动查找失败：${error.message ?: error.javaClass.simpleName}")
            } finally {
                scanning = false
            }
        }
    }

    /**
     * 执行一个需要电视连接的操作：已连就立刻做；没连就自动连（有 IP 直连、没 IP 自动查找），
     * 连上后接着做。二级页因此不必先连接就能进。
     * 定义在 connect/discover 之后——本文件都是 ManagerScreen 内的局部函数，不能前向引用。
     */
    fun ensureConnected(then: (AdbClient) -> Unit) {
        if (client != null) { then(client!!); return }
        if (busy || scanning) { log("· 正在连接/查找中，稍等一下再点"); return }
        pendingAction = { client?.let(then) }
        if (ip.isNotBlank()) {
            log("· 还没连电视，用输入框里的 ${ip.trim()} 自动连接，连上后继续刚才的操作")
            connect(ip)
        } else {
            log("· 还没连电视，输入框里也没有 IP，自动查找设备，选好后继续刚才的操作")
            discover()
        }
    }

    /** 把异常翻成人话，别让用户看到光秃秃的异常类名。 */
    fun describeError(error: Exception): String {
        val msg = error.message?.take(160)?.trim()
        return when {
            error is android.os.NetworkOnMainThreadException -> "网络操作在主线程执行了（应用 bug）"
            !msg.isNullOrBlank() -> msg
            else -> error.javaClass.simpleName
        }
    }

    /** 和 runAction 一样，但显式传入已连接的 client（配合 ensureConnected 用）。 */
    fun runActionOn(active: AdbClient, action: suspend (AdbClient) -> Unit) {
        scope.launch {
            busy = true
            try { withContext(Dispatchers.IO) { action(active) } }
            catch (error: Exception) { log("✗ 操作失败：${describeError(error)}") }
            finally { busy = false }
        }
    }

    fun runAction(action: suspend (AdbClient) -> Unit) {
        val active = client ?: return
        runActionOn(active, action)
    }

    /** 某个预装包为什么不能勾（null = 可以停）。桌面/关机/输入法/Google 关键包都在保护范围。 */
    fun cleanupProtectedReason(packageName: String, homes: Set<String>): String? = when {
        packageName in homes -> "桌面（声明了 HOME），停了会黑屏"
        packageName.startsWith("app.orchard.") || packageName == "com.ts.launcher" -> "我们自己的应用"
        isPowerCritical(packageName) -> "关机/待机/屏保相关，关机键可能失灵"
        isCriticalProtected(packageName) -> "输入法/Google 基础服务等关键包"
        else -> null
    }

    fun scanForPreloads(active: AdbClient) {
        scope.launch {
            busy = true
            cleanupShowAll = false
            try {
                log("· 正在比对这台电视的已装应用")
                log("· " + ProfileSync.sourceName(context))
                val installedPkgs = withContext(Dispatchers.IO) { active.installedPackages() }
                // 白名单探测延后到这里（原本在连接阶段），用刚拿到的包列表，不额外跑 pm。
                detectHomeWhitelist(active, installedPkgs.joinToString("\n") { "package:$it" })
                val homes = withContext(Dispatchers.IO) { runCatching { active.homePackages().toSet() }.getOrDefault(emptySet()) }
                val match = withContext(Dispatchers.IO) {
                    DeviceProfiles.match(
                        context, installedPkgs, homes, active.inputMethodPackages(),
                        aliases = deviceAliases(), disabledPackages = active.disabledPackages().toSet(),
                    )
                }
                if (match == null) {
                    cleanupCandidate = null
                    log("未识别到该机型")
                    Toast.makeText(context, "未识别到该机型", Toast.LENGTH_SHORT).show()
                } else if (match.candidates.isEmpty()) {
                    cleanupCandidate = null
                    log("· 已识别机型：${match.tv}（没有可停用的预装了）")
                    Toast.makeText(context, "这台电视没有可清理的预装", Toast.LENGTH_SHORT).show()
                } else {
                    cleanupHomes = homes
                    // 逐项勾选：默认全不勾，用户自己挑；保护项在弹窗里禁用。
                    cleanupSelected = emptySet()
                    cleanupCandidate = match
                    val protectedCount = match.candidates.count { cleanupProtectedReason(it.packageName, homes) != null }
                    log("· 已识别机型：${match.tv}（命中 ${match.candidates.size} 个，默认不勾，保护 $protectedCount 个，请逐项勾选）")
                    log("· " + AppLibrary.coverage(match.candidates.map { it.packageName }))
                    // 候选里如果有桌面，先跑停用预检：告诉用户停掉它之后还有谁接主页键。
                    match.candidates.map { it.packageName }.filter { it in homes }.take(2).forEach { pkg ->
                        logHomeFallback(active, pkg)
                    }
                    val unknown = match.candidates.count { it.unidentified }
                    if (unknown > 0) log("· 其中 $unknown 个机型库里没有「删了会怎样」的记录，停用前请自己确认")
                }
            } catch (error: Exception) {
                log("机型识别失败：${error.message ?: error.javaClass.simpleName}")
            } finally { busy = false }
        }
    }

    fun confirmCleanup(match: DeviceMatch, selected: Set<String>) {
        cleanupShowAll = false
        val chosen = match.candidates.filter { it.packageName in selected }
        if (chosen.isEmpty()) {
            Toast.makeText(context, "还没有勾选要停用的项", Toast.LENGTH_SHORT).show()
            return
        }
        confirm = Confirm(
            "清理无用预装",
            "识别为 ${match.tv}。将停用勾选的 ${chosen.size} 项（只停用，不卸载，随时可以恢复）。桌面/输入法/关机相关/Google 基础服务即使误勾也会被跳过。",
        ) {
            // 防黑屏：桌面类（声明 HOME）、我们自己/替身、关机相关、输入法、关键服务一律不动。
            val homes = withContext(Dispatchers.IO) {
                runCatching { client?.homePackages()?.toSet() }.getOrNull() ?: cleanupHomes
            }
            val skipped = mutableListOf<Pair<String, String>>()
            val todo = mutableListOf<CleanupPackage>()
            chosen.forEach { c ->
                val reason = cleanupProtectedReason(c.packageName, homes)
                if (reason != null) skipped += c.packageName to reason else todo += c
            }
            // 未识别的包（机型库里没有「删了会怎样」）：必须由人明确确认。
            val unidentified = todo.filter { it.unidentified }
            if (unidentified.isNotEmpty()) {
                log("· 其中 ${unidentified.size} 个机型库里没有记录，按未识别处理：${unidentified.joinToString("、") { it.packageName }}")
            }
            var succeeded = 0
            var failed = 0
            skipped.forEach { (pkg, reason) -> log("跳过 $pkg（$reason）") }
            todo.forEach { candidate ->
                try {
                    withContext(Dispatchers.IO) { client?.setPackageEnabled(candidate.packageName, false) ?: error("ADB 已断开") }
                    succeeded++
                    recordDisabled(candidate.packageName)
                    log("已停用 ${candidate.packageName}")
                } catch (error: Exception) {
                    failed++
                    log("停用失败 ${candidate.packageName}：${error.message ?: error.javaClass.simpleName}")
                }
            }
            log("✓ 已停用 $succeeded 个预装，跳过 ${skipped.size} 个（桌面/输入法/关键服务），失败 $failed 个")
            cleanupCandidate = null
            cleanupSelected = emptySet()
            Toast.makeText(context, "已停用 $succeeded 个，跳过 ${skipped.size} 个，失败 $failed 个", Toast.LENGTH_LONG).show()
        }
    }

    /** 去广告：A 层高置信（默认勾）+ B 层可选（默认不勾，含机型库启发式），弹窗确认后逐个停用并回查。 */
    fun scanAds() {
        val active = client ?: return
        scope.launch {
            busy = true
            try {
                val installedPkgs = withContext(Dispatchers.IO) { active.installedPackages() }
                val homes = withContext(Dispatchers.IO) { runCatching { active.homePackages().toSet() }.getOrDefault(emptySet()) }
                val match = withContext(Dispatchers.IO) {
                    DeviceProfiles.match(
                        context, installedPkgs, homes, active.inputMethodPackages(),
                        aliases = deviceAliases(), disabledPackages = active.disabledPackages().toSet(),
                    )
                }
                // 已经进了「清理预装」候选的包不在去广告里再出现，避免两处重复停用。
                // 例外：TCL/雷鸟开机广告（TCL_BOOT_AD）永远保留在去广告 A 层，去广告优先处理它。
                val preloadPkgs = match?.candidates?.map { it.packageName }?.toSet() ?: emptySet()
                val fromA = AD_PACKAGE_LIST_A.filter { it.packageName in installedPkgs && (it.packageName == TCL_BOOT_AD || it.packageName !in preloadPkgs) }
                val fromBList = AD_PACKAGE_LIST_B.filter { it.packageName in installedPkgs && it.packageName !in preloadPkgs }
                val fromHeuristic = match?.candidates?.filter { looksAd(it) && it.packageName !in preloadPkgs } ?: emptyList()
                val fromB = (fromBList + fromHeuristic).distinctBy { it.packageName }
                // 实际被排除的重复项（不含 TCL 开机广告）。
                val excludedFromAds = (AD_PACKAGE_LIST_A.map { it.packageName } + AD_PACKAGE_LIST_B.map { it.packageName })
                    .count { it in preloadPkgs && it != TCL_BOOT_AD }
                val skipped = mutableListOf<Pair<String, String>>()
                fun keep(c: CleanupPackage): Boolean {
                    val reason = adSkipReason(c.packageName, homes)
                    if (reason != null) { skipped += c.packageName to reason; return false }
                    return true
                }
                // 开机广告先停：TCL/雷鸟的 bootadservice 排最前，弹窗里也会高亮。
                val candidatesA = fromA.filter { keep(it) }.sortedByDescending { if (it.packageName == TCL_BOOT_AD) 1 else 0 }
                val candidatesB = fromB.filter { keep(it) }
                adPlan = AdPlan(candidatesA, candidatesB, skipped)
                adSelected = candidatesA.filter { it.packageName != TCL_BOOT_AD }.map { it.packageName }.toSet()
                log("· 去广告：建议停用 ${candidatesA.size} 个（开机广告优先，带风险的默认不勾），可选 ${candidatesB.size} 个，跳过 ${skipped.size} 个" + if (excludedFromAds > 0) "（已排除清理预装里的 $excludedFromAds 个，不重复）" else "")
                if (candidatesA.any { it.packageName == TCL_BOOT_AD }) log("· 注意：TCL/雷鸟 开机广告服务默认不勾——粉丝那台停完卡在开机 logo，只能恢复出厂")
                if (candidatesA.isEmpty() && candidatesB.isNotEmpty()) {
                    log("· 本机只匹配到通用规则（没有高置信广告包）")
                }
            } catch (error: Exception) {
                log("✗ 去广告扫描失败：${error.message ?: error.javaClass.simpleName}")
            } finally { busy = false }
        }
    }

    fun confirmAds(plan: AdPlan, selected: Set<String>) {
        val active = client ?: return
        scope.launch {
            busy = true
            try {
                var stopped = 0
                var failed = 0
                plan.skipped.forEach { (pkg, reason) -> log("· 跳过 $pkg（$reason）") }
                if (TCL_BOOT_AD in selected) log("· 你要停的是 TCL/雷鸟 开机广告服务：有的机型停完卡开机，出问题用「重新启用清理项」把 $TCL_BOOT_AD 开回来")
                val homes = withContext(Dispatchers.IO) { runCatching { active.homePackages().toSet() }.getOrDefault(emptySet()) }
                for (pkg in selected) {
                    // 去广告清单是固定的，但还是兜一层：桌面/我们自己的/关机相关/关键包一律不碰。
                    val reason = when {
                        pkg in homes -> "桌面（声明 HOME）"
                        pkg.startsWith("app.orchard.") || pkg == "com.ts.launcher" -> "我们自己的应用"
                        isPowerCritical(pkg) -> "关机/待机相关"
                        isCriticalProtected(pkg) -> "输入法/Google 关键包"
                        else -> null
                    }
                    if (reason != null) {
                        log("· 跳过 $pkg（$reason，受保护）")
                        if (pkg in homes) logHomeFallback(active, pkg)
                        continue
                    }
                    try {
                        withContext(Dispatchers.IO) { active.setPackageEnabled(pkg, false) }
                        val disabled = withContext(Dispatchers.IO) { active.disabledPackages() }
                        if (pkg in disabled) {
                            stopped++
                            recordDisabled(pkg)
                            log("已停用 $pkg")
                        } else {
                            failed++
                            log("停用失败 $pkg：回查不在禁用列表")
                        }
                    } catch (error: Exception) {
                        failed++
                        log("停用失败 $pkg：${error.message ?: error.javaClass.simpleName}")
                    }
                }
                log("✓ 去广告：停用 $stopped 个，跳过 ${plan.skipped.size} 个，失败 $failed 个")
                Toast.makeText(context, "去广告：停用 $stopped 个，跳过 ${plan.skipped.size} 个", Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }

    /** 系统级设置按设备（IP）持久化的键名前缀。 */
    fun sysKey(name: String): String = "systune_${name}_$ip"

    fun getSetting(active: AdbClient, key: String): String =
        runCatching { active.shell("settings get $key").trim() }.getOrDefault("null")

    fun setSetting(active: AdbClient, key: String, value: String) =
        runCatching { active.shell("settings put $key $value") }

    fun deleteSetting(active: AdbClient, key: String) =
        runCatching { active.shell("settings delete $key") }

    /** ② 动画加速：三项都设 0.5，读原值/回查/可还原。 */
    suspend fun applyAnimSpeed(active: AdbClient) {
        val keys = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
        val before = keys.associateWith { getSetting(active, "global $it") }
        before.forEach { (k, v) -> prefs.edit().putString(sysKey("anim_$k"), v).apply() }
        keys.forEach { setSetting(active, "global $it", "0.5") }
        val after = keys.associateWith { getSetting(active, "global $it") }
        before.forEach { (k, v) ->
            log("· $k：原值 ${if (v == "null") "(未设)" else v} → 新值 ${after[k]}")
        }
        if (after.values.all { it == "0.5" }) log("✓ 动画已加速到 0.5×")
        else log("· 动画加速部分没生效（见上方回查值）")
    }

    /** ② 还原动画速度。 */
    suspend fun restoreAnimSpeed(active: AdbClient) {
        val keys = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
        keys.forEach { k ->
            val v = prefs.getString(sysKey("anim_$k"), null)
            if (v.isNullOrBlank() || v == "null") deleteSetting(active, "global $k")
            else setSetting(active, "global $k", v)
        }
        val after = keys.associateWith { getSetting(active, "global $it") }
        after.forEach { (k, v) -> log("· $k 已还原：${if (v == "null") "(未设)" else v}") }
    }

    /** ③ 清缓存：一次性，不用还原。 */
    suspend fun trimCaches(active: AdbClient) {
        fun looksFail(out: String) = out.isNotBlank() && (out.contains("Error", true) || out.contains("Usage", true) || out.contains("Unknown", true) || out.contains("Invalid", true))
        val out1 = runCatching { active.shell("pm trim-caches 999999999999").trim() }.getOrDefault("")
        if (!looksFail(out1)) {
            log("✓ 缓存已清理" + if (out1.isBlank()) "" else "：${out1.take(80)}")
            return
        }
        log("· 大数值 trim-caches 不认，改用 999G 再试")
        val out2 = runCatching { active.shell("pm trim-caches 999G").trim() }.getOrDefault("")
        if (!looksFail(out2)) {
            log("✓ 缓存已清理" + if (out2.isBlank()) "" else "：${out2.take(80)}")
            return
        }
        log("· 这台电视的 pm 不支持 trim-caches，跳过（没改任何设置）")
    }

    /** 还原系统级设置（动画；清缓存不用还原）。 */
    suspend fun restoreSystemTune(active: AdbClient) {
        restoreAnimSpeed(active)
        log("✓ 系统级设置已还原（动画速度）")
    }

    /** 系统安装器是不是真的进了禁用列表（pm list packages -d，精确匹配完整包名）。 */
    fun packageInstallerDisabled(active: AdbClient): Boolean {
        val disabled = runCatching { active.shell("pm list packages -d").trim() }.getOrDefault("")
        return disabled.lineSequence().any { it.trim().removePrefix("package:") == "com.android.packageinstaller" }
    }

    /** 恢复系统安装器并回查（pm list packages -e，精确匹配）；pm enable 之后仍在禁用列表再试 --user 0。 */
    fun restorePackageInstaller(active: AdbClient): Boolean {
        repeat(3) { attempt ->
            runCatching { active.shell("pm enable com.android.packageinstaller") }
            val stillDisabled = runCatching { active.shell("pm list packages -d").trim() }.getOrDefault("")
                .lineSequence().any { it.trim().removePrefix("package:") == "com.android.packageinstaller" }
            if (stillDisabled) runCatching { active.shell("pm enable --user 0 com.android.packageinstaller") }
            val enabled = runCatching { active.shell("pm list packages -e").trim() }.getOrDefault("")
            if (enabled.lineSequence().any { it.trim().removePrefix("package:") == "com.android.packageinstaller" }) return true
            if (attempt < 2) Thread.sleep(1000)
        }
        return false
    }

    suspend fun withTclInstallerSuppressed(active: AdbClient, isTcl: Boolean, install: suspend () -> String): String {
        if (!isTcl) return withContext(Dispatchers.IO) { install() }
        // 本次是否真的停用过安装器，每次进来先清掉上一轮的结论，别让旧值影响提示和恢复判断。
        lastInstallerDisableOk = false
        log("· ① 检测到 TCL 机型，先禁用系统安装器（com.android.packageinstaller）")
        // 顺带探测这台电视的安装器相关包名，确认要不要按别的包名来禁用（下轮再支持）。
        val installerList = withContext(Dispatchers.IO) {
            runCatching { active.shell("pm list packages | grep -iE 'install|packageinstaller'").trim() }.getOrDefault("")
        }
        if (installerList.isNotBlank()) log("· 安装器相关包：${installerList.lineSequence().joinToString(" ").take(200)}")
        // 先确认 com.android.packageinstaller 在不在，不存在就不禁用/恢复，避免误报。
        val present = withContext(Dispatchers.IO) {
            runCatching { active.shell("pm list packages com.android.packageinstaller").trim() }.getOrDefault("")
                .lineSequence().any { it.trim() == "package:com.android.packageinstaller" }
        }
        if (!present) {
            log("· 这台电视没有 com.android.packageinstaller，跳过禁用/恢复")
            return withContext(Dispatchers.IO) { install() }
        }
        // 进来自带的状态：本来就被停用的（用户或固件自己关的），不接管也不擅自启用，
        // 否则装完一恢复就把人家的原状态改了，看起来像我们「偷偷开了安装器」。
        val originallyDisabled = withContext(Dispatchers.IO) { packageInstallerDisabled(active) }
        if (originallyDisabled) {
            log("· 系统安装器本来就是停用状态，本次不改动，结束也不启用")
            return withContext(Dispatchers.IO) { install() }
        }
        withContext(Dispatchers.IO) { runCatching { active.shell("pm disable-user --user 0 com.android.packageinstaller") } }
        lastInstallerDisableOk = withContext(Dispatchers.IO) { packageInstallerDisabled(active) }
        if (!lastInstallerDisableOk) {
            // 有些固件不认 --user 0，换不带 user 的老写法再试一次（雷鸟 Android 11 实测认这条）。
            log("· 带 --user 0 没停掉，换成不带 user 的写法再试")
            withContext(Dispatchers.IO) { runCatching { active.shell("pm disable-user com.android.packageinstaller") } }
            lastInstallerDisableOk = withContext(Dispatchers.IO) { packageInstallerDisabled(active) }
        }
        log(if (lastInstallerDisableOk) "✓ ① 系统安装器已临时停用（装完会自动恢复）" else "· 系统安装器没停掉，先照常装（装不上再走「关校验器」那条路）")
        try {
            return withContext(Dispatchers.IO) { install() }
        } finally {
            // 只有确实禁用过才恢复；恢复全程 runCatching，不抛异常。
            if (lastInstallerDisableOk) {
                val ok = withContext(Dispatchers.IO) { restorePackageInstaller(active) }
                log(if (ok) "✓ ④ 系统安装器已恢复（已回查确认在启用列表）" else "· 系统安装器没恢复成功，电视上点安装可能会没反应。请在电脑上执行：adb shell pm enable com.android.packageinstaller")
            } else {
                log("· 系统安装器本来就没被禁用，不需要恢复")
            }
        }
    }

    /**
     * 一次性把能给的权限都放行。
     * 答题解锁在 TCL 上拉不起答题页，根因就是 SYSTEM_ALERT_WINDOW 没给（Android 的后台启动豁免只认它）；
     * TCL 设置里又没有悬浮窗入口，只能靠 ADB 授权。
     * 整串都是"尽力而为"：某个 op 这台电视不认识就跳过，不影响其它。
     */
    suspend fun grantAllPermissions(active: AdbClient, packageName: String) {
        log("· 正在给 ${packageName} 放行权限")
        val appOps = listOf(
            "SYSTEM_ALERT_WINDOW",     // 悬浮窗：TCL 后台拉起答题页的关键
            "WRITE_SETTINGS",
            "GET_USAGE_STATS",
            "android:get_usage_stats",
            "REQUEST_INSTALL_PACKAGES",
            "RUN_IN_BACKGROUND",
            "RUN_ANY_IN_BACKGROUND",
            "WAKE_LOCK",
            "START_FOREGROUND",
            "POST_NOTIFICATION",
            "BOOT_COMPLETED",
            "APP_ASSOC_START",
        )
        var ok = 0
        for (op in appOps) {
            val result = runCatching { active.shell("appops set $packageName $op allow", AdbClient.PROBE_TIMEOUT_MS) }
            val text = result.getOrDefault("").trim()
            if (result.isSuccess && !text.contains("Error", true) && !text.contains("Unknown", true)) ok++
        }
        val permissions = listOf(
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.WRITE_SECURE_SETTINGS",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.WAKE_LOCK",
            "android.permission.FOREGROUND_SERVICE",
        )
        for (perm in permissions) runCatching { active.shell("pm grant $packageName $perm", AdbClient.PROBE_TIMEOUT_MS) }
        // 电池优化白名单：不然待机一会儿进程就被冻住，答题页也拉不起来
        runCatching { active.shell("dumpsys deviceidle whitelist +$packageName", AdbClient.PROBE_TIMEOUT_MS) }
        log("· 权限放行了 $ok 项 appops + ${permissions.size} 项权限申请")

        val overlay = runCatching { active.shell("appops get $packageName SYSTEM_ALERT_WINDOW", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("")
        if (overlay.contains("allow")) {
            log("✓ 悬浮窗权限已放行（TCL 后台拉起答题页就靠这一条）")
        } else {
            log("· 悬浮窗权限没放行成功：${overlay.trim().take(80).ifBlank { "电视没返回原因" }}")
        }

        // 自启开关必须回读：TCL/雷鸟 的电视卫士会在装完后把 APP_AUTO_START 改回 ignore，
        // 只发 set 不回读就等于没做（豆包在那台 TCL 上定的就是这个根因）。回读不过就补设一次，仍不过就写清。
        if (packageName in AdbClient.DESKTOP_PACKAGES) {
            AutoStartRepair.inspect(active, packageName, repair = true, log = ::log)
        }
        val autoStartOps = listOf("APP_ASSOC_START", "BOOT_COMPLETED", "RUN_IN_BACKGROUND")
        val blocked = mutableListOf<String>()
        for (op in autoStartOps) {
            val first = runCatching { active.shell("appops get $packageName $op", AdbClient.PROBE_TIMEOUT_MS).trim() }.getOrDefault("")
            if (opAllowed(first)) continue
            runCatching { active.shell("appops set $packageName $op allow", AdbClient.PROBE_TIMEOUT_MS) }
            val again = runCatching { active.shell("appops get $packageName $op", AdbClient.PROBE_TIMEOUT_MS).trim() }.getOrDefault("")
            if (!opAllowed(again)) blocked += op
        }
        if (blocked.isEmpty()) {
            log("✓ 自启开关已回读确认：${autoStartOps.joinToString("/")} 都是 allow")
        } else {
            log("· 这几项自启被电视拦住了：${blocked.joinToString("/")}（回读仍是 ignore，补设也没用）")
            log("· 到电视「设置 → 应用 → 自启管理」把「橙龙桌面」允许，否则开机不会自动起；诊断里的「自启自查」能看到逐项状态")
        }
    }

    // G 版和标准版不是同一个包名：guard flavor 的 applicationId 是 app.chenglong.tv，但类名前缀仍是
    // app.orchard.tv.*（app/build.gradle.kts:15 标准版 app.orchard.tv、:46 guard 版 app.chenglong.tv）。
    // 所以凡是要「按电视上实际装的那个桌面写 setting/appops」的地方，先解析包名，不能写死。
    // 放在 verifyDesktopAlive 之前：Kotlin 局部函数只能引用前面声明过的。
    suspend fun guardTargetPackage(active: AdbClient): String = withContext(Dispatchers.IO) {
        val guardPkg = "app.chenglong.tv"
        val hasGuard = runCatching {
            active.shell("pm list packages $guardPkg").contains("package:$guardPkg")
        }.getOrDefault(false)
        if (hasGuard) guardPkg else "app.orchard.tv"
    }

    /** 验证橙龙桌面能不能起来：轮询最多 15 秒，前台含包名或 pidof 有值就算通过。 */
    suspend fun verifyDesktopAlive(active: AdbClient): DesktopCheck {
        // G 版的包名是 app.chenglong.tv，写死 app.orchard.tv 会让 am start 直接报组件不存在，
        // 于是守护被误判「桌面启动失败」而不配置。按电视上实际装的包名解析。
        val pkg = guardTargetPackage(active)
        val startedAt = System.currentTimeMillis()
        val start = withContext(Dispatchers.IO) { runCatching { active.shell("am start -W -n $pkg/app.orchard.tv.MainActivity 2>&1").trim() }.getOrDefault("") }
        // 优先用 am start -W 的返回：Status: ok 且含包名就直接放行，不再固定 delay 判断。
        if (start.contains("Status: ok", ignoreCase = true) && start.contains(pkg)) {
            log("· 桌面启动验证通过（am start 返回 Status: ok）")
            return DesktopCheck(true, "", "")
        }
        if (start.contains("Error type 3") || start.contains("does not exist") || start.contains("Unable to start")) {
            log("· 桌面启动验证失败：am start 报错（${start.take(120).ifBlank { "无输出" }}），组件名可能不对")
            return DesktopCheck(false, "", "")
        }
        // 1 GB 内存的电视冷启动常要 3~5 秒：轮询最多 15 秒，前台含包名或 pid 有值任一满足即通过。
        var focus = ""
        var pid = ""
        var alive = false
        var waitedMs = 0
        while (waitedMs < 15_000 && !alive) {
            kotlinx.coroutines.delay(1000)
            waitedMs += 1000
            focus = withContext(Dispatchers.IO) { runCatching { active.foregroundComponent() }.getOrDefault("") }
            pid = withContext(Dispatchers.IO) { runCatching { active.shell("pidof $pkg").trim() }.getOrDefault("") }
            alive = focus.contains(pkg) || pid.isNotBlank()
        }
        val seconds = (System.currentTimeMillis() - startedAt) / 1000
        if (alive) {
            log("· 桌面启动验证通过（用时 ${seconds} 秒，前台=${focus.ifBlank { "未知" }}，pid=${pid.ifBlank { "无" }}）")
        } else {
            log("· 桌面启动验证失败（等了 15 秒，前台=${focus.ifBlank { "未知" }}，pid=${pid.ifBlank { "无" }}）")
        }
        return DesktopCheck(alive, focus, pid)
    }

    /** 紧急复原遥控：桌面崩了导致无障碍服务吞按键时，把 app.orchard.tv 从无障碍/通知监听移除并禁用。 */
    suspend fun emergencyRestoreRemote(active: AdbClient) {
        val pkg = actualDesktopPackage(active)
        log("· 开始紧急复原遥控（移除 app.orchard.tv 的无障碍/通知监听，禁用桌面）")
        // 无障碍列表：冒号分隔逐项过滤，只移除 app.orchard.tv，保留别人已启用的服务。
        val acc = runCatching { active.shell("settings get secure enabled_accessibility_services").trim() }.getOrDefault("").removePrefix("null").trim()
        val accRest = acc.split(':').filter { it.isNotBlank() && !it.startsWith("$pkg/") }.joinToString(":")
        if (accRest.isEmpty()) active.shell("settings delete secure enabled_accessibility_services")
        else active.shell("settings put secure enabled_accessibility_services '$accRest'")
        active.shell("settings put secure accessibility_enabled 0")
        // 通知监听：同样逐项过滤。
        val notif = runCatching { active.shell("settings get secure enabled_notification_listeners").trim() }.getOrDefault("").removePrefix("null").trim()
        val notifRest = notif.split(':').filter { it.isNotBlank() && !it.startsWith("$pkg/") }.joinToString(":")
        if (notifRest.isEmpty()) active.shell("settings delete secure enabled_notification_listeners")
        else active.shell("settings put secure enabled_notification_listeners '$notifRest'")
        // 停进程 + 禁用（先禁用不卸载，保它别被拉起）。
        runCatching { active.shell("am force-stop $pkg") }
        runCatching { active.shell("pm disable $pkg") }
        // 回查。
        val accNow = runCatching { active.shell("settings get secure enabled_accessibility_services").trim() }.getOrDefault("")
        val notifNow = runCatching { active.shell("settings get secure enabled_notification_listeners").trim() }.getOrDefault("")
        log(if (!accNow.contains(pkg)) "✓ 无障碍列表里已没有 app.orchard.tv" else "· 无障碍列表里还有 app.orchard.tv：${accNow.take(80)}")
        log(if (!notifNow.contains(pkg)) "✓ 通知监听里已没有 app.orchard.tv" else "· 通知监听里还有 app.orchard.tv：${notifNow.take(80)}")
        log("✓ 已禁用 app.orchard.tv，遥控按键恢复正常（桌面没卸载，随时可重新启用）")
        log("· 桌面已禁用。要重新装：去「安装/卸载橙龙桌面」点重新安装（装完会自动重新启用）")
    }

    /**
     * 写全守护配置。full=true（guard 模式 / 修复守护）额外加通知监听、待机不退出、接管屏保。
     * 返回一行回查结果：无障碍、通知监听是否真的在启用列表里。
     */
    // G 版和标准版不是同一个包名：guard flavor 的 applicationId 是 app.chenglong.tv，但类名前缀仍是
    // app.orchard.tv.*（app/build.gradle.kts:15 标准版 app.orchard.tv、:46 guard 版 app.chenglong.tv）。
    // 所以凡是要「按电视上实际装的那个桌面写 setting/appops」的地方，先解析包名，不能写死。
    suspend fun configureGuard(active: AdbClient, full: Boolean): String = withContext(Dispatchers.IO) {
        // 新 G 包（app.chenglong.tv）优先，老包装的仍按 app.orchard.tv 配。
        val pkg = guardTargetPackage(active)
        val guard = "$pkg/app.orchard.tv.guard.HomeGuardService"
        val revival = "$pkg/app.orchard.tv.guard.RevivalListener"
        log(if (full) "· 正在写完整守护配置（guard 模式：靠守护顶前台）" else "· 正在开启开机守护（Home Guard）")

        // 把电视的 ADB 开关固化下来：各家固件属性名都不一样（TCL/创维/海信/通用），一次全试。
        // 和桌面里的 LocalGuardAdb.openAdb() 同一份表，但这里有两处**故意不同**：
        //   · 不清 sys.adb.authed —— 管理器已经连上来了，清掉会把自己判成未授权、当场断开；
        //   · 不重启 adbd —— 同样会断自己。
        // 写进去的 persist.* 重启后还在，用户下次不用再进工厂菜单开 ADB。
        listOf(
            "setprop persist.service.adb.enable 1",
            "setprop persist.sys.adb.enable 1",
            "setprop persist.service.debuggable 1",
            "setprop persist.internet.adb_enable 1",
            "setprop persist.sv.enable_adb_install 1",
            "setprop persist.sv.debug.adb_enable 1",
            "setprop persist.sys.usb.adb on",
            "setprop persist.sys.adb.wiress.enable 1",
            "setprop persist.sys.adb.debug.wiress.enable 1",
            "setprop persist.service.adb.button.visible ON",
            "setprop persist.tcl.installapk.enable 1",
            "setprop persist.adb.tcp.port 5555",
            "setprop persist.adb.tcpip 5555",
            "setprop persist.adb.tcp.timeout 0",
            "setprop service.adb.tls.port 5555",
            "setprop sys.connect.adb.wiress 5555",
            "setprop persist.vendor.usb.config diag,adb",
            "setprop sys.jsbd.apk_verify 1",
        ).forEach { command -> runCatching { active.shell(command) } }

        // 权限 + appops（尽力而为）
        listOf(
            "pm grant $pkg android.permission.WRITE_SECURE_SETTINGS",
            "appops set $pkg SYSTEM_ALERT_WINDOW allow",
            "appops set $pkg WRITE_SETTINGS allow",
            "appops set $pkg REQUEST_INSTALL_PACKAGES allow",
            "appops set $pkg GET_USAGE_STATS allow",
            "appops set $pkg android:get_usage_stats allow",
            "appops set $pkg APP_ASSOC_START allow",
            // Android 14 的 TCL 固件把这两项改了名：ASSOC_START / AUTO_START，没有 APP_ 前缀。
            // 老固件不认这两条，报 unknown operation，忽略即可。
            "appops set $pkg ASSOC_START allow",
            "appops set $pkg AUTO_START allow",
            // Android 13 起侧载应用默认拿到 ACCESS_RESTRICTED_SETTINGS: deny，无障碍根本绑不上
            // （TCL MT9655 / Android 14 实测）。不放开这条，下面写的无障碍等于没写。
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
            // TCL 的 FreezeManager 会反复冻结后台应用，这两条让它别把守护冻掉。
            "appops set $pkg RUN_IN_BACKGROUND allow",
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow",
        ).forEach { command -> runCatching { active.shell(command) } }

        // 回读那条关键的：放不开就等于无障碍白写，得让用户知道是系统限制，不是桌面坏了。
        runCatching {
            val restricted = active.shell("cmd appops get $pkg ACCESS_RESTRICTED_SETTINGS", AdbClient.PROBE_TIMEOUT_MS).trim()
            if (restricted.contains("deny", ignoreCase = true) || restricted.contains("ignore", ignoreCase = true)) {
                log("· 系统的「受限设置」仍被拦（$restricted）：到 电视设置 → 应用 → 橙龙桌面 → 允许受限设置")
            } else if (restricted.isNotEmpty()) {
                log("· 受限设置已放行：$restricted")
            }
        }

        // 修 2：写无障碍之前先验证桌面能起来。桌面一启动就崩的话，无障碍服务会吞掉遥控按键，
        // 直接导致遥控器失灵。起不来就跳过守护，绝不写无障碍/通知监听。
        if (!verifyDesktopAlive(active).alive) {
            log("✗ 橙龙桌面启动失败（可能崩溃），已跳过开启守护，避免遥控失灵")
            return@withContext "桌面启动失败，守护未开启（无障碍/通知监听都没写）"
        }

        val autoStart = AutoStartRepair.inspect(active, pkg, repair = true, log = ::log)
        if (autoStart.state in listOf(AutoStartRepair.State.Blocked, AutoStartRepair.State.CommandFailed)) {
            return@withContext "守护未开启：${autoStart.detail}"
        }
        val guardVerified = AutoStartRepair.reloadAndVerify(active, pkg, ::log)

        // 通知监听 RevivalListener：被强杀后由系统重绑复活，同样干净合并。
        mergeSecureList(active, "enabled_notification_listeners", revival)

        // 1.4.5 起的配置通道：把「守护 + relay（filter_home）」写进桌面自己的设置里，再回读确认。
        // 回读不到不算失败——旧桌面（1.4.4 及更早）没有这几个参数，按上面写好的无障碍继续走。
        val guardExtras = if (full) "--ez guard true --ez filter_home true" else "--ez guard true"
        val guardOut = runCatching {
            // 接收器在桌面自己包里：新 G 包是 app.chenglong.tv，写死 app.orchard.tv 会报组件不存在。
            active.shell("am broadcast -a app.orchard.tv.CONFIG -n $pkg/.guard.ConfigReceiver $guardExtras", AdbClient.PROBE_TIMEOUT_MS)
        }.getOrDefault("")
        val guardCfg = guardOut.lineSequence().firstOrNull { it.contains("data=") }?.trim().orEmpty()
        prefs.edit().putString("guardcfg_$ip", if (guardCfg.isNotBlank()) "$guardCfg（回读确认）" else "$guardExtras（没回读）").apply()
        when {
            guardCfg.contains("guard=true") -> log("✓ 守护配置通道已确认：$guardCfg")
            guardCfg.contains("guard=off") -> log("· 守护配置通道回报是关的：$guardCfg（桌面可能还不到 1.4.5，继续按老办法）")
            else -> log("· 守护配置通道没回读（这台固件可能禁了接收器），继续按老办法写无障碍")
        }

        // 电池白名单。
        runCatching { active.shell("dumpsys deviceidle whitelist +$pkg", AdbClient.PROBE_TIMEOUT_MS) }

        // TCL：开机直启（原厂桌面不出现），比守护去抢更彻底；只在标准版 + 当前默认桌面时写。
        runCatching { applyTclBootLaunch(active, pkg) }

        // ADB 常开：只读原值记日志（只读不写），用 ConfigReceiver keep_adb 让守护持续保 ADB。
        val adbBefore = runCatching { active.shell("settings get global adb_enabled").trim() }.getOrDefault("")
        log(if (adbBefore.isNotBlank() && adbBefore != "null") "· ADB 原值：adb_enabled=$adbBefore" else "· ADB 常开：读不到 adb_enabled，跳过")
        runCatching {
            active.shell("am broadcast -a app.orchard.tv.CONFIG -n $pkg/.guard.ConfigReceiver --ez keep_adb true", AdbClient.PROBE_TIMEOUT_MS)
        }
        log("· ADB 常开已下发（ConfigReceiver keep_adb）")

        if (full) {
            // 待机不退出 / 接管屏保：只读原值记日志（只读不写），用 ConfigReceiver 准确设置。
            // guard_off_in_standby false = 待机时守护不退；own_screensaver true 会让 App 每次启动自己抢回屏保（防固件开机覆盖）。
            val timeoutBefore = runCatching { active.shell("settings get system screen_off_timeout").trim() }.getOrDefault("")
            log(if (timeoutBefore.isNotBlank() && timeoutBefore != "null") "· 待机设置原值：screen_off_timeout=$timeoutBefore" else "· 待机不退出：读不到息屏时间，跳过")
            val saverBefore = runCatching { active.shell("settings get secure screensaver_components").trim() }.getOrDefault("")
            log(if (saverBefore.isNotBlank() && saverBefore != "null") "· 屏保组件原值：$saverBefore" else "· 接管屏保：读不到屏保组件，跳过")
            runCatching {
                active.shell("am broadcast -a app.orchard.tv.CONFIG -n $pkg/.guard.ConfigReceiver --ez guard_off_in_standby false --ez own_screensaver true", AdbClient.PROBE_TIMEOUT_MS)
            }
            log("· 待机不退出 + 接管屏保 已下发（ConfigReceiver）")
        }

        // 第三道：使用记录 + 前台服务（不依赖无障碍）。固件绑不上第三方无障碍时，靠它把桌面拉回前台。
        // Lite 版没有守护，跳过。
        val usageOk = if (pkg.endsWith(".lite")) false else
            runCatching { UsageGuard.setup(active, pkg) }.getOrDefault(false)

        // 回查：无障碍和通知监听是否真的在启用列表里。
        val accNow = runCatching { active.shell("settings get secure enabled_accessibility_services") }.getOrDefault("")
        val notifNow = runCatching { active.shell("settings get secure enabled_notification_listeners") }.getOrDefault("")
        if (!accNow.contains(guard)) log("✗ 守护未绑定：按主页键 会回原桌面，请重装或手动开启无障碍")
        val accOk = accNow.contains(guard) && guardVerified
        val notifOk = notifNow.contains(revival)
        "无障碍${if (accOk) "✓" else "✗"} 通知监听${if (notifOk) "✓" else "✗"}" +
            if (pkg.endsWith(".lite")) "" else " 使用记录${if (usageOk) "✓" else "✗"}"
    }

    suspend fun enableHomeGuard(active: AdbClient) {
        val result = configureGuard(active, full = false)
        log("✓ 开机守护已开启（$result），重启后会把橙龙桌面拉回前台")
    }

    suspend fun launchOrchardHome(active: AdbClient, packageName: String = "app.orchard.tv") {
        val component = "$packageName/${orchardActivityName(packageName)}"
        withContext(Dispatchers.IO) { runCatching { active.shell("am start -a android.intent.action.MAIN -c android.intent.category.HOME") } }
        val first = withContext(Dispatchers.IO) { runCatching { active.shell("dumpsys window | grep -m1 mCurrentFocus") }.getOrDefault("") }
        if (!first.contains(packageName)) {
            withContext(Dispatchers.IO) { runCatching { active.shell("am start -n $component") } }
        }
        val top = withContext(Dispatchers.IO) { runCatching { active.shell("dumpsys window | grep -m1 mCurrentFocus") }.getOrDefault("") }
        log(if (top.contains(packageName)) "✓ ⑤ 橙龙桌面已经在电视上跑起来了" else "· 橙龙桌面没起来：${top.trim().take(80)}")
    }

    /** TCL 上装包：只是"临时禁用系统安装器 + 装"，装完的后续（设桌面/开守护/拉起）统一在 postInstall 里做。 */
    suspend fun installWithTclFlow(active: AdbClient, plan: InstallPlan): String =
        withTclInstallerSuppressed(active, isTclDevice(active, device?.brand.orEmpty())) {
            OrangeInstaller.install(active, plan).also { log(it) }
        }

    /** 验证替身：只读 resolve-activity HOME 判断替身是不是默认，不做别的。 */
    suspend fun verifyStandin(active: AdbClient) {
        val actual = withContext(Dispatchers.IO) { runCatching { active.currentHomeComponent() }.getOrDefault("") }
        currentHome = actual
        if (actual.startsWith("com.ts.launcher/")) {
            log("✓ 替身已生效：HOME=$actual")
        } else {
            log("· 替身还没生效：当前 HOME=${actual.ifBlank { "未知" }}，去系统主屏幕设置页选「主页替身」")
        }
    }

    fun installHomeKeyStandin() {
        val active = client ?: return
        val tcl = device?.brand?.contains("TCL", ignoreCase = true) == true || "com.tcl.cyberui" in launchers
        confirm = Confirm(
            "安装 Home 键替身",
            "作用：让 Home 键直接回橙龙桌面，不再闪原厂桌面。\n局限：不改变系统层面真正的桌面，开机时个别 ROM 仍可能先拉起原厂桌面。\n风险：替身包名 com.ts.launcher 是小米系经验值，换 ROM 可能不被认；目标桌面被卸载时按 Home 会黑屏。",
            suspend {
                val remote = withContext(Dispatchers.IO) { "${active.pickWritableDir()}/homekey-standin.apk" }
                var pushedTo = remote
                try {
                    // 修 1：装替身前校验目标组件，避免按 Home 白屏。
                    // 目标包按电视上实际装的桌面解析（新 G 是 app.chenglong.tv），不能写死 app.orchard.tv。
                    val homePkg = actualDesktopPackage(active)
                    val orchardInstalled = withContext(Dispatchers.IO) { runCatching { homePkg in active.installedPackages() }.getOrDefault(false) }
                    if (!orchardInstalled) throw AdbException("电视上还没装橙龙桌面，先装桌面再装替身")
                    val resolved = withContext(Dispatchers.IO) {
                        runCatching { active.shell("cmd package resolve-activity --brief -n $homePkg/app.orchard.tv.MainActivity").trim() }.getOrDefault("")
                    }
                    val resolveOk = resolved.isNotBlank() && resolved.contains(homePkg) && !resolved.contains("No activity") && !resolved.contains("not found", true)
                    if (!resolveOk) throw AdbException("橙龙桌面版本不兼容（找不到 MainActivity），装替身会按 Home 白屏，先更新桌面")
                    log("· 目标组件校验通过，开始装替身")

                    log("· 正在准备 Home 键替身")
                    val apk = withContext(Dispatchers.IO) { context.assets.open("homekey-standin.apk").use { it.readBytes() } }
                    log("· 正在推送替身安装包")
                    pushedTo = withContext(Dispatchers.IO) { active.pushLadder(apk, remote) }
                    withTclInstallerSuppressed(active, tcl) {
                        val result = active.shell("pm install -r $pushedTo", AdbClient.INSTALL_TIMEOUT_MS)
                        if (!result.contains("Success", ignoreCase = true)) {
                            if (isFirmwareLauncherBlock(result)) {
                                markLauncherBlocked()
                                throw AdbException("这台电视的固件禁止安装第三方桌面应用（包括主页替身），只能靠守护模式")
                            }
                            throw AdbException("安装替身失败：${result.trim().take(120)}")
                        }
                        log("✓ Home 键替身已安装")
                        standinInstalled = true
                        // 修 3：打开系统主屏幕设置页，轮询等用户选，不立刻判成功。
                        active.restoreHome("com.ts.launcher/com.homekey.standin.MainActivity")
                        log("· 用遥控器选「主页替身」（在系统主屏幕设置页里）")
                        var becameHome = false
                        var waited = 0
                        while (waited < 20 && !becameHome) {
                            kotlinx.coroutines.delay(2000)
                            waited += 2
                            val actual = withContext(Dispatchers.IO) { runCatching { active.currentHomeComponent() }.getOrDefault("") }
                            currentHome = actual
                            if (actual.startsWith("com.ts.launcher/")) becameHome = true
                        }
                        if (becameHome) {
                            log("✓ 替身已生效，现在可以按 Home 试试")
                        } else {
                            log("· 还没选好，选完回来点「验证替身」就行")
                        }
                        "替身已安装"
                    }.let { Unit }
                } finally {
                    withContext(Dispatchers.IO) { runCatching { active.shell("rm -f $pushedTo") } }
                }
            },
        )
    }

    fun removeHomeKeyStandin() {
        val active = client ?: return
        confirm = Confirm("移除替身并还原", "将默认桌面设回橙龙桌面，然后移除 com.ts.launcher Home 键替身。", suspend {
            val pkg = actualDesktopPackage(active)
            withContext(Dispatchers.IO) { active.setOrchardHome(pkg, orchardActivityName(pkg)) }
            log("· 已将默认桌面设回橙龙桌面")
            val result = withContext(Dispatchers.IO) { active.shell("pm uninstall --user 0 com.ts.launcher", AdbClient.INSTALL_TIMEOUT_MS) }
            log("· 替身移除结果：${result.trim()}")
            standinInstalled = false
            val actual = withContext(Dispatchers.IO) { active.currentHomeComponent() }
            log("· HOME 验证结果：$actual")
            currentHome = actual
            if (!AdbClient.DESKTOP_PACKAGES.any { actual.startsWith("$it/") }) throw AdbException("橙龙桌面未通过 HOME 验证")
            log("✓ Home 键替身已移除，橙龙桌面已恢复")
        })
    }

    /** 装完之后统一做后续：桌面设默认+开守护+拉起；输入法提示去点设默认；其它只报结果。 */
    suspend fun postInstall(active: AdbClient, spec: SoftwareSpec, plan: InstallPlan) {
        // 实际装上的包名以 plan 为准：guard/标准共用一个 spec，包里到底是 app.orchard.tv 还是 app.chenglong.tv 由 APK 自己说了算。
        val pkg = plan.packageName.ifBlank { spec.packageName }
        // 紧急复原后包可能被禁用，装完确保重新启用（纯尽力），否则 am start 会报 not enabled。
        withContext(Dispatchers.IO) { runCatching { active.shell("pm enable $pkg") } }
        val vInfo = withContext(Dispatchers.IO) { runCatching { active.installedVersionInfo(pkg) }.getOrNull() }
        installed[pkg] = vInfo?.first
        installedCodes[pkg] = vInfo?.second
        // G 版（guard flavor）没有 HOME 声明，绝不能再走下面的标准版分支去 setOrchardHome/setDefaultHome，
        // 否则 HOME 会被指到一个不是桌面的应用。正常路径由 isGuardApk 路由到 postInstallGuard；
        // 这里兜一层：真落进来也直接退出，不碰 HOME。
        if (pkg in AdbClient.DESKTOP_PACKAGES && installed[pkg]?.contains("guard", ignoreCase = true) == true) {
            log("· 装的是 guard 版（${installed[pkg]}）：不设默认桌面，守护请点「开启守护」或走「默认桌面修复」")
            return
        }
        when (pkg) {
            "app.orchard.tv", "app.chenglong.tv", "app.chenglong.tv.lite" -> {
                withContext(Dispatchers.IO) {
                    runCatching { active.setOrchardHome(pkg, orchardActivityName(pkg)) }
                        .onFailure { log("· 设默认桌面失败：${it.message ?: it.javaClass.simpleName}") }
                    val home = runCatching { active.currentHomeComponent() }.getOrDefault("")
                    log(if (home.startsWith("$pkg/")) "✓ 默认桌面已设为${spec.name}" else "· 默认桌面没设上，当前 HOME：${home.ifBlank { "未知" }}")
                    if (pkg.endsWith(".lite")) {
                        log("· Lite 版没有开机守护，跳过这一步")
                    } else {
                        // 标准版已经通过 HOME 角色接管，安装后不自动开启守护；守护由用户单独点「开启守护」。
                        // 同时启用默认 HOME 和前台守护会让 TCL 的 HOME 调度与守护重复抢前台。
                        log("· 标准版已设为默认桌面；守护保持关闭（需要时再单独开启）")
                    }
                }
                launchOrchardHome(active, pkg)
                // 接管实测：装完立刻读 HOME + 前台，确认橙龙桌面真的接管了，而不是只改了设置。
                val takeover = withContext(Dispatchers.IO) {
                    val home = runCatching { active.currentHomeComponent() }.getOrDefault("")
                    val focus = runCatching { active.foregroundComponent() }.getOrDefault("")
                    home to focus
                }
                val homeOk = takeover.first.startsWith("$pkg/")
                val focusOk = takeover.second.contains(pkg)
                // 装完顺手刷新界面上的「当前默认桌面」，别让状态卡停在旧值或「读取中…」。
                if (takeover.first.isNotBlank()) currentHome = takeover.first
                log("· 接管实测：HOME=${takeover.first.ifBlank { "未知" }}，前台=${takeover.second.ifBlank { "未知" }}")
                if (homeOk && focusOk) {
                    log("✓ 接管成功：默认桌面和前台都是橙龙桌面")
                    log("✓ 全部完成 · 电视上已经在跑橙龙桌面了，按主页键 也能回到它")
                    withContext(Dispatchers.Main) { Toast.makeText(context, "完成：橙龙桌面已在电视上启动", Toast.LENGTH_LONG).show() }
                } else {
                    log("✗ 桌面没接管成功：HOME=${takeover.first.ifBlank { "未知" }}，前台=${takeover.second.ifBlank { "未知" }}")
                }
                // 主页键实测：role/默认桌面写对了不代表按主页键 就回我们——海信 VIDAA 这类固件会用 system 身份
                // 直接 START 自家桌面，压根不走优先级解析（实测 priority=50 写死的原厂桌面，role 设对也照样先闪它）。
                if (pkg in AdbClient.DESKTOP_PACKAGES) {
                    // QTV 1.2.8 在雷鸟上能接管的关键差异：先给 HOME 角色，再写默认桌面组件。
                    // 只做 cmd package set-home-activity 的话，Android 10+ 会被 role holder 覆盖回去。
                    val roleOk = withContext(Dispatchers.IO) {
                        runCatching { HomeTakeover.setDefaultHome(active, pkg) }.getOrDefault(false)
                    }
                    log(if (roleOk) "✓ HOME 角色已交给橙龙桌面（role + 默认桌面组件）"
                    else "· HOME 角色没写成功，继续按主页键 实测")
                    val gaveHome = withContext(Dispatchers.IO) { runCatching { HomeTakeover.verifyHome(active, pkg) }.getOrDefault(false) }
                    if (gaveHome) {
                        log("✓ 主页键已交给橙龙桌面（按主页键 实测回到橙龙桌面）")
                        withContext(Dispatchers.Main) { vendorHomeOffer = null }
                    } else {
                        val vendor = withContext(Dispatchers.IO) { runCatching { HomeTakeover.vendorHome(active) }.getOrNull() }
                        if (vendor == null) {
                            log("· 按主页键 实测没回到橙龙桌面，也没查到别的桌面在抢（可能是固件限制，稍后再按一次试试）")
                        } else {
                            log("✗ 按主页键 还是先回到原厂桌面 ${vendor.pkg}（priority=${vendor.priority}）")
                            log("· 这台电视把原厂桌面写死在固件里：不走优先级解析，默认桌面设对了也没用，只会先闪 0.4–2 秒")
                            log("· 想彻底不闪：把原厂桌面停用（随时可还原），停用后按主页键 立刻回橙龙桌面")
                            withContext(Dispatchers.Main) { vendorHomeOffer = vendor.pkg }
                        }
                    }
                }
                val match = withContext(Dispatchers.IO) {
                    DeviceProfiles.match(
                        context, active.installedPackages(), active.homePackages().toSet(), active.inputMethodPackages(),
                        aliases = deviceAliases(), disabledPackages = active.disabledPackages().toSet(),
                    )
                }
                when {
                    match == null -> log("· 这台电视没在机型库里，没动任何预装")
                    match.candidates.isEmpty() -> log("· 这台电视已经没有可清理的预装了")
                    else -> log("· 还有 ${match.candidates.size} 个预装可清理，想清去「电视原生系统管理」")
                }
                log("✓ 完成：${spec.name} 已经装到电视上了")
            }
            "com.android.tvremoteime" -> {
                log("✓ ${spec.name} ${plan.versionName} 已装好")
                log("· 要把它设成默认输入法，回上一页点「设默认」")
            }
            "com.datitv.app" -> {
                log("✓ ${spec.name} ${plan.versionName} 已装好")
                grantAllPermissions(active, spec.packageName)
                log("✓ 完成：${spec.name} 已装好并放行权限")
            }
            else -> log("✓ ${spec.name} ${plan.versionName} 已装好")
        }
    }

    /** 判断安装计划是不是 guard 包：versionName 含 guard（不限横杠），或 spec 是内置 guard / variant 标了 guard。 */
    fun isGuardApk(plan: InstallPlan): Boolean {
        // 桌面两个 applicationId 都要认：新 G 是 app.chenglong.tv，线上 1.4.8-g 仍是 app.orchard.tv。
        // 只认旧包会把新 G 判成标准版，进而走 postInstall 去设默认桌面（G 没有 HOME 声明，会把 HOME 指歪）。
        if (!OrangeInstaller.acceptsPackage(OrangeInstaller.desktopGuard, plan.packageName)) return false
        val guard = plan.versionName.lowercase().contains("guard") ||
            plan.spec === OrangeInstaller.desktopGuard ||
            plan.spec.variant == "guard" ||
            plan.spec.assetName.lowercase().contains("guard")
        log(if (guard) "· 判定安装包为 guard 版（versionName=${plan.versionName}）" else "· 判定安装包为标准版（versionName=${plan.versionName}）")
        return guard
    }

    /** 安装变体标签，与控制中心 -G/-S 一致。 */
    fun variantLabel(plan: InstallPlan): String = when {
        plan.packageName in AdbClient.LITE_PACKAGES || plan.spec.variant == "lite" -> "lite"
        plan.versionName.lowercase().contains("guard") || plan.spec.variant == "guard" || plan.spec.assetName.lowercase().contains("guard") -> "guard（-G）"
        else -> "standard（-S）"
    }

    /**
     * 自动装主页替身（guard 模式用）：校验目标组件 → 推装 → 引导选默认 → 轮询验证。
     * 返回替身状态结论（"已生效" 或 "未生效（原因）"）。桌面起不来时绝不装替身。
     */
    suspend fun installStandinAuto(active: AdbClient): String {
        val pkg = actualDesktopPackage(active)
        // 固件策略阻止（禁止 launcher / 桌面白名单）时不装替身、不开 HOME_SETTINGS。
        if (pureGuardOnly()) {
            log("· 这台固件${if (homeWhitelist()) "有桌面白名单" else "禁止安装桌面类应用"}，跳过主页替身")
            return "未生效（固件策略阻止）"
        }
        // 硬约束：桌面能起来才装替身，否则按 Home 会拉起一个会崩的壳、白屏。
        val aliveCheck = verifyDesktopAlive(active)
        if (!aliveCheck.alive) {
            log("· 桌面起不来，不装主页替身（否则按 Home 会白屏），这台只能用守护模式")
            return "未生效（桌面启动验证失败：前台=${aliveCheck.focus.ifBlank { "未知" }}，pid=${if (aliveCheck.pid.isBlank()) "无" else "有"}）"
        }
        val resolved = withContext(Dispatchers.IO) {
            runCatching { active.shell("cmd package resolve-activity --brief -n $pkg/${orchardActivityName(pkg)}").trim() }.getOrDefault("")
        }
        val resolveOk = resolved.isNotBlank() && resolved.contains(pkg) && !resolved.contains("No activity") && !resolved.contains("not found", true)
        if (!resolveOk) {
            log("· 橙龙桌面版本不兼容（找不到 MainActivity），不装替身，这台只能用守护模式")
            return "未生效（找不到 MainActivity：resolve=${resolved.take(120).ifBlank { "无输出" }}）"
        }
        // com.ts.launcher 已经装着就跳过安装，直接进引导选默认。
        val standinAlreadyInstalled = withContext(Dispatchers.IO) { runCatching { "com.ts.launcher" in active.installedPackages() }.getOrDefault(false) }
        if (!standinAlreadyInstalled) {
            val tcl = withContext(Dispatchers.IO) { runCatching { isTclDevice(active, device?.brand.orEmpty()) }.getOrDefault(false) }
            val remote = withContext(Dispatchers.IO) { "${active.pickWritableDir()}/homekey-standin.apk" }
            val apk = withContext(Dispatchers.IO) { context.assets.open("homekey-standin.apk").use { it.readBytes() } }
            val pushedTo = withContext(Dispatchers.IO) { active.pushLadder(apk, remote) }
            val installed = withTclInstallerSuppressed(active, tcl) {
                active.shell("pm install -r $pushedTo", AdbClient.INSTALL_TIMEOUT_MS)
            }
            withContext(Dispatchers.IO) { runCatching { active.shell("rm -f $pushedTo") } }
            if (!installed.contains("Success", ignoreCase = true)) {
                // 固件禁止第三方 launcher（包括替身）：记下 flag，下次直接跳过，不再浪费时间。
                if (isFirmwareLauncherBlock(installed)) {
                    markLauncherBlocked()
                    log("✗ 这台电视的固件禁止安装第三方桌面应用（包括主页替身），只能靠守护模式")
                    return "未生效（固件禁止安装桌面应用）"
                }
                log("· 替身没装上（${installed.trim().take(120).ifBlank { "无原因" }}），这台电视只能用守护模式")
                return "未生效（替身安装失败：${installed.trim().take(120).ifBlank { "无原因" }}）"
            }
        }
        // 打开系统主屏幕设置页，引导选，轮询验证。
        log("· 用遥控器选「主页替身」然后点始终")
        withContext(Dispatchers.IO) { runCatching { active.shell("am start -a android.settings.HOME_SETTINGS") } }
        var becameHome = false
        var waited = 0
        while (waited < 20 && !becameHome) {
            kotlinx.coroutines.delay(2000)
            waited += 2
            val actual = withContext(Dispatchers.IO) { runCatching { active.currentHomeComponent() }.getOrDefault("") }
            if (actual.startsWith("com.ts.launcher/")) becameHome = true
        }
        return if (becameHome) {
            log("✓ 替身已生效，按 Home 直接回橙龙桌面")
            "已生效"
        } else {
            log("· 还没选好，选完到桌面页点「验证替身」")
            "未生效（用户还没选默认桌面）"
        }
    }

    /** guard 版装完的后续：不设默认桌面，改写全守护配置，用 mResumedActivity 验证前台。 */
    suspend fun postInstallGuard(active: AdbClient, plan: InstallPlan) {
        val pkg = actualDesktopPackage(active)
        // 紧急复原后包可能被禁用，装完确保重新启用（纯尽力）。
        withContext(Dispatchers.IO) { runCatching { active.shell("pm enable $pkg") } }
        val vInfo = withContext(Dispatchers.IO) { runCatching { active.installedVersionInfo(pkg) }.getOrNull() }
        installed[pkg] = vInfo?.first
        installedCodes[pkg] = vInfo?.second
        log("· ${plan.spec.name} 装好了：原厂桌面保留，橙龙桌面靠守护顶前台")
        log("· 检测到 guard 版（没有桌面身份），自动装主页替身让 Home 键能回到它")
        // guard 版没有 HOME 身份，绝不设默认桌面；改写全守护配置。
        val result = configureGuard(active, full = true)
        if (result.contains("失败") || result.contains("未开启")) log("✗ 守护配置：$result") else log("✓ 守护配置：$result")
        // 拉起桌面，再用 mResumedActivity 验证前台。
        withContext(Dispatchers.IO) { runCatching { active.shell("am start -n $pkg/${orchardActivityName(pkg)}") } }
        kotlinx.coroutines.delay(1500)
        val resumed = withContext(Dispatchers.IO) { runCatching { active.resumedActivity() }.getOrDefault("") }
        log("· 前台验证（mResumedActivity）：${resumed.ifBlank { "读不到" }}")
        if (resumed.contains(pkg)) log("✓ 守护已把橙龙桌面顶到前台") else log("· 前台还不是橙龙桌面（${resumed.take(80).ifBlank { "未知" }}），守护开着会自己顶上去")
        // 自动装主页替身：只有小米系 ROM 会忽略标准默认桌面设置，其他品牌不装。
        val standin = if (!isXiaomi()) {
            "未生效（非小米电视，不需要）"
        } else if (pureGuardOnly()) {
            log("· 已知这台固件${if (homeWhitelist()) "有桌面白名单" else "禁止安装桌面类应用"}，跳过主页替身，用守护模式顶前台")
            "未生效（固件策略阻止）"
        } else {
            installStandinAuto(active)
        }
        // 结论行。
        val accOk = result.contains("无障碍✓")
        when {
            standin == "已生效" ->
                log("✓ guard 版就绪：守护模式（${if (accOk) "无障碍✓" else "无障碍✗"}） + 主页替身（com.ts.launcher）")
            homeWhitelist() ->
                log("✓ guard 模式就绪（固件有桌面白名单）：Home 键靠守护顶回")
            launcherBlocked() ->
                log("✓ guard 模式就绪（固件禁止替换桌面）：Home 键靠无障碍守护顶回橙龙桌面")
            else ->
                log("✓ guard 模式就绪，主页替身未生效（$standin），按 Home 可能回原厂桌面")
        }
    }

    /** 本地 APK（推送软件到电视）装成功后的后续，和主流程 installSpec 完全对齐。 */
    suspend fun postInstallLocal(active: AdbClient, plan: InstallPlan) {
        val spec = plan.spec
        if (isGuardApk(plan)) {
            postInstallGuard(active, plan)
        } else {
            postInstall(active, spec, plan)
        }
    }

    /** 网格里的「默认桌面修复」：guard 走完整链路（验证桌面→替身→引导选→守护）；标准版设默认+验证前台+开守护。 */
    fun fixDefaultHome() {
        val active = client ?: return
        confirm = Confirm(
            "默认桌面修复",
            if (guardMode) "这台是 guard 版，没有桌面身份。点确认：验证桌面能起来 → 重写守护配置，把 主页键修回橙龙桌面。"
            else "把橙龙桌面设为默认 HOME，验证前台已经切到它，再开启开机守护。装完或重启后被原厂桌面抢回去时用这个。",
            suspend {
                val pkg = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21).packageName
                if (guardMode) {
                    // 桌面起不来就停：不开守护，避免遥控失灵 / 白屏。
                    if (!verifyDesktopAlive(active).alive) {
                        log("✗ 桌面启动失败，已取消修复（不开守护，避免遥控失灵）")
                        throw AdbException("桌面启动失败，已取消修复")
                    }
                    // 确保主页替身已装（小米才需要）；固件策略阻止时跳过。
                    val standin = if (!isXiaomi()) {
                        "未生效（非小米电视，不需要）"
                    } else if (pureGuardOnly()) {
                        log("· 已知这台固件${if (homeWhitelist()) "有桌面白名单" else "禁止安装桌面类应用"}，跳过主页替身")
                        "未生效（固件策略阻止）"
                    } else {
                        installStandinAuto(active)
                    }
                    val result = configureGuard(active, full = true)
                    val accOk = result.contains("无障碍✓")
                    when {
                        standin == "已生效" ->
                            log("✓ Home 键已修回橙龙桌面（守护模式 + 主页替身）")
                        homeWhitelist() ->
                            log("✓ guard 模式就绪（固件有桌面白名单）：Home 键靠守护顶回")
                        launcherBlocked() ->
                            log("✓ Home 键靠守护顶回橙龙桌面（固件禁止替换桌面）")
                        else ->
                            log("· Home 键没修到位：主页替身未生效（$standin），守护${if (accOk) "已开启" else "没开全"}。到「主页替身管理」点「验证替身」")
                    }
                    standinInstalled = withContext(Dispatchers.IO) { runCatching { "com.ts.launcher" in active.installedPackages() }.getOrDefault(false) }
                } else {
                    withContext(Dispatchers.IO) { active.setOrchardHome(pkg, orchardActivityName(pkg)) }
                    log("✓ 默认桌面已设为橙龙桌面")
                    launchOrchardHome(active, pkg)
                    val focus = withContext(Dispatchers.IO) { runCatching { active.foregroundComponent() }.getOrDefault("") }
                    log("· 前台验证：${focus.ifBlank { "未知" }}")
                    if (!pkg.endsWith(".lite")) enableHomeGuard(active)
                    if (focus.contains(pkg)) {
                        log("✓ 主页键已修回橙龙桌面（标准版）")
                    } else {
                        log("· 前台还不是橙龙桌面（${focus.ifBlank { "未知" }}），守护已开启，重启后会把橙龙桌面拉回前台")
                    }
                }
            },
        )
    }

    /** 回查主页替身（com.ts.launcher）在不在电视上，主页替身管理弹窗按它显示可用动作。 */
    fun refreshStandinState() {
        val active = client ?: return
        scope.launch {
            standinInstalled = withContext(Dispatchers.IO) {
                runCatching { "com.ts.launcher" in active.installedPackages() }.getOrDefault(false)
            }
        }
    }

    /** 等用户用遥控器点「安装」，装完回查包名；最多等 3 分钟。 */
    suspend fun awaitManualInstall(active: AdbClient, plan: InstallPlan): Boolean {
        waitingManualInstall = true
        var waited = 0
        while (waited < 60) {
            kotlinx.coroutines.delay(3000)
            waited++
            if (client == null) { log("· 连接断了，先不盯了；重连后再装一次就行"); break }
            val present = runCatching { plan.packageName in active.installedPackages() }.getOrDefault(false)
            if (present) { waitingManualInstall = false; return true }
            if (waited % 10 == 0) log("· 还在等你点安装（已等 ${waited * 3} 秒）")
        }
        waitingManualInstall = false
        return false
    }

    /**
     * ADB 装不了时的兜底：把安装包交给电视上已经在跑的橙龙应用，由它拉起系统安装器。
     *
     * 为什么这样做：manager 经 ADB 只能用 `am start -d file://...` 拉安装器，Android 7 以上
     * 不允许把 file:// 交给别的应用，TCL 等固件收到后静默不弹；而橙龙应用是应用进程，
     * 用 FileProvider 的 content:// + 读取授权拉起 ACTION_VIEW，安装器能正常弹。
     *
     * 顺序：先橙龙输入法（9988，更轻、可以先于桌面装上），再橙龙桌面（8899）。
     */
    /**
     * 电视上没装橙龙输入法时，在线下载并静默装上、设为默认输入法，让它的 9988 传送通道起来。
     *
     * 为什么需要：manager 经 ADB 只能用 `am start -d file://...` 拉系统安装器，Android 7+ 拒绝把
     * file:// 交给别的应用，TCL 等固件静默不弹；输入法在电视上是应用进程，用 FileProvider 的
     * content:// + 读取授权就能弹。粉丝大多没装输入法，9988 连不上，就卡死在 ADB 这条路上。
     * 输入法不是桌面属性包，一般能静默装上；装完设为默认只是为了让它进程常驻、HTTP 服务活着。
     *
     * 返回 true 表示 9988 已经能连上；任何异常都吞掉并返回 false，交给上层走原来的兜底。
     */
    suspend fun ensureImeBridge(active: AdbClient, host: String): Boolean {
        val imePkg = "com.android.tvremoteime"
        if (withContext(Dispatchers.IO) { runCatching { active.isPackageInstalled(imePkg) }.getOrDefault(false) }) {
            // 装了但 probe 没通：可能进程没起来，设为默认把它拉起来，再探一次。
            log("· 电视装了橙龙输入法但 9988 没响应，尝试设为默认输入法把它唤起")
        } else {
            log("· 电视没装橙龙输入法：为了让安装器能弹出来，先在线下载并装上它（会设为默认输入法，装完可改回）")
            val imePlan = try {
                readPlanSmart(OrangeInstaller.ime)
            } catch (e: Exception) {
                log("· 输入法安装包没拿到（${e.message ?: e.javaClass.simpleName}），跳过这条桥")
                return false
            }
            val installedLog = withContext(Dispatchers.IO) {
                runCatching { OrangeInstaller.install(active, imePlan) }.getOrDefault("输入法安装失败")
            }
            log("· $installedLog")
            if (!withContext(Dispatchers.IO) { runCatching { active.isPackageInstalled(imePkg) }.getOrDefault(false) }) {
                log("· 输入法没装上（可能固件限制），走原来的兜底")
                return false
            }
        }
        log(withContext(Dispatchers.IO) { runCatching { active.enableIme() }.getOrDefault("· 设默认输入法失败") })
        // 输入法进程起来后 HTTP 服务要一点时间监听，稍等再探。
        kotlinx.coroutines.delay(1500)
        val ok = withContext(Dispatchers.IO) { ImeTransfer.probe(host) }
        log(if (ok) "· 橙龙输入法 9988 已就绪，可以用它拉起安装器了" else "· 输入法设成默认了，但 9988 还是连不上，走原来的兜底")
        return ok
    }

    suspend fun installViaTransferChannel(active: AdbClient, plan: InstallPlan): Boolean {
        val host = ImeTransfer.hostOf(ip)
        if (host.isBlank()) {
            log("· 没填电视 IP，走不了「手机直接推给电视」这条路")
            return false
        }
        val name = plan.spec.assetName.ifBlank { "${plan.packageName}-${plan.versionName}.apk" }

        // ① 橙龙输入法（9988）：没装就先装一个当桥（粉丝大多卡在这里）
        if (!withContext(Dispatchers.IO) { ImeTransfer.probe(host) } && !ensureImeBridge(active, host)) {
            log("· 输入法这条桥没搭起来，接着试桌面通道")
        }
        if (withContext(Dispatchers.IO) { ImeTransfer.probe(host) }) {
            log("· 电视上的橙龙输入法在跑，把包发给它（$host:9988）")
            val r = withContext(Dispatchers.IO) {
                ImeTransfer.uploadApk(host, name, plan.apkBytes) { pct -> log("· 正在发给电视 $pct%") }
            }
            when (r) {
                ImeTransfer.Result.Launched -> {
                    log("→ 电视上已经弹出安装器了：用遥控器点「安装」就行，我这边看结果")
                    return awaitManualInstall(active, plan)
                }
                ImeTransfer.Result.Unreachable -> log("· 输入法这边断了，换桌面通道试")
                ImeTransfer.Result.NotSupported -> log("· 电视 9988 不是输入法的接口，换桌面通道试")
                is ImeTransfer.Result.Failed -> log("· 输入法没接住这个包（${r.detail}），换桌面通道试")
            }
        }

        // ② 橙龙桌面（8899）
        if (!withContext(Dispatchers.IO) { DesktopTransfer.probe(host) }) {
            log("· 电视上没找到能接包的橙龙应用（9988、8899 都连不上）")
            log("  → 这台电视还没装过橙龙的东西：先用 U 盘把「橙龙输入法」装一次并设成当前输入法，之后手机就能直接推了")
            return false
        }
        log("· 改走桌面传送通道：把包发给电视上的橙龙桌面（$host:8899）")
        val result = withContext(Dispatchers.IO) {
            DesktopTransfer.uploadApk(host, name, plan.apkBytes) { pct -> log("· 正在发给电视 $pct%") }
        }
        when (result) {
            DesktopTransfer.Result.Launched -> {
                log("→ 电视上已经弹出安装器了：用遥控器点「安装」就行，我这边看结果")
            }
            DesktopTransfer.Result.Unreachable -> {
                log("· 传送通道断了：电视可能刚关机或换了 IP")
                return false
            }
            DesktopTransfer.Result.NotSupported -> {
                log("· 电视上这个桌面没有传送接口（Lite 版没有），换别的办法")
                return false
            }
            DesktopTransfer.Result.KidsLocked -> {
                log("· 电视开着儿童/长辈模式，手机上改不了：先在电视上退出这个模式再装")
                return false
            }
            is DesktopTransfer.Result.NotLaunched -> {
                if (result.detail == "noauto") {
                    // 老版桌面：包收下了但没交给安装器，补一次「打开这个包」。
                    log("· 电视上的桌面版本较老，补一次「打开安装包」")
                    when (val reopened = withContext(Dispatchers.IO) { DesktopTransfer.open(host, name) }) {
                        DesktopTransfer.Result.Launched -> log("→ 电视上已经弹出安装器了：用遥控器点「安装」就行，我这边看结果")
                        else -> {
                            log("✗ 还是没拉起安装器：${(reopened as? DesktopTransfer.Result.NotLaunched)?.detail ?: "电视没回结果"}")
                            return false
                        }
                    }
                } else {
                    log("✗ 桌面收到了包，但没拉起安装器：${result.detail}")
                    return false
                }
            }
        }
        return awaitManualInstall(active, plan)
    }

    /** 待装包的签名指纹：只用本地已缓存的在线包算，没缓存就返回 null（当未知，不阻断）。 */
    fun incomingSignature(context: Context, spec: SoftwareSpec): String? {
        val online = onlineFor(spec) ?: return null
        val file = java.io.File(OnlineCatalog.apkCacheDir(context), OnlineCatalog.apkCacheName(spec.packageName, online.file.sha256))
        if (!file.exists()) return null
        return runCatching { OrangeInstaller.signatureDigestOf(file.readBytes()) }.getOrNull()
    }

    /**
     * 升级前预检（只读，不动电视）：
     * ① 电视上装的是 Lite（app.chenglong.tv.lite）还是标准/G（app.orchard.tv）——两个是不同包，配置不会互带；
     * ② 已装包的签名指纹与「本地已经缓存的那份待装包」是否一致——不一致只能先卸载再装，卸载会清数据。
     * 本地还没缓存待装包时签名算不出来，当未知处理，不阻断升级。
     */
    fun desktopUpgradePrecheck(active: AdbClient, spec: SoftwareSpec): List<String> {
        // 只对桌面三件套预检：variants 非空是桌面，Lite 按自己的包名，非桌面软件直接跳过。
        val isDesktopSpec = (spec.variant != null && spec.variant in setOf("standard", "guard", "lite")) ||
            spec.packageName in AdbClient.DESKTOP_PACKAGES || spec.packageName in AdbClient.LITE_PACKAGES
        if (!isDesktopSpec) return emptyList()
        val notes = mutableListOf<String>()
        val targetIsLite = spec.variant == "lite" || spec.packageName in AdbClient.LITE_PACKAGES
        val liteInstalled = runCatching { AdbClient.LITE_PACKAGES.any { active.isPackageInstalled(it) } }.getOrDefault(false)
        // 电视上实际装着的桌面包：新 G（app.chenglong.tv）优先，旧包兼容；签名按这个包去比。
        val installedDesktopPkg = AdbClient.DESKTOP_PACKAGES.firstOrNull {
            runCatching { active.isPackageInstalled(it) }.getOrDefault(false)
        }
        if (!targetIsLite && liteInstalled && installedDesktopPkg == null) {
            notes += "电视上现在装的是 Lite 版（app.chenglong.tv.lite）：装标准版等于新装一个 App，Lite 里的配置不会带过来，两个可以同时存在。"
        }
        if (targetIsLite && installedDesktopPkg != null && !liteInstalled) {
            notes += "电视上现在装的是标准版（$installedDesktopPkg）：装 Lite 版等于新装一个 App，标准版的配置不会带过来，两个可以同时存在。"
        }
        // 签名比对：电视上确实装着桌面（新 G 或旧包）、且本地已有这份待装包时才算得出来。
        // 新 G 电视以前因为只看 app.orchard.tv 被整段跳过，等于没做预检。
        if (!targetIsLite && installedDesktopPkg != null) {
            val installed = runCatching { active.signatureDigest(installedDesktopPkg) }.getOrNull()
            val incoming = incomingSignature(context, spec)
            if (installed != null && incoming != null && installed != incoming) {
                notes += "签名不一样（电视上 $installedDesktopPkg 是 $installed…，要装的是 $incoming…）：只能先卸载旧版再装，卸载会清掉桌面配置（布局、壁纸、城市、守护设置、答题授权码）。建议先在电视上导出配置、把授权码记下来，再点「继续」；不放心就先「取消」。"
            }
        }
        return notes
    }

    fun showInstallConfirm(active: AdbClient, target: DeviceInfo, spec: SoftwareSpec, effective: SoftwareSpec, precheck: List<String>) {
        // 在线清单里有更新版本就按在线版本显示，确认框和实际装的一致（桌面包没有内置版本，只能按清单显示）。
        val onlineHint = onlineFor(effective)?.takeIf { isOnlineOnly(effective) || it.versionCode > effective.bundledCode }
        val shownVersion = (onlineHint?.versionName ?: bestLabel(effective).first).ifBlank { "最新版" }
        val baseText = when {
            effective.variant in setOf("standard", "guard", "lite") -> "推送安装 ${effective.name} $shownVersion，装完设成默认桌面、开启开机守护。不动任何预装（清理请去「电视原生系统管理」）。TCL 机型会临时禁用系统安装器，装完自动恢复。"
            effective.packageName == "com.android.tvremoteime" -> "推送安装 ${effective.name} $shownVersion，不会改你的默认输入法（需要的话装完点「设默认」）。TCL 机型会临时禁用系统安装器，装完自动恢复。"
            else -> "推送安装 ${effective.name} $shownVersion。TCL 机型会临时禁用系统安装器，装完自动恢复。"
        }
        val confirmText = if (precheck.isEmpty()) baseText else precheck.joinToString("\n\n") + "\n\n" + baseText
        confirm = Confirm("安装 ${effective.name}", confirmText, suspend {
            var effectiveSpec = effective
            var effectivePlan = readPlanSmart(effectiveSpec)
            // 连接后可能被推过 guard、guardMode 没刷新：实况再判一次（只针对标准桌面，Lite 不适用）。
            if (spec.variant == "standard" && !guardMode) {
                val liveGuard = withContext(Dispatchers.IO) { runCatching { active.isGuardVariant() }.getOrDefault(false) }
                if (liveGuard) {
                    effectiveSpec = OrangeInstaller.desktopGuard
                    effectivePlan = readPlanSmart(effectiveSpec)
                    log("· 电视上装的是 guard 版，直接升级 guard 版")
                }
            }
            OrangeInstaller.validate(effectivePlan, target)?.let { throw AdbException(it) }
            if (effectiveSpec.variant in setOf("standard", "guard", "lite")) {
                log("· 想清理预装：去首页「电视原生系统管理」→「清理预装」")
            }
            // 推包前清掉电视 Download 里以前推的旧安装包：电视「下载」里还挂着旧包，用户容易点错。
            // 只删我们自己推的命名（app.orchard.tv-*、app.chenglong.tv-*、orange-desktop*、橙龙桌面*），不卸载应用、不碰别的东西。
            if (effectiveSpec.variant in setOf("standard", "guard", "lite")) {
                val stale = withContext(Dispatchers.IO) {
                    runCatching {
                        active.shell("ls /sdcard/Download 2>/dev/null").lineSequence().map { it.trim() }
                            .filter {
                                it.endsWith(".apk", true) && (
                                    it.startsWith("app.orchard.tv-") || it.startsWith("app.chenglong.tv-") ||
                                        it.startsWith("orange-desktop") || it.startsWith("橙龙桌面")
                                    )
                            }.toList()
                    }.getOrDefault(emptyList())
                }
                if (stale.isEmpty()) {
                    log("· 电视 Download 里没有以前推的安装包，直接装新版")
                } else {
                    val removed = stale.filter { name ->
                        withContext(Dispatchers.IO) {
                            runCatching { active.shell("rm -f /sdcard/Download/$name && echo ok").contains("ok") }.getOrDefault(false)
                        }
                    }
                    if (removed.isEmpty()) {
                        log("· 电视上的旧安装包没删掉（可能权限不足）：${stale.joinToString("、")}")
                    } else {
                        log("· 已清掉电视 Download 里的旧安装包：${removed.joinToString("、")}")
                    }
                }
            }
            stageTracker.enter("检查电视（机型/安装器）")
            val tclDevice = withContext(Dispatchers.IO) { isTclDevice(active, target.brand) }
            log("· 开始安装 ${effectiveSpec.name} ${effectivePlan.versionName}")
            stageTracker.enter("传包并安装（${effectiveSpec.name}）")
            log("· 安装变体：${variantLabel(effectivePlan)}")
            var done = false
            var usedGuard = false
            try {
                withContext(Dispatchers.IO) {
                    if (tclDevice) {
                        // 桌面和系列软件在 TCL 上走同一条「临时禁用安装器」路径，不再分叉。
                        installWithTclFlow(active, effectivePlan)
                    } else {
                        log(OrangeInstaller.install(active, effectivePlan))
                    }
                }
                done = true
            } catch (error: Exception) {
                if (isConnectionError(error)) throw error
                // 自动装不上：把包丢到电视 Download 并拉起系统安装器，让用户用遥控器手动装。
                log("✗ 自动安装没成功：${error.message ?: error.javaClass.simpleName}")
                // 首次装包失败，自动给传输通道做一次体检，把好用的通道记下来，下次直接走对的路。
                if (!healthChecked) {
                    healthChecked = true
                    log("· 装包没成，先给传输通道做个体检")
                    val probeResult = withContext(Dispatchers.IO) { runCatching { active.healthCheck() }.getOrElse { "体检失败：${it.message ?: it.javaClass.simpleName}" } }
                    log("· 体检结论：$probeResult")
                }
                val reason = error.message.orEmpty()
                val firmwareBlock = isFirmwareLauncherBlock(reason)
                if (firmwareBlock) markLauncherBlocked()
                val isSignature = reason.contains("签名", true) || reason.contains("UPDATE_INCOMPATIBLE", true) || reason.contains("INCONSISTENT_CERTIFICATES", true) || reason.contains("signature", true)
                val isTransport = listOf("连接已断开", "Read timed out", "Broken pipe", "SocketException", "传输", "完整传到", "没能完整", "连接").any { reason.contains(it, true) }
                // TCL 等固件直接关掉 pm 安装（install_switch_flag=0）：禁安装器、换 guard、重试通道全都没用，
                // 只有「把包放到电视上、用电视自己的安装器点安装」这一条路。
                val pmInstallDisabled = reason.contains("install apk has be disabled", true) ||
                    reason.contains("install_switch_flag", true) ||
                    reason.contains("enable_adb_install", true)
                if (pmInstallDisabled) {
                    val lock = withContext(Dispatchers.IO) { runCatching { OrangeInstaller.adbInstallLockReason(active) }.getOrNull() }
                    if (lock != null) log("· 厂商安装开关：$lock")
                    withContext(Dispatchers.IO) { runCatching { OrangeInstaller.tryUnlockAdbInstall(active) } }
                    log("✗ 这台电视关掉了「ADB 安装」：命令行安装被固件禁用（install_switch_flag=0）")
                    log("· 不是包的问题，也不是传输的问题；标准版、guard 版都走不通")
                    log("→ 改用电视自己的安装器：先把包装到电视上，再用遥控器点「安装」")
                }
                // guard 兜底：标准版、电视上没装过、失败不是签名冲突/传输失败时换 guard；固件拒收桌面属性包优先级高于签名冲突。
                // 桌面三件套现在都在线取包，这里按「包名 + 变体」判标准版，不再看 assets 文件名。
                val isStandardDesktop = spec.variant == "standard"
                val standardInstalled = AdbClient.DESKTOP_PACKAGES.any {
                    runCatching { active.isPackageInstalled(it) }.getOrDefault(false)
                }
                if (isStandardDesktop && !standardInstalled && !isTransport && !pmInstallDisabled && (firmwareBlock || !isSignature)) {
                    // 找出具体原因：固件拒收桌面 / 禁用安装器没生效 / pm install 错误码。
                    val installCode = Regex("INSTALL_(PARSE_FAILED|FAILED)_[A-Z_]+").find(reason)?.value
                    val cause = when {
                        firmwareBlock -> "固件拒收桌面属性包"
                        tclDevice && !lastInstallerDisableOk -> "禁用未生效"
                        installCode != null -> installCode
                        else -> "装不上"
                    }
                    if (firmwareBlock) log("· 这台电视的固件只允许安装厂商签名的桌面应用（不是签名冲突），改用 guard 版")
                    else log("· 禁用系统安装器这条路没走通（$cause），改用 guard 版 + 主页替身")
                    log("· 这台电视的固件可能不让装带桌面属性的包，装不上是固件限制，不是 ADB 没开，也不是包坏了。")
                    if (firmwareBlock) log("· 电视上可能已经没有橙龙桌面了，重装 guard 版即可（这台不能用桌面身份）")
                    try {
                        val guardPlan = readPlanSmart(OrangeInstaller.desktopGuard)
                        OrangeInstaller.validate(guardPlan, target)?.let { throw AdbException(it) }
                        withContext(Dispatchers.IO) {
                            if (tclDevice) installWithTclFlow(active, guardPlan) else log(OrangeInstaller.install(active, guardPlan))
                        }
                        done = true
                        usedGuard = true
                        effectivePlan = guardPlan
                        effectiveSpec = OrangeInstaller.desktopGuard
                        log("✓ guard 版装上了（守护模式）")
                    } catch (guardError: Exception) {
                        if (isConnectionError(guardError)) throw guardError
                        log("· guard 版也没装上：${guardError.message ?: guardError.javaClass.simpleName}")
                        effectivePlan = runCatching { readPlanSmart(OrangeInstaller.desktopGuard) }.getOrElse { effectivePlan }
                        effectiveSpec = OrangeInstaller.desktopGuard
                    }
                }
                if (reason.contains("UPDATE_INCOMPATIBLE", true) || reason.contains("signatures do not match", true) || reason.contains("签名", true)) {
                    // 这一条在动手前的预检里已经说过（签名不一致只能卸载重装、会清数据），这里只指回同一句，不重复讲一遍。
                    log("· 就是升级前提示的那件事：签名不一样，只能先卸载旧版再装，卸载会清掉桌面配置和答题授权码（先导出配置、记下授权码再重试）")
                }
                // 标准版自动装不上、电视上又没装桌面：别再让用户拿 S 版去电视上点安装（这类固件本来就不认它），
                // 直接把 G 版推过去。之前只有「固件拒收/签名冲突」才换 G，pm 被禁或传输失败这几种就没换，用户看到的就是
                // 屏幕上放着 app.orchard.tv-1.4.9.apk 却怎么点都装不上。
                if (!done && isStandardDesktop && !standardInstalled && effectiveSpec !== OrangeInstaller.desktopGuard) {
                    log("· 标准版在这台电视上装不上（${if (pmInstallDisabled) "固件禁了命令行安装" else if (firmwareBlock) "固件拒收桌面属性包" else "自动安装没走通"}），改推 G 版：G 版没有桌面身份，这类固件能装")
                    val gp = runCatching { readPlanSmart(OrangeInstaller.desktopGuard) }.getOrNull()
                    if (gp == null) {
                        log("· G 版清单拿不到（网络或清单问题），先按原计划把包装到电视上")
                    } else {
                        OrangeInstaller.validate(gp, target)?.let { log("· G 版预检没过：$it") }
                        effectivePlan = gp
                        effectiveSpec = OrangeInstaller.desktopGuard
                    }
                }
                if (!done) {
                    // 固件只拒收「桌面属性」的包：guard 版没有桌面身份，照样能装，别在这里一刀切停掉。
                    if (firmwareBlock && effectiveSpec !== OrangeInstaller.desktopGuard) {
                        log("· 这台电视的固件禁止安装桌面类应用，手动安装也走不通，改用守护模式")
                    } else {
                        // ① 先让电视上的桌面自己拉安装器：Android 7+ 只有这条路稳（content:// + 读取授权）。
                        done = installViaTransferChannel(active, effectivePlan)
                        if (!done) {
                            stageTracker.enter("把包放到电视上（等你在电视上点安装）")
                            val path = withContext(Dispatchers.IO) { OrangeInstaller.stageForManualInstall(active, effectivePlan) }
                            // 包已落到 /sdcard 且校验过：先试静默安装（pm install -r -g）。
                            // 固件禁了 pm 安装时这一步必然失败，直接跳过，省 15 秒并少一行误导日志。
                            val silent = if (pmInstallDisabled) false else withContext(Dispatchers.IO) { OrangeInstaller.silentInstallFromSdcard(active, effectivePlan, path) }
                            if (silent) {
                                done = true
                            } else {
                                val opened = withContext(Dispatchers.IO) { active.openInstaller(path) }
                                log("→ 安装包已放到电视的 $path")
                                if (opened) {
                                    log("→ 电视上已经弹出安装器了（老电视通道）：用遥控器点「安装」")
                                } else {
                                    log("→ 这台电视不让手机直接拉安装器：在电视上打开「文件管理」，或「多媒体中心 → 下载」，点 ${path.substringAfterLast('/')} 安装；找不到就打开当贝市场 →「安装包管理」")
                                }
                                waitingManualInstall = true
                                var waited = 0
                                while (waited < 60) {
                                    kotlinx.coroutines.delay(3000)
                                    waited++
                                    if (client == null) { log("· 连接断了，先不盯了；重连后再装一次就行"); break }
                                    val present = runCatching { effectivePlan.packageName in active.installedPackages() }.getOrDefault(false)
                                    if (present) { done = true; break }
                                    if (waited % 10 == 0) log("· 还在等你点安装（已等 ${waited * 3} 秒）")
                                }
                                if (!done) log("· 安装包已经在电视卡上：$path —— 重启电视后通常能在「文件管理 → 下载」看到它")
                                waitingManualInstall = false
                            }
                        }
                    }
                }
            }
            if (!done) {
                log("· 没等到安装完成。装好后到「安装/卸载橙龙桌面」点「默认桌面修复」")
            } else if (usedGuard || isGuardApk(effectivePlan)) {
                postInstallGuard(active, effectivePlan)
            } else {
                // 自动装成、手动兜底装成，都走同一套后续，不再分 TCL / 非 TCL。
                postInstall(active, effectiveSpec, effectivePlan)
            }
            // 新包装好、HOME 也切过去了：把旧包名的桌面收拾掉，免得电视上并排两个橙龙桌面、粉丝装错。
            // 旧包没有答题授权码，不用迁数据。删除前留三道闸：新包得真装着、HOME 得已经指向它、
            // 删完还得有能接 HOME 的（新包自己声明 HOME，或主页替身在），否则宁可留着也不能让电视没桌面。
            if (done) {
                val keep = effectivePlan.packageName
                val leftover = withContext(Dispatchers.IO) {
                    (AdbClient.DESKTOP_PACKAGES + AdbClient.LITE_PACKAGES)
                        .filter { it != keep && runCatching { active.isPackageInstalled(it) }.getOrDefault(false) }
                }
                if (leftover.isNotEmpty()) {
                    val keepInstalled = withContext(Dispatchers.IO) {
                        runCatching { active.isPackageInstalled(keep) }.getOrDefault(false)
                    }
                    val homeNow = withContext(Dispatchers.IO) {
                        runCatching { active.currentHomeComponent().substringBefore("/") }.getOrNull()
                    }
                    val guardVariant = withContext(Dispatchers.IO) {
                        runCatching { active.installedVersionInfo(keep).first?.contains("guard", true) == true }.getOrDefault(false)
                    }
                    val standinIn = withContext(Dispatchers.IO) {
                        runCatching { "com.ts.launcher" in active.installedPackages() }.getOrDefault(false)
                    }
                    // 守护版桌面本身不声明 HOME，靠主页替身接；没替身时删掉旧桌面，开机可能黑屏。
                    val homeStillCovered = !guardVariant || standinIn
                    if (!keepInstalled) {
                        log("· 电视上还装着旧包 ${leftover.joinToString("、")}：新包没确认装好，先不卸载")
                    } else if (homeNow != null && homeNow != keep && homeNow != "com.ts.launcher") {
                        log("· 电视上还装着旧包 ${leftover.joinToString("、")}：默认桌面还没切到新包（现在是 $homeNow），先不卸载")
                    } else if (!homeStillCovered) {
                        log("· 电视上还装着旧包 ${leftover.joinToString("、")}：这台装的是守护版、又没有主页替身，卸了旧桌面开机可能没桌面，先留着；要清就去「卸载橙龙桌面」")
                    } else {
                        for (pkg in leftover) {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { active.shell("pm uninstall $pkg", AdbClient.INSTALL_TIMEOUT_MS).trim() }.getOrDefault("")
                            }
                            if (result.contains("Success", true)) {
                                log("✓ 已卸载旧桌面包 $pkg（避免电视上两个橙龙桌面）")
                            } else {
                                log("· 旧桌面包 $pkg 没卸掉：${result.take(60).ifBlank { "电视没返回原因" }}；可在本页「卸载橙龙桌面」手动清")
                            }
                        }
                    }
                }
            }
        })
    }

    fun installSpecConnected(active: AdbClient, spec: SoftwareSpec) {
        val target = device ?: run {
            log("✗ 还没读到电视信息：先点「连接」重新识别一次再装 ${spec.name}")
            return
        }
        // 电视上已经装着 guard 版时，直接升级 guard，别再试标准版（Lite 版不受影响）。
        val effective = if (spec.variant == "standard" && guardMode) OrangeInstaller.desktopGuard else spec
        // 升级前预检：只读电视（装的是哪个包名、签名指纹），把「会丢配置」在动手前说清楚，不等到失败才说。
        scope.launch {
            val precheck = withContext(Dispatchers.IO) { runCatching { desktopUpgradePrecheck(active, effective) }.getOrDefault(emptyList()) }
            if (precheck.isNotEmpty()) precheck.forEach { log("· 升级前预检：$it") }
            showInstallConfirm(active, target, spec, effective, precheck)
        }
    }

    fun installSpec(spec: SoftwareSpec) {
        // 没连电视就自动连（有 IP 直连、没 IP 查找选择），连上后继续安装。
        ensureConnected { installSpecConnected(it, spec) }
    }

    suspend fun reconnect(): AdbClient {
        log("· 连接已经掉了，正在重连电视…")
        val fresh = withContext(Dispatchers.IO) { AdbClient.open(context, ip, onLog = ::log) }
        val info = withContext(Dispatchers.IO) { fresh.readDeviceInfo() }
        client = fresh
        device = info
        status = "已连接"
        log("✓ 重连成功，继续操作")
        refreshDefaultHome(fresh)
        // 重连成功后重新探测能力，并清掉死连接上误判进黑名单的通道。
        val probe = withContext(Dispatchers.IO) { runCatching { fresh.probeTransport() }.getOrDefault("传输探测失败") }
        log("· $probe")
        withContext(Dispatchers.IO) { runCatching { fresh.clearChannelBlacklist() } }
        log("· 已清掉这台电视的传输通道黑名单")
        return fresh
    }

    /** 装包时连接断了：自动重连一次再重试，避免「Broken pipe」把这次操作直接判死。 */
    suspend fun installResilient(active: AdbClient, plan: InstallPlan): String {
        val tcl = withContext(Dispatchers.IO) { runCatching { isTclDevice(active, device?.brand.orEmpty()) }.getOrDefault(false) }
        suspend fun once(target: AdbClient): String = if (tcl) {
            // TCL 的校验器就是它自己的安装器：装的时候先停用，装完恢复，否则会 VERIFICATION_FAILURE。
            withContext(Dispatchers.IO) {
                withTclInstallerSuppressed(target, true) { OrangeInstaller.install(target, plan).also { log(it) } }
            }
        } else {
            withContext(Dispatchers.IO) { OrangeInstaller.install(target, plan) }
        }
        return try {
            once(active)
        } catch (error: Exception) {
            if (!isConnectionError(error)) throw error
            val fresh = reconnect()
            once(fresh)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        pickingFile = false
        if (uri == null || client == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            try {
                val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("无法读取 APK") }
                val plan = OrangeInstaller.readLocalPlan(context, bytes, uri.lastPathSegment ?: "local.apk")
                OrangeInstaller.validate(plan, device ?: error("未连接电视"))?.let { throw AdbException(it) }
                confirm = Confirm("安装本地 APK", "将安装 ${plan.packageName} ${plan.versionName} 到电视。", suspend {
                    val active = client ?: throw AdbException("未连接")
                    var done = false
                    try {
                        log(installResilient(active, plan))
                        done = true
                    } catch (error: Exception) {
                        if (isConnectionError(error)) throw error
                        val reason = error.message.orEmpty()
                        log("✗ 自动安装没成功：${reason.ifBlank { error.javaClass.simpleName }}")
                        if (isFirmwareLauncherBlock(reason)) {
                            markLauncherBlocked()
                            log("✗ 这台电视的固件禁止安装第三方桌面应用，手动安装也走不通，改用守护模式")
                        } else {
                            val viaDesktop = installViaTransferChannel(active, plan)
                            if (viaDesktop) {
                                done = true
                            } else {
                            val path = withContext(Dispatchers.IO) { OrangeInstaller.stageForManualInstall(active, plan) }
                            // 包已落到 /sdcard 且校验过：先试静默安装。
                            val silent = withContext(Dispatchers.IO) { OrangeInstaller.silentInstallFromSdcard(active, plan, path) }
                            if (silent) {
                                done = true
                            } else {
                                val opened = withContext(Dispatchers.IO) { active.openInstaller(path) }
                                log("→ 安装包已放到电视的 $path")
                                if (opened) log("→ 电视上已经弹出安装器了（老电视通道）：用遥控器点「安装」")
                                else log("→ 这台电视不让手机直接拉安装器：在电视上打开「文件管理」，或「多媒体中心 → 下载」，点 ${path.substringAfterLast('/')} 安装；找不到就打开当贝市场 →「安装包管理」")
                                var waited = 0
                                while (waited < 60) {
                                    kotlinx.coroutines.delay(3000)
                                    waited++
                                    if (client == null) break
                                    if (runCatching { plan.packageName in active.installedPackages() }.getOrDefault(false)) {
                                        log("✓ ${plan.packageName} 已经在电视上装好了")
                                        done = true
                                        break
                                    }
                                }
                                if (!done) log("· 安装包已经在电视卡上：$path —— 重启电视后通常能在「文件管理 → 下载」看到它")
                            }
                            }
                        }
                    }
                    // 装成功就按包名走和主流程一样的后续（桌面/guard/输入法/答题解锁）。
                    if (done) postInstallLocal(active, plan)
                })
            } catch (error: Exception) { log("读取 APK 失败：${error.message}") }
            finally { busy = false }
        }
    }

    MaterialTheme(colorScheme = LightScheme) {
        Scaffold(
            containerColor = Background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            // 版本号固定在屏幕最底部：任何页面、任何滚动位置、截图都能看到，不再被内容挤走。
            bottomBar = {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 2.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val hasUpdate = updateFound != null
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .tvClickable(
                                shape = RoundedCornerShape(8.dp),
                                onClick = {
                                    if (hasUpdate) {
                                        showUpdateCard = true
                                    } else {
                                        scope.launch { checkUpdateNow() }
                                    }
                                },
                            )
                            .padding(horizontal = 8.dp, vertical = 1.dp),
                    ) {
                        Text(
                            // 下载时把标题换成当前通道，用户一眼能看到走的是哪条线；下完恢复版本号。
                            if (updateDownloading && updateChannel.isNotBlank()) "下载中 · $updateChannel"
                            else "橙龙桌面工具 V${BuildConfig.VERSION_NAME}",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                        )
                        when {
                            hasUpdate -> {
                                Spacer(Modifier.width(5.dp))
                                UpdateDot(updateDownloading, updateProgress, updateFile != null)
                            }
                            updateChecking -> {
                                Spacer(Modifier.width(5.dp))
                                CircularProgressIndicator(
                                    modifier = Modifier.size(9.dp),
                                    strokeWidth = 1.5.dp,
                                    color = Orange,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (page == Page.HOME) {
                Column(modifier = Modifier.fillMaxSize().padding(innerPadding).statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BrandHeader(logs, status, scope, { logs.clear() }, ::log, pageFocusRequester)
                    ConnectCard(ip, { it -> ip = it }, status, busy, ::connect, ::discover, scanning, history, found, client != null, ::disconnect, historyExpanded, { historyExpanded = !historyExpanded }, { ensureConnected { showRemote = true } }, homeStartFocus)
                    FeatureList { index ->
                        when (index) {
                            // ① 安装/卸载橙龙桌面：装、卸、一键修、Home 键替身，都在这个二级页
                            // 进页面一律不连接：只有点页面里的实际操作按钮才连（见各页 onClick）。
                            0 -> page = Page.DESKTOP
                            1 -> page = Page.SERIES
                            2 -> page = Page.LAUNCHERS
                            3 -> { pickingFile = true; picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }
                            4 -> page = Page.UNINSTALL
                            5 -> page = Page.ADB_GUIDE
                            6 -> page = Page.TOOLBOX
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp),
                    state = subListState,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // ADB 说明页只读不操作：不要日志框、不要连接状态条，标题也单独做。
                    if (page == Page.ADB_GUIDE) {
                        item { AdbGuideHeader(connected = client != null) }
                    } else {
                        // 和首页一个顺序：日志框在最上面，标题在框下面，再一行连接状态。
                        item { SubpageLogStrip(logs, busy, status = status, downloading = downloadJob != null, onCancel = { downloadJob?.cancel(); log("· 正在停止下载…") }, onClear = { logs.clear() }, onLog = ::log) }
                        item { SubpageTitle(when (page) { Page.DESKTOP -> "安装/卸载橙龙桌面"; Page.SERIES -> "安装橙龙系列软件"; Page.LAUNCHERS -> "电视原生系统管理"; Page.TOOLBOX -> "高级工具：控件点选 / 命令 / 权限 / 批量"; Page.ACCESSIBILITY -> "无障碍服务管理"; Page.UNINSTALL -> "电视应用卸载"; else -> "橙龙桌面工具" }) }
                        item { CompactConnectionStatus(connected = client != null, device = device, status = status) }
                    }
                    when (page) {
                        Page.SERIES -> {
                            if (onlineState == OnlineState.FAILED) {
                                item {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("在线清单没拉到：桌面和系列软件都装不了，检查网络后点重试（第一次装桌面必须先联网拉一次清单）", color = Color(0xFF9A5B24), fontSize = 12.sp, modifier = Modifier.weight(1f))
                                        Text("重试", color = Orange, fontSize = 12.sp, modifier = Modifier.tvClickable(shape = RoundedCornerShape(8.dp), onClick = ::retryOnlineCatalog).padding(horizontal = 10.dp, vertical = 8.dp))
                                    }
                                }
                            }
                            // 系列列表里额外给「G 版桌面」一行：给那些装的是 guard 包、要靠它自己更新的用户。
                            // 走的是和橙龙输入法同一条链路：在线包优先 → 校验 → 推送 → 拉起电视安装器。
                            (OrangeInstaller.catalog.drop(1).sortedBy { spec -> if (spec.packageName == "com.yunpan.appmanage") 0 else 1 } + OrangeInstaller.desktopGuard).forEach { spec ->
                                item {
                                    val ready = installed[spec.packageName] != null
                                    val online = onlineFor(spec)
                                    val onlineOnly = isOnlineOnly(spec)
                                    val loading = onlineOnly && (onlineState == OnlineState.IDLE || onlineState == OnlineState.LOADING)
                                    val failed = onlineOnly && onlineState == OnlineState.FAILED
                                    val extraLabel = when {
                                        spec.action == InstallAction.ENABLE_IME && ready -> "设默认"
                                        spec.action == InstallAction.GRANT_ALL && ready -> "放行权限"
                                        else -> null
                                    }
                                    val extra: (() -> Unit)? = when {
                                        spec.action == InstallAction.ENABLE_IME && ready -> ({ runAction { log(it.enableIme()) } })
                                        spec.action == InstallAction.GRANT_ALL && ready -> ({ runAction { grantAllPermissions(it, spec.packageName) } })
                                        else -> null
                                    }
                                    SoftwareRow(
                                        spec,
                                        installed[spec.packageName],
                                        installedCodes[spec.packageName],
                                        !busy && !loading,
                                        {
                                            if (failed) log("· 这台手机连不上更新服务器，检查网络后再试")
                                            else installSpec(spec)
                                        },
                                        { ensureConnected { c -> runActionOn(c) { it.launchPackage(spec.packageName) } } },
                                        extraLabel,
                                        extra,
                                        onlineVersion = online?.versionName,
                                        onlineCode = online?.versionCode ?: 0L,
                                        onlineOnly = onlineOnly,
                                        hint = when {
                                            spec === OrangeInstaller.desktopGuard -> {
                                                // S/G 通用包名 app.chenglong.tv，光看包名分不出装的是哪个：
                                                // versionName 带 -guard 才是 G 版（guardMode 由 isGuardVariant 判定）。
                                                val onTv = installed["app.chenglong.tv"] ?: installed["app.orchard.tv"]
                                                val state = if (onTv == null) "未安装"
                                                    else if (guardMode) "已安装G版 $onTv" else "已安装普通版 $onTv"
                                                (if (online != null) "在线 ${online.versionName.removeSuffix("-guard")}" else "在线清单没拉到") + " · 电视：" + state
                                            }
                                            loading -> "正在拉在线清单…"
                                            failed -> "连不上更新服务器，点「安装」会提示重试"
                                            else -> null
                                        },
                                    )
                                }
                            }
                        }
                        Page.UNINSTALL -> {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("‹ 返回首页", color = Color(0xFF0284C7), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.tvClickable { page = Page.HOME })
                                    Spacer(Modifier.weight(1f))
                                    Button(onClick = { ensureConnected { c -> scope.launch { scanUninstallApps(c) } } }, enabled = !uninstallBusy, modifier = Modifier.height(34.dp).tvFocusRing(RoundedCornerShape(10.dp)), shape = RoundedCornerShape(10.dp)) { Text(if (uninstallBusy) "扫描中…" else "重新扫描", fontSize = 12.sp) }
                                }
                            }
                            item { NoticeCard("按本机品牌/型号从内置档案查出预装应用的真实用途。勾选后点「卸载选中」删除（pm uninstall -k --user 0），不影响系统关键组件；随时可在「电视原生系统管理 → 恢复已卸载应用」装回。") }
                            val match = uninstallMatch
                            if (match == null) {
                                item { Text(if (uninstallBusy) "正在识别预装应用…" else "还没扫描。连上电视后点「重新扫描」。", color = Secondary, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) }
                            } else {
                                item { Text("机型档案：${match.profileId} · 共 ${match.apps.size} 个 · 已选 ${uninstallSelected.size}", color = Secondary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp)) }
                                item {
                                    Button(
                                        onClick = { scope.launch { uninstallSelectedApps() } },
                                        enabled = !uninstallBusy && uninstallSelected.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth().height(42.dp).tvFocusRing(RoundedCornerShape(10.dp)),
                                        shape = RoundedCornerShape(10.dp),
                                    ) { Text(if (uninstallBusy) "处理中…" else "卸载选中（${uninstallSelected.size}）", fontSize = 14.sp) }
                                }
                                val groups = listOf(0 to "建议删除", 1 to "锁定（不建议删）", 2 to "保护（系统关键）")
                                groups.forEach { (level, title) ->
                                    val items = match.apps.filter { it.level == level }
                                    if (items.isEmpty()) return@forEach
                                    item { Text("$title（${items.size}）", color = Color(0xFF657181), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 6.dp)) }
                                    items.forEach { app ->
                                        item {
                                            Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).tvClickable(enabled = level == 0) {
                                                uninstallSelected = if (app.packageName in uninstallSelected) uninstallSelected - app.packageName else uninstallSelected + app.packageName
                                            }) {
                                                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    androidx.compose.material3.Checkbox(checked = app.packageName in uninstallSelected, onCheckedChange = null, enabled = level == 0)
                                                    Column(Modifier.weight(1f)) {
                                                        Text(app.label.ifBlank { app.packageName }, fontSize = 14.sp, color = Title, fontWeight = FontWeight.Medium)
                                                        Text(app.packageName, fontSize = 10.sp, color = Secondary)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Page.LAUNCHERS -> {
                            // 主卡：无障碍服务管理（首项入口）+ 紧急复原，按设计稿放在同一张卡里，按钮左右排开。
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(Color(0xFFEAF6FF)),
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("无障碍服务管理", color = Color(0xFF12607F), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "查看电视已启用的服务，逐项开启或关闭并回读真实状态。只改你点的那一项，其他服务和默认桌面都不动。",
                                            color = Color(0xFF24718C),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                        )
                                        Row(
                                            Modifier.fillMaxWidth().padding(top = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Button(
                                                enabled = !busy,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f).tvFocusRing(RoundedCornerShape(12.dp)),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                                onClick = { page = Page.ACCESSIBILITY },
                                            ) { Text("打开服务列表", fontSize = 14.sp, maxLines = 1) }
                                            OutlinedButton(
                                                enabled = !busy,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.width(146.dp).tvFocusRing(RoundedCornerShape(12.dp)),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                                                onClick = {
                                                    ensureConnected {
                                                        confirm = Confirm(
                                                            "遥控失灵？紧急复原",
                                                            "桌面可能崩了，无障碍服务把遥控按键吞掉了。执行：移除 app.orchard.tv / app.chenglong.tv 的无障碍和通知监听、关掉无障碍总开关、强制停 + 禁用桌面（不卸载，保留别人已启用的无障碍服务）。做完遥控按键立即恢复。",
                                                            suspend {
                                                                val active = client ?: throw AdbException("未连接")
                                                                emergencyRestoreRemote(active)
                                                            },
                                                        )
                                                    }
                                                },
                                            ) { Text("紧急复原", fontSize = 14.sp, maxLines = 1) }
                                        }
                                    }
                                }
                            }
                            item { NoticeCard("清理预装只停用不卸载，随时可以恢复。关机/待机/屏保相关的包会被自动跳过，不会再出现关机没反应。") }
                            // 电视工具：两列紧凑排布，白底细边，和设计稿一致。
                            item {
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("电视工具", color = Color(0xFF657181), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
                                    val canAct = !busy
                                    val tools: List<Pair<String, () -> Unit>> = listOf(
                                        "清理预装" to ({ ensureConnected { scanForPreloads(it) } }),
                                        "去广告（开机/待机/推送）" to ({ ensureConnected { scanAds() } }),
                                        "私有 DNS 去广告" to ({
                                            ensureConnected { active ->
                                                confirm = Confirm(
                                                    "私有 DNS 去广告",
                                                    "把电视的私有 DNS 指到 " + DnsGuard.HOST + "。开机广告、桌面推荐位、推送都要解析自家域名，解析不到就拉不下来，这是唯一不用停用系统组件就能压开机广告的办法。先测电视能不能连上这台 DNS：连不上、或者设完域名解析不通，会自动还原。不改电视上任何应用，关掉就完全恢复。",
                                                    suspend {
                                                        val state = DnsGuard.status(active)
                                                        if (state.on) DnsGuard.disable(active, ::log) else DnsGuard.enable(active, ::log)
                                                        Unit
                                                    },
                                                )
                                            }
                                        }),
                                        "系统优化（动画/缓存）" to ({ showSystemTune = true }),
                                        "重新启用清理项" to ({ ensureConnected { reenableCleanupPackages() } }),
                                        "传输通道体检" to ({ ensureConnected { c -> runExportActionOn(c, "传输通道体检", "传输通道体检") { collectTransportHealth(it) } } }),
                                        "还原原厂桌面" to (
                                            {
                                                ensureConnected {
                                                    confirm = Confirm("还原原厂桌面", "把这台电视的原厂桌面启用起来并设为默认桌面，防止黑屏。只动原厂桌面，不碰橙龙桌面。确认还原？", suspend {
                                                        val active = client!!
                                                        val original = findOriginalHome(active)
                                                            ?: throw AdbException("这台电视没有可用的原厂桌面，无法还原。请把橙龙桌面重新设为默认桌面")
                                                        active.setPackageEnabled(original.substringBefore('/'), true)
                                                        active.restoreHome(original)
                                                        withContext(Dispatchers.IO) { runCatching { restoreTclBootLaunch(active, original) } }
                                                        currentHome = active.currentHomeComponent()
                                                        log("✓ 原厂桌面已还原：$original")
                                                        log("· 当前 HOME：$currentHome")
                                                    })
                                                }
                                            }
                                        ),
                                        "打开工厂模式" to ({ ensureConnected { c -> runActionOn(c) { active -> FactoryMenu.open(active, ::log) } } }),
                                        // 原首页「恢复电视原生系统」并到这里：预装全启用、桌面设回原厂、卸载橙龙桌面。
                                        "恢复电视原生系统" to ({ restoreOriginalSystem() })
                                    )
                                    tools.chunked(2).forEach { rowTools ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            rowTools.forEach { (label, action) ->
                                                // 所有电视工具都要先连上电视才能点：以前工厂模式特判成只判 !busy，
                                                // 没连接时按钮还是亮的，点了只回一句「请先连接电视」。
                                                val enabled = canAct
                                                ToolGridItem(label, enabled, Modifier.weight(1f), action)
                                            }
                                            if (rowTools.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            // 按主页键 实测还是回原厂桌面时（固件写死自家桌面），给用户两个明确选择。
                            vendorHomeOffer?.let { vendorPkg ->
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(Color(0xFFFFF7ED)),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("按主页键 会先闪一下原厂桌面", color = Color(0xFF9A3412), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "这台电视把原厂桌面写死在固件里（$vendorPkg），设了默认桌面也照样先拉起它，所以会先闪 0.4–2 秒。把原厂桌面停用（随时可还原）后，按主页键 立刻回到橙龙桌面。",
                                                color = Color(0xFF7C2D12), fontSize = 12.sp, lineHeight = 18.sp,
                                            )
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                ActionChip("把原厂桌面停用（可还原）", Color(0xFFEA6A0F), Color(0xFFFFF3E8), !busy) { ensureConnected {
                                                    confirm = Confirm(
                                                        "把原厂桌面停用（可还原）",
                                                        "将停用原厂桌面 $vendorPkg：\n· 停用后按主页键 立刻回到橙龙桌面，不再闪原厂桌面\n· 随时可还原：这个页面上的「还原原厂桌面」一键还原，或一条 pm enable $vendorPkg\n· 停用后如果桌面出问题，adb 仍然能连，一条 pm enable 就能还原\n\n确认停用？",
                                                        suspend {
                                                            val active = client!!
                                                            vendorHomeOffer = null
                                                            val msg = HomeTakeover.disableVendorHome(active, vendorPkg)
                                                            if (msg.startsWith("已停用")) {
                                                                HomeTakeover.rememberDisabled(context, vendorPkg)
                                                                log("✓ $msg")
                                                                val homePkg = actualDesktopPackage(active)
                                                                launchOrchardHome(active, homePkg)
                                                                val back = HomeTakeover.verifyHome(active, homePkg)
                                                                log(if (back) "✓ 按主页键 实测：已经回到橙龙桌面，不再闪原厂桌面" else "· 按主页键 实测还没回到橙龙桌面（电视可能还在忙，稍后再按一次）")
                                                            } else {
                                                                log("✗ $msg")
                                                            }
                                                        },
                                                    )
                                                } }
                                                ActionChip("先算了", Color(0xFF4B5563), Color(0xFFF3F4F6), true) {
                                                    vendorHomeOffer = null
                                                    log("· 已跳过：按主页键 会先闪 0.4–2 秒原厂桌面，其他功能不受影响")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            launchers.forEach { pkg ->
                                item {
                                    // 故意不提供「禁用」：停用原厂桌面是唯一能把电视变成开机无桌面的操作，
                                    // 装了 guard 版（没有 HOME 身份）的机器再点一下就卡启动页。只保留「启用」用来救。
                                    RemoteLauncherRow(
                                        pkg,
                                        !busy,
                                        { confirm = Confirm("启用原生桌面", "将重新启用 $pkg，电视会恢复成原来的桌面。", suspend { client!!.setPackageEnabled(pkg, true); log("已启用 $pkg") }) },
                                    )
                                }
                            }
                            // 高级工具：完整展示，不再被底部裁切。
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(Color(0xFFEAF6FF)),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text("高级工具", color = Color(0xFF12607F), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                        Text("控件点选 / 命令 / 权限 / 批量", color = Color(0xFF24718C), fontSize = 12.sp)
                                        Text("遥控点不动时按控件点选；也可进入命令中心、应用权限、进程工具。", color = Color(0xFF24718C), fontSize = 11.sp, lineHeight = 17.sp)
                                        OutlinedButton(
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.padding(top = 4.dp).tvFocusRing(RoundedCornerShape(12.dp)),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                                            onClick = { page = Page.TOOLBOX },
                                        ) { Text("打开高级工具", color = Color(0xFF24718C), fontSize = 13.sp) }
                                    }
                                }
                            }
                        }
                        Page.DESKTOP -> {
                            // 结论卡：先说结论。组件串、包名这些术语全部收进下面的「详情」。
                            item {
                                val desktopSpec = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21)
                                val cmpSpec = if (desktopSpec.variant == "standard" && guardMode) OrangeInstaller.desktopGuard else desktopSpec
                                val tvPkg = AdbClient.DESKTOP_PACKAGES.firstOrNull { installed[it] != null } ?: desktopSpec.packageName
                                val tvVersion = installed[tvPkg]
                                val onlineInfo = onlineFor(cmpSpec)
                                val (bestNameText, _) = bestLabel(cmpSpec)
                                val homeIsOurs = AdbClient.DESKTOP_PACKAGES.any { currentHome.startsWith("$it/") }
                                val installedOnTv = tvVersion != null
                                val titleText = if (installedOnTv) "橙龙桌面 " + tvVersion.removeSuffix("-guard") else "橙龙桌面"
                                val badgeText = when {
                                    !installedOnTv -> "未安装"
                                    homeIsOurs -> "已生效"
                                    else -> "未生效"
                                }
                                val badgeColor = when {
                                    !installedOnTv -> Color(0xFF9CA3AF)
                                    homeIsOurs -> Color(0xFF16A34A)
                                    else -> Color(0xFFEA6A0F)
                                }
                                val homeLine = when {
                                    client == null -> "还没连接电视"
                                    homeIsOurs -> "默认桌面：橙龙桌面"
                                    currentHome.isBlank() -> "读不到当前默认桌面，点「修 主页键」重读一次"
                                    else -> "默认桌面还是${launcherNameOf(currentHome)}（按主页键 会回去）"
                                }
                                // 只有真的有限制时才在顶上给一条提示，平常一条都不显示。
                                val warn = when {
                                    client == null -> null
                                    desktopSpec.packageName.endsWith(".lite") ->
                                        "这台电视是 ${device?.androidVersion ?: "Android 4.x"}，只能装 Lite 版，功能少一半"
                                    onlineInfo == null && bestNameText.isBlank() && onlineState != OnlineState.LOADING ->
                                        "在线清单没拉到：先看手机网络，留在这页会自动重试"
                                    else -> null
                                }
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (warn != null) {
                                        Text(
                                            warn,
                                            color = Color(0xFFB45309), fontSize = 12.sp,
                                            modifier = Modifier.fillMaxWidth()
                                                .background(Color(0xFFFFF7ED), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                        )
                                    }
                                    Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(titleText, color = Title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    badgeText, color = Color.White, fontSize = 11.sp,
                                                    modifier = Modifier
                                                        .background(badgeColor, RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                            Text(
                                                homeLine,
                                                color = if (homeIsOurs) Color(0xFF16A34A) else Color(0xFF4B5563),
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                }
                            }
                            // 主操作：一个主按钮 + 一个「修 主页键」，其余都收进「更多」。
                            item {
                                val desktopSpec = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21)
                                val labelSpec = if (desktopSpec.variant == "standard" && guardMode) OrangeInstaller.desktopGuard else desktopSpec
                                val tvPkg = AdbClient.DESKTOP_PACKAGES.firstOrNull { installed[it] != null } ?: labelSpec.packageName
                                val tvVersion = installed[tvPkg]
                                val verCmp = if (tvVersion == null) -1 else compareInstalled(tvVersion, installedCodes[tvPkg], labelSpec)
                                val (bestNameText, _) = bestLabel(labelSpec)
                                val installLabel = when {
                                    client == null -> "连接后再安装"
                                    tvVersion == null -> "安装橙龙桌面"
                                    verCmp < 0 -> "更新到 $bestNameText"
                                    verCmp > 0 -> "电视上版本更新"
                                    else -> "重新安装"
                                }
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        // 按钮不静默失效：能点就点，点不了也说一句为什么。
                                        GridActionButton(
                                            text = installLabel,
                                            filled = true, danger = false,
                                            enabled = !busy,
                                            onClick = {
                                                when {
                                                    tvVersion != null && verCmp > 0 ->
                                                        log("· 电视上已经是 $tvVersion（${labelSpec.name}），比在线版本新，不用更新")
                                                    else -> installSpec(desktopSpec)
                                                }
                                            },
                                            modifier = Modifier.weight(2f),
                                        )
                                        GridActionButton(
                                            text = "修 主页键",
                                            filled = false, danger = false,
                                            enabled = !busy,
                                            onClick = { ensureConnected { fixDefaultHome() } },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        GridActionButton(
                                            text = if (desktopMore) "收起更多" else "更多",
                                            filled = false, danger = false, enabled = true,
                                            onClick = { desktopMore = !desktopMore },
                                            modifier = Modifier.weight(1f),
                                        )
                                        GridActionButton(
                                            text = if (desktopDetail) "收起详情" else "详情",
                                            filled = false, danger = false, enabled = true,
                                            onClick = {
                                                desktopDetail = !desktopDetail
                                                if (desktopDetail) loadGuardDetail()
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (desktopMore) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            GridActionButton(
                                                text = "卸载橙龙桌面",
                                                filled = false, danger = true,
                                                enabled = client != null && !busy &&
                                                    (installed["app.chenglong.tv"] != null || installed["app.orchard.tv"] != null),
                                                onClick = ::uninstallOrchard,
                                                modifier = Modifier.weight(1f),
                                            )
                                            GridActionButton(
                                                text = "主页替身管理",
                                                filled = false, danger = false,
                                                enabled = !busy,
                                                onClick = { ensureConnected { showStandinDialog = true; refreshStandinState() } },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            GridActionButton(
                                                text = "电视诊断日志",
                                                filled = false, danger = false,
                                                enabled = true,
                                                onClick = { showDiagnoseDialog = true },
                                                modifier = Modifier.weight(1f),
                                            )
                                            GridActionButton(
                                                text = "传输体检",
                                                filled = false, danger = false,
                                                enabled = !busy,
                                                onClick = { ensureConnected { c -> runExportActionOn(c, "传输通道体检", "传输通道体检") { collectTransportHealth(it) } } },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                            // 详情：默认收起。组件串、包名、守护三态都在这里，不进结论卡。
                            if (desktopDetail) {
                                item {
                                    val desktopSpec = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21)
                                    val cmpSpec = if (desktopSpec.variant == "standard" && guardMode) OrangeInstaller.desktopGuard else desktopSpec
                                    val tvPkg = AdbClient.DESKTOP_PACKAGES.firstOrNull { installed[it] != null } ?: desktopSpec.packageName
                                    val tvVersion = installed[tvPkg]
                                    val onlineInfo = onlineFor(cmpSpec)
                                    val (bestNameText, bestIsOnline) = bestLabel(cmpSpec)
                                    val sourceText = if (bestIsOnline || cmpSpec.onlineOnly) "在线" else "内置"
                                    Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text("详情", color = Secondary, fontSize = 12.sp)
                                            DetailRow("当前桌面", currentHome.ifBlank { if (client == null) "还没连电视" else "读不到" })
                                            DetailRow("电视上的包名", if (tvVersion == null) "未安装" else tvPkg)
                                            DetailRow("电视上的版本", tvVersion ?: "—")
                                            DetailRow(
                                                "线上最新",
                                                when {
                                                    onlineInfo != null -> "${onlineInfo.versionName}（${onlineInfo.versionCode}）"
                                                    bestNameText.isNotBlank() -> bestNameText
                                                    onlineState == OnlineState.LOADING -> "正在拉清单…"
                                                    else -> "没拉到"
                                                },
                                            )
                                            DetailRow("安装包来源", sourceText)
                                            DetailRow(
                                                "无障碍守护",
                                                when {
                                                    detailLoading -> "读取中…"
                                                    detailAcc.isBlank() -> "—"
                                                    else -> detailAcc
                                                },
                                            )
                                            DetailRow(
                                                "通知监听",
                                                when {
                                                    detailLoading -> "读取中…"
                                                    detailNotif.isBlank() -> "—"
                                                    else -> detailNotif
                                                },
                                            )
                                            DetailRow(
                                                "使用记录守护",
                                                when {
                                                    detailLoading -> "读取中…"
                                                    detailUsage.isBlank() -> "—"
                                                    else -> detailUsage
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Page.TOOLBOX -> {
                            item {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("‹ 返回电视原生系统管理", color = Color(0xFF0284C7), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.tvClickable(shape = RoundedCornerShape(9.dp)) { page = Page.LAUNCHERS })
                                }
                            }
                            item {
                                ToolboxPage(
                                    context = context,
                                    client = client,
                                    log = ::log,
                                    scope = scope,
                                )
                            }
                        }
                        Page.ACCESSIBILITY -> {
                            item {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("‹ 返回电视原生系统管理", color = Color(0xFF0284C7), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.tvClickable(shape = RoundedCornerShape(9.dp)) { page = Page.LAUNCHERS })
                                }
                            }
                            item {
                                AccessibilityPage(
                                    client = client,
                                    log = ::log,
                                    scope = scope,
                                )
                            }
                        }
                        Page.ADB_GUIDE -> {
                            val filtered = searchGuides(guideQuery, guideCategory)
                            val activeGuide = filtered.firstOrNull { it.brand == guideBrand }
                                ?: filtered.firstOrNull()
                                ?: guideFor(device?.brand.orEmpty(), device?.model.orEmpty())
                            // 一张卡装完：搜索 + 品类 + 品牌，选完直接滚到下面步骤。
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(Color.White),
                                    shape = RoundedCornerShape(16.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEEF0F3)),
                                    elevation = CardDefaults.cardElevation(0.dp),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(
                                            value = guideQuery,
                                            onValueChange = { guideQuery = it },
                                            placeholder = { Text("搜品牌 / 型号 / 关键词", fontSize = 13.sp) },
                                            singleLine = true,
                                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val cats = listOf<GuideCategory?>(null) + GuideCategory.values().toList()
                                            cats.forEach { cat ->
                                                val selected = guideCategory == cat
                                                Surface(
                                                    color = if (selected) Orange else Color(0xFFF3F4F6),
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.tvClickable(shape = RoundedCornerShape(14.dp)) { guideCategory = cat },
                                                ) {
                                                    Text(
                                                        cat?.label ?: "全部",
                                                        color = if (selected) Color.White else Title,
                                                        fontSize = 12.sp,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Box(Modifier.fillMaxWidth().height(0.7.dp).background(Color(0xFFF1F2F4)))
                                        Text("选你的电视品牌（共 ${filtered.size} 条）", color = Muted, fontSize = 12.sp)
                                        if (filtered.isEmpty()) {
                                            Text("没搜到，换个词试试：可以搜品牌、型号，也可以搜「工厂」「开发者」。", color = Secondary, fontSize = 12.sp)
                                        } else {
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                filtered.forEach { g ->
                                                    val selected = g.brand == activeGuide.brand
                                                    Surface(
                                                        color = if (selected) Orange else Color(0xFFF6F7F9),
                                                        shape = RoundedCornerShape(14.dp),
                                                        modifier = Modifier.tvClickable(shape = RoundedCornerShape(14.dp)) {
                                                            guideBrand = g.brand
                                                            scope.launch {
                                                                runCatching { subListState.animateScrollToItem(GUIDE_STEPS_ITEM) }
                                                            }
                                                        },
                                                    ) {
                                                        Text(g.brand, color = if (selected) Color.White else Title, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(Color.White),
                                    shape = RoundedCornerShape(16.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEEF0F3)),
                                    elevation = CardDefaults.cardElevation(0.dp),
                                    modifier = Modifier.combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            val text = buildString {
                                                appendLine("【${activeGuide.brand} 打开 ADB】")
                                                activeGuide.steps.forEachIndexed { i, st -> appendLine("${i + 1}. $st") }
                                                appendLine()
                                                if (activeGuide.note.isNotBlank()) { appendLine("注意：${activeGuide.note}"); appendLine() }
                                                if (activeGuide.mouseHint.isNotBlank()) { appendLine("鼠标提示：${activeGuide.mouseHint}"); appendLine() }
                                                append("打开后回到橙龙桌面工具，输入电视 IP 点连接；电视上若弹「允许 USB 调试」，用遥控器点允许。安卓 11 以上建议改用「配对」。")
                                            }
                                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("adb-guide", text))
                                            Toast.makeText(context, "步骤已复制", Toast.LENGTH_SHORT).show()
                                        },
                                    ),
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("${activeGuide.brand} 打开 ADB", color = Color(0xFF0F1620), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            Text(activeGuide.category.label, color = Orange, fontSize = 11.sp)
                                        }
                                        activeGuide.steps.forEachIndexed { index, step ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                                Surface(Modifier.size(20.dp), shape = RoundedCornerShape(10.dp), color = Orange.copy(alpha = 0.14f)) {
                                                    Box(contentAlignment = Alignment.Center) { Text("${index + 1}", color = Orange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                                }
                                                Text(step, color = Color(0xFF232A33), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
                                            }
                                        }
                                        if (activeGuide.note.isNotBlank()) Text(activeGuide.note, color = Secondary, fontSize = 12.sp)
                                        if (activeGuide.mouseHint.isNotBlank()) {
                                            Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(10.dp)) {
                                                Text("🖱 ${activeGuide.mouseHint}", color = Color(0xFF1D4ED8), fontSize = 12.sp, modifier = Modifier.padding(9.dp))
                                            }
                                        }
                                        Text("长按这张卡可复制全部步骤", color = Muted, fontSize = 11.sp)
                                    }
                                }
                            }
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(Color(0xFFF0FDF4)),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.tvClickable(shape = RoundedCornerShape(16.dp)) { showTroubleshoot = true },
                                ) {
                                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("打开 ADB 了还是连不上？", color = Color(0xFF166534), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text("${adbTroubleshoot.size} 条排查清单：弹窗没点、开了没生效、Wi-Fi 隔离、端口变了…（要在同一 Wi-Fi）", color = Color(0xFF166534), fontSize = 12.sp)
                                        }
                                        Text("进去看 ›", color = Color(0xFF166534), fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        Page.HOME -> Unit
                    }
                }
            }
        }
    }

    if (showTroubleshoot) {
        AlertDialog(
            onDismissRequest = { showTroubleshoot = false },
            title = { Text("连不上排查清单") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(adbTroubleshoot) { row ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(row.title, color = Title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(row.detail, color = Secondary, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showTroubleshoot = false }) { Text("知道了") } },
            dismissButton = {
                OutlinedButton(onClick = {
                    val text = adbTroubleshoot.joinToString("\n\n") { "【${it.title}】\n${it.detail}" }
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("adb-troubleshoot", text))
                    Toast.makeText(context, "排查清单已复制", Toast.LENGTH_SHORT).show()
                }) { Text("复制全部") }
            },
        )
    }

    if (showRemote) {
        // 遥控面板：直接往电视注入按键（推 dex 用 app_process 跑），不走 adb shell input。
        val keys = listOf(
            "返回" to 4, "主页" to 3,
            "上" to 19, "下" to 20, "左" to 21, "右" to 22,
            "确定" to 23,
            "音量+" to 24, "音量-" to 25, "电源" to 26,
        )
        Dialog(onDismissRequest = { showRemote = false }) {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(Color.White)) {
                Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("电视遥控", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Title)
                    Text("点一下等于按电视遥控器对应键", fontSize = 11.sp, color = Secondary)
                    keys.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (label, code) ->
                                Button(
                                    onClick = {
                                        val result = client?.remoteKey(code) ?: ""
                                        log(if (result == "OK") "· 遥控：$label" else "✗ 遥控 $label 失败${if (result.isNotBlank()) "（$result）" else ""}")
                                    },
                                    modifier = Modifier.width(76.dp).height(44.dp).tvFocusRing(RoundedCornerShape(10.dp)),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFF3EA), contentColor = Orange),
                                ) { Text(label, fontSize = 13.sp) }
                            }
                        }
                    }
                    OutlinedButton(onClick = { showRemote = false }) { Text("关闭") }
                }
            }
        }
    }

    if (showPairing) {
        AlertDialog(
            onDismissRequest = { showPairing = false },
            title = { Text("配对无线调试") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(pairingAddress, { pairingAddress = it }, label = { Text("IP:配对端口") }, singleLine = true)
                    OutlinedTextField(pairingCode, { pairingCode = it.filter(Char::isDigit).take(6) }, label = { Text("6 位配对码") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Text(
                        "Android 14 的电视（TCL MT9655、小米 MFTR0/MFFU0、极米 RS20）这一步很可能配不上，是系统协议对不上。" +
                            "配不上就改用双公头 USB 线把电视和电脑接上，电视弹窗点允许，再 adb tcpip 5555，之后按 IP:5555 连。",
                        color = Secondary,
                        fontSize = 11.sp,
                    )
                }
            },
            confirmButton = {
                Button(enabled = !busy && pairingAddress.isNotBlank() && pairingCode.length == 6, onClick = {
                    showPairing = false
                    scope.launch {
                        busy = true
                        val (pairHost, pairPort) = splitAddress(pairingAddress)
                        var paired = false
                        try {
                            withContext(Dispatchers.IO) { AdbPairingClient(context, pairHost, pairPort, ::log).pair(pairingCode) }
                            paired = true
                            log("✓ 配对成功：电视已经记住这台手机")
                            log("· 正在找电视的无线调试连接端口")
                        } catch (error: Exception) {
                            log("配对失败：${error.message ?: error.javaClass.simpleName}")
                            log("· Android 14 的电视配对常见就是失败（协议对不上）：改用双公头 USB 线连电视和电脑，电视弹窗点允许，再 adb tcpip 5555 后按 IP:5555 连")
                        } finally { busy = false }
                        if (paired) {
                            val address = findTlsConnectAddress(pairHost)
                            if (address == null) {
                                log("· 没收到电视的连接广播，点「自动查找」手动选一台连上")
                            } else {
                                log("· 找到连接端口：$address")
                                connect(address, tlsMode = true)
                            }
                        }
                    }
                }) { Text("开始配对") }
            },
            dismissButton = { OutlinedButton(onClick = { showPairing = false }) { Text("取消") } },
        )
    }

    if (showDevicePicker) {
        DevicePickerDialog(found, onSelect = { address -> showDevicePicker = false; connect(address) }, onDismiss = { showDevicePicker = false })
    }

    cleanupCandidate?.let { match ->
        AlertDialog(
            onDismissRequest = { cleanupCandidate = null; cleanupShowAll = false },
            title = { Text("清理无用预装") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val guidance = match.candidates.map { it to cleanupGuidance(it, cleanupHomes) }
                    val recommendedCount = guidance.count { it.second.category == CleanupCategory.RECOMMENDED }
                    val cautionCount = guidance.count { it.second.category == CleanupCategory.CAUTION }
                    val protectedCount = guidance.count { it.second.category == CleanupCategory.PROTECTED }
                    Text("识别为 ${match.tv}，共 ${match.candidates.size} 项。请逐项勾选；默认不勾。只停用，不卸载，随时可恢复。", color = Secondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("建议停用 $recommendedCount", color = Color(0xFF16803C), fontSize = 11.sp)
                        Text("谨慎选择 $cautionCount", color = Color(0xFFB45309), fontSize = 11.sp)
                        Text("系统保护 $protectedCount", color = Color(0xFF6B7280), fontSize = 11.sp)
                    }
                    Text("绿色通常是广告/推广组件；橙色可能影响厂商功能；灰色不能停用。", color = Secondary, fontSize = 11.sp)
                    val visible = if (cleanupShowAll) guidance else guidance.take(12)
                    LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(visible) { (item, info) ->
                            val protected = info.category == CleanupCategory.PROTECTED
                            Row(
                                Modifier.fillMaxWidth().then(
                                    if (!protected) Modifier.tvClickable {
                                        cleanupSelected = if (item.packageName in cleanupSelected) cleanupSelected - item.packageName else cleanupSelected + item.packageName
                                    } else Modifier,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = item.packageName in cleanupSelected,
                                    enabled = !protected,
                                    onCheckedChange = { on ->
                                        cleanupSelected = if (on) cleanupSelected + item.packageName else cleanupSelected - item.packageName
                                    },
                                )
                                val appLabel = AppLibrary.nameOf(item.packageName)
                                Column(Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(appLabel ?: item.packageName, color = if (protected) Color(0xFF9CA3AF) else Title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text(info.label, color = when (info.category) {
                                            CleanupCategory.RECOMMENDED -> Color(0xFF16803C)
                                            CleanupCategory.CAUTION -> Color(0xFFB45309)
                                            CleanupCategory.PROTECTED -> Color(0xFF6B7280)
                                        }, fontSize = 10.sp, maxLines = 1)
                                    }
                                    Text(
                                        if (appLabel != null) "${item.packageName} · ${info.detail}" else info.detail,
                                        color = if (protected) Color(0xFF9A5B24) else Secondary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (match.candidates.size > 12) Text(if (cleanupShowAll) "收起" else "展开全部 ${match.candidates.size} 项", color = Orange, modifier = Modifier.tvClickable { cleanupShowAll = !cleanupShowAll }.padding(vertical = 4.dp))
                }
            },
            confirmButton = { Button(onClick = { confirmCleanup(match, cleanupSelected); cleanupCandidate = null }, enabled = cleanupSelected.isNotEmpty()) { Text("停用勾选的 ${cleanupSelected.size} 项") } },
            dismissButton = { OutlinedButton(onClick = { cleanupCandidate = null; cleanupShowAll = false; cleanupSelected = emptySet() }) { Text("取消") } },
        )
    }

    if (showStandinDialog) {
        AlertDialog(
            onDismissRequest = { showStandinDialog = false },
            title = { Text("主页替身管理") },
            text = {
                if (standinInstalled) {
                    Text("替身已安装（当前 HOME：${currentHome.ifBlank { "未知" }}）。可以验证它是不是默认桌面，或者移除它把桌面设回橙龙桌面。")
                } else if (pureGuardOnly()) {
                    Text(if (homeWhitelist()) "这台固件有桌面白名单，替身会被系统拦截，装不上。Home 键只能靠守护模式顶回橙龙桌面。"
                    else "这台电视的固件禁止安装第三方桌面类应用（包括主页替身），装不上。Home 键只能靠守护模式顶回橙龙桌面。")
                } else {
                    Text("电视上还没装 Home 键替身。\n作用：让 Home 键直接回橙龙桌面，不再闪原厂桌面。\n局限：不改变系统层面真正的桌面，开机时个别 ROM 仍可能先拉起原厂桌面。\n风险：替身包名 com.ts.launcher 是小米系经验值，换 ROM 可能不被认；目标桌面被卸载时按 Home 会黑屏。")
                }
            },
            confirmButton = {
                if (standinInstalled) {
                    Button(onClick = { showStandinDialog = false; runAction { verifyStandin(it) } }) { Text("验证替身") }
                } else if (pureGuardOnly()) {
                    Button(onClick = { showStandinDialog = false }, enabled = false) { Text(if (homeWhitelist()) "白名单拦截，装不上" else "固件禁止，装不上") }
                } else {
                    Button(onClick = { showStandinDialog = false; installHomeKeyStandin() }) { Text("安装替身") }
                }
            },
            dismissButton = {
                if (standinInstalled) {
                    OutlinedButton(onClick = { showStandinDialog = false; removeHomeKeyStandin() }) { Text("移除替身并还原") }
                } else {
                    OutlinedButton(onClick = { showStandinDialog = false }) { Text("取消") }
                }
            },
        )
    }

    if (showDiagnoseDialog) {
        AlertDialog(
            onDismissRequest = { showDiagnoseDialog = false },
            title = { Text("电视诊断日志") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showDiagnoseDialog = false; ensureConnected { c -> runExportActionOn(c, "设备诊断包", "采集设备诊断包") { collectTvLog(it) } } }, modifier = Modifier.fillMaxWidth()) { Text("设备诊断包") }
                    Text("一次采完设备身份、默认/候选桌面、守护状态、前台与按键日志、崩溃文件；慢的电视要等 1-2 分钟。", color = Secondary, fontSize = 11.sp)
                    OutlinedButton(
                        onClick = {
                            if (fgRecording) { showDiagnoseDialog = false; stopForegroundRecording() }
                            else { showDiagnoseDialog = false; startForegroundRecording() }
                        },
                        enabled = client != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (fgRecording) "停止并导出前台记录" else "开始记录前台（复现主页键问题）") }
                    OutlinedButton(onClick = { showDiagnoseDialog = false; ensureConnected { c -> runExportActionOn(c, "启动诊断", "启动诊断") { collectLaunchDiagnosis(it) } } }, modifier = Modifier.fillMaxWidth()) { Text("启动诊断") }
                    OutlinedButton(onClick = { showDiagnoseDialog = false; ensureConnected { c -> runExportActionOn(c, "自启自查", "自启自查") { collectAutoStartReport(it) } } }, modifier = Modifier.fillMaxWidth()) { Text("自启自查（自启被电视拦了吗）") }
                    OutlinedButton(onClick = { showDiagnoseDialog = false; ensureConnected { c -> runExportActionOn(c, "读桌面崩溃日志", "读桌面崩溃日志") { collectDesktopCrashLog(it) } } }, modifier = Modifier.fillMaxWidth()) { Text("读桌面崩溃日志") }
                    OutlinedButton(
                        onClick = { showDiagnoseDialog = false; ensureConnected { c -> runExportActionOn(c, "G 版守护体检", "G 版守护体检") { runGuardCheckup(it) } } },
                        enabled = guardMode && !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("G 版守护体检") }
                    Text(
                        if (guardMode) "一键查无障碍、悬浮窗、守护进程，再实测按主页键；缺的会自动修，结果可以保存成文件发回来。"
                        else "只有 G 版（守护模式）需要这个体检，标准版按主页键 不走守护。连上 G 版电视后按钮会自动可用。",
                        color = Secondary, fontSize = 11.sp,
                    )
                }
            },
            confirmButton = {},
            dismissButton = { OutlinedButton(onClick = { showDiagnoseDialog = false }) { Text("取消") } },
        )
    }

    adPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = { adPlan = null },
            title = { Text("去广告（开机/待机/推送）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (plan.candidatesA.isEmpty() && plan.candidatesB.isEmpty()) {
                        Text("没有可停用的广告包（这台电视没命中广告包）。", color = Secondary, fontSize = 12.sp)
                    } else {
                        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("已排除「清理预装」里列出的包，两边不会重复停用。", color = Secondary, fontSize = 11.sp)
                            if (plan.candidatesA.any { it.packageName == TCL_BOOT_AD }) {
                                Text("「TCL/雷鸟 开机广告服务」默认不勾：粉丝那台停完卡在开机 logo 进不去系统，只能恢复出厂或刷机。要停请自己勾上，并确认这台机器还能刷回来。", color = Danger, fontSize = 11.sp)
                            }
                            if (plan.candidatesA.isNotEmpty()) {
                                Text("建议停用 ${plan.candidatesA.size} 个（高置信，默认勾选；带风险的除外）", color = Secondary, fontSize = 12.sp)
                                plan.candidatesA.forEach { c ->
                                    AdCheckRow(c, c.packageName in adSelected, c.packageName == TCL_BOOT_AD) { on ->
                                        adSelected = if (on) adSelected + c.packageName else adSelected - c.packageName
                                    }
                                }
                            }
                            if (plan.candidatesB.isNotEmpty()) {
                                Text("可选 ${plan.candidatesB.size} 个（可能影响功能，默认不勾）", color = Secondary, fontSize = 12.sp)
                                plan.candidatesB.forEach { c ->
                                    AdCheckRow(c, c.packageName in adSelected) { on ->
                                        adSelected = if (on) adSelected + c.packageName else adSelected - c.packageName
                                    }
                                }
                            }
                        }
                    }
                    if (plan.skipped.isNotEmpty()) {
                        Text("已跳过 ${plan.skipped.size} 个：", color = Color(0xFF9A5B24), fontSize = 12.sp)
                        plan.skipped.forEach { (pkg, reason) ->
                            Text("· $pkg（$reason）", color = Secondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text("部分机型的开机广告内置在系统服务或厂商桌面里，停用清单里的包可能仍会出现；只会停用、不卸载，随时可在「重新启用清理项」恢复。", color = Secondary, fontSize = 11.sp)
                }
            },
            confirmButton = { Button(enabled = adSelected.isNotEmpty(), onClick = { val p2 = plan; val sel = adSelected; adPlan = null; confirmAds(p2, sel) }) { Text("确认停用") } },
            dismissButton = { OutlinedButton(onClick = { adPlan = null }) { Text("跳过") } },
        )
    }

    if (showSystemTune) {
        AlertDialog(
            onDismissRequest = { showSystemTune = false },
            title = { Text("系统优化（可还原）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("这里改的是系统设置，不是停用应用：", color = Secondary, fontSize = 11.sp)
                    OutlinedButton(onClick = { showSystemTune = false; runAction { applyAnimSpeed(it) } }, modifier = Modifier.fillMaxWidth()) { Text("动画速度 0.5×（只改观感）") }
                    Text("把系统动画调快，操作看起来更跟手；不提升电视本身的性能。", color = Secondary, fontSize = 11.sp)
                    OutlinedButton(onClick = { showSystemTune = false; runAction { trimCaches(it) } }, modifier = Modifier.fillMaxWidth()) { Text("清缓存（一次性，不可还原）") }
                    Spacer(Modifier.height(4.dp))
                    Spacer(Modifier.height(4.dp))
                    Text("断系统升级：停用电视上已知的 OTA 升级服务包，避免半夜升级把桌面换回去。", color = Secondary, fontSize = 11.sp)
                    OutlinedButton(
                        onClick = {
                            showSystemTune = false
                            runAction { c ->
                                val done = Toolbox.applyOptimize(c, Toolbox.otaAction)
                                log(done)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (client != null && OptimizeStore.saved(context, Toolbox.otaAction.key)) "断系统升级（已执行过，可还原）" else "断系统升级（停用 OTA 包）") }
                    OutlinedButton(onClick = { showSystemTune = false; runAction { c -> log(Toolbox.restoreOptimize(c, Toolbox.otaAction)) } }, modifier = Modifier.fillMaxWidth()) { Text("还原系统升级设置") }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { showSystemTune = false; runAction { restoreSystemTune(it) } }, modifier = Modifier.fillMaxWidth()) { Text("还原动画设置") }
                }
            },
            confirmButton = {},
            dismissButton = { OutlinedButton(onClick = { showSystemTune = false }) { Text("关闭") } },
        )
    }

    exportDialog?.let { (title, text) ->
        LogExportDialog(title, text, onClose = { exportDialog = null }, onLog = ::log)
    }


    // 工具升级卡片：点底部版本号/小圆点打开，紧凑样式，跟现有弹窗一致。
    updateFound?.let { update ->
        if (showUpdateCard) {
            AlertDialog(
                onDismissRequest = { showUpdateCard = false },
                title = { Text("橙龙桌面工具") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("当前 ${BuildConfig.VERSION_NAME} → 最新 ${update.versionName}", color = Title, fontSize = 13.sp)
                        Text(
                            "安装包 " + (if (update.file.size >= 1024L * 1024) "%.1f MB".format(update.file.size / 1024.0 / 1024) else "%.0f KB".format(update.file.size / 1024.0)) + "，装完会重启工具；电视上的操作不受影响。",
                            color = Secondary,
                            fontSize = 11.sp,
                        )
                        if (updateDownloading) {
                            Text("正在下载…（日志里有进度）", color = Secondary, fontSize = 12.sp)
                        } else if (updateFile != null) {
                            Text("已经下好了，点「安装」就行", color = Color(0xFF16A34A), fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("更新内容：", color = Secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        if (update.notes.isBlank()) {
                            Text("（这次发布没写更新说明）", color = Secondary, fontSize = 11.sp)
                        } else {
                            update.notes.lineSequence().map { it.trim().trimStart('-', '*', '·', ' ') }.filter { it.isNotBlank() }.take(12).forEach { line ->
                                Text("· $line", color = Secondary, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    when {
                        updateDownloading -> Button(enabled = false, onClick = {}) { Text("下载中…") }
                        updateFile != null -> Button(onClick = { openLocalInstaller(updateFile!!) }) { Text("安装更新") }
                        else -> Button(onClick = { startSelfUpdate(update) }) { Text("下载更新") }
                    }
                },
                dismissButton = { OutlinedButton(onClick = { skipUpdate(update.versionCode) }) { Text("以后再说") } },
            )
        }
    }

    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(action.title) }, text = { Text(action.message) }, confirmButton = { Button(onClick = { confirm = null; scope.launch { busy = true; stageTracker.reset(); log("· 开始：${action.title}"); val self = kotlinx.coroutines.currentCoroutineContext()[Job]; val watchdog = launch { delay(8000); if (!stageTracker.entered) { log("· 卡住了，正在中止：8 秒都没进入取包，也没任何进展（busy 已放开，可以再点一次）"); self?.cancel(); return@launch }; while (isActive) { delay(5000); log("· 还在处理：${stageTracker.name}（这一阶段已 ${(System.currentTimeMillis() - stageTracker.at) / 1000} 秒）") } }; try { action.action() } catch (e: kotlin.coroutines.cancellation.CancellationException) { log("· 已停止：${action.title}") } catch (error: Exception) { log("✗ 操作失败：${describeError(error)}") } finally { watchdog.cancel(); busy = false; downloadJob = null } } }) { Text("确认") } }, dismissButton = { OutlinedButton(onClick = { confirm = null }) { Text("取消") } })
    }
}

/**
 * 一行日志（时间戳 + 内容）。首页横幅和二级页日志框共用这一处，样式不会再跑偏。
 * 行首的 ✓ ✗ 不显示（配色仍按内容判断）；时间戳与正文同字号，并固定占一列宽，
 * 正文折行后第二行顶到正文起始位置，和第一行文字左对齐。
 */
@Composable
private fun LogLineRow(line: String, showTime: Boolean = true) {
    val rawMessage = line.substringAfter("  ", line)
    val message = rawMessage.removePrefix("✓ ").removePrefix("✗ ").removePrefix("✓").removePrefix("✗").trimStart()
    val timestamp = line.substringBefore("  ").takeIf { it.matches(Regex("\\d{2}:\\d{2}:\\d{2}")) }.orEmpty()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showTime && timestamp.isNotEmpty()) Text(timestamp, color = Color(0xFF6B7280), fontSize = 11.sp, lineHeight = 14.sp, softWrap = false, modifier = Modifier.width(46.dp))
        Text(message, color = logLineColor(rawMessage), fontSize = 11.sp, lineHeight = 14.sp, softWrap = true, modifier = Modifier.weight(1f))
    }
}

/** 顶部日志框统一的每行配色：首页横幅和二级页日志条共用这一套判据。 */
private fun logLineColor(message: String): Color {
    if (listOf("✓", "成功", "已连接", "已安装", "完成").any { it in message }) return Color(0xFF4ADE80)
    if (listOf("✗", "失败", "错误", "拒绝", "超时").any { it in message }) return Color(0xFFF87171)
    if (listOf("→", "提示", "等待").any { it in message }) return Color(0xFF60A5FA)
    return Color(0xFFD1D5DB)
}

/** 首页标题区：白底大字标题 + 抖音号；首页不放日志框，只在出问题/正在处理时冒一行提示。 */
@Composable
private fun BrandHeader(logs: List<String>, status: String, scope: kotlinx.coroutines.CoroutineScope, onClear: () -> Unit, onLog: (String) -> Unit, focusRequester: FocusRequester? = null) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val saveLog = rememberLogSaver(context, "run", logs.joinToString("\n"), onLog)
    val scrollState = rememberScrollState()
    var followLatest by remember { mutableStateOf(true) }
    var programmaticScroll by remember { mutableStateOf(false) }
    LaunchedEffect(logs.size, scrollState.maxValue) {
        if (logs.isNotEmpty() && followLatest) {
            programmaticScroll = true
            try { scrollState.scrollTo(scrollState.maxValue) } finally { programmaticScroll = false }
        }
    }
    LaunchedEffect(scrollState.value, scrollState.maxValue) {
        if (!programmaticScroll && scrollState.maxValue > 0 && scrollState.value >= scrollState.maxValue - 24) followLatest = true
    }
    var copiedDouyin by remember { mutableStateOf(false) }
    LaunchedEffect(copiedDouyin) {
        if (copiedDouyin) { kotlinx.coroutines.delay(1600); copiedDouyin = false }
    }
    val hasLogs = logs.isNotEmpty()
    Column(
        modifier = Modifier.fillMaxWidth().height(178.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B2230)).border(1.dp, Color(0xFF2A3140), RoundedCornerShape(20.dp)).tvClickable(shape = RoundedCornerShape(20.dp), focusRequester = focusRequester, onClick = {}).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                color = if (copiedDouyin) Color(0xFF1F3A2E) else Color(0xFF252D3B),
                shape = RoundedCornerShape(9.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (copiedDouyin) Color(0xFF2F6B4A) else Color(0xFF333C4E)),
                modifier = Modifier.tvClickable(shape = RoundedCornerShape(9.dp)) {
                    clipboard.setText(AnnotatedString(DOUYIN_ID))
                    Toast.makeText(context, "抖音号 $DOUYIN_ID 已复制", Toast.LENGTH_SHORT).show()
                    copiedDouyin = true
                },
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (copiedDouyin) "✓" else "⧉", color = if (copiedDouyin) Color(0xFF4ADE80) else Color(0xFF9CA3AF), fontSize = 10.sp)
                    Text(if (copiedDouyin) "已复制，请到抖音搜索" else "抖音：张一爸爸", color = if (copiedDouyin) Color(0xFF4ADE80) else Color(0xFFCBD2DF), fontSize = 10.sp)
                }
            }
            Surface(Modifier.size(5.dp), shape = CircleShape, color = when { status == "已连接" -> Color(0xFF4ADE80); status == "连接失败" -> Color(0xFFF87171); else -> Orange }) {}
            Spacer(Modifier.weight(1f))
            if (hasLogs) {
                BannerButton("保存", saveLog)
                Spacer(Modifier.width(3.dp))
                BannerButton("复制") { clipboard.setText(AnnotatedString(logs.joinToString("\n"))); Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show() }
                Spacer(Modifier.width(3.dp))
                BannerButton("清空", onClear)
            }
        }
        if (!hasLogs) {
            Text("橙龙桌面工具", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("换桌面 · 装橙龙软件 · 修默认桌面", color = Color(0xFF9CA3AF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
        } else {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                // 字号与二级页日志框统一（比原来小一号），超长自动折行，不再单行省略。
                val narrow = maxWidth < 300.dp
                Column(Modifier.fillMaxSize().verticalScroll(scrollState), verticalArrangement = Arrangement.Bottom) {
                    logs.forEach { line -> LogLineRow(line, showTime = !narrow) }
                }
            }
        }
    }
}

@Composable
private fun BannerButton(text: String, onClick: () -> Unit) {
    Text(text, color = Color(0xFFD1D5DB), fontSize = 12.sp, modifier = Modifier.height(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2B3143)).tvClickable(shape = RoundedCornerShape(8.dp), onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp))
}

@Composable
private fun DevicePickerDialog(devices: List<String>, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("找到 ${devices.size} 台设备") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                devices.forEach { address ->
                    Text(address, color = Orange, modifier = Modifier.fillMaxWidth().tvClickable { onSelect(address) }.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = {},
        dismissButton = { Text("取消", color = Secondary, modifier = Modifier.tvClickable(onClick = onDismiss).padding(12.dp)) },
    )
}

@Composable
private fun CompactConnectionStatus(connected: Boolean, device: DeviceInfo?, status: String) {
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Surface(Modifier.size(7.dp), shape = CircleShape, color = if (connected) Success else Color(0xFFCBD5E1)) {}
        Text(if (connected) "已连接 · ${device?.ip.orEmpty()}" else status, color = Secondary, fontSize = 12.sp)
        if (connected && device != null) Text("· ${device.ip}", color = Muted, fontSize = 12.sp)
    }
}

/**
 * 二级页的日志框：和首页横幅那块日志框完全同一套外观——同底色、同圆角、同边框、同内边距，
 * 每行都走 LogLineRow（时间戳 + 11sp 自动折行 + 同一套配色）。内容可滚动，自动跟到最新。
 * 不跳转，就在这一页看。
 */
@Composable
private fun SubpageLogStrip(logs: List<String>, busy: Boolean, status: String, downloading: Boolean = false, onCancel: () -> Unit = {}, onClear: () -> Unit = {}, onLog: (String) -> Unit = {}) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val saveLog = rememberLogSaver(context, "run", logs.joinToString("\n"), onLog)
    val scrollState = rememberScrollState()
    var copiedDouyin by remember { mutableStateOf(false) }
    LaunchedEffect(logs.size) { scrollState.scrollTo(scrollState.maxValue) }
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B2230)).border(1.dp, Color(0xFF2A3140), RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = if (copiedDouyin) Color(0xFF1F3A2E) else Color(0xFF252D3B),
                shape = RoundedCornerShape(9.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (copiedDouyin) Color(0xFF2F6B4A) else Color(0xFF333C4E)),
                modifier = Modifier.tvClickable(shape = RoundedCornerShape(9.dp)) {
                    clipboard.setText(AnnotatedString(DOUYIN_ID))
                    Toast.makeText(context, "抖音号 $DOUYIN_ID 已复制", Toast.LENGTH_SHORT).show()
                    copiedDouyin = true
                },
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (copiedDouyin) "✓" else "⧉", color = if (copiedDouyin) Color(0xFF4ADE80) else Color(0xFF9CA3AF), fontSize = 10.sp)
                    Text(if (copiedDouyin) "已复制，请到抖音搜索" else "抖音：张一爸爸", color = if (copiedDouyin) Color(0xFF4ADE80) else Color(0xFFCBD2DF), fontSize = 10.sp)
                }
            }
            Spacer(Modifier.width(6.dp))
            Surface(Modifier.size(5.dp), shape = CircleShape, color = when { status == "已连接" -> Color(0xFF4ADE80); status == "连接失败" -> Color(0xFFF87171); else -> Orange }) {}
            Spacer(Modifier.weight(1f))
            if (logs.isNotEmpty()) {
                BannerButton("保存", saveLog)
                Spacer(Modifier.width(3.dp))
                BannerButton("复制") { clipboard.setText(AnnotatedString(logs.joinToString("\n"))); Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show() }
                Spacer(Modifier.width(3.dp))
                BannerButton("清空", onClear)
            }
        }
        if (downloading) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("· 正在下载安装包，可随时停止", color = Color(0xFF60A5FA), fontSize = 11.sp, lineHeight = 14.sp)
                Text("停止", color = Color(0xFFFCA5A5), fontSize = 11.sp, modifier = Modifier.tvClickable(shape = RoundedCornerShape(6.dp), onClick = onCancel).padding(horizontal = 8.dp, vertical = 4.dp))
            }
        } else if (busy) {
            Text("· 正在处理，请稍候…", color = Color(0xFF60A5FA), fontSize = 11.sp, lineHeight = 14.sp)
        }
        if (logs.isEmpty()) {
            LogLineRow("· 还没有日志")
        } else {
            Column(Modifier.fillMaxWidth().heightIn(max = 132.dp).verticalScroll(scrollState), verticalArrangement = Arrangement.Bottom) {
                logs.forEach { line -> LogLineRow(line) }
            }
        }
    }
}

@Composable
private fun ConnectCard(ip: String, setIp: (String) -> Unit, status: String, busy: Boolean, connect: () -> Unit, discover: () -> Unit, scanning: Boolean, history: List<String>, found: List<String>, connected: Boolean, disconnect: () -> Unit, historyExpanded: Boolean, onToggleHistory: () -> Unit, onRemote: () -> Unit, startFocus: FocusRequester? = null) {
    var focused by remember { mutableStateOf(false) }
    // IP 框会把左右键吃掉（当成移光标），遥控器进了输入框就出不来；给它一条明确的左右出口。
    val pairFocus = remember { FocusRequester() }
    val connectFocus = remember { FocusRequester() }
    Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF0F1F3)), elevation = CardDefaults.cardElevation(0.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Surface(Modifier.size(8.dp), shape = CircleShape, color = if (connected) Success else Color(0xFFCBD5E1)) {}; Text(if (connected) "已连接" else status, color = if (connected) Success else Title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!connected) Button(onClick = discover, enabled = !busy && !scanning, modifier = Modifier.height(32.dp).tvFocusRing(RoundedCornerShape(16.dp)).then(if (startFocus != null) Modifier.focusRequester(startFocus) else Modifier), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFF3EA), contentColor = Orange), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp)) { Text(if (scanning) "查找中…" else "自动查找", fontSize = 13.sp) }
                    Text("遥控", color = Orange, fontSize = 12.sp, modifier = Modifier.tvClickable(enabled = !busy, focusRequester = pairFocus, onClick = onRemote).padding(horizontal = 4.dp, vertical = 12.dp))
                    if (history.isNotEmpty() || found.isNotEmpty()) Text(if (historyExpanded) "历史 ▴" else "历史 ▾", color = Secondary, fontSize = 12.sp, modifier = Modifier.tvClickable(onClick = onToggleHistory).padding(horizontal = 4.dp, vertical = 12.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(value = ip, onValueChange = setIp, singleLine = true, enabled = !busy && !connected, readOnly = connected, textStyle = TextStyle(color = Title, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { connect() }), modifier = Modifier.weight(1f).heightIn(min = 44.dp).onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            // 右→「连接」，左→回到上面「遥控」，焦点不会困在输入框里。
                            Key.DirectionRight -> { connectFocus.requestFocus(); true }
                            Key.DirectionLeft -> { pairFocus.requestFocus(); true }
                            else -> false
                        }
                    } else false
                }, decorationBox = { inner -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF3F4F6)).then(if (focused) Modifier.border(1.5.dp, Orange, RoundedCornerShape(14.dp)) else Modifier).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) { if (ip.isEmpty()) Text("10.0.0.164", color = Muted, fontSize = 16.sp); inner() } })
                Button(onClick = if (connected) disconnect else connect, enabled = connected || (!busy && ip.isNotBlank()), modifier = Modifier.size(width = 82.dp, height = 44.dp).focusRequester(connectFocus).tvFocusRing(RoundedCornerShape(12.dp)).then(if (startFocus != null && connected) Modifier.focusRequester(startFocus) else Modifier), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = if (connected) Color(0xFFDC2626) else Orange, contentColor = Color.White, disabledContainerColor = if (connected) Color(0xFFDC2626) else Orange.copy(alpha = 0.65f), disabledContentColor = Color.White), contentPadding = PaddingValues(horizontal = 8.dp)) { Text(if (connected) "断开" else if (busy) "连接中…" else "连接", fontSize = 15.sp, maxLines = 1) }
            }
            Text(if (connected) "设备已准备好，可以管理电视" else if (history.isNotEmpty() || found.isNotEmpty()) "找不到 IP？点自动查找；遥控器输入不便就点「历史」" else "找不到 IP？点自动查找，需同一 Wi-Fi", fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (historyExpanded && (history.isNotEmpty() || found.isNotEmpty())) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(found.take(6)) { HistoryChip(it, true) { setIp(it); connect() } }; items(history.filter { it !in found }.take(6 - found.size.coerceAtMost(6))) { HistoryChip(it, false) { setIp(it); connect() } } }
        }
    }
}

@Composable private fun HistoryChip(address: String, highlight: Boolean, onClick: () -> Unit) { Surface(color = if (highlight) Color(0xFFFFF3E8) else Color(0xFFF3F4F6), shape = RoundedCornerShape(16.dp), modifier = Modifier.tvClickable(shape = RoundedCornerShape(16.dp), onClick = onClick)) { Text(address, color = if (highlight) Orange else Secondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) } }
@Composable
private fun FeatureList(onClick: (Int) -> Unit) = Card(
    colors = CardDefaults.cardColors(Color.White),
    shape = RoundedCornerShape(18.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEEF0F3)),
) {
    Column {
        features.forEachIndexed { index, feature ->
            FeatureRow(feature, index == features.lastIndex) { onClick(index) }
        }
    }
}
@Composable
private fun FeatureRow(feature: Feature, last: Boolean, onClick: () -> Unit) {
    val tv = isTvMode()
    Column {
        Row(
            Modifier.fillMaxWidth()
                .tvClickable(shape = RoundedCornerShape(12.dp), onClick = onClick)
                .padding(horizontal = 12.dp, vertical = if (tv) 10.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                Modifier.size(if (tv) 42.dp else 40.dp),
                shape = RoundedCornerShape(12.dp),
                color = feature.color.copy(alpha = 0.12f),
            ) {
                FeatureGlyph(feature.glyph, feature.color, Modifier.fillMaxSize().padding(9.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(feature.title, color = Color(0xFF151A21), fontSize = if (tv) 17.sp else 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    feature.subtitle,
                    color = Color(0xFF8A939F),
                    fontSize = if (tv) 13.sp else 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("›", color = Color(0xFFC7CBD1), fontSize = 20.sp)
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(0.7.dp).background(Color(0xFFF1F2F4)))
    }
}
@Composable private fun FeatureGlyph(kind: String, color: Color, modifier: Modifier) { Canvas(modifier) { val p = androidx.compose.ui.graphics.Paint().apply { this.color = color; style = androidx.compose.ui.graphics.PaintingStyle.Stroke; strokeWidth = 1.7f; strokeCap = StrokeCap.Round; strokeJoin = androidx.compose.ui.graphics.StrokeJoin.Round }; val w = size.width; val h = size.height; when (kind) { "launcher" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.16f), androidx.compose.ui.geometry.Size(w*.76f,h*.56f), androidx.compose.ui.geometry.CornerRadius(3f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.33f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.4f,h*.48f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.6f,h*.48f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f) }; "fix" -> { drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.12f), androidx.compose.ui.geometry.Offset(w*.88f,h*.42f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.88f,h*.42f), androidx.compose.ui.geometry.Offset(w*.88f,h*.86f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.88f,h*.86f), androidx.compose.ui.geometry.Offset(w*.12f,h*.86f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.86f), androidx.compose.ui.geometry.Offset(w*.12f,h*.42f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.42f), androidx.compose.ui.geometry.Offset(w*.5f,h*.12f), strokeWidth = 1.7f); drawArc(color, 200f, 270f, false, androidx.compose.ui.geometry.Offset(w*.32f,h*.38f), androidx.compose.ui.geometry.Size(w*.36f,h*.36f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.66f,h*.43f), androidx.compose.ui.geometry.Offset(w*.76f,h*.43f), strokeWidth = 1.7f) }; "series" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.12f), androidx.compose.ui.geometry.Size(w*.3f,h*.3f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.58f,h*.12f), androidx.compose.ui.geometry.Size(w*.3f,h*.3f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.58f), androidx.compose.ui.geometry.Size(w*.3f,h*.3f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.62f,h*.72f), androidx.compose.ui.geometry.Offset(w*.84f,h*.72f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.73f,h*.61f), androidx.compose.ui.geometry.Offset(w*.73f,h*.83f), strokeWidth = 1.7f) }; "backup" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.2f,h*.15f), androidx.compose.ui.geometry.Size(w*.6f,h*.58f), androidx.compose.ui.geometry.CornerRadius(3f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.3f,h*.4f), androidx.compose.ui.geometry.Offset(w*.7f,h*.4f), strokeWidth = 1.7f); drawArc(color, 0f, 220f, false, androidx.compose.ui.geometry.Offset(w*.28f,h*.56f), androidx.compose.ui.geometry.Size(w*.55f,h*.4f), style = Stroke(1.7f)) }; "native" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.2f), androidx.compose.ui.geometry.Size(w*.76f,h*.56f), androidx.compose.ui.geometry.CornerRadius(3f), style = Stroke(1.7f)); drawCircle(color, w*.26f, androidx.compose.ui.geometry.Offset(w*.5f,h*.48f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.34f,h*.64f), androidx.compose.ui.geometry.Offset(w*.66f,h*.32f), strokeWidth = 1.7f) }; "apk" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.23f,h*.1f), androidx.compose.ui.geometry.Size(w*.54f,h*.7f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.27f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.36f,h*.46f), androidx.compose.ui.geometry.Offset(w*.5f,h*.6f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.64f,h*.46f), androidx.compose.ui.geometry.Offset(w*.5f,h*.6f), strokeWidth = 1.7f) }; "autostart" -> { drawLine(color, androidx.compose.ui.geometry.Offset(w*.58f,h*.1f), androidx.compose.ui.geometry.Offset(w*.34f,h*.52f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.34f,h*.52f), androidx.compose.ui.geometry.Offset(w*.53f,h*.52f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.53f,h*.52f), androidx.compose.ui.geometry.Offset(w*.43f,h*.9f), strokeWidth = 1.7f) }; "＋" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.12f), androidx.compose.ui.geometry.Size(w*.32f,h*.32f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.56f,h*.12f), androidx.compose.ui.geometry.Size(w*.32f,h*.32f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.56f), androidx.compose.ui.geometry.Size(w*.32f,h*.32f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.58f,h*.70f), androidx.compose.ui.geometry.Offset(w*.86f,h*.70f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.72f,h*.56f), androidx.compose.ui.geometry.Offset(w*.72f,h*.84f), strokeWidth = 1.7f) }; "↓" -> { drawRect(color, androidx.compose.ui.geometry.Offset(w*.22f,h*.12f), androidx.compose.ui.geometry.Size(w*.56f,h*.7f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.26f), androidx.compose.ui.geometry.Offset(w*.5f,h*.64f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.35f,h*.5f), androidx.compose.ui.geometry.Offset(w*.5f,h*.64f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.65f,h*.5f), androidx.compose.ui.geometry.Offset(w*.5f,h*.64f), strokeWidth = 1.7f) }; "adb" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.10f,h*.18f), androidx.compose.ui.geometry.Size(w*.80f,h*.64f), androidx.compose.ui.geometry.CornerRadius(3f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.24f,h*.32f), androidx.compose.ui.geometry.Offset(w*.24f,h*.40f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.24f,h*.40f), androidx.compose.ui.geometry.Offset(w*.36f,h*.48f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.36f,h*.48f), androidx.compose.ui.geometry.Offset(w*.24f,h*.56f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.46f,h*.68f), androidx.compose.ui.geometry.Offset(w*.74f,h*.68f), strokeWidth = 1.7f) }; else -> { drawCircle(color, radius = w*.32f, center = androidx.compose.ui.geometry.Offset(w*.5f,h*.5f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.25f,h*.75f), androidx.compose.ui.geometry.Offset(w*.75f,h*.25f), strokeWidth = 1.7f) } } } }
/** 精致小操作块：小圆角、浅色底、同色文字，宽屏下流式排列。 */
// 电视工具两列格子：白底细边 + 圆角，遥控器整格可点；禁用时文字变灰但仍占位（不会跳格）。
@Composable
private fun ToolGridItem(text: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier.heightIn(min = 50.dp).tvClickable(enabled = enabled, shape = shape, onClick = onClick),
        shape = shape,
        color = if (enabled) Color.White else Color(0xFFFAFBFC),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) Color(0xFFE0E5EB) else Color(0xFFEFF1F4)),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
            Text(
                text,
                color = if (enabled) Color(0xFF3F4A57) else Color(0xFFA6ADB8),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable private fun ActionChip(text: String, tint: Color, background: Color, enabled: Boolean = true, onClick: () -> Unit) = Surface(
    shape = RoundedCornerShape(9.dp),
    color = if (enabled) background else Color(0xFFF3F4F6),
    modifier = Modifier.tvClickable(enabled = enabled, shape = RoundedCornerShape(9.dp), onClick = onClick),
) {
    Text(
        text,
        color = if (enabled) tint else Color(0xFF9CA3AF),
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
    )
}

@Composable private fun RemoteLauncherRow(packageName: String, enabled: Boolean, onEnable: () -> Unit) {
    val tclHome = packageName.startsWith("com.tcl.cyberui")
    Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(packageName, color = Title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (tclHome) "原厂桌面 · 只能启用，不能停用（停用会开机无桌面）" else "桌面类应用 · 只能启用",
                    color = Secondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ActionChip("启用", Color(0xFFEA6A0F), Color(0xFFFFF3E8), enabled, onEnable)
        }
    }
}

/** ADB 说明页的标题：这页只读不操作，不需要连接状态条和日志框。 */
@Composable
private fun AdbGuideHeader(connected: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("在电视上打开 ADB", color = Color(0xFF0F1620), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("没有 root 没法远程替电视打开，工具只能把你带到正确的菜单。", color = Muted, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(Modifier.size(6.dp), shape = CircleShape, color = if (connected) Success else Color(0xFFCBD5E1)) {}
            Text(if (connected) "电视已连接，这页可以跳过" else "照下面打开后，回首页填电视 IP 点连接", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable private fun SubpageTitle(title: String) { Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, color = Title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) } }
/** 原厂桌面包名 → 用户看得懂的名字。认不出来就统一叫「原厂桌面」，组件串只放进「详情」。 */
private fun launcherNameOf(component: String): String {
    val pkg = component.substringBefore('/').trim()
    if (pkg.isEmpty()) return "原厂桌面"
    if (pkg in AdbClient.DESKTOP_PACKAGES) return if (pkg.endsWith(".lite")) "橙龙桌面 Lite" else "橙龙桌面"
    if (pkg == "com.ts.launcher") return "橙龙主页替身"
    return VENDOR_LAUNCHERS[pkg] ?: "原厂桌面"
}

/** 只收确认过的原厂桌面，认不出宁可用「原厂桌面」，不瞎猜名字。 */
private val VENDOR_LAUNCHERS = mapOf(
    "com.tcl.cyberui" to "TCL 极光桌面",
    // 下面这几条都是机型库里写明「系统 HOME」的，别的 launcher 类包（NetTV、Zeasn、partner 定制）不算。
    "com.google.android.apps.tv.launcherx" to "Google TV 桌面",
    "com.google.android.tvlauncher" to "Android TV 桌面",
    "com.google.android.leanbacklauncher" to "Android TV 桌面（旧版）",
    "com.mitv.tvhome.atv" to "小米 PatchWall 桌面",
)

/** 详情里的一行：左边灰标签，右边值。 */
@Composable private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Secondary, fontSize = 12.sp, modifier = Modifier.width(76.dp))
        Text(value, color = Title, fontSize = 12.sp, modifier = Modifier.weight(1f))
    }
}

@Composable private fun NoticeCard(text: String) { Card(colors = CardDefaults.cardColors(Color(0xFFFFF3E8)), shape = RoundedCornerShape(12.dp)) { Text(text, color = Color(0xFF9A5B24), fontSize = 13.sp, modifier = Modifier.padding(12.dp)) } }
@Composable private fun SoftwareRow(spec: SoftwareSpec, version: String?, versionCode: Long?, enabled: Boolean, install: () -> Unit, open: () -> Unit, extraLabel: String?, extra: (() -> Unit)?, onlineVersion: String? = null, onlineCode: Long = 0L, onlineOnly: Boolean = false, hint: String? = null) { val tv = isTvMode(); val bestCode = maxOf(spec.bundledCode, onlineCode); val bestName = if (onlineOnly || onlineCode > spec.bundledCode) (onlineVersion ?: spec.bundledVersion) else spec.bundledVersion; val cmp = if (versionCode != null && versionCode > 0 && bestCode > 0) versionCode.compareTo(bestCode) else (compareVersionsPure(version, bestName) ?: 0); Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(14.dp)) { Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(spec.name, color = Title, fontSize = if (tv) 18.sp else 16.sp, fontWeight = FontWeight.SemiBold); Text(hint ?: ((if (onlineOnly || onlineCode > spec.bundledCode) "在线 ${onlineVersion ?: "未拉到"}" else "内置 ${spec.bundledVersion}") + " · 电视：" + (version ?: "未安装")), color = Secondary, fontSize = if (tv) 14.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; when { version == null -> OutlinedButton(enabled = enabled, onClick = install) { Text("安装") }; cmp < 0 -> OutlinedButton(enabled = enabled, onClick = install) { Text("更新") }; else -> OutlinedButton(enabled = enabled, onClick = open) { Text("打开") } }; if (extra != null && extraLabel != null) OutlinedButton(enabled = enabled, onClick = extra) { Text(extraLabel) } } } }
/** 底部控制台版本号后面的小提示点：有新版本时橙点；下载中变环形进度；下好了变绿点提示可装。 */
@Composable
private fun UpdateDot(downloading: Boolean, progress: Float?, ready: Boolean) {
    if (downloading) {
        CircularProgressIndicator(
            progress = progress ?: 0f,
            modifier = Modifier.size(12.dp),
            color = Orange,
            strokeWidth = 2.dp,
        )
    } else {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ready) Color(0xFF16A34A) else Orange))
    }
}


@Composable
private fun AdCheckRow(c: CleanupPackage, checked: Boolean, highlight: Boolean = false, risk: String? = null, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().tvClickable { onToggle(!checked) },
    ) {
        Checkbox(checked = checked, onCheckedChange = onToggle)
        val appLabel = AppLibrary.nameOf(c.packageName)
        // 有风险就直说：机型库给的后果优先，其次资料库的「建议保留」原因。没有就不占行。
        val riskText = (risk ?: c.consequence.ifBlank { AppLibrary.protectReasonOf(c.packageName).orEmpty() }).takeIf { it.isNotBlank() }
        Column {
            Text(appLabel ?: c.packageName, color = if (highlight) Orange else Title, fontSize = 12.sp, fontWeight = if (highlight) FontWeight.SemiBold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(appLabel?.let { c.packageName }, c.note.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (sub.isNotBlank()) Text(sub, color = if (highlight) Orange else Secondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (riskText != null) Text("风险：$riskText", color = Danger, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun GridActionButton(text: String, filled: Boolean, danger: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    if (filled) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = shape, colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White), contentPadding = contentPadding) {
            Text(text, fontSize = 14.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = shape, colors = ButtonDefaults.outlinedButtonColors(contentColor = if (danger) Danger else Orange), contentPadding = contentPadding) {
            Text(text, fontSize = 14.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

private data class SaveResult(val ok: Boolean, val path: String?, val uri: Uri?, val message: String)

/** 日志标题 → 文件名类型前缀。 */
private fun logTypeFor(title: String): String = when {
    title.contains("守护体检") -> "guardcheck"
    title.contains("电视日志") -> "tvlog"
    title.contains("启动诊断") -> "diag"
    title.contains("前台记录") -> "front"
    title.contains("设备诊断包") -> "device"
    title.contains("崩溃") -> "crash"
    title.contains("体检") -> "health"
    else -> "run"
}

private fun buildLogBytes(type: String, text: String): Pair<String, ByteArray> {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    // 守护体检要让客户在微信里一眼认出来，文件名直接用中文。
    val fileName = if (type == "guardcheck") "守护体检-$stamp.txt" else "orchard-$type-$stamp.txt"
    val maxBytes = 500 * 1024
    val content = if (text.length > maxBytes) "（已截断，仅保留最近 500 KB）\n\n" + text.substring(text.length - maxBytes) else text
    return fileName to content.toByteArray(Charsets.UTF_8)
}

/** 保存日志到手机 Download 目录：10+ MediaStore 免权限，9- public dir。失败回退应用私有目录。 */
private fun saveLogToFile(context: Context, type: String, text: String): SaveResult {
    val (fileName, bytes) = buildLogBytes(type, text)
    if (Build.VERSION.SDK_INT >= 29) {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/橙龙桌面工具")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore insert 返回 null")
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("openOutputStream 返回 null")
            SaveResult(true, "Download/橙龙桌面工具/$fileName", uri, "已保存到 Download/橙龙桌面工具/$fileName")
        } catch (e: Exception) {
            saveLogToPrivate(context, fileName, bytes, "没写进 Download（${e.message ?: e.javaClass.simpleName}）")
        }
    } else {
        return try {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "橙龙桌面工具")
            dir.mkdirs()
            val f = File(dir, fileName)
            f.writeBytes(bytes)
            SaveResult(true, "Download/橙龙桌面工具/$fileName", FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f), "已保存到 Download/橙龙桌面工具/$fileName")
        } catch (e: Exception) {
            saveLogToPrivate(context, fileName, bytes, "没写进 Download（${e.message ?: e.javaClass.simpleName}）")
        }
    }
}

private fun saveLogToPrivate(context: Context, fileName: String, bytes: ByteArray, reason: String): SaveResult = try {
    val dir = context.getExternalFilesDir(null) ?: context.filesDir
    dir.mkdirs()
    val f = File(dir, fileName)
    f.writeBytes(bytes)
    SaveResult(true, f.absolutePath, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f), "$reason，已存到 ${f.absolutePath}")
} catch (e: Exception) {
    SaveResult(false, null, null, "保存失败：${e.message ?: e.javaClass.simpleName}")
}

/** 没存储权限时直接存应用私有目录（Android 9- 拒绝 WRITE_EXTERNAL_STORAGE 的兜底）。 */
private fun saveLogPrivateDirect(context: Context, type: String, text: String): SaveResult {
    val (fileName, bytes) = buildLogBytes(type, text)
    return try {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        dir.mkdirs()
        val f = File(dir, fileName)
        f.writeBytes(bytes)
        SaveResult(true, f.absolutePath, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f), "没存储权限，已存到 ${f.absolutePath}")
    } catch (e: Exception) {
        SaveResult(false, null, null, "保存失败：${e.message ?: e.javaClass.simpleName}")
    }
}

private fun shareLog(context: Context, result: SaveResult) {
    if (!result.ok || result.uri == null) return
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, result.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享日志"))
    }
}

private fun finishSave(context: Context, text: String, result: SaveResult, onLog: (String) -> Unit) {
    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
    val kb = maxOf(1, text.toByteArray(Charsets.UTF_8).size / 1024)
    if (result.ok && result.path != null) {
        onLog("· 日志已保存：${result.path}（$kb KB）")
        shareLog(context, result)
    } else {
        onLog("✗ 日志保存失败：${result.message}")
    }
}

/** 保存日志的按钮动作：处理 Android 9- 的存储权限申请，授权后写入，拒绝回退私有目录。 */
@Composable
private fun rememberLogSaver(context: Context, type: String, text: String, onLog: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        finishSave(context, text, if (granted) saveLogToFile(context, type, text) else saveLogPrivateDirect(context, type, text), onLog)
    }
    return {
        if (Build.VERSION.SDK_INT in 23..28 && ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            launcher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            finishSave(context, text, saveLogToFile(context, type, text), onLog)
        }
    }
}

@Composable
private fun LogExportDialog(title: String, text: String, onClose: () -> Unit, onLog: (String) -> Unit) {
    val context = LocalContext.current
    val clip = LocalClipboardManager.current
    val lineCount = text.lineSequence().count { it.isNotBlank() }
    val type = logTypeFor(title)
    val save = rememberLogSaver(context, type, text, onLog)
    Dialog(onDismissRequest = onClose) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.78f),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1B2030),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("共 $lineCount 行", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF141926))) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp)) {
                        SelectionContainer {
                            Text(text, color = Color(0xFFD1D5DB), fontSize = 12.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onClose, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFCBD2DF)), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF394150))) { Text("关闭") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = save, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFCBD2DF)), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF394150))) { Text("保存为文件") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { clip.setText(AnnotatedString(text)); Toast.makeText(context, "已复制 $lineCount 行", Toast.LENGTH_SHORT).show() }, colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White)) { Text("复制") }
                }
            }
        }
    }
}

private const val PREFS = "manager_prefs"
private const val KEY_LAST_IP = "last_ip"
private const val KEY_HISTORY = "history"
private const val KEY_ORIGINAL_HOME = "original_home"
private const val KEY_TCL_BOOT_BEFORE = "tcl_boot_before"
private const val KEY_UPDATE_SKIP = "update_skip_version"
private const val MAX_HISTORY = 6

/**
 * 关机 / 待机 / 屏保 / 电源相关的包，清理预装时永远跳过。
 * 酷开的关机流程会走 com.tianci.ad（开机/关机/屏保广告 SDK），停掉它按关机键就没反应了。
 */
private val POWER_CRITICAL_PACKAGES = setOf(
    "com.tianci.ad",
    "com.coocaa.screensaver",
)
private val POWER_CRITICAL_HINTS = listOf("shutdown", "standby", "screensaver", "poweroff", "powerkey", "power")
private fun isPowerCritical(packageName: String): Boolean {
    val name = packageName.lowercase()
    return packageName in POWER_CRITICAL_PACKAGES || POWER_CRITICAL_HINTS.any { it in name }
}

/**
 * 清理预装里永远不勾的关键包：桌面、输入法、Google 基础服务（商店/框架/助理/无障碍）。
 * 停掉会直接导致电视没桌面、打不了字、商店和语音全废，所以按「宁严不松」处理。
 */
private val CRITICAL_PROTECT_EXACT = setOf(
    "com.android.vending", "com.google.android.gms", "com.google.android.gsf",
    "com.google.android.googlequicksearchbox", "com.google.android.marvin.talkback",
    "com.google.android.tts", "com.google.android.tv.remote.service",
    "com.google.android.leanbacklauncher", "com.google.android.tvlauncher",
    "com.google.android.apps.tv.launcherx", "com.android.bluetooth",
    "com.android.tv.settings", "com.android.settings",
)
private val CRITICAL_PROTECT_MARKERS = listOf("launcher", "home", "inputmethod", "ime", "keyboard", "talkback", "assistant", "vending", "voice")
private fun isCriticalProtected(packageName: String): Boolean {
    val name = packageName.lowercase()
    return packageName in CRITICAL_PROTECT_EXACT || CRITICAL_PROTECT_MARKERS.any { it in name }
}

private enum class CleanupCategory { RECOMMENDED, CAUTION, PROTECTED }

private data class CleanupGuidance(
    val category: CleanupCategory,
    val label: String,
    val detail: String,
)

/** 给清理预装逐项解释风险；宁可把不确定项归为谨慎，也不把未知包标成安全。 */
private fun cleanupGuidance(item: CleanupPackage, homes: Set<String>): CleanupGuidance {
    val protected = when {
        item.packageName in homes -> "桌面（声明了 HOME），停了会黑屏"
        item.packageName.startsWith("app.orchard.") || item.packageName == "com.ts.launcher" -> "我们自己的应用"
        isPowerCritical(item.packageName) -> "关机/待机/屏保相关，关机键可能失灵"
        isCriticalProtected(item.packageName) -> "输入法/Google 基础服务等关键包"
        else -> null
    }
    if (protected != null) return CleanupGuidance(CleanupCategory.PROTECTED, "系统保护", protected)

    // 识别资料库里标了「建议保留」的：只提示原因，勾选状态不变，用户仍可自己决定。
    val libReason = AppLibrary.protectReasonOf(item.packageName)
    if (libReason != null) {
        return CleanupGuidance(CleanupCategory.CAUTION, "建议保留", "识别资料：$libReason（确实要停用请先确认没有系统功能在用）")
    }

    val text = "${item.packageName} ${item.note}".lowercase()
    val adMarkers = listOf("advert", "adserver", "adsdk", ".ad.", "广告", "推广", "pictorial", "promos", "promo", "sponsor", "recommend")
    val cautionMarkers = listOf("cloud", "message", "channel", "analytics", "health", "webcontent", "push", "remote", "content", "search", "service")
    // 「删了会怎样」：优先用后果说明，其次用「这是什么」，两者都没有才算未识别。
    val why = item.consequence.ifBlank { item.note.ifBlank { "" } }
    fun detail(base: String): String = if (why.isBlank()) "$base（未识别：机型库里没记录，停用前请自己确认）" else "$base —— $why"
    return when {
        adMarkers.any { it in text } -> CleanupGuidance(CleanupCategory.RECOMMENDED, "建议停用", detail("明确的广告/推广/推荐组件，通常不影响基本使用"))
        cautionMarkers.any { it in text } -> CleanupGuidance(CleanupCategory.CAUTION, "谨慎选择", detail("可能影响云服务、推送、频道或厂商功能"))
        else -> CleanupGuidance(CleanupCategory.CAUTION, "谨慎选择", detail("机型专属预装，暂不确定停用后是否影响功能"))
    }
}

/** 去广告的弹窗数据：A 层高置信 + B 层可选 + 必须跳过的（带原因）。 */
private data class AdPlan(val candidatesA: List<CleanupPackage>, val candidatesB: List<CleanupPackage>, val skipped: List<Pair<String, String>>)

/** 去广告 A 层里要优先突出的开机广告包（TCL/雷鸟）。 */
private const val TCL_BOOT_AD = "com.tcl.bootadservice"

/** 去广告 A 层：高置信广告包，默认勾选。 */
private val AD_PACKAGE_LIST_A: List<CleanupPackage> = listOf(
    CleanupPackage(
        TCL_BOOT_AD,
        "TCL/雷鸟 开机广告服务",
        "粉丝实测：停用后有的 TCL/雷鸟 机型卡在 TCL logo 进不去，只能恢复出厂或刷机",
    ),
    CleanupPackage("com.glance.tv", "小米 屏保/待机广告画报"),
    CleanupPackage("com.hisense.business.ad", "海信 广告业务"),
    CleanupPackage("com.hisense.service.ad", "海信 广告服务"),
    CleanupPackage("com.cvte.gaia.ad.service", "视源(CVTE) 广告服务"),
    CleanupPackage("com.cvte.tv.pictorial", "视源 电视画报（广告位）"),
    CleanupPackage("com.google.android.tvrecommendations", "Google TV 桌面推荐位（广告）"),
    CleanupPackage("com.amazon.ftvads.deeplinking", "亚马逊 广告深链（国内机型少见）"),
    CleanupPackage("com.xiaomi.mitv.tvpush.tvpushservice", "小米 推送/广告推送服务"),
    CleanupPackage("com.miui.hybrid.tv", "小米 广告混合内容"),
)

/** 去广告 B 层：可选，默认不勾，可能影响功能。 */
private val AD_PACKAGE_LIST_B: List<CleanupPackage> = listOf(
    CleanupPackage("com.android.adservices.api", "广告服务框架（Google 隐私沙盒）"),
    CleanupPackage("com.google.android.adservices.api", "广告服务框架（Google）"),
    CleanupPackage("com.android.ondevicepersonalization.services", "端侧广告个性化"),
    CleanupPackage("com.hisense.service.message", "海信 推送消息（可能带推广）"),
    CleanupPackage("com.cvte.wonder.cloud.service", "视源 云服务（推广位）"),
    CleanupPackage("com.tcl.tv.tclchannel", "TCL 频道推荐"),
    CleanupPackage("com.mitv.cloudcontrol", "小米 云端推送控制"),
    CleanupPackage("com.xiaomi.tvqs", "小米 电视快捷搜索（带推广位）"),
    CleanupPackage("com.miui.tv.analytics", "小米 数据统计上报"),
    CleanupPackage("com.xiaomi.mitv.shop", "小米商城"),
    CleanupPackage("com.xiaomi.mitv.health", "小米健康监测"),
    CleanupPackage("com.xm.webcontent", "小米 内容推荐"),
    CleanupPackage("com.sony.dtv.promos", "索尼 推广位"),
    CleanupPackage("com.sony.dtv.notificationcenter", "索尼 通知中心（推广）"),
)

/** 机型库匹配出来的候选里，note 或包名带广告关键词的才算广告包（归到 B 层，不默认勾）。 */
private fun looksAd(c: CleanupPackage): Boolean {
    val note = c.note.lowercase()
    val pkg = c.packageName.lowercase()
    val noteHit = listOf("advert", "sponsor", "consent", "recommend", "推送", "广告").any { it in note }
    val pkgHit = listOf("advert", "sponsor", "adserver", "adsdk", ".ad.", ".ads", "push").any { it in pkg }
    return noteHit || pkgHit
}

/** 去广告里必须跳过的包：声明 HOME 的、关机/待机/屏保关键包、我们自己或替身的。 */
private fun adSkipReason(packageName: String, homes: Set<String>): String? = when {
    packageName in homes -> "声明了 HOME（桌面）"
    packageName.startsWith("app.orchard.") || packageName == "com.ts.launcher" -> "我们自己/替身的包"
    isPowerCritical(packageName) -> "关机/待机/屏保关键包"
    else -> null
}

/** 解析后的版本：主版本段 + testN（-guard 后缀只用于变体，不参与新旧比较）。 */
private data class ParsedVersion(val main: List<Int>, val test: Int?)

/** 桌面启动验证结果：是否通过 + 前台组件 + pid 原始值（结论行带证据用）。 */
private data class DesktopCheck(val alive: Boolean, val focus: String, val pid: String)

private fun parseVersion(v: String?): ParsedVersion? {
    if (v.isNullOrBlank()) return null
    val s = v.trim().replace(Regex("-guard", RegexOption.IGNORE_CASE), "")
    val parts = s.split("-")
    val mainStr = parts.firstOrNull().orEmpty()
    val segments = mainStr.split(".")
    if (segments.isEmpty() || segments.any { it.toIntOrNull() == null }) return null
    val main = segments.map { it.toInt() }
    val tag = parts.drop(1).joinToString("-")
    val test = Regex("test(\\d+)", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
    return ParsedVersion(main, test)
}

/** 版本比较（纯函数，不记日志）：负数=电视旧，0=相同，正数=电视新；解析不了返回 null。 */
private fun compareVersionsPure(installed: String?, bundled: String): Int? {
    val inst = parseVersion(installed)
    val bund = parseVersion(bundled)
    if (inst == null || bund == null) return null
    val len = maxOf(inst.main.size, bund.main.size)
    for (i in 0 until len) {
        val a = inst.main.getOrElse(i) { 0 }
        val b = bund.main.getOrElse(i) { 0 }
        if (a != b) return a.compareTo(b)
    }
    val it = inst.test
    val bt = bund.test
    return when {
        it == null && bt == null -> 0
        // 同号时 test 包算「后出的」：1.4.6-test1 比 1.4.6 新，这样测试包能在线提示更新；
        // 反过来（电视上是 test、线上是正式）也判成电视更新，不会让人被降级。
        it == null -> -1
        bt == null -> 1
        else -> it.compareTo(bt)
    }
}

private const val MAX_LOG_LINES = 160
private const val DOUYIN_ID = "1009301744"
private const val ADB_PORT = 5555
private fun localIpv4Prefix(): String? { val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null; for (nif in interfaces) { if (!nif.isUp || nif.isLoopback) continue; for (address in nif.inetAddresses) if (address is Inet4Address && !address.isLoopbackAddress && !(address.hostAddress ?: "").startsWith("169.254.")) return address.hostAddress?.substringBeforeLast('.') } ; return null }
private fun isPortOpen(host: String, port: Int, timeoutMs: Int = 350): Boolean = try { Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs); true } } catch (_: Exception) { false }
private fun loadHistory(prefs: SharedPreferences): List<String> = prefs.getString(KEY_HISTORY, "").orEmpty().split('\n').filter { it.isNotBlank() }.take(MAX_HISTORY)

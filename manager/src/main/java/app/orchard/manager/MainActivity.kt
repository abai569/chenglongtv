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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
                        .apply()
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

/** 橙龙桌面的启动 Activity 名（Lite 版不一样）。纯函数，放顶层供各处复用。 */
private fun orchardActivityName(packageName: String): String =
    if (packageName.endsWith(".lite")) "app.orchard.tv.lite.HomeActivity" else "app.orchard.tv.MainActivity"

private enum class Page { HOME, DESKTOP, SERIES, LAUNCHERS, ADB_GUIDE }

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
    return result
        .focusable(enabled)
        .clickable(enabled = enabled, onClick = onClick)
        .then(if (tv && focused) Modifier.border(2.dp, Orange, shape) else Modifier)
}
private data class Confirm(val title: String, val message: String, val action: suspend () -> Unit)
private data class Feature(val title: String, val subtitle: String, val glyph: String, val color: Color)

private val features = listOf(
    Feature("安装/卸载橙龙桌面", "装、卸、被抢回一键修，都在这", "launcher", Color(0xFFF97316)),
    Feature("安装橙龙系列软件", "橘果TV、橙龙输入法，点进去装", "series", Color(0xFF8B5CF6)),
    Feature("电视原生系统管理", "清理预装、开关原厂桌面、防黑屏还原", "native", Color(0xFF10B981)),
    Feature("推送软件到电视", "选手机里的安装包，点一个就装", "apk", Color(0xFF6366F1)),
    Feature("恢复电视原生系统", "预装全启用、桌面设回原厂、卸载橙龙桌面", "backup", Color(0xFF64748B)),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ManagerScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val handler = remember { Handler(Looper.getMainLooper()) }
    val logs = remember { mutableStateListOf<String>() }
    var waitingManualInstall by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>().apply { addAll(loadHistory(prefs)) } }
    val installed = remember { mutableStateMapOf<String, String?>() }
    /** 电视上各包的真实 versionCode：新旧以它为准，versionName 的 test 序号只在拿不到 code 时兜底。 */
    val installedCodes = remember { mutableStateMapOf<String, Long?>() }
    val launchers = remember { mutableStateListOf<String>() }
    val found = remember { mutableStateListOf<String>() }
    var page by remember { mutableStateOf(Page.HOME) }
    var currentHome by remember { mutableStateOf("") }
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
    var cleanupShowAll by remember { mutableStateOf(false) }
    var showLogSheet by remember { mutableStateOf(false) }
    var historyExpanded by remember { mutableStateOf(false) }
    var showPairing by remember { mutableStateOf(false) }
    var guideBrand by remember { mutableStateOf("") }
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
    var exportDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    /** 在线清单（进「橙龙系列软件」页时后台拉一次，拉不到就回退内置）。 */
    var onlinePackages by remember { mutableStateOf<List<OnlinePackage>>(emptyList()) }
    /** 在线清单三态：还没拉 / 正在拉 / 就绪 / 拉失败。 */
    var onlineState by remember { mutableStateOf(OnlineState.IDLE) }
    /** 工具自身升级：发现的新版本 + 更新卡片/下载状态。 */
    var updateFound by remember { mutableStateOf<ManagerUpdate?>(null) }
    var showUpdateCard by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf<Float?>(null) }
    var updateFile by remember { mutableStateOf<File?>(null) }
    var lastDownloadLog by remember { mutableStateOf(0L) }
    /** 只在电视上主动把焦点放到首页第一个可点元素；手机不抢焦点，保持原样。 */
    val pageFocusRequester = remember { FocusRequester() }
    val tvMode = isTvMode()
    var adPlan by remember { mutableStateOf<AdPlan?>(null) }
    var adSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSystemTune by remember { mutableStateOf(false) }

    BackHandler {
        if (showLogSheet) showLogSheet = false
        else if (page != Page.HOME) page = Page.HOME
        else {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastBackAt < 2000L) (context as? android.app.Activity)?.finish()
            else { lastBackAt = now; Toast.makeText(context, "再按一次退出", Toast.LENGTH_SHORT).show() }
        }
    }

    fun log(message: String) {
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

    /** 抓取电视日志：本工具相关证据 + 系统错误 + 过滤噪音后的主日志 + 崩溃 + 装的哪版 + 系统信息 + 存储权限。 */
    suspend fun collectTvLog(active: AdbClient): String = buildString {
        fun add(text: String) { if (text.isNotBlank()) appendLine(text) }
        add("=== 本工具相关日志 ===")
        val related = runCatching { active.shell("logcat -d -t 2000 | grep -iE 'orchard|app\\.orchard|AndroidRuntime|FATAL|avc: denied.*orchard'").trim() }.getOrDefault("")
        add(related.ifBlank { "· 没抓到本工具相关日志" })
        appendLine()
        add("=== 系统错误（崩溃/权限）===")
        val sysErr = runCatching { active.shell("logcat -d -t 2000 | grep -iE 'avc: denied|FATAL|ANR in' | head -40").trim() }.getOrDefault("")
        add(sysErr.ifBlank { "· 没抓到系统错误" })
        appendLine()
        add("=== 电视日志（最近 300 行，已过滤厂商噪音）===")
        val filtered = runCatching { active.shell("logcat -d -t 1500 | grep -viE 'libBugly|linker  :|binder_server|memtrack|sched_setscheduler|TvSymbolRecognize' | tail -300").trim() }.getOrDefault("")
        add(filtered.ifBlank { "· 过滤后没有日志" })
        appendLine()
        add("=== 崩溃缓冲区 ===")
        val crash = runCatching { active.shell("logcat -d -b crash -t 200").trim() }.getOrDefault("")
        add(if (crash.isBlank()) "· crash 缓冲区为空" else crash)
        appendLine()
        add("=== 电视上装的橙龙桌面 ===")
        val ver = runCatching { active.shell("dumpsys package app.orchard.tv 2>/dev/null | grep -E 'versionName|versionCode|codePath'").trim() }.getOrDefault("")
        add(ver.ifBlank { "· 没装橙龙桌面" })
        appendLine()
        add("=== 系统信息 ===")
        add("橙龙桌面工具: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        listOf("ro.build.version.release", "ro.build.version.sdk", "ro.product.cpu.abi").forEach { prop ->
            add("$prop=${runCatching { active.shell("getprop $prop").trim() }.getOrDefault("")}")
        }
        add(runCatching { active.shell("dumpsys meminfo 2>/dev/null | head -5").trim() }.getOrDefault(""))
        appendLine()
        add("=== 存储与权限 ===")
        add(runCatching { active.shell("df /data /sdcard 2>/dev/null").trim() }.getOrDefault(""))
        add(runCatching { active.shell("id 2>/dev/null").trim() }.getOrDefault(""))
        add(runCatching { active.shell("ls -ld /data/local/tmp /sdcard/Download 2>&1").trim() }.getOrDefault(""))
        add(runCatching { active.shell("ls -l /data/local/tmp 2>/dev/null | head -20").trim() }.getOrDefault(""))
        add(runCatching { active.shell("pm list packages 2>/dev/null | grep -iE 'tcl|install' | head -20").trim() }.getOrDefault(""))
        add(runCatching { active.shell("getprop 2>/dev/null | grep -iE 'tcl|ro.build.version' | head -20").trim() }.getOrDefault(""))
        add("=== 结束 ===")
    }

    /** 启动诊断：装上了但打开就闪退时，抓包信息 + 启动 + crash/logcat，返回整段文本。 */
    suspend fun collectLaunchDiagnosis(active: AdbClient): String = buildString {
        fun add(text: String) { if (text.isNotBlank()) appendLine(text) }
        val pkg = "app.orchard.tv"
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

    /** 读桌面诊断版写下的崩溃文件（/sdcard/orchard-crash.txt），返回全文。 */
    suspend fun collectDesktopCrashLog(active: AdbClient): String = buildString {
        val pkg = "app.orchard.tv"
        appendLine("=== 桌面崩溃日志开始 ===")
        runCatching { active.shell("am force-stop $pkg") }
        runCatching { active.shell("am start -W -n $pkg/app.orchard.tv.MainActivity 2>&1") }
        kotlinx.coroutines.delay(2000)
        val content = runCatching {
            active.shell("cat /sdcard/orchard-crash.txt 2>/dev/null").trim()
                .ifBlank { active.shell("cat /storage/emulated/0/orchard-crash.txt 2>/dev/null").trim() }
        }.getOrDefault("")
        if (content.isBlank()) {
            appendLine("· 没读到桌面崩溃日志（桌面还没装诊断版？）")
        } else {
            content.lineSequence().forEach { line -> if (line.isNotBlank()) appendLine(line) }
        }
        appendLine("=== 结束 ===")
    }

    /** 传输通道体检文本（装不上包时看这条，能定位哪条通道通、哪条不通）。 */
    suspend fun collectTransportHealth(active: AdbClient): String = "=== 传输通道体检 ===\n" + active.healthCheck()

    /**
     * G 版守护体检：客户点一下就跑完，不用敲命令。
     * 依次查无障碍绑定 / 悬浮窗权限 / 守护进程，再实测按 Home；缺的自动修，最后给出人话结论。
     * 全程只读 + 必要修复（写无障碍、放行悬浮窗、拉起进程），不卸载、不改默认桌面、不动其他 App。
     * 返回报告文本，adb 原文附在最后。
     */
    suspend fun runGuardCheckup(active: AdbClient): String = buildString {
        val pkg = "app.orchard.tv"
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

        // ④ 实测按 Home：前后各读一次 mResumedActivity。
        log("· 体检 4/4：实测按 Home 键")
        add("【4/4 实测按 Home】")
        fgBefore = withContext(Dispatchers.IO) {
            runCatching { active.shell("dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity").trim() }.getOrDefault("")
        }
        add("按 Home 前：${fgBefore.ifBlank { "读不到前台" }}")
        runCatching { active.shell("input keyevent KEYCODE_HOME") }
        kotlinx.coroutines.delay(2000)
        fgAfter = withContext(Dispatchers.IO) {
            runCatching { active.shell("dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity").trim() }.getOrDefault("")
        }
        add("按 Home 后：${fgAfter.ifBlank { "读不到前台" }}")
        homeOk = fgAfter.contains(pkg)
        if (homeOk) {
            log("✓ 按 Home 能回橙龙桌面")
            add("✓ 守护正常：按 Home 回到了橙龙桌面")
        } else {
            log("✗ 按 Home 没回橙龙桌面")
            add("✗ 守护没顶住：按 Home 后是 ${fgAfter.ifBlank { "读不到前台" }}")
        }
        appendLine()

        // ⑤ 结论：三项检查 + 实测，直接告诉客户卡在哪。
        add("=== 体检结论 ===")
        val causes = mutableListOf<String>()
        if (!accOk) causes += "无障碍没绑定（守护服务没被系统启用）"
        if (!overlayOk) causes += "悬浮窗被拒（Android 14 后台拉起桌面要靠它）"
        if (!pidOk) causes += "守护进程没起来"
        if (homeOk) {
            add("✓ 守护正常：按 Home 能回橙龙桌面")
        } else if (causes.isEmpty()) {
            add("✗ 三项检查都正常，但按 Home 还是没顶住")
            add("  可能是固件拦了后台拉起，或者桌面刚被系统杀掉。先把电视重启一次再点一次体检；还不行把这份报告发给我。")
        } else {
            add("✗ 卡在：${causes.joinToString("；")}")
            add("  上面标 ✗ 的项已经自动尝试修过，修完请再点一次「G 版守护体检」确认。")
        }
        if (!homeOk && fgAfter.isNotBlank() && !fgAfter.contains(pkg)) {
            add("  按 Home 后前台：${fgAfter.take(160)}")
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
        add("mResumedActivity（按 Home 前）=${fgBefore.ifBlank { "空" }}")
        add("mResumedActivity（按 Home 后）=${fgAfter.ifBlank { "空" }}")
        add("=== 结束 ===")
    }

    /** 把抓到的文本丢进日志弹窗，同时往运行日志写一行「已抓取（N 行）」。 */
    fun runExportAction(title: String, verb: String, action: suspend (AdbClient) -> String) {
        val active = client ?: return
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

    LaunchedEffect(Unit) {
        log("· 橙龙桌面工具 ${BuildConfig.VERSION_NAME}（versionCode ${BuildConfig.VERSION_CODE}）")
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
            if (update != null && update.versionCode > BuildConfig.VERSION_CODE && update.versionCode > skipped) {
                updateFound = update
                log("· 发现新版本 ${update.versionName}，点底部版本号可以看更新内容")
            }
        }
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
            log("· 在线清单没拉到：输入法/橘果/答题暂时装不了，桌面照常能装")
        }
    }

    fun retryOnlineCatalog() {
        if (onlineState == OnlineState.LOADING) return
        scope.launch { loadOnlineCatalog() }
    }

    // 只有电视上才主动抢焦点；手机上不抢，避免出现不该有的焦点框。
    LaunchedEffect(page, tvMode) {
        if (tvMode) {
            kotlinx.coroutines.delay(150)
            runCatching { pageFocusRequester.requestFocus() }
        }
    }

    // 进「橙龙系列软件」页时后台拉在线清单；失败可以重试，桌面三件套不受影响。
    LaunchedEffect(page) {
        if (page == Page.SERIES && onlineState != OnlineState.LOADING && onlinePackages.isEmpty()) {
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
            active.homeComponents().filterNot { it.startsWith("app.orchard.tv") || it.startsWith("com.ts.launcher/") }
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
                val rest = current.split(':').filter { it.isNotBlank() && !it.startsWith("app.orchard.tv") }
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
                    val keepEnabled = setOf("android", "com.android.systemui", "com.android.settings", "app.orchard.tv", "app.orchard.tv.lite", "com.ts.launcher")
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
            runCatching { "app.orchard.tv" in active.installedPackages() || "app.orchard.tv.lite" in active.installedPackages() }.getOrDefault(false)
        }
        if (orchardInstalled) return true
        val others = withContext(Dispatchers.IO) {
            runCatching { active.homePackages().filterNot { it == excluding || it == "com.ts.launcher" } }.getOrDefault(emptyList())
        }
        return others.isNotEmpty()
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
                refreshDefaultHome(active)
                turnOffOrchardGuard(active)
                log("· 橙龙桌面开机守护已关闭")
                // 标准版和 Lite 版都可能装着，两个都卸。卸载前先备份 APK，装坏了能滚回去。
                var anySuccess = false
                for (pkg in listOf("app.orchard.tv", "app.orchard.tv.lite")) {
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
            "按顺序做：① 默认桌面设回原厂桌面 ② 移除 Home 键替身 ③ 关掉橙龙桌面的开机守护 ④ 撤掉给橙龙桌面的 ADB 授权 ⑤ 启用所有被停用的预装 ⑥ 确保系统安装器启用 ⑦ 卸载橙龙桌面。做完电视回到我们动手之前的样子。",
            suspend {
                // 原厂桌面可能被我们自己停用过，这时 query-activities 查不到它（已停用的组件不返回）。
                val original = findOriginalHome(active)
                    ?: throw AdbException("没读到原厂桌面，先别继续，避免黑屏")
                withContext(Dispatchers.IO) { runCatching { active.setPackageEnabled(original.substringBefore('/'), true) } }
                withContext(Dispatchers.IO) { active.restoreHome(original) }
                log("✓ 默认桌面已设回：$original")

                if (withContext(Dispatchers.IO) { runCatching { "com.ts.launcher" in active.installedPackages() }.getOrDefault(false) }) {
                    withContext(Dispatchers.IO) { runCatching { active.shell("pm uninstall --user 0 com.ts.launcher", AdbClient.INSTALL_TIMEOUT_MS) } }
                    log("· Home 键替身已移除")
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
                    .filter { it !in keepEnabled && !it.startsWith("app.orchard.tv") && it != "com.ts.launcher" }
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
                for (pkg in listOf("app.orchard.tv", "app.orchard.tv.lite")) {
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
    suspend fun detectHomeWhitelist(active: AdbClient) {
        if (homeWhitelist()) return
        val pkgs = withContext(Dispatchers.IO) { runCatching { active.shell("pm list packages 2>/dev/null").trim() }.getOrDefault("") }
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
                val vInfo = withContext(Dispatchers.IO) { active.installedVersionInfo(spec.packageName) }
                val version = vInfo.first
                installed[spec.packageName] = version
                installedCodes[spec.packageName] = vInfo.second
                if (version == null) {
                    val present = withContext(Dispatchers.IO) { active.isPackageInstalled(spec.packageName) }
                    if (present) log("· ${spec.name} 装上了但读不到版本号，先不当未安装")
                }
            }
            // 变体识别：guard 版（versionName 带 -guard）还是标准版，以及现在有没有桌面身份。
            guardMode = withContext(Dispatchers.IO) { runCatching { active.isGuardVariant() }.getOrDefault(false) }
            desktopHasHome = withContext(Dispatchers.IO) { runCatching { active.hasHomeIdentity("app.orchard.tv") }.getOrDefault(false) }
        }
    }

    /** 在线清单里找和这个内置 spec 对应的在线版本（桌面按 standard/guard/lite 区分）。 */
    fun onlineFor(spec: SoftwareSpec): OnlinePackage? {
        val wantVariant = when {
            spec.assetName.contains("lite", true) -> "lite"
            spec.assetName.contains("guard", true) -> "guard"
            spec.assetName.contains("standard", true) -> "standard"
            else -> null
        }
        return onlinePackages.firstOrNull { p ->
            p.packageName == spec.packageName && (wantVariant == null || p.variant == wantVariant)
        }
    }

    /** 这个包是不是只有在线版（assets 里只留桌面三件套）。 */
    fun isOnlineOnly(spec: SoftwareSpec): Boolean = !spec.assetName.startsWith("orchard-tv")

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

    /**
     * 取安装计划：在线版本比内置新就先下载（校验过才用），否则读内置 assets。
     * 只在线版的软件（输入法/橘果/答题）没网时明确报「需要联网」，不假装能装。
     */
    suspend fun readPlanSmart(spec: SoftwareSpec): InstallPlan {
        val online = onlineFor(spec)
        // 只在线版的包（输入法/橘果/答题）只要拿到清单就走下载，不受「版本更高」限制。
        if (online != null && (isOnlineOnly(spec) || online.versionCode > spec.bundledCode)) {
            log("· 在线有 ${spec.name} ${online.versionName}（内置 ${spec.bundledVersion}），先下载")
            val file = OnlineCatalog.download(online.file, OnlineCatalog.cacheDir(context)) { done, total ->
                reportDownload(spec.name, done, total)
            }
            log("✓ ${spec.name} 下载完成并校验通过（${sizeText(file.length())}）")
            val onlineSpec = spec.copy(
                bundledVersion = if (online.variant == "guard") "${online.versionName}-guard" else online.versionName,
                bundledCode = online.versionCode,
            )
            val plan = OrangeInstaller.readPlanFromBytes(context, onlineSpec, file.readBytes())
            if (plan.packageName != spec.packageName) throw AdbException("下载的包不是${spec.name}（实际 ${plan.packageName}）")
            return plan
        }
        if (isOnlineOnly(spec)) {
            throw AdbException("${spec.name}改成在线安装了，现在拉不到在线清单。检查手机网络后再点一次")
        }
        return withContext(Dispatchers.IO) { OrangeInstaller.readPlan(context, spec) }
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
                val file = OnlineCatalog.download(update.file, OnlineCatalog.updateDir(context)) { done, total ->
                    handler.post { updateProgress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null }
                    reportDownload("橙龙桌面工具 ${update.versionName}", done, total)
                }
                updateFile = file
                updateProgress = null
                log("✓ 下载完成，点「安装」就能装（原来的数据都在）")
            } catch (error: Exception) {
                updateProgress = null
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
    fun compareInstalled(installedName: String?, installedCode: Long?, spec: SoftwareSpec): Int {
        // 在线版本更高时以在线为准，界面上的「可更新到」才和点下去装的一致。
        val online = onlineFor(spec)
        val bestCode = maxOf(spec.bundledCode, online?.versionCode ?: 0L)
        val bestName = if ((online?.versionCode ?: 0L) > spec.bundledCode) online!!.versionName else spec.bundledVersion
        if (installedCode != null && installedCode > 0 && bestCode > 0) {
            return installedCode.compareTo(bestCode)
        }
        return compareVersions(installedName, bestName)
    }

    fun refreshLaunchers(active: AdbClient) {
        scope.launch {
            launchers.clear()
            launchers.addAll(withContext(Dispatchers.IO) { active.homePackages().filterNot { it.startsWith("app.orchard.tv") } })
        }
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
                log("· 橙龙桌面工具 ${BuildConfig.VERSION_NAME}（versionCode ${BuildConfig.VERSION_CODE}）")
                log("   稳稳的 ✓")
                log("✓ ${info.brand} ${info.model} · Android ${info.androidVersion}（SDK ${info.sdk}）")
                val activeNow = candidate!!
                refreshDefaultHome(activeNow)
                // 连接后轻量能力探测：一句话交代这台电视有哪些传输工具、sync 能不能用。
                val transportProbe = withContext(Dispatchers.IO) { runCatching { activeNow.probeTransport() }.getOrDefault("传输探测失败") }
                log("· $transportProbe")
                // 变体识别：guard 版（守护模式）还是标准版，以及现在有没有桌面身份。
                guardMode = withContext(Dispatchers.IO) { runCatching { activeNow.isGuardVariant() }.getOrDefault(false) }
                desktopHasHome = withContext(Dispatchers.IO) { runCatching { activeNow.hasHomeIdentity("app.orchard.tv") }.getOrDefault(false) }
                standinInstalled = withContext(Dispatchers.IO) { runCatching { "com.ts.launcher" in activeNow.installedPackages() }.getOrDefault(false) }
                when {
                    guardMode -> log("· 已装橙龙桌面是 guard 版（守护模式，无桌面身份，原厂桌面保留）")
                    desktopHasHome -> log("· 已装橙龙桌面是标准版（有桌面身份）")
                }
                val topNow = withContext(Dispatchers.IO) {
                    runCatching { activeNow.shell("dumpsys activity activities | grep -m1 topResumedActivity").trim() }.getOrDefault("")
                }.substringAfter("topResumedActivity=", "").trim().take(90)
                if (topNow.isNotBlank()) log("· 当前前台：$topNow")
                refreshVersions(candidate!!)
                // 连接后探测桌面白名单固件（homewhitelist），命中后续不再引导替身/设默认桌面。
                detectHomeWhitelist(candidate!!)
                val profile: DeviceMatch? = withContext(Dispatchers.IO) {
                    val active = candidate!!
                    DeviceProfiles.match(
                        context, active.installedPackages(), active.homePackages().toSet(), active.inputMethodPackages(),
                        aliases = listOfNotNull(info.deviceCode, info.model), disabledPackages = active.disabledPackages().toSet(),
                    )
                }
                if (profile == null) log("· 暂无本机型专属档案（内置库含 442 台电视 / 10040 条标注）")
                else if (profile.candidates.isEmpty()) log("· 已识别机型：${profile.tv}（预装都清过了，没剩可停用的）")
                else log("· 已识别机型：${profile.tv}（命中 ${profile.candidates.size} 个可清理预装）")
                log("→ 接下来可以「安装橙龙桌面」或「清理预装」，随便点一个")
            } catch (error: Exception) {
                candidate?.close()
                val reason = error.message ?: error.javaClass.simpleName
                if (!tlsMode && reason.contains("无线调试")) {
                    // 这个端口是 _adb-tls-connect，本来就是加密的：自动换加密方式再连一次。
                    log("· 这是无线调试的加密端口，自动改用加密方式重连")
                    retryAsTls = true
                } else if (tlsMode) {
                    status = "连接失败"
                    log("✗ 连接失败：$reason")
                    log("这台电视要走无线调试配对：电视上打开「使用配对码配对设备」，")
                    log("把屏幕上那个「IP:端口」和 6 位配对码填进上面的「配对」，配对完会自动连上")
                    // 直接打开配对弹窗，IP 先填好，用户只要补配对端口和 6 位码。
                    pairingAddress = "$host:"
                    showPairing = true
                } else {
                    status = "连接失败"
                    log("✗ 连接失败：$reason")
                    log("建议：电视「无线调试/ADB 调试」的端口是不是屏幕上显示的那个，新款电视端口是随机的，每次开机可能变")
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
            scanning = false
            if (all.isNotEmpty()) {
                showDevicePicker = true
                log("发现 ${all.size} 台设备，等待选择")
            } else {
                status = "未找到设备"
                Toast.makeText(context, "未找到电视，请确认同一 Wi-Fi 并开启网络 ADB", Toast.LENGTH_LONG).show()
                log("没找到开放 5555 的电视，也没收到无线调试广播")
            }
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

    fun runAction(action: suspend (AdbClient) -> Unit) {
        val active = client ?: return
        scope.launch {
            busy = true
            try { withContext(Dispatchers.IO) { action(active) } }
            catch (error: Exception) { log("✗ 操作失败：${describeError(error)}") }
            finally { busy = false }
        }
    }

    fun scanForPreloads(active: AdbClient) {
        scope.launch {
            busy = true
            cleanupShowAll = false
            try {
                log("· 正在比对这台电视的已装应用")
                val match = withContext(Dispatchers.IO) {
                    DeviceProfiles.match(
                        context, active.installedPackages(), active.homePackages().toSet(), active.inputMethodPackages(),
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
                    cleanupCandidate = match
                    log("· 已识别机型：${match.tv}（命中 ${match.candidates.size} 个可清理预装）")
                }
            } catch (error: Exception) {
                log("机型识别失败：${error.message ?: error.javaClass.simpleName}")
            } finally { busy = false }
        }
    }

    fun confirmCleanup(match: DeviceMatch) {
        cleanupShowAll = false
        val skipped = match.candidates.filter { isPowerCritical(it.packageName) }
        val todo = match.candidates.filterNot { isPowerCritical(it.packageName) }
        confirm = Confirm(
            "清理无用预装",
            "识别为 ${match.tv}。只停用（pm disable-user），不卸载，随时可以恢复。" +
                if (skipped.isEmpty()) "" else "\n另外 ${skipped.size} 个包关系到关机/待机（${skipped.joinToString("、") { it.packageName }}），已跳过不动。",
        ) {
            var succeeded = 0
            var failed = 0
            skipped.forEach { log("跳过关机相关 ${it.packageName}，没动它") }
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
            log("✓ 已停用 $succeeded 个预装，跳过 ${skipped.size} 个（关机相关），失败 $failed 个")
            cleanupCandidate = null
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
                val homes = withContext(Dispatchers.IO) { active.homePackages().toSet() }
                val fromA = AD_PACKAGE_LIST_A.filter { it.packageName in installedPkgs }
                val fromBList = AD_PACKAGE_LIST_B.filter { it.packageName in installedPkgs }
                val match = withContext(Dispatchers.IO) {
                    DeviceProfiles.match(
                        context, installedPkgs, homes, active.inputMethodPackages(),
                        aliases = deviceAliases(), disabledPackages = active.disabledPackages().toSet(),
                    )
                }
                val fromHeuristic = match?.candidates?.filter { looksAd(it) } ?: emptyList()
                val fromB = (fromBList + fromHeuristic).distinctBy { it.packageName }
                val skipped = mutableListOf<Pair<String, String>>()
                fun keep(c: CleanupPackage): Boolean {
                    val reason = adSkipReason(c.packageName, homes)
                    if (reason != null) { skipped += c.packageName to reason; return false }
                    return true
                }
                val candidatesA = fromA.filter { keep(it) }
                val candidatesB = fromB.filter { keep(it) }
                adPlan = AdPlan(candidatesA, candidatesB, skipped)
                adSelected = candidatesA.map { it.packageName }.toSet()
                log("· 去广告：建议停用 ${candidatesA.size} 个，可选 ${candidatesB.size} 个，跳过 ${skipped.size} 个")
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
                for (pkg in selected) {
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

    /** ① 私有 DNS 去广告：读原值 → 设 AdGuard → 回查。 */
    suspend fun applyPrivateDns(active: AdbClient) {
        val host = "dns.adguard-dns.com"
        val modeBefore = getSetting(active, "global private_dns_mode")
        val specBefore = getSetting(active, "global private_dns_specifier")
        prefs.edit().putString(sysKey("dns_mode"), modeBefore).putString(sysKey("dns_spec"), specBefore).apply()
        log("· 私有 DNS 原值：mode=${if (modeBefore == "null") "(未设)" else modeBefore}，spec=${if (specBefore == "null") "(无)" else specBefore}")
        setSetting(active, "global private_dns_mode", "hostname")
        setSetting(active, "global private_dns_specifier", host)
        val modeAfter = getSetting(active, "global private_dns_mode")
        val specAfter = getSetting(active, "global private_dns_specifier")
        log("· 私有 DNS 回查：mode=$modeAfter，spec=$specAfter")
        if (modeAfter == "hostname" && specAfter == host) log("✓ 私有 DNS 已生效（$host）")
        else log("· 私有 DNS 没完全生效（部分 ROM 不认 hostname 模式）")
    }

    /** ① 还原私有 DNS。 */
    suspend fun restorePrivateDns(active: AdbClient) {
        val modeBefore = prefs.getString(sysKey("dns_mode"), "null") ?: "null"
        val specBefore = prefs.getString(sysKey("dns_spec"), null)
        if (modeBefore == "null" || modeBefore.isBlank()) deleteSetting(active, "global private_dns_mode")
        else setSetting(active, "global private_dns_mode", modeBefore)
        if (specBefore.isNullOrBlank() || specBefore == "null") deleteSetting(active, "global private_dns_specifier")
        else setSetting(active, "global private_dns_specifier", specBefore)
        val modeAfter = getSetting(active, "global private_dns_mode")
        val specAfter = getSetting(active, "global private_dns_specifier")
        log("· 私有 DNS 已还原：mode=${if (modeAfter == "null") "(未设)" else modeAfter}，spec=${if (specAfter == "null") "(无)" else specAfter}")
    }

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

    /** 还原系统级设置（① 私有 DNS + ② 动画；③ 清缓存不用还原）。 */
    suspend fun restoreSystemTune(active: AdbClient) {
        restorePrivateDns(active)
        restoreAnimSpeed(active)
        log("✓ 系统级设置已还原（私有 DNS + 动画速度）")
    }

    suspend fun isTclDevice(active: AdbClient, brand: String): Boolean {
        if (brand.contains("TCL", ignoreCase = true)) return true
        if (device?.model?.contains("TCL", ignoreCase = true) == true) return true
        if (device?.deviceCode?.contains("tcl", ignoreCase = true) == true) return true
        val packages = runCatching { active.installedPackages() }.getOrDefault(emptySet())
        if (listOf("com.tcl.cyberui", "com.tcl.tv", "com.tcl.settings", "com.tcl.systemserver", "com.tcl.ffalcon").any { it in packages }) return true
        return runCatching { active.homePackages().any { it.startsWith("com.tcl.") } }.getOrDefault(false)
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
        withContext(Dispatchers.IO) { runCatching { active.shell("pm disable-user --user 0 com.android.packageinstaller") } }
        lastInstallerDisableOk = withContext(Dispatchers.IO) { packageInstallerDisabled(active) }
        log(if (lastInstallerDisableOk) "✓ ① 系统安装器已禁用（已回查确认在禁用列表）" else "· 系统安装器本来就没被禁用（回查不在禁用列表），继续安装")
        try {
            return withContext(Dispatchers.IO) { install() }
        } finally {
            // 只有确实禁用过才恢复；恢复全程 runCatching，不抛异常。
            if (lastInstallerDisableOk) {
                val ok = withContext(Dispatchers.IO) { restorePackageInstaller(active) }
                log(if (ok) "✓ ④ 系统安装器已恢复（已回查确认在启用列表）" else "· 系统安装器恢复回查没通过，请手动执行：adb shell pm enable com.android.packageinstaller")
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
            "APP_AUTO_START",          // TCL/部分国产固件的自启动开关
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
    }

    /** 验证橙龙桌面能不能起来：轮询最多 15 秒，前台含 app.orchard.tv 或 pidof 有值就算通过。 */
    suspend fun verifyDesktopAlive(active: AdbClient): DesktopCheck {
        val pkg = "app.orchard.tv"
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
        val pkg = "app.orchard.tv"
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
    suspend fun configureGuard(active: AdbClient, full: Boolean): String = withContext(Dispatchers.IO) {
        val pkg = "app.orchard.tv"
        val guard = "$pkg/app.orchard.tv.guard.HomeGuardService"
        val revival = "$pkg/app.orchard.tv.guard.RevivalListener"
        log(if (full) "· 正在写完整守护配置（guard 模式：靠守护顶前台）" else "· 正在开启开机守护（Home Guard）")

        // 权限 + appops（尽力而为）
        listOf(
            "pm grant $pkg android.permission.WRITE_SECURE_SETTINGS",
            "appops set $pkg SYSTEM_ALERT_WINDOW allow",
            "appops set $pkg WRITE_SETTINGS allow",
            "appops set $pkg REQUEST_INSTALL_PACKAGES allow",
            "appops set $pkg GET_USAGE_STATS allow",
            "appops set $pkg android:get_usage_stats allow",
            "appops set $pkg APP_AUTO_START allow",
            "appops set $pkg APP_ASSOC_START allow",
        ).forEach { command -> runCatching { active.shell(command) } }

        // 修 2：写无障碍之前先验证桌面能起来。桌面一启动就崩的话，无障碍服务会吞掉遥控按键，
        // 直接导致遥控器失灵。起不来就跳过守护，绝不写无障碍/通知监听。
        if (!verifyDesktopAlive(active).alive) {
            log("✗ 橙龙桌面启动失败（可能崩溃），已跳过开启守护，避免遥控失灵")
            return@withContext "桌面启动失败，守护未开启（无障碍/通知监听都没写）"
        }

        // 无障碍守护：干净合并（split/filter/distinct，禁止出现 ":xxx"），写完回查，失败明确报。
        mergeSecureList(active, "enabled_accessibility_services", guard)
        active.shell("settings put secure accessibility_enabled 1")

        // 通知监听 RevivalListener：被强杀后由系统重绑复活，同样干净合并。
        mergeSecureList(active, "enabled_notification_listeners", revival)

        // 电池白名单。
        runCatching { active.shell("dumpsys deviceidle whitelist +$pkg", AdbClient.PROBE_TIMEOUT_MS) }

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

        // 回查：无障碍和通知监听是否真的在启用列表里。
        val accNow = runCatching { active.shell("settings get secure enabled_accessibility_services") }.getOrDefault("")
        val notifNow = runCatching { active.shell("settings get secure enabled_notification_listeners") }.getOrDefault("")
        if (!accNow.contains(guard)) log("✗ 守护未绑定：按 Home 会回原桌面，请重装或手动开启无障碍")
        val accOk = accNow.contains(guard)
        val notifOk = notifNow.contains(revival)
        "无障碍${if (accOk) "✓" else "✗"} 通知监听${if (notifOk) "✓" else "✗"}"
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
                    val orchardInstalled = withContext(Dispatchers.IO) { runCatching { "app.orchard.tv" in active.installedPackages() }.getOrDefault(false) }
                    if (!orchardInstalled) throw AdbException("电视上还没装橙龙桌面，先装桌面再装替身")
                    val resolved = withContext(Dispatchers.IO) {
                        runCatching { active.shell("cmd package resolve-activity --brief -n app.orchard.tv/app.orchard.tv.MainActivity").trim() }.getOrDefault("")
                    }
                    val resolveOk = resolved.isNotBlank() && resolved.contains("app.orchard.tv") && !resolved.contains("No activity") && !resolved.contains("not found", true)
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
            val pkg = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21).packageName
            withContext(Dispatchers.IO) { active.setOrchardHome(pkg, orchardActivityName(pkg)) }
            log("· 已将默认桌面设回橙龙桌面")
            val result = withContext(Dispatchers.IO) { active.shell("pm uninstall --user 0 com.ts.launcher", AdbClient.INSTALL_TIMEOUT_MS) }
            log("· 替身移除结果：${result.trim()}")
            standinInstalled = false
            val actual = withContext(Dispatchers.IO) { active.currentHomeComponent() }
            log("· HOME 验证结果：$actual")
            currentHome = actual
            if (!actual.startsWith("app.orchard.tv/")) throw AdbException("橙龙桌面未通过 HOME 验证")
            log("✓ Home 键替身已移除，橙龙桌面已恢复")
        })
    }

    /** 装完之后统一做后续：桌面设默认+开守护+拉起；输入法提示去点设默认；其它只报结果。 */
    suspend fun postInstall(active: AdbClient, spec: SoftwareSpec, plan: InstallPlan) {
        // 紧急复原后包可能被禁用，装完确保重新启用（纯尽力），否则 am start 会报 not enabled。
        withContext(Dispatchers.IO) { runCatching { active.shell("pm enable ${spec.packageName}") } }
        val vInfo = withContext(Dispatchers.IO) { runCatching { active.installedVersionInfo(spec.packageName) }.getOrNull() }
        installed[spec.packageName] = vInfo?.first
        installedCodes[spec.packageName] = vInfo?.second
        when (spec.packageName) {
            "app.orchard.tv", "app.orchard.tv.lite" -> {
                val pkg = spec.packageName
                withContext(Dispatchers.IO) {
                    runCatching { active.setOrchardHome(pkg, orchardActivityName(pkg)) }
                        .onFailure { log("· 设默认桌面失败：${it.message ?: it.javaClass.simpleName}") }
                    val home = runCatching { active.currentHomeComponent() }.getOrDefault("")
                    log(if (home.startsWith("$pkg/")) "✓ 默认桌面已设为${spec.name}" else "· 默认桌面没设上，当前 HOME：${home.ifBlank { "未知" }}")
                    if (pkg.endsWith(".lite")) {
                        log("· Lite 版没有开机守护，跳过这一步")
                    } else {
                        runCatching { enableHomeGuard(active) }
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
                    log("✓ 全部完成 · 电视上已经在跑橙龙桌面了，按 Home 也能回到它")
                    withContext(Dispatchers.Main) { Toast.makeText(context, "完成：橙龙桌面已在电视上启动", Toast.LENGTH_LONG).show() }
                } else {
                    log("✗ 桌面没接管成功：HOME=${takeover.first.ifBlank { "未知" }}，前台=${takeover.second.ifBlank { "未知" }}")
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

    /** 判断安装计划是不是 guard 包：versionName 含 guard（不限横杠），或 spec 是内置 guard、assetName 含 guard。 */
    fun isGuardApk(plan: InstallPlan): Boolean {
        if (plan.packageName != "app.orchard.tv") return false
        val guard = plan.versionName.lowercase().contains("guard") ||
            plan.spec === OrangeInstaller.desktopGuard ||
            plan.spec.assetName.lowercase().contains("guard")
        log(if (guard) "· 判定安装包为 guard 版（versionName=${plan.versionName}）" else "· 判定安装包为标准版（versionName=${plan.versionName}）")
        return guard
    }

    /** 安装变体标签，与控制中心 -G/-S 一致。 */
    fun variantLabel(plan: InstallPlan): String = when {
        plan.packageName == "app.orchard.tv.lite" -> "lite"
        plan.versionName.lowercase().contains("guard") || plan.spec.assetName.lowercase().contains("guard") -> "guard（-G）"
        else -> "standard（-S）"
    }

    /**
     * 自动装主页替身（guard 模式用）：校验目标组件 → 推装 → 引导选默认 → 轮询验证。
     * 返回替身状态结论（"已生效" 或 "未生效（原因）"）。桌面起不来时绝不装替身。
     */
    suspend fun installStandinAuto(active: AdbClient): String {
        val pkg = "app.orchard.tv"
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
            runCatching { active.shell("cmd package resolve-activity --brief -n $pkg/app.orchard.tv.MainActivity").trim() }.getOrDefault("")
        }
        val resolveOk = resolved.isNotBlank() && resolved.contains("app.orchard.tv") && !resolved.contains("No activity") && !resolved.contains("not found", true)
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
        val pkg = "app.orchard.tv"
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
        withContext(Dispatchers.IO) { runCatching { active.shell("am start -n $pkg/app.orchard.tv.MainActivity") } }
        kotlinx.coroutines.delay(1500)
        val resumed = withContext(Dispatchers.IO) { runCatching { active.resumedActivity() }.getOrDefault("") }
        log("· 前台验证（mResumedActivity）：${resumed.ifBlank { "读不到" }}")
        if (resumed.contains(pkg)) log("✓ 守护已把橙龙桌面顶到前台") else log("· 前台还不是橙龙桌面（${resumed.take(80).ifBlank { "未知" }}），守护开着会自己顶上去")
        // 自动装主页替身（硬约束：桌面起得来才装；固件策略阻止时直接跳过）。
        val standin = if (pureGuardOnly()) {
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
            if (guardMode) "这台是 guard 版，没有桌面身份。点确认：验证桌面能起来 → 确保主页替身已装并引导设默认 → 重写守护配置，把 Home 键修回橙龙桌面。"
            else "把橙龙桌面设为默认 HOME，验证前台已经切到它，再开启开机守护。装完或重启后被原厂桌面抢回去时用这个。",
            suspend {
                val pkg = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21).packageName
                if (guardMode) {
                    // 桌面起不来就停：不装替身、不开守护，避免遥控失灵 / 白屏。
                    if (!verifyDesktopAlive(active).alive) {
                        log("✗ 桌面启动失败，已取消修复（不装替身、不开守护，避免遥控失灵）")
                        throw AdbException("桌面启动失败，已取消修复")
                    }
                    // 确保主页替身已装（没装就按校验+安装流程装）；固件策略阻止时直接跳过。
                    val standin = if (pureGuardOnly()) {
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
                            log("· Home 键没修到位：主页替身未生效（$standin），守护${if (accOk) "已开启" else "没开全"}。选完替身到「主页替身管理」点「验证替身」")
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
                        log("✓ Home 键已修回橙龙桌面（标准版）")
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

    fun installSpec(spec: SoftwareSpec) {
        val active = client ?: return
        val target = device ?: return
        // 电视上已经装着 guard 版时，直接升级 guard，别再试标准版（Lite 版不受影响）。
        val effective = if (spec.packageName == "app.orchard.tv" && guardMode) OrangeInstaller.desktopGuard else spec
        // 在线清单里有更新版本就按在线版本显示，确认框和实际装的一致。
        val onlineHint = onlineFor(effective)?.takeIf { isOnlineOnly(effective) || it.versionCode > effective.bundledCode }
        val shownVersion = onlineHint?.versionName ?: effective.bundledVersion
        val confirmText = when {
            effective.packageName.startsWith("app.orchard.tv") -> "推送安装 ${effective.name} $shownVersion，装完设成默认桌面、开启开机守护。不动任何预装（清理请去「电视原生系统管理」）。TCL 机型会临时禁用系统安装器，装完自动恢复。"
            effective.packageName == "com.android.tvremoteime" -> "推送安装 ${effective.name} $shownVersion，不会改你的默认输入法（需要的话装完点「设默认」）。TCL 机型会临时禁用系统安装器，装完自动恢复。"
            else -> "推送安装 ${effective.name} $shownVersion。TCL 机型会临时禁用系统安装器，装完自动恢复。"
        }
        confirm = Confirm("安装 ${effective.name}", confirmText, suspend {
            var effectiveSpec = effective
            var effectivePlan = readPlanSmart(effectiveSpec)
            // 连接后可能被推过 guard、guardMode 没刷新：实况再判一次（只针对标准桌面，Lite 不适用）。
            if (spec.packageName == "app.orchard.tv" && !guardMode) {
                val liveGuard = withContext(Dispatchers.IO) { runCatching { active.isGuardVariant() }.getOrDefault(false) }
                if (liveGuard) {
                    effectiveSpec = OrangeInstaller.desktopGuard
                    effectivePlan = readPlanSmart(effectiveSpec)
                    log("· 电视上装的是 guard 版，直接升级 guard 版")
                }
            }
            OrangeInstaller.validate(effectivePlan, target)?.let { throw AdbException(it) }
            if (effectiveSpec.packageName.startsWith("app.orchard.tv")) {
                log("· 想清理预装：去首页「电视原生系统管理」→「清理预装」")
            }
            val tclDevice = withContext(Dispatchers.IO) { isTclDevice(active, target.brand) }
            log("· 开始安装 ${effectiveSpec.name} ${effectiveSpec.bundledVersion}")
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
                // guard 兜底：标准版、电视上没装过、失败不是签名冲突/传输失败时换 guard；固件拒收桌面属性包优先级高于签名冲突。
                val isStandardDesktop = spec.packageName == "app.orchard.tv" && spec.assetName == "orchard-tv-standard-release.apk"
                val standardInstalled = runCatching { active.isPackageInstalled("app.orchard.tv") }.getOrDefault(false)
                if (isStandardDesktop && !standardInstalled && !isTransport && (firmwareBlock || !isSignature)) {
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
                    log("· 电视上装的是「旧签名」的同名应用，签名变了没法覆盖安装。")
                    log("· 必须先卸载旧版；注意卸载会清掉 App 数据——答题解锁的授权码是一次性的，卸载前先确认这个用户已经换过新码。")
                }
                if (!done) {
                    // 固件策略阻止时不再推 /sdcard 让用户手点——那条路也走不通，直接提示。
                    if (firmwareBlock) {
                        log("· 这台电视的固件禁止安装桌面类应用，手动安装也走不通，改用守护模式")
                    } else {
                        val path = withContext(Dispatchers.IO) { OrangeInstaller.stageForManualInstall(active, effectivePlan) }
                        // 包已落到 /sdcard 且校验过：先试静默安装（pm install -r -g）。
                        val silent = withContext(Dispatchers.IO) { OrangeInstaller.silentInstallFromSdcard(active, effectivePlan, path) }
                        if (silent) {
                            done = true
                        } else {
                            val opened = withContext(Dispatchers.IO) { active.openInstaller(path) }
                            log("→ 安装包已放到电视的 $path")
                            if (opened) {
                                log("→ 电视上已经弹出安装器了：直接用遥控器点「安装」就行，不用等新版本，我这边看结果")
                            } else {
                                log("→ 请到电视「文件管理」→ Download 里找 ${path.substringAfterLast('/')} 手动点安装")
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
                            waitingManualInstall = false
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
        })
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
                            val path = withContext(Dispatchers.IO) { OrangeInstaller.stageForManualInstall(active, plan) }
                            // 包已落到 /sdcard 且校验过：先试静默安装。
                            val silent = withContext(Dispatchers.IO) { OrangeInstaller.silentInstallFromSdcard(active, plan, path) }
                            if (silent) {
                                done = true
                            } else {
                                val opened = withContext(Dispatchers.IO) { active.openInstaller(path) }
                                log("→ 安装包已放到电视的 $path")
                                if (opened) log("→ 电视上已经弹出安装器了：直接用遥控器点「安装」就行，不用等新版本，我这边看结果")
                                else log("→ 请到电视「文件管理」→ Download 里找 ${path.substringAfterLast('/')} 手动点安装")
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
        ) { innerPadding ->
            if (page == Page.HOME) {
                Column(modifier = Modifier.fillMaxSize().padding(innerPadding).statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BrandHeader(logs, status, scope, { logs.clear() }, { showLogSheet = true }, pageFocusRequester)
                    ConnectCard(ip, { ip = it }, status, busy, ::connect, ::discover, scanning, history, found, client != null, ::disconnect, historyExpanded, { historyExpanded = !historyExpanded }, { showPairing = true }, { page = Page.ADB_GUIDE })
                    FeatureList { index ->
                        when (index) {
                            // ① 安装/卸载橙龙桌面：装、卸、一键修、Home 键替身，都在这个二级页
                            0 -> {
                                page = Page.DESKTOP
                                client?.let { c ->
                                    refreshVersions(c)
                                    scope.launch { refreshDefaultHome(c) }
                                }
                            }
                            1 -> page = Page.SERIES
                            2 -> { page = Page.LAUNCHERS; client?.let(::refreshLaunchers) }
                            3 -> { pickingFile = true; picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }
                            4 -> if (client != null) restoreOriginalSystem()
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { SubpageTitle(when (page) { Page.DESKTOP -> "安装/卸载橙龙桌面"; Page.SERIES -> "安装橙龙系列软件"; Page.LAUNCHERS -> "电视原生系统管理"; Page.ADB_GUIDE -> "怎么在电视上打开 ADB"; else -> "橙龙桌面工具" }) }
                    item { CompactConnectionStatus(connected = client != null, device = device, status = status) }
                    item { SubpageLogStrip(logs, busy) { showLogSheet = true } }
                    when (page) {
                        Page.SERIES -> {
                            if (onlineState == OnlineState.FAILED) {
                                item {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("在线清单没拉到，输入法/橘果/答题暂时装不了（桌面不受影响）", color = Color(0xFF9A5B24), fontSize = 12.sp, modifier = Modifier.weight(1f))
                                        Text("重试", color = Orange, fontSize = 12.sp, modifier = Modifier.tvClickable(shape = RoundedCornerShape(8.dp), onClick = ::retryOnlineCatalog).padding(horizontal = 10.dp, vertical = 8.dp))
                                    }
                                }
                            }
                            OrangeInstaller.catalog.drop(1).forEach { spec ->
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
                                        client != null && !busy && !loading,
                                        {
                                            if (failed) log("· 这台手机连不上更新服务器，检查网络后再试")
                                            else installSpec(spec)
                                        },
                                        { runAction { it.launchPackage(spec.packageName) } },
                                        extraLabel,
                                        extra,
                                        onlineVersion = online?.versionName,
                                        onlineCode = online?.versionCode ?: 0L,
                                        onlineOnly = onlineOnly,
                                        hint = when {
                                            loading -> "正在拉在线清单…"
                                            failed -> "连不上更新服务器，点「安装」会提示重试"
                                            else -> null
                                        },
                                    )
                                }
                            }
                        }
                        Page.LAUNCHERS -> {
                            // 紧急复原遥控（救命按钮，放最上面）。
                            item {
                                Button(
                                    enabled = client != null && !busy,
                                    onClick = {
                                        confirm = Confirm(
                                            "遥控失灵？紧急复原",
                                            "桌面可能崩了，无障碍服务把遥控按键吞掉了。执行：移除 app.orchard.tv 的无障碍和通知监听、关掉无障碍总开关、强制停 + 禁用桌面（不卸载，保留别人已启用的无障碍服务）。做完遥控按键立即恢复。",
                                            suspend {
                                                val active = client ?: throw AdbException("未连接")
                                                emergencyRestoreRemote(active)
                                            },
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                ) { Text("遥控失灵？紧急复原") }
                            }
                            item { NoticeCard("清理预装只停用不卸载，随时可以恢复。关机/待机/屏保相关的包会被自动跳过，不会再出现关机没反应。") }
                            item { OutlinedButton(enabled = client != null && !busy, onClick = { scanForPreloads(client!!) }) { Text("清理预装") } }
                            item { OutlinedButton(enabled = client != null && !busy, onClick = ::scanAds) { Text("去广告（开机/待机/推送）") } }
                            item { OutlinedButton(enabled = client != null && !busy, onClick = { showSystemTune = true }) { Text("系统级去广告/提速（可还原）") } }
                            item { OutlinedButton(enabled = client != null && !busy, onClick = ::reenableCleanupPackages) { Text("重新启用清理项") } }
                            item { OutlinedButton(enabled = client != null && !busy, onClick = { runExportAction("传输通道体检", "传输通道体检") { collectTransportHealth(it) } }) { Text("传输通道体检（装不上包时点这个）") } }
                            item {
                                OutlinedButton(enabled = client != null && !busy, onClick = {
                                    confirm = Confirm("还原原厂桌面", "把这台电视的原厂桌面启用起来并设为默认桌面，防止黑屏。只动原厂桌面，不碰橙龙桌面。确认还原？", suspend {
                                        val active = client!!
                                        val original = findOriginalHome(active)
                                            ?: throw AdbException("这台电视没有可用的原厂桌面，无法还原。请把橙龙桌面重新设为默认桌面")
                                        active.setPackageEnabled(original.substringBefore('/'), true)
                                        active.restoreHome(original)
                                        currentHome = active.currentHomeComponent()
                                        log("✓ 原厂桌面已还原：$original")
                                        log("· 当前 HOME：$currentHome")
                                    })
                                }) { Text("还原原厂桌面") }
                            }
                            launchers.forEach { pkg ->
                                item {
                                    val tclHome = pkg.startsWith("com.tcl.cyberui")
                                    RemoteLauncherRow(
                                        pkg,
                                        !busy,
                                        {
                                            confirm = Confirm(
                                                if (tclHome) "禁用 TCL 原厂桌面" else "禁用原生桌面",
                                                if (tclHome) "停用之后开机直达橙龙桌面，不再先闪原厂桌面。风险：个别 TCL 机型停用后可能黑屏或卡开机动画；真遇上用本页「一键恢复原系统」或电脑 adb 执行 pm enable com.tcl.cyberui 恢复。确认继续？"
                                                else "停用是开关，不是卸载；停用后如果橙龙桌面没设成默认，电视会没有桌面可用。确认继续？",
                                                suspend {
                                                    val active = client!!
                                                    // 唯一桌面保护：这是最后一个桌面且橙龙桌面还没装，停用就黑屏。
                                                    if (!hasFallbackHome(active, pkg)) throw AdbException("这台电视只剩这一个桌面、橙龙桌面也还没装，停用它电视会黑屏。请先装橙龙桌面再停用")
                                                    active.setPackageEnabled(pkg, false)
                                                    log("✓ 已禁用 $pkg")
                                                    if (tclHome) log("· 开机将直达橙龙桌面；黑屏就用「一键恢复原系统」")
                                                },
                                            )
                                        },
                                        { confirm = Confirm("启用原生桌面", "将重新启用 $pkg。", suspend { client!!.setPackageEnabled(pkg, true); log("已启用 $pkg") }) },
                                    )
                                }
                            }
                        }
                        Page.DESKTOP -> {
                            // 状态区：当前默认桌面 / 电视上装的版本 / 开机守护
                            item {
                                Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(14.dp)) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("当前默认桌面", color = Secondary, fontSize = 12.sp)
                                        Text(currentHome.ifBlank { if (client == null) "还没连接电视" else "读不到" }, color = Title, fontSize = 14.sp)
                                        Text(
                                            when {
                                                currentHome.startsWith("app.orchard.tv/") -> "✓ 橙龙桌面已生效"
                                                currentHome.isBlank() && client != null -> "· 读不到当前桌面，点「默认桌面修复」重读一次"
                                                currentHome.isBlank() -> "· 连上电视后会自动读"
                                                else -> "· 还不是橙龙桌面"
                                            },
                                            color = if (currentHome.startsWith("app.orchard.tv/")) Color(0xFF16A34A) else Color(0xFF9CA3AF),
                                            fontSize = 12.sp,
                                        )
                                        val desktopSpec = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21)
                                        val tvVersion = installed[desktopSpec.packageName]
                                        val guardLabel = if (guardMode) "（守护模式）" else ""
                                        val cmpSpec = if (desktopSpec.packageName == "app.orchard.tv" && guardMode) OrangeInstaller.desktopGuard else desktopSpec
                                        val verCmp = if (tvVersion == null) -1 else compareInstalled(tvVersion, installedCodes[cmpSpec.packageName], cmpSpec)
                                        val verNote = when {
                                            tvVersion == null -> ""
                                            verCmp < 0 -> "（可更新到 ${cmpSpec.bundledVersion}）"
                                            verCmp > 0 -> "（比内置新，不会覆盖）"
                                            else -> ""
                                        }
                                        Text(
                                            if (tvVersion == null) "电视上：未安装 · 内置 ${desktopSpec.name} ${desktopSpec.bundledVersion}"
                                            else "电视上：$tvVersion$guardLabel$verNote · 内置 ${desktopSpec.name} ${desktopSpec.bundledVersion}",
                                            color = Secondary, fontSize = 12.sp,
                                        )
                                        if (guardMode) {
                                            Text("原厂桌面保留，橙龙桌面靠守护顶前台。要切回标准版，直接装标准版覆盖即可。", color = Color(0xFFEA6A0F), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (desktopSpec.packageName.endsWith(".lite")) {
                                            Text(
                                                "这台电视是 ${device?.androidVersion ?: "Android 4.x"}，会自动装 Lite 版（标准版要求 Android 5.0 以上）",
                                                color = Color(0xFFEA6A0F), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            // 六格网格：装/卸载、默认桌面修复、主页替身管理、电视诊断日志、传输体检
                            item {
                                val desktopSpec = OrangeInstaller.desktopSpecFor(device?.sdk ?: 21)
                                val labelSpec = if (desktopSpec.packageName == "app.orchard.tv" && guardMode) OrangeInstaller.desktopGuard else desktopSpec
                                val tvVersion = installed[labelSpec.packageName]
                                val verCmp = if (tvVersion == null) -1 else compareInstalled(tvVersion, installedCodes[labelSpec.packageName], labelSpec)
                                val installLabel = when {
                                    tvVersion == null -> "安装" + labelSpec.name
                                    verCmp < 0 -> "更新" + labelSpec.name
                                    verCmp > 0 -> "电视上版本更新"
                                    else -> "重新安装" + labelSpec.name
                                }
                                // 状态卡已经把版本说全了，这里只在「可升级」时补一句路径，别再重复。
                                val installSubtitle = when {
                                    tvVersion != null && verCmp < 0 -> "电视上 $tvVersion → 内置 ${labelSpec.bundledVersion}"
                                    else -> null
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GridActionButton(
                                            text = installLabel,
                                            filled = true, danger = false,
                                            enabled = client != null && !busy && (tvVersion == null || verCmp <= 0),
                                            onClick = { installSpec(desktopSpec) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        GridActionButton(
                                            text = "卸载橙龙桌面",
                                            filled = false, danger = true,
                                            enabled = client != null && !busy && (installed["app.orchard.tv"] != null || installed["app.orchard.tv.lite"] != null),
                                            onClick = ::uninstallOrchard,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (installSubtitle != null) {
                                        Text(installSubtitle, color = if (verCmp > 0) Color(0xFFEA6A0F) else Secondary, fontSize = 11.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GridActionButton("默认桌面修复", false, false, client != null && !busy, ::fixDefaultHome, Modifier.weight(1f))
                                        GridActionButton("主页替身管理", false, false, client != null && !busy, { showStandinDialog = true; refreshStandinState() }, Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GridActionButton("电视诊断日志", false, false, client != null && !busy, { showDiagnoseDialog = true }, Modifier.weight(1f))
                                        GridActionButton("传输体检", false, false, client != null && !busy, { runExportAction("传输通道体检", "传输通道体检") { collectTransportHealth(it) } }, Modifier.weight(1f))
                                    }
                                }
                            }
                            item { NoticeCard("提示：装桌面只管桌面。清理预装、开关原厂桌面都在首页「电视原生系统管理」里，需要手动点。") }
                        }
                        Page.ADB_GUIDE -> {
                            val activeGuide = adbGuides.firstOrNull { it.brand == guideBrand }
                                ?: guideFor(device?.brand.orEmpty(), device?.model.orEmpty())
                            item {
                                Card(colors = CardDefaults.cardColors(Color(0xFFFFF7ED)), shape = RoundedCornerShape(12.dp)) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("让电视自己打开 ADB 只有一条路：进它自己的开发者选项", color = Color(0xFF9A5B24), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text("没有 root 就没法远程替它打开，所有工具做的都是把你带到正确的菜单。", color = Color(0xFF9A5B24), fontSize = 12.sp)
                                    }
                                }
                            }
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("先选你的电视品牌", color = Secondary, fontSize = 12.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        adbGuides.forEach { g ->
                                            val selected = g.brand == activeGuide.brand
                                            Surface(
                                                color = if (selected) Orange else Color(0xFFF3F4F6),
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.tvClickable(shape = RoundedCornerShape(14.dp)) { guideBrand = g.brand },
                                            ) {
                                                Text(g.brand, color = if (selected) Color.White else Title, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(Color.White),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            val text = buildString {
                                                appendLine("【${activeGuide.brand} 打开 ADB】")
                                                activeGuide.steps.forEachIndexed { i, st -> appendLine("${i + 1}. $st") }
                                                appendLine()
                                                appendLine("注意：${activeGuide.note}")
                                                appendLine()
                                                append("打开后回到橙龙桌面工具，输入电视 IP 点连接；电视上若弹「允许 USB 调试」，用遥控器点允许。安卓 11 以上建议改用「配对」。")
                                            }
                                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("adb-guide", text))
                                            Toast.makeText(context, "步骤已复制", Toast.LENGTH_SHORT).show()
                                        },
                                    ),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("${activeGuide.brand} 打开 ADB", color = Title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        activeGuide.steps.forEachIndexed { index, step ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Surface(Modifier.size(20.dp), shape = RoundedCornerShape(10.dp), color = Orange) {
                                                    Text("${index + 1}", color = Color.White, fontSize = 11.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                                }
                                                Text(step, color = Title, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            }
                                        }
                                        Text(activeGuide.note, color = Secondary, fontSize = 12.sp)
                                    }
                                }
                            }
                            item { NoticeCard("打开 ADB 后如果连不上：先确认电视和手机在同一个 Wi-Fi；端口不是 5555 的机型，用屏幕上的端口或直接「配对」。") }
                        }
                        Page.HOME -> Unit
                    }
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
                    Text("识别为 ${match.tv}，命中 ${match.candidates.size} 个可清理预装。只停用（pm disable-user），不卸载，随时可以恢复。", color = Secondary)
                    val visible = if (cleanupShowAll) match.candidates else match.candidates.take(12)
                    LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(visible) { item ->
                            Text("${item.packageName} · ${item.note.ifBlank { "无说明" }}", color = Title, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (match.candidates.size > 12) Text(if (cleanupShowAll) "收起" else "展开全部 ${match.candidates.size} 项", color = Orange, modifier = Modifier.tvClickable { cleanupShowAll = !cleanupShowAll }.padding(vertical = 4.dp))
                }
            },
            confirmButton = { Button(onClick = { cleanupCandidate = null; confirmCleanup(match) }) { Text("确认停用") } },
            dismissButton = { OutlinedButton(onClick = { cleanupCandidate = null; cleanupShowAll = false }) { Text("跳过") } },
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
                    Button(onClick = { showDiagnoseDialog = false; runExportAction("抓取电视日志", "抓取电视日志") { collectTvLog(it) } }, modifier = Modifier.fillMaxWidth()) { Text("抓取电视日志") }
                    OutlinedButton(onClick = { showDiagnoseDialog = false; runExportAction("启动诊断", "启动诊断") { collectLaunchDiagnosis(it) } }, modifier = Modifier.fillMaxWidth()) { Text("启动诊断") }
                    OutlinedButton(onClick = { showDiagnoseDialog = false; runExportAction("读桌面崩溃日志", "读桌面崩溃日志") { collectDesktopCrashLog(it) } }, modifier = Modifier.fillMaxWidth()) { Text("读桌面崩溃日志") }
                    OutlinedButton(
                        onClick = { showDiagnoseDialog = false; runExportAction("G 版守护体检", "G 版守护体检") { runGuardCheckup(it) } },
                        enabled = guardMode && client != null && !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("G 版守护体检") }
                    Text(
                        if (guardMode) "一键查无障碍、悬浮窗、守护进程，再实测按 Home；缺的会自动修，结果可以保存成文件发回来。"
                        else "只有 G 版（守护模式）需要这个体检，标准版按 Home 不走守护。连上 G 版电视后按钮会自动可用。",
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
                            if (plan.candidatesA.isNotEmpty()) {
                                Text("建议停用 ${plan.candidatesA.size} 个（高置信，默认勾选）", color = Secondary, fontSize = 12.sp)
                                plan.candidatesA.forEach { c ->
                                    AdCheckRow(c, c.packageName in adSelected) { on ->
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
            title = { Text("系统级去广告/提速") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showSystemTune = false; runAction { applyPrivateDns(it) } }, modifier = Modifier.fillMaxWidth()) { Text("私有 DNS 去广告") }
                    Text("默认 dns.adguard-dns.com。个别电视开了会连不上应用商店，出问题点「还原系统设置」。", color = Secondary, fontSize = 11.sp)
                    OutlinedButton(onClick = { showSystemTune = false; runAction { applyAnimSpeed(it) } }, modifier = Modifier.fillMaxWidth()) { Text("动画加速（0.5×）") }
                    OutlinedButton(onClick = { showSystemTune = false; runAction { trimCaches(it) } }, modifier = Modifier.fillMaxWidth()) { Text("清缓存（一次性）") }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { showSystemTune = false; runAction { restoreSystemTune(it) } }, modifier = Modifier.fillMaxWidth()) { Text("还原系统设置") }
                }
            },
            confirmButton = {},
            dismissButton = { OutlinedButton(onClick = { showSystemTune = false }) { Text("关闭") } },
        )
    }

    exportDialog?.let { (title, text) ->
        LogExportDialog(title, text, onClose = { exportDialog = null }, onLog = ::log)
    }

    if (showLogSheet) {
        ModalBottomSheet(onDismissRequest = { showLogSheet = false }, containerColor = Color(0xFF1B2030), dragHandle = { Surface(Modifier.size(width = 36.dp, height = 4.dp), shape = RoundedCornerShape(2.dp), color = Color(0xFF394150)) {} }) {
            LogSheet(
                logs,
                onClear = { logs.clear() },
                onLog = ::log,
                update = updateFound,
                updateProgress = updateProgress,
                updateDownloading = updateDownloading,
                updateReady = updateFile != null,
                onOpenUpdate = { showUpdateCard = true },
            )
        }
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
                        if (updateDownloading) {
                            Text("正在下载…（日志里有进度）", color = Secondary, fontSize = 12.sp)
                        } else if (updateFile != null) {
                            Text("已经下好了，点「安装」就行", color = Color(0xFF16A34A), fontSize = 12.sp)
                        }
                        if (update.notes.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text("更新内容：", color = Secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            update.notes.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.take(8).forEach { line ->
                                Text(line, color = Secondary, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    when {
                        updateDownloading -> Button(enabled = false, onClick = {}) { Text("下载中…") }
                        updateFile != null -> Button(onClick = { openLocalInstaller(updateFile!!) }) { Text("安装") }
                        else -> Button(onClick = { startSelfUpdate(update) }) { Text("立即更新") }
                    }
                },
                dismissButton = { OutlinedButton(onClick = { skipUpdate(update.versionCode) }) { Text("以后再说") } },
            )
        }
    }

    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(action.title) }, text = { Text(action.message) }, confirmButton = { Button(onClick = { confirm = null; scope.launch { busy = true; log("· 开始：${action.title}"); try { action.action() } catch (error: Exception) { log("✗ 操作失败：${describeError(error)}") } finally { busy = false } } }) { Text("确认") } }, dismissButton = { OutlinedButton(onClick = { confirm = null }) { Text("取消") } })
    }
}

@Composable
private fun BrandHeader(logs: List<String>, status: String, scope: kotlinx.coroutines.CoroutineScope, onClear: () -> Unit, onOpenLogs: () -> Unit, focusRequester: FocusRequester? = null) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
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
        modifier = Modifier.fillMaxWidth().height(178.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B2230)).border(1.dp, Color(0xFF2A3140), RoundedCornerShape(20.dp)).tvClickable(shape = RoundedCornerShape(20.dp), focusRequester = focusRequester, onClick = onOpenLogs).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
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
            Surface(Modifier.size(5.dp), shape = CircleShape, color = when { status == "已连接" -> Color(0xFF4ADE80); status == "连接失败" -> Color(0xFFF87171); else -> Color(0xFF9CA3AF) }) {}
            Spacer(Modifier.weight(1f))
            if (hasLogs) {
                BannerButton("清空", onClear)
                Spacer(Modifier.width(6.dp))
                BannerButton("复制") { clipboard.setText(AnnotatedString(logs.joinToString("\n"))); Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show() }
            } else {
                Text("V ${BuildConfig.VERSION_NAME}", color = Color(0xFF9CA3AF), fontSize = 11.sp)
            }
        }
        if (!hasLogs) {
            Text("橙龙桌面工具", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("换桌面 · 装橙龙软件 · 修默认桌面", color = Color(0xFF9CA3AF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
        } else {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                // 只显示整行：按可用高度算能放几行，宁可少显示一行，也不让最后一行被切一半。
                val lineHeight = with(LocalDensity.current) { 18.sp.toDp() }
                val rowHeight = lineHeight + 1.dp
                val visibleRows = (maxHeight / rowHeight).toInt().coerceAtLeast(1)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
                    logs.takeLast(visibleRows).forEach { line ->
                        val message = line.substringAfter("  ", line)
                        val color = when {
                            listOf("失败", "错误", "拒绝", "超时").any { it in message } -> Color(0xFFF87171)
                            listOf("成功", "已连接", "已安装", "完成").any { it in message } -> Color(0xFF4ADE80)
                            listOf("提示", "等待").any { it in message } -> Color(0xFF60A5FA)
                            else -> Color(0xFFD1D5DB)
                        }
                        val timestamp = line.substringBefore("  ").takeIf { it.matches(Regex("\\d{2}:\\d{2}:\\d{2}")) }.orEmpty()
                        Row(Modifier.fillMaxWidth().height(rowHeight), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (timestamp.isNotEmpty()) Text(timestamp, color = Color(0xFF6B7280), fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                            Text(message, color = color, fontSize = 12.sp, lineHeight = 18.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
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

/** 二级页（装软件、原生桌面、修复）也要能看到日志，否则安装失败完全没反馈。 */
@Composable
private fun SubpageLogStrip(logs: List<String>, busy: Boolean, onOpen: () -> Unit) {
    val recent = logs.takeLast(4)
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1B2230)).tvClickable(shape = RoundedCornerShape(14.dp), onClick = onOpen).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (busy) {
            Text("· 正在处理，请稍候…", color = Color(0xFF60A5FA), fontSize = 11.sp, maxLines = 1)
        }
        if (recent.isEmpty()) {
            Text("· 还没有日志，点这里看完整日志", color = Color(0xFF9CA3AF), fontSize = 11.sp)
        } else {
            recent.forEach { line ->
                val color = when {
                    line.contains("✓") -> Color(0xFF4ADE80)
                    line.contains("✗") -> Color(0xFFF87171)
                    line.contains("→") -> Color(0xFF60A5FA)
                    else -> Color(0xFFD1D5DB)
                }
                Text(line, color = color, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ConnectCard(ip: String, setIp: (String) -> Unit, status: String, busy: Boolean, connect: () -> Unit, discover: () -> Unit, scanning: Boolean, history: List<String>, found: List<String>, connected: Boolean, disconnect: () -> Unit, historyExpanded: Boolean, onToggleHistory: () -> Unit, onPair: () -> Unit, onAdbGuide: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF0F1F3)), elevation = CardDefaults.cardElevation(0.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Surface(Modifier.size(8.dp), shape = CircleShape, color = if (connected) Success else Color(0xFFCBD5E1)) {}; Text(if (connected) "已连接" else status, color = if (connected) Success else Title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!connected) Button(onClick = discover, enabled = !busy && !scanning, modifier = Modifier.height(32.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFF3EA), contentColor = Orange), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp)) { Text(if (scanning) "查找中…" else "自动查找", fontSize = 13.sp) }
                    Text("配对", color = Orange, fontSize = 12.sp, modifier = Modifier.tvClickable(enabled = !busy, onClick = onPair).padding(horizontal = 4.dp, vertical = 12.dp))
                    Text("开 ADB", color = Orange, fontSize = 12.sp, modifier = Modifier.tvClickable(onClick = onAdbGuide).padding(horizontal = 4.dp, vertical = 12.dp))
                    if (history.isNotEmpty() || found.isNotEmpty()) Text(if (historyExpanded) "历史 ▴" else "历史 ▾", color = Secondary, fontSize = 12.sp, modifier = Modifier.tvClickable(onClick = onToggleHistory).padding(horizontal = 4.dp, vertical = 12.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(value = ip, onValueChange = setIp, singleLine = true, enabled = !busy && !connected, readOnly = connected, textStyle = TextStyle(color = Title, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { connect() }), modifier = Modifier.weight(1f).heightIn(min = 44.dp).onFocusChanged { focused = it.isFocused }, decorationBox = { inner -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF3F4F6)).then(if (focused) Modifier.border(1.5.dp, Orange, RoundedCornerShape(14.dp)) else Modifier).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) { if (ip.isEmpty()) Text("10.0.0.164", color = Muted, fontSize = 16.sp); inner() } })
                Button(onClick = if (connected) disconnect else connect, enabled = connected || (!busy && ip.isNotBlank()), modifier = Modifier.size(width = 82.dp, height = 44.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = if (connected) Color(0xFFDC2626) else Orange, contentColor = Color.White, disabledContainerColor = if (connected) Color(0xFFDC2626) else Orange.copy(alpha = 0.65f), disabledContentColor = Color.White), contentPadding = PaddingValues(horizontal = 8.dp)) { Text(if (connected) "断开" else if (busy) "连接中…" else "连接", fontSize = 15.sp, maxLines = 1) }
            }
            Text(if (connected) "设备已准备好，可以管理电视" else if (history.isNotEmpty() || found.isNotEmpty()) "找不到 IP？点自动查找；遥控器输入不便就点「历史」" else "找不到 IP？点自动查找，需同一 Wi-Fi", fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (historyExpanded && (history.isNotEmpty() || found.isNotEmpty())) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(found.take(6)) { HistoryChip(it, true) { setIp(it); connect() } }; items(history.filter { it !in found }.take(6 - found.size.coerceAtMost(6))) { HistoryChip(it, false) { setIp(it); connect() } } }
        }
    }
}

@Composable private fun HistoryChip(address: String, highlight: Boolean, onClick: () -> Unit) { Surface(color = if (highlight) Color(0xFFFFF3E8) else Color(0xFFF3F4F6), shape = RoundedCornerShape(16.dp), modifier = Modifier.tvClickable(shape = RoundedCornerShape(16.dp), onClick = onClick)) { Text(address, color = if (highlight) Orange else Secondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) } }
@Composable private fun FeatureList(onClick: (Int) -> Unit) = Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF0F1F3))) { Column { features.forEachIndexed { index, feature -> FeatureRow(feature, index == features.lastIndex) { onClick(index) } } } }
@Composable private fun FeatureRow(feature: Feature, last: Boolean, onClick: () -> Unit) { val tv = isTvMode(); Column { Row(Modifier.fillMaxWidth().tvClickable(shape = RoundedCornerShape(10.dp), onClick = onClick).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Surface(Modifier.size(38.dp), shape = RoundedCornerShape(10.dp), color = feature.color) { FeatureGlyph(feature.glyph, Color.White, Modifier.fillMaxSize().padding(10.dp)) }; Column(Modifier.weight(1f)) { Text(feature.title, color = Color(0xFF111827), fontSize = if (tv) 18.sp else 16.sp, fontWeight = FontWeight.Medium); Text(feature.subtitle, color = Color(0xFF9CA3AF), fontSize = if (tv) 14.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Text("›", color = Color(0xFFC7CBD1), fontSize = 20.sp) }; if (!last) Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFECEDF0)).padding(start = 62.dp)) } }
@Composable private fun FeatureGlyph(kind: String, color: Color, modifier: Modifier) { Canvas(modifier) { val p = androidx.compose.ui.graphics.Paint().apply { this.color = color; style = androidx.compose.ui.graphics.PaintingStyle.Stroke; strokeWidth = 1.7f; strokeCap = StrokeCap.Round; strokeJoin = androidx.compose.ui.graphics.StrokeJoin.Round }; val w = size.width; val h = size.height; when (kind) { "launcher" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.16f), androidx.compose.ui.geometry.Size(w*.76f,h*.56f), androidx.compose.ui.geometry.CornerRadius(3f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.33f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.4f,h*.48f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.6f,h*.48f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f) }; "fix" -> { drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.12f), androidx.compose.ui.geometry.Offset(w*.88f,h*.42f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.88f,h*.42f), androidx.compose.ui.geometry.Offset(w*.88f,h*.86f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.88f,h*.86f), androidx.compose.ui.geometry.Offset(w*.12f,h*.86f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.86f), androidx.compose.ui.geometry.Offset(w*.12f,h*.42f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.42f), androidx.compose.ui.geometry.Offset(w*.5f,h*.12f), strokeWidth = 1.7f); drawArc(color, 200f, 270f, false, androidx.compose.ui.geometry.Offset(w*.32f,h*.38f), androidx.compose.ui.geometry.Size(w*.36f,h*.36f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.66f,h*.43f), androidx.compose.ui.geometry.Offset(w*.76f,h*.43f), strokeWidth = 1.7f) }; "series" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.12f), androidx.compose.ui.geometry.Size(w*.3f,h*.3f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.58f,h*.12f), androidx.compose.ui.geometry.Size(w*.3f,h*.3f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.58f), androidx.compose.ui.geometry.Size(w*.3f,h*.3f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.62f,h*.72f), androidx.compose.ui.geometry.Offset(w*.84f,h*.72f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.73f,h*.61f), androidx.compose.ui.geometry.Offset(w*.73f,h*.83f), strokeWidth = 1.7f) }; "backup" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.2f,h*.15f), androidx.compose.ui.geometry.Size(w*.6f,h*.58f), androidx.compose.ui.geometry.CornerRadius(3f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.3f,h*.4f), androidx.compose.ui.geometry.Offset(w*.7f,h*.4f), strokeWidth = 1.7f); drawArc(color, 0f, 220f, false, androidx.compose.ui.geometry.Offset(w*.28f,h*.56f), androidx.compose.ui.geometry.Size(w*.55f,h*.4f), style = Stroke(1.7f)) }; "native" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.2f), androidx.compose.ui.geometry.Size(w*.76f,h*.56f), androidx.compose.ui.geometry.CornerRadius(3f), style = Stroke(1.7f)); drawCircle(color, w*.26f, androidx.compose.ui.geometry.Offset(w*.5f,h*.48f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.34f,h*.64f), androidx.compose.ui.geometry.Offset(w*.66f,h*.32f), strokeWidth = 1.7f) }; "apk" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.23f,h*.1f), androidx.compose.ui.geometry.Size(w*.54f,h*.7f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.27f), androidx.compose.ui.geometry.Offset(w*.5f,h*.58f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.36f,h*.46f), androidx.compose.ui.geometry.Offset(w*.5f,h*.6f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.64f,h*.46f), androidx.compose.ui.geometry.Offset(w*.5f,h*.6f), strokeWidth = 1.7f) }; "autostart" -> { drawLine(color, androidx.compose.ui.geometry.Offset(w*.58f,h*.1f), androidx.compose.ui.geometry.Offset(w*.34f,h*.52f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.34f,h*.52f), androidx.compose.ui.geometry.Offset(w*.53f,h*.52f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.53f,h*.52f), androidx.compose.ui.geometry.Offset(w*.43f,h*.9f), strokeWidth = 1.7f) }; "＋" -> { drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.12f), androidx.compose.ui.geometry.Size(w*.32f,h*.32f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.56f,h*.12f), androidx.compose.ui.geometry.Size(w*.32f,h*.32f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawRoundRect(color, androidx.compose.ui.geometry.Offset(w*.12f,h*.56f), androidx.compose.ui.geometry.Size(w*.32f,h*.32f), androidx.compose.ui.geometry.CornerRadius(2f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.58f,h*.70f), androidx.compose.ui.geometry.Offset(w*.86f,h*.70f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.72f,h*.56f), androidx.compose.ui.geometry.Offset(w*.72f,h*.84f), strokeWidth = 1.7f) }; "↓" -> { drawRect(color, androidx.compose.ui.geometry.Offset(w*.22f,h*.12f), androidx.compose.ui.geometry.Size(w*.56f,h*.7f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.5f,h*.26f), androidx.compose.ui.geometry.Offset(w*.5f,h*.64f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.35f,h*.5f), androidx.compose.ui.geometry.Offset(w*.5f,h*.64f), strokeWidth = 1.7f); drawLine(color, androidx.compose.ui.geometry.Offset(w*.65f,h*.5f), androidx.compose.ui.geometry.Offset(w*.5f,h*.64f), strokeWidth = 1.7f) }; else -> { drawCircle(color, radius = w*.32f, center = androidx.compose.ui.geometry.Offset(w*.5f,h*.5f), style = Stroke(1.7f)); drawLine(color, androidx.compose.ui.geometry.Offset(w*.25f,h*.75f), androidx.compose.ui.geometry.Offset(w*.75f,h*.25f), strokeWidth = 1.7f) } } } }
@Composable private fun RemoteLauncherRow(packageName: String, enabled: Boolean, onDisable: () -> Unit, onEnable: () -> Unit) { val tclHome = packageName.startsWith("com.tcl.cyberui"); Row(Modifier.fillMaxWidth().height(56.dp).background(Color.White), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) { Text(packageName, color = Title, fontSize = 14.sp); if (tclHome) Text("停用后开机直达橙龙桌面（个别机型可能黑屏，可一键恢复）", color = Secondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Text("禁用", color = Danger, modifier = Modifier.tvClickable(enabled = enabled, shape = RoundedCornerShape(8.dp), onClick = onDisable).padding(12.dp)); Text("启用", color = Color(0xFFEA6A0F), modifier = Modifier.tvClickable(enabled = enabled, shape = RoundedCornerShape(8.dp), onClick = onEnable).padding(12.dp)) } }

@Composable private fun SubpageTitle(title: String) { Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, color = Title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) } }
@Composable private fun NoticeCard(text: String) { Card(colors = CardDefaults.cardColors(Color(0xFFFFF3E8)), shape = RoundedCornerShape(12.dp)) { Text(text, color = Color(0xFF9A5B24), fontSize = 13.sp, modifier = Modifier.padding(12.dp)) } }
@Composable private fun SoftwareRow(spec: SoftwareSpec, version: String?, versionCode: Long?, enabled: Boolean, install: () -> Unit, open: () -> Unit, extraLabel: String?, extra: (() -> Unit)?, onlineVersion: String? = null, onlineCode: Long = 0L, onlineOnly: Boolean = false, hint: String? = null) { val tv = isTvMode(); val bestCode = maxOf(spec.bundledCode, onlineCode); val bestName = if (onlineCode > spec.bundledCode) (onlineVersion ?: spec.bundledVersion) else spec.bundledVersion; val cmp = if (versionCode != null && versionCode > 0 && bestCode > 0) versionCode.compareTo(bestCode) else (compareVersionsPure(version, bestName) ?: 0); Card(colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(14.dp)) { Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(spec.name, color = Title, fontSize = if (tv) 18.sp else 16.sp, fontWeight = FontWeight.SemiBold); Text(hint ?: ((if (onlineOnly || onlineCode > spec.bundledCode) "在线 ${onlineVersion ?: spec.bundledVersion}" else "内置 ${spec.bundledVersion}") + " · 电视：" + (version ?: "未安装")), color = Secondary, fontSize = if (tv) 14.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; when { version == null -> OutlinedButton(enabled = enabled, onClick = install) { Text("安装") }; cmp < 0 -> OutlinedButton(enabled = enabled, onClick = install) { Text("更新") }; else -> OutlinedButton(enabled = enabled, onClick = open) { Text("打开") } }; if (extra != null && extraLabel != null) OutlinedButton(enabled = enabled, onClick = extra) { Text(extraLabel) } } } }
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

@Composable private fun LogSheet(logs: List<String>, onClear: () -> Unit, onLog: (String) -> Unit, update: ManagerUpdate? = null, updateProgress: Float? = null, updateDownloading: Boolean = false, updateReady: Boolean = false, onOpenUpdate: () -> Unit = {}) { val clip = LocalClipboardManager.current; val context = LocalContext.current; val save = rememberLogSaver(context, "run", logs.joinToString("\n"), onLog); val config = LocalConfiguration.current; val panelHeight = minOf(320, (config.screenHeightDp * .45f).toInt()).dp; val scrollState = androidx.compose.foundation.lazy.rememberLazyListState(); LaunchedEffect(logs.size) { if (logs.isNotEmpty()) scrollState.animateScrollToItem(0) }; Column(Modifier.fillMaxWidth().height(panelHeight).padding(horizontal = 12.dp, vertical = 6.dp)) { Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Row(verticalAlignment = Alignment.CenterVertically, modifier = if (update != null) Modifier.clip(RoundedCornerShape(8.dp)).tvClickable(shape = RoundedCornerShape(8.dp), onClick = onOpenUpdate) else Modifier) { Text("橙龙桌面工具 ${BuildConfig.VERSION_NAME} · 运行日志", color = Color(0xFFE9ECF2), fontSize = 13.sp, fontWeight = FontWeight.Medium); if (update != null) { Spacer(Modifier.width(6.dp)); UpdateDot(updateDownloading, updateProgress, updateReady) } }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ConsoleButton("保存", save); ConsoleButton("清空", onClear) } }; if (logs.isEmpty()) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text("等待操作…", color = Color(0xFF6E7687), fontSize = 12.sp) } else Box(Modifier.weight(1f)) { LazyColumn(Modifier.fillMaxSize(), state = scrollState, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(2.dp)) { items(logs.asReversed()) { Text(it, color = Color(0xFFB9C0CE), fontSize = 12.sp, lineHeight = 18.sp, softWrap = true, overflow = TextOverflow.Clip) } }; if (logs.size > 1) Canvas(Modifier.fillMaxHeight().width(3.dp).align(Alignment.CenterEnd)) { drawRoundRect(Color(0xFF394150), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * (scrollState.firstVisibleItemIndex.toFloat() / logs.size)), size = androidx.compose.ui.geometry.Size(size.width, (size.height / logs.size).coerceAtLeast(18f))) } }; if (logs.isNotEmpty()) Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { Button(onClick = { clip.setText(AnnotatedString(logs.joinToString("\n"))); Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show() }, colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White)) { Text("复制") } } } }
@Composable private fun ConsoleButton(text: String, onClick: () -> Unit) { Surface(color = Color(0xFF2B3143), shape = RoundedCornerShape(9.dp), modifier = Modifier.tvClickable(shape = RoundedCornerShape(9.dp), onClick = onClick)) { Text(text, color = Color(0xFFCBD2DF), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) } }

@Composable
private fun AdCheckRow(c: CleanupPackage, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().tvClickable { onToggle(!checked) },
    ) {
        Checkbox(checked = checked, onCheckedChange = onToggle)
        Column {
            Text(c.packageName, color = Title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (c.note.isNotBlank()) Text(c.note, color = Secondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/** 去广告的弹窗数据：A 层高置信 + B 层可选 + 必须跳过的（带原因）。 */
private data class AdPlan(val candidatesA: List<CleanupPackage>, val candidatesB: List<CleanupPackage>, val skipped: List<Pair<String, String>>)

/** 去广告 A 层：高置信广告包，默认勾选。 */
private val AD_PACKAGE_LIST_A: List<CleanupPackage> = listOf(
    CleanupPackage("com.tcl.bootadservice", "TCL/雷鸟 开机广告服务"),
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
        it == null -> 1   // 正式版比测试版新
        bt == null -> -1
        else -> it.compareTo(bt)
    }
}

private const val MAX_LOG_LINES = 160
private const val DOUYIN_ID = "1009301744"
private const val ADB_PORT = 5555
private fun localIpv4Prefix(): String? { val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null; for (nif in interfaces) { if (!nif.isUp || nif.isLoopback) continue; for (address in nif.inetAddresses) if (address is Inet4Address && !address.isLoopbackAddress && !(address.hostAddress ?: "").startsWith("169.254.")) return address.hostAddress?.substringBeforeLast('.') } ; return null }
private fun isPortOpen(host: String, port: Int, timeoutMs: Int = 350): Boolean = try { Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs); true } } catch (_: Exception) { false }
private fun loadHistory(prefs: SharedPreferences): List<String> = prefs.getString(KEY_HISTORY, "").orEmpty().split('\n').filter { it.isNotBlank() }.take(MAX_HISTORY)

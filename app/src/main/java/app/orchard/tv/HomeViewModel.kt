package app.orchard.tv

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.orchard.tv.apps.AppCatalog
import app.orchard.tv.apps.Defaults
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.apps.AppGroup
import app.orchard.tv.apps.AppNames
import app.orchard.tv.apps.LayoutOps
import app.orchard.tv.apps.CustomIcons
import app.orchard.tv.system.QuizLink
import app.orchard.tv.apps.IconLibrary
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.apps.FOLDER_KEY_PREFIX
import app.orchard.tv.apps.SOURCE_KEY_PREFIX
import app.orchard.tv.apps.LayoutStore
import app.orchard.tv.apps.TileArt
import app.orchard.tv.apps.TileArtFactory
import app.orchard.tv.apps.folderEntry
import app.orchard.tv.apps.sourceEntry
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.Restricted
import app.orchard.tv.system.XgimiBoost
import app.orchard.tv.system.Brightness
import app.orchard.tv.system.ConfigBackup
import app.orchard.tv.system.DiagLog
import app.orchard.tv.system.HomeStatus
import app.orchard.tv.system.NetworkStatus
import app.orchard.tv.system.SourceKind
import app.orchard.tv.system.SystemProbe
import app.orchard.tv.system.TvSource
import app.orchard.tv.system.VolumeStatus
import app.orchard.tv.ui.home.PinMode
import app.orchard.tv.ui.home.ScreensaverSkips
import app.orchard.tv.ui.home.TileFaces
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.canvasDensity
import app.orchard.tv.wallpaper.Wallpapers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A brightness poll closer than this to a step is stale: the light engine applies the write meanwhile. */
private const val POLL_QUIET_MS = 400L

/** 图标样式切换：前景淡出时长，以及 reload 后落定一帧再淡入的等待。 */
private const val ICON_FADE_OUT_MS = 150L
private const val ICON_FADE_SETTLE_MS = 60L

sealed interface Overlay {
    data object None : Overlay
    data class ControlCenter(val page: CcPage = CcPage.Main) : Overlay
    /** [inFolder]: the menu was opened inside that folder, and closes back to it. */
    data class AppMenu(val key: String, val anchor: Rect, val inFolder: String? = null) : Overlay
    data class Folder(val id: String) : Overlay
    data object HiddenApps : Overlay
    data object Wallpaper : Overlay
    /** 传文件弹窗：手机页地址 + 二维码（橙龙定制）。 */
    data object Files : Overlay
    data class Pin(val mode: PinMode, val returnToControlCenter: Boolean = false, val onDone: () -> Unit) : Overlay
    /** Setting up Kids and Elders mode (Restricted), from Personalize. */
    data object Kids : Overlay
    /** 答题解锁（橙龙定制）：到点锁屏时孩子答对题换时间的那一层。 */
    data object KidsLock : Overlay
}

enum class CcPage { Main, Inputs, InputSettings, Update, Setup, AiSetup, Brightness, Donate, SetHome, CloudDownload, Quiz, Desktop, Pet, Wallpaper, Pond, Catfish, About, LogUpload }

/**
 * Tiles a cold start reads whole before showing Home (two rows and a half, as many as can show);
 * see AppCatalog.load.
 */
private const val LEADING_TILES = 13

/** Time since boot at which the app list is looked at again; see HomeViewModel.catchUpAfterBoot. */
private val BOOT_CATCH_UP_MS = listOf(60_000L, 180_000L)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    private val store = LayoutStore(app)
    private var all: List<AppEntry> = emptyList()

    var apps by mutableStateOf<List<AppEntry>>(emptyList()); private set
    var hiddenApps by mutableStateOf<List<AppEntry>>(emptyList()); private set

    /**
     * Every tile Kids and Elders mode can show, in the owner's Home order: Home's apps with each
     * folder's in its place, the hidden apps, then the inputs not pinned to Home. Only filled while
     * the mode is on or being set up.
     */
    var kidsCandidates by mutableStateOf<List<AppEntry>>(emptyList()); private set

    /** Each folder's apps, by folder id, in the folder's order. */
    var folderApps by mutableStateOf<Map<String, List<AppEntry>>>(emptyMap()); private set

    /** A folder's tile picture with the apps it was made from, so it is redrawn only when they change. */
    private val folderArt = HashMap<String, Pair<List<TileArt>, TileArt>>()
    var loaded by mutableStateOf(false); private set

    var overlay by mutableStateOf<Overlay>(Overlay.None)

    /**
     * 壁纸库那一层（「更多 ›」打开）：盖在个性化面板和控制中心上面，由 HomeScreen 统一承载，
     * 所以从两个入口打开都是同一块东西。
     */
    var wallpaperLibraryOpen by mutableStateOf(false)

    /**
     * 屏保素材选择器那一层（屏保类型里的「视频图片」入口）：跟壁纸库一样盖在
     * 个性化面板和控制中心上面，由 HomeScreen 统一承载，两个入口打开的是同一块东西。
     */
    var saverLibraryOpen by mutableStateOf(false)

    /**
     * 控制中心每页上次聚焦的行：页名（见 ControlCenter.kt 的 MEMO_*）→ 行 tag。
     *
     * 面板内容在 AnimatedVisibility 里，关掉就退出组合，页内 remember 的 FocusRequester 全丢；
     * 所以记忆必须挂在这里（ViewModel 活整个 Home），关面板也不清：重新打开时回到上次那行，
     * 和从二级页返回一样。条件行（开机、更新、安装引导）下次可能不在了，恢复时兜底到首项。
     * 普通字段而不是 mutableStateOf：只当记忆读，不参与重组。
     */
    val ccFocusMemo = HashMap<String, String>()
    /**
     * 控制中心里有子菜单正开着（答题的「每题奖励」）：返回键交给子菜单自己收，
     * 面板别把它吃掉 —— 面板的返回键处理在 preview 阶段，比子菜单的 BackHandler 先跑。
     */
    var ccInnerBack by mutableStateOf(false)
    var movingKey by mutableStateOf<String?>(null); private set

    var network by mutableStateOf(NetworkStatus()); private set
    var volume by mutableStateOf(VolumeStatus()); private set
    var sources by mutableStateOf<List<TvSource>>(emptyList()); private set
    var homeStatus by mutableStateOf(HomeStatus.NotDefault); private set
    var homeGuardEnabled by mutableStateOf(false); private set
    var homeGuardRunning by mutableStateOf(false); private set

    private fun refreshGuardState(ctx: Context) {
        homeGuardEnabled = runCatching { app.orchard.tv.guard.GuardSetup.isEnabled(ctx) }.getOrDefault(false)
        homeGuardRunning = app.orchard.tv.guard.HomeGuardService.isRunning
    }

    /** Panel brightness 0..1, or null when Aerial cannot change it on this TV. */
    var brightness by mutableStateOf<Float?>(null); private set
    var brightnessBoost by mutableStateOf<Boolean?>(null); private set

    /**
     * When the Control Center row last took a step (uptime ms). The light engine reports the new
     * level a moment after the write, so a poll that runs in between must not put the previous step
     * back on screen.
     */
    private var brightnessActedAt = 0L

    /**
     * Levels the row asked for, newest kept: between the repeats of a held key the engine only needs
     * the level it is to end on. Written off the main thread, in order.
     */
    private val brightnessSteps = Channel<Int>(Channel.CONFLATED)

    /** XGIMI's light engine steps its own levels; every other TV steps the panel in percent. */
    private val xgimiBrightness by lazy { SystemProbe.hasXgimiBrightness }

    /**
     * Set when Home is pressed: go back to the top row. Done once the window has focus again,
     * since a focus request made while another app is in front is lost.
     */
    var homeResetPending by mutableStateOf(false)

    /** When a key, a touch or coming back to the front last reset the idle timer (uptime ms). */
    var lastInputAt by mutableLongStateOf(0L)

    /**
     * 开机动画正在播放：桌面图标与时钟隐藏、壁纸单独播，按键只用于跳过。
     * 由 HomeScreen 按时长结束，MainActivity 跳过时也会置 false。
     */
    var bootIntroActive by mutableStateOf(false)

    /**
     * 切换图标样式（横幅/方格）时，整屏磁贴要按新形状重做（reload 约 0.5~2 秒）。
     * 重载期间把桌面前景淡出、完成后淡入，掩盖那一下卡顿；设置面板画在前景层外，不受影响。
     */
    var iconStyleSwitching by mutableStateOf(false)

    /** Home is the resumed activity: the aerial wallpaper only moves while it is. */
    var resumed by mutableStateOf(false)

    /**
     * Paused only by Home's bounce on Xiaomi (HomeGuardService.backOnPause), and being brought
     * straight back: the wallpaper's film plays on as if still resumed. Let go, it left the window
     * black where the film showed through until Aerial was back 150 ms later, and then started over
     * (MiTV-MFTR0, Android 14).
     */
    var homeBounce by mutableStateOf(false)

    /** In front for the wallpaper's film: resumed, or only bouncing off Home (homeBounce). */
    val filmFront: Boolean get() = resumed || homeBounce

    /** Aerial's screensaver is up (see MainActivity's idle timer). */
    var screensaverVisible by mutableStateOf(false)

    /** 面板打开时 Home 已经换成一张压过遮罩的截图：ControlCenter 不再自己画那层黑。 */
    var homeShotUp by mutableStateOf(false)
    val screensaverSkips = ScreensaverSkips()

    /** The phone page's arranging: the tile menu's steps, without the focus moves that go with them on the TV. */
    // Declared before init, which hands it to AppCatalog.
    private val layoutOps: LayoutOps = object : LayoutOps {
        override fun move(key: String, target: String) { store.move(key, target); arrange() }
        override fun moveInFolder(key: String, target: String) { store.moveInFolder(key, target); arrange() }
        override fun hide(key: String) = this@HomeViewModel.hide(key)
        override fun unhide(key: String) = this@HomeViewModel.unhide(key)
        override fun toFolder(key: String, id: String?) { putInFolder(key, id) }
        override fun outOfFolder(key: String) = takeOutOfFolder(key)
        override fun ungroup(id: String) = this@HomeViewModel.ungroup(id)
    }

    private var loadJob: Job? = null

    /** A tile picture set or removed from the phone page; see CustomIcons.onChange; before init, which registers it. */
    private val customIconsChanged: () -> Unit = {
        DiagLog.i("custom icons changed; reloading Home")
        reload()
    }

    init {
        AppCatalog.renameFolder = ::renameFolder
        AppCatalog.pinSource = ::pinSourceById
        AppCatalog.layout = layoutOps
        reload()
        // The light engine is written off the main thread: a held key repeats every few tens of ms,
        // and doing the HAL call on the key's own thread left the row lagging behind the picture.
        viewModelScope.launch(Dispatchers.Default) {
            for (level in brightnessSteps) SystemProbe.setXgimiBrightnessLevel(level)
        }
        // 答题守护：桌面开关是唯一真源，启动时同步给 datitv，避免家长页显示与实际不一致。
        runCatching { QuizLink.syncGuard(getApplication()) }
        // A tile picture set or removed from the phone page.
        CustomIcons.onChange(customIconsChanged)
        // Library pictures that arrived, or the library turned on or off.
        viewModelScope.launch { snapshotFlow { IconLibrary.version }.drop(1).collect { reload() } }
        // 切「横幅/方格」时重画出图（老版就是 reload）。整屏重做会卡一下，
        // 所以先把前景淡出、reload 完再淡入；面板在前景层外，用户操作不受影响。
        var iconSwitchJob: Job? = null
        viewModelScope.launch {
            snapshotFlow { AerialSettings.squareIcons }.drop(1).collect {
                if (!loaded) return@collect
                iconSwitchJob?.cancel()
                iconSwitchJob = viewModelScope.launch {
                    iconStyleSwitching = true
                    // 等一次淡出的时间再重载，让旧画面先退场（跟 HomeScreen 的 tween 对齐）。
                    delay(ICON_FADE_OUT_MS)
                    reload()
                    runCatching { loadJob?.join() }
                    // 给重组一帧落定，再淡入，避免淡入时还在换图。
                    delay(ICON_FADE_SETTLE_MS)
                    iconStyleSwitching = false
                }
            }
        }
        // 大圆弧 / 小圆弧：磁贴画的是按圆角预烘好的面（TileFaces），而磁盘缓存的 key 里也带圆角
        // （TileDiskCache），单靠 prepareFaces() 重烤的是内存里按旧圆角生成的那张图，所以以前点了一点反应都没有。
        // 跟「横幅/方格」一样走 reload()，整屏按新圆角重做一次（约 0.5~2 秒，一次淡入）。
        viewModelScope.launch {
            snapshotFlow { AerialSettings.compactDockCorners }.drop(1).collect {
                // 立刻把旧圆角的面整表作废（下一帧按新圆角重画），再整屏重做一次。
                TileFaces.dropAll()
                if (loaded) reload()
            }
        }
        offerSetupOnce()
        // 橙龙定制：配置导出/恢复。盯住关键设置的改动，重装后第一次起来自动导回上次那份。
        ConfigBackup.watch(context)
        viewModelScope.launch {
            delay(3_000)
            checkConfigBackup()
        }
        // An input's device or name, chosen from its tile's menu or the phone page.
        viewModelScope.launch { snapshotFlow { SourceLooks.all }.drop(1).collect { if (loaded) arrange() } }
        // An app renamed on the phone page.
        viewModelScope.launch { snapshotFlow { AppNames.all }.drop(1).collect { if (loaded) arrange() } }
        viewModelScope.launch { snapshotFlow { AerialSettings.previewApps }.drop(1).collect { if (loaded) arrange() } }
        // Into or out of Kids and Elders mode, or its tiles chosen: another Home.
        viewModelScope.launch {
            snapshotFlow { listOf(Restricted.active, Restricted.enabled, Restricted.allowed, overlay == Overlay.Kids, AerialSettings.pinSet) }.drop(1).collect {
                if (loaded) { arrange(); prepareFaces() }
            }
        }
        // What the mode keeps away or warns of, said at the top of Home.
        viewModelScope.launch {
            snapshotFlow { Restricted.blocked }.drop(1).collect { b ->
                if (b != null) notify(context.getString(R.string.kids_blocked, b.first), Glyph.Kids)
            }
        }
        viewModelScope.launch { snapshotFlow { Restricted.warning }.drop(1).collect { w -> if (w != null) notify(w.first, Glyph.Kids) } }
        // Another number of apps a row: the artwork again if four a row wants it larger, else
        // every face at the new size, before the tiles draw them.
        viewModelScope.launch {
            snapshotFlow { AerialSettings.homeColumns }.drop(1).collect {
                if (TileArtFactory.fitColumns()) reload() else if (loaded) prepareFaces()
            }
        }
    }

    /**
     * 配置备份：重装、换盒子之后第一次起来，发现上次的备份就直接导入（橙龙定制，默认不问）。
     * 导入后界面重建一次，布局、壁纸和设置才会按新配置起来。
     */
    var configRestored by mutableStateOf(false)
        private set

    /** 只在「看起来刚装好」且有备份时导入，别盖掉现在用的配置。 */
    fun checkConfigBackup() {
        if (configRestored) return
        val backup = runCatching { ConfigBackup.pending(context) }.getOrNull() ?: return
        val ok = runCatching { ConfigBackup.restore(context, backup) }.getOrDefault(false)
        if (!ok) return
        configRestored = true
        notify(context.getString(R.string.config_restore_auto, backup.count), Glyph.Check)
    }

    /** 界面已经按恢复后的配置重建过桌面了，把这个一次性标记收掉，免得重建后又重建。 */
    fun configReloadDone() {
        configRestored = false
    }

    /** Offer configuration once without interrupting another overlay or the screensaver. */
    private fun offerSetupOnce() {
        val prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean("setup_offered", false)) return
        viewModelScope.launch {
            delay(4_000)
            while (overlay != Overlay.None || screensaverVisible) delay(500)
            val status = SystemProbe.homeStatus(context)
            if (status == HomeStatus.NotDefault || status == HomeStatus.Guarded) {
                prefs.edit().putBoolean("setup_offered", true).apply()
                overlay = Overlay.ControlCenter(CcPage.SetHome)
            }
        }
    }

    /** PackageManager's change counter when the list was last loaded (Android 8+). */
    private var packagesSeen = 0

    /**
     * Apps installed or removed while Aerial was in the background (from an app store in front)
     * send no broadcast Aerial hears: it listens only while started. Catch up when Home comes back
     * (issue #55). Before Android 8 there is no change counter; the reload is cheap, tiles are cached.
     */
    fun reloadIfPackagesChanged() {
        if (!loaded) return
        if (Build.VERSION.SDK_INT >= 26 && context.packageManager.getChangedPackages(packagesSeen) == null) return
        reload()
    }

    fun reload() {
        if (Build.VERSION.SDK_INT >= 26) {
            packagesSeen = context.packageManager.getChangedPackages(0)?.sequenceNumber ?: packagesSeen
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val ctx = context
            val started = SystemClock.uptimeMillis()
            // The inputs are probed while the apps load: one after the other, a cold start waited
            // for both in turn (0.1-0.8 s more on the TVs in issues #452, #454, #537).
            val probing = async(Dispatchers.Default) { SystemProbe.sources(ctx) }
            // A cold start reads only the first rows' tiles whole; the rest follow just after.
            val first: ((Set<String>) -> Set<String>)? = if (loaded) null else { installed -> store.leading(LEADING_TILES, installed) }
            all = AppCatalog.load(ctx, first)
            // Where it went: waiting for a thread, the package queries, the tiles, then waiting for
            // the main thread (busy with Home's first frames on a cold start).
            val (from, queried, done) = AppCatalog.lastTiming
            val now = SystemClock.uptimeMillis()
            DiagLog.i("${all.size} apps in ${now - started} ms (wait ${from - started}, queries ${queried - from}, " +
                "tiles ${done - queried}, main ${now - done})")
            viewModelScope.launch {
                sources = probing.await()
                arrange()
                prepareFaces()
            }
            arrange()
            prepareFaces()
            val wasLoaded = loaded
            if (!wasLoaded) {
                DiagLog.i("Home loaded: ${apps.size} tiles, ${sources.size} inputs, ${SystemClock.uptimeMillis() - started} ms")
                catchUpAfterBoot()
            }
            loaded = true
            // Counted from this load's own list: a second Home (the guard starting MainActivity
            // again just after a cold start, Xiaomi MiTV-MFTR0) loads at the same time, and a count
            // kept in AppCatalog was cleared by the other one's second pass, leaving this Home's
            // placeholders on screen for good.
            val waiting = all.count { it.art.placeholder }
            if (first != null || waiting > 0) {
                viewModelScope.launch {
                    val rest = SystemClock.uptimeMillis()
                    all = AppCatalog.load(ctx)
                    arrange()
                    prepareFaces()
                    DiagLog.i("$waiting more tiles in ${SystemClock.uptimeMillis() - rest} ms")
                }
            }
            refreshIconLibrary()
        }
    }

    /** Ready-made pictures for the apps just loaded, in the background; Home reloads when some arrive. */
    private fun refreshIconLibrary() {
        val installed = all.mapTo(HashSet()) { it.packageName }
        viewModelScope.launch {
            if (IconLibrary.refresh(installed)) IconLibrary.changed()
        }
    }

    private suspend fun prepareFaces(entries: List<AppEntry>, focused: Boolean = false) {
        val dm = context.resources.displayMetrics
        withContext(Dispatchers.Default) {
            TileFaces.prepare(entries.map { it.art }.filterNot { it.placeholder }, dm.widthPixels, canvasDensity(dm), focused)
        }
    }

    private var facesJob: Job? = null

    /**
     * The tiles' faces, in the background: made on each tile's first draw, the whole grid's held up
     * the main thread at once (see TileFaces). Then the top row's faces at the focused size, which a
     * tile otherwise makes the first time it is focused, on the main thread.
     */
    private fun prepareFaces() {
        val shown = apps + folderApps.values.flatten()
        val row = apps.take(AerialSettings.homeColumns)
        facesJob?.cancel()
        facesJob = viewModelScope.launch {
            val started = SystemClock.uptimeMillis()
            prepareFaces(shown)
            DiagLog.i("tile faces in ${SystemClock.uptimeMillis() - started} ms")
            delay(1_000)
            prepareFaces(row, focused = true)
        }
    }

    /**
     * Taking over early in a boot, Aerial can list the apps before the system has registered them
     * all, and apps that were already installed send no broadcast later: the missing ones stayed
     * missing until Aerial restarted (Konka LED60R1, issue #394; old Konka on Android 5.1, #170).
     * Looks again a minute and three minutes into the boot, and changes Home only if the list did.
     */
    private fun catchUpAfterBoot() {
        if (SystemClock.elapsedRealtime() >= BOOT_CATCH_UP_MS.last()) return
        viewModelScope.launch {
            for (at in BOOT_CATCH_UP_MS) {
                val wait = at - SystemClock.elapsedRealtime()
                if (wait <= 0) continue
                delay(wait)
                val again = AppCatalog.load(context)
                if (again.map { it.key }.toSet() == all.map { it.key }.toSet()) continue
                DiagLog.i("${again.size - all.size} more apps a while into the boot")
                all = again
                arrange()
            }
        }
    }

    private fun arrange() {
        // Pinned TV inputs share the grid, order and hiding with the apps.
        val pinned = sources.filter { it.id in AerialSettings.pinnedSources }.map { sourceEntry(context, it) }
        AppCatalog.pinnedSources = pinned
        AppCatalog.sources = sources
        // The inputs Android itself lists can play behind Home through a TvView; the ones Aerial
        // makes up for TCL, Skyworth and the like open only in the maker's own player.
        Wallpapers.setSources(
            sources.filter { (it.kind == SourceKind.Hdmi || it.kind == SourceKind.DisplayPort) && '/' in it.id }
                .map { it.id to (it.deviceName?.let { d -> "${it.label} · $d" } ?: it.label) },
        )
        // Names typed on the phone page stand in for the apps' own, everywhere Home shows one.
        val named = all.map { e -> AppNames.of(e.key)?.let { e.copy(label = it) } ?: e }
        val arrangement = store.arrange(named + pinned) { folder, inside ->
            val shown = inside.take(9).map { it.art }
            val art = folderArt[folder.id]?.takeIf { (made, _) -> made.size == shown.size && made.indices.all { made[it] === shown[it] } }?.second
                ?: TileArtFactory.forFolder(shown).also { folderArt[folder.id] = shown to it }
            folderEntry(folder, art)
        }
        // With a PIN set the phone page can set the mode up too.
        val kids = Restricted.enabled || overlay == Overlay.Kids || AerialSettings.pinSet
        kidsCandidates = if (!kids) emptyList() else {
            val unpinned = sources.filter { it.id !in AerialSettings.pinnedSources }.map { sourceEntry(context, it) }
            arrangement.home.flatMap { e -> e.folder?.let { arrangement.folders[it.id].orEmpty() } ?: listOf(e) } +
                arrangement.hidden + unpinned
        }
        AppCatalog.kidsCandidates = kidsCandidates
        if (kids) noteKidsPackages()
        apps = when {
            Restricted.active -> Restricted.allowed.mapNotNull { key -> kidsCandidates.firstOrNull { it.key == key } }
            else -> AerialSettings.previewApps.takeIf { it > 0 }?.let { arrangement.home.take(it) } ?: arrangement.home
        }
        AppCatalog.home = arrangement.home
        AppCatalog.folderApps = arrangement.folders
        AppCatalog.hiddenApps = arrangement.hidden
        AppCatalog.folders = arrangement.home.filter { it.folder != null }
        folderApps = arrangement.folders
        hiddenApps = arrangement.hidden
    }

    /** Each input intent's player package, by the intent's URI: resolving it is a PackageManager query. */
    private val players = HashMap<String, String?>()

    private fun playerOf(source: TvSource): String? = players.getOrPut(source.intent.toUri(0)) {
        source.intent.component?.packageName
            ?: runCatching { context.packageManager.resolveActivity(source.intent, 0)?.activityInfo?.packageName }.getOrNull()
    }

    /** The packages Home Guard lets through in the mode, and the inputs' players it keeps away otherwise. */
    private fun noteKidsPackages() {
        val allowed = kidsCandidates.filter { it.key in Restricted.allowed }
            .mapNotNullTo(HashSet()) { e -> e.source?.let(::playerOf) ?: e.component.packageName }
        Restricted.notePackages(allowed, sources.mapNotNullTo(HashSet(), ::playerOf))
    }

    /**
     * Leaves Kids and Elders mode for now, once the PIN is right; it comes back by itself. The PIN
     * also unlocks the rest, as any PIN entry does: the parent who just typed it was asked again on
     * opening Settings right after (issue #718). Locked again as ever, on an app, the screensaver,
     * standby or Home.
     */
    fun leaveKidsMode() {
        overlay = Overlay.Pin(PinMode.Unlock) {
            Restricted.suspend()
            overlay = Overlay.None
        }
    }

    /** Opens the mode's setup: with the PIN, or choosing one first, since leaving the mode needs it. */
    /** 开启守护不拦密码：谁都能把儿童/长辈模式打开；关闭才要家长密码（见 [whenUnlocked]）。 */
    fun setUpKidsMode() {
        overlay = Overlay.Kids
    }

    /** An app or folder on Home, or an app inside a folder. */
    fun entry(key: String): AppEntry? = apps.firstOrNull { it.key == key } ?: folderApps.values.flatten().firstOrNull { it.key == key }

    /** The folders on Home, in order, for "Move to Folder". */
    fun folders() = store.folders()

    /**
     * Puts [key] into folder [id], or into a new folder named after what the app is, which takes
     * its place on Home. Returns the folder's key.
     */
    fun putInFolder(key: String, id: String?): String {
        val names = context.resources.getStringArray(R.array.folder_names)
        val app = entry(key)
        // Firmware apps are what most folders on a TV are for.
        val base = if (app != null && !app.removable && app.source == null) names[0] else context.getString(R.string.folder_default)
        val taken = store.folders().map { it.name }.toSet()
        val name = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base $it" }.first { it !in taken }
        val folder = store.putInFolder(key, id, name)
        arrange()
        return FOLDER_KEY_PREFIX + folder
    }

    fun takeOutOfFolder(key: String) {
        store.takeOutOfFolder(key)
        arrange()
    }

    fun renameFolder(id: String, name: String) {
        store.renameFolder(id, name)
        arrange()
    }

    fun ungroup(id: String) {
        store.ungroup(id)
        folderArt.remove(id)
        arrange()
    }

    /** Drops the picture chosen on the phone page; the tile goes back to the app's own artwork. */
    fun resetIcon(key: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { CustomIcons.clear(key) }
            CustomIcons.changed()
        }
    }

    /** A line at the top of Home that goes away by itself, confirming a choice made out of sight. */
    var notice by mutableStateOf<String?>(null); private set
    var noticeGlyph by mutableStateOf(Glyph.Power); private set
    private var noticeJob: Job? = null

    /** 归类：把系统应用收进一个文件夹，返回移动了几个。 */
    /**
     * 归类：把「系统应用」收进一个文件夹（不动用户自己装的）。
     * 只收还没进文件夹、没隐藏、不是信号源/快捷方式/文件夹本身的那些，返回移动了几个。
     */
    /**
     * 「归类」: sorts the apps the grid shows — everything past the first screen — into folders by
     * category, one folder per category that has more than one app. The first screen is left as it
     * is: those are the apps the owner put in reach of the sofa. Apps already in one of these
     * category folders are sorted again, so running it after a better rule moves them over.
     */
    /** 归类之后要落焦的图标（第二屏第一个）：Home 关掉面板时用它把画面带到第二屏。 */
    var gridJumpKey by mutableStateOf<String?>(null)

    fun groupAppsOnGrid(): Int = runCatching {
        val columns = AerialSettings.homeColumns
        val front = if (AerialSettings.oneRowHome) columns else columns * 2
        val names = AppGroup.entries.associateWith { context.getString(it.title) }
        val mine = store.folders().filter { it.name in names.values }.flatMap { it.apps }.toSet()
        val hidden = hiddenApps.map { it.key }.toSet()
        val byKey = all.associateBy { it.key }
        val byGroup = LinkedHashMap<AppGroup, MutableList<AppEntry>>()
        // 设置保持独立、不进任何归类文件夹（户主要求：放在所有文件夹前面）。
        val settingsInFolders = mutableListOf<String>()
        fun take(app: AppEntry) {
            if (app.key in Defaults.settingsApps) {
                // 只处理归类文件夹里的设置。用户手动把设置放进自己的文件夹时不碰，
                // 尊重手动排序。
                if (app.folder?.name in names.values) {
                    settingsInFolders += app.key
                }
                return
            }
            if (app.folder != null || app.shortcut != null || app.source != null) return
            if (app.key in hidden) return
            DiagLog.i("sort ${app.label} (${app.key}) -> ${app.group}")
            byGroup.getOrPut(app.group) { mutableListOf() }.add(app)
        }
        apps.forEachIndexed { index, app -> if (index >= front) take(app) }
        mine.mapNotNull { byKey[it] }.forEach(::take)
        // 之前被归类进文件夹的设置应用，移回桌面。
        settingsInFolders.forEach(store::takeOutOfFolder)
        var moved = 0
        val folderIds = mutableListOf<String>()
        for ((group, list) in byGroup) {
            if (list.size < 2) continue
            val name = names.getValue(group)
            var id: String? = store.folders().firstOrNull { it.name == name }?.id
            for (app in list) {
                id = store.putInFolder(app.key, id, name)
                moved++
            }
            if (id != null) folderIds += id
        }
        // 归类文件夹整体移到最后：System 排最后，其它按 AppGroup 现有相对顺序。
        val ordered = folderIds.sortedBy { id ->
            val name = store.folders().firstOrNull { it.id == id }?.name
            val group = names.entries.firstOrNull { it.value == name }?.key
            val i = AppGroup.entries.indexOf(group)
            if (group == AppGroup.System) AppGroup.entries.size else i.coerceAtLeast(0)
        }
        store.moveFoldersToEnd(ordered)
        // 设置排在第一个文件夹之前（不动用户手动建的文件夹，只挪设置自身）。
        store.moveBeforeFolders(all.filter { it.key in Defaults.settingsApps }.map { it.key })
        reload()
        // 归完直接把画面带到第二屏，让户主看见结果
        gridJumpKey = apps.getOrNull(front)?.key
        moved
    }.getOrDefault(0)

    /** 清理浮层：动画显示期间为 true。 */
    var cleanupVisible by mutableStateOf(false); private set
    /** 清理结果（MB）；null 表示还在清理。 */
    var cleanupFreed by mutableStateOf<Int?>(null); private set
    /** Android 14 无 root 时系统不让结束别人进程：浮层要如实说明，不说成「没有可清理的」。 */
    var cleanupRestricted by mutableStateOf(false); private set

    /** 点「清理」：显示浮层 → 后台清理 → 浮层显示结果 → 自动收起。 */
    fun runCleanup(context: Context) {
        if (cleanupVisible) return
        cleanupVisible = true
        cleanupFreed = null
        cleanupRestricted = false
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { app.orchard.tv.system.Cleanup.run(context) }.getOrNull()
            }
            cleanupFreed = result?.freedMb
            cleanupRestricted = result?.restricted == true
            delay(1_400)
            cleanupVisible = false
        }
    }

    fun notify(text: String, glyph: Glyph = Glyph.Power) {
        notice = text
        noticeGlyph = glyph
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(4000)
            notice = null
        }
    }

    /** What the TV opens when switched on, named as Home names it; null for nothing. */
    fun bootTargetLabel(): String? {
        AerialSettings.bootApp?.let { pkg -> return entry(pkg)?.label ?: hiddenApps.firstOrNull { it.key == pkg }?.label ?: pkg }
        val id = AerialSettings.bootSource ?: return null
        return entry(SOURCE_KEY_PREFIX + id)?.label ?: sources.firstOrNull { it.id == id }?.label
    }

    /**
     * Opens [pkg] or the input [sourceId] when the TV is switched on, or nothing with both null,
     * and says so: the choice is made in a menu, and what it replaced is otherwise gone unseen.
     */
    fun chooseBootTarget(pkg: String? = null, sourceId: String? = null) {
        val before = bootTargetLabel()
        if (pkg != null) AerialSettings.chooseBootApp(pkg) else AerialSettings.chooseBootSource(sourceId)
        val after = bootTargetLabel()
        when {
            after == null -> before?.let { notify(context.getString(R.string.notice_boot_off, it)) }
            before != null && before != after -> notify(context.getString(R.string.notice_boot_switch, after, before))
            else -> notify(context.getString(R.string.notice_boot_on, after))
        }
    }

    /** The phone page pins by input id. */
    private fun pinSourceById(id: String, pinned: Boolean) {
        sources.firstOrNull { it.id == id }?.let { setSourcePinned(it, pinned) }
    }

    /** Pins a TV input to Home (as the first tile, where it is easiest to reach) or takes it off. */
    fun setSourcePinned(source: TvSource, pinned: Boolean) {
        AerialSettings.setPinned(source.id, pinned)
        arrange()
        if (pinned) {
            val key = apps.firstOrNull { it.source?.id == source.id }?.key
            val first = apps.firstOrNull()?.key
            if (key != null && first != null && key != first) {
                store.move(key, first)
                arrange()
            }
        }
    }

    fun refreshSystem() {
        viewModelScope.launch {
            val ctx = context
            // Brightness off the main thread too: on MiTV without picture_backlight its first read
            // probes the panel over binder (MitvPanel.usable).
            val (n, v, s) = withContext(Dispatchers.Default) {
                Triple(SystemProbe.network(ctx), SystemProbe.volume(ctx), SystemProbe.sources(ctx))
            }
            // Home status before the brightness, apart from it: a brightness read that waits on a
            // vendor binder must not keep the panel saying "not the default home" (issue #892).
            homeStatus = withContext(Dispatchers.Default) { SystemProbe.homeStatus(ctx) }
            refreshGuardState(ctx)
            val level = withContext(Dispatchers.Default) { Brightness.level(ctx) }
            network = n; volume = v
            // TvSource holds an Intent, which has no value equality; compare what a tile shows.
            // The route too: a corrected Xiaomi source id changes nothing a tile shows.
            fun shown(list: List<TvSource>) = list.map { listOf(it.id, it.label, it.deviceName, it.intent.toUri(0)) }
            if (shown(s) != shown(sources)) { sources = s; arrange() } else sources = s
            brightness = level
        }
    }

    /**
     * What Control Center shows that changes while it is open with nothing to tell us: whether Home
     * Guard is bound (it binds a few seconds after Aerial starts, and the panel kept showing "not the
     * default home screen" until it was opened again) and the brightness, if something else sets it.
     * The volume and the network have broadcasts of their own (refreshSystem, refreshNetwork), and the
     * input list is not rebuilt here. Assigning equal values redraws nothing.
     */
    /**
     * Inputs again, for the inputs page while it lists none. Skyworth skyT963 (1AA46_V58FP,
     * Android 9) fills its source list some 30 s after boot, after Aerial has loaded and while it
     * stays in front, so nothing re-probed it (PR #507, by Sakurasan, checked on that TV).
     */
    fun refreshSources() {
        viewModelScope.launch {
            val ctx = context
            val s = withContext(Dispatchers.Default) { SystemProbe.sources(ctx) }
            if (s.isNotEmpty() && sources.isEmpty()) { sources = s; arrange() }
        }
    }

    fun refreshPanel() {
        viewModelScope.launch {
            val ctx = context
            homeStatus = withContext(Dispatchers.Default) { SystemProbe.homeStatus(ctx) }
            refreshGuardState(ctx)
            brightness = withContext(Dispatchers.Default) { Brightness.level(ctx) }
        }
    }

    suspend fun discoverBrightnessBoost() {
        XgimiBoost.discover(context)
        refreshBrightness()
    }

    /** Poll the light engine and Boost together, including changes from the native overlay. */
    fun refreshBrightness() {
        viewModelScope.launch {
            val (level, boost) = withContext(Dispatchers.Default) {
                Brightness.level(context) to XgimiBoost.enabled()
            }
            // A step taken while this read was in flight is newer than the level it read; the poll
            // after the key is released puts the light engine's own answer back.
            if (SystemClock.elapsedRealtime() - brightnessActedAt < POLL_QUIET_MS) return@launch
            brightness = level
            brightnessBoost = boost
        }
    }

    fun refreshNetwork() { network = SystemProbe.network(context) }

    /**
     * For the volume broadcast, one per step. It used to run refreshSystem, which read the level,
     * then the inputs and brightness, and only then showed that level: holding a key on the slider,
     * the steps outran those reads, and it jumped back to older levels (issue #445).
     */
    fun refreshVolume() { volume = SystemProbe.volume(context) }

    fun adjustVolume(direction: Int) {
        SystemProbe.adjustVolume(context, direction)
        volume = SystemProbe.volume(context)
    }

    fun adjustBrightness(direction: Int) {
        val current = brightness
        if (xgimiBrightness && current != null) {
            // Step from what the row shows and hand the write to the queue: the key's own thread
            // stays free, and the row moves with the picture instead of after it.
            if (brightnessBoost == true && direction > 0) return
            // One step down from 10+ is ordinary 10; subsequent steps use DLP levels 9..1.
            val next = if (brightnessBoost == true) 1f else Brightness.xgimiStep(current, direction) ?: return
            if (brightnessBoost != null) brightnessBoost = false
            brightness = next
            brightnessActedAt = SystemClock.elapsedRealtime()
            brightnessSteps.trySend(Math.round(next * SystemProbe.xgimiBrightnessMax))
            return
        }
        brightness = Brightness.adjust(context, direction)
    }

    fun toggleMute() {
        SystemProbe.toggleMute(context)
        volume = SystemProbe.volume(context)
    }

    /** Runs [action] at once, or after the parental PIN when one is set (issue #10). */
    fun whenUnlocked(action: () -> Unit) {
        if (!AerialSettings.locked) action()
        else overlay = Overlay.Pin(PinMode.Unlock) { overlay = Overlay.None; action() }
    }

    fun hide(key: String) {
        store.hide(key)
        arrange()
    }

    fun unhide(key: String) {
        store.unhide(key)
        arrange()
    }

    /** 文件夹内换位时不为 null：保持文件夹打开，只改文件夹内部的顺序 */
    var movingFolder by mutableStateOf<String?>(null)

    fun startMoveInFolder(folderId: String, key: String) {
        overlay = Overlay.Folder(folderId)
        movingFolder = folderId
        movingKey = key
    }

    fun moveInFolderBy(delta: Int) {
        val folder = movingFolder ?: return
        val key = movingKey ?: return
        val list = folderApps[folder] ?: return
        val from = list.indexOfFirst { it.key == key }
        if (from < 0) return
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to == from) return
        store.moveInFolder(key, list[to].key)
        arrange()
    }

    fun startMove(key: String) {
        overlay = Overlay.None
        movingKey = key
    }

    /** Moves the app being moved by [delta] slots in the visible grid. */
    fun moveBy(delta: Int) {
        val key = movingKey ?: return
        val from = apps.indexOfFirst { it.key == key }
        if (from < 0 || apps.isEmpty()) return
        // apps 为空时 lastIndex 是 -1，coerceIn(0, -1) 会抛异常（空区间）。
        val to = (from + delta).coerceIn(0, apps.lastIndex.coerceAtLeast(0))
        if (to == from) return
        store.move(key, apps[to].key)
        arrange()
    }

    fun endMove() { movingKey = null; movingFolder = null }

    /**
     * Home was pressed. On Home itself focus goes back to the top row, as on tvOS; coming back
     * from an app opened from the grid, focus stays on that app's tile.
     */
    fun onHomePressed(resetFocus: Boolean = true) {
        screensaverVisible = false
        AerialSettings.relock()
        overlay = Overlay.None
        movingKey = null
        if (resetFocus) homeResetPending = true
    }

    override fun onCleared() {
        CustomIcons.removeOnChange(customIconsChanged)
        if (AppCatalog.renameFolder == ::renameFolder) AppCatalog.renameFolder = null
        if (AppCatalog.pinSource == ::pinSourceById) AppCatalog.pinSource = null
        if (AppCatalog.layout === layoutOps) AppCatalog.layout = null
    }
}


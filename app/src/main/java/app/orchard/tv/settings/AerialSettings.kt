package app.orchard.tv.settings

import android.content.Context
import app.orchard.tv.system.DiagLog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import android.os.SystemClock
import java.util.Calendar
import android.provider.Settings
import app.orchard.tv.apps.IconLibrary
import app.orchard.tv.ui.home.Greetings
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.system.DeviceClass
import app.orchard.tv.wallpaper.AerialQuality

/**
 * How the focused app shows itself, named after tvOS's Accessibility > Increase Contrast > Focus Style.
 *
 * tvOS's standard focus relies on the Siri Remote's touch surface: the icon tilts with the thumb, and
 * that motion is what the eye follows. With the D-pad remotes these TVs ship with, the icon only
 * grows, and owners lost track of it. Only two styles now (2026-12-11): Standard and LiquidLens;
 * High Contrast was folded into Standard (its 2dp white frame), including Elders mode.
 */
enum class FocusStyle(val key: String) {
    Standard("standard"),

    /** 照 Halo 3.5 的液态透镜：焦点框滑过去，图标上盖一层玻璃高光和扫光，不画白环。 */
    LiquidLens("liquid_lens");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Standard
    }
}

/** 焦点动效（四选一 + 关）。斗争互斥：同时画两套提示很乱。 */
enum class DockEffect(val key: String) {
    Off("off"),
    Underline("underline"),
    Marquee("marquee"),
    Sweep("sweep"),
    Wave("wave");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Underline
    }
}

/**
 * Where interface sounds come from. The TV's own are silent wherever its key sound setting is off,
 * which many TVs ship with (Sony, issue #160; #169), so that is not the default there.
 */
enum class UiSounds(val key: String) {
    Tv("tv"), Aerial("aerial"), Off("off");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key }
    }
}

/**
 * How much of the interface's light and motion to draw. Full is the glass panels, a focused tile's
 * sheen, parallax and shadow, and the panel's highest refresh rate. Lite draws the panels in plain
 * dark glass (no offscreen layer per frame), a focused tile without sheen, parallax or shadow, and
 * stays at 60 Hz: for TVs whose GPU cannot keep up (issues #232, #354). Auto is Lite on a low-end
 * TV (DeviceClass) and Full elsewhere.
 */
/** 时钟位置：左 / 中 / 右。 */
/** 天气显示：简要（只温度）/ 按小时 / 大号。 */
enum class WeatherStyle(val key: String) {
    Brief("brief"), Hours("hours"), Big("big");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Hours
    }
}

enum class ClockPlace(val key: String) {
    Left("left"), Center("center"), Right("right");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Left
    }
}

enum class Effects(val key: String) {
    Auto("auto"), Full("full"), Lite("lite");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Auto
    }
}

/** Aerial's own preferences. Compose state, written on the main thread only. */
object AerialSettings {

    /** 开机动画时长范围（秒）：3~20，电视端条形控制；默认 5。 */
    val BOOT_ANIMATION_RANGE = 3..20

    /** 池塘画面亮度范围（百分比）：80~140，条形控制，5 一档；默认 115。 */
    const val POND_BRIGHTNESS_MIN = 80
    const val POND_BRIGHTNESS_MAX = 140
    const val POND_BRIGHTNESS_STEP = 5
    const val POND_BRIGHTNESS_DEFAULT = 115
    val POND_BRIGHTNESS_RANGE = POND_BRIGHTNESS_MIN..POND_BRIGHTNESS_MAX

    /** 池塘季节选「跟随」时的存值：按设备时区的当前月份算。 */
    const val SEASON_AUTO = "auto"

    /** 桌面宠物：种类 key（"off" 为不显示）。 */
    var petKindKey by mutableStateOf("long")
    /** single / family */
    /** 图标样式：false=横幅（16:9），true=方格（1:1）。 */
    /** 长按 Home 键：false=交给系统（最近任务），true=清理后台。 */
    var homeHoldCleanup by mutableStateOf(false)

    fun chooseHomeHoldCleanup(on: Boolean) {
        homeHoldCleanup = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("home_hold_cleanup", on) }
    }

    var weatherStyle by mutableStateOf(WeatherStyle.Hours); private set

    fun chooseWeatherStyle(style: WeatherStyle) {
        weatherStyle = style
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("weather_style", style.key) }
    }

    /** 是否显示问候语。 */
    /** 问候语 9 句（和 Greetings.DEFAULTS 一一对应，空串表示该时段不显示）。 */
    var greetings: List<String> by mutableStateOf(Greetings.defaultTexts)
        private set

    var showGreeting by mutableStateOf(true); private set

    fun chooseShowGreeting(on: Boolean) {
        showGreeting = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("show_greeting", on) }
    }

    var squareIcons by mutableStateOf(false)

    fun chooseSquareIcons(on: Boolean) {
        squareIcons = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("square_icons", on) }
    }

    /**
     * The tiles' corners: the small arc, 14dp, or the big one, 21dp; the top row's plate follows
     * with 28dp or 42dp. The small one by default, which is how 橙龙 has drawn them so far.
     */
    var compactDockCorners by mutableStateOf(true)

    fun chooseCompactDockCorners(compact: Boolean) {
        compactDockCorners = compact
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("compact_dock_corners", compact) }
    }

    /**
     * The glass on panels and the plate: frosted wallpaper, as it has been, or the 描边 style
     * CleanYourTV's `rim` themes use — no wallpaper sampled, only its outline drawn, so a panel is
     * a hollow frame over what lies behind it and costs one stroke instead of one fill.
     */
    var glassRim by mutableStateOf(false)
    /** 控制中心面板的液态玻璃：壁纸只铺一层薄雾，再压一圈细白高光（跟底板液态玻璃同参数）。 */
    var glassLiquid by mutableStateOf(true)

    fun chooseGlassRim(on: Boolean) {
        glassRim = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("glass_rim", on) }
    }

    var petModeKey by mutableStateOf("single")
    /** 家庭模式选哪一家：bluey / peppa */
    var petFamilyKey by mutableStateOf("bluey")

    fun choosePetFamilyKey(key: String) {
        petFamilyKey = key
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet_family", key) }
    }
    /** small / medium / large */
    var petSizeKey by mutableStateOf("medium")

    fun choosePetModeKey(key: String) {
        petModeKey = key
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet_mode", key) }
    }

    fun choosePetSizeKey(key: String) {
        petSizeKey = key
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet_size", key) }
    }

    fun choosePetKind(key: String) {
        petKindKey = key
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet_kind", key) }
    }

    /** 宠物是否跳舞（我们的定制）。 */
    var petDances by mutableStateOf(true)
        private set

    fun choosePetDances(on: Boolean) {
        petDances = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("pet_dances", on) }
    }
    private const val PREFS = "settings"
    private var started = false
    private lateinit var app: Context

    private var chosenFocusStyle by mutableStateOf(FocusStyle.Standard)
    // 焦点动效四选一 + 关。都画在底板/焦点层，不逐格 dockScale、不重排、不重烘焙。
    private var chosenDockEffect by mutableStateOf(DockEffect.Underline)
    val dockEffect: DockEffect get() = chosenDockEffect
    /** 兼容旧渲染点：波浪线（底板边线的单个波峰）。 */
    val dockWave: Boolean get() = chosenDockEffect == DockEffect.Wave
    /** 兼容旧渲染点：图标下方亮线。 */
    val dockUnderline: Boolean get() = chosenDockEffect == DockEffect.Underline
    /** 扫光：从图标右上扫到左下。 */
    val dockSweep: Boolean get() = chosenDockEffect == DockEffect.Sweep
    /** 跑马灯：沿图标边缘走。 */
    val dockMarquee: Boolean get() = chosenDockEffect == DockEffect.Marquee

    /** 焦点样式。2026-12-11 起长辈模式也用标准档（那圈白框已加粗到 2dp，够清楚）。 */
    val focusStyle: FocusStyle get() = chosenFocusStyle


    /** TV inputs pinned to Home as tiles, by TvInputInfo id. */
    var pinnedSources by mutableStateOf<Set<String>>(emptySet()); private set

    /**
     * The input to open when the TV is switched on (a set-top box, an Apple TV), by TvSource id;
     * null for none. Home still comes back to Aerial. Issue #25.
     */
    var bootSource by mutableStateOf<String?>(null); private set

    /**
     * An app to open when the TV is switched on instead of an input, by package name: a live TV
     * app that plays the last channel. Only one of this and [bootSource] is set.
     */
    var bootApp by mutableStateOf<String?>(null); private set

    /**
     * Only the top row on Home, low on the screen, so the wallpaper (a family photo) shows above it,
     * as tvOS does under a full-screen top shelf. The rest of the grid is one press down.
     */
    var oneRowHome by mutableStateOf(true); private set

    /**
     * Apps a row on Home: [HOME_COLUMNS], five by default as Aerial always had, six as tvOS 26 lays
     * them out, four for bigger tiles from the sofa. Folders follow it.
     */
    /** 横幅图标一行几个（4..8，默认 6）。 */
    private var columnsBanner by mutableIntStateOf(6)
    /** 方形图标一行几个（4..8，默认 7）。 */
    private var columnsSquare by mutableIntStateOf(7)

    /** The number chosen; [Restricted.COLUMNS] in Kids and Elders mode, for bigger tiles from the sofa. */
    val homeColumns: Int get() = when {
        Restricted.active -> Restricted.COLUMNS
        squareIcons -> columnsSquare
        else -> columnsBanner
    }

    /**
     * Home shows only its first this many tiles, for trying a nearly empty Home on a TV that has
     * many apps (ConfigReceiver preview_apps). Kept in memory only: nothing is hidden or moved,
     * and the next start, or 0, shows them all again.
     */
    var previewApps by mutableIntStateOf(0)

    /** In one-row mode, the top of the second row peeking under the first; off hides it until you go down. */
    var peekNextRow by mutableStateOf(true); private set

    /** Interface sounds (system/Sounds), as tvOS plays them on every press. */
    var uiSounds by mutableStateOf(UiSounds.Tv); private set

    /** The Liquid Glass plate under the top row; some prefer the apps straight on the wallpaper (#151). */
    /** 底板不透明度 0~100；电视端 UI 是「透明度」滑杆（0% = 不透明，默认），读写各反一次。 */
    var plateOpacity by mutableIntStateOf(100)

    /** 锁定桌面后隐藏编辑菜单，并拒绝移动、隐藏、卸载等布局改动。 */
    var desktopLocked by mutableStateOf(false); private set

    /** 画底板时乘的系数。 */
    val plateFactor: Float get() = plateOpacity.coerceIn(0, 100) / 100f

    /**
     * 第一排底板的玻璃：false = 磨砂玻璃（一直用的那种，烘好的磨砂壁纸图），
     * true = 液态玻璃（照 Halo 3.5：底板几乎全透的一层薄雾，外面一圈 1.4dp 白色高光描边）。
     */
    var liquidPlate by mutableStateOf(false)

    fun chooseLiquidPlate(on: Boolean) {
        liquidPlate = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("liquid_plate", on) }
    }

    /**
     * 「底板样式」一项同时定第一排底板和控制中心面板的样子：磨砂玻璃 or 液态玻璃。
     * 底板不再有单独的开关，选了样式就是开着。
     */
    fun choosePlateStyle(liquid: Boolean) {
        liquidPlate = liquid
        glassLiquid = liquid
        homePlate = true
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("liquid_plate", liquid)
            putBoolean("glass_liquid", liquid)
            putBoolean("home_plate", true)
        }
    }

    /** 个性化面板上次聚焦的行序（用于下次打开时回到那一行）。 */
    var sheetFocusRow by mutableIntStateOf(0); private set

    /** 上次聚焦行在列表里的纵向位置（像素），用于恢复滚动位置。 */
    var sheetFocusY by mutableIntStateOf(0); private set

    fun chooseSheetFocusY(y: Int) {
        if (y == sheetFocusY) return
        sheetFocusY = y
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("sheet_focus_y", y) }
    }

    fun chooseSheetFocusRow(row: Int) {
        if (row == sheetFocusRow) return
        sheetFocusRow = row
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("sheet_focus_row", row) }
    }

    fun chooseDesktopLocked(on: Boolean) {
        desktopLocked = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("desktop_locked", on) }
    }

    fun choosePlateOpacity(pct: Int) {
        val v = pct.coerceIn(0, 100)
        plateOpacity = v
        // 照老版：0% 就是把底板关掉，>0 就打开；否则底板开关关着时怎么调百分比都不画
        homePlate = v > 0
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putInt("plate_opacity", v)
            putBoolean("home_plate", v > 0)
        }
    }

    /** HDMI-CEC：设备开机时自动切到它所在的信号源（默认关，上游 1.89 引入）。 */
    var cecSwitch by mutableStateOf(false); private set

    fun chooseCecSwitch(on: Boolean) {
        cecSwitch = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("cec_switch", on) }
    }

    var homePlate by mutableStateOf(true); private set

    /** The clock, with the date and weather, in the top right instead of the top left. */
    /** 时钟位置（左/中/右）。clockRight 是它的派生值，老代码继续用。 */
    var clockPlace by mutableStateOf(ClockPlace.Left); private set
    var clockRight by mutableStateOf(false); private set

    /** The date and weather over a big clock above the top row, instead of one small line in the corner. */
    var largeClock by mutableStateOf(false); private set

    /** 时钟切到小时问候语被自动关掉时，记住它当时是开着的；切回大钟恢复。 */
    var greetingBeforeSmall by mutableStateOf(false); private set

    /** 开机动画：开机（或待机唤醒）后先让壁纸单独播放几秒，再淡入桌面图标与时钟。 */
    var bootAnimation by mutableStateOf(false); private set

    /** 开机动画时长（秒）：6 / 8 / 12 / 15。 */
    var bootAnimationSeconds by mutableStateOf(8); private set

    /** 开机动画触发时机："boot" 只在关机开机时，"wake" 只在待机唤醒时。 */
    var bootAnimationTrigger by mutableStateOf("boot"); private set

    /** The weather beside the clock; off for those who want the time alone (issue #472). */
    var showWeather by mutableStateOf(true); private set

    /** 桌面时钟下方那行「运存剩余 · 存储剩余」；跟着 Halo 3.5 做的，可在桌面设置里关掉。 */
    var showDeviceCapacity by mutableStateOf(true); private set

    /**
     * The time over Aerial's aerial and photo screensavers (issue #240: TCL's firmware puts its own
     * clock over the system screensaver). The clock screensaver is the clock and keeps it.
     */
    var screensaverClock by mutableStateOf(true); private set

    /** Every app's name under its tile, not only the focused one's (issue #28), the top row's on the glass plate too. */
    // 橙龙定制：默认就显示全部应用名（第一排底板里也显示）
    private var chosenAllNames by mutableStateOf(false)

    /** As chosen; always every name in Elders mode (Restricted). */
    val showAllNames: Boolean get() = chosenAllNames || (Restricted.active && Restricted.kind == RestrictedKind.Elders)

    /** Back on Home's top row starts the screensaver, as on tvOS; off for homes where it gets pressed by accident (issue #94). */
    var backStartsScreensaver by mutableStateOf(true); private set

    /**
     * Parental PIN (issue #10): asked before TV settings open and before hidden apps come back.
     * Stored with a per-install salt. Legacy SHA-256 values migrate after a successful entry. One
     * right entry holds for a while, until Home is pressed, Aerial leaves the screen or the screensaver starts.
     */
    var pinSet by mutableStateOf(false); private set

    /**
     * The PIN is four presses of the arrow keys rather than four digits: quicker on a remote with
     * no number keys, and a child watching sees nothing on screen to copy (issue #368).
     */
    var pinArrows by mutableStateOf(false); private set
    var pinLength by mutableStateOf(4); private set
    private var pinHash: String? = null
    private var unlockedUntil = 0L
    private const val UNLOCK_MS = 10 * 60 * 1000L

    /**
     * Minutes of no input on Home before Aerial's screensaver starts (issue #66). The firmware's own
     * screensaver still caps it: Aerial starts just ahead of that one, see MainActivity.
     * [NEVER] starts none, and switches off the system's while that is Aerial's (issue #333).
     */
    var screensaverMinutes by mutableStateOf(DEFAULT_SCREENSAVER_MINUTES); private set

    const val NEVER = 0

    /** Which of Apple's files the aerial screensaver plays; Auto is the best this TV decodes (issues #198, #217). */
    var aerialQuality by mutableStateOf(AerialQuality.Auto); private set

    var effects by mutableStateOf(Effects.Auto); private set

    /** This TV counts as low-end for [Effects.Auto]; see DeviceClass. */
    var lowEnd = false; private set

    /** Draw the lighter interface (see [Effects]). */
    val lite: Boolean get() = effects == Effects.Lite || (effects == Effects.Auto && lowEnd)
    private const val DEFAULT_SCREENSAVER_MINUTES = 5

    val HOME_COLUMNS = 4..8

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        chosenFocusStyle = FocusStyle.of(prefs.getString("focus_style", null))
        // 焦点动效默认下划线。先读新枚举 key；没有则用老布尔（下划线/波浪线）兜底。
        chosenDockEffect = prefs.getString("dock_effect", null)?.let { DockEffect.of(it) }
            ?: if (prefs.getBoolean("dock_wave", false)) DockEffect.Wave
            else if (prefs.getBoolean("dock_underline", true)) DockEffect.Underline
            else DockEffect.Off
        pinnedSources = prefs.getStringSet("pinned_sources", null)?.toSet() ?: emptySet()
        bootSource = prefs.getString("boot_source", null)
        bootApp = prefs.getString("boot_app", null)
        pinHash = prefs.getString("pin_hash", null)
        ParentPin.init(app)
        pinSet = pinHash != null
        pinArrows = prefs.getBoolean("pin_arrows", false)
        pinLength = if (!pinArrows && prefs.getInt("pin_length", 4) == 6) 6 else 4
        oneRowHome = prefs.getBoolean("one_row_home", true)
        peekNextRow = prefs.getBoolean("peek_next_row", true)
        // 小猫钓鱼移植：dock 换成 GenTV 那种 6 个圆角方块，只换外观不动焦点/文件夹/拖拽逻辑。
        // 一次性迁移键：只在从没切过这个样式时设一次，之后完全交给设置页，用户可以自己改回去。
        // 必须在读 squareIcons / columns* 之前写，否则本次启动读到的还是旧值。
        if (!prefs.contains("dock_style_gen_tv_v1")) {
            prefs.edit {
                putBoolean("square_icons", true)
                putInt("columns_square", 6)
                putInt("columns_banner", 6)
                putBoolean("dock_style_gen_tv_v1", true)
            }
        }
        columnsBanner = prefs.getInt("columns_banner", 6).coerceIn(4, 8)
        columnsSquare = prefs.getInt("columns_square", 7).coerceIn(4, 8)
        clockPlace = if (prefs.contains("clock_place")) ClockPlace.of(prefs.getString("clock_place", null))
                     else if (prefs.getBoolean("clock_right", false)) ClockPlace.Right else ClockPlace.Left
        clockRight = clockPlace == ClockPlace.Right
        largeClock = prefs.getBoolean("large_clock", false)
        homePlate = prefs.getBoolean("home_plate", true)
        pondFish = prefs.getInt("pond_fish", 6).coerceIn(1, 60)
        pondSpeedKey = prefs.getString("pond_speed", "normal") ?: "normal"
        pondSeasonKey = prefs.getString("pond_season", "spring") ?: "spring"
        pondWeatherKey = prefs.getString("pond_weather", "sunny") ?: "sunny"
        pondNight = prefs.getBoolean("pond_night", false)
        pondEcoFps = prefs.getBoolean("pond_eco", true)
        pondResolution = prefs.getString("pond_resolution", "1080") ?: "1080"
        pondBrightness = prefs.getInt("pond_brightness", POND_BRIGHTNESS_DEFAULT)
            .coerceIn(POND_BRIGHTNESS_MIN, POND_BRIGHTNESS_MAX)
        pondSound = prefs.getBoolean("pond_sound", false)
        desktopVideoVolume = prefs.getInt("desktop_video_volume", 50).coerceIn(0, 100)
        saverVideoVolume = prefs.getInt("saver_video_volume", 50).coerceIn(0, 100)
        desktopVideoSoundEnabled = prefs.getBoolean("desktop_video_sound_enabled", true)
        saverVideoSoundEnabled = prefs.getBoolean("saver_video_sound_enabled", true)
        // 螃蟹是唯一剩下的开关。旧的总开关 pond_life 只在"没单独设过"时兜底，
        // 免得老用户升级后池子里的小生灵全没了。
        // 乌龟和蝴蝶蜻蜓萤火虫都没有开关：乌龟看季节（冬天冬眠），小精灵看季节天气昼夜（见 PondInsects）。
        val hasCrab = prefs.contains("pond_crab")
        val oldLife = prefs.getBoolean("pond_life", true)
        pondCrab = if (hasCrab) prefs.getBoolean("pond_crab", true) else oldLife
        // 音量三项：总音量 / 池水声 / 四季环境音，0..1，跟页面 audio.js 同一个口径。
        pondVolume = prefs.getFloat("pond_volume", 0.45f).coerceIn(0f, 1f)
        pondWaterVol = prefs.getFloat("pond_water_vol", 0.2f).coerceIn(0f, 1f)
        pondWeatherVol = prefs.getFloat("pond_weather_vol", 0.8f).coerceIn(0f, 1f)
        // 跟随桌面天气：开 = 晴雨雪和昼夜跟桌面一致，关 = 用下面手选的。
        // 季节永远手选，不跟这个开关走。
        pondFollowWeather = prefs.getBoolean("pond_follow_weather", false)
        squareIcons = prefs.getBoolean("square_icons", false)
        compactDockCorners = prefs.getBoolean("compact_dock_corners", true)
        // 户主要求：面板/弹窗的玻璃固定为液态玻璃，不再读旧键、也不再给设置项
        // 控制中心面板默认「液态玻璃」（薄雾 + 细白高光），不是磨砂：用户明确要求默认液态。
        glassRim = false
        // 面板玻璃跟着「底板样式」同一个键的默认走：全新装两边都磨砂，不会再一边磨砂一边液态。
        glassLiquid = prefs.getBoolean("glass_liquid", prefs.getBoolean("liquid_plate", false))
        // 橙龙定制：以下设置原来根本没有读回（重启/重装就丢），补齐并兼容 1.3.9 的旧键
        petModeKey = prefs.getString("pet_mode", "single") ?: "single"
        petFamilyKey = prefs.getString("pet_family", "bluey") ?: "bluey"
        petSizeKey = prefs.getString("pet_size", "medium") ?: "medium"
        petKindKey = prefs.getString("pet_kind", null) ?: prefs.getString("pet", "long") ?: "long"
        petDances = if (prefs.contains("pet_dances")) prefs.getBoolean("pet_dances", true) else true
        weatherStyle = WeatherStyle.of(prefs.getString("weather_style", null))
        showGreeting = prefs.getBoolean("show_greeting", true)
        greetingBeforeSmall = prefs.getBoolean("greeting_before_small", false)
        homeHoldCleanup = prefs.getBoolean("home_hold_cleanup", false)
        sheetFocusRow = prefs.getInt("sheet_focus_row", 0).coerceAtLeast(0)
        sheetFocusY = prefs.getInt("sheet_focus_y", 0).coerceAtLeast(0)
        // 照老版：有 plate_opacity 用它；没有但「底板」被关过就 0%；否则 100%
        desktopLocked = prefs.getBoolean("desktop_locked", false)
        plateOpacity = when {
            prefs.contains("plate_opacity") -> prefs.getInt("plate_opacity", 100).coerceIn(0, 100)
            // 旧的三档（1% / 50% / 99%）迁到新的四档值上
            prefs.contains("plate_level") -> when (prefs.getInt("plate_level", 1)) {
                0 -> 100
                2 -> 1
                else -> 50
            }
            prefs.contains("home_plate") && !prefs.getBoolean("home_plate", true) -> 0
            else -> 100
        }
        homePlate = plateOpacity > 0
        liquidPlate = prefs.getBoolean("liquid_plate", false)
        chosenAllNames = if (prefs.contains("show_all_names2")) prefs.getBoolean("show_all_names2", false)
            else prefs.getBoolean("show_all_names", false)
        cecSwitch = prefs.getBoolean("cec_switch", false)
        bootAnimation = prefs.getBoolean("boot_animation", false)
        bootAnimationSeconds = prefs.getInt("boot_animation_seconds", 5).let { if (it in BOOT_ANIMATION_RANGE) it else 5 }
        bootAnimationTrigger = prefs.getString("boot_animation_trigger", "boot").takeIf { it == "wake" } ?: "boot"
        showWeather = prefs.getBoolean("show_weather", true)
        showDeviceCapacity = prefs.getBoolean("show_device_capacity", true)
        screensaverClock = prefs.getBoolean("screensaver_clock", true)
        // Before 1.28 this was on or off; on meant whichever sounds Aerial played.
        uiSounds = UiSounds.of(prefs.getString("ui_sounds_kind", null)) ?: when {
            !prefs.getBoolean("ui_sounds", true) -> UiSounds.Off
            Settings.System.getInt(app.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) == 1 -> UiSounds.Tv
            else -> UiSounds.Aerial
        }
        backStartsScreensaver = prefs.getBoolean("back_starts_screensaver", true)
        screensaverMinutes = prefs.getInt("screensaver_minutes", DEFAULT_SCREENSAVER_MINUTES)
        aerialQuality = AerialQuality.of(prefs.getString("aerial_quality", null))
        effects = Effects.of(prefs.getString("effects", null))
        lowEnd = DeviceClass.lowEnd(app)
    }

    fun chooseBootSource(id: String?) {
        bootSource = id
        bootApp = null
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("boot_source", id).remove("boot_app") }
    }

    fun chooseBootApp(pkg: String?) {
        bootApp = pkg
        bootSource = null
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("boot_app", pkg).remove("boot_source") }
    }

    /** Something opens when the TV is switched on. */
    val hasBootTarget: Boolean get() = bootSource != null || bootApp != null

    val locked: Boolean get() = pinSet && SystemClock.elapsedRealtime() > unlockedUntil

    fun unlock(pin: String): Boolean {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!ParentPin.matches(prefs, pin, remote = false)) return false
        unlockedUntil = SystemClock.elapsedRealtime() + UNLOCK_MS
        return true
    }

    fun relock() { unlockedUntil = 0L }

    /** Whether [pin] is the PIN, without unlocking anything: for leaving Kids mode and its time limits. */
    fun pinMatches(pin: String, remote: Boolean = false): Boolean =
        pinHash != null && ParentPin.matches(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE), pin, remote)

    /** Sets the PIN, digits or [arrows] (U, D, L, R), or turns it off with null. */
    fun choosePin(pin: String?, arrows: Boolean = false) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        ParentPin.set(prefs, pin, arrows)
        pinHash = prefs.getString("pin_hash", null)
        pinSet = pinHash != null
        pinArrows = pin != null && arrows
        // Locked from the start: a parent who sets the PIN and hands the remote over expects it
        // to hold at once, not after the next Home press (issue #718).
        unlockedUntil = 0L
        pinLength = pin?.length ?: 4
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("pin_hash", pinHash)
            putBoolean("pin_arrows", pinArrows)
            if (pin == null) remove("pin_length") else putInt("pin_length", pinLength)
        }
    }

    fun chooseOneRowHome(on: Boolean) {
        oneRowHome = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("one_row_home", on) }
    }

    fun chooseHomeColumns(columns: Int) {
        if (columns !in HOME_COLUMNS) return
        // 照旧版：横幅、方格各存一套，切换样式只是换用另一套
        if (squareIcons) {
            columnsSquare = columns
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("columns_square", columns) }
        } else {
            columnsBanner = columns
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("columns_banner", columns) }
        }
    }

    fun choosePeekNextRow(on: Boolean) {
        peekNextRow = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("peek_next_row", on) }
    }

    fun chooseUiSounds(kind: UiSounds) {
        uiSounds = kind
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("ui_sounds_kind", kind.key) }
    }

    fun chooseHomePlate(on: Boolean) {
        homePlate = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("home_plate", on) }
    }

    /**
     * 锦鲤池塘的参数。池塘本身是一张壁纸（[app.orchard.tv.wallpaper.Wallpapers.POND]），
     * 开没开由壁纸选中项决定（`Wallpapers.selectedId`），这里只存「几条鱼、什么天气」这些。
     * 池塘没被选中时桌面不创建 WebView，也不读素材。
     */
    var pondFish by mutableIntStateOf(6); private set
    var pondSpeedKey by mutableStateOf("normal"); private set
    var pondSeasonKey by mutableStateOf("spring"); private set
    var pondWeatherKey by mutableStateOf("sunny"); private set
    var pondNight by mutableStateOf(false); private set
    var pondEcoFps by mutableStateOf(true); private set
    /** 锦鲤池塘画面精细度：720 或 1080（独立档，不改帧率）。 */
    var pondResolution by mutableStateOf("1080"); private set
    /**
     * 锦鲤池塘整体亮度，百分比 80~140（默认 112）。
     * 底图本身是深青绿（luma≈102），GL 又按天气压亮度，晴天也看着偏闷，
     * 所以给一档可调的滤镜，作用在 canvas 上（GL 用原图当纹理，CSS 的 filter 不管用）。
     * 夜景不参与：夜里本来就该暗，滤镜只在白天加。
     */
    var pondBrightness by mutableIntStateOf(POND_BRIGHTNESS_DEFAULT); private set
    var pondSound by mutableStateOf(false); private set

    /**
     * 视频壁纸音量（百分比 0~100，默认 50）：桌面和屏保分开管，
     * 航拍壁纸/屏保与自定义视频壁纸/屏保都跟随同一侧的音量。
     */
    var desktopVideoVolume by mutableStateOf(50); private set
    var saverVideoVolume by mutableStateOf(50); private set
    /** 桌面/屏保视频声音开关：关时静音且设置页不显示对应音量条。默认开，老用户升级后行为不变。 */
    var desktopVideoSoundEnabled by mutableStateOf(true); private set
    var saverVideoSoundEnabled by mutableStateOf(true); private set

    /** 螃蟹开关（乌龟没有开关，冬天冬眠、其它季节都在；小精灵看季节和天气）。 */
    var pondCrab by mutableStateOf(true); private set

    /** 音量三项：总音量 / 池水声 / 四季环境音，0..1。 */
    var pondVolume by mutableFloatStateOf(0.45f); private set
    var pondWaterVol by mutableFloatStateOf(0.2f); private set
    var pondWeatherVol by mutableFloatStateOf(0.8f); private set

    /** 晴雨雪和昼夜跟桌面天气走；季节永远手选。 */
    var pondFollowWeather by mutableStateOf(false); private set

    /** 池里几条鱼：1–60 想加几条加几条，页面本身的上限就是 60。 */
    fun choosePondFish(n: Int) {
        pondFish = n.coerceIn(1, 60)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("pond_fish", pondFish) }
    }

    fun choosePondFollowWeather(on: Boolean) {
        pondFollowWeather = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("pond_follow_weather", on) }
    }

    fun choosePondCrab(on: Boolean) {
        pondCrab = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("pond_crab", on) }
    }

    /** 三个音量滑块；总音量也在这一个方法里一起存。 */
    fun choosePondVolume(volume: Float, water: Float, weather: Float) {
        pondVolume = volume.coerceIn(0f, 1f)
        pondWaterVol = water.coerceIn(0f, 1f)
        pondWeatherVol = weather.coerceIn(0f, 1f)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putFloat("pond_volume", pondVolume)
            putFloat("pond_water_vol", pondWaterVol)
            putFloat("pond_weather_vol", pondWeatherVol)
        }
    }

    fun choosePondSpeed(key: String) {
        pondSpeedKey = key
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pond_speed", key) }
    }

    fun choosePondSeason(key: String) {
        // 只认「跟随」和四季，存进来的脏值一律退回春天。
        pondSeasonKey = when (key) {
            SEASON_AUTO, "spring", "summer", "autumn", "winter" -> key
            else -> "spring"
        }
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pond_season", pondSeasonKey) }
    }

    /**
     * 池塘季节实际生效的值：只有选了「跟随」才按设备时区的当前月份算，
     * 3–5 春、6–8 夏、9–11 秋、12–2 冬（与页面 `seasonFromMonth` 同一套规则，北半球）。
     *
     * 手动选的季节原样返回，不被月份覆盖：月份推季节本身是正常的，
     * 但用户既然明确选了秋天，就不该再被算成冬天。手动和自动要分开。
     */
    fun effectiveSeasonKey(): String {
        if (pondSeasonKey != SEASON_AUTO) return pondSeasonKey
        return when (Calendar.getInstance().get(Calendar.MONTH)) {
            2, 3, 4 -> "spring"
            5, 6, 7 -> "summer"
            8, 9, 10 -> "autumn"
            else -> "winter"
        }
    }

    fun choosePondWeather(key: String) {
        pondWeatherKey = key
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pond_weather", key) }
    }

    fun choosePondNight(on: Boolean) {
        pondNight = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("pond_night", on) }
    }

    fun choosePondEcoFps(on: Boolean) {
        pondEcoFps = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("pond_eco", on) }
    }

    fun choosePondResolution(value: String) {
        pondResolution = if (value == "720") "720" else "1080"
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pond_resolution", pondResolution) }
    }

    fun choosePondBrightness(percent: Int) {
        // 对齐到 5% 一档，免得存档里留下 113 这种滑杆停不住的值。
        val snapped = (percent.toFloat() / POND_BRIGHTNESS_STEP).toInt() * POND_BRIGHTNESS_STEP
        pondBrightness = snapped.coerceIn(POND_BRIGHTNESS_MIN, POND_BRIGHTNESS_MAX)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("pond_brightness", pondBrightness) }
    }

    fun choosePondSound(on: Boolean) {
        pondSound = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("pond_sound", on) }
    }

    fun chooseDesktopVideoVolume(value: Int) {
        desktopVideoVolume = value.coerceIn(0, 100)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("desktop_video_volume", desktopVideoVolume) }
    }

    fun chooseSaverVideoVolume(value: Int) {
        saverVideoVolume = value.coerceIn(0, 100)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("saver_video_volume", saverVideoVolume) }
    }

    fun chooseDesktopVideoSoundEnabled(on: Boolean) {
        desktopVideoSoundEnabled = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("desktop_video_sound_enabled", on) }
    }

    fun chooseSaverVideoSoundEnabled(on: Boolean) {
        saverVideoSoundEnabled = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("saver_video_sound_enabled", on) }
    }

    /** 播放侧实际音量：对应开关关掉时静音（0），设置页音量条则显示原值。 */
    val effectiveDesktopVideoVolume: Int get() = if (desktopVideoSoundEnabled) desktopVideoVolume else 0
    val effectiveSaverVideoVolume: Int get() = if (saverVideoSoundEnabled) saverVideoVolume else 0

    fun chooseClockPlace(place: ClockPlace) {
        clockPlace = place
        clockRight = place == ClockPlace.Right
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("clock_place", place.key) }
    }

    fun chooseClockRight(on: Boolean) {
        clockPlace = if (on) ClockPlace.Right else ClockPlace.Left
        clockRight = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("clock_right", on) }
    }

    fun chooseLargeClock(on: Boolean) {
        // 户主规则：小时钟放不下问候语——切小时把问候语自动关掉并记住它当时的状态；
        // 切回大钟恢复成切小之前的样子（之前开着就还开，之前本来就没开就不动）。
        if (!on && showGreeting) {
            greetingBeforeSmall = true
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("greeting_before_small", true) }
            chooseShowGreeting(false)
        } else if (on && !showGreeting && greetingBeforeSmall) {
            greetingBeforeSmall = false
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("greeting_before_small", false) }
            chooseShowGreeting(true)
        }
        largeClock = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("large_clock", on) }
    }

    fun chooseShowAllNames(on: Boolean) {
        chosenAllNames = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("show_all_names2", on) }
    }

    fun chooseShowWeather(on: Boolean) {
        showWeather = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("show_weather", on) }
    }

    fun chooseShowDeviceCapacity(on: Boolean) {
        // 排查「选关关不掉」：把每次点击写进诊断日志，装机后点一次就能看出是状态没写进去还是行没隐藏。
        DiagLog.i("device capacity line: $on")
        showDeviceCapacity = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("show_device_capacity", on) }
    }

    fun chooseScreensaverClock(on: Boolean) {
        screensaverClock = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("screensaver_clock", on) }
    }

    fun chooseBackStartsScreensaver(on: Boolean) {
        backStartsScreensaver = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("back_starts_screensaver", on) }
    }

    fun chooseAerialQuality(quality: AerialQuality) {
        aerialQuality = quality
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("aerial_quality", quality.key) }
    }

    fun chooseScreensaverMinutes(minutes: Int) {
        screensaverMinutes = minutes
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("screensaver_minutes", minutes) }
        GuardSetup.setSystemScreensaverOff(app, minutes == NEVER)
    }

    fun setPinned(inputId: String, pinned: Boolean) {
        pinnedSources = if (pinned) pinnedSources + inputId else pinnedSources - inputId
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putStringSet("pinned_sources", pinnedSources) }
    }


    fun chooseEffects(choice: Effects) {
        effects = choice
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("effects", choice.key) }
    }

    fun chooseFocusStyle(style: FocusStyle) {
        chosenFocusStyle = style
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("focus_style", style.key) }
    }

    /** 焦点动效四选一 + 关：选一个就关掉其它，互斥。 */
    fun chooseDockEffect(effect: DockEffect) {
        chosenDockEffect = effect
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("dock_effect", effect.key)
            // 同步老布尔键，兼容只读旧键的客户端/诊断。
            putBoolean("dock_underline", effect == DockEffect.Underline)
            putBoolean("dock_wave", effect == DockEffect.Wave)
        }
    }

    fun chooseBootAnimation(on: Boolean) {
        bootAnimation = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("boot_animation", on) }
    }

    fun chooseBootAnimationSeconds(seconds: Int) {
        val value = if (seconds in BOOT_ANIMATION_RANGE) seconds else 5
        bootAnimationSeconds = value
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("boot_animation_seconds", value) }
    }

    fun chooseBootAnimationTrigger(trigger: String) {
        val value = if (trigger == "wake") "wake" else "boot"
        bootAnimationTrigger = value
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("boot_animation_trigger", value) }
    }

}

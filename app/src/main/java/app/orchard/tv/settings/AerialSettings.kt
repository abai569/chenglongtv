package app.orchard.tv.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.ui.home.Greetings
import app.orchard.tv.ui.home.PetKind
import app.orchard.tv.ui.home.PetFamily
import app.orchard.tv.ui.home.PetMode
import app.orchard.tv.ui.home.PetSize
import app.orchard.tv.wallpaper.AerialQuality
import java.security.MessageDigest

/**
 * How the focused app shows itself, named after tvOS's Accessibility > Increase Contrast > Focus Style.
 *
 * tvOS's standard focus relies on the Siri Remote's touch surface: the icon tilts with the thumb, and
 * that motion is what the eye follows. With the D-pad remotes these TVs ship with, the icon only
 * grows, and owners lost track of it. High Contrast adds a white frame and is the default here.
 */
enum class Effects(val key: String) {
    Auto("auto"), Full("full"), Lite("lite");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Auto
    }
}

enum class HomeLayout(val key: String) {
    Classic("classic"),
    Starfield("starfield");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Classic
    }
}

enum class FocusStyle(val key: String) {
    Standard("standard"), HighContrast("high_contrast");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: HighContrast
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

/** Aerial's own preferences. Compose state, written on the main thread only. */
/** How the weather beside the clock reads: one line, the town with the next hours, or a big icon. */
enum class WeatherStyle(val key: String) {
    Brief("brief"), Hours("hours"), Big("big");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Hours
    }
}

object AerialSettings {
    private const val PREFS = "settings"
    private var started = false
    private lateinit var app: Context

    var focusStyle by mutableStateOf(FocusStyle.HighContrast); private set
    /** 首页布局：经典（托盘网格）或星空（圆形图标散布）。 */
    var homeLayout by mutableStateOf(HomeLayout.Classic); private set
    var effects by mutableStateOf(Effects.Auto); private set
    var homeColumns by mutableStateOf(5); private set
    /** 上游守护用：信号源预览条数。 */
    var previewApps by mutableStateOf(0)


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

    /** In one-row mode, the top of the second row peeking under the first; off hides it until you go down. */
    var peekNextRow by mutableStateOf(true); private set

    /** Interface sounds (system/Sounds), as tvOS plays them on every press. */
    var uiSounds by mutableStateOf(UiSounds.Tv); private set

    /** The Liquid Glass plate under the top row; some prefer the apps straight on the wallpaper (#151). */
    var homePlate by mutableStateOf(true); private set

    /** 底板不透明度 0..100：0 = 不显示底板（替代原来的开关），100 = 现在的实心玻璃。 */
    var plateOpacity by mutableIntStateOf(100); private set

    /** The clock, with the date and weather, in the top right instead of the top left. */
    var clockRight by mutableStateOf(false); private set

    /** 时钟天气放正中间：第三个位置，和左上的两个互斥。 */
    var clockCenter by mutableStateOf(false); private set

    /** The date and weather over a big clock above the top row, instead of one small line in the corner. */
    var largeClock by mutableStateOf(false); private set

    /**
     * Every app's name under its tile, not only the focused one's (issue #28), the top row's on the
     * glass plate too.
     *
     * Left unset, it follows the device: on a tablet or a study machine, whose screen is small
     * enough that a row of tiles cannot be told apart by its pictures alone, every name shows by
     * default (owner, 1.2.4). A television keeps the cleaner focused-only default, and once the
     * owner picks either, that choice wins.
     */
    var showAllNames by mutableStateOf(false); private set

    /** Number of app icons per row on home screen: 5, 6, 7, or 8. */
    /** 横幅图标一行几个（4..6，默认 6）。 */
    var columnsBanner by mutableIntStateOf(6); private set

    /** 方形图标一行几个（4..8，默认 7）。 */
    var columnsSquare by mutableIntStateOf(7); private set

    /** 当前样式实际用的列数。 */
    val columns: Int get() = if (squareIcons) columnsSquare else columnsBanner

    /** Use square icons instead of banner tiles. */
    var squareIcons by mutableStateOf(false); private set

    /** How the weather beside the clock is laid out; the town and the next hours unless chosen. */
    var weatherStyle by mutableStateOf(WeatherStyle.Hours); private set

    /** 桌面宠物：关 / 橙小龙 / 布鲁伊（dock 右端上方，纯装饰不抢焦点）。 */
    var pet by mutableStateOf(PetKind.Long); private set

    /** 移动时用第 5 行「转圈」当跳舞，还是用第 2 行走路；默认跳舞。 */
    var petDances by mutableStateOf(true); private set

    /** 单个 / 家庭模式。 */
    var petMode by mutableStateOf(PetMode.Single); private set

    /** 家庭模式下选的是哪一家。 */
    var petFamily by mutableStateOf(PetFamily.Peppa); private set

    /** 宠物大小：小 44dp / 中 64dp / 大 80dp，默认中。 */
    var petSize by mutableStateOf(PetSize.Medium); private set

    /** 大时钟上方按时段显示的问候语；可以在手机页改句子，这里是开关。 */
    var showGreeting by mutableStateOf(true); private set

    /** 问候语的 9 句文案（和 Greetings.DEFAULTS 一一对应，空串表示不显示）。 */
    var greetings by mutableStateOf(Greetings.defaultTexts); private set

    /** Back on Home's top row starts the screensaver, as on tvOS; off for homes where it gets pressed by accident (issue #94). */
    var backStartsScreensaver by mutableStateOf(true); private set

    /**
     * What holding Home down does: Android's own recent-tasks screen, as it always did, or the
     * one-tap cleanup. The screen is the default because most TVs have it; some firmware has no
     * Recent-tasks screen at all (the CM311-1A build on an M401A box reports mRecentsComponent
     * null), and there the key would otherwise do nothing.
     */
    var homeHoldCleanup by mutableStateOf(false); private set

    /**
     * How the video wallpaper is drawn. Off (the default) is a SurfaceView: the picture goes to a
     * hardware plane, which is cheapest on a 2GB box. On is a TextureView, composited by the GPU:
     * it costs a copy per frame but it is the only way the video appears in a screenshot or a
     * screen recording, which the owner needs to make material (owner, 1.2.4).
     */
    var videoTextureView by mutableStateOf(false); private set

    /**
     * Decodes the film in its own process instead of Home's.
     *
     * Off: the codec runs here, which is the path every device has proven. On: the codec moves to
     * VideoCodecService (":media"), so a stalled decoder cannot take Home down — but that path is
     * not yet right on a 4K X96 (the position query starved on the codec thread, and the film came
     * up static), so it stays behind this switch until it is.
     */
    var videoCodecProcess by mutableStateOf(false); private set

    /**
     * Parental PIN (issue #10): asked before TV settings open and before hidden apps come back.
     * Kept as a SHA-256 hash. One right entry holds for a while, until Home is pressed.
     */
    var pinSet by mutableStateOf(false); private set

    /**
     * The PIN is four presses of the arrow keys rather than four digits: quicker on a remote with
     * no number keys, and a child watching sees nothing on screen to copy (issue #368).
     */
    var pinArrows by mutableStateOf(false); private set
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

    val screensaverChoices = listOf(2, 5, 10, 20, NEVER)

    /** Which of Apple's files the aerial screensaver plays; Auto is the best this TV decodes (issues #198, #217). */
    var aerialQuality by mutableStateOf(AerialQuality.Auto); private set
    private const val DEFAULT_SCREENSAVER_MINUTES = 5

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        focusStyle = FocusStyle.of(prefs.getString("focus_style", null))
        homeLayout = HomeLayout.of(prefs.getString("home_layout", null))
        pinnedSources = prefs.getStringSet("pinned_sources", null)?.toSet() ?: emptySet()
        bootSource = prefs.getString("boot_source", null)
        bootApp = prefs.getString("boot_app", null)
        pinHash = prefs.getString("pin_hash", null)
        pinSet = pinHash != null
        pinArrows = prefs.getBoolean("pin_arrows", false)
        oneRowHome = prefs.getBoolean("one_row_home", true)
        peekNextRow = prefs.getBoolean("peek_next_row", true)
        clockRight = prefs.getBoolean("clock_right", false)
        clockCenter = prefs.getBoolean("clock_center", false)
        largeClock = prefs.getBoolean("large_clock", false)
        homePlate = prefs.getBoolean("home_plate", true)
        // 老版本只有一个开/关：关掉的迁移成 0%，没设置过的用 100%。
        plateOpacity = if (prefs.contains("plate_opacity")) {
            prefs.getInt("plate_opacity", 100).coerceIn(0, 100)
        } else if (prefs.contains("home_plate") && !prefs.getBoolean("home_plate", true)) {
            0
        } else {
            100
        }
        homePlate = plateOpacity > 0
        showAllNames = if (prefs.contains("show_all_names")) {
            prefs.getBoolean("show_all_names", false)
        } else {
            // Never chosen: a tablet or study machine shows every name, a TV does not.
            isHandheldScreen()
        }
        columnsBanner = prefs.getInt("columns_banner", 6).coerceIn(4, 8)
        columnsSquare = prefs.getInt("columns_square", 7).coerceIn(4, 8)
        squareIcons = prefs.getBoolean("square_icons", false)
        weatherStyle = WeatherStyle.of(prefs.getString("weather_style", null))
        pet = PetKind.of(prefs.getString("pet", null) ?: PetKind.Long.key)
            .takeIf { it == PetKind.Off || it == PetKind.Long || it == PetKind.Peppa || it == PetKind.Bluey }
            ?: PetKind.Long
        petDances = prefs.getBoolean("pet_dances", true)
        petSize = PetSize.of(prefs.getString("pet_size", null))
        petMode = PetMode.of(prefs.getString("pet_mode", null))
        petFamily = PetFamily.of(prefs.getString("pet_family", null))
        showGreeting = prefs.getBoolean("show_greeting", true)
        // 9 句文案存成一个字符串，用单元分隔符拆开（句子里的换行和表情都不受影响）。
        greetings = prefs.getString("greetings", null)
            ?.split('\u001F')
            ?.takeIf { it.size == Greetings.DEFAULTS.size }
            ?: Greetings.defaultTexts
        // Before 1.28 this was on or off; on meant whichever sounds Aerial played.
        uiSounds = UiSounds.of(prefs.getString("ui_sounds_kind", null)) ?: when {
            !prefs.getBoolean("ui_sounds", true) -> UiSounds.Off
            Settings.System.getInt(app.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) == 1 -> UiSounds.Tv
            else -> UiSounds.Aerial
        }
        backStartsScreensaver = prefs.getBoolean("back_starts_screensaver", true)
        homeHoldCleanup = prefs.getBoolean("home_hold_cleanup", false)
        // Never chosen: a VIDAA set paints the video plane green, and only the GPU path is right
        // there, so those start on TextureView. Everything else keeps the cheaper SurfaceView.
        videoTextureView = if (prefs.contains("video_texture_view")) {
            prefs.getBoolean("video_texture_view", false)
        } else {
            paintsVideoGreen()
        }

        videoCodecProcess = prefs.getBoolean("video_codec_process", false)
        screensaverMinutes = prefs.getInt("screensaver_minutes", DEFAULT_SCREENSAVER_MINUTES)
        aerialQuality = AerialQuality.of(prefs.getString("aerial_quality", null))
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
        if (hash(pin) != pinHash) return false
        unlockedUntil = SystemClock.elapsedRealtime() + UNLOCK_MS
        return true
    }

    fun relock() { unlockedUntil = 0L }

    /** Sets the PIN, digits or [arrows] (U, D, L, R), or turns it off with null. */
    fun choosePin(pin: String?, arrows: Boolean = false) {
        pinHash = pin?.let(::hash)
        pinSet = pinHash != null
        pinArrows = pin != null && arrows
        unlockedUntil = if (pin != null) SystemClock.elapsedRealtime() + UNLOCK_MS else 0L
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pin_hash", pinHash); putBoolean("pin_arrows", pinArrows) }
    }

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("aerial:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

    fun chooseOneRowHome(on: Boolean) {
        oneRowHome = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("one_row_home", on) }
    }

    fun choosePeekNextRow(on: Boolean) {
        peekNextRow = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("peek_next_row", on) }
    }

    fun chooseUiSounds(kind: UiSounds) {
        uiSounds = kind
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("ui_sounds_kind", kind.key) }
    }

    /** 个性化/手机页改底板透明度：0 就是把底板关掉。 */
    fun choosePlateOpacity(pct: Int) {
        val v = pct.coerceIn(0, 100)
        plateOpacity = v
        homePlate = v > 0
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putInt("plate_opacity", v)
            putBoolean("home_plate", v > 0)
        }
    }
    fun chooseHomePlate(on: Boolean) {
        homePlate = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("home_plate", on) }
    }

    fun chooseClockRight(on: Boolean) {
        clockRight = on
        if (on) clockCenter = false
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("clock_right", on)
            if (on) putBoolean("clock_center", false)
        }
    }

    /** 时钟居中：和「靠右」互斥，选一个另一个自动关。 */
    fun chooseClockCenter(on: Boolean) {
        clockCenter = on
        if (on) clockRight = false
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("clock_center", on)
            if (on) putBoolean("clock_right", false)
        }
    }

    fun chooseLargeClock(on: Boolean) {
        largeClock = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("large_clock", on) }
    }

    fun chooseShowAllNames(on: Boolean) {
        showAllNames = on
        // Written from here on, so the device's default stops applying: the owner has chosen.
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("show_all_names", on) }
    }

    /**
     * A tablet or a study machine, as opposed to a television: small enough that a row of tiles
     * needs its names. Keyed on the smallest width (600 dp is Android's own tablet line) and never
     * on a set that reports itself as a TV — a 1080p television can report 720 dp of width, which
     * would otherwise pass for a tablet.
     */
    private fun isHandheldScreen(): Boolean {
        val pm = app.packageManager
        val tv = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
        if (tv) return false
        return app.resources.configuration.smallestScreenWidthDp >= 600
    }

    /** 改当前样式的列数：横幅存 4..6，方形存 4..8。 */
    fun chooseColumns(count: Int) {
        if (squareIcons) {
            columnsSquare = count.coerceIn(4, 8)
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("columns_square", columnsSquare) }
        } else {
            columnsBanner = count.coerceIn(4, 8)
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("columns_banner", columnsBanner) }
        }
    }

    fun chooseSquareIcons(on: Boolean) {
        squareIcons = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("square_icons", on) }
    }

    /** 手机页改问候语：9 句一起存，空串表示那个时段不显示。 */
    fun saveGreetings(texts: List<String>) {
        val nine = texts.take(Greetings.DEFAULTS.size).let { it + Greetings.defaultTexts.drop(it.size) }
        greetings = nine
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("greetings", nine.joinToString("\u001F"))
        }
    }

    /** 个性化里「显示问候语」的开关。 */
    fun choosePet(kind: PetKind) {
        pet = kind
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet", kind.key) }
    }

    fun choosePetDances(on: Boolean) {
        petDances = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("pet_dances", on) }
    }

    fun choosePetMode(mode: PetMode) {
        petMode = mode
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet_mode", mode.key) }
    }

    fun choosePetFamily(family: PetFamily) {
        petFamily = family
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet_family", family.key) }
    }

    fun choosePetSize(size: PetSize) {
        petSize = size
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("pet_size", size.key) }
    }

    fun chooseShowGreeting(on: Boolean) {
        showGreeting = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("show_greeting", on) }
    }
    fun chooseWeatherStyle(style: WeatherStyle) {
        weatherStyle = style
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("weather_style", style.key) }
    }

    fun chooseBackStartsScreensaver(on: Boolean) {
        backStartsScreensaver = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("back_starts_screensaver", on) }
    }

    /** Holding Home down: Android's recent tasks (the default), or Home's own cleanup. */
    fun chooseHomeHoldCleanup(on: Boolean) {
        homeHoldCleanup = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("home_hold_cleanup", on) }
    }

    fun chooseAerialQuality(quality: AerialQuality) {
        aerialQuality = quality
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("aerial_quality", quality.key) }
    }

    /** Off keeps the hardware plane (cheapest); on draws the video through the GPU so it can be
     *  captured. Takes effect at once: the film is rebuilt on the other view. */
    fun chooseVideoTextureView(on: Boolean) {
        videoTextureView = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("video_texture_view", on) }
    }

    fun chooseVideoCodecProcess(on: Boolean) {
        videoCodecProcess = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("video_codec_process", on) }
    }

    /**
     * Sets whose video plane paints green: the Hisense VIDAA firmware draws an app's SurfaceView
     * as a green rectangle, and refuses PixelCopy, so the picture cannot even be checked before it
     * is shown. Verified on a Hisense VIDAA_TV, Android 8.0 (1.2.5).
     */
    private fun paintsVideoGreen(): Boolean {
        val names = listOf(Build.MANUFACTURER, Build.BRAND, Build.MODEL)
        return names.any { it != null && (it.contains("hisense", true) || it.contains("vidaa", true)) }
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


    fun chooseHomeColumns(columns: Int) {
        homeColumns = columns.coerceIn(3, 8)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("home_columns", homeColumns) }
    }

    fun chooseEffects(choice: Effects) {
        effects = choice
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("effects", choice.key) }
    }

    fun chooseHomeLayout(layout: HomeLayout) {
        homeLayout = layout
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("home_layout", layout.key) }
    }

    fun chooseFocusStyle(style: FocusStyle) {
        focusStyle = style
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("focus_style", style.key) }
    }

}

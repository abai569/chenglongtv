package app.orchard.tv.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.wallpaper.AerialQuality
import java.security.MessageDigest

/**
 * How the focused app shows itself, named after tvOS's Accessibility > Increase Contrast > Focus Style.
 *
 * tvOS's standard focus relies on the Siri Remote's touch surface: the icon tilts with the thumb, and
 * that motion is what the eye follows. With the D-pad remotes these TVs ship with, the icon only
 * grows, and owners lost track of it. High Contrast adds a white frame and is the default here.
 */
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
    var columnsCount by mutableStateOf(5); private set

    /** Use square icons instead of banner tiles. */
    var squareIcons by mutableStateOf(false); private set

    /** How the weather beside the clock is laid out; the town and the next hours unless chosen. */
    var weatherStyle by mutableStateOf(WeatherStyle.Hours); private set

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
        showAllNames = if (prefs.contains("show_all_names")) {
            prefs.getBoolean("show_all_names", false)
        } else {
            // Never chosen: a tablet or study machine shows every name, a TV does not.
            isHandheldScreen()
        }
        columnsCount = prefs.getInt("columns_count", 5).coerceIn(5, 8)
        squareIcons = prefs.getBoolean("square_icons", false)
        weatherStyle = WeatherStyle.of(prefs.getString("weather_style", null))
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

    fun chooseColumnsCount(count: Int) {
        columnsCount = count.coerceIn(5, 8)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt("columns_count", columnsCount) }
    }

    fun chooseSquareIcons(on: Boolean) {
        squareIcons = on
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("square_icons", on) }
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


    fun chooseFocusStyle(style: FocusStyle) {
        focusStyle = style
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("focus_style", style.key) }
    }

}

package app.orchard.tv.theme

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import app.orchard.tv.apps.IconPacks
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.ClockPlace
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.system.DiagLog
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.wallpaper.Wallpapers
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 一套在线主题：清单里只记取处、大小和校验值，装上卡之后就是一套普通的本地主题。 */
data class RemoteTheme(
    val id: String,
    val name: String,
    val version: Int,
    val url: String,
    val sha256: String,
    val bytes: Long,
)

/**
 * A theme: one `theme.json` that names the values of the settings a theme may carry, plus the
 * pictures it wants behind Home. CleanYourTV hands its themes in as overlays on `config.xml` and
 * pushes them with `adb`; a TV here has no such channel, so a pack lives on the card and Home reads
 * it, which lets the phone's web page upload one later.
 *
 * Only these keys are a theme's business (`KEYS`): the front of Home and the glass it is drawn
 * with. Everything else — the app list, the guard, the quiz, the PIN — is not the theme's to
 * change, and a theme cannot touch a setting a parent locked with KidsMode or Elders.
 *
 * A theme never argues with the owner. Once a value has been applied by the theme, the value it
 * set is written down; if the owner then changes that setting by hand, the difference is seen at
 * the next start and that key is marked overridden for good, so switching back and forth between
 * themes stops overwriting what the owner chose (see [Themes]).
 */
/**
 * The three groups a theme may split its pictures into, in the order a day goes.
 *
 * `morning` 5–11, `evening` 12–18, `night` the rest; see `Wallpapers.moodGroup`.
 */
val MOODS = listOf("morning", "evening", "night")

data class ThemePack(
    val id: String,
    val name: String,
    val version: Int,
    val author: String,
    /** The folder of a pack on the card; null for one kept inside the APK. */
    val dir: File?,
    /** Setting key to its value, as text: `"6"`, `"true"`, `"compact"`. */
    val values: Map<String, String>,
    /** Pictures the pack brings, by file name inside its `wallpapers/`. */
    val wallpapers: List<String>,
    /** An icon pack the theme brings along, by name inside its `icons/`. */
    val iconPack: String?,
    /** How often [wallpapers] take turns on Home; minutes, 20 when the pack does not say. */
    val rotationMinutes: Int,
    /**
     * Pictures by time of day: `"morning"`, `"evening"`, `"night"`, each a list of file names in
     * `wallpapers/`. A pack that says nothing here is one flat rotation.
     */
    val moods: Map<String, List<String>> = emptyMap(),
    val builtIn: Boolean,
) {
    val label: String get() = if (author.isBlank()) name else "$name · $author"

    /** One line for the settings row: what it changes, in the owner's words. */
    val summary: String
        get() {
            val parts = buildList {
                values["columns"]?.toIntOrNull()?.let { add(if (AerialSettings.squareIcons) "方格 $it 列" else "$it 列") }
                values["corners"]?.let { add(if (it == "compact") "小圆弧" else "大圆弧") }
                values["glass"]?.let { add(if (it == "rim") "描边玻璃" else "磨砂玻璃") }
                if (wallpapers.isNotEmpty()) add("${wallpapers.size} 张壁纸")
                iconPack?.let { add("自带图标") }
            }
            return if (parts.isEmpty()) "不改设置" else parts.joinToString(" · ")
        }
}

/**
 * Which theme is in use and what it may still change.
 *
 * Kept in prefs `themes`:
 *  - `id`, `follow`: the theme chosen, and whether Home still follows it;
 *  - `applied`: the value each key was last set to by the theme, so a later hand change shows up;
 *  - `overridden`: keys the owner has changed by hand and no theme touches again.
 *
 * The point of `applied` is not to remember the theme: it is to notice the owner. Editing the
 * twenty-five `choose…` setters to report themselves would have touched every settings row in the
 * app; comparing what the theme set with what is there now costs one read at start.
 */
object Themes {
    private const val PREFS = "themes"
    private const val KEY_ID = "id"
    private const val KEY_FOLLOW = "follow"
    private const val KEY_APPLIED = "applied"
    private const val KEY_OVERRIDDEN = "overridden"

    /** 在线主题清单；和手机设置页同一个站，改清单不用重发 APK。 */
    private const val REMOTE_URL = "https://abai569.github.io/chenglong-setup/themes.json"
    private const val REMOTE_CACHE = "themes-catalog.json"
    /** 一个主题包的上限：图片再大也不该过这个数，过了就是清单写错了。 */
    private const val MAX_THEME_BYTES = 48L * 1024 * 1024

    /** The theme the owner picked, null when Home is plain. */
    var currentId by mutableStateOf<String?>(null)
        private set

    /** Whether Home still follows the theme's values, or the owner has taken over. */
    var following by mutableStateOf(false)
        private set

    /** Bumped whenever the pack list or the choice changes, so settings redraw. */
    var version by mutableStateOf(0)
        private set

    private var holder: Context? = null
    private var loaded = false
    private var packs: List<ThemePack> = emptyList()
    private val applied = mutableMapOf<String, String>()
    private val overridden = mutableSetOf<String>()

    /** 下载主题用的：清单和包都在后台取，主线程不碰网络。 */
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** The keys a theme may set. Anything else in a `theme.json` is ignored. */
    val KEYS = listOf(
        "columns", "squareIcons", "oneRowHome", "peekNextRow", "plateOpacity", "corners",
        "showAllNames", "clockPlace", "largeClock", "showGreeting", "showWeather",
        "focusStyle", "screensaverMinutes", "petKind", "petSize", "glass",
        "wallpaper", "screensaver", "icons",
    )

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        holder = context.applicationContext
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        currentId = prefs.getString(KEY_ID, null)?.takeIf { it.isNotBlank() }
        following = prefs.getBoolean(KEY_FOLLOW, false)
        runCatching {
            val a = JSONObject(prefs.getString(KEY_APPLIED, "{}") ?: "{}")
            a.keys().forEach { k -> applied[k] = a.optString(k) }
        }
        overridden += prefs.getStringSet(KEY_OVERRIDDEN, null).orEmpty()
        packs = loadPacks()
        version++
        // A theme Home follows is put back into force quietly, unless the owner changed something.
        val pack = current()
        if (following && pack != null) reconcile(pack)
    }

    fun all(): List<ThemePack> = packs

    fun current(): ThemePack? = currentId?.let { id -> packs.firstOrNull { it.id == id } }

    fun isOverridden(key: String): Boolean = key in overridden

    // ---- 在线清单：设置页「主题」一栏下面可以再列一套从网上取的主题 ----

    /** 清单里的主题；本机已经装了的也在里面，版本号更高就可以覆盖安装。 */
    var remote: List<RemoteTheme> by mutableStateOf(emptyList())
        private set

    /** 正在下载的主题 id：null 就是闲着。 */
    var installing: String? by mutableStateOf(null)
        private set

    /** 上次没装成的原因；装成或换了主题就清掉，设置页拿它写一行。 */
    var installError: String? by mutableStateOf(null)
        private set

    /**
     * 拉在线清单。取不到就用上次存下来的那份，连缓存都没有就当没有在线主题，本地主题照常列。
     * 清单只用来列和下载，从不在没人的时候自己换主题。
     */
    fun refreshRemote() {
        val ctx = holder ?: return
        scope.launch {
            val cached = File(ctx.filesDir, REMOTE_CACHE)
            val text = runCatching { fetchText(REMOTE_URL) }.getOrNull()
                ?: runCatching { cached.readText() }.getOrNull()
                ?: return@launch
            val list = runCatching { parseCatalog(text) }.getOrNull() ?: return@launch
            remote = list
            runCatching { cached.writeText(text) }
        }
    }

    /**
     * 把清单里的一套装到卡上：先下到缓存，核对 sha256，再解到 `Documents/orchard-themes/<id>`。
     * 解出来的就是一套普通主题，之后和手放进去的一样读；装好了直接换上它。
     */
    fun installRemote(id: String) {
        val ctx = holder ?: return
        if (installing != null) return
        val entry = remote.firstOrNull { it.id == id } ?: return
        installing = id
        installError = null
        scope.launch {
            val zip = File(ctx.cacheDir, "theme-$id.zip")
            val done = runCatching {
                fetchTo(entry.url, zip)
                if (entry.sha256.isNotBlank() && sha256(zip) != entry.sha256.lowercase()) {
                    error("主题包校验不过，sha256 不一致")
                }
                val dir = cardDir(id)
                dir.deleteRecursively()
                dir.mkdirs()
                unzip(zip, dir)
                if (!File(dir, "theme.json").exists()) error("主题包里没有 theme.json")
            }
            runCatching { zip.delete() }
            installing = null
            done.onSuccess {
                reload()
                choose(id)
            }.onFailure { e ->
                installError = e.message ?: "装不上"
                DiagLog.i("theme install $id: ${e.message}")
            }
        }
    }

    private fun fetchText(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 6000
            c.readTimeout = 9000
            c.instanceFollowRedirects = true
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    private fun fetchTo(url: String, dest: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 30000
            c.instanceFollowRedirects = true
            if (c.responseCode !in 200..299) error("下载失败（HTTP ${c.responseCode}）")
            var total = 0L
            c.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_THEME_BYTES) error("主题包太大")
                        out.write(buf, 0, n)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** 解到 [into]，跳过目录项和带 `..` 的名字：清单里的包也是外人给的，不越出这个文件夹。 */
    private fun unzip(zip: File, into: File) {
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            while (true) {
                val e = input.nextEntry ?: break
                val name = e.name.replace('\\', '/')
                if (e.isDirectory) continue
                if (name.startsWith("/") || name.split('/').any { it == ".." }) {
                    input.closeEntry()
                    continue
                }
                val out = File(into, name)
                out.parentFile?.mkdirs()
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        o.write(buf, 0, n)
                    }
                }
                input.closeEntry()
            }
        }
    }

    private fun parseCatalog(json: String): List<RemoteTheme> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val a = root.optJSONArray("themes") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val url = o.optString("zip").takeIf { it.startsWith("http") } ?: return@mapNotNull null
            RemoteTheme(
                id = id,
                name = o.optString("name").ifBlank { id },
                version = o.optInt("version", 1),
                url = url,
                sha256 = o.optString("sha256").lowercase(),
                bytes = o.optLong("bytes"),
            )
        }
    }

    /** Reads the packs again from the card and the APK; after an upload or a deletion. */
    fun reload() {
        packs = loadPacks()
        if (currentId != null && packs.none { it.id == currentId }) {
            currentId = null
            following = false
        }
        version++
    }

    /** Uses [id] from now on. The owner handing a theme over clears what they had overridden. */
    fun choose(id: String?) {
        if (holder == null) return
        currentId = id
        following = id != null
        applied.clear()
        overridden.clear()
        installError = null
        val pack = current()
        if (pack != null) applyAll(pack)
        save()
        version++
        DiagLog.i("theme: ${pack?.id ?: "none"}")
    }

    /** Follow the theme again (or stop, keeping what is on screen now). */
    fun chooseFollowing(on: Boolean) {
        if (on) {
            val pack = current() ?: return
            overridden.clear()
            applyAll(pack)
        }
        following = on
        save()
        version++
    }

    /** A key the owner set by hand through the settings rows, marked from now on. */
    fun markOverridden(key: String) {
        if (!overridden.add(key)) return
        applied.remove(key)
        save()
        version++
    }

    /**
     * Puts a theme's values back in force where the owner has not taken over: a key the owner left
     * alone follows the theme, a key they changed stays theirs.
     */
    private fun reconcile(pack: ThemePack) {
        for ((key, target) in pack.values) {
            if (key !in KEYS || key in overridden) continue
            val now = read(key) ?: continue
            val last = applied[key]
            if (last != null && now != last) {
                // The owner moved this setting since the theme set it: theirs from now on.
                overridden += key
                applied.remove(key)
                continue
            }
            if (now != target) write(key, target)
            applied[key] = target
        }
        save()
    }

    private fun applyAll(pack: ThemePack) {
        for ((key, target) in pack.values) {
            if (key !in KEYS) continue
            write(key, target)
            applied[key] = target
        }
    }

    private fun save() {
        val ctx = holder ?: return
        val a = JSONObject()
        applied.forEach { (k, v) -> a.put(k, v) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_ID, currentId)
            putBoolean(KEY_FOLLOW, following)
            putString(KEY_APPLIED, a.toString())
            putStringSet(KEY_OVERRIDDEN, overridden.toSet())
        }
    }

    /** What Home has for [key] now, in the same text form a theme writes. */
    private fun read(key: String): String? {
        val ctx = holder ?: return null
        return when (key) {
            "columns" -> {
                val prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
                val d = if (AerialSettings.squareIcons) "columns_square" else "columns_banner"
                prefs.getInt(d, if (AerialSettings.squareIcons) 7 else 6).toString()
            }
            "squareIcons" -> AerialSettings.squareIcons.toString()
            "oneRowHome" -> AerialSettings.oneRowHome.toString()
            "peekNextRow" -> AerialSettings.peekNextRow.toString()
            "plateOpacity" -> AerialSettings.plateOpacity.toString()
            "corners" -> if (AerialSettings.compactDockCorners) "compact" else "round"
            "showAllNames" -> AerialSettings.showAllNames.toString()
            "clockPlace" -> AerialSettings.clockPlace.key
            "largeClock" -> AerialSettings.largeClock.toString()
            "showGreeting" -> AerialSettings.showGreeting.toString()
            "showWeather" -> AerialSettings.showWeather.toString()
            "focusStyle" -> {
                // Read raw: AerialSettings.focusStyle reports what KidsMode/Elders force, which is
                // not what the theme set and would look like the owner's own change.
                ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
                    .getString("focus_style", null) ?: FocusStyle.HighContrast.key
            }
            "screensaverMinutes" -> AerialSettings.screensaverMinutes.toString()
            "petKind" -> AerialSettings.petKindKey
            "petSize" -> AerialSettings.petSizeKey
            "glass" -> if (AerialSettings.glassRim) "rim" else "frost"
            "wallpaper" -> Wallpapers.selectedId
            "screensaver" -> Wallpapers.screensaver.key
            "icons" -> IconPacks.active ?: ""
            else -> null
        }
    }

    private fun write(key: String, value: String) {
        val ctx = holder ?: return
        when (key) {
            "columns" -> value.toIntOrNull()?.let { AerialSettings.chooseHomeColumns(it) }
            "squareIcons" -> AerialSettings.chooseSquareIcons(value.toBoolean())
            "oneRowHome" -> AerialSettings.chooseOneRowHome(value.toBoolean())
            "peekNextRow" -> AerialSettings.choosePeekNextRow(value.toBoolean())
            "plateOpacity" -> value.toIntOrNull()?.let { AerialSettings.choosePlateOpacity(it) }
            "corners" -> AerialSettings.chooseCompactDockCorners(value != "round")
            "showAllNames" -> AerialSettings.chooseShowAllNames(value.toBoolean())
            "clockPlace" -> AerialSettings.chooseClockPlace(ClockPlace.of(value))
            "largeClock" -> AerialSettings.chooseLargeClock(value.toBoolean())
            "showGreeting" -> AerialSettings.chooseShowGreeting(value.toBoolean())
            "showWeather" -> AerialSettings.chooseShowWeather(value.toBoolean())
            "focusStyle" -> AerialSettings.chooseFocusStyle(FocusStyle.of(value))
            "screensaverMinutes" -> value.toIntOrNull()?.let { AerialSettings.chooseScreensaverMinutes(it) }
            "petKind" -> AerialSettings.choosePetKind(value)
            "petSize" -> AerialSettings.choosePetSizeKey(value)
            "glass" -> AerialSettings.chooseGlassRim(value == "rim")
            "wallpaper" -> if (value.isNotBlank()) Wallpapers.select(value)
            "screensaver" -> Wallpapers.chooseScreensaver(ScreensaverMode.of(value))
            "icons" -> {
                // A theme that ships its own pictures installs them on the way in: `icons/` loose,
                // or `icons/<pack>.zip`. A pack already installed is left alone, so an owner's own
                // upload of the same id is not overwritten by switching themes.
                if (value.isNotBlank() && IconPacks.find(value) == null) installIconPack(ctx, value)
                IconPacks.choose(ctx, value.ifBlank { null })
            }
        }
    }

    /** Installs the icon pack a theme brings along; false when the theme has none of that name. */
    private fun installIconPack(ctx: Context, pack: String): Boolean {
        val theme = current() ?: return false
        val dir = theme.dir ?: return false
        val icons = File(dir, "icons")
        val zip = File(icons, "$pack.zip").takeIf { it.isFile }
        if (zip != null) {
            val added = runCatching { zip.inputStream().use { IconPacks.add(ctx, it, ctx.cacheDir, pack) } }.getOrNull()
            if (added != null) return true
        }
        val folder = File(icons, pack).takeIf { it.isDirectory } ?: icons.takeIf { it.isDirectory }
        if (folder != null) {
            val added = IconPacks.installFromFolder(ctx, pack, theme.name, folder)
            if (added != null) return true
        }
        DiagLog.i("theme ${theme.id}: icon pack $pack not found")
        return false
    }

    /**
     * Every pack on the card, then the ones inside the APK. A pack on the card wins over the one
     * shipped with the same id, so a theme can be corrected without an update.
     */
    private fun loadPacks(): List<ThemePack> {
        val ctx = holder ?: return emptyList()
        val found = LinkedHashMap<String, ThemePack>()
        runCatching { assets(ctx).forEach { p -> found[p.id] = p } }
        runCatching { cardDirs().forEach { dir -> packOf(dir)?.let { found[it.id] = it } } }
        return found.values.sortedWith(compareBy({ !it.builtIn }, { it.name.lowercase() }))
    }

    private fun packOf(dir: File): ThemePack? {
        val json = runCatching { File(dir, "theme.json").readText() }.getOrNull() ?: return null
        return parse(dir.name, json, dir, false)
    }

    private fun assets(ctx: Context): List<ThemePack> {
        val root = runCatching { ctx.assets.list("themes").orEmpty().toList() }.getOrDefault(emptyList())
        return root.mapNotNull { id ->
            val json = runCatching { ctx.assets.open("themes/$id/theme.json").bufferedReader().use { it.readText() } }
                .getOrNull() ?: return@mapNotNull null
            val pictures = runCatching { ctx.assets.list("themes/$id/wallpapers").orEmpty().toList() }
                .getOrDefault(emptyList())
            parse(id, json, null, true)?.copy(wallpapers = pictures)
        }
    }

    /** Where a pack on the card lives: `Documents/orchard-themes/<id>/`. */
    fun cardDirs(): List<File> =
        File(Environment.getExternalStorageDirectory(), "Documents/orchard-themes")
            .listFiles().orEmpty().filter { it.isDirectory }.toList()

    /** The folder a pack of this id would use on the card. */
    fun cardDir(id: String): File =
        File(Environment.getExternalStorageDirectory(), "Documents/orchard-themes/$id")

    private fun parse(id: String, json: String, dir: File?, builtIn: Boolean): ThemePack? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val values = LinkedHashMap<String, String>()
        o.optJSONObject("settings")?.let { s ->
            s.keys().forEach { k ->
                if (k !in KEYS) return@forEach
                val v = s.opt(k)
                if (v != null && v != JSONObject.NULL) values[k] = v.toString()
            }
        }
        val pictures = o.optJSONArray("wallpapers")?.let { a ->
            (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }
        }.orEmpty()
        // `"icons": "mono"` is the short form; `"icons": {"pack": "mono"}` the one that leaves
        // room for more later, and what the settings page writes down for a pack it installed.
        val icons = when (val raw = o.opt("icons")) {
            is JSONObject -> raw.optString("pack").takeIf { it.isNotBlank() }
            null, JSONObject.NULL -> null
            else -> raw.toString().takeIf { it.isNotBlank() }
        }
        val moods = o.optJSONObject("moods")?.let { m ->
            MOODS.mapNotNull { mood ->
                val group = m.optJSONArray(mood) ?: return@mapNotNull null
                val names = (0 until group.length())
                    .mapNotNull { group.optString(it).takeIf { s -> s.isNotBlank() } }
                if (names.isEmpty()) null else mood to names
            }.toMap()
        }.orEmpty()
        return ThemePack(
            id = o.optString("id").ifBlank { id },
            name = o.optString("name").ifBlank { id },
            version = o.optInt("version", 1),
            author = o.optString("author"),
            dir = dir,
            values = values,
            wallpapers = pictures,
            iconPack = icons,
            rotationMinutes = o.optInt("rotationMinutes", 20).coerceAtLeast(1),
            moods = moods,
            builtIn = builtIn,
        )
    }
}

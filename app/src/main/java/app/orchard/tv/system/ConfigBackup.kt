package app.orchard.tv.system

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import android.os.Build
import com.datitv.app.AppSettings
import app.orchard.tv.BuildConfig
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 橙龙定制：把桌面自己的配置导出一份 JSON，放在卸载不删的位置（`/sdcard/Documents/`），
 * 这样重装、换盒子之后桌面还能问一句要不要把上次的布局、壁纸、设置搬回来。
 *
 * 只碰我们自己的白名单配置，别的 App 的数据、系统设置一概不读不写；
 * 读不出、写不进都只是少了一次备份，绝不抛给界面——桌面因为备份起不来是最糟的结果。
 */
object ConfigBackup {
    private const val TAG = "ConfigBackup"

    /** 备份文件的第一个字段，认得出是我们写的，别人的同名 JSON 不会拿来恢复。 */
    private const val APP = "app.orchard.tv"

    private const val NAME = "orchard-config.json"

    /** 公共 Documents 下的相对目录，MediaStore 的 RELATIVE_PATH 用它。 */
    private val RELATIVE = Environment.DIRECTORY_DOCUMENTS + "/"

    /** 记「问过了/恢复过了」，本身不进备份。 */
    private const val PREFS = "config_backup"
    private const val KEY_ASKED = "asked"

    /** 设置改动以后等这么久再写，连着调十次亮度只落一次盘。 */
    private const val DEBOUNCE_MS = 2_000L

    /** 启动后先让桌面把该写的写完，再写这一次。 */
    private const val START_DELAY_MS = 8_000L

    private const val MANUAL_NAME = "orchard-config-manual.json"
    private const val MAX_MANUAL_BYTES = 1024 * 1024

    // 文件名 + 字段 + 存储类型同时列入白名单；不能整份导出或清空混用的 prefs。
    private fun fields(vararg groups: Pair<String, String>): Map<String, String> = buildMap {
        groups.forEach { (type, keys) -> keys.split(' ').forEach { put(it, type) } }
    }

    private val schema = mapOf(
        "layout" to fields("s" to "order folders", "set" to "hidden", "b" to "initialized"),
        "wallpaper" to fields(
            "s" to "selected screensaver saver_pick square_icons_before_pond library_favourite_order",
            "set" to "daily_favorites library_favourites library_hidden library_deleted_daily",
        ),
        "settings" to fields(
            "s" to "focus_style dock_effect clock_place pet pet_kind pet_mode pet_family pet_size weather_style ui_sounds_kind aerial_quality effects pond_speed pond_season pond_weather pond_resolution boot_animation_trigger",
            "b" to "dock_wave dock_underline one_row_home peek_next_row clock_right large_clock home_plate square_icons compact_dock_corners glass_liquid glass_rim liquid_plate pet_dances show_greeting greeting_before_small home_hold_cleanup desktop_locked show_all_names show_all_names2 show_weather show_device_capacity screensaver_clock ui_sounds back_starts_screensaver pond_life pond_crab pond_night pond_eco pond_sound pond_follow_weather desktop_video_sound_enabled saver_video_sound_enabled boot_animation",
            "i" to "columns_banner columns_square plate_opacity plate_level screensaver_minutes pond_fish pond_brightness desktop_video_volume saver_video_volume boot_animation_seconds",
            "f" to "pond_volume pond_water_vol pond_weather_vol",
            "set" to "pinned_sources",
        ),
        "restricted" to fields(
            "s" to "kind allowed", "b" to "enabled block_others",
            "i" to "weekday_minutes weekend_minutes start_minute end_minute break_every break_minutes",
        ),
        "icon_library" to fields("set" to "use_library use_own"),
        "catfish-settings" to fields("s" to "tempo quality", "i" to "fishCount fps volume", "b" to "sound"),
    )
    private fun files(manual: Boolean): Set<String> = if (manual) schema.keys + QUIZ_PREFS else schema.keys

    // 与答题组件使用同一份存储，只写已确认的用户选项，保留 PIN 和运行状态。
    private val quizFields = fields(
        "b" to listOf(AppSettings.KEY_SERVICE_ENABLED, AppSettings.KEY_WAIT_READ).joinToString(" "),
        "i" to listOf(AppSettings.KEY_REWARD_MINUTES, AppSettings.KEY_QUESTIONS_PER_ROUND, AppSettings.KEY_LOCK_SECONDS).joinToString(" "),
        "s" to listOf(AppSettings.KEY_CATEGORY, AppSettings.KEY_SUBJECT, AppSettings.KEY_GRADES,
            AppSettings.KEY_SUBJECTS, AppSettings.KEY_TTS_VOICE_MODE, AppSettings.KEY_WRONG_ACTION).joinToString(" "),
    )
    private const val QUIZ_PREFS = "dativt_prefs"
    enum class RestoreResult { Done, Failed, RollbackFailed }

    private fun typeFor(name: String, key: String): String? = (if (name == QUIZ_PREFS) quizFields else schema[name])?.get(key)
        ?: "s".takeIf { name == "icon_library" && key.startsWith("borrow:") && key.length > 7 }

    /** 一份读得懂的备份：什么时候、哪个版本、每个 prefs 里的键值。 */
    data class Backup(
        val at: Long,
        val versionCode: Int,
        val versionName: String,
        val values: Map<String, Map<String, Any>>,
        val manual: Boolean = false,
    ) {
        /** 备份里一共有多少条设置（弹窗上给人看个大概）。 */
        val count: Int get() = values.values.sumOf { it.size }
    }

    /**
     * 把当前配置写出去；成功给写到的文件。主线程调用也安全（写盘很快，且外面还套了 runCatching），
     * 但 [watch] 自己会放到后台线程里跑。
     *
     * 先写公共 Documents：卸载那一刻没法执行代码，所以「卸载时还留着一份最新配置」只能靠
     * 一直在那儿写——公共目录卸载不删，App 自己的目录会被带走。公共目录写不进才退回私有目录。
     */
    @Synchronized
    fun export(context: Context): File? {
        val app = context.applicationContext
        return runCatching {
            // 刚装好、公共目录里还躺着一份没导回来的备份时先别写：这时候 prefs 是空的，
            // 写出去就把上一份配置覆盖成空的了。等导入完成、或者用户自己改过设置，再写。
            if (pending(app) != null) {
                DiagLog.i("config: a backup waits to be imported, holding this export back")
                return@runCatching null
            }
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            val versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
            val root = JSONObject()
            root.put("app", APP)
            root.put("versionCode", versionCode)
            root.put("versionName", info.versionName ?: "")
            root.put("exportedAt", System.currentTimeMillis())
            root.put("prefs", dump(app))
            val text = root.toString(2)
            val shown = File(File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOCUMENTS), NAME)
            if (writePublic(app, text)) {
                DiagLog.i("config: exported ${text.length} bytes to ${shown.absolutePath}")
                return@runCatching shown
            }
            val file = target(app) ?: error("no writable folder in ${targets(app).map { it.absolutePath }}")
            val temp = File(file.parentFile, "$NAME.tmp")
            temp.writeText(text, Charsets.UTF_8)
            if (file.exists() && !file.delete()) error("cannot replace ${file.absolutePath}")
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            DiagLog.i("config: exported ${file.length()} bytes to ${file.absolutePath}")
            file
        }.onFailure {
            Log.w(TAG, "exporting the config failed", it)
            DiagLog.i("config: export failed, ${it.message}")
        }.getOrNull()
    }

    /** 公共 Documents 里写一份：[Build.VERSION_CODES.Q] 以上走 MediaStore（不需要存储权限），更老直接写文件。 */
    private fun writePublic(app: Context, text: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 29) writePublicMediaStore(app, text) else writePublicFile(text)
    }.onFailure {
        Log.w(TAG, "writing the public backup failed", it)
        DiagLog.i("config: public backup unwritable, ${it.message}")
    }.getOrDefault(false)

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writePublicMediaStore(app: Context, text: String): Boolean {
        val resolver = app.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val bytes = text.toByteArray(Charsets.UTF_8)

        // Normal path: an existing record we can write to is the cheapest, and leaves the file intact.
        val existing = publicId(app)
        if (existing != null) {
            val uri = ContentUris.withAppendedId(collection, existing)
            val wrote = runCatching {
                val touched = ContentValues().apply { put(MediaStore.MediaColumns.DATE_MODIFIED, System.currentTimeMillis() / 1000) }
                resolver.update(uri, touched, null, null)
                val out = resolver.openOutputStream(uri, "wt") ?: error("cannot open $uri")
                out.use { it.write(bytes) }
                true
            }.getOrDefault(false)
            if (wrote) return true
            // Stale record (typical after uninstalling one flavour and installing another: the old
            // MediaStore entry has no openable file, "Failed to build unique file"). Drop it so a
            // fresh one can be inserted below.
            runCatching { resolver.delete(uri, null, null) }
            DiagLog.i("config: stale $NAME media record ($existing) removed, recreating")
        }

        // Clear same-name leftovers first. MediaStore refuses to build a unique file name while any
        // DISPLAY_NAME=NAME entry still exists, which is what kept the public backup stuck at its
        // first-ever version. Entries owned by another app cannot be deleted and are simply ignored.
        runCatching {
            resolver.delete(collection, "${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(NAME))
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("the media store refused to create $NAME")
        val out = resolver.openOutputStream(uri) ?: error("cannot open $uri")
        out.use { it.write(bytes) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return true
    }

    /** Android 9 及以下：直接写 /sdcard/Documents，需要存储权限；没有权限就返回 false 走兜底。 */
    private fun writePublicFile(text: String): Boolean {
        val dir = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOCUMENTS)
        if (!dir.isDirectory && !dir.mkdirs()) error("cannot create ${dir.absolutePath}")
        val file = File(dir, NAME)
        val temp = File(dir, "$NAME.tmp")
        temp.writeText(text, Charsets.UTF_8)
        if (file.exists() && !file.delete()) error("cannot replace ${file.absolutePath}")
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
        return file.isFile && file.length() > 0
    }

    /** 公共 Documents 里那份备份的 MediaStore id；没有就 null。 */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun publicId(app: Context): Long? = runCatching {
        val resolver = app.contentResolver
        resolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(NAME, RELATIVE),
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }.getOrNull()

    /** 公共 Documents 里那份备份的内容；没有、读不出都 null。 */
    private fun readPublic(app: Context): String? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            val id = publicId(app) ?: return@runCatching null
            val uri = ContentUris.withAppendedId(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), id)
            app.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        } else {
            val file = File(File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOCUMENTS), NAME)
            if (file.isFile && file.length() > 0) file.readText(Charsets.UTF_8) else null
        }
    }.onFailure { Log.w(TAG, "reading the public backup failed", it) }.getOrNull()

    /**
     * 该不该把公共目录里的备份导回来：只在「看起来刚装好」（prefs 基本都是空）且备份还在时导，且只导一次。
     * 已经有自己配置的机器不导，免得把现在用的东西盖掉。
     */
    fun pending(context: Context): Backup? {
        val app = context.applicationContext
        if (app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)) return null
        val filled = files(manual = false).count { runCatching { app.getSharedPreferences(it, Context.MODE_PRIVATE).all.isNotEmpty() }.getOrDefault(false) }
        if (filled >= 3) return null
        val backup = read(app) ?: return null
        DiagLog.i("config: found a backup of ${backup.versionName} (${backup.count} values, $filled prefs in use)")
        return backup
    }

    /** 手动快照单独保存，不由启动或设置监听覆盖。 */
    private fun manualFile(app: Context) = AtomicFile(File(app.filesDir, MANUAL_NAME))

    @Synchronized
    fun exportManual(context: Context): Boolean = runCatching {
        val app = context.applicationContext
        val root = JSONObject()
            .put("app", APP)
            .put("schema", 1)
            .put("versionCode", BuildConfig.VERSION_CODE)
            .put("versionName", BuildConfig.VERSION_NAME)
            .put("exportedAt", System.currentTimeMillis())
            .put("prefs", dump(app, includeEmpty = true))
        val bytes = root.toString(2).toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_MANUAL_BYTES)
        check(parse(root, manual = true) != null)
        val file = manualFile(app)
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
        true
    }.onFailure { Log.w(TAG, "writing manual backup failed", it) }.getOrDefault(false)

    @Synchronized
    fun loadManual(context: Context): Backup? = runCatching {
        val file = manualFile(context.applicationContext)
        val text = file.openRead().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                require(out.size() + n <= MAX_MANUAL_BYTES)
                out.write(buffer, 0, n)
            }
            out.toString("UTF-8")
        }
        parse(JSONObject(text), manual = true)
    }.getOrNull()

    /** 把备份回填到 prefs；成功 true。界面自己决定要不要提示「重启桌面生效」。 */
    fun restore(context: Context, backup: Backup): Boolean = restoreChecked(context, backup) == RestoreResult.Done

    @Synchronized
    fun restoreChecked(context: Context, backup: Backup): RestoreResult {
        val app = context.applicationContext
        val undo = mutableListOf<() -> Unit>()
        return try {
            require(backup.values.all { (name, entries) ->
                name in files(backup.manual) && entries.all { (key, value) ->
                    typeFor(name, key)?.let { it == storable(value)?.optString("t") } == true && validValue(name, key, value)
                }
            })
            val writes = backup.values.map { (name, entries) ->
                val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
                val current = prefs.all
                val keys = if (backup.manual) {
                    entries.keys + current.keys.filter { typeFor(name, it) != null }
                } else entries.keys
                val applyChange = {
                    undo += { writeFields(prefs, keys, current) }
                    writeFields(prefs, keys, entries)
                }
                applyChange
            }
            writes.forEach { it() }
            if (!backup.manual) dismiss(app)
            RestoreResult.Done
        } catch (failure: Exception) {
            Log.w(TAG, "restoring the config failed", failure)
            var rolledBack = true
            undo.asReversed().forEach { revert ->
                runCatching { revert() }.onFailure {
                    rolledBack = false
                    Log.w(TAG, "rolling back the config failed", it)
                }
            }
            if (rolledBack) RestoreResult.Failed else RestoreResult.RollbackFailed
        }
    }

    private fun writeFields(prefs: SharedPreferences, keys: Set<String>, values: Map<String, *>) {
        val editor = prefs.edit()
        keys.forEach { key ->
            when (val value = values[key]) {
                null -> editor.remove(key)
                is String -> editor.putString(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                else -> error("unsupported preference type")
            }
        }
        check(editor.commit()) { "could not persist preferences" }
    }

    /** 用户说不用：记下来，以后不再问。 */
    fun dismiss(context: Context) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ASKED, true).apply()
        }
    }

    /**
     * 盯住配置的改动：任何一处关键设置变了，就延迟 [DEBOUNCE_MS] 写一次；启动后 [START_DELAY_MS] 也写一次。
     * 只装一次，重复调用无副作用。监听器要留个引用，SharedPreferences 只弱引用它。
     */
    fun watch(context: Context) {
        if (watcher != null) return
        val app = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        // 写盘不占主线程：prefs 不大，但电视上写 /sdcard 也可能卡住一两秒。
        val save = Runnable { Thread({ export(app) }, "config-backup").start() }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null) return@OnSharedPreferenceChangeListener
            handler.removeCallbacks(save)
            handler.postDelayed(save, DEBOUNCE_MS)
        }
        files(manual = false).forEach {
            runCatching { app.getSharedPreferences(it, Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(listener) }
        }
        watcher = listener
        handler.postDelayed(save, START_DELAY_MS)
        DiagLog.i("config: watching ${files(manual = false).size} preference files")
    }

    private var watcher: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** 兜底：App 自己的外部目录，卸载会一起删，只当公共目录写不进去时的备用。 */
    private fun targets(app: Context): List<File> = listOfNotNull(app.getExternalFilesDir(null))

    /** 挑第一个真能写的目录；每个都拿一个小文件试一下，不要凭 exists 猜。 */
    private fun target(app: Context): File? = targets(app).firstNotNullOfOrNull { dir ->
        runCatching {
            if (!dir.isDirectory && !dir.mkdirs()) error("cannot create ${dir.absolutePath}")
            val probe = File(dir, ".orchard-config-probe")
            probe.writeText("ok", Charsets.UTF_8)
            probe.delete()
            File(dir, NAME)
        }.getOrNull()
    }

    /** 备份的正文：先认管理器投递的那份，再读公共 Documents，最后才是 App 自己的目录。 */
    private fun sourceText(app: Context): String? {
        if (app.packageName == "app.chenglong.tv" &&
            !app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)) {
            val imported = app.getExternalFilesDir(null)?.let { File(it, "orchard-config-import.json") }
            if (imported != null && imported.isFile && imported.length() > 0) {
                runCatching { imported.readText(Charsets.UTF_8) }.getOrNull()?.let { return it }
            }
        }
        readPublic(app)?.let { return it }
        return targets(app).map { File(it, NAME) }.firstOrNull { it.isFile && it.length() > 0 }
            ?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
    }

    private fun read(app: Context): Backup? {
        val text = sourceText(app) ?: return null
        return runCatching { parse(JSONObject(text), manual = false) }
            .onFailure { Log.w(TAG, "reading the backup failed", it) }.getOrNull()
    }

    private fun parse(root: JSONObject, manual: Boolean): Backup? {
        if (root.optString("app") != APP) return null
        if (manual && root.opt("schema") != 1) return null
        val prefs = root.optJSONObject("prefs") ?: return null
        val values = linkedMapOf<String, Map<String, Any>>()
        files(manual).forEach { name ->
            val obj = prefs.optJSONObject(name) ?: if (manual) return null else return@forEach
            val entries = linkedMapOf<String, Any>()
            for (key in obj.keys()) {
                val type = typeFor(name, key) ?: continue
                val typed = obj.optJSONObject(key)
                val value = if (typed?.optString("t") == type) valueOf(typed) else null
                if (value != null && validValue(name, key, value)) entries[key] = value
                else if (manual) return null
            }
            if (manual || entries.isNotEmpty()) values[name] = entries
        }
        if (values.isEmpty()) return null
        return Backup(root.optLong("exportedAt"), root.optInt("versionCode"), root.optString("versionName"), values, manual)
    }

    private fun validValue(name: String, key: String, value: Any): Boolean = when {
        name == QUIZ_PREFS && key == AppSettings.KEY_REWARD_MINUTES -> value is Int && value in 1..120
        name == QUIZ_PREFS && key == AppSettings.KEY_QUESTIONS_PER_ROUND -> value is Int && value in AppSettings.ROUND_CHOICES
        name == QUIZ_PREFS && key == AppSettings.KEY_LOCK_SECONDS -> value is Int && value in listOf(1, 3, 5, 10)
        name == "layout" && key == "folders" -> value is String && runCatching {
            val folders = JSONArray(value)
            val ids = hashSetOf<String>()
            (0 until folders.length()).all { i ->
                val folder = folders.getJSONObject(i)
                val id = folder.opt("id") as? String
                val apps = folder.optJSONArray("apps")
                id != null && id.isNotBlank() && ids.add(id) && folder.opt("name") is String &&
                    apps != null && (0 until apps.length()).all { apps.opt(it) is String }
            }
        }.getOrDefault(false)
        name == "wallpaper" && key == "library_favourite_order" -> value is String && runCatching {
            val order = JSONArray(value)
            (0 until order.length()).all { order.opt(it) is String }
        }.getOrDefault(false)
        else -> true
    }

    private fun dump(app: Context, includeEmpty: Boolean = false): JSONObject {
        val prefs = JSONObject()
        files(manual = includeEmpty).forEach { name ->
            val all = app.getSharedPreferences(name, Context.MODE_PRIVATE).all
            val obj = JSONObject()
            all.forEach { (key, value) ->
                val type = typeFor(name, key)
                if (type != null) {
                    val encoded = storable(value)
                    if (encoded?.optString("t") == type) obj.put(key, encoded)
                    else check(!includeEmpty) { "unexpected preference type for $name/$key" }
                }
            }
            if (includeEmpty || obj.length() > 0) prefs.put(name, obj)
        }
        return prefs
    }

    /** 一条设置带类型存下来，不然 3 和 "3" 恢复回去就变了样。 */
    private fun storable(value: Any?): JSONObject? {
        val obj = JSONObject()
        when (value) {
            is String -> {
                obj.put("t", "s")
                obj.put("v", value)
            }
            is Int -> {
                obj.put("t", "i")
                obj.put("v", value)
            }
            is Long -> {
                obj.put("t", "l")
                obj.put("v", value)
            }
            is Float -> {
                obj.put("t", "f")
                obj.put("v", value.toDouble())
            }
            is Boolean -> {
                obj.put("t", "b")
                obj.put("v", value)
            }
            is Set<*> -> {
                val array = JSONArray()
                value.forEach { if (it is String) array.put(it) }
                obj.put("t", "set")
                obj.put("v", array)
            }
            else -> return null
        }
        return obj
    }

    private fun valueOf(obj: JSONObject?): Any? {
        if (obj == null) return null
        val value = obj.opt("v") ?: return null
        return when (obj.optString("t")) {
            "s" -> value as? String
            "i" -> value as? Int
            "l" -> when (value) { is Int -> value.toLong(); is Long -> value; else -> null }
            "f" -> (value as? Number)?.toFloat()?.takeIf { it.isFinite() }
            "b" -> value as? Boolean
            "set" -> {
                val array = value as? JSONArray ?: return null
                val set = linkedSetOf<String>()
                for (index in 0 until array.length()) set.add(array.opt(index) as? String ?: return null)
                set
            }
            else -> null
        }
    }

}

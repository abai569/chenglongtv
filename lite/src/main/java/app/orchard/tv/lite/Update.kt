package app.orchard.tv.lite

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

/**
 * Whether a newer Lite is out. Same shape as the full app's Updates: read the online catalog,
 * compare its `desktop.variants.lite` with this build, and let Control Center say so.
 *
 * **Nothing is downloaded or installed.** The full app's update page does not install either —
 * it names the new version and shows the netdisk QR code, so the owner fetches the APK on a
 * phone. Lite keeps that behaviour: the old 4.x TVs have no PackageInstaller session, and every
 * firmware routes the installer differently.
 *
 * Runs at most once per process, on a background thread; a failed check stays quiet.
 */
object Update {
    private const val PREFS = "update"
    private const val URL_GITEE = "https://gitee.com/abai569/orchard-manager-updates/raw/master/catalog.json"
    private const val URL_GH1 = "https://gh-proxy.org/https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/catalog.json"
    private const val URL_GH2 = "https://raw.githubusercontent.com/abai569/orchard-manager-updates/main/catalog.json"

    /** The newer version's name ("1.5.3"), or null when this build is the newest or unknown. */
    @Volatile
    var latest: String? = null
        private set
    @Volatile
    var latestCode: Int = 0
        private set

    /** True once a check has finished, either way: the page says "checking" before that. */
    @Volatile
    var checked: Boolean = false
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val started = java.util.concurrent.atomic.AtomicBoolean(false)
    private var onChange: (() -> Unit)? = null

    fun hasUpdate(context: Context): Boolean = latest != null && latestCode > code(context)

    private fun code(context: Context): Int = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionCode
    }.getOrDefault(0)

    private fun name(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    /** The version this TV runs, for the update page's "这台电视上是 …" line. */
    fun current(context: Context): String = name(context)

    /**
     * Reads the catalog once. [notify] is called on the main thread when a check finishes, so the
     * page can redraw; screens that open later just read [latest] / [checked].
     */
    fun check(context: Context, notify: (() -> Unit)? = null) {
        onChange = notify
        // What the last run found, so the page has something to say before the network answers.
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedName = prefs.getString("latest", null)
        val savedCode = prefs.getInt("code", 0)
        if (savedName != null && savedCode > code(context)) {
            latest = savedName
            latestCode = savedCode
        }
        // 已经在跑（或跑过了）：别再叫一次 notify，否则打开控制中心会自己叫自己，无限递归。
        // 这一页现在读到的就是当前状态；跑完时后台线程会回调最新的 notify。
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext
        Thread {
            var result: Pair<String, Int>? = null
            for (url in listOf(URL_GITEE, URL_GH1, URL_GH2)) {
                result = runCatching { parse(Net.text(url)) }.getOrNull()
                if (result != null) break
            }
            result?.let { (ver, code) ->
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString("latest", ver).putInt("code", code).apply()
            }
            handler.post {
                checked = true
                if (result != null && result.second > code(app)) {
                    latest = result.first
                    latestCode = result.second
                } else {
                    latest = null
                    latestCode = 0
                }
                onChange?.invoke()
            }
        }.apply { isDaemon = true }.start()
    }

    /** The `desktop.variants.lite` entry: its versionName and versionCode, or null when absent. */
    private fun parse(json: String): Pair<String, Int>? {
        val apps = JSONObject(json).optJSONArray("apps") ?: return null
        for (i in 0 until apps.length()) {
            val app = apps.optJSONObject(i) ?: continue
            if (app.optString("key") != "desktop") continue
            val lite = app.optJSONObject("variants")?.optJSONObject("lite") ?: return null
            val ver = lite.optString("versionName").removePrefix("v")
            val code = lite.optInt("versionCode", 0)
            if (ver.isEmpty() || code <= 0) return null
            return ver to code
        }
        return null
    }
}

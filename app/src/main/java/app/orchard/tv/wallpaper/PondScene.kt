package app.orchard.tv.wallpaper

import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.system.DiagLog
import app.orchard.tv.update.Updates
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 锦鲤池塘背景：MoYu（github.com/YYTT20261026/moyu）的 Web 版实时池塘，走 WebView 加载。
 *
 * 户主定的做法：
 * 1. **素材不进 APK**：MoYu 的 Web 包放在我们自己的在线清单（catalog.json 的 `pond` 条目）里，
 *    桌面装好后在后台预下载一次，存进本 App 的私有目录，之后每次直接用，不再联网；
 * 2. **加载它的壁纸模式**：`index.html?mode=wallpaper`，这是 MoYu 给桌面壁纸留的低负载模式
 *    （自己按帧率降精度）；我们再关掉声音、禁它的网络请求、不让它抢遥控器焦点；
 * 3. **离开桌面就放手**：按主页键去别的 App、进屏保、关开关，WebView 停掉、销毁、释放。
 *
 * MoYu 仓库没有 LICENSE 文件，GitHub API 上的 `license` 也是 null；素材是我们自己重新分发到
 * 自己的发布仓库的，正式对外发行前要跟作者确认授权。
 */
object Pond {
    const val ENTRY = "index.html"

    /** WebView 加载的查询串：MoYu 的桌面壁纸模式。 */
    private const val QUERY = "mode=wallpaper"
    private const val MARK = ".ok"
    private const val TAG = "AerialPond"

    /** 兼容层标记：内容为「兼容层版本:素材版本」，对得上就不再重复覆盖。 */
    private const val SHIM = ".es5"
    private const val SHIM_LEVEL = "5"
    private const val SHIM_ENTRY = "pond-polyfill.js"
    private val SHIM_FILES = listOf(
        "pond-polyfill.js", "index.html", "style.css", "core.js", "art.js", "gl.js", "scene.js",
        "audio.js", "app.js", "pond-bed.js"
    )

    /** 四边定位直接写进页面：WebView 83 不认 `inset`，运行时注入又常被长脚本卡到超时。 */
    private const val SHIM_STYLE = "orchard-pond-compat"
    private const val SHIM_CSS =
        "#pond{top:0;right:0;bottom:0;left:0}" +
            ".pond-bed,.water-tint,.vignette,#world,#labels{top:0;right:0;bottom:0;left:0}"

    fun dir(context: Context): File = File(context.filesDir, "pond")

    private fun mark(context: Context): File = File(dir(context), MARK)

    /** 解压完成、标记版本和清单里的版本对得上，才算有素材。 */
    fun entry(context: Context, version: String?): File? {
        val page = File(dir(context), ENTRY)
        val marked = runCatching { mark(context).readText().trim() }.getOrNull()
        if (!page.isFile) return null
        if (version != null && marked != version) return null
        if (marked == null) return null
        legacyShim(context, page, marked)
        return page
    }

    /**
     * 电视的 WebView 差异很大：老机型（如 Chrome 52 / Android 7.1）跑不动 MoYu 1.2.8 用的
     * Chrome 80+ 语法（可选链 60 处、空值合并 9 处），六个脚本在上机时整体解析失败，池塘从来
     * 没画出来过；画面只是 300×150 的空画布被拉伸，所以又灰又糊。
     *
     * 随包带着 esbuild 降到 ES5 的同名脚本，这里覆盖进素材目录，并把 polyfill 插到 index.html
     * 的第一个 script 之前（不带 defer，保证先于页面脚本执行）。素材换版本则重做一次。
     *
     * 2026-12-01 实测 TCL TC8000（Android 11 / Chrome 83 / Mali-G57）：脚本能解析，但 canvas
     * 被 file:// 素材污染，WebGL2 起不来，见 tune() 里的说明。
     */
    private fun legacyShim(context: Context, page: File, assetVersion: String) {
        val stamp = File(dir(context), SHIM)
        val want = "$SHIM_LEVEL:$assetVersion"
        if (runCatching { stamp.readText().trim() }.getOrNull() == want) return
        runCatching {
            val root = dir(context)
            for (name in SHIM_FILES) {
                context.assets.open("pond-es5/$name").use { input ->
                    File(root, name).outputStream().use { out -> input.copyTo(out) }
                }
            }
            var html = page.readText()
            var changed = false
            if (!html.contains(SHIM_STYLE)) {
                val css = "<style id=\"$SHIM_STYLE\">$SHIM_CSS</style>"
                val head = html.indexOf("<head>")
                html = if (head >= 0) {
                    html.substring(0, head + 6) + "\n  " + css + html.substring(head + 6)
                } else {
                    css + html
                }
                changed = true
            }
            if (!html.contains(SHIM_ENTRY)) {
                val at = html.indexOf("<script")
                if (at >= 0) {
                    html = html.substring(0, at) +
                        "<script src=\"$SHIM_ENTRY\"></script>\n  " + html.substring(at)
                    changed = true
                }
            }
            if (changed) page.writeText(html)
            stamp.writeText(want)
            log("legacy shim ready, WebView=${webViewVersion()}, assets=$assetVersion")
        }.onFailure { log("legacy shim failed: ${it.message}") }
    }

    private fun webViewVersion(): String = if (Build.VERSION.SDK_INT >= 26) {
        runCatching { WebView.getCurrentWebViewPackage()?.versionName }.getOrNull() ?: "system"
    } else {
        "system"
    }

    fun webViewAvailable(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 26) WebView.getCurrentWebViewPackage() != null else true
    }.getOrDefault(false)

    fun page(file: File): String =
        Uri.fromFile(file).buildUpon().encodedQuery(QUERY).build().toString()

    /** 透明、不抢遥控器焦点、只读本地文件、不发网络请求。 */
    fun tune(view: WebView) {
        view.setBackgroundColor(0x00000000)
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        view.isFocusable = false
        view.isFocusableInTouchMode = false
        view.isClickable = false
        view.isLongClickable = false
        view.setOnLongClickListener { true }
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            // 素材是本地下载的 MoYu 包，页面在 file:// 下，季节底图、荷花、浮萍也都是 file://。
            // WebView 默认把 file:// 文档当不透明源，file:// 图片画进 canvas 就污染它，
            // getImageData 抛 SecurityError、texImage2D 同样抛，WebGL2 建不起来，
            // 只能退回逐像素的 2D 路径（实测只有 1 fps）。
            // 放开这条，file:// 内部互相访问同源，污染就没了。
            allowFileAccessFromFileURLs = true
            allowContentAccess = false
            blockNetworkLoads = true
            mediaPlaybackRequiresUserGesture = false
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                val text = message.message()
                val level = message.messageLevel()
                if (level == ConsoleMessage.MessageLevel.ERROR ||
                    level == ConsoleMessage.MessageLevel.WARNING ||
                    text.startsWith("[pond]") || text.startsWith("[pond-host]")
                ) {
                    log("console $level ${message.sourceId().substringAfterLast('/').take(120)}:${message.lineNumber()} ${text.take(1000)}")
                    return true
                }
                return super.onConsoleMessage(message)
            }
        }
    }

    // WebView 83 ignores inset. Explicit edges also work with already-downloaded MoYu assets.
    private val COMPATIBILITY_JS = """
        (function(){
          var style=document.getElementById('orchard-pond-compat');
          if(!style){
            style=document.createElement('style');style.id='orchard-pond-compat';
            style.textContent='#pond{top:0;right:0;bottom:0;left:0}.pond-bed,.water-tint,.vignette,#world,#labels{top:0;right:0;bottom:0;left:0}';
            (document.head||document.documentElement).appendChild(style);
          }
          if(!window.__orchardPondDiagnostics){
            window.__orchardPondDiagnostics=true;
            addEventListener('error',function(e){
              var target=e.target;
              console.error('[pond-host] '+(e.message||('resource '+String(target&&(target.src||target.href)||'unknown').slice(0,240))));
            },true);
            addEventListener('unhandledrejection',function(e){
              console.error('[pond-host] promise '+String(e.reason&&e.reason.message||e.reason).slice(0,1000));
            });
          }
          return JSON.stringify({patched:!!document.getElementById('orchard-pond-compat')});
        })()
    """.trimIndent()

    private val RENDER_STATE_JS = """
        (function(){
          var pond=document.getElementById('pond'),canvas=document.getElementById('world');
          var p=pond&&pond.getBoundingClientRect(),c=canvas&&canvas.getBoundingClientRect();
          var frame=typeof pondFrameReady!=='undefined'&&pondFrameReady===true;
          var initialized=window.__pondReady===true;
          var visible=!!(p&&c&&p.width>0&&p.height>0&&c.width>0&&c.height>0);
          var pixels=!!(canvas&&canvas.width>0&&canvas.height>0);
          return JSON.stringify({
            ready:initialized&&frame&&visible&&pixels,initialized:initialized,firstFrame:frame,
            viewport:[innerWidth,innerHeight],dpr:devicePixelRatio||1,
            pond:p?[p.width,p.height]:null,canvasCss:c?[c.width,c.height]:null,
            canvasPixels:canvas?[canvas.width,canvas.height]:null,
            renderer:typeof renderer!=='undefined'&&renderer?renderer.kind:'pending',
            insetSupported:!!(window.CSS&&CSS.supports&&CSS.supports('inset','0'))
          });
        })()
    """.trimIndent()

    private fun result(raw: String?): JSONObject? = runCatching {
        when (val value = JSONTokener(raw ?: "null").nextValue()) {
            is String -> JSONObject(value)
            is JSONObject -> value
            else -> null
        }
    }.getOrNull()

    private suspend fun evaluate(view: WebView, script: String): JSONObject? =
        withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { pending ->
                view.evaluateJavascript(script) { raw ->
                    if (pending.isActive) pending.resume(result(raw))
                }
            }
        }

    /** A completed page load is not proof that MoYu has initialized or rendered a visible frame. */
    suspend fun prepare(view: WebView): Boolean {
        val provider = if (Build.VERSION.SDK_INT >= 26) {
            WebView.getCurrentWebViewPackage()?.let { "${it.packageName}/${it.versionName}" }
        } else "system"
        val mode = if (Build.VERSION.SDK_INT >= 23) {
            view.display?.mode?.let { "${it.physicalWidth}x${it.physicalHeight}@${it.refreshRate}" }
        } else null
        log("host view=${view.width}x${view.height}, screenMode=$mode, WebView=$provider")
        if (evaluate(view, COMPATIBILITY_JS)?.optBoolean("patched") != true) {
            log("compatibility injection failed")
            return false
        }
        var last: JSONObject? = null
        val ready = withTimeoutOrNull(30_000L) {
            while (true) {
                last = evaluate(view, RENDER_STATE_JS)
                if (last?.optBoolean("ready") == true) return@withTimeoutOrNull true
                delay(250L)
            }
            @Suppress("UNREACHABLE_CODE")
            false
        } == true
        log("render ${if (ready) "ready" else "timeout"} ${last ?: "no JavaScript response"}")
        return ready
    }

    /**
     * Merge host settings with the page's saved collection, retaining existing fish identities.
     * The sync API accepts a newer revision; the control API persists the resulting collection.
     */
    fun apply(view: WebView, config: PondConfig): Boolean = runCatching {
        val cfg = JSONObject()
            .put("fish", config.fish)
            .put("names", JSONArray(POND_NAMES.toList()))
            .put("fps", if (config.eco) 30 else 60)
            .put("settings", config.settings())
        val js = "(function(){try{" +
            "if(!window.__pondReady||!window.__pondSync||!window.pondControl)return JSON.stringify({applied:false,error:'pond API not ready'});" +
            "var c=$cfg;" +
            "var k='bichi-pond-v1';" +
            "var cur=null;try{cur=JSON.parse(localStorage.getItem(k)||'null');}catch(e){}" +
            "var fish=(cur&&cur.fish&&cur.fish.length)?cur.fish.slice(0):[];" +
            "var want=Math.max(1,Math.min(60,c.fish|0));" +
            "while(fish.length>want)fish.pop();" +
            "var PC=window.PondCore;" +
            "while(fish.length<want){" +
            "  var i=fish.length;" +
            "  fish.push(PC?PC.createFish(i):{id:'koi-'+Date.now()+'-'+i,name:c.names[i%c.names.length],palette:i%6,size:.7});" +
            "}" +
            "var st=Object.assign({},(cur&&cur.settings)||{},c.settings);" +
            "var rev=Math.max(Date.now(),((cur&&cur.rev)||0)+1);" +
            "var out={rev:rev,fish:fish,settings:st};" +
            "if(cur&&cur.daily)out.daily=cur.daily;" +
            "if(window.__pondSync)window.__pondSync(JSON.stringify(out));" +
            // The sync API updates memory; the control API also persists the merged fish and settings.
            "if(window.pondControl)window.pondControl.set({weather:c.settings.weather,night:c.settings.night,feedMode:false,soundOn:c.settings.soundOn});" +
            "if(window.wallpaperPropertyListener)window.wallpaperPropertyListener.applyGeneralProperties({fps:c.fps});" +
            "var canvas=document.getElementById('world');" +
            "var result=JSON.stringify({applied:true,fish:fish.length,canvasPixels:canvas?[canvas.width,canvas.height]:null});" +
            "if(document.body)document.body.classList.remove('pond-loading');" +
            "return result;" +
            "}catch(e){return JSON.stringify({applied:false,error:String(e&&e.message||e)});}})()"
        view.evaluateJavascript(js) { raw ->
            val outcome = result(raw)
            if (outcome?.optBoolean("applied") == true) {
                log("config applied ${config.fish} fish, ${config.seasonKey}/${config.weatherKey}, night=${config.night}, $outcome")
            } else {
                log("config failed ${outcome ?: raw}")
            }
        }
        true
    }.onFailure { log("config dispatch failed ${it.javaClass.simpleName}: ${it.message}") }
        .getOrDefault(false)

    /** 离开桌面：停掉、清空、销毁。WebView 不销毁会一直占着一份渲染进程和一份显存。 */
    fun release(view: WebView) {
        runCatching {
            view.stopLoading()
            view.loadUrl("about:blank")
            view.clearHistory()
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            view.destroy()
        }.onFailure { DiagLog.i("$TAG: release ${it.javaClass.simpleName}: ${it.message}") }
    }

    fun log(text: String) = DiagLog.i("$TAG: $text")
}

/**
 * 从在线清单下载、校验、解压池塘素材。状态放在对象里，控制中心关了再打开也能看到进度。
 */
internal object PondAssets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 0..100 表示下载/解压的进度；-1 表示没在跑。 */
    var progress by mutableStateOf(-1)
        private set
    var ready by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 清单里那条 `pond` 的版本号；没读到过就是 null。 */
    private var version by mutableStateOf<String?>(null)

    val busy: Boolean get() = progress >= 0

    fun refresh(context: Context) {
        ready = Pond.entry(context, version) != null
        if (ready) error = null
    }

    /** 装好之后在后台预下载一次；已经有素材、正在下、或者没网时什么都不做。 */
    fun prefetch(context: Context) {
        if (busy) return
        val app = context.applicationContext
        refresh(app)
        if (ready) return
        start(app)
    }

    fun start(context: Context) {
        if (busy) return
        val app = context.applicationContext
        error = null
        progress = 0
        scope.launch {
            val message = runCatching { install(app) }.exceptionOrNull()?.let { why ->
                Pond.log("download failed: ${why.javaClass.simpleName}: ${why.message}")
                why.message ?: why.javaClass.simpleName
            }
            withContext(Dispatchers.Main) {
                progress = -1
                refresh(app)
                error = message
            }
        }
    }

    private fun install(context: Context) {
        val pack = Updates.pondPack() ?: throw IOException("在线清单里没有池塘素材")
        version = pack.version
        if (Pond.entry(context, pack.version) != null) {
            progress = 100
            return
        }
        val cache = File(context.cacheDir, "pond-${pack.version}.zip")
        try {
            download(pack, cache)
            unzip(cache, Pond.dir(context), pack.version)
        } finally {
            cache.delete()
        }
    }

    private fun download(pack: Updates.PondPack, target: File) {
        var last: Throwable? = null
        for ((index, source) in pack.urls.withIndex()) {
            try {
                Pond.log("download #${index + 1} from ${URL(source).host}")
                read(source, target, pack.bytes)
                val digest = sha256(target)
                if (digest != pack.sha256) {
                    target.delete()
                    throw IOException("下载的包校验不对（${target.length()} 字节）")
                }
                progress = 80
                return
            } catch (e: Exception) {
                last = e
                target.delete()
                Pond.log("source failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        throw IOException("池塘素材下载失败：${last?.message ?: "网络不通"}", last)
    }

    private fun read(source: String, target: File, expected: Long) {
        val connection = (URL(source).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) ChengLongDesktop")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            // minSdk 21：contentLengthLong 要 24，这里用清单里记的大小兜底。
            val total = expected.takeIf { it > 0 } ?: 1L
            FileOutputStream(target).use { out ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(256 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        done += read
                        // 下载占进度条的前 80%，解压占后 20%。
                        progress = ((done * 80) / total).toInt().coerceIn(0, 80)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 解压到临时目录，成功后再整体换上：下了一半的素材不会被当成可用。 */
    private fun unzip(zip: File, dest: File, version: String) {
        val staging = File(dest.parentFile, "pond-new")
        staging.deleteRecursively()
        staging.mkdirs()
        var entries = 0
        zip.inputStream().buffered(256 * 1024).use { file ->
            ZipInputStream(file).use { input ->
                while (true) {
                    val item = input.nextEntry ?: break
                    val name = item.name.replace('\\', '/')
                    if (name.startsWith("..") || name.contains("/../") || name.startsWith("/")) {
                        throw IOException("压缩包里有非法路径：$name")
                    }
                    val out = File(staging, name)
                    if (item.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { stream -> input.copyTo(stream, 256 * 1024) }
                    }
                    entries++
                    if (entries % 8 == 0) progress = (80 + (entries / 8)).coerceAtMost(99)
                    input.closeEntry()
                }
            }
        }
        if (!File(staging, Pond.ENTRY).isFile) throw IOException("压缩包里没有 ${Pond.ENTRY}")
        dest.deleteRecursively()
        if (!staging.renameTo(dest)) throw IOException("解压目录换名失败")
        File(dest, ".ok").writeText(version)
        progress = 100
        Pond.log("assets ready at ${dest.absolutePath} ($entries files)")
    }
}

/**
 * 背景层。`active` 为 false 时不参与组合：WebView 不建、不加载、不占显存；素材没下好也不建。
 * 放在 HomeScreen 的背景层里，位于壁纸之上、图标与浮层之下。
 */
@Composable
fun PondBackdrop(active: Boolean) {
    if (!active) return
    val context = LocalContext.current
    // 跟随天气：池塘真显示在桌面上才去取天气（关掉开关就不联网），之后每半小时一次。
    LaunchedEffect(Unit) {
        PondSky.refresh()
        while (true) {
            delay(30 * 60_000L)
            PondSky.refresh(force = true)
        }
    }
    // 户主在「锦鲤池塘」设置里改的东西：读的全是 Compose 状态，改一项就重推一次，不用重开页面。
    val config = pondConfigNow()
    val page = remember { Pond.entry(context, null) }
    if (page == null) return
    val loaded = remember { mutableStateOf(false) }
    val ready = remember { mutableStateOf(false) }
    val view = remember {
        WebView(context).also {
            Pond.tune(it)
            it.webViewClient = object : WebViewClient() {
                override fun onPageFinished(v: WebView, url: String) {
                    if (url != Pond.page(page)) return
                    loaded.value = true
                    Pond.log("page loaded; waiting for visible first frame")
                }

                @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
                override fun onReceivedError(v: WebView, code: Int, description: String, failingUrl: String) {
                    if (Build.VERSION.SDK_INT < 23) {
                        Pond.log("resource error $code $description $failingUrl")
                    }
                }

                override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (Build.VERSION.SDK_INT >= 23) {
                        Pond.log("resource error ${error.errorCode} ${error.description} ${request.url}")
                    }
                }
            }
            Pond.log("open ${page.absolutePath}")
        }
    }
    DisposableEffect(view) {
        view.loadUrl(Pond.page(page))
        onDispose { Pond.release(view) }
    }
    LaunchedEffect(view, loaded.value) {
        if (loaded.value) ready.value = Pond.prepare(view)
    }
    LaunchedEffect(view, ready.value, config) {
        if (ready.value) Pond.apply(view, config)
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
}

/**
 * 池塘的可调项。页面认的是它自己的存档格式（`bichi-pond-v1`），所以这里拼一份存档推过去：
 * `rev` 必须比页面里的新，否则页面会当成旧存档丢掉。
 */
data class PondConfig(
    val fish: Int = 12,
    val speedKey: String = "normal",
    val seasonKey: String = "spring",
    val weatherKey: String = "sunny",
    val night: Boolean = false,
    val eco: Boolean = true,
    val life: Boolean = true,
    val sound: Boolean = false,
    /** 雨量/雪量 0..1，跟随天气时按当地降水换算，跟页面 `rainAmount` 同一个口径。 */
    val rainAmount: Double = 0.5,
    val snowAmount: Double = 0.5,
) {
    private fun speed(): Double = when (speedKey) {
        "slow" -> 0.45
        "fast" -> 1.6
        else -> 1.0
    }

    /** 只写设置，不碰鱼群：鱼是页面养着的，整份覆盖会把长大/长斑/起名全清掉。 */
    fun settings(): JSONObject = JSONObject()
        .put("season", seasonKey)
        .put("weather", weatherKey)
        .put("speed", speed())
        // Keep native-density rendering; the host FPS limit handles the power-saving mode.
        .put("quality", "high")
        .put("night", night)
        .put("turtles", false)
        .put("crabs", life)
        .put("butterflies", false)
        // 壁纸上不要鱼名和气泡对话，也不要自动投喂。
        .put("names", false)
        .put("chat", false)
        .put("feedMode", false)
        // 天气由我们这边（Android 侧）取回来再推，页面自己联网只会在电视上一直失败。
        .put("autoWeather", false)
        .put("soundOn", sound)
        .put("rainAmount", rainAmount)
        .put("snowAmount", snowAmount)
}

/** 新长出来的鱼用的中文名，页面 `createFish` 自带 24 个，这里只给手工补鱼的情况兜底。 */
private val POND_NAMES = arrayOf(
    "锦时", "小满", "丹朱", "墨羽", "金鳞", "清和",
    "白露", "夏至", "秋分", "霜降", "雪见", "月白",
)

/**
 * 跟随天气：定位一次、每半小时取一次当地天气，然后换算成池塘的晴/雨/雪与昼夜。
 * 取天气放在 Android 侧做，WebView 那边继续禁网——页面自己去请求 open-meteo 在老固件上常常静默失败。
 */
internal object PondSky {
    var weather by mutableStateOf("sunny"); private set
    var season by mutableStateOf("spring"); private set
    var night by mutableStateOf(false); private set
    var city by mutableStateOf(""); private set
    var temperature by mutableStateOf<Int?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var updatedAt by mutableStateOf(0L); private set
    var rainAmount by mutableStateOf(0.5); private set
    var snowAmount by mutableStateOf(0.5); private set

    private var running = false

    /** 有没有拿到过一次可用的天气；没拿到就按用户手选的来。 */
    val ok: Boolean get() = updatedAt > 0L && error == null

    fun refresh(force: Boolean = false) {
        if (!AerialSettings.pondAutoWeather) return
        if (running && !force) return
        running = true
        Thread({
            try {
                val place = where()
                val data = api(place.second, place.third)
                val current = data.getJSONObject("current")
                val code = current.optInt("weather_code", -1)
                val time = current.optString("time", "")
                val daily = data.optJSONObject("daily")
                val rise = daily?.optJSONArray("sunrise")?.optString(0).orEmpty()
                val set = daily?.optJSONArray("sunset")?.optString(0).orEmpty()
                val nextWeather = weatherOf(code)
                val nextSeason = seasonOf(time)
                // 两个都是 "2026-12-01T06:32" 这种本地时间，直接按字符串比大小就是先后。
                val nextNight = time.isNotEmpty() && rise.isNotEmpty() && set.isNotEmpty() &&
                    (time < rise || time >= set)
                val temp = current.optDouble("temperature_2m", Double.NaN)
                val rain = current.optDouble("precipitation", 0.0)
                val snow = current.optDouble("snowfall", 0.0)
                city = place.first
                weather = nextWeather
                season = nextSeason
                night = nextNight
                temperature = if (temp.isNaN()) null else Math.round(temp).toInt()
                // 页面原来的公式：雨的浓度跟着降水量走，雪的浓度跟着降雪量走。
                rainAmount = (0.15 + rain / 8.0).coerceIn(0.15, 1.0)
                snowAmount = (0.2 + snow / 1.5).coerceIn(0.2, 1.0)
                error = null
                updatedAt = System.currentTimeMillis()
                DiagLog.i("AerialPond: sky $city $nextWeather $nextSeason night=$nextNight ${temperature}℃")
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
                DiagLog.i("AerialPond: sky failed ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                running = false
            }
        }, "pond-sky").start()
    }

    private fun where(): Triple<String, Double, Double> {
        val lat = AerialSettings.pondLat
        val lon = AerialSettings.pondLon
        if (lat != 0.0 || lon != 0.0) return Triple(AerialSettings.pondCity, lat, lon)
        // 没定位过：按出口 IP 猜一个城市，猜不到就用北京，绝不因为定位失败就没有池塘。
        for (url in listOf("https://ipapi.co/json/", "https://ipinfo.io/json")) {
            val body = runCatching { get(url) }.getOrNull() ?: continue
            runCatching {
                val o = JSONObject(body)
                val name = o.optString("city").ifBlank { o.optString("region", "本地") }
                var la = o.optDouble("latitude", Double.NaN)
                var lo = o.optDouble("longitude", Double.NaN)
                if (la.isNaN() || lo.isNaN()) {
                    // ipinfo 给的是 "31.2,121.5" 这种 loc 串。
                    val loc = o.optString("loc")
                    if (loc.contains(',')) {
                        la = loc.substringBefore(',').toDoubleOrNull() ?: Double.NaN
                        lo = loc.substringAfter(',').toDoubleOrNull() ?: Double.NaN
                    }
                }
                if (la.isNaN() || lo.isNaN()) return@runCatching null
                AerialSettings.choosePondLocation(name, la, lo)
                Triple(name, la, lo)
            }.getOrNull()?.let { return it }
        }
        return Triple("北京", 39.9042, 116.4074)
    }

    private fun api(lat: Double, lon: Double): JSONObject {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,precipitation,snowfall" +
            "&daily=sunrise,sunset&forecast_days=1&timezone=auto"
        return JSONObject(get(url))
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "chenglong-desktop")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** WMO 天气码 → 池塘的四种天气，和页面里 weatherFromCode 的分档一致。 */
    private fun weatherOf(code: Int): String = when (code) {
        0, 1 -> "sunny"
        2, 3, 45, 48 -> "cloudy"
        in 51..67, in 80..82, in 95..99 -> "rain"
        in 71..77, 85, 86 -> "snow"
        else -> "cloudy"
    }

    /** 按月份定季节，北半球口径，和页面 seasonFromMonth 一致。 */
    private fun seasonOf(time: String): String {
        val month = time.substringAfter('-', "").substringBefore('-').toIntOrNull()
            ?: java.util.Calendar.getInstance().get(java.util.Calendar.MONTH).plus(1)
        return when (month) {
            3, 4, 5 -> "spring"
            6, 7, 8 -> "summer"
            9, 10, 11 -> "autumn"
            else -> "winter"
        }
    }
}

/** 当前设置生成一份配置；只在组合里调用（读的是 Compose 状态）。 */
@Composable
internal fun pondConfigNow(): PondConfig {
    // 跟随天气能拿到数据时，晴天/雨雪、季节、昼夜都用真的；拿不到就退回用户手选的那套。
    val sky = AerialSettings.pondAutoWeather && PondSky.ok
    return PondConfig(
        fish = AerialSettings.pondFish,
        speedKey = AerialSettings.pondSpeedKey,
        seasonKey = if (sky) PondSky.season else AerialSettings.pondSeasonKey,
        weatherKey = if (sky) PondSky.weather else AerialSettings.pondWeatherKey,
        night = if (sky) PondSky.night else AerialSettings.pondNight,
        eco = AerialSettings.pondEcoFps,
        life = AerialSettings.pondLife,
        sound = AerialSettings.pondSound,
        rainAmount = if (sky) PondSky.rainAmount else 0.5,
        snowAmount = if (sky) PondSky.snowAmount else 0.5,
    )
}

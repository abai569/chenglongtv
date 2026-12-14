package app.orchard.tv.wallpaper

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    // 兼容层版本：改了 app.js / core.js / style.css 就要往上加，否则电视上还是老脚本。
    // 8 = 设置下发改走 pondControl.set 无条件通道 + 新增龟蟹蝶和音量字段。
    // 9 = 蟹蝶的出场只认开关：去掉「下雪强制收螃蟹」「蝴蝶必须晴天且非夜晚」「冬天没有蝴蝶」。
    // 10 = 虫子的出场只看环境（季节定种类、雨雪天躲起来、白天蝴蝶蜻蜓夜里萤火虫），
    //      蝴蝶开关整个移除；萤火虫单独走 settings.fireflies。
    // 11 = 乌龟开关移除：冬天冬眠不出来，其它季节都在；设置页只剩「螃蟹」一个生物开关。
    // 12 = 声音为电视喇叭重调：蟋蟀/蝉鸣降频提量（原来 3kHz 以上电视喇叭出不来），
    //      夏天新增合成蛙声层（夜里响、白天轻；只有声音，不放青蛙出场）。
    // 13 = 夏夜补蝉鸣（原来只在白天出）、蛙声五只加重加密（夜 0.85 / 昼 0.5）。
    // 14 = 新增桌面右上角「喂鱼」按钮的撒食入口 pondFeedHost：往水面随机几处投食，
    //      不看 feedMode（桌面一直把投喂模式关着，只留涟漪）。
    // 15 = 夏夜蛙声不再被雨天静音：雨天早退分支补上蛙声层（晴/阴本来就有）。
    // 改过 pond-es5/ 里的任何一个文件都要 +1：电视只按 "$SHIM_LEVEL:$素材版本" 判断要不要重铺，
    // 版本号没变、level 也没变时，已经铺过的设备会直接跳过，新脚本永远到不了电视上。
    // 17 → 18：scene.js 加了「画面亮度」（window.__pondBright）。
    // 18 → 19：同步上游 moyu v1.2.9 的六种新鱼（龙鱼/草金/青鳉/孔雀/琉金）+ 乌龟面板与日历植物。
    // 19 → 20：style.css 的 pond-bed 背景误留 .png（素材包只有 .jpg）→ 404 → 首帧超时熔断。
    // 20 → 21：回退 v1.2.9 的同步（新鱼/乌龟导致熔断等问题），pond-es5/ 整体恢复到 12-10 的
    // 稳定版。Level 继续往上走而非退回 18：电视按 stamp 比对，往前才保证重铺回老脚本。
    // 21 → 22：同步上游 moyu 12-11 的雾效与轮廓调整（鱼/龟雾大幅减弱、晴天去暗角折射、
    // 四季共用岸线、core.js 右上水面开口加大）；只搬这两项，不碰已回退的新鱼/乌龟。
    private const val SHIM_LEVEL = "22"
    private const val SHIM_ENTRY = "pond-polyfill.js"
    private val SHIM_FILES = listOf(
        "pond-polyfill.js", "index.html", "style.css", "core.js", "art.js", "gl.js", "scene.js",
        "audio.js", "app.js"
    )

    /** 四边定位直接写进页面：WebView 83 不认 `inset`，运行时注入又常被长脚本卡到超时。 */
    private const val SHIM_STYLE = "orchard-pond-compat"
    private const val SHIM_CSS =
        "#pond{top:0;right:0;bottom:0;left:0}" +
            ".pond-bed,.water-tint,.vignette,#world,#labels{top:0;right:0;bottom:0;left:0}"

    fun dir(context: Context): File = File(context.filesDir, "pond")

    private fun mark(context: Context): File = File(dir(context), MARK)

    /** 本地素材的版本号（解压时写进 `.ok`）；没装过就是 null。 */
    fun assetVersion(context: Context): String? =
        runCatching { mark(context).readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** 解压完成、标记版本和清单里的版本对得上，才算有素材。 */
    fun entry(context: Context, version: String?): File? {
        val page = File(dir(context), ENTRY)
        val marked = runCatching { mark(context).readText().trim() }.getOrNull()
        if (!page.isFile) return null
        if (version != null && marked != version) return null
        if (marked == null) return null
        // 兼容层的覆盖动作不在这里做：entry() 是在组合里（主线程）被 remember 调用的，
        // 素材换版后的第一次进来要往里写 450KB 的文件，会把启动动画卡住。
        // 现在由 [ensureShim] 在 IO 线程先做好，这里只认「做好了没有」。
        return page
    }

    /** 兼容层（ES5 脚本 + 插入的样式与 polyfill）是不是已经铺好，可以直接加载页面了。 */
    fun shimReady(context: Context): Boolean {
        val marked = runCatching { mark(context).readText().trim() }.getOrNull() ?: return false
        val stamp = runCatching { File(dir(context), SHIM).readText().trim() }.getOrNull()
        return stamp == "$SHIM_LEVEL:$marked"
    }

    /**
     * 在**调用线程**把兼容层铺好（幂等：标记对得上立刻返回）。调用方负责放到 IO 线程，
     * 因为铺的时候要读 9 个 asset、写约 450KB 进 filesDir，素材换版后会真的慢一下。
     */
    fun ensureShim(context: Context) {
        val marked = runCatching { mark(context).readText().trim() }.getOrNull() ?: return
        val page = File(dir(context), ENTRY).takeIf { it.isFile } ?: return
        legacyShim(context, page, marked)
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
        Uri.fromFile(file).buildUpon()
            // 季节随 URL 带进页面：静态底图第一帧就是对的季节，不用等 apply() 推配置。
            .encodedQuery("$QUERY&season=${Uri.encode(AerialSettings.effectiveSeasonKey())}")
            .build().toString()

    /**
     * 本地素材的版本号。素材换了新版本（目录整个换掉了），在跑的页面得重新加载，
     * 否则它手里还是旧文件，底图找不到。
     */
    var assetStamp by mutableStateOf("")
        private set

    /** 素材换版后由 [PondAssets] 调用：让在跑的池塘重新加载一次。 */
    fun onAssetsReplaced(version: String) {
        assetStamp = version
    }

    /**
     * 进程级的那口池塘。
     *
     * 以前 WebView 是 composable 里的 `remember`：组合一销毁它就没了，回来要重新加载那十几秒，
     * 鱼也跟着重来一遍。现在把它提到进程级：
     *  - 桌面层和屏保层**共用同一个实例**（以前屏保会另开一口，两个实例之间还不共享存档）；
     *  - 组合销毁时只是从视图树里摘下来，不 destroy —— 回来立刻接着游；
     *  - 真要释放时延迟 [KEEP_MILLIS] 再 destroy：回来在这段时间内是秒开，
     *    久了自动放掉内存（电视只有 1.85G，常驻太奢侈）。
     */
    class Holder {
        var view: WebView? = null
        /** 组合还在用这个实例吗；没人用了就开始算延迟销毁。 */
        var inUse: Int = 0
        /** 这口池塘加载过页面没有：复用时别再 loadUrl（会重新加载，白等十几秒）。 */
        var loadedOnce: Boolean = false
        private var pending: Runnable? = null

        /** 新建的实例登记进来。 */
        fun register(v: WebView) {
            view = v
            loadedOnce = false
        }

        fun acquire(): WebView? {
            inUse++
            pending?.let { android.os.Handler(android.os.Looper.getMainLooper()).removeCallbacks(it); pending = null }
            return view
        }

        /** 没人用了：延迟释放。回来得及就还是原来那口。 */
        fun release(reason: String) {
            inUse = (inUse - 1).coerceAtLeast(0)
            if (inUse > 0) return
            val runnable = Runnable {
                if (inUse > 0) return@Runnable
                val v = view ?: return@Runnable
                log("webview idle ${KEEP_MILLIS}ms; destroying")
                runCatching {
                    v.stopLoading()
                    v.loadUrl("about:blank")
                    v.clearHistory()
                    (v.parent as? android.view.ViewGroup)?.removeView(v)
                    v.destroy()
                }.onFailure { log("idle release ${it.javaClass.simpleName}: ${it.message}") }
                view = null
            }
            pending = runnable
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(runnable, KEEP_MILLIS)
        }

        /** 立刻释放，不留后路（进程要退了、素材要换了）。 */
        fun destroyNow(reason: String) {
            pending?.let { android.os.Handler(android.os.Looper.getMainLooper()).removeCallbacks(it); pending = null }
            val v = view ?: return
            log("webview destroyed immediately reason=$reason")
            runCatching {
                v.stopLoading()
                v.loadUrl("about:blank")
                v.clearHistory()
                (v.parent as? android.view.ViewGroup)?.removeView(v)
                v.destroy()
            }.onFailure { log("destroy ${it.javaClass.simpleName}: ${it.message}") }
            view = null
            inUse = 0
        }
    }

    /** 那口池塘的持有者。 */
    val holder = Holder()

    /**
     * 没人用之后过多久真的释放（毫秒）。回来得及就还是原来那口。
     *
     * 从 5 分钟缩到 90 秒：那口池塘是 WebView + GL 上下文，闲着不走就是几十 MB 的
     * native heap / GL 纹理常驻，把 malloc arena 顶到天花板。90 秒够一般切回来看，
     * 又能在离开后尽早归还；真到内存吃紧时由 [releaseNow] 立刻放掉。
     */
    private const val KEEP_MILLIS = 90_000L

    /** 内存吃紧时立刻放掉这口池塘（屏幕上正用着就别动）。 */
    fun releaseNow(reason: String) {
        if (holder.inUse > 0) {
            log("keep on trim ($reason): still on screen")
            return
        }
        holder.destroyNow(reason)
    }

    /**
     * 进程级熔断：首帧超时（JS 30 秒没回）说明这台设备跑不动池塘。
     *
     * 老盒子（p230 / Android 7.1 / WebView 119）上 WebView 无响应时，宿主的等待 +
     * 渲染会把主线程拖死，连 adb 都进不去，只能物理重启。一旦确认超时就熔断：
     * 本次进程不再创建第二口池塘，否则进屏保、切回来又会把它拉起来，再卡一次。
     * 重启 App 会给一次新的机会（素材/环境可能变了），所以只放进程内存里。
     */
    @Volatile var broken = false
        private set

    /** 熔断：记一遍日志，标志置上；真正的释放和切壁纸由调用方在主线程做。 */
    fun markBroken(reason: String) {
        if (broken) return
        broken = true
        log("circuit broken: $reason; no pond for the rest of this process")
    }

    /**
     * 熔断时强制销毁 WebView：正常 [releaseNow] 见 inUse>0 会留着，这里必须立刻放掉，
     * 那只 WebView 已经不响应了，留着只会继续拖主线程。
     */
    fun destroyForGood(reason: String) = holder.destroyNow(reason)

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

    /**
     * 轮询用：**只读一个布尔**，不碰 DOM。
     *
     * 这里以前会取 `#pond` 和 `#world` 的 getBoundingClientRect，而它会强制同步 layout，
     * 每 250ms 一次、一直持续到首帧（实测 15 秒 ≈ 60 次），全压在 WebView 主线程上，
     * 跟页面自己的渲染循环抢，越等越慢。现在只读页面早就维护好的 `pondFrameReady`。
     */
    private val FRAME_READY_JS = """
        (function(){
          return JSON.stringify({ready:window.pondFrameReady===true&&window.__pondReady===true});
        })()
    """.trimIndent()

    /** 首帧确认后的详细状态：只跑一次，DOM 读取的开销可以接受。 */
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
        // 兼容样式（WebView 83 不认 inset）要写进页面。素材换版触发 loadUrl 重载时，
        // 这一刻可能正撞上导航，evaluateJavascript 的回调只拿得到 null，注入没做成。
        // 注入失败不该放弃这一轮：样式对画面只是保险，首帧才是正事。
        var patched = false
        for (attempt in 1..3) {
            if (evaluate(view, COMPATIBILITY_JS)?.optBoolean("patched") == true) {
                patched = true
                break
            }
            log("compatibility injection failed (attempt $attempt)")
            delay(400L)
        }
        if (!patched) log("compatibility injection gave up; continuing to the first frame")
        // 等首帧：只读 pondFrameReady 这个布尔，不碰 DOM（见 FRAME_READY_JS 的说明）。
        // 间隔从 200ms 退避到 1s：头几秒画面最可能出来，等久了就没必要查那么勤，
        // 60 次 × 强制 layout 的开销就是这么省下来的。
        val ready = withTimeoutOrNull(30_000L) {
            var waited = 0L
            while (true) {
                if (evaluate(view, FRAME_READY_JS)?.optBoolean("ready") == true) {
                    return@withTimeoutOrNull true
                }
                val gap = when {
                    waited < 4_000L -> 200L
                    waited < 10_000L -> 500L
                    else -> 1_000L
                }
                delay(gap)
                waited += gap
            }
            @Suppress("UNREACHABLE_CODE")
            false
        } == true
        // UI 卡片等画面真出来再淡入：apply() 在首帧前就跑完了，早放会浮在静态底图上。
        if (ready) view.evaluateJavascript(
            "document.body&&document.body.classList.remove('pond-loading')", null
        )
        // 首帧确认后再取一次详细状态（DOM 读取只在这里做一次），日志里留着排查用。
        val last = if (ready) evaluate(view, RENDER_STATE_JS) else null
        log("render ${if (ready) "ready" else "timeout"} ${last ?: "no JavaScript response"}")
        return ready
    }

    /**
     * Merge host settings with the page's saved collection, retaining existing fish identities.
     * The sync API accepts a newer revision; the control API persists the resulting collection.
     */
    /**
     * 把设置推给页面，**等它真的应用了**再返回。
     *
     * 以前这里派发完就返回 true，可脚本里第一道门是
     * `if(!window.__pondReady||!window.__pondSync||!window.pondControl) return {applied:false}`——
     * 页面脚本还没解析完（老电视上比 onPageFinished 晚好几秒）时这次推送直接被丢掉，
     * 调用方还以为成功了，于是季节/天气/鱼数/亮度一直是页面的默认值，直到用户进设置改一项。
     * 现在返回的是「页面确实应用了」，false 就让调用方重试。
     */
    suspend fun apply(view: WebView, config: PondConfig): Boolean = runCatching {
        val cfg = JSONObject()
            .put("fish", config.fish)
            .put("names", JSONArray(POND_NAMES.toList()))
            .put("fps", if (config.eco) 30 else 60)
            .put("settings", config.settings())
            .put("brightness", config.brightness)
        val js = "(function(){try{" +
            "if(!window.__pondReady||!window.__pondSync||!window.pondControl)return JSON.stringify({applied:false,error:'pond API not ready'});" +
            "var c=$cfg;" +
            // 亮度走渲染层：页面每帧把这个倍率乘进 look.bright（scene.js 的 setLook），
            // 只提亮池水、鱼和植物，不会像 canvas filter 那样把 UI 卡片和文字一起拉亮。
            "window.__pondBright=(c.brightness||115)/100;" +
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
            // 鱼群走同步接口：它只在 rev 更新时才应用，但鱼群本来就该由页面自己养着，
            // 这里的 rev 是新的，正常会应用；万一被页面抢先 persist 过，丢的也只是鱼。
            "if(window.__pondSync)window.__pondSync(JSON.stringify(out));" +
            // 设置走控制接口：这条是无条件的，不看 rev。
            // 之前设置只走 __pondSync，而页面只在 rev 更大时才应用整份设置
            // （app.js:271 `if (newer)`），我们的 rev 用 Date.now()、页面也用 Date.now()，
            // 经常比页面小 → 整份设置被丢掉 → "改了没反应"。
            // 现在把每一个字段都显式传过去，谁也不看 rev。
            "var s=c.settings;" +
            "if(window.pondControl)window.pondControl.set({" +
            "season:s.season,weather:s.weather,night:s.night," +
            "turtles:s.turtles,crabs:s.crabs,butterflies:s.butterflies,fireflies:s.fireflies," +
            "rainAmount:s.rainAmount,snowAmount:s.snowAmount,speed:s.speed,quality:s.quality," +
            "volume:s.volume,waterVol:s.waterVol,weatherVol:s.weatherVol," +
            "soundscapeVersion:s.soundscapeVersion," +
            "feedMode:false,soundOn:s.soundOn});" +
            "if(window.wallpaperPropertyListener)window.wallpaperPropertyListener.applyGeneralProperties({fps:c.fps});" +
            "var canvas=document.getElementById('world');" +
            // 静态底图（首帧前那张）用同一个倍率，GL 接管时不会跳亮或跳暗。
            // 夜景不提亮，和渲染层保持一致——夜里本来就该暗。
            "var kb=(c.brightness||115)/100;" +
            "if(s.night)kb=1;" +
            "var bed=document.querySelector('.pond-bed');" +
            "if(bed)bed.style.filter='saturate(.49) brightness('+(0.96*kb)+')';" +
            "var result=JSON.stringify({applied:true,fish:fish.length,canvasPixels:canvas?[canvas.width,canvas.height]:null,brightness:kb});" +
            "return result;" +
            "}catch(e){return JSON.stringify({applied:false,error:String(e&&e.message||e)});}})()"
        // 等页面回话：applied 才是「真的生效了」，派发成功不算。
        withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { pending ->
                view.evaluateJavascript(js) { raw ->
                    val outcome = result(raw)
                    val ok = outcome?.optBoolean("applied") == true
                    if (ok) {
                        log("config applied ${config.fish} fish, ${config.seasonKey}/${config.weatherKey}, night=${config.night}, $outcome")
                    } else {
                        log("config failed ${outcome ?: raw}")
                    }
                    if (pending.isActive) pending.resume(ok)
                }
            }
        } ?: false
    }.onFailure { log("config dispatch failed ${it.javaClass.simpleName}: ${it.message}") }
        .getOrDefault(false)

    /**
     * 池塘不画的时候（屏保盖上来了、别的应用抢到前台）让页面停下画。
     *
     * 页面自己认这个开关（`wallpaperPropertyListener.setPaused`，页面给壁纸宿主留的口子）：
     * 停的是画，不是页面——鱼、季节、画布、渲染上下文都还在，回来接着游，不用重新加载。
     */
    fun setPaused(view: WebView, paused: Boolean) {
        val js = "(function(){try{" +
            "if(window.wallpaperPropertyListener&&window.wallpaperPropertyListener.setPaused){" +
            "window.wallpaperPropertyListener.setPaused($paused);return 'ok';}" +
            "if(window.pondControl){window.pondControl.pause($paused);return 'ok';}" +
            "return 'no api';" +
            "}catch(e){return String(e&&e.message||e);}})()"
        runCatching {
            view.evaluateJavascript(js) { raw -> log("pause=$paused ${raw ?: "no reply"}") }
        }.onFailure { log("pause $paused failed ${it.javaClass.simpleName}: ${it.message}") }
    }

    /**
     * 桌面右上角「喂鱼」：让页面往水面随机几处撒一把鱼食。
     * 页面侧入口是 pondFeedHost（app.js），不看 feedMode——桌面把投喂模式关着，
     * 只留涟漪，喂鱼必须走这条专门通道。页面没就绪时静默失败（按钮按了没反应即可）。
     */
    fun feed(view: WebView) {
        val js = "(function(){try{" +
            "if(!window.__pondReady||!window.pondFeedHost)return 'no api';" +
            "return String(window.pondFeedHost());" +
            "}catch(e){return String(e&&e.message||e);}})()"
        runCatching {
            view.evaluateJavascript(js) { raw -> log("feed ${raw ?: "no reply"}") }
        }.onFailure { log("feed failed ${it.javaClass.simpleName}: ${it.message}") }
    }

    /** 离开桌面：停掉、清空、销毁。WebView 不销毁会一直占着一份渲染进程和一份显存。 */
    @Deprecated("改用 holder 的延迟释放：组合销毁时不必 destroy，回来还能秒开")
    fun release(view: WebView, reason: String = "dispose") {
        log("webview destroyed pid=${android.os.Process.myPid()} reason=$reason")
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

    /** 手动检查后的一句话结果（已是最新）；null 表示没有可显示的。 */
    var notice by mutableStateOf<String?>(null)
        private set

    /**
     * 清单里那条 `pond` 的版本号；没读到过就是 null。 */
    private var version by mutableStateOf<String?>(null)

    /** 本地 `.ok` 里记的素材版本；null 表示本地没有可用的素材。 */
    private var localVersion: String? = null
        private set

    /** 设置页显示用：本地素材版本。 */
    val currentVersion: String? get() = localVersion

    /** 设置页显示用：清单里的最新版本；还没查到过就是 null。 */
    val latestVersion: String? get() = version

    /**
     * 手动「检查更新」：先丢掉清单的进程内缓存，再去比对在线版本。
     * 不清缓存的话，点一次读到的还是启动时那份旧清单，看着像没反应。
     */
    fun forceCheck(context: Context) {
        if (busy) return
        val app = context.applicationContext
        notice = null
        error = null
        // 立刻给个“正在检查”的进度，点了不能像没按一样。
        progress = 0
        scope.launch {
            Updates.clearPondCache()
            val online = runCatching { Updates.pondPack() }.getOrNull()
            withContext(Dispatchers.Main) {
                progress = -1
                when {
                    online == null -> error = "在线清单读不到，检查网络后再试"
                    online.version == (Pond.assetVersion(app) ?: "") -> notice = "已是最新 ${online.version}"
                    else -> start(app)
                }
            }
        }
    }

    val busy: Boolean get() = progress >= 0

    fun refresh(context: Context) {
        localVersion = Pond.assetVersion(context)
        // 本地有素材就算能看（旧的也能画，只是底图可能对不上）；重下载在后台另外进行。
        ready = localVersion != null && Pond.entry(context, null) != null
        if (ready) error = null
    }

    /**
     * 装好之后在后台预下载一次；已经有素材、正在下、或者没网时什么都不做。
     *
     * 素材换版本时得重下：清单里的版本号跟本地 `.ok` 记的不一样，说明本地这份是旧的
     * （比如底图从 4K PNG 换成 1920 JPEG），页面会去找新文件而找不到，池塘就没底图。
     * 所以这里先取清单的版本号，比对不上就重下一份；下载期间旧素材继续用，不白屏。
     */
    fun prefetch(context: Context) {
        if (busy) return
        val app = context.applicationContext
        refresh(app)
        // 清单读不到就别乱动：本地那份先留着用，别把能看的池子弄没了。
        val online = runCatching { Updates.pondPack()?.version }.getOrNull()
        if (online == null) return
        if (online == localVersion) return
        Pond.log("assets version $localVersion -> $online; downloading")
        version = online
        start(app)
    }

    fun start(context: Context) {
        if (busy) return
        val app = context.applicationContext
        error = null
        notice = null
        progress = 0
        scope.launch {
            val message = runCatching { install(app) }.exceptionOrNull()?.let { why ->
                Pond.log("download failed: ${why.javaClass.simpleName}: ${why.message}")
                why.message ?: why.javaClass.simpleName
            }
            withContext(Dispatchers.Main) {
                progress = -1
                refresh(app)
                // 素材换了新版本：目录整个换掉了，在跑的池塘得重新加载一次才认得新底图。
                if (message == null) Pond.onAssetsReplaced(localVersion ?: "")
                error = message
            }
        }
    }

    private fun install(context: Context) {
        val pack = Updates.pondPack() ?: throw IOException("在线清单里没有池塘素材")
        version = pack.version
        // 本地已经是这个版本就不用下了。这里只读 `.ok` 标记，别调 Pond.entry：
        // 它会顺手把兼容层覆盖进素材目录，新包还没下来之前覆盖了也没用。
        val marked = runCatching { File(Pond.dir(context), ".ok").readText().trim() }.getOrNull()
        if (marked == pack.version) {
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
        // 先确认装得下：解压出来比压缩包大得多（9MB 的包铺开是几十 MB），
        // 电视的存储本来就紧，写到一半才失败会留下一个半成品目录。
        requireSpace(dest.parentFile ?: dest, estimateUnzipped(zip))
        staging.deleteRecursively()
        staging.mkdirs()
        // 先数一遍条目总数：原来是「每 8 个文件 +1%」，几百个文件一会儿就冲到 99%，
        // 进度条等于没有。知道总数才能按比例走。
        val total = runCatching { java.util.zip.ZipFile(zip).use { it.size() } }.getOrDefault(0)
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
                    // 80% 到 99% 这段留给解压，按已处理条目占的比例走。
                    if (total > 0) progress = (80 + (entries * 19 / total)).coerceIn(80, 99)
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

    /** 压缩包里所有条目解开后的总字节数（读中央目录，不真解压）。 */
    private fun estimateUnzipped(zip: File): Long = runCatching {
        java.util.zip.ZipFile(zip).use { zf ->
            zf.entries().asSequence().sumOf { it.size.coerceAtLeast(0L) }
        }
    }.getOrDefault(0L)

    /** 目标盘的剩余空间够不够；不够就直接报错，别写到一半把旧素材也弄没了。 */
    private fun requireSpace(dir: File, need: Long) {
        if (need <= 0L) return
        val stat = android.os.StatFs(dir.absolutePath)
        val free = stat.availableBlocksLong * stat.blockSizeLong
        // 留 20MB 余量给解压过程中的临时开销。
        if (free < need + 20L * 1024 * 1024) {
            throw IOException("存储空间不够：需要约 ${(need / 1024 / 1024)}MB，只剩 ${(free / 1024 / 1024)}MB")
        }
    }
}

/**
 * 背景层。`active` 为 false 时不参与组合：WebView 不建、不加载、不占显存；素材没下好也不建。
 * 放在 HomeScreen 的背景层里，位于壁纸之上、图标与浮层之下。
 *
 * 这个 WebView 一旦建成就一直留着：离开桌面、进屏保、别的应用抢到前台，都不销毁它
 * （销毁了，回来就得从头加载那十几秒，池里的鱼也跟着重来一遍）。看不见的时候只是让页面
 * 停下画（`running`），回来接着游。
 */
@Composable
fun PondBackdrop(active: Boolean, running: Boolean = true) {
    if (!active) return
    // 熔断后本次进程不再开池塘：桌面层和屏保层共用这个入口，一处拦住两边都生效。
    if (Pond.broken) return
    val context = LocalContext.current
    // 户主在「锦鲤池塘」设置里改的东西：读的全是 Compose 状态，改一项就重推一次，不用重开页面。
    val config = pondConfigNow()
    val page = remember { Pond.entry(context, null) }
    if (page == null) return
    val loaded = remember { mutableStateOf(false) }
    // 进程级的那口池塘：桌面层和屏保层共用同一个实例。
    // 组合被销毁时只是摘下来，不 destroy —— 回来是原来那口页面接着游，不用重新加载那十几秒。
    val view = remember {
        val existing = Pond.holder.acquire()
        if (existing != null) {
            // 复用之前那口：页面还活着，不用 loadUrl（loadUrl 会重新加载，等于白等十几秒）。
            // 页面早就加载完了，所以 loaded 直接置 true —— 否则设置不会往下推。
            Pond.log("webview reused pid=${android.os.Process.myPid()}")
            loaded.value = true
            existing
        } else {
            WebView(context).also {
                Pond.tune(it)
                it.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView, url: String) {
                        // 比较只看 mode：URL 里还带了季节，季节变了不该让 onPageFinished 被判成别的页面。
                        if (Uri.parse(url).getQueryParameter("mode") != "wallpaper") return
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
                Pond.holder.register(it)
            }
        }
    }
    // 兼容层铺好之后再加载页面：它要往素材目录写 9 个 ES5 脚本并改 index.html，
    // 放在主线程会把启动卡一下。loadUrl 放在这里（而不是 DisposableEffect）就是为了等它。
    LaunchedEffect(view, page) {
        if (Pond.holder.view !== view || Pond.holder.loadedOnce) return@LaunchedEffect
        // 埋点：谁建了这个 WebView、加载了几次。下次再遇到"偶发重新加载"，
        // 日志里能直接看出是 Activity 重建、素材换版，还是我们主动又 load 了一次。
        if (!Pond.shimReady(context)) {
            withContext(Dispatchers.IO) { Pond.ensureShim(context) }
        }
        Pond.log("webview created pid=${android.os.Process.myPid()} load=1")
        Pond.holder.loadedOnce = true
        view.loadUrl(Pond.page(page))
    }
    DisposableEffect(view) {
        onDispose { Pond.holder.release("compose disposed") }
    }
    // 素材换了新版本：目录整个换掉了，在跑的页面手里还是旧文件，重新加载一次。
    LaunchedEffect(view, Pond.assetStamp) {
        if (Pond.assetStamp.isEmpty()) return@LaunchedEffect
        loaded.value = false
        Pond.log("assets replaced (${Pond.assetStamp}); reloading")
        Pond.log("webview reload reason=assets")
        view.loadUrl(Pond.page(page))
    }
    // 页面一解析完就把设置推过去，别等首帧：画质（省电档按 dpr=1 画）从第一帧就是按对的大小，
    // 不用先按屏幕原生密度画一遍再换一次。
    //
    // 但 onPageFinished 不等于页面脚本跑完：老电视上 __pondReady 会晚好几秒，那会儿推过去
    // 会被页面原样退回。所以没应用成功就重试，别把用户设的季节/天气/鱼数/亮度丢掉。
    LaunchedEffect(view, loaded.value, config) {
        if (!loaded.value) return@LaunchedEffect
        for (attempt in 1..6) {
            if (Pond.apply(view, config)) return@LaunchedEffect
            Pond.log("config not applied yet (attempt $attempt); retrying")
            delay(400L)
        }
        Pond.log("config gave up after retries; page keeps its own defaults")
    }
    // 首帧之后确认它真的画出来了：能看、画布有像素、渲染器就绪（打印出来便于排查）。
    LaunchedEffect(view, loaded.value) {
        if (!loaded.value) return@LaunchedEffect
        if (!Pond.prepare(view)) {
            // JS 30 秒没回：这台设备跑不动池塘，继续留着会把主线程拖死（老盒子实测整机卡死）。
            // 提示 + 切回壁纸 + 熔断，后面三件事都在主线程，这个 LaunchedEffect 本身就在主线程。
            Pond.markBroken("first frame timeout")
            android.widget.Toast.makeText(
                context, app.orchard.tv.R.string.pond_unavailable, android.widget.Toast.LENGTH_LONG
            ).show()
            Wallpapers.choosePond(false)
            // 给重组一帧的时间把 AndroidView 摘掉，再销毁那只已经不响应的 WebView。
            // 用 Handler 而不是 delay：broken 置位 + choosePond 会让这个 composable 重组退出，
            // LaunchedEffect 在 delay 处就被取消了，销毁根本执行不到。
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                Pond.destroyForGood("first frame timeout")
            }, 300L)
        }
    }
    // 看不见的时候让页面停下画：省电，回来接着画，不重载。
    //
    // 两个原因会让它停：这一层不需要它（running，比如屏保盖住了），或者整个 Activity
    // 退到了后台。后者不能只靠重组：Activity 退到后台后 Compose 的 Recomposer 跟着停摆
    // （生命周期降到 CREATED），重组不执行，running 变了也发不出去，页面会在后台一直画
    // （费电还发热）。所以后台这一路直接听生命周期，不经过重组。
    val runningNow = rememberUpdatedState(running)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // 初始值从生命周期读：万一这一层是在 Activity 已经暂停之后才组出来的（比如屏保
    // 自己的那口池塘），不能当成还在前台。
    val inForeground = remember {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val applyPause: () -> Unit = {
        Pond.setPaused(view, !runningNow.value || !inForeground.value)
    }
    LaunchedEffect(view, loaded.value, running) {
        if (!loaded.value) return@LaunchedEffect
        applyPause()
    }
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                // 进后台：页面停下画，但 WebView 不销毁（回来不用重新加载那十几秒）。
                Lifecycle.Event.ON_PAUSE -> {
                    inForeground.value = false
                    applyPause()
                }
                // 回前台：接着画。
                Lifecycle.Event.ON_RESUME -> {
                    inForeground.value = true
                    applyPause()
                }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Box(Modifier.fillMaxSize()) {
        // 首帧：WebView 从创建到真的画出页面有 0.2–0.3 秒，这段时间它是透明的，
        // 透出来的是桌面壁纸（看着像“池塘变成了一张橙红渐变”）。
        // 这里先盖一张素材里的静态底图，页面出画之后再淡出。
        var pageReady by remember { mutableStateOf(false) }
        LaunchedEffect(loaded.value) {
            if (loaded.value) {
                delay(320)
                pageReady = true
            }
        }
        val stillAlpha by animateFloatAsState(
            targetValue = if (pageReady) 0f else 1f,
            animationSpec = tween(240),
            label = "pond-still",
        )
        // 按当前季节取首帧底图：素材里有 spring/summer/autumn/winter 四张，
        // 固定用春天的图会在秋天闪一下绿池再切红叶。
        val still = remember(config.seasonKey) {
            val name = when (config.seasonKey) {
                "summer" -> "pond-summer-runtime.jpg"
                "autumn" -> "pond-autumn-runtime.jpg"
                "winter" -> "pond-winter-runtime.jpg"
                else -> "pond-runtime.jpg"
            }
            File(Pond.dir(context), "assets/$name").takeIf { it.isFile }
                ?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
        }
        if (still != null && stillAlpha > 0.01f) {
            Image(
                bitmap = still.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = stillAlpha },
            )
        }
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    }
}

/**
 * 池塘里虫子的出场规则。
 *
 * 池塘里的小精灵**没有开关**：出场完全由环境决定。这套规则在两处用同一份：
 *
 *  1. 这里（Android 侧）算出「此刻到底有没有蝴蝶」；
 *  2. 页面里（`scene.js` 的 butterflyWeather / dragonflyWeather / fireflyWeather）
 *     再用同样的条件算一遍，防止页面自己那套逻辑把虫子放出来。
 *
 * 规则（跟现实里的虫子对得上）：
 *
 *  - **季节定种类**：春有蝴蝶蜻蜓、夏最盛、秋只剩一种、冬一只没有（见 `SEASONAL_INSECTS`）；
 *  - **雨雪天躲起来**：下雨下雪，晴和多云才飞得起来；
 *  - **白天蝴蝶蜻蜓，夜里萤火虫**（跟着「月下观鱼」走）。
 *
 * 螃蟹只看它自己的开关（住水下，不看天气）。乌龟没有开关：冬天冬眠、其它季节都在。
 */
internal object PondInsects {
    /** 雨雪天虫子躲起来了；晴、多云才飞得起来。 */
    fun canFly(weather: String): Boolean = weather == "sunny" || weather == "cloudy"

    /** 冬天太冷，池塘里没有虫。 */
    fun inSeason(season: String): Boolean = season != "winter"

    /** 蝴蝶和蜻蜓：白天 + 晴/多云 + 非冬天。 */
    fun butterflies(season: String, weather: String, night: Boolean): Boolean =
        !night && canFly(weather) && inSeason(season)

    /** 萤火虫：夜里 + 晴/多云 + 非冬天（由「月下观鱼」决定有没有夜晚）。 */
    fun fireflies(season: String, weather: String, night: Boolean): Boolean =
        night && canFly(weather) && inSeason(season)

    /** 乌龟：冬天冬眠钻泥，其它季节都在水面慢悠悠。 */
    fun turtle(season: String): Boolean = inSeason(season)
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
    val crab: Boolean = true,
    /** 乌龟的**有效**状态：非冬天才出来，冬天冬眠（见 [PondInsects]）。 */
    val turtle: Boolean = false,
    /** 蝴蝶、蜻蜓的**有效**状态：白天 + 晴/多云 + 非冬天（见 [PondInsects]）。 */
    val butterfly: Boolean = false,
    /** 萤火虫的**有效**状态：夜里 + 晴/多云 + 非冬天（见 [PondInsects]）。 */
    val firefly: Boolean = false,
    val sound: Boolean = false,
    /** 雨量/雪量 0..1，跟页面 `rainAmount` 同一个口径。 */
    val rainAmount: Double = 0.5,
    val snowAmount: Double = 0.5,
    /** 音量三项：总音量 / 池水声 / 四季环境音，0..1。 */
    val volume: Double = 0.45,
    val waterVol: Double = 0.2,
    val weatherVol: Double = 0.8,
    /** 画面亮度百分比（80~140，见 [AerialSettings.pondBrightness]）。 */
    val brightness: Int = AerialSettings.POND_BRIGHTNESS_DEFAULT,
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
        // 省电档（30 帧）就让页面按 dpr=1 画，像素少一半，电视上从第一帧就是流畅的。
        // 不然页面先按屏幕原生密度画（1920×1080），要二十几秒才自己降到低精度，
        // 那段只有 9 fps（TCL TC8000 实测，2026-12-01：level 0 报 0 fps，降到 level 1 才是 27 fps）。
        .put("quality", if (eco) "eco" else "high")
        // 独立画面精细度（720p/1080p）：只改渲染像素数，不改 quality 的 30/60 帧率。
        .put("resolution", app.orchard.tv.settings.AerialSettings.pondResolution)
        .put("night", night)
        // 螃蟹开关；乌龟没有开关，环境算出来的（冬天冬眠）。
        .put("turtles", turtle)
        .put("crabs", crab)
        // 蝴蝶、蜻蜓：环境算出来的有效状态（白天 + 晴/多云 + 非冬天）。
        .put("butterflies", butterfly)
        // 萤火虫：单独一个通道，跟着「月下观鱼」走，白天不飞。
        .put("fireflies", firefly)
        // 壁纸上不要鱼名和气泡对话，也不要自动投喂。
        .put("names", false)
        .put("chat", false)
        .put("feedMode", false)
        // 天气由我们这边（Android 侧）取回来再推，页面自己联网只会在电视上一直失败。
        .put("autoWeather", false)
        .put("soundOn", sound)
        .put("rainAmount", rainAmount)
        .put("snowAmount", snowAmount)
        // 音量三项。
        .put("volume", volume)
        .put("waterVol", waterVol)
        .put("weatherVol", weatherVol)
        // 必须带上这个版本号：页面 audio.js 里只要 soundscapeVersion 不是 2，
        // 每次收到设置就把池水声砸回 0.2、环境音砸回 0.8 —— 听起来就是"声音变了"。
        .put("soundscapeVersion", 2)
}

/** 新长出来的鱼用的中文名，页面 `createFish` 自带 24 个，这里只给手工补鱼的情况兜底。 */
private val POND_NAMES = arrayOf(
    "锦时", "小满", "丹朱", "墨羽", "金鳞", "清和",
    "白露", "夏至", "秋分", "霜降", "雪见", "月白",
)

/**
 * 池塘的天气跟着**桌面那套**走。
 *
 * 原来这里自己有一套（PondSky）：用 ipapi.co / ipinfo.io 猜城市，再自己请求 open-meteo，
 * 自己算季节和昼夜。问题有三：
 *  1. 桌面早就换用 ipip（`Weather.kt` 注释里写着：ipinfo.io 把这个网络定位到了嘉兴，差 300 公里），
 *     池塘却还在用 ipinfo 一家，城市大概率对不上；
 *  2. 两边各请求一次 open-meteo，电视上多一次联网；
 *  3. 池塘这套算出来的季节是"按月份"，12 月就是冬天 —— 用户手选了秋天也被它盖掉。
 *
 * 现在只留一个薄壳：从桌面的 [app.orchard.tv.weather.Weather] 读当前天气，翻译成页面认的
 * 晴/多云/雨/雪。季节永远由用户手选，不跟月份走。
 */
internal object PondSky {
    /** 桌面的天气种类 → 页面认的四档。 */
    fun kindOf(kind: app.orchard.tv.weather.WeatherKind): String = when (kind) {
        app.orchard.tv.weather.WeatherKind.Clear,
        app.orchard.tv.weather.WeatherKind.PartlyCloudy -> "sunny"
        app.orchard.tv.weather.WeatherKind.Cloudy,
        app.orchard.tv.weather.WeatherKind.Fog -> "cloudy"
        app.orchard.tv.weather.WeatherKind.Rain,
        app.orchard.tv.weather.WeatherKind.Thunder -> "rain"
        app.orchard.tv.weather.WeatherKind.Snow -> "snow"
    }

    /** 桌面当前天气；桌面还没取到就是 null，这时用用户手选的那套。 */
    fun now(): app.orchard.tv.weather.WeatherNow? = app.orchard.tv.weather.Weather.now

    /** 桌面天气对应的池塘天气档；桌面没数据时返回 null（该用手选的）。 */
    fun weather(): String? = now()?.let { kindOf(it.kind) }

    /** 桌面现在是夜里吗；桌面没数据时返回 null。 */
    fun night(): Boolean? = now()?.let { !it.day }
}

/** 当前设置生成一份配置；只在组合里调用（读的是 Compose 状态）。 */
@Composable
internal fun pondConfigNow(): PondConfig {
    // 季节：手动选的照用；只有用户显式选了「跟随」，才按当前月份算。
    // 月份推季节本身是对的，要分开的是「手动」和「自动」——手动选了秋天就不该被改成冬天。
    //
    // 天气和昼夜：开着「跟随桌面天气」就用桌面的，桌面还没取到天气就退回手选的。
    //
    // 注意：桌面的天气必须**无条件**读一次。写成 `if (跟随) PondSky.now()` 的话，
    // 开关关着的时候这个 Compose 状态就没被订阅，桌面天气更新了桌面也不会重推，
    // 以后再打开开关还得等下一次重组才生效。
    val desktop = PondSky.now()
    val follow = AerialSettings.pondFollowWeather && desktop != null
    val season = AerialSettings.effectiveSeasonKey()
    val weather = if (follow) PondSky.kindOf(desktop!!.kind) else AerialSettings.pondWeatherKey
    val night = if (follow) !desktop!!.day else AerialSettings.pondNight
    return PondConfig(
        fish = AerialSettings.pondFish,
        speedKey = AerialSettings.pondSpeedKey,
        seasonKey = season,
        weatherKey = weather,
        night = night,
        eco = AerialSettings.pondEcoFps,
        crab = AerialSettings.pondCrab,
        // 乌龟：没有开关，冬天冬眠、其它季节都在。
        turtle = PondInsects.turtle(season),
        // 蝴蝶、蜻蜓：没有开关了，出场只看环境（白天 + 晴/多云 + 非冬天）。
        butterfly = PondInsects.butterflies(season, weather, night),
        // 萤火虫：夜里才有，跟着「月下观鱼」走。
        firefly = PondInsects.fireflies(season, weather, night),
        sound = AerialSettings.pondSound,
        // 桌面天气没有降水强度这个量，按档位给：雨/雪给足，晴天给一点意思。
        rainAmount = if (follow && (desktop!!.kind == app.orchard.tv.weather.WeatherKind.Rain ||
            desktop!!.kind == app.orchard.tv.weather.WeatherKind.Thunder)) 0.75 else 0.35,
        snowAmount = if (desktop?.kind == app.orchard.tv.weather.WeatherKind.Snow) 0.75 else 0.35,
        volume = AerialSettings.pondVolume.toDouble(),
        waterVol = AerialSettings.pondWaterVol.toDouble(),
        weatherVol = AerialSettings.pondWeatherVol.toDouble(),
        brightness = AerialSettings.pondBrightness,
    )
}

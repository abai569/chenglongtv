package app.orchard.tv.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.core.content.getSystemService
import app.orchard.tv.apps.AppCatalog
import app.orchard.tv.apps.CustomIcons
import app.orchard.tv.apps.IconPacks
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.apps.TileArtFactory
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.system.Diagnostics
import app.orchard.tv.system.currentNetwork
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.weather.Weather
import androidx.core.graphics.createBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder
import java.net.Inet4Address
import java.net.InetAddress

/**
 * The page a phone opens after scanning the TV's QR code: choose a wallpaper and the screensaver,
 * send photos, give an app's tile a picture of one's own, and name the weather's city. Choosing
 * pictures or typing a place with a remote is slow; with a phone it is not.
 *
 * It listens all the time, from the moment Home starts: the page is how the TV is set up, and
 * opening a panel first was a step too many. The address is the TV's IP and the port, nothing
 * more; when 8790 is taken on the TV the next free port is used (PhoneServer.port). A token in
 * the path changed the address under the owner's phone on every install, so there is none.
 */
class PhoneServer private constructor(private val context: Context, port: Int) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        val path = session.uri.ifEmpty { "/" }
        return runCatching {
            when {
                path == "/" -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page())
                path == "/api/state" -> json(state())
                path == "/api/diagnostics" -> text(Response.Status.OK, Diagnostics.report(context))
                path.startsWith("/thumb/") -> thumb(path.removePrefix("/thumb/"))
                session.method == Method.POST && path == "/api/wallpaper" -> {
                    val id = form(session)["id"].orEmpty()
                    onMain { Wallpapers.select(id) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/screensaver" -> {
                    val mode = ScreensaverMode.of(form(session)["mode"])
                    onMain { Wallpapers.chooseScreensaver(mode) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/focus" -> {
                    val style = FocusStyle.of(form(session)["style"])
                    onMain { AerialSettings.chooseFocusStyle(style) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/delete" -> {
                    val id = form(session)["id"].orEmpty()
                    onMain { Wallpapers.deletePhoto(id) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/upload" -> upload(session)
                session.method == Method.POST && path == "/api/daily/favorite" -> favourite(session)
                session.method == Method.POST && path == "/api/videos/upload" -> video(session)
                session.method == Method.POST && path == "/api/videos/delete" -> {
                    val removed = ScreensaverVideos.delete(context, form(session)["id"].orEmpty())
                    if (removed) onMain { Wallpapers.refreshList() }
                    json(state().put("removed", removed))
                }
                session.method == Method.POST && path == "/api/files/upload" -> transfer(session)
                session.method == Method.POST && path == "/api/files/delete" -> {
                    val removed = Transfers.find(context, form(session)["name"].orEmpty())?.let { Transfers.delete(context, it) } ?: false
                    json(state().put("removed", removed))
                }
                session.method == Method.POST && path == "/api/files/open" -> {
                    val item = Transfers.find(context, form(session)["name"].orEmpty())
                    val opened = item != null && if (Transfers.isApk(item.name)) Transfers.install(context, item) else Transfers.open(context, item)
                    json(state().put("opened", opened))
                }
                path.startsWith("/tile/") -> tile(java.net.URLDecoder.decode(path.removePrefix("/tile/"), "UTF-8"))
                session.method == Method.POST && path == "/api/icon" -> icon(session)
                session.method == Method.POST && path == "/api/source/name" -> {
                    val f = form(session)
                    val source = AppCatalog.pinnedSources.firstOrNull { it.key == f["app"] }?.source
                    // On the main thread before answering, so the state sent back has the new name.
                    if (source != null) runBlocking(Dispatchers.Main) { SourceLooks.rename(source.id, f["name"]) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/folder/name" -> {
                    val f = form(session)
                    val id = f["id"].orEmpty()
                    val name = f["name"].orEmpty().trim().take(FOLDER_NAME_MAX)
                    val rename = AppCatalog.renameFolder
                    val known = AppCatalog.folders.any { it.folder?.id == id }
                    // On the main thread before answering, so the state sent back has the new name.
                    if (known && name.isNotEmpty() && rename != null) runBlocking(Dispatchers.Main) { rename(id, name) }
                    json(state().put("saved", known && name.isNotEmpty() && rename != null))
                }
                session.method == Method.POST && path == "/api/icon/reset" -> {
                    val pkg = form(session)["app"].orEmpty()
                    if (installed(pkg)) { CustomIcons.clear(pkg); onMain { CustomIcons.changed() } }
                    json(state())
                }
                session.method == Method.POST && path == "/api/packs/upload" -> packUpload(session)
                session.method == Method.POST && path == "/api/packs/choose" -> {
                    IconPacks.choose(context, form(session)["id"].orEmpty().ifBlank { null })
                    onMain { CustomIcons.changed() }
                    json(state())
                }
                session.method == Method.POST && path == "/api/packs/delete" -> {
                    val gone = IconPacks.remove(context, form(session)["id"].orEmpty())
                    json(state().put("removed", gone))
                }
                path.startsWith("/pack/") -> packThumb(path.removePrefix("/pack/"))
                session.method == Method.POST && path == "/api/weather/city" -> {
                    val name = form(session)["name"].orEmpty()
                    val found = name.isNotBlank() && runBlocking(Dispatchers.Main) { Weather.choose(name) }
                    json(state().put("found", found))
                }
                session.method == Method.POST && path == "/api/plate/opacity" -> {
                    form(session)["pct"]?.toIntOrNull()?.let { AerialSettings.choosePlateOpacity(it) }
                    json(state())
                }                session.method == Method.POST && path == "/api/greetings" -> {
                    val arr = runCatching { JSONArray(form(session)["texts"].orEmpty()) }.getOrNull()
                    if (arr != null) {
                        val texts = ArrayList<String>()
                        for (i in 0 until arr.length()) texts.add(arr.optString(i, ""))
                        AerialSettings.saveGreetings(texts)
                    }
                    json(state())
                }
                session.method == Method.POST && path == "/api/greeting/show" -> {
                    AerialSettings.chooseShowGreeting(form(session)["on"].orEmpty() == "1")
                    json(state())
                }                session.method == Method.POST && path == "/api/weather/auto" -> {
                    onMain { Weather.useNetworkLocation() }
                    json(state())
                }
                else -> text(Response.Status.NOT_FOUND, "Not found")
            }
        }.getOrElse {
            Log.w(TAG, "request failed", it)
            text(Response.Status.INTERNAL_ERROR, "error")
        }
    }

    private fun page(): String = context.assets.open("web/index.html").bufferedReader().use { it.readText() }
        .replace("{{DEVICE}}", Build.MODEL.replace("_", " "))

    private fun state(): JSONObject {
        val list = JSONArray()
        val selected = Wallpapers.selectedId
        Wallpapers.items.forEach { w ->
            list.put(
                JSONObject().put("id", w.id).put("kind", w.kind.name.lowercase())
                    .put("title", w.title).put("caption", w.caption ?: "")
                    .put("favorite", Wallpapers.isFavourite(w.id)),
            )
        }
        return JSONObject()
            .put("selected", selected)
            .put("latestDaily", Wallpapers.LATEST_DAILY)
            .put("rotatePhotos", Wallpapers.ROTATE_PHOTOS)
            .put("screensaver", Wallpapers.screensaver.key)
            .put("screensaverFollows", Wallpapers.screensaverFollows)
            .put("videos", JSONArray().apply {
                ScreensaverVideos.all(context).forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
            })
            .put("files", filesJson())
            .put("pack", IconPacks.active.orEmpty())
            .put("packs", JSONArray().apply {
                IconPacks.all().forEach { p ->
                    put(JSONObject().put("id", p.id).put("name", p.name).put("author", p.author).put("count", p.count))
                }
            })
            .put("focusStyle", AerialSettings.focusStyle.key)
            .put("wallpapers", list)
            .put("apps", JSONArray().apply {
                // Pinned inputs first: they can also be named here.
                (AppCatalog.pinnedSources + AppCatalog.loaded.sortedBy { it.label }).forEach { a ->
                    // The stamp makes the phone fetch the tile again once its picture changes.
                    // An input's label as Home will show it once it has arranged the new look.
                    val label = a.source?.let { src ->
                        SourceLooks.of(src.id)?.let { it.name ?: it.device?.let { d -> context.getString(d.label) } } ?: src.label
                    } ?: a.label
                    put(JSONObject().put("key", a.key).put("label", label).put("custom", CustomIcons.has(a.key)).put("stamp", CustomIcons.stamp(a.key))
                        .apply { a.source?.let { put("source", true).put("port", it.label).put("name", SourceLooks.of(it.id)?.name ?: "").put("look", SourceLooks.of(it.id).hashCode()) } })
                }
            })
            .put("folders", JSONArray().apply {
                AppCatalog.folders.forEach { e ->
                    val f = e.folder ?: return@forEach
                    put(JSONObject().put("id", f.id).put("key", e.key).put("name", f.name).put("count", f.apps.size).put("stamp", e.art.hashCode()))
                }
            })
            .put("weather", JSONObject().apply {
                put("place", Weather.place ?: "")
                put("chosen", Weather.chosen)
                Weather.now?.let { put("celsius", it.celsius); put("kind", it.kind.name.lowercase()); put("day", it.day) }
            })
            // 问候语：9 句文案 + 开关，在手机页「主屏幕」里编辑。
            .put("greetings", JSONArray().apply { AerialSettings.greetings.forEach { put(it) } })
            .put("greetingShow", AerialSettings.showGreeting)
            // 底板透明度 0..100（0 = 不显示底板）。
            .put("plateOpacity", AerialSettings.plateOpacity)
    }

    /** An app on the TV or a pinned input: the only tiles a picture may be sent for. */
    private fun installed(pkg: String) =
        (CustomIcons.isValidKey(pkg) && AppCatalog.loaded.any { it.key == pkg }) || AppCatalog.pinnedSources.any { it.key == pkg }

    private fun tile(pkg: String): Response {
        val app = (AppCatalog.pinnedSources + AppCatalog.loaded + AppCatalog.folders).firstOrNull { it.key == pkg } ?: return text(Response.Status.NOT_FOUND, "")
        val bmp = TileArtFactory.flatten(app.art)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bmp.recycle()
        val bytes = out.toByteArray()
        return newFixedLengthResponse(Response.Status.OK, "image/jpeg", ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            addHeader("Cache-Control", "max-age=600")
        }
    }

    private fun icon(session: IHTTPSession): Response {
        if (tooLarge(session)) return text(Response.Status.BAD_REQUEST, "too large")
        val files = HashMap<String, String>()
        session.parseBody(files)
        val pkg = session.parameters["app"]?.firstOrNull().orEmpty()
        if (!installed(pkg)) return text(Response.Status.BAD_REQUEST, "unknown app")
        val f = files.values.map(::File).firstOrNull { it.exists() && it.length() > 0 }
            ?: return text(Response.Status.BAD_REQUEST, "no picture")
        val saved = f.inputStream().use { CustomIcons.save(pkg, it, context.cacheDir) }
        if (saved) onMain { CustomIcons.changed() }
        return json(state().put("saved", saved))
    }

    /** A zip of tile pictures: `<package>.png` plus `pack.json`, see docs/ICON_PACKS.md. */
    private fun packUpload(session: IHTTPSession): Response {
        val length = session.headers["content-length"]?.toLongOrNull() ?: 0L
        if (length <= 0 || length > ICON_PACK_MAX_BYTES) return text(Response.Status.BAD_REQUEST, "too large")
        val files = HashMap<String, String>()
        session.parseBody(files)
        val path = files["pack"] ?: files.values.firstOrNull()
        val file = path?.let(::File)?.takeIf { it.isFile && it.length() > 0 }
            ?: return text(Response.Status.BAD_REQUEST, "no pack")
        val raw = session.parameters["name"]?.firstOrNull().orEmpty()
        val name = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val pack = file.inputStream().use { IconPacks.add(context, it, context.cacheDir, name) }
            ?: return json(state().put("saved", "").put("error", "badpack"))
        return json(state().put("saved", pack.id))
    }

    /** `/pack/<pack id>/<package>.png`: one picture of a pack, for the phone page's preview. */
    private fun packThumb(rest: String): Response {
        val parts = rest.split('/')
        if (parts.size != 2) return text(Response.Status.NOT_FOUND, "")
        val id = IconPacks.slug(parts[0])
        val pkg = parts[1].removeSuffix(".png")
        val bmp = IconPacks.thumbnail(id, pkg) ?: return text(Response.Status.NOT_FOUND, "")
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        val bytes = out.toByteArray()
        return newFixedLengthResponse(Response.Status.OK, "image/png", ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            addHeader("Cache-Control", "max-age=600")
        }
    }

    private fun thumb(id: String): Response {
        val bmp = Wallpapers.thumbnail(java.net.URLDecoder.decode(id, "UTF-8")) ?: return text(Response.Status.NOT_FOUND, "")
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        val bytes = out.toByteArray()
        return newFixedLengthResponse(Response.Status.OK, "image/jpeg", ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            addHeader("Cache-Control", "max-age=600")
        }
    }

    private fun upload(session: IHTTPSession): Response {
        if (tooLarge(session)) return text(Response.Status.BAD_REQUEST, "too large")
        val files = HashMap<String, String>()
        session.parseBody(files)
        var added = 0
        // NanoHTTPD stores each part in a temp file; several photos arrive as photo, photo1, photo2...
        files.values.forEach { path ->
            val f = File(path)
            if (f.exists() && f.length() > 0) {
                val id = f.inputStream().use { input -> runBlocking(Dispatchers.Main) { Wallpapers.addPhoto(input) } }
                if (id != null) added++
            }
        }
        return json(state().put("added", added))
    }

    /** One film per request: a batch never needs twice its total size free on the TV. */
    /**
     * A file from a phone: kept in [Transfers], and installed or opened when the page asked for it.
     *
     * The name comes from a field of its own: NanoHTTPD reads the multipart filename through the
     * request charset, and a phone that sends Chinese in it had the name arrive as "?????" on a
     * VIDAA TV, which no later install or delete could find.
     */
    private fun transfer(session: IHTTPSession): Response {
        val length = session.headers["content-length"]?.toLongOrNull() ?: 0L
        if (length <= 0 || length > Transfers.MAX_BYTES + 1024 * 1024) return text(Response.Status.BAD_REQUEST, "too large")
        val files = HashMap<String, String>()
        session.parseBody(files)
        val path = files["file"] ?: return json(state().put("saved", "").put("error", "nofile"))
        val encodedName = session.parameters["name"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: return json(state().put("saved", "").put("error", "noname"))
        val name = runCatching { URLDecoder.decode(encodedName, "UTF-8") }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return json(state().put("saved", "").put("error", "badname"))
        val auto = session.parameters["auto"]?.firstOrNull() == "1"
        val saved = Transfers.add(context, File(path), name)
            ?: return json(state().put("saved", "").put("error", "save").put("name", name))
        val opened = auto &&
            if (Transfers.isApk(saved.name)) Transfers.install(context, saved) else if (Transfers.isMedia(saved.name)) Transfers.open(context, saved) else false
        return json(state().put("saved", saved.name).put("opened", opened))
    }

    private fun filesJson(): JSONArray = JSONArray().apply {
        Transfers.all(context).forEach { f ->
            put(
                JSONObject().put("name", f.name).put("size", f.size).put("time", f.time)
                    .put("apk", Transfers.isApk(f.name)).put("media", Transfers.isMedia(f.name)),
            )
        }
    }

    /** Keeps or drops one daily photo; the phone page's heart on that card. */
    private fun favourite(session: IHTTPSession): Response {
        val form = form(session)
        val id = form["id"].orEmpty()
        val wp = Wallpapers.items.firstOrNull { it.id == id }
        if (wp == null || wp.kind != app.orchard.tv.wallpaper.WallpaperKind.Daily) {
            return json(state().put("favorite", false))
        }
        onMain { Wallpapers.toggleFavourite(wp) }
        return json(state().put("favorite", Wallpapers.isFavourite(id)))
    }

    private fun video(session: IHTTPSession): Response {
        val length = session.headers["content-length"]?.toLongOrNull() ?: 0L
        // Include room for multipart headers, but do not accept an unbounded chunked body.
        if (length <= 0 || length > ScreensaverVideos.MAX_FILE_BYTES + 1024 * 1024) return text(Response.Status.BAD_REQUEST, "too large")
        val files = HashMap<String, String>()
        session.parseBody(files)
        val path = files["video"] ?: return text(Response.Status.BAD_REQUEST, "no video")
        val name = session.parameters["video"]?.firstOrNull().orEmpty()
        val added = ScreensaverVideos.add(context, File(path), name)
        val saved = added != null
        if (saved) onMain { Wallpapers.refreshList() }
        // converting: the film was bigger than the screen and is being re-encoded down to it.
        return json(state().put("saved", saved).put("converting", added?.converting == true))
    }

    // NanoHTTPD writes the whole body to the cache before we see it; keep a stray or hostile
    // upload from filling the TV's storage (#57).
    private fun tooLarge(session: IHTTPSession): Boolean =
        (session.headers["content-length"]?.toLongOrNull() ?: 0L) > MAX_UPLOAD

    private fun form(session: IHTTPSession): Map<String, String> {
        session.parseBody(HashMap())
        return session.parameters.mapValues { it.value.firstOrNull().orEmpty() }
    }

    private fun onMain(block: () -> Unit) = runBlocking(Dispatchers.Main) { block() }

    private fun json(o: JSONObject) = newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", o.toString())

    private fun text(status: Response.Status, msg: String) = newFixedLengthResponse(status, "text/plain; charset=utf-8", msg)

    companion object {
        // 户主要好记的 8899（原 8790）；被占用时仍按 A 方案往后顺延。
        const val PORT = 8899
        private const val TAG = "AerialPhone"
        /** Enough for a batch of phone photos at full size. */
        private const val MAX_UPLOAD = 200L * 1024 * 1024
        /** As for an input's name: Home's caption has room for about this much. */
        private const val FOLDER_NAME_MAX = 24
        /** A set of finished tile pictures (docs/ICON_PACKS.md): 32 MB is a very large pack. */
        private const val ICON_PACK_MAX_BYTES = 32L * 1024 * 1024

        @Volatile
        private var running: PhoneServer? = null

        /** The port listening now: [PORT], or the next free one when that was taken. */
        @Volatile
        var port: Int = PORT
            private set

        /** How many ports above [PORT] to try before giving up. */
        private const val PORT_TRIES = 10

        /** Starts the server if needed and returns the address to put in the QR code, or null offline. */
        @Synchronized
        /** 屏幕上给户主看的形式：去掉 http:// 和结尾斜杠，只留 IP:端口。 */
        fun display(url: String): String = url.removePrefix("http://").trimEnd('/')

        fun start(context: Context): String? {
            val ip = lanAddress(context) ?: return null
            if (running == null) {
                // A port already taken on this TV (another launcher, a media app): the next one up.
                for (p in PORT until PORT + PORT_TRIES) {
                    val server = PhoneServer(context.applicationContext, p)
                    val bound = runCatching { server.start(SOCKET_READ_TIMEOUT, true) }.isSuccess
                    if (bound) {
                        running = server
                        port = p
                        break
                    }
                    runCatching { server.stop() }
                }
                if (running == null) return null
            }
            return "http://$ip:$port/"
        }

        /** The address for a QR code now: the port in use, and the network as it is at this moment. */
        fun address(context: Context): String? = lanAddress(context)?.let { "http://$it:$port/" }

        @Synchronized
        fun stop() {
            running?.stop()
            running = null
            port = PORT
        }

        /**
         * The address a phone on the same network can reach.
         *
         * `currentNetwork()` is not enough: with a VPN up — Clash is common on these sets — the
         * current network is the tunnel, whose address is `172.19.0.1`, reachable from nowhere but
         * the TV itself. The code below asks every network instead, skips the tunnels, and prefers
         * ethernet over Wi-Fi. A phone page that opened to `172.19.0.1` was reported from a TCL set
         * running Clash (1.2.8).
         */
        fun lanAddress(context: Context): String? {
            val cm = context.getSystemService<ConnectivityManager>() ?: return null
            val ranked = runCatching {
                cm.allNetworks.mapNotNull { n -> cm.getNetworkCapabilities(n)?.let { n to it } }
                    .filterNot { (_, caps) -> caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
                    .sortedByDescending { (_, caps) ->
                        when {
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 3
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 2
                            else -> 1
                        }
                    }
            }.getOrDefault(emptyList())
            for ((network, _) in ranked) {
                val props = cm.getLinkProperties(network) ?: continue
                usable(props.linkAddresses.map { it.address })?.let { return it.hostAddress }
            }
            // Nothing above answered (an old firmware, or a VPN holding every network): read the
            // interfaces directly, skipping the tunnels by name.
            return runCatching {
                java.net.NetworkInterface.getNetworkInterfaces().asSequence()
                    .filter { it.isUp && !it.isLoopback }
                    .filterNot { it.name.startsWith("tun") || it.name.startsWith("ppp") || it.name.startsWith("ipsec") }
                    .sortedBy { if (it.name.startsWith("eth")) 0 else if (it.name.startsWith("wlan")) 1 else 2 }
                    .flatMap { n -> n.inetAddresses.asSequence() }
                    .firstOrNull { it is Inet4Address && usable(listOf(it)) != null }
                    ?.hostAddress
            }.getOrNull()
        }

        /** [addresses] best first: a private IPv4 is the only one a phone here can dial. */
        private fun usable(addresses: List<InetAddress>): InetAddress? = addresses
            .filterIsInstance<Inet4Address>()
            .filterNot { it.isLoopbackAddress }
            .filterNot { it.isLinkLocalAddress }
            .firstOrNull { it.isSiteLocalAddress }

        /** A QR code, dark modules on white, each module [scale] pixels square. */
        fun qr(text: String, scale: Int = 8): Bitmap {
            val matrix = QRCodeWriter().encode(
                text, BarcodeFormat.QR_CODE, 0, 0,
                mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
            )
            val n = matrix.width
            val bmp = createBitmap(n * scale, n * scale)
            for (y in 0 until n) for (x in 0 until n) {
                if (matrix[x, y]) for (dy in 0 until scale) for (dx in 0 until scale) bmp.setPixel(x * scale + dx, y * scale + dy, Color.BLACK)
                else for (dy in 0 until scale) for (dx in 0 until scale) bmp.setPixel(x * scale + dx, y * scale + dy, Color.WHITE)
            }
            return bmp
        }
    }
}

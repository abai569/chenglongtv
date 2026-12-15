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
import app.orchard.tv.apps.FOLDER_KEY_PREFIX
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.apps.AppNames
import app.orchard.tv.apps.CustomIcons
import app.orchard.tv.apps.IconLibrary
import app.orchard.tv.apps.SourceDevice
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.apps.TileArtFactory
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.KidsLock
import app.orchard.tv.settings.Restricted
import app.orchard.tv.settings.RestrictedKind
import app.orchard.tv.settings.RestrictedRules
import app.orchard.tv.guard.HomeGuardService
import app.orchard.tv.guard.KidsWatch
import android.os.SystemClock
import app.orchard.tv.system.DiagLog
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
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.URL
import java.security.SecureRandom

/** Why the local phone-settings QR code could not be prepared. */
sealed interface StartResult {
    data class Ready(val address: String) : StartResult
    data object NoLanAddress : StartResult
    data object ServerUnavailable : StartResult
}

/**
 * The page a phone opens after scanning the TV's QR code: choose a wallpaper and the screensaver,
 * send photos, give an app's tile a picture of one's own, and name the weather's city. Choosing
 * pictures or typing a place with a remote is slow; with a phone it is not.
 *
 * It listens on the local network while Aerial runs (see [listen]), and every address carries a
 * random token shown only on the TV (the QR code and the address under it), so another device on
 * the network cannot use it by guessing. The token stays the same from one start to the next.
 */
class PhoneServer private constructor(private val context: Context, private val token: String) : NanoHTTPD(PORT) {

    override fun serve(session: IHTTPSession): Response {
        // 地址不再带 token：/api/... 直接可用。老书签里带 token 的也继续认。
        val uri = session.uri
        val prefix = "/$token"
        val path = when {
            uri.startsWith(prefix) -> uri.removePrefix(prefix).ifEmpty { "/" }
            else -> uri.ifEmpty { "/" }
        }
        return runCatching {
            // In Kids and Elders mode the page changes nothing without the parental PIN: anyone on
            // the network with the address (a child with a phone) could otherwise undo the mode.
            // The page sends it with each change once it is entered (header X-Aerial-Pin).
            if (session.method == Method.POST && path != "/api/kids/unlock" && (Restricted.active || path.startsWith("/api/kids/")) &&
                path != "/api/kids/start" && path != "/api/log-upload" && !pinOk(session.headers["x-aerial-pin"])
            ) return json(state().put("saved", false).put("kidsLocked", true))
            when {
                path == "/" -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page())
                session.method == Method.POST && path == "/api/kids/unlock" -> {
                    val ok = pinOk(form(session)["pin"])
                    json(state().put("saved", ok).put("pinRight", ok))
                }
                session.method == Method.POST && path == "/api/kids/allow" -> {
                    val minutes = form(session)["minutes"]?.toIntOrNull()
                    onMain { Restricted.allow(minutes?.takeIf { it > 0 }); KidsWatch.poke() }
                    json(state().put("saved", true))
                }
                session.method == Method.POST && path == "/api/kids/config" -> kidsConfig(form(session))
                session.method == Method.POST && path == "/api/kids/leave" -> {
                    onMain { Restricted.suspend(); KidsWatch.poke() }
                    json(state().put("saved", true))
                }
                session.method == Method.POST && path == "/api/kids/start" -> {
                    val can = Restricted.enabled && Restricted.allowed.isNotEmpty()
                    if (can) onMain { Restricted.start(); KidsWatch.poke() }
                    json(state().put("saved", can))
                }
                path == "/api/state" -> json(state())
                path == "/api/diagnostics" -> text(Response.Status.OK, Diagnostics.report(context))
                path == "/api/log-upload" -> {
                    // 手机页在 http:// 下不能直连 https 的日志域名（混合内容会拦），由电视这边转发。
                    val result = runBlocking { app.orchard.tv.system.LogUpload.upload(context) }
                    val ok = result is app.orchard.tv.system.LogUploadResult.Ok
                    json(JSONObject()
                        .put("ok", ok)
                        .put("code", if (ok) (result as app.orchard.tv.system.LogUploadResult.Ok).code else "")
                        .put("reason", if (result is app.orchard.tv.system.LogUploadResult.Fail) result.reason else ""))
                }
                path.startsWith("/thumb/") -> thumb(path.removePrefix("/thumb/"))
                session.method == Method.POST && path == "/api/wallpaper" -> {
                    val id = form(session)["id"].orEmpty()
                    onMain {
                        // 航拍壁纸已整体去掉：手机页传来的航拍 id 一律不认。
                        if (!id.startsWith(AerialLibrary.PREFIX)) Wallpapers.select(id)
                    }
                    json(state())
                }
                // 底板透明度（手机页滑杆）：pct = 不透明度 0..100
                session.method == Method.POST && path == "/api/plate/opacity" -> {
                    // 手机页发的是「透明度」（0~100），内部存不透明度
                    val transparent = form(session)["pct"]?.toIntOrNull()?.coerceIn(0, 100) ?: 0
                    onMain { AerialSettings.choosePlateOpacity(100 - transparent) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/screensaver" -> {
                    val f = form(session)
                    val mode = ScreensaverMode.of(f["mode"])
                    onMain {
                        if (f.containsKey("pick")) {
                            // 手机上明确选了素材：空的是「轮播」（整池），其余是具体那一条。
                            Wallpapers.chooseSaver(mode, f["pick"]?.takeIf { it.isNotBlank() })
                        } else {
                            // 只换了屏保类型：之前选的那一条属于新池就留着，不属于就清掉。
                            Wallpapers.chooseScreensaver(mode)
                        }
                    }
                    json(state())
                }
                session.method == Method.POST && path == "/api/setting" -> {
                    // The few on/off settings the phone page shows, as Personalize does.
                    val f = form(session)
                    val on = f["on"] == "1"
                    val known = when (f["key"]) {
                        "showWeather" -> { onMain { AerialSettings.chooseShowWeather(on) }; true }
                        "screensaverClock" -> { onMain { AerialSettings.chooseScreensaverClock(on) }; true }
                        else -> false
                    }
                    json(state().put("saved", known))
                }
                session.method == Method.POST && path == "/api/focus" -> {
                    val style = FocusStyle.of(form(session)["style"])
                    onMain { AerialSettings.chooseFocusStyle(style) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/delete" -> {
                    val id = form(session)["id"].orEmpty()
                    val wp = Wallpapers.libraryItems().firstOrNull { it.id == id }
                    val removed = when {
                        wp == null -> false
                        wp.kind == WallpaperKind.Photo -> { onMain { Wallpapers.deletePhoto(id) }; true }
                        wp.kind == WallpaperKind.Daily && id != Wallpapers.LATEST_DAILY -> { onMain { Wallpapers.deleteDaily(id) }; true }
                        wp.kind == WallpaperKind.Video && id.startsWith(Wallpapers.VIDEO_PREFIX) -> {
                            val ok = ScreensaverVideos.delete(context, id.removePrefix(Wallpapers.VIDEO_PREFIX))
                            if (ok) onMain { Wallpapers.videosChanged() }
                            ok
                        }
                        wp.kind in setOf(WallpaperKind.Live, WallpaperKind.Builtin, WallpaperKind.Theme, WallpaperKind.Source) -> {
                            onMain { Wallpapers.hideFromLibrary(id) }; true
                        }
                        else -> false
                    }
                    json(state().put("removed", removed))
                }
                session.method == Method.GET && path.startsWith("/download/") -> download(path.removePrefix("/download/"))
                session.method == Method.POST && path == "/api/upload" -> upload(session)
                session.method == Method.POST && (path == "/api/videos/send" || path == "/api/videos/upload") -> video(session)
                session.method == Method.POST && path == "/api/videos/delete" -> {
                    val removed = ScreensaverVideos.delete(context, form(session)["id"].orEmpty())
                    if (removed) onMain { Wallpapers.videosChanged() }
                    json(state().put("removed", removed))
                }
                path.startsWith("/tile/") -> tile(java.net.URLDecoder.decode(path.removePrefix("/tile/"), "UTF-8"), own = session.parameters["art"]?.firstOrNull() == "own")
                path.startsWith("/library/") -> libraryPicture(java.net.URLDecoder.decode(path.removePrefix("/library/"), "UTF-8"))
                session.method == Method.POST && path == "/api/icon" -> icon(session)
                // The apps on this TV whose picture the library has, for borrowing one for another.
                session.method == Method.GET && path == "/api/library" -> {
                    val pics = AppCatalog.loaded
                        .filter { IconLibrary.has(it.key) }
                        .map { a -> JSONObject().put("key", a.key).put("label", AppNames.of(a.key) ?: a.label).put("stamp", IconLibrary.stamp(a.key)) }
                        .sortedBy { it.optString("label") }
                    json(JSONObject().put("pictures", JSONArray().apply { pics.forEach(::put) }))
                }
                session.method == Method.POST && path == "/api/icon/borrow" -> {
                    // An app the library has no picture for draws another app's, by hand: a repack
                    // or a TV build of the same thing. Empty [from] gives its own art back.
                    val f = form(session)
                    val pkg = f["app"].orEmpty()
                    val from = f["from"].orEmpty()
                    val ok = installed(pkg) && (from.isEmpty() || (from != pkg && IconLibrary.has(from)))
                    if (ok) {
                        CustomIcons.clear(pkg)
                        IconLibrary.borrow(pkg, from.takeIf { it.isNotEmpty() })
                        if (from.isNotEmpty()) IconLibrary.choose(pkg, IconLibrary.Pick.Library)
                        runBlocking(Dispatchers.Main) { CustomIcons.changed(); IconLibrary.changed() }
                    }
                    json(state().put("saved", ok))
                }
                session.method == Method.POST && path == "/api/source/name" -> {
                    val f = form(session)
                    val source = AppCatalog.pinnedSources.firstOrNull { it.key == f["app"] }?.source
                    // On the main thread before answering, so the state sent back has the new name.
                    if (source != null) runBlocking(Dispatchers.Main) { SourceLooks.rename(source.id, f["name"]) }
                    json(state())
                }
                session.method == Method.POST && path == "/api/app/name" -> {
                    val f = form(session)
                    val key = f["app"].orEmpty()
                    val source = AppCatalog.pinnedSources.firstOrNull { it.key == key }?.source
                    // On the main thread before answering, so the state sent back has the new name.
                    val saved = when {
                        source != null -> { runBlocking(Dispatchers.Main) { SourceLooks.rename(source.id, f["name"]) }; true }
                        AppCatalog.loaded.any { it.key == key } -> { runBlocking(Dispatchers.Main) { AppNames.rename(key, f["name"]) }; true }
                        else -> false
                    }
                    json(state().put("saved", saved))
                }
                session.method == Method.POST && path == "/api/daily/favorite" -> favourite(session)
                session.method == Method.POST && path == "/api/files/upload" -> transfer(session)
                session.method == Method.POST && path == "/api/files/delete" -> {
                    val removed = Transfers.find(context, form(session)["name"].orEmpty())?.let { Transfers.delete(context, it) } ?: false
                    json(state().put("removed", removed))
                }
                session.method == Method.POST && path == "/api/files/open" -> {
                    val item = Transfers.find(context, form(session)["name"].orEmpty())
                    val opened = item != null && Transfers.install(context, item)
                    json(state().put("opened", opened))
                }
                session.method == Method.POST && path == "/api/layout" -> layout(form(session))
                session.method == Method.POST && path == "/api/source/device" -> {
                    val f = form(session)
                    val source = AppCatalog.pinnedSources.firstOrNull { it.key == f["app"] }?.source
                    // As from the tile's menu: a device names the tile after it, "" goes back to the plain input.
                    if (source != null) runBlocking(Dispatchers.Main) { SourceLooks.chooseDevice(source.id, SourceDevice.of(f["device"])) }
                    json(state().put("saved", source != null))
                }
                session.method == Method.POST && path == "/api/source/pin" -> {
                    val f = form(session)
                    val id = f["id"].orEmpty()
                    val pin = AppCatalog.pinSource
                    val known = AppCatalog.sources.any { it.id == id }
                    if (known && pin != null) runBlocking(Dispatchers.Main) { pin(id, f["pinned"] == "1") }
                    json(state().put("saved", known && pin != null))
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
                session.method == Method.POST && path == "/api/icon/pick" -> {
                    // The library's picture or the app's own art for one app; either replaces a
                    // picture sent from the phone.
                    val f = form(session)
                    val pkg = f["app"].orEmpty()
                    val pick = when (f["pick"]) {
                        "library" -> IconLibrary.Pick.Library
                        "own" -> IconLibrary.Pick.Own
                        else -> null
                    }
                    val ok = installed(pkg) && pick != null && (pick != IconLibrary.Pick.Library || IconLibrary.has(pkg))
                    if (ok) {
                        CustomIcons.clear(pkg)
                        // The library is what every app uses anyway: kept as no pick.
                        IconLibrary.choose(pkg, pick.takeIf { it != IconLibrary.Pick.Library })
                        runBlocking(Dispatchers.Main) { CustomIcons.changed(); IconLibrary.changed() }
                    }
                    json(state().put("saved", ok))
                }
                session.method == Method.POST && path == "/api/icon/reset" -> {
                    val pkg = form(session)["app"].orEmpty()
                    if (installed(pkg)) { CustomIcons.clear(pkg); onMain { CustomIcons.changed() } }
                    json(state())
                }
                session.method == Method.POST && path == "/api/weather/city" -> {
                    val name = form(session)["name"].orEmpty()
                    val found = name.isNotBlank() && runBlocking(Dispatchers.Main) { Weather.choose(name) }
                    json(state().put("found", found))
                }
                session.method == Method.POST && path == "/api/weather/auto" -> {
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
        .replace("{{APP_VERSION}}", app.orchard.tv.BuildConfig.VERSION_NAME.substringBefore('-'))
        .replace("{{DEVICE}}", Build.MODEL.replace("_", " "))

    private fun state(): JSONObject {
        val list = JSONArray()
        val selected = Wallpapers.selectedId
        val favourites = Wallpapers.favouriteItems().map { it.id }
        Wallpapers.libraryItems().forEach { w ->
            list.put(
                JSONObject().put("id", w.id).put("kind", w.kind.name.lowercase())
                    .put("title", w.title).put("caption", w.caption ?: "")
                    .put("favorite", Wallpapers.isFavourite(w.id))
                    .put("favoriteRank", favourites.indexOf(w.id)),
            )
        }
        return JSONObject()
            .put("selected", selected)
            .put("latestDaily", Wallpapers.LATEST_DAILY)
            .put("rotatePhotos", Wallpapers.ROTATE_PHOTOS)
            .put("screensaver", Wallpapers.screensaver.key)
            .put("screensaverFollows", Wallpapers.screensaverFollows)
            // 屏保里选中的那一条素材：null = 整池轮播。手机上也能改。
            .put("saverPick", Wallpapers.saverPick ?: JSONObject.NULL)
            .put("saverPhotos", JSONArray().apply {
                Wallpapers.saverPhotoPool().forEach {
                    put(JSONObject().put("id", it.id).put("title", Wallpapers.saverPhotoName(it)))
                }
            })
            .put("videos", JSONArray().apply {
                ScreensaverVideos.all(context).forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
            })
            .put("videoRoom", ScreensaverVideos.room(context))
            .put("focusStyle", AerialSettings.focusStyle.key)
            .put("plateOpacity", AerialSettings.plateOpacity)
            .put("kids", kidsState())
            .put("showWeather", AerialSettings.showWeather)
            .put("screensaverClock", AerialSettings.screensaverClock)
            .put("files", JSONArray().apply {
                Transfers.all(context).forEach { f ->
                    put(JSONObject().put("name", f.name).put("size", f.size).put("time", f.time).put("apk", Transfers.isApk(f.name)))
                }
            })
            .put("wallpapers", list)
            .put("apps", JSONArray().apply {
                // Pinned inputs first, then apps by the name Home shows. [default] is the name a
                // blank one goes back to; [name] is the one typed on this page, if any.
                val apps = AppCatalog.loaded.map { it to (AppNames.of(it.key) ?: it.label) }.sortedBy { it.second }
                AppCatalog.pinnedSources.forEach { a ->
                    val src = a.source ?: return@forEach
                    // An input's label as Home will show it once it has arranged the new look.
                    val look = SourceLooks.of(src.id)
                    val label = look?.let { it.name ?: it.device?.let { d -> context.getString(d.label) } } ?: src.label
                    // The stamp makes the phone fetch the tile again once its picture changes.
                    put(JSONObject().put("key", a.key).put("label", label).put("default", src.label).put("custom", CustomIcons.has(a.key)).put("stamp", CustomIcons.stamp(a.key))
                        .put("source", true).put("port", src.label).put("name", look?.name ?: "").put("device", look?.device?.key ?: "").put("look", look.hashCode()))
                }
                apps.forEach { (a, label) ->
                    // [icon] is where the tile's picture comes from now; [library] whether the icon
                    // library has one for this app, which the phone can pick instead; [borrow] the
                    // app whose picture this one draws instead of its own, if any.
                    val borrowed = IconLibrary.borrowedFrom(a.key)
                    val icon = when {
                        CustomIcons.has(a.key) -> "custom"
                        borrowed != null -> "borrow"
                        IconLibrary.has(a.key) && IconLibrary.uses(a.key) -> "library"
                        else -> "own"
                    }
                    put(JSONObject().put("key", a.key).put("label", label).put("default", a.label).put("name", AppNames.of(a.key) ?: "")
                        .put("custom", CustomIcons.has(a.key)).put("library", IconLibrary.has(a.key)).put("icon", icon)
                        .put("borrow", borrowed ?: "")
                        .put("stamp", CustomIcons.stamp(a.key) + IconLibrary.stamp(a.key) + icon.hashCode()))
                }
            })
            .put("layout", layoutState())
            .put("devices", JSONArray().apply { SourceDevice.entries.forEach { put(JSONObject().put("key", it.key).put("label", context.getString(it.label))) } })
            .put("inputs", JSONArray().apply {
                // Every input Home knows of, for pinning to Home from the phone.
                AppCatalog.sources.forEach { src ->
                    val look = SourceLooks.of(src.id)
                    put(JSONObject().put("id", src.id).put("port", src.label).put("device", src.deviceName ?: "")
                        .put("name", look?.let { it.name ?: it.device?.let { d -> context.getString(d.label) } } ?: "")
                        .put("pinned", src.id in AerialSettings.pinnedSources))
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
    }

    /** Home in order, each folder's apps and the hidden apps, by the names Home shows. */
    private fun layoutState(): JSONObject {
        fun tile(e: AppEntry) = JSONObject().put("key", e.key).put("label", e.label)
            .put("kind", when { e.folder != null -> "folder"; e.source != null -> "source"; else -> "app" })
            // Folder and input art changes without a picture from the phone (contents, chosen
            // device), an app's with the icon library too.
            .put("stamp", if (e.folder != null || e.source != null) e.art.hashCode().toLong() else CustomIcons.stamp(e.key) + IconLibrary.stamp(e.key))
            .apply { e.folder?.let { put("id", it.id) }; e.source?.let { put("port", it.label) } }
        val folders = JSONObject()
        AppCatalog.folderApps.forEach { (id, apps) -> folders.put(id, JSONArray().apply { apps.forEach { put(tile(it)) } }) }
        // With the parental PIN on, hidden apps stay hidden from here: on the TV, seeing them takes the PIN.
        val locked = AerialSettings.locked
        return JSONObject()
            .put("home", JSONArray().apply { AppCatalog.home.forEach { put(tile(it)) } })
            .put("folders", folders)
            .put("hidden", JSONArray().apply { if (!locked) AppCatalog.hiddenApps.forEach { put(tile(it)) } })
            .put("hiddenCount", AppCatalog.hiddenApps.size)
            .put("columns", AerialSettings.homeColumns)
            .put("locked", locked)
            .put("ready", AppCatalog.layout != null)
    }

    /**
     * One step of arranging Home from the phone: [op] is move, movein, hide, unhide, folder (into
     * [folder], or a new one when it is empty), unfolder or ungroup. Done on the main thread before
     * answering, so the state sent back shows it.
     */
    private fun layout(f: Map<String, String>): Response {
        val ops = AppCatalog.layout ?: return json(state().put("saved", false))
        val key = f["key"].orEmpty()
        val target = f["target"].orEmpty()
        val folder = f["folder"].orEmpty()
        val known = (AppCatalog.home + AppCatalog.folderApps.values.flatten() + AppCatalog.hiddenApps).map { it.key }.toSet()
        val step: (() -> Unit)? = when (f["op"]) {
            "move" -> if (!AerialSettings.desktopLocked && key in known && target in known) ({ ops.move(key, target) }) else null
            "movein" -> if (!AerialSettings.desktopLocked && key in known && target in known) ({ ops.moveInFolder(key, target) }) else null
            "hide" -> if (!AerialSettings.desktopLocked && key in known) ({ ops.hide(key) }) else null
            "unhide" -> if (!AerialSettings.desktopLocked && key in known && !AerialSettings.locked) ({ ops.unhide(key) }) else null
            "folder" -> if (!AerialSettings.desktopLocked && key in known && !key.startsWith(FOLDER_KEY_PREFIX)) ({ ops.toFolder(key, folder.ifEmpty { null }) }) else null
            "unfolder" -> if (!AerialSettings.desktopLocked && key in known) ({ ops.outOfFolder(key) }) else null
            "ungroup" -> if (!AerialSettings.desktopLocked && folder in AppCatalog.folderApps) ({ ops.ungroup(folder) }) else null
            else -> null
        }
        if (step != null) runBlocking(Dispatchers.Main) { step() }
        return json(state().put("saved", step != null))
    }

    /** An app on the TV or a pinned input: the only tiles a picture may be sent for. */
    /** An app, a firmware shortcut such as Xiaomi's children's mode (issue #530), or a pinned input. */
    private fun installed(pkg: String) =
        pkg.isNotEmpty() && (AppCatalog.loaded.any { it.key == pkg } || AppCatalog.pinnedSources.any { it.key == pkg })

    /** The tile as Home shows it; with [own], as the app's own art would draw it. */
    private fun tile(pkg: String, own: Boolean = false): Response {
        val app = (AppCatalog.pinnedSources + AppCatalog.loaded + AppCatalog.folders).firstOrNull { it.key == pkg } ?: return text(Response.Status.NOT_FOUND, "")
        // An upload replies before Home's asynchronous reload has finished. Read the saved picture
        // directly, so the phone cannot cache the old tile under the new upload's versioned URL.
        val custom = if (own) null else CustomIcons.load(pkg)
        val bmp = custom ?: run {
            val art = if (own && app.source == null && app.folder == null) AppCatalog.ownArt(context, app) ?: app.art else app.art
            TileArtFactory.flatten(art)
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bmp.recycle()
        val bytes = out.toByteArray()
        return newFixedLengthResponse(Response.Status.OK, "image/jpeg", ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            addHeader("Cache-Control", "no-store")
        }
    }

    /** The icon library's picture of an app, as downloaded. */
    private fun libraryPicture(pkg: String): Response {
        val f = IconLibrary.file(pkg) ?: return text(Response.Status.NOT_FOUND, "")
        val type = if (f.name.endsWith(".png")) "image/png" else "image/jpeg"
        return newFixedLengthResponse(Response.Status.OK, type, f.inputStream(), f.length()).apply {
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

    private fun download(id: String): Response {
        val key = java.net.URLDecoder.decode(id, "UTF-8")
        val wp = Wallpapers.libraryItems().firstOrNull { it.id == key } ?: return text(Response.Status.NOT_FOUND, "")
        val local = Wallpapers.downloadFile(wp)
        if (local != null) return newFixedLengthResponse(Response.Status.OK, "application/octet-stream", local.inputStream(), local.length()).apply {
            addHeader("Content-Disposition", "attachment; filename=\"${wp.title.replace(Regex("[^A-Za-z0-9._-]"), "_")}.jpg\"")
        }
        if (key.startsWith(AerialLibrary.PREFIX)) {
            val film = Aerials.all(context).firstOrNull { AerialLibrary.PREFIX + it.id == key } ?: return text(Response.Status.NOT_FOUND, "")
            return runCatching {
                val connection = URL(film.url(AerialQuality.Hd)).openConnection().apply {
                    connectTimeout = 8_000; readTimeout = 20_000
                }
                val type = connection.contentType ?: "video/mp4"
                newFixedLengthResponse(Response.Status.OK, type, connection.getInputStream(), connection.contentLength.toLong()).apply {
                    addHeader("Content-Disposition", "attachment; filename=\"${film.label.replace(Regex("[^A-Za-z0-9._-]"), "_")}.mov\"")
                }
            }.getOrElse { text(Response.Status.NOT_FOUND, "") }
        }
        if (key.startsWith(Wallpapers.VIDEO_PREFIX)) {
            val video = ScreensaverVideos.all(context).firstOrNull { Wallpapers.VIDEO_PREFIX + it.id == key }
            val file = video?.file?.takeIf { it.isFile } ?: return text(Response.Status.NOT_FOUND, "")
            return newFixedLengthResponse(Response.Status.OK, "video/mp4", file.inputStream(), file.length()).apply {
                addHeader("Content-Disposition", "attachment; filename=\"${video.name.replace(Regex("[^A-Za-z0-9._-]"), "_")}.mp4\"")
            }
        }
        return text(Response.Status.NOT_FOUND, "")
    }

    private fun thumb(id: String): Response {
        val key = java.net.URLDecoder.decode(id, "UTF-8")
        val bmp = if (key.startsWith(AerialLibrary.PREFIX) && key != Wallpapers.LIVE)
            runBlocking { AerialLibrary.poster(context, key) }
        else Wallpapers.thumbnail(key)
        if (bmp == null) return text(Response.Status.NOT_FOUND, "")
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

    /**
     * One film per request, its bytes as the body and its name in the address. Not through
     * [IHTTPSession.parseBody]: that writes the body to the cache, copies the file part out again and
     * maps the whole body into memory, which a 2 GB film on a 32-bit TV cannot afford (#1164).
     */
    private fun video(session: IHTTPSession): Response {
        // 手机页用 FormData 上传（multipart）：此时要先用 parseBody 把文件落到临时目录，
        // 再交给 ScreensaverVideos 校验；裸体上传（旧路径）仍按流直接收。
        val multipart = session.headers["content-type"]?.contains("multipart/form-data") == true
        val saved = if (multipart) {
            // NanoHTTPD 用 content-type 里的 charset 解 multipart header（含 filename）。
            // fetch 的 FormData 不带 charset，默认按 US-ASCII 解，中文文件名就变一串乱码。
            // 上传前补上 UTF-8，boundary 不动，body 原样。
            val ct = session.headers["content-type"].orEmpty()
            if (!ct.contains("charset=", ignoreCase = true)) {
                session.headers["content-type"] = "$ct; charset=UTF-8"
            }
            val files = HashMap<String, String>()
            runCatching { session.parseBody(files) }
            val tmp = files["video"]
            val shownName = session.parameters["video"]?.firstOrNull().orEmpty()
            val f = tmp?.let { java.io.File(it) }
            if (f != null && f.exists() && f.length() > 0) {
                val ok = ScreensaverVideos.add(context, f, shownName) != null
                f.delete()
                ok
            } else false
        } else {
            val length = session.headers["content-length"]?.toLongOrNull() ?: 0L
            val name = session.parameters["name"]?.firstOrNull().orEmpty()
            ScreensaverVideos.receive(context, session.inputStream, length, name) != null
        }
        if (saved) onMain { Wallpapers.videosChanged() }
        // A refused or broken film leaves unread bytes behind; do not read them as the next request.
        return json(state().put("saved", saved)).apply { if (!saved) closeConnection(true) }
    }

    // NanoHTTPD writes the whole body to the cache before we see it; keep a stray or hostile
    // upload from filling the TV's storage (#57).
    private fun tooLarge(session: IHTTPSession): Boolean =
        (session.headers["content-length"]?.toLongOrNull() ?: 0L) > MAX_UPLOAD

    private fun form(session: IHTTPSession): Map<String, String> {
        session.parseBody(HashMap())
        return session.parameters.mapValues { it.value.firstOrNull().orEmpty() }
    }

    /** 收藏/取消一张每日壁纸（手机页的 ♥）。 */
    private fun favourite(session: IHTTPSession): Response {
        val id = form(session)["id"].orEmpty()
        val wp = Wallpapers.libraryItems().firstOrNull { it.id == id }
        if (wp == null) {
            return json(state().put("favorite", false))
        }
        onMain { Wallpapers.toggleFavourite(wp) }
        return json(state().put("favorite", Wallpapers.isFavourite(id)))
    }

    /**
     * 手机页「文件」上传：存进应用私有目录（不放公开 Download，不需要存储权限），
     * 勾了「传送后自动安装/播放」时立刻交给安装器或播放器。
     */
    private fun transfer(session: IHTTPSession): Response {
        if (tooLarge(session)) return json(state().put("saved", false).put("reason", "too_large"))
        DiagLog.trace("transfer: request, length=${session.headers["content-length"]}")
        return runCatching {
            val files = HashMap<String, String>()
            session.parseBody(files)
            // NanoHTTPD parameters hold the original filename; files holds its temporary path.
            val source = files["file"]
                ?: return json(state().put("saved", false).put("reason", "empty"))
            val file = File(source)
            if (!file.isFile || file.length() == 0L) return json(state().put("saved", false).put("reason", "empty"))
            if (file.length() > Transfers.MAX_BYTES) return json(state().put("saved", false).put("reason", "too_large"))
            val original = session.parameters["file"]?.firstOrNull().orEmpty()
            val encoded = session.parameters["name"]?.firstOrNull().orEmpty()
            // 前端还单独传了 encodeURIComponent 过的名字：multipart 里的中文常被按单字节解成
            // U+FFFD（海信、TCL 的手机页都出现过），这时用它，别把乱码名字装到电视上。
            val decoded = encoded.takeIf { it.isNotBlank() }
                ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            val safeName = (fixName(original).takeIf { it.isNotBlank() && !it.contains('\uFFFD') } ?: decoded ?: "upload")
                .substringAfterLast('/').substringAfterLast('\\').ifBlank { "upload" }
            DiagLog.trace("transfer: received, bytes=${file.length()}, apk=${Transfers.isApk(safeName)}")
            val auto = session.parameters["auto"]?.firstOrNull() == "1"
            // APK 直接交给安装器，不再留一份包（户主要求：传完就装，别让人再去找）。
            if (Transfers.isApk(safeName)) {
                val opened = auto && Transfers.installUpload(context, file, safeName)
                return json(
                    state().put("saved", opened).put("opened", opened)
                        .put("reason", if (auto) (if (opened) "" else "noinstaller") else "noauto"),
                )
            }
            val item = Transfers.add(context, file, safeName)
            if (item == null) return json(state().put("saved", false).put("reason", "full"))
            val opened = auto && Transfers.isMedia(item.name) && Transfers.open(context, item)
            json(state().put("saved", true).put("opened", opened))
        }.getOrElse {
            DiagLog.trace("transfer failed: ${it.javaClass.simpleName}: ${it.message}")
            DiagLog.i("transfer failed: ${it.javaClass.simpleName}: ${it.message}")
            json(state().put("saved", false).put("reason", "error")
                .put("detail", "${it.javaClass.simpleName}: ${it.message.orEmpty()}"))
        }
    }

    /**
     * multipart 的 filename 被按单字节（ISO-8859-1）解出来时，高位字节连成的串再按 UTF-8 解一次。
     * 解不出好结果就原样返回，由调用方退回前端单独传的 name。
     */
    private fun fixName(raw: String): String {
        if (raw.isEmpty()) return raw
        if (raw.any { it.code > 0xFF }) return raw
        if (raw.none { it.code in 0x80..0xFF }) return raw
        val retried = runCatching { String(raw.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) }.getOrNull()
        return if (retried != null && !retried.contains('\uFFFD')) retried else raw
    }

    private fun onMain(block: () -> Unit) = runBlocking(Dispatchers.Main) { block() }

    /**
     * The parental PIN, from the phone. Five wrong in a row and none is taken for a minute, so that
     * the 10 000 four-digit PINs cannot be tried from a phone in a few minutes.
     */
    private fun pinOk(pin: String?): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (pin.isNullOrEmpty() || now < pinRestUntil) return false
        if (AerialSettings.pinMatches(pin, remote = true)) { pinMisses = 0; return true }
        if (++pinMisses >= 5) { pinMisses = 0; pinRestUntil = now + 60_000L }
        return false
    }
    @Volatile private var pinMisses = 0
    @Volatile private var pinRestUntil = 0L

    /** Kids and Elders mode as the page shows it: on or not, the day's time, a lock. */
    private fun kidsState(): JSONObject {
        val r = Restricted
        val now = System.currentTimeMillis()
        return JSONObject()
            .put("enabled", r.enabled)
            .put("active", r.active)
            .put("kind", r.kind.key)
            .put("pinSet", AerialSettings.pinSet)
            .put("pinArrows", AerialSettings.pinArrows)
            .put("usedMin", r.usage.usedMs / 60_000L)
            .put("limitMin", r.limitToday(now))
            .put("allowUntil", r.usage.allowUntil.takeIf { it > now } ?: 0L)
            .put("lock", when (r.lock) { is KidsLock.Break -> "break"; KidsLock.DayUsed -> "day"; KidsLock.Late -> "late"; null -> "" })
            .put("startMinute", r.rules.startMinute)
            .put("endMinute", r.rules.endMinute)
            // The whole setup, for the page's editor; changing it takes the PIN.
            .put("blockOthers", r.blockOthers)
            .put("guard", HomeGuardService.isRunning)
            .put("weekdayMinutes", r.rules.weekdayMinutes)
            .put("weekendMinutes", r.rules.weekendMinutes)
            .put("breakEvery", r.rules.breakEvery)
            .put("breakMinutes", r.rules.breakMinutes)
            .put("allowed", JSONArray(r.allowed))
            .put("candidates", JSONArray().apply {
                AppCatalog.kidsCandidates.forEach { e ->
                    put(JSONObject().put("key", e.key).put("label", e.label).put("source", e.source != null))
                }
            })
    }

    /**
     * The mode set up from the phone, all at once: who it is for, other apps, any number of
     * minutes, any window, the break, the tiles in order (keys one per line) and on or off.
     * Turned on here it starts at once: the parent is not at the TV. Nothing is kept unless all
     * of it is valid.
     */
    private fun kidsConfig(f: Map<String, String>): Response {
        fun int(key: String, default: Int) = f[key]?.trim()?.toIntOrNull() ?: default
        val current = Restricted.rules
        val rules = RestrictedRules(
            weekdayMinutes = int("weekday", current.weekdayMinutes),
            weekendMinutes = int("weekend", current.weekendMinutes),
            startMinute = int("start", current.startMinute),
            endMinute = int("end", current.endMinute),
            breakEvery = int("breakEvery", current.breakEvery),
            breakMinutes = int("breakMinutes", current.breakMinutes),
        )
        val known = AppCatalog.kidsCandidates.mapTo(HashSet()) { it.key }
        val allowed = f["allowed"]?.split('\n')?.map { it.trim() }?.filter { it in known }?.distinct() ?: Restricted.allowed
        val on = f["enabled"]?.let { it == "1" } ?: Restricted.enabled
        val kind = f["kind"]?.let { RestrictedKind.of(it) } ?: Restricted.kind
        if (!rules.valid || (on && allowed.isEmpty())) return json(state().put("saved", false))
        onMain {
            Restricted.chooseKind(kind)
            f["block"]?.let { Restricted.chooseBlockOthers(it == "1") }
            Restricted.chooseRules(rules)
            Restricted.chooseAllowed(allowed)
            if (on != Restricted.enabled) {
                Restricted.chooseEnabled(on)
                if (on) Restricted.start()
            }
            KidsWatch.poke()
        }
        return json(state().put("saved", true))
    }

    private fun json(o: JSONObject) = newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", o.toString())

    private fun text(status: Response.Status, msg: String) = newFixedLengthResponse(status, "text/plain; charset=utf-8", msg)

    /**
     * NanoHTTPD 默认把请求体落到 System.getProperty("java.io.tmpdir")。有的盒子（p230 / Android 7.1）
     * 那个目录不可写，multipart 上传就会在收了一小段后断掉（手机页显示「传送失败」）。
     * 橙龙输入法同样是自定义 TempFileManager 指到自己的目录，这里照做。
     */
    private inner class CacheTempFileManager : TempFileManager {
        private val files = ArrayList<TempFile>()

        override fun createTempFile(fileName: String?): TempFile =
            CacheTempFile(context, fileName).also { files.add(it) }

        override fun clear() {
            files.forEach { runCatching { it.delete() } }
            files.clear()
        }
    }

    private class CacheTempFile(context: Context, fileName: String?) : TempFile {
        private val file = File(File(context.cacheDir, "httptmp").apply { mkdirs() },
            "up-${System.nanoTime()}-${fileName?.substringAfterLast('/') ?: "body"}")
        private var out: OutputStream? = null

        override fun getName() = file.absolutePath

        override fun open(): OutputStream =
            FileOutputStream(file, false).also { out = it }

        override fun delete() {
            runCatching { out?.close() }
            file.delete()
        }
    }

    companion object {
        const val PORT = 8899
        private const val TAG = "AerialPhone"
        /** Enough for a batch of phone photos at full size. */
        private const val MAX_UPLOAD = 200L * 1024 * 1024
        /** As for an input's name: Home's caption has room for about this much. */
        private const val FOLDER_NAME_MAX = 24

        @Volatile
        private var running: PhoneServer? = null

        /**
         * Listens for as long as Aerial runs, from Home's start (MainActivity.startWork), so a
         * computer can open the page at any time without Personalize open on the TV. On every
         * interface: the address the TV has may change, the page stays the same.
         */
        @Synchronized
        fun listen(context: Context): PhoneServer? {
            running?.let { if (it.isAlive) return it }
            return runCatching {
                Transfers.cleanInstallTemps(context)
                PhoneServer(context.applicationContext, token(context)).also {
                    it.setTempFileManagerFactory { it.CacheTempFileManager() }
                    it.start(SOCKET_READ_TIMEOUT, true)
                    running = it
                }
            }.onFailure { Log.w(TAG, "could not listen", it) }.getOrNull()
        }

        /** Prepare the address and local HTTP server, preserving the failure reason for the UI. */
        fun startResult(context: Context): StartResult {
            val ip = lanAddress(context) ?: return StartResult.NoLanAddress
            listen(context) ?: return StartResult.ServerUnavailable
            // 橙龙定制：地址固定为 http://ip:8899/，不带随机 token
            return StartResult.Ready("http://$ip:$PORT/")
        }

        /** The address to put in the QR code, listening first if need be, or null offline. */
        fun start(context: Context): String? =
            (startResult(context) as? StartResult.Ready)?.address

        /**
         * Kept from one start to the next, so the address can be bookmarked on a computer and the
         * phone's tab still works the next day.
         */
        private fun token(context: Context): String {
            val prefs = context.getSharedPreferences("phone_page", Context.MODE_PRIVATE)
            prefs.getString("token", null)?.takeIf { it.length == 8 }?.let { return it }
            return newToken().also { prefs.edit().putString("token", it).apply() }
        }

        private fun newToken(): String {
            val alphabet = "abcdefghjkmnpqrstuvwxyz23456789"
            val rnd = SecureRandom()
            return (1..8).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
        }

        fun lanAddress(context: Context): String? {
            val cm = context.getSystemService<ConnectivityManager>() ?: return null
            val current = cm.currentNetwork()
            // Under a proxy app's VPN the default network is the tunnel, whose address the phone
            // cannot reach (Clash and the like use 198.18.0.1; Xiaomi S55, issue #667). The Wi-Fi
            // or Ethernet network under it is still in allNetworks: take its address first.
            val networks = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())
            val lan = networks.filter { n ->
                val caps = runCatching { cm.getNetworkCapabilities(n) }.getOrNull() ?: return@filter false
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            }.sortedByDescending { it == current }
            return (lan + listOfNotNull(current)).firstNotNullOfOrNull { n ->
                runCatching { cm.getLinkProperties(n) }.getOrNull()?.linkAddresses?.map { it.address }
                    ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress && !isBenchmark(it) }
            }?.hostAddress
        }

        /** 198.18.0.0/15, the range proxy apps put their tunnel in; never a home network. */
        private fun isBenchmark(address: java.net.InetAddress): Boolean {
            val b = address.address
            return b.size == 4 && (b[0].toInt() and 0xff) == 198 && (b[1].toInt() and 0xfe) == 18
        }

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

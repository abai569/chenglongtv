package app.orchard.tv.system

import android.content.Context
import android.os.Environment
import app.orchard.tv.update.Updates
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 中国移动云盘扫码下载「应用管家」。
 *
 * 电视上没有浏览器、也没有登录态，所以把网页版的扫码登录协议复刻进来：
 *  1) 公钥接口 → RSA 加密一个随机 AES key 当 skey
 *  2) 造一个二维码会话，屏幕上画出来，手机云盘 App 扫码确认
 *  3) 每 2 秒轮询 thirdlogin，成功后 data 是 AES-128-ECB 的 hex，解出账号+令牌，
 *     拼成 Authorization = base64("pc:账号:令牌")
 *  4) 用这个登录态列分享目录、取 CDN 直链，立刻下载并交给系统安装器
 *
 * 协议来自开源项目 dsh-mcloud（MIT）：扫码那套已在电脑上实测协议链走通；
 * 取分享直链 dlFromOutLinkV3 用另一份实战资料的结构，明文签名 / 加密信封两种都试——
 * 最后一环需要真机扫码才能验证，无法离线确认。
 *
 * 凭证存在应用私有目录，没过期就复用，不必每次都扫码。
 */
object McloudDownloader {
    enum class Phase {
        IDLE, CREATING_QR, WAITING_SCAN, SCANNED, LOGGING_IN,
        GETTING_LINK, DOWNLOADING, SUCCESS, ERROR
    }

    private const val TAG = "McloudDownloader"

    // 用户分享的中国移动云盘：链接 ID + 真实提取码（口令里的长串是 APP token，不是网页提取码）。
    // 分享会被分享者撤销，优先读在线清单的 managerShare，读不到才用这两个默认值兜底。
    private const val SHARE_ID = "2zwSfi4d0Nsnv"
    private const val SHARE_PASSWD = "6wux"
    private const val APK_NAME = "应用管家-1.9.3.apk"

    /** 当前生效的分享 ID / 提取码：在线清单优先，失败回退内置默认值。 */
    private fun share(): Updates.ManagerShare =
        runCatching { Updates.managerShare() }.getOrNull()
            ?: Updates.ManagerShare(SHARE_ID, SHARE_PASSWD)

    // 协议常量（网页端写死的对称密钥，不是用户凭据）。
    private const val AUTH_KEY = "UqEZkrjCKfa02pP6jntzFmkzOz86zHUC" // 32 字节 → AES-256-CBC
    private const val DATA_KEY = "qPqDw263XgFgL3u8"                 // 16 字节 → AES-128-ECB
    private const val SHARE_KEY = "PVGDwmcvfs1uV3d1"                // 16 字节 → AES-128-CBC
    private const val QR_VERSION = "7.18.3"
    private const val PUBLIC_KEY_URL = "https://yun.139.com/orchestration/auth-rebuild/key/v1.0/getRsaPublicKey"
    private const val LOGIN_URL = "https://user-njs.yun.139.com/user/thirdlogin"
    private const val SHARE_HOST = "https://share-kd-njs.yun.139.com"
    private const val LIST_PATH = "/yun-share/richlifeApp/devapp/IOutLink/getOutLinkInfoV6"
    private const val DL_PATH = "/yun-share/richlifeApp/devapp/IOutLink/dlFromOutLinkV3"
    private const val QR_PREFIX = "https://yun.139.com/w/#/qrcLogin"
    private const val QR_LIFETIME_MS = 5 * 60 * 1000L
    private const val POLL_INTERVAL_MS = 2000L
    private const val UNKNOWN_LIMIT = 3

    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val random = SecureRandom()

    // UI 观察的状态（和 AppManagerPack 一个路子，Compose 直接读）。
    var phase by mutableStateOf(Phase.IDLE)
        private set
    var qrContent by mutableStateOf<String?>(null)
        private set
    /** 给用户看的一句话：等待扫码 / 已扫码请确认 / 正在下载 … */
    var message by mutableStateOf("")
        private set
    /** 0..100；-1 表示没在下载。 */
    var progress by mutableStateOf(-1)
        private set

    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Cred(val authorization: String, val account: String, val userDomainId: String)

    fun start(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        phase = Phase.IDLE
        message = ""
        progress = -1
        job = scope.launch {
            try {
                // 有没过期的凭证就直接下载，省掉一次扫码。
                val cached = readCred(app)
                if (cached != null) {
                    set(Phase.GETTING_LINK, "正在获取下载地址…")
                    val cred = cached
                    val url = try { getDirectUrl(cred) } catch (e: Exception) {
                        DiagLog.i("$TAG cached credential rejected: ${e.message}")
                        null
                    }
                    if (url != null) {
                        download(app, url)
                        return@launch
                    }
                    // 凭证失效，清掉重新扫码。
                    clearCred(app)
                }
                loginAndDownload(app)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                DiagLog.i("$TAG failed: ${e.javaClass.simpleName}: ${e.message}")
                fallbackToGitHub(app, e.message ?: "云盘连接失败")
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        qrContent = null
        progress = -1
        phase = Phase.IDLE
        message = ""
    }

    private suspend fun loginAndDownload(app: Context) {
        set(Phase.CREATING_QR, "正在准备二维码…")
        val sid = randStr(16)
        val deviceId = randHex(16)
        // 1) 公钥 + RSA 加密 AES key → skey
        val publicKey = fetchPublicKey()
        val aesKey = randStr(16)
        val skey = rsaEncrypt(publicKey, aesKey)
        // 2) 二维码内容（网页版固定格式）
        val content = "$QR_PREFIX?sID=$sid&dID=$deviceId&cType=9"
        qrContent = content
        set(Phase.WAITING_SCAN, "请用「中国移动云盘」App 扫码，5 分钟内有效")
        // 3) 造会话：第一次 thirdlogin 让服务端认这个二维码（响应是加密信封，正常）。
        runCatching { pollOnce(sid, deviceId, skey, aesKey) }
        // 4) 每 2 秒轮询，直到成功 / 过期 / 失败。
        val deadline = System.currentTimeMillis() + QR_LIFETIME_MS
        var unknownStreak = 0
        while (System.currentTimeMillis() < deadline) {
            delay(POLL_INTERVAL_MS)
            val r = try {
                pollOnce(sid, deviceId, skey, aesKey)
            } catch (e: Exception) {
                DiagLog.i("$TAG poll network: ${e.message}")
                continue // 网络抖动不算失败
            }
            when (r.state) {
                "waiting" -> {
                    if (r.unknown) {
                        unknownStreak++
                        if (unknownStreak >= UNKNOWN_LIMIT) {
                            fallbackToGitHub(app, "扫码登录失败")
                            return
                        }
                    } else {
                        unknownStreak = 0
                    }
                    set(Phase.WAITING_SCAN, r.message)
                }
                "scanned" -> set(Phase.SCANNED, r.message)
                "expired", "cancelled", "error" -> {
                    fallbackToGitHub(app, r.message)
                    return
                }
                "done" -> {
                    val cred = r.cred ?: run {
                        fallbackToGitHub(app, "没解析出登录凭证")
                        return
                    }
                    set(Phase.LOGGING_IN, "登录成功，正在找安装包…")
                    qrContent = null
                    writeCred(app, cred)
                    set(Phase.GETTING_LINK, "正在获取下载地址…")
                    val url = getDirectUrl(cred)
                    download(app, url)
                    return
                }
            }
        }
        fallbackToGitHub(app, "二维码已过期")
    }

    private class PollResult(
        val state: String, val message: String,
        val cred: Cred? = null, val unknown: Boolean = false
    )

    private fun pollOnce(sid: String, deviceId: String, skey: String, aesKey: String): PollResult {
        val payload = JSONObject().apply {
            put("msisdn", ""); put("random", ""); put("dycpwd", sid)
            put("cpid", 292); put("clienttype", 670); put("version", "mCloud_4.3.0_536")
            put("pintype", 21); put("secinfo", sha1("fetion.com.cn:$sid").uppercase())
            put("loginMode", "0"); put("extInfo", JSONObject())
        }.toString()
        val headers = baseHeaders(deviceId).plus(mapOf(
            "hcy-cool-flag" to "1",
            "mcloud-skey" to skey,
            "mcloud-sign" to signHeader(payload),
        ))
        val env = aesCbcEncrypt(payload, AUTH_KEY)
        val text = post(LOGIN_URL, env, headers)
        val doc = parseEnvelope(text) ?: return PollResult("waiting", "请用「中国移动云盘」App 扫码，5 分钟内有效")
        if (doc.optBoolean("success", false)) {
            val cred = decodeSuccess(doc)
            return if (cred != null) PollResult("done", "登录成功", cred)
            else PollResult("error", "登录成功但没能解析出凭据，请重试")
        }
        val code = doc.optString("code", "")
        val msg = doc.optString("message", "")
        return when (code) {
            "200059548" -> PollResult("scanned", "已扫码，请在手机上点「确认登录」")
            "200059542" -> PollResult("expired", "二维码已过期，请重新打开")
            "200059549" -> PollResult("cancelled", "手机上取消了登录")
            "200059543", "200059545", "200059546", "200059547", "9999" ->
                PollResult("error", "扫码登录失败，请重新打开")
            "200059541" -> PollResult("waiting", "请用「中国移动云盘」App 扫码，5 分钟内有效")
            else -> PollResult("waiting", "请用「中国移动云盘」App 扫码，5 分钟内有效", unknown = true)
        }
    }

    private fun fetchPublicKey(): String {
        val deviceId = randHex(16)
        val body = JSONObject().apply { put("clientCode", "10701"); put("type", 1) }.toString()
        val headers = baseHeaders(deviceId).plus(mapOf(
            "mcloud-skey" to "",
            "mcloud-sign" to signHeader(body),
        ))
        val text = post(PUBLIC_KEY_URL, body, headers)
        val doc = JSONObject(text)
        return doc.optJSONObject("data")?.optString("publicKey").takeUnless { it.isNullOrBlank() }
            ?: throw IOException("没拿到登录公钥（网络或接口变更）")
    }

    /** 从分享链接里找到安装包，取 CDN 直链。两种 body 格式都试，因为非官方接口版本会变。 */
    private fun getDirectUrl(cred: Cred): String {
        val path = findApkPath()
        val errors = mutableListOf<String>()
        // A) 明文 body + mcloud-sign（实战资料那套）
        try {
            val body = JSONObject().apply {
                put("dlFromOutLinkReqV3", JSONObject().apply {
                    put("account", cred.account)
                    put("linkID", share().linkId)
                    put("coIDLst", JSONObject().put("item", org.json.JSONArray().put(path)))
                })
            }.toString()
            val headers = mapOf(
                "Content-Type" to "application/json;charset=UTF-8",
                "Authorization" to "Basic ${cred.authorization}",
                "mcloud-sign" to signHeader(body),
                "mcloud-client" to "10702",
                "mcloud-version" to "7.13.3",
                "mcloud-channel" to "1000101",
                "Origin" to "https://yun.139.com",
                "Referer" to "https://yun.139.com/",
            )
            val url = extractUrl(post(SHARE_HOST + DL_PATH, body, headers))
            if (url.isNotBlank()) return url
        } catch (e: Exception) {
            errors += "明文: ${e.message}"
        }
        // B) AES-128-CBC 加密 body + x-yun-userDomainId（dsh-mcloud 那套）
        try {
            val body = JSONObject().apply {
                put("dlFromOutLinkReqV3", JSONObject().apply {
                    put("account", cred.account)
                    put("linkID", share().linkId)
                    put("coIDLst", JSONObject().put("item", org.json.JSONArray().put(path)))
                })
            }.toString()
            val iv = ByteArray(16).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(SHARE_KEY.toByteArray(), "AES"), IvParameterSpec(iv))
            val env = Base64.getEncoder().encodeToString(iv + cipher.doFinal(body.toByteArray()))
            val headers = mapOf(
                "Content-Type" to "application/json;charset=UTF-8",
                "Authorization" to "Basic ${cred.authorization}",
                "x-deviceinfo" to "||9|12.27.0|firefox|140.0||||linux unknow|1920X526|zh-CN|||",
                "hcy-cool-flag" to "1",
                "cms-device" to "default",
                "x-m4c-caller" to "PC",
                "x-yun-api-version" to "v1",
                "x-yun-userDomainId" to "enabled",
                "Origin" to "https://yun.139.com",
                "Referer" to "https://yun.139.com/",
            )
            val url = extractUrl(post(SHARE_HOST + DL_PATH, env, headers))
            if (url.isNotBlank()) return url
        } catch (e: Exception) {
            errors += "加密: ${e.message}"
        }
        throw IOException("取下载地址失败（${errors.joinToString("；")}）")
    }

    /** 列分享目录，找到应用管家 APK 的 path。列目录匿名可用，不需要登录态。 */
    private fun findApkPath(): String {
        val body = JSONObject().apply {
            put("getOutLinkInfoReq", JSONObject().apply {
                put("linkID", share().linkId); put("passwd", share().passwd)
                put("pCaID", "root"); put("bNum", 1); put("eNum", 200)
                put("srtDr", 1); put("caSrt", ""); put("coSrt", "")
            })
        }.toString()
        val headers = mapOf(
            "Content-Type" to "application/json",
            "Origin" to "https://yun.139.com",
            "Referer" to "https://yun.139.com/",
        )
        val doc = JSONObject(post(SHARE_HOST + LIST_PATH, body, headers))
        val data = doc.optJSONObject("data") ?: throw IOException("分享目录为空")
        // 先找文件，再进子目录找（这个分享里包在子目录下）。
        data.optJSONArray("coLst")?.let { files ->
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optString("coName").contains("应用管家")) {
                    return f.optString("path").ifBlank { f.optString("coID") }
                }
            }
        }
        data.optJSONArray("caLst")?.let { dirs ->
            for (i in 0 until dirs.length()) {
                val d = dirs.optJSONObject(i) ?: continue
                val dirId = d.optString("caID")
                val nested = listDir(dirId)
                nested.optJSONArray("coLst")?.let { files ->
                    for (j in 0 until files.length()) {
                        val f = files.optJSONObject(j) ?: continue
                        if (f.optString("coName").contains("应用管家")) {
                            return f.optString("path").ifBlank { f.optString("coID") }
                        }
                    }
                }
            }
        }
        throw IOException("分享里找不到 $APK_NAME")
    }

    private fun listDir(caId: String): JSONObject {
        val body = JSONObject().apply {
            put("getOutLinkInfoReq", JSONObject().apply {
                put("linkID", share().linkId); put("passwd", share().passwd)
                put("pCaID", caId); put("bNum", 1); put("eNum", 200)
                put("srtDr", 1); put("caSrt", ""); put("coSrt", "")
            })
        }.toString()
        val headers = mapOf(
            "Content-Type" to "application/json",
            "Origin" to "https://yun.139.com",
            "Referer" to "https://yun.139.com/",
        )
        return JSONObject(post(SHARE_HOST + LIST_PATH, body, headers)).optJSONObject("data") ?: JSONObject()
    }

    private fun extractUrl(text: String): String {
        var doc = try { JSONObject(text) } catch (e: Exception) {
            // 可能是加密信封，用 SHARE_KEY 解
            val raw = Base64.getDecoder().decode(text.trim())
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(SHARE_KEY.toByteArray(), "AES"), IvParameterSpec(raw.copyOfRange(0, 16)))
            JSONObject(String(cipher.doFinal(raw.copyOfRange(16, raw.size))))
        }
        // 有些响应把结果放在 data 里再包一层
        if (!doc.has("redrUrl") && !doc.has("data")) {
            doc = doc.optJSONObject("data") ?: doc
        }
        val d = doc.optJSONObject("data") ?: doc
        return d.optString("redrUrl").ifBlank {
            d.optString("downloadUrl").ifBlank {
                d.optString("url").ifBlank { d.optString("cdnUrl") }
            }
        }
    }

    /**
     * 复用 AppManagerPack 的下载+安装：优先云盘 CDN 直链，失败自动退到 GitHub。
     * 返回 true 表示已成功下载安装，调用方可据此收尾。
     */
    private suspend fun download(app: Context, url: String): Boolean {
        set(Phase.DOWNLOADING, "正在下载应用管家…")
        // AppManagerPack 已在主线程回调这里。
        AppManagerPack.progressListener = { p -> progress = p }
        val failed = try {
            AppManagerPack.downloadFrom(app, url)
            null
        } catch (e: Exception) {
            DiagLog.i("$TAG cloud download failed: ${e.javaClass.simpleName}: ${e.message}")
            e.message
        } finally {
            AppManagerPack.progressListener = null
        }
        if (failed != null) {
            fallbackToGitHub(app, "安装包下载失败")
            return false
        }
        set(Phase.SUCCESS, "下载完成，正在安装")
        return true
    }

    // ---------- 凭证存储 ----------

    private fun credFile(app: Context) = File(app.filesDir, "mcloud_auth.json")

    private fun readCred(app: Context): Cred? {
        val f = credFile(app)
        if (!f.exists()) return null
        val doc = try { JSONObject(f.readText()) } catch (e: Exception) { return null }
        val at = doc.optLong("savedAt", 0)
        // 保守：缓存 24 小时，过期就重扫；token 真失效时取直链会失败，再清掉重扫。
        if (System.currentTimeMillis() - at > 24 * 60 * 60 * 1000L) return null
        val a = doc.optString("authorization")
        if (a.isBlank()) return null
        return Cred(a, doc.optString("account"), doc.optString("userDomainId"))
    }

    private fun writeCred(app: Context, c: Cred) {
        runCatching {
            credFile(app).writeText(JSONObject().apply {
                put("authorization", c.authorization)
                put("account", c.account)
                put("userDomainId", c.userDomainId)
                put("savedAt", System.currentTimeMillis())
            }.toString())
        }
    }

    private fun clearCred(app: Context) {
        runCatching { credFile(app).delete() }
    }

    private suspend fun set(p: Phase, msg: String) {
        withContext(Dispatchers.Main) {
            phase = p
            message = msg
        }
    }

    /**
     * 云盘任一步失败时的备用通道：切到 GitHub/代理下载安装，进度仍显示在本页。
     * 直接调用 AppManagerPack 的挂起方法同步等结果，不碰它的 start()/busy，避免状态打架。
     */
    private suspend fun fallbackToGitHub(app: Context, why: String) {
        DiagLog.i("$TAG fallback to GitHub: $why")
        set(Phase.DOWNLOADING, "云盘下载失败（$why），改用备用通道下载…")
        try {
            AppManagerPack.downloadFromGitHub(app, onProgress = { p -> progress = p })
            set(Phase.SUCCESS, "云盘下载失败，已用备用通道下载并安装")
        } catch (e: Exception) {
            DiagLog.i("$TAG GitHub fallback failed: ${e.javaClass.simpleName}: ${e.message}")
            set(Phase.ERROR, "备用通道下载也失败：${e.message ?: "未知错误"}")
        } finally {
            progress = -1
        }
    }

    // ---------- 协议工具 ----------

    /** 响应：明文 JSON 直接用，否则按 AUTH_KEY 做 AES-256-CBC 解信封。 */
    private fun parseEnvelope(text: String): JSONObject? {
        val raw = text.trim()
        if (raw.startsWith("{")) return runCatching { JSONObject(raw) }.getOrNull()
        return try {
            val b = Base64.getDecoder().decode(raw)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(AUTH_KEY.toByteArray(), "AES"), IvParameterSpec(b.copyOfRange(0, 16)))
            JSONObject(String(cipher.doFinal(b.copyOfRange(16, b.size))))
        } catch (e: Exception) {
            DiagLog.i("$TAG envelope: ${e.message}")
            null
        }
    }

    /** 成功响应：data 是 hex(AES-128-ECB)，解出账号+令牌，拼成 Authorization。 */
    private fun decodeSuccess(doc: JSONObject): Cred? {
        val data = doc.opt("data") ?: return null
        val inner: JSONObject? = try {
            if (data is String) {
                val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(DATA_KEY.toByteArray(), "AES"))
                JSONObject(String(cipher.doFinal(hexToBytes(data))))
            } else data as? JSONObject
        } catch (e: Exception) {
            null
        }
        if (inner == null) return null
        var account = inner.optString("account").ifBlank { inner.optString("simplifyAccount") }
            .ifBlank { inner.optString("userName") }.ifBlank { inner.optString("msisdn") }
        var token = inner.optString("authToken").ifBlank { inner.optString("token") }
            .ifBlank { inner.optString("authorization") }
        token = token.replace(Regex("(?i)^Basic\\s+"), "").removePrefix("pc:")
        if (account.isBlank() || token.isBlank()) return null
        val authorization = Base64.getEncoder().encodeToString("pc:$account:$token".toByteArray())
        val ud = inner.optString("userDomainId").ifBlank { inner.optString("udId") }
        return Cred(authorization, account, ud)
    }

    private fun rsaEncrypt(publicKeyBase64: String, plain: String): String {
        val der = Base64.getDecoder().decode(publicKeyBase64)
        val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, pub)
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray()))
    }

    private fun aesCbcEncrypt(plain: String, key: String): String {
        val iv = ByteArray(16).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), IvParameterSpec(iv))
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(plain.toByteArray()))
    }

    /** JS encodeURIComponent 的等价实现：保留 A-Za-z0-9-_.!~*'()。 */
    private fun jsEncode(s: String): String {
        val out = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            if (c in 0x41..0x5A || c in 0x61..0x7A || c in 0x30..0x39 ||
                c == 0x2D || c == 0x5F || c == 0x2E || c == 0x21 ||
                c == 0x7E || c == 0x2A || c == 0x27 || c == 0x28 || c == 0x29
            ) out.append(c.toChar())
            else out.append('%').append(String.format(Locale.US, "%02X", c))
        }
        return out.toString()
    }

    /** Mcloud-Sign：MD5(MD5(base64(sorted(encodeURIComponent(body)))) + MD5(ts:rand))，大写。 */
    private fun signHeader(body: String): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val rand = randStr(16)
        val sorted = jsEncode(body).toCharArray().sorted().joinToString("")
        val b64 = Base64.getEncoder().encodeToString(sorted.toByteArray(Charsets.UTF_8))
        val sign = md5(md5(b64) + md5("$ts:$rand")).uppercase(Locale.US)
        return "$ts,$rand,$sign"
    }

    private fun baseHeaders(deviceId: String): Map<String, String> = mapOf(
        "accept" to "application/json, text/plain, */*",
        "Content-Type" to "application/json;charset=UTF-8",
        "user-agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36",
        "mcloud-channel" to "1000101",
        "mcloud-client" to "10701",
        "mcloud-version" to QR_VERSION,
        "x-huawei-channelsrc" to "10000034",
        "x-inner-ntwk" to "2",
        "x-m4c-caller" to "PC",
        "x-m4c-src" to "10002",
        "x-svctype" to "1",
        "mcloud-route" to "001",
        "caller" to "web",
        "cms-device" to "default",
        "origin" to "https://yun.139.com",
        "referer" to "https://yun.139.com/",
        "inner-hcy-router-https" to "1",
        "x-yun-api-version" to "v1",
        "x-yun-app-channel" to "10000034",
        "x-yun-channel-source" to "10000034",
        "x-yun-module-type" to "100",
        "x-yun-svc-type" to "1",
        "x-deviceinfo" to "||9|$QR_VERSION|edge||$deviceId||windows 10||zh-CN|||",
        "x-yun-client-info" to "||9|$QR_VERSION|edge||$deviceId||windows 10||zh-CN|||ZWRnZQ==||",
    )

    private fun post(url: String, body: String, headers: Map<String, String>): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 25_000
        c.readTimeout = 25_000
        c.doOutput = true
        c.instanceFollowRedirects = true
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        try {
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299 && text.isBlank()) throw IOException("HTTP $code")
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun md5(s: String): String = MessageDigest.getInstance("MD5")
        .digest(s.toByteArray()).joinToString("") { "%02x".format(Locale.US, it) }

    private fun sha1(s: String): String = MessageDigest.getInstance("SHA-1")
        .digest(s.toByteArray()).joinToString("") { "%02x".format(Locale.US, it) }

    private fun randStr(n: Int): String = (1..n).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    private fun randHex(n: Int): String = (1..n).map { "0123456789abcdef"[random.nextInt(16)] }.joinToString("")

    private fun hexToBytes(s: String): ByteArray {
        val out = ByteArray(s.length / 2)
        for (i in out.indices) out[i] = s.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        return out
    }
}

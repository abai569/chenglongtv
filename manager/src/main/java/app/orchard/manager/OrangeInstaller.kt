package app.orchard.manager

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.security.MessageDigest

internal enum class InstallAction { NONE, ENABLE_IME, GRANT_ALL }

/** 固件拒收桌面属性包（如 TCL 只认自己签名的 launcher）：不是签名冲突，绝不能卸载。 */
internal fun isFirmwareLauncherBlock(reason: String): Boolean {
    if (reason.isBlank()) return false
    val r = reason.lowercase()
    if ("not signature by tcl" in r) return true
    if ("install launcher app" in r) return true
    return "launcher" in r && "signature" in r
}

/** 声明 HOME 的桌面类包：固件禁止第三方 launcher 时，这些包永不自动卸载（要换只能用户显式卸载）。 */
private val LAUNCHER_PACKAGES = setOf("app.chenglong.tv", "app.orchard.tv", "app.chenglong.tv.lite", "app.orchard.tv.lite", "com.ts.launcher")

internal data class SoftwareSpec(
    val name: String,
    val bundledVersion: String,
    val packageName: String,
    val assetName: String,
    val sha256: String,
    val minSdk: Int,
    val abis: Set<String>,
    val action: InstallAction = InstallAction.NONE,
    /** 内置包的真实 versionCode —— 新旧判断以它为准，versionName 里的 test 序号只作兜底。 */
    val bundledCode: Long = 0L,
    /** 桌面的变体名：standard / guard / lite（在线清单里的 variants 键）。其他软件为 null。 */
    val variant: String? = null,
    /**
     * 只走在线分发（assets 里没有包，assetName 留空）。
     * 桌面包从 1.4.9 起也改成在线取包：manager 不再内置三个桌面 APK，装的时候按清单下载。
     */
    val onlineOnly: Boolean = assetName.isBlank(),
)

internal data class InstallPlan(
    val spec: SoftwareSpec,
    val apkBytes: ByteArray,
    val sha256: String,
    val versionName: String,
    val versionCode: Long,
    val packageName: String,
    val nativeAbis: Set<String>,
    val minSdk: Int,
)

internal object OrangeInstaller {
    private const val MIN_FREE_BYTES = 32L * 1024 * 1024

    /**
     * 桌面包的身份：standard / guard 共用一套代码，guard 从 1.4.9 起换了 applicationId。
     * 标准与 Guard 共用 app.chenglong.tv；旧包 app.orchard.tv 继续认，Lite 使用独立包名。
     * 包名对不上时不能报「下载的包不对」——那会把新 G 包当成别的软件。
     */
    fun acceptedPackages(spec: SoftwareSpec): List<String> =
        if (spec.variant == null || spec.variant == "lite") listOf(spec.packageName)
        else AdbClient.DESKTOP_PACKAGES

    fun acceptsPackage(spec: SoftwareSpec, actual: String): Boolean =
        actual == spec.packageName || actual in acceptedPackages(spec)

    /**
     * 读本地 APK 里签名证书的指纹（sha256 前 16 位，小写），读不到返回 null。
     * 口径与 `dumpsys package <包名>` 里的 signatures 一致：用来在动手升级前预判
     * 「会不会因为签名不一致只能先卸载再装（卸载会清数据）」，算不出来当未知、不阻断。
     */
    fun signatureDigestOf(bytes: ByteArray): String? = runCatching {
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val upper = entry.name.uppercase()
                val isBlock = upper.startsWith("META-INF/") &&
                    (upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC"))
                if (!isBlock) continue
                val block = zip.readBytes()
                val cert = java.security.cert.CertificateFactory.getInstance("X.509")
                    .generateCertificate(java.io.ByteArrayInputStream(block))
                val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                return@runCatching digest.joinToString("") { "%02x".format(it) }.take(16)
            }
            null
        }
    }.getOrNull()

    /**
     * 安装清单。桌面三件套（标准 / Lite / guard）从 1.4.9 起不再内置进 assets，
     * 全部按在线清单下载（见 [onlineOnly]）：包名、版本、SHA-256、下载地址以 catalog.json 为准，
     * 这里只保留身份信息（名字、包名、minSdk、架构、安装后动作、变体名）。
     */
    val catalog = listOf(
        SoftwareSpec("橙龙桌面", "", "app.chenglong.tv", "", "", 21, setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"), InstallAction.NONE, 0L, "standard"),
        // 下面四项都是纯在线分发（assetName 留空 = onlineOnly）：版本、SHA-256、versionCode
        // 一律以在线清单为准，不在代码里写死——写死的旧值既用不上又会误导（输入法曾停在 2.7.9）。
        SoftwareSpec("应用管家", "", "com.yunpan.appmanage", "", "", 17, emptySet(), InstallAction.NONE),
        SoftwareSpec("橘果TV", "", "com.juguo.tv", "", "", 19, emptySet(), InstallAction.NONE),
        SoftwareSpec("橙龙输入法", "", "com.android.tvremoteime", "", "", 21, setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"), InstallAction.ENABLE_IME),
        SoftwareSpec("小白文件管理器", "", "com.xiaobaifile.tv", "", "", 14, emptySet(), InstallAction.NONE),
    )

    /** 橙龙输入法：装它当「安装桥」——它的 9988 通道能用 content:// 拉起系统安装器。 */
    val ime: SoftwareSpec get() = catalog.first { it.packageName == "com.android.tvremoteime" }

    /** Lite 版：minSdk 14，给 Android 4.x 用（标准版 minSdk 21，4.x 装不上）。 */
    val desktopLite = SoftwareSpec(
        "橙龙桌面 Lite",
        "",
        "app.chenglong.tv.lite",
        "",
        "",
        14,
        emptySet(),
        InstallAction.NONE,
        0L,
        "lite",
    )

    /**
     * guard 版：和标准版同签名、同 versionCode，只是 manifest 里没有 HOME 声明。
     * 1.4.9 起 applicationId 换成 app.chenglong.tv（旧包 app.orchard.tv 继续兼容），
     * 这里 packageName 只作变体身份，实际装的是哪个包由 [acceptedPackages] 决定。
     * 专门给「拒收带桌面属性安装包」的国产固件（部分 TCL / 海信）兜底：
     * 装上去以后它不是桌面，只能靠守护服务把前台顶住，所以装完不能再走「设默认桌面」。
     * 两者同版本号，装错方向可以直接互相覆盖回来。
     */
    val desktopGuard = SoftwareSpec(
        "橙龙桌面",
        "",
        "app.orchard.tv",
        "",
        "",
        21,
        setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"),
        InstallAction.NONE,
        0L,
        "guard",
    )

    /** 按电视的 Android 版本挑桌面包：SDK < 21（4.x）只能用 Lite。 */
    fun desktopSpecFor(sdk: Int): SoftwareSpec = if (sdk in 1..20) desktopLite else catalog[0]

    fun readPlan(context: Context, spec: SoftwareSpec): InstallPlan {
        // 桌面三件套已经不在 assets 里了：没有在线包就不可能读到内置包，明确报出来，别抛「文件不存在」。
        if (spec.onlineOnly || spec.assetName.isBlank()) {
            throw AdbException("${spec.name}改成在线安装了，现在没有可用的在线安装包（先联网拉一次在线清单）")
        }
        val bytes = context.assets.open(spec.assetName).use { it.readBytes() }
        val tempFile = File.createTempFile("manager-apk", ".apk", context.cacheDir)
        return try {
            tempFile.outputStream().use { it.write(bytes) }
            val packageInfo = context.packageManager.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.GET_META_DATA)
                ?: throw AdbException("内置 APK 无法读取包信息：${spec.name}")
            val sha = sha256(bytes)
            if (sha != spec.sha256) throw AdbException("${spec.name} SHA-256 校验失败：$sha")
            InstallPlan(spec, bytes, sha, packageInfo.versionName ?: "未知", if (android.os.Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode else packageInfo.versionCode.toLong(), packageInfo.packageName, readNativeAbis(bytes), spec.minSdk)
        } finally { tempFile.delete() }
    }

    fun readLocalPlan(context: Context, bytes: ByteArray, displayName: String): InstallPlan {
        val temp = File.createTempFile("manager-local", ".apk", context.cacheDir)
        return try {
            temp.outputStream().use { it.write(bytes) }
            val info = context.packageManager.getPackageArchiveInfo(temp.absolutePath, PackageManager.GET_META_DATA)
                ?: throw AdbException("无法读取 APK：$displayName")
            val spec = SoftwareSpec(info.applicationInfo?.loadLabel(context.packageManager)?.toString() ?: info.packageName, info.versionName ?: "未知", info.packageName, displayName, sha256(bytes), 1, readNativeAbis(bytes))
            InstallPlan(spec, bytes, spec.sha256, info.versionName ?: "未知", if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong(), info.packageName, readNativeAbis(bytes), 1)
        } finally { temp.delete() }
    }

    /**
     * 用在线下载拿到的字节构造安装计划：包名必须和 spec 对上，版本以 APK 里读到的为准。
     * 在线包装完和内置包装完走同一套 install 流程，不另开分支。
     */
    fun readPlanFromBytes(context: Context, spec: SoftwareSpec, bytes: ByteArray): InstallPlan {
        val temp = File.createTempFile("manager-online", ".apk", context.cacheDir)
        return try {
            temp.outputStream().use { it.write(bytes) }
            val info = context.packageManager.getPackageArchiveInfo(temp.absolutePath, PackageManager.GET_META_DATA)
                ?: throw AdbException("下载的安装包读不出来：${spec.name}")
            if (!acceptsPackage(spec, info.packageName)) throw AdbException("下载的包不是${spec.name}（实际包名 ${info.packageName}）")
            val sha = sha256(bytes)
            InstallPlan(spec, bytes, sha, info.versionName ?: "未知", if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong(), info.packageName, readNativeAbis(bytes), spec.minSdk)
        } finally { temp.delete() }
    }

    fun validate(plan: InstallPlan, device: DeviceInfo): String? {
        if (!acceptsPackage(plan.spec, plan.packageName)) return "APK 包名不正确：${plan.packageName}"
        if (device.sdk > 0 && plan.minSdk > device.sdk) return "电视 Android 版本过低：需要 SDK ${plan.minSdk}"
        if (plan.nativeAbis.isNotEmpty() && plan.nativeAbis.none { it == device.abi || (device.abi == "arm64-v8a" && it == "armeabi-v7a") }) return "APK 不包含设备架构 ${device.abi}"
        val free = device.availableBytes
        if (free != null && free - plan.apkBytes.size < MIN_FREE_BYTES) return "可用空间不足：${formatBytes(free)}"
        return null
    }

    /** 会话安装的结果标记，给日志用。 */
    private var installedNote: String? = null
    private var sessionFailure: String? = null

    /** pm install 的结果：成功 / 能识别的失败码 / 说不清的原始输出。 */
    private data class InstallOutcome(val success: Boolean, val code: String?, val raw: String)

    private fun parseInstall(output: String): InstallOutcome {
        val text = output.trim()
        if (text.contains("Success", ignoreCase = true)) return InstallOutcome(true, null, text)
        val code = Regex("INSTALL_[A-Z_]+").find(text)?.value
        return InstallOutcome(false, code, text)
    }

    /**
     * 安装失败的分类结果：一句人话 + 一条下一步。
     * 竞品把 pm 的失败码拆成十几类（PARSE_FAILED / NO_MATCHING_ABIS / VERIFICATION / TEST_ONLY /
     * POLICY / UNAUTHORIZED / USER_RESTRICTED / VERSION_DOWNGRADE / OLDER_SDK / ALREADY_EXISTS /
     * TIMEOUT / OFFLINE / INVALID_APK …），我们照着补全，归并成「怎么处置」相同的几类，
     * 免得日志里只有一坨英文码、用户看不懂也不知道下一步干什么。
     */
    internal data class InstallFault(val kind: String, val text: String, val advice: String?)

    /** 把 pm 输出 / 传输异常翻成分类结果。认不出来也不抛，归 OTHER 并把原文截一段出来。 */
    internal fun faultOf(code: String?, raw: String): InstallFault {
        val text = raw.trim()
        val lower = text.lowercase()
        if (code != null) {
            return when {
                code.contains("INCONSISTENT_CERTIFICATES") || code.contains("UPDATE_INCOMPATIBLE") ||
                    code.contains("BAD_SIGNATURE") -> InstallFault(
                    "SIGNATURE", "电视上装过同包名、但签名不一样的版本，系统不让覆盖",
                    "先卸载电视上的旧版再装（卸载会清掉它的数据）",
                )
                code.contains("VERSION_DOWNGRADE") -> InstallFault(
                    "DOWNGRADE", "电视上的版本比这个新，系统不让降级", "装电视上那个更新版本，或先在电视上卸载再装",
                )
                code.contains("NO_MATCHING_ABIS") -> InstallFault(
                    "ABI", "包里的 CPU 架构和这台电视不匹配", "换 armv7 的包再试（8K/新盒子才需要 arm64）",
                )
                code.contains("INSUFFICIENT_STORAGE") || code.contains("MEDIA_UNAVAILABLE") || code.contains("CONTAINER_ERROR") -> InstallFault(
                    "STORAGE", "电视存储空间不够，或者挂载的安装目录不可用", "先清一点空间（清理预装/卸载不用的应用）再装",
                )
                code.contains("VERIFICATION_TIMEOUT") -> InstallFault(
                    "VERIFY", "电视的安装校验器超时，包没被放行", "重试一次；还不行就临时关掉校验器再装（工具会自动试）",
                )
                code.contains("VERIFICATION") || code.contains("VERIFIER") -> InstallFault(
                    "VERIFY", "电视的安装校验器拦下了这个包", "工具会临时关掉校验器重试；仍失败说明是厂商白名单限制",
                )
                code.contains("TEST_ONLY") -> InstallFault(
                    "TEST_ONLY", "这是 debug/测试包，系统不接受", "换正式签名包（Release）再装",
                )
                code.contains("POLICY") -> InstallFault(
                    "POLICY", "电视的安全策略禁止安装（厂商白名单/设备管理策略）", "换该品牌的兼容版包；或先停用厂商的安装策略服务",
                )
                code.contains("UNAUTHORIZED") || code.contains("UNKNOWN_SOURCES") -> InstallFault(
                    "UNAUTHORIZED", "电视没允许从 ADB/未知来源装应用", "在电视设置里打开「允许安装未知来源」，或让工具打开对应开关后重试",
                )
                code.contains("USER_RESTRICTED") || code.contains("INVALID_UID") -> InstallFault(
                    "RESTRICTED", "电视限制了当前用户安装（家长锁/儿童模式/受限用户）", "关掉家长锁或儿童模式，或换主用户再装",
                )
                code.contains("OLDER_SDK") || code.contains("DEPRECATED_SDK") -> InstallFault(
                    "OLDER_SDK", "电视系统版本太低，装不了这个包", "4.x 老机器装 Lite 版",
                )
                code.contains("ALREADY_EXISTS") || code.contains("DUPLICATE_PERMISSION") || code.contains("CONFLICTING_PROVIDER") -> InstallFault(
                    "CONFLICT", "电视上已经有同名应用或同名权限/Provider 冲突", "先卸载电视上的旧版再装",
                )
                code.contains("ABORTED") || code.contains("SESSION_INVALID") || code.contains("SESSION_REJECTED") -> InstallFault(
                    "ABORTED", "安装会话被中断（电视上有人点了取消，或会话过期）", "重试一次，安装期间别在电视上操作",
                )
                code.contains("PARSE_FAILED") || code.contains("INVALID_APK") || code.contains("INVALID_ZIP") ||
                    code.contains("MANIFEST") || code.contains("DEXOPT") || code.contains("INTERNAL_ERROR") -> InstallFault(
                    "CORRUPT", "安装包本身有问题（损坏、清单不对或解压失败）", "重新下载这个包；还不行就是包的问题，换一个版本",
                )
                else -> InstallFault("OTHER", "$code（$text）".let { if (it.length > 110) it.take(110) + "…" else it }, null)
            }
        }
        // 没有 pm 码：可能是我们自己的传输/连接层出的问题，和 pm 无关。
        return when {
            "timeout" in lower || "timed out" in lower || "超时" in text -> InstallFault(
                "TIMEOUT", "等电视回话超时（电视慢或卡住了）", "等几秒重试一次；常超时说明这台电视要先把别的应用关掉",
            )
            "offline" in lower || "not connected" in lower || "no devices" in lower || "连接" in text -> InstallFault(
                "OFFLINE", "和电视的连接断了", "重新连接电视后再试",
            )
            text.isBlank() -> InstallFault("OTHER", "电视没返回原因", null)
            else -> InstallFault("OTHER", text.lineSequence().firstOrNull { it.isNotBlank() }?.take(90) ?: "电视没返回原因", null)
        }
    }

    /** 把 INSTALL_* 码翻成人话，日志里不用再贴一坨英文。 */
    private fun explainInstall(code: String?, raw: String): String = faultOf(code, raw).text

    /** 这次失败还有没有下一步可走；没有就是 null。 */
    internal fun adviceFor(code: String?, raw: String): String? = faultOf(code, raw).advice

    /** 签名不一致（同包名不同签名），必须卸载旧版再装。 */
    private fun isSignatureMismatch(code: String?): Boolean =
        code == "INSTALL_FAILED_UPDATE_INCOMPATIBLE" || code == "INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES"

    /**
     * 装包用长超时；就算读超时了也别急着判死 —— 慢电视上 pm install 经常"其实已经装上了"，
     * 只是回包超过了读超时。先回查一次包在不在。
     */
    private fun pmInstall(client: AdbClient, plan: InstallPlan, args: String): String {
        return try {
            client.shell("pm install $args", AdbClient.INSTALL_TIMEOUT_MS)
        } catch (error: AdbException) {
            val installed = runCatching { client.installedVersion(plan.packageName) }.getOrNull()
            if (installed != null) "Success" else throw error
        }
    }

    /**
     * 补库路径再跑 pm：部分厂商固件把 /system/lib 从默认搜索路径里砍掉，
     * 直接跑 pm 会报「CANNOT LINK EXECUTABLE」/「library \"libcutils.so\" not found」，
     * 看着像「这台电视不支持安装」，其实只是环境变量缺了库目录。
     */
    private fun withLibPath(client: AdbClient, plan: InstallPlan, args: String): String {
        val dirs = client.shell("echo /system/lib:/system/lib64:/vendor/lib:/vendor/lib64", AdbClient.PROBE_TIMEOUT_MS).trim()
            .ifBlank { "/system/lib:/system/lib64:/vendor/lib:/vendor/lib64" }
        val cmd = "LD_LIBRARY_PATH=$dirs pm install $args"
        return try {
            client.shell(cmd, AdbClient.INSTALL_TIMEOUT_MS)
        } catch (error: AdbException) {
            val installed = runCatching { client.installedVersion(plan.packageName) }.getOrNull()
            if (installed != null) "Success" else throw error
        }
    }

    /** pm 命令本身跑不起来（缺库/找不到可执行文件）：只有这种情况才值得补库路径重试。 */
    private fun pmCannotRun(result: String): Boolean {
        val t = result.lowercase()
        return "cannot link executable" in t || "library" in t && "not found" in t ||
            "not executable" in t || "permission denied" in t && "pm" in t
    }

    /**
     * 读厂商的「ADB 安装」开关。TCL/雷鸟把 pm 安装整个关掉时，
     * 这些属性就是根因证据（写不进去也能读，读到了就别再白试通道）。
     * 返回 null = 这台电视没有这类开关。
     */
    fun adbInstallLockReason(client: AdbClient): String? {
        val props = listOf(
            "persist.tcl.installapk.enable",
            "persist.tcl.debug.installapk",
            "persist.TCL.debug.installapk",
            "persist.sv.enable_adb_install",
        )
        for (p in props) {
            val v = runCatching { client.shell("getprop $p", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
            if (v.isNotEmpty() && v != "null" && v != "1") {
                return "$p=$v"
            }
            if (v == "1") return null
        }
        return null
    }

    /** 试着打开厂商安装开关（多数固件是只读的，失败不影响后续流程）。 */
    fun tryUnlockAdbInstall(client: AdbClient): Boolean {
        val before = adbInstallLockReason(client) ?: return false
        val key = before.substringBefore('=')
        val set = runCatching { client.shell("setprop $key 1", AdbClient.PROBE_TIMEOUT_MS) }.getOrNull().orEmpty()
        val after = runCatching { client.shell("getprop $key", AdbClient.PROBE_TIMEOUT_MS) }.getOrDefault("").trim()
        val ok = after == "1"
        client.log(
            if (ok) "· 厂商安装开关已打开：$key=1（重启电视后可能被固件改回去）"
            else "· 厂商安装开关写不进去：$key=$after（固件只读，只能走电视自带安装器）" +
                if (set.isNotBlank()) "；返回：${set.trim().take(60)}" else "",
        )
        return ok
    }

    /** pm 抱怨打不开文件：多半是 SELinux 不让 system_server 读 shell 目录。 */
    private fun looksUnreadable(result: String): Boolean {
        val text = result.lowercase()
        return "can't open file" in text || "unable to open file" in text || "cannot open file" in text
    }

    /**
     * 流式安装：让电视自己 cat 出字节直接喂给 pm，不经过任何文件路径。
     * 雷鸟/部分 TCL 的定制 pm 连 /sdcard 都说 Can't open file，只有这条路还通。
     */
    private fun installViaStream(client: AdbClient, plan: InstallPlan, path: String): String {
        val size = plan.apkBytes.size
        if (!isGoodOnDevice(client, plan, path)) {
            return "流式安装失败：电视上的包不完整，先别重复推了"
        }
        return client.shell("cat $path | pm install -r -S $size", AdbClient.INSTALL_TIMEOUT_MS)
    }

    /** 换个位置装：/sdcard/Download 的标签谁都读得到，绕开 /data/local/tmp 的 SELinux 限制。 */
    private fun installFromSdcard(client: AdbClient, plan: InstallPlan): String {
        val path = "/sdcard/Download/orchard-setup.apk"
        // 之前可能已经推过一份到 /sdcard，够好就直接用，不再重复推 4MB。
        if (!isGoodOnDevice(client, plan, path)) {
            client.pushLadder(plan.apkBytes, path)
            runCatching { client.shell("chmod 644 $path") }
        }
        if (!isGoodOnDevice(client, plan, path)) {
            return "推送到 /sdcard 失败：电视上的包不完整"
        }
        return client.shell("pm install -r $path", AdbClient.INSTALL_TIMEOUT_MS)
    }

    /** 电视上那份文件是不是和本地完全一致（wc -c + md5）。FUSE 写入刚落地时可能读不到，重试 3 次、每次 500ms。 */
    private fun isGoodOnDevice(client: AdbClient, plan: InstallPlan, path: String): Boolean {
        repeat(3) {
            if (client.verifyUpload(plan.apkBytes, path) == null) return true
            Thread.sleep(500)
        }
        return false
    }

    /**
     * 会话安装（Android 5+）：install-create → install-write（字节走 shell 管道）→ install-commit。
     * 完全不推文件、不经过 /data/local/tmp，慢电视和 SELinux 严格的机型都稳。
     * 老设备不支持时返回 null，调用方退回到推文件的老路。
     */
    private fun installViaSession(client: AdbClient, plan: InstallPlan): String? {
        // SDK < 23（Android 5.x）的 pm install-create / install-write 流式会话不可靠，
        // 直接跳过，别在它身上浪费一轮。走下面的推文件老路。
        if (client.sdkInt() in 1..22) return null
        val size = plan.apkBytes.size
        val create = runCatching { client.shell("pm install-create -r -S $size", AdbClient.PROBE_TIMEOUT_MS) }
            .getOrElse {
                client.log("· 会话安装没开始：${it.message ?: it.javaClass.simpleName}")
                return null
            }
        val sessionId = Regex("\\[(\\d+)\\]").find(create)?.groupValues?.getOrNull(1)
        if (sessionId == null) {
            client.log("· 会话安装不可用（install-create 返回：${create.trim().take(100).ifBlank { "空" }}）")
            return null
        }
        client.log("· 会话安装：session $sessionId，写入 $size 字节（走 stdin，不落文件）")
        var committed = false
        try {
            val written = client.shellWithInput("pm install-write -S $size $sessionId base.apk -", plan.apkBytes)
            if (!written.contains("Success", ignoreCase = true)) {
                client.log("· 会话写入失败：${written.trim().take(140).ifBlank { "无输出" }}")
                runCatching { client.shell("pm install-abandon $sessionId", AdbClient.PROBE_TIMEOUT_MS) }
                return written
            }
            client.log("· 会话写入完成，开始提交")
            val commit = client.shell("pm install-commit $sessionId", AdbClient.INSTALL_TIMEOUT_MS)
            committed = commit.contains("Success", ignoreCase = true)
            client.log(if (committed) "· 会话提交成功" else "· 会话提交失败：${commit.trim().take(140).ifBlank { "无输出" }}")
            if (!committed) runCatching { client.shell("pm install-abandon $sessionId", AdbClient.PROBE_TIMEOUT_MS) }
            return commit
        } catch (error: Exception) {
            client.log("· 会话安装中断：${error.message ?: error.javaClass.simpleName}")
            runCatching { client.shell("pm install-abandon $sessionId", AdbClient.PROBE_TIMEOUT_MS) }
            throw error
        }
    }

    /**
     * 校验器不是安装器：TCL/雷鸟的包校验是独立服务（如 com.tcl.packageinstaller.service.renew），
     * 之前只 pm disable 安装器界面，校验器照拦不误。这里把名字里带 verif/installer 的包全列出来，
     * 逐个临时停用，装完由 restorePackages 恢复。返回真正停用成功的包名。
     */
    private fun disableVerifierPackages(client: AdbClient): List<String> {
        val keys = listOf("verif", "packageinstaller", "certinstaller", "installer")
        val listed = runCatching { client.shell("pm list packages 2>/dev/null") }.getOrDefault("")
        val candidates = listed.lineSequence()
            .map { it.removePrefix("package:").trim() }
            .filter { it.isNotBlank() && it != "app.orchard.manager" }
            .filter { p -> keys.any { p.lowercase().contains(it) } }
            .distinct()
            .toList()
        if (candidates.isEmpty()) {
            client.log("· 没找到独立的校验器包，只关系统开关")
            return emptyList()
        }
        val disabled = mutableListOf<String>()
        for (p in candidates) {
            val out = runCatching { client.shell("pm disable-user --user 0 $p") }.getOrDefault("")
            if (out.contains("new state", true) || out.contains("disabled", true)) {
                disabled += p
            }
        }
        client.log("· 临时停用校验器：${disabled.joinToString("、").ifBlank { "一个都没停成功" }}")
        return disabled
    }

    private fun restorePackages(client: AdbClient, packages: List<String>) {
        for (p in packages) runCatching { client.shell("pm enable $p") }
        if (packages.isNotEmpty()) client.log("· 校验器已恢复：${packages.joinToString("、")}")
    }

    /**
     * 签名不一致（同包名不同签名）：卸载旧版装新版。
     * 兜底判断放宽：homePackages 为空、或只剩目标包自己时也允许卸（竞品 guard 迁移场景），
     * 只要先确认新包已完整落到设备、并保留旧版备份。
     */
    private fun installByReplacing(client: AdbClient, plan: InstallPlan, path: String, failureReason: String = ""): String {
        // 保险：固件拒收桌面属性包不是签名冲突，绝不卸载（正常流程已在 install() 拦截，这里防别处直接调进来）。
        if (isFirmwareLauncherBlock(failureReason)) {
            client.log("· 固件只允许厂商签名的桌面应用（不是签名冲突），不卸载旧版")
            return "固件只允许厂商签名的桌面应用（不是签名冲突）"
        }
        val pkg = plan.packageName
        // 桌面类包（launcher）永不自动卸载：固件禁止第三方 launcher 时卸了也装不上，纯摧毁用户现状。
        if (pkg in LAUNCHER_PACKAGES) {
            client.log("· $pkg 是桌面类应用，签名不一致也不自动卸载（要换签名请先在「卸载橙龙桌面」里显式卸载）")
            return "桌面类应用签名不一致，不自动卸载"
        }
        val homes = runCatching { client.homePackages() }.getOrDefault(emptyList())
        val otherHome = homes.firstOrNull { it != pkg && it != "com.ts.launcher" }
        // 卸载前先备份旧版 APK，装坏了能滚回去（backupApk 内部会写失败原因）。
        val backup = client.backupApk(pkg)
        if (backup != null) client.log("· 旧版已备份到 $backup（装坏了能滚回去）")

        // 卸载前记现场，给排查用（不靠用户自述）。
        val beforeList = runCatching { client.shell("pm list packages $pkg").trim() }.getOrDefault("")
        val beforeDump = runCatching { client.shell("dumpsys package $pkg 2>/dev/null | grep -E 'versionName|codePath|firstInstallTime'").trim() }.getOrDefault("")
        client.log("· 卸载前现场：${beforeList.ifBlank { "pm 没列出" }}")
        if (beforeDump.isNotBlank()) client.log("· 旧包信息：${beforeDump.lineSequence().joinToString(" ").take(240)}")
        val beforeCodePath = Regex("codePath=([^ ]+)").find(beforeDump)?.groupValues?.getOrNull(1)

        when {
            otherHome != null -> client.log("· 检测到签名不一致，电视上还有 $otherHome 兜底，先卸载旧版再装")
            homes.isEmpty() -> client.log("· 检测到签名不一致；这台电视现在没有任何桌面应用，卸载不会影响主页键")
            else -> {
                // 只剩目标包自己一个 HOME（竞品 guard 迁移场景）：先确认新包已完整落到设备，再卸。
                if (client.verifyUpload(plan.apkBytes, path) != null) {
                    return "签名不一致，且电视上只有旧桌面一个 HOME，新包也没能完整落到设备（旧版备份在 ${backup ?: "无"}），不敢卸载"
                }
                client.log("· 检测到签名不一致；电视上只有旧桌面一个 HOME，卸载到装好之间主页键会短暂没反应，装好立即恢复")
            }
        }

        // 卸载：先 pm uninstall；失败或卸载后仍在，再试 --user 0。
        var uninstall = runCatching { client.shell("pm uninstall $pkg", AdbClient.INSTALL_TIMEOUT_MS) }.getOrDefault("")
        if (!uninstall.contains("Success", true) || client.isPackageInstalled(pkg)) {
            client.log("· 普通卸载没成功（${uninstall.trim().take(80).ifBlank { "无输出" }}），改试 --user 0")
            uninstall = runCatching { client.shell("pm uninstall --user 0 $pkg", AdbClient.INSTALL_TIMEOUT_MS) }.getOrDefault("")
        }

        // 卸载后必须回查：还在就不能装。
        if (client.isPackageInstalled(pkg)) {
            val afterDump = runCatching { client.shell("dumpsys package $pkg 2>/dev/null | grep -E 'codePath'").trim() }.getOrDefault("")
            val codePath = Regex("codePath=([^ ]+)").find(afterDump)?.groupValues?.getOrNull(1) ?: beforeCodePath
            val romHint = if (uninstall.contains("Success", true) && codePath != null && (codePath.startsWith("/system/") || codePath.startsWith("/data/app/"))) "；uninstall 说成功却还在，多半是 ROM 的「应用恢复/净化」在装回去" else ""
            return "旧版 Aerial 卸不掉（可能是系统预装或 ROM 锁住），请在电视 设置 → 应用 里手动卸载后再装。codePath=${codePath ?: "读不到"}$romHint（旧版备份在 ${backup ?: "无"}）"
        }
        client.log("· 旧版已卸载（已回查确认不在）")

        // 装新版，装完回查 package 在不在 + 版本号。
        val installed = client.shell("pm install -r $path", AdbClient.INSTALL_TIMEOUT_MS)
        if (client.isPackageInstalled(pkg)) {
            val newVersion = client.installedVersion(pkg)
            client.log("· 装完回查：$pkg 已在，版本 ${newVersion ?: "读不到"}")
        } else {
            client.log("· 装完回查：$pkg 还是不在（装失败？），旧版备份在 ${backup ?: "无"}")
        }
        return installed
    }

    /**
     * 安装命令自检：先跑一条最简单的 pm 命令，确认 pm 本身能起来、能回话。
     * 返回 null = 正常；非 null = 问题描述（缺库、找不到可执行文件、权限被拦）。
     */
    fun pmSelfCheck(client: AdbClient): String? {
        val probes = listOf("pm path android", "pm list packages android", "cmd package path android")
        val outputs = probes.map { runCatching { client.shell(it, AdbClient.PROBE_TIMEOUT_MS) }.getOrElse { e -> "ERR:${e.message ?: e.javaClass.simpleName}" } }
        // 任意一条给出像样的回答，就说明 pm 是活的。
        val ok = outputs.any { out ->
            !out.startsWith("ERR:") && (out.contains("package:") || out.contains("package:android") || out.contains("android"))
        }
        if (ok) return null
        val noise = outputs.joinToString(" | ") { it.trim().take(80) }
        val reason = when {
            outputs.any { pmCannotRun(it) } -> "pm 起不来（缺库路径：$noise）"
            outputs.any { it.contains("Permission", true) || it.contains("denied", true) } -> "pm 被权限拦了（$noise）"
            outputs.all { it.startsWith("ERR:") } -> "pm 命令没回话（$noise）"
            else -> "pm 没有正常输出（$noise）"
        }
        return reason
    }

    /** 装完二次核对：包在不在、versionCode 对不对。返回 null = 真装上了。 */
    private fun verifyInstalled(client: AdbClient, plan: InstallPlan): String? {
        if (!runCatching { client.isPackageInstalled(plan.packageName) }.getOrDefault(false)) {
            return "${plan.packageName} 回查不到，装完没落地"
        }
        // 刚装完那一瞬间版本号可能读不到（pm 还在提交、电视卡）：重读几次再下结论。
        // 读不到只能算「待确认」，不能因为读空就放行成核对通过。
        val (name, code) = readInstalledVersion(client, plan.packageName)
        if (plan.versionCode > 0) {
            if (code == null) {
                return "包在，但重读三次仍读不到 versionCode，安装结果待确认（不能算已确认成功）"
            }
            if (code != plan.versionCode) {
                return "回查到的 versionCode 是 $code，不是计划的 ${plan.versionCode}（老版本还在，这次是假成功）"
            }
        }
        if (plan.versionName.isNotBlank() && name != null && name != plan.versionName && plan.versionCode <= 0) {
            return "回查到的 versionName 是 $name，不是计划的 ${plan.versionName}"
        }
        return null
    }

    /** 版本号重读：刚装完的电视常有一小段读不到版本的窗口，三次足够，别在成功路径上磨太久。 */
    private fun readInstalledVersion(client: AdbClient, pkg: String): Pair<String?, Long?> {
        var last: Pair<String?, Long?>? = null
        repeat(3) { attempt ->
            val info = runCatching { client.installedVersionInfo(pkg) }.getOrNull()
            if (info?.second != null) return info
            last = info
            if (attempt < 2) Thread.sleep(400)
        }
        return last ?: (null to null)
    }

    fun install(client: AdbClient, plan: InstallPlan): String {
        // 假成功识别：pm 可能报 Success 但包根本没装上（部分 buggy ROM）。真装上了才算数。
        fun reallyInstalled(): Boolean = runCatching { client.isPackageInstalled(plan.packageName) }.getOrDefault(false)
        // 二次核对也算成功条件：报成功 + 包在 + versionCode 对得上，三条齐了才算装上。
        fun verified(): String? = verifyInstalled(client, plan)

        // ① 安装命令自检：pm 起不来时先给结论，别在死命令上把每条路都试一遍。
        val pmProblem = pmSelfCheck(client)
        if (pmProblem == null) {
            client.log("· 安装命令自检通过（pm 能正常回话）")
        } else {
            client.log("· 安装命令自检没通过：$pmProblem")
            client.log("· 先补库路径（LD_LIBRARY_PATH）再装，会话安装这条先跳过")
        }

        // 先走会话安装：最快，也最不容易被固件卡住。pm 自检没过就没必要试。
        if (pmProblem == null) {
            val sessionResult = runCatching { installViaSession(client, plan) }
            val done0 = if (acceptsPackage(plan.spec, plan.packageName)) "✓ ${plan.spec.name} ${plan.versionName} 装好了 · 老铁可以用了" else "✓ ${plan.spec.name} ${plan.versionName} 装好了"
            sessionResult.getOrNull()?.let { result ->
                if (result.contains("Success", ignoreCase = true) && reallyInstalled()) {
                    val problem = verified()
                    if (problem == null) {
                        installedNote = "session"
                        return finish(client, plan, done0)
                    }
                    client.log("✗ 会话安装报成功但二次核对不过：$problem")
                }
                // 会话安装明确失败（不是不支持）：把原因记下来，继续走推文件的老路
                if (!result.contains("Unknown", ignoreCase = true) && !result.contains("not found", ignoreCase = true)) {
                    sessionFailure = explainInstall(parseInstall(result).code, result)
                }
            }
        }

        // 厂商把 pm 安装关了（TCL/雷鸟常见）：先读开关、试一次打开，读到了就直接给结论，
        // 别让用户以为「是传输坏了」。
        runCatching {
            if (adbInstallLockReason(client) != null) {
                client.log("· 这台电视的固件关掉了 ADB 安装（厂商开关）")
                tryUnlockAdbInstall(client)
            }
        }

        val remotePath = "${client.pickWritableDir()}/orchard-manager.apk"
        val pushedPath = client.pushLadder(plan.apkBytes, remotePath)
        // 有些固件推上去是 600，pm 以 shell 身份读不到：先补一次 644。/data 写不进时 pushLadder 会改推 /sdcard，用实际路径。
        runCatching { client.shell("chmod 644 $pushedPath") }
        try {
            val failures = mutableListOf<String>()
            fun succeeded(result: String): Boolean {
                if (!parseInstall(result).success) return false
                if (!reallyInstalled()) {
                    client.log("✗ 假成功：pm 说装上了，但 ${plan.packageName} 根本不在电视上")
                    return false
                }
                val problem = verified()
                if (problem != null) {
                    client.log("✗ 假成功：$problem")
                    return false
                }
                return true
            }
            val done = if (acceptsPackage(plan.spec, plan.packageName)) "✓ ${plan.spec.name} ${plan.versionName} 装好了 · 老铁可以用了" else "✓ ${plan.spec.name} ${plan.versionName} 装好了"

            var result = pmInstall(client, plan, "-r $pushedPath")
            if (succeeded(result)) return finish(client, plan, done)
            val firstCode = parseInstall(result).code
            failures += explainInstall(firstCode, result)

            // 固件拒收桌面属性包（TCL 只认厂商签名的 launcher）：不是签名冲突，绝不卸载，抛给上层转 guard。
            if (isFirmwareLauncherBlock(result)) {
                throw AdbException(result.trim().ifBlank { "固件拒收桌面属性包" })
            }

            // 签名不一致（同包名不同签名）：先确认还有别的桌面，再卸载旧版装新版。
            if (isSignatureMismatch(firstCode)) {
                val replaced = runCatching { installByReplacing(client, plan, pushedPath, result) }.getOrElse { it.message ?: "卸载重装失败" }
                if (succeeded(replaced)) return finish(client, plan, done)
                failures += replaced.trim().ifBlank { "卸载旧版重装也没成功" }
            }

            // 未知来源安装锁：把 install_non_market_apps / install_unknown_sources 打开再试（老固件认这个）。
            if (firstCode == "INSTALL_FAILED_USER_RESTRICTED" || failures.any { it.contains("未知来源", true) || it.contains("家长锁", true) }) {
                val unknownBefore = runCatching { client.shell("settings get secure install_non_market_apps").trim() }.getOrNull()
                runCatching { client.shell("settings put secure install_non_market_apps 1") }
                runCatching { client.shell("settings put secure install_unknown_sources 1") }
                result = pmInstall(client, plan, "-r $pushedPath")
                if (succeeded(result)) {
                    restoreUnknownSource(client, unknownBefore)
                    return finish(client, plan, done)
                }
                failures += result.trim().ifBlank { "打开未知来源后仍然失败" }
                restoreUnknownSource(client, unknownBefore)
            }

            // pm 说打不开文件：SELinux 不让它读 /data/local/tmp，换 /sdcard/Download 再装一次。
            if (looksUnreadable(result)) {
                val fromSd = runCatching { installFromSdcard(client, plan) }.getOrElse { it.message ?: "改用 /sdcard 安装失败" }
                if (succeeded(fromSd)) return finish(client, plan, done)
                failures += fromSd.trim().ifBlank { "改用 /sdcard 安装也没成功" }
                if (looksUnreadable(fromSd)) {
                    // 连 /sdcard 都读不了：走流式安装，让电视自己 cat 出来喂给 pm。
                    val streamed = runCatching {
                        installViaStream(client, plan, "/sdcard/Download/orchard-setup.apk")
                    }.getOrElse { it.message ?: "流式安装失败" }
                    if (succeeded(streamed)) return finish(client, plan, done)
                    failures += streamed.trim().ifBlank { "流式安装也没成功" }
                }
            }

            // 校验器拦截（TCL/雷鸟这类最常见）：拦的是独立的校验服务，不是安装器界面。
            // 关系统开关 + 临时停用所有名字像校验器的包，再依次试三条绕过它的路。
            // 注意用 any：中间可能已经插了 /sdcard 那条尝试，last() 就不一定是原始失败了。
            if (failures.any { it.contains("校验器", true) }) {
                val vBefore = runCatching { client.shell("settings get global verifier_verify_adb_installs").trim() }.getOrNull()
                val pvBefore = runCatching { client.shell("settings get global package_verifier_enable").trim() }.getOrNull()
                runCatching { client.shell("settings put global verifier_verify_adb_installs 0") }
                runCatching { client.shell("settings put global package_verifier_enable 0") }
                // 回查：开关到底改没改，客户发回来的日志里要有这一行，不然永远在猜。
                val vAfter = runCatching { client.shell("settings get global verifier_verify_adb_installs").trim() }.getOrDefault("")
                val pvAfter = runCatching { client.shell("settings get global package_verifier_enable").trim() }.getOrDefault("")
                client.log("· 校验器开关：verifier_verify_adb_installs=$vAfter package_verifier_enable=$pvAfter")
                val disabledPkgs = runCatching { disableVerifierPackages(client) }.getOrDefault(emptyList())
                try {
                    // 路 1：会话安装（字节从 stdin 进 pm，system_server 不读文件）
                    val bySession = runCatching { installViaSession(client, plan) }.getOrNull()
                    if (bySession != null && succeeded(bySession)) return finish(client, plan, done)
                    if (bySession != null) failures += bySession.trim().ifBlank { "关掉校验器后会话安装仍然失败" }

                    // 路 2：电视自己 cat 出来喂给 pm —— 不走 fopen(path)，绕开「system_server 读不了 fuse」的 SELinux 拦截。
                    // 这台 TCL 上 /data/local/tmp 是可写的（包已经推在那里），所以 cat 得出来。
                    client.log("· 改用电视自己 cat 喂给 pm（不走文件路径）")
                    val byCat = runCatching { installViaStream(client, plan, pushedPath) }.getOrNull()
                    if (byCat != null && succeeded(byCat)) return finish(client, plan, done)
                    if (byCat != null) failures += byCat.trim().ifBlank { "cat 流式安装也没成功" }

                    // 路 3：直接给路径
                    result = pmInstall(client, plan, "-r $pushedPath")
                    if (succeeded(result)) return finish(client, plan, done)
                    failures += result.trim().ifBlank { "停掉校验器后仍然失败" }
                } finally {
                    runCatching { restoreVerifier(client, vBefore ?: "null", pvBefore) }
                    runCatching { restorePackages(client, disabledPkgs) }
                }
            }

            // 多数固件（海信、创维、小米等）在装包前会走一遍校验器；先把 ADB 安装校验关掉再试一次。
            val verifierBefore = runCatching { client.shell("settings get global verifier_verify_adb_installs").trim() }.getOrNull()
            val packageVerifierBefore = runCatching { client.shell("settings get global package_verifier_enable").trim() }.getOrNull()
            if (verifierBefore != null) {
                // 开关改过就一定要还原：安装中途抛异常（断线、超时）时也必须走回还原，
                // 否则电视会一直停在「校验器关了」的状态，用户下次装别的 App 行为就不一样了。
                try {
                    runCatching { client.shell("settings put global verifier_verify_adb_installs 0") }
                    runCatching { client.shell("settings put global package_verifier_enable 0") }
                    result = pmInstall(client, plan, "-r $pushedPath")
                    if (succeeded(result)) return finish(client, plan, done)
                    failures += result.trim().ifBlank { "关掉校验器后仍然失败" }
                } finally {
                    runCatching { restoreVerifier(client, verifierBefore, packageVerifierBefore) }
                }
            }

            // TCL 安装配置解锁：有这个 provider 的固件先读原值备份、临时放开安装策略再试一次，
            // 装完（成功或失败）必须恢复原值。接口不存在就跳过，不算失败。
            val tclConfigBefore = readTclInstallConfig(client)
            if (tclConfigBefore != null) {
                client.log("· 检测到 TCL 安装配置接口，临时放开安装限制（装完恢复）")
                unlockTclInstallConfig(client)
                try {
                    result = pmInstall(client, plan, "-r $pushedPath")
                    if (succeeded(result)) return finish(client, plan, done)
                    failures += result.trim().ifBlank { "TCL 解锁后仍然失败" }
                } finally {
                    restoreTclInstallConfig(client, tclConfigBefore)
                    client.log("· TCL 安装配置已恢复")
                }
            }

            // 覆盖安装降级（电视上装的是更高版本时）。
            result = pmInstall(client, plan, "-r -d $pushedPath")
            if (succeeded(result)) return finish(client, plan, done)
            failures += result.trim().ifBlank { "允许降级后仍然失败" }

            // pm 命令本身跑不起来（缺库/找不到可执行文件）：补库路径再试两次。
            if (failures.any { pmCannotRun(it) }) {
                client.log("· 这台电视的 pm 起不来（缺库路径），补上 LD_LIBRARY_PATH 再试")
                val withLib = runCatching { withLibPath(client, plan, "-r $pushedPath") }
                    .getOrElse { it.message ?: "补库路径后仍然失败" }
                if (succeeded(withLib)) return finish(client, plan, done)
                failures += withLib.trim().ifBlank { "补库路径后仍然失败" }
                val withLibSd = runCatching { withLibPath(client, plan, "-r /sdcard/Download/orchard-setup.apk") }
                    .getOrElse { it.message ?: "补库路径装 /sdcard 仍然失败" }
                if (succeeded(withLibSd)) return finish(client, plan, done)
                failures += withLibSd.trim().ifBlank { "补库路径装 /sdcard 仍然失败" }
            }

            val summary = failures.distinct().joinToString("；").take(300)
            val hint = runCatching { adviceFor(firstCode, result) }.getOrNull()
            throw AdbException("安装没成功：$summary" + if (hint != null) "（下一步：$hint）" else "")
        } finally {
            runCatching { client.shell("rm -f $pushedPath") }
        }
    }

    /**
     * TCL 安装配置解锁开关（社区实测）：部分 TCL/雷鸟固件有安装白名单策略接口，
     * 写入 enable=true + 空黑名单会临时放开 ADB 安装，装完必须恢复原值。
     * 接口不存在就跳过（返回 null），绝不把「没有这个 provider」当失败。
     * 参考竞品同款思路；provider 不存在就完全不碰，不存在机型误伤。
     */
    private val tclInstallConfigUri = "content://com.tcl.providers.config/InstallConfig"

    /** 读原值；null 表示这台电视没有这个接口（跳过），非空字符串表示有（即使读回空也算有）。 */
    private fun readTclInstallConfig(client: AdbClient): String? {
        val out = runCatching {
            client.shell("content query --uri $tclInstallConfigUri --projection config_content", AdbClient.PROBE_TIMEOUT_MS).trim()
        }.getOrNull() ?: return null
        if (out.contains("No such provider", true) || out.contains("Unknown URI", true) ||
            out.contains("does not exist", true) || out.contains("not found", true) || out.contains("Exception", true)
        ) return null
        return out
    }

    private fun unlockTclInstallConfig(client: AdbClient) {
        // 空黑名单 + 开白名单策略，和社区那套一致；用了单引号包 JSON，避免 shell 把它拆开。
        val json = "{\"enable\":\"true\",\"strategies\":[{\"name\":\"safeStrategy\",\"enable\":\"true\",\"priority\":\"0\"},{\"name\":\"blackListStrategy\",\"enable\":\"true\",\"packages\":[],\"priority\":\"1\"}]}"
        runCatching { client.shell("content update --uri $tclInstallConfigUri --bind config_content:s:'$json'", AdbClient.PROBE_TIMEOUT_MS) }
    }

    private fun restoreTclInstallConfig(client: AdbClient, before: String) {
        // 原值是 content query 的整行（形如 "Row: 0 config_content=xxx"），尽量提取原始 config_content；
        // 提不出来就写回 false（竞品同款兜底），绝不让电视停在「已解锁」状态。
        val raw = before.substringAfter("config_content=", "").trim()
        val value = raw.ifBlank { "false" }
        val quoted = if (value.startsWith("'") && value.endsWith("'")) value else "'$value'"
        runCatching { client.shell("content update --uri $tclInstallConfigUri --bind config_content:s:$quoted", AdbClient.PROBE_TIMEOUT_MS) }
    }

    private fun restoreVerifier(client: AdbClient, verifier: String, packageVerifier: String?) {
        runCatching { if (verifier != "null" && verifier.isNotBlank()) client.shell("settings put global verifier_verify_adb_installs $verifier") else client.shell("settings delete global verifier_verify_adb_installs") }
        runCatching { if (packageVerifier != null && packageVerifier != "null" && packageVerifier.isNotBlank()) client.shell("settings put global package_verifier_enable $packageVerifier") else client.shell("settings delete global package_verifier_enable") }
    }

    private fun restoreUnknownSource(client: AdbClient, before: String?) {
        runCatching {
            if (before != null && before != "null" && before.isNotBlank()) client.shell("settings put secure install_non_market_apps $before")
            else client.shell("settings delete secure install_non_market_apps")
        }
    }

    private fun finish(client: AdbClient, plan: InstallPlan, done: String): String {
        // 紧急复原后包可能被 pm disable 过，装完确保重新启用（纯尽力），否则 am start 会报 not enabled。
        runCatching { client.shell("pm enable ${plan.packageName}") }
        if (plan.spec.action == InstallAction.ENABLE_IME) client.shell("ime enable com.android.tvremoteime/.IMEService")
        // 预编译：装完立刻 AOT 一遍，首启不用边解释边跑，电视上不卡（debug 版不预编译会明显卡）。
        runCatching { client.shell("cmd package compile -m speed -f ${plan.packageName}", AdbClient.INSTALL_TIMEOUT_MS) }
        return done
    }

    /** 自动装不上时的兜底：把安装包放到电视的 Download 目录，等系统安装器去装。 */
    fun stageForManualInstall(client: AdbClient, plan: InstallPlan): String {
        val name = "${plan.spec.packageName}-${plan.versionName}.apk".replace(Regex("[^A-Za-z0-9._-]"), "_")
        val path = "/sdcard/Download/$name"
        client.pushLadder(plan.apkBytes, path)
        // 坏包绝对不能拿去给电视安装器：它只会卡在"正在安装…"或者报解析失败，
        // 用户还以为是电视的问题。这里再核对一次，对不上就明确拒绝。
        if (!isGoodOnDevice(client, plan, path)) {
            throw AdbException("安装包没完整传到电视（$path），别用它安装：这台电视的 ADB 传输不稳定，换台手机重试")
        }
        // 传输通道写进来的文件属主/权限可能不对，安装器读不到就「静默不弹」，先放权。
        runCatching { client.shell("chmod 644 $path") }
        markMediaScanned(client, path)
        return path
    }

    /**
     * 让电视的媒体库登记这个安装包。
     * 按 MediaStore 列目录的文件管理器（TCL 的「多媒体中心 → 下载」就是这样）看不到刚推上去的文件，
     * 必须扫一遍才会出现。新老系统各试一条，两条都没成也照样往下走，只是文案里给兜底说法。
     */
    private fun markMediaScanned(client: AdbClient, path: String) {
        val commands = listOf(
            "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$path",
            "cmd media scanner scan $path",
        )
        for (command in commands) {
            val out = runCatching { client.shell(command, 15_000).trim() }.getOrDefault("")
            val failed = out.contains("Error", true) || out.contains("Unknown command", true) ||
                out.contains("not found", true) || out.contains("Exception", true)
            if (!failed) {
                client.log("✓ 已让电视媒体库认得这个包")
                return
            }
        }
        client.log("· 媒体库没登记上（电视可能要晚一点才在「下载」里显示这个包）")
    }

    /** /sdcard 上已校验的包先试静默安装：chmod 644 → pm install -r -g → 失败不带 -g 再试。成功返回 true。 */
    fun silentInstallFromSdcard(client: AdbClient, plan: InstallPlan, path: String): Boolean {
        runCatching { client.shell("chmod 644 $path") }
        for (arg in listOf("-r -g $path", "-r $path")) {
            val out = runCatching { client.shell("pm install $arg", AdbClient.INSTALL_TIMEOUT_MS).trim() }.getOrDefault("")
            val ok = out.contains("Success", true) || runCatching { client.isPackageInstalled(plan.packageName) }.getOrDefault(false)
            if (ok) {
                // 报成功也要回查版本：部分固件 pm 回 Success 但装的还是老版本。
                val problem = verifyInstalled(client, plan)
                if (problem == null) {
                    client.log("✓ 从 /sdcard 静默装成功")
                    return true
                }
                client.log("✗ /sdcard 静默装报成功但二次核对不过：$problem")
            }
            client.log("· 静默装失败（pm install $arg）：${out.take(160).ifBlank { "无输出" }}")
        }
        return false
    }

    private fun readNativeAbis(bytes: ByteArray): Set<String> = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64").filter { bytes.toString(Charsets.ISO_8859_1).contains("lib/$it/") }.toSet()
    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun formatBytes(bytes: Long): String = when { bytes >= 1024 * 1024 * 1024 -> "%.1f GB".format(bytes / 1024.0 / 1024 / 1024); bytes >= 1024 * 1024 -> "%.0f MB".format(bytes / 1024.0 / 1024); else -> "%.0f KB".format(bytes / 1024.0) }
}

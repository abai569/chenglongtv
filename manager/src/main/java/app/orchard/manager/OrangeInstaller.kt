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
private val LAUNCHER_PACKAGES = setOf("app.orchard.tv", "app.orchard.tv.lite", "com.ts.launcher")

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

    val catalog = listOf(
        SoftwareSpec("橙龙桌面", "1.4.6", "app.orchard.tv", "orchard-tv-standard-release.apk", "626cf9d4d07ea960e5eeddc64ab366cb469e115459b04ffd40ae416097c1a856", 21, setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"), InstallAction.NONE, 148L),
        SoftwareSpec("橘果TV", "3.2.4", "com.juguo.tv", "juguo-tv-3.2.4.apk", "0e6715ba50b3de408bb4c1ad2b8efdb284c10c02b8dddf0fd53b6e1b143834a0", 19, emptySet(), InstallAction.NONE, 324L),
        SoftwareSpec("橙龙输入法", "2.7.9", "com.android.tvremoteime", "chenglong-ime-2.7.9.apk", "71111b1bc6ee355b609ef3b7978a2ea101da01ccec90c097ca4e814fcf5a29af", 21, setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"), InstallAction.ENABLE_IME, 20709L),
        // 小白文件管理器：电视上没文件管理器时用它装 U 盘里的 APK（纯在线分发，不内置）。
        SoftwareSpec("小白文件管理器", "2.8.0", "com.xiaobaifile.tv", "xiaobai-file-2.8.0.apk", "443e088719041cc8938d05338f9f96fc06740444499e3c5abe449981022edf37", 14, emptySet(), InstallAction.NONE, 45L),
        // 答题解锁：装完要把权限全部放行 —— TCL 拿不到悬浮窗权限的话，后台根本拉不起答题页。
        SoftwareSpec("答题解锁", "1.0.2", "com.datitv.app", "datitv-1.0.2.apk", "539b619cc1adbc2b54c8fb9642867675dc52ab3b16c4dfeda9f20885faf6e745", 14, emptySet(), InstallAction.GRANT_ALL, 177L),
    )

    /** Lite 版：minSdk 14，给 Android 4.x 用（标准版 minSdk 21，4.x 装不上）。 */
    val desktopLite = SoftwareSpec(
        "橙龙桌面 Lite",
        "1.4.6",
        "app.orchard.tv.lite",
        "orchard-tv-lite.apk",
        "f4487ff330beac2dce2dc7496d62224f98aa143e84ef8e513b2f1bb6de35bc2d",
        14,
        emptySet(),
        InstallAction.NONE,
        146L,
    )

    /**
     * guard 版：和标准版同包名、同签名、同 versionCode，只是 manifest 里没有 HOME 声明。
     * 专门给「拒收带桌面属性安装包」的国产固件（部分 TCL / 海信）兜底：
     * 装上去以后它不是桌面，只能靠守护服务把前台顶住，所以装完不能再走「设默认桌面」。
     * 两者同版本号，装错方向可以直接互相覆盖回来。
     */
    val desktopGuard = SoftwareSpec(
        "橙龙桌面 guard 版",
        "1.4.6-guard",
        "app.orchard.tv",
        "orchard-tv-guard-release.apk",
        "5bf1ea411710126bb14ee265fb1a59c0d59412311f8d926c2d6edd2e7a5bc3f7",
        21,
        setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"),
        InstallAction.NONE,
        148L,
    )

    /** 按电视的 Android 版本挑桌面包：SDK < 21（4.x）只能用 Lite。 */
    fun desktopSpecFor(sdk: Int): SoftwareSpec = if (sdk in 1..20) desktopLite else catalog[0]

    fun readPlan(context: Context, spec: SoftwareSpec): InstallPlan {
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
            if (info.packageName != spec.packageName) throw AdbException("下载的包不是${spec.name}（实际包名 ${info.packageName}）")
            val sha = sha256(bytes)
            InstallPlan(spec, bytes, sha, info.versionName ?: "未知", if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong(), info.packageName, readNativeAbis(bytes), spec.minSdk)
        } finally { temp.delete() }
    }

    fun validate(plan: InstallPlan, device: DeviceInfo): String? {
        if (plan.packageName != plan.spec.packageName) return "APK 包名不正确：${plan.packageName}"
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

    /** 把 INSTALL_* 码翻成人话，日志里不用再贴一坨英文。 */
    private fun explainInstall(code: String?, raw: String): String = when (code) {
        "INSTALL_FAILED_UPDATE_INCOMPATIBLE" -> "电视上装过同包名、但签名不同的版本；必须卸载旧版再装（卸载会清数据）"
        "INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES" -> "安装包的签名和电视上已装的同名应用对不上，需要卸载旧版再装"
        "INSTALL_FAILED_VERSION_DOWNGRADE" -> "电视上的版本比这个新，系统不让降级"
        "INSTALL_FAILED_VERIFICATION_FAILURE" -> "电视的安装校验器拦下了，需要临时停用系统安装器"
        "INSTALL_FAILED_INSUFFICIENT_STORAGE" -> "电视空间不足"
        "INSTALL_FAILED_OLDER_SDK" -> "电视系统版本太低，装不了这个包（4.x 要用 Lite 版）"
        "INSTALL_FAILED_NO_MATCHING_ABIS" -> "包里的架构和这台电视不匹配"
        "INSTALL_FAILED_USER_RESTRICTED" -> "电视的「允许安装未知来源应用」没开，或者开了家长锁/儿童模式"
        "INSTALL_FAILED_INVALID_APK" -> "安装包本身损坏"
        "INSTALL_FAILED_ALREADY_EXISTS" -> "电视上已经有同名不同签名的应用"
        null -> raw.trim().lineSequence().firstOrNull { it.isNotBlank() }?.take(90) ?: "电视没返回原因"
        else -> ("$code（$raw）").let { if (it.length > 110) it.take(110) + "…" else it }
    }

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

    fun install(client: AdbClient, plan: InstallPlan): String {
        // 假成功识别：pm 可能报 Success 但包根本没装上（部分 buggy ROM）。真装上了才算数。
        fun reallyInstalled(): Boolean = runCatching { client.isPackageInstalled(plan.packageName) }.getOrDefault(false)

        // 先走会话安装：最快，也最不容易被固件卡住。
        val sessionResult = runCatching { installViaSession(client, plan) }
        val done0 = if (plan.packageName.startsWith("app.orchard.tv")) "✓ ${plan.spec.name} ${plan.versionName} 装好了 · 老铁可以用了" else "✓ ${plan.spec.name} ${plan.versionName} 装好了"
        sessionResult.getOrNull()?.let { result ->
            if (result.contains("Success", ignoreCase = true) && reallyInstalled()) {
                installedNote = "session"
                return finish(client, plan, done0)
            }
            // 会话安装明确失败（不是不支持）：把原因记下来，继续走推文件的老路
            if (!result.contains("Unknown", ignoreCase = true) && !result.contains("not found", ignoreCase = true)) {
                sessionFailure = explainInstall(parseInstall(result).code, result)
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
            fun succeeded(result: String) = parseInstall(result).success && reallyInstalled()
            val done = if (plan.packageName.startsWith("app.orchard.tv")) "✓ ${plan.spec.name} ${plan.versionName} 装好了 · 老铁可以用了" else "✓ ${plan.spec.name} ${plan.versionName} 装好了"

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
                runCatching { client.shell("settings put global verifier_verify_adb_installs 0") }
                runCatching { client.shell("settings put global package_verifier_enable 0") }
                result = pmInstall(client, plan, "-r $pushedPath")
                if (succeeded(result)) {
                    restoreVerifier(client, verifierBefore, packageVerifierBefore)
                    return finish(client, plan, done)
                }
                failures += result.trim().ifBlank { "关掉校验器后仍然失败" }
                restoreVerifier(client, verifierBefore, packageVerifierBefore)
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
            throw AdbException("安装没成功：$summary")
        } finally {
            runCatching { client.shell("rm -f $pushedPath") }
        }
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
        return path
    }

    /** /sdcard 上已校验的包先试静默安装：chmod 644 → pm install -r -g → 失败不带 -g 再试。成功返回 true。 */
    fun silentInstallFromSdcard(client: AdbClient, plan: InstallPlan, path: String): Boolean {
        runCatching { client.shell("chmod 644 $path") }
        for (arg in listOf("-r -g $path", "-r $path")) {
            val out = runCatching { client.shell("pm install $arg", AdbClient.INSTALL_TIMEOUT_MS).trim() }.getOrDefault("")
            val ok = out.contains("Success", true) || runCatching { client.isPackageInstalled(plan.packageName) }.getOrDefault(false)
            if (ok) {
                client.log("✓ 从 /sdcard 静默装成功")
                return true
            }
            client.log("· 静默装失败（pm install $arg）：${out.take(160).ifBlank { "无输出" }}")
        }
        return false
    }

    private fun readNativeAbis(bytes: ByteArray): Set<String> = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64").filter { bytes.toString(Charsets.ISO_8859_1).contains("lib/$it/") }.toSet()
    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun formatBytes(bytes: Long): String = when { bytes >= 1024 * 1024 * 1024 -> "%.1f GB".format(bytes / 1024.0 / 1024 / 1024); bytes >= 1024 * 1024 -> "%.0f MB".format(bytes / 1024.0 / 1024); else -> "%.0f KB".format(bytes / 1024.0) }
}

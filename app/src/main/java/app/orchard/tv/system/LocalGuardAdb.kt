package app.orchard.tv.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Base64
import androidx.core.content.ContextCompat
import app.orchard.tv.guard.HomeGuardService
import app.orchard.tv.guard.RevivalListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import android.os.Build
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import kotlin.coroutines.coroutineContext

/** A one-operation client. No caller-supplied host, port or shell command. */
internal object LocalGuardAdb {
    enum class Stage { Connecting, WaitingPermission, Enabling, EnabledUnbound, Bound, PermissionIncomplete, ConnectionFailed, Failed }
    data class Progress(val stage: Stage, val detail: String = "")

    private val operation = kotlinx.coroutines.sync.Mutex()
    private var lastSelfCheck = 0L

    /**
     * 正在等电视上点“允许”的本机 ADB 授权时置 true。
     * 守护在这个窗口里不许把桌面拉回前台，否则系统授权弹窗会被压到后台、用户看不到也点不到。
     */
    @Volatile var awaitingPermission: Boolean = false
        private set

    private val activeSession = java.util.concurrent.atomic.AtomicReference<Session?>(null)

    /**
     * 掐掉正在等待的那次握手。用户重新点配置时必须先走这里：旧的 socket 还挂着，
     * adbd 认为“已经问过这个 key”，新的握手不会再弹授权窗口，表现就是点了没反应。
     */
    fun abortWait() {
        awaitingPermission = false
        runCatching { activeSession.getAndSet(null)?.close() }
    }

    /**
     * Only reuses an already approved ADB key; never opens an authorization dialog at startup.
     *
     * 两个 flavor 都跑（2026-12-05）：标准版同样有这条本机 ADB 通道。固件回收 appops 后，
     * 后台静默自检能把它写回去——这一层（用量统计、通知监听、悬浮窗、自启动）标准版也要，
     * 缺一项就少一条自愈路径。
     */
    suspend fun selfCheck(context: Context) {
        if (!enabled(context) ||
            !app.orchard.tv.guard.GuardSetup.isEnabled(context)) return
        if (context.getSharedPreferences("local_guard_adb", Context.MODE_PRIVATE).getString("private", null) == null) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastSelfCheck != 0L && now - lastSelfCheck < 60_000L) return
        lastSelfCheck = now
        enable(context, interactive = false) { p ->
            app.orchard.tv.system.DiagLog.i("guard local ADB: ${p.stage} ${p.detail}")
        }
    }

    /**
     * 先把电视的 ADB 开关打开，再去连 adbd。
     *
     * 各家固件打开 USB 调试的属性名都不一样，这里照应用管家的命令表抄了一份（通用 / TCL /
     * 创维 / 海信 / 其它）。它没有 root 也能让 TCL 弹出授权窗，靠的就是这些属性对普通 App
     * 可写——写不进去的会返回 Permission denied，忽略即可，不能一条失败就放弃。
     *
     * `sys.adb.authed false` 尤其关键：把「已授权」标记清掉，adbd 才会重新要求授权、重新弹窗。
     *
     * 故意不抄的两类：
     * - `ctl.restart adbd`：会把电脑正在用的调试连接一起断掉，等验证过 setprop 不够再说；
     * - `ro.*`（adb.secure / debuggable）：只读属性，运行时设不动；
     * - `sys.usb.config none/diag`：会改 USB 工作模式，可能影响外设。
     */
    private fun openAdb() {
        val script = listOf(
            "setprop sys.adb.authed false",
            "setprop persist.service.adb.enable 1",
            "setprop persist.sys.adb.enable 1",
            "setprop persist.service.debuggable 1",
            "setprop persist.internet.adb_enable 1",
            "setprop persist.sv.enable_adb_install 1",
            "setprop persist.sv.debug.adb_enable 1",
            "setprop persist.sys.usb.adb on",
            "setprop persist.sys.adb.wiress.enable 1",
            "setprop persist.sys.adb.debug.wiress.enable 1",
            "setprop persist.service.adb.button.visible ON",
            "setprop persist.tcl.installapk.enable 1",
            "setprop persist.adb.tcp.port 5555",
            "setprop persist.adb.tcpip 5555",
            "setprop persist.adb.tcp.timeout 0",
            "setprop service.adb.tls.port 5555",
            "setprop sys.connect.adb.wiress 5555",
            "setprop persist.vendor.usb.config diag,adb",
            "setprop sys.jsbd.apk_verify 1",
        ).joinToString("; ")
        runCatching {
            Runtime.getRuntime().exec(arrayOf("/system/bin/sh", "-c", script)).apply {
                waitFor()
                inputStream.close()
                errorStream.close()
            }
        }.onFailure { DiagLog.i("openAdb failed: ${it.javaClass.simpleName}: ${it.message}") }
    }

    suspend fun enable(context: Context, interactive: Boolean = true, report: suspend (Progress) -> Unit) = withContext(Dispatchers.IO) {
        // 上一次被用户中断时它正卡在等授权，socket 一关协程会走到 finally 释放锁；这里给几秒等它退干净，
        // 否则“重新配置”会在第一行就报“已有守护配置正在执行”，用户还是看到点了没反应。
        val locked = operation.tryLock() ||
            kotlinx.coroutines.withTimeoutOrNull(5_000) { operation.lock(); true } == true
        if (!locked) {
            report(Progress(Stage.Enabling, "已有守护配置正在执行，请稍后再试"))
            return@withContext
        }
        var waiting = false
        // Every stage lands in the diagnostic log, so a wrong verdict on a TV can be traced afterwards.
        val notify: suspend (Progress) -> Unit = { p ->
            app.orchard.tv.system.DiagLog.i("guard local ADB: ${p.stage}" + if (p.detail.isEmpty()) "" else " | ${p.detail}")
            report(p)
        }
        try {
            // 桌面自己已经拿到 WRITE_SECURE_SETTINGS 时，先不碰本机 ADB，直接在桌面里写系统设置：
            // TCL 会在拉起授权窗的瞬间把它收掉，走 ADB 只会停在“等待电视授权”（授权尚未完成，或连接关闭）。
            // 有这个权限就可以直接写系统设置把守护打开，既不用弹窗也不用握手。
            val grantedDirect = ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.WRITE_SECURE_SETTINGS,
            ) == PackageManager.PERMISSION_GRANTED
            if (grantedDirect) {
                notify(Progress(Stage.Enabling, "系统设置权限已授予，先直接在桌面里把守护打开（不走本机 ADB）"))
                runCatching { app.orchard.tv.guard.GuardSetup.ensureEnabled(context) }
                    .onFailure { DiagLog.i("guard config: direct write failed: ${it.message}") }
                var boundDirectly = false
                var waited = 0
                while (waited < 20 && !boundDirectly) {
                    coroutineContext.ensureActive()
                    boundDirectly = isBound(context)
                    if (!boundDirectly) delay(300)
                    waited++
                }
                // 守护开着不等于授权齐全：用量统计、通知监听、悬浮窗、自启动这些是 appops 和
                // 系统白名单里的东西，App 自己没有权限写，只有 ADB 能补。缺了就继续往下走本机
                // ADB（管理器 configureGuard 授的 WRITE_SECURE_SETTINGS 不会带这些 appops，
                // 只靠 App 内脚本就会永远显示缺失）。
                val missing = HomeConfiguration.read(context).checks.filter { it.ok == false }.map { it.id }
                if (missing.isEmpty()) {
                    // 没有缺项：直写这条路就是全部能做的事，不该再去连 ADB——
                    // TCL 上那张授权窗根本不会弹，连上去只会一直挂在「等待电视授权」。
                    notify(
                        when {
                            boundDirectly -> Progress(Stage.Bound, "守护已开启，授权也都齐了")
                            enabled(context) -> Progress(Stage.EnabledUnbound, "守护已写进系统无障碍列表，系统还没完成绑定；按 Home 键试一下，仍不行就重启电视")
                            else -> Progress(Stage.Failed, "守护没有写进系统无障碍列表：桌面权限虽是 granted，但系统拒绝了写入。请到 设置 → 无障碍 手动打开橙龙桌面守护")
                        },
                    )
                    return@withContext
                }
                // 后台静默自检（interactive=false）不能去弹电视上的授权窗，也不能反复去连 ADB：
                // 只在诊断日志里记下缺了什么，等用户点「自动开启桌面守护」再补。
                if (!interactive) {
                    notify(Progress(Stage.Enabling,
                        "守护已开启，还缺 ${missing.joinToString("、")} 授权（等用户手动配置时补）"))
                    return@withContext
                }
                // 守护没绑上时不要转去 ADB：直写已经尽力了，授权窗在 TCL 上根本不弹，
                // 转过去只会让用户多等 10 秒再看到一个更让人困惑的失败。
                if (!boundDirectly) {
                    notify(Progress(Stage.EnabledUnbound,
                        "守护已写进系统无障碍列表，系统还没完成绑定；按 Home 键试一下，仍不行就重启电视"))
                    return@withContext
                }
                notify(Progress(Stage.Enabling,
                    "守护已开启，但还有 ${missing.joinToString("、")} 没授权，正在用本机 ADB 补齐"))
            }
            notify(Progress(Stage.Connecting))
            // 先开 ADB 再连：adbd 没起来、或者还记着上次的授权，直接连是弹不出窗的。
            if (interactive) openAdb()
            Session(context).use { session ->
                activeSession.set(session)
                session.connect(interactive) {
                    waiting = true
                    awaitingPermission = true
                    notify(Progress(Stage.WaitingPermission))
                }
                awaitingPermission = false
                waiting = false
                coroutineContext.ensureActive()
                notify(Progress(Stage.Enabling, "正在授予系统设置权限并配置守护"))
                val pkg = context.packageName
                val component = ComponentName(context, HomeGuardService::class.java).flattenToString()
                // 通知监听（被强杀后由系统重绑复活）。类名前缀是 app.orchard.tv（namespace），
                // 包名是 applicationId，两者和 manager 里的写法一致。
                val revival = ComponentName(context, RevivalListener::class.java).flattenToString()
                // WRITE_SECURE_SETTINGS is a development permission. Grant it through the approved
                // local ADB shell before the boot receiver later needs to restore accessibility.
                // TCL 等固件没有 `pm check-permission`（返回 Unknown command），用它会在这里直接
                // 失败、后面的无障碍写入根本不会执行。改成 dumpsys package 读已授予的权限行：
                // 只有明确读到 granted=false 才判定失败，读不到状态按“未知”继续，后面写设置本身
                // 才是最终判据。
                val permissionScript = """
                    pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>&1
                    grant_status=${'$'}?
                    dump=${'$'}(dumpsys package $pkg 2>/dev/null | grep 'WRITE_SECURE_SETTINGS')
                    state=unknown
                    case "${'$'}dump" in
                      *granted=true*) state=granted ;;
                      *granted=false*) state=denied ;;
                    esac
                    echo "ORCHARD_SECURE_SETTINGS grant_status=${'$'}grant_status state=${'$'}state"
                """.trimIndent()
                val permissionResult = session.executeGuardScript(permissionScript)
                val permissionLine = permissionResult.lineSequence()
                    .firstOrNull { it.startsWith("ORCHARD_SECURE_SETTINGS ") }.orEmpty()
                check(!permissionLine.contains("state=denied")) {
                    "系统设置权限授予失败：${permissionLine.ifBlank { permissionResult.take(512).ifBlank { "电视未返回授权结果" } }}；请确认桌面配置页的本机 ADB 授权仍有效"
                }
                notify(Progress(Stage.Enabling, if (permissionLine.contains("state=granted")) {
                    "系统设置权限已回读为 granted，正在配置守护"
                } else {
                    "系统未返回权限状态，按已授权继续配置守护"
                }))
                // 小米 ROM 会忽略标准默认桌面设置，按 Home 仍回原厂桌面。装一个零界面替身
                // （com.ts.launcher）接管 HOME，它再把请求转回橙龙桌面。只对小米系做，
                // 装上即可、不引导设默认；失败只记日志，不影响守护配置。
                if (isXiaomiDevice()) {
                    notify(Progress(Stage.Enabling, "小米电视：正在配置主页替身"))
                    runCatching {
                        val already = session.executeGuardScript("pm path com.ts.launcher")
                        if (!already.contains("package:")) {
                            val standin = File(context.getExternalFilesDir(null), "homekey-standin.apk")
                            context.assets.open("homekey-standin.apk").use { input ->
                                standin.outputStream().use { out -> input.copyTo(out) }
                            }
                            val result = session.executeGuardScript("pm install -r ${standin.absolutePath}")
                            standin.delete()
                            DiagLog.i("guard local ADB: standin install ${result.take(160)}")
                        }
                        // 装完（或本来就装着）都把它设成默认桌面：小米不认标准桌面设置，
                        // 只有替身这个包名被认。设完回读校验，不靠 set-home-activity 的返回值。
                        session.executeGuardScript("cmd package set-home-activity --user 0 com.ts.launcher/com.homekey.standin.MainActivity")
                        val home = session.executeGuardScript(
                            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
                        )
                        val isHome = home.contains("com.ts.launcher", true)
                        DiagLog.i("guard local ADB: standin set-home=${if (isHome) "ok" else "not-default"} | ${home.take(120)}")
                        notify(Progress(Stage.Enabling,
                            if (isHome) "主页替身已安装并设为默认桌面，按 Home 直接回橙龙TV"
                            else "主页替身已装，但系统没认成默认；到 设置 → 应用 → 默认应用 → 主屏幕 里选一次「主页替身」"))
                    }.onFailure { DiagLog.i("guard local ADB: standin failed ${it.message}") }
                }
                // 后台弹出界面 / 用量统计 / 自启动 / 受限设置：桌面自愈能力要用的全部 appops。
                // 这里和管理器（manager/MainActivity.kt 的 configureGuard）对齐——之前 App 内脚本
                // 漏了 GET_USAGE_STATS、ACCESS_RESTRICTED_SETTINGS 和 Android 14 改名后的
                // AUTO_START / ASSOC_START，页面上「守护体检」因此一直显示缺失。
                //
                // TCL 的后台 startActivity 会被 BAL 静默拦掉，实测要「悬浮窗 + 自启动 ops」叠加才放行。
                // 这些 op 在部分固件上读不到回读行，所以这里只做提示、不判失败，
                // 不能让已经成功的守护配置被误报。
                //
                // 不要碰 REQUEST_INSTALL_PACKAGES：应用自授权会话里设它会静默失败并把进程杀掉
                // （docs/HANDOFF-2026-11-26-G版ADB授权整合.md）。POST_NOTIFICATIONS 同理不 grant。
                notify(Progress(Stage.Enabling, "正在授予守护所需的系统权限"))
                val backgroundScript = """
                    appops set $pkg SYSTEM_ALERT_WINDOW allow 2>&1
                    appops set $pkg WRITE_SETTINGS allow 2>&1
                    appops set $pkg GET_USAGE_STATS allow 2>&1
                    appops set $pkg android:get_usage_stats allow 2>&1
                    appops set $pkg APP_AUTO_START allow 2>&1
                    appops set $pkg APP_ASSOC_START allow 2>&1
                    appops set $pkg AUTO_START allow 2>&1
                    appops set $pkg ASSOC_START allow 2>&1
                    appops set $pkg ACCESS_RESTRICTED_SETTINGS allow 2>&1
                    appops set $pkg RUN_ANY_IN_BACKGROUND allow 2>&1
                    appops set $pkg RUN_IN_BACKGROUND allow 2>&1
                    case "${'$'}(appops get $pkg SYSTEM_ALERT_WINDOW 2>/dev/null)" in *allow*) echo ORCHARD_BG_OK ;; esac
                    case "${'$'}(appops get $pkg android:get_usage_stats 2>/dev/null)" in *allow*) echo ORCHARD_USAGE_OK ;; esac
                """.trimIndent()
                val backgroundResult = session.executeGuardScript(backgroundScript)
                notify(Progress(Stage.Enabling,
                    if (backgroundResult.lineSequence().any { it.trim() == "ORCHARD_BG_OK" }) {
                        "后台弹出界面权限已授权"
                    } else {
                        "后台弹出界面权限未确认（不影响守护，可在系统设置里手动开悬浮窗）；" +
                            "即使这些开关开不了，上传 APK 后打开一次桌面（或从桌面弹出的界面）也能安装"
                    }))
                // 通知监听：被强杀后由系统重绑复活。干净合并，别动别人已开的监听器。
                // 两条路都走：cmd notification allow_listener（Android 7+ 会立刻让系统重绑监听器）
                // 和 settings put（老系统只认这个）。写不进去只提示，不判失败——有些固件
                // （Haier YunOS）拒绝 shell 改这一项。
                notify(Progress(Stage.Enabling, "正在写入通知监听（守护复活用）"))
                val listenerScript = """
                    cmd notification allow_listener $revival 2>&1
                    old=${'$'}(settings --user current get secure enabled_notification_listeners 2>/dev/null)
                    case "${'$'}old" in null) old='' ;; esac
                    case ":${'$'}old:" in
                      *":$revival:"*) ;;
                      *) settings --user current put secure enabled_notification_listeners "${'$'}{old:+${'$'}old:}$revival" || exit 1 ;;
                    esac
                    now=${'$'}(settings --user current get secure enabled_notification_listeners 2>/dev/null)
                    case ":${'$'}now:" in *":$revival:"*) echo ORCHARD_LISTENER_OK ;; esac
                """.trimIndent()
                val listenerResult = session.executeGuardScript(listenerScript)
                notify(Progress(Stage.Enabling,
                    if (listenerResult.lineSequence().any { it.trim() == "ORCHARD_LISTENER_OK" }) {
                        "通知监听已开启（被强杀后能自动复活）"
                    } else {
                        "通知监听没有写进系统（这台固件可能不允许 shell 改它）；" +
                            "不影响主页键，只影响被强杀后的自动复活"
                    }))
                // 标准版是 HOME app（有 CATEGORY_HOME 声明），还差「成为系统默认桌面」这一步；
                // G 版没有 HOME 声明，不能做（系统不会把它当桌面）。
                // 命令和管理器的 HomeTakeover.setDefaultHome 一样：先 role，再 set-home-activity，
                // 最后回读确认。role 在 Android 8 以下不存在，报错忽略即可。
                // 写不进去不判失败：实在不行让用户在系统的默认应用页里选（见控制中心那边）。
                if (app.orchard.tv.BuildConfig.FLAVOR == "standard" && android.os.Build.VERSION.SDK_INT >= 23) {
                    val homeComponent = ComponentName(context, app.orchard.tv.MainActivity::class.java).flattenToString()
                    notify(Progress(Stage.Enabling, "正在把自己设为系统默认桌面"))
                    val homeScript = """
                        cmd role add-role-holder --user 0 android.app.role.HOME $pkg 2>&1
                        cmd package set-home-activity --user 0 $homeComponent 2>&1
                        now=${'$'}(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tail -n 1 | tr -d '\r')
                        case "${'$'}now" in $pkg/*) echo ORCHARD_HOME_OK ;; esac
                    """.trimIndent()
                    val homeResult = session.executeGuardScript(homeScript)
                    notify(Progress(Stage.Enabling,
                        if (homeResult.lineSequence().any { it.trim() == "ORCHARD_HOME_OK" }) {
                            "已设为系统默认桌面"
                        } else {
                            "没能自动设为默认桌面（这台固件不让 shell 改默认桌面）；" +
                                "稍后会打开系统的默认应用页，请在里面选「橙龙TV」"
                        }))
                }
                // 自启动 ops 已在上面的本机 ADB 段单独授过，不塞进下面的守护写入脚本：
                // 那段读不到回读行会把已经成功的守护配置判成失败。
                notify(Progress(Stage.Enabling, "正在写入守护组件并核验绑定"))
                // 已启用但未绑定时，仅暂时移出自家组件；其他无障碍服务保留。
                if (enabled(context) && !HomeGuardService.isRunning) {
                    val remove = """
                        old=${'$'}(settings --user current get secure enabled_accessibility_services)
                        out=''; prev=${'$'}IFS; IFS=:
                        for item in ${'$'}old; do
                          case "${'$'}item" in '$component'|'$pkg/.guard.HomeGuardService'|null|'') ;;
                            *) out="${'$'}{out:+${'$'}out:}${'$'}item" ;; esac
                        done
                        IFS=${'$'}prev
                        settings --user current put secure enabled_accessibility_services "${'$'}out" && echo ORCHARD_REMOVE_OK
                    """.trimIndent()
                    val removed = session.executeGuardScript(remove)
                    check(removed.lineSequence().any { it.trim() == "ORCHARD_REMOVE_OK" }) {
                        "重载守护失败：${removed.take(512).ifBlank { "本机 ADB 没有返回结果" }}"
                    }
                    delay(350)
                }
                // Merge the latest list in the same shell invocation; never toggle the global switch off.
                val script = """
                    old=${'$'}(settings --user current get secure enabled_accessibility_services)
                    case "${'$'}old" in null) old='' ;; esac
                    case ":${'$'}old:" in
                      *":$component:"*) ;;
                      *) settings --user current put secure enabled_accessibility_services "${'$'}{old:+${'$'}old:}$component" || exit 1 ;;
                    esac
                    settings --user current put secure accessibility_enabled 1 || exit 1
                    echo ORCHARD_GUARD_OK
                """.trimIndent()
                val result = session.executeGuardScript(script)
                val guardOk = result.lineSequence().any { it.trim() == "ORCHARD_GUARD_OK" }
                if (!guardOk) {
                    // 守护本来就是开着的：本机 ADB 没回结果（通常是电视上的授权窗被关掉）不等于
                    // 配置失败，不能把它报成失败让用户以为守护掉了。
                    if (enabled(context) && HomeGuardService.isRunning) {
                        notify(Progress(Stage.Bound, "守护已经在系统里生效，不用再配置"))
                        return@withContext
                    }
                    error(
                        result.take(512).ifBlank {
                            "本机 ADB 没有执行成功：电视上的授权窗被关掉或没有点“允许”，所以脚本没有输出。守护还没配上，请再点一次并当场点“允许”"
                        },
                    )
                }
                // Wait for the system to bind. The local ADB shell read is authoritative; the app's own
                // Settings read is only a fast path and is what produced the false "failed" on TCL.
                var state = shellState(session, pkg, component)
                repeat(40) { round ->
                    coroutineContext.ensureActive()
                    if (isBound(context)) { notify(Progress(Stage.Bound)); return@withContext }
                    if (round > 0 && round % 4 == 0) {
                        state = shellState(session, pkg, component)
                        if (state.contains("on=1") && state.contains("listed=1") && state.contains("bound=1")) {
                            notify(Progress(Stage.Bound)); return@withContext
                        }
                    }
                    delay(750)
                }
                state = shellState(session, pkg, component)
                notify(when {
                    state.contains("on=1") && state.contains("listed=1") && state.contains("bound=1") ->
                        Progress(Stage.Bound)
                    state.contains("on=1") && state.contains("listed=1") ->
                        Progress(Stage.EnabledUnbound, "系统已启用橙龙守护但还没完成绑定，按 Home 键试一下；仍不行就重启电视。回读：$state")
                    else -> Progress(Stage.Failed, "无障碍回读未通过，橙龙守护没有进入系统列表。回读：$state；请到 设置 → 无障碍 手动打开橙龙桌面守护")
                })
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            // 守护其实已经在跑的时候，任何“本机 ADB 没跑通”都不该显示成配置失败——
            // 用户看到“守护配置失败”会以为 HOME 接管掉了，实际什么都没变。
            if (enabled(context) && HomeGuardService.isRunning) {
                notify(Progress(Stage.Bound, "守护已经在系统里生效，不用再配置（本机 ADB 这次没跑完，不影响守护）"))
                return@withContext
            }
            // 走 notify 而不是 report：失败原因必须落进 orchard-diag，否则事后无法判断卡在哪一步。
            notify(Progress(when {
                waiting -> Stage.PermissionIncomplete
                error is java.net.ConnectException || error is SocketTimeoutException -> Stage.ConnectionFailed
                else -> Stage.Failed
            }, if (waiting) {
                "电视没有弹出授权窗（系统把窗口收起或不拉起）。守护如果已显示“授权：是 · 服务：是”就不用再配置；确实要重配，请在电脑上用橙龙桌面工具一键修，或到 设置 → 无障碍 手动打开橙龙桌面守护"
            } else {
                error.message?.takeIf { it.isNotBlank() }?.take(512) ?: "${error.javaClass.simpleName}（系统没有给出错误文本）"
            }))
        } finally {
            awaitingPermission = false
            activeSession.set(null)
            operation.unlock()
        }
    }

    /** 小米/红米/POCO：ROM 忽略标准默认桌面设置，只有它们需要主页替身。 */
    private fun isXiaomiDevice(): Boolean {
        val brand = (Build.BRAND + " " + Build.MANUFACTURER).lowercase()
        return brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")
    }

    private fun enabled(context: Context): Boolean {
        val own = ComponentName(context, HomeGuardService::class.java)
        val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1 &&
            list.split(':').any { ComponentName.unflattenFromString(it) == own }
    }

    // isRunning is set in onServiceConnected and cleared in onUnbind/onDestroy, not onCreate.
    private fun isBound(context: Context) = enabled(context) && HomeGuardService.isRunning

    /**
     * Authoritative read through the TV's own ADB shell: the accessibility switch, whether our
     * component is in the system list, and whether ActivityManager really bound the service.
     * The in-app Settings read can lag or be cached; this is what the decision is based on.
     */
    private fun shellState(session: Session, pkg: String, component: String): String {
        val script = """
            on=${'$'}(settings --user current get secure accessibility_enabled 2>&1)
            list=${'$'}(settings --user current get secure enabled_accessibility_services 2>&1)
            case ":${'$'}list:" in *":$component:"*) listed=1 ;; *) listed=0 ;; esac
            bound=0
            dumpsys activity services $pkg 2>/dev/null | grep -A20 'ServiceRecord.*HomeGuardService' | grep -q 'hasBound=true' && bound=1
            echo "ORCHARD_STATE on=${'$'}on listed=${'$'}listed bound=${'$'}bound"
        """.trimIndent()
        val read = runCatching {
            session.executeGuardScript(script).lineSequence()
                .firstOrNull { it.startsWith("ORCHARD_STATE ") }
                ?.removePrefix("ORCHARD_STATE ")
        }.getOrNull().orEmpty()
        return read.trim().ifEmpty { "on=? listed=? bound=?（本机 ADB 未回读到，按未配置处理）" }
    }

    private class Session(context: Context) : java.io.Closeable {
        private var socket = Socket()
        private lateinit var input: DataInputStream
        private lateinit var output: DataOutputStream
        private val keys = keys(context)
        private data class Frame(val command: Int, val a: Int, val b: Int, val data: ByteArray)

        suspend fun connect(interactive: Boolean, waiting: suspend () -> Unit) {
            // 先连回环；连不上就换本机局域网 IP 再试一次。有的固件 adbd 只对非回环连接
            // 走鉴权、才会弹授权窗（应用管家就是连成功才出的窗）。握手只在**连上的那个**地址上做，
            // 免得两次都弹窗让用户以为坏了。
            var lastError: Exception? = null
            for (host in localHosts()) {
                try {
                    dial(host)
                } catch (e: java.net.ConnectException) {
                    lastError = e
                    resetSocket()
                    continue
                } catch (e: SocketTimeoutException) {
                    lastError = e
                    resetSocket()
                    continue
                }
                handshake(interactive, waiting)
                return
            }
            throw lastError ?: IOException("本机 ADB 连不上")
        }

        private fun dial(host: String) {
            socket.connect(InetSocketAddress(host, 5555), 3000)
            socket.soTimeout = 10_000
            input = DataInputStream(socket.getInputStream())
            output = DataOutputStream(socket.getOutputStream())
            send(CNXN, 0x01000000, 4096, "host::\u0000".toByteArray())
        }

        private fun resetSocket() {
            runCatching { socket.close() }
            socket = Socket()
        }

        /** 回环 + 本机局域网 IPv4（去重）；局域网拿不到就只试回环。 */
        private fun localHosts(): List<String> {
            val lan = runCatching {
                java.net.NetworkInterface.getNetworkInterfaces().asSequence()
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { it.inetAddresses.asSequence() }
                    .filterIsInstance<java.net.Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.hostAddress
            }.getOrNull()
            return listOfNotNull("127.0.0.1", lan?.takeIf { it != "127.0.0.1" }).distinct()
        }

        private suspend fun handshake(interactive: Boolean, waiting: suspend () -> Unit) {
            var signed = false
            var published = 0
            repeat(8) {
                val frame = read()
                when (frame.command) {
                    CNXN -> { socket.soTimeout = 10_000; return }
                    AUTH -> {
                        check(frame.a == 1 && frame.data.size == 20) { "Unexpected ADB AUTH frame" }
                        if (!signed) {
                            send(AUTH, 2, 0, sign(keys, frame.data))
                            signed = true
                        } else if (published < PUBLISH_ATTEMPTS) {
                            // 每发一次公钥 adbd 就重新弹一次授权窗口：上一轮窗口被关掉、用户又点配置时
                            // 靠这里再要一次。只发一次的话这个 key 已被 adbd 记住，表现成“点了没反应”。
                            if (!interactive) throw IOException("本机 ADB 授权已失效；请在桌面配置页重新允许调试连接")
                            published++
                            waiting()
                            socket.soTimeout = PERMISSION_WAIT_MS
                            send(AUTH, 3, 0, publicKey(keys) + byteArrayOf(0))
                        } else {
                            throw IOException("电视没有允许本机 ADB 授权：在弹窗里点“允许”后重新配置；仍不弹就重启电视再配置")
                        }
                    }
                    else -> throw IOException("Unexpected ADB handshake: ${frame.command.toString(16)}; classic local ADB required")
                }
            }
            throw IOException("ADB handshake limit reached")
        }

        // Private and used exclusively by enable(); no general shell API leaves this object.
        fun executeGuardScript(script: String): String {
            send(OPEN, 1, 0, "shell:$script\u0000".toByteArray())
            val result = java.io.ByteArrayOutputStream()
            var remote = 0
            repeat(256) {
                val frame = read()
                check(frame.b == 1) { "Unexpected ADB channel" }
                when (frame.command) {
                    OKAY -> remote = frame.a
                    WRTE -> {
                        remote = frame.a
                        check(result.size() + frame.data.size <= 65536) { "ADB output exceeds limit" }
                        result.write(frame.data)
                        send(OKAY, 1, remote, byteArrayOf())
                    }
                    CLSE -> {
                        send(CLSE, 1, frame.a, byteArrayOf())
                        return result.toString("UTF-8")
                    }
                    else -> throw IOException("Unexpected ADB stream response")
                }
            }
            throw IOException("ADB stream limit reached")
        }

        private fun send(command: Int, a: Int, b: Int, bytes: ByteArray) {
            val checksum = bytes.sumOf { it.toInt() and 255 }
            val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(command).putInt(a).putInt(b).putInt(bytes.size).putInt(checksum).putInt(command.inv()).array()
            output.write(header); output.write(bytes); output.flush()
        }

        private fun read(): Frame {
            val header = ByteArray(24); input.readFully(header)
            val data = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val command = data.int; val a = data.int; val b = data.int
            val size = data.int; val checksum = data.int; val magic = data.int
            check(magic == command.inv() && size in 0..1048576) { "Invalid ADB frame" }
            val payload = ByteArray(size); input.readFully(payload)
            check(payload.sumOf { it.toInt() and 255 } == checksum) { "Invalid ADB checksum" }
            return Frame(command, a, b, payload)
        }
        override fun close() { socket.close() }
    }

    @Synchronized private fun keys(context: Context): KeyPair {
        val prefs = context.getSharedPreferences("local_guard_adb", Context.MODE_PRIVATE)
        val privateText = prefs.getString("private", null)
        val publicText = prefs.getString("public", null)
        if (privateText != null && publicText != null) {
            val factory = KeyFactory.getInstance("RSA")
            return KeyPair(factory.generatePublic(X509EncodedKeySpec(Base64.decode(publicText, Base64.NO_WRAP))),
                factory.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(privateText, Base64.NO_WRAP))))
        }
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        check(prefs.edit().putString("private", Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP))
            .putString("public", Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)).commit()) { "ADB key persistence failed" }
        return pair
    }

    private fun sign(pair: KeyPair, token: ByteArray): ByteArray {
        val digestInfo = byteArrayOf(0x30,0x21,0x30,0x09,0x06,0x05,0x2b,0x0e,0x03,0x02,0x1a,0x05,0x00,0x04,0x14)
        val body = digestInfo + token
        val padded = ByteArray(256) { 0xff.toByte() }
        padded[0] = 0; padded[1] = 1; padded[256 - body.size - 1] = 0
        body.copyInto(padded, 256 - body.size)
        return Cipher.getInstance("RSA/ECB/NoPadding").run { init(Cipher.ENCRYPT_MODE, pair.private); doFinal(padded) }
    }

    private fun publicKey(pair: KeyPair): ByteArray {
        val key = pair.public as RSAPublicKey
        val n = key.modulus
        val low = n.and(BigInteger("ffffffff", 16))
        val inverse = low.modInverse(BigInteger.ONE.shiftLeft(32)).negate().toInt()
        fun little(value: BigInteger): ByteArray = ByteArray(256) { index -> value.shiftRight(index * 8).toByte() }
        val rr = BigInteger.ONE.shiftLeft(4096).mod(n)
        val binary = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN).putInt(64).putInt(inverse)
            .put(little(n)).put(little(rr)).putInt(key.publicExponent.toInt()).array()
        return (Base64.encodeToString(binary, Base64.NO_WRAP) + " orchard@localhost").toByteArray(Charsets.US_ASCII)
    }
    /**
     * How long one local ADB authorization dialog may stay unanswered before the handshake is given up.
     * Giving up closes the socket, which releases adbd's pending key so the next try can ask again
     * instead of sitting on a connection that never shows the dialog.
     */
    // 电视上那张授权弹窗并不可靠（TCL 会把它拉起后 0.1 秒收掉，之后干脆不再拉起），
    // 所以这里不能久等：等不到就当次失败，并把原因写清楚，界面不能一直挂着“等待电视授权”。
    private const val PERMISSION_WAIT_MS = 10_000
    /** Publishes the public key at most this many times per attempt (each publish re-opens the dialog). */
    private const val PUBLISH_ATTEMPTS = 2
    private const val CNXN = 0x4e584e43
    private const val AUTH = 0x48545541
    private const val OPEN = 0x4e45504f
    private const val OKAY = 0x59414b4f
    private const val WRTE = 0x45545257
    private const val CLSE = 0x45534c43
}

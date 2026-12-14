package app.orchard.tv.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import app.orchard.tv.guard.GuardSetup
import java.io.File
import java.io.InputStream

/**
 * 橙龙定制：把 APK 交给系统安装会话（PackageInstaller）。
 *
 * 手机页传包时优先用 ACTION_VIEW 直接叫安装器，但海信、TCL 这类固件可能根本不响应那个隐式
 * Intent（ActivityNotFoundException: No Activity found to handle application/vnd.android.package-archive）。
 * 系统自己的安装服务都在，会话这条路不需要解析任何 Activity，所以放在后面兜底。
 *
 * 会话要用户确认时系统回 STATUS_PENDING_USER_ACTION，由这里的一次性广播接收器把确认页拉起来。
 * 返回 true 只表示会话已提交、交给系统了，不代表用户装完了。
 */
object ApkInstaller {
    private const val TAG = "ApkInstaller"
    private const val ACTION = "app.orchard.tv.transfer.INSTALL_RESULT"

    /** 从文件装。 */
    fun install(context: Context, apk: File): Boolean =
        install(context, apk.length()) { apk.inputStream() }

    /**
     * 从任意流装。下到公共 Download 的包只有内容 Uri、没有能直接读的 File 路径，
     * 由调用方用 contentResolver.openInputStream(uri) 传进来。
     */
    fun install(context: Context, size: Long, open: () -> InputStream): Boolean = runCatching {
        val app = context.applicationContext
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            // Android 12 起可以让系统不必再问一次（有的固件没有确认页）；更老的系统照样回
            // STATUS_PENDING_USER_ACTION，走下面的确认页。
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        var receiver: BroadcastReceiver? = null
        try {
            installer.openSession(id).use { session ->
                open().use { input ->
                    session.openWrite("transfer.apk", 0, size).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val filter = IntentFilter(ACTION)
                val registration = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                        DiagLog.i("install session $id answered with status $status")
                        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(Intent.EXTRA_INTENT)
                            }
                            runCatching {
                                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                confirm?.let { context.startActivity(it) }
                            }.onFailure { DiagLog.i("install confirm page failed: ${it.javaClass.simpleName}: ${it.message}") }
                        }
                        runCatching { context.unregisterReceiver(this) }
                    }
                }
                receiver = registration
                if (Build.VERSION.SDK_INT >= 33) {
                    app.registerReceiver(registration, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    app.registerReceiver(registration, filter)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                val result = PendingIntent.getBroadcast(app, id, Intent(ACTION).setPackage(app.packageName), flags)
                GuardSetup.noteInstallerOpened(app)
                session.commit(result.intentSender)
            }
            true
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            receiver?.let { r -> runCatching { app.unregisterReceiver(r) } }
            throw e
        }
    }.onFailure {
        Log.w(TAG, "the install session did not start", it)
        DiagLog.i("install session failed: ${it.javaClass.simpleName}: ${it.message}")
    }.getOrDefault(false)
}

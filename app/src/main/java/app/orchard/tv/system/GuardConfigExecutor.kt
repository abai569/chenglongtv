package app.orchard.tv.system

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 橙龙自己的守护配置执行器。
 *
 * 以前“设置守护”是配置页在组合里直接调 [LocalGuardAdb]，页面一关（或返回上一级）协程就被取消，
 * 授权刚点完、写无障碍列表那一步就断，TCL 上表现成“配了一半、重启就掉”。
 * 这里把执行放进应用级作用域：配置页只负责发起和显示进度，离开页面不打断配置；
 * 同一时刻只跑一次，进度和运行状态都放在 StateFlow 里，页面重新进来能接着看到。
 *
 * 整个流程仍然只走本机 ADB（127.0.0.1:5555）这条已经验证过的通道，不依赖其它应用的服务。
 */
internal object GuardConfigExecutor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _progress = MutableStateFlow<LocalGuardAdb.Progress?>(null)
    val progress: StateFlow<LocalGuardAdb.Progress?> = _progress.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private var job: Job? = null
    private var generation = 0

    /** 发起一次守护配置。已经在跑就复用那一次，不叠加。 */
    @Synchronized
    fun start(context: Context, interactive: Boolean = true) {
        if (job?.isActive == true) {
            DiagLog.i("guard config: already running, joined")
            return
        }
        val app = context.applicationContext
        val mine = ++generation
        _running.value = true
        _progress.value = LocalGuardAdb.Progress(LocalGuardAdb.Stage.Connecting)
        job = scope.launch {
            try {
                LocalGuardAdb.enable(app, interactive) { p -> if (mine == generation) _progress.value = p }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                // LocalGuardAdb 自己会兜异常；这一层只防止执行器静默结束、页面一直显示“配置中”。
                if (mine == generation) _progress.value = LocalGuardAdb.Progress(
                    LocalGuardAdb.Stage.Failed,
                    error.message?.takeIf { it.isNotBlank() }?.take(512) ?: error.javaClass.simpleName,
                )
            } finally {
                if (mine == generation) _running.value = false
            }
        }
    }

    /**
     * 用户再点一次配置：把上一次还挂在“等待电视授权”上的握手掐掉，重新发起。
     * 只 cancel 协程是不够的——socket 还在 adbd 里挂着，那个 key 就被当成“已问过”，
     * 新的一次握手不会再弹系统授权窗口，用户看到的就是点了没反应。
     */
    @Synchronized
    fun restart(context: Context, interactive: Boolean = true) {
        LocalGuardAdb.abortWait()
        job?.cancel()
        job = null
        _progress.value = null
        start(context, interactive)
    }

    /** 页面再次打开时清掉上一次的结果，避免旧失败信息一直挂着。 */
    fun clear() {
        if (_running.value) return
        _progress.value = null
    }
}

package app.orchard.manager

import kotlinx.coroutines.delay

/** Shell-only repair. Never toggles the global accessibility switch or removes other services. */
internal object AutoStartRepair {
    enum class State { Allowed, Unsupported, CommandFailed, Blocked, Unset }
    data class Result(val state: State, val detail: String)

    private fun classify(raw: String): State = when {
        Regex("unknown (operation|op)|not supported|invalid operation", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> State.Unsupported
        Regex("exception|permission denial|not allowed|error:", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> State.CommandFailed
        Regex("\\b(ignore|deny|errored)\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> State.Blocked
        Regex("\\ballow\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> State.Allowed
        raw.isBlank() -> State.CommandFailed
        else -> State.Unset
    }

    /**
     * Android 14 的 TCL 固件把自启动 op 改成 AUTO_START / ASSOC_START（没有 APP_ 前缀，设前是
     * ignore），老固件只认 APP_AUTO_START。按顺序试，第一个被固件认识的为准。
     */
    private val AUTO_START_OPS = listOf("APP_AUTO_START", "AUTO_START", "ASSOC_START")

    fun inspect(client: AdbClient, pkg: String, repair: Boolean, log: (String) -> Unit): Result {
        require(pkg in AdbClient.DESKTOP_PACKAGES)
        return try {
            var op = ""
            var raw = ""
            var state = State.Unsupported
            for (candidate in AUTO_START_OPS) {
                raw = client.shell("cmd appops get $pkg $candidate", AdbClient.PROBE_TIMEOUT_MS).trim()
                state = classify(raw)
                if (state != State.Unsupported) { op = candidate; break }
            }
            if (op.isEmpty()) {
                val detail = "固件不支持自启动 appops（试过 ${AUTO_START_OPS.joinToString("/")}）：$raw"
                log(detail)
                return Result(State.Unsupported, detail)
            }
            if (repair && state == State.Blocked) {
                log("正在放行 $pkg 的自启动权限（$op）…")
                val out = client.shell("cmd appops set $pkg $op allow", AdbClient.PROBE_TIMEOUT_MS).trim()
                if (out.isNotEmpty() && classify(out) in listOf(State.CommandFailed, State.Unsupported)) {
                    return Result(classify(out), out)
                }
                raw = client.shell("cmd appops get $pkg $op", AdbClient.PROBE_TIMEOUT_MS).trim()
                state = classify(raw)
            }
            val detail = when (state) {
                State.Allowed -> "自启动权限已回读：allow（$op）"
                State.Unsupported -> "固件不支持 $op：$raw"
                State.CommandFailed -> "自启动命令执行失败：$raw"
                State.Blocked -> "自启动回读仍被拦：$raw（$op）；请到电视自启管理允许橙龙桌面"
                State.Unset -> "自启动未明确设定：$raw（$op，保留系统默认）"
            }
            log(detail)
            Result(state, detail)
        } catch (e: Exception) {
            Result(State.CommandFailed, "自启动检测失败：${e.message}").also { log(it.detail) }
        }
    }

    suspend fun reloadAndVerify(client: AdbClient, pkg: String, log: (String) -> Unit): Boolean {
        require(pkg in AdbClient.DESKTOP_PACKAGES)
        val component = "$pkg/app.orchard.tv.guard.HomeGuardService"
        // Read the latest list for each write, preserving other components and their order.
        val quoted = "'$component'"
        val remove = "old=\$(settings get secure enabled_accessibility_services); out=''; " +
            "prev=\$IFS; IFS=:; for item in \$old; do case \"\$item\" in $quoted|'$pkg/.guard.HomeGuardService'|null|'') ;; " +
            "*) out=\"\${out:+\$out:}\$item\" ;; esac; done; IFS=\$prev; " +
            "settings put secure enabled_accessibility_services \"\$out\""
        val removed = client.shell("$remove && echo ORCHARD_REMOVE_OK", 2_000)
        check(removed.lineSequence().any { it.trim() == "ORCHARD_REMOVE_OK" }) { "移出橙龙组件失败：$removed" }
        delay(350)
        val added = client.shell("old=\$(settings get secure enabled_accessibility_services); [ \"\$old\" = null ] && old=''; " +
            "settings put secure enabled_accessibility_services \"\${old:+\$old:}$component\" && " +
            "settings put secure accessibility_enabled 1 && echo ORCHARD_ADD_OK", 2_000)
        check(added.lineSequence().any { it.trim() == "ORCHARD_ADD_OK" }) { "启用橙龙组件失败：$added" }
        val deadline = android.os.SystemClock.elapsedRealtime() + 10_000L
        do {
            val dump = client.shell("dumpsys accessibility", 2_000)
            val bound = boundInDump(dump, pkg)
            val status = client.shell("content call --uri content://$pkg.guard.bridge --method status", 2_000)
            val running = Regex("(?:^|[ ,])running=true(?:$|[ ,])|(?:^|[ ,])bound=true(?:$|[ ,])").containsMatchIn(status)
            if (bound && running) { log("守护已绑定，桌面侧运行状态已确认"); return true }
            if (bound && !status.contains("running=") && !status.contains("bound=")) {
                // Older desktops expose running in their service dump instead of the Provider.
                val services = client.shell("dumpsys activity services $pkg", AdbClient.PROBE_TIMEOUT_MS)
                if (Regex("HomeGuardService[\\s\\S]{0,2500}app=ProcessRecord").containsMatchIn(services)) {
                    log("守护已绑定，服务进程已确认（旧版状态通道）"); return true
                }
            }
            delay(500)
        } while (android.os.SystemClock.elapsedRealtime() < deadline)
        log("无障碍已启用但守护未通过绑定/运行联合核验；请查看电视自启管理和系统绑定日志")
        return false
    }

    internal fun boundInDump(dump: String, pkg: String): Boolean {
        val section = Regex("(?:mBoundServices|Bound services|boundServices)\\s*[:=]([\\s\\S]*?)(?=\\n\\s*(?:[A-Za-z][A-Za-z ]*services|m[A-Z][A-Za-z]+)\\s*[:=]|$)", RegexOption.IGNORE_CASE)
        return section.findAll(dump).any { it.groupValues[1].contains(pkg) && it.groupValues[1].contains("HomeGuardService") }
    }
}

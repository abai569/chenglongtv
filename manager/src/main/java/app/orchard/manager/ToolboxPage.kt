package app.orchard.manager

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「电视工具」页：控件精确点选、一键优化（可撤销）、命令中心、权限授予撤销、
 * 自启/进程/监控/logcat、批量执行。
 *
 * 所有动作都写进顶部日志条（成功一行 ✓，失败一行 ✗ 并带原因），不发静默操作。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToolboxPage(
    context: android.content.Context,
    client: AdbClient?,
    log: (String) -> Unit,
    scope: CoroutineScope,
) {
    var working by remember { mutableStateOf(false) }
    var nodes by remember { mutableStateOf<List<Toolbox.UiNode>>(emptyList()) }
    var procs by remember { mutableStateOf<List<Triple<Int, Long, String>>>(emptyList()) }
    var apps by remember { mutableStateOf<List<String>>(emptyList()) }
    var permPkg by remember { mutableStateOf("app.orchard.tv") }
    var customCmd by remember { mutableStateOf("") }
    var batchText by remember { mutableStateOf("") }
    var batchCmd by remember { mutableStateOf("pm list packages -3") }
    var pendingDanger by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }

    /** 统一执行：切到 IO、置 working、异常变一行 ✗。 */
    fun run(tag: String, block: suspend (AdbClient) -> Unit) {
        val c = client ?: run {
            log("✗ 还没连上电视：先在上面「连接」，这些工具都要读电视")
            return
        }
        if (working) return
        working = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { block(c) }
            } catch (e: Exception) {
                log("✗ $tag 失败：${e.message ?: e.javaClass.simpleName}")
            } finally {
                working = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

        if (client == null) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFFFF7ED), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "还没连电视。下面每一项都要读电视/给电视发命令，先回上一页点「连接」。",
                    color = Color(0xFF9A3412), fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        // ① 控件精确点选
        Section("控件精确点选", "遥控点不动、投屏点歪的时候，把当前页面能点的控件列出来，点哪行就等于在电视上点它。") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TbChip("拉当前页面控件", enabled = client != null && !working) {
                    run("拉控件") { c ->
                        val got = Toolbox.dumpUi(c, log)
                        nodes = got
                        if (got.isEmpty()) log("· 这一页没有可点控件，或者电视在播放全屏视频（控件树是空的）")
                    }
                }
                if (nodes.isNotEmpty()) TbChip("清空列表", enabled = !working) { nodes = emptyList() }
            }
            nodes.take(30).forEach { n ->
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp))
                        .clickable(enabled = client != null && !working) { run("点控件") { c -> Toolbox.tapNode(c, n, log) } }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(n.label, color = Color(0xFF111827), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.78f))
                    Text("${n.centerX},${n.centerY}", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                }
            }
            if (nodes.size > 30) Text("只列出前 30 个，重新拉一次会刷新。", color = Color(0xFF9CA3AF), fontSize = 11.sp)
        }

        // ② 命令中心
        Section("命令中心", "点一条直接跑，结果显示在顶部日志。自己写的命令会先过危险命令黑名单。") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Toolbox.presets.forEach { preset ->
                    TbChip(preset.title, enabled = client != null && !working) {
                        run(preset.title) { c ->
                            val out = c.shell(preset.command, AdbClient.PROBE_TIMEOUT_MS).trim()
                            log("· ${preset.title}：")
                            if (out.isBlank()) log("  （电视没回内容）") else out.lineSequence().take(12).forEach { log("  $it") }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = customCmd, onValueChange = { customCmd = it },
                label = { Text("自己写一条 shell 命令", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TbChip("执行", enabled = client != null && !working && customCmd.isNotBlank()) {
                    val cmd = customCmd.trim()
                    val reason = Toolbox.dangerousReason(cmd)
                    when {
                        reason != null -> log("✗ 这条命令被拦下了：$reason（这类命令会造成开不了机/丢数据，不发到电视上）")
                        else -> pendingDanger = Triple(cmd, "确认要在电视上执行这条命令？", false)
                    }
                }
                TbChip("清空", enabled = customCmd.isNotBlank()) { customCmd = "" }
            }
        }

        // ③ 权限授予 / 撤销
        Section("应用权限", "给电视上的应用补权限（比如橙龙桌面要录音做语音），也可以撤销。") {
            OutlinedTextField(
                value = permPkg, onValueChange = { permPkg = it },
                label = { Text("包名", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Toolbox.permissions.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, color = Color(0xFF374151), fontSize = 12.sp, modifier = Modifier.fillMaxWidth(0.52f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TbChip("授予", enabled = client != null && !working && permPkg.isNotBlank()) {
                        run("授予 ${item.title}") { c -> log(Toolbox.grant(c, permPkg.trim(), item)) }
                    }
                    Text("  ", fontSize = 10.sp)
                    TbChip("撤销", enabled = client != null && !working && permPkg.isNotBlank()) {
                        run("撤销 ${item.title}") { c -> log(Toolbox.revoke(c, permPkg.trim(), item)) }
                    }
                }
            }
        }

        // ④ 自启 / 进程 / 监控 / logcat
        Section("应用与进程", "停用/启用第三方应用、结束进程、看一眼内存和负载、导出 logcat。") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TbChip("列第三方应用", enabled = client != null && !working) {
                    run("列应用") { c ->
                        apps = Toolbox.autostartCandidates(c)
                        log("· 电视上有 ${apps.size} 个第三方应用")
                        if (apps.isEmpty()) log("  （一个都没有）")
                    }
                }
                TbChip("列进程", enabled = client != null && !working) {
                    run("列进程") { c ->
                        procs = Toolbox.processes(c)
                        log("· 读到 ${procs.size} 个进程，按内存排前 20")
                    }
                }
            }
            apps.take(20).forEach { pkg ->
                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pkg, color = Color(0xFF374151), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.6f))
                    TbChip("停用", enabled = client != null && !working) { run("停用 $pkg") { c -> log(Toolbox.disablePackage(c, pkg)) } }
                    Text(" ", fontSize = 10.sp)
                    TbChip("启用", enabled = client != null && !working) { run("启用 $pkg") { c -> log(Toolbox.enablePackage(c, pkg)) } }
                }
            }
            procs.take(20).forEach { (pid, rss, name) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$name（$pid，${rss / 1024}MB）", color = Color(0xFF374151), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.72f))
                    TbChip("结束", enabled = client != null && !working) { run("结束 $pid") { c -> log(Toolbox.killProcess(c, pid)) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TbChip("采样一次", enabled = client != null && !working) {
                    run("采样") { c -> log("· " + Toolbox.sample(c)) }
                }
                TbChip("导出 logcat", enabled = client != null && !working) {
                    run("导出 logcat") { c ->
                        val path = Toolbox.exportLogcat(c.appContext, c, 2000)
                        if (path.isBlank()) log("✗ logcat 是空的：这台电视可能关掉了日志")
                        else log("✓ 已导出 logcat：$path")
                    }
                }
            }
        }

        // ⑤ 批量执行
        Section("批量执行", "一行一台设备（IP 或 IP:端口），对每台跑同一条命令。只支持已经能连上的（免配对）。") {
            OutlinedTextField(
                value = batchText, onValueChange = { batchText = it },
                label = { Text("设备地址，一行一个", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
            )
            OutlinedTextField(
                value = batchCmd, onValueChange = { batchCmd = it },
                label = { Text("要执行的命令", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            TbChip("对每台执行", enabled = !working && batchText.isNotBlank() && batchCmd.isNotBlank()) {
                val cmd = batchCmd.trim()
                val reason = Toolbox.dangerousReason(cmd)
                if (reason != null) {
                    log("✗ 这条命令被拦下了：$reason")
                } else {
                    pendingDanger = Triple(cmd, "确认对上面每台设备执行这条命令？", true)
                }
            }
        }
    }

    pendingDanger?.let { (cmd, question, isBatch) ->
        AlertDialog(
            onDismissRequest = { pendingDanger = null },
            title = { Text("确认命令", fontSize = 15.sp) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(question, fontSize = 13.sp)
                Text(cmd, color = Color(0xFF111827), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            } },
            confirmButton = {
                TextButton(onClick = {
                    pendingDanger = null
                    if (isBatch) {
                        val pairs = batchText.lineSequence().map { it.trim() }.filter { it.isNotBlank() }
                            .map { line ->
                                val parts = line.split(':').filter { it.isNotBlank() }
                                val host = parts.firstOrNull().orEmpty()
                                val port = parts.drop(1).mapNotNull { it.toIntOrNull() }.firstOrNull { it in 1..65535 } ?: 5555
                                host to port
                            }.toList()
                        working = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    val results = Toolbox.batch(context, pairs, log) { c -> c.shell(cmd, AdbClient.PROBE_TIMEOUT_MS).trim().take(80).ifBlank { "（没回内容）" } }
                                    log("· 批量完成：成功 ${results.count { !it.second.startsWith("失败") }} / 共 ${results.size} 台")
                                }
                            } catch (e: Exception) {
                                log("✗ 批量执行失败：${e.message ?: e.javaClass.simpleName}")
                            } finally {
                                working = false
                            }
                        }
                    } else {
                        run("自定义命令") { c ->
                            val out = c.shell(cmd, AdbClient.PROBE_TIMEOUT_MS).trim()
                            log("· 执行：$cmd")
                            if (out.isBlank()) log("  （电视没回内容）") else out.lineSequence().take(20).forEach { log("  $it") }
                        }
                    }
                }) { Text("执行", fontSize = 13.sp) }
            },
            dismissButton = { TextButton(onClick = { pendingDanger = null }) { Text("取消", fontSize = 13.sp) } },
        )
    }
}

/** 小节卡片：标题 + 一句说明 + 内容。 */
@Composable
private fun Section(title: String, hint: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(Color.White),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF0F1F3)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Color(0xFF111827), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(hint, color = Color(0xFF6B7280), fontSize = 11.sp)
            content()
        }
    }
}

/** 小操作块。 */
@Composable
private fun TbChip(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (enabled) Color(0xFFEFF6FF) else Color(0xFFF3F4F6),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            text,
            color = if (enabled) Color(0xFF1D4ED8) else Color(0xFF9CA3AF),
            fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

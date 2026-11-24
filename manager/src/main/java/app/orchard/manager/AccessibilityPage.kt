package app.orchard.manager

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「无障碍服务管理」：电视上装了哪些无障碍服务，逐项开关。
 *
 * 卡片固定四行：①应用名 + 右上角「已开启 / 未开启」；②`包名 / 服务名`；③服务说明（自动换行、完整显示）；
 * ④「开启」「关闭」两个按钮常驻等宽并排。左边是应用图标，取不到就是首字色块。
 * 没有详情区，也不显示运行中/已登记未运行这类状态。
 *
 * 服务说明来自 `dumpsys accessibility` 的 `description=` 字段；有些固件不打印，那就空着，不画占位行。
 *
 * 只做单项开关：开某一项时 merge 进列表（不动别人的），关某一项只摘掉这一项，
 * 绝不整体关 accessibility_enabled。每个动作都往顶部日志条写一行结果。
 */
/** 一次进页面最多从电视拉几个 APK 解析图标；太多会让「检测」变慢。 */
private const val REMOTE_FETCH_LIMIT = 6

/** 遥控器焦点色：和电视端控制中心的选中描边同族（橙色），一眼能看出焦点停在哪。 */
private val FocusOrange = Color(0xFFF58227)

@Composable
internal fun AccessibilityPage(
    client: AdbClient?,
    log: (String) -> Unit,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<AccessibilityTools.Item>>(emptyList()) }
    var metas by remember { mutableStateOf<Map<String, AppMeta.Meta?>>(emptyMap()) }
    var working by remember { mutableStateOf(false) }
    var loadedOnce by remember { mutableStateOf(false) }

    suspend fun reload(reason: String) {
        val active = client ?: run {
            log("✗ 还没连上电视：先点「连接」再刷新无障碍列表")
            return
        }
        working = true
        try {
            val list = AccessibilityTools.list(active)
            items = list
            loadedOnce = true
            // 应用名/图标：先看手机本地有没有那个包的 APK；没有再问电视要 base.apk（限量、失败就放弃）。
            val remoteNotes = mutableListOf<String>()
            val loaded = withContext(Dispatchers.IO) {
                val found = LinkedHashMap<String, AppMeta.Meta?>()
                val packages = list.map { it.packageName }.distinct()
                for (pkg in packages) {
                    found[pkg] = runCatching { AppMeta.load(context, pkg) }.getOrNull()
                }
                // 本地没有的才去电视拉；一次最多拉 [REMOTE_FETCH_LIMIT] 个，避免进页面等太久。
                var fetched = 0
                for (pkg in packages) {
                    if (found[pkg] != null) continue
                    if (fetched >= REMOTE_FETCH_LIMIT) break
                    fetched++
                    val apk = runCatching { RemoteApk.ensure(context, client, pkg) }.getOrNull() ?: continue
                    val meta = runCatching { AppMeta.fromApk(context, pkg, apk) }.getOrNull()
                    if (meta != null) {
                        AppMeta.remember(pkg, meta)
                        found[pkg] = meta
                        remoteNotes.add("· 已从电视取回 $pkg 的安装包，应用名和图标按电视上那版显示")
                    }
                }
                found
            }
            metas = loaded
            remoteNotes.forEach { log(it) }
            val enabled = list.count { it.state != AccessibilityTools.State.OFF }
            // 每一项只报「已开启 / 未开启」，带上包名便于对号；运行状态不在这里解释。
            if (list.isEmpty()) {
                log("· 无障碍服务 $reason：电视上没读到任何服务——settings 列表是空的，dumpsys accessibility 里也没有 Service[…] 行（这台固件可能没装无障碍应用，或把列表藏起来了）")
            } else {
                log("· 无障碍服务 $reason：${list.size} 项（已开启 $enabled，未开启 ${list.size - enabled}）")
                for (each in list.take(8)) {
                    val who = "${each.label}（${each.packageName}）"
                    log(if (each.state == AccessibilityTools.State.OFF) "  ✕ $who 未开启" else "  ✓ $who 已开启")
                }
                if (list.size > 8) log("  …还有 ${list.size - 8} 项没逐条列，在下面列表里看")
            }
        } catch (error: Exception) {
            log("✗ 读无障碍服务失败：${error.message ?: error.javaClass.simpleName}")
        } finally {
            working = false
        }
    }

    LaunchedEffect(client) {
        if (client != null) reload("首次读取")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(Color(0xFFF8FAFC)),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("无障碍服务", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
            Text(
                "只改你点的那一项，其他服务保持原样；关闭也不会把整台电视的无障碍关掉。想全恢复去「紧急复原」。",
                fontSize = 11.sp,
                color = Color(0xFF64748B),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                var refreshFocused by remember { mutableStateOf(false) }
                OutlinedButton(
                    enabled = !working && client != null,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .onFocusChanged { refreshFocused = it.isFocused }
                        .then(if (refreshFocused) Modifier.border(2.dp, FocusOrange, RoundedCornerShape(9.dp)) else Modifier),
                    onClick = { scope.launch { reload("刷了一次") } },
                ) { Text(if (working) "检测中…" else "重新检测", fontSize = 12.sp) }
                Text(
                    when {
                        client == null -> "还没连上电视"
                        items.isEmpty() && loadedOnce -> "这台电视没读到无障碍服务"
                        items.isEmpty() -> "正在读…"
                        else -> "共 ${items.size} 项"
                    },
                    fontSize = 11.sp,
                    color = Color(0xFF64748B),
                )
            }

            for (item in items) {
                val meta = metas[item.packageName]
                val appName = meta?.label
                    ?: AppMeta.knownLabel(item.packageName)
                    ?: item.packageName
                val isOn = item.state != AccessibilityTools.State.OFF
                // 「开启」「关闭」两个按钮都在，各自走一遍 enable/disable；状态只决定哪个看起来是选中的。
                val doToggle: (Boolean) -> Unit = { turnOn ->
                    val active = client
                    if (active == null) {
                        log("✗ 还没连上电视：先点「连接」")
                    } else {
                        scope.launch {
                            working = true
                            try {
                                val target = item.component
                                val problem = withContext(Dispatchers.IO) {
                                    if (turnOn) AccessibilityTools.enable(active, target)
                                    else AccessibilityTools.disable(active, target)
                                }
                                if (problem != null) {
                                    log("✗ ${item.label} ${if (turnOn) "开启" else "关闭"}失败：$problem")
                                } else {
                                    log(if (turnOn) "✓ ${item.label} 已开启" else "✓ ${item.label} 已关闭")
                                }
                            } catch (error: Exception) {
                                // 抛异常也必须把 working 放下，否则两个按钮会一直禁用、看起来点不动。
                                log("✗ ${item.label} ${if (turnOn) "开启" else "关闭"}失败：${error.message ?: error.javaClass.simpleName}")
                            } finally {
                                working = false
                            }
                            reload("已刷新")
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(Color.White),
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // 用户定的四行：①应用名 + 右上角状态 ②包名 / 服务名 ③服务说明（自动换行、不截断）④开启 / 关闭。
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            AppBadge(meta = meta, name = item.label, size = 34)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                // 第一行：应用名。状态胶囊在这一行右侧，跟应用名同一行。
                                Text(
                                    appName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                )
                                // 第二行：包名 / 服务名。
                                Text(
                                    "${item.packageName} / ${item.label}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B),
                                )
                                // 第三行：服务说明，宽度不够就换行，完整显示，不截断不加省略号。
                                val full = item.description?.trim()
                                if (!full.isNullOrBlank()) {
                                    Text(
                                        full,
                                        fontSize = 10.sp,
                                        lineHeight = 15.sp,
                                        color = Color(0xFF94A3B8),
                                    )
                                }
                            }
                            // 第一行右侧：已开启 / 未开启 胶囊。
                            StatusPill(on = isOn)
                        }

// 两个按钮放服务信息下面并排（各占一半宽）：窄屏也不会挤压服务名和状态。
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ServiceToggleButton(
                                modifier = Modifier.weight(1f),
                                text = "开启",
                                selected = isOn,
                                accent = Color(0xFF16A34A),
                                enabled = !working && client != null,
                                onClick = { doToggle(true) },
                            )
                            ServiceToggleButton(
                                modifier = Modifier.weight(1f),
                                text = "关闭",
                                selected = !isOn,
                                accent = Color(0xFFDC2626),
                                enabled = !working && client != null,
                                onClick = { doToggle(false) },
                            )
                        }

                    }
                }
            }
        }
    }
}

/** 应用图标；本地没有那个包的 APK 就用首字色块顶着，不假装有图标。 */
@Composable
private fun AppBadge(meta: AppMeta.Meta?, name: String, size: Int) {
    val shape = RoundedCornerShape((size / 4).dp)
    val icon = meta?.icon
    if (icon != null) {
        Image(
            bitmap = icon.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(size.dp).clip(shape),
        )
        return
    }
    val palette = listOf(0xFF2563EB, 0xFF0F766E, 0xFF7C3AED, 0xFFB45309, 0xFFBE123C, 0xFF0E7490)
    val color = Color(palette[(name.hashCode() and 0x7FFFFFFF) % palette.size])
    Box(
        modifier = Modifier.size(size.dp).clip(shape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1),
            fontSize = (size / 2.2f).sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

/** 「开启 / 关闭」按钮：两个一直显示，选中态用底色和描边区分，不靠隐藏来表示状态。 */
@Composable
private fun ServiceToggleButton(
    text: String,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(9.dp)
    // 遥控器焦点：焦点进来时描一圈橙色，方向键能停在它上面、确认键直接触发点击。
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.12f) else Color(0xFFF6F8FA))
            .border(
                BorderStroke(
                    if (focused) 2.dp else 1.dp,
                    when {
                        focused -> FocusOrange
                        selected -> accent.copy(alpha = 0.55f)
                        else -> Color(0xFFCBD5E1)
                    },
                ),
                shape,
            )
            .onFocusChanged { focused = it.isFocused }
            // 只留 clickable：它本身是焦点目标，并负责把遥控器确认键/Enter 变成 onClick。
            // 以前外面又套了一层 focusable()，焦点被那层拿走，按 OK 就不会触发。
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                !enabled -> Color(0xFFCBD5E1)
                selected -> accent
                // 未选中但可点：用深一点的灰，别让它看起来像禁用。
                else -> Color(0xFF475569)
            },
            maxLines = 1,
        )
    }
}

/** 卡片右上角的状态胶囊：已开启=绿底绿字，未开启=浅灰底灰字。 */
@Composable
private fun StatusPill(on: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (on) Color(0xFFE6F6EC) else Color(0xFFEEF1F4))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            if (on) "已开启" else "未开启",
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = if (on) Color(0xFF16A34A) else Color(0xFF94A3B8),
            maxLines = 1,
        )
    }
}

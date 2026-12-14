package app.orchard.tv.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.orchard.tv.R
import app.orchard.tv.system.NetKind
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type

/**
 * The row of one-tap actions beside the status pill, top right of Home: how Home looks, the phone
 * page's files, and ending the memory background apps keep. Always there, so none of them needs a
 * panel first. The network, the TV's settings and the inputs stay in Control Center, where the
 * status of the TV belongs.
 *
 * Icon over a short name, so a remote user can read what each one is.
 */
@Composable
fun TopActions(
    onControlCenter: () -> Unit,
    /** 面板关掉以后要把焦点还给这个按钮。 */
    controlRequester: FocusRequester? = null,
    /** 锦鲤池塘开着时给的非空回调：控制中心左边多一颗「喂鱼」。null 就不显示。 */
    onFeed: (() -> Unit)? = null,
    /** 一直往左按，从这一行出去时要落到哪个 App（首页第一个）。 */
    leftExit: FocusRequester? = null,
    /** 一直往右按，从这一行出去时要落到哪个 App（首页最后一个）。 */
    rightExit: FocusRequester? = null,
    /** 左右到底之后再按：直接落到所有 App 的第一个／最后一个，不靠几何搜索。 */
    onLeftEdge: (() -> Unit)? = null,
    onRightEdge: (() -> Unit)? = null,
    /** 下键落到哪（小猫钓鱼下指 dock 第一格，几何搜索在右上角找不到目标）。 */
    downTo: FocusRequester? = null,
    /** 无操作隐藏时传 false：按钮不可聚焦、焦点自动离开，避免按到看不见的按钮。 */
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // 喂鱼按钮自己的 requester：控制中心往左按要明确落到它（胶囊选中会展开，
    // 几何搜索找不到稳定邻居，所以这一行的邻居全部写死）。
    val feedRequester = remember { FocusRequester() }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 锦鲤池塘开着才出现的「喂鱼」：站在控制中心左边。
        if (onFeed != null) {
            ActionPill(
                Glyph.Fish, stringResource(R.string.home_feed_fish), onFeed, feedRequester,
                enabled = enabled,
                modifier = Modifier
                    .focusChain(leftTo = leftExit, rightTo = controlRequester)
                    .edgeKeys(Key.DirectionLeft, onLeftEdge),
            )
        }
        // 右上角只留这一个入口：个性化、传文件、清理都收进控制中心里，各归各组，
        // 免得同一个功能在两处出现。
        ActionPill(
            Glyph.Switches, stringResource(R.string.cc_control_center), onControlCenter, controlRequester,
            enabled = enabled,
            // 有桌面更新时，按钮右上角放一个黄点（跟控制中心「关于桌面」那个点同色同判断）。
            dot = if (app.orchard.tv.update.Updates.available != null) Palette.Orange else null,
            modifier = Modifier
                .focusChain(
                    // 有喂鱼按钮时，左键落到喂鱼；没有才直接出列到第一个 App。
                    leftTo = if (onFeed != null) feedRequester else leftExit,
                    rightTo = rightExit,
                    downTo = downTo,
                )
                .edgeKeys(Key.DirectionLeft, if (onFeed == null) onLeftEdge else null)
                .edgeKeys(Key.DirectionRight, onRightEdge),
        )
    }
}

/**
 * 正圆背景 + 图标；选中时向右展开露出文字（照欢喜桌面的样子）。
 */
@Composable
private fun ActionPill(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    requester: FocusRequester? = null,
    enabled: Boolean = true,
    /** 非空时在按钮右上角画一个小圆点（有桌面更新时的黄点）。 */
    dot: Color? = null,
    modifier: Modifier = Modifier,
) {
    Pressable(
        onClick = onClick,
        focusRequester = requester,
        enabled = enabled,
        focusedScale = 1.08f,
        modifier = modifier.semantics { contentDescription = label },
    ) { state ->
        // 顶栏胶囊浮在壁纸上，底下不是液态面板，所以焦点底比面板里那层（白 0.08）实一点：
        // 白 0.20 + 1.5dp 白 0.55 描边，文字图标保持白色不再翻暗色。壁纸再亮也认得出焦点，
        // 又不再是整块纯白板。
        val bg by animateColorAsState(
            if (state.focused) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.10f),
            tween(160, easing = Motion.EaseOut),
            label = "action-bg",
        )
        val edge by animateFloatAsState(
            if (state.focused) 0.55f else 0.16f, tween(160, easing = Motion.EaseOut), label = "action-edge",
        )
        val fg = Color.White.copy(alpha = if (state.focused) 1f else 0.92f)
        Box {
            Row(
                modifier = Modifier
                    .height(29.dp)
                    // 描边放在 clip 前面画，否则外侧半条线会被圆角裁掉（跟液态面板那圈一样的问题）。
                    .border(1.5.dp, Color.White.copy(alpha = edge), CircleShape)
                    .clip(CircleShape)
                    .background(bg)
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(glyph = glyph, color = fg, size = 13.dp)
                AnimatedVisibility(
                    visible = state.focused,
                    enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(7.dp))
                        BasicText(
                            text = label,
                            style = Type.Caption.copy(color = fg, fontSize = 12.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                }
            }
            // 更新黄点：贴在胶囊右上角外沿，半压在边框上。选中展开文字也不动它。
            if (dot != null) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dot),
                )
            }
        }
    }
}

/** 按到这一行的边上还继续按：交给 [onEdge]，焦点落到所有 App 的第一个／最后一个。 */
/**
 * 写死左右邻居。`null` 就不设置，保持 Compose 默认行为。
 * 用在顶部三个按钮上：它们选中时会向右展开，几何搜索找不到稳定的相邻控件。
 */
private fun Modifier.focusChain(leftTo: FocusRequester? = null, rightTo: FocusRequester? = null, downTo: FocusRequester? = null): Modifier =
    focusProperties {
        if (leftTo != null) left = leftTo
        if (rightTo != null) right = rightTo
        if (downTo != null) down = downTo
    }

private fun Modifier.edgeKeys(key: Key, onEdge: (() -> Unit)?): Modifier =
    if (onEdge == null) this else onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == key) {
            onEdge()
            true
        } else false
    }

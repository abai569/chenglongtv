package app.orchard.tv.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    onPersonalize: () -> Unit,
    onFiles: () -> Unit,
    onCleanup: () -> Unit,
    onControlCenter: () -> Unit,
    /** Focus order starts at the left of the row, as the pill's did. */
    firstRequester: FocusRequester? = null,
    /** 面板关掉以后要把焦点还给哪个按钮：谁开的就回到谁（个性化、传文件）。 */
    personalizeRequester: FocusRequester? = null,
    filesRequester: FocusRequester? = null,
    cleanupRequester: FocusRequester? = null,
    controlRequester: FocusRequester? = null,
    /** 一直往左按，从这一行出去时要落到哪个 App（首页第一个）。 */
    leftExit: FocusRequester? = null,
    /** 一直往右按，从这一行出去时要落到哪个 App（首页最后一个）。 */
    rightExit: FocusRequester? = null,
    /** 左右到底之后再按：直接落到所有 App 的第一个／最后一个，不靠几何搜索。 */
    onLeftEdge: (() -> Unit)? = null,
    onRightEdge: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 三个按钮之间的左右邻居全部写死：一个环，不再交给几何搜索。
        // 「清理」原来什么都没挂，按到它时按钮会向右展开、矩形每帧在动，
        // 几何搜索找不到稳定的右邻居，有几率把焦点甩到首页第一个 App 上。
        val personalize = personalizeRequester ?: firstRequester
        val files = filesRequester
        ActionPill(
            Glyph.Gear, stringResource(R.string.cc_personalize), onPersonalize, personalize,
            modifier = Modifier
                .focusChain(leftTo = leftExit, rightTo = files ?: cleanupRequester ?: controlRequester)
                .edgeKeys(Key.DirectionLeft, onLeftEdge),
        )
        // 传文件（粉丝要的功能，1.4.3 恢复）：手机上扫码传文件、装 APK
        ActionPill(
            Glyph.Folder, stringResource(R.string.cc_files), onFiles, files,
            modifier = Modifier.focusChain(
                leftTo = personalize,
                rightTo = cleanupRequester ?: controlRequester,
            ),
        )
        ActionPill(
            Glyph.Trash, stringResource(R.string.cc_cleanup), onCleanup, cleanupRequester,
            modifier = Modifier.focusChain(
                leftTo = files ?: personalize,
                rightTo = controlRequester,
            ),
        )
        ActionPill(
            Glyph.Switches, stringResource(R.string.cc_control_center), onControlCenter, controlRequester,
            modifier = Modifier
                .focusChain(leftTo = cleanupRequester ?: personalize, rightTo = rightExit)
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
    modifier: Modifier = Modifier,
) {
    Pressable(
        onClick = onClick,
        focusRequester = requester,
        focusedScale = 1.08f,
        modifier = modifier.semantics { contentDescription = label },
    ) { state ->
        val bg by animateColorAsState(
            if (state.focused) Palette.Focus else Color.White.copy(alpha = 0.10f),
            tween(160, easing = Motion.EaseOut),
            label = "action-bg",
        )
        val fg = if (state.focused) Palette.OnFocus else Color.White.copy(alpha = 0.92f)
        Row(
            modifier = Modifier
                .height(29.dp)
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
    }
}

/** 按到这一行的边上还继续按：交给 [onEdge]，焦点落到所有 App 的第一个／最后一个。 */
/**
 * 写死左右邻居。`null` 就不设置，保持 Compose 默认行为。
 * 用在顶部三个按钮上：它们选中时会向右展开，几何搜索找不到稳定的相邻控件。
 */
private fun Modifier.focusChain(leftTo: FocusRequester? = null, rightTo: FocusRequester? = null): Modifier =
    focusProperties {
        if (leftTo != null) left = leftTo
        if (rightTo != null) right = rightTo
    }

private fun Modifier.edgeKeys(key: Key, onEdge: (() -> Unit)?): Modifier =
    if (onEdge == null) this else onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == key) {
            onEdge()
            true
        } else false
    }

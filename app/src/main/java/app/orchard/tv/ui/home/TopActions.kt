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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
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
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionPill(Glyph.Gear, stringResource(R.string.cc_personalize), onPersonalize, personalizeRequester ?: firstRequester)
        // 原来的「传文件」先不删：需要时把下面这行恢复即可（弹窗代码仍在 HomeScreen 里注释保留）
        // ActionPill(Glyph.Folder, stringResource(R.string.cc_files), onFiles, filesRequester)
        ActionPill(Glyph.Gift, stringResource(R.string.donate_title), onFiles, filesRequester)
        ActionPill(Glyph.Trash, stringResource(R.string.cc_cleanup), onCleanup, cleanupRequester)
        ActionPill(Glyph.Switches, stringResource(R.string.cc_control_center), onControlCenter, controlRequester)
    }
}

/**
 * 正圆背景 + 图标；选中时向右展开露出文字（照欢喜桌面的样子）。
 */
@Composable
private fun ActionPill(glyph: Glyph, label: String, onClick: () -> Unit, requester: FocusRequester? = null) {
    Pressable(
        onClick = onClick,
        focusRequester = requester,
        focusedScale = 1.08f,
        modifier = Modifier.semantics { contentDescription = label },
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

package app.orchard.tv.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.system.ConfigBackup
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 橙龙定制：重装或换盒子后第一次起来，发现 /sdcard/Documents 里还有上次的配置备份，问一句要不要恢复。
 * 恢复完提示「重启桌面生效」，用户点「不用」就记住不再问。
 */
@Composable
fun ConfigRestoreDialog(
    backup: ConfigBackup.Backup?,
    onRestore: () -> Boolean,
    onDismiss: () -> Unit,
) {
    if (backup == null) return
    var done by remember(backup) { mutableStateOf(false) }
    var failed by remember(backup) { mutableStateOf(false) }
    val restoreFocus = remember { FocusRequester() }
    LaunchedEffect(backup) { runCatching { restoreFocus.requestFocus() } }
    LaunchedEffect(done) {
        if (done) {
            delay(2_400)
            onDismiss()
        }
    }
    BackHandler(enabled = !done) { onDismiss() }

    val when_ = remember(backup.at) {
        runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(backup.at)) }.getOrDefault("")
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF1C1C1E))
                .padding(horizontal = 34.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(stringResource(R.string.config_restore_title), style = Type.Headline)
            Spacer(Modifier.height(12.dp))
            BasicText(
                stringResource(R.string.config_restore_body, when_, backup.versionName, backup.count),
                style = Type.Body.copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(8.dp))
            val note = when {
                done -> R.string.config_restore_done
                failed -> R.string.config_restore_failed
                else -> R.string.config_restore_hint
            }
            BasicText(
                stringResource(note),
                style = Type.Caption.copy(
                    color = if (failed) Palette.Orange else Palette.SecondaryLabel,
                    textAlign = TextAlign.Center,
                ),
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!done) {
                    WideButton(stringResource(R.string.config_restore_yes), Glyph.Check, focusRequester = restoreFocus) {
                        failed = !onRestore()
                        done = !failed
                    }
                    WideButton(stringResource(R.string.config_restore_no), null) { onDismiss() }
                }
            }
        }
    }
}

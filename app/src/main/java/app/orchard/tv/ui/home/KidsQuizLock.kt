package app.orchard.tv.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.guard.KidsWatch
import app.orchard.tv.settings.KidsLock
import app.orchard.tv.settings.KidsTime
import app.orchard.tv.settings.Restricted
import app.orchard.tv.settings.RestrictedKind
import app.orchard.tv.system.QuizLink
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import kotlinx.coroutines.delay

/**
 * 家长打开「答题解锁」后的到点锁屏层：标题「时间到啦」，孩子可以答题换时间，家长用 PIN 放行。
 * 与 [KidsLockScreen] 同一套触发条件，只是多了一个答题的出口；答对后由 QuizRewardReceiver 加时。
 */
@Composable
fun KidsQuizLockScreen(
    lock: KidsLock?,
    pinOpen: Boolean,
    onQuiz: () -> Unit,
    onParent: (onRight: () -> Unit) -> Unit,
    onLeave: () -> Unit,
) {
    val context = LocalContext.current
    val rewardMinutes = remember { QuizLink.rewardMinutes(context) }
    var shown by remember { mutableStateOf(lock) }
    if (lock != null) shown = lock
    var granting by remember(lock != null) { mutableStateOf(false) }
    BackHandler(enabled = lock != null && !pinOpen) {}
    AnimatedVisibility(
        visible = lock != null,
        enter = fadeIn(tween(300, easing = Motion.EaseOut)),
        exit = fadeOut(tween(220, easing = Motion.EaseOut)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val current = shown ?: return@AnimatedVisibility
        val first = remember { FocusRequester() }
        LaunchedEffect(granting, pinOpen) {
            if (pinOpen) return@LaunchedEffect
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        if (current is KidsLock.Break) LaunchedEffect(current) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000)
            }
        }
        Box(
            Modifier.fillMaxSize().consumeTaps().background(Color.Black.copy(alpha = 0.9f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 640.dp)) {
                GlyphIcon(if (current is KidsLock.Break) Glyph.Sun else Glyph.Moon, Palette.Label, 44.dp)
                Spacer(Modifier.height(18.dp))
                val sub = when (current) {
                    KidsLock.DayUsed -> stringResource(R.string.kids_lock_day_sub, durationText(Restricted.usage.usedMs))
                    KidsLock.Late -> stringResource(
                        R.string.kids_lock_late_sub,
                        KidsTime.clock(Restricted.rules.startMinute),
                        KidsTime.clock(Restricted.rules.endMinute),
                    )
                    is KidsLock.Break -> {
                        val left = ((current.untilMs - now) / 1000).coerceAtLeast(0)
                        stringResource(R.string.kids_lock_break_sub, "%d:%02d".format(left / 60, left % 60))
                    }
                }
                BasicText(stringResource(R.string.quiz_lock_title), style = Type.LargeTitle.copy(textAlign = TextAlign.Center))
                Spacer(Modifier.height(10.dp))
                BasicText(sub, style = Type.Body.copy(color = Palette.SecondaryLabel, textAlign = TextAlign.Center))
                Spacer(Modifier.height(14.dp))
                BasicText(
                    stringResource(R.string.quiz_lock_answer_hint, rewardMinutes),
                    style = Type.Body.copy(color = Palette.SecondaryLabel, textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(26.dp))
                if (!granting) {
                    WideButton(stringResource(R.string.quiz_lock_answer), Glyph.Pencil, focusRequester = first) { onQuiz() }
                    Spacer(Modifier.height(12.dp))
                    WideButton(stringResource(R.string.kids_parent), Glyph.Shield) { onParent { granting = true } }
                } else {
                    BasicText(stringResource(R.string.kids_grant_title), style = Type.Headline)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WideButton(stringResource(R.string.kids_grant, 15), null, focusRequester = first) {
                            Restricted.allow(15); KidsWatch.poke()
                        }
                        WideButton(stringResource(R.string.kids_grant, 30), null) {
                            Restricted.allow(30); KidsWatch.poke()
                        }
                        WideButton(stringResource(R.string.kids_grant, 60), null) {
                            Restricted.allow(60); KidsWatch.poke()
                        }
                        WideButton(stringResource(R.string.kids_grant_day), null) {
                            Restricted.allow(null); KidsWatch.poke()
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    WideButton(
                        stringResource(if (Restricted.kind == RestrictedKind.Kids) R.string.cc_kids_leave else R.string.cc_elders_leave),
                        null,
                    ) { onLeave() }
                }
            }
        }
    }
}

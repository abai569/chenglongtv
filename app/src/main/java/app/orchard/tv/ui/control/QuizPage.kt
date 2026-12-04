package app.orchard.tv.ui.control

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.orchard.tv.HomeViewModel
import app.orchard.tv.R
import app.orchard.tv.system.QuizLink
import app.orchard.tv.ui.home.MenuRow
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import com.datitv.app.ParentPinPad

/** 每题奖励可选档位；点「每题奖励」进子菜单里选，不再点一下换一档。 */
private val REWARD_STEPS = listOf(5, 10, 15, 20, 30, 45, 60)

/**
 * 答题解锁（橙龙定制）：答题的后台组件始终启用，由 datitv 自己计时、自己锁屏，答对一题加它自己的时间。
 * 与桌面自带的儿童/长辈模式互不相干。
 */
@Composable
fun QuizPage(vm: HomeViewModel, takeFocus: Boolean) {
    val context = LocalContext.current
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("parent")
    var reward by remember { mutableStateOf(QuizLink.rewardMinutes(context)) }
    var picking by remember { mutableStateOf(false) }
    val questions = remember { QuizLink.questionCount(context) }

    // A reward picker is a nested page; consume Back before ControlCenter closes the panel.
    BackHandler(enabled = takeFocus && picking) { picking = false }

    // 面板的返回键处理在 preview 阶段，比这里先跑，会把返回键吃掉，子菜单就退不掉
    // （以前按返回是整个面板退回主页面，子菜单里选的状态全丢）。这个标记让面板放行。
    LaunchedEffect(picking) { vm.ccInnerBack = picking }
    DisposableEffect(Unit) { onDispose { vm.ccInnerBack = false } }

    // 每题奖励：进子菜单选，选完或返回就回主列表
    if (picking) {
        RewardSubmenu(
            vm = vm,
            current = reward,
            takeFocus = takeFocus,
            onBack = { picking = false },
            onPick = { minutes ->
                reward = minutes
                QuizLink.setRewardMinutes(context, minutes)
                vm.notify(context.getString(R.string.cc_quiz_reward_value, minutes))
                picking = false
            },
        )
        return
    }

    // 子菜单收起时整块主列表从组合里消失，remember 的 requester 全丢；所以按 vm 里记的行恢复：
    // 从「每题奖励」回来落在「每题奖励」，别处回来落回上次停的那行。
    LaunchedEffect(takeFocus, picking) {
        if (!takeFocus || picking) return@LaunchedEffect
        withFrameNanos { }
        val wanted = vm.ccFocusMemo[MEMO_QUIZ]
        val shown = wanted != null && runCatching { req(wanted).requestFocus() }.isSuccess
        if (!shown) runCatching { first.requestFocus() }
    }

    Column(Modifier.fillMaxWidth()) {
        BasicText(
            stringResource(R.string.cc_quiz),
            style = Type.Headline,
            modifier = Modifier.padding(start = 14.dp, bottom = 4.dp),
        )
        BasicText(
            stringResource(R.string.cc_quiz_hint),
            style = Type.Caption.copy(color = Palette.SecondaryLabel),
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        )

        MenuRow(
            Glyph.Shield,
            stringResource(R.string.cc_quiz_parent),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            onFocused = { vm.ccFocusMemo[MEMO_QUIZ] = "parent" },
            trailing = stringResource(R.string.cc_quiz_bank_value, questions),
            onClick = { QuizLink.settingsPage(context) },
        )

        MenuRow(
            Glyph.Gift,
            stringResource(R.string.cc_quiz_reward),
            trailing = stringResource(R.string.cc_quiz_reward_value, reward),
            focusRequester = req("reward"),
            onFocused = { vm.ccFocusMemo[MEMO_QUIZ] = "reward" },
            onClick = {
                ParentPinPad.show(
                    context = context,
                    onVerified = {
                        reward = QuizLink.rewardMinutes(context)
                        picking = true
                    },
                    onCancel = { runCatching { req("reward").requestFocus() } },
                )
            },
        )

        MenuRow(
            Glyph.Play,
            stringResource(R.string.cc_quiz_try),
            trailing = "›",
            focusRequester = req("try"),
            onFocused = { vm.ccFocusMemo[MEMO_QUIZ] = "try" },
            onClick = { QuizLink.testAnswer(context) },
        )

        Spacer(Modifier.height(10.dp))
        BasicText(
            stringResource(R.string.cc_quiz_note),
            style = Type.Caption.copy(color = Palette.TertiaryLabel),
            modifier = Modifier.padding(start = 14.dp, end = 14.dp),
        )
    }
}

/** 每题奖励子菜单：跟控制中心其他子页一样的样式，一个返回行 + 档位列表，不弹窗。 */
@Composable
private fun RewardSubmenu(
    vm: HomeViewModel,
    current: Int,
    takeFocus: Boolean,
    onBack: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    // Each authenticated entry starts on the saved value, not the last focused row.
    // An unmatched legacy value is preserved until the parent confirms a new choice.
    LaunchedEffect(takeFocus, current) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        val minutes = current.takeIf { it in REWARD_STEPS } ?: REWARD_STEPS.first()
        runCatching { req("m$minutes").requestFocus() }
    }
    Column(Modifier.fillMaxWidth()) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.cc_quiz_reward),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            onFocused = { vm.ccFocusMemo[MEMO_REWARD] = "back" },
            trailing = "",
            onClick = onBack,
        )
        Spacer(Modifier.height(6.dp))
        BasicText(
            stringResource(R.string.cc_quiz_reward_pick_hint),
            style = Type.Caption.copy(color = Palette.SecondaryLabel),
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        )
        Column(Modifier.fillMaxWidth()) {
            REWARD_STEPS.forEach { minutes ->
                MenuRow(
                    Glyph.Gift,
                    minutesLabel(minutes),
                    trailing = if (minutes == current) "✓" else "",
                    focusRequester = req("m$minutes"),
                    onFocused = { vm.ccFocusMemo[MEMO_REWARD] = "m$minutes" },
                    onClick = { onPick(minutes) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            MenuRow(Glyph.ChevronLeft, stringResource(R.string.cc_quiz_reward_cancel), onClick = onBack)
        }
    }
}

/** 「15 分钟」这类文案，避免为每个档位加字符串资源。 */
private fun minutesLabel(minutes: Int): String = "$minutes 分钟"

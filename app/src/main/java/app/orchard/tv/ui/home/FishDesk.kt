package app.orchard.tv.ui.home

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.orchard.tv.fish.FishScene
import app.orchard.tv.fish.FishSettings
import app.orchard.tv.fish.LauncherIcon
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type

private val FishCream = Color(0xFFEEF0DD)
private val FishDeep = Color(0xFF163F36)
private val FishPanel = Color(0xF2EEF3EC)

/**
 * 左下角四按钮（原 GenTV 三按钮 + 新增打窝）：成就/钓鱼/打窝/喂鱼，只在水猫钓鱼壁纸激活时挂。
 * 焦点链：四按钮互链，最右喂鱼往右落 dock 第一格，往上落 dock 第一格。
 */
@Composable
fun FisherBar(
    active: Boolean,
    achievementRequester: FocusRequester,
    fishingRequester: FocusRequester,
    chumRequester: FocusRequester,
    feedRequester: FocusRequester,
    dockFirst: FocusRequester?,
    onAchievements: () -> Unit,
    asleep: Boolean,
    controlCenter: FocusRequester? = null,
    /** 功能键按下键落到哪（第二行第一个应用）。 */
    downTo: FocusRequester? = null,
    /** 最左成就键往左回到哪（离开应用行时出发的那一格），四个功能键由此加入左右大循环。 */
    leftExit: FocusRequester? = null,
    /** 焦点在四个功能键之一上时置位：HomeScreen 据此不拦左右键，让按钮自己的链生效。 */
    onFishFocus: (Boolean) -> Unit = {},
) {
    if (!active) return
    val achievement = achievementRequester
    val fishing = fishingRequester
    val chum = chumRequester
    val alpha = if (asleep) 0.3f else 1f
    Box(
        Modifier
            .fillMaxSize()
            // 原版按屏幕百分比定位：left=50/1600≈3%、top=730/900≈81%，宽 225/1600≈14%、高 105/900≈12%。
            // 用 align+padding 把这一行钉在左下角；之前用 fillMaxSize().padding().size() 外层仍撑满整屏，
            // Row 的 SpaceEvenly 就把三个按钮摊到了整行（成就在左、钓鱼在中、喂鱼在右）。
            // 对齐的是「功能键图标下沿」与「dock 应用图标下沿」，不是文字下沿。
            // dock 图标下沿离屏底 87dp；功能键图标下面还有 3dp 间隔 + 约 18dp 文字，
            // 所以 Row 底边要再往下 21dp → bottom = 66dp，图标下沿才落在 87dp。
            .padding(start = 30.dp, bottom = 66.dp)
            .wrapContentSize(Alignment.BottomStart),
    ) {
        Row(
            // 四个按钮：成就/钓鱼/打窝/喂鱼，宽度比原版三按钮略宽，仍聚在左下角。
            Modifier.size(180.dp, 63.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左键没接线时别指向自己（以前指向成就键自己，按左键焦点不动）：走几何搜索。
            FishAction("成就", LauncherIcon.ACHIEVEMENT, achievement, leftExit, fishing, controlCenter, onAchievements, alpha, downTo = downTo, onFocus = onFishFocus)
            FishAction("钓鱼", LauncherIcon.FISHING, fishing, achievement, chum, controlCenter, {
                FishScene.startFishing()
            }, alpha, downTo = downTo, onFocus = onFishFocus)
            // 打窝：窝料投到鱼钩下；喂鱼：整片水域随机撒。两个独立入口。
            FishAction("打窝", LauncherIcon.WATER, chum, fishing, feedRequester, controlCenter, {
                FishScene.feed(atHook = true)
            }, alpha, downTo = downTo, onFocus = onFishFocus)
            FishAction("喂鱼", LauncherIcon.FEED, feedRequester, chum, dockFirst, controlCenter, {
                FishScene.feedRandom()
            }, alpha, downTo = downTo, onFocus = onFishFocus)
        }
    }
}

/**
 * 锦鲤池塘桌面左下角的单颗喂鱼键：跟小猫钓鱼功能键同一套样式（玻璃填充 + 焦点环），
 * 按下走池塘 WebView 原有的撒食入口。15 秒无操作的压暗由整个前景层统一处理。
 */
@Composable
fun PondFeedBar(
    active: Boolean,
    feedRequester: FocusRequester,
    controlCenter: FocusRequester? = null,
    /** 左右大循环：喂鱼键往左/往右落到的应用格（跟小猫钓鱼功能键同一套接线）。 */
    leftTo: FocusRequester? = null,
    rightTo: FocusRequester? = null,
    /** 按下键落到的格子（dock 第一格）：不接的话按「下」焦点原地不动。 */
    downTo: FocusRequester? = null,
    onFocus: (Boolean) -> Unit = {},
) {
    if (!active) return
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 30.dp, bottom = 66.dp)
            .wrapContentSize(Alignment.BottomStart),
    ) {
        Row(Modifier.size(60.dp, 63.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            FishAction(
                "喂鱼", LauncherIcon.FEED, feedRequester,
                leftTo = leftTo, rightTo = rightTo, upTo = controlCenter, downTo = downTo,
                onClick = { app.orchard.tv.wallpaper.Pond.holder.view?.let { app.orchard.tv.wallpaper.Pond.feed(it) } },
                alpha = 1f,
                onFocus = onFocus,
            )
        }
    }
}

@Composable
private fun FishAction(
    label: String,
    icon: Int,
    requester: FocusRequester,
    leftTo: FocusRequester?,
    rightTo: FocusRequester?,
    upTo: FocusRequester?,
    onClick: () -> Unit,
    alpha: Float,
    downTo: FocusRequester? = null,
    onFocus: (Boolean) -> Unit = {},
) {
    Pressable(
        onClick = onClick,
        focusRequester = requester,
        // 上键显式落到控制中心按钮：focusProperties 的 up 在这四按钮上实测不生效，
        // 几何搜索又找不到（按钮在左下、控制中心在右上），所以直接接管。
        onKey = { e ->
            if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.keyCode == NativeKeyEvent.KEYCODE_DPAD_UP) {
                if (upTo?.requestFocus() == true) true else false
            } else false
        },
        modifier = Modifier
            .graphicsLayerAlpha(alpha)
            .onFocusChanged { onFocus(it.isFocused) }
            .focusProperties {
                left = leftTo ?: FocusRequester.Default
                right = rightTo ?: FocusRequester.Default
                up = upTo ?: FocusRequester.Default
                // 以前没接线时 down 指向自己，按「下」焦点原地不动；现在走几何搜索。
                down = downTo ?: FocusRequester.Default
            },
        focusedScale = 1.08f,
    ) { state ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // 填充色跟随桌面玻璃设置：液态=半透明白+细描边（透镜），磨砂=稍实的白填充。
            val liquid = app.orchard.tv.settings.AerialSettings.glassLiquid
            val fill = if (state.focused) Color.White.copy(alpha = if (liquid) 0.22f else 0.28f)
                       else Color.White.copy(alpha = if (liquid) 0.10f else 0.16f)
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .then(if (liquid) Modifier.border(1.5.dp, Color.White.copy(alpha = if (state.focused) 0.55f else 0.18f), CircleShape) else Modifier),
                Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        LauncherIcon(ctx, icon).apply {
                            setInk(if (state.focused) FishDeep.toArgbCompat() else 0xffe3e7cf.toInt())
                        }
                    },
                    modifier = Modifier.size(23.dp),
                )
            }
            Spacer(Modifier.height(3.dp))
            BasicText(
                label,
                style = Type.Caption.copy(
                    color = if (state.focused) Color.White else FishCream,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

private fun Color.toArgbCompat(): Int =
    (this.alpha * 255).toInt().shl(24) or (red * 255).toInt().shl(16) or (green * 255).toInt().shl(8) or (blue * 255).toInt()

private fun Modifier.graphicsLayerAlpha(value: Float): Modifier =
    this.then(Modifier.alpha(value))

/** 钓到鱼的提示气泡：原版左上角，5 秒消失由 FishScene 控制。 */
@Composable
fun FishCatchToast(visible: Boolean) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.padding(start = 20.dp, top = 94.dp)) {
            BasicText(
                FishScene.catchMessage,
                style = Type.Body.copy(color = FishDeep, fontSize = 13.sp),
                modifier = Modifier
                    .background(FishPanel, RoundedCornerShape(9.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}

/** 弹窗外壳：和桌面其它面板一样，跟随设置里的磨砂/液态玻璃（liquidGlass）。 */
@Composable
private fun FishOverlay(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .consumeTaps(),
        Alignment.Center,
    ) {
            Column(
                Modifier
                    .width(456.dp)
                    .heightIn(max = 440.dp)
                    .consumeTaps()
                    .liquidGlass(28.dp)
                    .padding(28.dp),
            ) {
            // 不要「关闭/知道了」按钮：按返回键即可收起（HomeScreen 统一处理）。
            BasicText(title, style = Type.LargeTitle)
            BasicText(subtitle, style = Type.Callout.copy(color = Color.White.copy(alpha = 0.7f)), modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
            // 行区可滚动：电视上字号大、面板装不下时往下按焦点会自己滚过来，行不会被裁没。
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

/** 一日鱼缘：今天的渔获与功德，按 fish id 防重复记账。 */
@Composable
fun FishAchievementPanel(visible: Boolean, onDismiss: () -> Unit) {
    if (!visible) return
    val context = LocalContext.current
    // 记本在组合期建（要 GL 资源和 SoundPool，同步建会卡一帧）：挪到副作用里。
    LaunchedEffect(visible) { FishScene.journal() ?: FishScene.acquire(context) }
    // 钓到新鱼会把这个版本号加一：读它，面板才会跟着刷新（以前面板开着也不更新）。
    val revision = FishScene.journalRevision
    val journal = FishScene.journal()
    // 记本是普通对象，钓鱼回来才有新数据：版本号一变就重读一次。
    val entries = remember(revision) { journal?.entries().orEmpty() }
    val merit = remember(revision) { journal?.merit() ?: 0 }
    FishOverlay("一日鱼缘", "今日功德与渔获  ·  以这台设备的本地日期记账", onDismiss) {
        Row(
            Modifier
                .smoothBackground(Color.White.copy(alpha = 0.08f), 16.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                "$merit  今日功德",
                style = Type.Body.copy(color = Color(0xFFDFC892), fontSize = 20.sp),
                modifier = Modifier.weight(1f),
            )
            BasicText("${entries.size} 尾 · 今日渔获", style = Type.Caption.copy(color = Color.White.copy(alpha = 0.75f)))
        }
        Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) {
            BasicText(
                "今日尚无渔获\n去池畔坐坐，静候一尾有缘鱼。",
                style = Type.Caption.copy(color = Color.White.copy(alpha = 0.75f)),
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            entries.takeLast(6).reversed().forEach { entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .smoothBackground(Color.White.copy(alpha = 0.05f), 9.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(entry.fish.name, style = Type.Caption.copy(color = Color.White))
                        BasicText(
                            "${java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date(entry.timestamp))} · ${entry.fish.grams / 1000f}kg",
                            style = Type.Caption.copy(color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp),
                        )
                    }
                    BasicText("+${entry.fish.merit} 功德", style = Type.Caption.copy(color = Color(0xFFDFC892)))
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

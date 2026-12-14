package app.orchard.tv.ui.home

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.orchard.tv.settings.AerialSettings
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

/** 精灵图的格子边长：素材按 144 导出，电视上最大显示 160px，够用。 */
private const val CELL = 144
private const val COLS = 6

/** 每个家庭：四个人，从左到右排，最右边是主角。 */
enum class PetFamily(val key: String) {
    Peppa("peppa"),
    Bluey("bluey");

    val members: List<PetKind>
        get() = when (this) {
            Peppa -> listOf(PetKind.Daddy, PetKind.Mummy, PetKind.George, PetKind.Peppa)
            Bluey -> listOf(PetKind.Bandit, PetKind.Chilli, PetKind.Bingo, PetKind.Bluey)
        }

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Peppa
    }
}

/**
 * 桌面上能选的宠物。[rows] 是精灵图的行数：6 行的多一行「踩泥坑」（小猪佩奇一家），
 * 5 行的只有待机/走路/睡觉/开心/转圈。[roleScale] 保留一家人的身高差。
 */
enum class PetKind(
    val key: String,
    val asset: String,
    val label: String,
    val rows: Int,
    val roleScale: Float,
    val family: PetFamily?,
) {
    Off("off", "", "关", 5, 1f, null),
    Long("long", "pet/long.webp", "橙小龙", 5, 0.92f, null),
    Bluey("bluey", "pet/bluey.webp", "布鲁伊", 5, 1.00f, PetFamily.Bluey),
    Bandit("bandit", "pet/bandit.webp", "班迪", 5, 1.06f, PetFamily.Bluey),
    Chilli("chilli", "pet/chilli.webp", "琪莉", 5, 1.02f, PetFamily.Bluey),
    Bingo("bingo", "pet/bingo.webp", "宾果", 5, 0.84f, PetFamily.Bluey),
    Peppa("peppa", "pet/peppa.webp", "佩奇", 6, 1.00f, PetFamily.Peppa),
    George("george", "pet/george.webp", "乔治", 6, 0.95f, PetFamily.Peppa),
    Mummy("mummy", "pet/mummy.webp", "猪妈妈", 6, 1.02f, PetFamily.Peppa),
    Daddy("daddy", "pet/daddy.webp", "猪爸爸", 6, 1.05f, PetFamily.Peppa);

    /** 只有佩奇一家（6 行）会踩泥坑。 */
    val hasPuddle: Boolean get() = rows >= 6

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Long
        /** 单只模式能选的那些（不含「关」）。 */
        val singles: List<PetKind> get() = listOf(Long, Bluey, Bandit, Chilli, Bingo, Peppa, George, Mummy, Daddy)
    }
}

/** 单个 / 家庭。 */
enum class PetMode(val key: String) {
    Single("single"), Family("family");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Single
    }
}

/** 宠物大小三档；家庭模式共用这一个设置。 */
enum class PetSize(val key: String, val dp: Int) {
    Small("small", 44),
    Medium("medium", 64),
    Large("large", 80);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Medium
    }
}

/** 精灵图的行就是动作：0 待机、1 走路、2 睡觉、3 开心、4 转圈、5 踩泥坑（只有 6 行的有）。 */
enum class PetAction(val row: Int) { Idle(0), Walk(1), Sleep(2), Happy(3), Spin(4), Puddle(5) }

/** 每只宠物一张图，读一次就缓存着。 */
private object PetSheets {
    private val cache = HashMap<String, ImageBitmap?>()

    fun load(context: Context, kind: PetKind): ImageBitmap? {
        if (kind == PetKind.Off) return null
        return cache.getOrPut(kind.key) {
            runCatching {
                context.assets.open(kind.asset).use { BitmapFactory.decodeStream(it).asImageBitmap() }
            }.getOrNull()
        }
    }
}

/** 每拍 0.25 秒；一整套循环：待机 4s → 走路 10s → 待机 4s → 睡觉 15s。 */
private const val TICK_MS = 250L
private const val IDLE_TICKS = 16
private const val WALK_TICKS = 40
private const val SLEEP_TICKS = 60
private const val CYCLE_TICKS = IDLE_TICKS + WALK_TICKS + IDLE_TICKS + SLEEP_TICKS

/**
 * dock 上的宠物。给它一个泳道（[laneFrom]..[laneTo] 是整条 dock 的比例区间），
 * 它只在里面来回走；家庭模式下每只分一段，所以不会重叠。
 *
 * 起始位置、起始帧、起始计时、速度都按宠物随机，避免几只看起来像复制粘贴。
 * [paused] 为真（打开面板 / 屏保 / 熄屏）时冻结动画，省电。
 */
@Composable
fun DockPet(
    kind: PetKind,
    left: Dp,
    span: Dp,
    baseline: Dp,
    size: Dp,
    poke: Int,
    paused: Boolean,
    laneFrom: Float = 0f,
    laneTo: Float = 1f,
    modifier: Modifier = Modifier,
) {
    if (kind == PetKind.Off) return
    val context = LocalContext.current
    val sheet = remember(kind) { PetSheets.load(context, kind) } ?: return

    // 每只宠物的随机相位：起始位置、起始帧、起始计时、速度
    val seed = remember(kind) { Random.nextFloat() }
    // Start moving at once: a fresh pet (or a switched family) used to begin at a random phase,
    // often inside the 15 s Sleep or 4 s Idle stretch, so it looked frozen after selection.
    var action by remember(kind) { mutableStateOf(if (AerialSettings.petDances) PetAction.Spin else PetAction.Walk) }
    var frame by remember(kind) { mutableIntStateOf((seed * COLS).toInt() % COLS) }
    var at by remember(kind) { mutableFloatStateOf(0.15f + seed * 0.7f) }
    var dir by remember(kind) { mutableIntStateOf(if (seed > 0.5f) -1 else 1) }
    // Phase starts inside the first Walk window, with a small offset so a family does not move in lockstep.
    var quiet by remember(kind) { mutableIntStateOf(IDLE_TICKS + (seed * (WALK_TICKS / 2f)).toInt()) }
    var hold by remember(kind) { mutableStateOf<PetAction?>(null) }   // 暂时接管（开心 / 踩泥坑）
    val speedScale = remember(kind) { 0.85f + Random.nextFloat() * 0.3f }
    val dSlot = if (kind.hasPuddle) PetAction.Puddle else PetAction.Happy

    // 换帧：走路/转圈 12fps，开心/泥坑 10fps，其余 6fps
    LaunchedEffect(kind, action, paused) {
        if (paused) return@LaunchedEffect
        val per = when (action) {
            PetAction.Walk, PetAction.Spin -> 83L
            PetAction.Happy, PetAction.Puddle -> 100L
            else -> 166L
        }
        while (true) {
            delay(per)
            frame = (frame + 1) % COLS
        }
    }

    // 行为循环：只决定状态，不动位置
    LaunchedEffect(kind, paused) {
        if (paused) return@LaunchedEffect
        while (true) {
            delay(TICK_MS)
            if (hold != null) continue
            quiet++
            if (quiet >= CYCLE_TICKS) quiet = 0
            action = when {
                quiet < IDLE_TICKS -> PetAction.Idle
                quiet < IDLE_TICKS + WALK_TICKS ->
                    if (AerialSettings.petDances) PetAction.Spin else PetAction.Walk
                quiet < IDLE_TICKS + WALK_TICKS + IDLE_TICKS -> PetAction.Idle
                else -> PetAction.Sleep
            }
        }
    }

    // Switching dance/walk must answer at once. The behaviour loop only reads petDances inside its
    // Walk window, so without this the choice sat idle until the next window (up to ~33 s later).
    LaunchedEffect(AerialSettings.petDances, kind) {
        quiet = IDLE_TICKS + (seed * (WALK_TICKS / 2f)).toInt()
        action = if (AerialSettings.petDances) PetAction.Spin else PetAction.Walk
        hold = null
    }

    // 随机开心：每 20~40 秒插一次
    LaunchedEffect(kind, paused) {
        if (paused) return@LaunchedEffect
        delay(20_000L + (Random.nextFloat() * 20_000f).toLong())
        while (true) {
            if (hold == null) {
                hold = PetAction.Happy
                delay(1_600)
                hold = null
            }
            delay(20_000L + (Random.nextFloat() * 20_000f).toLong())
        }
    }

    // 位置：按屏幕帧连续推进，只在泳道内来回
    LaunchedEffect(kind, action, paused) {
        if (paused) return@LaunchedEffect
        if (action != PetAction.Walk && action != PetAction.Spin) return@LaunchedEffect
        val base = if (action == PetAction.Spin) 0.028f else 0.045f
        val speed = base * speedScale
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1_000_000_000f
            last = now
            at = (at + dir * speed * dt).coerceIn(0.02f, 0.98f)
            if (at <= 0.02f) dir = 1
            if (at >= 0.98f) dir = -1
        }
    }

    // 遥控器一动：有泥坑的踩泥坑，没有的开心
    LaunchedEffect(poke) {
        if (poke == 0) return@LaunchedEffect
        quiet = 0
        hold = dSlot
        delay(if (dSlot == PetAction.Puddle) 2_400 else 1_800)
        hold = null
    }

    val shown = hold ?: action

    // 画布固定成整条 dock 宽；位置在绘制时平移，节点布局不动，不会有残影
    Canvas(
        modifier
            .offset { IntOffset(left.roundToPx(), (baseline - size).roundToPx()) }
            .size(span, size),
    ) {
        val side = (size * kind.roleScale).toPx()
        val laneStart = span.toPx() * laneFrom
        val laneW = span.toPx() * (laneTo - laneFrom)
        val x = laneStart + (laneW - side).coerceAtLeast(0f) * at
        val y = size.toPx() - side
        val col = frame.coerceIn(0, COLS - 1)
        val row = shown.row.coerceIn(0, kind.rows - 1)
        withTransform({
            if (dir < 0) scale(scaleX = -1f, scaleY = 1f, pivot = Offset(x + side / 2f, y + side / 2f))
        }) {
            drawImage(
                image = sheet,
                srcOffset = IntOffset(col * CELL, row * CELL),
                srcSize = IntSize(CELL, CELL),
                dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                filterQuality = FilterQuality.High,
            )
        }
    }
}

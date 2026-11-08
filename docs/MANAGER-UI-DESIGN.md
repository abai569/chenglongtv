# 橙龙电视管理器 · 界面设计规范 v1.0

> 适用：`manager/` 模块（包名 `app.orchard.manager`），Jetpack Compose + Material3，minSdk 21。
> 基线设备：1080×2400（412dp × 914dp，密度 2.625x）。所有数值一律 `dp` / `sp`，不写 px。
> 本文件是**实现依据**，不是灵感稿：数值即代码，阿码照抄即可。

---

## 0. 先解决用户吐槽的 7 个问题（设计决策对照）

| 用户反馈 | 真实根因 | 本规范的解 |
|---|---|---|
| IP 输入框文字被裁成「10 0 0164」 | `OutlinedTextField` 被 `Modifier.height(52.dp)` 写死，内部 padding + `titleLarge`(22sp) 让文字基线掉出可视区，**小数点正好在基线上被切掉** | 禁止 `OutlinedTextField` + 固定高度。改 `BasicTextField` + 自绘 decorationBox：高 `heightIn(min = 52.dp)`、字号 17sp、行高 24sp、无边框容器 |
| 断开连接是个整行大按钮 | 视觉层级失衡，低频操作占满一行 | 降级为状态行右侧的**文字按钮**（13sp / #6B7280），点击区 44dp |
| 底部控制台压住列表 | `Column { LazyColumn(weight(1f)); ConsoleTv() }`，控制台常驻 150dp 抢空间 | 改成「折叠日志条 56dp + 上滑面板」。折叠条放进 `Scaffold(bottomBar)`，列表用 `contentPadding` 让位 |
| 装饰天线「╲╱」很怪 | 用字符画糊了个拟物 | 删除。折叠条只用 1dp 顶边 + 文字，面板用 36×4dp 把手 |
| 功能列表没有图标感 | `Text("TV")` / `"⌁"` / `"＋"` 当图标，字体字符不是图标 | 统一 40dp 圆角方块 + 22dp 线性图标（`res/drawable/ic_*.xml`），同一套描边规格 |
| 卸载列表没有应用名 | 列表只显示包名 | 主行应用名（读 APK label）+ 副行包名 + 48dp 应用图标（无图标时首字母色块） |
| 整体没美感 | 7 个高饱和色块 + 12 种灰度 + 阴影堆叠 | 收敛为 1 个品牌色 + 4 级文字色 + 描边代替阴影；橙色只出现在主操作与图标 |

---

## 1. 设计基调

**暖白底 + 纯白卡片 + 1dp 细描边**，靠留白和层级做质感，不靠阴影和特效。
**橙色只给「主操作」和「图标」**，一屏最多 1 个实心橙按钮，其余都是文字/描边。
**信息三级收敛**：一屏看完连接卡 + 7 项功能 + 日志条，不用滚动、不用底部导航。

---

## 2. 颜色 Token

```kotlin
// ui/theme/ManagerColors.kt
object Mg {
    // 底色
    val Bg           = Color(0xFFF7F7F9) // 页面背景，暖白，比纯白低 3% 明度
    val Surface      = Color(0xFFFFFFFF) // 卡片 / 折叠日志条
    val SurfaceSub   = Color(0xFFF3F4F6) // 输入框、内嵌块、历史 chip
    val SurfacePress = Color(0xFFF5F6F8) // 列表行按下

    // 品牌橙
    val Primary       = Color(0xFFF97316) // 主色：实心按钮、图标描边、强调
    val PrimaryPressed= Color(0xFFEA6A0F) // 主色按下态
    val PrimarySoft   = Color(0xFFFFF3EA) // 主色 8~12% 底：图标底、自动查找、高亮 chip
    val PrimaryDeep   = Color(0xFFEA6A0F) // 浅橙底上的图标/文字，保证对比度 ≥ 4.5:1
    val OnPrimary     = Color(0xFFFFFFFF)

    // 文字（4 级，不再加）
    val TextPrimary   = Color(0xFF111827) // 标题、列表主行
    val TextBody      = Color(0xFF374151) // 正文
    val TextSecondary = Color(0xFF6B7280) // 副标题、说明
    val TextTertiary  = Color(0xFF9CA3AF) // 提示、占位、版本号

    // 线与禁用
    val Divider       = Color(0xFFECEDF0) // 分割线（列表行间）
    val Border        = Color(0xFFF0F1F3) // 卡片描边
    val BorderStrong  = Color(0xFFE5E7EB) // 输入框聚焦前、chip 描边
    val Disabled      = Color(0xFFE9EAEE)
    val IconMuted     = Color(0xFFC7CBD1) // 右侧箭头

    // 语义色
    val Success       = Color(0xFF16A34A)
    val SuccessSoft   = Color(0xFFE9F8EF)
    val Warning       = Color(0xFFD97706)
    val WarningSoft   = Color(0xFFFFF6E5)
    val Danger        = Color(0xFFDC2626)
    val DangerSoft    = Color(0xFFFDEDED)

    // 日志区（唯一深色区域，收敛视线）
    val LogBg         = Color(0xFF1B2030)
    val LogTitle      = Color(0xFFE9ECF2)
    val LogText       = Color(0xFFB9C0CE)
    val LogTime       = Color(0xFF6E7687)
    val LogBtnBg      = Color(0xFF2B3143)
    val LogBtnText    = Color(0xFFCBD2DF)
    val LogHandle     = Color(0xFF394150)
}
```

`lightColorScheme` 映射：`primary = Primary`、`onPrimary = OnPrimary`、`background = Bg`、`surface = Surface`、`onSurface = TextPrimary`、`outlineVariant = Divider`、`error = Danger`、`surfaceVariant = SurfaceSub`。

**颜色硬规则**
1. 页面里出现的彩色只允许：品牌橙、语义三色（成功/警告/危险）。
2. 7 个功能图标**同一颜色**（`PrimarySoft` 底 + `PrimaryDeep` 图标），不搞七彩。
3. 未连接不用红色（红色只表示失败/危险）。未连接 = 灰点 + `TextSecondary`。
4. 不用纯黑 `#000000`、不用 `< 0.5dp` 的线（会消失）。

---

## 3. 字号 / 字重 / 行高

系统字体（`FontFamily.Default`），包名与版本号单独用 `FontFamily.Monospace`。字重只允许 400 / 500 / 600 / 700 四档。

| 角色 | 字号 | 字重 | 行高 | 字距 | 颜色 | Compose |
|---|---|---|---|---|---|---|
| 页面主标题（首页） | 24sp | 600 | 32sp | 0 | `TextPrimary` | `MgType.pageTitle` |
| 二级页标题 | 20sp | 600 | 28sp | 0 | `TextPrimary` | `MgType.subTitle` |
| 卡片标题 / 列表主行 | 16sp | 600 | 22sp | 0 | `TextPrimary` | `MgType.cardTitle` |
| 正文 | 14sp | 400 | 21sp | 0 | `TextBody` | `MgType.body` |
| 副标题 / 列表副行 | 13sp | 400 | 18sp | 0 | `TextSecondary` | `MgType.sub` |
| 微提示 / 占位 | 12sp | 400 | 18sp | 0 | `TextTertiary` | `MgType.hint` |
| 主按钮文字 | 16sp | 600 | 20sp | 0 | `OnPrimary` | `MgType.btnPrimary` |
| 次按钮 / 行内操作 | 13sp | 500 | 18sp | 0 | 按语义 | `MgType.btnGhost` |
| Chip | 12sp | 500 | 16sp | 0 | 按状态 | `MgType.chip` |
| IP 输入 | 17sp | 500 | 24sp | 0.4sp | `TextPrimary` | `MgType.input` |
| 日志正文 | 12sp | 400 | 18sp | 0 | `LogText` | `MgType.log` |
| 日志时间 | 11sp | 400 | 18sp | 0 | `LogTime` | `MgType.logTime` + Monospace |
| 应用图标首字母 | 18sp | 700 | 20sp | 0 | `PrimaryDeep` | 内联 |
| 对话框标题 | 18sp | 600 | 26sp | 0 | `TextPrimary` | `MgType.dialogTitle` |

**硬规则**：一页最多 4 种字号；所有中文行高 = 字号 × 1.35~1.4（已在上表取整）。

---

## 4. 间距与圆角

### 4.1 间距（8dp 栅格，允许 2dp 级微调）

| 用途 | 数值 |
|---|---|
| 页面左右边距 | **20dp** |
| 状态栏 / 手势区安全间距 | `statusBarsPadding()` / `navigationBarsPadding()`，另加 4dp |
| 页面顶部到标题 | 8dp |
| 标题 → 标语 | 4dp |
| 标语 → 连接卡 | 20dp |
| 卡片与卡片之间 | 12dp |
| 卡片内边距 | 16dp（列表卡片上下 0，行内左右 16dp） |
| 连接卡内部行间距 | 10dp；状态行 → IP 行 12dp；IP 行 → 提示 10dp；提示 → chips 12dp；已连接设备信息前 14dp |
| 功能行高 | **64dp**（上下 11dp，图标 40dp + 文字块 42dp 居中） |
| 功能行内：图标 → 文字 | 14dp；文字 → 箭头 | 自适应，箭头右边距 2dp |
| 二级页列表行高 | **68dp**（上下 12dp） |
| 底部折叠日志条 | 56dp + 导航栏 inset |
| 列表底部留白 | 折叠条高度已由 `Scaffold` 让位，另加 12dp `contentPadding.bottom` |
| 按钮组间距（对话框） | 8dp |
| Toast 距底 | 折叠条上方 16dp |

**一屏预算校验（412×914dp）**：8+32+4+20+20 + 连接卡 154 + 12 + 功能卡 454 + 12 + 日志条 56 = **772dp**，余 142dp。连接卡带 chips（+40）或设备信息（+60）仍不超 914dp，故**首页首屏无需滚动**。任何改动都要守住这个预算。

### 4.2 圆角

| 元素 | 圆角 |
|---|---|
| 卡片（连接卡、功能卡、二级页卡片） | **20dp** |
| 图标底座 40dp | 12dp |
| 按钮（高度 40 / 52） | 12dp（52dp 主按钮用 14dp） |
| IP 输入框 | 14dp |
| Chip | 999dp（全圆） |
| 应用图标 48dp | 12dp |
| 提示条 / 内嵌信息块 | 12dp |
| 对话框 | 24dp |
| 日志面板（展开） | 顶部 20dp，底部 0 |
| Toast | 12dp |

### 4.3 阴影

**默认不用阴影，用 1dp 描边**（`Border`）。这是本设计的质感来源。

| 元素 | elevation | 说明 |
|---|---|---|
| 普通卡片 | 0dp + 1dp `Border` 描边 | 绝不用 Material 默认 1dp 阴影 |
| 展开的日志面板 | 8dp，`ambientColor = #0F172A` @ 8% | 唯一有投影的元素 |
| 对话框 | 16dp | |
| Toast | 6dp | |
| 按下态 | 不加阴影，不位移 | 只改背景色 |

---

## 5. 首页逐区布局

结构：`Scaffold(containerColor = Bg, bottomBar = { LogDockBar() })` → `LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, top = 8.dp, bottom = 12.dp))`。

### 5.1 顶部标语（区分首页 / 二级页）

首页（无返回）：

```
┌ 20dp ─────────────────────────────┐
│ 8dp                               │
│ 橙龙电视管理器        24sp/600/32   │  ← 「橙龙」用 Primary，「电视管理器」用 TextPrimary
│ 4dp                               │
│ 免 root · 装橙龙桌面 · 修默认桌面 · 装应用   13sp/400/18 TextSecondary
│ 20dp                              │
└───────────────────────────────────┘
```
- 左对齐，不居中。整行 `fillMaxWidth()`，不带点击。
- 标语过长时 `maxLines = 1, overflow = Ellipsis`；宽度不足时改为「装橙龙桌面 · 修默认桌面 · 装应用」（去掉「免 root」，那三字放连接卡提示里）。
- 版本号不进首页头部，放日志面板标题右侧。

### 5.2 连接卡

`Card(shape = 20dp, colors = Surface, border = 1dp Border, elevation = 0) { Column(padding 16dp, spacing 10dp) }`

**第 1 行 · 状态行**（高 32dp，`verticalAlignment = CenterVertically`）

| 元素 | 规格 |
|---|---|
| 状态点 | 8dp 圆，`CircleShape`，距文字 8dp |
| 状态文字 | 15sp / 600 / `TextPrimary`（不带颜色语义，颜色只给点） |
| 右侧控件 | 未连接时「自动查找」pill：高 32dp、左右 14dp、圆角 16dp、`PrimarySoft` 底、`PrimaryDeep` 13sp/500 文字 |
| 已连接时 | 右侧换成「断开」文字按钮：13sp/500 `TextSecondary`，`heightIn(min=44.dp)`、左右 12dp 点击区，按下 `TextPrimary`。**不是按钮、不占整行、无边框** |

状态矩阵：

| 状态 | 状态点 | 状态文字 | 右侧控件 | 连接按钮 | 其他 |
|---|---|---|---|---|---|
| 未连接 | `#CBD5E1` 灰点 | 未连接 | 自动查找（可用） | 可用 | 提示行显示 |
| 连接中 | `Primary` 橙点，1200ms 呼吸 alpha 1→0.35 | 正在连接… | 自动查找（禁用，60% 透明） | 文字「连接中」+ 16dp 白环 2dp，禁用态 `#FBBF8F` | 输入框禁用，Chip 不可点 |
| 已连接 | `Success` 绿点常亮 | 已连接 · TCL 43V8 | 断开（文字按钮） | 文字「重连」 | 显示设备信息区 |
| 连接失败 | `Danger` 红点 | 连接失败 | 自动查找（高亮可用） | 文字「重试」 | 提示行换成错误原文，色 `Danger`，最多 2 行 |
| 搜索中 | 保持当前 | 保持当前 | 自动查找变「查找中…」+ 前置 12dp 环（stroke 1.5dp `Primary`） | 保持 | Chip 区下方新增「发现」chips |

**第 2 行 · IP 行**（`heightIn(min = 52.dp)`，Row，间距 10dp）

- 输入框 `weight(1f)`、高 52dp、圆角 14dp：
  - 未聚焦：底 `SurfaceSub`、**无边框**、文字 `TextPrimary` 17sp/500/24 字距 0.4sp、左右 16dp 内边距、垂直居中
  - 聚焦：1.5dp `Primary` 边框，底色不变（容器内用 `Box` 画边框，不改 padding）
  - 占位「10.0.0.164」用 `TextTertiary`
  - `keyboardType = KeyboardType.Text`（不要 Number：`adb` 端口/域名后续要用）、`imeAction = Done` → 触发连接
  - **必须** `BasicTextField` + `decorationBox`，并且**不要** `Modifier.height()`：
    ```kotlin
    BasicTextField(
        value = ip, onValueChange = setIp,
        textStyle = MgType.input.copy(color = Mg.TextPrimary),
        singleLine = true, enabled = !busy,
        cursorBrush = SolidColor(Mg.Primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { connect() }),
        modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                .background(Mg.SurfaceSub)
                .then(if (focused) Modifier.border(1.5.dp, Mg.Primary, RoundedCornerShape(14.dp)) else Modifier)
                .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart) {
                if (ip.isEmpty()) Text("10.0.0.164", style = MgType.input, color = Mg.TextTertiary)
                inner()
            }
        },
    )
    ```
  - **禁止**：`OutlinedTextField`、`titleLarge`、`Modifier.height(52.dp)`、`letterSpacing` 大于 0.5sp（会撑宽导致横向裁切）
- 连接按钮：固定宽 **88dp**、高 52dp、圆角 14dp、`Primary` 底、16sp/600 白字；按下 `PrimaryPressed`；禁用（`ip` 为空或 busy）→ `#FBBF8F` 底、白字 100%。

**第 3 行 · 提示行**
- 12sp/400/18 `TextTertiary`，最多 2 行。
- 默认文案：「找不到 IP？点「自动查找」，手机和电视连同一个 Wi-Fi 就行」
- 已连接时换成设备摘要，不重复提示。

**第 4 行 · Chips**（`history` 为空且 `found` 为空时整行 `GONE`，不留空高）
- `LazyRow(spacedBy(8dp))`，高 28dp，不换行、横向滚动。
- 历史 chip：`SurfaceSub` 底 + `TextSecondary` 12sp/500，15dp/6dp 内边距。
- 发现 chip（来自扫描）：`PrimarySoft` 底 + `PrimaryDeep`，左侧加 6dp 绿点。
- 最多展示 6 个，`found` 在前。
- 点击即连接（不是先填再点）。
- 上方 12dp；chip 行与 IP 行之间不加分割线。

**第 5 行 · 设备信息区**（仅已连接，`AnimatedVisibility(fadeIn + expandVertically, 200ms)`）
- 上方 14dp 处一条 1dp `Divider`，`fillMaxWidth()`。
- 两列 `key: value`，key 13sp `TextTertiary` 固定 64dp 宽，value 13sp `TextSecondary`，行高 22dp。
- 两行：`型号  TCL 43V8 · Android 9`、`桌面  橙龙桌面`（未识别显示「未知」）。

### 5.3 七项功能列表

`Card(shape = 20dp, surface, border 1dp, elevation 0) { Column { 7 × FeatureRow + 6 × 分割线 } }`

**功能行 FeatureRow（高 64dp）**
```
[40dp 图标底座] 14dp [标题 16/600/22 · 2dp · 副标题 13/400/18]  …  [20dp › ]
16dp                                                                16dp
```
- 图标底座：40×40dp、圆角 12dp、`PrimarySoft` 底；内部图标 22×22dp，**线性**，`strokeWidth = 1.7dp`，圆头圆角，色 `PrimaryDeep`。
- 标题 `maxLines = 1`，副标题 `maxLines = 1, Ellipsis`。
- 右侧箭头：`ic_chevron_right` 20dp，`IconMuted`，不是文字「›」。
- 分割线：1dp `Divider`，`start = 70.dp`（16 + 40 + 14），`end = 0`；最后一行不画。
- 点击：整行 `clickable`，`indication = ripple(color = Primary @ 6%)`，按下行底色 `SurfacePress`，无缩放、无阴影变化。
- 未连接时：不置灰、不拦截点击；点击后不跳转，改成在连接卡下方 **Toast「请先连接电视」** 并让连接卡状态行闪一下（不做全屏遮罩）。
- 顺序与文案（**固定，不随状态变**）：

| # | 标题 | 副标题 | 图标 | 动作 |
|---|---|---|---|---|
| 1 | 安装橙龙桌面 | 装好自动接管桌面，原厂抢不回 | 电视 + 屏内向下箭头 | 确认对话框 → 安装 |
| 2 | 修复桌面被抢回 | 重启又跳回原桌面，点这个修 | 房子 + 环形箭头 | 确认 → set-home |
| 3 | 安装橙龙系列软件 | 橘果TV、橙龙输入法，点进去装 | 2×2 宫格 + 右下加号 | 二级页 |
| 4 | 电视应用卸载和恢复 | 卸载前自动备份，删错了能装回 | 圆角方块 + 回转箭头 | 二级页 |
| 5 | 禁用 / 启用原生桌面 | 停用原厂桌面，不和橙龙抢 | 电视 + 禁止斜杠 | 二级页 |
| 6 | 安装 APK 至电视 | 选手机里的安装包，点一个就装 | 文件 + 向下箭头 + 底线 | 系统选文件 |
| 7 | 自启管理 | 禁止应用后台自启，电视更清爽 | 闪电 + 右下禁止斜杠 | 二级页 |

> 文案改动：原「电视应用卸载和恢复」保留；原「＋」字符图标全部替换为矢量图标；副标题统一 13sp，去掉英文括号。

### 5.4 底部控制台（折叠日志条 + 上滑面板）

**折叠态 = `Scaffold(bottomBar)`，高 56dp + `navigationBarsPadding()`**
```
│ 1dp Divider（顶部）                                              │
│ [8dp 状态点] 运行日志            12 条        [↑ 展开]          │
│ 12:04:31  已连接 TCL 43V8                            （12sp 灰，1 行省略）
```
- 背景 `Surface`，顶部 1dp `Divider`，左右 20dp 内边距，上下 8dp。
- 左侧 8dp 圆点表示**最后一条日志级别**：普通 `Success`、警告 `Warning`、失败 `Danger`。
- 「运行日志」13sp/500 `TextBody`；右侧条数 12sp `TextTertiary`；箭头 `ic_chevron_up` 20dp `IconMuted`。
- 最新一条日志：12sp `TextTertiary`，`maxLines = 1, Ellipsis`；空时显示「等待操作…」。
- 整条 `clickable` → 展开面板；点击区高 56dp。
- **删除**：原「╲╱」天线字符、`Beta` 后缀、150dp 常驻高度。

**展开态 = `ModalBottomSheet`**（`skipPartiallyExpanded = true`，`shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)`，`containerColor = LogBg`，`dragHandle` 自定义 36×4dp、`LogHandle`、圆角 2dp、上 10dp 下 8dp）
- 面板最大高 60% 屏高，最小 280dp。
- 标题行高 40dp：左「运行日志」13sp/500 `LogTitle` + 版本号 `v0.2.2` 12sp `LogTime`（Monospace）；右侧「复制」「清空」两个小按钮：高 28dp、左右 10dp、圆角 9dp、`LogBtnBg` 底、12sp `LogBtnText`。
- 日志列表：`LazyColumn(reverseLayout = true)`，行间距 2dp，每条 = 时间（11sp Monospace `LogTime`，固定 62dp 宽）+ 4dp + 正文（12sp/18 `LogText`，可换行）。新日志直接插入，**不做逐行动画**；展开时自动定位到最新。
- 空状态：居中 12sp `LogTime`「等待操作…」，上下 40dp。
- 面板滑下即收起，不保留半展开。

**为什么这样不再压列表**：折叠条进 `Scaffold.bottomBar`，`LazyColumn` 拿到的底部 inset 自动让位；面板是 `ModalBottomSheet`，浮在内容之上而非挤占布局。

---

## 6. 七项图标规范

**统一规格（7 个全部一致，不许例外）**
- 画布 24×24dp，`viewportWidth/Height = 24`，`res/drawable/ic_*.xml`，`android:tint` 不要写死（用 `Icon(tint = PrimaryDeep)`）。
- 线性风格：`strokeWidth = 1.7`、`strokeLineCap = round`、`strokeLineJoin = round`、`fillColor = @android:color/transparent`。
- 视觉重心在 24×24 的中部 20×20 区域内，留 2dp 呼吸。
- 显示尺寸 22dp，底座 40dp / 圆角 12dp / `PrimarySoft` 底 / 图标 `PrimaryDeep`。
- 不用 Material 自带 filled 图标（风格是实心的，混用会脏）；自绘 7 个 XML。

| # | 文件名 | 图形描述（按此画路径） | 底色 | 图标色 |
|---|---|---|---|---|
| 1 | `ic_feat_launcher.xml` | 圆角矩形电视屏（3,4→21,17，圆角 2.5）+ 屏内向下箭头（12,7→12,13 + 箭头头 9.5,10.5 / 14.5,10.5）+ 底部底座横线（9,20→15,20） | `#FFF3EA` | `#EA6A0F` |
| 2 | `ic_feat_fixhome.xml` | 房子轮廓（12,3 → 21,10 → 21,20 → 3,20 → 3,10 闭合，尖顶）+ 房内顺时针回转箭头（半径 3.2 圆弧，270°，末端带 2dp 箭头头） | `#FFF3EA` | `#EA6A0F` |
| 3 | `ic_feat_series.xml` | 2×2 四个 6.5dp 圆角方块（2.5,2.5 / 13,2.5 / 2.5,13 / 13,13，圆角各 2）+ 右下角 5dp 十字加号（压在第四块上，背景留 1.5dp 描边留白） | `#FFF3EA` | `#EA6A0F` |
| 4 | `ic_feat_uninstall.xml` | 回转箭头：3/4 圆环（圆心 12,12，半径 6.4，从 -90° 起顺时针 270°）+ 左端折角箭头头（`M5.6 7.6 v4.4 h4.4`）。**不要方块、不要斜杠**，以区别于 #5 | `#FFF3EA` | `#EA6A0F` |
| 5 | `ic_feat_nativelauncher.xml` | 电视屏轮廓（同 1 的屏，不出底座）+ 直径禁止符号（圆心 12,10.5，半径 6.5 的整圆 + 一条 45° 斜线 7.5,15→16.5,6） | `#FFF3EA` | `#EA6A0F` |
| 6 | `ic_feat_apk.xml` | 文档/包裹（6,3→15,3→18,6→18,19→6,19 闭合，右上切角）+ 向下箭头（12,8→12,14 + 头 9.5,11.5/14.5,11.5）+ 底部横线（9,21→15,21） | `#FFF3EA` | `#EA6A0F` |
| 7 | `ic_feat_autostart.xml` | 闪电轮廓（13,2→7,13→11,13→10,21→17,10→13,10 闭合）+ 右下小禁止斜杠（半径 3.2 圆 + 45° 斜线，描边 1.5） | `#FFF3EA` | `#EA6A0F` |

**为什么不给 7 个颜色**：竞品用 7 个高饱和色块，看起来像 7 个不同 App；我们统一橙色，靠**图形语义**区分，一眼是「同一套工具」，品牌感更强。语义色只留给状态（成功/警告/危险）。

辅助图标（同样 24dp 线性、`IconMuted` 或 `TextPrimary`）：`ic_chevron_right`、`ic_chevron_up`、`ic_arrow_back`、`ic_close`、`ic_copy`、`ic_check`、`ic_empty_box`。

---

## 7. 二级页模板

结构：`Scaffold(bottomBar = LogDockBar) { LazyColumn(horizontal 20dp, top 0) { header item + 卡片 } }`

### 7.1 返回头部（固定，不随列表滚动消失）
```
[44dp 返回点击区] 8dp [标题 20sp/600]          [可选右侧文字操作 13sp Primary]
高 56dp；左 -8dp 视觉补偿让图标对齐 20dp 边距
```
- 返回：`ic_arrow_back` 22dp `TextPrimary`，点击区 44×44dp，无边框、无底色。
- 标题左对齐，**不居中**（居中是大标题 App 的做法，工具类应紧凑）。
- 头部背景 `Bg`；列表滚动超过 4dp 时加 1dp 底边 `Divider`（`animateFloatAsState` 控制 alpha 0→1，150ms）。
- 不再使用首页的 24sp 标题 + 「‹ 返回」文字。

### 7.2 卡片
- 圆角 20dp / `Surface` / 1dp `Border` / elevation 0。
- 卡片内列表行之间 1dp `Divider`，`start = 78.dp`（16 + 48 + 14）。
- 卡片之间 12dp；卡片上下不留额外 padding（行自带 12dp）。
- 页内提示条：`WarningSoft` 底、圆角 12dp、内边距 12dp、13sp `Warning` 文字、左侧 `ic_warning` 16dp。

### 7.3 列表行（应用类，高 68dp）
```
[48dp 应用图标 圆角12] 14dp [主行 15sp/600 + 2dp + 副行 12sp Tertiary Monospace] … [文字操作 13sp/500]
16dp                                                                                    16dp
```
- 应用图标：先从 APK / `dumpsys package` 取 `applicationInfo` 图标；拿不到时用**首字母色块**：48dp、圆角 12dp、`PrimarySoft` 底、首字母 18sp/700 `PrimaryDeep`，取应用名首字符（中文取第一个汉字）。
- 主行 = 应用名（`label`），`maxLines = 1, Ellipsis`。**这是修复「卸载列表没有应用名」的核心**。
- 副行 = 包名，12sp `TextTertiary`，`FontFamily.Monospace`，`maxLines = 1`。
- 状态标记：`已禁用` 用 `Danger` 12sp、`可恢复` 用 `PrimaryDeep` 12sp，放主行**右侧**、操作按钮左侧，间距 8dp，不换行。**「可恢复」与行内「恢复」按钮同时存在时省略标记**，别挤压包名（390dp 宽下包名会只剩 150dp）。
- 操作：文字按钮 13sp/500，高 44dp 点击区、左右 8dp；`卸载` → `Danger`；`禁用` → `Danger`；`启用` / `恢复` / `安装` / `更新` / `打开` → `PrimaryDeep`。
- 已禁用行：整行不变灰，只靠状态标记和「启用」按钮表达。
- 每行最多 **2 个**文字操作，超出收进 `⋮` 菜单（第一版不需要）。

### 7.4 二级页清单

| 页面 | 头部标题 | 内容 |
|---|---|---|
| 橙龙系列软件 | 安装橙龙系列软件 | 每个软件一张卡片：名称 16/600 + 「内置 1.3.6 · 电视 1.3.5」13sp + 右侧单按钮（安装/更新/打开）；输入法多一个「设默认」 |
| 电视应用卸载和恢复 | 电视应用卸载和恢复 | 顶部「可恢复」提示条（`SuccessSoft`，列已备份数量）→ 应用列表 |
| 原生桌面管理 | 原生桌面管理 | 顶部警告提示条 → 桌面应用列表（启用/禁用） |
| 自启管理 | 自启管理 | 应用列表（禁用/启用）+ 顶部说明「禁用后应用仍在，只是不能自启」 |

### 7.5 空状态
- 居中，上下 48dp，图标 44dp 线性 `#D1D5DB`（`ic_empty_box`），间距 12dp，标题 15sp/500 `TextSecondary`，间距 4dp，说明 13sp `TextTertiary`，`textAlign = Center`，左右 32dp。
- 文案：未连接「还没连接电视」「先在首页输入电视 IP 连上」；列表为空「没有可管理的应用」「电视上还没装第三方应用」；加载中**不用**骨架屏，用 24dp 进度环 + 「正在读取…」13sp。

---

## 8. 对话框规范

统一：M3 `AlertDialog`，圆角 24dp、`containerColor = Surface`、elevation 16dp、标题 18sp/600/26 `TextPrimary`、正文 14sp/400/21 `TextBody`、内边距 24dp、标题与正文间距 8dp。
按钮：**底部右对齐**，取消在左、确认在右，间距 8dp；文字按钮高 40dp、左右 16dp、圆角 12dp。
- 确认（普通）：`Primary` 实心 + 白字 14sp/600
- 确认（不可逆/危险）：`Danger` 实心 + 白字
- 取消：文字按钮 `TextSecondary`
- 危险对话框标题左侧加 20dp `ic_warning` `Danger`，间距 8dp

正文里的包名/版本号用 **行内信息块**：`SurfaceSub` 底、圆角 8dp、内边距 8dp/10dp、13sp `FontFamily.Monospace` `TextBody`，单独一行。

| 场景 | 标题 | 正文 | 按钮 |
|---|---|---|---|
| 安装橙龙软件 | 安装橙龙桌面 | 将把 **橙龙桌面 1.3.6** 覆盖安装到电视。原有数据保留。\n[信息块] `10.0.0.164 · TCL 43V8 · Android 9` | 取消 / **安装**（橙） |
| 安装本地 APK | 安装本地 APK | 读取完成：**芒果TV 8.6.2**\n[信息块] `com.hunantv.imgo.activity · 62.4 MB`\n将安装到电视，可能覆盖同包名应用。 | 取消 / **安装**（橙） |
| 修复桌面 | 修复桌面被抢回 | 将把橙龙桌面设为默认桌面（HOME），并重新读取结果验证。部分小米、创维机型还需要在「原生桌面管理」里禁用原厂桌面。 | 取消 / **开始修复**（橙） |
| 卸载应用 | 卸载 芒果TV | [信息块] `com.hunantv.imgo.activity`\n卸载前先把 APK 备份到手机（约 62 MB），然后卸载。应用数据不会保留，恢复后需要重新登录。 | 取消 / **卸载并备份**（红） |
| 禁用原生桌面 | 禁用原生桌面 | [信息块] `com.android.launcher3`\n禁用后电视只能通过橙龙桌面进入。请确认橙龙桌面已设为默认桌面，否则可能黑屏。随时可在同一页重新启用。 | 取消 / **确认禁用**（红） |
| 启用原生桌面 | 启用原生桌面 | [信息块] `com.android.launcher3`\n将恢复为可选桌面，不会自动切换默认。橙龙桌面仍是当前默认桌面。 | 取消 / **启用**（橙） |
| 恢复已卸载应用 | 恢复 芒果TV | [信息块] `com.hunantv.imgo.activity`\n从手机备份重新安装到电视。登录状态和缓存不会恢复。 | 取消 / **恢复**（橙） |
| 断开连接 | 断开连接 | 电视上的应用和桌面设置不会改变，只是管理器不再控制它。 | 取消 / **断开**（橙） |
| 覆盖安装签名冲突 | 无法安装 | [信息块] `签名不一致`\n电视上已有同包名但签名不同的版本。继续需要先卸载，会丢失该应用数据。 | 取消 / **卸载后安装**（红） |

**硬规则**
- 正文 ≤ 3 行 + 1 个信息块；写清「会发生什么 / 有什么风险 / 怎么恢复」。
- 禁止出现 `adb shell`、`-k`、`pm uninstall` 等命令原文给用户看（命令只进日志）。
- 一个对话框只做一件事；不做「确认 + 附加选项」。
- 长任务（安装、扫描）不走对话框，走按钮内进度 + 日志面板。

---

## 9. 动效与反馈

| 场景 | 规格 |
|---|---|
| 点击态 | Material ripple：浅色卡片 `Primary @ 6%`，橙按钮 `#FFFFFF @ 14%`，默认 200ms。**不做缩放、不做位移、不加阴影** |
| 列表行按下 | 背景 `SurfacePress`，100ms `tween`（这是 ripple 之外的额外一层，二选一，建议只用 ripple） |
| 二级页进入/返回 | 150ms `fadeIn` + 8dp 上移（`slideInVertically(initialOffsetY = { 8 })`）；不做共享元素 |
| 状态点 | 连接中：1200ms `infiniteRepeatable` 呼吸 alpha 1→0.35→1；其余状态常亮 |
| 按钮加载 | 文字改成「连接中」，前置 16dp `CircularProgressIndicator(strokeWidth = 2.dp, color = White)`；按钮宽度不变（固定 88dp） |
| 扫描加载 | 「自动查找」pill 内前置 12dp 环（`strokeWidth` 1.5dp `Primary`），文字「查找中…」，pill 宽度自适应但**不做跳动动画** |
| 列表加载 | 24dp 环 + 「正在读取…」，不用骨架屏、不用闪烁占位 |
| 日志面板 | 展开 220ms `FastOutSlowInEasing` 高度 + 背景遮罩 `#0F172A @ 32%`；收起 180ms |
| 设备信息区出现 | `expandVertically + fadeIn` 200ms |
| Toast | 底部，距折叠条上方 16dp；`Surface` 反色 `#111827 @ 92%` 底 + 白字 13sp + 圆角 12dp + 左右 16dp/上下 10dp；时长 `LENGTH_SHORT`；同文案 3s 内不重复；文案 ≤ 14 字且不带「！」 |
| 失败反馈 | Toast「安装失败」+ 日志面板自动显示红点计数；不弹错误对话框（除非需要用户决策） |
| 成功反馈 | Toast「已连接」「已安装」；不做撒花、不加勾选动画 |

**限制**：同一屏幕同时进行的动效 ≤ 2 处；单个动效时长 ≤ 300ms；除状态点呼吸外不允许循环动画。

---

## 10. 「不要做」清单

1. 不做毛玻璃 / 背景模糊 / 半透明叠加。
2. 不做渐变背景、彩色光斑、噪点纹理。
3. 不给 7 个功能配 7 种颜色，也不给卡片配主题色底。
4. 不用 emoji、不用字符（`TV`、`⌁`、`＋`、`›`、`╲╱`）充当图标，全部走 `res/drawable` 矢量。
5. 不做天线、插头、显示器等拟物装饰。
6. 不把「断开连接」做成整行按钮或实心按钮（文字按钮，且只在已连接时出现）。
7. 第一版不做深色模式（`forceDarkAllowed = false`）。
8. 不做底部导航栏 / 侧滑抽屉 / 悬浮按钮：首页 7 项一屏可见，不需要。
9. 卡片嵌套不超过 2 层；不在卡片里再套卡片。
10. 不用 `OutlinedTextField` + 固定高度 + 大字号 `textStyle`（这就是文字被裁的根因）。
11. 列表底部不加 `contentPadding`/`inset` 就直接把控制台盖上去。
12. 不用 Material 默认 1dp 阴影区分卡片；用描边。
13. 一页最多 1 个实心主按钮；不做「描边 + 阴影 + 图标 + 文字」四件套按钮。
14. 不用纯黑 `#000000`，不用 6 种以上灰度文字色（只留 4 级）。
15. 不做旋转、弹跳、粒子、骨架屏闪烁、逐行打字动画。
16. 不给操作按钮加图标（纯文字更干净，图标只出现在功能行和返回/关闭）。
17. 不在对话框里展示 shell 命令原文。
18. 不做「Beta」「内测」等后缀堆在界面上（版本号只在日志面板里）。
19. 不用 `letterSpacing > 0.5sp`（会撑宽 IP 输入导致横向裁切）。
20. 不做全屏 loading 遮罩；加载只发生在按钮/列表内部。

---

## 11. 落地范围与工作量（给阿码）

### 涉及文件
| 文件 | 动作 |
|---|---|
| `manager/src/main/java/app/orchard/manager/ui/theme/ManagerColors.kt` | 新建：第 2 节 token |
| `.../ui/theme/ManagerType.kt` | 新建：第 3 节 TextStyle |
| `.../ui/components/ConnectCard.kt` | 新建：5.2（含自定义 IP 输入框） |
| `.../ui/components/FeatureList.kt` | 新建：5.3 |
| `.../ui/components/LogDock.kt` | 新建：5.4（折叠条 + ModalBottomSheet） |
| `.../ui/components/Dialogs.kt` | 新建：第 8 节（统一 `MgDialog`） |
| `.../ui/pages/*Page.kt` | 新建：第 7 节四个二级页 |
| `.../ui/components/SubHeader.kt` | 新建：7.1 |
| `manager/src/main/java/app/orchard/manager/MainActivity.kt` | 瘦身：只留状态与业务逻辑，UI 调用上面组件（当前 373 行可拆到 ~180 行） |
| `manager/src/main/res/drawable/ic_*.xml` | 新建：7 个功能图标 + 7 个辅助图标 |
| `manager/src/main/res/values/themes.xml` | 改：`statusBarColor = #F7F7F9`、`navigationBarColor = #FFFFFF` |
| `manager/src/main/res/values-v23/themes.xml` | 改：`windowLightStatusBar = true`、`windowLightNavigationBar = true`（API 27+ 单独放 values-v27） |
| `manager/build.gradle.kts` | 一般不用改（compose-bom 已有 material3）；若用 `ModalBottomSheet` 需确认 `material3` 版本 ≥ 1.2（当前 BOM 2025.11.01 满足） |

### 风险点
1. **minSdk 21**：`windowLightStatusBar` 需 API 23、`windowLightNavigationBar` 需 API 27，要按 `values-v23` / `values-v27` 分目录；21/22 上状态栏保持浅色底 + 深色图标可能不生效，退化为系统默认（可接受）。
2. **应用名读取**：`dumpsys package` 解析在部分 ROM 上不稳。降级策略：拿不到 label 就显示包名最后一段，不显示空白。设计上首字母块已覆盖图标缺失。
3. **`ModalBottomSheet` 在 Compose 里的键盘/手势冲突**：日志面板不含输入，无键盘问题；但 `skipPartiallyExpanded` 在小屏（<360dp 宽）需验证 60% 高度是否够显示 6 行。
4. **Modifier 顺序**：`clip` 必须在 `background` 之前，`border` 在 `background` 之后，否则圆角描边会露直角。
5. **一屏预算**：任何新增一块内容都会破坏「首页不滚动」。改动后请在 412×914dp 视口复测，超出时优先压缩 chips（折叠为 1 行）而不是压行高。

### 验收清单（设计侧）
- [ ] 412×914dp 下首页（未连接 / 已连接）首屏出现完整 7 项 + 折叠日志条，无滚动。
- [ ] IP 输入框长时间不聚焦时，`10.0.0.164` 的小数点完整可见，不裁切、不横向滚动。
- [ ] 已连接态：断开是状态行里的文字按钮，不是整行按钮。
- [ ] 日志折叠条常驻不遮挡列表最后一行（滚到底能看到「自启管理」整行）。
- [ ] 7 个功能图标同一描边宽度、同一颜色、同一底座规格。
- [ ] 卸载列表每行都有应用名，包名在副行、等宽字体、单行省略。
- [ ] 所有对话框：标题 + ≤3 行正文 + 最多 1 个信息块，危险操作主按钮为红。
- [ ] 全屏无 emoji、无字符图标、无装饰拟物。

### 预计工作量
- 主题 token + 字体：0.5 天
- 7 个矢量图标 + 7 个辅助图标：0.5 天
- 连接卡（自定义输入框 + 5 种状态）：1 天
- 功能列表 + 日志折叠条 + 面板：1 天
- 四个二级页 + 返回头部 + 空状态：1 天
- 对话框统一 + 动效收尾 + 真机调尺寸：0.5 天
- **合计 ≈ 4.5 人日**（含真机适配），建议作为 `0.3.0` 版本的一次 UI 重构落地，先出首页 + 连接卡，再拆二级页。

---

## 12. 附：一句话原则

**橙色只做主操作，灰色负责所有结构，一屏装下全部功能。**

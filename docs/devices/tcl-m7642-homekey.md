# TCL tcl_m7642（Android 9 / 65Q8E-1A7E）：按 Home 先回原桌面几秒再被拉回

记录时间：2026-11-12
机型：TCL 65Q8E-1A7E，`tcl_m7642`，Android 9（SDK 28），armeabi-v7a
已装版本：橙龙桌面 **1.4.2-guard**（versionCode 144，无 HOME 声明）
工具：橙龙桌面工具 1.3.1（versionCode 140）

## 现象

按 Home 键后：

1. 先回到原厂桌面 `com.tcl.cyberui/.MainActivity`，停留约 2–3 秒
2. 守护（无障碍）把她抢回 `app.orchard.tv`

粉丝反馈"要回原桌面几秒才回来"。

## 根因

guard 版没有 `android.intent.category.HOME` 声明，系统里唯一的 HOME 仍是 `com.tcl.cyberui`，
所以按 Home 必然先把原厂桌面拉到前台；守护只能从窗口事件里发现再抢回，中间那段就是时间差。

这台机器的固件限制，决定了**不能靠换标准版/替身解决**：

- `Get install_switch_flag: 0` / `install apk has be disabled from pm by system default!`
  —— ADB 安装被固件关闭，标准版（有 HOME 声明）装不上
- `setprop persist.sv.enable_adb_install 1` 被拒：`errno=13 (Permission denied)` / `error code: 0x18`
  —— 这个开关是只读的，写不进去
- 主页替身 `com.ts.launcher` 同样要走 ADB 安装，也装不上

所以只剩一条路：**让守护自己拦 HOME 键**。

## 改法（桌面端 / 守护工程）

### 1. 申请按键过滤

`res/xml/home_guard.xml` 必须包含：

```xml
android:canRequestFilterKeyEvents="true"
```

`onServiceConnected` 里打开标志位：

```kotlin
val info = serviceInfo
info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
serviceInfo = info
```

### 2. `onKeyEvent` 拦 HOME

```kotlin
override fun onKeyEvent(event: KeyEvent): Boolean {
    if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
    if (!guardEnabled) return false          // 用户关了守护就放行
    if (event.action == KeyEvent.ACTION_DOWN) {
        bringOrchardToFront()                 // 自己拉起橙龙，不等窗口事件
    }
    return true                               // down/up 都吞掉
}
```

要点：

- **DOWN 就拉前台**，不能等 UP，否则有观感延迟
- **UP 也要吞**（`return true`），否则抬手时系统补发一次 HOME，原厂桌面又冒出来
- 橙龙已经在前台时只吞键、不重复 `am start`，避免自己顶自己

```kotlin
private fun bringOrchardToFront() {
    if (currentForeground()?.startsWith("app.orchard.tv/") == true) return
    startActivity(Intent().apply {
        setClassName("app.orchard.tv", "app.orchard.tv.MainActivity")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                 Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
                 Intent.FLAG_ACTIVITY_SINGLE_TOP)
    })
}
```

### 3. 窗口事件兜底（过滤没生效时）

保留现有"窗口变化就拉回"的逻辑，但要**提前触发**：

- 监听 `TYPE_WINDOW_STATE_CHANGED`，事件包名是 `com.tcl.cyberui` 时**立刻**拉橙龙
- 不要 `delay`，不要等第二条事件（现在那几秒延迟就是等待造成的）

## 验收

```bash
# 1. 服务是否带过滤标志
adb shell dumpsys accessibility | grep -A3 app.orchard.tv

# 2. 守护是否真的绑上（必须是 app=ProcessRecord，不是 app=null）
adb shell dumpsys activity services app.orchard.tv | grep -A4 HomeGuardService

# 3. 按 Home 前的前台
adb shell "dumpsys activity activities | grep -m1 topResumedActivity"

# 4. 用真遥控器按 Home，再看前台
adb shell "dumpsys window | grep mCurrentFocus"
```

判定：按 Home 后 `mCurrentFocus` 直接是 `app.orchard.tv/...`，
或 `com.tcl.cyberui` 出现后 200ms 内被顶掉。日志里不应再有 2–3 秒的停留。

## 坑

- **`input keyevent` 测不出效果**：注入键不走无障碍过滤器，必须用真遥控器
- 守护没绑定时过滤不生效，先确认 `dumpsys` 里是 `app=ProcessRecord`
- 过滤 HOME 会连带吞掉长按 Home（最近任务）和双击 Home；上游有这两个交互的话，要在 `onKeyEvent` 里自己判定长按/双击
- 别在 `onKeyEvent` 里读 `dumpsys`（会卡按键），前台判断用缓存值，异步刷新
- Android 12+ 上这条方案不适用（系统不再允许非默认桌面过滤 HOME）

## 相关背景

- 这台机器装的是 guard 版：无桌面身份，靠守护顶前台，原厂桌面保留
- 同一台机器上 `橙龙桌面工具` 的其他传输/安装问题见运行日志：
  `sync` 不回 SEND、`/data/local/tmp` 不可写、只能走 `/sdcard/Download` 与「电视自取」

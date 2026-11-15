# 橙龙桌面：守护的 ADB 配置通道（交接文档）

日期：2026-11-13
适用：1.4.5 起（本文的开关从这一版开始才有；1.4.4 及更早没有）

## 1. 为什么要有这条通道

投影仪、部分定制 TV 的固件**不把第三方桌面列进「默认桌面」候选**，用户在系统设置里根本选不到橙龙桌面。
参考项目 quiet-tv（`https://beatsad.github.io/quiet-tv/`）的做法是：**不依赖默认桌面身份**，
用无障碍服务拦 HOME 键 + 一个代理包持有 HOME 身份 + 一条 ADB 配置通道把守护配好。

我们已经有前两件：

- 守护：`app/src/main/java/app/orchard/tv/guard/HomeGuardService.kt`
- 代理：`com.ts.launcher`（主页替身，由橙龙桌面工具推送）

缺的是第三件：**让电脑用一条命令把守护配好**，而不是让用户在电视上点进「无障碍」深菜单。

## 2. 通道在哪

`app/src/main/java/app/orchard/tv/guard/ConfigReceiver.kt`
`app/src/main/AndroidManifest.xml` 里注册为：

```xml
<receiver android:name=".guard.ConfigReceiver" android:exported="true"
          android:permission="android.permission.WRITE_SECURE_SETTINGS">
    <intent-filter><action android:name="app.orchard.tv.CONFIG" /></intent-filter>
</receiver>
```

用 `android.permission.WRITE_SECURE_SETTINGS` 保护：**只有 adb shell 和系统能给这个权限**，
电视上普通 App 发不进来。这条通道原来就用于 `keep_adb`、`own_screensaver` 等设置，本次只是加了守护相关开关。

## 3. 新增的开关

| 命令参数 | 作用 | 默认 |
|---|---|---|
| `--ez guard true` | 把守护写进无障碍列表并启用 | 保持原状 |
| `--ez guard false` | 把守护从无障碍列表移除（其它无障碍服务不动） | 保持原状 |
| `--ez filter_home true` | **relay 模式**：橙龙桌面不是默认桌面，也照样拦下所有 HOME 键 | false |
| `--ez filter_home false` | 关掉 relay 模式 | false |
| `--ez reset true` | 守护关掉 + relay 清掉（工具「还原」用的那一步） | — |

实现位置：

- `GuardSetup.forceFilterHome()` / `setForceFilterHome()` / `isEnabled()` / `disableGuard()`
- `HomeGuardService.filterHomeAlways()` 现在会 `|| GuardSetup.forceFilterHome(this)`

## 4. 怎么用

```bash
# 打开守护 + relay（投影仪、选不到默认桌面的机器）
adb shell am broadcast -a app.orchard.tv.CONFIG \
    -n app.orchard.tv/.guard.ConfigReceiver --ez guard true --ez filter_home true

# 只开 relay，不动守护的开关状态
adb shell am broadcast -a app.orchard.tv.CONFIG \
    -n app.orchard.tv/.guard.ConfigReceiver --ez filter_home true

# 关守护
adb shell am broadcast -a app.orchard.tv.CONFIG \
    -n app.orchard.tv/.guard.ConfigReceiver --ez guard false

# 还原（工具里「还原」按钮的最后一步）
adb shell am broadcast -a app.orchard.tv.CONFIG \
    -n app.orchard.tv/.guard.ConfigReceiver --ez reset true
```

## 5. 怎么读结果

`ConfigReceiver` 会把结果写进 `resultData`，`am broadcast` 会打印出来：

```text
Broadcast completed: result=0, data="keep_adb=false guard_off_in_standby=false guard=true filter_home=true"
```

判断标准：

- `guard=true` → 守护确实在无障碍列表里
- `filter_home=true` → relay 生效
- `data="guard=off filter_home=false"` → 刚执行的是还原/关闭

**不要只看 `result=0`**：广播发出去就返回 0，必须看 `data=` 里的字段（和 quiet-tv 文档里「Success 不代表切换成功」是同一个道理）。

## 6. 工具端（橙龙桌面工具）怎么接

`manager` 里现在装完包之后是「引导用户去系统设置开无障碍」。改成：

1. 推送并安装 APK（现状不变）
2. 安装完成后执行上面第 4 节的第一条命令
3. 用同一条广播的回读确认 `guard=true filter_home=true`
4. 失败时再回退到「引导用户手动开无障碍」

「还原」按钮在现有流程（默认桌面设回原厂、移除替身、撤权限、卸载）之前加一条 `--ez reset true`，
把守护先摘掉，避免卸载过程中守护还在拉前台。

## 7. 边界与风险

- **只对 API 21+ 有效**；Android 12+ 的按键过滤行为与旧版不同，需单独验证。
- 有些固件会「启动管理器」把接收器禁用（文档里 Vidda 的例子），通道可能收不到；这时仍需人工开无障碍。
- relay 模式下原厂桌面几乎不再出现，**恢复必须走工具**（或上面第 4 节的 `reset` 广播），只在电视上点遥控器回不去。
- 改动只碰本应用的设置项和无障碍列表里自己的那一项，**不动其它无障碍服务、不动系统包、不清用户数据**。
- 投影仪是否允许第三方无障碍服务，取决于固件；quiet-tv 也受同一限制。

## 8. 验证状态

| 项 | 状态 |
|---|---|
| 代码编译（guard 版） | 通过（2026-11-13，`compileGuardReleaseKotlin`） |
| 盒子上发广播、读回 `guard`/`filter_home` | 未做 |
| TCL 上发广播 | 未做 |
| 投影仪真机（粉丝那台） | 未做，需要那台机器 |
| relay 模式下的 HOME 键接管 | 未做，需要真遥控器（`input keyevent` 测不出） |

> 按户主规则：没有在真机上验证过的功能，不写「已完成」。

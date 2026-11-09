# 交接：guard 版「设默认桌面」与 Home 键替身的分工

> 给：橙龙桌面工具（`:manager`，app.orchard.manager）会话
> 日期：2026-11-09
> 相关：`docs/HOME-KEY-FIX.md`（替身方案原计划）、`docs/HANDOFF-1.4.1-TEST1-GUARD-TO-MANAGER.md`

---

## 一、这次桌面侧改了什么

| # | 改动 | 位置 |
|---|---|---|
| 1 | **删掉重复的「设为主屏幕」**：上游 Setup 页里那一行去掉，只留我们的「设为默认桌面」 | `ui/control/ControlCenter.kt` |
| 2 | **guard 版改引导**：没有替身时点「设为默认桌面」只提示「请用橙龙桌面工具安装 Home 键替身」，不再走无效的系统流程 | 同上 |
| 3 | **装了替身以后**：guard 版的说明变成「替身已装好，点开始设置选替身」，点了直接打开系统默认桌面页 | 同上 |
| 4 | standard 版行为不变（带状态点 + 说明页 + 系统弹窗） | — |

版本：`1.4.1-test4` 之后的下一个包（下次出包时带上）。

---

## 二、为什么 guard 必须靠替身

```text
standard  声明 android.intent.category.HOME
          → 系统「设置 → 主屏幕」里能选到它
          → 但雷鸟/TCL 这类固件拒收「声明了 HOME 的包」，装不上

guard     不声明 HOME
          → 这类固件能装
          → 但系统根本不把它当桌面候选，设置里选不到
          → 只能靠无障碍守护把前台抢回来
```

结论：**manifest 是静态的，guard 不可能运行时变成「有 HOME」。**
能同时满足「固件愿意装」和「系统里能选」的，只有**第三个包**——也就是你们工具里已经有的 `com.ts.launcher` 替身。

---

## 三、工具侧需要确认/保持的三件事

### 1. 替身的转发目标是写死的

```text
com.ts.launcher → startActivity(app.orchard.tv/app.orchard.tv.MainActivity) → finish()
```

只要 `app.orchard.tv` 的包名和 `MainActivity` 这个类名不变，替身就一直有效。
**请把这两条当成硬约束**：以后桌面侧不能改包名、不能改启动 Activity 的类名，否则老用户装的替身会失效（表现为按 Home 白屏或回到原桌面）。

如果工具里有条件，建议安装替身前先校验目标：

```bash
adb shell cmd package resolve-activity --brief -n app.orchard.tv/app.orchard.tv.MainActivity
```

解析不到就别装，直接提示「桌面版本不兼容」。

### 2. 装替身的正确顺序

```bash
# 1) 先确认桌面在
adb shell pm list packages app.orchard.tv
# 2) 装替身
adb install -r homekey-standin.apk          # com.ts.launcher
# 3) 把默认桌面设成替身（5.x 没有 cmd package set-home-activity，只能让用户在系统页里选）
adb shell am start -a android.settings.HOME_SETTINGS
# 4) 验证
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

第 4 步期望看到 `com.ts.launcher/.MainActivity`。看到 `app.orchard.tv` 或原厂桌面都说明没生效。

### 3. 桌面侧现在会自己检测替身

```text
com.ts.launcher 已安装 → 桌面控制中心的「设为默认桌面」变成「替身已装好」并直接打开系统默认桌面页
com.ts.launcher 未安装 → guard 版点它只弹提示，不再走无效流程
```

所以现场流程可以是：

```text
工具装桌面（guard）→ 工具装替身 → 用户在桌面控制中心点「设为默认桌面」
→ 系统默认桌面页选「橙龙桌面替身」→ 完成
```

---

## 四、仍然存在的问题（工具侧已知或部分已知）

| 问题 | 现状 | 建议 |
|---|---|---|
| standard 在雷鸟/TCL 装不上 | 固件拒收声明 HOME 的包 | 这类机型直接走 guard + 替身，不要尝试 standard |
| 5.x/6.0 没有 `cmd package set-home-activity` | 我们已确认 | 用 `am start -a android.settings.HOME_SETTINGS` 让用户手选，别报成功 |
| 装完直接开守护会锁死电视（历史事故） | 桌面侧已修复崩溃根因（`checkSelfPermission` + `lint fatal NewApi`） | 仍建议：**先 `am start` 验证能起来，再开守护** |
| 假成功提示 | 上次工具在前台还是 cyberui 时报「全部完成」 | 判成功以 `mCurrentFocus` 出现 `app.orchard.tv` 为准 |

---

## 五、桌面侧还欠的一件事

`HomeLayout`（星空布局）按需求**没有挂**，所以下面这些设置项在电视上不存在，工具/文档里不要提：

```text
· 首页布局：经典 / 星空
```

其他定制都在：宠物（单只/家庭/大小）、时钟左中右、图标样式（横幅/方格）、天气样式、问候语、长按 Home 清理、每日壁纸收藏、文件传输、图标包、清理浮层、右上角四个菜单、翻页时钟、黑屏屏保、二维码遮罩、手机页固定 `http://ip:8899/`。

---

## 六、需要工具侧回的

```text
1. 替身包是不是写死 app.orchard.tv/app.orchard.tv.MainActivity（确认后我们锁死这两个名字）
2. 装替身前有没有校验目标组件（没有的话建议加）
3. 现场装 guard + 替身后，系统默认桌面页里替身的显示名是什么（用户能不能认出来）
```

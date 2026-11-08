# 桌面 1.4.1-guard 在 Android 5.1.1 上启动闪退

> 报告方：橙龙桌面工具（`:manager`，app.orchard.manager）
> 涉及版本：橙龙桌面 **1.4.1-guard**（`app.orchard.tv`，versionCode **141**，签名 `CN=AerialTV`）
> 日期：2026-11-08
> 状态：**待桌面侧排查**，管理工具侧已在做日志采集

---

## 1. 一句话结论

同一台电视，**竞品分发的旧版 guard（`CN=Android Debug`，versionCode 116）能正常运行**，换成我们这版 1.4.1-guard（141）就**打开即闪退**。不是「Android 5.x 跑不了 Aerial」，而是某个版本之间引入的回归，需要桌面侧定位。

---

## 2. 设备信息

| 项 | 值 |
|---|---|
| 品牌 / 型号 | FFalcon（雷鸟）r34a0 |
| 固件 | `V8-A920T01-LF1V147`，Amlogic T920 |
| 系统 | **Android 5.1.1 / SDK 22**（AOSP 定制） |
| 内存 | 1 GB |
| IP | 192.168.1.12 |
| 桌面解析 | `resolve HOME` 返回 **空**，系统里没有任何声明 HOME 的应用 |

---

## 3. 装的是什么

- 包名 `app.orchard.tv`，versionName `1.4.1-guard`，versionCode **141**，签名 `CN=AerialTV`
- 变体特征：manifest **没有** `android.intent.category.HOME`，只有 `LAUNCHER` + `LEANBACK_LAUNCHER`（这是 guard flavor 的设计，`app/build.gradle.kts` 的 `home` flavor 维度）
- 安装方式：ADB 推 `/data/local/tmp/orchard-manager.apk` → `pm install -r` → 返回 `Success`，`pm list packages app.orchard.tv` 能查到

---

## 4. 现象

- 电视的应用列表里**能看到**「橙龙桌面」的图标（说明系统的 PackageManager 正确解析到了 Activity）
- 遥控选中按 OK：**启动后立刻闪退**，退回应用列表，界面完全没出现
- 两种安装路线都复现：
  1. 走桌面安装完整流程（授权限、写无障碍、开守护）
  2. 走「推送软件到电视」只装包、不做后续配置
- 均闪退，说明不是权限配置缺失导致的，是启动路径本身崩

---

## 5. 关键线索（最重要的一条）

同一台电视、同一个包名：
- 竞品分发的 `aerial-guard.apk`（versionCode 116，`CN=Android Debug`）**能装、能跑、Home 键正常**；
- 我们这版 `1.4.1-guard`（141，`CN=AerialTV`）**装上就闪退**。

所以问题集中在 **116 → 141 之间的代码变化**，或者 **编译配置差异**（R8 / desugar / Compose 版本 / minSdk 实际要求）。

---

## 6. 已排除

| 怀疑项 | 结论 | 依据 |
|---|---|---|
| 安装包损坏 | 排除 | ADB 推完做 size + md5 双校，通过 |
| 签名冲突 | 排除 | 已卸载旧包再装，安装返回 Success |
| 传输问题 | 排除 | exec 裸管道 2 秒传完 4 MB，与崩溃无关 |
| 图标/组件失效 | 排除 | `am start` 能拉起进程，是启动后崩的 |
| 目标 TV 无桌面（HOME 为空） | 待确认 | guard 本来就没有 HOME 身份，但启动路径是否依赖 HOME 需自查 |

---

## 7. 需要桌面侧自查的方向

1. **API 23+ 调用漏判**
   `minSdk 21` 声明了，但代码里是否存在 `VERSION.SDK_INT` 判断缺失、在 API 22 上直接抛 `NoSuchMethodError` / `NoClassDefFoundError` 的调用。重点看：
   - `androidx.activity:activity-compose:1.10.1`
   - Compose BOM `2025.11.01`
   - `androidx.media3:1.8.1`
   - `Settings.Secure` / `Settings.Global` 的新键
   - `coreLibraryDesugaring`（`desugar_jdk_libs:2.1.5`）是否覆盖到实际用到的 `java.time` API

2. **guard 变体专属路径**
   guard 没有 HOME 身份。启动时如果有「我是不是默认桌面」「我是 home 才做某事」的分支，在 SDK 22 上可能走到空指针。建议对比 guard 与 standard 两个 flavor 的启动分支。

3. **`WRITE_SECURE_SETTINGS` 未授权**
   没授权时写 `Settings.Secure` 会抛 `SecurityException`。确认 `MainActivity` 启动路径上有没有**没有包 `runCatching`** 的 settings 写入（`GuardSetup` 里的 `keepScreensaver` 是包了的，但其它地方需要全查一遍）。

4. **1 GB 内存 + 低端机的初始化**
   检查启动时是否一次性加载大资源 / 视频 / 壁纸列表，在 1 GB 设备上 OOM。抓 `logcat` 时顺便看一眼有没有 `OutOfMemoryError`。

5. **快速复现**
   用 Android Studio 建 **API 22 x86**（Google APIs 5.1.1）模拟器，装 1.4.1-guard 直接跑，大概率能立刻看到堆栈。

---

## 8. 抓日志的命令

```bash
adb -s 192.168.1.12:5555 shell am force-stop app.orchard.tv
adb -s 192.168.1.12:5555 shell am start -W -n app.orchard.tv/.MainActivity
adb -s 192.168.1.12:5555 logcat -d -b crash -t 200
adb -s 192.168.1.12:5555 logcat -d -t 400 | grep -iE "app\.orchard|AndroidRuntime"
```

包里已经有个便捷入口：管理工具 **test14** 在「安装/卸载橙龙桌面」二级页加了「启动诊断」按钮，会自动 `am start` 并抓 `logcat -b crash`，整段写进日志区、可长按复制，现场用户自己就能发回来。

---

## 9. 管理工具侧并行在做的事

同一次现场还暴露了管理工具的问题（不归本文件范围，记录备查）：

1. **连接断了被当成通道失败**：16:03 那次 `Broken pipe` 后，程序把死连接上的探测结果当真，谎报「电视没有 base64/wget」，还把通道写进 12 小时黑名单。修法：连接类异常立即中止梯形、重连、重跑探测，不写黑名单。
2. **「推送软件到电视」装桌面不走后续**：`installLocalApk` 装完只打一行 log，不授权限、不写无障碍、不设守护、不设默认桌面。修法：按包名分派到和主流程一致的 `postInstall` / `postInstallGuard`。
3. **没有崩溃采集**：加「启动诊断」。

---

## 10. 需要桌面侧回复的结论

1. 这是 **1.4.1 在 SDK 22 上的通用回归**，还是**只有 guard 变体**的问题？
2. **1.4.1 是否仍然承诺支持 Android 5.x**？`minSdk 21` 是不是真的能跑（有没有在 5.x 上测过）？
3. 如果 5.x 已不在支持范围，请明确最低版本，管理工具侧会在安装前直接拦住并给用户明确提示，不再让用户装完才发现闪退。

---

## 附录 A：现场日志（16:06 安装成功 → 闪退）

```
16:06:02 ✓ Android AOSP on r34a0 · Android 5.1.1（SDK 22）
16:06:03 · 默认桌面：
16:06:03 · 传输能力：sync✓ base64✓ md5sum✓ toybox✗ busybox✓ wget✓ nc✗ curl✗
16:06:08 · 开始：安装本地 APK
16:06:09 · ① 检测到 TCL 机型，先禁用系统安装器（com.android.packageinstaller）
16:06:09 · 禁用系统安装器没回查成功，继续安装（不影响安装本身）
16:06:09 · 正在发送安装包
16:06:09 · exec 裸管道已建立，直接灌字节
16:06:11 ✓ 用「exec 裸管道」传完并核对无误
16:06:27 · 电视响应有点慢（97 字符，15612ms）
16:06:28 ✓ 橙龙桌面 1.4.1-guard 装好了 · 老铁可以用了
16:06:29 ✓ ④ 系统安装器已恢复（已回查确认在启用列表）
```

安装成功、安装器也恢复了，问题在启动阶段。

## 附录 B：15:57 那次（走桌面完整流程，同样闪退）

```
15:57:00 · 电视响应有点慢（97 字符，1…）
15:57:00 · 电视响应有点慢（24 字符，6…
15:57:00 ✓ 橙龙桌面 1.4.1-guard 装…
15:57:01 ✓ ④ 系统安装器已恢复（已回…
15:57:01 ✓ 橙龙桌面 1.4.1-guard 装…
```

## 附录 C：16:03 那次（连接被断，管理工具误判，供参考）

```
16:03:39 · 传输能力：sync✓ base64✓ md5sum✓ toybox✗ busybox✓ wget✓ nc✗ curl✗
16:04:45 · 「exec 裸管道」没传过去：Broken pipe，换下一条通道
16:04:45 · 「base64 分段」没传过去：这台电视没有可用的 base64 -d
16:04:45 · 「电视自取」没传过去：这台电视没有可用的 wget/nc/curl 拉文件
16:04:45 · 跳过「sync 直推」：12 小时内刚卡死过，先不踩
```

同一条电视，16:03:39 探测说 base64/wget 都在，16:04:45 却说没有 —— 因为第一条通道 `Broken pipe` 后连接已死，后续探测都跑在死 socket 上。这是管理工具的问题，与桌面崩溃无关。

## 附录 D：用户描述原文

> 16:03 亿生兄弟：是不是成功了
> 16:03 亿生兄弟：我点不进去 / 安装上点不进去
> 16:04 亿生兄弟：我用橙龙桌面工具上传的
> 16:06 （安装成功日志）这个又说装上去了，但是打不开，打开就闪退。

（另附一段电视录屏：应用列表里「橙龙桌面」图标被遥控选中，按 OK 后界面停在原地无变化。视频帧已核，确认不是“找不到组件”，是启动即退。）

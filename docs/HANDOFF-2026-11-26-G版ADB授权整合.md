# 交接文档：橙龙桌面 G 版 · ADB 自助授权整合后台弹出能力

> 写于 2026-11-26 深夜，交接人：WorkBuddy（当天会话完整上下文的浓缩）
> 配套工程：`C:\Users\57064\app\aerial-tv`（橙龙桌面，包名 app.chenglong.tv / guard flavor）
> 关联工程：`C:\Users\57064\app\TVRemoteIME`（橙龙输入法 2.8.3 已发布，本方案的机制在它上面已全部实测跑通）

## 一、一句话目标

给橙龙桌面 G 版的配置流程（LocalGuardAdb）追加"后台弹出界面"能力授权：**悬浮窗 + TCL 自启动 ops**，让桌面在任何界面下（包括电视正在播放视频时）传文件都能拉起系统安装器——和橙龙输入法 2.8.3 同等能力。

## 二、为什么能直接做（今天已实测的机制结论）

在 TCL 电视（10.0.0.123，Android 11 / SDK 30）上用橙龙输入法做了完整实验，结论：

1. **后台 startActivity 被 BAL 静默拦截**（不抛异常、catch 不到），但以下组合实测放行：
   - `SYSTEM_ALERT_WINDOW: allow`（悬浮窗）
   - TCL 私有 ops：`APP_AUTO_START`、`APP_ASSOC_START` allow（+ `RUN_ANY_IN_BACKGROUND`/`RUN_IN_BACKGROUND`）
   - 二者叠加后，**后台传包成功弹出安装器（20:04 用户实测确认）**
2. **PackageInstaller 会话在这台 TCL 上不可用**：commit 后卡在厂商 `OverseasAppConfig` 风险检测（`com.tcl.software.packageinstaller_risk_detection`），确认框永不弹出。**不要走这条路。**
3. **唯一能弹安装器的路径是 ACTION_VIEW**（FileProvider content:// URI + FLAG_GRANT_READ_URI_PERMISSION）。
4. TCL 桌面不渲染通知横幅 → "通知点击安装"方案在 TV 上无效。
5. **REQUEST_INSTALL_PACKAGES 是假关卡**：ACTION_VIEW 安装只看系统级 `install_non_market_apps`；该 op 修改必杀进程；应用自授权会话里设它会**静默失败**（电脑 adb 能设成功）。**不要碰它。**
6. `pm grant android.permission.POST_NOTIFICATIONS` 在 Android 11 平台必抛 `Unknown permission`。**不要 grant。**
7. **adb 直装 APK 会被 OverseasAppConfig 拦**（streamed install 和 `pm install` 都拦，报 INSTALL_FAILED_VERIFICATION_FAILURE）；只有走 TCL 自家安装器 UI（用户确认）才放行。**发版只能走桌面传包/应用内升级，不能 adb install。**
8. **覆盖安装会重置部分 appops**（实测 REQUEST_INSTALL_PACKAGES 被清）——所以桌面加了自动重授权后，更新无需用户重新操作。

## 三、待办改动（核心，约 30 行）

文件：`app/src/main/java/app/orchard/tv/system/LocalGuardAdb.kt`

在 `configure()`（约 120 行起）的 `permissionScript`（pm grant WRITE_SECURE_SETTINGS + dumpsys 回读）成功之后、"写入守护组件"之前，追加一段后台能力授权脚本：

```kotlin
notify(Progress(Stage.Enabling, "正在授予后台弹出界面权限"))
val bgScript = """
    appops set $pkg SYSTEM_ALERT_WINDOW allow 2>&1
    appops set $pkg APP_AUTO_START allow 2>&1
    appops set $pkg APP_ASSOC_START allow 2>&1
    appops set $pkg RUN_ANY_IN_BACKGROUND allow 2>&1
    appops set $pkg RUN_IN_BACKGROUND allow 2>&1
    case "$(appops get $pkg SYSTEM_ALERT_WINDOW 2>/dev/null)" in *allow*) echo ORCHARD_BG_OK ;; esac
""".trimIndent()
val bgResult = session.executeGuardScript(bgScript)
// TCL 上部分 op 可能读不到回读行（项目注释里已踩过这个坑）：
// 读不到 ORCHARD_BG_OK 只记日志/降级提示，【不要】check 失败——不能让已成功的守护配置被误报
notify(Progress(Stage.Enabling,
    if (bgResult.lineSequence().any { it.trim() == "ORCHARD_BG_OK" }) "后台弹出界面权限已授权"
    else "后台弹出界面权限未确认（不影响守护，可在系统设置里手动开悬浮窗）"))
```

要点：
- `executeGuardScript` 是现成的（LocalGuardAdb.Session 内部，325 行起），直接用
- 进度走现有 `notify(Progress(...))` 机制，UI（ControlCenter）自动显示
- **不要**把"读不到回读"判成失败——参考 130 行附近注释里 TCL 的坑
- 失败兜底文案里加一句：「即使这些开关开不了，上传 APK 后打开一次桌面（或从桌面弹出的界面）也能安装」——与输入法 2.8.3 的兜底文案一致

## 四、验证清单（改完 G 版后）

1. guard flavor 构建出 `橙龙桌面-1.5.6-G.apk`（现有构建链路），桌面传包安装
2. 桌面配置页点一次配置 → 确认日志/进度出现"后台弹出界面权限已授权"
3. `adb shell appops get app.chenglong.tv` 应显示 SYSTEM_ALERT_WINDOW/APP_AUTO_START 等 allow
4. **关键实测**：电视停留在任意视频 App（桌面不在前台）→ 手机经桌面网页传 APK → 安装器应弹出
5. 回归：守护服务（HomeGuardService）配置/绑定不受影响；重启电视后守护仍生效

## 五、电视 10.0.0.123 当前状态（2026-11-26 深夜）

- 橙龙输入法 **2.8.3 正式版已装**（versionCode 20830），一键授权全流程已实测通过（新密钥弹窗确认 → 授权完成 → 后台传包弹安装器）
- 橙龙桌面 1.5.6-test1-guard 已装，WRITE_SECURE_SETTINGS 已 grant，SYSTEM_ALERT_WINDOW=allow
- **狗狗助手（com.gougou.gjservicevw）已卸载**（实锤为反编译"应用管家"com.yunpan.appmanage 公签版的套壳，AOSP testkey 重签）
- 输入法与桌面的 SelfAdb/LocalGuardAdb 密钥均已在 adbd 的 adb_keys 中受信任，重连不再弹窗
- adb 无线：`adb connect 10.0.0.123`（5555 开启）；电脑 adb 可用

## 六、操作规程速查

- **打包（输入法）**：本机 Gradle 8.14.3 + JDK17（`I:\Program Files (x86)\buildtools\jdk-17`），不要用 gradlew；版本号 4 处同步（build.gradle / index.html / readme / CLAUDE.md）；测试包可 `TVREMOTEIME_VERSION_CODE` 环境变量注入
- **发版投递**：网盘 `I:\ucpanshare` + 软路由 chfs（SSH root@10.0.0.1:/mnt/share，密码 password，plink/pscp 必带 `-hostkey SHA256:MFmA3b3f5oDn0Epla+IvACcs7+j1X58tWPLxpJD+acQ`；中文文件名走 ASCII 临时名 + 远端 mv）；发正式版清两边旧产物只留最新；公网检测源 `https://chfs.abai.eu.org/`
- **签名（输入法）**：SHA-256 `678c2bfa…83a2d44`（CN=abai569），keystore 在 keystore.properties
- **输入法 ADB 自授权实现**：`TVRemoteIME/…/SelfAdb.java`（裸 ADB 协议）+ `IMEServiceBroadCastReceiver`（MY_PACKAGE_REPLACED 自动重授权）+ `PermissionGuide.java`（无 ADB 引导）
- **桌面 ADB 实现**：`aerial-tv/…/system/LocalGuardAdb.kt` + `guard/HomeGuardService.kt`（守护）+ `system/GuardConfigExecutor.kt`
- **电视冻结**：TCL FreezeManager 高频冻结后台进程——前台服务/可见窗口是唯一稳定解，断线重连兜底

## 七、输入法 2.8.3 发布记录（已完成，供追溯）

- versionCode 20830 / versionName 2.8.3，SHA-256 `7f874d17…484e0`，签名一致
- 网盘与 chfs 均只留 2.8.3（旧 2.8.2 + test5/6/7 已清）；chfs 下载回校验一致；公网页面验证 `/latestVersion` 可取到 2.8.3
- 源码本地提交 `ad92bc4`（不推远端）
- readme 2.8.3 日志已写：后台安装修复 / 一键授权 / 覆盖安装自动重授权 / 弹窗整合 / 地址显示简化（IP:端口）

## 八、遗留备忘

- 输入法 test7 的"未就绪弹窗"在权限全齐时不再出现；打开 App 不再自动弹任何窗（状态在主按钮文案上）
- `docs/应用管家升级通道分析.md`（TVRemoteIME 工程）记录了应用管家的升级源与套壳结论，可参考其"网盘当版本源"思路
- 狗狗助手原项目 = 应用管家（com.yunpan.appmanage v1.9.1 公签版，GitHub youhunwl/TVAPP 有 APK；v2.2 换包名 com.hookandroid.apkmanager）——闭源，无源码可挖

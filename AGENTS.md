# Aerial：给 AI 代理的说明

tvOS 风格的 Android TV 桌面，面向国内电视（小米、TCL 等），Kotlin + Jetpack Compose。

开始任何工作前先读：
1. `docs/HANDOFF.md`：现状、操作方式，以及**必须遵守**的规则
2. `docs/ARCHITECTURE.md`：代码结构
3. `docs/devices/*.md`：各台电视的限制和解决办法
4. `local/TVS.md`（如果存在）：电视的 IP、每台电视上改过的设置、户主的数据。这些是本机信息，不要复制进版本库里的文件

## 命令

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
./gradlew assembleStandardRelease assembleGuardRelease
source local/tvs.env && BUILD=1 KEEP_ADB=1 TV=$XIAOMI_TV tools/install.sh   # BUILD=1：用本地编译的 APK；不加就下载最新 Release
```

- 连电视的命令（adb、curl 访问电视）需要关闭沙箱。
- 编译、测试、打包默认一律只用 release 版（`assembleStandardRelease` / `assembleGuardRelease`），禁止使用 `assemble*Debug`；在电视上测试 release 版后执行 `cmd package compile -m speed -f app.orchard.tv`，debug 版在电视上会卡。
- 发 TCL 版本前先给 `versionCode` 加 1。

## 代码约定

- 注释和标识符用英文，界面文字放 `res/values`（英文）、`res/values-zh`（中文）、`res/values-ru`（俄语）、`res/values-uk`（乌克兰语）、`res/values-kk`（哈萨克语），五份都要加，占位符要一致。手机设置页 `assets/web/index.html` 的文字在 `KEYS` / `TEXTS` 表里，同样五种语言，脚本里不要写死文字。
- 界面按 960×540dp 的画布设计（`MainActivity` 统一缩放），不要按真实 dpi 计算。
- 动效：使用 `ui/theme/Theme.kt` 里的 `Motion` 曲线；会被打断的动画（比如焦点）用 spring；不在空闲时跑持续动画；每帧最多一次全屏绘制。
- 遥控器可按的控件用 `ui/components/Pressable`，它只在「本控件上开始的按压」抬起时触发，这样长按打开菜单时，那次抬起不会误触菜单的第一项。
- 厂商的特殊处理写成按功能检测（看包是否存在、设置是否存在），并在注释里写明是哪台机型上验证的。只有确实无法检测时，才写进 `DeviceProfile` 按机型硬编码。

## 不要做

- 不要停用 `com.mitv.tvhome`，也不要卸载、停用任何系统应用，除非用户明确要求且清楚后果。
- 写 `enabled_accessibility_services` 时不要覆盖其他服务；在 zsh 里写 `${VAR}:...`，不要写 `$VAR:...`。
- 不要删除或改动户主的数据（上传的照片、选好的壁纸、电视里别人的 APK）；清理时只按自己创建时记下的 id 删。
- 不要提交 `local/` 目录（签名密钥、IP）。
- **不能改包名 `app.orchard.tv`，也不能改 `MainActivity` 这个类名**：橙龙桌面工具装的「主页替身」（`com.ts.launcher`）把转发目标写死成 `app.orchard.tv/app.orchard.tv.MainActivity`，一改老用户装的替身就失效（按 Home 白屏或回到原桌面）。真要改，必须同时发新替身并让工具重装。

- 没有在真机上验证过的功能，不要说「已完成」。

## 打包 `manager`（橙龙桌面工具）前必须先查网盘的新版本

`manager` 内置三个 APK，用户装机全靠它们。**每次打包前先去网盘 `I:\ucpanshare` 看有没有新版本，有就必须换进去**，不许拿旧包发出去。

| 内置包 | 包名 | assets 文件 | catalog 条目 |
|---|---|---|---|
| 橙龙桌面 | `app.orchard.tv` | `manager/src/main/assets/orchard-tv-standard-release.apk` | `OrangeInstaller.catalog[0]` |
| 橘果TV | `com.juguo.tv` | `manager/src/main/assets/hongguo-tv-<版本>-<abi>.apk` | `OrangeInstaller.catalog[1]` |
| 橙龙输入法 | `com.android.tvremoteime` | `manager/src/main/assets/chenglong-ime-<版本>.apk` | `OrangeInstaller.catalog[2]` |

步骤：

1. 对比版本：`ls -lat /i/ucpanshare | grep -E "橙龙桌面|橘果|橙龙输入法"`，用 `aapt2 dump badging` 看 `versionCode` / `versionName`，和内置的那份比。
2. 有新版本就替换 assets 里对应文件（文件名带版本号的一起改名），并同步改 `catalog` 里的 `versionName`。
3. **必须同时更新 `catalog` 里的 SHA-256**（`sha256sum` 取），否则 `readPlan` 校验失败，用户装不上。
4. ABI 必须能覆盖 32 位盒子：只接受 `armeabi-v7a` 或 universal 包。**纯 `arm64-v8a` 的包不能内置**（移动盒子、老电视装不上），遇到这种情况先停下来确认。
5. `versionCode` 必须比上一版大，算一下 `manager` 自己的 `versionCode` 也要递增。
6. 签名必须和历史一致（`CN=AerialTV`），否则老用户覆盖安装失败。

## 橙龙桌面：改动前必须先获批（户主强制要求，优先级最高）

1. **先报告，后动手**：发现任何问题，先给出「现象 → 原因（代码位置）→ 具体改法（改哪个文件哪一行、改成什么）→ 影响与风险」，然后**停住**。
2. **只认明确的放行词**：只有户主回复「修改 / 改 / 做 / 开始 / 装 / 打包 / 发新版」之类明确指令后，才能编辑代码。
   没有这类词，**禁止**编辑任何文件、禁止编译、禁止打包、禁止安装、禁止改设置。
3. **一次只改被点名的项**：户主说哪一项就只改哪一项，不许顺手改动别的文件、别的行为。
4. **禁止破坏性命令**：不许 `pm clear`、`pm uninstall`、清数据、清缓存、删用户文件、关系统应用；需要验证状态时用「设一个值 → 重启进程 → 再看」，不要清数据。
5. **禁止自作主张的「优化」**：对齐老版时，只搬户主点名的那段逻辑；不确定就先把老版做法贴出来问。
6. **改完先汇报**：说明改了哪些文件、改了什么、影响、已知风险，然后等下一步指令，不要直接打包或安装。
7. **排查先找到修复方法，再汇报（户主 2026-11-28 明确要求）**：收到 bug 后，先自主核对运行日志和相关代码，找到有证据支撑、具体可实施的修复方法，再向户主汇报「原因、证据、具体改法、影响与待验证项」。不要用猜测、原因复述、排查计划或“下一步再查”作为阶段性交付；不要把构建通过当成真机修复通过。找到方案后仍按上述规则取得源码修改、打包、安装的相应许可；已有明确许可的操作无需重复询问。

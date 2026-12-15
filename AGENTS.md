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
- **设备 IP（2026-12-09 户主明确）**：`10.0.0.123` = **TCL 电视**（TC8000，Android 11，问题机型，粉丝拉不起安装器就是这类固件）；`10.0.0.226` = **盒子**（不是电视）。别再搞混。电视待机会从网络消失、ADB 断连（10060），测电视要确认它醒着。
- **锦鲤池塘上游（2026-12-11 户主明确）**：`https://github.com/YYTT20261026/moyu`（摸鱼 · 四季锦鲤池塘动态壁纸）。池塘素材/渲染的更新去这里查，**不是** `pengchujin/aerial-tv`（那是主工程上游，无 fish/pond 素材代码）。本地用的是改写过的 ES5 版（`app/src/main/assets/pond-es5/`），素材包走独立 release（pond-1.2.9）。
- **编译/打包一律用共享缓存（2026-12-09 户主拍板，替换原隔离缓存规定）**：`gradlew` 不设 `GRADLE_USER_HOME`、直接用默认全局缓存，即**共享编译**。原因：隔离缓存 `I:\app\aerial-tv\.gradle-isolated` 的 `caches` 是指向全局 `I:\Program Files (x86)\Gradle\gradle-cache` 的 junction，编译清理缓存时会往 I 盘回收站堆几万条小文件，户主禁止。禁止用 `--stop` 停全局 daemon（会打断 hongguoTV 等别的项目）。若遇全局 `journal-1.lock` 拒绝访问，是别的构建占着，等它结束，**不要 kill daemon、不要删全局锁**。
- 编译、测试、打包默认一律只用 release 版（`assembleStandardRelease` / `assembleGuardRelease`），禁止使用 `assemble*Debug`；在电视上测试 release 版后执行 `cmd package compile -m speed -f app.orchard.tv`，debug 版在电视上会卡。
- **测试包与正式包的构建范围（2026-12-07 户主拍板）**：
  - **打测试包**（`versionName` 带 `-testN`）：**只打普通版**，即只跑 `:app:assembleStandardRelease`，**不打 guard**。R8 由 `app/build.gradle.kts` 按 `-test` 自动关闭，不要加 `-Pnomini`（本来就关了）。
  - **发布正式版 / 发布新版**：**两个包都打**，即 `:app:assembleStandardRelease :app:assembleGuardRelease`，**必须开 R8 混淆**。正式版版本号不带 `-test`，脚本默认开 R8；禁止加 `-Pnomini`。
  - 打测试包与发正式版都不会自动装机、自动发版，须另等户主明确指令。
- 发 TCL 版本前先给 `versionCode` 加 1。

## 代码约定

- 注释和标识符用英文。**界面文字（`res/values*`）只维护两份**：`res/values`（默认，英文）和 `res/values-zh`（中文），新文案两份都要加、占位符一致。项目里**没有** `values-ru/uk/kk`，不要再去找或补。
- 手机设置页 `assets/web/index.html` 的文字也在 `KEYS` / `TEXTS` 表里（另含 `FILE_TEXTS` / `APPS_TEXTS` / `BORROW_TEXTS` / `FAVOURITE_TEXTS` / `SAVER_TEXTS` 等追加表），**同样只维护 zh/en 两份**，新文案每张表都要加、顺序要对齐，脚本里不要写死文字。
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

## 发版前必须同步清单哈希 + 核对 chfs（2026-12-05 事故后加的硬规则）

2.0.4 那次重打包后没改清单的 `sha256`/`size`，工具四个源全下到正确文件、却全被校验丢掉，
最后退到 chfs 又 404，用户装不上。**以后每次打完 APK、推清单之前必须跑：**

```
cd /i/app/orchard-manager-updates
python tools/sync_catalog.py --sync --check-chfs
```

- `--sync`：按 `I:\ucpanshare` 里的实际 APK 回填 `catalog.json` 的 sha256/size，不要手填
- `--check-chfs`：核对 chfs 上标准/G/lite 的兜底别名是否齐全（standard/guard 是
  `clTV-<版本>[-G].apk`，lite 仍是 `clzm-<版本>-l.apk`）；缺了会返回非零并列出缺的文件
- 两项都过了才能提交 `catalog.json` 并推 GitHub（main）+ Gitee（master）两端
- chfs 补传必须走「ASCII 临时名上传 → 远端 mv 成中文名」，别直接传中文名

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

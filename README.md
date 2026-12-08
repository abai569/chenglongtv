<div align="center">

<img src="site/icon.png" width="96" alt="橙龙TV 图标">

# 橙龙TV

**给国产电视的一块干净桌面。**

没有广告、没有推荐流、没有会员弹窗，只有你的 App、你的壁纸，还有一口会游的锦鲤和一只会钓鱼的猫。<br>
小米、TCL 等国产电视开机直接进入，待机也不会被系统清理。

[![版本](https://img.shields.io/github/v/release/abai569/chenglongtv?style=flat-square&label=%E7%89%88%E6%9C%AC&color=2997ff)](https://github.com/abai569/chenglongtv/releases/latest)
[![下载 APK](https://img.shields.io/badge/%E4%B8%8B%E8%BD%BD%20APK-34a853?style=for-the-badge&logo=android&logoColor=white)](https://github.com/abai569/chenglongtv/releases/latest)
[![许可证 MIT](https://img.shields.io/badge/%E8%AE%B8%E5%8F%AF%E8%AF%81-MIT-555555?style=flat-square)](LICENSE)
[![Android TV 5.0+](https://img.shields.io/badge/Android%20TV-5.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white)](https://github.com/abai569/chenglongtv/releases/latest)

<img src="site/img/pond.jpg" alt="橙龙TV 锦鲤池塘桌面">

</div>

## 下载

**普通版（大多数电视选这个）**

| 文件 | 说明 |
|---|---|
| [ChenglongTV-2.1.1.apk](https://github.com/abai569/chenglongtv/releases/download/2.1.1/303/ChenglongTV-2.1.1.apk) | 常规版，注册为系统桌面 |
| [ChenglongTV-2.1.1-G.apk](https://github.com/abai569/chenglongtv/releases/download/2.1.1/303/ChenglongTV-2.1.1-G.apk) | 守护版，不注册桌面入口，只用内置守护服务接管（给固件不让装第三方桌面的电视） |
| [SHA256SUMS.txt](https://github.com/abai569/chenglongtv/releases/download/2.1.1/303/SHA256SUMS.txt) | 校验和 |

> Release 附件名必须是英文（GitHub 会把非 ASCII 字符从附件名里去掉）；网盘上的同一份文件叫 **`橙龙TV-2.1.1.apk`** / **`橙龙TV-2.1.1-G.apk`**，内容与校验和完全一致。

两个版本**不能互相覆盖安装**（包名相同但签名入口不同），按需选一个；装错了先卸载再装另一个。
升级时直接用新版本覆盖安装即可，设置全部保留。

Gitee 镜像：[gitee.com/abai569/chenglongtv](https://gitee.com/abai569/chenglongtv/releases)

## 功能

### 桌面

- **布局**：单排或双排，每排 4–8 个可调；横幅 / 方格两种图标样式；应用名称、底板样式、底板透明度都能改。
- **整理**：长按 OK 键（或按菜单键）可以移动应用、放进文件夹、隐藏、卸载；文件夹也能改名。
- **锁定桌面**：开启后桌面上的应用不能移动、卸载和归类，适合给家里人用。
- **焦点圈**：焦点框样式三选——标准、高对比度、液态透镜；按键音效和动效等级也能调。

### 壁纸与屏保

- **壁纸库**：必应每日精选、内置壁纸、手机扫码上传的照片和视频，以及「锦鲤池塘」动态壁纸。
- **屏保类型**：小猫钓鱼 / 锦鲤池塘 / 照片视频 / 时钟 / 系统 / 黑屏。
- **屏保素材选择器**：屏保类型里选「视频图片」，打开就是**屏保库**——里面按分类列出每一条素材，可以：
  - 选某一条 → 屏保就只播那一条；
  - 选「轮播」→ 整池依次播。
  打开屏保库时，背景跑的就是真实屏保画面；焦点移到哪张素材，屏保就预览哪张。

### 会动的桌面

- **小猫钓鱼**：桌面上一口可以钓鱼的池塘，喂鱼、打窝、看鱼上钩，还有一天鱼缘的记录。
- **锦鲤池塘**：实时水面和几条锦鲤，1–60 条鱼任养，鱼有名字、认得出彼此；季节、天气、昼夜、游速、声音都能调；桌面右上角可以随时喂一把鱼食。

### 控制中心

在第一排按上键到右上角打开：信号源、网络、音量、亮度、个性化、桌面守护，一页搞定。
面板弹出会轻轻上滑；二级页有方向感的推入/返回动画。

### 桌面守护

国产电视大多只认自家桌面，待机时还会清理第三方 App。橙龙TV 用一个无障碍服务，原桌面一出现就切回来（只看哪个窗口在前台，不读屏幕内容）；被清理后再靠通知监听把它拉起来（不读通知）。

- 开机自启、待机唤醒守护、开机时打开指定应用
- 创维 / 酷开、OPPO 等厂商桌面的识别与拉回
- 手柄接入时守护不误吞按键
- **守护体检**：控制中心「开启守护」页点「重新检测守护状态」，十项授权逐项显示正常 / 缺失 / 不适用，缺失的用上方「重新配置」一键修复

### 个性化

时钟大小与位置、问候语（切小时钟会自动关掉并记住，切回大钟自动恢复）、天气样式与城市、机身存储显示、开机动画与时长、屏保开始时间。

### 手机端

用手机扫码连上电视，在手机上看状态、改壁纸、传照片和视频、给应用改名。电脑上还有配套的「橙龙桌面工具」，负责装机和后续升级。

## 安装

不用 root，不动系统应用，随时能还原。电脑和电视连同一个网络。

### 1. 打开电视的 ADB 调试

| 电视 | 怎么打开 |
|---|---|
| **小米 / Redmi** | 设置 → 关于 → 连续按「产品型号」进入开发者模式，再到 设置 → 账号与安全，打开「ADB 调试」和「安装未知来源的应用」 |
| **TCL / 雷鸟** | 设置 → 关于 → 本机信息，快速按遥控器「上下左右」，在底部的「更多」里打开 ADB |
| **海尔 / 模卡** | 按电视机身上的信号源键，再用遥控器按「左左上右」，在工厂菜单里打开「ADB 调试开关」，别动其他选项 |
| **OPPO（含 S1）** | 设置 → 系统 → 关于本机 → 设备型号，按「上上右右」再按确认；再到 设置 → 系统 → 开发者选项，打开「USB 调试」 |
| **其他 Android TV** | 设置 → 设备偏好设置 → 关于 → 连按「内部版本号」7 次，再在开发者选项里打开「USB 调试」 |

电视的 IP 在「设置 → 网络 → 已连接的网络」里。第一次连接时电视会问是否允许调试，选「始终允许」。

### 2. 安装

**让 AI 助手装（推荐）**：把下面这段发给能在电脑上运行命令的 AI 助手（WorkBuddy、豆包电脑版、千问电脑版、Claude Code、Codex 等），让它在你的电脑上亲自执行命令：

```text
请帮我把电视桌面「橙龙TV」装到我的电视上，并设为开机进入的桌面。
电视 IP：<电视IP>
安装包：https://github.com/abai569/chenglongtv/releases/download/2.1.1/303/ChenglongTV-2.1.1.apk
步骤：先 adb connect，再 pm disable-user com.android.packageinstaller，然后 install -r -d，装完 pm enable，
再执行 cmd package compile -m speed -f app.chenglong.tv 优化启动，最后 dumpsys package app.chenglong.tv 核对版本。
装完把这条命令的原始输出贴给我：adb shell "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
```

手机上的聊天助手只会把步骤告诉你、不会执行；要用能在电脑上跑命令的版本。

**手动安装**：

```bash
adb connect 192.168.1.20:5555
adb install -r ChenglongTV-2.1.1.apk
# 守护（接管原桌面、开机自启）需要的授权：
adb shell pm grant app.chenglong.tv android.permission.WRITE_SECURE_SETTINGS
adb shell cmd notification allow_listener app.chenglong.tv/app.chenglong.tv.guard.RevivalListener
adb shell appops set app.chenglong.tv SYSTEM_ALERT_WINDOW allow
adb shell am start -n app.chenglong.tv/.MainActivity
```

装完打开电视的「开启守护」页，点「重新配置」，一键把守护需要的授权全部给齐。

### 3. 还原成原来的桌面

```bash
adb shell pm disable-user app.chenglong.tv
adb shell cmd notification disallow_listener app.chenglong.tv/app.chenglong.tv.guard.RevivalListener
adb shell settings put secure enabled_accessibility_services ""
```

也可以在「开启守护」页里关掉守护，再到系统设置里把默认桌面改回去。

## 常见问题

- **只装了 APK，按主页键还是原桌面**：还需要上面的守护授权步骤。装好后电视上打开「开启守护」页点「重新配置」最省事。
- **提示不允许安装桌面类 App**：换用守护版（G 版），它不注册桌面入口，只靠守护服务接管。
- **创维 `adb install` 报 `INSTALL_FAILED_USER_RESTRICTED`**：先执行 `adb shell settings put global verifier_verify_adb_installs 0` 再装。
- **TCL 弹出「多屏互动」**：按遥控器「右」再按确认，选「同意」。
- **天气取不到数据**：部分电视的 TLS 握手有问题，橙龙TV 已经加了 HTTP 兜底；若仍为空，先在设置里确认城市能选上。
- **视频壁纸卡顿**：在「壁纸屏保」里把视频音量调低、或改成照片屏保；老电视建议关掉动态壁纸。
- **原来的桌面、会员、小爱、账号还在吗**：都在。橙龙TV 只换桌面，原来的桌面仍在应用列表里。
- **不支持**：LG webOS、三星 Tizen、华为鸿蒙智慧屏，以及 Android 4.4 及更老的系统；打不开 ADB 的机型同样没办法。

## 它怎么接管桌面

国产电视大多只认自家桌面，待机时还会清理第三方 App。所以橙龙TV 用一个无障碍服务，原桌面一出现就切回来（只看哪个窗口在前台，不读屏幕内容）；被清理后再靠通知监听让系统把它拉起来（不读通知）。原生 Android TV 上不需要这些，直接设成默认桌面就行。

## 版本记录

见 [CHANGELOG.md](CHANGELOG.md)。历史版本与安装包在 [Releases](https://github.com/abai569/chenglongtv/releases)。

## 致谢与许可

橙龙TV 基于开源项目 [Aerial](https://github.com/pengchujin/aerial-tv)（MIT）改编，界面风格与部分实现沿用原作者的设计，感谢 [pengchujin](https://github.com/pengchujin)。

[MIT](LICENSE)。Inter 字体使用 [SIL Open Font License](FONT-LICENSE-OFL.txt)。天气用的国内城市表来自 [GeoNames](https://www.geonames.org)（CC BY 4.0），天气数据来自 [Open-Meteo](https://open-meteo.com)。

橙龙TV 是独立的开源项目，与 Apple、小米、TCL 等公司无关。

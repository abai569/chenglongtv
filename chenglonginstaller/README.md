# 橙龙安装助手

复刻「奇妙安装程序」的核心功能：**把微信 / QQ 里收不到安装的 `.apk.1` 文件接管过来，还原成标准 .apk 后调起系统安装器**。

- 项目目录：`C:\Users\57064\app\chenglonginstaller`
- 包名：`com.chenglong.installer`
- 版本：1.4（versionCode 5）
- 体积：约 46 KB
- 无任何第三方依赖、无网络权限、完全离线

## 功能

| 功能 | 实现 |
|---|---|
| 接管 `.apk` / `.apk.1` 文件 | `InstallActivity` 注册 `ACTION_VIEW`，同时匹配 `content://`、`file://` 与 `*/*`、`application/apk.1` 等 mime |
| 还原后缀 | 复制到缓存时去掉结尾的 `.1/.2…` 并补 `.apk`，文件名同时清理非法字符 |
| 安全传给系统安装器 | Android 7+ 不再直接传 `file://`（会 FileUriExposedException），统一走自建 `ApkFileProvider` 的 `content://`，并显式 `grantUriPermission` |
| 未知来源权限 | Android 8+ 先弹说明 → 跳 `ACTION_MANAGE_UNKNOWN_APP_SOURCES` 授权 → 回来自动继续安装 |
| 联系作者 | 主页「加作者微信」按钮：复制私人微信号 `abai531` 到剪贴板后直接拉起微信 |
| 缓存治理 | 安装包只存 `cache/apk`；交给安装器 5 分钟后自动删除本次缓存文件，进入页面时再顺手清掉 2 分钟前的旧文件 |

## 代码结构

```
app/src/main/
├── AndroidManifest.xml                    # 意图过滤器、安装权限、Provider
├── java/com/chenglong/installer/
│   ├── MainActivity.java                  # 主页：权限状态、使用方法、联系作者
│   ├── InstallActivity.java               # 核心：接管文件 → 复制 → 调起安装器
│   └── ApkFileProvider.java               # 只读 content:// 通道（仅暴露缓存 apk 目录）
└── res/
    ├── layout/activity_main.xml            # 主页
    ├── layout/activity_install.xml         # “正在准备安装包” 浮层
    ├── drawable/bg_card.xml 等             # 纯 shape，无图片依赖
    └── mipmap-*/ic_launcher.png            # 橙色下载箭头图标
```

## 构建

### 方式一：Android Studio / Gradle（推荐）

```bash
gradle assembleRelease
```

注意 `local.properties` 里已经按本机写了 `sdk.dir=I:\Program Files (x86)\Android\Sdk`，换机器要改。

### 方式二：build.bat（不用 Gradle，直接调 build-tools）

双击 `build.bat` 即可，脚本会：
1. 自动定位 `build-tools`（优先 35.0.0）与 `platforms/android-*`（优先 android-35）
2. aapt2 编译 + 链接资源 → javac 编译 → d8 转 dex → zipalign → apksigner 签名
3. 产物 `build/橙龙安装助手-<版本>.apk`，并额外自动复制一份到 `I:\ucpanshare`（UC 网盘目录，保留历史版本）

发版前改 build.bat 顶部的 `VERCODE` / `VERNAME`，**不要同名同版本覆盖**。

签名文件：`keystore/chenglong.jks`，alias `chenglong`，口令 `chenglong2026`，有效期到 2054-03-30。证书 SHA-256 指纹见 `签名说明.txt`。换签名会导致无法覆盖安装，请固定这个 keystore，并单独备份。

## 自测步骤

1. 安装后先打开主页，确认「安装权限已开启」（未开启点「去开启」）。
2. 微信里接收一个 apk（会被存成 `xxx.apk.1`），点开 → 用其他应用打开 → 选「橙龙安装助手」。
3. 正常应弹出系统安装界面，应用名显示为原始文件名（不是乱码、不是带时间戳）。
4. 授权页拒绝一次，再重试：应弹出权限提示并跳设置，开完自动继续安装。
5. 点「加作者微信」→ 应提示已复制微信号 `abai531` 并跳转微信；没装微感应有提示。
6. 状态栏应与页面同色（浅底深色图标），不出现白字白底看不清时间电量。

## 已知边界

- 只处理单包 apk，不支持 `.xapk` / `.apks` 分包安装。
- 复制安装包会占用一份额外缓存空间（交给安装器 5 分钟后自动删，进入页面再清 2 分钟前的旧文件）。
- 部分 ROM（MIUI 纯净模式、ColorOS 安装拦截）会在系统安装器里再拦一次，这是系统行为，App 无法绕过。
- 若微信分享时没有给读权限（极少见），会提示「读取安装包失败」，改用文件管理器打开同一个文件即可。

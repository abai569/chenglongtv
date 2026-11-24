# 橙龙桌面工具 1.5.0（186）

- 安卓 14 适配：安装桌面时放行 `ACCESS_RESTRICTED_SETTINGS`，并回读确认；被系统拦住时日志直接指向「设置 → 应用 → 允许受限设置」，不再让你对着开不起来的守护干等。
- 自启动权限兼容新固件：按 `APP_AUTO_START` → `AUTO_START` → `ASSOC_START` 顺序识别，TCL 安卓 14 上的自启动设置不再静默失败。
- 配对码链路说清楚了：Android 14 电视（TCL MT9655、小米 MFTR0/MFFU0、极米 RS20）配对常见 `protocol fault`，排查清单、连接诊断、配对弹窗和失败日志都写明改用双公头 USB 线授权后 `adb tcpip 5555`。
- 桌面 G 版安装包带上 dex metadata（`.dm` + `manifest.json`），装完由系统直接按 Baseline Profile 预编译，不再等一次永远不会来的空闲编译。
- 正式签名与 1.4.9 及测试版一致，可覆盖安装。

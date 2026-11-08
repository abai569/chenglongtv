# 橙龙定制 ↔ 上游钩子点

上游改动时，只有下面这些文件需要人工确认冲突。

| 功能 | 我们自己的文件 | 上游文件里的钩子点 | patch |
|---|---|---|---|
| 宠物 | `ui/home/Pet.kt` | `ui/home/HomeScreen.kt`（dock 层 +1 行调用） | 01-pet.patch |
| 每日壁纸收藏 | 无（直接改上游） | `wallpaper/Wallpapers.kt`、`wallpaper/PhoneServer.kt`、`assets/web/index.html` | 02-daily-favourite.patch |
| 视频壁纸引擎 | `media/VideoEngine.kt`、`media/VideoCodecService.kt`、`wallpaper/VideoTranscoder.kt` | `ui/home/VideoWallpaper.kt`、`wallpaper/Wallpapers.kt` | 03-video-engine.patch |
| 顶部动作栏 | `ui/home/TopActions.kt` | `ui/home/HomeScreen.kt`（右上角） | 04-top-actions.patch |
| 清理浮层 | `ui/home/CleanupOverlay.kt`、`system/Cleanup.kt` | `ui/control/ControlCenter.kt` | 05-cleanup.patch |
| 二维码遮罩 | `ui/components/MaskedQr.kt` | `wallpaper/PhoneServer.kt` | 06-masked-qr.patch |
| 翻页时钟 | `ui/home/FlipClock.kt` | `ui/home/HomeScreen.kt`（时钟分派） | 07-flip-clock.patch |
| 文件传输 | `wallpaper/Transfers.kt` | `wallpaper/PhoneServer.kt` | 08-transfers.patch |
| 图标包 | `apps/IconPacks.kt` | `apps/CustomIcons.kt` | 09-icon-packs.patch |
| 品牌 | `res/values/strings.xml`(app_name)、`res/mipmap-*` | — | 10-brand.patch |

星空布局（`ui/home/StarfieldHome.kt`）按需求**暂不挂**。


## 挂回状态（2026-11-08）

| 项 | 状态 |
|---|---|
| 宠物 | ✅ 已挂（提交 60f09db） |
| 每日壁纸收藏 | ✅ 已挂（提交 2318b72；手机页 ♥ 上游自带 UI） |
| 文件传输 | ✅ 已挂（提交 35346c6；/api/files/{upload,delete,open}） |
| 图标包 | ✅ 已挂（提交 35346c6；CustomIcons.load 兜底） |
| 清理后台 | ✅ 已挂（控制中心「清理后台」一行） |
| 视频壁纸引擎 | ⏭ 不挂：上游自带视频壁纸（ExoPlayer），我们的跨进程解码本来就默认关闭 |
| 翻页时钟 | ⏭ 不挂：上游自带屏保时钟 |
| 顶部动作栏 | ⏭ 不挂：上游控制中心已有个性化/传文件入口 |
| 二维码遮罩 | ⏭ 不挂：上游 PhoneServer.qr 直接出图，遮罩属可选美化 |
| 星空布局 | ⏭ 按需求不挂 |

## 追加（2026-11-08 21:20）

| 项 | 状态 |
|---|---|
| 右上角四个菜单 | ✅ 已挂：TopActions 加到 HomeScreen 右上角（个性化 / 传文件 / 清理 / 控制中心） |
| 翻页时钟 | ✅ 已挂：屏保「时钟」模式改用 FlipClockSaver（上游没有翻页样式） |

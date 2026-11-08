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

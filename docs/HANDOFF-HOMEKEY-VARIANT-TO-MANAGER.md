# 交接：主页键失效 / 变体显示 / 升级后守护重绑（给橙龙桌面工具）

> 给：`:manager`（app.orchard.manager）会话
> 日期：2026-11-09
> 背景：客户反馈「装 test12 后主页键不行」，重装一次后恢复
> 结论：**不是代码退化**，是升级后守护现场状态没重新绑定

---

## 一、事实与结论

```text
git 对比 test10 → test12：
  app/src/main/java/app/orchard/tv/guard/*        零改动
  app/src/main/java/app/orchard/tv/MainActivity.kt 零改动
  app/src/main/java/app/orchard/tv/system/*        零改动

客户现场：重装一次 → 主页键恢复正常

=> 守护逻辑没坏；是「升级后无障碍/服务绑定状态丢失」这类现场问题
```

---

## 二、请工具侧新增（优先做）

### 1. 装包/升级后自动回查并修复守护

```text
步骤（装完橙龙桌面之后立即执行）：
  1) adb shell settings get secure enabled_accessibility_services
  2) 检查是否包含 app.orchard.tv/app.orchard.tv.guard.HomeGuardService
  3) 不含 → 拼接写回（必须保留原有其他服务，不能覆盖）
     settings put secure enabled_accessibility_services "<原值>:app.orchard.tv/app.orchard.tv.guard.HomeGuardService"
     并确认 accessibility_enabled = 1
  4) 再读一次确认
  5) 失败时日志明确写：
     「✗ 守护未绑定：按 Home 会回原桌面，请重装或手动开启无障碍」
```

要点：

```text
· 只在「升级/重装橙龙桌面」之后做，不要每次连上都改系统设置
· 写回时原值可能为空，注意不要写成 ":xxx"（空的冒号会被系统当无效项）
· 写回后不要覆盖 com.tcl.walleve 之类的厂商服务
```

### 2. 变体一眼可辨（装错是本次另一大原因）

```text
橙龙桌面 1.4.1-test12 起，控制中心右上角显示：
  v1.4.1-test12 -G    ← guard 版（不声明 HOME，靠守护抢）
  v1.4.1-test12 -S    ← standard 版（声明 HOME，白名单固件装得上但抢不到）

工具侧建议：
  · 装包日志里也打印装的是哪个变体
  · 对白名单固件（如 Skyworth/FFalcon 这类）强制选 guard 包
```

### 3. 白名单固件不要再引导「设默认桌面」

```text
本机日志证据（雷鸟 x32a0 / Android 10）：
  SkyworthConfig: homewhitelist value: com.xiaopaitech.supportsdk,com.xiaopaitech.wallpaperlauncher
  PackageManager: block home apk: com.ts.launcher/com.homekey.standin.MainActivity
  PackageManager: allow home apk: com.xiaopaitech.wallpaperlauncher/…

=> 「主页替身」在这类固件上会被系统直接拦截，无法成为默认桌面
=> 不要再引导用户装替身或去系统「默认桌面」页
   系统「默认应用」页在这台固件上还会自己崩：
   com.android.permissioncontroller: NPE at ActionBar.setDisplayHomeAsUpEnabled
```

---

## 三、桌面侧这一轮已修（工具可依赖）

```text
1. 手机页传视频修通：
   路由同时接受 /api/videos/upload 与 /api/videos/send；
   multipart（FormData）会解析成临时文件再交给 ScreensaverVideos 校验
2. 方格图标改用应用自己的 launcher 图标（不再拿 banner 裁方）
3. 底板透明度三档：透 / 中 / 实（个性化 → 桌面 → 底板透明度）
4. 图片壁纸去掉原版纯色/渐变
5. 应用名：第一排在磁贴内左上角，其余排在磁贴下方
6. 中文屏保类型显示「系统」
7. 个性化：去掉重复副标题，二级页 BACK 回主面板
8. 星空布局资源与组件已删除（不再占包体）
```

---

## 四、仍然存在的现场问题（工具侧需在日志里体现）

| 现象 | 判断办法 | 处理 |
|---|---|---|
| 按 Home 回原桌面 | 无障碍列表是否含 HomeGuardService | 按第二节第 1 条自动修复 |
| 按 Home 没反应 | `dumpsys accessibility | grep app.orchard.tv` 看服务是否在跑 | 重装或重启服务 |
| 装的是 -S | 控制中心版本号看 `-S` | 换 guard 包 |
| 默认桌面页闪退 | crash 缓冲区 `com.android.permissioncontroller` | 这台固件本来就不支持，别引导 |

---

## 五、版本与包

```text
最近打包：1.4.1-test12（standard / guard，md5 见网盘）
包里包含：上面第三节全部
未打包：星空资源删除（199293d）等最后几处
包体积：测试包关 R8 → 约 12 MB；正式版（不带 -test）自动开 R8 → 约 4.9 MB
```

---

## 六、需要工具侧回的

```text
1. 升级后自动修复守护这一条，是否已实现？日志会怎么显示？
2. 白名单固件的机型判断（Skyworth/FFalcon/TCL x32a0 之类）你们怎么识别？
3. 装包日志里是否会打印变体（-G / -S）？
```

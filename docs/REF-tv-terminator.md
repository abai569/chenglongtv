# 参考：tv-terminator 里能直接用到我们工具的清单

> 来源：[fandejin/tv-terminator](https://github.com/fandejin/tv-terminator)（MIT，真机验证过的小米电视改造记录）
> 整理：橙龙桌面工具（`:manager`）
> 用途：去广告包清单、Home 键替身设置方法、代理设置命令
> 注意：以下命令是**小米电视**的，别直接套到 TCL / 雷鸟上；我们工具里要按品牌区分。

---

## 一、小米去广告 / 系统精简包清单

原文命令（逐条停用，出问题 `pm enable` 回滚）：

```bash
adb shell pm disable-user --user 0 com.xiaomi.mitv.tvpush.tvpushservice
adb shell pm disable-user --user 0 com.xiaomi.mitv.health
adb shell pm disable-user --user 0 com.miui.hybrid.tv
adb shell pm disable-user --user 0 com.mitv.tvhome
adb shell pm disable-user --user 0 com.xiaomi.tvqs
adb shell pm disable-user --user 0 com.miui.tv.analytics
adb shell pm disable-user --user 0 com.mitv.cloudcontrol
adb shell pm disable-user --user 0 com.xiaomi.mitv.shop
```

| 包名 | 作用 | 我们工具该怎么归类 |
|---|---|---|
| `com.xiaomi.mitv.tvpush.tvpushservice` | 推送 / 广告推送 | **A 层（默认勾选）** |
| `com.miui.hybrid.tv` | 广告混合内容 | **A 层** |
| `com.xiaomi.tvqs` | 快捷服务（带推广位） | B 层 |
| `com.miui.tv.analytics` | 数据统计上报 | B 层 |
| `com.mitv.cloudcontrol` | 云端控制 | B 层 |
| `com.xiaomi.mitv.shop` | 小米商城 | B 层 |
| `com.xiaomi.mitv.health` | 健康监测 | B 层 |
| `com.mitv.tvhome` | **小米广告桌面本体** | **永不入选**（声明 HOME，停用会白屏） |

原文的风险提示和我们现有规则一致：**`com.mitv.tvhome` 是原桌面，停用前必须先确认新桌面已是默认桌面，否则白屏**。我们的 `adSkipReason` 已经会跳过 `homes` 里的包。

---

## 二、Home 键零闪烁（主页替身）的设置方法

原文（CleanYourTV 场景）：

```bash
adb install -r CleanyourTV.apk
adb shell cmd package set-home-activity --user 0 com.ts.launcher/com.gathin.tvhome.MainActivity
```

替换成我们的场景：

```bash
# 1) 装替身（我们内置的：com.ts.launcher，跳 app.orchard.tv/.MainActivity）
adb install -r homekey-standin.apk
# 2) 设成默认桌面（Android 8+ 有这条命令）
adb shell cmd package set-home-activity --user 0 com.ts.launcher/com.homekey.standin.MainActivity
# 3) 验证
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

要点：
- Android 5/6 没有 `set-home-activity`，只能弹系统「主屏幕」页让用户选；
- **白名单固件（雷鸟 x32a0 / Skyworth 系）会直接 block 掉替身**：`PackageManager: block home apk: com.ts.launcher/...`，这类机器只能走守护模式。

---

## 三、无障碍合并写法（正好印证我们的 bug）

原文：

```bash
adb shell settings get secure enabled_accessibility_services
adb shell settings put secure enabled_accessibility_services "原有服务:com.ts.launcher/com.gathin.tvhome.HomeKeyService"
adb shell settings put secure accessibility_enabled 1
```

注意它的写法是「原有服务 + 冒号 + 新服务」。**原值为空时这样拼会写出 `:新服务`**，正是我们这轮修掉的问题（空列表要 `settings delete`，非空要过滤空段后再 join）。

---

## 四、让电视走电脑代理（给 YouTube / 国外应用用）

```bash
adb shell settings put global http_proxy <电脑局域网IP>:7897   # 设置
adb shell settings get global http_proxy                      # 查看
adb shell settings put global http_proxy :0                   # 取消
```

要点：IP 填**电脑的局域网 IP**（不是 WSL/虚拟网卡）；电脑关机电视就上不了网（国内 App 不受影响）。

我们工具里**暂不采纳**这条：普通用户没有 clash，填错会整个网络不通。要加也得做成「高级选项」并带一键还原。

---

## 五、可直接采纳的三条

1. **小米去广告包清单**（上表）并进我们的 `AD_PACKAGE_LIST_A/B`，A 层两个、B 层五个，`com.mitv.tvhome` 靠现有 `homes` 规则跳过；
2. **替身设置走 `cmd package set-home-activity --user 0 com.ts.launcher/<activity>`**（Android 8+），我们 `restoreHome()` 已经是这条，确认 activity 名是 `com.homekey.standin.MainActivity`；
3. **无障碍合并的空值处理**（已修）。

---

## 六、另存：换包名的替身备件

按上游 `build.sh` 用我们的证书重新编译了一个换包名的替身，备着（不改默认行为）：

```text
I:\ucpanshare\主页替身-com.orchard.homekey-1.0.apk
包名   com.orchard.homekey
版本   1.0（versionCode 100）
标签   主页替身
跳转   app.orchard.tv/app.orchard.tv.MainActivity
签名   CN=AerialTV（与内置替身同一把钥匙）
大小   8,591 字节
md5    4331a43e2ff985aabd499a8d34dd5d1b
DOMAIN android.intent.category.HOME（仍是标准桌面应用）
```

用途：遇到「ROM 只认特定包名 / 忽略默认桌面设置」（小米早期机型）时，可以换这个包名再试一次。**白名单固件（雷鸟 x32a0 那种）换包名也没用**，名单是写死的。

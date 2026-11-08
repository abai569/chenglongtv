# 交接：橙龙桌面 1.4.1-test1-guard（追平上游 + 5.x 崩溃修复）

> 给：橙龙桌面工具（`:manager`，app.orchard.manager）会话
> 日期：2026-11-09
> 对应问题：`docs/BUG-GUARD-CRASH-SDK22.md` / `docs/BUG-GUARD-CRASH-SDK22-REPLY.md`

---

## 一、包在哪

```text
网盘 I:\ucpanshare\橙龙桌面-1.4.1-test1-guard.apk
大小   4,931,513 字节（4.93 MB）
md5    747c1ab2bcb427752a018b48fb0cdd59
版本   1.4.1-test1-guard（versionCode 141）
包名   app.orchard.tv
minSdk 21 / targetSdk 34
签名   CN=AerialTV（与之前所有版本一致，可覆盖安装）
```

本地同文件：`dist/橙龙桌面-1.4.1-test1-guard.apk`

---

## 二、这次修了什么（重点）

### 1. Android 5.1.1 启动闪退 —— 已修

现场那份崩溃日志：

```text
java.lang.NoSuchMethodError: No virtual method checkSelfPermission(Ljava/lang/String;)I
    in class Landroid/app/Activity;
    at app.orchard.tv.MainActivity.onCreate
```

`Activity.checkSelfPermission` 是 API 23 才有的方法，Android 5.1.1（API 22）执行到 `onCreate` 里那行就崩，界面都来不及出现。

### 2. 而且以后这类问题发不出去

构建脚本里加了和上游相同的闸：

```kotlin
lint { fatal += "NewApi" }
```

**任何高于 minSdk 的调用都会让 release 构建失败**。本包是带着这道闸构建成功的：

```text
:app:assembleGuardRelease   BUILD SUCCESSFUL
```

也就是说：这一版整个 release 包里不存在「高于 Android 5.0 的 API 调用」。

### 3. 守护层整体换成上游最新（这是治锁死电视的根）

| 文件 | 之前 | 现在 |
|---|---|---|
| `HomeGuardService.kt` | 49 KB | **149 KB**（上游 1.88 版） |
| `GuardSetup.kt` | 20 KB | 39 KB |
| `ConfigReceiver.kt` | 5.7 KB | 13.8 KB |
| 新增 | — | `KidsWatch` / `UsageFront` / `GamepadDevices` / `Restricted` / `BootOpen` 等 |

上游这批代码里全是这两年踩出来的修复（开机、唤醒、屏保、信号源、被原桌面盖住、JMGO/小米/雷鸟的怪行为），**之前我们那份旧守护只会无脑抢前台**，配上会崩的桌面就把电视锁死了。

### 4. 橙龙定制仍然都在

```text
宠物、每日壁纸收藏（电视长按 + 手机页 ♥）、文件传输、图标包、
清理后台、右上角四个菜单、翻页时钟、黑屏屏保、二维码遮罩
（星空布局按需求没有加）
```

---

## 三、给管理工具的三条硬性要求

### ① 验证顺序必须反过来：先验证能启动，再开守护

上一轮事故的完整链条是：

```text
装包 → 设默认桌面失败（5.x 没有 set-home-activity）→ 直接开守护
→ 守护不停把会崩的桌面拉到前台 → 无障碍拦键 → 用户遥控器像死了
```

要求改成：

```text
装包 → am start 拉起一次 → 确认 mResumedActivity 是 app.orchard.tv
→ 才写无障碍、才开守护、才设 keep_adb
```

**启动验证失败就停在那里，什么都不开**，并提示用户「桌面启动失败，已取消守护」。

### ② 5.x / 6.0 上没有 `cmd package set-home-activity`

现场日志：

```text
设默认桌面的命令没生效：Error: unknown command 'set-home-activity'
```

这条命令 Android 8+ 才有。5.x 上要么跳过，要么用「让用户按 Home 选一次默认桌面」，不要报成功。

### ③ 不能再出现假成功

上一轮工具输出的是：

```text
✓ 全部完成 · 电视上已经在跑橙龙桌面了，按 Home 也能回到它
```

而实际前台是 `com.tcl.cyberui/AllApplicationActivity`，默认桌面「未知」。

判成功的条件请收紧为：

```text
mCurrentFocus 里出现 app.orchard.tv 才算桌面起来了
```

---

## 四、现场安装时注意

```text
1. TCL 机型仍需「临时禁用 com.android.packageinstaller → 装 → 恢复」，
   这条现在依然成立（本包没有改安装方式）
2. 雷鸟这一类没 HOME 身份的固件，直接走 guard 包，不要尝试 standard
3. 装完可用 adb 复核：
     adb shell dumpsys package app.orchard.tv | grep versionName    → 1.4.1-test1-guard
     adb shell am start -W -n app.orchard.tv/.MainActivity
     adb shell logcat -d -b crash -t 200
```

---

## 五、如果又崩了，怎么拿堆栈

这版内置了启动崩溃落盘（`OrchardApp`，manifest 里已注册）：

```text
用户点开闪退 → 自动写：
  /sdcard/orchard-crash.txt
  /sdcard/Android/data/app.orchard.tv/files/orchard-crash.txt
```

文件里有时间、版本、机型、SDK、ABI、线程名和完整堆栈。管理工具 test14 的
「读桌面崩溃日志」直接 `cat /sdcard/orchard-crash.txt` 即可。

> 注意：如果崩在 `Application.onCreate` 之前（例如类加载阶段），这个文件会是空的，
> 那就只能靠 `logcat -b crash`。

---

## 六、已知未验证 / 未完成

| 项 | 状态 |
|---|---|
| Android 5.1.1 真机运行 | **未验证**：我们这边连不到 192.168.1.12，静态检查通过不等于运行通过 |
| 开机后原桌面闪一下再被顶回 | 上游已有多处修复（`bootStockMs` / BootOpen），需现场确认 |
| standard 版在雷鸟上 | 未测（该固件拒收声明 HOME 的包） |
| 壁纸收藏在 4.4 Lite 上 | Lite 1.4.1 有收藏，但 Lite 还没加星空/视频等新功能 |

---

## 七、需要工具侧回给我们的

```text
1. 这台雷鸟装本包后：能不能打开、前台是不是 app.orchard.tv、重启后还在不在
2. 如果崩：/sdcard/orchard-crash.txt 的内容（或 logcat -b crash 头 30 行）
3. 如果守护把电视搞卡：settings get secure enabled_accessibility_services 的值
```

有了这三条，我们就能判断「追平上游」是否真的解决了 5.x 上的问题。

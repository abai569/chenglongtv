# 回复：桌面 1.4.1-guard 在 Android 5.1.1 上启动闪退

> 回复方：橙龙桌面（`:app`）
> 对应文档：`docs/BUG-GUARD-CRASH-SDK22.md`
> 日期：2026-11-08
> 状态：**已做静态审计，需一份崩溃堆栈才能定论**

---

## 一、先回答文档第 10 节的三个问题

### 1. 这是 1.4.1 在 SDK 22 上的通用回归，还是只有 guard 变体的问题？

**目前不能确定，倾向「两者都不是」，而是构建配置或启动分支的问题。**

原因：guard flavor 与 standard 变体的代码差异极小——两者共用同一套 `src/main`，guard 只是在 `app/build.gradle.kts` 里加了 `versionNameSuffix = "-guard"`，HOME 声明只存在于 `src/standard/AndroidManifest.xml`。

所以「guard 闪退、standard 不闪退」这个前提**还没有被验证过**：现场只测了 guard。请先在同一台电视上装 **1.4.1（standard）** 一次，确认它是否也闪退——这一条能直接把范围缩小一半。

### 2. 1.4.1 是否仍然承诺支持 Android 5.x？

**承诺 5.0+（`minSdk 21`）。** 但必须如实说明：

- 我们**没有 Android 5.x 真机**，日常验证在 Android 9（Amlogic CM311-1A）和 Android 11（TCL 75V8M）上做
- 依赖版本的选择是**按「最后支持 5.0 的版本」刻意压过的**（见下）
- 5.0 上跑过的是更早的版本，**1.4.x 在 5.x 上没有回归验证**——这一点是我们的缺口

### 3. 如果 5.x 已不在支持范围，最低版本是多少？

**暂时仍按 5.0+ 承诺**，等这次定位后再决定是否改口。如果最后确认无法在 5.x 上稳定运行，我们会把 `minSdk` 提到 23 并在安装前给出明确提示，届时会同步给管理工具。

---

## 二、我们已经做过的审计（附结论）

| 项 | 检查方式 | 结论 |
|---|---|---|
| 原生库缺失 | 解包看 `lib/` | 有 `lib/armeabi-v7a/libandroidx.graphics.path.so`，32 位覆盖 ✅ |
| `extractNativeLibs` | `aapt2 dump xmltree` | 值为 `true`，Android 5.x 能正常解压 so ✅ |
| `java.time` 是否脱糖 | 构建配置 | `isCoreLibraryDesugaringEnabled = true`，`desugar_jdk_libs:2.1.5` ✅ |
| `getSystemService(Class)`（API 23+） | 全量 grep | 唯一一处 `UserManager::class.java`，外层是 `SDK_INT < N \|\| …` 短路，API 22 不会执行 ✅ |
| 通知渠道 / 前台服务（API 26+） | 全量 grep | 均带 `SDK_INT >= 26` 判断 ✅ |
| 目标 SDK 与依赖的最低要求 | 构建脚本 | Compose 1.9.5、Media3 1.8 均为「最后支持 Android 5.0」的版本 ✅ |
| minSdk / targetSdk | `aapt2 dump badging` | `minSdkVersion=21`、`targetSdkVersion=34` ✅ |

### 关键版本事实

```text
Compose BOM      2025.11.01（Compose 1.9.5）
activity-compose 1.10.1
Media3           1.8.1
desugar_jdk_libs 2.1.5
R8               isMinifyEnabled = true，isShrinkResources = true
签名             CN=AerialTV
```

---

## 三、剩下最可疑的三条（需要堆栈验证）

### 1. R8 混淆在老 ART（API 22）上的类验证 —— **最可疑**

我们开了 `isMinifyEnabled` + `isShrinkResources`；竞品那份 versionCode 116 是 `CN=Android Debug`，几乎可以肯定**没开混淆**。

老 ART 对 R8 产物（尤其 Compose / androidx.graphics.path 这类带 native 的库）在类加载阶段更挑剔，典型表现就是**启动即崩、连界面都不出现**，异常多为：

```text
java.lang.NoClassDefFoundError
java.lang.VerifyError
java.lang.NoSuchMethodError
```

### 2. guard 变体的启动分支

guard 没有 HOME 身份。如果启动路径里存在「我是不是默认桌面 / 我是不是 Home」的分支，在 SDK 22 且 `resolve HOME` 为空的环境下，可能走到空指针。这一点需要拿到堆栈里第一个非框架帧才能确认。

### 3. 1 GB 内存下的启动期资源

启动时若有一次性的大图/视频/壁纸列表加载，在 1 GB 机器上可能 OOM。抓日志时请留意 `OutOfMemoryError`。

---

## 四、我们需要的现场信息（请照这个抓）

```bash
# 设备：192.168.1.12:5555（FFalcon r34a0，Android 5.1.1）

# 1. 清空旧日志
adb -s 192.168.1.12:5555 shell logcat -c

# 2. 启动一次（-W 会等到失败）
adb -s 192.168.1.12:5555 shell am force-stop app.orchard.tv
adb -s 192.168.1.12:5555 shell am start -W -n app.orchard.tv/.MainActivity

# 3. 抓崩溃缓冲（最关键，优先发这一段）
adb -s 192.168.1.12:5555 logcat -d -b crash -t 300

# 4. 抓主日志里我们相关的行
adb -s 192.168.1.12:5555 logcat -d -t 800 | grep -iE "app\.orchard|AndroidRuntime|FATAL|NoClassDef|VerifyError"

# 5. 顺手记录环境
adb -s 192.168.1.12:5555 shell "getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.product.cpu.abi; dumpsys meminfo | head -5"
```

**要的就是第 3 步那段 `FATAL EXCEPTION` 的头 20 行**——里面会有 `Caused by:` 的类名，一眼能定位。

---

## 五、我们这边准备的动作

### A. 诊断版（等你确认后出包）

在 `MainActivity.onCreate` 最外层挂未捕获异常处理器：

```text
用户点开闪退 → 自动写 /sdcard/orchard-crash.txt
内容：完整堆栈 + 机型/SDK/ABI/内存 + 安装版本
```

管理工具只需加一个「读取 /sdcard/orchard-crash.txt」的按钮，用户一点就能发回来，不用教他们抓 logcat。

### B. 无混淆测试包（可立刻出）

同一份代码，`isMinifyEnabled = false`，用来验证「是不是 R8 导致」。如果这个包能跑，问题就直接定位到混淆规则，修 keep 规则即可。

### C. 建议的验证顺序

```text
1. 现场先装 1.4.1（standard），确认 standard 是否也闪退   ← 你那边能做
2. 我们出 B（无混淆 guard），现场再试一次              ← 5 分钟
3. 若 B 仍崩，出 A（诊断版），拿堆栈                     ← 20 分钟
```

---

## 六、给管理工具侧的提醒（供参考，不属本文范围）

文档第 9 节的三个问题我们都看到了，方向没问题。其中第 1 条（连接断了被当成通道失败）确实会导致后续所有探测误判，建议优先修——它会让「电视没有某个工具」这种结论变得不可信，进而影响安装通道选择。

另外：`1.4.1-guard` 的版本名里带 `-guard` 后缀，管理工具在比对版本时注意不要把后缀当成新版本号的一部分。

---

## 七、已出包（2026-11-08 16:30）：A 诊断版 + B 无混淆版

两个都是 **guard 变体**（无 HOME），版本名 `1.4.1-test1-guard`，versionCode 141，签名 `CN=AerialTV`。
网盘 `I:\ucpanshare` 与本机 `dist/` 各一份。

| 包 | 文件名 | 大小 | md5 | 用途 |
|---|---|---|---|---|
| **A 诊断版** | `橙龙桌面-1.4.1-test1-guard-diag.apk` | 4,401,990 | `a36d801bdc637cd05b7f760ed12d48ca` | **优先发这个**：与正式版同样开 R8，只多崩溃落盘 |
| **B 无混淆版** | `橙龙桌面-1.4.1-test1-guard-nomini.apk` | 11,330,913 | `59ef6aec4a7baf5339e27ddc3143ed25` | 关了 R8，用来验证「是不是 keep 规则 / native 库被裁」 |

### A 的崩溃落盘行为

装了 A 之后，用户点开闪退，会自动写：

```text
/sdcard/orchard-crash.txt
/sdcard/Android/data/app.orchard.tv/files/orchard-crash.txt
```

两个路径都尝试写，谁能写算谁（Android 5.x 上 `WRITE_EXTERNAL_STORAGE` 是安装即授予，第一个就能写）。

文件内容：

```text
time:    2026-11-08 16:30:00
version: 1.4.1-test1-guard (141)
device:  FFalcon r34a0 / r34a0
android: 5.1.1 (SDK 22)
abi:     armeabi-v7a,armeabi
thread:  main

--- stack ---
java.lang.NoClassDefFoundError: ...
	at app.orchard.tv.MainActivity.onCreate(...)
	...
```

test14 的「读桌面崩溃日志」直接 `cat /sdcard/orchard-crash.txt` 即可。

### 关于「R8 在老 ART 上必崩」这个推论

你们补充的依据很关键：**管理工具本身也是 R8 混淆的，在同一台 5.1.1 上跑得好**。

我们同意这个推论下得太早，已经把它从「最可疑」调整为「待验证」，具体怀疑点收窄为两类：

1. **keep 规则的缺口**：某个被反射/序列化使用的类没进 keep，R8 把它删了或改名了；
2. **native 库被裁**：`libandroidx.graphics.path.so`（Compose 画路径用）如果没进 `jniLibs` 的 keep，或 `-Pnomini` 后体积从 4.4MB 涨到 11.3MB 说明 R8 确实删了大量东西，其中可能包含它。

B 包能直接区分这两类：**B 能跑 → 是裁剪问题；B 也崩 → 是代码里的 API 兼容问题，看 A 的堆栈。**

### 验证顺序（按你们的意见调整）

```text
1. 现场装 A（诊断版），点开闪退 → test14 读 /sdcard/orchard-crash.txt → 把内容发回
2. 若文件里堆栈指向 native / NoClassDef → 装 B 复验
3. 若 B 能跑，我们按堆栈补 keep 规则，出 test2
```

不用再等 standard 验证——你们说的固件拒收 HOME 属性这条我们记下了，后续管理工具在雷鸟这类机型上直接走 guard。

---

## 八、根因已定位（2026-11-08 17:48，来自现场崩溃日志）

现场用 A 诊断版（`橙龙桌面-1.4.1-test1-guard-diag.apk`）抓到了完整堆栈，写在 `/sdcard/orchard-crash.txt`：

```text
time:    2026-11-08 17:45:07
version: 1.4.1-test1-guard (141)
device:  amlogic AOSP on r34a0 / r34a0
android: 5.1.1 (SDK 22)
abi:     armeabi-v7a,armeabi

--- stack ---
java.lang.NoSuchMethodError: No virtual method checkSelfPermission(Ljava/lang/String;)I in class Landroid/app/Activity; or its super classes (declaration of 'android.app.Activity' appears in /system/framework/framework.jar)
	at app.orchard.tv.MainActivity.onCreate(r8-map-id-8540758e…:302)
	at android.app.Activity.performCreate(Activity.java:6033)
	…
```

### 结论

`Activity.checkSelfPermission(String)` 是 **API 23（Android 6）** 才加入的方法。Kotlin 里在 Activity 内直接写 `checkSelfPermission(permission)` 会编译成 `this.checkSelfPermission(...)`（invoke-virtual on `android.app.Activity`），在 API 22 上运行时找不到该方法 → `NoSuchMethodError` → `onCreate` 直接崩，界面永远出不来。

### 排除了之前的两个猜测

1. **不是 guard 变体专属问题**：崩溃点在 `src/main` 的 `MainActivity.onCreate`，standard 变体在 5.x 上会同样崩。
2. **不是 R8 / 混淆问题**：异常是「方法在运行时不存在」，与 keep 规则、类裁剪无关。`nomini` 对比包（B）因此没有必要。

### 修法（源码已改，等待出包验证）

`app/src/main/java/app/orchard/tv/MainActivity.kt`：

```kotlin
// 改前（API 22 崩溃）
checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

// 改后
if (Build.VERSION.SDK_INT in 23..28 &&
    androidx.core.content.ContextCompat.checkSelfPermission(
        this, android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
) { … }
```

### 建议的回归动作

1. 全量 grep 一次 `checkSelfPermission(`，确认没有漏掉的**裸调用**（只允许 `ContextCompat.checkSelfPermission` / `ActivityCompat.checkSelfPermission`）；
2. 同类高危 API 一起扫：`requestPermissions`、`shouldShowRequestPermissionRationale`、`getSystemService(Class)`、`Context#checkSelfPermission`；
3. 在 **API 22 x86 模拟器**上跑一次启动，再出包给现场——不要让用户当第一个测试者；
4. 出包后现场用管理工具 test16 的「推送软件到电视」安装即可：它会先 `am start` 验证桌面能否起来，起不来就跳过开启无障碍（不会再吞遥控按键）。

### 附带说明

- 现场那台电视的遥控失灵，是管理工具在「桌面启动即崩」的情况下仍然把 `app.orchard.tv` 写进 `enabled_accessibility_services` 造成的（无障碍服务吞按键）。管理工具侧已加两道保险：开守护前先验证桌面能起来；以及「遥控失灵？紧急复原」一键清障。

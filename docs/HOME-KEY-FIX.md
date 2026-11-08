# Home 键闪烁修复（替身方案）· 计划

> 状态：**只写计划，未开始实现**。
> 本文档记录方案、决策与实施阶段，等开始做的时候照这个执行。

---

## 一、问题

部分电视（小米是典型，其它 ROM 也可能）**忽略标准的「默认桌面」设置**：

```text
把橙龙桌面设为默认桌面
按 Home
  → 系统仍然先拉起原厂桌面
  → 橙龙桌面的无障碍守护服务（HomeGuardService）发现后切回来
  → 每次按 Home 都会闪一下原厂桌面
```

- 我们的 TCL、CM311 盒子**不受影响**（诊断显示 `Resolves to app.orchard.tv (Default)`）。
- 所以这个问题只能靠用户反馈收集，无法在自己设备上复现。

## 二、原理：为什么需要「第二个 App」

系统虽然不听默认桌面设置，但它**按包名决定认不认一个桌面**。

替身（stand-in）思路：

```text
按 Home
  → 系统把 HOME 交给替身（替身包名被系统认可）
      → 替身 onCreate 里立刻 startActivity(橙龙桌面 MainActivity)
      → 替身 finish()
  → 替身使用 Theme.NoDisplay，不渲染任何像素，中间没有原厂桌面那一帧
```

关键结论：**替身必须是独立 APK、独立包名**。把这段逻辑放进 `app.orchard.tv` 无效——
我们的包名正是系统不认的那个（参考：同一段代码换包名，系统态度完全不同）。

## 三、交付物

```text
① 橙龙桌面-<版本>.apk      主程序，新增「Home 键闪烁修复」面板
② 橙龙桌面-替身.apk        2KB 小 App，无界面，不出现在应用列表
```

- 两个 APK 都放到 UC 网盘 / 夸克网盘发布。
- 只有需要修的用户才会用到替身，普通用户无感。

### 3.1 适用范围：**Android 5.0（API 21）及以上**

| 项 | 值 | 说明 |
|---|---|---|
| 主程序 minSdk | **21（Android 5.0）** | `app/build.gradle.kts`，Compose 1.9.5 是最后支持 5.0 的版本 |
| 替身 minSdk | 21（与主程序一致） | 替身只需要 `startActivity`，技术上可到 19，但主程序装不上就没意义 |
| 老 Lite 版 | minSdk 14（Android 4.0） | `backup/橙龙桌面-Lite-1.0.apk`，给 4.4 老机用 |

**Android 4.4（API 19）的老款小米电视装不上主程序**（`INSTALL_FAILED_OLDER_SDK`），
因此 Home 键修复也只对 5.0+ 有意义。4.4 设备的建议：

```text
装 Lite 版，或换盒子/电视；不要在 4.4 上宣传替身方案。
```

**Android 12+ 的一个坑（写代码时必须注意）**：
`Theme.NoDisplay` 的 Activity 如果 `onCreate` 里没有立刻 `finish()`，系统会抛
`IllegalStateException: did not call finish() prior to onResume() completing`。
替身的写法必须是：

```java
@Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    try {
        startActivity(new Intent().setComponent(new ComponentName(TARGET_PKG, TARGET_ACTIVITY)));
    } finally {
        finish();   // 必须立刻 finish
    }
}
```

## 四、已定的决策

| 项 | 决定 |
|---|---|
| 替身与主 App 发布方式 | **一起发布**（同批次放 UC / 夸克） |
| 替身默认包名 | **`com.ts.launcher`**（他机实测被系统认） |
| 面板入口位置 | **设置 → 高级 → Home 键闪烁修复** |
| 诊断信息 | 提供**一键复制**，方便收集 |
| 收集策略 | 按机型逐步积累「可用包名」候选表 |

## 五、用户流程（电视端）

### 1. 正常设备不打扰

检测结果为「正常」时不显示入口（例如 TCL、CM311）。

### 2. 有问题的设备出现入口

```text
设置 → 高级 → Home 键闪烁修复
```

### 3. 面板结构（示意）

```text
┌─────────────────────────────────────────────┐
│ Home 键闪烁修复                              │
├─────────────────────────────────────────────┤
│ 检测结果：这台电视忽略了默认桌面设置          │
│ 按 Home 时中间会闪一下原厂桌面                │
├─────────────────────────────────────────────┤
│ 修复分三步：                                 │
│                                             │
│ ① 安装替身                     [ 安装 ]     │
│    2 KB，装完不出现在应用列表                 │
│                                             │
│ ② 在手机或电脑执行一条命令（扫二维码）         │
│    ┌──────────┐   adb shell cmd package \   │
│    │  二维码   │   set-home-activity \      │
│    └──────────┘   --user 0 com.ts.launcher\ │
│                   com.homekey.standin\      │
│                   .MainActivity             │
│                                             │
│ ③ 回来验证                     [ 验证 ]     │
│    结果：未生效                              │
└─────────────────────────────────────────────┘
```

### 4. 修好之后

```text
按 Home 不再闪 → 面板显示「已修复 ✓」，入口隐藏
```

## 六、检测逻辑（三层）

| 层 | 手段 | 作用 |
|---|---|---|
| 1 | `PackageManager.resolveActivity(MAIN + HOME)` 与当前桌面包名比较 | 判断默认桌面是否被忽略 |
| 2 | `HomeGuardService` 记录「按 Home 后前台包名」 | 确认是否真的闪了原厂桌面 |
| 3 | 读原厂桌面包名（如 `com.mitv.tvhome`） | 判断能否停用、以及回退路径 |

规则：**第 1、2 层都命中才显示入口**，避免打扰正常设备。

## 七、替身的设计要求

| 项 | 要求 |
|---|---|
| 体积 | ≤ 3 KB |
| 界面 | 无（`@android:style/Theme.NoDisplay`） |
| 应用列表 | **不显示**（只声明 `MAIN + HOME`，不声明 `LAUNCHER`） |
| 目标 | 写死为 `app.orchard.tv/app.orchard.tv.MainActivity` |
| 失败保护 | 目标不存在时，回退到系统默认桌面，避免黑屏 |
| 组件名 | 构建脚本按 `--activity` 自动生成对应 Java 类，避免 `ClassNotFoundException` 无限重启 |
| 签名 | 与主 App **同一签名**，便于管理 |

## 八、包名收集机制（“慢慢收集”）

```text
① 默认使用 com.ts.launcher
② 面板提供「换一个包名试试」：下拉列出已知候选
③ 都不行时，用户点「复制诊断信息」发给开发者
④ 每遇到一台新机型，把验证通过的包名补进候选表
```

诊断信息内容：

```text
机型 / 品牌 / ROM 版本 / Android 版本
原厂桌面包名
当前 HOME 解析结果
替身是否已安装、当前用的包名
逐个候选包名的测试结果
```

**不做自动网络上报**，必须用户主动复制发送。

## 九、风险与兜底

| 风险 | 兜底 |
|---|---|
| 替身包名选错 → 按 Home 黑屏 | 面板提供「一键恢复原厂桌面」；文档给出 adb 回退命令 |
| 替身组件名与类不一致 → 桌面无限崩溃重启 | 构建脚本自动生成类名；安装前校验；文档给 `logcat | grep ClassNotFoundException` 自检 |
| 停用原厂桌面后想恢复 | 面板提供恢复按钮 + adb 命令 |
| 用户忘记装过替身 | 面板可显示替身状态、可卸载 |
| 系统更新后包名白名单变化 | 用户可换包名重试；诊断信息帮助更新候选表 |

### 回退命令（写进文档）

```bash
# 1. 恢复原厂桌面
adb shell pm enable com.mitv.tvhome
adb shell cmd package set-home-activity --user 0 \
  com.mitv.tvhome/com.mitv.tvhome.MainActivityUserMode

# 2. 卸载替身
adb shell pm uninstall --user 0 com.ts.launcher
```

## 十、实施阶段

| 阶段 | 内容 | 可独立完成 | 需要真机 |
|---|---|---|---|
| P1 | 新增 `standin` 模块，构建出替身 APK，本地签名 | ✅ | — |
| P2 | 主 App 检测逻辑（resolve + 无障碍记录） | ✅ | 只能在正常设备上验证「不显示入口」 |
| P3 | 面板 UI：三步引导、二维码、验证、恢复按钮 | ✅ | 同上 |
| P4 | 候选包名实验 + 诊断信息一键复制 | ✅ | 同上 |
| P5 | 真机验证（需要一台会闪的设备） | ❌ | 需要用户提供 |

## 十一、验收标准

- [ ] 正常设备（TCL / CM311）**看不到**该入口
- [ ] 有问题设备能看到入口，三步流程可走通
- [ ] 装替身后按 Home **不再出现原厂桌面帧**（连拍 3 帧验证）
- [ ] 面板「验证」能正确显示已修复 / 未生效
- [ ] 一键恢复原厂桌面可用
- [ ] 替身不出现在应用列表
- [ ] 替身目标缺失时回退到系统桌面，不黑屏

## 十二、待确认 / 未定

- [ ] 入口是否还需要「停止原厂桌面」的选项（谨慎：不可逆风险，默认不提供）
- [ ] 替身在子目录还是与主包同名风格（如 `橙龙桌面-替身.apk`）——暂定后者
- [ ] 是否需要把替身的包名做成可在面板里直接测试（逐个试，实时看结果）

## 十三、参考

- 参考实现：`https://github.com/fandejin/homekey-standin`（思路与包名经验来自该项目）
- 我们现有机制：`app.orchard.tv.guard.HomeGuardService`（无障碍守护，会闪一下，作为兜底保留）

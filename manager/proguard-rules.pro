# 橙龙桌面工具 · R8 规则
#
# 目标：把没有用到的 Compose/AndroidX 代码剪掉，dex 从 20MB 压到几 MB。
# 注意：本文件只影响 release 构建；改了这里必须真机跑一遍全部功能再发。

# 保留行号，用户发崩溃日志时还能定位到源码行
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 配对取 TLS exporter 时是用反射去拿系统里的 Conscrypt（运行时才加载的平台类），
# 它在 android.jar 里没有实现类，R8 会报"找不到"，这里显式放过。
-dontwarn com.android.org.conscrypt.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.apache.harmony.**

# Compose 用 R8 需要保留的部分（官方 consumer 规则已覆盖大部分，这里兜一层）
-keep class androidx.compose.runtime.** { *; }
-dontwarn androidx.compose.**

# 我们自己的入口由 Manifest 引用，R8 会保留；这里确保反射/序列化相关的字段名不被改名
-keepclassmembers class app.orchard.manager.** {
    <fields>;
}

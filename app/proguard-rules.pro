# LSPosed 按 assets/xposed_init 里的全名反射加载入口类，名字必须保留。
-keep class com.hoverbar.app.** { *; }

# 玻璃层是在独立类加载器里按名字反射加载的（IsoDock），R8 必须原样保留整个 iso 包；
-keep class com.hoverbar.app.iso.** { *; }

# Xposed API 由 LSPosed 运行时提供，不打进包里。
-keep class de.robv.android.xposed.** { *; }
-dontwarn de.robv.android.xposed.**

# RecyclerView 只在编译期取个类型，运行期用微信进程里那一份（compileOnly），
# 所以 R8 会看到"引用但没有实现"，告诉它这是故意的。
-dontwarn androidx.recyclerview.**
-dontwarn androidx.annotation.**

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# 只做收缩，不做优化和重命名：避免 Compose/LSPosed 任何按名字走的路径被改坏。
# 2026-12-18 真机日志凌晨段 QQ/YouTube 出现 VerifyError，Verifier 拒绝
# QqHostIcons/YoutubeDockIcons（寄存器类型 Canvas vs Float），Dock 已挂上且玻璃
# 已绘制、同步导航状态时才失败；源码 21 家图标方法签名/方法体一致，判断为
# R8 优化改写寄存器所致。关优化只收缩，keep 规则不变。
-dontoptimize
-dontobfuscate

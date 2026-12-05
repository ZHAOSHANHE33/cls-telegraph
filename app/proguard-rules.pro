# COUI 组件库
# 之前是 `-keep class com.itos.coui.** { *; }`（全量保留，多背了约 1.5MB 无用类）。
# 现改为只保留类名与构造函数：
#  - 类名保留：避免 Compose 运行时按类名查找/日志时出错
#  - 构造函数保留：防止反射创建实例失败
#  - 成员方法交给 R8 裁剪与混淆，被调用到的会由静态分析保留
#  - Compose 自身的 lambda / Composer 规则由 compose runtime 的 consumer rules 提供
-keep class com.itos.coui.** { <init>(...); }
-dontwarn com.itos.coui.**

# Kotlin / 协程
-keepattributes *Annotation*, InnerClasses, Signature, SourceFile, LineNumberTable
-dontwarn org.jetbrains.annotations.**
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# 反射用到的枚举与数据类
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---------- Xposed 模块必需 keep 规则 ----------

# xposed_init 通过字符串加载 hook 入口, 类名必须保留
# HookConstant 静态字段被 Gson 反射读写 (App 与 Hook 间传 JSON)
-keep class com.ethan.noticefix.hook.** { *; }

# SystemUIHooker 用 XposedHelpers.findClass("com.ethan.noticefix.activity.MainActivity", ...) 反射引用
-keep class com.ethan.noticefix.activity.MainActivity { *; }

# ---------- Gson 反射序列化 bean (字段靠反射读写, R8 会误删) ----------
-keep class com.ethan.noticefix.bean.CustomIconBean { *; }
-keep class com.ethan.noticefix.bean.IconLibBean { *; }
-keep class com.ethan.noticefix.dao.GlobalConfigDao { *; }
-keep class com.ethan.noticefix.dao.IconFuncDao$IconFuncStatus { *; }

# 枚举保持序列化稳定 (Gson 按 name 序列化)
-keepclassmembers enum com.ethan.noticefix.** { *; }

# ---------- libsu (root shell) ----------
-keep class com.topjohnwu.superuser.** { *; }

# ---------- 保留行号便于调试 ----------
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
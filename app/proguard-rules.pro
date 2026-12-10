# Keep Yonbox AIDL, Shizuku UserService & app_process helpers (loaded via reflection inside UID 2000)
-keep class id.yonbox.app.shell.IShellUserService* { *; }
-keep class id.yonbox.app.shell.ShellUserService { *; }
-keep class id.yonbox.app.shell.SuspendAppHelper { *; }
-keep class id.yonbox.app.shell.YonboxShellDaemon { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**

# Keep Shizuku API & Provider
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# Keep libadb-android & Conscrypt JNI bindings
-keep class io.github.muntashirakon.adb.** { *; }
-dontwarn io.github.muntashirakon.adb.**
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**

# Keep BouncyCastle X.509 cert generation
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# Keep Kotlinx Serialization models (data + update DTOs)
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class id.yonbox.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class id.yonbox.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class id.yonbox.app.update.** { *; }
-keep class id.yonbox.app.domain.UltraBatteryOptions { *; }
-keep class id.yonbox.app.domain.UltraBatterySnapshot { *; }
-keep class id.yonbox.app.domain.UltraBatteryOptions$Companion { *; }
-keep class id.yonbox.app.domain.UltraBatterySnapshot$Companion { *; }
-keep class id.yonbox.app.domain.ConsoleModeOptions { *; }
-keep class id.yonbox.app.domain.ConsoleModeSnapshot { *; }
-keep class id.yonbox.app.domain.ConsoleModeOptions$Companion { *; }
-keep class id.yonbox.app.domain.ConsoleModeSnapshot$Companion { *; }

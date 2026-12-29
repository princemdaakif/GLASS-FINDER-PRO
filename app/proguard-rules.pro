# R8 / ProGuard rules for Glass Finder by AAKIF

# Preserve line numbers & annotations for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Allow R8 to shrink/optimize/obfuscate app code while preserving Android & WorkManager entry points
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Strip verbose/debug logs in release builds for smaller DEX and faster runtime
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# ViewModel & Lifecycle reflection constructors
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.ViewModelProvider$Factory { *; }

# Jetpack Compose
-keepclassmembers class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# ONNX Runtime JNI bindings and native classes
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# OkHttp / Jsoup / org.json
-keepattributes Exceptions
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-keep class org.jsoup.nodes.** { *; }
-keep class org.json.** { *; }

# Coil Image Loading
-keep class coil.** { *; }
-dontwarn coil.**

# Room & DataStore Preferences
-keep class * extends androidx.room.RoomDatabase { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keepclassmembers @androidx.room.Dao interface * { *; }
-keep class androidx.datastore.preferences.** { *; }
-dontwarn androidx.datastore.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# OkHttp optional TLS / BouncyCastle / Conscrypt & JDK 17/21 R8 full-mode safety
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.StringConcatFactory
-dontwarn com.google.errorprone.**
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn java.beans.**
-dontwarn javax.naming.**

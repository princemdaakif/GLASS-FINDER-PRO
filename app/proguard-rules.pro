# R8 / ProGuard rules for Glass Finder by AAKIF

# Preserve line numbers & annotations for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep all Glass Finder app classes, models, ViewModels, and Compose screens intact
-keep class com.glassfinderpro.aakif.** { *; }

# ViewModel & Lifecycle reflection constructors
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.ViewModelProvider$Factory { *; }

# Jetpack Compose & Kotlin Metadata
-keep class kotlin.Metadata { *; }
-keepclassmembers class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# ONNX Runtime JNI bindings and native classes
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Retrofit / OkHttp / Moshi / Jsoup
-keep class com.squareup.moshi.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keep class retrofit2.** { *; }
-keepattributes Exceptions
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-keep class org.jsoup.nodes.** { *; }

# Coil Image Loading
-keep class coil.** { *; }
-dontwarn coil.**

# Room & DataStore Preferences
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class androidx.datastore.preferences.** { *; }
-dontwarn androidx.datastore.**

# ML Kit Barcode & Text Recognition
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Biometric & CameraX
-keep class androidx.biometric.** { *; }
-keep class androidx.camera.** { *; }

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
-keep class org.json.** { *; }

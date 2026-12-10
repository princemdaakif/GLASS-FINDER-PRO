# R8 / ProGuard rules for A2Z GlassFinder Pro

# Preserve line numbers & annotations for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# ONNX Runtime JNI bindings and native classes
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# App data models, SmartQueryEngine DTOs, Updater models, Room entities, and backup records
-keep class com.glassfinderpro.aakif.CategoryItem { *; }
-keep class com.glassfinderpro.aakif.ProductItem { *; }
-keep class com.glassfinderpro.aakif.DeviceGroup { *; }
-keep class com.glassfinderpro.aakif.NEMinuteItem { *; }
-keep class com.glassfinderpro.aakif.RecentSearch { *; }
-keep class com.glassfinderpro.aakif.PhonecheckResult { *; }
-keep class com.glassfinderpro.aakif.ScanHistoryRecord { *; }
-keep class com.glassfinderpro.aakif.SearchResolutionInfo { *; }
-keep class com.glassfinderpro.aakif.SearchResolutionResult { *; }
-keep class com.glassfinderpro.aakif.QueryCandidate { *; }
-keep class com.glassfinderpro.aakif.FallbackStepType { *; }
-keep class com.glassfinderpro.aakif.AppReleaseInfo { *; }
-keep class com.glassfinderpro.aakif.AppDatabase* { *; }
-keep interface com.glassfinderpro.aakif.SearchDao { *; }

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
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

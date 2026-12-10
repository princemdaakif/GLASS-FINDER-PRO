# R8 / ProGuard rules for A2Z GlassFinder Pro

# Preserve line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# ONNX Runtime JNI bindings and native classes
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# App data models, Room entities, and JSON/backup records
-keep class com.glassfinderpro.aakif.CategoryItem { *; }
-keep class com.glassfinderpro.aakif.ProductItem { *; }
-keep class com.glassfinderpro.aakif.DeviceGroup { *; }
-keep class com.glassfinderpro.aakif.NEMinuteItem { *; }
-keep class com.glassfinderpro.aakif.RecentSearch { *; }
-keep class com.glassfinderpro.aakif.PhonecheckResult { *; }
-keep class com.glassfinderpro.aakif.ScanHistoryRecord { *; }
-keep class com.glassfinderpro.aakif.AppDatabase* { *; }
-keep interface com.glassfinderpro.aakif.SearchDao { *; }

# Retrofit / OkHttp / Moshi / Jsoup
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep class com.squareup.moshi.** { *; }
-keep class retrofit2.** { *; }
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**

# ML Kit Barcode & Text Recognition
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Biometric & CameraX
-keep class androidx.biometric.** { *; }
-keep class androidx.camera.** { *; }

# Kotlin Coroutines & DataStore
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

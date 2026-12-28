# Keep JNI bridge and native entry points for Rust core
-keep class com.hydralauncher.android.core.HydraNative { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep rustls-platform-verifier classes invoked from Rust via JNI
-keep class org.rustls.** { *; }

# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.hydralauncher.android.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.hydralauncher.android.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Coil 3 / Media3 reflection hooks
-keep class coil3.** { *; }
-dontwarn coil3.**
-dontwarn okhttp3.**
-dontwarn okio.**

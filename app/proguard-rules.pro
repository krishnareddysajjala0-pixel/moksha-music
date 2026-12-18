# Keep Kotlinx Serialization models used for R2 catalog and local JSON persistence
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class com.moksha.music.data.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.moksha.music.data.**$$serializer { *; }

# Keep Media3 / ExoPlayer & OkHttp classes
-dontwarn okhttp3.**
-dontwarn okio.**

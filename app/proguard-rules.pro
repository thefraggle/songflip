# -----------------------------------------------------------------------------
# SongFlip R8 & ProGuard Optimization Rules
# -----------------------------------------------------------------------------

# Keep Kotlinx Serialization models & serializer mechanics
-keepattributes *Annotation*, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class *$$serializer {
    public static final *$$serializer INSTANCE;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    public static final *** Companion;
}

# Optional / unused dependency warnings suppression
-dontwarn org.slf4j.impl.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.ktor.**
-dontwarn com.google.android.play.core.**
-dontwarn com.revenuecat.purchases.**
-dontwarn com.google.firebase.**
-dontwarn java.sql.**
-dontwarn javax.sql.**
-dontwarn org.sqlite.**
-dontwarn retrofit2.**

# ShazamKit JNI & Targeted Gson Rules (#78, #311)
-keepattributes Signature
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.shazam.sigx.** { *; }
-keep class com.shazam.jni.** { *; }
-keep class com.shazam.sig.** { *; }
-keep class com.shazam.recognition.** { *; }
-keep class com.shazam.shazamkit.internal.** { *; }
-keepclassmembers class com.shazam.shazamkit.MediaItem { *; }



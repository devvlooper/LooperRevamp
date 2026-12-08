# Keep resource identifiers
-keep class **.R$* {
    <fields>;
}

# Keep Looper Music application, activity, service, and widget classes
-keep class com.looper.music.** { *; }

# Keep Media3 and Android media classes
-keep class androidx.media3.** { *; }
-keep class androidx.media.** { *; }

# jaudiotagger: format readers are picked reflectively (AudioFileIO's format
# registry), so R8 can't trace usage from call sites - keep the library whole.
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**

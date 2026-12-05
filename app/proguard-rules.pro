# R8 keeps what Android instantiates by name and what the app reaches through it; everything else is fair game.
# These are the components the manifest names, so they are kept whole rather than by inference.

-keep class com.uobidah.madridtv.MadridTvApp { *; }
-keep class com.uobidah.madridtv.MainActivity { *; }
-keep class com.uobidah.madridtv.PrayerAlarmReceiver { *; }
-keep class com.uobidah.madridtv.PrayerBootReceiver { *; }
-keep class com.uobidah.madridtv.radio.RadioPlaybackService { *; }

# The screens are built in code, never inflated from XML, so a view class has no name reference to survive on.
-keep class com.uobidah.madridtv.** extends android.view.View { *; }

# Media3 builds its renderers and extractors by name.
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Kotlin metadata is only read by tooling.
-dontwarn kotlin.**

# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Room
-keep class * extends androidx.room.RoomDatabase {
    *;
}
-keep class androidx.room.** {
    *;
}

# Firebase
-keep class com.google.firebase.** {
    *;
}
-dontwarn com.google.firebase.**

# Google Mobile Ads & UMP
-keep class com.google.android.gms.ads.** {
    *;
}
-dontwarn com.google.android.gms.ads.**
-keep class com.google.android.libraries.ads.** {
    *;
}
-keep class com.google.android.ump.** {
    *;
}

# Play Review
-keep class com.google.android.play.core.review.** {
    *;
}
-keep class com.google.android.play.core.common.** {
    *;
}

# Signal Model & Data Classes
-keep class com.ns1.signalfx.data.** {
    *;
}
-keep class com.ns1.signalfx.utils.** {
    *;
}

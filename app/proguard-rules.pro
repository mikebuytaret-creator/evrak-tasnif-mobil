# Keep kotlinx.serialization models & serializers
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.omniexplorer.mobile.data.model.** { *; }
-keep,includedescriptorclasses class com.omniexplorer.mobile.data.model.**$$serializer { *; }
-keepclassmembers class com.omniexplorer.mobile.data.model.** {
    *** Companion;
}

# OkHttp / Okio safe rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# Google Play Services / ML Kit Document & Code Scanner
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.vision.** { *; }
-keep class com.google.android.gms.common.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Coil image loader
-dontwarn coil.**

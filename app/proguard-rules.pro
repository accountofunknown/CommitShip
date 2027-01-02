# Keep Kotlinx Serialization generated serializers & companion objects
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.commitship.**$$serializer { *; }
-keepclassmembers class io.commitship.** {
    *** Companion;
}
-keepclasseswithmembers class io.commitship.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform annotations
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Keep WorkManager CoroutineWorker reflection constructor & AppWidgetProviders
-keep class io.commitship.app.os.CommitShipPollWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class io.commitship.app.widget.** { *; }

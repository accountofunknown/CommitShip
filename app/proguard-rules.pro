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

# Keep ViewModel, Application, Startup/WorkManager, and AppWidgetProviders for R8 full mode
-keep class io.commitship.app.ui.CommitShipViewModel {
    public <init>(android.app.Application);
}
-keep class io.commitship.app.CommitShipApplication { *; }
-keep class io.commitship.app.CrashReportActivity { *; }
-keep class io.commitship.app.os.CommitShipPollWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class io.commitship.app.widget.** { *; }
-keep class * implements androidx.startup.Initializer { *; }
-keep class androidx.work.WorkManagerInitializer { *; }

# Keep Jetpack WindowManager extensions, Fragment, & BiometricPrompt reflection hooks
-dontwarn androidx.window.extensions.**
-keep class androidx.window.layout.** { *; }
-keep class androidx.biometric.** { *; }
-keep class androidx.fragment.app.** { *; }

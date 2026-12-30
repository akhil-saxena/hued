# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# WorkManager workers are created by class name: the name stored with a scheduled job, and the
# key Hilt's worker factory looks them up by, must both stay the real one. The libraries ship
# this rule too; it is repeated here so the app does not depend on that.
-keepnames class * extends androidx.work.ListenableWorker

# Widget receivers, the widget setup activity, the service and the activity are named in the
# manifest, which keeps them without a rule here.

# Hilt
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ComponentSupplier { *; }

# Coil
-keep class coil.** { *; }

# Kotlin Serialization — the colour-name list and the poetic lines are read from JSON into
# @Serializable classes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class app.hued.**$$serializer { *; }
-keepclassmembers class app.hued.** { *** Companion; }
-keepclasseswithmembers class app.hued.** { kotlinx.serialization.KSerializer serializer(...); }

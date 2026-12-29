# Keep Room entities, DAOs, and generated database classes
-keep class com.puantajtakip.app.data.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Keep WorkManager Workers, Widget Provider, and BroadcastReceivers instantiated via reflection
-keep class com.puantajtakip.app.worker.** { *; }
-keep class com.puantajtakip.app.widget.** { *; }
-keep class com.puantajtakip.app.location.GeofenceBroadcastReceiver { *; }
-keep class com.puantajtakip.app.location.AutoAttendanceAlarmReceiver { *; }
-keep class com.puantajtakip.app.location.AutoTrackingService { *; }
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep DataStore Preferences
-keep class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }

# Keep Google Play Services Location & Geofencing callbacks
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.**

# Keep zip4j AES-256 encryption classes
-keep class net.lingala.zip4j.** { *; }
-dontwarn net.lingala.zip4j.**

# Keep line numbers for crash stack traces in Play Console
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

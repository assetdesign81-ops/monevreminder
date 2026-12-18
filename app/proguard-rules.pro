# Keep WebView @JavascriptInterface bridge methods so R8 does not strip or rename them
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Keep WorkManager worker constructor
-keep class id.maganghub.reminder.sync.AttendanceSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep AppWidgetProvider and BroadcastReceivers
-keep class id.maganghub.reminder.widget.MagangHubWidgetProvider { *; }
-keep class id.maganghub.reminder.alarm.** { *; }

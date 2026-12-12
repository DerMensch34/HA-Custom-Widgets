# Glance composes RemoteViews through its runtime translators; keep the public and
# semi-public surface R8 cannot see from reflective manifest entry points.
-keep class androidx.glance.** { *; }
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.** { *; }
-keep class androidx.work.** { *; }

# AppWidgetProvider and receivers are instantiated by the system.
-keep class * extends android.appwidget.AppWidgetProvider { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.ContentProvider { *; }

# Activity names referenced from manifest and Glance click actions.
-keep class com.danila.hacustomwidgets.MainActivity { *; }
-keep class com.danila.hacustomwidgets.dashboard.DashboardWidgetConfigActivity { *; }
-keep class com.danila.hacustomwidgets.dashboard.BrightnessActivity { *; }

# OkHttp / Dart / R8 optimizations.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

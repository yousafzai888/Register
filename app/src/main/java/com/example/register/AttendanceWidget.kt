package com.example.register

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.*

class AttendanceWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "com.example.register.ACTION_WIDGET_REFRESH") {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, AttendanceWidget::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }

    companion object {
        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_attendance)
            val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val classId = prefs.getInt("selected_class_id", -1)
            val className = prefs.getString("selected_class_name", "No Class Selected")

            val dateStr = SimpleDateFormat("EEEE, MMM dd", Locale.getDefault()).format(Date())
            views.setTextViewText(R.id.widget_date, dateStr)
            views.setTextViewText(R.id.widget_class_name, className)

            if (classId != -1) {
                val dbHelper = DatabaseHelper(context)
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                val stats = dbHelper.getDailyStatsForClass(classId, today)

                views.setTextViewText(R.id.widget_present_count, (stats["Present"] ?: 0).toString())
                views.setTextViewText(R.id.widget_absent_count, (stats["Absent"] ?: 0).toString())
                views.setTextViewText(R.id.widget_leave_count, (stats["Leave"] ?: 0).toString())
            } else {
                views.setTextViewText(R.id.widget_present_count, "-")
                views.setTextViewText(R.id.widget_absent_count, "-")
                views.setTextViewText(R.id.widget_leave_count, "-")
            }

            // Click to Refresh
            val refreshIntent = Intent(context, AttendanceWidget::class.java).apply {
                action = "com.example.register.ACTION_WIDGET_REFRESH"
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context, 0, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh, refreshPendingIntent)

            // Click to Open App
            val appIntent = Intent(context, MainActivity::class.java)
            val appPendingIntent = PendingIntent.getActivity(
                context, 1, appIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.header, appPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

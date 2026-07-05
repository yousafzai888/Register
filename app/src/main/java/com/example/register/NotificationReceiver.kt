package com.example.register

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.*

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settingsManager = SettingsManager(context)
        val calendar = Calendar.getInstance()
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)

        // Respect skip settings
        if (dayOfWeek == Calendar.SUNDAY && settingsManager.skipSunday) return
        if (dayOfWeek == Calendar.SATURDAY && settingsManager.skipSaturday) return

        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val dbHelper = DatabaseHelper(context)
        val db = dbHelper.readableDatabase
        
        createNotificationChannel(context)

        // 1. Attendance Reminder
        val cursor = db.rawQuery("SELECT COUNT(*) FROM attendance WHERE date = ?", arrayOf(date))
        var attendanceMarked = false
        if (cursor.moveToFirst()) {
            attendanceMarked = cursor.getInt(0) > 0
        }
        cursor.close()

        if (!attendanceMarked) {
            showNotification(context, 1001, "Attendance Reminder", "Attendance has not been marked for today yet.")
        }

        // 2. Check for Prolonged Absence and Struck Off
        checkAbsenceThresholds(context, db, settingsManager)
        
        db.close()
        
        // Reschedule for next day
        scheduleNotification(context)
    }

    private fun checkAbsenceThresholds(context: Context, db: android.database.sqlite.SQLiteDatabase, settings: SettingsManager) {
        val threshold = settings.consecutiveAbsentThreshold // Default is usually 3
        val struckOffThreshold = 6

        val studentCursor = db.rawQuery("SELECT id, name FROM students", null)
        while (studentCursor.moveToNext()) {
            val studentId = studentCursor.getInt(0)
            val name = studentCursor.getString(1)
            
            val attCursor = db.rawQuery(
                "SELECT status FROM attendance WHERE student_id = ? ORDER BY date DESC LIMIT ?",
                arrayOf(studentId.toString(), struckOffThreshold.toString())
            )
            
            val results = mutableListOf<String>()
            while (attCursor.moveToNext()) {
                results.add(attCursor.getString(0))
            }
            attCursor.close()

            // Check for 6 days first (Struck Off)
            if (results.size >= struckOffThreshold && results.all { it == "Absent" }) {
                showNotification(context, studentId + 2000, "Struck Off Alert: $name", "$name has been absent for $struckOffThreshold consecutive days. Consider struck off.")
                continue // Don't show both
            }

            // Check for prolonged absence (e.g. 3 days)
            val recentAbsences = results.take(threshold)
            if (recentAbsences.size >= threshold && recentAbsences.all { it == "Absent" }) {
                showNotification(context, studentId + 3000, "Prolonged Absence: $name", "$name has been absent for $threshold consecutive days.")
            }
        }
        studentCursor.close()
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "ATTENDANCE_ALERTS",
                "Attendance Notifications",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Reminders and student absence alerts"
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showNotification(context: Context, id: Int, title: String, message: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, id, intent, 
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, "ATTENDANCE_ALERTS")
            .setSmallIcon(R.drawable.ic_pending) // Ensure this exists or use android.R.drawable.ic_dialog_info
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(id, notification)
    }

    companion object {
        fun scheduleNotification(context: Context) {
            val settings = SettingsManager(context)
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, NotificationReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context, 0, intent, 
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val calendar = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                set(Calendar.HOUR_OF_DAY, settings.notificationHour)
                set(Calendar.MINUTE, settings.notificationMinute)
                set(Calendar.SECOND, 0)
                
                // If time has passed, schedule for tomorrow
                if (before(Calendar.getInstance())) {
                    add(Calendar.DATE, 1)
                }
            }

            // Check for exact alarm permission on Android 12+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                // If we can't schedule exact, use inexact as a fallback to avoid crash
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        calendar.timeInMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        calendar.timeInMillis,
                        pendingIntent
                    )
                }
            }
        }
    }
}
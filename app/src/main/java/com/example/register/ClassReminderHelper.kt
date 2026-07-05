package com.example.register

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.*

object ClassReminderHelper {

    fun scheduleClassReminders(context: Context) {
        val settingsManager = SettingsManager(context)
        if (!settingsManager.classReminders) {
            cancelAllClassReminders(context)
            return
        }

        val dbHelper = DatabaseHelper(context)
        val db = dbHelper.readableDatabase
        val days = arrayOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        for (day in days) {
            val cursor = db.rawQuery("SELECT * FROM timetable WHERE day = ? ORDER BY period ASC", arrayOf(day))
            val dayPeriods = mutableListOf<Triple<Int, String, String>>() // Period, ClassInfo, Timing
            while (cursor.moveToNext()) {
                val period = cursor.getInt(cursor.getColumnIndexOrThrow("period"))
                val classInfo = cursor.getString(cursor.getColumnIndexOrThrow("class_info")) ?: "FREE"
                val timing = cursor.getString(cursor.getColumnIndexOrThrow("timing")) ?: ""
                dayPeriods.add(Triple(period, classInfo, timing))
            }
            cursor.close()

            for (i in dayPeriods.indices) {
                val (period, classInfo, timing) = dayPeriods[i]

                if (classInfo != "FREE" && timing.contains("-")) {
                    val startTime = timing.split("-")[0].trim()
                    val scheduleTime = getNextOccurrence(day, startTime)
                    
                    if (scheduleTime != null) {
                        val isAfterFree = if (i > 0) dayPeriods[i - 1].second == "FREE" else false
                        
                        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
                            putExtra("CLASS_INFO", classInfo)
                            putExtra("PERIOD", period)
                            putExtra("IS_AFTER_FREE", isAfterFree)
                        }
                        
                        // We also need the subject. Re-querying specifically for this period.
                        val subCursor = db.rawQuery("SELECT subject_name FROM timetable WHERE day = ? AND period = ?", arrayOf(day, period.toString()))
                        if (subCursor.moveToFirst()) {
                            intent.putExtra("SUBJECT", subCursor.getString(0) ?: "")
                        }
                        subCursor.close()

                        val requestCode = day.hashCode() * 10 + period
                        val pendingIntent = PendingIntent.getBroadcast(
                            context, requestCode, intent,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                        
                        try {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                if (alarmManager.canScheduleExactAlarms()) {
                                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, scheduleTime.timeInMillis, pendingIntent)
                                } else {
                                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, scheduleTime.timeInMillis, pendingIntent)
                                }
                            } else {
                                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, scheduleTime.timeInMillis, pendingIntent)
                            }
                        } catch (e: Exception) {
                            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, scheduleTime.timeInMillis, pendingIntent)
                        }
                    }
                }
            }
        }
    }

    private fun getNextOccurrence(dayStr: String, timeStr: String): Calendar? {
        try {
            val parts = timeStr.split(":").map { it.toInt() }
            val dayOfWeek = when (dayStr) {
                "Monday" -> Calendar.MONDAY
                "Tuesday" -> Calendar.TUESDAY
                "Wednesday" -> Calendar.WEDNESDAY
                "Thursday" -> Calendar.THURSDAY
                "Friday" -> Calendar.FRIDAY
                "Saturday" -> Calendar.SATURDAY
                else -> Calendar.SUNDAY
            }

            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, parts[0])
            cal.set(Calendar.MINUTE, parts[1])
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)

            while (cal.get(Calendar.DAY_OF_WEEK) != dayOfWeek || cal.timeInMillis <= System.currentTimeMillis()) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal
        } catch (e: Exception) {
            return null
        }
    }

    private fun cancelAllClassReminders(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val days = arrayOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        
        for (day in days) {
            for (period in 1..8) {
                val intent = Intent(context, ClassReminderReceiver::class.java)
                val requestCode = day.hashCode() * 10 + period
                val pendingIntent = PendingIntent.getBroadcast(
                    context, requestCode, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
                )
                if (pendingIntent != null) {
                    alarmManager.cancel(pendingIntent)
                    pendingIntent.cancel()
                }
            }
        }
    }
}

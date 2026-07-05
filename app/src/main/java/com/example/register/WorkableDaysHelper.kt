package com.example.register

import android.content.Context
import java.text.SimpleDateFormat
import java.util.*

object WorkableDaysHelper {

    fun isWorkableDay(context: Context, dateStr: String): Pair<Boolean, String?> {
        val dbHelper = DatabaseHelper(context)
        val db = dbHelper.readableDatabase
        var result: Pair<Boolean, String?> = Pair(true, null)
        
        try {
            // 1. Check if it's a defined Holiday
            val cursor = db.rawQuery("SELECT reason FROM holidays WHERE date = ?", arrayOf(dateStr))
            if (cursor.moveToFirst()) {
                val reason = cursor.getString(0)
                cursor.close()
                return Pair(false, "Holiday: $reason")
            }
            cursor.close()

            // 2. Check Semester Duration
            val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val semesterStart = prefs.getString("semester_start", null)
            val semesterEnd = prefs.getString("semester_end", null)

            if (semesterStart != null && semesterEnd != null) {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val current = sdf.parse(dateStr)
                val start = sdf.parse(semesterStart)
                val end = sdf.parse(semesterEnd)
                
                if (current != null && start != null && end != null) {
                    // Check if current date is outside the start and end dates
                    // We also want to be inclusive of the start/end dates
                    if (current.before(start) || current.after(end)) {
                        return Pair(false, "Outside Semester")
                    }
                }
            }

            // 3. Check for Weekends (Sunday)
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdf.parse(dateStr)
            val cal = Calendar.getInstance()
            if (date != null) {
                cal.time = date
                if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
                    return Pair(false, "Sunday")
                }
            }
        } catch (e: Exception) {
            // Default to workable if error
        } finally {
            db.close()
        }

        return result
    }
}

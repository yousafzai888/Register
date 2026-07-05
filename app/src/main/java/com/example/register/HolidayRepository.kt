package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import java.text.SimpleDateFormat
import java.util.*

class HolidayRepository(private val db: SQLiteDatabase) {

    fun getHolidaysForRange(startDate: String, endDate: String): Map<Int, String> {
        val holidayReasons = mutableMapOf<Int, String>()
        val holidayCursor = db.rawQuery("SELECT date, reason FROM holidays WHERE date BETWEEN ? AND ?", arrayOf(startDate, endDate))
        while (holidayCursor.moveToNext()) {
            val dateStr = holidayCursor.getString(0)
            val reason = holidayCursor.getString(1)
            val day = dateStr.split("-").last().toInt()
            holidayReasons[day] = reason
        }
        holidayCursor.close()
        return holidayReasons
    }

    fun saveHolidays(startMs: Long, endMs: Long, reason: String) {
        val cal = Calendar.getInstance()
        cal.timeInMillis = startMs
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        db.transaction {
            while (cal.timeInMillis <= endMs) {
                val dateStr = sdf.format(cal.time)
                val values = ContentValues()
                values.put("date", dateStr)
                values.put("reason", reason)
                insertWithOnConflict(
                    "holidays",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                cal.add(Calendar.DAY_OF_MONTH, 1)
            }
        }
    }

    fun updateHolidayBlock(days: IntRange, year: Int, month: Int, newReason: String) {
        db.transaction {
            for (day in days) {
                val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                val values = ContentValues()
                values.put("reason", newReason)
                update("holidays", values, "date = ?", arrayOf(dateStr))
            }
        }
    }

    fun deleteHolidayBlock(days: IntRange, year: Int, month: Int) {
        db.transaction {
            for (day in days) {
                val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                delete("holidays", "date = ?", arrayOf(dateStr))
            }
        }
    }

    fun saveHoliday(date: String, reason: String) {
        val values = ContentValues().apply {
            put("date", date)
            put("reason", reason)
        }
        db.insertWithOnConflict("holidays", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun isHoliday(date: String): Boolean {
        val cursor = db.rawQuery("SELECT 1 FROM holidays WHERE date = ?", arrayOf(date))
        val exists = cursor.moveToFirst()
        cursor.close()
        return exists
    }

    fun getHolidayReason(date: String): String? {
        val cursor = db.rawQuery("SELECT reason FROM holidays WHERE date = ?", arrayOf(date))
        val reason = if (cursor.moveToFirst()) cursor.getString(0) else null
        cursor.close()
        return reason
    }
}

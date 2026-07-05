package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import com.example.register.TimetableActivity.TimetableEntry

class TimetableRepository(private val db: SQLiteDatabase) {

    fun getTimetableData(): Map<String, TimetableEntry> {
        val data = mutableMapOf<String, TimetableEntry>()
        val cursor = db.rawQuery("SELECT * FROM timetable", null)
        while (cursor.moveToNext()) {
            val day = cursor.getString(cursor.getColumnIndexOrThrow("day"))
            val period = cursor.getInt(cursor.getColumnIndexOrThrow("period"))
            val classInfo = cursor.getString(cursor.getColumnIndexOrThrow("class_info")) ?: ""
            val subjectName = cursor.getString(cursor.getColumnIndexOrThrow("subject_name")) ?: ""
            val timing = cursor.getString(cursor.getColumnIndexOrThrow("timing")) ?: ""
            data["${day}_$period"] = TimetableEntry(classInfo, subjectName, timing)
        }
        cursor.close()
        return data
    }

    fun getTimetableForDay(day: String): List<TimetableEntryWithPeriod> {
        val list = mutableListOf<TimetableEntryWithPeriod>()
        val cursor = db.rawQuery("SELECT * FROM timetable WHERE day = ? ORDER BY period ASC", arrayOf(day))
        while (cursor.moveToNext()) {
            val period = cursor.getInt(cursor.getColumnIndexOrThrow("period"))
            val classInfo = cursor.getString(cursor.getColumnIndexOrThrow("class_info")) ?: ""
            val subjectName = cursor.getString(cursor.getColumnIndexOrThrow("subject_name")) ?: ""
            val timing = cursor.getString(cursor.getColumnIndexOrThrow("timing")) ?: ""
            list.add(TimetableEntryWithPeriod(period, TimetableEntry(classInfo, subjectName, timing)))
        }
        cursor.close()
        return list
    }

    data class TimetableEntryWithPeriod(val period: Int, val entry: TimetableEntry)

    fun saveEntry(day: String, period: Int, entry: TimetableEntry) {
        val values = ContentValues().apply {
            put("day", day)
            put("period", period)
            put("class_info", entry.classInfo)
            put("subject_name", entry.subjectName)
            put("timing", entry.timing)
        }
        db.replace("timetable", null, values)
    }

    fun copyDay(sourceDay: String, days: Array<String>) {
        val data = getTimetableData()
        val sourceEntries = (1..8).map { period ->
            data["${sourceDay}_$period"]
        }

        db.transaction {
            for (targetDay in days) {
                if (targetDay == sourceDay) continue
                for (period in 1..8) {
                    val entry = sourceEntries[period - 1]
                    if (entry != null) {
                        val values = ContentValues().apply {
                            put("day", targetDay)
                            put("period", period)
                            put("class_info", entry.classInfo)
                            put("subject_name", entry.subjectName)
                            put("timing", entry.timing)
                        }
                        insertWithOnConflict("timetable", null, values, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
            }
        }
    }
}

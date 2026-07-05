package com.example.register

import android.database.sqlite.SQLiteDatabase
import com.example.register.DashboardActivity.PunctualStudent

class DashboardRepository(private val db: SQLiteDatabase) {

    fun getAttendanceRatio(classId: Int, month: String): Map<String, Int> {
        val stats = mutableMapOf("Present" to 0, "Absent" to 0, "Leave" to 0)
        
        val query = if (month == "AllTime") {
            "SELECT a.status, COUNT(*) FROM attendance a JOIN students s ON a.student_id = s.id WHERE s.class_id = ? GROUP BY status"
        } else {
            "SELECT a.status, COUNT(*) FROM attendance a JOIN students s ON a.student_id = s.id WHERE s.class_id = ? AND strftime('%m', a.date) = ? GROUP BY status"
        }
        
        val args = if (month == "AllTime") arrayOf(classId.toString()) else arrayOf(classId.toString(), month)
        
        val cursor = db.rawQuery(query, args)
        while (cursor.moveToNext()) {
            val status = cursor.getString(0)
            val count = cursor.getInt(1)
            if (stats.containsKey(status)) {
                stats[status] = count
            }
        }
        cursor.close()
        return stats
    }

    fun getPunctualStudents(classId: Int, month: String, prevMonth: String): List<PunctualStudent> {
        val punctualStudents = mutableListOf<PunctualStudent>()
        val query = if (month == "AllTime") {
            """
            SELECT s.id, s.name, c.class_name, 
            (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 'Absent') as curr_absent,
            0 as prev_absent
            FROM students s
            JOIN classes c ON s.class_id = c.id
            WHERE s.class_id = ?
            ORDER BY curr_absent ASC, s.name ASC
            LIMIT 10
            """
        } else {
            """
            SELECT s.id, s.name, c.class_name, 
            (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 'Absent' AND strftime('%m', a.date) = ?) as curr_absent,
            (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 'Absent' AND strftime('%m', a.date) = ?) as prev_absent
            FROM students s
            JOIN classes c ON s.class_id = c.id
            WHERE s.class_id = ?
            ORDER BY curr_absent ASC, prev_absent ASC, s.name ASC
            LIMIT 10
            """
        }
        
        val args = if (month == "AllTime") arrayOf(classId.toString()) else arrayOf(month, prevMonth, classId.toString())
        
        val cursor = db.rawQuery(query, args)
        while (cursor.moveToNext()) {
            punctualStudents.add(PunctualStudent(
                cursor.getInt(0), cursor.getString(1), cursor.getString(2),
                cursor.getInt(3), cursor.getInt(4)
            ))
        }
        cursor.close()

        // Assign Ranks
        if (punctualStudents.isNotEmpty()) punctualStudents[0].rank = 1 // Winner
        if (punctualStudents.size > 1) punctualStudents[1].rank = 2 // Runner 1
        if (punctualStudents.size > 2) punctualStudents[2].rank = 3 // Runner 2
        
        return punctualStudents
    }
}

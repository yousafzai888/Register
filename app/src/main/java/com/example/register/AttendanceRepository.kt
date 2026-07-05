package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.text.SimpleDateFormat
import java.util.*

class AttendanceRepository(private val db: SQLiteDatabase) {

    /**
     * Mark attendance for a student on a specific date
     */
    fun markAttendance(studentId: Int, date: String, status: String, fine: Int = 0) {
        val values = ContentValues().apply {
            put("student_id", studentId)
            put("date", date)
            put("status", status)
            put("fine", fine)
        }
        db.insertWithOnConflict(
            "attendance", null, values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    /**
     * Get attendance status for a student on a specific date
     * Returns: "Present", "Absent", "Leave", "Struck Off", or null if unmarked
     */
    fun getAttendanceStatus(studentId: Int, date: String): String? {
        val query = "SELECT status FROM attendance WHERE student_id = ? AND date = ?"
        val cursor = db.rawQuery(query, arrayOf(studentId.toString(), date))
        
        val status = if (cursor.moveToFirst()) {
            cursor.getString(0)
        } else {
            null
        }
        cursor.close()
        return status
    }

    /**
     * Get all attendance records for a student
     */
    fun getStudentAttendanceRecords(studentId: Int): List<AttendanceRecord> {
        val records = ArrayList<AttendanceRecord>()
        val query = "SELECT * FROM attendance WHERE student_id = ? ORDER BY date DESC"
        val cursor = db.rawQuery(query, arrayOf(studentId.toString()))
        
        while (cursor.moveToNext()) {
            records.add(
                AttendanceRecord(
                    id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    studentId = cursor.getInt(cursor.getColumnIndexOrThrow("student_id")),
                    date = cursor.getString(cursor.getColumnIndexOrThrow("date")) ?: "",
                    status = cursor.getString(cursor.getColumnIndexOrThrow("status")) ?: "",
                    fine = cursor.getInt(cursor.getColumnIndexOrThrow("fine"))
                )
            )
        }
        cursor.close()
        return records
    }

    /**
     * Get attendance percentage for a student
     * Calculates: (Present days / Total marked days) * 100
     */
    fun getAttendancePercent(studentId: Int): Float {
        val totalQuery = "SELECT COUNT(*) FROM attendance WHERE student_id = ?"
        val totalCursor = db.rawQuery(totalQuery, arrayOf(studentId.toString()))
        var total = 0
        if (totalCursor.moveToFirst()) {
            total = totalCursor.getInt(0)
        }
        totalCursor.close()

        if (total == 0) return 100f // If no attendance marked, assume 100%

        val presentQuery = "SELECT COUNT(*) FROM attendance WHERE student_id = ? AND status = 'Present'"
        val presentCursor = db.rawQuery(presentQuery, arrayOf(studentId.toString()))
        var present = 0
        if (presentCursor.moveToFirst()) {
            present = presentCursor.getInt(0)
        }
        presentCursor.close()

        return if (total > 0) (present.toFloat() / total.toFloat()) * 100 else 0f
    }

    /**
     * Get consecutive absent days for a student
     * Checks the last N entries
     */
    fun getConsecutiveAbsentDays(studentId: Int, days: Int = 3): Int {
        val query = """
            SELECT status FROM attendance 
            WHERE student_id = ? 
            ORDER BY date DESC 
            LIMIT ?
        """.trimIndent()
        val cursor = db.rawQuery(query, arrayOf(studentId.toString(), days.toString()))
        
        var absentCount = 0
        while (cursor.moveToNext()) {
            val status = cursor.getString(0)
            if (status == "Absent") {
                absentCount++
            } else {
                break // Stop if non-absent status found
            }
        }
        cursor.close()
        return absentCount
    }

    /**
     * Get attendance for an entire class in a specific month
     */
    fun getAttendanceForMonth(classId: Int, year: Int, month: Int): List<MonthlyAttendanceRecord> {
        val records = ArrayList<MonthlyAttendanceRecord>()
        val datePrefix = String.format("%04d-%02d", year, month)
        
        val query = """
            SELECT a.*, s.roll_no, s.name
            FROM attendance a
            JOIN students s ON a.student_id = s.id
            WHERE s.class_id = ? AND a.date LIKE ?
            ORDER BY a.date ASC, s.roll_no ASC
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString(), "$datePrefix%"))
        while (cursor.moveToNext()) {
            records.add(
                MonthlyAttendanceRecord(
                    date = cursor.getString(cursor.getColumnIndexOrThrow("date")) ?: "",
                    studentId = cursor.getInt(cursor.getColumnIndexOrThrow("student_id")),
                    rollNo = cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                    name = cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                    status = cursor.getString(cursor.getColumnIndexOrThrow("status")) ?: "",
                    fine = cursor.getInt(cursor.getColumnIndexOrThrow("fine"))
                )
            )
        }
        cursor.close()
        return records
    }

    /**
     * Check if attendance is marked for entire class on a specific date
     */
    fun isAttendanceMarkedForClass(classId: Int, date: String): Boolean {
        val query = """
            SELECT COUNT(*) FROM attendance a
            JOIN students s ON a.student_id = s.id
            WHERE s.class_id = ? AND a.date = ?
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString(), date))
        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0)
        }
        cursor.close()
        return count > 0
    }

    /**
     * Get attendance statistics for a class
     */
    fun getClassAttendanceStats(classId: Int): AttendanceStats {
        val query = """
            SELECT status, COUNT(*) as count
            FROM attendance a
            JOIN students s ON a.student_id = s.id
            WHERE s.class_id = ?
            GROUP BY status
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        
        var presentCount = 0
        var absentCount = 0
        var leaveCount = 0
        var struckOffCount = 0
        
        while (cursor.moveToNext()) {
            val status = cursor.getString(0)
            val count = cursor.getInt(1)
            when (status) {
                "Present" -> presentCount = count
                "Absent" -> absentCount = count
                "Leave" -> leaveCount = count
                "Struck Off" -> struckOffCount = count
            }
        }
        cursor.close()
        
        val total = presentCount + absentCount + leaveCount + struckOffCount
        val percentage = if (total > 0) (presentCount.toFloat() / total.toFloat()) * 100 else 0f
        
        return AttendanceStats(
            classId = classId,
            presentCount = presentCount,
            absentCount = absentCount,
            leaveCount = leaveCount,
            struckOffCount = struckOffCount,
            totalCount = total,
            attendancePercentage = percentage
        )
    }

    /**
     * Get attendance statistics for a class on a specific date
     */
    fun getDailyStatsForClass(classId: Int, date: String): AttendanceStats {
        val query = """
            SELECT status, COUNT(*) as count
            FROM attendance a
            JOIN students s ON a.student_id = s.id
            WHERE s.class_id = ? AND a.date = ?
            GROUP BY status
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString(), date))
        
        var presentCount = 0
        var absentCount = 0
        var leaveCount = 0
        var struckOffCount = 0
        
        while (cursor.moveToNext()) {
            val status = cursor.getString(0)
            val count = cursor.getInt(1)
            when (status) {
                "Present" -> presentCount = count
                "Absent" -> absentCount = count
                "Leave" -> leaveCount = count
                "Struck Off" -> struckOffCount = count
            }
        }
        cursor.close()
        
        val total = presentCount + absentCount + leaveCount + struckOffCount
        val percentage = if (total > 0) (presentCount.toFloat() / total.toFloat()) * 100 else 0f
        
        return AttendanceStats(
            classId = classId,
            presentCount = presentCount,
            absentCount = absentCount,
            leaveCount = leaveCount,
            struckOffCount = struckOffCount,
            totalCount = total,
            attendancePercentage = percentage
        )
    }

    /**
     * Get today's attendance for a class
     */
    fun getTodayAttendance(classId: Int): Pair<Int, Int> {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val query = """
            SELECT COUNT(*) as marked, 
            SUM(CASE WHEN status = 'Present' THEN 1 ELSE 0 END) as present
            FROM attendance a
            JOIN students s ON a.student_id = s.id
            WHERE s.class_id = ? AND a.date = ?
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString(), today))
        var marked = 0
        var present = 0
        if (cursor.moveToFirst()) {
            marked = cursor.getInt(cursor.getColumnIndexOrThrow("marked"))
            present = cursor.getInt(cursor.getColumnIndexOrThrow("present"))
        }
        cursor.close()
        return Pair(marked, present)
    }

    /**
     * Delete all attendance records for a student
     */
    fun deleteStudentAttendance(studentId: Int): Int {
        return db.delete("attendance", "student_id = ?", arrayOf(studentId.toString()))
    }

    /**
     * Get total fine for all students
     */
    fun getTotalFine(): Int {
        val query = "SELECT SUM(fine) FROM attendance"
        val cursor = db.rawQuery(query, null)
        var total = 0
        if (cursor.moveToFirst()) {
            total = cursor.getInt(0)
        }
        cursor.close()
        return total
    }

    /**
     * Get fine for specific student
     */
    fun getStudentFine(studentId: Int): Int {
        val query = "SELECT SUM(fine) FROM attendance WHERE student_id = ?"
        val cursor = db.rawQuery(query, arrayOf(studentId.toString()))
        var fine = 0
        if (cursor.moveToFirst()) {
            fine = cursor.getInt(0)
        }
        cursor.close()
        return fine
    }

    /**
     * Get attendance statistics for all students in a class for a specific month
     */
    fun getStudentStatsForMonth(classId: Int, month: String): List<StudentMonthlyStats> {
        val statsList = mutableListOf<StudentMonthlyStats>()
        val query = """
            SELECT s.name, s.roll_no,
            SUM(CASE WHEN a.status = 'Present' THEN 1 ELSE 0 END) as presents,
            SUM(CASE WHEN a.status = 'Absent' THEN 1 ELSE 0 END) as absents,
            COUNT(a.status) as totalMarked
            FROM students s
            LEFT JOIN attendance a ON s.id = a.student_id AND a.date LIKE ?
            WHERE s.class_id = ?
            GROUP BY s.id
            ORDER BY s.roll_no ASC
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf("$month%", classId.toString()))
        while (cursor.moveToNext()) {
            statsList.add(StudentMonthlyStats(
                name = cursor.getString(0) ?: "",
                rollNo = cursor.getString(1) ?: "",
                presents = cursor.getInt(2),
                absents = cursor.getInt(3),
                totalMarked = cursor.getInt(4)
            ))
        }
        cursor.close()
        return statsList
    }
}

// Data classes for attendance operations
data class StudentMonthlyStats(
    val name: String,
    val rollNo: String,
    val presents: Int,
    val absents: Int,
    val totalMarked: Int
)

data class AttendanceRecord(
    val id: Int,
    val studentId: Int,
    val date: String,
    val status: String,
    val fine: Int
)

data class MonthlyAttendanceRecord(
    val date: String,
    val studentId: Int,
    val rollNo: String,
    val name: String,
    val status: String,
    val fine: Int
)

data class AttendanceStats(
    val classId: Int,
    val presentCount: Int,
    val absentCount: Int,
    val leaveCount: Int,
    val struckOffCount: Int,
    val totalCount: Int,
    val attendancePercentage: Float
)
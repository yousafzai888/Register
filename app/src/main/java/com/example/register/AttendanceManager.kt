package com.example.register

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.text.SimpleDateFormat
import java.util.*

class AttendanceManager(
    private val context: Context,
    private val db: SQLiteDatabase
) {
    private val attendanceRepository = AttendanceRepository(db)
    private val settingsManager = SettingsManager(context)

    /**
     * Mark attendance for entire class at once
     * attendanceMap: Map of studentId -> status
     */
    fun markAttendanceForClass(
        classId: Int,
        attendanceMap: Map<Int, String>,
        date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    ) {
        db.beginTransaction()
        try {
            for ((studentId, status) in attendanceMap) {
                val fine = if (status == "Absent") settingsManager.finePerAbsentee else 0
                attendanceRepository.markAttendance(studentId, date, status, fine)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Calculate comprehensive attendance statistics
     */
    fun calculateAttendanceStats(classId: Int): AttendanceStats {
        return attendanceRepository.getClassAttendanceStats(classId)
    }

    /**
     * Get list of students with consecutive absents
     */
    fun getConsecutiveAbsenteeAlerts(classId: Int): List<AlertModel> {
        val alerts = ArrayList<AlertModel>()
        val studentRepository = StudentRepository(db)
        val students = studentRepository.getStudentsByClass(classId)
        val threshold = settingsManager.consecutiveAbsentThreshold

        for (student in students) {
            val consecutiveDays = attendanceRepository.getConsecutiveAbsentDays(student.id, threshold)
            if (consecutiveDays >= threshold) {
                alerts.add(
                    AlertModel(
                        studentId = student.id,
                        studentName = student.name,
                        alertType = "CONSECUTIVE_ABSENT",
                        message = "${student.name} has been absent for $consecutiveDays consecutive days",
                        severity = "HIGH",
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    )
                )
            }
        }

        return alerts
    }

    /**
     * Check if attendance should be marked today (considering skip days)
     */
    fun shouldMarkAttendanceToday(): Boolean {
        val calendar = Calendar.getInstance()
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)

        // Check if today is a skip day
        if (settingsManager.skipSunday && dayOfWeek == Calendar.SUNDAY) {
            return false
        }
        if (settingsManager.skipSaturday && dayOfWeek == Calendar.SATURDAY) {
            return false
        }

        return true
    }

    /**
     * Get today's attendance summary for a class
     */
    fun getTodayAttendanceSummary(classId: Int): AttendanceSummary {
        val (marked, present) = attendanceRepository.getTodayAttendance(classId)
        val total = StudentRepository(db).getStudentCount(classId)
        val pending = total - marked

        return AttendanceSummary(
            totalStudents = total,
            markedToday = marked,
            presentToday = present,
            absentToday = marked - present,
            pendingToday = pending,
            markedPercentage = if (total > 0) (marked.toFloat() / total.toFloat()) * 100 else 0f
        )
    }

    /**
     * Get attendance trend for a student (last N days)
     */
    fun getAttendanceTrend(studentId: Int, days: Int = 7): List<Pair<String, String>> {
        val trend = ArrayList<Pair<String, String>>()
        val records = attendanceRepository.getStudentAttendanceRecords(studentId)
        
        for (i in 0 until minOf(days, records.size)) {
            val record = records[i]
            trend.add(Pair(record.date, record.status))
        }

        return trend
    }

    /**
     * Generate attendance report text
     */
    fun generateAttendanceReport(classId: Int): String {
        val stats = calculateAttendanceStats(classId)
        val schoolName = settingsManager.schoolName
        val teacherName = settingsManager.teacherName
        val today = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

        return """
            ═══════════════════════════════════════════
            ATTENDANCE REPORT
            ═══════════════════════════════════════════
            School: $schoolName
            Teacher: $teacherName
            Date: $today
            ───────────────────────────────────────────
            Present: ${stats.presentCount}
            Absent: ${stats.absentCount}
            Leave: ${stats.leaveCount}
            Struck Off: ${stats.struckOffCount}
            ───────────────────────────────────────────
            Total Marked: ${stats.totalCount}
            Attendance Rate: ${String.format("%.1f", stats.attendancePercentage)}%
            ═══════════════════════════════════════════
        """.trimIndent()
    }
}

// Data classes for attendance management
data class AlertModel(
    val studentId: Int,
    val studentName: String,
    val alertType: String, // "CONSECUTIVE_ABSENT", "LOW_ATTENDANCE", etc.
    val message: String,
    val severity: String, // "LOW", "MEDIUM", "HIGH"
    val date: String
)

data class AttendanceSummary(
    val totalStudents: Int,
    val markedToday: Int,
    val presentToday: Int,
    val absentToday: Int,
    val pendingToday: Int,
    val markedPercentage: Float
)
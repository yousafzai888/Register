package com.example.register.domain.usecase

import com.example.register.AttendanceRepository
import com.example.register.ClassRepository
import com.example.register.DatabaseHelper
import com.example.register.StudentMonthlyStats
import com.example.register.domain.model.AttendanceReport
import com.example.register.domain.model.StudentStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Use case to generate attendance reports from local database without internet.
 */
class GetLocalReportUseCase(private val dbHelper: DatabaseHelper) {

    suspend fun execute(classId: Int, month: String): AttendanceReport = withContext(Dispatchers.IO) {
        val classRepo = ClassRepository(dbHelper.readableDatabase)
        val attendanceRepo = AttendanceRepository(dbHelper.readableDatabase)
        
        // 1. Fetch Class Name
        val className = classRepo.getClassById(classId)?.className ?: "Unknown Class"

        // 2. Fetch Students and their stats for the given month
        val studentStats = mutableListOf<StudentStats>()
        val records = attendanceRepo.getStudentStatsForMonth(classId, month)

        var totalPercent = 0.0
        for (record in records) {
            val presents = record.presents
            val absents = record.absents
            val total = record.totalMarked
            val percent = if (total > 0) (presents.toDouble() / total) * 100 else 100.0
            
            studentStats.add(StudentStats(
                studentName = record.name,
                rollNo = record.rollNo,
                presentCount = presents,
                absentCount = absents,
                attendancePercentage = percent
            ))
            totalPercent += percent
        }

        val avgAttendance = if (studentStats.isNotEmpty()) totalPercent / studentStats.size else 0.0

        AttendanceReport(
            className = className,
            dateRange = "Month: $month",
            totalStudents = studentStats.size,
            averageAttendance = avgAttendance,
            studentStats = studentStats
        )
    }
}

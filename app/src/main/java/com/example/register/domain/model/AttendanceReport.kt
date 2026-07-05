package com.example.register.domain.model

/**
 * Data model for attendance reports.
 */
data class AttendanceReport(
    val className: String,
    val dateRange: String,
    val totalStudents: Int,
    val averageAttendance: Double,
    val studentStats: List<StudentStats>
)

data class StudentStats(
    val studentName: String,
    val rollNo: String,
    val presentCount: Int,
    val absentCount: Int,
    val attendancePercentage: Double
)

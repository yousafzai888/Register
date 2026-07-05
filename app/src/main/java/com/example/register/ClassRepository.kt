package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

class ClassRepository(private val db: SQLiteDatabase) {

    data class ClassInfo(
        val id: Int,
        val name: String,
        val studentCount: Int,
        val todayAttendanceRate: Float
    )

    /**
     * Get all classes
     */
    fun getAllClasses(): List<ClassModel> {
        val classes = ArrayList<ClassModel>()
        val query = "SELECT * FROM classes ORDER BY class_name ASC"
        val cursor = db.rawQuery(query, null)
        
        while (cursor.moveToNext()) {
            classes.add(
                ClassModel(
                    id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    className = cursor.getString(cursor.getColumnIndexOrThrow("class_name")) ?: ""
                )
            )
        }
        cursor.close()
        return classes
    }

    /**
     * Get class by ID
     */
    fun getClassById(classId: Int): ClassModel? {
        val query = "SELECT * FROM classes WHERE id = ?"
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        
        if (cursor.moveToFirst()) {
            val classModel = ClassModel(
                id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                className = cursor.getString(cursor.getColumnIndexOrThrow("class_name")) ?: ""
            )
            cursor.close()
            return classModel
        }
        cursor.close()
        return null
    }

    /**
     * Add new class
     * Returns: class ID
     */
    fun addClass(className: String): Long {
        val values = ContentValues().apply {
            put("class_name", className)
        }
        return db.insert("classes", null, values)
    }

    /**
     * Update class name
     */
    fun updateClassName(classId: Int, newName: String): Int {
        val values = ContentValues().apply {
            put("class_name", newName)
        }
        return db.update("classes", values, "id = ?", arrayOf(classId.toString()))
    }

    /**
     * Delete class and cascade delete students and attendance
     */
    fun deleteClass(classId: Int): Boolean {
        return try {
            db.beginTransaction()
            // Delete all attendance records for students in this class
            db.delete("attendance", "student_id IN (SELECT id FROM students WHERE class_id = ?)", arrayOf(classId.toString()))
            // Delete all marks for students in this class
            db.delete("student_marks", "student_id IN (SELECT id FROM students WHERE class_id = ?)", arrayOf(classId.toString()))
            // Delete all payments
            db.delete("payments", "student_id IN (SELECT id FROM students WHERE class_id = ?)", arrayOf(classId.toString()))
            // Delete students
            db.delete("students", "class_id = ?", arrayOf(classId.toString()))
            // Delete subject settings
            db.delete("subject_settings", "class_id = ?", arrayOf(classId.toString()))
            // Delete class
            db.delete("classes", "id = ?", arrayOf(classId.toString()))
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Get class info with statistics
     */
    fun getClassInfo(classId: Int): ClassInfo? {
        val classModel = getClassById(classId) ?: return null
        
        val studentCount = StudentRepository(db).getStudentCount(classId)
        val stats = AttendanceRepository(db).getClassAttendanceStats(classId)
        
        return ClassInfo(
            id = classModel.id,
            name = classModel.className,
            studentCount = studentCount,
            todayAttendanceRate = stats.attendancePercentage
        )
    }

    /**
     * Get count of all classes
     */
    fun getClassCount(): Int {
        val query = "SELECT COUNT(*) FROM classes"
        val cursor = db.rawQuery(query, null)
        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0)
        }
        cursor.close()
        return count
    }
}

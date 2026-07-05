package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

class StudentRepository(private val db: SQLiteDatabase) {

    /**
     * Get all students in a class, ordered by roll number
     */
    fun getStudentsByClass(classId: Int): List<StudentModel> {
        val students = ArrayList<StudentModel>()
        val query = """
            SELECT s.*, c.class_name
            FROM students s
            JOIN classes c ON s.class_id = c.id
            WHERE s.class_id = ?
            ORDER BY CAST(s.roll_no AS INTEGER) ASC
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            students.add(
                StudentModel(
                    id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    rollNo = cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                    name = cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                    fatherName = cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                    admissionNo = cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                    classId = cursor.getInt(cursor.getColumnIndexOrThrow("class_id")),
                    className = cursor.getString(cursor.getColumnIndexOrThrow("class_name")),
                    contactNo = cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
                )
            )
        }
        cursor.close()
        return students
    }

    /**
     * Get student by ID
     */
    fun getStudentById(studentId: Int): StudentModel? {
        val query = "SELECT * FROM students WHERE id = ?"
        val cursor = db.rawQuery(query, arrayOf(studentId.toString()))
        
        if (cursor.moveToFirst()) {
            val student = StudentModel(
                id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                rollNo = cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                name = cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                fatherName = cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                admissionNo = cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                classId = cursor.getInt(cursor.getColumnIndexOrThrow("class_id")),
                contactNo = cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
            )
            cursor.close()
            return student
        }
        cursor.close()
        return null
    }

    /**
     * Add new student to a class
     * Returns: student ID if successful, -1 if failed
     */
    fun addStudent(classId: Int, student: StudentModel): Long {
        val values = ContentValues().apply {
            put("class_id", classId)
            put("roll_no", student.rollNo)
            put("name", student.name)
            put("father_name", student.fatherName)
            put("admission_no", student.admissionNo)
            put("contact_no", student.contactNo)
        }
        return db.insert("students", null, values)
    }

    /**
     * Update existing student
     * Returns: number of rows updated (0 or 1)
     */
    fun updateStudent(student: StudentModel): Int {
        val values = ContentValues().apply {
            put("name", student.name)
            put("father_name", student.fatherName)
            put("roll_no", student.rollNo)
            put("admission_no", student.admissionNo)
            put("contact_no", student.contactNo)
        }
        return db.update("students", values, "id = ?", arrayOf(student.id.toString()))
    }

    /**
     * Delete student and cascade delete related records
     */
    fun deleteStudent(studentId: Int): Boolean {
        return try {
            db.beginTransaction()
            db.delete("attendance", "student_id = ?", arrayOf(studentId.toString()))
            db.delete("payments", "student_id = ?", arrayOf(studentId.toString()))
            db.delete("student_marks", "student_id = ?", arrayOf(studentId.toString()))
            val rowsDeleted = db.delete("students", "id = ?", arrayOf(studentId.toString()))
            db.setTransactionSuccessful()
            rowsDeleted > 0
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Get next roll number for a class
     */
    fun getNextRollNo(classId: Int): String {
        var nextRoll = 1
        val query = "SELECT MAX(CAST(roll_no AS INTEGER)) FROM students WHERE class_id = ?"
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        if (cursor.moveToFirst()) {
            val maxRoll = cursor.getInt(0)
            if (maxRoll > 0) nextRoll = maxRoll + 1
        }
        cursor.close()
        return nextRoll.toString()
    }

    /**
     * Get total student count for a class
     */
    fun getStudentCount(classId: Int): Int {
        val query = "SELECT COUNT(*) FROM students WHERE class_id = ?"
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0)
        }
        cursor.close()
        return count
    }

    /**
     * Search students by name, roll no, or admission no
     */
    fun searchStudents(classId: Int, query: String): List<StudentModel> {
        val students = ArrayList<StudentModel>()
        val lowerQuery = "%${query.lowercase()}%"
        val sql = """
            SELECT s.*, c.class_name
            FROM students s
            JOIN classes c ON s.class_id = c.id
            WHERE s.class_id = ?
            AND (LOWER(s.name) LIKE ? OR LOWER(s.roll_no) LIKE ? OR LOWER(s.admission_no) LIKE ?)
            ORDER BY s.name ASC
        """.trimIndent()
        
        val cursor = db.rawQuery(sql, arrayOf(classId.toString(), lowerQuery, lowerQuery, lowerQuery))
        while (cursor.moveToNext()) {
            students.add(
                StudentModel(
                    id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    rollNo = cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                    name = cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                    fatherName = cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                    admissionNo = cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                    classId = cursor.getInt(cursor.getColumnIndexOrThrow("class_id")),
                    className = cursor.getString(cursor.getColumnIndexOrThrow("class_name")),
                    contactNo = cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
                )
            )
        }
        cursor.close()
        return students
    }

    /**
     * Get all students across all classes
     */
    fun getAllStudents(): List<StudentModel> {
        val students = ArrayList<StudentModel>()
        val query = """
            SELECT s.*, c.class_name
            FROM students s
            JOIN classes c ON s.class_id = c.id
            ORDER BY c.class_name, CAST(s.roll_no AS INTEGER) ASC
        """.trimIndent()
        
        val cursor = db.rawQuery(query, null)
        while (cursor.moveToNext()) {
            students.add(
                StudentModel(
                    id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    rollNo = cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                    name = cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                    fatherName = cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                    admissionNo = cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                    classId = cursor.getInt(cursor.getColumnIndexOrThrow("class_id")),
                    className = cursor.getString(cursor.getColumnIndexOrThrow("class_name")),
                    contactNo = cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
                )
            )
        }
        cursor.close()
        return students
    }
}
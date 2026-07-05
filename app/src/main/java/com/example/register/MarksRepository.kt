package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import com.example.register.StudentModel

class MarksRepository(private val db: SQLiteDatabase) {

    /**
     * Get last N tests for a class
     */
    fun getTestsForClass(classId: Int, limit: Int = 30): List<ViewTestMarksheetActivity.TestModel> {
        val tests = mutableListOf<ViewTestMarksheetActivity.TestModel>()
        val cursor = db.rawQuery("SELECT * FROM tests WHERE class_id = ? ORDER BY id DESC LIMIT ?", arrayOf(classId.toString(), limit.toString()))
        while (cursor.moveToNext()) {
            tests.add(0, ViewTestMarksheetActivity.TestModel(
                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("test_date")) ?: "",
                cursor.getDouble(cursor.getColumnIndexOrThrow("total_marks")),
                cursor.getString(cursor.getColumnIndexOrThrow("test_name")) ?: "Test"
            ))
        }
        cursor.close()
        return tests
    }

    /**
     * Get marks for a list of test IDs
     * Returns: Map<StudentId, Map<TestId, MarksObtained>>
     */
    fun getMarksForTests(testIds: List<Int>): Map<Int, MutableMap<Int, Double>> {
        val marksMap = mutableMapOf<Int, MutableMap<Int, Double>>()
        if (testIds.isEmpty()) return marksMap

        val ids = testIds.joinToString(",")
        val cursor = db.rawQuery("SELECT * FROM test_marks WHERE test_id IN ($ids)", null)
        while (cursor.moveToNext()) {
            val tId = cursor.getInt(cursor.getColumnIndexOrThrow("test_id"))
            val sId = cursor.getInt(cursor.getColumnIndexOrThrow("student_id"))
            val marks = cursor.getDouble(cursor.getColumnIndexOrThrow("marks_obtained"))
            marksMap.getOrPut(sId) { mutableMapOf() }[tId] = marks
        }
        cursor.close()
        return marksMap
    }

    /**
     * Delete a single test and its marks
     */
    fun deleteTest(testId: Int) {
        db.delete("tests", "id = ?", arrayOf(testId.toString()))
        db.delete("test_marks", "test_id = ?", arrayOf(testId.toString()))
    }

    /**
     * Update/Delete a student's mark for a specific test
     */
    fun updateStudentTestMark(studentId: Int, testId: Int, marks: Double?) {
        if (marks == null) {
            db.delete("test_marks", "test_id = ? AND student_id = ?", arrayOf(testId.toString(), studentId.toString()))
        } else {
            val values = ContentValues().apply {
                put("test_id", testId)
                put("student_id", studentId)
                put("marks_obtained", marks)
            }
            db.insertWithOnConflict("test_marks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    /**
     * Get number of tests recorded for a class
     */
    fun getTestCount(classId: Int): Int {
        val query = "SELECT COUNT(*) FROM tests WHERE class_id = ?"
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0)
        }
        cursor.close()
        return count
    }

    /**
     * Delete all marks for a specific semester and class
     */
    fun clearSemesterResults(classId: Int, semester: String) {
        db.delete("student_marks", "semester = ? AND student_id IN (SELECT id FROM students WHERE class_id = ?)", 
            arrayOf(semester, classId.toString()))
    }

    /**
     * Get list of semesters that have results for a specific class
     */
    fun getSemestersForClass(classId: Int): List<String> {
        val semesters = mutableListOf<String>()
        val query = """
            SELECT DISTINCT semester FROM student_marks 
            WHERE student_id IN (SELECT id FROM students WHERE class_id = ?) 
            ORDER BY semester ASC
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            semesters.add(cursor.getString(0))
        }
        cursor.close()
        return semesters
    }

    /**
     * Save a single test mark for a student
     */
    fun saveTestMark(testId: Long, studentId: Int, marks: Double) {
        val values = ContentValues().apply {
            put("test_id", testId)
            put("student_id", studentId)
            put("marks_obtained", marks)
        }
        db.insertWithOnConflict("test_marks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Save all test marks in a transaction
     */
    fun saveAllTestMarks(testId: Long, marksMap: Map<Int, Double>) {
        db.transaction {
            for ((sId, marks) in marksMap) {
                saveTestMark(testId, sId, marks)
            }
        }
    }

    /**
     * Save a single semester mark for a student and subject
     */
    fun saveSemesterMark(studentId: Int, semester: String, subjectIndex: Int, marks: Double) {
        db.delete("student_marks", "student_id = ? AND semester = ? AND subject_index = ?", 
            arrayOf(studentId.toString(), semester, subjectIndex.toString()))

        val v = ContentValues().apply {
            put("student_id", studentId)
            put("subject_index", subjectIndex)
            put("obtained_marks", marks)
            put("semester", semester)
        }
        db.insert("student_marks", null, v)
    }

    /**
     * Save all semester marks in a transaction
     */
    fun saveAllSemesterMarks(semester: String, studentList: List<StudentModel>, marksMap: Map<Int, DoubleArray>) {
        db.transaction {
            for (student in studentList) {
                val marks = marksMap[student.id] ?: continue
                for (i in marks.indices) {
                    val v = ContentValues().apply {
                        put("student_id", student.id)
                        put("subject_index", i)
                        put("obtained_marks", marks[i])
                        put("semester", semester)
                    }
                    db.insertWithOnConflict("student_marks", null, v, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
        }
    }

    /**
     * Load marks for a specific semester
     */
    fun getMarksForSemester(semester: String): Map<Int, DoubleArray> {
        val marksMap = mutableMapOf<Int, DoubleArray>()
        val cursor = db.rawQuery("SELECT * FROM student_marks WHERE semester = ?", arrayOf(semester))
        while (cursor.moveToNext()) {
            val sId = cursor.getInt(cursor.getColumnIndexOrThrow("student_id"))
            val sIdx = cursor.getInt(cursor.getColumnIndexOrThrow("subject_index"))
            val m = cursor.getDouble(cursor.getColumnIndexOrThrow("obtained_marks"))
            
            val studentMarks = marksMap.getOrPut(sId) { DoubleArray(12) { -1.0 } }
            if (sIdx in 0..11) {
                studentMarks[sIdx] = m
            }
        }
        cursor.close()
        return marksMap
    }

    /**
     * Create a new test and return its ID
     */
    fun createTest(classId: Int, testName: String, totalMarks: Double, date: String): Long {
        val values = ContentValues().apply {
            put("class_id", classId)
            put("test_date", date)
            put("total_marks", totalMarks)
            put("test_name", testName.ifEmpty { "Test" })
        }
        return db.insert("tests", null, values)
    }

    /**
     * Delete oldest tests if more than 30 exist for a class
     */
    fun cleanupOldTests(classId: Int, limit: Int = 30) {
        val cursor = db.rawQuery("SELECT id FROM tests WHERE class_id = ? ORDER BY id ASC", arrayOf(classId.toString()))
        if (cursor.count >= limit) {
            if (cursor.moveToFirst()) {
                val oldestId = cursor.getLong(0)
                db.delete("tests", "id = ?", arrayOf(oldestId.toString()))
                db.delete("test_marks", "test_id = ?", arrayOf(oldestId.toString()))
            }
        }
        cursor.close()
    }
}

package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

data class BookRecord(
    val studentId: Int,
    val studentName: String,
    val rollNo: String,
    var booksIssued: Int,
    var booksReturned: Int,
    var issueDate: String?,
    var returnDate: String?,
    var note: String? = null
)

class BookRepository(private val db: SQLiteDatabase) {

    fun getBookRecordsForClass(classId: Int, semester: String): List<BookRecord> {
        val list = mutableListOf<BookRecord>()
        val query = """
            SELECT s.id, s.name, s.roll_no, 
                   COALESCE(b.books_issued, 0), 
                   COALESCE(b.books_returned, 0),
                   b.issue_date, b.return_date,
                   b.note
            FROM students s
            LEFT JOIN book_distribution b ON s.id = b.student_id AND b.semester = ?
            WHERE s.class_id = ?
            ORDER BY CAST(s.roll_no AS INTEGER), s.roll_no
        """
        val cursor = db.rawQuery(query, arrayOf(semester, classId.toString()))
        while (cursor.moveToNext()) {
            list.add(BookRecord(
                studentId = cursor.getInt(0),
                studentName = cursor.getString(1),
                rollNo = cursor.getString(2),
                booksIssued = cursor.getInt(3),
                booksReturned = cursor.getInt(4),
                issueDate = cursor.getString(5),
                returnDate = cursor.getString(6),
                note = cursor.getString(7)
            ))
        }
        cursor.close()
        return list
    }

    fun updateBookRecord(record: BookRecord, semester: String) {
        val values = ContentValues().apply {
            put("student_id", record.studentId)
            put("semester", semester)
            put("books_issued", record.booksIssued)
            put("books_returned", record.booksReturned)
            put("issue_date", record.issueDate)
            put("return_date", record.returnDate)
            put("note", record.note)
        }
        
        db.replace("book_distribution", null, values)
    }
}

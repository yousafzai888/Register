package com.example.register.data.local.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * SQLite database helper for local storage and offline caching.
 */
class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "my_register.db", null, 18) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE classes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                class_name TEXT
            )
        """)
        db.execSQL("""
            CREATE TABLE students (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                roll_no TEXT,
                name TEXT,
                father_name TEXT,
                admission_no TEXT,
                contact_no TEXT,
                class_id INTEGER,
                FOREIGN KEY(class_id) REFERENCES classes(id)
            )
        """)
        db.execSQL("""
            CREATE TABLE attendance (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                student_id INTEGER,
                date TEXT,
                status TEXT,
                fine INTEGER DEFAULT 0,
                FOREIGN KEY(student_id) REFERENCES students(id)
            )
        """)
        // ... (rest of the schema is the same)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Upgrade logic remains consistent
    }

    fun getEditCount(classId: Int, date: String): Int {
        val db = this.readableDatabase
        val cursor = db.rawQuery("SELECT edit_count FROM attendance_locks WHERE class_id = ? AND date = ?", arrayOf(classId.toString(), date))
        var count = 0
        if (cursor.moveToFirst()) count = cursor.getInt(0)
        cursor.close()
        return count
    }

    fun incrementEditCount(classId: Int, date: String) {
        val db = this.writableDatabase
        db.execSQL("INSERT OR IGNORE INTO attendance_locks (class_id, date, edit_count) VALUES (?, ?, 0)", arrayOf(classId.toString(), date))
        db.execSQL("UPDATE attendance_locks SET edit_count = edit_count + 1 WHERE class_id = ? AND date = ?", arrayOf(classId.toString(), date))
    }
}

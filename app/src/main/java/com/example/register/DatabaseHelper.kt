package com.example.register

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "my_register.db", null, 24) {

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
        db.execSQL("""
            CREATE TABLE holidays (
                date TEXT PRIMARY KEY,
                reason TEXT
            )
        """)
        db.execSQL("""
            CREATE TABLE timetable (
                day TEXT,
                period INTEGER,
                class_info TEXT,
                subject_name TEXT,
                timing TEXT,
                PRIMARY KEY (day, period)
            )
        """)
        db.execSQL("""
            CREATE TABLE todos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                task TEXT,
                date TEXT,
                is_completed INTEGER,
                reminder_enabled INTEGER,
                reminder_time INTEGER
            )
        """)
        db.execSQL("""
            CREATE TABLE student_marks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                student_id INTEGER,
                semester TEXT,
                subject_index INTEGER,
                obtained_marks REAL,
                FOREIGN KEY(student_id) REFERENCES students(id)
            )
        """)
        db.execSQL("""
            CREATE TABLE subject_settings (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                class_id INTEGER,
                subject_index INTEGER,
                subject_name TEXT,
                max_marks INTEGER,
                FOREIGN KEY(class_id) REFERENCES classes(id)
            )
        """)
        db.execSQL("""
            CREATE TABLE attendance_locks (
                class_id INTEGER,
                date TEXT,
                edit_count INTEGER DEFAULT 0,
                PRIMARY KEY(class_id, date)
            )
        """)
        db.execSQL("""
            CREATE TABLE notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT,
                content TEXT,
                note_type TEXT,
                media_path TEXT,
                updated_at INTEGER
            )
        """)
        db.execSQL("""
            CREATE TABLE tests (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                class_id INTEGER,
                test_date TEXT,
                total_marks REAL,
                test_name TEXT,
                FOREIGN KEY(class_id) REFERENCES classes(id)
            )
        """)
        db.execSQL("""
            CREATE TABLE test_marks (
                test_id INTEGER,
                student_id INTEGER,
                marks_obtained REAL,
                PRIMARY KEY(test_id, student_id),
                FOREIGN KEY(test_id) REFERENCES tests(id),
                FOREIGN KEY(student_id) REFERENCES students(id)
            )
        """)
        
        db.execSQL("""
            CREATE TABLE payments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                student_id INTEGER,
                amount REAL,
                date TEXT,
                note TEXT,
                FOREIGN KEY(student_id) REFERENCES students(id)
            )
        """)
        
        createIndexes(db)
    }

    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_students_class ON students(class_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_attendance_student ON attendance(student_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_attendance_date ON attendance(date)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_timetable_day ON timetable(day)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_todos_date ON todos(date)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_marks_student ON student_marks(student_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_marks_semester ON student_marks(semester)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_subject_settings_class ON subject_settings(class_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_updated ON notes(updated_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_tests_class ON tests(class_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_payments_student ON payments(student_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 14) {
            db.execSQL("CREATE TABLE IF NOT EXISTS classes (id INTEGER PRIMARY KEY AUTOINCREMENT, class_name TEXT)")
            db.execSQL("CREATE TABLE IF NOT EXISTS students (id INTEGER PRIMARY KEY AUTOINCREMENT, roll_no TEXT, name TEXT, father_name TEXT, admission_no TEXT, contact_no TEXT, class_id INTEGER)")
            db.execSQL("CREATE TABLE IF NOT EXISTS attendance (id INTEGER PRIMARY KEY AUTOINCREMENT, student_id INTEGER, date TEXT, status TEXT, fine INTEGER DEFAULT 0)")
            db.execSQL("CREATE TABLE IF NOT EXISTS holidays (date TEXT PRIMARY KEY, reason TEXT)")
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS timetable (
                    day TEXT,
                    period INTEGER,
                    class_info TEXT,
                    timing TEXT,
                    PRIMARY KEY (day, period)
                )
            """)
            try {
                db.execSQL("ALTER TABLE timetable ADD COLUMN subject_name TEXT")
            } catch (e: Exception) {}
        }
        if (oldVersion < 15) {
            // Ensure all columns exist for version 15
            try { db.execSQL("ALTER TABLE students ADD COLUMN father_name TEXT") } catch (e: Exception) {}
            try { db.execSQL("ALTER TABLE students ADD COLUMN admission_no TEXT") } catch (e: Exception) {}
            try { db.execSQL("ALTER TABLE students ADD COLUMN contact_no TEXT") } catch (e: Exception) {}
            try { db.execSQL("ALTER TABLE attendance ADD COLUMN fine INTEGER DEFAULT 0") } catch (e: Exception) {}
        }
        if (oldVersion < 16) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS todos (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task TEXT,
                    date TEXT,
                    is_completed INTEGER,
                    reminder_enabled INTEGER,
                    reminder_time INTEGER
                )
            """)
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_todos_date ON todos(date)")
        }
        if (oldVersion < 17) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS student_marks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    student_id INTEGER,
                    semester TEXT,
                    subject_index INTEGER,
                    obtained_marks REAL
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS subject_settings (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    class_id INTEGER,
                    subject_index INTEGER,
                    subject_name TEXT,
                    max_marks INTEGER
                )
            """)
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_marks_student ON student_marks(student_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_marks_semester ON student_marks(semester)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_subject_settings_class ON subject_settings(class_id)")
        }
        if (oldVersion < 18) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS attendance_locks (
                    class_id INTEGER,
                    date TEXT,
                    edit_count INTEGER DEFAULT 0,
                    PRIMARY KEY(class_id, date)
                )
            """)
        }
        if (oldVersion < 19) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS notes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT,
                    content TEXT,
                    note_type TEXT,
                    media_path TEXT,
                    updated_at INTEGER
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS tests (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    class_id INTEGER,
                    test_date TEXT,
                    total_marks REAL,
                    test_name TEXT,
                    FOREIGN KEY(class_id) REFERENCES classes(id)
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS test_marks (
                    test_id INTEGER,
                    student_id INTEGER,
                    marks_obtained REAL,
                    PRIMARY KEY(test_id, student_id),
                    FOREIGN KEY(test_id) REFERENCES tests(id),
                    FOREIGN KEY(student_id) REFERENCES students(id)
                )
            """)
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_updated ON notes(updated_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tests_class ON tests(class_id)")
        }
        if (oldVersion < 24) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS payments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    student_id INTEGER,
                    amount REAL,
                    date TEXT,
                    note TEXT,
                    FOREIGN KEY(student_id) REFERENCES students(id)
                )
            """)
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_payments_student ON payments(student_id)")
        }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Do nothing to allow downgrade without crash
    }

    fun getEditCount(classId: Int, date: String): Int {
        val db = this.readableDatabase
        val cursor = db.rawQuery("SELECT edit_count FROM attendance_locks WHERE class_id = ? AND date = ?", arrayOf(classId.toString(), date))
        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0)
        }
        cursor.close()
        return count
    }

    fun incrementEditCount(classId: Int, date: String) {
        val db = this.writableDatabase
        db.execSQL("INSERT OR IGNORE INTO attendance_locks (class_id, date, edit_count) VALUES (?, ?, 0)", arrayOf(classId.toString(), date))
        db.execSQL("UPDATE attendance_locks SET edit_count = edit_count + 1 WHERE class_id = ? AND date = ?", arrayOf(classId.toString(), date))
    }

    fun getDailyStatsForClass(classId: Int, date: String): Map<String, Int> {
        val stats = mutableMapOf<String, Int>()
        val db = this.readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT status, COUNT(*) 
            FROM attendance 
            JOIN students ON attendance.student_id = students.id 
            WHERE students.class_id = ? AND attendance.date = ? 
            GROUP BY status
            """,
            arrayOf(classId.toString(), date)
        )
        
        while (cursor.moveToNext()) {
            val status = cursor.getString(0)
            val count = cursor.getInt(1)
            stats[status] = count
        }
        cursor.close()
        return stats
    }
}

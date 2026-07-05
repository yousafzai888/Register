package com.example.register

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import androidx.appcompat.app.AppCompatActivity

class TestProgressReportActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private var classId: Int = -1
    private var className: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_test_progress_report)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME") ?: ""

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Progress Report: $className"

        dbHelper = DatabaseHelper(this)
        analyzeProgress()
    }

    private fun analyzeProgress() {
        val goodStudents = mutableListOf<String>()
        val weakStudents = mutableListOf<String>()

        val db = dbHelper.readableDatabase
        
        val query = """
            SELECT s.name, s.roll_no, 
            SUM(tm.marks_obtained) as obt, 
            SUM(t.total_marks) as total
            FROM students s
            JOIN test_marks tm ON s.id = tm.student_id
            JOIN tests t ON tm.test_id = t.id
            WHERE s.class_id = ?
            GROUP BY s.id
        """
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            val name = cursor.getString(0)
            val roll = cursor.getString(1)
            val obt = cursor.getDouble(2)
            val total = cursor.getDouble(3)
            
            val percentage = if (total > 0) (obt / total) * 100 else 0.0
            val info = "Roll $roll: $name (${String.format("%.1f%%", percentage)})"
            
            if (percentage >= 80.0) {
                goodStudents.add(info)
            } else if (percentage < 40.0) {
                weakStudents.add(info)
            }
        }
        cursor.close()

        findViewById<ListView>(R.id.listGoodStudents).adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, goodStudents)
        findViewById<ListView>(R.id.listWeakStudents).adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, weakStudents)
    }
}
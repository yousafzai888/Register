package com.example.register

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.MaterialToolbar

class PunctualityReportActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var tablePunctuality: TableLayout
    private var classId: Int = -1
    private var className: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_punctuality_report)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME") ?: "Class"

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Punctuality: $className"

        dbHelper = DatabaseHelper(this)
        tablePunctuality = findViewById(R.id.tablePunctuality)

        loadPunctualityData()
    }

    private fun loadPunctualityData() {
        tablePunctuality.removeAllViews()
        val db = dbHelper.readableDatabase

        // Header Row
        val headerRow = TableRow(this)
        headerRow.addView(createTextView("Roll", true))
        headerRow.addView(createTextView("Student Name", true))
        headerRow.addView(createTextView("Presents", true))
        headerRow.addView(createTextView("Absents", true))
        headerRow.addView(createTextView("Leaves", true))
        headerRow.addView(createTextView("Percentage", true))
        headerRow.addView(createTextView("Status", true))
        tablePunctuality.addView(headerRow)

        // Query students and their attendance counts
        val query = """
            SELECT s.roll_no, s.name, s.id,
            SUM(CASE WHEN a.status = 'Present' THEN 1 ELSE 0 END) as p_count,
            SUM(CASE WHEN a.status = 'Absent' THEN 1 ELSE 0 END) as a_count,
            SUM(CASE WHEN a.status = 'Leave' THEN 1 ELSE 0 END) as l_count,
            COUNT(a.status) as total_marked
            FROM students s
            LEFT JOIN attendance a ON s.id = a.student_id
            WHERE s.class_id = ?
            GROUP BY s.id
            ORDER BY CAST(s.roll_no AS INTEGER) ASC
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(classId.toString()))

        while (cursor.moveToNext()) {
            val roll = cursor.getString(0) ?: ""
            val name = cursor.getString(1) ?: ""
            val p = cursor.getInt(3)
            val a = cursor.getInt(4)
            val l = cursor.getInt(5)
            val total = cursor.getInt(6)

            val percentage = if (total > 0) (p.toFloat() / total.toFloat()) * 100 else 100f
            
            val row = TableRow(this)
            row.addView(createTextView(roll, false))
            row.addView(createTextView(name, false))
            row.addView(createTextView(p.toString(), false))
            row.addView(createTextView(a.toString(), false))
            row.addView(createTextView(l.toString(), false))
            row.addView(createTextView(String.format("%.1f%%", percentage), false))

            val statusText = when {
                percentage >= 100 -> "Outstanding"
                percentage >= 90 -> "Excellent"
                percentage >= 80 -> "Good"
                percentage >= 70 -> "Average"
                else -> "Poor"
            }
            row.addView(createTextView(statusText, false))
            
            tablePunctuality.addView(row)
        }
        cursor.close()
    }

    private fun createTextView(text: String, isHeader: Boolean): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setPadding(24, 24, 24, 24)
        tv.gravity = Gravity.CENTER
        
        // Use theme-aware text color instead of hardcoded Color.BLACK
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        
        if (isHeader) {
            tv.setBackgroundColor(ContextCompat.getColor(this, R.color.gray_medium))
            tv.setTypeface(null, Typeface.BOLD)
        } else {
            tv.setBackgroundResource(R.drawable.cell_border)
        }
        return tv
    }
}

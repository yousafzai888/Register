package com.example.register

import android.content.ContentValues
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class TimetableActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var tableLayout: TableLayout
    private val days = arrayOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val timetableData = mutableMapOf<String, TimetableEntry>() // Key: "Day_Period"

    data class TimetableEntry(val classInfo: String, val subjectName: String, val timing: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_timetable)

        dbHelper = DatabaseHelper(this)
        tableLayout = findViewById(R.id.tableTimetable)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        loadTimetableData()
        populateTable()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add("Copy Monday to Week")
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.title == "Copy Monday to Week") {
            showCopyConfirmationDialog()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun showCopyConfirmationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Confirm Copy")
            .setMessage("This will copy Monday's timetable to Tuesday, Wednesday, and Thursday. Friday will only receive Periods 1 to 5. Saturday will not be changed. Continue?")
            .setPositiveButton("Confirm") { _, _ ->
                copyMondayToWeek()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun copyMondayToWeek() {
        for (period in 1..8) {
            val mondayEntry = timetableData["Monday_$period"] ?: TimetableEntry("", "", "")
            
            // Tue, Wed, Thu (Periods 1-8)
            saveCellData("Tuesday", period, mondayEntry.classInfo, mondayEntry.subjectName, mondayEntry.timing)
            saveCellData("Wednesday", period, mondayEntry.classInfo, mondayEntry.subjectName, mondayEntry.timing)
            saveCellData("Thursday", period, mondayEntry.classInfo, mondayEntry.subjectName, mondayEntry.timing)
            
            // Fri (Periods 1-5)
            if (period <= 5) {
                saveCellData("Friday", period, mondayEntry.classInfo, mondayEntry.subjectName, mondayEntry.timing)
            }
        }
        
        loadTimetableData()
        populateTable()
        Toast.makeText(this, "Monday's timetable copied successfully.", Toast.LENGTH_SHORT).show()
    }

    private fun loadTimetableData() {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM timetable", null)
        while (cursor.moveToNext()) {
            val day = cursor.getString(cursor.getColumnIndexOrThrow("day"))
            val period = cursor.getInt(cursor.getColumnIndexOrThrow("period"))
            val classInfo = cursor.getString(cursor.getColumnIndexOrThrow("class_info")) ?: ""
            val subjectName = cursor.getString(cursor.getColumnIndexOrThrow("subject_name")) ?: ""
            val timing = cursor.getString(cursor.getColumnIndexOrThrow("timing")) ?: ""
            timetableData["${day}_$period"] = TimetableEntry(classInfo, subjectName, timing)
        }
        cursor.close()
    }

    private fun populateTable() {
        tableLayout.removeAllViews()
        
        // Add Header Row programmatically
        val headerRow = TableRow(this).apply {
            layoutParams = TableLayout.LayoutParams(TableLayout.LayoutParams.WRAP_CONTENT, TableLayout.LayoutParams.WRAP_CONTENT)
            setPadding(1, 1, 1, 1)
            setBackgroundColor(ContextCompat.getColor(this@TimetableActivity, R.color.divider))
        }

        val headerText = arrayOf("Period / Day", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        for (text in headerText) {
            val tv = TextView(this).apply {
                this.text = text
                setPadding(8.dpToPx(), 12.dpToPx(), 8.dpToPx(), 12.dpToPx())
                gravity = Gravity.CENTER
                setBackgroundColor(ContextCompat.getColor(this@TimetableActivity, R.color.card_bg))
                layoutParams = TableRow.LayoutParams(if (text == headerText[0]) 100.dpToPx() else 120.dpToPx(), TableRow.LayoutParams.MATCH_PARENT).apply { setMargins(1, 1, 1, 1) }
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@TimetableActivity, R.color.text_primary))
            }
            headerRow.addView(tv)
        }
        tableLayout.addView(headerRow)

        for (period in 1..8) {
            val row = TableRow(this).apply {
                layoutParams = TableLayout.LayoutParams(TableLayout.LayoutParams.WRAP_CONTENT, TableLayout.LayoutParams.WRAP_CONTENT)
                setPadding(1, 1, 1, 1)
                setBackgroundColor(ContextCompat.getColor(this@TimetableActivity, R.color.divider))
            }

            // Period Column
            val tvPeriod = TextView(this).apply {
                text = "Period $period"
                setPadding(16, 24, 16, 24)
                gravity = Gravity.CENTER
                setBackgroundColor(ContextCompat.getColor(this@TimetableActivity, R.color.card_bg))
                layoutParams = TableRow.LayoutParams(100.dpToPx(), TableRow.LayoutParams.MATCH_PARENT).apply { setMargins(1, 1, 1, 1) }
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@TimetableActivity, R.color.text_primary))
            }
            row.addView(tvPeriod)

            // Days Columns
            for (day in days) {
                val data = timetableData["${day}_$period"]
                val cellLayout = LayoutInflater.from(this).inflate(R.layout.item_timetable_cell, row, false) as LinearLayout
                val tvClass = cellLayout.findViewById<TextView>(R.id.tvClassInfo)
                val tvSubject = cellLayout.findViewById<TextView>(R.id.tvSubjectName)
                val tvTiming = cellLayout.findViewById<TextView>(R.id.tvTiming)

                tvClass.text = data?.classInfo?.ifEmpty { "FREE" } ?: "FREE"
                tvSubject.text = data?.subjectName ?: ""
                tvTiming.text = data?.timing?.ifEmpty { "--:--" } ?: "--:--"

                cellLayout.setOnClickListener {
                    showEditDialog(day, period, tvClass, tvSubject, tvTiming)
                }
                
                cellLayout.setBackgroundColor(ContextCompat.getColor(this, R.color.card_bg))
                cellLayout.layoutParams = TableRow.LayoutParams(120.dpToPx(), TableRow.LayoutParams.MATCH_PARENT).apply { setMargins(1, 1, 1, 1) }
                row.addView(cellLayout)
            }

            tableLayout.addView(row)
        }
    }

    private fun showEditDialog(day: String, period: Int, tvClass: TextView, tvSubject: TextView, tvTiming: TextView) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_timetable, null)
        val etClass = dialogView.findViewById<EditText>(R.id.etClassInfo)
        val etSubject = dialogView.findViewById<EditText>(R.id.etSubjectName)
        val etTiming = dialogView.findViewById<EditText>(R.id.etTiming)

        val currentData = timetableData["${day}_$period"]
        etClass.setText(currentData?.classInfo ?: "")
        etSubject.setText(currentData?.subjectName ?: "")
        etTiming.setText(currentData?.timing ?: "")

        AlertDialog.Builder(this)
            .setTitle("Edit $day - Period $period")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newClass = etClass.text.toString().trim()
                val newSubject = etSubject.text.toString().trim()
                val newTiming = etTiming.text.toString().trim()
                
                saveCellData(day, period, newClass, newSubject, newTiming)
                
                tvClass.text = newClass.ifEmpty { "FREE" }
                tvSubject.text = newSubject
                tvTiming.text = newTiming.ifEmpty { "--:--" }
                
                timetableData["${day}_$period"] = TimetableEntry(newClass, newSubject, newTiming)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveCellData(day: String, period: Int, classInfo: String, subjectName: String, timing: String) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("day", day)
            put("period", period)
            put("class_info", classInfo)
            put("subject_name", subjectName)
            put("timing", timing)
        }
        db.replace("timetable", null, values)
    }

    private fun Int.dpToPx(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }
}

package com.example.register

import android.content.ContentValues
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import java.io.File
import java.io.FileOutputStream

class ViewTestMarksheetActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var tableResult: TableLayout
    private var classId: Int = -1
    private var className: String = ""
    private val studentList = mutableListOf<StudentModel>()
    private val testList = mutableListOf<TestModel>()
    private val marksMap = mutableMapOf<Int, MutableMap<Int, Double>>() // studentId -> {testId -> marks}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_view_test_marksheet)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME") ?: ""

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Test Marksheet: $className"

        dbHelper = DatabaseHelper(this)
        tableResult = findViewById(R.id.tableResult)
        
        findViewById<Button>(R.id.btnPrint).setOnClickListener { createPdf() }

        loadData()
        buildTable()
    }

    private fun loadData() {
        studentList.clear()
        testList.clear()
        marksMap.clear()

        val db = dbHelper.readableDatabase
        
        // Load Students
        val sCursor = db.rawQuery("SELECT * FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
        while (sCursor.moveToNext()) {
            val sId = sCursor.getInt(sCursor.getColumnIndexOrThrow("id"))
            studentList.add(StudentModel(
                sId,
                sCursor.getString(sCursor.getColumnIndexOrThrow("roll_no")) ?: "",
                sCursor.getString(sCursor.getColumnIndexOrThrow("name")) ?: "",
                sCursor.getString(sCursor.getColumnIndexOrThrow("father_name")) ?: "",
                "", classId, null, null
            ))
            marksMap[sId] = mutableMapOf()
        }
        sCursor.close()

        // Load Last 30 Tests
        val tCursor = db.rawQuery("SELECT * FROM tests WHERE class_id = ? ORDER BY id DESC LIMIT 30", arrayOf(classId.toString()))
        while (tCursor.moveToNext()) {
            testList.add(0, TestModel(
                tCursor.getInt(tCursor.getColumnIndexOrThrow("id")),
                tCursor.getString(tCursor.getColumnIndexOrThrow("test_date")) ?: "",
                tCursor.getDouble(tCursor.getColumnIndexOrThrow("total_marks")),
                tCursor.getString(tCursor.getColumnIndexOrThrow("test_name")) ?: "Test"
            ))
        }
        tCursor.close()

        // Load Marks
        if (testList.isNotEmpty()) {
            val testIds = testList.map { it.id }.joinToString(",")
            val mCursor = db.rawQuery("SELECT * FROM test_marks WHERE test_id IN ($testIds)", null)
            while (mCursor.moveToNext()) {
                val tId = mCursor.getInt(mCursor.getColumnIndexOrThrow("test_id"))
                val sId = mCursor.getInt(mCursor.getColumnIndexOrThrow("student_id"))
                val marks = mCursor.getDouble(mCursor.getColumnIndexOrThrow("marks_obtained"))
                marksMap[sId]?.put(tId, marks)
            }
            mCursor.close()
        }
    }

    private fun buildTable() {
        tableResult.removeAllViews()
        if (testList.isEmpty()) {
            val tv = TextView(this)
            tv.text = "No tests recorded yet."
            tv.setPadding(20, 20, 20, 20)
            tableResult.addView(tv)
            return
        }

        val headerRow = TableRow(this)
        headerRow.addView(createTextView("Roll", true))
        headerRow.addView(createTextView("Student Name", true))
        
        for (test in testList) {
            val totalMarksDisplay = if (test.totalMarks % 1.0 == 0.0) test.totalMarks.toInt().toString() else test.totalMarks.toString()
            val headerDisplay = "${test.name}\n(${totalMarksDisplay})"
            val tv = createTextView(headerDisplay, true)
            tv.setOnClickListener { confirmDeleteTest(test) }
            headerRow.addView(tv)
        }
        headerRow.addView(createTextView("Total %", true))
        tableResult.addView(headerRow)

        for (student in studentList) {
            val row = TableRow(this)
            row.addView(createTextView(student.rollNo, false))
            row.addView(createTextView(student.name, false))

            var totalObtained = 0.0
            var totalPossible = 0.0

            for (test in testList) {
                val marks = marksMap[student.id]?.get(test.id)
                val display = if (marks != null) {
                    if (marks % 1.0 == 0.0) marks.toInt().toString() else marks.toString()
                } else "-"
                val tvMarks = createTextView(display, false)
                tvMarks.setOnClickListener { showEditSingleMarkDialog(student, test) }
                row.addView(tvMarks)
                
                if (marks != null) {
                    totalObtained += marks
                    totalPossible += test.totalMarks
                }
            }

            val percentage = if (totalPossible > 0) (totalObtained / totalPossible) * 100 else 0.0
            row.addView(createTextView(String.format("%.1f%%", percentage), false))
            tableResult.addView(row)
        }
    }

    private fun showEditSingleMarkDialog(student: StudentModel, test: TestModel) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_enter_marks, null)
        val tvStudentInfo = dialogView.findViewById<TextView>(R.id.tvStudentInfo)
        val tvSubjectInfo = dialogView.findViewById<TextView>(R.id.tvSubjectInfo)
        val etObtainedMarks = dialogView.findViewById<TextInputEditText>(R.id.etObtainedMarks)

        tvStudentInfo.text = "Roll No: ${student.rollNo}\n${student.name}"
        val totalMarksDisplay = if (test.totalMarks % 1.0 == 0.0) test.totalMarks.toInt().toString() else test.totalMarks.toString()
        tvSubjectInfo.text = "Edit ${test.name} Marks (Max: $totalMarksDisplay)"
        
        val currentMarks = marksMap[student.id]?.get(test.id)
        if (currentMarks != null) {
            etObtainedMarks.setText(if (currentMarks % 1.0 == 0.0) currentMarks.toInt().toString() else currentMarks.toString())
        }

        AlertDialog.Builder(this)
            .setTitle("Edit Marks")
            .setView(dialogView)
            .setPositiveButton("Update") { _, _ ->
                val obtStr = etObtainedMarks.text.toString()
                val obt = if (obtStr.isEmpty()) null else obtStr.toDoubleOrNull()
                updateStudentMark(student.id, test.id, obt)
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Clear") { _, _ -> updateStudentMark(student.id, test.id, null) }
            .show()
    }

    private fun updateStudentMark(studentId: Int, testId: Int, marks: Double?) {
        val db = dbHelper.writableDatabase
        if (marks == null) {
            db.delete("test_marks", "test_id = ? AND student_id = ?", arrayOf(testId.toString(), studentId.toString()))
        } else {
            val values = ContentValues().apply {
                put("test_id", testId)
                put("student_id", studentId)
                put("marks_obtained", marks)
            }
            db.insertWithOnConflict("test_marks", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        }
        loadData()
        buildTable()
    }

    private fun confirmDeleteTest(test: TestModel) {
        AlertDialog.Builder(this)
            .setTitle("Delete Test?")
            .setMessage("Are you sure you want to delete '${test.name}' recorded on ${test.date}?")
            .setPositiveButton("Delete") { _, _ ->
                val db = dbHelper.writableDatabase
                db.delete("tests", "id = ?", arrayOf(test.id.toString()))
                db.delete("test_marks", "test_id = ?", arrayOf(test.id.toString()))
                loadData()
                buildTable()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun createTextView(text: String, isHeader: Boolean): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setPadding(12, 12, 12, 12)
        tv.gravity = Gravity.CENTER
        val isDarkMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        tv.setTextColor(if (isDarkMode) Color.WHITE else Color.BLACK)
        if (isHeader) {
            tv.setBackgroundColor(if (isDarkMode) Color.DKGRAY else Color.LTGRAY)
            tv.setTypeface(null, android.graphics.Typeface.BOLD)
        } else {
            tv.setBackgroundResource(R.drawable.cell_border)
        }
        return tv
    }

    private fun createPdf() {
        if (testList.isEmpty()) return
        val settings = SettingsManager(this)
        val pdfDocument = PdfDocument()
        val paint = Paint()
        val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        
        val pageWidth = 1000
        val pageHeight = 1400
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        canvas.drawText(settings.schoolName, 500f, 50f, titlePaint)
        titlePaint.textSize = 14f
        canvas.drawText("Tests Marksheet - Class: $className", 500f, 80f, titlePaint)

        paint.textSize = 10f
        var y = 130f
        var x = 20f
        
        // Draw Header
        canvas.drawText("Roll", x, y, paint); x += 40f
        canvas.drawText("Name", x, y, paint); x += 120f
        for (test in testList) {
            val displayName = if (test.name.length > 8) test.name.substring(0, 6) + ".." else test.name
            canvas.drawText(displayName, x, y, paint); x += 50f
        }
        canvas.drawText("%", x, y, paint)
        
        y += 10f
        canvas.drawLine(20f, y, 980f, y, paint)
        y += 20f

        for (student in studentList) {
            x = 20f
            canvas.drawText(student.rollNo, x, y, paint); x += 40f
            val displayName = if (student.name.length > 15) student.name.substring(0, 13) + ".." else student.name
            canvas.drawText(displayName, x, y, paint); x += 120f
            
            var totalObt = 0.0
            var totalPos = 0.0
            for (test in testList) {
                val marks = marksMap[student.id]?.get(test.id)
                val display = if (marks != null) {
                    if (marks % 1.0 == 0.0) marks.toInt().toString() else marks.toString()
                } else "-"
                canvas.drawText(display, x, y, paint); x += 50f
                if (marks != null) { totalObt += marks; totalPos += test.totalMarks }
            }
            val per = if (totalPos > 0) (totalObt/totalPos)*100 else 0.0
            canvas.drawText(String.format("%.1f", per), x, y, paint)
            y += 25f
        }

        pdfDocument.finishPage(page)
        val file = FileExportUtils.getExportFile(this, "Tests_Marksheet_$className", "pdf")
        try {
            pdfDocument.writeTo(FileOutputStream(file))
            Toast.makeText(this, "PDF Saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(this, file)
        } catch (e: Exception) {
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally { pdfDocument.close() }
    }

    data class TestModel(val id: Int, val date: String, val totalMarks: Double, val name: String)
}
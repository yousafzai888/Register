package com.example.register

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import androidx.core.content.ContextCompat
import java.util.*

class ViewResultsActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var tableResult: TableLayout
    private lateinit var spinnerSemester: Spinner
    private lateinit var layoutEmpty: View
    private lateinit var layoutSemesterSelection: View
    private lateinit var scrollResult: View
    
    private var classId: Int = -1
    private var className: String = ""
    private val subjectNames = Array(12) { "Subject ${it + 1}" }
    private val maxMarks = IntArray(12) { 100 }
    private val studentList = mutableListOf<StudentModel>()
    private val marksMap = mutableMapOf<Int, DoubleArray>() // studentId -> obtainedMarks[12]
    private var semesterList = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_view_results)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME") ?: "Class"

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Results: $className"

        dbHelper = DatabaseHelper(this)
        tableResult = findViewById(R.id.tableResult)
        spinnerSemester = findViewById(R.id.spinnerSemester)
        layoutEmpty = findViewById(R.id.layoutEmpty)
        layoutSemesterSelection = findViewById(R.id.layoutSemesterSelection)
        scrollResult = findViewById(R.id.scrollResult)
        val btnPrint = findViewById<Button>(R.id.btnPrintResult)

        loadSemesters()
        loadSubjectSettings()

        spinnerSemester.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                loadResultsForSemester(semesterList[position])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnPrint.setOnClickListener {
            val semester = spinnerSemester.selectedItem?.toString()
            if (semester != null) {
                generateResultPdf(semester)
            }
        }

        val autoPrint = intent.getBooleanExtra("AUTO_PRINT", false)
        val targetSemester = intent.getStringExtra("SEMESTER")
        if (autoPrint && targetSemester != null) {
            // Need to wait for semesters to load or just find it in the list
            spinnerSemester.post {
                val index = semesterList.indexOf(targetSemester)
                if (index != -1) {
                    spinnerSemester.setSelection(index)
                    generateResultPdf(targetSemester)
                }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (semesterList.isNotEmpty()) {
            menu.add(Menu.NONE, 1, Menu.NONE, "Clear Result")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            menu.add(Menu.NONE, 2, Menu.NONE, "Print Subject Award List")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            1 -> {
                showClearResultConfirmDialog()
                true
            }
            2 -> {
                showSubjectSelectionForAwardList()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showSubjectSelectionForAwardList() {
        val semester = spinnerSemester.selectedItem?.toString() ?: return
        
        AlertDialog.Builder(this)
            .setTitle("Select Subject")
            .setItems(subjectNames) { _, which ->
                val reportGenerator = ReportGenerator(this, dbHelper.readableDatabase)
                reportGenerator.generateSubjectAwardListPdf(classId, semester, which, subjectNames[which], maxMarks[which])
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showClearResultConfirmDialog() {
        val semester = spinnerSemester.selectedItem?.toString() ?: return
        
        AlertDialog.Builder(this)
            .setTitle("Clear Result")
            .setMessage("Are you sure you want to permanently delete the result for '$semester'? This action cannot be undone.")
            .setPositiveButton("Clear") { _, _ ->
                clearResult(semester)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun clearResult(semester: String) {
        val db = dbHelper.writableDatabase
        // Delete marks for this class and semester
        db.delete("student_marks", "semester = ? AND student_id IN (SELECT id FROM students WHERE class_id = ?)", 
            arrayOf(semester, classId.toString()))
        
        Toast.makeText(this, "Result for $semester cleared", Toast.LENGTH_SHORT).show()
        loadSemesters()
        invalidateOptionsMenu()
    }

    private fun loadSemesters() {
        semesterList.clear()
        val db = dbHelper.readableDatabase
        // Only show semesters that have data for THIS specific class
        val query = """
            SELECT DISTINCT semester FROM student_marks 
            WHERE student_id IN (SELECT id FROM students WHERE class_id = ?) 
            ORDER BY semester ASC
        """.trimIndent()
        
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            semesterList.add(cursor.getString(0))
        }
        cursor.close()

        if (semesterList.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            layoutSemesterSelection.visibility = View.GONE
            scrollResult.visibility = View.GONE
        } else {
            layoutEmpty.visibility = View.GONE
            layoutSemesterSelection.visibility = View.VISIBLE
            scrollResult.visibility = View.VISIBLE
            
            val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, semesterList)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spinnerSemester.adapter = adapter
        }
        invalidateOptionsMenu()
    }

    private fun loadSubjectSettings() {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM subject_settings WHERE class_id = ?", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            val idx = cursor.getInt(cursor.getColumnIndexOrThrow("subject_index"))
            if (idx in 0..11) {
                subjectNames[idx] = cursor.getString(cursor.getColumnIndexOrThrow("subject_name")) ?: "Subject ${idx + 1}"
                maxMarks[idx] = cursor.getInt(cursor.getColumnIndexOrThrow("max_marks"))
            }
        }
        cursor.close()
    }

    private fun loadResultsForSemester(semester: String) {
        studentList.clear()
        marksMap.clear()
        val db = dbHelper.readableDatabase

        // Load students first
        val sCursor = db.rawQuery("SELECT * FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
        while (sCursor.moveToNext()) {
            val student = StudentModel(
                sCursor.getInt(sCursor.getColumnIndexOrThrow("id")),
                sCursor.getString(sCursor.getColumnIndexOrThrow("roll_no")) ?: "",
                sCursor.getString(sCursor.getColumnIndexOrThrow("name")) ?: "",
                sCursor.getString(sCursor.getColumnIndexOrThrow("father_name")) ?: "",
                sCursor.getString(sCursor.getColumnIndexOrThrow("admission_no")) ?: "",
                classId,
                null,
                sCursor.getString(sCursor.getColumnIndexOrThrow("contact_no"))
            )
            studentList.add(student)
            marksMap[student.id] = DoubleArray(12) { -1.0 }
        }
        sCursor.close()

        // Load marks for the semester
        val mCursor = db.rawQuery("SELECT * FROM student_marks WHERE semester = ?", arrayOf(semester))
        while (mCursor.moveToNext()) {
            val sId = mCursor.getInt(mCursor.getColumnIndexOrThrow("student_id"))
            val sIdx = mCursor.getInt(mCursor.getColumnIndexOrThrow("subject_index"))
            val m = mCursor.getDouble(mCursor.getColumnIndexOrThrow("obtained_marks"))
            if (marksMap.containsKey(sId) && sIdx in 0..11) {
                marksMap[sId]!![sIdx] = m
            }
        }
        mCursor.close()

        buildTable()
    }

    private fun buildTable() {
        tableResult.removeAllViews()

        // Header Row 1 (Subjects)
        val headerRow1 = TableRow(this)
        headerRow1.addView(createTextView("Roll", true))
        headerRow1.addView(createTextView("Student Name", true))
        for (i in 0..11) {
            headerRow1.addView(createTextView(subjectNames[i], true))
        }
        headerRow1.addView(createTextView("Obt.", true))
        headerRow1.addView(createTextView("Total", true))
        headerRow1.addView(createTextView("%", true))
        tableResult.addView(headerRow1)

        // Header Row 2 (Max Marks)
        val headerRow2 = TableRow(this)
        headerRow2.addView(View(this))
        headerRow2.addView(createTextView("Max Marks", true))
        for (i in 0..11) {
            headerRow2.addView(createTextView("(${maxMarks[i]})", true))
        }
        headerRow2.addView(createTextView(maxMarks.sum().toString(), true))
        headerRow2.addView(View(this))
        headerRow2.addView(View(this))
        tableResult.addView(headerRow2)

        // Data Rows
        for (student in studentList) {
            val row = TableRow(this)
            row.addView(createTextView(student.rollNo, false))
            row.addView(createTextView(student.name, false))

            val marks = marksMap[student.id]!!
            var totalObtained = 0.0
            for (i in 0..11) {
                val m = marks[i]
                // Display as integer if possible
                val displayMarks = if (m >= 0) {
                    if (m % 1.0 == 0.0) m.toInt().toString() else m.toString()
                } else "-"
                row.addView(createTextView(displayMarks, false))
                if (m >= 0) totalObtained += m
            }

            val maxTotal = maxMarks.sum()
            val percentage = if (maxTotal > 0) (totalObtained / maxTotal) * 100 else 0.0

            // Formatting obtained marks without decimals if possible
            val displayObtained = if (totalObtained % 1.0 == 0.0) totalObtained.toInt().toString() else String.format("%.1f", totalObtained)
            row.addView(createTextView(displayObtained, false))
            row.addView(createTextView(maxTotal.toString(), false))
            row.addView(createTextView(String.format("%.1f%%", percentage), false))
            
            tableResult.addView(row)
        }
    }

    private fun createTextView(text: String, isHeader: Boolean): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setPadding(16, 16, 16, 16)
        tv.gravity = Gravity.CENTER
        
        val isDarkMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        
        if (isDarkMode) {
            tv.setTextColor(Color.WHITE)
        } else {
            tv.setTextColor(Color.BLACK)
        }

        if (isHeader) {
            tv.setBackgroundColor(if (isDarkMode) ContextCompat.getColor(this, R.color.gray_medium) else Color.LTGRAY)
            tv.setTypeface(null, Typeface.BOLD)
        } else {
            tv.setBackgroundResource(R.drawable.cell_border)
        }
        return tv
    }

    private fun generateResultPdf(semester: String) {
        val settings = SettingsManager(this)
        val pdfDocument = PdfDocument()
        val paint = Paint()
        val titlePaint = Paint().apply { textSize = 24f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        val headerPaint = Paint().apply { textSize = 14f; isFakeBoldText = true }
        val textPaint = Paint().apply { textSize = 10f }

        // A4 Landscape size roughly
        val pageWidth = 1000
        val pageHeight = 842
        var pageNumber = 1
        
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        fun drawHeader(c: Canvas) {
            var y = 60f
            c.drawText(settings.schoolName.uppercase(), (pageWidth/2).toFloat(), y, titlePaint)
            y += 40f
            
            // Subheaders
            val subPaint = Paint().apply { textSize = 16f; isFakeBoldText = true }
            c.drawText("Class: $className", 50f, y, subPaint)
            subPaint.textAlign = Paint.Align.CENTER
            c.drawText("Semester: $semester", (pageWidth/2).toFloat(), y, subPaint)
            subPaint.textAlign = Paint.Align.RIGHT
            c.drawText("Teacher: ${settings.teacherName}", (pageWidth - 50).toFloat(), y, subPaint)
            
            y += 40f
            // Table Header
            val xStart = 50f
            var x = xStart
            c.drawText("Roll", x, y, headerPaint); x += 50f
            c.drawText("Student Name", x, y, headerPaint); x += 200f
            for (i in 0..11) {
                c.drawText(subjectNames[i].take(5), x, y, headerPaint); x += 50f
            }
            c.drawText("Obt.", x, y, headerPaint); x += 50f
            c.drawText("%", x, y, headerPaint)
            
            y += 10f
            c.drawLine(xStart, y, (pageWidth - 50).toFloat(), y, paint)
        }

        drawHeader(canvas)
        var yPos = 170f

        for (student in studentList) {
            if (yPos > pageHeight - 50) {
                pdfDocument.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                drawHeader(canvas)
                yPos = 170f
            }

            var x = 50f
            canvas.drawText(student.rollNo, x, yPos, textPaint); x += 50f
            canvas.drawText(student.name, x, yPos, textPaint); x += 200f
            
            val marks = marksMap[student.id]!!
            var totalObt = 0.0
            for (i in 0..11) {
                val m = marks[i]
                val displayM = if (m >= 0) (if (m % 1.0 == 0.0) m.toInt().toString() else m.toString()) else "-"
                canvas.drawText(displayM, x, yPos, textPaint)
                if (m >= 0) totalObt += m
                x += 50f
            }
            
            val percent = if (maxMarks.sum() > 0) (totalObt / maxMarks.sum()) * 100 else 0.0
            val displayObt = if (totalObt % 1.0 == 0.0) totalObt.toInt().toString() else String.format("%.1f", totalObt)
            canvas.drawText(displayObt, x, yPos, textPaint); x += 50f
            canvas.drawText(String.format("%.1f%%", percent), x, yPos, textPaint)
            
            yPos += 25f
        }

        pdfDocument.finishPage(page)
        val file = FileExportUtils.getExportFile(this, "Result_${className}_${semester}", "pdf")
        
        try {
            pdfDocument.writeTo(FileOutputStream(file))
            Toast.makeText(this, "Result PDF saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(this, file)
        } catch (e: Exception) {
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            pdfDocument.close()
        }
    }
}

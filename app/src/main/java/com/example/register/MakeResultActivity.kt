package com.example.register

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import java.io.File
import java.io.FileOutputStream
import androidx.core.content.ContextCompat
import java.util.*

class MakeResultActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var settingsManager: SettingsManager
    private lateinit var tableResult: TableLayout
    private var classId: Int = -1
    private var className: String = ""
    private val studentList = ArrayList<StudentModel>()
    private val subjectNames = Array(12) { "Subject ${it + 1}" }
    private val maxMarks = IntArray(12) { 100 }
    private var marksMap = mutableMapOf<Int, DoubleArray>() // studentId -> obtainedMarks[12]
    private lateinit var etSemester: EditText

    // Undo/Redo stacks
    private val undoStack = LinkedList<Map<Int, DoubleArray>>()
    private val redoStack = LinkedList<Map<Int, DoubleArray>>()
    private val MAX_STACK_SIZE = 20

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_make_result)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME") ?: ""

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Result: $className"

        dbHelper = DatabaseHelper(this)
        settingsManager = SettingsManager(this)
        tableResult = findViewById(R.id.tableResult)
        etSemester = findViewById(R.id.etSemester)
        val btnSave = findViewById<Button>(R.id.btnSave)
        val btnPrint = findViewById<Button>(R.id.btnPrint)
        val btnEnterMarks = findViewById<Button>(R.id.btnEnterMarks)

        loadSettings()
        loadStudents()
        buildTable()

        btnSave.setOnClickListener { saveResults() }
        btnPrint.setOnClickListener { 
            if (settingsManager.schoolName.isEmpty() || settingsManager.teacherName.isEmpty()) {
                promptForProfileInfo()
            } else {
                createPdf()
            }
        }
        btnEnterMarks.setOnClickListener {
            if (studentList.isNotEmpty()) {
                startStepByStepMarks(0, 0)
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_make_result, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_undo)?.isEnabled = undoStack.isNotEmpty()
        menu.findItem(R.id.action_redo)?.isEnabled = redoStack.isNotEmpty()
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_undo -> {
                undo()
                true
            }
            R.id.action_redo -> {
                redo()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun saveState() {
        if (undoStack.size >= MAX_STACK_SIZE) {
            undoStack.removeFirst()
        }
        undoStack.add(deepCopyMarksMap(marksMap))
        redoStack.clear()
        invalidateOptionsMenu()
    }

    private fun undo() {
        if (undoStack.isNotEmpty()) {
            redoStack.add(deepCopyMarksMap(marksMap))
            marksMap = undoStack.removeLast().toMutableMap()
            buildTable()
            invalidateOptionsMenu()
        }
    }

    private fun redo() {
        if (redoStack.isNotEmpty()) {
            undoStack.add(deepCopyMarksMap(marksMap))
            marksMap = redoStack.removeLast().toMutableMap()
            buildTable()
            invalidateOptionsMenu()
        }
    }

    private fun deepCopyMarksMap(original: Map<Int, DoubleArray>): Map<Int, DoubleArray> {
        val copy = mutableMapOf<Int, DoubleArray>()
        for ((key, value) in original) {
            copy[key] = value.copyOf()
        }
        return copy
    }

    private fun promptForProfileInfo() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_profile_info, null)
        val etSchool = dialogView.findViewById<EditText>(R.id.etSchoolName)
        val etTeacher = dialogView.findViewById<EditText>(R.id.etTeacherName)

        AlertDialog.Builder(this)
            .setTitle("Profile Information Required")
            .setMessage("Please provide school and teacher name for the report header.")
            .setView(dialogView)
            .setPositiveButton("Save & Print") { _, _ ->
                val sName = etSchool.text.toString().trim()
                val tName = etTeacher.text.toString().trim()
                if (sName.isNotEmpty() && tName.isNotEmpty()) {
                    settingsManager.schoolName = sName
                    settingsManager.teacherName = tName
                    createPdf()
                } else {
                    Toast.makeText(this, "Information is required to generate PDF", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun startStepByStepMarks(studentIndex: Int, subjectIndex: Int) {
        if (subjectIndex >= 12) {
            Toast.makeText(this, "Marks entry completed", Toast.LENGTH_SHORT).show()
            buildTable()
            return
        }

        val student = studentList[studentIndex]
        val subjectName = subjectNames[subjectIndex]
        val maxMark = maxMarks[subjectIndex]

        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_enter_marks, null)
        val tvStudentInfo = dialogView.findViewById<TextView>(R.id.tvStudentInfo)
        val tvSubjectInfo = dialogView.findViewById<TextView>(R.id.tvSubjectInfo)
        val etObtainedMarks = dialogView.findViewById<TextInputEditText>(R.id.etObtainedMarks)

        tvStudentInfo.text = "Roll No: ${student.rollNo}\n${student.name}"
        tvSubjectInfo.text = "Subject: $subjectName (Max: $maxMark)"
        
        val currentMarks = marksMap[student.id]!![subjectIndex]
        // Remove decimal when displaying in the input field
        etObtainedMarks.setText(if (currentMarks >= 0) currentMarks.toInt().toString() else "")

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .setPositiveButton("Next", null)
            .setNegativeButton("Done") { d, _ -> 
                saveState()
                val obtStr = etObtainedMarks.text.toString()
                val obt = if (obtStr.isBlank()) -1.0 else obtStr.toDoubleOrNull() ?: 0.0
                marksMap[student.id]!![subjectIndex] = obt
                d.dismiss()
                buildTable()
            }
            .create()

        if (studentIndex > 0 || subjectIndex > 0) {
            dialog.setButton(AlertDialog.BUTTON_NEUTRAL, "Back") { _, _ ->
                // Don't save state on back, or handle it carefully
                val obtStr = etObtainedMarks.text.toString()
                val obt = if (obtStr.isBlank()) -1.0 else obtStr.toDoubleOrNull() ?: 0.0
                marksMap[student.id]!![subjectIndex] = obt

                if (studentIndex > 0) {
                    startStepByStepMarks(studentIndex - 1, subjectIndex)
                } else {
                    startStepByStepMarks(studentList.size - 1, subjectIndex - 1)
                }
            }
        }

        dialog.setOnShowListener {
            etObtainedMarks.requestFocus()
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
            
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etObtainedMarks, InputMethodManager.SHOW_IMPLICIT)

            val nextBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            
            // Define the action to take when moving to next
            val onNext = {
                saveState()
                val obtStr = etObtainedMarks.text.toString()
                val obt = if (obtStr.isBlank()) -1.0 else obtStr.toDoubleOrNull() ?: 0.0
                marksMap[student.id]!![subjectIndex] = obt
                
                dialog.dismiss()
                if (studentIndex < studentList.size - 1) {
                    startStepByStepMarks(studentIndex + 1, subjectIndex)
                } else {
                    startStepByStepMarks(0, subjectIndex + 1)
                }
            }

            nextBtn.setOnClickListener { onNext() }

            // Handle Enter key on keyboard
            etObtainedMarks.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_NEXT || actionId == EditorInfo.IME_ACTION_DONE) {
                    onNext()
                    true
                } else {
                    false
                }
            }
        }

        dialog.show()
    }

    private fun loadSettings() {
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

    private fun loadStudents() {
        studentList.clear()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            val student = StudentModel(
                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                classId,
                null,
                cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
            )
            studentList.add(student)
            marksMap[student.id] = DoubleArray(12) { -1.0 } // Use -1.0 for unentered
        }
        cursor.close()

        val sem = etSemester.text.toString()
        if (sem.isNotEmpty()) {
            val mCursor = db.rawQuery("SELECT * FROM student_marks WHERE semester = ?", arrayOf(sem))
            while (mCursor.moveToNext()) {
                val sId = mCursor.getInt(mCursor.getColumnIndexOrThrow("student_id"))
                val sIdx = mCursor.getInt(mCursor.getColumnIndexOrThrow("subject_index"))
                val m = mCursor.getDouble(mCursor.getColumnIndexOrThrow("obtained_marks"))
                if (marksMap.containsKey(sId) && sIdx in 0..11) {
                    marksMap[sId]!![sIdx] = m
                }
            }
            mCursor.close()
        }
    }

    private fun buildTable() {
        tableResult.removeAllViews()

        val headerRow1 = TableRow(this)
        headerRow1.addView(createTextView("Roll", true))
        headerRow1.addView(createTextView("Name", true))
        headerRow1.addView(createTextView("Father Name", true))
        for (i in 0..11) {
            val tv = createTextView(subjectNames[i], true)
            tv.setOnClickListener { showEditSubjectDialog(i) }
            headerRow1.addView(tv)
        }
        headerRow1.addView(createTextView("Obtained", true))
        headerRow1.addView(createTextView("Total", true))
        headerRow1.addView(createTextView("Percentage", true))
        tableResult.addView(headerRow1)

        val headerRow2 = TableRow(this)
        headerRow2.addView(View(this)) 
        headerRow2.addView(View(this)) 
        headerRow2.addView(View(this)) 
        for (i in 0..11) {
            val tv = createTextView("(${maxMarks[i]})", false)
            tv.setOnClickListener { showEditSubjectDialog(i) }
            headerRow2.addView(tv)
        }
        headerRow2.addView(View(this))
        headerRow2.addView(createTextView(maxMarks.sum().toString(), true))
        headerRow2.addView(View(this))
        tableResult.addView(headerRow2)

        for (student in studentList) {
            val row = TableRow(this)
            row.addView(createTextView(student.rollNo, false))
            row.addView(createTextView(student.name, false))
            row.addView(createTextView(student.fatherName, false))

            val studentMarks = marksMap[student.id]!!
            for (i in 0..11) {
                // Remove decimals in table view as well if they are integers
                val displayMarks = if (studentMarks[i] >= 0) {
                    if (studentMarks[i] % 1.0 == 0.0) studentMarks[i].toInt().toString() else studentMarks[i].toString()
                } else "-"
                val tvMarks = createTextView(displayMarks, false)
                tvMarks.setOnClickListener {
                    showSingleMarkEditDialog(student, i)
                }
                row.addView(tvMarks)
            }

            row.addView(createTextView("0", false)) 
            row.addView(createTextView(maxMarks.sum().toString(), false)) 
            row.addView(createTextView("0%", false)) 
            
            updateCalculatedFields(row, studentMarks)
            tableResult.addView(row)
        }
    }

    private fun showSingleMarkEditDialog(student: StudentModel, subjectIndex: Int) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_enter_marks, null)
        val tvStudentInfo = dialogView.findViewById<TextView>(R.id.tvStudentInfo)
        val tvSubjectInfo = dialogView.findViewById<TextView>(R.id.tvSubjectInfo)
        val etObtainedMarks = dialogView.findViewById<TextInputEditText>(R.id.etObtainedMarks)

        tvStudentInfo.text = "Roll No: ${student.rollNo}\n${student.name}"
        tvSubjectInfo.text = "Edit Subject: ${subjectNames[subjectIndex]} (Max: ${maxMarks[subjectIndex]})"
        
        val currentMarks = marksMap[student.id]!![subjectIndex]
        // Remove decimal when displaying
        etObtainedMarks.setText(if (currentMarks >= 0) currentMarks.toInt().toString() else "")

        AlertDialog.Builder(this)
            .setTitle("Edit Marks")
            .setView(dialogView)
            .setPositiveButton("Update") { _, _ ->
                saveState()
                val obtStr = etObtainedMarks.text.toString()
                val obt = if (obtStr.isBlank()) -1.0 else obtStr.toDoubleOrNull() ?: 0.0
                marksMap[student.id]!![subjectIndex] = obt
                buildTable()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateCalculatedFields(row: TableRow, marks: DoubleArray) {
        var obtained = 0.0
        for (m in marks) {
            if (m >= 0) obtained += m
        }
        val total = maxMarks.sum()
        val percent = if (total > 0) (obtained / total) * 100 else 0.0

        // Format obtained marks without decimals if possible
        val displayObtained = if (obtained % 1.0 == 0.0) obtained.toInt().toString() else String.format("%.1f", obtained)
        (row.getChildAt(15) as TextView).text = displayObtained
        (row.getChildAt(17) as TextView).text = String.format("%.1f%%", percent)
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
            tv.setTypeface(null, android.graphics.Typeface.BOLD)
        } else {
            tv.setBackgroundResource(R.drawable.cell_border)
        }
        return tv
    }

    private fun showEditSubjectDialog(index: Int) {
        val view = layoutInflater.inflate(R.layout.dialog_edit_subject, null)
        val etName = view.findViewById<EditText>(R.id.etSubName)
        val etMax = view.findViewById<EditText>(R.id.etMaxMarks)

        etName.setText(subjectNames[index])
        etMax.setText(maxMarks[index].toString())

        AlertDialog.Builder(this)
            .setTitle("Edit Subject Settings")
            .setView(view)
            .setPositiveButton("Update") { _, _ ->
                // Saving subject settings doesn't need undo for marks, 
                // but let's be safe and save state if needed.
                val name = etName.text.toString().trim()
                val max = etMax.text.toString().toIntOrNull() ?: 100
                if (name.isNotEmpty()) {
                    subjectNames[index] = name
                    maxMarks[index] = max
                    saveSubjectSettings(index)
                    buildTable()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveSubjectSettings(index: Int) {
        val db = dbHelper.writableDatabase
        val v = ContentValues().apply {
            put("class_id", classId)
            put("subject_index", index)
            put("subject_name", subjectNames[index])
            put("max_marks", maxMarks[index])
        }
        db.insertWithOnConflict("subject_settings", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun saveResults() {
        val semester = etSemester.text.toString().trim()
        if (semester.isEmpty()) {
            Toast.makeText(this, "Please enter semester name first", Toast.LENGTH_SHORT).show()
            return
        }

        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            for (student in studentList) {
                val marks = marksMap[student.id]!!
                for (i in 0..11) {
                    val v = ContentValues().apply {
                        put("student_id", student.id)
                        put("subject_index", i)
                        put("obtained_marks", marks[i])
                        put("semester", semester)
                    }
                    db.insertWithOnConflict("student_marks", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            db.setTransactionSuccessful()
            Toast.makeText(this, "Result Saved Successfully", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error saving: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            db.endTransaction()
        }
    }

    private fun createPdf() {
        val semester = etSemester.text.toString().trim()
        if (semester.isEmpty()) {
            Toast.makeText(this, "Please enter semester name", Toast.LENGTH_SHORT).show()
            return
        }

        val schoolName = settingsManager.schoolName
        val teacherName = settingsManager.teacherName

        val pdfDocument = PdfDocument()
        val paint = Paint()
        val titlePaint = Paint().apply {
            textSize = 20f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val subTitlePaint = Paint().apply {
            textSize = 14f
            textAlign = Paint.Align.CENTER
        }

        val pageWidth = 1200
        val pageHeight = 1600
        var pageNumber = 1
        
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        fun drawHeaders(c: android.graphics.Canvas, pNum: Int) {
            var yOffset = 60f
            c.drawText(schoolName.uppercase(), 600f, yOffset, titlePaint)
            yOffset += 40f
            c.drawText("Result of Class: $className, Semester: $semester", 600f, yOffset, subTitlePaint)
            yOffset += 30f
            c.drawText("Prepared by: $teacherName | Page: $pNum", 600f, yOffset, subTitlePaint)
            yOffset += 50f

            paint.textSize = 12f
            paint.isFakeBoldText = true
            var x = 20f
            c.drawText("Roll", x, yOffset, paint); x += 50f
            c.drawText("Name", x, yOffset, paint); x += 150f
            for (i in 0..11) {
                c.drawText(subjectNames[i].take(4), x, yOffset, paint); x += 60f
            }
            c.drawText("Obt.", x, yOffset, paint); x += 60f
            c.drawText("%", x, yOffset, paint)
            
            yOffset += 10f
            c.drawLine(20f, yOffset, 1180f, yOffset, paint)
        }

        drawHeaders(canvas, pageNumber)
        var y = 220f

        paint.isFakeBoldText = false
        for (student in studentList) {
            if (y > pageHeight - 100f) {
                pdfDocument.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                drawHeaders(canvas, pageNumber)
                y = 220f
            }

            var x = 20f
            canvas.drawText(student.rollNo, x, y, paint); x += 50f
            canvas.drawText(student.name, x, y, paint); x += 150f
            
            val marks = marksMap[student.id]!!
            for (i in 0..11) {
                val m = marks[i]
                // Show as integer in PDF if no decimals
                val displayM = if (m >= 0) (if (m % 1.0 == 0.0) m.toInt().toString() else m.toString()) else "-"
                canvas.drawText(displayM, x, y, paint); x += 60f
            }
            
            var obt = 0.0
            for (m in marks) { if (m >= 0) obt += m }
            val total = maxMarks.sum()
            val per = if (total > 0) (obt/total)*100 else 0.0
            
            canvas.drawText(if (obt % 1.0 == 0.0) obt.toInt().toString() else String.format("%.1f", obt), x, y, paint); x += 60f
            canvas.drawText(String.format("%.1f%%", per), x, y, paint)
            
            y += 35f
        }

        pdfDocument.finishPage(page)

        val folder = FileExportUtils.getExportFile(this, "Result_${className}_${semester}", "pdf")

        try {
            pdfDocument.writeTo(FileOutputStream(folder))
            Toast.makeText(this, "PDF Saved: ${folder.absolutePath}", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "PDF Error: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            pdfDocument.close()
        }
    }
}
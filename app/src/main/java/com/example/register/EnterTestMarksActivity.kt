package com.example.register

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.*

class EnterTestMarksActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private var classId: Int = -1
    private var className: String = ""
    private val studentList = mutableListOf<StudentModel>()
    private var totalMarks: Double = 0.0
    private var testName: String = ""
    private var testId: Long = -1
    private val marksMap = mutableMapOf<Int, Double>() // studentId -> obtainedMarks

    // Undo/Redo stacks
    private val undoStack = LinkedList<MutableMap<Int, Double>>()
    private val redoStack = LinkedList<MutableMap<Int, Double>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_enter_test_marks)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME") ?: ""

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Enter Test Marks: $className"

        dbHelper = DatabaseHelper(this)
        loadStudents()

        if (studentList.isEmpty()) {
            Toast.makeText(this, "No students in this class", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        promptForTotalMarks()
    }

    private fun loadStudents() {
        studentList.clear()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            studentList.add(StudentModel(
                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                classId,
                null,
                cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
            ))
        }
        cursor.close()
    }

    private fun promptForTotalMarks() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_test_entry, null)
        val etTotalMarks = dialogView.findViewById<EditText>(R.id.etTotalMarks)
        val etTestName = dialogView.findViewById<EditText>(R.id.etTestName)

        AlertDialog.Builder(this)
            .setTitle("Test Entry")
            .setMessage("Enter the test name and total marks.")
            .setView(dialogView)
            .setCancelable(false)
            .setPositiveButton("Start") { _, _ ->
                val totalStr = etTotalMarks.text.toString()
                testName = etTestName.text.toString().trim()
                if (totalStr.isNotEmpty()) {
                    totalMarks = totalStr.toDoubleOrNull() ?: 10.0
                    saveTestAndStartEntry()
                } else {
                    Toast.makeText(this, "Total marks required", Toast.LENGTH_SHORT).show()
                    promptForTotalMarks()
                }
            }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .show()
    }

    private fun saveTestAndStartEntry() {
        val db = dbHelper.writableDatabase
        
        // Keep only last 30 tests per class
        val cursor = db.rawQuery("SELECT id FROM tests WHERE class_id = ? ORDER BY id ASC", arrayOf(classId.toString()))
        if (cursor.count >= 30) {
            if (cursor.moveToFirst()) {
                val oldestId = cursor.getLong(0)
                db.delete("tests", "id = ?", arrayOf(oldestId.toString()))
                db.delete("test_marks", "test_id = ?", arrayOf(oldestId.toString()))
            }
        }
        cursor.close()

        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val values = ContentValues().apply {
            put("class_id", classId)
            put("test_date", date)
            put("total_marks", totalMarks)
            put("test_name", if (testName.isEmpty()) "Test" else testName)
        }
        testId = db.insert("tests", null, values)
        
        if (testId != -1L) {
            startStepByStepEntry(0)
        } else {
            Toast.makeText(this, "Failed to create test", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun startStepByStepEntry(index: Int) {
        if (index >= studentList.size) {
            saveAllMarksAndFinish()
            return
        }

        val student = studentList[index]
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_enter_marks, null)
        val tvStudentInfo = dialogView.findViewById<TextView>(R.id.tvStudentInfo)
        val tvSubjectInfo = dialogView.findViewById<TextView>(R.id.tvSubjectInfo)
        val etObtainedMarks = dialogView.findViewById<TextInputEditText>(R.id.etObtainedMarks)

        tvStudentInfo.text = "Roll No: ${student.rollNo}\n${student.name}"
        
        val totalMarksDisplay = if (totalMarks % 1.0 == 0.0) totalMarks.toInt().toString() else totalMarks.toString()
        val displayName = if (testName.isEmpty()) "Test" else testName
        tvSubjectInfo.text = "$displayName (Max: $totalMarksDisplay)"

        val currentVal = marksMap[student.id]
        if (currentVal != null) {
            etObtainedMarks.setText(if (currentVal % 1.0 == 0.0) currentVal.toInt().toString() else currentVal.toString())
        }

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .setPositiveButton("Next", null)
            .setNegativeButton("Done") { _, _ -> 
                saveAllMarksAndFinish()
            }
            .create()

        if (index > 0) {
            dialog.setButton(AlertDialog.BUTTON_NEUTRAL, "Back") { _, _ ->
                startStepByStepEntry(index - 1)
            }
        }

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)

        dialog.setOnShowListener {
            etObtainedMarks.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etObtainedMarks, InputMethodManager.SHOW_IMPLICIT)

            val nextBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            nextBtn.setOnClickListener {
                val obtStr = etObtainedMarks.text.toString()
                val obt = obtStr.toDoubleOrNull() ?: 0.0
                if (obt > totalMarks) {
                    Toast.makeText(this, "Marks cannot exceed total ($totalMarksDisplay)", Toast.LENGTH_SHORT).show()
                } else {
                    saveState()
                    marksMap[student.id] = obt
                    dialog.dismiss()
                    startStepByStepEntry(index + 1)
                }
            }

            etObtainedMarks.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_NEXT || actionId == EditorInfo.IME_ACTION_DONE) {
                    nextBtn.performClick()
                    true
                } else false
            }
        }
        dialog.show()
    }

    private fun saveState() {
        if (undoStack.size >= 20) undoStack.removeFirst()
        undoStack.add(HashMap(marksMap))
        redoStack.clear()
    }

    private fun saveAllMarksAndFinish() {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            for ((sId, marks) in marksMap) {
                val values = ContentValues().apply {
                    put("test_id", testId)
                    put("student_id", sId)
                    put("marks_obtained", marks)
                }
                db.insertWithOnConflict("test_marks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
            Toast.makeText(this, "Marks saved successfully", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error saving: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            db.endTransaction()
        }
        
        val intent = Intent(this, ViewTestMarksheetActivity::class.java)
        intent.putExtra("CLASS_ID", classId)
        intent.putExtra("CLASS_NAME", className)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
        startActivity(intent)
        finish()
    }
}

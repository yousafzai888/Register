package com.example.register

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import java.text.SimpleDateFormat
import java.util.*
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.database.sqlite.transaction

class AttendanceActivity : BaseActivity() {

    private lateinit var listView: ListView
    private lateinit var dbHelper: DatabaseHelper
    private val studentList = ArrayList<StudentModel>()
    private var classId: Int = -1
    private var className: String? = null
    private var selectedDate: String? = null
    private var pausedAttendanceIndex: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_attendance)

        dbHelper = DatabaseHelper(this)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME")
        selectedDate = intent.getStringExtra("SELECTED_DATE") ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        
        val displayDate = try {
            val originalFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val targetFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            targetFormat.format(originalFormat.parse(selectedDate!!)!!)
        } catch (e: Exception) { selectedDate }
        
        supportActionBar?.title = "Date: $displayDate"

        val cardAddStudent = findViewById<MaterialCardView>(R.id.cardAddStudent)
        val btnToggleAddStudent = findViewById<ImageButton>(R.id.btnToggleAddStudent)
        
        btnToggleAddStudent.setOnClickListener {
            if (cardAddStudent.isVisible) {
                cardAddStudent.visibility = View.GONE
                btnToggleAddStudent.setImageResource(android.R.drawable.ic_input_add)
            } else {
                cardAddStudent.visibility = View.VISIBLE
                btnToggleAddStudent.setImageResource(android.R.drawable.ic_delete)
            }
        }

        // Logic for incoming "Add Students" request
        if (intent.getBooleanExtra("SHOW_ADD_STUDENT", false)) {
            cardAddStudent.visibility = View.VISIBLE
            btnToggleAddStudent.setImageResource(android.R.drawable.ic_delete)
        }

        val etRollNo = findViewById<EditText>(R.id.etRollNo)
        val etStudentName = findViewById<EditText>(R.id.etStudentName)
        val etFatherName = findViewById<EditText>(R.id.etFatherName)
        val etAdmissionNo = findViewById<EditText>(R.id.etAdmissionNo)
        val etContactNo = findViewById<EditText>(R.id.etContactNo)
        val btnAddStudent = findViewById<Button>(R.id.btnAddStudent)
        val btnMarkAttendance = findViewById<Button>(R.id.btnMarkAttendance)

        listView = findViewById(R.id.listStudents)

        val (isWorkable, reason) = WorkableDaysHelper.isWorkableDay(this, selectedDate!!)
        if (!isWorkable) {
            btnMarkAttendance.isEnabled = false
            btnMarkAttendance.text = reason ?: "Non-workable Day"
            btnMarkAttendance.alpha = 0.5f
            Toast.makeText(this, "Functions disabled: $reason", Toast.LENGTH_LONG).show()
        }

        loadStudents()

        btnAddStudent.setOnClickListener {
            val name = etStudentName.text.toString().trim()
            var roll = etRollNo.text.toString().trim()
            val father = etFatherName.text.toString().trim()
            val adm = etAdmissionNo.text.toString().trim()
            val contact = etContactNo.text.toString().trim()

            if (name.isEmpty() && roll.isEmpty()) {
                Toast.makeText(this, "Please enter at least Name or Roll No", Toast.LENGTH_SHORT).show()
            } else {
                if (roll.isEmpty()) {
                    roll = getNextRollNo()
                }

                val values = android.content.ContentValues().apply {
                    put("class_id", classId)
                    put("roll_no", roll)
                    put("name", name)
                    put("father_name", father)
                    put("admission_no", adm)
                    put("contact_no", contact)
                }
                dbHelper.writableDatabase.insert("students", null, values)
                Toast.makeText(this, "Student Added", Toast.LENGTH_SHORT).show()
                
                etStudentName.setText("")
                etRollNo.setText("")
                etFatherName.setText("")
                etAdmissionNo.setText("")
                etContactNo.setText("")
                
                etRollNo.requestFocus()
                
                loadStudents()
            }
        }

        btnMarkAttendance.setOnClickListener {
            val editCount = dbHelper.getEditCount(classId, selectedDate!!)
            if (editCount >= 3) {
                Toast.makeText(this, "Locked: 3 modifications reached for this day.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (studentList.isEmpty()) {
                Toast.makeText(this, "No students in this class", Toast.LENGTH_SHORT).show()
            } else {
                val startIdx = if (pausedAttendanceIndex != -1) pausedAttendanceIndex else 0
                val options = if (pausedAttendanceIndex != -1) {
                    arrayOf("Resume Attendance (at $startIdx)", "Restart Attendance", "Mark All Present")
                } else {
                    arrayOf("Step-by-Step Attendance", "Mark All Present")
                }
                
                AlertDialog.Builder(this)
                    .setTitle("Mark Attendance")
                    .setItems(options) { _, which ->
                        if (pausedAttendanceIndex != -1) {
                            when (which) {
                                0 -> startStepByStepAttendance(pausedAttendanceIndex)
                                1 -> startStepByStepAttendance(0)
                                2 -> markAllPresent()
                            }
                        } else {
                            if (which == 0) {
                                startStepByStepAttendance(0)
                            } else {
                                markAllPresent()
                            }
                        }
                    }
                    .show()
            }
        }

        listView.setOnItemLongClickListener { _, _, position, _ ->
            val editCount = dbHelper.getEditCount(classId, selectedDate!!)
            if (editCount >= 3) {
                Toast.makeText(this, "Locked: 3 modifications reached for this day.", Toast.LENGTH_SHORT).show()
                true
            } else {
                val student = studentList[position]
                showEditAttendanceDialog(student)
                true
            }
        }
    }

    private fun markAllPresent() {
        var anyAttendanceExisted = false
        for (student in studentList) {
            if (checkIfAttendanceExists(student.id)) {
                anyAttendanceExisted = true
                break
            }
        }
        
        dbHelper.writableDatabase.transaction {
            for (student in studentList) {
                saveAttendance(student.id, "Present")
            }
        }
        
        if (anyAttendanceExisted) {
            dbHelper.incrementEditCount(classId, selectedDate!!)
        }
        
        loadStudents()
        refreshWidget()
        Toast.makeText(this, "All students marked Present", Toast.LENGTH_SHORT).show()
    }

    private fun checkIfAttendanceExists(studentId: Int): Boolean {
        val cursor = dbHelper.readableDatabase.rawQuery("SELECT 1 FROM attendance WHERE student_id = ? AND date = ?", 
            arrayOf(studentId.toString(), selectedDate))
        val exists = cursor.moveToFirst()
        cursor.close()
        return exists
    }

    private fun showEditAttendanceDialog(student: StudentModel) {
        val options = arrayOf("Present", "Absent", "Leave", "Struck Off", "Clear Attendance")

        AlertDialog.Builder(this)
            .setTitle("Edit Attendance for ${student.name}")
            .setItems(options) { _, which ->
                val exists = checkIfAttendanceExists(student.id)
                if (which == 4) {
                    deleteAttendance(student.id)
                    if (exists) dbHelper.incrementEditCount(classId, selectedDate!!)
                    loadStudents()
                    Toast.makeText(this, "Attendance cleared", Toast.LENGTH_SHORT).show()
                } else {
                    val status = options[which]
                    saveAttendance(student.id, status)
                    if (exists) dbHelper.incrementEditCount(classId, selectedDate!!)
                    loadStudents()
                    Toast.makeText(this, "Attendance updated", Toast.LENGTH_SHORT).show()
                }
                refreshWidget()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteAttendance(studentId: Int) {
        dbHelper.writableDatabase.delete("attendance", "student_id = ? AND date = ?", arrayOf(studentId.toString(), selectedDate))
    }

    private fun getNextRollNo(): String {
        val repository = StudentRepository(dbHelper.readableDatabase)
        return repository.getNextRollNo(classId)
    }

    private fun startStepByStepAttendance(index: Int) {
        if (index >= studentList.size) {
            pausedAttendanceIndex = -1
            Toast.makeText(this, "Attendance completed", Toast.LENGTH_SHORT).show()
            loadStudents()
            refreshWidget()
            return
        }

        val student = studentList[index]
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_mark_attendance, null)
        val tvStudentInfo = dialogView.findViewById<TextView>(R.id.tvStudentInfo)
        val btnPresent = dialogView.findViewById<Button>(R.id.btnPresent)
        val btnAbsent = dialogView.findViewById<Button>(R.id.btnAbsent)
        val btnLeave = dialogView.findViewById<Button>(R.id.btnLeave)
        val btnStruckOff = dialogView.findViewById<Button>(R.id.btnStruckOff)
        val btnBack = dialogView.findViewById<Button>(R.id.btnBack)

        tvStudentInfo.text = "Roll No: ${student.rollNo}\n${student.name}"

        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("${index + 1} / ${studentList.size} — ${student.name}")
            .setView(dialogView)
            .setCancelable(false)
            .setNegativeButton("Pause") { _, _ ->
                pausedAttendanceIndex = index
                Toast.makeText(this, "Attendance paused at ${student.name}", Toast.LENGTH_SHORT).show()
            }
            .create()

        btnPresent.setOnClickListener {
            val exists = checkIfAttendanceExists(student.id)
            saveAttendance(student.id, "Present")
            if (exists) dbHelper.incrementEditCount(classId, selectedDate!!)
            dialog.dismiss()
            startStepByStepAttendance(index + 1)
        }
        btnAbsent.setOnClickListener {
            val exists = checkIfAttendanceExists(student.id)
            saveAttendance(student.id, "Absent")
            if (exists) dbHelper.incrementEditCount(classId, selectedDate!!)
            dialog.dismiss()
            startStepByStepAttendance(index + 1)
        }
        btnLeave.setOnClickListener {
            val exists = checkIfAttendanceExists(student.id)
            saveAttendance(student.id, "Leave")
            if (exists) dbHelper.incrementEditCount(classId, selectedDate!!)
            dialog.dismiss()
            startStepByStepAttendance(index + 1)
        }
        btnStruckOff.setOnClickListener {
            val exists = checkIfAttendanceExists(student.id)
            saveAttendance(student.id, "Struck Off")
            if (exists) dbHelper.incrementEditCount(classId, selectedDate!!)
            dialog.dismiss()
            startStepByStepAttendance(index + 1)
        }
        
        if (index > 0) {
            btnBack.visibility = View.VISIBLE
            btnBack.setOnClickListener {
                dialog.dismiss()
                startStepByStepAttendance(index - 1)
            }
        } else {
            btnBack.visibility = View.GONE
        }
        
        dialog.show()
    }

    private fun saveAttendance(studentId: Int, status: String) {
        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        val finePerAbsentee = prefs.getInt("fine_per_absentee", 0)
        val fine = if (status == "Absent") finePerAbsentee else 0
        
        val repository = AttendanceRepository(dbHelper.writableDatabase)
        repository.markAttendance(studentId, selectedDate!!, status, fine)
    }

    private fun loadStudents() {
        studentList.clear()
        if (classId == -1) return
        val studentRepo = StudentRepository(dbHelper.readableDatabase)
        studentList.addAll(studentRepo.getStudentsByClass(classId))
        
        // Fetch all attendance for the selected date and class to avoid N+1 queries
        val attendanceRepo = AttendanceRepository(dbHelper.readableDatabase)
        val stats = attendanceRepo.getDailyStatsForClass(classId, selectedDate!!)
        
        // Actually, we need a map of studentId to status, let's use a specific query or repository method if available
        val attendanceMap = mutableMapOf<Int, String>()
        val db = dbHelper.readableDatabase
        val attCursor = db.rawQuery("""
            SELECT student_id, status FROM attendance 
            WHERE date = ? AND student_id IN (SELECT id FROM students WHERE class_id = ?)
        """, arrayOf(selectedDate, classId.toString()))
        while (attCursor.moveToNext()) {
            attendanceMap[attCursor.getInt(0)] = attCursor.getString(1)
        }
        attCursor.close()

        listView.adapter = StudentAdapter(this, studentList, selectedDate!!, attendanceMap)
    }

    private fun refreshWidget() {
        val intent = Intent(this, AttendanceWidget::class.java).apply {
            action = "com.example.register.ACTION_WIDGET_REFRESH"
        }
        sendBroadcast(intent)
    }

    class StudentAdapter(context: Context, val items: List<StudentModel>, val date: String, val attendanceMap: Map<Int, String>) : 
        ArrayAdapter<StudentModel>(context, R.layout.item_student, items) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context).inflate(R.layout.item_student, parent, false)
            val tvRoll = view.findViewById<TextView>(R.id.tvRoll)
            val tvName = view.findViewById<TextView>(R.id.tvName)
            val tvStatus = view.findViewById<TextView>(R.id.tvStatus)
            val student = items[position]
            tvRoll.text = student.rollNo
            tvName.text = student.name
            
            val status = attendanceMap[student.id]
            if (status != null) {
                tvStatus.text = status
                when(status) {
                    "Present" -> tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_present))
                    "Absent" -> tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_absent))
                    "Leave" -> tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_leave))
                    "Holiday" -> tvStatus.setTextColor(Color.RED)
                    else -> tvStatus.setTextColor(Color.GRAY)
                }
            } else {
                tvStatus.text = "Unmarked"
                tvStatus.setTextColor(Color.GRAY)
            }
            return view
        }
    }
}
package com.example.register

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.*

class StudentRecordActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var rvStudents: RecyclerView
    private lateinit var adapter: StudentRecordAdapter
    private var allStudents = ArrayList<StudentModel>()
    private var filteredStudents = ArrayList<StudentModel>()
    private var classesList = ArrayList<Pair<Int, String>>()
    private var selectedClassId: Int = 0 
    private lateinit var settingsManager: SettingsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_student_record)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        dbHelper = DatabaseHelper(this)
        settingsManager = SettingsManager(this)
        rvStudents = findViewById(R.id.rvStudents)
        val etSearch = findViewById<TextInputEditText>(R.id.etSearch)
        val spinnerClasses = findViewById<Spinner>(R.id.spinnerClasses)

        rvStudents.layoutManager = LinearLayoutManager(this)
        
        loadClasses(spinnerClasses)
        
        val incomingClassId = intent.getIntExtra("CLASS_ID", 0)
        if (incomingClassId != 0) {
            val index = classesList.indexOfFirst { it.first == incomingClassId }
            if (index != -1) {
                spinnerClasses.setSelection(index)
                selectedClassId = incomingClassId
            }
        }

        loadStudents()

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable) {
                filter(s.toString())
            }
        })

        spinnerClasses.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedClassId = classesList[position].first
                filter(etSearch.text.toString())
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menu.add(0, 1, 0, "Print Class Info")
            .setIcon(android.R.drawable.ic_menu_agenda)
            .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId == 1) {
            if (selectedClassId == 0) {
                Toast.makeText(this, "Please select a specific class to print", Toast.LENGTH_SHORT).show()
            } else {
                val reportGenerator = ReportGenerator(this, dbHelper.readableDatabase)
                reportGenerator.generateClassInfoPdf(selectedClassId)
            }
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun loadClasses(spinner: Spinner) {
        classesList.clear()
        classesList.add(Pair(0, "All Classes"))
        val repository = ClassRepository(dbHelper.readableDatabase)
        repository.getAllClasses().forEach {
            classesList.add(Pair(it.id, it.className))
        }

        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, classesList.map { it.second })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
    }

    data class AttendanceStats(val total: Int, val present: Int)

    private fun loadStudents() {
        allStudents.clear()
        val repository = StudentRepository(dbHelper.readableDatabase)
        allStudents.addAll(repository.getAllStudents())

        // Fetch attendance stats in bulk to avoid N+1 queries
        val statsMap = mutableMapOf<Int, AttendanceStats>()
        val db = dbHelper.readableDatabase
        val statsCursor = db.rawQuery("""
            SELECT student_id, 
            COUNT(*) as total,
            SUM(CASE WHEN status = 'Present' THEN 1 ELSE 0 END) as present
            FROM attendance
            GROUP BY student_id
        """, null)
        while (statsCursor.moveToNext()) {
            statsMap[statsCursor.getInt(0)] = AttendanceStats(statsCursor.getInt(1), statsCursor.getInt(2))
        }
        statsCursor.close()

        filter("", statsMap)
    }

    private fun filter(query: String, statsMap: Map<Int, AttendanceStats>? = null) {
        filteredStudents.clear()
        val lowerQuery = query.lowercase()
        for (student in allStudents) {
            val matchesClass = selectedClassId == 0 || student.classId == selectedClassId
            val matchesQuery = student.name.lowercase().contains(lowerQuery) ||
                    student.fatherName.lowercase().contains(lowerQuery) ||
                    student.rollNo.contains(lowerQuery) ||
                    student.admissionNo.contains(lowerQuery)

            if (matchesClass && matchesQuery) {
                filteredStudents.add(student)
            }
        }
        
        val finalStatsMap = statsMap ?: run {
            val db = dbHelper.readableDatabase
            val map = mutableMapOf<Int, AttendanceStats>()
            val statsCursor = db.rawQuery("""
                SELECT student_id, 
                COUNT(*) as total,
                SUM(CASE WHEN status = 'Present' THEN 1 ELSE 0 END) as present
                FROM attendance
                GROUP BY student_id
            """, null)
            while (statsCursor.moveToNext()) {
                map[statsCursor.getInt(0)] = AttendanceStats(statsCursor.getInt(1), statsCursor.getInt(2))
            }
            statsCursor.close()
            map
        }

        adapter = StudentRecordAdapter(this, filteredStudents, finalStatsMap,
            onEditClick = { student -> showEditDialog(student) },
            onDeleteClick = { student -> showDeleteConfirmDialog(student) },
            onItemClick = { student -> showStudentDetails(student) },
            onViewAbsentsClick = { student -> showAbsentDatesDialog(student) }
        )
        rvStudents.adapter = adapter
    }

    private fun showAbsentDatesDialog(student: StudentModel) {
        val db = dbHelper.readableDatabase
        val currentMonth = SimpleDateFormat("MM", Locale.getDefault()).format(Date())
        val monthName = SimpleDateFormat("MMMM", Locale.getDefault()).format(Date())
        
        val cursor = db.rawQuery(
            "SELECT date FROM attendance WHERE student_id = ? AND status = 'Absent' AND strftime('%m', date) = ? ORDER BY date DESC",
            arrayOf(student.id.toString(), currentMonth)
        )

        val dates = mutableListOf<String>()
        while (cursor.moveToNext()) {
            val dateStr = cursor.getString(0)
            // Format date for better reading
            val originalFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val targetFormat = SimpleDateFormat("EEEE, dd/MM/yyyy", Locale.getDefault())
            try {
                val date = originalFormat.parse(dateStr)
                dates.add(targetFormat.format(date!!))
            } catch (e: Exception) {
                dates.add(dateStr)
            }
        }
        cursor.close()

        val message = if (dates.isEmpty()) {
            "No absences recorded in $monthName."
        } else {
            "Absent on the following dates in $monthName:\n\n" + dates.joinToString("\n")
        }

        AlertDialog.Builder(this)
            .setTitle("${student.name} - Absents")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showStudentDetails(student: StudentModel) {
        val db = dbHelper.readableDatabase
        val cursorAbsents = db.rawQuery("SELECT COUNT(*) FROM attendance WHERE student_id = ? AND status = 'Absent'", arrayOf(student.id.toString()))
        var absents = 0
        if (cursorAbsents.moveToFirst()) absents = cursorAbsents.getInt(0)
        cursorAbsents.close()

        val cursorTotal = db.rawQuery("SELECT COUNT(*) FROM attendance WHERE student_id = ?", arrayOf(student.id.toString()))
        var total = 0
        if (cursorTotal.moveToFirst()) total = cursorTotal.getInt(0)
        cursorTotal.close()

        val message = StringBuilder()
        message.append("Roll No: ${student.rollNo}\n")
        message.append("Father Name: ${student.fatherName}\n")
        message.append("Admission No: ${student.admissionNo}\n")
        message.append("Class: ${student.className}\n")
        message.append("Contact: ${student.contactNo ?: "N/A"}\n\n")
        message.append("Total Attendance Marked: $total\n")
        message.append("Total Absents: $absents\n")
        message.append("Current Fine (Rs): ${absents * settingsManager.finePerAbsentee}")

        AlertDialog.Builder(this)
            .setTitle(student.name)
            .setMessage(message.toString())
            .setPositiveButton("Close", null)
            .setNeutralButton("Edit Record") { _, _ -> showEditDialog(student) }
            .show()
    }

    private fun showDeleteConfirmDialog(student: StudentModel) {
        AlertDialog.Builder(this)
            .setTitle("Delete Student")
            .setMessage("Are you sure you want to delete ${student.name}?")
            .setPositiveButton("Delete") { _, _ ->
                val repository = StudentRepository(dbHelper.writableDatabase)
                repository.deleteStudent(student.id)
                refreshWidget()
                loadStudents()
                Toast.makeText(this, "Student Deleted", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditDialog(student: StudentModel) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_student, null)
        val etName = view.findViewById<EditText>(R.id.etName)
        val etFather = view.findViewById<EditText>(R.id.etFather)
        val etRoll = view.findViewById<EditText>(R.id.etRoll)
        val etAdm = view.findViewById<EditText>(R.id.etAdm)
        val etContact = view.findViewById<EditText>(R.id.etContact)

        etName.setText(student.name)
        etFather.setText(student.fatherName)
        etRoll.setText(student.rollNo)
        etAdm.setText(student.admissionNo)
        etContact.setText(student.contactNo)

        AlertDialog.Builder(this)
            .setTitle("Edit Student Record")
            .setView(view)
            .setPositiveButton("Save") { _, _ ->
                var name = etName.text.toString().trim()
                var roll = etRoll.text.toString().trim()
                if (name.isNotEmpty()) {
                    if (roll.isEmpty()) roll = getNextRollNoForClass(student.classId)
                    val repository = StudentRepository(dbHelper.writableDatabase)
                    val updatedStudent = student.copy(
                        name = name,
                        fatherName = etFather.text.toString().trim(),
                        rollNo = roll,
                        admissionNo = etAdm.text.toString().trim(),
                        contactNo = etContact.text.toString().trim()
                    )
                    repository.updateStudent(updatedStudent)
                    refreshWidget()
                    loadStudents()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun getNextRollNoForClass(classId: Int): String {
        val repository = StudentRepository(dbHelper.readableDatabase)
        return repository.getNextRollNo(classId)
    }

    private fun refreshWidget() {
        val intent = Intent(this, AttendanceWidget::class.java).apply {
            action = "com.example.register.ACTION_WIDGET_REFRESH"
        }
        sendBroadcast(intent)
    }

    class StudentRecordAdapter(
        val context: Context,
        val items: List<StudentModel>,
        val statsMap: Map<Int, AttendanceStats>,
        val onEditClick: (StudentModel) -> Unit,
        val onDeleteClick: (StudentModel) -> Unit,
        val onItemClick: (StudentModel) -> Unit,
        val onViewAbsentsClick: (StudentModel) -> Unit
    ) : RecyclerView.Adapter<StudentRecordAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvRoll = v.findViewById<TextView>(R.id.tvRollNo)
            val tvName = v.findViewById<TextView>(R.id.tvName)
            val tvFather = v.findViewById<TextView>(R.id.tvFatherName)
            val tvAdm = v.findViewById<TextView>(R.id.tvAdmissionNo)
            val btnEdit = v.findViewById<ImageView>(R.id.btnEdit)
            val btnViewAbsents = v.findViewById<ImageView>(R.id.btnViewAbsents)
            val attendanceBar = v.findViewById<View>(R.id.attendanceBar)
            val tvAttendancePercent = v.findViewById<TextView>(R.id.tvAttendancePercent)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(context).inflate(R.layout.item_student_record, parent, false)
            // Ensure migrated buttons are hidden
            v.findViewById<View>(R.id.btnCall).visibility = View.GONE
            v.findViewById<View>(R.id.btnWhatsapp).visibility = View.GONE
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val s = items[position]
            holder.tvRoll.text = "Roll: ${s.rollNo}"
            holder.tvName.text = s.name
            holder.tvFather.text = "Father: ${s.fatherName}"
            holder.tvAdm.text = "Adm No: ${s.admissionNo}"
            
            val stats = statsMap[s.id]
            val total = stats?.total ?: 0
            val present = stats?.present ?: 0

            val percentage = if (total > 0) (present * 100) / total else 100
            holder.tvAttendancePercent.text = "$percentage%"
            
            val colorRes = when {
                percentage >= 80 -> R.color.status_present
                percentage >= 60 -> R.color.warning_orange
                else -> R.color.status_absent
            }
            holder.attendanceBar.setBackgroundColor(ContextCompat.getColor(context, colorRes))

            val params = holder.attendanceBar.layoutParams as LinearLayout.LayoutParams
            params.weight = percentage.toFloat() / 100f
            holder.attendanceBar.layoutParams = params

            holder.itemView.setOnClickListener { onItemClick(s) }
            holder.btnEdit.setOnClickListener { onEditClick(s) }
            holder.btnViewAbsents.setOnClickListener { onViewAbsentsClick(s) }
        }

        override fun getItemCount() = items.size
    }
}
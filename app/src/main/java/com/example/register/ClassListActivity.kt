package com.example.register

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.*
import kotlin.collections.ArrayList

class ClassListActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var listView: ListView
    private lateinit var emptyLayout: View
    private lateinit var fabAddClass: FloatingActionButton
    private val list = ArrayList<ClassModel>()
    private var targetActivity: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_class_list)

        targetActivity = intent.getStringExtra("TARGET_ACTIVITY")

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        
        if (targetActivity == "SET_MAIN_CLASS") {
            supportActionBar?.title = "Welcome! Add Your Class"
            supportActionBar?.setDisplayHomeAsUpEnabled(false)
        } else {
            supportActionBar?.setDisplayHomeAsUpEnabled(true)
            toolbar.setNavigationOnClickListener { finish() }
        }

        listView = findViewById(R.id.listClasses)
        emptyLayout = findViewById(R.id.layoutEmpty)
        fabAddClass = findViewById(R.id.fabAddClass)
        dbHelper = DatabaseHelper(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (targetActivity == "SET_MAIN_CLASS" && list.isNotEmpty()) {
                    // If there's at least one class, select the first one (most likely the one just created)
                    setMainClass(list[0])
                } else {
                    // If no classes or not in setup mode, proceed with default back action
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        fabAddClass.setOnClickListener {
            startActivity(Intent(this, AddClassActivity::class.java))
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val selectedClass = list[position]
            when (targetActivity) {
                "SET_MAIN_CLASS" -> setMainClass(selectedClass)
                else -> checkAndNavigateToAttendance(selectedClass)
            }
        }

        listView.setOnItemLongClickListener { _, _, position, _ ->
            val selectedClass = list[position]
            showClassOptionsDialog(selectedClass)
            true
        }
    }

    override fun onResume() {
        super.onResume()
        loadClasses()
    }

    private fun setMainClass(selectedClass: ClassModel) {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        prefs.edit {
            putInt("selected_class_id", selectedClass.id)
            putString("selected_class_name", selectedClass.className)
        }

        // Refresh Widget
        val refreshIntent = Intent("com.example.register.ACTION_WIDGET_REFRESH")
        refreshIntent.`package` = packageName
        sendBroadcast(refreshIntent)

        // After adding the first class, check if it has students
        if (getStudentCount(selectedClass.id) == 0) {
            val intent = Intent(this, StudentRecordActivity::class.java)
            intent.putExtra("CLASS_ID", selectedClass.id)
            intent.putExtra("CLASS_NAME", selectedClass.className)
            intent.putExtra("FIRST_TIME_SETUP", true)
            startActivity(intent)
            finish()
        } else {
            val intent = Intent(this, MainActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            finish()
        }
    }

    private fun getStudentCount(classId: Int): Int {
        val repository = StudentRepository(dbHelper.readableDatabase)
        return repository.getStudentCount(classId)
    }

    private fun checkAndNavigateToAttendance(selectedClass: ClassModel) {
        val studentCount = getStudentCount(selectedClass.id)
        if (studentCount == 0) {
            AlertDialog.Builder(this)
                .setTitle("No Students")
                .setMessage("This class has no students. Please add students before marking attendance.")
                .setPositiveButton("Add Students") { _, _ ->
                    val intent = Intent(this, StudentRecordActivity::class.java)
                    intent.putExtra("CLASS_ID", selectedClass.id)
                    intent.putExtra("CLASS_NAME", selectedClass.className)
                    startActivity(intent)
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }

        val calendar = Calendar.getInstance()
        if (calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            AlertDialog.Builder(this)
                .setTitle("Sunday Detected")
                .setMessage("Today is Sunday. Are you sure you want to take attendance today?")
                .setPositiveButton("Yes") { _, _ ->
                    navigateToAttendance(selectedClass)
                }
                .setNegativeButton("No", null)
                .show()
        } else {
            navigateToAttendance(selectedClass)
        }
    }

    private fun navigateToAttendance(selectedClass: ClassModel) {
        val intent = Intent(this, AttendanceActivity::class.java)
        intent.putExtra("CLASS_ID", selectedClass.id)
        intent.putExtra("CLASS_NAME", selectedClass.className)
        startActivity(intent)
    }

    private fun loadClasses() {
        list.clear()
        val repository = ClassRepository(dbHelper.readableDatabase)
        list.addAll(repository.getAllClasses())

        if (list.isEmpty()) {
            emptyLayout.visibility = View.VISIBLE
            listView.visibility = View.GONE
        } else {
            emptyLayout.visibility = View.GONE
            listView.visibility = View.VISIBLE
        }

        val adapter = ClassAdapter(this, list)
        listView.adapter = adapter
    }

    private fun showClassOptionsDialog(classModel: ClassModel) {
        val options = arrayOf("Edit Class (Students)", "Attendance Sheet", "Edit Name", "Delete Class")
        AlertDialog.Builder(this)
            .setTitle(classModel.className)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val intent = Intent(this, StudentRecordActivity::class.java)
                        intent.putExtra("CLASS_ID", classModel.id)
                        intent.putExtra("CLASS_NAME", classModel.className)
                        startActivity(intent)
                    }
                    1 -> {
                        val intent = Intent(this, AttendanceSheetActivity::class.java)
                        intent.putExtra("CLASS_ID", classModel.id)
                        intent.putExtra("CLASS_NAME", classModel.className)
                        startActivity(intent)
                    }
                    2 -> showEditClassDialog(classModel)
                    3 -> showDeleteClassConfirmDialog(classModel)
                }
            }
            .show()
    }

    private fun showEditClassDialog(classModel: ClassModel) {
        val editText = EditText(this)
        editText.setText(classModel.className)
        val padding = (16 * resources.displayMetrics.density).toInt()
        val container = FrameLayout(this)
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(padding, padding / 2, padding, padding / 2)
        editText.layoutParams = params
        container.addView(editText)

        AlertDialog.Builder(this)
            .setTitle("Edit Class Name")
            .setView(container)
            .setPositiveButton("Update") { _, _ ->
                val newName = editText.text.toString().trim()
                if (newName.isNotEmpty()) {
                    val repository = ClassRepository(dbHelper.writableDatabase)
                    repository.updateClassName(classModel.id, newName)
                    
                    val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                    if (prefs.getInt("selected_class_id", -1) == classModel.id) {
                        prefs.edit { putString("selected_class_name", newName) }
                        sendBroadcast(Intent("com.example.register.ACTION_WIDGET_REFRESH").apply { `package` = packageName })
                    }
                    
                    loadClasses()
                    Toast.makeText(this, "Class updated", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteClassConfirmDialog(classModel: ClassModel) {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Delete Class")
            .setMessage("Are you sure you want to delete ${classModel.className}? This will delete all students and attendance records associated with it.")
            .setPositiveButton("Delete") { _, _ ->
                val repository = ClassRepository(dbHelper.writableDatabase)
                repository.deleteClass(classModel.id)
                
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                if (prefs.getInt("selected_class_id", -1) == classModel.id) {
                    prefs.edit {
                        remove("selected_class_id")
                        remove("selected_class_name")
                    }
                    sendBroadcast(Intent("com.example.register.ACTION_WIDGET_REFRESH").apply { `package` = packageName })
                }

                loadClasses()
                Toast.makeText(this, "Class deleted", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.RED)
        }
        dialog.show()
    }

    class ClassAdapter(context: Context, val items: List<ClassModel>) : 
        ArrayAdapter<ClassModel>(context, R.layout.item_class, items) {
        
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context).inflate(R.layout.item_class, parent, false)
            val tvClassName = view.findViewById<TextView>(R.id.tvClassName)
            tvClassName.text = items[position].className
            return view
        }
    }
}
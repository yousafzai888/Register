package com.example.register

import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.text.SimpleDateFormat
import java.util.*

class TodoActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var rvTodos: RecyclerView
    private lateinit var layoutEmpty: View
    private val todoList = mutableListOf<TodoModel>()
    private lateinit var adapter: TodoAdapter
    private val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_todo)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        dbHelper = DatabaseHelper(this)
        rvTodos = findViewById(R.id.rvTodos)
        layoutEmpty = findViewById(R.id.layoutEmpty)
        val fabAddTodo = findViewById<FloatingActionButton>(R.id.fabAddTodo)

        rvTodos.layoutManager = LinearLayoutManager(this)
        loadTodos()

        fabAddTodo.setOnClickListener {
            showAddTodoDialog()
        }
    }

    private fun loadTodos() {
        todoList.clear()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM todos ORDER BY is_completed ASC, id DESC", null)

        while (cursor.moveToNext()) {
            todoList.add(
                TodoModel(
                    cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    cursor.getString(cursor.getColumnIndexOrThrow("task")),
                    cursor.getString(cursor.getColumnIndexOrThrow("date")),
                    cursor.getInt(cursor.getColumnIndexOrThrow("is_completed")) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow("reminder_enabled")) == 1,
                    if (cursor.isNull(cursor.getColumnIndexOrThrow("reminder_time"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("reminder_time"))
                )
            )
        }
        cursor.close()

        if (todoList.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            rvTodos.visibility = View.GONE
        } else {
            layoutEmpty.visibility = View.GONE
            rvTodos.visibility = View.VISIBLE
        }

        adapter = TodoAdapter(todoList, 
            onStatusChanged = { todo, isChecked -> updateTodoStatus(todo, isChecked) },
            onDelete = { todo -> deleteTodo(todo) }
        )
        rvTodos.adapter = adapter
    }

    private fun showAddTodoDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_todo, null)
        val etTask = dialogView.findViewById<EditText>(R.id.etTask)
        val switchReminder = dialogView.findViewById<Switch>(R.id.switchReminder)
        val btnDateTime = dialogView.findViewById<Button>(R.id.btnDateTime)
        
        var selectedReminderTime: Long? = null
        val calendar = Calendar.getInstance()

        btnDateTime.setOnClickListener {
            DatePickerDialog(this, { _, year, month, day ->
                calendar.set(Calendar.YEAR, year)
                calendar.set(Calendar.MONTH, month)
                calendar.set(Calendar.DAY_OF_MONTH, day)
                
                TimePickerDialog(this, { _, hour, minute ->
                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                    calendar.set(Calendar.MINUTE, minute)
                    calendar.set(Calendar.SECOND, 0)
                    
                    selectedReminderTime = calendar.timeInMillis
                    btnDateTime.text = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(calendar.time)
                }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show()
                
            }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
        }

        switchReminder.setOnCheckedChangeListener { _, isChecked ->
            btnDateTime.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        AlertDialog.Builder(this)
            .setTitle("Add New Task")
            .setView(dialogView)
            .setPositiveButton("Add") { _, _ ->
                val task = etTask.text.toString().trim()
                if (task.isNotEmpty()) {
                    addTodoToDb(task, switchReminder.isChecked, selectedReminderTime)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addTodoToDb(task: String, reminderEnabled: Boolean, reminderTime: Long?) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("task", task)
            put("date", sdf.format(Date()))
            put("is_completed", 0)
            put("reminder_enabled", if (reminderEnabled) 1 else 0)
            put("reminder_time", reminderTime)
        }
        val id = db.insert("todos", null, values)
        
        loadTodos()
        
        if (reminderEnabled && reminderTime != null && id != -1L) {
            scheduleReminder(id.toInt(), task, reminderTime)
            Toast.makeText(this, "Reminder scheduled", Toast.LENGTH_SHORT).show()
        }
    }

    private fun scheduleReminder(taskId: Int, taskText: String, timeInMillis: Long) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ReminderReceiver::class.java).apply {
            putExtra("TASK_ID", taskId)
            putExtra("TASK_TEXT", taskText)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this, taskId, intent, 
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent)
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent)
        }
    }

    private fun updateTodoStatus(todo: TodoModel, isCompleted: Boolean) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("is_completed", if (isCompleted) 1 else 0)
        }
        db.update("todos", values, "id = ?", arrayOf(todo.id.toString()))
        todo.isCompleted = isCompleted
    }

    private fun deleteTodo(todo: TodoModel) {
        dbHelper.writableDatabase.delete("todos", "id = ?", arrayOf(todo.id.toString()))
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(this, todo.id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
        }
        loadTodos()
    }

    inner class TodoAdapter(
        private val items: List<TodoModel>,
        private val onStatusChanged: (TodoModel, Boolean) -> Unit,
        private val onDelete: (TodoModel) -> Unit
    ) : RecyclerView.Adapter<TodoAdapter.ViewHolder>() {

        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val cbCompleted: CheckBox = v.findViewById(R.id.cbCompleted)
            val tvTask: TextView = v.findViewById(R.id.tvTask)
            val tvReminder: TextView = v.findViewById(R.id.tvReminder)
            val btnDelete: ImageButton = v.findViewById(R.id.btnDelete)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_todo, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.tvTask.text = item.task
            holder.cbCompleted.setOnCheckedChangeListener(null)
            holder.cbCompleted.isChecked = item.isCompleted
            
            if (item.reminderEnabled && item.reminderTime != null) {
                holder.tvReminder.visibility = View.VISIBLE
                val timeStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(item.reminderTime!!))
                holder.tvReminder.text = "Reminder: $timeStr"
            } else {
                holder.tvReminder.visibility = View.GONE
            }

            if (item.isCompleted) {
                holder.tvTask.paintFlags = holder.tvTask.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                holder.tvTask.setTextColor(getColor(R.color.text_tertiary))
            } else {
                holder.tvTask.paintFlags = holder.tvTask.paintFlags and android.graphics.Paint.STRIKE_THRU_TEXT_FLAG.inv()
                holder.tvTask.setTextColor(getColor(R.color.text_primary))
            }

            holder.cbCompleted.setOnCheckedChangeListener { _, isChecked ->
                onStatusChanged(item, isChecked)
                notifyItemChanged(position)
            }

            holder.btnDelete.setOnClickListener {
                onDelete(item)
            }
        }

        override fun getItemCount() = items.size
    }
}

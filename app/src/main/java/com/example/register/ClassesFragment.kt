package com.example.register

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton

class ClassesFragment : Fragment() {

    private lateinit var rvClasses: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var fabAddClass: FloatingActionButton
    private lateinit var dbHelper: DatabaseHelper
    private val classList = ArrayList<ClassModel>()
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_classes, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvClasses = view.findViewById(R.id.rvClasses)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        fabAddClass = view.findViewById(R.id.fabAddClass)
        
        dbHelper = DatabaseHelper(requireContext())

        rvClasses.layoutManager = LinearLayoutManager(requireContext())

        fabAddClass.setOnClickListener {
            startActivity(Intent(requireContext(), AddClassActivity::class.java))
        }

        loadClasses()
    }

    private fun loadClasses() {
        classList.clear()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM classes", null)

        while (cursor.moveToNext()) {
            val id = cursor.getInt(cursor.getColumnIndexOrThrow("id"))
            val name = cursor.getString(cursor.getColumnIndexOrThrow("class_name"))
            classList.add(ClassModel(id, name))
        }
        cursor.close()

        if (classList.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            rvClasses.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            rvClasses.visibility = View.VISIBLE
            rvClasses.adapter = ClassAdapter(requireContext(), classList,
                onItemClick = { selectedClass ->
                    val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    prefs.edit().apply {
                        putInt("selected_class_id", selectedClass.id)
                        putString("selected_class_name", selectedClass.className)
                        apply()
                    }
                    refreshWidget()
                    val intent = Intent(requireContext(), MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    Toast.makeText(requireContext(), "Switched to ${selectedClass.className}", Toast.LENGTH_SHORT).show()
                },
                onItemLongClick = { selectedClass ->
                    showClassOptionsDialog(selectedClass)
                }
            )
        }
    }

    private fun showClassOptionsDialog(classModel: ClassModel) {
        val options = arrayOf("Add Students", "Edit Class", "Edit Name", "Delete Class")
        AlertDialog.Builder(requireContext())
            .setTitle(classModel.className)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val intent = Intent(requireContext(), AttendanceActivity::class.java)
                        intent.putExtra("CLASS_ID", classModel.id)
                        intent.putExtra("CLASS_NAME", classModel.className)
                        intent.putExtra("SHOW_ADD_STUDENT", true)
                        startActivity(intent)
                    }
                    1 -> {
                        val intent = Intent(requireContext(), StudentRecordActivity::class.java)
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
        val editText = EditText(requireContext())
        editText.setText(classModel.className)
        val padding = (16 * resources.displayMetrics.density).toInt()
        val container = FrameLayout(requireContext())
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(padding, padding / 2, padding, padding / 2)
        editText.layoutParams = params
        container.addView(editText)

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Class Name")
            .setView(container)
            .setPositiveButton("Update") { _, _ ->
                val newName = editText.text.toString().trim()
                if (newName.isNotEmpty()) {
                    val db = dbHelper.writableDatabase
                    val values = ContentValues().apply { put("class_name", newName) }
                    db.update("classes", values, "id = ?", arrayOf(classModel.id.toString()))

                    val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    if (prefs.getInt("selected_class_id", -1) == classModel.id) {
                        prefs.edit().putString("selected_class_name", newName).apply()
                        refreshWidget()
                    }

                    loadClasses()
                    Toast.makeText(requireContext(), "Class updated", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteClassConfirmDialog(classModel: ClassModel) {
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Delete Class")
            .setMessage("Are you sure you want to delete ${classModel.className}? This will delete all students and attendance records associated with it.")
            .setPositiveButton("Delete") { _, _ ->
                val db = dbHelper.writableDatabase
                db.delete("classes", "id = ?", arrayOf(classModel.id.toString()))
                db.delete("students", "class_id = ?", arrayOf(classModel.id.toString()))

                val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                if (prefs.getInt("selected_class_id", -1) == classModel.id) {
                    prefs.edit().apply {
                        remove("selected_class_id")
                        remove("selected_class_name")
                        apply()
                    }
                    refreshWidget()
                }

                loadClasses()
                Toast.makeText(requireContext(), "Class deleted", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.RED)
        }
        dialog.show()
    }

    private fun refreshWidget() {
        val intent = Intent(requireContext(), AttendanceWidget::class.java).apply {
            action = "com.example.register.ACTION_WIDGET_REFRESH"
        }
        requireContext().sendBroadcast(intent)
    }

    class ClassAdapter(
        private val context: Context,
        private val items: List<ClassModel>,
        private val onItemClick: (ClassModel) -> Unit,
        private val onItemLongClick: (ClassModel) -> Unit
    ) : RecyclerView.Adapter<ClassAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvClassName: TextView = v.findViewById(R.id.tvClassName)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(context).inflate(R.layout.item_class, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.tvClassName.text = item.className
            holder.itemView.setOnClickListener { onItemClick(item) }
            holder.itemView.setOnLongClickListener {
                onItemLongClick(item)
                true
            }
        }

        override fun getItemCount() = items.size
    }

    override fun onResume() {
        super.onResume()
        loadClasses()
    }

    override fun onPause() {
        super.onPause()
    }
}

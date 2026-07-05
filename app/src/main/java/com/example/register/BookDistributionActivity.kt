package com.example.register

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class BookDistributionActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var bookRepo: BookRepository
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: BookAdapter
    
    private var classId: Int = -1
    private var className: String? = null
    private var currentSemester: String = "Semester 1"

    private val expandedPositions = mutableSetOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_book_distribution)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME")
        
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val start = prefs.getString("semester_start", "")
        val end = prefs.getString("semester_end", "")
        currentSemester = if (!start.isNullOrEmpty() && !end.isNullOrEmpty()) {
            "$start to $end"
        } else {
            "Current Semester"
        }

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = className ?: "Book Distribution"
        toolbar.setNavigationOnClickListener { finish() }

        dbHelper = DatabaseHelper(this)
        bookRepo = BookRepository(dbHelper.writableDatabase)

        recyclerView = findViewById(R.id.recyclerViewBooks)
        recyclerView.layoutManager = LinearLayoutManager(this)
        
        loadData()
    }

    private fun loadData() {
        val records = bookRepo.getBookRecordsForClass(classId, currentSemester)
        adapter = BookAdapter(records.toMutableList()) { record, position ->
            showEditDialog(record, position)
        }
        recyclerView.adapter = adapter
    }

    private fun showEditDialog(record: BookRecord, position: Int) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_books, null)
        val etIssued = view.findViewById<EditText>(R.id.etBooksIssued)
        val etReturned = view.findViewById<EditText>(R.id.etBooksReturned)
        val etNote = view.findViewById<EditText>(R.id.etBookNote)
        
        // Smart behavior: Select all text on focus so user doesn't have to delete the zero
        etIssued.setSelectAllOnFocus(true)
        etReturned.setSelectAllOnFocus(true)
        
        etIssued.setText(record.booksIssued.toString())
        etReturned.setText(record.booksReturned.toString())
        etNote.setText(record.note ?: "")

        AlertDialog.Builder(this)
            .setTitle("Books: ${record.studentName}")
            .setView(view)
            .setPositiveButton("Save") { _, _ ->
                val issued = etIssued.text.toString().toIntOrNull() ?: 0
                val returned = etReturned.text.toString().toIntOrNull() ?: 0
                val note = etNote.text.toString().trim()
                
                record.booksIssued = issued
                record.booksReturned = returned
                record.note = note.ifEmpty { null }
                
                if (record.issueDate == null && issued > 0) {
                    record.issueDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                }
                if (record.returnDate == null && returned > 0) {
                    record.returnDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                }
                
                bookRepo.updateBookRecord(record, currentSemester)
                adapter.notifyItemChanged(position)
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    inner class BookAdapter(
        private val items: List<BookRecord>,
        private val onItemClick: (BookRecord, Int) -> Unit
    ) : RecyclerView.Adapter<BookAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tvStudentName)
            val tvRoll: TextView = view.findViewById(R.id.tvRollNo)
            val tvIssued: TextView = view.findViewById(R.id.tvIssuedCount)
            val tvReturned: TextView = view.findViewById(R.id.tvReturnedCount)
            val btnToggleNote: ImageView = view.findViewById(R.id.btnToggleNote)
            val tvNoteContent: TextView = view.findViewById(R.id.tvNoteContent)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_book_student, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.tvName.text = item.studentName
            holder.tvRoll.text = getString(R.string.student_roll_no, item.rollNo)
            holder.tvIssued.text = item.booksIssued.toString()
            holder.tvReturned.text = item.booksReturned.toString()
            
            // Note visibility toggle
            val isExpanded = expandedPositions.contains(position)
            holder.tvNoteContent.visibility = if (isExpanded && !item.note.isNullOrEmpty()) View.VISIBLE else View.GONE
            holder.tvNoteContent.text = item.note ?: ""
            
            // Dim the icon if there is no note
            holder.btnToggleNote.alpha = if (item.note.isNullOrEmpty()) 0.3f else 1.0f

            holder.btnToggleNote.setOnClickListener {
                if (expandedPositions.contains(position)) {
                    expandedPositions.remove(position)
                } else {
                    expandedPositions.add(position)
                }
                notifyItemChanged(position)
            }
            
            holder.itemView.setOnClickListener { onItemClick(item, position) }
        }

        override fun getItemCount() = items.size
    }
}

package com.example.register

import android.app.DatePickerDialog
import android.content.ContentValues
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.text.SimpleDateFormat
import java.util.*

class SyllabusActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var rvSyllabus: RecyclerView
    private lateinit var chipGroupSubjects: ChipGroup
    private lateinit var chipGroupFilters: ChipGroup
    private lateinit var layoutEmpty: View
    
    private lateinit var tvOverallPercentage: TextView
    private lateinit var progressOverall: LinearProgressIndicator
    private lateinit var tvCompletedStats: TextView
    private lateinit var tvRemainingStats: TextView
    
    private lateinit var cardPendingDelayed: View
    private lateinit var rvPendingDelayed: RecyclerView

    private var classId: Int = -1
    private var selectedSubject: String? = null
    private var currentFilter: String = "All"
    
    private val unitList = mutableListOf<UnitModel>()
    private lateinit var unitAdapter: UnitAdapter
    
    private val sdf = SimpleDateFormat("dd MMM", Locale.getDefault())
    private val dbSdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_syllabus)

        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        classId = prefs.getInt("selected_class_id", -1)

        setupToolbar()
        initViews()
        loadSubjects()
    }

    private fun setupToolbar() {
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
    }

    private fun initViews() {
        dbHelper = DatabaseHelper(this)
        rvSyllabus = findViewById(R.id.rvSyllabus)
        chipGroupSubjects = findViewById(R.id.chipGroupSubjects)
        chipGroupFilters = findViewById(R.id.chipGroupFilters)
        layoutEmpty = findViewById(R.id.layoutEmpty)
        
        tvOverallPercentage = findViewById(R.id.tvOverallPercentage)
        progressOverall = findViewById(R.id.progressOverall)
        tvCompletedStats = findViewById(R.id.tvCompletedStats)
        tvRemainingStats = findViewById(R.id.tvRemainingStats)
        
        cardPendingDelayed = findViewById(R.id.cardPendingDelayed)
        rvPendingDelayed = findViewById(R.id.rvPendingDelayed)

        rvSyllabus.layoutManager = LinearLayoutManager(this)
        rvPendingDelayed.layoutManager = LinearLayoutManager(this)

        findViewById<FloatingActionButton>(R.id.fabAdd).setOnClickListener {
            showAddOptionsDialog()
        }

        chipGroupFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: View.NO_ID
            currentFilter = when (checkedId) {
                R.id.chipPending -> "Pending"
                R.id.chipDelayed -> "Delayed"
                R.id.chipCompleted -> "Completed"
                else -> "All"
            }
            selectedSubject?.let { loadSyllabusData(it) }
        }
    }

    private fun loadSubjects() {
        chipGroupSubjects.removeAllViews()
        val subjects = mutableSetOf<String>()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT DISTINCT subject FROM syllabus_units WHERE class_id = ?", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            subjects.add(cursor.getString(0))
        }
        cursor.close()

        // Ensure newly added subject is visible even if it has no units yet
        selectedSubject?.let { subjects.add(it) }

        val addChip = Chip(this).apply {
            text = "+ Add Subject"
            isCheckable = false
            setOnClickListener { showAddSubjectDialog() }
        }
        chipGroupSubjects.addView(addChip)

        subjects.forEach { sub ->
            val chip = Chip(this).apply {
                text = sub
                isCheckable = true
                if (sub == selectedSubject) {
                    isChecked = true
                }
                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        selectedSubject = sub
                        loadSyllabusData(sub)
                    }
                }
            }
            chipGroupSubjects.addView(chip)
        }
        
        if (subjects.isNotEmpty() && selectedSubject == null) {
            val firstSub = subjects.first()
            selectedSubject = firstSub
            (chipGroupSubjects.getChildAt(1) as? Chip)?.isChecked = true
        } else if (subjects.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
        }
    }

    private fun loadSyllabusData(subject: String) {
        unitList.clear()
        val db = dbHelper.readableDatabase
        
        val unitCursor = db.rawQuery("SELECT * FROM syllabus_units WHERE class_id = ? AND subject = ?", arrayOf(classId.toString(), subject))
        
        var totalTopics = 0
        var totalCompleted = 0
        val pendingDelayedTopics = mutableListOf<TopicModel>()

        while (unitCursor.moveToNext()) {
            val unitId = unitCursor.getInt(unitCursor.getColumnIndexOrThrow("id"))
            val unitName = unitCursor.getString(unitCursor.getColumnIndexOrThrow("name"))
            
            val topics = mutableListOf<TopicModel>()
            val topicCursor = db.rawQuery("SELECT * FROM syllabus_topics WHERE unit_id = ?", arrayOf(unitId.toString()))
            
            var unitCompleted = 0
            while (topicCursor.moveToNext()) {
                val topic = TopicModel(
                    topicCursor.getInt(topicCursor.getColumnIndexOrThrow("id")),
                    unitId,
                    topicCursor.getString(topicCursor.getColumnIndexOrThrow("name")),
                    topicCursor.getLong(topicCursor.getColumnIndexOrThrow("planned_date")),
                    if (topicCursor.isNull(topicCursor.getColumnIndexOrThrow("actual_date"))) null else topicCursor.getLong(topicCursor.getColumnIndexOrThrow("actual_date")),
                    topicCursor.getString(topicCursor.getColumnIndexOrThrow("status")),
                    topicCursor.getInt(topicCursor.getColumnIndexOrThrow("planned_duration")),
                    topicCursor.getInt(topicCursor.getColumnIndexOrThrow("actual_duration")),
                    topicCursor.getString(topicCursor.getColumnIndexOrThrow("notes"))
                )
                
                // Logic for "Delayed" status
                val today = Calendar.getInstance().timeInMillis
                if (topic.status != "Completed" && topic.plannedDate < today) {
                    topic.status = "Delayed"
                }

                totalTopics++
                if (topic.status == "Completed") {
                    totalCompleted++
                    unitCompleted++
                }

                if (topic.status == "Pending" || topic.status == "Delayed") {
                    pendingDelayedTopics.add(topic)
                }

                // Filter logic
                val matchesFilter = when (currentFilter) {
                    "Pending" -> topic.status == "Pending" || topic.status == "Delayed"
                    "Delayed" -> topic.status == "Delayed"
                    "Completed" -> topic.status == "Completed"
                    else -> true
                }

                if (matchesFilter) {
                    topics.add(topic)
                }
            }
            topicCursor.close()
            
            if (topics.isNotEmpty() || currentFilter == "All") {
                unitList.add(UnitModel(unitId, unitName, topics, unitCompleted))
            }
        }
        unitCursor.close()

        updateSummaryUI(totalTopics, totalCompleted)
        updatePendingSection(pendingDelayedTopics)

        if (unitList.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            rvSyllabus.visibility = View.GONE
        } else {
            layoutEmpty.visibility = View.GONE
            rvSyllabus.visibility = View.VISIBLE
            unitAdapter = UnitAdapter(unitList, 
                onTopicChecked = { topic, isChecked -> handleTopicCheck(topic, isChecked) },
                onTopicClick = { topic -> showTopicDetailSheet(topic) }
            )
            rvSyllabus.adapter = unitAdapter
        }
    }

    private fun updateSummaryUI(total: Int, completed: Int) {
        val percent = if (total > 0) (completed * 100) / total else 0
        tvOverallPercentage.text = "$percent%"
        progressOverall.progress = percent
        tvCompletedStats.text = "Completed: $completed / $total topics"
        tvRemainingStats.text = "Remaining: ${total - completed} topics"
    }

    private fun updatePendingSection(topics: List<TopicModel>) {
        if (topics.isNotEmpty()) {
            cardPendingDelayed.visibility = View.VISIBLE
            rvPendingDelayed.adapter = PendingTopicAdapter(topics) { topic -> showTopicDetailSheet(topic) }
        } else {
            cardPendingDelayed.visibility = View.GONE
        }
    }

    private fun handleTopicCheck(topic: TopicModel, isChecked: Boolean) {
        val newStatus = if (isChecked) "Completed" else "Pending"
        val actualDate = if (isChecked) Calendar.getInstance().timeInMillis else null
        
        val values = ContentValues().apply {
            put("status", newStatus)
            put("actual_date", actualDate)
        }
        dbHelper.writableDatabase.update("syllabus_topics", values, "id = ?", arrayOf(topic.id.toString()))
        selectedSubject?.let { loadSyllabusData(it) }
    }

    private fun showAddOptionsDialog() {
        val options = arrayOf("Add Unit", "Add Topic")
        AlertDialog.Builder(this)
            .setTitle("Add Syllabus Content")
            .setItems(options) { _, which ->
                if (which == 0) showAddUnitDialog() else showAddTopicDialog()
            }
            .show()
    }

    private fun showAddSubjectDialog() {
        val et = EditText(this)
        et.hint = "Subject Name"
        
        val padding = (24 * resources.displayMetrics.density).toInt()
        val container = FrameLayout(this)
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(padding, padding / 2, padding, 0)
        et.layoutParams = params
        container.addView(et)

        AlertDialog.Builder(this)
            .setTitle("New Subject")
            .setView(container)
            .setPositiveButton("Add") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isNotEmpty()) {
                    selectedSubject = name
                    loadSubjects()
                    loadSyllabusData(name)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddUnitDialog() {
        if (selectedSubject == null) {
            Toast.makeText(this, "Select a subject first", Toast.LENGTH_SHORT).show()
            return
        }
        val et = EditText(this)
        et.hint = "Unit Name (e.g., Unit 1: Algebra)"
        
        val padding = (24 * resources.displayMetrics.density).toInt()
        val container = FrameLayout(this)
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(padding, padding / 2, padding, 0)
        et.layoutParams = params
        container.addView(et)

        AlertDialog.Builder(this).setTitle("New Unit").setView(container)
            .setPositiveButton("Add") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isNotEmpty()) {
                    val v = ContentValues().apply {
                        put("class_id", classId)
                        put("subject", selectedSubject)
                        put("name", name)
                    }
                    dbHelper.writableDatabase.insert("syllabus_units", null, v)
                    selectedSubject?.let { loadSyllabusData(it) }
                }
            }.show()
    }

    private fun showAddTopicDialog() {
        if (unitList.isEmpty()) {
            Toast.makeText(this, "Add a unit first", Toast.LENGTH_SHORT).show()
            return
        }
        
        val unitNames = unitList.map { it.name }.toTypedArray()
        
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_topic_simple, null)
        val etTopic = dialogView.findViewById<EditText>(R.id.etTopicName)
        val spinner = dialogView.findViewById<Spinner>(R.id.spinnerUnits)
        
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, unitNames)
        
        AlertDialog.Builder(this).setTitle("New Topic").setView(dialogView)
            .setPositiveButton("Add") { _, _ ->
                val name = etTopic.text.toString().trim()
                val unitId = unitList[spinner.selectedItemPosition].id
                if (name.isNotEmpty()) {
                    val v = ContentValues().apply {
                        put("unit_id", unitId)
                        put("name", name)
                        put("planned_date", Calendar.getInstance().timeInMillis)
                        put("status", "Pending")
                        put("planned_duration", 1)
                        put("actual_duration", 0)
                    }
                    dbHelper.writableDatabase.insert("syllabus_topics", null, v)
                    selectedSubject?.let { loadSyllabusData(it) }
                }
            }.show()
    }

    private fun showTopicDetailSheet(topic: TopicModel) {
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_syllabus_topic, null)
        
        val etName = view.findViewById<EditText>(R.id.etTopicName)
        val btnPlanned = view.findViewById<Button>(R.id.btnPlannedDate)
        val btnActual = view.findViewById<Button>(R.id.btnActualDate)
        val etPlannedDur = view.findViewById<EditText>(R.id.etPlannedDuration)
        val etActualDur = view.findViewById<EditText>(R.id.etActualDuration)
        val etNotes = view.findViewById<EditText>(R.id.etNotes)
        
        etName.setText(topic.name)
        etPlannedDur.setText(topic.plannedDuration.toString())
        etActualDur.setText(topic.actualDuration.toString())
        etNotes.setText(topic.notes)
        
        var plannedDate = topic.plannedDate
        var actualDate = topic.actualDate
        
        btnPlanned.text = "Planned: ${sdf.format(Date(plannedDate))}"
        actualDate?.let { btnActual.text = "Taught: ${sdf.format(Date(it))}" } ?: run { btnActual.text = "Select Taught Date" }

        btnPlanned.setOnClickListener {
            val cal = Calendar.getInstance().apply { timeInMillis = plannedDate }
            DatePickerDialog(this, { _, y, m, d ->
                cal.set(y, m, d)
                plannedDate = cal.timeInMillis
                btnPlanned.text = "Planned: ${sdf.format(Date(plannedDate))}"
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }

        btnActual.setOnClickListener {
            val cal = Calendar.getInstance().apply { timeInMillis = actualDate ?: timeInMillis }
            DatePickerDialog(this, { _, y, m, d ->
                cal.set(y, m, d)
                actualDate = cal.timeInMillis
                btnActual.text = "Taught: ${sdf.format(Date(actualDate!!))}"
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }

        view.findViewById<Button>(R.id.btnSave).setOnClickListener {
            val v = ContentValues().apply {
                put("name", etName.text.toString())
                put("planned_date", plannedDate)
                put("actual_date", actualDate)
                put("planned_duration", etPlannedDur.text.toString().toIntOrNull() ?: 0)
                put("actual_duration", etActualDur.text.toString().toIntOrNull() ?: 0)
                put("notes", etNotes.text.toString())
                
                if (actualDate != null && actualDate!! > 0) {
                    put("status", "Completed")
                }
            }
            dbHelper.writableDatabase.update("syllabus_topics", v, "id = ?", arrayOf(topic.id.toString()))
            sheet.dismiss()
            selectedSubject?.let { loadSyllabusData(it) }
        }

        sheet.setContentView(view)
        sheet.show()
    }

    // --- Adapters ---

    inner class UnitAdapter(
        private val units: List<UnitModel>,
        private val onTopicChecked: (TopicModel, Boolean) -> Unit,
        private val onTopicClick: (TopicModel) -> Unit
    ) : RecyclerView.Adapter<UnitAdapter.ViewHolder>() {

        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvName: TextView = v.findViewById(R.id.tvUnitName)
            val tvStats: TextView = v.findViewById(R.id.tvUnitStats)
            val progress: LinearProgressIndicator = v.findViewById(R.id.progressUnit)
            val rvTopics: RecyclerView = v.findViewById(R.id.rvTopics)
            val ivExpand: ImageView = v.findViewById(R.id.ivExpand)
            val header: View = v.findViewById(R.id.layoutUnitHeader)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_syllabus_unit, parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val unit = units[position]
            holder.tvName.text = unit.name
            val total = unit.topics.size
            holder.tvStats.text = "${unit.completedCount} / $total topics completed"
            holder.progress.progress = if (total > 0) (unit.completedCount * 100) / total else 0
            
            holder.rvTopics.layoutManager = LinearLayoutManager(this@SyllabusActivity)
            holder.rvTopics.adapter = TopicAdapter(unit.topics, onTopicChecked, onTopicClick)
            
            holder.rvTopics.visibility = if (unit.isExpanded) View.VISIBLE else View.GONE
            holder.ivExpand.rotation = if (unit.isExpanded) 180f else 0f
            
            holder.header.setOnClickListener {
                unit.isExpanded = !unit.isExpanded
                notifyItemChanged(position)
            }
        }

        override fun getItemCount() = units.size
    }

    inner class TopicAdapter(
        private val topics: List<TopicModel>,
        private val onChecked: (TopicModel, Boolean) -> Unit,
        private val onClick: (TopicModel) -> Unit
    ) : RecyclerView.Adapter<TopicAdapter.ViewHolder>() {

        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val cb: CheckBox = v.findViewById(R.id.cbTopicStatus)
            val tvName: TextView = v.findViewById(R.id.tvTopicName)
            val tvPlanned: TextView = v.findViewById(R.id.tvPlannedDate)
            val tvTaught: TextView = v.findViewById(R.id.tvTaughtDate)
            val badge: TextView = v.findViewById(R.id.tvStatusBadge)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_syllabus_topic, parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val topic = topics[position]
            holder.tvName.text = topic.name
            holder.tvPlanned.text = "Planned: ${sdf.format(Date(topic.plannedDate))}"
            holder.tvTaught.text = "Taught: ${topic.actualDate?.let { sdf.format(Date(it)) } ?: "Not yet"}"
            
            holder.cb.setOnCheckedChangeListener(null)
            holder.cb.isChecked = topic.status == "Completed"
            holder.cb.setOnCheckedChangeListener { _, isChecked -> onChecked(topic, isChecked) }
            
            holder.badge.text = topic.status
            val badgeColor = when (topic.status) {
                "Completed" -> getColor(R.color.status_present)
                "Delayed" -> getColor(R.color.status_absent)
                "In Progress" -> getColor(R.color.status_leave)
                else -> getColor(R.color.gray_dark)
            }
            holder.badge.background.setTint(badgeColor)
            
            holder.itemView.setOnClickListener { onClick(topic) }
        }

        override fun getItemCount() = topics.size
    }

    inner class PendingTopicAdapter(
        private val topics: List<TopicModel>,
        private val onClick: (TopicModel) -> Unit
    ) : RecyclerView.Adapter<PendingTopicAdapter.ViewHolder>() {

        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvName: TextView = v.findViewById(android.R.id.text1)
            val tvSub: TextView = v.findViewById(android.R.id.text2)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_2, parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val topic = topics[position]
            holder.tvName.text = topic.name
            val delay = if (topic.status == "Delayed") " - DELAYED" else ""
            holder.tvSub.text = "Planned: ${sdf.format(Date(topic.plannedDate))}$delay"
            holder.tvName.setTextColor(getColor(R.color.text_primary))
            holder.tvSub.setTextColor(if (topic.status == "Delayed") getColor(R.color.error_red) else getColor(R.color.text_secondary))
            holder.itemView.setOnClickListener { onClick(topic) }
        }

        override fun getItemCount() = topics.size
    }
}

data class UnitModel(val id: Int, val name: String, val topics: List<TopicModel>, val completedCount: Int, var isExpanded: Boolean = false)
data class TopicModel(val id: Int, val unitId: Int, val name: String, val plannedDate: Long, val actualDate: Long?, var status: String, val plannedDuration: Int, val actualDuration: Int, val notes: String)

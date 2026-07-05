package com.example.register

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.database.sqlite.transaction
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class AttendanceSheetActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var tvCurrentMonth: TextView
    private lateinit var layoutHeaderDays: LinearLayout
    private lateinit var layoutColRoll: LinearLayout
    private lateinit var layoutColName: LinearLayout
    private lateinit var layoutDataColumns: LinearLayout
    private lateinit var stickyVerticalScroll: NestedScrollView
    private lateinit var dataVerticalScroll: NestedScrollView
    private lateinit var headerHorizontalScroll: HorizontalScrollView
    private lateinit var dataHorizontalScroll: HorizontalScrollView
    private lateinit var sheetContainer: View

    private var scaleGestureDetector: ScaleGestureDetector? = null
    private var scaleFactor = 1.0f
    private var baseWidth = -1
    private var baseHeight = -1
    
    private var classId: Int = -1
    private var className: String? = null
    private var currentCalendar: Calendar = Calendar.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_attendance_sheet)

        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME")

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Sheet: $className"

        dbHelper = DatabaseHelper(this)
        tvCurrentMonth = findViewById(R.id.tvCurrentMonth)
        layoutHeaderDays = findViewById(R.id.layoutHeaderDays)
        layoutColRoll = findViewById(R.id.layoutColRoll)
        layoutColName = findViewById(R.id.layoutColName)
        layoutDataColumns = findViewById(R.id.layoutDataColumns)
        stickyVerticalScroll = findViewById(R.id.stickyVerticalScroll)
        dataVerticalScroll = findViewById(R.id.dataVerticalScroll)
        headerHorizontalScroll = findViewById(R.id.headerHorizontalScroll)
        dataHorizontalScroll = findViewById(R.id.dataHorizontalScroll)
        sheetContainer = findViewById(R.id.sheetContainer)
        sheetContainer.post {
            baseWidth = sheetContainer.width
            baseHeight = sheetContainer.height
        }
        
        val btnPrevMonth = findViewById<ImageButton>(R.id.btnPrevMonth)
        val btnNextMonth = findViewById<ImageButton>(R.id.btnNextMonth)

        setupZoom()
        syncScrolls()
        updateMonthDisplay()

        btnPrevMonth.setOnClickListener {
            currentCalendar.add(Calendar.MONTH, -1)
            updateMonthDisplay()
        }

        btnNextMonth.setOnClickListener {
            currentCalendar.add(Calendar.MONTH, 1)
            updateMonthDisplay()
        }
    }

    private fun setupZoom() {
        scaleGestureDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (baseWidth <= 0 || baseHeight <= 0) return false

                scaleFactor *= detector.scaleFactor
                scaleFactor = scaleFactor.coerceIn(0.25f, 3.0f) // Allow zooming out to see more
                
                sheetContainer.pivotX = 0f
                sheetContainer.pivotY = 0f
                sheetContainer.scaleX = scaleFactor
                sheetContainer.scaleY = scaleFactor

                // Adjust layout params to expand the viewport when zooming out
                val params = sheetContainer.layoutParams
                params.width = (baseWidth / scaleFactor).toInt()
                params.height = (baseHeight / scaleFactor).toInt()
                sheetContainer.layoutParams = params
                
                return true
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        scaleGestureDetector?.onTouchEvent(ev!!)
        return super.dispatchTouchEvent(ev)
    }

    private fun syncScrolls() {
        // Synchronize Vertical Scrolling
        stickyVerticalScroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            dataVerticalScroll.scrollTo(0, scrollY)
        }
        dataVerticalScroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            stickyVerticalScroll.scrollTo(0, scrollY)
        }

        // Synchronize Horizontal Scrolling
        headerHorizontalScroll.setOnScrollChangeListener { _, scrollX, _, _, _ ->
            dataHorizontalScroll.scrollTo(scrollX, 0)
        }
        dataHorizontalScroll.setOnScrollChangeListener { _, scrollX, _, _, _ ->
            headerHorizontalScroll.scrollTo(scrollX, 0)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_attendance_sheet, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_mark_multi_holiday) {
            showMultiDayHolidayDialog()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun showMultiDayHolidayDialog() {
        val builder = MaterialDatePicker.Builder.dateRangePicker()
        builder.setTitleText("Select Holiday Range")
        val picker = builder.build()
        picker.show(supportFragmentManager, "multi_holiday")

        picker.addOnPositiveButtonClickListener { selection ->
            val start = selection.first
            val end = selection.second
            if (start != null && end != null) {
                showHolidayNameDialog(start, end)
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun showHolidayNameDialog(startMs: Long, endMs: Long) {
        val editText = EditText(this)
        editText.hint = "Holiday Name (e.g. Eid Holidays)"
        editText.setText("Holiday")
        editText.setSelection(editText.text.length)

        AlertDialog.Builder(this)
            .setTitle("Name your Holiday")
            .setView(editText)
            .setPositiveButton("Mark") { _, _ ->
                val reason = editText.text.toString().trim().ifEmpty { "Holiday" }
                saveHolidays(startMs, endMs, reason)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveHolidays(startMs: Long, endMs: Long, reason: String) {
        val db = dbHelper.writableDatabase
        val cal = Calendar.getInstance()
        cal.timeInMillis = startMs
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        db.transaction {
            while (cal.timeInMillis <= endMs) {
                val dateStr = sdf.format(cal.time)
                val values = android.content.ContentValues()
                values.put("date", dateStr)
                values.put("reason", reason)
                insertWithOnConflict(
                    "holidays",
                    null,
                    values,
                    android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                )
                cal.add(Calendar.DAY_OF_MONTH, 1)
            }
            runOnUiThread {
                Toast.makeText(this@AttendanceSheetActivity, "Holidays marked: $reason", Toast.LENGTH_SHORT).show()
                lifecycleScope.launch { loadAttendanceSheet() }
            }
        }
    }

    private fun updateMonthDisplay() {
        val sdf = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        tvCurrentMonth.text = sdf.format(currentCalendar.time)
        
        lifecycleScope.launch {
            findViewById<ProgressBar>(R.id.progressBar).visibility = View.VISIBLE
            loadAttendanceSheet()
            findViewById<ProgressBar>(R.id.progressBar).visibility = View.GONE
        }
        
        stickyVerticalScroll.post { stickyVerticalScroll.scrollTo(0, 0) }
        dataVerticalScroll.post { dataVerticalScroll.scrollTo(0, 0) }
        headerHorizontalScroll.post { headerHorizontalScroll.scrollTo(0, 0) }
        dataHorizontalScroll.post { dataHorizontalScroll.scrollTo(0, 0) }
    }

    private suspend fun loadAttendanceSheet() {
        val year = currentCalendar.get(Calendar.YEAR)
        val month = currentCalendar.get(Calendar.MONTH)
        val daysInMonth = currentCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val settings = SettingsManager(this)

        val data = withContext(Dispatchers.IO) {
            val db = dbHelper.readableDatabase

            // 1. Fetch Students
            val students = mutableListOf<StudentInfo>()
            val studentCursor = db.rawQuery("SELECT id, roll_no, name FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
            while (studentCursor.moveToNext()) {
                students.add(StudentInfo(studentCursor.getInt(0), studentCursor.getString(1) ?: "", studentCursor.getString(2) ?: ""))
            }
            studentCursor.close()

            // 2. Fetch Attendance
            val attendanceMap = mutableMapOf<Int, MutableMap<Int, String>>()
            val startDate = String.format(Locale.US, "%04d-%02d-01", year, month + 1)
            val endDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, daysInMonth)
            val attCursor = db.rawQuery("SELECT student_id, date, status FROM attendance WHERE student_id IN (SELECT id FROM students WHERE class_id = ?) AND date BETWEEN ? AND ?", arrayOf(classId.toString(), startDate, endDate))
            while (attCursor.moveToNext()) {
                val sid = attCursor.getInt(0)
                val date = attCursor.getString(1)
                val status = attCursor.getString(2)
                val day = date.split("-").last().toInt()
                attendanceMap.getOrPut(sid) { mutableMapOf() }[day] = status
            }
            attCursor.close()

            // 3. Fetch Holidays & Sundays
            val holidayReasons = mutableMapOf<Int, String>()
            val holidayCursor = db.rawQuery("SELECT date, reason FROM holidays WHERE date BETWEEN ? AND ?", arrayOf(startDate, endDate))
            while (holidayCursor.moveToNext()) {
                val dateStr = holidayCursor.getString(0)
                val reason = holidayCursor.getString(1)
                val day = dateStr.split("-").last().toInt()
                holidayReasons[day] = reason
            }
            holidayCursor.close()

            val nonWorkingDays = mutableSetOf<Int>()
            val cal = Calendar.getInstance()
            cal.set(year, month, 1)
            for (day in 1..daysInMonth) {
                cal.set(Calendar.DAY_OF_MONTH, day)
                val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
                if (dayOfWeek == Calendar.SUNDAY && settings.skipSunday) {
                    nonWorkingDays.add(day)
                } else if (dayOfWeek == Calendar.SATURDAY && settings.skipSaturday) {
                    nonWorkingDays.add(day)
                }
            }

            fun getReason(day: Int): String? {
                if (holidayReasons.containsKey(day)) return holidayReasons[day]
                if (nonWorkingDays.contains(day)) {
                    val calTemp = Calendar.getInstance()
                    calTemp.set(year, month, day)
                    return if (calTemp.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) "Sunday" else "Saturday"
                }
                return null
            }

            // 4. Group contiguous blocks of holidays
            val dayBlocks = mutableListOf<DayBlock>()
            var currDay = 1
            while (currDay <= daysInMonth) {
                val reason = getReason(currDay)
                var endDay = currDay
                while (endDay + 1 <= daysInMonth && getReason(endDay + 1) == reason) {
                    endDay++
                }
                dayBlocks.add(DayBlock(currDay..endDay, reason))
                currDay = endDay + 1
            }

            SheetData(students, attendanceMap, dayBlocks, year, month)
        }

        renderSheet(data)
    }

    private fun renderSheet(data: SheetData) {
        layoutHeaderDays.removeAllViews()
        layoutColRoll.removeAllViews()
        layoutColName.removeAllViews()
        layoutDataColumns.removeAllViews()

        if (data.students.isEmpty()) return
        val daysInMonth = currentCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)

        // 5. Create Day Columns
        val dayColumns = mutableListOf<LinearLayout>()
        for (block in data.dayBlocks) {
            val span = block.range.last - block.range.first + 1
            if (block.reason != null) {
                val frame = FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dpToPx(50 * span), LinearLayout.LayoutParams.WRAP_CONTENT)
                }
                val hLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
                }
                frame.addView(hLayout)
                repeat(span) {
                    val col = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(dpToPx(50), LinearLayout.LayoutParams.WRAP_CONTENT)
                    }
                    hLayout.addView(col)
                    dayColumns.add(col)
                }
                val labelsContainer = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = FrameLayout.LayoutParams(dpToPx(50), FrameLayout.LayoutParams.MATCH_PARENT).apply {
                        leftMargin = (dpToPx(50 * span) / 2) - dpToPx(25)
                    }
                    isClickable = false
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                val holidayText = block.reason.uppercase(Locale.US).toCharArray().joinToString("\n")
                val repeatCount = (data.students.size / 10).coerceAtLeast(1).coerceAtMost(6)
                repeat(repeatCount) {
                    val label = TextView(this).apply {
                        text = holidayText
                        gravity = Gravity.CENTER
                        setTypeface(null, Typeface.BOLD)
                        textSize = 14f
                        setLineSpacing(0f, 3.2f)
                        includeFontPadding = false
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
                    }
                    styleHolidayLabel(label, block.reason)
                    labelsContainer.addView(label)
                }
                frame.addView(labelsContainer)
                layoutDataColumns.addView(frame)
            } else {
                repeat(span) {
                    val col = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(dpToPx(50), LinearLayout.LayoutParams.WRAP_CONTENT)
                    }
                    layoutDataColumns.addView(col)
                    dayColumns.add(col)
                }
            }
        }

        // 6. Populate Header Days
        for (block in data.dayBlocks) {
            for (day in block.range) {
                val cell = createCell(day.toString(), true)
                if (block.reason != null) {
                    styleHolidayHeaderCell(cell, block.reason)
                    if (block.reason != "Sunday" && block.reason != "Saturday") {
                        cell.setOnClickListener { showHolidayOptions(block, data.year, data.month) }
                    }
                }
                cell.layoutParams = LinearLayout.LayoutParams(dpToPx(50), dpToPx(48))
                layoutHeaderDays.addView(cell)
            }
        }

        // 7. Populate Data Rows
        data.students.forEach { student ->
            layoutColRoll.addView(createCell(student.rollNo, false).apply { layoutParams = LinearLayout.LayoutParams(dpToPx(50), dpToPx(48)) })
            layoutColName.addView(createCell(student.name, false).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(dpToPx(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(dpToPx(120), dpToPx(48))
            })

            var colIdx = 0
            for (block in data.dayBlocks) {
                repeat(block.range.last - block.range.first + 1) {
                    val day = block.range.first + (it)
                    val cell = createCell("", false)
                    if (block.reason != null) {
                        styleHolidayStrip(cell, block.reason)
                    } else {
                        val status = data.attendanceMap[student.id]?.get(day) ?: ""
                        val statusText = when(status) { "Present" -> "P"; "Absent" -> "A"; "Leave" -> "L"; "Struck Off" -> "S"; else -> "-" }
                        cell.text = statusText
                        when(statusText) {
                            "A" -> cell.setTextColor(ContextCompat.getColor(this, R.color.status_absent))
                            "P" -> cell.setTextColor(ContextCompat.getColor(this, R.color.status_present))
                            "L" -> cell.setTextColor(ContextCompat.getColor(this, R.color.status_leave))
                            else -> cell.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                        }
                        val dateStr = String.format(Locale.US, "%04d-%02d-%02d", data.year, data.month + 1, day)
                        cell.setOnClickListener { showEditAttendanceDialog(student.id, student.name, dateStr) }
                    }
                    cell.layoutParams = LinearLayout.LayoutParams(dpToPx(50), dpToPx(48))
                    dayColumns[colIdx].addView(cell)
                    colIdx++
                }
            }
        }
    }

    private fun showEditAttendanceDialog(studentId: Int, studentName: String, date: String) {
        val options = arrayOf("Present", "Absent", "Leave", "Struck Off", "Clear Attendance")
        
        val displayDate = try {
            val originalFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val targetFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            targetFormat.format(originalFormat.parse(date)!!)
        } catch (e: Exception) { date }

        AlertDialog.Builder(this)
            .setTitle("Attendance: $studentName ($displayDate)")
            .setItems(options) { _, which ->
                val db = dbHelper.writableDatabase
                if (which == 4) {
                    db.delete("attendance", "student_id = ? AND date = ?", arrayOf(studentId.toString(), date))
                } else {
                    val status = options[which]
                    val values = android.content.ContentValues().apply {
                        put("student_id", studentId)
                        put("date", date)
                        put("status", status)
                    }
                    db.insertWithOnConflict("attendance", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
                }
                // Problem 16: Sync to overall record
                refreshWidget()
                lifecycleScope.launch { loadAttendanceSheet() }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun refreshWidget() {
        val intent = Intent(this, AttendanceWidget::class.java).apply {
            action = "com.example.register.ACTION_WIDGET_REFRESH"
        }
        sendBroadcast(intent)
    }

    private fun showHolidayOptions(block: DayBlock, year: Int, month: Int) {
        val options = arrayOf("Edit Holiday Name", "Clear Holiday")
        AlertDialog.Builder(this)
            .setTitle("Holiday: ${block.reason}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showEditHolidayNameDialog(block, year, month)
                    1 -> confirmClearHoliday(block, year, month)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditHolidayNameDialog(block: DayBlock, year: Int, month: Int) {
        val editText = EditText(this)
        editText.setText(block.reason)
        editText.setSelection(editText.text.length)

        AlertDialog.Builder(this)
            .setTitle("Edit Holiday Name")
            .setView(editText)
            .setPositiveButton("Update") { _, _ ->
                val newReason = editText.text.toString().trim()
                if (newReason.isNotEmpty()) {
                    updateHolidayBlock(block, year, month, newReason)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmClearHoliday(block: DayBlock, year: Int, month: Int) {
        AlertDialog.Builder(this)
            .setTitle("Clear Holiday")
            .setMessage("Are you sure you want to clear this holiday?")
            .setPositiveButton("Clear") { _, _ ->
                deleteHolidayBlock(block, year, month)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateHolidayBlock(block: DayBlock, year: Int, month: Int, newReason: String) {
        val db = dbHelper.writableDatabase
        db.transaction {
            for (day in block.range) {
                val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                val values = android.content.ContentValues()
                values.put("reason", newReason)
                update("holidays", values, "date = ?", arrayOf(dateStr))
            }
        }
        lifecycleScope.launch { loadAttendanceSheet() }
    }

    private fun deleteHolidayBlock(block: DayBlock, year: Int, month: Int) {
        val db = dbHelper.writableDatabase
        db.transaction {
            for (day in block.range) {
                val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                delete("holidays", "date = ?", arrayOf(dateStr))
            }
        }
        lifecycleScope.launch { loadAttendanceSheet() }
    }

    private fun styleHolidayLabel(cell: TextView, reason: String?) {
        val isDark = isDarkMode()
        val baseTextColor = if (reason == "Sunday" || reason == "Saturday") {
            if (isDark) ContextCompat.getColor(this, R.color.error_light_red) else ContextCompat.getColor(this, R.color.error_red)
        } else {
            if (isDark) ContextCompat.getColor(this, R.color.secondary_light_teal) else ContextCompat.getColor(this, R.color.secondary_dark_teal)
        }
        cell.setTextColor(baseTextColor)
    }

    private fun styleHolidayStrip(cell: TextView, reason: String?) {
        val isDark = isDarkMode()
        if (reason == "Sunday" || reason == "Saturday") {
            cell.setBackgroundColor(if (isDark) ContextCompat.getColor(this, R.color.error_red) else ContextCompat.getColor(this, R.color.error_light_red))
        } else {
            cell.setBackgroundColor(if (isDark) ContextCompat.getColor(this, R.color.primary_dark_blue) else ContextCompat.getColor(this, R.color.primary_light_blue))
        }
    }

    private fun styleHolidayHeaderCell(cell: TextView, reason: String?) {
        val isDark = isDarkMode()
        cell.setBackgroundResource(R.drawable.cell_border)
        if (reason == "Sunday" || reason == "Saturday") {
            cell.setBackgroundColor(if (isDark) ContextCompat.getColor(this, R.color.error_red) else ContextCompat.getColor(this, R.color.error_light_red))
            cell.setTextColor(if (isDark) Color.WHITE else Color.BLACK)
        } else {
            cell.setBackgroundColor(if (isDark) ContextCompat.getColor(this, R.color.primary_dark_blue) else ContextCompat.getColor(this, R.color.primary_light_blue))
            cell.setTextColor(if (isDark) Color.WHITE else Color.BLACK)
        }
    }

    private fun createCell(text: String, isHeader: Boolean): TextView {
        val textView = TextView(this)
        textView.text = text
        textView.gravity = Gravity.CENTER
        textView.setBackgroundResource(R.drawable.cell_border)
        val isDark = isDarkMode()
        if (isHeader) textView.setTypeface(null, Typeface.BOLD)
        textView.setTextColor(if (isDark) Color.WHITE else Color.BLACK)
        return textView
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
    private fun isDarkMode(): Boolean = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    data class StudentInfo(val id: Int, val rollNo: String, val name: String)
    data class DayBlock(val range: IntRange, val reason: String?)
    data class SheetData(val students: List<StudentInfo>, val attendanceMap: Map<Int, Map<Int, String>>, val dayBlocks: List<DayBlock>, val year: Int, val month: Int)
}

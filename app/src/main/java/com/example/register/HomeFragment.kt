package com.example.register

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import java.text.SimpleDateFormat
import java.util.*

class HomeFragment : Fragment() {

    private lateinit var tvDate: TextView
    private lateinit var tvTotalStudents: TextView
    private lateinit var tvPresentToday: TextView
    private lateinit var tvAbsentToday: TextView
    private lateinit var tvLeaveToday: TextView
    private lateinit var tvUpcomingActivity: TextView
    private lateinit var btnMarkAttendance: Button
    private lateinit var btnMarkOldAttendance: Button
    private lateinit var btnMarkHoliday: Button
    private lateinit var btnViewSheet: Button
    private lateinit var btnCalculateFine: Button
    
    private var dbHelper: DatabaseHelper? = null
    
    private lateinit var tvCurrentClass: TextView
    private lateinit var tvCurrentSubject: TextView
    private lateinit var tvTimeLeft: TextView
    private lateinit var pbPeriodProgress: ProgressBar
    private val timetableHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val timetableRunnable = object : Runnable {
        override fun run() {
            updateTimetableWidget()
            timetableHandler.postDelayed(this, 30000)
        }
    }

    private val clockRunnable = object : Runnable {
        override fun run() {
            val sdf = SimpleDateFormat("EEEE, dd MMM yyyy | hh:mm:ss a", Locale.getDefault())
            tvDate.text = sdf.format(Date())
            timetableHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dbHelper = DatabaseHelper(requireContext())
        
        tvDate = view.findViewById(R.id.tvDate)
        tvTotalStudents = view.findViewById(R.id.tvTotalStudents)
        tvPresentToday = view.findViewById(R.id.tvPresentToday)
        tvAbsentToday = view.findViewById(R.id.tvAbsentToday)
        tvLeaveToday = view.findViewById(R.id.tvLeaveToday)
        btnMarkAttendance = view.findViewById(R.id.btnMarkAttendance)
        btnMarkOldAttendance = view.findViewById(R.id.btnMarkOldAttendance)
        btnMarkHoliday = view.findViewById(R.id.btnMarkHoliday)
        btnViewSheet = view.findViewById(R.id.btnViewSheet)
        btnCalculateFine = view.findViewById(R.id.btnViewRecords)

        tvCurrentClass = view.findViewById(R.id.tvCurrentClass)
        tvCurrentSubject = view.findViewById(R.id.tvCurrentSubject)
        tvTimeLeft = view.findViewById(R.id.tvTimeLeft)
        pbPeriodProgress = view.findViewById(R.id.pbPeriodProgress)
        tvUpcomingActivity = view.findViewById(R.id.tvUpcomingActivity)

        btnCalculateFine.text = "Calculate Fine"

        val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val classId = prefs.getInt("selected_class_id", -1)
        val className = prefs.getString("selected_class_name", "Select Class")

        if (classId != -1) {
            refreshSummary(classId)
        }

        btnMarkAttendance.setOnClickListener {
            if (classId != -1) {
                val intent = Intent(requireContext(), AttendanceActivity::class.java)
                intent.putExtra("CLASS_ID", classId)
                intent.putExtra("CLASS_NAME", className)
                startActivity(intent)
            }
        }

        btnMarkOldAttendance.setOnClickListener {
            if (classId != -1) {
                showOldAttendancePicker(classId, className)
            }
        }

        btnMarkHoliday.setOnClickListener {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            showHolidayNameDialog(todayStr) {
                if (classId != -1) refreshSummary(classId)
            }
        }

        btnViewSheet.setOnClickListener {
            if (classId != -1) {
                val intent = Intent(requireContext(), AttendanceSheetActivity::class.java)
                intent.putExtra("CLASS_ID", classId)
                intent.putExtra("CLASS_NAME", className)
                startActivity(intent)
            }
        }

        btnCalculateFine.setOnClickListener {
            if (classId != -1) {
                val intent = Intent(requireContext(), FineListActivity::class.java)
                intent.putExtra("CLASS_ID", classId)
                startActivity(intent)
            }
        }
    }

    private fun showHolidayNameDialog(date: String, onComplete: () -> Unit) {
        val editText = EditText(requireContext())
        editText.hint = "e.g. Eid Holiday, Summer Break"
        editText.setText("Holiday")
        editText.setSelection(editText.text.length)

        AlertDialog.Builder(requireContext())
            .setTitle("Mark Holiday ($date)")
            .setMessage("Enter reason/name for this holiday:")
            .setView(editText)
            .setPositiveButton("Save") { _, _ ->
                val reason = editText.text.toString().trim().ifEmpty { "Holiday" }
                setDayAsHoliday(date, reason)
                onComplete()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showOldAttendancePicker(classId: Int, className: String?) {
        val calendar = Calendar.getInstance()
        val currentDay = calendar.get(Calendar.DAY_OF_MONTH)
        val dates = mutableListOf<String>()
        val displayDates = mutableListOf<String>()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val displaySdf = SimpleDateFormat("EEEE, dd/MM/yyyy", Locale.getDefault())

        for (i in 1 until currentDay) {
            calendar.set(Calendar.DAY_OF_MONTH, i)
            val dateStr = sdf.format(calendar.time)
            if (!isAttendanceDone(classId, dateStr)) {
                dates.add(dateStr)
                displayDates.add(displaySdf.format(calendar.time))
            }
        }

        if (dates.isEmpty()) {
            Toast.makeText(requireContext(), "No previous days pending in this month", Toast.LENGTH_SHORT).show()
            return
        }

        dates.reverse()
        displayDates.reverse()

        AlertDialog.Builder(requireContext())
            .setTitle("Mark Attendance For:")
            .setItems(displayDates.toTypedArray()) { _, which ->
                val selectedDate = dates[which]
                val options = arrayOf("Mark Student Attendance", "Set as Holiday")
                AlertDialog.Builder(requireContext())
                    .setTitle("Date: ${displayDates[which]}")
                    .setItems(options) { _, idx ->
                        if (idx == 0) {
                            val intent = Intent(requireContext(), AttendanceActivity::class.java)
                            intent.putExtra("CLASS_ID", classId)
                            intent.putExtra("CLASS_NAME", className)
                            intent.putExtra("SELECTED_DATE", selectedDate)
                            startActivity(intent)
                        } else {
                            showHolidayNameDialog(selectedDate) {
                                if (classId != -1) refreshSummary(classId)
                            }
                        }
                    }
                    .show()
            }.show()
    }

    private fun isAttendanceDone(classId: Int, date: String): Boolean {
        val db = dbHelper?.readableDatabase ?: return false
        val cursor = db.rawQuery("""
            SELECT 1 FROM attendance 
            WHERE date = ? AND student_id IN (SELECT id FROM students WHERE class_id = ?) 
            LIMIT 1
        """, arrayOf(date, classId.toString()))
        val hasAttendance = cursor.moveToFirst()
        cursor.close()
        
        if (hasAttendance) return true
        
        val holCursor = db.rawQuery("SELECT 1 FROM holidays WHERE date = ?", arrayOf(date))
        val isHoliday = holCursor.moveToFirst()
        holCursor.close()
        
        return isHoliday
    }

    private fun setDayAsHoliday(date: String, reason: String) {
        val db = dbHelper?.writableDatabase ?: return
        val values = android.content.ContentValues()
        values.put("date", date)
        values.put("reason", reason)
        db.insertWithOnConflict("holidays", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        Toast.makeText(requireContext(), "Day marked as $reason", Toast.LENGTH_SHORT).show()
    }

    private fun refreshSummary(classId: Int) {
        try {
            val db = dbHelper?.readableDatabase ?: return
            val attendanceRepository = AttendanceRepository(db)
            val total = StudentRepository(db).getStudentCount(classId)
            // Use WorkableDaysHelper for consistent logic
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            val (isWorkable, reason) = WorkableDaysHelper.isWorkableDay(requireContext(), todayStr)
            
            val stats = attendanceRepository.getDailyStatsForClass(classId, todayStr)

            tvTotalStudents.text = total.toString()
            tvPresentToday.text = stats.presentCount.toString()
            tvAbsentToday.text = stats.absentCount.toString()
            tvLeaveToday.text = stats.leaveCount.toString()

            // Check attendance existence
            val hasAttendance = stats.presentCount > 0 || stats.absentCount > 0 || stats.leaveCount > 0
            
            if (!isWorkable || hasAttendance || total == 0) {
                btnMarkAttendance.isEnabled = false
                btnMarkAttendance.alpha = 0.5f
                btnMarkHoliday.isEnabled = false
                btnMarkHoliday.alpha = 0.5f
                
                if (total == 0) {
                    btnMarkAttendance.text = "Add Students First"
                } else if (hasAttendance) {
                    btnMarkAttendance.text = "Attendance Marked"
                } else {
                    btnMarkAttendance.text = reason ?: "Non-workable Day"
                    btnMarkHoliday.text = reason ?: "Holiday"
                }
            } else {
                btnMarkAttendance.isEnabled = true
                btnMarkAttendance.alpha = 1.0f
                btnMarkAttendance.text = "Mark Today's Attendance"
                btnMarkHoliday.isEnabled = true
                btnMarkHoliday.alpha = 1.0f
                btnMarkHoliday.text = "Mark Today as Holiday"
            }
        } catch (_: Exception) {}
    }

    private fun updateTimetableWidget() {
        if (!isAdded) return
        val db = dbHelper?.readableDatabase ?: return
        val calendar = Calendar.getInstance()
        val dayOfWeek = when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Monday"
            Calendar.TUESDAY -> "Tuesday"
            Calendar.WEDNESDAY -> "Wednesday"
            Calendar.THURSDAY -> "Thursday"
            Calendar.FRIDAY -> "Friday"
            Calendar.SATURDAY -> "Saturday"
            else -> "Sunday"
        }

        if (dayOfWeek == "Sunday") {
            tvCurrentClass.text = "Sunday Funday!"
            tvCurrentSubject.text = "Enjoy your holiday"
            tvTimeLeft.text = ""
            tvUpcomingActivity.visibility = View.GONE
            pbPeriodProgress.progress = 100
            return
        }

        val currentTime = String.format(Locale.getDefault(), "%02d:%02d", calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE))
        val cursor = db.rawQuery("SELECT * FROM timetable WHERE day = ? ORDER BY period ASC", arrayOf(dayOfWeek))
        
        val periods = mutableListOf<Triple<Int, String, String>>() // Period, Timing, ClassInfo
        val subjects = mutableMapOf<Int, String>()
        
        while (cursor.moveToNext()) {
            val p = cursor.getInt(cursor.getColumnIndexOrThrow("period"))
            val t = cursor.getString(cursor.getColumnIndexOrThrow("timing")) ?: ""
            val c = cursor.getString(cursor.getColumnIndexOrThrow("class_info")) ?: ""
            val s = cursor.getString(cursor.getColumnIndexOrThrow("subject_name")) ?: ""
            periods.add(Triple(p, t, c))
            subjects[p] = s
        }
        cursor.close()

        var currentPeriodIdx = -1
        for (i in periods.indices) {
            val timing = periods[i].second
            if (timing.contains("-")) {
                val parts = timing.split("-").map { it.trim() }
                if (parts.size == 2 && isTimeBetween(currentTime, parts[0], parts[1])) {
                    currentPeriodIdx = i
                    break
                }
            }
        }

        if (currentPeriodIdx != -1) {
            val (_, timing, classInfo) = periods[currentPeriodIdx]
            val subject = subjects[periods[currentPeriodIdx].first] ?: ""
            val parts = timing.split("-").map { it.trim() }
            
            tvCurrentClass.text = classInfo.ifEmpty { "FREE" }
            tvCurrentSubject.text = subject
            
            // Reformat timing to 12-hour for display
            val displayTiming = try {
                val inputSdf = SimpleDateFormat("HH:mm", Locale.getDefault())
                val outputSdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
                val start = outputSdf.format(inputSdf.parse(parts[0])!!)
                val end = outputSdf.format(inputSdf.parse(parts[1])!!)
                "$start - $end"
            } catch (e: Exception) { timing }

            val remaining = getMinutesBetween(currentTime, parts[1])
            tvTimeLeft.text = "${remaining}m left ($displayTiming)"
            
            val total = getMinutesBetween(parts[0], parts[1])
            val elapsed = getMinutesBetween(parts[0], currentTime)
            if (total > 0) {
                pbPeriodProgress.progress = (elapsed * 100 / total).coerceIn(0, 100)
            }

            // Check for upcoming activities in THIS class or NEXT class
            checkUpcomingTodo(db, periods, currentPeriodIdx)
        } else {
            tvCurrentClass.text = "No Class Now"
            tvCurrentSubject.text = "Check your schedule"
            tvTimeLeft.text = ""
            tvUpcomingActivity.visibility = View.GONE
            pbPeriodProgress.progress = 0
            
            // Still check for next period's activity if any
            checkUpcomingTodo(db, periods, -1)
        }
    }

    private fun checkUpcomingTodo(db: android.database.sqlite.SQLiteDatabase, periods: List<Triple<Int, String, String>>, currentIdx: Int) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val todoCursor = db.rawQuery("SELECT task, reminder_time FROM todos WHERE date = ? AND is_completed = 0 AND reminder_enabled = 1", arrayOf(todayStr))
        
        var activityText = ""
        val cal = Calendar.getInstance()
        
        while (todoCursor.moveToNext()) {
            val task = todoCursor.getString(0)
            val time = todoCursor.getLong(1)
            if (time > 0) {
                cal.timeInMillis = time
                val taskTimeStr = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                
                // If it falls in current period
                if (currentIdx != -1) {
                    val currentTiming = periods[currentIdx].second
                    val parts = currentTiming.split("-").map { it.trim() }
                    if (parts.size == 2 && isTimeBetween(taskTimeStr, parts[0], parts[1])) {
                        activityText = "Planned: $task"
                        break
                    }
                }
                
                // If it falls in next period
                if (currentIdx + 1 < periods.size) {
                    val nextTiming = periods[currentIdx + 1].second
                    val nextParts = nextTiming.split("-").map { it.trim() }
                    if (nextParts.size == 2 && isTimeBetween(taskTimeStr, nextParts[0], nextParts[1])) {
                        activityText = "In Next Class: $task"
                        break
                    }
                }
            }
        }
        todoCursor.close()
        
        if (activityText.isNotEmpty()) {
            tvUpcomingActivity.text = activityText
            tvUpcomingActivity.visibility = View.VISIBLE
        } else {
            tvUpcomingActivity.visibility = View.GONE
        }
    }

    private fun isTimeBetween(current: String, start: String, end: String): Boolean {
        return current >= start && current < end
    }

    private fun getMinutesBetween(start: String, end: String): Int {
        try {
            val sParts = start.split(":").map { it.toInt() }
            val eParts = end.split(":").map { it.toInt() }
            val startTotal = sParts[0] * 60 + sParts[1]
            val endTotal = eParts[0] * 60 + eParts[1]
            return (endTotal - startTotal).coerceAtLeast(0)
        } catch (_: Exception) {
            return 0
        }
    }

    override fun onResume() {
        super.onResume()
        val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val classId = prefs.getInt("selected_class_id", -1)
        if (classId != -1) refreshSummary(classId)
        timetableHandler.post(timetableRunnable)
        timetableHandler.post(clockRunnable)
    }

    override fun onPause() {
        super.onPause()
        timetableHandler.removeCallbacks(timetableRunnable)
        timetableHandler.removeCallbacks(clockRunnable)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        dbHelper = null
    }
}

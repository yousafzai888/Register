package com.example.register

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.register.databinding.ActivitySemesterProgressBinding
import com.example.register.databinding.ItemStudentProgressBinding
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import java.util.Locale

class SemesterProgressActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySemesterProgressBinding
    private lateinit var dbHelper: DatabaseHelper
    private var selectedClassId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySemesterProgressBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        dbHelper = DatabaseHelper(this)
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        selectedClassId = prefs.getInt("selected_class_id", -1)

        binding.rvStudentProgress.layoutManager = LinearLayoutManager(this)

        loadAnalytics()
    }

    override fun onCreateOptionsMenu(menu: android.view.Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_semester_progress, menu)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_info -> {
                startActivity(android.content.Intent(this, CspiInfoActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun loadAnalytics() {
        if (selectedClassId == -1) return

        val students = fetchStudents()
        val progressList = mutableListOf<StudentProgress>()

        var totalCspi = 0.0
        var totalImprovement = 0.0
        var atRiskCount = 0

        students.forEach { student ->
            val progress = calculateStudentProgress(student)
            progressList.add(progress)
            
            totalCspi += progress.cspi
            totalImprovement += progress.improvementTrend
            if (progress.cspi < 50) atRiskCount++
        }

        binding.rvStudentProgress.adapter = StudentProgressAdapter(progressList)

        // Update Dashboard
        val size = if (students.isNotEmpty()) students.size else 1
        binding.tvClassPerformanceIndex.text = String.format(Locale.US, "%.1f", totalCspi / size)
        binding.tvAvgImprovement.text = String.format(Locale.US, "%.1f%%", totalImprovement / size)
        binding.tvStudentsAtRisk.text = String.format(Locale.US, "%.1f%%", (atRiskCount.toDouble() / size) * 100)
        
        val avgAttendance = if (progressList.isNotEmpty()) progressList.map { it.attendanceRate }.average() else 0.0
        binding.tvAttendanceRate.text = String.format(Locale.US, "%.0f%%", avgAttendance)

        binding.btnTeacherRecs.setOnClickListener {
            showTeacherRecommendations(progressList)
        }
    }

    private fun fetchStudents(): List<Student> {
        val list = mutableListOf<Student>()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT id, name, roll_no FROM students WHERE class_id = ?", arrayOf(selectedClassId.toString()))
        while (cursor.moveToNext()) {
            list.add(Student(cursor.getInt(0), cursor.getString(1), cursor.getString(2)))
        }
        cursor.close()
        return list
    }

    private fun calculateStudentProgress(student: Student): StudentProgress {
        val db = dbHelper.readableDatabase
        
        // 1. Attendance (25%)
        val attCursor = db.rawQuery("SELECT status FROM attendance WHERE student_id = ?", arrayOf(student.id.toString()))
        var present = 0
        var totalDays = 0
        while (attCursor.moveToNext()) {
            if (attCursor.getString(0) == "Present") present++
            totalDays++
        }
        attCursor.close()
        val attendanceRate = if (totalDays > 0) (present.toDouble() / totalDays) * 100 else 0.0

        // 2. Test Performance (25%)
        val testCursor = db.rawQuery("""
            SELECT tm.marks_obtained, t.total_marks 
            FROM test_marks tm 
            JOIN tests t ON tm.test_id = t.id 
            WHERE tm.student_id = ?
            ORDER BY t.test_date ASC
        """, arrayOf(student.id.toString()))
        var testTotalObtained = 0.0
        var testMaxPossible = 0.0
        val testPercentages = mutableListOf<Double>()
        while (testCursor.moveToNext()) {
            val obtained = testCursor.getDouble(0)
            val max = testCursor.getDouble(1)
            if (max > 0) {
                testTotalObtained += obtained
                testMaxPossible += max
                testPercentages.add((obtained / max) * 100)
            }
        }
        testCursor.close()
        val testAvg = if (testMaxPossible > 0) (testTotalObtained / testMaxPossible) * 100 else 0.0

        // 3. Exam Performance (35%)
        val examCursor = db.rawQuery("""
            SELECT sm.obtained_marks, ss.max_marks 
            FROM student_marks sm 
            JOIN subject_settings ss ON sm.subject_index = ss.subject_index AND ss.class_id = ?
            WHERE sm.student_id = ?
        """, arrayOf(selectedClassId.toString(), student.id.toString()))
        var examTotalObtained = 0.0
        var examMaxPossible = 0.0
        while (examCursor.moveToNext()) {
            examTotalObtained += examCursor.getDouble(0)
            examMaxPossible += examCursor.getDouble(1)
        }
        examCursor.close()
        val examAvg = if (examMaxPossible > 0) (examTotalObtained / examMaxPossible) * 100 else 0.0

        // 4. Improvement Trend (15%)
        val improvementTrend = if (testPercentages.size >= 2) {
            val mid = testPercentages.size / 2
            val early = testPercentages.subList(0, mid).average()
            val recent = testPercentages.subList(mid, testPercentages.size).average()
            val diff = recent - early
            (diff + 50).coerceIn(0.0, 100.0)
        } else 50.0

        val cspi = (attendanceRate * 0.25) + (testAvg * 0.25) + (examAvg * 0.35) + (improvementTrend * 0.15)

        val riskLevel = when {
            cspi < 50 || attendanceRate < 60 -> "High Risk"
            cspi < 70 -> "Moderate Risk"
            else -> "Low Risk"
        }

        val recs = mutableListOf<String>()
        if (attendanceRate < 75) recs.add("Improve attendance consistency")
        if (testAvg < 60) recs.add("Focus on concept revision for tests")
        if (examAvg < 60) recs.add("Dedicate more time to final exam preparation")
        if (testPercentages.size >= 2 && testPercentages.last() < testPercentages.first()) {
            recs.add("Declining trend: Immediate intervention required")
        }
        if (recs.isEmpty()) recs.add("Maintaining good progress. Keep it up!")

        return StudentProgress(
            student.name, student.rollNo, cspi, 
            attendanceRate, testAvg, examAvg, improvementTrend - 50.0,
            riskLevel, recs, testPercentages
        )
    }

    private fun showTeacherRecommendations(list: List<StudentProgress>) {
        val lowAttendanceCount = list.count { it.attendanceRate < 70 }
        val lowTestCount = list.count { it.testPerformance < 60 }
        val decliningCount = list.count { it.improvementTrend < 0 }
        
        val message = StringBuilder()
        if (lowAttendanceCount > list.size / 3) {
            message.append("• High absenteeism detected. Consider a parent-teacher meeting regarding attendance.\n\n")
        }
        if (lowTestCount > list.size / 3) {
            message.append("• Many students are struggling with tests. Revisit recent complex topics.\n\n")
        }
        if (decliningCount > list.size / 4) {
            message.append("• Significant number of students showing declining trends. Adjust pace of syllabus delivery.\n\n")
        }
        if (message.isEmpty()) {
            message.append("• Overall class performance is stable. Continue current teaching methodology.")
        }

        AlertDialog.Builder(this)
            .setTitle("Teaching Insights")
            .setMessage(message.toString())
            .setPositiveButton("OK", null)
            .show()
    }
}

data class Student(val id: Int, val name: String, val rollNo: String)

data class StudentProgress(
    val name: String,
    val rollNo: String,
    val cspi: Double,
    val attendanceRate: Double,
    val testPerformance: Double,
    val examPerformance: Double,
    val improvementTrend: Double,
    val riskLevel: String,
    val recommendations: List<String>,
    val testHistory: List<Double>
)

class StudentProgressAdapter(private val list: List<StudentProgress>) : RecyclerView.Adapter<StudentProgressAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemStudentProgressBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemStudentProgressBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = list[position]
        with(holder.binding) {
            tvStudentName.text = item.name
            tvRollNo.text = String.format(Locale.getDefault(), "Roll No: %s", item.rollNo)
            tvCspiScore.text = String.format(Locale.US, "CSPI: %.1f", item.cspi)
            
            val category = when {
                item.cspi >= 85 -> "Excellent"
                item.cspi >= 70 -> "Good"
                item.cspi >= 50 -> "Needs Improvement"
                else -> "At Risk"
            }
            tvCategory.text = category
            val categoryColor = when(category) {
                "Excellent" -> ContextCompat.getColor(root.context, R.color.success_green)
                "Good" -> ContextCompat.getColor(root.context, R.color.primary_blue)
                "Needs Improvement" -> ContextCompat.getColor(root.context, R.color.warning_orange)
                else -> ContextCompat.getColor(root.context, R.color.error_red)
            }
            tvCategory.setTextColor(categoryColor)

            pbAttendance.progress = item.attendanceRate.toInt()
            pbTests.progress = item.testPerformance.toInt()
            pbExams.progress = item.examPerformance.toInt()
            pbTrend.progress = (item.improvementTrend + 50).coerceIn(0.0, 100.0).toInt()

            tvAttendanceLabel.text = String.format(Locale.US, "Attendance: %.0f%%", item.attendanceRate)
            tvTestLabel.text = String.format(Locale.US, "Tests: %.0f%%", item.testPerformance)
            tvExamLabel.text = String.format(Locale.US, "Exams: %.0f%%", item.examPerformance)
            tvTrendLabel.text = String.format(Locale.US, "Trend: %+.1f", item.improvementTrend)

            tvPredictionBadge.text = item.riskLevel.uppercase(Locale.US)
            tvPredictionBadge.setBackgroundResource(when(item.riskLevel) {
                "High Risk" -> R.drawable.prediction_bg_fail
                "Moderate Risk" -> R.drawable.bg_badge_yellow
                else -> R.drawable.bg_badge_green
            })
            tvPredictionText.text = when(item.riskLevel) {
                "High Risk" -> "Likely to fail"
                "Moderate Risk" -> "Marginal passing chance"
                else -> "Likely to pass"
            }

            tvRecommendations.text = item.recommendations.joinToString("\n") { "• $it" }
            
            setupChart(studentTrendChart, item.testHistory)

            root.setOnClickListener {
                val isVisible = layoutRecommendations.isVisible
                layoutRecommendations.isVisible = !isVisible
                studentTrendChart.isVisible = !isVisible
                ivExpandRecs.rotation = if (isVisible) 0f else 180f
            }
        }
    }

    private fun setupChart(chart: LineChart, history: List<Double>) {
        if (history.isEmpty()) {
            chart.isVisible = false
            return
        }
        chart.isVisible = true
        
        val entries = history.mapIndexed { index, d -> Entry(index.toFloat(), d.toFloat()) }
        val dataSet = LineDataSet(entries, "Test History").apply {
            color = ContextCompat.getColor(chart.context, R.color.primary_blue)
            setCircleColor(ContextCompat.getColor(chart.context, R.color.primary_dark_blue))
            lineWidth = 2f
            circleRadius = 4f
            setDrawValues(false)
            mode = LineDataSet.Mode.CUBIC_BEZIER
        }
        
        chart.apply {
            data = LineData(dataSet)
            description.isEnabled = false
            legend.isEnabled = false
            xAxis.isEnabled = false
            axisRight.isEnabled = false
            axisLeft.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                setDrawGridLines(false)
            }
            setTouchEnabled(false)
            invalidate()
        }
    }

    override fun getItemCount() = list.size
}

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
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.ContextCompat
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.ArrayList

class DashboardActivity : BaseActivity() {

    private lateinit var pieChart: PieChart
    private lateinit var db: android.database.sqlite.SQLiteDatabase
    private lateinit var spinnerMonth: Spinner
    private lateinit var rvPunctualStudents: RecyclerView
    private lateinit var tvChartTitle: TextView
    private lateinit var tvPunctualTitle: TextView
    
    private var activeClassId: Int = -1
    private var activeClassName: String = ""
    private val punctualStudents = ArrayList<PunctualStudent>()

    data class PunctualStudent(
        val id: Int, 
        val name: String, 
        val className: String, 
        val absenteesCurrent: Int,
        val absenteesPrevious: Int,
        var rank: Int = 0 // 1 for Winner, 2 for Runner 1, 3 for Runner 2
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        activeClassId = prefs.getInt("selected_class_id", -1)
        activeClassName = prefs.getString("selected_class_name", "No Class Selected") ?: "No Class Selected"

        pieChart = findViewById(R.id.pieChart)
        spinnerMonth = findViewById(R.id.spinnerMonth)
        rvPunctualStudents = findViewById(R.id.rvPunctualStudents)
        tvChartTitle = findViewById(R.id.tvChartTitle)
        tvPunctualTitle = findViewById(R.id.tvPunctualTitle)

        db = DatabaseHelper(this).readableDatabase

        setupMonthSpinner()
        refreshDashboard()
    }

    private fun setupMonthSpinner() {
        val months = arrayOf("Current Month", "All Time", "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        val monthAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, months)
        monthAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerMonth.adapter = monthAdapter

        spinnerMonth.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                refreshDashboard()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun refreshDashboard() {
        if (activeClassId == -1) return

        val monthIndex = spinnerMonth.selectedItemPosition
        val cal = Calendar.getInstance()
        val currentMonth = String.format("%02d", cal.get(Calendar.MONTH) + 1)
        
        val selectedMonth = when (monthIndex) {
            0 -> currentMonth
            1 -> "AllTime"
            else -> String.format("%02d", monthIndex - 1)
        }
        
        // Calculate previous month for tie-breaking
        cal.set(Calendar.MONTH, if (monthIndex == 0) cal.get(Calendar.MONTH) else monthIndex - 2)
        cal.add(Calendar.MONTH, -1)
        val prevMonth = String.format("%02d", cal.get(Calendar.MONTH) + 1)

        updatePieChart(selectedMonth)
        updatePunctualStudents(selectedMonth, prevMonth)
    }

    private fun updatePieChart(month: String) {
        var present = 0; var absent = 0; var leave = 0
        tvChartTitle.text = if (month == "AllTime") "$activeClassName All Time Attendance" else "$activeClassName Attendance Ratio"
        
        val query = if (month == "AllTime") {
            "SELECT a.status, COUNT(*) FROM attendance a JOIN students s ON a.student_id = s.id WHERE s.class_id = ? GROUP BY status"
        } else {
            "SELECT a.status, COUNT(*) FROM attendance a JOIN students s ON a.student_id = s.id WHERE s.class_id = ? AND strftime('%m', a.date) = ? GROUP BY status"
        }
        
        val args = if (month == "AllTime") arrayOf(activeClassId.toString()) else arrayOf(activeClassId.toString(), month)
        
        val cursor = db.rawQuery(query, args)
        while (cursor.moveToNext()) {
            when (cursor.getString(0)) {
                "Present" -> present = cursor.getInt(1)
                "Absent" -> absent = cursor.getInt(1)
                "Leave" -> leave = cursor.getInt(1)
            }
        }
        cursor.close()
        setupPieChart(present, absent, leave, month == "AllTime")
    }

    private fun setupPieChart(present: Int, absent: Int, leave: Int, isAllTime: Boolean) {
        val entries = ArrayList<PieEntry>()
        if (present > 0) entries.add(PieEntry(present.toFloat(), "Present"))
        if (absent > 0) entries.add(PieEntry(absent.toFloat(), "Absent"))
        if (leave > 0) entries.add(PieEntry(leave.toFloat(), "Leave"))

        if (entries.isEmpty()) {
            pieChart.clear(); pieChart.setNoDataText("No data available."); return
        }

        val dataSet = PieDataSet(entries, "").apply {
            colors = listOf(
                ContextCompat.getColor(this@DashboardActivity, R.color.success_green),
                ContextCompat.getColor(this@DashboardActivity, R.color.error_red),
                ContextCompat.getColor(this@DashboardActivity, R.color.warning_orange)
            )
            sliceSpace = 4f
            selectionShift = 8f
            
            valueTextSize = 14f
            valueTypeface = android.graphics.Typeface.DEFAULT_BOLD
            valueTextColor = Color.WHITE
        }

        pieChart.apply {
            data = PieData(dataSet)
            description.isEnabled = false
            
            isDrawHoleEnabled = true
            setHoleColor(Color.TRANSPARENT)
            setTransparentCircleColor(Color.WHITE)
            setTransparentCircleAlpha(110)
            holeRadius = 55f
            transparentCircleRadius = 60f
            
            setDrawCenterText(true)
            centerText = if (isAllTime) "Overall\nStats" else "Month\nRatio"
            setCenterTextSize(18f)
            setCenterTextColor(if (isDarkMode()) Color.WHITE else Color.DKGRAY)
            setCenterTextTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            
            setDrawEntryLabels(false)
            setUsePercentValues(true)
            
            animateY(1400, com.github.mikephil.charting.animation.Easing.EaseInOutQuad)
            
            legend.apply {
                verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
                orientation = Legend.LegendOrientation.HORIZONTAL
                setDrawInside(false)
                textColor = if (isDarkMode()) Color.WHITE else Color.DKGRAY
                textSize = 12f
                formSize = 12f
                xEntrySpace = 10f
                isEnabled = true
            }
        }
        
        dataSet.valueFormatter = PercentFormatter(pieChart)
        pieChart.invalidate()
    }

    private fun isDarkMode() = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun updatePunctualStudents(month: String, prevMonth: String) {
        punctualStudents.clear()
        val query = if (month == "AllTime") {
            """
            SELECT s.id, s.name, c.class_name, 
            (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 'Absent') as curr_absent,
            0 as prev_absent
            FROM students s
            JOIN classes c ON s.class_id = c.id
            WHERE s.class_id = ?
            ORDER BY curr_absent ASC, s.name ASC
            LIMIT 10
            """
        } else {
            """
            SELECT s.id, s.name, c.class_name, 
            (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 'Absent' AND strftime('%m', a.date) = ?) as curr_absent,
            (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 'Absent' AND strftime('%m', a.date) = ?) as prev_absent
            FROM students s
            JOIN classes c ON s.class_id = c.id
            WHERE s.class_id = ?
            ORDER BY curr_absent ASC, prev_absent ASC, s.name ASC
            LIMIT 10
            """
        }
        
        val args = if (month == "AllTime") arrayOf(activeClassId.toString()) else arrayOf(month, prevMonth, activeClassId.toString())
        
        val cursor = db.rawQuery(query, args)
        while (cursor.moveToNext()) {
            punctualStudents.add(PunctualStudent(
                cursor.getInt(0), cursor.getString(1), cursor.getString(2),
                cursor.getInt(3), cursor.getInt(4)
            ))
        }
        cursor.close()

        // Assign Ranks
        if (punctualStudents.isNotEmpty()) punctualStudents[0].rank = 1 // Winner
        if (punctualStudents.size > 1) punctualStudents[1].rank = 2 // Runner 1
        if (punctualStudents.size > 2) punctualStudents[2].rank = 3 // Runner 2

        tvPunctualTitle.text = if (month == "AllTime") "Most Punctual (All Time)" else "Most Punctual This Month"
        rvPunctualStudents.layoutManager = LinearLayoutManager(this)
        rvPunctualStudents.adapter = PunctualStudentAdapter(this, punctualStudents)
    }

    class PunctualStudentAdapter(val context: Context, val items: List<PunctualStudent>) :
        RecyclerView.Adapter<PunctualStudentAdapter.ViewHolder>() {
        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val name: TextView = v.findViewById(R.id.tvName)
            val info: TextView = v.findViewById(R.id.tvInfo)
            val badgeContainer: View = v.findViewById(R.id.badgeContainer)
            val ivBadge: ImageView = v.findViewById(R.id.ivBadge)
            val tvRank: TextView = v.findViewById(R.id.tvRank)
            val tvBadgeLabel: TextView = v.findViewById(R.id.tvBadgeLabel)
        }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_punctual_student, p, false))
        override fun onBindViewHolder(h: ViewHolder, p: Int) {
            val s = items[p]
            h.name.text = s.name
            h.info.text = "Total Absentees: ${s.absenteesCurrent}"
            
            if (s.rank in 1..3) {
                h.badgeContainer.visibility = View.VISIBLE
                h.tvBadgeLabel.visibility = View.VISIBLE
                h.tvRank.text = s.rank.toString()
                
                when (s.rank) {
                    1 -> {
                        h.ivBadge.setColorFilter(ContextCompat.getColor(context, R.color.gold))
                        h.tvBadgeLabel.text = "WINNER"
                        h.tvBadgeLabel.setBackgroundColor(ContextCompat.getColor(context, R.color.gold))
                    }
                    2 -> {
                        h.ivBadge.setColorFilter(ContextCompat.getColor(context, R.color.silver))
                        h.tvBadgeLabel.text = "RUNNER UP"
                        h.tvBadgeLabel.setBackgroundColor(ContextCompat.getColor(context, R.color.gray_dark))
                    }
                    3 -> {
                        h.ivBadge.setColorFilter(ContextCompat.getColor(context, R.color.bronze))
                        h.tvBadgeLabel.text = "RUNNER UP"
                        h.tvBadgeLabel.setBackgroundColor(ContextCompat.getColor(context, R.color.bronze_dark))
                    }
                }
            } else {
                h.badgeContainer.visibility = View.GONE
                h.tvBadgeLabel.visibility = View.GONE
            }
        }
        override fun getItemCount() = items.size
    }
}
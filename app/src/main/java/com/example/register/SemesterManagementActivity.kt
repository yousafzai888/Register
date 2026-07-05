package com.example.register

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.google.android.material.datepicker.MaterialDatePicker
import java.text.SimpleDateFormat
import java.util.*

class SemesterManagementActivity : AppCompatActivity() {

    private lateinit var tvSemesterStatus: TextView
    private lateinit var tvSummerStatus: TextView
    private lateinit var tvWinterStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_semester_management)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        tvSemesterStatus = findViewById(R.id.tvSemesterStatus)
        tvSummerStatus = findViewById(R.id.tvSummerStatus)
        tvWinterStatus = findViewById(R.id.tvWinterStatus)

        updateDisplayStatus()

        findViewById<MaterialCardView>(R.id.btnSemesterProgress).setOnClickListener {
            startActivity(Intent(this, SemesterProgressActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.btnSetSemester).setOnClickListener {
            showSemesterDurationPicker()
        }

        findViewById<MaterialCardView>(R.id.btnSummerVacation).setOnClickListener {
            showVacationPicker("Summer Vacations", "Summer Vacation")
        }

        findViewById<MaterialCardView>(R.id.btnWinterVacation).setOnClickListener {
            showVacationPicker("Winter Vacations", "Winter Vacation")
        }
    }

    private fun updateDisplayStatus() {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val start = prefs.getString("semester_start", null)
        val end = prefs.getString("semester_end", null)
        
        if (start != null && end != null) {
            tvSemesterStatus.text = "Duration: $start to $end"
        } else {
            tvSemesterStatus.text = "unspecified"
        }

        val db = DatabaseHelper(this).readableDatabase
        
        tvSummerStatus.text = getVacationSummary(db, "Summer Vacation")
        tvWinterStatus.text = getVacationSummary(db, "Winter Vacation")
        db.close()
    }

    private fun getVacationSummary(db: android.database.sqlite.SQLiteDatabase, reason: String): String {
        val cursor = db.rawQuery("SELECT MIN(date), MAX(date) FROM holidays WHERE reason = ?", arrayOf(reason))
        var summary = "unspecified"
        if (cursor.moveToFirst()) {
            val min = cursor.getString(0)
            val max = cursor.getString(1)
            if (min != null && max != null) {
                summary = "$min to $max"
            }
        }
        cursor.close()
        return summary
    }

    private fun showSemesterDurationPicker() {
        val builder = MaterialDatePicker.Builder.dateRangePicker()
        builder.setTitleText("Set Semester Duration")
        val picker = builder.build()
        picker.show(supportFragmentManager, "semester_duration")
        picker.addOnPositiveButtonClickListener { selection ->
            val start = selection.first
            val end = selection.second
            if (start != null && end != null) {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val startStr = sdf.format(Date(start))
                val endStr = sdf.format(Date(end))
                
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                prefs.edit().apply {
                    putString("semester_start", startStr)
                    putString("semester_end", endStr)
                    apply()
                }
                Toast.makeText(this, "Semester set: $startStr to $endStr", Toast.LENGTH_SHORT).show()
                updateDisplayStatus()
            }
        }
    }

    private fun showVacationPicker(title: String, reason: String) {
        val builder = MaterialDatePicker.Builder.dateRangePicker()
        builder.setTitleText(title)
        val picker = builder.build()
        picker.show(supportFragmentManager, "vacation_picker")
        picker.addOnPositiveButtonClickListener { selection ->
            val start = selection.first
            val end = selection.second
            if (start != null && end != null) {
                saveVacationHolidays(start, end, reason)
            }
        }
    }

    private fun saveVacationHolidays(startMs: Long, endMs: Long, reason: String) {
        val dbHelper = DatabaseHelper(this)
        val db = dbHelper.writableDatabase
        val cal = Calendar.getInstance()
        cal.timeInMillis = startMs
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        db.beginTransaction()
        try {
            // Clear existing holidays of same type first
            db.delete("holidays", "reason = ?", arrayOf(reason))
            
            while (cal.timeInMillis <= endMs) {
                val dateStr = sdf.format(cal.time)
                val values = android.content.ContentValues().apply {
                    put("date", dateStr)
                    put("reason", reason)
                }
                db.insertWithOnConflict("holidays", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
                cal.add(Calendar.DAY_OF_MONTH, 1)
            }
            db.setTransactionSuccessful()
            Toast.makeText(this, "$reason added successfully", Toast.LENGTH_SHORT).show()
            updateDisplayStatus()
        } catch (e: Exception) {
            Toast.makeText(this, "Error saving holidays", Toast.LENGTH_SHORT).show()
        } finally {
            db.endTransaction()
            db.close()
        }
    }
}

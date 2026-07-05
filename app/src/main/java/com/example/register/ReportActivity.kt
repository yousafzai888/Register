package com.example.register

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.FileOutputStream

class ReportActivity : AppCompatActivity() {

    private lateinit var settingsManager: SettingsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_report)

        settingsManager = SettingsManager(this)
        val btn = findViewById<Button>(R.id.btnGeneratePdf)

        btn.setOnClickListener {
            if (checkStoragePermission()) {
                generateCSVReport()
            } else {
                requestStoragePermission()
            }
        }
    }

    private fun checkStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.addCategory("android.intent.category.DEFAULT")
            intent.data = Uri.parse("package:${applicationContext.packageName}")
            startActivity(intent)
        }
    }

    private fun generateCSVReport() {
        val db = DatabaseHelper(this).readableDatabase
        
        val schoolName = settingsManager.schoolName
        val teacherName = settingsManager.teacherName

        // Use central utility for file export
        val file = FileExportUtils.getExportFile(this, "Attendance_Report", "csv")
        val csvData = StringBuilder()

        // Headers as requested
        csvData.append("\"$schoolName\"\n")
        csvData.append("\"Teacher: $teacherName\"\n\n")

        // CSV Table Header
        csvData.append("Roll No,Student Name,Father Name,Admission No,Class,Presents,Absents,Leaves,Struck Off,Total Fine (Rs)\n")

        val cursor = db.rawQuery("""
            SELECT s.roll_no, s.name, s.father_name, s.admission_no, c.class_name,
            SUM(CASE WHEN a.status = 'Present' THEN 1 ELSE 0 END) as presents,
            SUM(CASE WHEN a.status = 'Absent' THEN 1 ELSE 0 END) as absents,
            SUM(CASE WHEN a.status = 'Leave' THEN 1 ELSE 0 END) as leaves,
            SUM(CASE WHEN a.status = 'Struck Off' THEN 1 ELSE 0 END) as struck_off,
            SUM(IFNULL(a.fine, 0)) as total_fine
            FROM students s
            JOIN classes c ON s.class_id = c.id
            LEFT JOIN attendance a ON s.id = a.student_id
            GROUP BY s.id
            ORDER BY c.class_name, CAST(s.roll_no AS INTEGER) ASC
        """, null)

        while (cursor.moveToNext()) {
            val roll = cursor.getString(0) ?: ""
            val name = cursor.getString(1) ?: ""
            val father = cursor.getString(2) ?: ""
            val admission = cursor.getString(3) ?: ""
            val className = cursor.getString(4) ?: ""
            val presents = cursor.getInt(5)
            val absents = cursor.getInt(6)
            val leaves = cursor.getInt(7)
            val struckOff = cursor.getInt(8)
            val fine = cursor.getInt(9)

            csvData.append("\"$roll\",\"$name\",\"$father\",\"$admission\",\"$className\",$presents,$absents,$leaves,$struckOff,$fine\n")
        }
        cursor.close()

        try {
            val out = FileOutputStream(file)
            out.write(csvData.toString().toByteArray())
            out.close()
            Toast.makeText(this, "Report saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to save report: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
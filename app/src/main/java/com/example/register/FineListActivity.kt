package com.example.register

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageButton
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class FineListActivity : AppCompatActivity() {

    private lateinit var listView: ListView
    private lateinit var tvMonthYear: TextView
    private lateinit var tvTotalFine: TextView
    private lateinit var btnPrint: Button
    private lateinit var btnPrevMonth: ImageButton
    private lateinit var btnNextMonth: ImageButton
    
    private var classId: Int = -1
    private val fineList = mutableListOf<StudentFineModel>()
    
    private val currentCalendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    
    private val limitCalendar = Calendar.getInstance().apply {
        add(Calendar.YEAR, -1)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    
    private val todayCalendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fine_list)

        classId = intent.getIntExtra("CLASS_ID", -1)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        listView = findViewById(R.id.listFines)
        tvMonthYear = findViewById(R.id.tvMonthYear)
        tvTotalFine = findViewById(R.id.tvTotalFine)
        btnPrint = findViewById(R.id.btnPrintFineReport)
        btnPrevMonth = findViewById(R.id.btnPrevMonth)
        btnNextMonth = findViewById(R.id.btnNextMonth)

        updateMonthDisplay()

        btnPrevMonth.setOnClickListener {
            if (currentCalendar.after(limitCalendar)) {
                currentCalendar.add(Calendar.MONTH, -1)
                updateMonthDisplay()
            } else {
                Toast.makeText(this, "Limit reached: 1 year ago", Toast.LENGTH_SHORT).show()
            }
        }

        btnNextMonth.setOnClickListener {
            if (currentCalendar.before(todayCalendar)) {
                currentCalendar.add(Calendar.MONTH, 1)
                updateMonthDisplay()
            } else {
                Toast.makeText(this, "Cannot go to future months", Toast.LENGTH_SHORT).show()
            }
        }

        btnPrint.setOnClickListener {
            if (checkStoragePermission()) {
                generatePdf()
            } else {
                requestStoragePermission()
            }
        }
    }

    private fun updateMonthDisplay() {
        val monthSdf = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        tvMonthYear.text = "Month: ${monthSdf.format(currentCalendar.time)}"
        calculateAndDisplayFines()
        
        // Update button states
        btnPrevMonth.isEnabled = currentCalendar.after(limitCalendar)
        btnPrevMonth.alpha = if (btnPrevMonth.isEnabled) 1.0f else 0.3f
        
        btnNextMonth.isEnabled = currentCalendar.before(todayCalendar)
        btnNextMonth.alpha = if (btnNextMonth.isEnabled) 1.0f else 0.3f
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
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.addCategory("android.intent.category.DEFAULT")
                intent.data = Uri.parse("package:${applicationContext.packageName}")
                startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent()
                intent.action = Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION
                startActivity(intent)
            }
        }
    }

    private fun calculateAndDisplayFines() {
        fineList.clear()
        val db = DatabaseHelper(this).readableDatabase
        val settingsManager = SettingsManager(this)
        val finePerAbsentee = settingsManager.finePerAbsentee
        
        val tempCal = currentCalendar.clone() as Calendar
        tempCal.set(Calendar.DAY_OF_MONTH, 1)
        val startDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(tempCal.time)
        
        tempCal.set(Calendar.DAY_OF_MONTH, tempCal.getActualMaximum(Calendar.DAY_OF_MONTH))
        val endDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(tempCal.time)

        val query = """
            SELECT s.id, s.roll_no, s.name, 
            (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 'Absent' AND a.date BETWEEN ? AND ?) as absent_count
            FROM students s
            WHERE s.class_id = ? AND absent_count > 0
            ORDER BY CAST(s.roll_no AS INTEGER) ASC
        """
        
        val cursor = db.rawQuery(query, arrayOf(startDate, endDate, classId.toString()))
        var grandTotal = 0

        while (cursor.moveToNext()) {
            val absentCount = cursor.getInt(cursor.getColumnIndexOrThrow("absent_count"))
            val fine = absentCount * finePerAbsentee
            fineList.add(StudentFineModel(
                cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                fine
            ))
            grandTotal += fine
        }
        cursor.close()

        tvTotalFine.text = "Rs. $grandTotal"
        
        val adapter = FineAdapter(this, fineList)
        listView.adapter = adapter
    }

    private fun generatePdf() {
        if (fineList.isEmpty()) {
            Toast.makeText(this, "No data to print", Toast.LENGTH_SHORT).show()
            return
        }

        val pdfDocument = PdfDocument()
        val paint = Paint()
        val titlePaint = Paint()
        
        val pageWidth = 595
        val pageHeight = 842
        var pageNumber = 1
        
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        fun drawHeader(c: Canvas) {
            titlePaint.textAlign = Paint.Align.CENTER
            titlePaint.textSize = 20f
            titlePaint.isFakeBoldText = true
            c.drawText("Monthly Fine Report", (pageWidth / 2).toFloat(), 50f, titlePaint)

            titlePaint.textSize = 14f
            titlePaint.isFakeBoldText = false
            c.drawText(tvMonthYear.text.toString(), (pageWidth / 2).toFloat(), 80f, titlePaint)

            paint.textSize = 10f
            paint.isFakeBoldText = true
            // Column 1 headers
            c.drawText("Roll", 40f, 110f, paint)
            c.drawText("Student Name", 80f, 110f, paint)
            c.drawText("Fine", 240f, 110f, paint)
            
            // Column 2 headers
            c.drawText("Roll", 310f, 110f, paint)
            c.drawText("Student Name", 350f, 110f, paint)
            c.drawText("Fine", 510f, 110f, paint)

            paint.isFakeBoldText = false
            c.drawLine(30f, 115f, (pageWidth - 30).toFloat(), 115f, paint)
            c.drawLine(297f, 100f, 297f, (pageHeight - 60).toFloat(), paint) // Vertical divider
        }

        drawHeader(canvas)

        var yPos = 135f
        var isSecondColumn = false
        var grandTotalFine = 0

        for (item in fineList) {
            grandTotalFine += item.fine
            
            if (yPos > pageHeight - 80f) {
                if (!isSecondColumn) {
                    isSecondColumn = true
                    yPos = 135f
                } else {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    drawHeader(canvas)
                    yPos = 135f
                    isSecondColumn = false
                }
            }

            val xOffset = if (isSecondColumn) 270f else 0f
            
            paint.textSize = 9f
            canvas.drawText(item.rollNo, 40f + xOffset, yPos, paint)
            
            val displayName = if (item.name.length > 22) item.name.substring(0, 20) + ".." else item.name
            canvas.drawText(displayName, 80f + xOffset, yPos, paint)
            canvas.drawText(item.fine.toString(), 240f + xOffset, yPos, paint)
            
            yPos += 20f
        }

        if (yPos > pageHeight - 60f) {
            pdfDocument.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            page = pdfDocument.startPage(pageInfo)
            canvas = page.canvas
            yPos = 50f
        } else {
            yPos += 10f
        }

        paint.isFakeBoldText = true
        paint.textSize = 12f
        canvas.drawLine(30f, yPos - 5f, (pageWidth - 30).toFloat(), yPos - 5f, paint)
        canvas.drawText("Grand Total Fine: Rs. $grandTotalFine", 40f, yPos + 15f, paint)

        pdfDocument.finishPage(page)

        val file = FileExportUtils.getExportFile(this, "Fine_Report", "pdf")

        try {
            pdfDocument.writeTo(FileOutputStream(file))
            Toast.makeText(this, "PDF saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(this, file)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Error saving PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            pdfDocument.close()
        }
    }

    data class StudentFineModel(val rollNo: String, val name: String, val fine: Int)

    class FineAdapter(context: Context, val items: List<StudentFineModel>) : 
        ArrayAdapter<StudentFineModel>(context, 0, items) {
        
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context).inflate(R.layout.item_fine_row, parent, false)
            
            val tvRoll = view.findViewById<TextView>(R.id.tvRoll)
            val tvName = view.findViewById<TextView>(R.id.tvName)
            val tvFine = view.findViewById<TextView>(R.id.tvFine)
            
            val item = items[position]
            tvRoll.text = item.rollNo
            tvName.text = item.name
            tvFine.text = item.fine.toString()
            
            return view
        }
    }
}

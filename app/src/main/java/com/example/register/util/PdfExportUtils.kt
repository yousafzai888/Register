package com.example.register.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.register.domain.model.AttendanceReport
import java.io.File
import java.io.FileOutputStream

object PdfExportUtils {

    /**
     * Generates a PDF report locally without requiring internet access.
     */
    fun exportAttendanceReport(context: Context, report: AttendanceReport): File? {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 Size
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        val paint = Paint()

        // Title
        paint.color = Color.BLACK
        paint.textSize = 18f
        paint.isFakeBoldText = true
        canvas.drawText("Attendance Report: ${report.className}", 50f, 50f, paint)

        // Subtitle
        paint.textSize = 12f
        paint.isFakeBoldText = false
        canvas.drawText("Range: ${report.dateRange}", 50f, 80f, paint)
        canvas.drawText("Average Attendance: ${String.format("%.2f", report.averageAttendance)}%", 50f, 100f, paint)

        // Table Header
        paint.color = Color.DKGRAY
        canvas.drawRect(50f, 130f, 545f, 150f, paint)
        paint.color = Color.WHITE
        canvas.drawText("Roll", 60f, 145f, paint)
        canvas.drawText("Student Name", 120f, 145f, paint)
        canvas.drawText("P", 400f, 145f, paint)
        canvas.drawText("A", 450f, 145f, paint)
        canvas.drawText("%", 500f, 145f, paint)

        // Table Content
        paint.color = Color.BLACK
        var y = 170f
        report.studentStats.forEach { stats ->
            if (y > 800) return@forEach // Basic overflow check
            canvas.drawText(stats.rollNo, 60f, y, paint)
            canvas.drawText(stats.studentName, 120f, y, paint)
            canvas.drawText(stats.presentCount.toString(), 400f, y, paint)
            canvas.drawText(stats.absentCount.toString(), 450f, y, paint)
            canvas.drawText("${String.format("%.1f", stats.attendancePercentage)}%", 500f, y, paint)
            y += 25f
        }

        pdfDocument.finishPage(page)

        val file = File(context.getExternalFilesDir(null), "Report_${report.className}.pdf")
        return try {
            pdfDocument.writeTo(FileOutputStream(file))
            pdfDocument.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

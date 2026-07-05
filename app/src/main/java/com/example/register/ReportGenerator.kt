package com.example.register

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class ReportGenerator(
    private val context: Context,
    private val db: SQLiteDatabase
) {
    private val settingsManager = SettingsManager(context)

    fun generateMonthlyAttendanceCsv(classId: Int, month: Int, year: Int): File? {
        return try {
            val className = getClassName(classId)
            val monthName = SimpleDateFormat("MMMM", Locale.getDefault()).format(Calendar.getInstance().apply { set(Calendar.MONTH, month) }.time)
            val file = FileExportUtils.getExportFile(context, "Attendance_${className}_${monthName}_${year}", "csv")
            val csvData = StringBuilder()

            val calendar = Calendar.getInstance()
            calendar.set(year, month, 1)
            val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)

            // Header
            csvData.append(",,,\"${settingsManager.schoolName.uppercase()}\"\n")
            csvData.append(",,,\"Class: $className | Month: $monthName $year\"\n\n")

            // Days Row
            csvData.append("Roll No,Name,")
            for (day in 1..daysInMonth) {
                csvData.append("$day,")
            }
            csvData.append("P,A,L\n")

            // Bulk fetch attendance
            val attendanceMap = mutableMapOf<Long, MutableMap<Int, String>>()
            val startDate = String.format("%04d-%02d-01", year, month + 1)
            val endDate = String.format("%04d-%02d-%02d", year, month + 1, daysInMonth)
            val attQueryCursor = db.rawQuery("""
                SELECT student_id, date, status FROM attendance 
                WHERE student_id IN (SELECT id FROM students WHERE class_id = ?) 
                AND date BETWEEN ? AND ?
            """, arrayOf(classId.toString(), startDate, endDate))
            
            while (attQueryCursor.moveToNext()) {
                val sid = attQueryCursor.getLong(0)
                val date = attQueryCursor.getString(1)
                val status = attQueryCursor.getString(2)
                val day = date.split("-").last().toInt()
                attendanceMap.getOrPut(sid) { mutableMapOf() }[day] = status
            }
            attQueryCursor.close()

            val studentsCursor = db.rawQuery("SELECT roll_no, name, id FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
            while (studentsCursor.moveToNext()) {
                val roll = studentsCursor.getString(0)
                val name = studentsCursor.getString(1)
                val studentId = studentsCursor.getLong(2)

                csvData.append("\"$roll\",\"$name\",")

                var pCount = 0
                var aCount = 0
                var lCount = 0

                val studentAttendance = attendanceMap[studentId] ?: emptyMap<Int, String>()

                for (day in 1..daysInMonth) {
                    val status = studentAttendance[day]
                    if (status != null) {
                        val code = when (status) {
                            "Present" -> { pCount++; "P" }
                            "Absent" -> { aCount++; "A" }
                            "Leave" -> { lCount++; "L" }
                            else -> "-"
                        }
                        csvData.append("$code,")
                    } else {
                        csvData.append("-,")
                    }
                }
                csvData.append("$pCount,$aCount,$lCount\n")
            }
            studentsCursor.close()

            file.outputStream().use { it.write(csvData.toString().toByteArray()) }
            Toast.makeText(context, "CSV Report saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(context, file)
            file
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            null
        }
    }

    fun generateMonthlyAttendancePdf(classId: Int, month: Int, year: Int): File? {
        return try {
            val className = getClassName(classId)
            val monthName = SimpleDateFormat("MMMM", Locale.getDefault()).format(Calendar.getInstance().apply { set(Calendar.MONTH, month) }.time)
            val file = FileExportUtils.getExportFile(context, "Attendance_${className}_${monthName}_${year}", "pdf")

            val pdfDocument = PdfDocument()
            val textPaint = Paint().apply { textSize = 7f }
            val headerPaint = Paint().apply { textSize = 8f; isFakeBoldText = true }
            val titlePaint = Paint().apply { textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }

            val calendar = Calendar.getInstance()
            calendar.set(year, month, 1)
            val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)

            val students = mutableListOf<Map<String, Any>>()
            val cursor = db.rawQuery("SELECT roll_no, name, id FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
            while (cursor.moveToNext()) {
                students.add(mapOf("roll" to cursor.getString(0), "name" to cursor.getString(1), "id" to cursor.getLong(2)))
            }
            cursor.close()

            val pageWidth = 842 // A4 Landscape width in points
            val pageHeight = 595 // A4 Landscape height in points
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas = page.canvas

            val margin = 30f
            var y = 40f
            val colRollWidth = 30f
            val colNameWidth = 100f
            val colDayWidth = (pageWidth - 2 * margin - colRollWidth - colNameWidth - 60f) / daysInMonth

            fun drawHeader() {
                canvas.drawText(settingsManager.schoolName.uppercase(), (pageWidth / 2).toFloat(), y, titlePaint)
                y += 20f
                canvas.drawText("Attendance Sheet: $className | $monthName $year", (pageWidth / 2).toFloat(), y, headerPaint.apply { textAlign = Paint.Align.CENTER })
                y += 20f
                
                var x = margin
                canvas.drawText("Roll", x, y, headerPaint.apply { textAlign = Paint.Align.LEFT })
                x += colRollWidth
                canvas.drawText("Student Name", x, y, headerPaint)
                x += colNameWidth
                for (d in 1..daysInMonth) {
                    canvas.drawText(d.toString(), x + 2, y, textPaint)
                    x += colDayWidth
                }
                canvas.drawText("P", x + 5, y, headerPaint)
                canvas.drawText("A", x + 25, y, headerPaint)
                canvas.drawText("L", x + 45, y, headerPaint)
                y += 5f
                canvas.drawLine(margin, y, pageWidth - margin, y, textPaint)
                y += 12f
            }

            drawHeader()

            // Bulk fetch attendance for PDF
            val attendanceMap = mutableMapOf<Long, MutableMap<Int, String>>()
            val startDate = String.format("%04d-%02d-01", year, month + 1)
            val endDate = String.format("%04d-%02d-%02d", year, month + 1, daysInMonth)
            val attQueryCursor = db.rawQuery("""
                SELECT student_id, date, status FROM attendance 
                WHERE student_id IN (SELECT id FROM students WHERE class_id = ?) 
                AND date BETWEEN ? AND ?
            """, arrayOf(classId.toString(), startDate, endDate))
            
            while (attQueryCursor.moveToNext()) {
                val sid = attQueryCursor.getLong(0)
                val date = attQueryCursor.getString(1)
                val status = attQueryCursor.getString(2)
                val day = date.split("-").last().toInt()
                attendanceMap.getOrPut(sid) { mutableMapOf() }[day] = status
            }
            attQueryCursor.close()

            for (student in students) {
                if (y > pageHeight - 40f) {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    y = 40f
                    drawHeader()
                }

                var x = margin
                canvas.drawText(student["roll"].toString(), x, y, textPaint)
                x += colRollWidth
                val name = student["name"].toString()
                canvas.drawText(if (name.length > 20) name.substring(0, 18) + ".." else name, x, y, textPaint)
                x += colNameWidth

                var p = 0; var a = 0; var l = 0
                val studentId = student["id"] as Long
                val studentAttendance = attendanceMap[studentId] ?: emptyMap<Int, String>()

                for (day in 1..daysInMonth) {
                    val status = studentAttendance[day]
                    if (status != null) {
                        val code = when (status) {
                            "Present" -> { p++; "P" }
                            "Absent" -> { a++; "A" }
                            "Leave" -> { l++; "L" }
                            else -> "-"
                        }
                        canvas.drawText(code, x + 2, y, textPaint)
                    } else {
                        canvas.drawText("-", x + 2, y, textPaint)
                    }
                    x += colDayWidth
                }
                canvas.drawText(p.toString(), x + 5, y, textPaint)
                canvas.drawText(a.toString(), x + 25, y, textPaint)
                canvas.drawText(l.toString(), x + 45, y, textPaint)
                y += 15f
            }

            pdfDocument.finishPage(page)
            pdfDocument.writeTo(FileOutputStream(file))
            pdfDocument.close()

            Toast.makeText(context, "PDF Report saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(context, file)
            file
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            null
        }
    }

    private fun getClassName(classId: Int): String {
        val query = "SELECT class_name FROM classes WHERE id = ?"
        val cursor = db.rawQuery(query, arrayOf(classId.toString()))
        var className = "Class"
        if (cursor.moveToFirst()) {
            className = cursor.getString(0)
        }
        cursor.close()
        return className
    }

    fun generateCsvReport(classId: Int? = null): File? {
        return try {
            val file = FileExportUtils.getExportFile(context, "Attendance_Summary", "csv")
            val csvData = StringBuilder()
            val finePerAbsentee = settingsManager.finePerAbsentee
            val className = if (classId != null) getClassName(classId) else "All Classes"
            val timeStamp = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()).format(Date())

            csvData.append(",,,\"${settingsManager.schoolName.uppercase()}\"\n")
            csvData.append(",,,\"Class: $className\"\n")
            csvData.append(",,,\"Teacher: ${settingsManager.teacherName}\"\n")
            csvData.append(",,,\"Generated: $timeStamp\"\n\n")

            csvData.append("Roll No,Student Name,Father Name,Admission No,Presents,Absents,Leaves,Total Fine (Rs)\n")

            val query = if (classId != null) {
                "SELECT s.roll_no, s.name, s.father_name, s.admission_no, c.class_name, s.id FROM students s JOIN classes c ON s.class_id = c.id WHERE s.class_id = ? ORDER BY c.class_name, CAST(s.roll_no AS INTEGER) ASC"
            } else {
                "SELECT s.roll_no, s.name, s.father_name, s.admission_no, c.class_name, s.id FROM students s JOIN classes c ON s.class_id = c.id ORDER BY c.class_name, CAST(s.roll_no AS INTEGER) ASC"
            }

            val args = if (classId != null) arrayOf(classId.toString()) else null
            val cursor = db.rawQuery(query, args)

            while (cursor.moveToNext()) {
                val rollNo = cursor.getString(0) ?: ""
                val name = cursor.getString(1) ?: ""
                val father = cursor.getString(2) ?: ""
                val admission = cursor.getString(3) ?: ""
                val studentId = cursor.getLong(5)

                val statsCursor = db.rawQuery(
                    "SELECT SUM(CASE WHEN status = 'Present' THEN 1 ELSE 0 END) as p, SUM(CASE WHEN status = 'Absent' THEN 1 ELSE 0 END) as a, SUM(CASE WHEN status = 'Leave' THEN 1 ELSE 0 END) as l, SUM(fine) as f FROM attendance WHERE student_id = ?",
                    arrayOf(studentId.toString())
                )

                var present = 0; var absent = 0; var leave = 0; var storedFine = 0
                if (statsCursor.moveToFirst()) {
                    present = statsCursor.getInt(0); absent = statsCursor.getInt(1); leave = statsCursor.getInt(2); storedFine = statsCursor.getInt(3)
                }
                statsCursor.close()

                val finalFine = if (storedFine == 0 && absent > 0) absent * finePerAbsentee else storedFine
                csvData.append("\"$rollNo\",\"$name\",\"$father\",\"$admission\",$present,$absent,$leave,$finalFine\n")
            }
            cursor.close()

            file.outputStream().use { it.write(csvData.toString().toByteArray()) }
            Toast.makeText(context, "Summary saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(context, file)
            file
        } catch (e: Exception) {
            null
        }
    }

    fun generatePdfReport(classId: Int, semester: String): File? {
        return try {
            val className = getClassName(classId)
            val file = FileExportUtils.getExportFile(context, "Summary_${className}", "pdf")
            val finePerAbsentee = settingsManager.finePerAbsentee

            val pdfDocument = PdfDocument()
            val textPaint = Paint().apply { textSize = 10f }
            val headerPaint = Paint().apply { textSize = 11f; isFakeBoldText = true }
            val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }

            val studentsData = mutableListOf<Map<String, Any>>()
            val cursor = db.rawQuery("SELECT s.roll_no, s.name, s.id FROM students s WHERE s.class_id = ? ORDER BY CAST(s.roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
            while (cursor.moveToNext()) {
                val studentId = cursor.getLong(2)
                val statsCursor = db.rawQuery("SELECT SUM(CASE WHEN status = 'Absent' THEN 1 ELSE 0 END), SUM(CASE WHEN status = 'Present' THEN 1 ELSE 0 END), SUM(CASE WHEN status = 'Leave' THEN 1 ELSE 0 END), SUM(fine) FROM attendance WHERE student_id = ?", arrayOf(studentId.toString()))
                if (statsCursor.moveToFirst()) {
                    val aCount = statsCursor.getInt(0)
                    studentsData.add(mapOf("roll" to cursor.getString(0), "name" to cursor.getString(1), "absent" to aCount, "present" to statsCursor.getInt(1), "leave" to statsCursor.getInt(2), "fine" to (if (statsCursor.getInt(3) == 0) aCount * finePerAbsentee else statsCursor.getInt(3))))
                }
                statsCursor.close()
            }
            cursor.close()

            val pageWidth = 595; val pageHeight = 842; var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo); var canvas = page.canvas
            val margin = 40f; var y = 40f

            fun drawHeader() {
                canvas.drawText(settingsManager.schoolName.uppercase(), (pageWidth / 2).toFloat(), y, titlePaint)
                y += 25f; canvas.drawText("Attendance Summary Report", (pageWidth / 2).toFloat(), y, headerPaint.apply { textAlign = Paint.Align.CENTER })
                y += 18f; canvas.drawText("Class: $className", (pageWidth / 2).toFloat(), y, textPaint.apply { textAlign = Paint.Align.CENTER })
                y += 30f; headerPaint.textAlign = Paint.Align.LEFT
                canvas.drawText("Roll", margin, y, headerPaint); canvas.drawText("Name", margin + 40, y, headerPaint); canvas.drawText("P", margin + 260, y, headerPaint); canvas.drawText("A", margin + 300, y, headerPaint); canvas.drawText("L", margin + 340, y, headerPaint); canvas.drawText("Fine", margin + 380, y, headerPaint)
                y += 6f; canvas.drawLine(margin, y, pageWidth - margin, y, textPaint); y += 18f
            }

            drawHeader()
            for (s in studentsData) {
                if (y > pageHeight - 60f) { pdfDocument.finishPage(page); pageNumber++; pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create(); page = pdfDocument.startPage(pageInfo); canvas = page.canvas; drawHeader() }
                canvas.drawText(s["roll"].toString(), margin, y, textPaint); canvas.drawText(s["name"].toString(), margin + 40, y, textPaint); canvas.drawText(s["present"].toString(), margin + 260, y, textPaint); canvas.drawText(s["absent"].toString(), margin + 300, y, textPaint); canvas.drawText(s["leave"].toString(), margin + 340, y, textPaint); canvas.drawText(s["fine"].toString(), margin + 380, y, textPaint)
                y += 22f
            }

            pdfDocument.finishPage(page); pdfDocument.writeTo(FileOutputStream(file)); pdfDocument.close()
            Toast.makeText(context, "Summary PDF saved", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(context, file)
            file
        } catch (e: Exception) { null }
    }

    fun generateClassInfoPdf(classId: Int): File? {
        return try {
            val className = getClassName(classId)
            val file = FileExportUtils.getExportFile(context, "Class_Info_${className}", "pdf")

            val pdfDocument = PdfDocument()
            val textPaint = Paint().apply { textSize = 10f }
            val headerPaint = Paint().apply { textSize = 11f; isFakeBoldText = true }
            val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }

            val students = mutableListOf<StudentModel>()
            val cursor = db.rawQuery("SELECT * FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
            while (cursor.moveToNext()) {
                students.add(StudentModel(
                    cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                    cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                    cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                    cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                    classId,
                    className,
                    cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
                ))
            }
            cursor.close()

            val pageWidth = 595; val pageHeight = 842; var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo); var canvas = page.canvas
            val margin = 40f; var y = 40f

            fun drawHeader() {
                canvas.drawText(settingsManager.schoolName.uppercase(), (pageWidth / 2).toFloat(), y, titlePaint)
                y += 25f; canvas.drawText("Class Information List", (pageWidth / 2).toFloat(), y, headerPaint.apply { textAlign = Paint.Align.CENTER })
                y += 18f; canvas.drawText("Class: $className | Students: ${students.size}", (pageWidth / 2).toFloat(), y, textPaint.apply { textAlign = Paint.Align.CENTER })
                y += 30f; headerPaint.textAlign = Paint.Align.LEFT
                canvas.drawText("Roll", margin, y, headerPaint)
                canvas.drawText("Student Name", margin + 40, y, headerPaint)
                canvas.drawText("Father Name", margin + 180, y, headerPaint)
                canvas.drawText("Adm No", margin + 320, y, headerPaint)
                canvas.drawText("Contact", margin + 400, y, headerPaint)
                y += 6f; canvas.drawLine(margin, y, pageWidth - margin, y, textPaint); y += 18f
            }

            drawHeader()
            for (s in students) {
                if (y > pageHeight - 60f) {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    y = 40f
                    drawHeader()
                }
                canvas.drawText(s.rollNo, margin, y, textPaint)
                canvas.drawText(if (s.name.length > 20) s.name.substring(0, 18) + ".." else s.name, margin + 40, y, textPaint)
                canvas.drawText(if (s.fatherName.length > 20) s.fatherName.substring(0, 18) + ".." else s.fatherName, margin + 180, y, textPaint)
                canvas.drawText(s.admissionNo, margin + 320, y, textPaint)
                canvas.drawText(s.contactNo ?: "-", margin + 400, y, textPaint)
                y += 22f
            }

            pdfDocument.finishPage(page); pdfDocument.writeTo(FileOutputStream(file)); pdfDocument.close()
            Toast.makeText(context, "Class Info PDF saved", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(context, file)
            file
        } catch (e: Exception) { null }
    }

    fun generateSubjectAwardListPdf(classId: Int, semester: String, subjectIndex: Int, subjectName: String, maxMarks: Int): File? {
        return try {
            val className = getClassName(classId)
            val file = FileExportUtils.getExportFile(context, "Award_List_${className}_${subjectName}", "pdf")

            val pdfDocument = PdfDocument()
            val textPaint = Paint().apply { textSize = 11f }
            val headerPaint = Paint().apply { textSize = 12f; isFakeBoldText = true }
            val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }

            val students = mutableListOf<Map<String, Any>>()
            val cursor = db.rawQuery("SELECT id, roll_no, name FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
            while (cursor.moveToNext()) {
                val studentId = cursor.getInt(0)
                val marksCursor = db.rawQuery("SELECT obtained_marks FROM student_marks WHERE student_id = ? AND subject_index = ? AND semester = ?", 
                    arrayOf(studentId.toString(), subjectIndex.toString(), semester))
                
                var marks = -1.0
                if (marksCursor.moveToFirst()) {
                    marks = marksCursor.getDouble(0)
                }
                marksCursor.close()

                students.add(mapOf(
                    "roll" to cursor.getString(1),
                    "name" to cursor.getString(2),
                    "marks" to marks
                ))
            }
            cursor.close()

            val pageWidth = 595; val pageHeight = 842; var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo); var canvas = page.canvas
            val margin = 50f; var y = 50f

            fun drawHeader() {
                canvas.drawText(settingsManager.schoolName.uppercase(), (pageWidth / 2).toFloat(), y, titlePaint)
                y += 25f; canvas.drawText("Subject Award List", (pageWidth / 2).toFloat(), y, headerPaint.apply { textAlign = Paint.Align.CENTER })
                y += 20f; canvas.drawText("Class: $className | Subject: $subjectName (Max: $maxMarks)", (pageWidth / 2).toFloat(), y, textPaint.apply { textAlign = Paint.Align.CENTER })
                y += 15f; canvas.drawText("Semester: $semester", (pageWidth / 2).toFloat(), y, textPaint)
                
                y += 35f; headerPaint.textAlign = Paint.Align.LEFT
                canvas.drawText("Roll", margin, y, headerPaint)
                canvas.drawText("Student Name", margin + 60, y, headerPaint)
                canvas.drawText("Marks Obtained", margin + 300, y, headerPaint)
                canvas.drawText("Remarks", margin + 420, y, headerPaint)
                y += 8f; canvas.drawLine(margin, y, pageWidth - margin, y, textPaint); y += 22f
            }

            drawHeader()
            for (s in students) {
                if (y > pageHeight - 60f) {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    y = 50f
                    drawHeader()
                }
                canvas.drawText(s["roll"].toString(), margin, y, textPaint)
                canvas.drawText(s["name"].toString(), margin + 60, y, textPaint)
                
                val m = s["marks"] as Double
                val displayMarks = if (m >= 0) (if (m % 1.0 == 0.0) m.toInt().toString() else m.toString()) else "___"
                canvas.drawText(displayMarks, margin + 300, y, textPaint)
                canvas.drawLine(margin + 295, y + 2, margin + 380, y + 2, textPaint) // Line for marks
                
                canvas.drawLine(margin + 415, y + 2, pageWidth - margin, y + 2, textPaint) // Line for remarks
                
                y += 28f
            }

            pdfDocument.finishPage(page); pdfDocument.writeTo(FileOutputStream(file)); pdfDocument.close()
            Toast.makeText(context, "Subject Award List saved", Toast.LENGTH_LONG).show()
            FileExportUtils.openFile(context, file)
            file
        } catch (e: Exception) { null }
    }
}

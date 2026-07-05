package com.example.register

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.Toast
import androidx.fragment.app.Fragment
import java.util.*

class ReportsFragment : Fragment() {

    private lateinit var reportGenerator: ReportGenerator
    private var classId: Int = -1
    private var className: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_reports, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        classId = prefs.getInt("selected_class_id", -1)
        className = prefs.getString("selected_class_name", null)

        val dbHelper = DatabaseHelper(requireContext())
        reportGenerator = ReportGenerator(requireContext(), dbHelper.readableDatabase)

        val db = dbHelper.readableDatabase
        val studentCount = try {
            val cursor = db.rawQuery("SELECT COUNT(*) FROM students WHERE class_id = ?", arrayOf(classId.toString()))
            val count = if (cursor.moveToFirst()) cursor.getInt(0) else 0
            cursor.close()
            count
        } catch (e: Exception) { 0 }

        val testCount = try {
            val cursor = db.rawQuery("SELECT COUNT(*) FROM tests WHERE class_id = ?", arrayOf(classId.toString()))
            val count = if (cursor.moveToFirst()) cursor.getInt(0) else 0
            cursor.close()
            count
        } catch (e: Exception) { 0 }

        val hasStudents = studentCount > 0
        val hasTests = testCount > 0

        setupButton(view, R.id.btnGenerateCsv, hasStudents, "Please add students first") {
            showMonthYearPickerDialog { month, year ->
                reportGenerator.generateMonthlyAttendanceCsv(classId, month, year)
            }
        }

        setupButton(view, R.id.btnGeneratePdf, hasStudents, "Please add students first") {
            showMonthYearPickerDialog { month, year ->
                reportGenerator.generateMonthlyAttendancePdf(classId, month, year)
            }
        }

        setupButton(view, R.id.btnEnterMarks, hasStudents, "Please add students first") {
            val intent = Intent(requireContext(), MakeResultActivity::class.java)
            intent.putExtra("CLASS_ID", classId)
            intent.putExtra("CLASS_NAME", className)
            startActivity(intent)
        }

        setupButton(view, R.id.btnViewResults, hasStudents, "Please add students first") {
            val intent = Intent(requireContext(), ViewResultsActivity::class.java)
            intent.putExtra("CLASS_ID", classId)
            intent.putExtra("CLASS_NAME", className)
            startActivity(intent)
        }

        setupButton(view, R.id.btnEnterTestMarks, hasStudents, "Please add students first") {
            val intent = Intent(requireContext(), EnterTestMarksActivity::class.java)
            intent.putExtra("CLASS_ID", classId)
            intent.putExtra("CLASS_NAME", className)
            startActivity(intent)
        }

        setupButton(view, R.id.btnViewTestMarksheet, hasTests, "Please enter test marks first") {
            val intent = Intent(requireContext(), ViewTestMarksheetActivity::class.java)
            intent.putExtra("CLASS_ID", classId)
            intent.putExtra("CLASS_NAME", className)
            startActivity(intent)
        }

        setupButton(view, R.id.btnTestProgressReport, hasTests, "Please enter test marks first") {
            val intent = Intent(requireContext(), TestProgressReportActivity::class.java)
            intent.putExtra("CLASS_ID", classId)
            intent.putExtra("CLASS_NAME", className)
            startActivity(intent)
        }

        setupButton(view, R.id.btnDashboard, hasStudents, "Please add students first") {
            val intent = Intent(requireContext(), DashboardActivity::class.java)
            intent.putExtra("CLASS_ID", classId)
            startActivity(intent)
        }

        setupButton(view, R.id.btnPunctualityReport, hasStudents, "Please add students first") {
            val intent = Intent(requireContext(), PunctualityReportActivity::class.java)
            intent.putExtra("CLASS_ID", classId)
            intent.putExtra("CLASS_NAME", className)
            startActivity(intent)
        }

        setupButton(view, R.id.btnPrintClassInfo, hasStudents, "Please add students first") {
            val reportGenerator = ReportGenerator(requireContext(), dbHelper.readableDatabase)
            reportGenerator.generateClassInfoPdf(classId)
        }

        setupButton(view, R.id.btnPrintSubjectAward, hasStudents, "Please add students first") {
            showSemesterPicker { semester ->
                showSubjectPicker(classId) { subjectIdx, subjectName, maxMarks ->
                    val reportGenerator = ReportGenerator(requireContext(), dbHelper.readableDatabase)
                    reportGenerator.generateSubjectAwardListPdf(classId, semester, subjectIdx, subjectName, maxMarks)
                }
            }
        }

        setupButton(view, R.id.btnPrintClassAward, hasStudents, "Please add students first") {
            showSemesterPicker { semester ->
                val intent = Intent(requireContext(), ViewResultsActivity::class.java)
                intent.putExtra("CLASS_ID", classId)
                intent.putExtra("CLASS_NAME", className)
                intent.putExtra("AUTO_PRINT", true)
                intent.putExtra("SEMESTER", semester)
                startActivity(intent)
            }
        }
    }

    private fun showSemesterPicker(onSelected: (String) -> Unit) {
        val db = DatabaseHelper(requireContext()).readableDatabase
        val semesterList = mutableListOf<String>()
        val cursor = db.rawQuery("SELECT DISTINCT semester FROM student_marks WHERE student_id IN (SELECT id FROM students WHERE class_id = ?) ORDER BY semester ASC", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            semesterList.add(cursor.getString(0))
        }
        cursor.close()

        if (semesterList.isEmpty()) {
            Toast.makeText(requireContext(), "No results found to print", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Select Semester")
            .setItems(semesterList.toTypedArray()) { _, which ->
                onSelected(semesterList[which])
            }
            .show()
    }

    private fun showSubjectPicker(classId: Int, onSelected: (Int, String, Int) -> Unit) {
        val db = DatabaseHelper(requireContext()).readableDatabase
        val subjectNames = Array(12) { "Subject ${it + 1}" }
        val maxMarks = IntArray(12) { 100 }
        
        val cursor = db.rawQuery("SELECT * FROM subject_settings WHERE class_id = ?", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            val idx = cursor.getInt(cursor.getColumnIndexOrThrow("subject_index"))
            if (idx in 0..11) {
                subjectNames[idx] = cursor.getString(cursor.getColumnIndexOrThrow("subject_name")) ?: "Subject ${idx + 1}"
                maxMarks[idx] = cursor.getInt(cursor.getColumnIndexOrThrow("max_marks"))
            }
        }
        cursor.close()

        AlertDialog.Builder(requireContext())
            .setTitle("Select Subject")
            .setItems(subjectNames) { _, which ->
                onSelected(which, subjectNames[which], maxMarks[which])
            }
            .show()
    }

    private fun showMonthYearPickerDialog(onDateSelected: (Int, Int) -> Unit) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_month_year_picker, null)
        val spinnerMonth = dialogView.findViewById<Spinner>(R.id.spinnerMonth)
        val spinnerYear = dialogView.findViewById<Spinner>(R.id.spinnerYear)

        val months = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val years = (currentYear - 2..currentYear + 1).map { it.toString() }.toTypedArray()

        spinnerMonth.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, months)
        spinnerYear.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, years)

        spinnerMonth.setSelection(Calendar.getInstance().get(Calendar.MONTH))
        spinnerYear.setSelection(years.indexOf(currentYear.toString()))

        AlertDialog.Builder(requireContext())
            .setTitle("Select Month and Year")
            .setView(dialogView)
            .setPositiveButton("Generate") { _, _ ->
                val month = spinnerMonth.selectedItemPosition // 0-based
                val year = spinnerYear.selectedItem.toString().toInt()
                onDateSelected(month, year)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupButton(view: View, btnId: Int, condition: Boolean, toastMessage: String, action: () -> Unit) {
        val button = view.findViewById<Button>(btnId)
        if (!condition) {
            button.alpha = 0.5f
            button.setOnClickListener {
                Toast.makeText(requireContext(), toastMessage, Toast.LENGTH_SHORT).show()
            }
        } else {
            button.alpha = 1.0f
            button.setOnClickListener { action() }
        }
    }
}
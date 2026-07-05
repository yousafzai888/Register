package com.example.register

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.ArrayList

class SmsAlertActivity : BaseActivity() {

    private lateinit var db: android.database.sqlite.SQLiteDatabase
    private lateinit var listView: ListView
    private val studentList = ArrayList<StudentModel>()
    private var classId: Int = -1
    private var className: String? = null
    private val SMS_PERMISSION_CODE = 101
    private val SENT = "SMS_SENT"
    private val DELIVERED = "SMS_DELIVERED"
    private lateinit var settingsManager: SettingsManager

    private var totalToProcess = 0
    private var sentCount = 0
    private var failedCount = 0
    private var isCancelled = false
    private var progressDialog: AlertDialog? = null
    private val handler = Handler(Looper.getMainLooper())

    private val smsStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val studentName = intent?.getStringExtra("student_name") ?: "Student"
            val index = intent?.getIntExtra("index", 0) ?: 0
            when (intent?.action) {
                SENT -> {
                    if (!isCancelled) {
                        val reason = when (resultCode) {
                            Activity.RESULT_OK -> {
                                sentCount++
                                "OK"
                            }
                            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> {
                                failedCount++
                                "Network error"
                            }
                            SmsManager.RESULT_ERROR_NO_SERVICE -> {
                                failedCount++
                                "No service"
                            }
                            SmsManager.RESULT_ERROR_NULL_PDU -> {
                                failedCount++
                                "Message error"
                            }
                            SmsManager.RESULT_ERROR_RADIO_OFF -> {
                                failedCount++
                                "Mobile data/SIM off"
                            }
                            else -> {
                                failedCount++
                                "Unknown error"
                            }
                        }
                        
                        Handler(Looper.getMainLooper()).postDelayed({
                            if (resultCode == Activity.RESULT_OK) {
                                Toast.makeText(context, "SMS delivered to $studentName", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to deliver to $studentName: $reason", Toast.LENGTH_SHORT).show()
                            }
                        }, index * 1500L)

                        updateProgressDialog()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sms_alert)

        settingsManager = SettingsManager(this)
        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME")

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "SMS: $className"

        listView = findViewById(R.id.listSmsStudents)
        val btnSendToAll = findViewById<Button>(R.id.btnSendToAll)

        db = DatabaseHelper(this).readableDatabase

        loadStudents()

        btnSendToAll.setOnClickListener {
            showAlertMethodChoiceDialog()
        }
    }

    private fun showAlertMethodChoiceDialog() {
        val options = arrayOf("Send via SMS (Auto)", "Send via WhatsApp (Manual)")
        AlertDialog.Builder(this)
            .setTitle("Choose Alert Method")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        if (checkSmsPermission()) {
                            showBulkConfirmDialog("SMS")
                        } else {
                            requestSmsPermission()
                        }
                    }
                    1 -> showBulkConfirmDialog("WhatsApp")
                }
            }
            .show()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply {
            addAction(SENT)
            addAction(DELIVERED)
        }
        ContextCompat.registerReceiver(this, smsStatusReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(smsStatusReceiver)
        isCancelled = true // Stop any background processing if user leaves
    }

    private fun loadStudents() {
        studentList.clear()
        val repository = StudentRepository(db)
        val fetchedStudents = repository.getStudentsByClass(classId)
        studentList.addAll(fetchedStudents)
        
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        // Optimize: Fetch all attendance for this class and date
        val attendanceMap = mutableMapOf<Int, String>()
        val attCursor = db.rawQuery("""
            SELECT student_id, status FROM attendance 
            WHERE date = ? AND student_id IN (SELECT id FROM students WHERE class_id = ?)
        """, arrayOf(date, classId.toString()))
        while (attCursor.moveToNext()) {
            attendanceMap[attCursor.getInt(0)] = attCursor.getString(1)
        }
        attCursor.close()

        val adapter = SmsStudentAdapter(this, studentList, date, attendanceMap) { student ->
            showIndividualAlertChoice(student)
        }
        listView.adapter = adapter
    }

    private fun showIndividualAlertChoice(student: StudentModel) {
        val options = arrayOf("Send SMS", "Send WhatsApp")
        AlertDialog.Builder(this)
            .setTitle("Alert Student")
            .setItems(options) { _, which ->
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                when (which) {
                    0 -> {
                        if (checkSmsPermission()) sendIndividualSms(student, date)
                        else requestSmsPermission()
                    }
                    1 -> sendWhatsApp(student, date)
                }
            }
            .show()
    }

    private fun checkSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestSmsPermission() {
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.SEND_SMS), SMS_PERMISSION_CODE)
    }

    private fun sendIndividualSms(student: StudentModel, date: String) {
        val status = getAttendanceStatus(student.id, date)
        if (status == "Unmarked" || student.contactNo.isNullOrBlank()) {
            Toast.makeText(this, "Cannot send SMS. Check status or contact info.", Toast.LENGTH_SHORT).show()
            return
        }

        val schoolName = settingsManager.schoolName
        val template = settingsManager.smsTemplate
        
        val displayDate = try {
            val originalFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val targetFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            targetFormat.format(originalFormat.parse(date)!!)
        } catch (e: Exception) { date }

        val message = settingsManager.formatSmsMessage(template, student.name, status, schoolName, displayDate)
        
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                this.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }

            val parts = smsManager.divideMessage(message)
            val sentIntents = ArrayList<PendingIntent>()
            for (i in parts.indices) {
                sentIntents.add(PendingIntent.getBroadcast(this, (student.id.toString() + i + "sent").hashCode(), 
                    Intent(SENT).putExtra("student_name", student.name).putExtra("index", 0), 
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            smsManager.sendMultipartTextMessage(student.contactNo, null, parts, sentIntents, null)
        } catch (e: Exception) {
            Toast.makeText(this, "SMS System Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun sendWhatsApp(student: StudentModel, date: String, status: String? = null) {
        val finalStatus = status ?: getAttendanceStatus(student.id, date)
        if (finalStatus == "Unmarked" || student.contactNo.isNullOrBlank()) {
            Toast.makeText(this, "Cannot send WhatsApp. Check status or contact info.", Toast.LENGTH_SHORT).show()
            return
        }

        val schoolName = settingsManager.schoolName
        val template = settingsManager.smsTemplate
        
        val displayDate = try {
            val originalFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val targetFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            targetFormat.format(originalFormat.parse(date)!!)
        } catch (e: Exception) { date }

        val message = settingsManager.formatSmsMessage(template, student.name, finalStatus, schoolName, displayDate)
        
        try {
            var number = student.contactNo!!.replace("+", "").replace(" ", "")
            if (!number.startsWith("92") && number.length == 10) {
                number = "92$number"
            } else if (number.startsWith("0") && number.length == 11) {
                number = "92" + number.substring(1)
            }
            
            val intent = Intent(Intent.ACTION_VIEW)
            intent.data = Uri.parse("https://api.whatsapp.com/send?phone=$number&text=${Uri.encode(message)}")
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "WhatsApp not installed or error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showBulkConfirmDialog(method: String) {
        AlertDialog.Builder(this)
            .setTitle("Send Bulk Alerts via $method")
            .setMessage("This will send attendance alerts to all parents. Continue?")
            .setPositiveButton("Send") { _, _ ->
                if (method == "SMS") sendSmsToAll() else sendWhatsAppToAll()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun createProgressDialog(total: Int) {
        val view = layoutInflater.inflate(R.layout.dialog_sms_progress, null)
        val tvTitle = view.findViewById<TextView>(R.id.tvProgressTitle)
        val btnCancel = view.findViewById<Button>(R.id.btnCancelProgress)
        
        tvTitle.text = "Processing Alerts..."
        isCancelled = false
        
        progressDialog = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(false)
            .create()
        
        progressDialog?.show()
        
        btnCancel.setOnClickListener {
            isCancelled = true
            progressDialog?.dismiss()
            Toast.makeText(this, "Process Cancelled", Toast.LENGTH_SHORT).show()
        }
        
        totalToProcess = total
        sentCount = 0
        failedCount = 0
        updateProgressDialog()
    }

    private fun updateProgressDialog() {
        if (progressDialog == null || !progressDialog!!.isShowing || isCancelled) return

        val tvProcessed = progressDialog?.findViewById<TextView>(R.id.tvProcessed)
        val tvSent = progressDialog?.findViewById<TextView>(R.id.tvSent)
        val tvFailed = progressDialog?.findViewById<TextView>(R.id.tvFailed)
        val progressBar = progressDialog?.findViewById<ProgressBar>(R.id.progressBarSms)
        val btnClose = progressDialog?.findViewById<Button>(R.id.btnCloseProgress)
        val btnCancel = progressDialog?.findViewById<Button>(R.id.btnCancelProgress)

        val processed = sentCount + failedCount
        tvProcessed?.text = "Total Alerts: $totalToProcess (Processed: $processed)"
        tvSent?.text = "Delivered: $sentCount"
        tvFailed?.text = "Failed: $failedCount"
        
        progressBar?.max = totalToProcess
        progressBar?.progress = processed

        if (processed >= totalToProcess) {
            btnCancel?.visibility = View.GONE
            btnClose?.visibility = View.VISIBLE
            btnClose?.setOnClickListener { progressDialog?.dismiss() }
        }
    }

    private fun sendSmsToAll() {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val schoolName = settingsManager.schoolName
        val template = settingsManager.smsTemplate
        
        // Optimize: Bulk fetch attendance
        val attendanceMap = mutableMapOf<Int, String>()
        val attCursor = db.rawQuery("""
            SELECT student_id, status FROM attendance 
            WHERE date = ? AND student_id IN (SELECT id FROM students WHERE class_id = ?)
        """, arrayOf(date, classId.toString()))
        while (attCursor.moveToNext()) {
            attendanceMap[attCursor.getInt(0)] = attCursor.getString(1)
        }
        attCursor.close()

        val validStudents = studentList.filter { 
            (attendanceMap[it.id] ?: "Unmarked") != "Unmarked" && !it.contactNo.isNullOrBlank() 
        }

        if (validStudents.isEmpty()) {
            Toast.makeText(this, "No valid records to send.", Toast.LENGTH_SHORT).show()
            return
        }

        createProgressDialog(validStudents.size)

        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            this.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        val displayDate = try {
            val originalFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val targetFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            targetFormat.format(originalFormat.parse(date)!!)
        } catch (e: Exception) { date }

        validStudents.forEachIndexed { index, student ->
            if (isCancelled) return@forEachIndexed
            
            val status = attendanceMap[student.id] ?: "Unmarked"
            val message = settingsManager.formatSmsMessage(template, student.name, status, schoolName, displayDate)
            try {
                val parts = smsManager.divideMessage(message)
                val sentIntents = ArrayList<PendingIntent>()
                for (i in parts.indices) {
                    val isLastPart = i == parts.size - 1
                    val intent = if (isLastPart) {
                        PendingIntent.getBroadcast(this, (student.id.toString() + "bulk").hashCode(), 
                            Intent(SENT).putExtra("student_name", student.name).putExtra("index", index),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    } else {
                        PendingIntent.getBroadcast(this, (student.id.toString() + i + "part").hashCode(), 
                            Intent("PART_SENT"), PendingIntent.FLAG_IMMUTABLE)
                    }
                    sentIntents.add(intent)
                }
                smsManager.sendMultipartTextMessage(student.contactNo, null, parts, sentIntents, null)
            } catch (e: Exception) {
                failedCount++
                updateProgressDialog()
            }
        }
    }

    private fun sendWhatsAppToAll() {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        
        // Optimize: Bulk fetch attendance
        val attendanceMap = mutableMapOf<Int, String>()
        val attCursor = db.rawQuery("""
            SELECT student_id, status FROM attendance 
            WHERE date = ? AND student_id IN (SELECT id FROM students WHERE class_id = ?)
        """, arrayOf(date, classId.toString()))
        while (attCursor.moveToNext()) {
            attendanceMap[attCursor.getInt(0)] = attCursor.getString(1)
        }
        attCursor.close()

        val validStudents = studentList.filter { 
            (attendanceMap[it.id] ?: "Unmarked") != "Unmarked" && !it.contactNo.isNullOrBlank() 
        }

        if (validStudents.isEmpty()) {
            Toast.makeText(this, "No valid records to send.", Toast.LENGTH_SHORT).show()
            return
        }

        createProgressDialog(validStudents.size)
        var currentIndex = 0

        fun processNext() {
            if (isCancelled) return
            
            if (currentIndex < validStudents.size) {
                val student = validStudents[currentIndex]
                val status = attendanceMap[student.id] ?: "Unmarked"
                sendWhatsApp(student, date, status)
                sentCount++
                currentIndex++
                updateProgressDialog()
                
                if (currentIndex < validStudents.size) {
                    handler.postDelayed({ processNext() }, 2500)
                }
            }
        }
        
        processNext()
    }

    private fun getAttendanceStatus(studentId: Int, date: String): String {
        val cursor = db.rawQuery("SELECT status FROM attendance WHERE student_id = ? AND date = ?", arrayOf(studentId.toString(), date))
        var status = "Unmarked"
        if (cursor.moveToFirst()) {
            status = cursor.getString(0)
        }
        cursor.close()
        return status
    }

    class SmsStudentAdapter(
        context: Context, 
        val items: List<StudentModel>, 
        val date: String, 
        val attendanceMap: Map<Int, String>,
        val onSendClick: (StudentModel) -> Unit
    ) : ArrayAdapter<StudentModel>(context, R.layout.item_student_sms, items) {
        
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context).inflate(R.layout.item_student_sms, parent, false)
            val tvRoll = view.findViewById<TextView>(R.id.tvRoll)
            val tvName = view.findViewById<TextView>(R.id.tvName)
            val tvStatus = view.findViewById<TextView>(R.id.tvStatus)
            val btnSendSms = view.findViewById<ImageButton>(R.id.btnSendSms)
            
            val student = items[position]
            tvRoll.text = student.rollNo
            tvName.text = student.name
            
            val status = attendanceMap[student.id]
            if (status != null) {
                tvStatus.text = status
                when(status) {
                    "Present" -> tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_present))
                    "Absent" -> tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_absent))
                    "Leave" -> tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_leave))
                    else -> tvStatus.setTextColor(Color.GRAY)
                }
            } else {
                tvStatus.text = "Unmarked"
                tvStatus.setTextColor(Color.GRAY)
            }

            btnSendSms.setOnClickListener { onSendClick(student) }
            
            return view
        }
    }
}
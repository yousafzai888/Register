package com.example.register

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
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
import androidx.core.net.toUri
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.*

class PortalActivity : AppCompatActivity() {

    private lateinit var db: android.database.sqlite.SQLiteDatabase
    private lateinit var rvPortalStudents: RecyclerView
    private lateinit var chipGroupStatus: ChipGroup
    private val studentList = ArrayList<StudentModel>()
    private var filteredList = ArrayList<StudentModel>()
    private var classId: Int = -1
    private var className: String? = null
    private val smsPermissionCode = 101
    private val sent = "SMS_SENT"
    private lateinit var settingsManager: SettingsManager

    private var totalToProcess = 0
    private var sentCount = 0
    private var failedCount = 0
    private var isCancelled = false
    private var progressDialog: AlertDialog? = null
    private val handler = Handler(Looper.getMainLooper())

    private val smsStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == sent && !isCancelled) {
                if (resultCode == RESULT_OK) sentCount++ else failedCount++
                updateProgressDialog()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_portal)

        settingsManager = SettingsManager(this)
        classId = intent.getIntExtra("CLASS_ID", -1)
        className = intent.getStringExtra("CLASS_NAME")

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Portal: $className"

        db = DatabaseHelper(this).readableDatabase

        rvPortalStudents = findViewById(R.id.rvPortalStudents)
        chipGroupStatus = findViewById(R.id.chipGroupStatus)
        rvPortalStudents.layoutManager = LinearLayoutManager(this)

        setupBulkButtons()
        setupFilters()
        loadStudents()
    }

    private fun setupBulkButtons() {
        findViewById<Button>(R.id.btnBulkSmsAlert).setOnClickListener { 
            showBulkAlertPicker()
        }
        findViewById<Button>(R.id.btnBulkCustomMsg).setOnClickListener { 
            showBulkCustomPicker()
        }
    }

    private fun showBulkAlertPicker() {
        val options = arrayOf("Send via SMS", "Send via WhatsApp")
        AlertDialog.Builder(this)
            .setTitle("Send Attendance Alerts (Class)")
            .setItems(options) { _, which ->
                if (which == 0) startBulkAction("SMS_TEMPLATE")
                else startBulkAction("WA_TEMPLATE")
            }
            .show()
    }

    private fun showBulkCustomPicker() {
        val options = arrayOf("Send via SMS", "Send via WhatsApp")
        AlertDialog.Builder(this)
            .setTitle("Send Custom Broadcast")
            .setItems(options) { _, which ->
                promptCustomMessage(if (which == 0) "SMS" else "WA")
            }
            .show()
    }

    private fun setupFilters() {
        chipGroupStatus.setOnCheckedStateChangeListener { _, _ -> filterStudents() }
    }

    private fun loadStudents() {
        studentList.clear()
        val cursor: Cursor = db.rawQuery("SELECT * FROM students WHERE class_id = ? ORDER BY CAST(roll_no AS INTEGER) ASC", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            studentList.add(StudentModel(
                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("roll_no")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("father_name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("admission_no")) ?: "",
                cursor.getInt(cursor.getColumnIndexOrThrow("class_id")),
                null,
                cursor.getString(cursor.getColumnIndexOrThrow("contact_no"))
            ))
        }
        cursor.close()
        filterStudents()
    }

    private fun filterStudents() {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        filteredList.clear()
        val selectedChip = chipGroupStatus.checkedChipId
        
        for (student in studentList) {
            val status = getAttendanceStatus(student.id, date)
            when (selectedChip) {
                R.id.chipAbsent -> if (status == "Absent") filteredList.add(student)
                R.id.chipLeave -> if (status == "Leave") filteredList.add(student)
                else -> filteredList.add(student)
            }
        }
        rvPortalStudents.adapter = PortalAdapter(this, filteredList)
    }

    private fun startBulkAction(type: String, customMsg: String? = null) {
        if (type.startsWith("SMS") && !checkSmsPermission()) {
            requestSmsPermission()
            return
        }
        
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val targets = filteredList.filter { !it.contactNo.isNullOrBlank() }
        
        if (targets.isEmpty()) {
            Toast.makeText(this, "No recipients with valid numbers in current list.", Toast.LENGTH_SHORT).show()
            return
        }

        createProgressDialog(targets.size)
        
        if (type.startsWith("SMS")) {
            sendBulkSms(targets, date, customMsg)
        } else {
            sendBulkWhatsApp(targets, date, customMsg)
        }
    }

    private fun promptCustomMessage(method: String) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_custom_message, null)
        val et = dialogView.findViewById<TextInputEditText>(R.id.etMessage)
        et.hint = "Type custom message for class..."

        AlertDialog.Builder(this)
            .setTitle("Send Custom Broadcast ($method)")
            .setView(dialogView)
            .setPositiveButton("Send All") { _, _ ->
                val msg = et.text.toString().trim()
                if (msg.isNotEmpty()) startBulkAction("${method}_CUSTOM", msg)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sendBulkSms(targets: List<StudentModel>, date: String, customMsg: String?) {
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
        for (student in targets) {
            if (isCancelled) break
            val message = customMsg ?: settingsManager.formatSmsMessage(settingsManager.smsTemplate, student.name, getAttendanceStatus(student.id, date), settingsManager.schoolName, date)
            try {
                val parts = smsManager.divideMessage(message)
                val sentIntents = ArrayList<PendingIntent>()
                for (i in parts.indices) {
                    val pi = if (i == parts.size - 1) PendingIntent.getBroadcast(this, (student.id.toString() + "bulk").hashCode(), Intent(sent).putExtra("student_name", student.name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    else PendingIntent.getBroadcast(this, (student.id.toString() + i + "p").hashCode(), Intent("P"), PendingIntent.FLAG_IMMUTABLE)
                    sentIntents.add(pi)
                }
                smsManager.sendMultipartTextMessage(student.contactNo, null, parts, sentIntents, null)
            } catch (_: Exception) { failedCount++; updateProgressDialog() }
        }
    }

    private fun sendBulkWhatsApp(targets: List<StudentModel>, date: String, customMsg: String?) {
        var currentIndex = 0
        fun processNext() {
            if (isCancelled || currentIndex >= targets.size) return
            val student = targets[currentIndex]
            val message = customMsg ?: settingsManager.formatSmsMessage(settingsManager.smsTemplate, student.name, getAttendanceStatus(student.id, date), settingsManager.schoolName, date)
            sendIndividualWhatsApp(student, message)
            sentCount++; currentIndex++; updateProgressDialog()
            if (currentIndex < targets.size) handler.postDelayed({ processNext() }, 2000)
        }
        processNext()
    }

    private fun sendIndividualWhatsApp(student: StudentModel, message: String) {
        try {
            var num = student.contactNo!!.replace("+", "").replace(" ", "")
            if (num.startsWith("0")) num = "92" + num.substring(1) 
            else if (num.length == 10 && !num.startsWith("92")) num = "92$num"
            
            val intent = Intent(Intent.ACTION_VIEW, "https://api.whatsapp.com/send?phone=$num&text=${Uri.encode(message)}".toUri())
            intent.setPackage("com.whatsapp")
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, "https://api.whatsapp.com/send?phone=${student.contactNo}&text=${Uri.encode(message)}".toUri())
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "WhatsApp error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun sendIndividualSms(student: StudentModel, date: String) {
        if (student.contactNo.isNullOrBlank()) {
            Toast.makeText(this, "No contact number", Toast.LENGTH_SHORT).show()
            return
        }
        if (!checkSmsPermission()) {
            requestSmsPermission()
            return
        }
        val status = getAttendanceStatus(student.id, date)
        val message = settingsManager.formatSmsMessage(settingsManager.smsTemplate, student.name, status, settingsManager.schoolName, date)
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(student.contactNo, null, parts, null, null)
            Toast.makeText(this, "Alert Sent to ${student.name}", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) { Toast.makeText(this, "SMS Failed", Toast.LENGTH_SHORT).show() }
    }

    private fun createProgressDialog(total: Int) {
        val view = layoutInflater.inflate(R.layout.dialog_sms_progress, null)
        progressDialog = AlertDialog.Builder(this).setView(view).setCancelable(false).create()
        progressDialog?.show()
        view.findViewById<Button>(R.id.btnCancelProgress).setOnClickListener { isCancelled = true; progressDialog?.dismiss() }
        totalToProcess = total; sentCount = 0; failedCount = 0; isCancelled = false
        updateProgressDialog()
    }

    private fun updateProgressDialog() {
        if (progressDialog == null || isCancelled) return
        val processed = sentCount + failedCount
        progressDialog?.findViewById<TextView>(R.id.tvProcessed)?.text = getString(R.string.sms_progress_processed, totalToProcess, processed)
        progressDialog?.findViewById<TextView>(R.id.tvSent)?.text = getString(R.string.sms_progress_sent, sentCount)
        progressDialog?.findViewById<TextView>(R.id.tvFailed)?.text = getString(R.string.sms_progress_failed, failedCount)
        progressDialog?.findViewById<ProgressBar>(R.id.progressBarSms)?.apply { max = totalToProcess; progress = processed }
        if (processed >= totalToProcess) progressDialog?.findViewById<Button>(R.id.btnCloseProgress)?.apply { visibility = View.VISIBLE; setOnClickListener { progressDialog?.dismiss() } }
    }

    private fun getAttendanceStatus(studentId: Int, date: String): String {
        val cursor = db.rawQuery("SELECT status FROM attendance WHERE student_id = ? AND date = ?", arrayOf(studentId.toString(), date))
        val status = if (cursor.moveToFirst()) cursor.getString(0) else "Unmarked"; cursor.close(); return status
    }

    private fun checkSmsPermission() = ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    private fun requestSmsPermission() = ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.SEND_SMS), smsPermissionCode)

    inner class PortalAdapter(val context: Context, val items: List<StudentModel>) : RecyclerView.Adapter<PortalAdapter.ViewHolder>() {
        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val name: TextView = v.findViewById(R.id.tvStudentName); val roll: TextView = v.findViewById(R.id.tvRollNo)
            val btnCall: View = v.findViewById(R.id.btnCall); val btnSms: View = v.findViewById(R.id.btnCustomSms)
            val btnWaMsg: View = v.findViewById(R.id.btnCustomWhatsApp)
            val btnTempSms: View = v.findViewById(R.id.btnTemplateSms); val btnTempWa: View = v.findViewById(R.id.btnTemplateWhatsApp)
        }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = ViewHolder(LayoutInflater.from(context).inflate(R.layout.item_portal_student, p, false))
        override fun onBindViewHolder(h: ViewHolder, p: Int) {
            val s = items[p]; h.name.text = s.name; h.roll.text = context.getString(R.string.student_roll_no, s.rollNo)
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            
            h.btnCall.setOnClickListener { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:${s.contactNo}".toUri())) }
            h.btnSms.setOnClickListener { promptIndividualCustom(s, "SMS") }
            h.btnWaMsg.setOnClickListener { promptIndividualCustom(s, "WA") }
            h.btnTempSms.setOnClickListener { sendIndividualSms(s, date) }
            h.btnTempWa.setOnClickListener { sendIndividualWhatsApp(s, settingsManager.formatSmsMessage(settingsManager.smsTemplate, s.name, getAttendanceStatus(s.id, date), settingsManager.schoolName, date)) }
        }
        override fun getItemCount() = items.size
        
        private fun promptIndividualCustom(s: StudentModel, method: String) {
            val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_custom_message, null)
            val et = dialogView.findViewById<TextInputEditText>(R.id.etMessage)
            et.hint = "Message for ${s.name}..."

            AlertDialog.Builder(context)
                .setTitle("Send Message ($method)")
                .setView(dialogView)
                .setPositiveButton("Send") { _, _ ->
                    val msg = et.text.toString().trim()
                    if (msg.isNotEmpty()) { 
                        if (method == "SMS") sendCustomSms(s.contactNo, msg) 
                        else sendIndividualWhatsApp(s, msg) 
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        
        private fun sendCustomSms(num: String?, msg: String) {
            if (num.isNullOrBlank()) return
            try { 
                val sm = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
                sm.sendMultipartTextMessage(num, null, sm.divideMessage(msg), null, null)
                Toast.makeText(context, "SMS Sent", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) { Toast.makeText(context, "SMS Failed", Toast.LENGTH_SHORT).show() }
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(sent)
        ContextCompat.registerReceiver(this, smsStatusReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    override fun onPause() { super.onPause(); try { unregisterReceiver(smsStatusReceiver) } catch (_: Exception) {} }
}
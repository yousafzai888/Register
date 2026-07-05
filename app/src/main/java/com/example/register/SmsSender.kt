package com.example.register

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import android.widget.Toast

class SmsSender(private val context: Context) {

    /**
     * Send SMS to a single student
     * Returns: true if sent successfully, false otherwise
     */
    fun sendSms(phoneNumber: String, message: String): Boolean {
        if (phoneNumber.isBlank()) {
            showError("No phone number provided")
            return false
        }

        if (message.isBlank()) {
            showError("Message is empty")
            return false
        }

        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }

            val sentIntent = Intent("SMS_SENT")
            val sentPI = PendingIntent.getBroadcast(context, 0, sentIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

            smsManager.sendTextMessage(phoneNumber, null, message, sentPI, null)
            true
        } catch (e: Exception) {
            showError("SMS Error: ${e.message}")
            false
        }
    }

    /**
     * Send SMS to multiple students
     * Returns: Pair(successCount, failureCount)
     */
    fun sendBulkSms(
        students: List<StudentModel>,
        template: String,
        statusMap: Map<Int, String>,
        schoolName: String
    ): Pair<Int, Int> {
        var successCount = 0
        var failureCount = 0

        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        for (student in students) {
            if (student.contactNo.isNullOrBlank()) {
                failureCount++
                continue
            }

            val status = statusMap[student.id] ?: "Unmarked"
            if (status == "Unmarked") {
                failureCount++
                continue
            }

            val message = formatSmsMessage(template, student, status, schoolName)

            try {
                val sentIntent = Intent("SMS_SENT")
                val sentPI = PendingIntent.getBroadcast(
                    context, student.id, sentIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                smsManager.sendTextMessage(student.contactNo, null, message, sentPI, null)
                successCount++
            } catch (e: Exception) {
                failureCount++
            }
        }

        return Pair(successCount, failureCount)
    }

    /**
     * Format SMS message using template and student data
     */
    fun formatSmsMessage(
        template: String,
        student: StudentModel,
        status: String,
        schoolName: String
    ): String {
        return template
            .replace("{name}", student.name)
            .replace("{status}", status)
            .replace("{school}", schoolName)
            .replace("{rollno}", student.rollNo)
            .replace("{class}", student.className ?: "")
            .replace("{NAME}", student.name)
            .replace("{STATUS}", status)
            .replace("{SCHOOL}", schoolName)
            .replace("{ROLLNO}", student.rollNo)
            .replace("{CLASS}", student.className ?: "")
    }

    /**
     * Validate SMS template
     * Returns: error message if invalid, null if valid
     */
    fun validateTemplate(template: String): String? {
        return when {
            template.isBlank() -> "Template cannot be empty"
            template.length < 10 -> "Template too short (min 10 characters)"
            template.length > 500 -> "Template too long (max 500 characters)"
            !template.contains("{") -> "Template should include variables like {name}, {status}, {school}"
            else -> null
        }
    }

    /**
     * Get help text showing available template variables
     */
    fun getTemplateHelpText(): String {
        return """
            Available template variables:
            {name} - Student name
            {status} - Attendance status (Present/Absent/Leave/Struck Off)
            {school} - School name
            {rollno} - Student roll number
            {class} - Class name
            
            Example:
            "Dear Parent, your child {name} has been marked {status} at {school} today."
        """.trimIndent()
    }

    private fun showError(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
package com.example.register

import android.content.Context
import android.content.SharedPreferences

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "app_settings"
        
        // Keys for School Information
        private const val KEY_SCHOOL_NAME = "school_name"
        private const val KEY_TEACHER_NAME = "teacher_name"
        private const val KEY_CONTACT_NUMBER = "contact_number"
        
        // Keys for Attendance Settings
        private const val KEY_FINE_PER_ABSENTEE = "fine_per_absentee"
        private const val KEY_SKIP_SUNDAY = "skip_sunday"
        private const val KEY_SKIP_SATURDAY = "skip_saturday"
        private const val KEY_NOTIFICATION_HOUR = "notification_hour"
        private const val KEY_NOTIFICATION_MINUTE = "notification_minute"
        private const val KEY_CONSECUTIVE_ABSENT_THRESHOLD = "consecutive_absent_threshold"
        private const val KEY_CLASS_REMINDERS = "class_reminders"
        
        // Keys for SMS Settings
        private const val KEY_SMS_TEMPLATE = "sms_template"
        private const val KEY_SEND_SMS_DEFAULT = "send_sms_default"
        
        // Keys for Appearance
        private const val KEY_THEME_COLOR = "theme_color"

        // Keys for Security
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"

        // Default values
        private const val DEFAULT_FINE_PER_ABSENTEE = 0
        private const val DEFAULT_NOTIFICATION_HOUR = 14
        private const val DEFAULT_NOTIFICATION_MINUTE = 0
        private const val DEFAULT_CONSECUTIVE_ABSENT_THRESHOLD = 3
        private const val DEFAULT_SMS_TEMPLATE = "Dear Parent, your child {name} has been marked {status} at {school} on {date}"
        private const val DEFAULT_SKIP_SUNDAY = true
        private const val DEFAULT_SKIP_SATURDAY = false
        private const val DEFAULT_SEND_SMS = false
        private const val DEFAULT_THEME_COLOR = "blue"
        private const val DEFAULT_BIOMETRIC_ENABLED = false
        private const val DEFAULT_CLASS_REMINDERS = false
    }

    // ========== SCHOOL INFORMATION ==========

    var schoolName: String
        get() = prefs.getString(KEY_SCHOOL_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SCHOOL_NAME, value).apply()

    var teacherName: String
        get() = prefs.getString(KEY_TEACHER_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TEACHER_NAME, value).apply()

    var contactNumber: String
        get() = prefs.getString(KEY_CONTACT_NUMBER, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CONTACT_NUMBER, value).apply()

    // ========== ATTENDANCE SETTINGS ==========

    var finePerAbsentee: Int
        get() = prefs.getInt(KEY_FINE_PER_ABSENTEE, DEFAULT_FINE_PER_ABSENTEE)
        set(value) = prefs.edit().putInt(KEY_FINE_PER_ABSENTEE, value).apply()

    var skipSunday: Boolean
        get() = prefs.getBoolean(KEY_SKIP_SUNDAY, DEFAULT_SKIP_SUNDAY)
        set(value) = prefs.edit().putBoolean(KEY_SKIP_SUNDAY, value).apply()

    var skipSaturday: Boolean
        get() = prefs.getBoolean(KEY_SKIP_SATURDAY, DEFAULT_SKIP_SATURDAY)
        set(value) = prefs.edit().putBoolean(KEY_SKIP_SATURDAY, value).apply()

    var notificationHour: Int
        get() = prefs.getInt(KEY_NOTIFICATION_HOUR, DEFAULT_NOTIFICATION_HOUR)
        set(value) = prefs.edit().putInt(KEY_NOTIFICATION_HOUR, value).apply()

    var notificationMinute: Int
        get() = prefs.getInt(KEY_NOTIFICATION_MINUTE, DEFAULT_NOTIFICATION_MINUTE)
        set(value) = prefs.edit().putInt(KEY_NOTIFICATION_MINUTE, value).apply()

    var consecutiveAbsentThreshold: Int
        get() = prefs.getInt(KEY_CONSECUTIVE_ABSENT_THRESHOLD, DEFAULT_CONSECUTIVE_ABSENT_THRESHOLD)
        set(value) = prefs.edit().putInt(KEY_CONSECUTIVE_ABSENT_THRESHOLD, value).apply()

    var classReminders: Boolean
        get() = prefs.getBoolean(KEY_CLASS_REMINDERS, DEFAULT_CLASS_REMINDERS)
        set(value) = prefs.edit().putBoolean(KEY_CLASS_REMINDERS, value).apply()

    fun getNotificationTime(): String {
        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, notificationHour)
            set(java.util.Calendar.MINUTE, notificationMinute)
        }
        return java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(calendar.time)
    }

    // ========== SMS SETTINGS ==========

    var smsTemplate: String
        get() = prefs.getString(KEY_SMS_TEMPLATE, DEFAULT_SMS_TEMPLATE) ?: DEFAULT_SMS_TEMPLATE
        set(value) = prefs.edit().putString(KEY_SMS_TEMPLATE, value).apply()

    var sendSmsDefault: Boolean
        get() = prefs.getBoolean(KEY_SEND_SMS_DEFAULT, DEFAULT_SEND_SMS)
        set(value) = prefs.edit().putBoolean(KEY_SEND_SMS_DEFAULT, value).apply()

    fun formatSmsMessage(template: String, studentName: String, status: String, schoolName: String, date: String): String {
        // Translation logic for Status
        val statusUrdu = when (status) {
            "Present" -> "حاضر"
            "Absent" -> "غیر حاضر"
            "Leave" -> "چھٹی پر"
            "Struck Off" -> "خارج"
            else -> status
        }

        return template
            // English Placeholders
            .replace("{name}", studentName)
            .replace("{status}", status)
            .replace("{school}", schoolName)
            .replace("{date}", date)
            .replace("{NAME}", studentName)
            .replace("{STATUS}", status)
            .replace("{SCHOOL}", schoolName)
            .replace("{DATE}", date)
            // Urdu Placeholders
            .replace("{نام}", studentName)
            .replace("{صورتحال}", statusUrdu)
            .replace("{حاضری}", statusUrdu)
            .replace("{اسکول}", schoolName)
            .replace("{تاریخ}", date)
    }

    var themeColor: String
        get() = prefs.getString(KEY_THEME_COLOR, DEFAULT_THEME_COLOR) ?: DEFAULT_THEME_COLOR
        set(value) = prefs.edit().putString(KEY_THEME_COLOR, value).apply()

    // ========== SECURITY ==========

    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, DEFAULT_BIOMETRIC_ENABLED)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, value).apply()

    // ========== UTILITY FUNCTIONS ==========

    fun isSetupComplete(): Boolean {
        return schoolName.isNotEmpty() && teacherName.isNotEmpty()
    }

    fun reset() {
        prefs.edit().clear().apply()
    }

    fun exportSettings(): Map<String, Any> {
        return mapOf(
            "schoolName" to schoolName,
            "teacherName" to teacherName,
            "contactNumber" to contactNumber,
            "finePerAbsentee" to finePerAbsentee,
            "skipSunday" to skipSunday,
            "skipSaturday" to skipSaturday,
            "notificationTime" to getNotificationTime(),
            "consecutiveAbsentThreshold" to consecutiveAbsentThreshold,
            "smsTemplate" to smsTemplate,
            "sendSmsDefault" to sendSmsDefault,
            "themeColor" to themeColor,
            "biometricEnabled" to biometricEnabled
        )
    }
}
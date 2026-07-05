package com.example.register.util.validator

import android.util.Patterns
import com.example.register.util.AppResult
import com.example.register.util.errorhandler.ValidationException
import java.util.regex.Pattern

/**
 * Utility for input validation and data sanitization.
 */
object ValidationUtils {

    private val ROLL_NUMBER_PATTERN = Pattern.compile("^\\d{1,5}$")
    private val NAME_PATTERN = Pattern.compile("^[a-zA-Z\\s]{2,100}$")
    private val PHONE_PATTERN = Pattern.compile("^\\+?\\d{7,15}$")
    private val ATTENDANCE_STATUSES = listOf("Present", "Absent", "Leave", "Struck Off")

    fun validateStudentInput(rollNo: String, name: String, contact: String): AppResult<Unit> {
        return when {
            !ROLL_NUMBER_PATTERN.matcher(rollNo).matches() -> 
                AppResult.Error(ValidationException("Roll number must be 1-5 digits"))
            name.isNotEmpty() && !NAME_PATTERN.matcher(name).matches() -> 
                AppResult.Error(ValidationException("Name must be 2-100 characters (letters and spaces only)"))
            contact.isNotEmpty() && !PHONE_PATTERN.matcher(contact).matches() ->
                AppResult.Error(ValidationException("Contact number must be 7-15 digits"))
            else -> AppResult.Success(Unit)
        }
    }

    fun sanitizeInput(input: String): String {
        return input.trim()
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "''") 
            .replace(";", "")    
    }
}

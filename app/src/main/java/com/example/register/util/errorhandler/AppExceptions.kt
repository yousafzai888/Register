package com.example.register.util.errorhandler

/**
 * Base class for all application-specific exceptions.
 */
sealed class AppException(message: String, cause: Throwable? = null) : Exception(message, cause)

class ValidationException(message: String) : AppException(message)
class DatabaseException(message: String, cause: Throwable? = null) : AppException(message, cause)
class NetworkException(message: String, cause: Throwable? = null) : AppException(message, cause)
class PermissionException(message: String) : AppException(message)

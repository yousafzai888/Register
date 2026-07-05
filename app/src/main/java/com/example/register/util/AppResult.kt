package com.example.register.util

/**
 * A generic class that holds a value with its loading status.
 * @param <T>
 */
sealed class AppResult<out T> {

    data class Success<out T>(val data: T) : AppResult<T>()
    data class Error(val exception: Throwable, val message: String? = exception.message) : AppResult<Nothing>()
    object Loading : AppResult<Nothing>()

    override fun toString(): String {
        return when (this) {
            is Success<*> -> "Success[data=$data]"
            is Error -> "Error[exception=$exception, message=$message]"
            Loading -> "Loading"
        }
    }
}

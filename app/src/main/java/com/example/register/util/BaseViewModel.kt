package com.example.register.util

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.example.register.util.errorhandler.AppException
import com.example.register.util.errorhandler.DatabaseException

/**
 * Base ViewModel that provides common functionality for error handling and loading states.
 */
open class BaseViewModel : ViewModel() {

    protected val _errorState = MutableLiveData<AppException?>()
    val errorState: LiveData<AppException?> = _errorState

    protected val _loadingState = MutableLiveData<Boolean>(false)
    val loadingState: LiveData<Boolean> = _loadingState

    /**
     * Exception handler for coroutines to catch unexpected errors and update errorState.
     */
    protected val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        _loadingState.postValue(false)
        val appException = if (throwable is AppException) {
            throwable
        } else {
            DatabaseException("An unexpected error occurred", throwable)
        }
        _errorState.postValue(appException)
    }

    /**
     * Resets the error state.
     */
    fun clearError() {
        _errorState.value = null
    }

    /**
     * Helper to launch coroutines with common error handling.
     */
    protected fun launchWithHandler(block: suspend CoroutineScope.() -> Unit) {
        _loadingState.value = true
        viewModelScope.launch(exceptionHandler) {
            block()
            _loadingState.postValue(false)
        }
    }
}

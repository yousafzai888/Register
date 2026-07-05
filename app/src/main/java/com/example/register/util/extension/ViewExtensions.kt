package com.example.register.util.extension

import android.view.View
import com.google.android.material.snackbar.Snackbar

/**
 * Shows a snackbar with a message.
 */
fun View.showSnackbar(message: String, length: Int = Snackbar.LENGTH_LONG) {
    Snackbar.make(this, message, length).show()
}

/**
 * Sets visibility to GONE.
 */
fun View.gone() {
    visibility = View.GONE
}

/**
 * Sets visibility to VISIBLE.
 */
fun View.visible() {
    visibility = View.VISIBLE
}

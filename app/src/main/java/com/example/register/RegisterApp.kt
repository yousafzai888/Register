package com.example.register

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class RegisterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }
}

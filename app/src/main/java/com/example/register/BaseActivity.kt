package com.example.register

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import androidx.appcompat.app.AppCompatActivity

abstract class BaseActivity : AppCompatActivity() {

    companion object {
        var isAppUnlocked = false
        var lastUnlockTime = 0L
        private var runningActivities = 0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val settingsManager = SettingsManager(this)
        val theme = when (settingsManager.themeColor.lowercase()) {
            "green" -> R.style.Theme_Register_Green
            "purple" -> R.style.Theme_Register_Purple
            "red" -> R.style.Theme_Register_Red
            "orange" -> R.style.Theme_Register_Orange
            "teal" -> R.style.Theme_Register_Teal
            else -> R.style.Theme_Register
        }
        setTheme(theme)
        super.onCreate(savedInstanceState)
    }

    override fun onStart() {
        super.onStart()
        runningActivities++
        val settingsManager = SettingsManager(this)
        val now = System.currentTimeMillis()
        val sessionExpired = now - lastUnlockTime > 30000

        if (settingsManager.biometricEnabled && (!isAppUnlocked || sessionExpired)) {
            isAppUnlocked = false
            val intent = Intent(this, LockActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.putExtra("IS_RE_LOCK", true)
            startActivity(intent)
        }
    }

    override fun onStop() {
        super.onStop()
        runningActivities--
        val settingsManager = SettingsManager(this)
        if (settingsManager.biometricEnabled) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive || (runningActivities == 0 && !isChangingConfigurations)) {
                // Relock on screen off or when actually leaving the app
                isAppUnlocked = false
            }
        }
    }
}

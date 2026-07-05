package com.example.register

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class SetupActivity : AppCompatActivity() {

    private lateinit var settingsManager: SettingsManager

    private val restoreBackupLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                if (BackupRestoreManager(this).restoreData(uri)) {
                    showRestartDialog()
                } else {
                    Toast.makeText(this, "Restore failed!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showRestartDialog() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Restore Successful")
            .setMessage("Data restored successfully. The app needs to restart to apply changes.")
            .setPositiveButton("Restart") { _, _ ->
                val intent = Intent(this, SplashActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(intent)
                Runtime.getRuntime().exit(0)
            }
            .setCancelable(false)
            .show()
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        if (!allGranted) {
            Toast.makeText(this, "Permissions are required for the app to function correctly.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        settingsManager = SettingsManager(this)
        
        checkAndRequestPermissions()

        val etSchoolName = findViewById<EditText>(R.id.etSchoolName)
        val etTeacherName = findViewById<EditText>(R.id.etTeacherName)
        val btnSave = findViewById<Button>(R.id.btnSaveSetup)
        val btnRestore = findViewById<Button>(R.id.btnRestoreSetup)

        btnSave.setOnClickListener {
            val school = etSchoolName.text.toString().trim()
            val teacher = etTeacherName.text.toString().trim()

            if (school.isNotEmpty() && teacher.isNotEmpty()) {
                settingsManager.schoolName = school
                settingsManager.teacherName = teacher

                // After setup, guide to add a class
                val intent = Intent(this, AddClassActivity::class.java)
                intent.putExtra("FIRST_TIME_SETUP", true)
                startActivity(intent)
                finish()
            } else {
                Toast.makeText(this, "Please provide both Teacher and School names", Toast.LENGTH_SHORT).show()
            }
        }

        btnRestore.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
            }
            restoreBackupLauncher.launch(intent)
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissions.add(Manifest.permission.CALL_PHONE)
        permissions.add(Manifest.permission.SEND_SMS)

        val toRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (toRequest.isNotEmpty()) {
            requestPermissionLauncher.launch(toRequest.toTypedArray())
        }
    }
}

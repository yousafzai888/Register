package com.example.register

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        val etFineAmount = findViewById<TextInputEditText>(R.id.etFineAmount)
        val etSchoolName = findViewById<TextInputEditText>(R.id.etSchoolName)
        val btnSave = findViewById<Button>(R.id.btnSaveSettings)

        val prefs = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        
        // Load current values
        etSchoolName.setText(prefs.getString("school_name", ""))
        etFineAmount.setText(prefs.getInt("fine_per_absentee", 0).toString())

        btnSave.setOnClickListener {
            val schoolName = etSchoolName.text.toString().trim()
            val fineAmount = etFineAmount.text.toString().toIntOrNull() ?: 0

            // Save to SharedPreferences
            prefs.edit().apply {
                putString("school_name", schoolName)
                putInt("fine_per_absentee", fineAmount)
                apply()
            }

            Toast.makeText(this, "Settings Saved Successfully", Toast.LENGTH_SHORT).show()
            finish() // Go back one level
        }
    }
}
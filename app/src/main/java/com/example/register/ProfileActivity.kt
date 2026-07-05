package com.example.register

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText

class ProfileActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        val etTeacherName = findViewById<TextInputEditText>(R.id.etTeacherName)
        val etSchoolName = findViewById<TextInputEditText>(R.id.etSchoolName)
        val etSchoolAddress = findViewById<TextInputEditText>(R.id.etSchoolAddress)
        val btnSave = findViewById<Button>(R.id.btnSaveProfile)

        val prefs = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        etTeacherName.setText(prefs.getString("teacher_name", ""))
        etSchoolName.setText(prefs.getString("school_name", ""))
        etSchoolAddress.setText(prefs.getString("school_address", ""))

        btnSave.setOnClickListener {
            val name = etTeacherName.text.toString().trim()
            val school = etSchoolName.text.toString().trim()
            val address = etSchoolAddress.text.toString().trim()

            prefs.edit()
                .putString("teacher_name", name)
                .putString("school_name", school)
                .putString("school_address", address)
                .apply()

            Toast.makeText(this, "Profile Saved", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
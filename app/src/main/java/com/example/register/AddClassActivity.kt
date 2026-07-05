package com.example.register

import android.content.ContentValues
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class AddClassActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_class)

        val etClassName = findViewById<EditText>(R.id.etClassName)
        val btnAddClass = findViewById<Button>(R.id.btnAddClass)

        val db = DatabaseHelper(this).writableDatabase

        btnAddClass.setOnClickListener {
            val className = etClassName.text.toString().trim()

            if (className.isEmpty()) {
                Toast.makeText(this, "Enter class name", Toast.LENGTH_SHORT).show()
            } else {
                val values = ContentValues().apply {
                    put("class_name", className)
                }
                
                val newRowId = db.insert("classes", null, values)
                
                if (newRowId != -1L) {
                    Toast.makeText(this, "Class Added: $className", Toast.LENGTH_SHORT).show()
                    
                    // Navigate to the attendance screen for this specific class using the new ID
                    val intent = Intent(this, AttendanceActivity::class.java)
                    intent.putExtra("CLASS_ID", newRowId.toInt())
                    intent.putExtra("CLASS_NAME", className)
                    startActivity(intent)
                    finish()
                } else {
                    Toast.makeText(this, "Error adding class", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

package com.example.register

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView

class DiaryActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_diary)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        findViewById<MaterialCardView>(R.id.cardTodo).setOnClickListener {
            startActivity(Intent(this, TodoActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.cardNotes).setOnClickListener {
            startActivity(Intent(this, NotesActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.cardTimetable).setOnClickListener {
            startActivity(Intent(this, TimetableActivity::class.java))
        }
    }
}

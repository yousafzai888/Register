package com.example.register

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import androidx.appcompat.app.AppCompatActivity

class ResultClassSelectionActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private val classesList = ArrayList<Pair<Int, String>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_result_class_selection)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        dbHelper = DatabaseHelper(this)
        val listView = findViewById<ListView>(R.id.lvClasses)

        loadClasses()

        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, classesList.map { it.second })
        listView.adapter = adapter

        listView.setOnItemClickListener { _, _, position, _ ->
            val selectedClass = classesList[position]
            val intent = Intent(this, MakeResultActivity::class.java)
            intent.putExtra("CLASS_ID", selectedClass.first)
            intent.putExtra("CLASS_NAME", selectedClass.second)
            startActivity(intent)
        }
    }

    private fun loadClasses() {
        classesList.clear()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM classes", null)
        while (cursor.moveToNext()) {
            val id = cursor.getInt(cursor.getColumnIndexOrThrow("id"))
            val name = cursor.getString(cursor.getColumnIndexOrThrow("class_name"))
            classesList.add(Pair(id, name))
        }
        cursor.close()
    }
}
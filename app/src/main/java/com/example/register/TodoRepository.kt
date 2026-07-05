package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.text.SimpleDateFormat
import java.util.*

class TodoRepository(private val db: SQLiteDatabase) {

    fun getAllTodos(): List<TodoModel> {
        val todoList = mutableListOf<TodoModel>()
        val cursor = db.rawQuery("SELECT * FROM todos ORDER BY is_completed ASC, id DESC", null)

        while (cursor.moveToNext()) {
            todoList.add(
                TodoModel(
                    cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    cursor.getString(cursor.getColumnIndexOrThrow("task")),
                    cursor.getString(cursor.getColumnIndexOrThrow("date")),
                    cursor.getInt(cursor.getColumnIndexOrThrow("is_completed")) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow("reminder_enabled")) == 1,
                    if (cursor.isNull(cursor.getColumnIndexOrThrow("reminder_time"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("reminder_time"))
                )
            )
        }
        cursor.close()
        return todoList
    }

    fun addTodo(task: String, reminderEnabled: Boolean, reminderTime: Long?): Long {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val values = ContentValues().apply {
            put("task", task)
            put("date", sdf.format(Date()))
            put("is_completed", 0)
            put("reminder_enabled", if (reminderEnabled) 1 else 0)
            put("reminder_time", reminderTime)
        }
        return db.insert("todos", null, values)
    }

    fun updateTodoStatus(todoId: Int, isCompleted: Boolean) {
        val values = ContentValues().apply {
            put("is_completed", if (isCompleted) 1 else 0)
        }
        db.update("todos", values, "id = ?", arrayOf(todoId.toString()))
    }

    fun deleteTodo(todoId: Int) {
        db.delete("todos", "id = ?", arrayOf(todoId.toString()))
    }

    fun getIncompleteTodosForDate(date: String): List<TodoModel> {
        val list = mutableListOf<TodoModel>()
        val cursor = db.rawQuery("SELECT * FROM todos WHERE date = ? AND is_completed = 0 AND reminder_enabled = 1", arrayOf(date))
        while (cursor.moveToNext()) {
            list.add(
                TodoModel(
                    cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                    cursor.getString(cursor.getColumnIndexOrThrow("task")),
                    cursor.getString(cursor.getColumnIndexOrThrow("date")),
                    cursor.getInt(cursor.getColumnIndexOrThrow("is_completed")) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow("reminder_enabled")) == 1,
                    if (cursor.isNull(cursor.getColumnIndexOrThrow("reminder_time"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("reminder_time"))
                )
            )
        }
        cursor.close()
        return list
    }
}

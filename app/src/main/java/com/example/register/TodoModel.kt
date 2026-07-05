package com.example.register

data class TodoModel(
    val id: Int,
    val task: String,
    val date: String,
    var isCompleted: Boolean,
    var reminderEnabled: Boolean,
    var reminderTime: Long?
)

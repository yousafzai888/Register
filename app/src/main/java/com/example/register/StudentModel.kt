package com.example.register

data class StudentModel(
    val id: Int,
    var rollNo: String,
    var name: String,
    var fatherName: String,
    var admissionNo: String,
    val classId: Int,
    val className: String? = null,
    var contactNo: String? = null,
    var status: String? = null,
    var editCount: Int = 0
)
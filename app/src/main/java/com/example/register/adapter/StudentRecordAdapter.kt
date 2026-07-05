package com.example.register.adapter

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.ContextCompat
import com.example.register.R
import com.example.register.StudentModel
import com.example.register.databinding.ItemStudentRecordBinding

class StudentRecordAdapter(
    private val onEditClick: (StudentModel) -> Unit,
    private val onDeleteClick: (StudentModel) -> Unit,
    private val onItemClick: (StudentModel) -> Unit,
    private val onViewAbsentsClick: (StudentModel) -> Unit,
    private val getAttendanceStats: (Int) -> Pair<Int, Int> // studentId -> (present, total)
) : ListAdapter<StudentModel, StudentRecordAdapter.RecordViewHolder>(StudentDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecordViewHolder {
        val binding = ItemStudentRecordBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return RecordViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RecordViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class RecordViewHolder(private val binding: ItemStudentRecordBinding) : RecyclerView.ViewHolder(binding.root) {
        
        fun bind(student: StudentModel) {
            binding.tvName.text = student.name
            binding.tvRollNo.text = "Roll: ${student.rollNo}"
            binding.tvFatherName.text = "Father: ${student.fatherName}"
            binding.tvAdmissionNo.text = "Adm No: ${student.admissionNo}"

            // Attendance Stats
            val (present, total) = getAttendanceStats(student.id)
            val percentage = if (total > 0) (present * 100) / total else 100
            binding.tvAttendancePercent.text = "$percentage%"
            
            val colorRes = when {
                percentage >= 80 -> R.color.status_present
                percentage >= 60 -> R.color.warning_orange
                else -> R.color.status_absent
            }
            binding.attendanceBar.setBackgroundColor(ContextCompat.getColor(binding.root.context, colorRes))
            
            val params = binding.attendanceBar.layoutParams as LinearLayout.LayoutParams
            params.weight = percentage.toFloat() / 100f
            binding.attendanceBar.layoutParams = params

            // Clicks
            binding.root.setOnClickListener { onItemClick(student) }
            binding.btnEdit.setOnClickListener { onEditClick(student) }
            binding.btnViewAbsents.setOnClickListener { onViewAbsentsClick(student) }
            binding.btnDelete.setOnClickListener { onDeleteClick(student) }
            
            // Accessibility
            binding.root.contentDescription = "Student ${student.name}, Attendance ${percentage} percent"
        }
    }

    class StudentDiffCallback : DiffUtil.ItemCallback<StudentModel>() {
        override fun areItemsTheSame(oldItem: StudentModel, newItem: StudentModel) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: StudentModel, newItem: StudentModel) = oldItem == newItem
    }
}

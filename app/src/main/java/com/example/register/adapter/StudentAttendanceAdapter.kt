package com.example.register.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.register.R
import com.example.register.StudentModel
import com.example.register.databinding.ItemStudentAttendanceBinding
import java.util.*

class StudentAttendanceAdapter(
    private val onStatusChanged: (StudentModel, String) -> Unit,
    private val onLongClick: (StudentModel) -> Unit,
    private val onEditClick: (StudentModel) -> Unit,
    private val onDeleteClick: (StudentModel) -> Unit
) : ListAdapter<StudentModel, StudentAttendanceAdapter.AttendanceViewHolder>(StudentDiffCallback()) {

    private var originalList = listOf<StudentModel>()
    private val selectedIds = mutableSetOf<Int>()
    private var isSelectionMode = false

    fun setStudents(list: List<StudentModel>) {
        originalList = list
        submitList(list)
    }

    fun filter(query: String) {
        val filteredList = if (query.isEmpty()) {
            originalList
        } else {
            originalList.filter { 
                it.name.contains(query, ignoreCase = true) || it.rollNo.contains(query) 
            }
        }
        submitList(filteredList)
    }

    fun sort(criteria: String) {
        val sortedList = when (criteria) {
            "Name" -> originalList.sortedBy { it.name }
            "Roll No" -> originalList.sortedBy { it.rollNo.toIntOrNull() ?: 0 }
            "Status" -> originalList.sortedBy { it.status }
            else -> originalList
        }
        submitList(sortedList)
    }

    fun toggleSelection(studentId: Int) {
        if (selectedIds.contains(studentId)) {
            selectedIds.remove(studentId)
        } else {
            selectedIds.add(studentId)
        }
        isSelectionMode = selectedIds.isNotEmpty()
        notifyDataSetChanged()
    }

    fun clearSelection() {
        selectedIds.clear()
        isSelectionMode = false
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AttendanceViewHolder {
        val binding = ItemStudentAttendanceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AttendanceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AttendanceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class AttendanceViewHolder(private val binding: ItemStudentAttendanceBinding) : RecyclerView.ViewHolder(binding.root) {
        
        fun bind(student: StudentModel) {
            binding.tvRoll.text = student.rollNo
            binding.tvName.text = student.name
            binding.tvFatherName.text = "Father: ${student.fatherName}"
            binding.tvLastAttendance.text = if (student.status != null) "Current: ${student.status}" else "Not marked"

            // Accessibility (Section 9)
            binding.studentCard.contentDescription = "Student ${student.name}, Roll number ${student.rollNo}. Status: ${student.status ?: "Unmarked"}"
            binding.btnEdit.contentDescription = "Edit record for ${student.name}"
            binding.btnDelete.contentDescription = "Delete record for ${student.name}"

            // Setup Status Dropdown
            val statuses = listOf("Present", "Absent", "Leave", "Struck Off")
            val adapter = ArrayAdapter(itemView.context, android.R.layout.simple_dropdown_item_1line, statuses)
            binding.statusAutoComplete.setAdapter(adapter)
            binding.statusAutoComplete.setText(student.status ?: "", false)
            binding.statusAutoComplete.contentDescription = "Select status for ${student.name}"

            // Lock editing if edited twice (Section 11 requirement)
            if (student.editCount >= 2) {
                binding.statusAutoComplete.isEnabled = false
                binding.statusAutoComplete.alpha = 0.5f
                binding.statusAutoComplete.setOnItemClickListener(null)
                binding.tvLastAttendance.text = "Locked (${student.status})"
            } else {
                binding.statusAutoComplete.isEnabled = true
                binding.statusAutoComplete.alpha = 1.0f
                binding.statusAutoComplete.setOnItemClickListener { _, _, position, _ ->
                    val selectedStatus = statuses[position]
                    updateStatusUI(selectedStatus)
                    onStatusChanged(student, selectedStatus)
                }
            }

            updateStatusUI(student.status)

            // Selection and Clicks
            binding.studentCard.isChecked = selectedIds.contains(student.id)
            binding.studentCard.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(student.id)
                }
            }

            binding.studentCard.setOnLongClickListener {
                if (!isSelectionMode) {
                    toggleSelection(student.id)
                }
                onLongClick(student)
                true
            }

            binding.btnEdit.setOnClickListener { onEditClick(student) }
            binding.btnDelete.setOnClickListener { onDeleteClick(student) }
            
            // Show action buttons if long-pressed or in a certain state (optional)
            // For now, we'll keep them hidden unless needed, or the user can toggle them.
            // Let's show them on a specific toggle or just rely on long-press menu.
        }

        private fun updateStatusUI(status: String?) {
            val colorRes = when (status) {
                "Present" -> R.color.status_present
                "Absent" -> R.color.status_absent
                "Leave" -> R.color.status_leave
                "Struck Off" -> R.color.error_red
                else -> R.color.status_unmarked
            }
            binding.statusIndicator.setBackgroundColor(ContextCompat.getColor(itemView.context, colorRes))
        }
    }

    class StudentDiffCallback : DiffUtil.ItemCallback<StudentModel>() {
        override fun areItemsTheSame(oldItem: StudentModel, newItem: StudentModel): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: StudentModel, newItem: StudentModel): Boolean {
            return oldItem == newItem
        }
    }
}

package com.example.register

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment

class SettingsFragment : Fragment() {

    private lateinit var settingsManager: SettingsManager
    private lateinit var tvSchool: TextView
    private lateinit var tvTeacher: TextView
    private lateinit var tvFine: TextView
    private lateinit var tvTime: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        settingsManager = SettingsManager(requireContext())
        
        tvSchool = view.findViewById(R.id.tvSchoolName)
        tvTeacher = view.findViewById(R.id.tvTeacherName)
        tvFine = view.findViewById(R.id.tvFinePerAbsentee)
        tvTime = view.findViewById(R.id.tvNotificationTime)

        view.findViewById<Button>(R.id.btnAllSettings).setOnClickListener {
            startActivity(Intent(requireContext(), UnifiedSettingsActivity::class.java))
        }

        view.findViewById<Button>(R.id.btnAbout).setOnClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }

        updateDisplay()
    }

    private fun updateDisplay() {
        tvSchool.text = "School: ${settingsManager.schoolName.ifEmpty { "Not Set" }}"
        tvTeacher.text = "Teacher: ${settingsManager.teacherName.ifEmpty { "Not Set" }}"
        tvFine.text = "Fine per Absent: ${settingsManager.finePerAbsentee} Rs"
        tvTime.text = "Reminder Time: ${settingsManager.getNotificationTime()}"
    }

    override fun onResume() {
        super.onResume()
        updateDisplay()
    }
}
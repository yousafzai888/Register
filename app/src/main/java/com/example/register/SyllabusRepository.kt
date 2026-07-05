package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.util.Calendar

class SyllabusRepository(private val db: SQLiteDatabase) {

    fun getSubjects(classId: Int): Set<String> {
        val subjects = mutableSetOf<String>()
        val cursor = db.rawQuery("SELECT DISTINCT subject FROM syllabus_units WHERE class_id = ?", arrayOf(classId.toString()))
        while (cursor.moveToNext()) {
            subjects.add(cursor.getString(0))
        }
        cursor.close()
        return subjects
    }

    fun getSyllabusData(classId: Int, subject: String): SyllabusData {
        val unitList = mutableListOf<UnitModel>()
        val pendingDelayedTopics = mutableListOf<TopicModel>()
        var totalTopics = 0
        var totalCompleted = 0

        val unitCursor = db.rawQuery("SELECT * FROM syllabus_units WHERE class_id = ? AND subject = ?", arrayOf(classId.toString(), subject))

        while (unitCursor.moveToNext()) {
            val unitId = unitCursor.getInt(unitCursor.getColumnIndexOrThrow("id"))
            val unitName = unitCursor.getString(unitCursor.getColumnIndexOrThrow("name"))
            
            val topics = mutableListOf<TopicModel>()
            val topicCursor = db.rawQuery("SELECT * FROM syllabus_topics WHERE unit_id = ?", arrayOf(unitId.toString()))
            
            var unitCompleted = 0
            while (topicCursor.moveToNext()) {
                val topic = TopicModel(
                    topicCursor.getInt(topicCursor.getColumnIndexOrThrow("id")),
                    unitId,
                    topicCursor.getString(topicCursor.getColumnIndexOrThrow("name")),
                    topicCursor.getLong(topicCursor.getColumnIndexOrThrow("planned_date")),
                    if (topicCursor.isNull(topicCursor.getColumnIndexOrThrow("actual_date"))) null else topicCursor.getLong(topicCursor.getColumnIndexOrThrow("actual_date")),
                    topicCursor.getString(topicCursor.getColumnIndexOrThrow("status")),
                    topicCursor.getInt(topicCursor.getColumnIndexOrThrow("planned_duration")),
                    topicCursor.getInt(topicCursor.getColumnIndexOrThrow("actual_duration")),
                    topicCursor.getString(topicCursor.getColumnIndexOrThrow("notes"))
                )
                
                val today = Calendar.getInstance().timeInMillis
                if (topic.status != "Completed" && topic.plannedDate < today) {
                    topic.status = "Delayed"
                }

                totalTopics++
                if (topic.status == "Completed") {
                    totalCompleted++
                    unitCompleted++
                } else {
                    pendingDelayedTopics.add(topic)
                }

                topics.add(topic)
            }
            topicCursor.close()
            unitList.add(UnitModel(unitId, unitName, topics, unitCompleted))
        }
        unitCursor.close()

        return SyllabusData(unitList, pendingDelayedTopics, totalTopics, totalCompleted)
    }

    fun updateTopicStatus(topicId: Int, status: String, actualDate: Long?) {
        val values = ContentValues().apply {
            put("status", status)
            put("actual_date", actualDate)
        }
        db.update("syllabus_topics", values, "id = ?", arrayOf(topicId.toString()))
    }

    fun addUnit(classId: Int, subject: String, name: String): Long {
        val v = ContentValues().apply {
            put("class_id", classId)
            put("subject", subject)
            put("name", name)
        }
        return db.insert("syllabus_units", null, v)
    }

    fun addTopic(unitId: Int, name: String, plannedDate: Long): Long {
        val v = ContentValues().apply {
            put("unit_id", unitId)
            put("name", name)
            put("planned_date", plannedDate)
            put("status", "Pending")
            put("planned_duration", 1)
            put("actual_duration", 0)
        }
        return db.insert("syllabus_topics", null, v)
    }

    fun updateTopic(topicId: Int, values: ContentValues): Int {
        return db.update("syllabus_topics", values, "id = ?", arrayOf(topicId.toString()))
    }

    data class SyllabusData(
        val unitList: List<UnitModel>,
        val pendingDelayedTopics: List<TopicModel>,
        val totalTopics: Int,
        val totalCompleted: Int
    )
}

package com.example.register

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import java.io.File

class NoteRepository(private val db: SQLiteDatabase) {

    fun getAllNotes(): List<NoteModel> {
        val notesList = mutableListOf<NoteModel>()
        val cursor = db.rawQuery("SELECT * FROM notes ORDER BY updated_at DESC", null)
        while (cursor.moveToNext()) {
            notesList.add(NoteModel(
                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("title")),
                cursor.getString(cursor.getColumnIndexOrThrow("content")),
                cursor.getString(cursor.getColumnIndexOrThrow("note_type")),
                cursor.getString(cursor.getColumnIndexOrThrow("media_path")),
                cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))
            ))
        }
        cursor.close()
        return notesList
    }

    fun saveNote(id: Int?, title: String, content: String, type: String, media: String?) {
        val values = ContentValues().apply {
            put("title", title)
            put("content", content)
            put("note_type", type)
            put("media_path", media)
            put("updated_at", System.currentTimeMillis())
        }
        if (id == null) {
            values.put("created_at", System.currentTimeMillis())
            db.insert("notes", null, values)
        } else {
            db.update("notes", values, "id = ?", arrayOf(id.toString()))
        }
    }

    fun deleteNote(id: Int, mediaPath: String?) {
        mediaPath?.let { File(it).delete() }
        db.delete("notes", "id = ?", arrayOf(id.toString()))
    }

    fun bulkDeleteNotes(ids: Set<Int>, notesList: List<NoteModel>) {
        db.transaction {
            ids.forEach { id ->
                val note = notesList.find { it.id == id }
                note?.mediaPath?.let { File(it).delete() }
                delete("notes", "id = ?", arrayOf(id.toString()))
            }
        }
    }
}

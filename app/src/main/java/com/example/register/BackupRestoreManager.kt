package com.example.register

import android.content.Context
import android.net.Uri
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupRestoreManager(private val context: Context) {

    fun backupData(uri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                ZipOutputStream(outputStream).use { zipOut ->
                    // 1. Backup Database
                    val dbFile = context.getDatabasePath("my_register.db")
                    if (dbFile.exists()) {
                        addToZip(zipOut, dbFile, "my_register.db")
                    }

                    // 2. Backup Shared Preferences
                    val sharedPrefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
                    if (sharedPrefsDir.exists()) {
                        sharedPrefsDir.listFiles()?.forEach { file ->
                            if (file.name.endsWith(".xml")) {
                                addToZip(zipOut, file, "shared_prefs/${file.name}")
                            }
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun restoreData(uri: Uri): Boolean {
        return try {
            // Close database before restoring
            DatabaseHelper(context).close()

            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                ZipInputStream(inputStream).use { zipIn ->
                    var entry: ZipEntry? = zipIn.nextEntry
                    while (entry != null) {
                        val outFile = when {
                            entry.name == "my_register.db" -> context.getDatabasePath("my_register.db")
                            entry.name.startsWith("shared_prefs/") -> {
                                val fileName = entry.name.substringAfter("shared_prefs/")
                                File(context.applicationInfo.dataDir, "shared_prefs/$fileName")
                            }
                            else -> null
                        }

                        if (outFile != null) {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { out ->
                                zipIn.copyTo(out)
                            }
                        }
                        zipIn.closeEntry()
                        entry = zipIn.nextEntry
                    }
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun addToZip(zipOut: ZipOutputStream, file: File, zipPath: String) {
        FileInputStream(file).use { fis ->
            val zipEntry = ZipEntry(zipPath)
            zipOut.putNextEntry(zipEntry)
            fis.copyTo(zipOut)
            zipOut.closeEntry()
        }
    }
}

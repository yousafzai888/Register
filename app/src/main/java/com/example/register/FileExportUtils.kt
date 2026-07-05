package com.example.register

import android.content.Context
import android.content.Intent
import android.os.Environment
import java.io.File

object FileExportUtils {
    private const val BASE_FOLDER_NAME = "My Register"

    /**
     * Returns the central export folder for the app in the root of internal storage.
     */
    fun getExportFolder(): File {
        val folder = File(Environment.getExternalStorageDirectory(), BASE_FOLDER_NAME)
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    /**
     * Creates a file in the central export folder with a descriptive name.
     */
    fun getExportFile(context: Context, prefix: String, extension: String): File {
        val timeStamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
        val fileName = "${prefix}_$timeStamp.$extension"
        return File(getExportFolder(), fileName)
    }

    fun openFile(context: Context, file: File) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW)
            val mimeType = if (file.extension == "pdf") "application/pdf" else "text/csv"
            intent.setDataAndType(uri, mimeType)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Could not open file: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

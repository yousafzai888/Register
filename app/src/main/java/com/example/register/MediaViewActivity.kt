package com.example.register

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.lifecycleScope
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MediaViewActivity : AppCompatActivity() {

    private lateinit var ivFullscreen: ImageView
    private lateinit var vvFullscreen: VideoView
    private lateinit var pbLoading: ProgressBar
    private var tempFile: File? = null

    private val masterKey by lazy {
        MasterKey.Builder(this)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_media_view)

        ivFullscreen = findViewById(R.id.ivFullscreen)
        vvFullscreen = findViewById(R.id.vvFullscreen)
        pbLoading = findViewById(R.id.pbLoading)
        val btnClose = findViewById<ImageButton>(R.id.btnClose)

        btnClose.setOnClickListener { finish() }

        val path = intent.getStringExtra("MEDIA_PATH")
        val type = intent.getStringExtra("MEDIA_TYPE")

        if (path == null) {
            Toast.makeText(this, "Error: Path not found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        loadMedia(path, type)
    }

    private fun loadMedia(path: String, type: String?) {
        pbLoading.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val file = File(path)
                if (!file.exists()) {
                    Toast.makeText(this@MediaViewActivity, "File does not exist", Toast.LENGTH_SHORT).show()
                    finish()
                    return@launch
                }

                if (type == "VIDEO" || type == "VOICE") {
                    tempFile = decryptToTempFile(path)
                    if (tempFile != null) {
                        vvFullscreen.visibility = View.VISIBLE
                        vvFullscreen.setVideoURI(Uri.fromFile(tempFile))
                        val mediaController = android.widget.MediaController(this@MediaViewActivity)
                        mediaController.setAnchorView(vvFullscreen)
                        vvFullscreen.setMediaController(mediaController)
                        vvFullscreen.setOnPreparedListener { 
                            pbLoading.visibility = View.GONE
                            it.start() 
                        }
                        vvFullscreen.setOnErrorListener { _, _, _ ->
                            Toast.makeText(this@MediaViewActivity, "Error playing ${if(type == "VIDEO") "video" else "audio"}", Toast.LENGTH_SHORT).show()
                            pbLoading.visibility = View.GONE
                            true
                        }
                        if (type == "VOICE") {
                            ivFullscreen.visibility = View.VISIBLE
                            ivFullscreen.setImageResource(android.R.drawable.ic_btn_speak_now)
                        }
                    } else {
                        Toast.makeText(this@MediaViewActivity, "Failed to decrypt ${if(type == "VIDEO") "video" else "audio"}", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                } else {
                    val bitmap = decryptToBitmap(path)
                    if (bitmap != null) {
                        ivFullscreen.visibility = View.VISIBLE
                        ivFullscreen.setImageBitmap(bitmap)
                        pbLoading.visibility = View.GONE
                    } else {
                        Toast.makeText(this@MediaViewActivity, "Failed to load image", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(this@MediaViewActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private suspend fun decryptToBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (!file.exists()) return@withContext null
            
            // Decrypt to temp file to read EXIF
            val tempFile = File(cacheDir, "temp_img_${System.currentTimeMillis()}.jpg")
            val enc = EncryptedFile.Builder(
                this@MediaViewActivity,
                file,
                masterKey,
                EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()
            
            enc.openFileInput().use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val bitmap = BitmapFactory.decodeFile(tempFile.absolutePath)
            if (bitmap == null) {
                tempFile.delete()
                return@withContext null
            }
            
            // Handle Orientation
            val rotation = getRotationFromExif(tempFile.absolutePath)
            tempFile.delete()

            if (rotation != 0) {
                val matrix = Matrix()
                matrix.postRotate(rotation.toFloat())
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            } else {
                bitmap
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun getRotationFromExif(path: String): Int {
        return try {
            val exif = ExifInterface(path)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
    }

    private suspend fun decryptToTempFile(path: String) = withContext(Dispatchers.IO) {
        try {
            val encryptedFile = File(path)
            val extension = if (path.contains(".")) path.substring(path.lastIndexOf(".")) else ".tmp"
            val tFile = File(cacheDir, "preview_${System.currentTimeMillis()}$extension")
            val enc = EncryptedFile.Builder(
                this@MediaViewActivity,
                encryptedFile,
                masterKey,
                EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()
            enc.openFileInput().use { input ->
                tFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            tFile
        } catch (e: Exception) {
            null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tempFile?.delete()
    }
}

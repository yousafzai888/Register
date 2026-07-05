package com.example.register

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Matrix
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.google.android.material.floatingactionbutton.FloatingActionButton
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class NotesActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var rvNotes: RecyclerView
    private lateinit var layoutEmpty: View
    private val notesList = mutableListOf<NoteModel>()
    private lateinit var adapter: NotesAdapter

    private var currentMediaPath: String? = null
    private var currentNoteType: String = "TEXT"
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var isRecording = false
    private var isPaused = false
    private var isPlaying = false
    private var pendingAction: (() -> Unit)? = null
    private var playingTempFile: File? = null

    // Selection Mode
    private var isSelectionMode = false
    private val selectedIds = mutableSetOf<Int>()
    private lateinit var btnDeleteBulk: ImageButton

    // FAB Menu components
    private var isMenuOpen = false
    private lateinit var fabAddNote: FloatingActionButton
    private lateinit var fabMenu: LinearLayout
    private lateinit var fabText: FloatingActionButton
    private lateinit var fabCamera: FloatingActionButton
    private lateinit var fabVideo: FloatingActionButton
    private lateinit var fabGallery: FloatingActionButton
    private lateinit var fabVoice: FloatingActionButton

    // Voice Overlay (Recorder)
    private lateinit var voiceOverlay: View
    private lateinit var tvOverlayTimer: TextView
    private lateinit var overlayVisualizer: LinearLayout
    private lateinit var btnRecordPause: com.google.android.material.button.MaterialButton
    private lateinit var btnDiscardVoice: ImageButton
    private lateinit var btnSaveVoice: com.google.android.material.button.MaterialButton
    private val handler = Handler(Looper.getMainLooper())
    private var recordingTimerRunnable: Runnable? = null
    private var recordingStatus = "IDLE" // IDLE, RECORDING, PAUSED, COMPLETED
    private var isPlayingPreview = false

    private val masterKey by lazy {
        MasterKey.Builder(this)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        if (allGranted) {
            pendingAction?.invoke()
        } else {
            Toast.makeText(this, "Permissions required for this feature", Toast.LENGTH_SHORT).show()
        }
        pendingAction = null
    }

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            currentMediaPath?.let {
                currentNoteType = "IMAGE"
                showNoteDetailsDialog(null)
            }
        }
    }

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val file = createMediaFile("IMAGE")
            contentResolver.openInputStream(it)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
            currentMediaPath = file.absolutePath
            currentNoteType = "IMAGE"
            showNoteDetailsDialog(null)
        }
    }

    private val videoLauncher = registerForActivityResult(ActivityResultContracts.CaptureVideo()) { success ->
        if (success) {
            currentMediaPath?.let {
                currentNoteType = "VIDEO"
                showNoteDetailsDialog(null)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notes)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { 
            if (isSelectionMode) exitSelectionMode() else finish() 
        }

        dbHelper = DatabaseHelper(this)
        rvNotes = findViewById(R.id.rvNotes)
        layoutEmpty = findViewById(R.id.layoutEmpty)
        btnDeleteBulk = findViewById(R.id.btnDeleteBulk)

        voiceOverlay = findViewById(R.id.voiceOverlay)
        tvOverlayTimer = findViewById(R.id.tvOverlayTimer)
        overlayVisualizer = findViewById(R.id.overlayVisualizer)
        btnRecordPause = findViewById(R.id.btnRecordPause)
        btnDiscardVoice = findViewById(R.id.btnDiscardVoice)
        btnSaveVoice = findViewById(R.id.btnSaveVoice)
        
        setupFabMenu()
        setupVoiceRecorderActions()

        btnDeleteBulk.setOnClickListener {
            showBulkDeleteConfirmDialog()
        }

        rvNotes.layoutManager = StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL)
        loadNotes()
    }

    private fun setupFabMenu() {
        fabAddNote = findViewById(R.id.fabAddNote)
        fabMenu = findViewById(R.id.fabMenu)
        fabText = findViewById(R.id.fabText)
        fabCamera = findViewById(R.id.fabCamera)
        fabVideo = findViewById(R.id.fabVideo)
        fabGallery = findViewById(R.id.fabGallery)
        fabVoice = findViewById(R.id.fabVoice)

        fabAddNote.setOnClickListener {
            toggleFabMenu()
        }

        fabText.setOnClickListener {
            toggleFabMenu()
            currentNoteType = "TEXT"
            showNoteDetailsDialog(null)
        }

        fabCamera.setOnClickListener {
            toggleFabMenu()
            requestPermissionAndRun(arrayOf(Manifest.permission.CAMERA)) {
                val file = createMediaFile("IMAGE")
                currentMediaPath = file.absolutePath
                val uri = FileProvider.getUriForFile(this, "com.example.register.fileprovider", file)
                cameraLauncher.launch(uri)
            }
        }

        fabVideo.setOnClickListener {
            toggleFabMenu()
            requestPermissionAndRun(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) {
                val file = createMediaFile("VIDEO")
                currentMediaPath = file.absolutePath
                val uri = FileProvider.getUriForFile(this, "com.example.register.fileprovider", file)
                videoLauncher.launch(uri)
            }
        }

        fabGallery.setOnClickListener {
            toggleFabMenu()
            galleryLauncher.launch("image/*")
        }

        fabVoice.setOnClickListener {
            toggleFabMenu()
            requestPermissionAndRun(arrayOf(Manifest.permission.RECORD_AUDIO)) {
                openVoiceRecorder()
            }
        }
    }

    private fun setupVoiceRecorderActions() {
        btnRecordPause.setOnClickListener {
            when (recordingStatus) {
                "IDLE", "COMPLETED" -> startNewRecording()
                "RECORDING" -> pauseRecording()
                "PAUSED" -> resumeRecording()
            }
        }

        btnDiscardVoice.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Discard recording?")
                .setMessage("Are you sure you want to discard this recording?")
                .setPositiveButton("Discard") { _, _ -> discardRecording() }
                .setNegativeButton("Cancel", null)
                .show()
        }

        btnSaveVoice.setOnClickListener {
            if (recordingStatus != "IDLE") {
                stopRecordingAction(save = true)
            } else {
                voiceOverlay.visibility = View.GONE
            }
        }
    }

    private fun openVoiceRecorder() {
        voiceOverlay.visibility = View.VISIBLE
        val tvDateHeader = findViewById<TextView>(R.id.tvDateHeader)
        val sdf = SimpleDateFormat("MMMM d 'at' h:mm a", Locale.getDefault())
        tvDateHeader.text = sdf.format(Date())
        resetRecorderUI()
        startNewRecording()
    }

    private fun resetRecorderUI() {
        recordingMillis = 0
        recordingStatus = "IDLE"
        isPlayingPreview = false
        tvOverlayTimer.text = "00:00.0"
        overlayVisualizer.removeAllViews()
        btnRecordPause.text = "Pause"
        btnRecordPause.setIconResource(android.R.drawable.ic_media_pause)
        
        currentMediaPath?.let { if (it.contains("ENC_")) return@let; File(it).delete() }
        currentMediaPath = null
    }

    private fun startNewRecording() {
        val file = createMediaFile("VOICE")
        currentMediaPath = file.absolutePath
        
        try {
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(currentMediaPath)
                prepare()
                start()
            }
            
            recordingStatus = "RECORDING"
            isRecording = true
            btnRecordPause.text = "Pause"
            btnRecordPause.setIconResource(android.R.drawable.ic_media_pause)
            
            startTimer()
        } catch (e: Exception) {
            Toast.makeText(this, "Recording failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun pauseRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder?.pause()
                recordingStatus = "PAUSED"
                btnRecordPause.text = "Resume"
                btnRecordPause.setIconResource(android.R.drawable.ic_media_play)
            } catch (e: Exception) {
                stopRecordingAction(save = true)
            }
        } else {
            stopRecordingAction(save = true)
        }
    }

    private fun resumeRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder?.resume()
                recordingStatus = "RECORDING"
                btnRecordPause.text = "Pause"
                btnRecordPause.setIconResource(android.R.drawable.ic_media_pause)
                startTimer()
            } catch (e: Exception) {
                Toast.makeText(this, "Failed to resume recording", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private var recordingMillis: Long = 0
    private fun startTimer() {
        recordingTimerRunnable?.let { handler.removeCallbacks(it) }
        val startTime = System.currentTimeMillis() - recordingMillis
        
        recordingTimerRunnable = object : Runnable {
            override fun run() {
                if (recordingStatus == "RECORDING") {
                    recordingMillis = System.currentTimeMillis() - startTime
                    val seconds = (recordingMillis / 1000) % 60
                    val minutes = (recordingMillis / (1000 * 60)) % 60
                    val tenths = (recordingMillis / 100) % 10
                    tvOverlayTimer.text = String.format(Locale.getDefault(), "%02d:%02d.%d", minutes, seconds, tenths)
                }
                handler.postDelayed(this, 100)
            }
        }
        handler.post(recordingTimerRunnable!!)
        
        // Visualizer updates
        handler.post(object : Runnable {
            override fun run() {
                if (recordingStatus == "RECORDING") {
                    val height = getVisualizerHeight()
                    addVisualizerBar(height)
                    handler.postDelayed(this, 70)
                } else if (recordingStatus == "PAUSED") {
                    handler.postDelayed(this, 100)
                }
            }
        })
    }

    private fun addVisualizerBar(height: Int) {
        val bar = View(this).apply {
            val dpHeight = (height * 0.8).toInt().coerceIn(6, 110)
            val pxHeight = (dpHeight * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                (3 * resources.displayMetrics.density).toInt(),
                pxHeight
            ).apply { setMargins(4, 0, 4, 0) }
            background = ContextCompat.getDrawable(this@NotesActivity, R.drawable.circle_bg_white)
            backgroundTintList = ColorStateList.valueOf(Color.WHITE)
        }
        overlayVisualizer.addView(bar)
        if (overlayVisualizer.childCount > 60) {
            overlayVisualizer.removeViewAt(0)
        }
    }

    private fun discardRecording() {
        stopRecordingAction(save = false)
        voiceOverlay.visibility = View.GONE
    }

    private fun stopRecordingAction(save: Boolean) {
        val wasRecording = recordingStatus == "RECORDING" || recordingStatus == "PAUSED"
        recordingStatus = "COMPLETED"
        isRecording = false
        recordingTimerRunnable?.let { handler.removeCallbacks(it) }
        recordingMillis = 0
        
        try {
            if (wasRecording) {
                mediaRecorder?.stop()
            }
        } catch (e: Exception) {
            // Handle case where stop() is called without enough data
        } finally {
            mediaRecorder?.release()
            mediaRecorder = null
        }

        if (save && currentMediaPath != null) {
            voiceOverlay.visibility = View.GONE
            val rawFile = File(currentMediaPath!!)
            val encryptedFile = File(filesDir, "ENC_" + rawFile.name)
            val enc = EncryptedFile.Builder(
                this,
                encryptedFile,
                masterKey,
                EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()
            enc.openFileOutput().use { output ->
                rawFile.inputStream().use { input -> input.copyTo(output) }
            }
            rawFile.delete()
            
            saveNote(null, "Audio Note", "", "VOICE", encryptedFile.absolutePath)
        } else {
            resetRecorderUI()
            voiceOverlay.visibility = View.GONE
        }
    }

    private fun toggleFabMenu() {
        if (!isMenuOpen) {
            fabMenu.visibility = View.VISIBLE
            fabAddNote.setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            isMenuOpen = true
        } else {
            fabMenu.visibility = View.GONE
            fabAddNote.setImageResource(android.R.drawable.ic_input_add)
            isMenuOpen = false
        }
    }

    private fun loadNotes() {
        notesList.clear()
        val db = dbHelper.readableDatabase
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
        
        if (notesList.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            rvNotes.visibility = View.GONE
        } else {
            layoutEmpty.visibility = View.GONE
            rvNotes.visibility = View.VISIBLE
        }

        adapter = NotesAdapter(notesList, 
            onClick = { note -> 
                if (isSelectionMode) toggleSelection(note.id) else showNoteDetailsDialog(note) 
            },
            onLongClick = { note ->
                if (!isSelectionMode) enterSelectionMode(note.id)
            }
        )
        rvNotes.adapter = adapter
    }

    private fun enterSelectionMode(firstId: Int) {
        isSelectionMode = true
        selectedIds.add(firstId)
        btnDeleteBulk.visibility = View.VISIBLE
        supportActionBar?.setHomeAsUpIndicator(android.R.drawable.ic_menu_close_clear_cancel)
        updateSelectionTitle()
        adapter.notifyDataSetChanged()
    }

    private fun exitSelectionMode() {
        isSelectionMode = false
        selectedIds.clear()
        btnDeleteBulk.visibility = View.GONE
        supportActionBar?.setHomeAsUpIndicator(null)
        supportActionBar?.title = "Teacher's Notes"
        adapter.notifyDataSetChanged()
    }

    private fun toggleSelection(id: Int) {
        if (selectedIds.contains(id)) {
            selectedIds.remove(id)
            if (selectedIds.isEmpty()) exitSelectionMode()
        } else {
            selectedIds.add(id)
        }
        updateSelectionTitle()
        adapter.notifyDataSetChanged()
    }

    private fun updateSelectionTitle() {
        supportActionBar?.title = "${selectedIds.size} Selected"
    }

    private fun showBulkDeleteConfirmDialog() {
        AlertDialog.Builder(this)
            .setTitle("Delete Notes")
            .setMessage("Are you sure you want to delete ${selectedIds.size} notes?")
            .setPositiveButton("Delete") { _, _ ->
                bulkDeleteNotes()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun bulkDeleteNotes() {
        val db = dbHelper.writableDatabase
        selectedIds.forEach { id ->
            val note = notesList.find { it.id == id }
            note?.mediaPath?.let { File(it).delete() }
            db.delete("notes", "id = ?", arrayOf(id.toString()))
        }
        exitSelectionMode()
        loadNotes()
        Toast.makeText(this, "Notes Deleted", Toast.LENGTH_SHORT).show()
    }

    private fun requestPermissionAndRun(permissions: Array<String>, action: () -> Unit) {
        val allGranted = permissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(permissions)
        }
    }

    private fun getVisualizerHeight(): Int {
        return try {
            val amplitude = mediaRecorder?.maxAmplitude ?: 0
            (amplitude / 32767.0 * 90 + 10).toInt()
        } catch (_: Exception) {
            20
        }
    }

    private fun showNoteDetailsDialog(note: NoteModel?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null)
        val etNoteTitle = view.findViewById<EditText>(R.id.etNoteTitle)
        val etNoteContent = view.findViewById<EditText>(R.id.etNoteContent)
        val llMediaActions = view.findViewById<LinearLayout>(R.id.llMediaActions)
        val cvImagePreview = view.findViewById<View>(R.id.cvImagePreview)
        val ivThumbnailPreview = view.findViewById<ImageView>(R.id.ivThumbnailPreview)
        val ivVideoPlayIcon = view.findViewById<ImageView>(R.id.ivVideoPlayIcon)
        val btnRemoveImage = view.findViewById<ImageButton>(R.id.btnRemoveImage)
        val llVoiceContainer = view.findViewById<LinearLayout>(R.id.llVoiceContainer)
        val btnDeleteVoice = view.findViewById<ImageButton>(R.id.btnDeleteVoice)
        val btnPlayVoice = view.findViewById<ImageButton>(R.id.btnPlayVoice)

        llMediaActions.visibility = View.GONE

        var mediaToSave = note?.mediaPath ?: currentMediaPath
        val typeToSave = note?.noteType ?: currentNoteType
        
        note?.let {
            etNoteTitle.setText(it.title)
            etNoteContent.setText(it.content)
            if (it.noteType == "IMAGE") {
                cvImagePreview.visibility = View.VISIBLE
                ivVideoPlayIcon.visibility = View.GONE
                btnRemoveImage.visibility = View.GONE
                lifecycleScope.launch {
                    val bitmap = decryptToBitmap(it.mediaPath!!)
                    ivThumbnailPreview.setImageBitmap(bitmap)
                }
            } else if (it.noteType == "VIDEO") {
                cvImagePreview.visibility = View.VISIBLE
                ivVideoPlayIcon.visibility = View.VISIBLE
                btnRemoveImage.visibility = View.GONE
                lifecycleScope.launch {
                    val bitmap = getVideoThumbnailForDialog(it.mediaPath!!)
                    ivThumbnailPreview.setImageBitmap(bitmap)
                }
            } else if (it.noteType == "VOICE") {
                llVoiceContainer.visibility = View.VISIBLE
                btnDeleteVoice.visibility = View.VISIBLE
            }
        }

        if (note == null && typeToSave == "VOICE") {
            llVoiceContainer.visibility = View.VISIBLE
            btnDeleteVoice.visibility = View.VISIBLE
        }

        if (note == null && (typeToSave == "IMAGE" || typeToSave == "VIDEO")) {
            cvImagePreview.visibility = View.VISIBLE
            ivVideoPlayIcon.visibility = if (typeToSave == "VIDEO") View.VISIBLE else View.GONE
            mediaToSave?.let { path ->
                if (typeToSave == "VIDEO") {
                    lifecycleScope.launch {
                        ivThumbnailPreview.setImageBitmap(getVideoThumbnailForDialog(path))
                    }
                } else {
                    val bitmap = BitmapFactory.decodeFile(path)
                    val rotation = getRotationFromExif(path)
                    if (rotation != 0) {
                        val matrix = Matrix()
                        matrix.postRotate(rotation.toFloat())
                        ivThumbnailPreview.setImageBitmap(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true))
                    } else {
                        ivThumbnailPreview.setImageBitmap(bitmap)
                    }
                }
            }
            btnRemoveImage.setOnClickListener {
                mediaToSave?.let { File(it).delete() }
                mediaToSave = null
                currentMediaPath = null
                cvImagePreview.visibility = View.GONE
            }
        }

        ivThumbnailPreview.setOnClickListener {
            mediaToSave?.let { path ->
                val intent = Intent(this, MediaViewActivity::class.java).apply {
                    putExtra("MEDIA_PATH", path)
                    putExtra("MEDIA_TYPE", typeToSave)
                }
                startActivity(intent)
            }
        }

        btnPlayVoice.setOnClickListener {
            if (!isPlaying) {
                startPlaying(mediaToSave!!) {
                    btnPlayVoice.setImageResource(android.R.drawable.ic_media_play)
                }
                btnPlayVoice.setImageResource(android.R.drawable.ic_media_pause)
            } else {
                stopPlaying()
                btnPlayVoice.setImageResource(android.R.drawable.ic_media_play)
            }
        }

        btnDeleteVoice.setOnClickListener {
            stopPlaying()
            mediaToSave?.let { File(it).delete() }
            mediaToSave = null
            currentMediaPath = null
            llVoiceContainer.visibility = View.GONE
        }

        AlertDialog.Builder(this)
            .setTitle(if (note == null) R.string.title_new_note else R.string.title_edit_note)
            .setView(view)
            .setCancelable(false)
            .setPositiveButton(R.string.action_save) { _, _ ->
                stopPlaying()
                val title = etNoteTitle.text.toString().trim()
                val content = etNoteContent.text.toString().trim()
                
                if (mediaToSave != null && !mediaToSave!!.contains("ENC_")) {
                    val rawFile = File(mediaToSave!!)
                    val encryptedFile = File(filesDir, "ENC_" + rawFile.name)
                    val enc = EncryptedFile.Builder(
                        this,
                        encryptedFile,
                        masterKey,
                        EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
                    ).build()
                    enc.openFileOutput().use { output ->
                        rawFile.inputStream().use { input -> input.copyTo(output) }
                    }
                    rawFile.delete()
                    saveNote(note?.id, title, content, typeToSave, encryptedFile.absolutePath)
                } else {
                    saveNote(note?.id, title, content, typeToSave, mediaToSave)
                }
            }
            .setNegativeButton(R.string.action_cancel) { _, _ ->
                stopPlaying()
                if (note == null && mediaToSave != null) {
                    File(mediaToSave!!).delete()
                }
            }
            .apply {
                if (note != null) {
                    setNeutralButton(R.string.action_delete) { _, _ -> deleteNote(note) }
                }
            }
            .show()
    }

    private fun startPlaying(path: String, onComplete: () -> Unit = {}) {
        stopPlaying()
        lifecycleScope.launch {
            try {
                val actualFile = if (path.contains("ENC_")) {
                    decryptToTempFile(path)
                } else {
                    File(path)
                }

                if (actualFile == null || !actualFile.exists()) {
                    Toast.makeText(this@NotesActivity, "Audio file not found", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                if (path.contains("ENC_")) {
                    playingTempFile = actualFile
                }

                mediaPlayer = MediaPlayer().apply {
                    setDataSource(actualFile.absolutePath)
                    setOnPreparedListener { 
                        it.start() 
                        this@NotesActivity.isPlaying = true
                        adapter.notifyDataSetChanged()
                    }
                    setOnErrorListener { _, _, _ ->
                        stopPlaying()
                        Toast.makeText(this@NotesActivity, "Playback error", Toast.LENGTH_SHORT).show()
                        true
                    }
                    setOnCompletionListener {
                        stopPlaying()
                        onComplete()
                    }
                    prepareAsync()
                }
            } catch (e: Exception) {
                stopPlaying()
                Toast.makeText(this@NotesActivity, "Playback setup failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun stopPlaying() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        mediaPlayer?.release()
        mediaPlayer = null
        isPlaying = false
        playingTempFile?.delete()
        playingTempFile = null
        adapter.notifyDataSetChanged()
    }

    private fun createMediaFile(type: String): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val suffix = when (type) {
            "IMAGE" -> ".jpg"
            "VIDEO" -> ".mp4"
            else -> ".aac"
        }
        return File(filesDir, "MEDIA_${timeStamp}$suffix")
    }

    private fun saveNote(id: Int?, title: String, content: String, type: String, media: String?) {
        val db = dbHelper.writableDatabase
        
        var finalTitle = title
        if (finalTitle.isEmpty()) {
            val timeStamp = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date())
            val autoPrefix = when(type) {
                "IMAGE" -> getString(R.string.auto_title_image)
                "VIDEO" -> getString(R.string.auto_title_video)
                "VOICE" -> getString(R.string.auto_title_voice)
                else -> "Note"
            }
            finalTitle = "$autoPrefix ($timeStamp)"
        }

        val values = ContentValues().apply {
            put("title", finalTitle)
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
        
        currentMediaPath = null
        currentNoteType = "TEXT"
        loadNotes()
    }

    private fun deleteNote(note: NoteModel) {
        note.mediaPath?.let { File(it).delete() }
        dbHelper.writableDatabase.delete("notes", "id = ?", arrayOf(note.id.toString()))
        loadNotes()
    }

    private suspend fun decryptToBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (!file.exists()) return@withContext null
            
            // Decrypt to temp file to read EXIF
            val tempFile = File(cacheDir, "temp_img_${System.currentTimeMillis()}.jpg")
            val enc = EncryptedFile.Builder(
                this@NotesActivity,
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
        } catch (_: Exception) {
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

    private suspend fun getVideoThumbnailForDialog(path: String): Bitmap? = withContext(Dispatchers.IO) {
        val tempFile = if (path.contains("ENC_")) decryptToTempFile(path) else File(path)
        if (tempFile == null || !tempFile.exists()) return@withContext null
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(tempFile.absolutePath)
            val bitmap = retriever.getFrameAtTime(1000000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (path.contains("ENC_")) tempFile.delete()
            bitmap
        } catch (_: Exception) {
            if (path.contains("ENC_")) tempFile.delete()
            null
        } finally {
            retriever.release()
        }
    }

    private suspend fun decryptToTempFile(path: String): File? = withContext(Dispatchers.IO) {
        try {
            val encryptedFile = File(path)
            if (!encryptedFile.exists()) return@withContext null
            val extension = if (path.contains(".")) path.substring(path.lastIndexOf(".")) else ".tmp"
            val tempFile = File(cacheDir, "temp_media_${System.currentTimeMillis()}$extension")
            val enc = EncryptedFile.Builder(
                this@NotesActivity,
                encryptedFile,
                masterKey,
                EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()
            enc.openFileInput().use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            tempFile
        } catch (_: Exception) {
            null
        }
    }

    inner class NotesAdapter(
        val items: List<NoteModel>, 
        val onClick: (NoteModel) -> Unit,
        val onLongClick: (NoteModel) -> Unit
    ) : RecyclerView.Adapter<NotesAdapter.ViewHolder>() {
        
        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val title: TextView = v.findViewById(R.id.tvNoteTitle)
            val content: TextView = v.findViewById(R.id.tvNoteContent)
            val date: TextView = v.findViewById(R.id.tvNoteDate)
            val image: ImageView = v.findViewById(R.id.ivNoteMedia)
            val icon: ImageView = v.findViewById(R.id.ivNoteIcon)
            val btnPlay: ImageButton = v.findViewById(R.id.btnPlayVoiceNote)
            val videoPreview: TextureView = v.findViewById(R.id.tvVideoPreview)
            val videoPlayIcon: ImageView = v.findViewById(R.id.ivVideoPlayIcon)
            val videoLoading: ProgressBar = v.findViewById(R.id.pbVideoLoading)
            val root: View = v
            
            var videoPlayer: MediaPlayer? = null
            var tempVideoFile: File? = null
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_note, parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val note = items[position]
            holder.title.text = note.title
            holder.content.text = note.content
            val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
            holder.date.text = sdf.format(Date(note.updatedAt))
             // Selection UI
            if (isSelectionMode && selectedIds.contains(note.id)) {
                holder.root.setBackgroundColor(ContextCompat.getColor(this@NotesActivity, R.color.primary_light_blue))
            } else {
                holder.root.setBackgroundColor(Color.TRANSPARENT)
            }

            // Set Icon based on type
            val iconRes = when(note.noteType) {
                "IMAGE" -> android.graphics.drawable.Icon.createWithResource(holder.itemView.context, android.R.drawable.ic_menu_camera)
                "VIDEO" -> android.graphics.drawable.Icon.createWithResource(holder.itemView.context, android.R.drawable.presence_video_online)
                "VOICE" -> android.graphics.drawable.Icon.createWithResource(holder.itemView.context, android.R.drawable.ic_btn_speak_now)
                else -> null
            }
            if (iconRes != null) {
                holder.icon.setImageIcon(iconRes)
                holder.icon.visibility = View.VISIBLE
            } else {
                holder.icon.visibility = View.GONE
            }

            // Load Preview Image or Video if available
            holder.videoPreview.visibility = View.GONE
            holder.videoPlayIcon.visibility = View.GONE
            holder.videoLoading.visibility = View.GONE
            holder.image.visibility = View.GONE
            holder.btnPlay.visibility = View.GONE

            if (note.noteType == "IMAGE" && note.mediaPath != null) {
                holder.image.visibility = View.VISIBLE
                lifecycleScope.launch {
                    val bitmap = decryptToBitmap(note.mediaPath)
                    if (bitmap != null) {
                        holder.image.setImageBitmap(bitmap)
                    } else {
                        holder.image.setImageResource(android.R.drawable.ic_menu_report_image)
                    }
                }
                holder.image.setOnClickListener {
                    val intent = Intent(this@NotesActivity, MediaViewActivity::class.java).apply {
                        putExtra("MEDIA_PATH", note.mediaPath)
                        putExtra("MEDIA_TYPE", note.noteType)
                    }
                    startActivity(intent)
                }
            } else if (note.noteType == "VIDEO" && note.mediaPath != null) {
                holder.image.visibility = View.VISIBLE
                holder.videoPlayIcon.visibility = View.VISIBLE
                
                // Show a thumbnail (first frame)
                lifecycleScope.launch {
                    val bitmap = getVideoThumbnail(note.mediaPath)
                    if (bitmap != null) {
                        holder.image.setImageBitmap(bitmap)
                    }
                }

                holder.image.setOnClickListener {
                    val intent = Intent(this@NotesActivity, MediaViewActivity::class.java).apply {
                        putExtra("MEDIA_PATH", note.mediaPath)
                        putExtra("MEDIA_TYPE", "VIDEO")
                    }
                    startActivity(intent)
                }

                holder.videoPlayIcon.setOnClickListener {
                    startVideoPreview(holder, note.mediaPath)
                }
            }
else if (note.noteType == "VOICE") {
                holder.image.visibility = View.GONE
                holder.btnPlay.visibility = View.VISIBLE
                
                if (isPlaying && currentMediaPath == note.mediaPath) {
                    holder.btnPlay.setImageResource(android.R.drawable.ic_media_pause)
                } else {
                    holder.btnPlay.setImageResource(android.R.drawable.ic_media_play)
                }

                holder.btnPlay.setOnClickListener {
                    if (isPlaying && currentMediaPath == note.mediaPath) {
                        stopPlaying()
                        holder.btnPlay.setImageResource(android.R.drawable.ic_media_play)
                    } else {
                        stopPlaying()
                        currentMediaPath = note.mediaPath
                        startPlaying(note.mediaPath!!) {
                            holder.btnPlay.setImageResource(android.R.drawable.ic_media_play)
                        }
                        holder.btnPlay.setImageResource(android.R.drawable.ic_media_pause)
                    }
                }
            } else {
                holder.image.visibility = View.GONE
                holder.btnPlay.visibility = View.GONE
            }

            holder.itemView.setOnClickListener { onClick(note) }
            holder.itemView.setOnLongClickListener { 
                onLongClick(note)
                true
            }
        }
        private fun startVideoPreview(holder: ViewHolder, path: String) {
            holder.videoLoading.visibility = View.VISIBLE
            holder.videoPlayIcon.visibility = View.GONE
            
            lifecycleScope.launch {
                val tempFile = decryptToTempFile(path)
                if (tempFile != null) {
                    holder.tempVideoFile = tempFile
                    
                    val rotation = getVideoRotation(tempFile.absolutePath)
                    
                    holder.videoLoading.visibility = View.GONE
                    holder.videoPreview.visibility = View.VISIBLE
                    holder.image.visibility = View.GONE
                    
                    if (holder.videoPreview.isAvailable) {
                        setupAndStartPlayer(holder, rotation)
                    } else {
                        holder.videoPreview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                                setupAndStartPlayer(holder, rotation)
                            }
                            override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture) = true
                            override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                        }
                    }
                    
                    holder.videoPreview.setOnClickListener {
                        stopVideoPreview(holder)
                    }
                } else {
                    holder.videoLoading.visibility = View.GONE
                    holder.videoPlayIcon.visibility = View.VISIBLE
                    Toast.makeText(this@NotesActivity, "Failed to load video", Toast.LENGTH_SHORT).show()
                }
            }
        }

        private fun getVideoRotation(path: String): Int {
            val retriever = android.media.MediaMetadataRetriever()
            return try {
                retriever.setDataSource(path)
                val rot = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                rot?.toInt() ?: 0
            } catch (_: Exception) {
                0
            } finally {
                retriever.release()
            }
        }

        private fun setupAndStartPlayer(holder: ViewHolder, rotation: Int) {
            val surfaceTexture = holder.videoPreview.surfaceTexture ?: return
            
            // Apply rotation matrix to TextureView
            if (rotation != 0) {
                val matrix = Matrix()
                val centerX = holder.videoPreview.width / 2f
                val centerY = holder.videoPreview.height / 2f
                matrix.postRotate(rotation.toFloat(), centerX, centerY)
                holder.videoPreview.setTransform(matrix)
            } else {
                holder.videoPreview.setTransform(null)
            }

            holder.videoPlayer = MediaPlayer().apply {
                setDataSource(holder.tempVideoFile!!.absolutePath)
                setSurface(android.view.Surface(surfaceTexture))
                isLooping = true
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        }

        private fun stopVideoPreview(holder: ViewHolder) {
            holder.videoPlayer?.stop()
            holder.videoPlayer?.release()
            holder.videoPlayer = null
            holder.videoPreview.visibility = View.GONE
            holder.image.visibility = View.VISIBLE
            holder.videoPlayIcon.visibility = View.VISIBLE
            holder.tempVideoFile?.delete()
            holder.tempVideoFile = null
        }

        private suspend fun getVideoThumbnail(path: String): Bitmap? = withContext(Dispatchers.IO) {
            val tempFile = decryptToTempFile(path) ?: return@withContext null
            val retriever = android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(tempFile.absolutePath)
                val bitmap = retriever.getFrameAtTime(1000000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                tempFile.delete()
                bitmap
            } catch (_: Exception) {
                tempFile.delete()
                null
            } finally {
                retriever.release()
            }
        }

        override fun onViewRecycled(holder: ViewHolder) {
            super.onViewRecycled(holder)
            stopVideoPreview(holder)
        }

        override fun getItemCount() = items.size
    }
}

data class NoteModel(
    val id: Int, 
    val title: String, 
    val content: String, 
    val noteType: String,
    val mediaPath: String?,
    val updatedAt: Long
)

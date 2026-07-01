package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.database.HistoryEntity
import com.example.data.converter.FileConverter
import com.example.data.repository.HistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class FileHarborViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = HistoryRepository(db.historyDao())

    // Onboarding state persisted in SharedPreferences
    private val prefs = application.getSharedPreferences("file_harbor_prefs", Context.MODE_PRIVATE)
    private val _onboardingCompleted = MutableStateFlow(prefs.getBoolean("onboarding_completed", false))
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    // Active Conversion Queue
    private val _queue = MutableStateFlow<List<QueueItem>>(emptyList())
    val queue: StateFlow<List<QueueItem>> = _queue.asStateFlow()

    // Shared Uris state for inline Share Sheet received process
    private val _sharedUris = MutableStateFlow<List<Uri>>(emptyList())
    val sharedUris: StateFlow<List<Uri>> = _sharedUris.asStateFlow()

    fun handleIncomingSharedUris(uris: List<Uri>) {
        _sharedUris.value = uris
    }

    fun clearSharedUris() {
        _sharedUris.value = emptyList()
    }

    // Camera Scan Staged Pages (Uri Strings of local temp files)
    private val _scannedPages = MutableStateFlow<List<String>>(emptyList())
    val scannedPages: StateFlow<List<String>> = _scannedPages.asStateFlow()

    // History Flow from Database
    val rawHistory: StateFlow<List<HistoryEntity>> = repository.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // History Search & Filter State
    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    // Combined History Flow with search and filter applied
    val history: StateFlow<List<HistoryEntity>> = combine(rawHistory, _historySearchQuery) { list, query ->
        if (query.isBlank()) {
            list
        } else {
            list.filter {
                it.fileName.contains(query, ignoreCase = true) ||
                it.sourceFormat.contains(query, ignoreCase = true) ||
                it.targetFormat.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Map of source formats to compatible target formats
    val formatCompatMap = mapOf(
        "PDF" to listOf("DOCX", "XLSX", "JPG"),
        "DOCX" to listOf("PDF"),
        "PPTX" to listOf("PDF"),
        "MD" to listOf("HTML", "PDF"),
        "EPUB" to listOf("PDF"),
        "HEIC" to listOf("JPG", "PNG", "WEBP", "PDF"),
        "WEBP" to listOf("PNG", "JPG", "PDF"),
        "PNG" to listOf("JPG", "WEBP", "PDF"),
        "JPG" to listOf("PNG", "WEBP", "PDF"),
        "JPEG" to listOf("PNG", "WEBP", "PDF"),
        "SVG" to listOf("PNG"),
        "TIFF" to listOf("JPG", "PDF"),
        "GIF" to listOf("MP4"),
        "CSV" to listOf("XLSX"),
        "JSON" to listOf("CSV"),
        "XML" to listOf("JSON"),
        "YAML" to listOf("JSON"),
        "MP4" to listOf("MP3", "WAV"),
        "MOV" to listOf("MP4", "MP3", "WAV"),
        "MKV" to listOf("MP4", "MP3", "WAV"),
        "WAV" to listOf("MP3"),
        "M4A" to listOf("MP3"),
        "TTF" to listOf("WOFF2"),
        "OTF" to listOf("WOFF2"),
        "PEM" to listOf("PFX", "CRT"),
        "RAR" to listOf("ZIP")
    )

    fun completeOnboarding() {
        prefs.edit().putBoolean("onboarding_completed", true).apply()
        _onboardingCompleted.value = true
    }

    fun setHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    // Add files to the conversion queue
    fun addFilesToQueue(uris: List<Uri>, context: Context) {
        val newItems = uris.map { uri ->
            val fileName = getFileName(context, uri) ?: "UnknownFile"
            val extension = fileName.substringAfterLast(".").uppercase()
            val fileSize = getFileSize(context, uri)

            val targets = formatCompatMap[extension]
            if (targets != null) {
                QueueItem(
                    id = UUID.randomUUID().toString(),
                    fileName = fileName,
                    sourceFormat = extension,
                    targetFormat = targets.first(),
                    fileSize = fileSize,
                    status = QueueStatus.PENDING,
                    sourceUriString = uri.toString(),
                    sourceBytes = readUriBytes(context, uri)
                )
            } else {
                QueueItem(
                    id = UUID.randomUUID().toString(),
                    fileName = fileName,
                    sourceFormat = extension,
                    targetFormat = "NONE",
                    fileSize = fileSize,
                    status = QueueStatus.UNSUPPORTED,
                    errorMessage = "This file type isn't supported yet."
                )
            }
        }
        _queue.value = _queue.value + newItems
    }

    // Add a single pre-built custom byte file to queue (e.g. for scans)
    fun addBytesToQueue(bytes: ByteArray, fileName: String, sourceFormat: String, targetFormat: String) {
        _queue.value = _queue.value + QueueItem(
            id = UUID.randomUUID().toString(),
            fileName = fileName,
            sourceFormat = sourceFormat.uppercase(),
            targetFormat = targetFormat.uppercase(),
            fileSize = bytes.size.toLong(),
            status = QueueStatus.PENDING,
            sourceBytes = bytes
        )
    }

    fun updateQueueItemTarget(id: String, target: String) {
        _queue.value = _queue.value.map {
            if (it.id == id) it.copy(targetFormat = target.uppercase()) else it
        }
    }

    fun removeQueueItem(id: String) {
        _queue.value = _queue.value.filter { it.id != id }
    }

    fun convertItem(id: String, context: Context) {
        val item = _queue.value.find { it.id == id } ?: return
        if (item.status == QueueStatus.UNSUPPORTED || item.sourceBytes == null) return

        // Update status to converting
        updateItemStatus(id, QueueStatus.CONVERTING, progress = 0.0f)

        viewModelScope.launch {
            try {
                val convertedFile = FileConverter.convertFile(
                    context = context,
                    sourceBytes = item.sourceBytes,
                    sourceName = item.fileName,
                    sourceFormat = item.sourceFormat,
                    targetFormat = item.targetFormat,
                    onProgress = { progress ->
                        updateItemStatus(id, QueueStatus.CONVERTING, progress = progress)
                    }
                )

                // Update row to Done
                _queue.value = _queue.value.map {
                    if (it.id == id) {
                        it.copy(
                            status = QueueStatus.DONE,
                            progress = 1.0f,
                            outputPath = convertedFile.absolutePath
                        )
                    } else it
                }

                // Persist in history
                repository.insert(
                    HistoryEntity(
                        fileName = item.fileName,
                        sourceFormat = item.sourceFormat,
                        targetFormat = item.targetFormat,
                        fileSize = item.fileSize,
                        outputPath = convertedFile.absolutePath,
                        status = "Done"
                    )
                )

            } catch (e: Exception) {
                Log.e("ViewModel", "Conversion failed for ${item.fileName}", e)
                _queue.value = _queue.value.map {
                    if (it.id == id) {
                        it.copy(
                            status = QueueStatus.ERROR,
                            progress = 0.0f,
                            errorMessage = e.localizedMessage ?: "Conversion failed"
                        )
                    } else it
                }

                repository.insert(
                    HistoryEntity(
                        fileName = item.fileName,
                        sourceFormat = item.sourceFormat,
                        targetFormat = item.targetFormat,
                        fileSize = item.fileSize,
                        outputPath = "",
                        status = "Error"
                    )
                )
            }
        }
    }

    fun convertAll(context: Context) {
        _queue.value.forEach { item ->
            if (item.status == QueueStatus.PENDING || item.status == QueueStatus.ERROR) {
                convertItem(item.id, context)
            }
        }
    }

    private fun updateItemStatus(id: String, status: QueueStatus, progress: Float) {
        _queue.value = _queue.value.map {
            if (it.id == id) it.copy(status = status, progress = progress) else it
        }
    }

    // Camera Scan actions
    fun addScannedPage(uriString: String) {
        _scannedPages.value = _scannedPages.value + uriString
    }

    fun removeScannedPage(index: Int) {
        val list = _scannedPages.value.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _scannedPages.value = list
        }
    }

    fun reorderScannedPages(fromIndex: Int, toIndex: Int) {
        val list = _scannedPages.value.toMutableList()
        if (fromIndex in list.indices && toIndex in list.indices) {
            val element = list.removeAt(fromIndex)
            list.add(toIndex, element)
            _scannedPages.value = list
        }
    }

    fun clearScannedPages() {
        _scannedPages.value = emptyList()
    }

    // History and Cache cleanup
    fun deleteHistoryItem(id: Int) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }

    fun getCacheSizeInBytes(context: Context): Long {
        val outputDir = File(context.getExternalFilesDir(null), "conversions")
        if (!outputDir.exists()) return 0L
        return outputDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearConvertedFileCache(context: Context) {
        val outputDir = File(context.getExternalFilesDir(null), "conversions")
        if (outputDir.exists()) {
            outputDir.listFiles()?.forEach { it.delete() }
        }
    }

    // Helper functions
    private fun getFileName(context: Context, uri: Uri): String? {
        var name: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index != -1) {
                        name = cursor.getString(index)
                    }
                }
            }
        }
        if (name == null) {
            name = uri.path
            val cut = name?.lastIndexOf('/')
            if (cut != null && cut != -1) {
                name = name?.substring(cut + 1)
            }
        }
        return name
    }

    private fun getFileSize(context: Context, uri: Uri): Long {
        var size = 0L
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index != -1) {
                        size = cursor.getLong(index)
                    }
                }
            }
        }
        if (size == 0L) {
            val path = uri.path ?: return 0L
            val file = File(path)
            if (file.exists()) {
                size = file.length()
            }
        }
        return size
    }

    private fun readUriBytes(context: Context, uri: Uri): ByteArray? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                inputStream.readBytes()
            }
        } catch (e: Exception) {
            Log.e("ViewModel", "Failed to read bytes from Uri", e)
            null
        }
    }
}

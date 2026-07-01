package com.example.ui.viewmodel

enum class QueueStatus {
    PENDING,
    CONVERTING,
    DONE,
    ERROR,
    UNSUPPORTED
}

data class QueueItem(
    val id: String,
    val fileName: String,
    val sourceFormat: String,
    val targetFormat: String,
    val fileSize: Long,
    val progress: Float = 0.0f,
    val status: QueueStatus = QueueStatus.PENDING,
    val outputPath: String? = null,
    val errorMessage: String? = null,
    val sourceUriString: String? = null,
    val sourceBytes: ByteArray? = null
)

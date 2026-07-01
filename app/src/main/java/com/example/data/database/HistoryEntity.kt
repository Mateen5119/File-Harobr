package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversion_history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fileName: String,
    val sourceFormat: String,
    val targetFormat: String,
    val fileSize: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val outputPath: String,
    val status: String // "Done" or "Error"
)

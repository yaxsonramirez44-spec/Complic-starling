package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "compiled_builds")
data class CompiledBuildEntity(
    @PrimaryKey val id: String,
    val modId: String,
    val modName: String,
    val modVersion: String,
    val sourceEditionName: String,
    val targetModeName: String,
    val targetVersionName: String,
    val outputHmodPath: String,
    val outputFileName: String,
    val outputSizeBytes: Long,
    val sha256Hex: String,
    val fileCount: Int,
    val warningCount: Int,
    val timestampMillis: Long
)

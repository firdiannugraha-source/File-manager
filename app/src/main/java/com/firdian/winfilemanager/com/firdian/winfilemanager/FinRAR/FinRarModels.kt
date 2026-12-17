package com.firdian.winfilemanager.finrar

import java.io.File

enum class ArchiveFormat(val label: String) {
    ZIP("ZIP"),
    TAR("TAR"),
    SEVEN_Z("7Z"),
    UNKNOWN("ARCHIVE")
}

data class FinRarEntry(
    val fullPath: String,
    val name: String,
    val parentPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val packedSize: Long,
    val lastModifiedMs: Long,
    val isSelected: Boolean = false
) {
    val ratioPercent: Int
        get() {
            if (isDirectory || size <= 0L || packedSize <= 0L) return 0
            val ratio = ((packedSize.toDouble() / size.toDouble()) * 100.0).toInt()
            return ratio.coerceIn(0, 100)
        }
}

data class ArchiveSummary(
    val file: File,
    val format: ArchiveFormat,
    val totalFiles: Int,
    val totalFolders: Int,
    val totalUncompressedBytes: Long,
    val totalPackedBytes: Long
)

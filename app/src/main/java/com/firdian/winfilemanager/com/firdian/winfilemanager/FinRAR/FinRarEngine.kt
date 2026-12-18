package com.firdian.winfilemanager.finrar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

object FinRarEngine {

    private val archiveExtensions = setOf(
        "zip", "tar", "tgz", "tbz", "tbz2", "txz", "7z"
    )

    fun isSupportedArchive(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        val lower = file.name.lowercase(Locale.ROOT)
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tar.bz2") || lower.endsWith(".tar.xz")) {
            return true
        }
        val ext = file.extension.lowercase(Locale.ROOT)
        return ext in archiveExtensions
    }

    fun detectFormat(file: File): ArchiveFormat {
        val lower = file.name.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".zip") -> ArchiveFormat.ZIP
            lower.endsWith(".7z") -> ArchiveFormat.SEVEN_Z
            lower.endsWith(".tar") ||
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") ||
                lower.endsWith(".tar.bz2") || lower.endsWith(".tbz") || lower.endsWith(".tbz2") ||
                lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> ArchiveFormat.TAR
            else -> ArchiveFormat.UNKNOWN
        }
    }

    suspend fun inspectArchive(archiveFile: File): Pair<ArchiveSummary, List<FinRarEntry>> =
        withContext(Dispatchers.IO) {
            val format = detectFormat(archiveFile)
            val rawEntries = mutableListOf<FinRarEntry>()

            when (format) {
                ArchiveFormat.SEVEN_Z -> {
                    SevenZFile(archiveFile).use { sevenZ ->
                        var entry = sevenZ.nextEntry
                        while (entry != null) {
                            addNormalizedEntry(
                                target = rawEntries,
                                rawName = entry.name,
                                isDir = entry.isDirectory,
                                size = entry.size,
                                packedSize = entry.size,
                                lastModifiedMs = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else archiveFile.lastModified()
                            )
                            entry = sevenZ.nextEntry
                        }
                    }
                }
                else -> {
                    openArchiveStream(archiveFile, format)?.use { ais ->
                        var currentEntry: ArchiveEntry? = ais.nextEntry
                        while (currentEntry != null) {
                            val activeEntry = currentEntry
                            if (ais.canReadEntryData(activeEntry)) {
                                val lastMod = try {
                                    activeEntry.lastModifiedDate.time
                                } catch (_: Exception) {
                                    archiveFile.lastModified()
                                }
                                var actualSize = activeEntry.size
                                if (!activeEntry.isDirectory && actualSize < 0L) {
                                    var counted = 0L
                                    val buf = ByteArray(8192)
                                    var n: Int
                                    while (ais.read(buf).also { n = it } != -1) {
                                        counted += n
                                    }
                                    actualSize = counted
                                }
                                addNormalizedEntry(
                                    target = rawEntries,
                                    rawName = activeEntry.name,
                                    isDir = activeEntry.isDirectory,
                                    size = actualSize.coerceAtLeast(0L),
                                    packedSize = actualSize.coerceAtLeast(0L),
                                    lastModifiedMs = lastMod
                                )
                            }
                            currentEntry = ais.nextEntry
                        }
                    }
                }
            }

            val expanded = ensureImplicitFolders(rawEntries)
                .sortedWith(compareBy<FinRarEntry> { !it.isDirectory }.thenBy { it.fullPath.lowercase(Locale.ROOT) })

            val fileCount = expanded.count { !it.isDirectory }
            val folderCount = expanded.count { it.isDirectory }
            val totalSize = expanded.filter { !it.isDirectory }.sumOf { it.size.coerceAtLeast(0L) }
            val totalPacked = expanded.filter { !it.isDirectory }.sumOf { it.packedSize.coerceAtLeast(0L) }

            val summary = ArchiveSummary(
                file = archiveFile,
                format = format,
                totalFiles = fileCount,
                totalFolders = folderCount,
                totalUncompressedBytes = totalSize,
                totalPackedBytes = totalPacked
            )
            summary to expanded
        }

    fun entriesAtPath(allEntries: List<FinRarEntry>, currentPath: String, query: String = ""): List<FinRarEntry> {
        val normCurrent = currentPath.trim('/')
        val cleanQuery = query.trim().lowercase(Locale.ROOT)

        if (cleanQuery.isNotEmpty()) {
            return allEntries.filter {
                !it.isDirectory && (
                    it.name.lowercase(Locale.ROOT).contains(cleanQuery) ||
                        it.fullPath.lowercase(Locale.ROOT).contains(cleanQuery)
                    )
            }
        }

        return allEntries.filter { it.parentPath.trim('/') == normCurrent }
    }

    suspend fun extractEntries(
        archiveFile: File,
        destinationDir: File,
        selectedPaths: Set<String>? = null,
        onProgress: (String) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!destinationDir.exists()) destinationDir.mkdirs()
            val format = detectFormat(archiveFile)
            val filterActive = !selectedPaths.isNullOrEmpty()

            fun shouldExtract(normPath: String): Boolean {
                if (!filterActive) return true
                return selectedPaths!!.any { sel ->
                    val cleanSel = sel.trim('/')
                    normPath == cleanSel || normPath.startsWith("$cleanSel/")
                }
            }

            when (format) {
                ArchiveFormat.SEVEN_Z -> {
                    SevenZFile(archiveFile).use { sevenZ ->
                        var entry = sevenZ.nextEntry
                        while (entry != null) {
                            val norm = entry.name.replace('\\', '/').trim('/')
                            if (norm.isNotEmpty() && shouldExtract(norm)) {
                                val outFile = safeResolve(destinationDir, norm)
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    onProgress(norm)
                                    FileOutputStream(outFile).use { fos ->
                                        val buf = ByteArray(8192)
                                        var len: Int
                                        while (sevenZ.read(buf).also { len = it } != -1) {
                                            fos.write(buf, 0, len)
                                        }
                                    }
                                }
                            }
                            entry = sevenZ.nextEntry
                        }
                    }
                }
                else -> {
                    openArchiveStream(archiveFile, format)?.use { ais ->
                        var currentEntry: ArchiveEntry? = ais.nextEntry
                        while (currentEntry != null) {
                            val activeEntry = currentEntry
                            val norm = activeEntry.name.replace('\\', '/').trim('/')
                            if (norm.isNotEmpty() && shouldExtract(norm) && ais.canReadEntryData(activeEntry)) {
                                val outFile = safeResolve(destinationDir, norm)
                                if (activeEntry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    onProgress(norm)
                                    FileOutputStream(outFile).use { fos ->
                                        ais.copyTo(fos, bufferSize = 8192)
                                    }
                                }
                            }
                            currentEntry = ais.nextEntry
                        }
                    } ?: error("Format arsip tidak didukung: ${archiveFile.name}")
                }
            }
            destinationDir
        }
    }

    private fun openArchiveStream(file: File, format: ArchiveFormat): ArchiveInputStream<*>? {
        val lower = file.name.lowercase(Locale.ROOT)
        val rawIn = BufferedInputStream(FileInputStream(file))
        return when (format) {
            ArchiveFormat.ZIP -> ZipArchiveInputStream(rawIn)
            ArchiveFormat.TAR -> {
                val decompressed = when {
                    lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> GzipCompressorInputStream(rawIn)
                    lower.endsWith(".tar.bz2") || lower.endsWith(".tbz") || lower.endsWith(".tbz2") -> BZip2CompressorInputStream(rawIn)
                    lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> XZCompressorInputStream(rawIn)
                    else -> rawIn
                }
                TarArchiveInputStream(BufferedInputStream(decompressed))
            }
            else -> null
        }
    }

    private fun addNormalizedEntry(
        target: MutableList<FinRarEntry>,
        rawName: String?,
        isDir: Boolean,
        size: Long,
        packedSize: Long,
        lastModifiedMs: Long
    ) {
        if (rawName.isNullOrBlank()) return
        val cleaned = rawName.replace('\\', '/').trim('/')
        if (cleaned.isEmpty()) return

        val parts = cleaned.split('/').filter { it.isNotBlank() }
        if (parts.isEmpty()) return

        val name = parts.last()
        val parent = if (parts.size > 1) parts.dropLast(1).joinToString("/") else ""
        target.add(
            FinRarEntry(
                fullPath = cleaned,
                name = name,
                parentPath = parent,
                isDirectory = isDir,
                size = size,
                packedSize = packedSize,
                lastModifiedMs = lastModifiedMs
            )
        )
    }

    private fun ensureImplicitFolders(entries: List<FinRarEntry>): List<FinRarEntry> {
        val map = LinkedHashMap<String, FinRarEntry>()
        for (e in entries) {
            map[e.fullPath] = e
            val segments = e.fullPath.split('/').filter { it.isNotBlank() }
            if (segments.size > 1) {
                for (i in 0 until segments.size - 1) {
                    val folderPath = segments.subList(0, i + 1).joinToString("/")
                    if (!map.containsKey(folderPath)) {
                        val folderName = segments[i]
                        val parentPath = if (i > 0) segments.subList(0, i).joinToString("/") else ""
                        map[folderPath] = FinRarEntry(
                            fullPath = folderPath,
                            name = folderName,
                            parentPath = parentPath,
                            isDirectory = true,
                            size = 0L,
                            packedSize = 0L,
                            lastModifiedMs = e.lastModifiedMs
                        )
                    }
                }
            }
        }
        return map.values.toList()
    }

    private fun safeResolve(destDir: File, relativePath: String): File {
        val canonicalDest = destDir.canonicalFile
        val target = File(canonicalDest, relativePath).canonicalFile
        if (!target.path.startsWith(canonicalDest.path + File.separator) && target != canonicalDest) {
            throw SecurityException("Mencoba menulis di luar direktori tujuan (Zip Slip): $relativePath")
        }
        return target
    }

    suspend fun readEntryBytes(
        archiveFile: File,
        entryFullPath: String,
        maxBytes: Long = 2L * 1024L * 1024L
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val targetNorm = entryFullPath.replace('\\', '/').trim('/')
            val format = detectFormat(archiveFile)
            when (format) {
                ArchiveFormat.SEVEN_Z -> {
                    SevenZFile(archiveFile).use { sevenZ ->
                        var entry = sevenZ.nextEntry
                        while (entry != null) {
                            val norm = entry.name.replace('\\', '/').trim('/')
                            if (!entry.isDirectory && norm == targetNorm) {
                                val out = java.io.ByteArrayOutputStream()
                                val buf = ByteArray(8192)
                                var len: Int
                                while (sevenZ.read(buf).also { len = it } != -1) {
                                    out.write(buf, 0, len)
                                    if (out.size() >= maxBytes) break
                                }
                                return@runCatching out.toByteArray()
                            }
                            entry = sevenZ.nextEntry
                        }
                    }
                    error("Entry tidak ditemukan di 7z")
                }
                else -> {
                    openArchiveStream(archiveFile, format)?.use { ais ->
                        var currentEntry: ArchiveEntry? = ais.nextEntry
                        while (currentEntry != null) {
                            val norm = currentEntry.name.replace('\\', '/').trim('/')
                            if (!currentEntry.isDirectory && norm == targetNorm && ais.canReadEntryData(currentEntry)) {
                                val out = java.io.ByteArrayOutputStream()
                                val buf = ByteArray(8192)
                                var len: Int
                                while (ais.read(buf).also { len = it } != -1) {
                                    out.write(buf, 0, len)
                                    if (out.size() >= maxBytes) break
                                }
                                return@runCatching out.toByteArray()
                            }
                            currentEntry = ais.nextEntry
                        }
                    }
                    error("Entry tidak ditemukan di arsip")
                }
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}

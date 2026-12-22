package com.firdian.winfilemanager

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.io.outputstream.ZipOutputStream as Zip4jOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile

enum class CompressFormat(val label: String, val ext: String) {
    ZIP("ZIP", ".zip"),
    SEVEN_Z("7Z", ".7z")
}

enum class ZipCompressionLevel(
    val label: String,
    val method: CompressionMethod,
    val level: CompressionLevel
) {
    STORE("Store (Tanpa kompresi)", CompressionMethod.STORE, CompressionLevel.NO_COMPRESSION),
    FAST("Cepat", CompressionMethod.DEFLATE, CompressionLevel.FAST),
    NORMAL("Normal", CompressionMethod.DEFLATE, CompressionLevel.NORMAL),
    MAXIMUM("Maksimal", CompressionMethod.DEFLATE, CompressionLevel.MAXIMUM),
    ULTRA("Ultra", CompressionMethod.DEFLATE, CompressionLevel.ULTRA)
}

data class ZipCompressOptions(
    val password: String? = null,
    val level: ZipCompressionLevel = ZipCompressionLevel.NORMAL,
    val splitSizeBytes: Long = 0L // 0 = satu file, >= 65536 = split archive (.z01, .z02, ..., .zip)
)

/** Cek header magic RAR5: 52 61 72 21 1A 07 01 00 */
fun isRar5Archive(file: File): Boolean {
    if (!file.isFile || !file.extension.equals("rar", ignoreCase = true)) return false
    return try {
        val header = ByteArray(8)
        FileInputStream(file).use { fis ->
            val read = fis.read(header)
            if (read < 8) return false
        }
        val rar5Sig = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        header.contentEquals(rar5Sig)
    } catch (_: Exception) {
        false
    }
}

/** Cek apakah arsip ZIP memiliki enkripsi menggunakan zip4j. */
fun isEncryptedZipSafe(file: File): Boolean {
    if (!file.isFile || !file.extension.equals("zip", ignoreCase = true)) return false
    return try {
        net.lingala.zip4j.ZipFile(file).use { it.isEncrypted }
    } catch (_: Exception) {
        false
    }
}

/** Cek apakah arsip ZIP merupakan arsip terpecah (split .z01/.zip). */
fun isSplitZipArchive(file: File): Boolean {
    if (!file.isFile || !file.extension.equals("zip", ignoreCase = true)) return false
    return try {
        net.lingala.zip4j.ZipFile(file).use { it.isSplitArchive }
    } catch (_: Exception) {
        false
    }
}

/** Daftar seluruh file bagian split ZIP (.z01, .z02, ..., .zip) untuk pembersihan atau info. */
fun listSplitParts(outputZip: File): List<File> {
    val parent = outputZip.parentFile ?: return listOf(outputZip)
    val base = outputZip.nameWithoutExtension
    val parts = mutableListOf<File>()
    var i = 1
    while (i <= 999) {
        val ext = String.format("z%02d", i)
        val p = File(parent, "$base.$ext")
        if (p.exists()) {
            parts.add(p)
            i++
        } else {
            break
        }
    }
    if (outputZip.exists()) parts.add(outputZip)
    return parts
}

private fun deleteZipAndParts(outputZip: File) {
    listSplitParts(outputZip).forEach { part ->
        try {
            part.delete()
        } catch (_: Exception) {
        }
    }
    try {
        outputZip.delete()
    } catch (_: Exception) {
    }
}

/**
 * Kompres file/folder ke ZIP menggunakan zip4j:
 * - Mendukung enkripsi AES-256 (jika password diisi)
 * - Mendukung pilihan level kompresi (Store/Fast/Normal/Maximum/Ultra)
 * - Mendukung split archive (splitSizeBytes >= 64 KB)
 */
suspend fun compressToZipAdvanced(
    files: List<File>,
    outputZip: File,
    options: ZipCompressOptions = ZipCompressOptions(),
    onProgress: (Float, String) -> Unit = { _, _ -> }
): Boolean = withContext(Dispatchers.IO) {
    try {
        val passwordChars = options.password?.takeIf { it.isNotEmpty() }?.toCharArray()
        val splitLen = if (options.splitSizeBytes >= 65536L) options.splitSizeBytes else -1L
        val entries = mutableListOf<Pair<File, String>>()

        fun collect(file: File, entryName: String) {
            ensureActive()
            if (file.canonicalPath == outputZip.canonicalPath) return
            if (file.isDirectory) {
                val children = file.listFiles() ?: emptyArray()
                if (children.isEmpty()) {
                    entries.add(file to "$entryName/")
                } else {
                    children.sortedBy { it.name.lowercase() }.forEach { child ->
                        collect(child, "$entryName/${child.name}")
                    }
                }
            } else if (file.isFile) {
                entries.add(file to entryName)
            }
        }

        files.forEach { f ->
            if (f.exists()) collect(f, f.name)
        }

        if (entries.isEmpty()) return@withContext false
        val totalBytes = entries.sumOf { if (it.first.isFile) it.first.length() else 0L }.coerceAtLeast(1L)
        var writtenBytes = 0L
        val buf = ByteArray(16 * 1024)

        val stream = if (splitLen > 0L) {
            // SplitOutputStream milik zip4j menulis .z01, .z02, ..., .zip secara otomatis
            val splitClass = Class.forName("net.lingala.zip4j.io.outputstream.SplitOutputStream")
            val ctor = splitClass.getConstructor(File::class.java, Long::class.javaPrimitiveType)
            val splitOut = ctor.newInstance(outputZip, splitLen) as java.io.OutputStream
            Zip4jOutputStream(splitOut, passwordChars)
        } else {
            Zip4jOutputStream(FileOutputStream(outputZip), passwordChars)
        }

        stream.use { zos ->
            entries.forEachIndexed { idx, (file, entryName) ->
                ensureActive()
                val params = ZipParameters().apply {
                    fileNameInZip = entryName
                    if (file.isDirectory) {
                        compressionMethod = CompressionMethod.STORE
                        compressionLevel = CompressionLevel.NO_COMPRESSION
                        isEncryptFiles = false
                    } else {
                        compressionMethod = options.level.method
                        compressionLevel = options.level.level
                        if (passwordChars != null) {
                            isEncryptFiles = true
                            encryptionMethod = EncryptionMethod.AES
                            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                        }
                        if (options.level.method == CompressionMethod.STORE) {
                            entrySize = file.length()
                        }
                    }
                }

                onProgress(
                    if (totalBytes > 1L) writtenBytes.toFloat() / totalBytes.toFloat() else idx.toFloat() / entries.size,
                    file.name
                )
                zos.putNextEntry(params)
                if (file.isFile) {
                    FileInputStream(file).use { fis ->
                        var read: Int
                        while (fis.read(buf).also { read = it } != -1) {
                            ensureActive()
                            zos.write(buf, 0, read)
                            writtenBytes += read
                            if (totalBytes > 1L && (writtenBytes and 0x3FFFFL) < buf.size) {
                                onProgress((writtenBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f), file.name)
                            }
                        }
                    }
                }
                zos.closeEntry()
            }
        }
        onProgress(1f, outputZip.name)
        true
    } catch (e: CancellationException) {
        deleteZipAndParts(outputZip)
        throw e
    } catch (_: Exception) {
        deleteZipAndParts(outputZip)
        false
    }
}

@Composable
fun CompressArchiveDialog(
    initialName: String,
    targetCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (name: String, format: CompressFormat, options: ZipCompressOptions) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var format by remember { mutableStateOf(CompressFormat.ZIP) }
    var level by remember { mutableStateOf(ZipCompressionLevel.NORMAL) }
    var usePassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var useSplit by remember { mutableStateOf(false) }
    var splitPresetMb by remember { mutableStateOf(100) } // 0 = custom
    var customSplitMb by remember { mutableStateOf("25") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Kompres Arsip ($targetCount item)", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Mendukung enkripsi AES-256, level kompresi & split ZIP", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Nama arsip") },
                    placeholder = { Text("archive") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Format", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompressFormat.values().forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt; errorMsg = null },
                            label = { Text(fmt.label, fontSize = 12.sp) }
                        )
                    }
                }

                if (format == CompressFormat.ZIP) {
                    Text("Level kompresi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ZipCompressionLevel.STORE to "Store",
                            ZipCompressionLevel.FAST to "Cepat",
                            ZipCompressionLevel.NORMAL to "Normal",
                            ZipCompressionLevel.ULTRA to "Ultra"
                        ).forEach { (lv, short) ->
                            FilterChip(
                                selected = level == lv,
                                onClick = { level = lv },
                                label = { Text(short, fontSize = 11.sp) }
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Enkripsi Password (AES-256)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("Lindungi isi ZIP dengan password", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                        }
                        Switch(checked = usePassword, onCheckedChange = { usePassword = it; errorMsg = null })
                    }

                    if (usePassword) {
                        val vis = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; errorMsg = null },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = vis,
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Tampilkan password"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; errorMsg = null },
                            label = { Text("Konfirmasi password") },
                            singleLine = true,
                            visualTransformation = vis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Pecah arsip (Split ZIP)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Buat bagian .z01, .z02, ..., .zip", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Switch(checked = useSplit, onCheckedChange = { useSplit = it; errorMsg = null })
                    }

                    if (useSplit) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(10 to "10 MB", 50 to "50 MB", 100 to "100 MB", 500 to "500 MB", 0 to "Custom").forEach { (mb, label) ->
                                FilterChip(
                                    selected = splitPresetMb == mb,
                                    onClick = { splitPresetMb = mb; errorMsg = null },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }
                        if (splitPresetMb == 0) {
                            OutlinedTextField(
                                value = customSplitMb,
                                onValueChange = { s -> customSplitMb = s.filter { it.isDigit() }; errorMsg = null },
                                label = { Text("Ukuran per bagian (MB, min. 1)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Format 7Z memakai kompresi LZMA2 bawaan. Untuk enkripsi AES-256 dan split archive, pilih format ZIP.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                errorMsg?.let {
                    Text(it, fontSize = 11.sp, color = Color(0xFFE53935), fontWeight = FontWeight.Medium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val raw = name.trim().ifEmpty { "archive" }
                val stem = when {
                    raw.lowercase().endsWith(".zip") -> raw.dropLast(4)
                    raw.lowercase().endsWith(".7z") -> raw.dropLast(3)
                    else -> raw
                }
                if (!isValidFileName(stem)) {
                    errorMsg = "Nama arsip tidak valid"
                    return@Button
                }
                if (format == CompressFormat.ZIP && usePassword) {
                    if (password.isEmpty()) {
                        errorMsg = "Password tidak boleh kosong"
                        return@Button
                    }
                    if (password != confirmPassword) {
                        errorMsg = "Konfirmasi password tidak cocok"
                        return@Button
                    }
                }
                val splitBytes = if (format == CompressFormat.ZIP && useSplit) {
                    val mb = if (splitPresetMb > 0) splitPresetMb else customSplitMb.toIntOrNull() ?: 0
                    if (mb < 1) {
                        errorMsg = "Ukuran split minimal 1 MB"
                        return@Button
                    }
                    mb.toLong() * 1024L * 1024L
                } else 0L

                val options = ZipCompressOptions(
                    password = if (format == CompressFormat.ZIP && usePassword) password else null,
                    level = level,
                    splitSizeBytes = splitBytes
                )
                onConfirm(stem, format, options)
            }) {
                Text("Buat ${format.label}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

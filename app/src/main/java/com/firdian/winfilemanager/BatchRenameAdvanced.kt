package com.firdian.winfilemanager

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RenameCaseMode(val label: String) {
    KEEP("Asli"),
    LOWER("kecil"),
    UPPER("BESAR"),
    TITLE("Title Case")
}

data class BatchRenameSpec(
    val template: String = "{name}",
    val findText: String = "",
    val replaceText: String = "",
    val useRegex: Boolean = false,
    val caseSensitive: Boolean = false,
    val prefix: String = "",
    val suffix: String = "",
    val caseMode: RenameCaseMode = RenameCaseMode.KEEP,
    val overrideExtension: String = "",
    val startNumber: Int = 1,
    val stepNumber: Int = 1,
    val padDigits: Int = 2
)

data class BatchRenamePreviewItem(
    val file: File,
    val oldName: String,
    val newName: String,
    val conflict: Boolean,
    val invalid: Boolean,
    val unchanged: Boolean
)

private fun toTitleCase(input: String): String {
    val sb = StringBuilder(input.length)
    var capNext = true
    for (ch in input) {
        if (ch.isLetterOrDigit()) {
            sb.append(if (capNext) ch.uppercaseChar() else ch.lowercaseChar())
            capNext = false
        } else {
            sb.append(ch)
            capNext = ch == ' ' || ch == '_' || ch == '-' || ch == '.'
        }
    }
    return sb.toString()
}

/** Menghitung pratinjau hasil Batch Rename beserta validasi konflik & nama tidak valid. */
fun computeBatchRenamePreview(
    files: List<File>,
    spec: BatchRenameSpec
): Pair<List<BatchRenamePreviewItem>, String?> {
    val sorted = files.sortedWith { a, b -> naturalCompare(a.name, b.name) }
    val dateFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    var regexError: String? = null
    val compiledRegex = if (spec.useRegex && spec.findText.isNotEmpty()) {
        try {
            val opts = if (spec.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(spec.findText, opts)
        } catch (e: Exception) {
            regexError = "Regex tidak valid: ${e.message?.substringBefore('\n') ?: "error"}"
            null
        }
    } else null

    val step = spec.stepNumber.coerceAtLeast(1)
    val pad = spec.padDigits.coerceIn(1, 6)

    val proposed = sorted.mapIndexed { idx, file ->
        val origName = file.name
        val dot = if (!file.isDirectory) origName.lastIndexOf('.') else -1
        val base = if (dot > 0) origName.substring(0, dot) else origName
        val origExt = if (dot > 0) origName.substring(dot + 1) else ""
        val num = spec.startNumber + idx * step
        val numStr = num.toString().padStart(pad, '0')
        val dateStr = dateFmt.format(Date(file.lastModified()))

        var stem = spec.template
            .ifBlank { "{name}" }
            .replace("{name}", base)
            .replace("{ext}", origExt)
            .replace("{date}", dateStr)
            .replace("{nnn}", num.toString().padStart(3, '0'))
            .replace("{nn}", num.toString().padStart(2, '0'))
            .replace("{n}", numStr)

        if (spec.findText.isNotEmpty()) {
            stem = when {
                spec.useRegex && compiledRegex != null -> {
                    try { compiledRegex.replace(stem, spec.replaceText) } catch (_: Exception) { stem }
                }
                !spec.useRegex -> stem.replace(spec.findText, spec.replaceText, ignoreCase = !spec.caseSensitive)
                else -> stem
            }
        }

        stem = "${spec.prefix}$stem${spec.suffix}"
        stem = when (spec.caseMode) {
            RenameCaseMode.KEEP -> stem
            RenameCaseMode.LOWER -> stem.lowercase(Locale.getDefault())
            RenameCaseMode.UPPER -> stem.uppercase(Locale.getDefault())
            RenameCaseMode.TITLE -> toTitleCase(stem)
        }

        val finalExt = if (file.isDirectory) {
            ""
        } else {
            val ov = spec.overrideExtension.trim().trimStart('.')
            val rawExt = if (ov.isNotEmpty()) ov else origExt
            if (rawExt.isEmpty()) "" else when (spec.caseMode) {
                RenameCaseMode.LOWER -> ".$rawExt".lowercase(Locale.getDefault())
                RenameCaseMode.UPPER -> ".$rawExt".uppercase(Locale.getDefault())
                else -> ".$rawExt"
            }
        }

        val newName = "$stem$finalExt"
        Triple(file, origName, newName)
    }

    // Deteksi duplikat antar target baru di folder yang sama
    val targetCounts = HashMap<String, Int>()
    proposed.forEach { (file, _, newName) ->
        val key = "${file.parentFile?.absolutePath ?: ""}/${newName.lowercase(Locale.getDefault())}"
        targetCounts[key] = (targetCounts[key] ?: 0) + 1
    }
    val sourcePaths = sorted.map { it.absolutePath.lowercase(Locale.getDefault()) }.toSet()

    val items = proposed.map { (file, oldName, newName) ->
        val unchanged = oldName == newName
        val invalid = !isValidFileName(newName)
        val key = "${file.parentFile?.absolutePath ?: ""}/${newName.lowercase(Locale.getDefault())}"
        val dupInBatch = (targetCounts[key] ?: 0) > 1
        val dest = File(file.parentFile, newName)
        val existsOutsideBatch = !unchanged && dest.exists() && dest.absolutePath.lowercase(Locale.getDefault()) !in sourcePaths
        BatchRenamePreviewItem(
            file = file,
            oldName = oldName,
            newName = newName,
            conflict = dupInBatch || existsOutsideBatch,
            invalid = invalid,
            unchanged = unchanged
        )
    }
    return items to regexError
}

/**
 * Rename dua tahap (via nama sementara) agar pergeseran nomor seperti `1->2, 2->3`
 * tidak pernah gagal atau saling menimpa.
 */
fun executeSafeBatchRename(preview: List<BatchRenamePreviewItem>): List<Pair<File, File>> {
    val actionable = preview.filter { !it.unchanged && !it.invalid && !it.conflict && it.file.exists() }
    if (actionable.isEmpty()) return emptyList()

    val stamp = System.currentTimeMillis()
    val staged = mutableListOf<Triple<File, File, File>>() // (original, temp, final)
    for ((idx, item) in actionable.withIndex()) {
        val parent = item.file.parentFile ?: continue
        val temp = File(parent, ".fm_rename_${stamp}_$idx.tmp")
        val finalFile = File(parent, item.newName)
        if (!temp.exists() && item.file.renameTo(temp)) {
            staged.add(Triple(item.file, temp, finalFile))
        }
    }

    val completed = mutableListOf<Pair<File, File>>()
    for ((orig, temp, finalFile) in staged) {
        if (!finalFile.exists() && temp.renameTo(finalFile)) {
            completed.add(orig to finalFile)
        } else {
            // Rollback ke nama asli jika tahap 2 gagal
            temp.renameTo(orig)
        }
    }
    return completed
}

@Composable
fun AdvancedBatchRenameDialog(
    targets: List<File>,
    onDismiss: () -> Unit,
    onApply: (List<Pair<File, File>>) -> Unit
) {
    var template by remember { mutableStateOf("{name}") }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var caseSensitive by remember { mutableStateOf(false) }
    var prefix by remember { mutableStateOf("") }
    var suffix by remember { mutableStateOf("") }
    var caseMode by remember { mutableStateOf(RenameCaseMode.KEEP) }
    var overrideExt by remember { mutableStateOf("") }
    var startNumText by remember { mutableStateOf("1") }
    var stepNumText by remember { mutableStateOf("1") }
    var padDigits by remember { mutableStateOf(2) }

    val spec = remember(
        template, findText, replaceText, useRegex, caseSensitive,
        prefix, suffix, caseMode, overrideExt, startNumText, stepNumText, padDigits
    ) {
        BatchRenameSpec(
            template = template,
            findText = findText,
            replaceText = replaceText,
            useRegex = useRegex,
            caseSensitive = caseSensitive,
            prefix = prefix,
            suffix = suffix,
            caseMode = caseMode,
            overrideExtension = overrideExt,
            startNumber = startNumText.toIntOrNull() ?: 1,
            stepNumber = stepNumText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            padDigits = padDigits
        )
    }

    val (preview, regexError) = remember(targets, spec) { computeBatchRenamePreview(targets, spec) }
    val readyCount = preview.count { !it.unchanged && !it.invalid && !it.conflict }
    val problemCount = preview.count { it.invalid || it.conflict }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth().fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Batch Rename (${targets.size} item)", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "$readyCount siap diubah" + if (problemCount > 0) " • $problemCount konflik/tidak valid" else "",
                                fontSize = 11.sp,
                                color = if (problemCount > 0) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Tutup") }
                    }
                    HorizontalDivider()

                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = template,
                            onValueChange = { template = it },
                            label = { Text("Pola nama (tanpa ekstensi)") },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("{name}", "{n}", "{nn}", "{nnn}", "{date}", "File_{nn}").forEach { tok ->
                                AssistChip(
                                    onClick = { template = if (tok == "File_{nn}") tok else "$template$tok" },
                                    label = { Text(tok, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = suffix, onValueChange = { suffix = it }, label = { Text("Suffix") }, singleLine = true, modifier = Modifier.weight(1f))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = findText, onValueChange = { findText = it }, label = { Text("Cari") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = replaceText, onValueChange = { replaceText = it }, label = { Text("Ganti dengan") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = useRegex, onClick = { useRegex = !useRegex }, label = { Text("Regex", fontSize = 11.sp) })
                            FilterChip(selected = caseSensitive, onClick = { caseSensitive = !caseSensitive }, label = { Text("Case sensitive", fontSize = 11.sp) })
                        }
                        regexError?.let { Text(it, fontSize = 11.sp, color = Color(0xFFE53935)) }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = startNumText, onValueChange = { startNumText = it.filter(Char::isDigit).take(6) }, label = { Text("Mulai") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            OutlinedTextField(value = stepNumText, onValueChange = { stepNumText = it.filter(Char::isDigit).take(4) }, label = { Text("Loncat") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            OutlinedTextField(value = overrideExt, onValueChange = { overrideExt = it.trim().trimStart('.') }, label = { Text("Ekstensi baru") }, singleLine = true, modifier = Modifier.weight(1f))
                        }

                        Text("Format huruf & digit nomor", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RenameCaseMode.values().forEach { cm ->
                                FilterChip(selected = caseMode == cm, onClick = { caseMode = cm }, label = { Text(cm.label, fontSize = 11.sp) })
                            }
                            listOf(1, 2, 3, 4).forEach { p ->
                                FilterChip(selected = padDigits == p, onClick = { padDigits = p }, label = { Text("Pad $p", fontSize = 11.sp) })
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Pratinjau (${preview.size} item)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp)
                        ) {
                            LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(preview, key = { it.file.absolutePath }) { item ->
                                    val statusColor = when {
                                        item.invalid || item.conflict -> Color(0xFFE53935)
                                        item.unchanged -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                        else -> Color(0xFF2E7D32)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (item.invalid || item.conflict) Color(0xFFE53935).copy(alpha = 0.08f) else Color.Transparent,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .padding(vertical = 3.dp, horizontal = 4.dp)
                                    ) {
                                        Text(item.oldName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "→ ${item.newName}" + when {
                                                item.invalid -> "  [nama tidak valid]"
                                                item.conflict -> "  [konflik nama]"
                                                item.unchanged -> "  [tidak berubah]"
                                                else -> ""
                                            },
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Medium,
                                            color = statusColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) { Text("Batal") }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = readyCount > 0 && regexError == null,
                            onClick = {
                                val pairs = executeSafeBatchRename(preview)
                                onApply(pairs)
                            }
                        ) {
                            Text("Terapkan ($readyCount)")
                        }
                    }
                }
            }
        }
    }
}

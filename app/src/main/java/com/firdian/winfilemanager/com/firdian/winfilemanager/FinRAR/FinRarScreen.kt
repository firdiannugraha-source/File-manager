package com.firdian.winfilemanager.finrar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinRarScreen(
    archiveFile: File,
    onDismiss: () -> Unit,
    onExtracted: (File) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf<ArchiveSummary?>(null) }
    var allEntries by remember { mutableStateOf<List<FinRarEntry>>(emptyList()) }
    var currentPath by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isLoading by remember { mutableStateOf(true) }
    var isExtracting by remember { mutableStateOf(false) }
    var progressLabel by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showInfoDialog by remember { mutableStateOf(false) }

    LaunchedEffect(archiveFile) {
        isLoading = true
        statusMessage = null
        currentPath = ""
        selectedPaths = emptySet()
        try {
            val (sum, entries) = FinRarEngine.inspectArchive(archiveFile)
            summary = sum
            allEntries = entries
        } catch (e: Exception) {
            statusMessage = "Gagal membuka arsip: ${e.message ?: "error tidak diketahui"}"
        } finally {
            isLoading = false
        }
    }

    val visibleEntries = remember(allEntries, currentPath, searchQuery) {
        FinRarEngine.entriesAtPath(allEntries, currentPath, searchQuery)
    }

    fun triggerExtract(extractToSubfolder: Boolean) {
        if (isExtracting) return
        val baseDir = archiveFile.parentFile ?: File("/sdcard/Download")
        val destDir = if (extractToSubfolder) {
            File(baseDir, archiveFile.nameWithoutExtension)
        } else {
            baseDir
        }

        scope.launch {
            isExtracting = true
            statusMessage = null
            val result = FinRarEngine.extractEntries(
                archiveFile = archiveFile,
                destinationDir = destDir,
                selectedPaths = selectedPaths.ifEmpty { null },
                onProgress = { item -> progressLabel = item }
            )
            isExtracting = false
            progressLabel = ""
            result.onSuccess { out ->
                statusMessage = "Berhasil diekstrak ke: ${out.absolutePath}"
                onExtracted(out)
            }.onFailure { err ->
                statusMessage = "Gagal ekstrak: ${err.message}"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "FinRAR",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = archiveFile.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium
                        )
                        summary?.let { s ->
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.extraSmall
                            ) {
                                Text(
                                    text = s.format.label,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Tutup FinRAR")
                    }
                }
            )
        },
        bottomBar = {
            val selectedSize = allEntries
                .filter { !it.isDirectory && it.fullPath in selectedPaths }
                .sumOf { it.size }
            val displaySize = if (selectedPaths.isNotEmpty()) selectedSize else (summary?.totalUncompressedBytes ?: 0L)

            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedPaths.isNotEmpty()) {
                            "${selectedPaths.size} item dipilih"
                        } else {
                            "${summary?.totalFiles ?: 0} file, ${summary?.totalFolders ?: 0} folder"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Ukuran: ${FinRarEngine.formatBytes(displaySize)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WinRarToolButton(
                    icon = Icons.AutoMirrored.Filled.DriveFileMove,
                    label = "Extract To",
                    onClick = { triggerExtract(extractToSubfolder = true) }
                )
                WinRarToolButton(
                    icon = Icons.Default.Unarchive,
                    label = "Extract Here",
                    onClick = { triggerExtract(extractToSubfolder = false) }
                )
                WinRarToolButton(
                    icon = Icons.Default.SelectAll,
                    label = if (selectedPaths.isEmpty()) "Select All" else "Clear",
                    onClick = {
                        selectedPaths = if (selectedPaths.isEmpty()) {
                            visibleEntries.map { it.fullPath }.toSet()
                        } else {
                            emptySet()
                        }
                    }
                )
                WinRarToolButton(
                    icon = Icons.Default.Info,
                    label = "Info",
                    onClick = { showInfoDialog = true }
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (currentPath.isNotEmpty()) {
                            currentPath = currentPath.substringBeforeLast('/', missingDelimiterValue = "")
                        }
                    },
                    enabled = currentPath.isNotEmpty()
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Folder Sebelumnya")
                }

                val pathDisplay = if (currentPath.isEmpty()) {
                    "FinRAR:\\${archiveFile.name}"
                } else {
                    "FinRAR:\\${archiveFile.name}\\${currentPath.replace('/', '\\')}"
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = pathDisplay,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true,
                placeholder = { Text("Cari file di dalam arsip...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Name",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Size",
                    modifier = Modifier.width(72.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Ratio",
                    modifier = Modifier.width(52.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (isExtracting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Mengekstrak: $progressLabel",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            statusMessage?.let { msg ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = msg,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (visibleEntries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Arsip kosong atau tidak ada item cocok.", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(visibleEntries, key = { it.fullPath }) { item ->
                        val isChecked = item.fullPath in selectedPaths
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isChecked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    if (item.isDirectory && searchQuery.isBlank()) {
                                        currentPath = item.fullPath
                                    } else {
                                        selectedPaths = if (isChecked) {
                                            selectedPaths - item.fullPath
                                        } else {
                                            selectedPaths + item.fullPath
                                        }
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selectedPaths = if (checked) {
                                        selectedPaths + item.fullPath
                                    } else {
                                        selectedPaths - item.fullPath
                                    }
                                }
                            )
                            Icon(
                                imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                                contentDescription = null,
                                tint = if (item.isDirectory) Color(0xFFEAB308) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = item.name,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (item.isDirectory) "" else FinRarEngine.formatBytes(item.size),
                                modifier = Modifier.width(72.dp),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1
                            )
                            Text(
                                text = if (item.isDirectory || item.ratioPercent == 0) "-" else "${item.ratioPercent}%",
                                modifier = Modifier.width(52.dp),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (showInfoDialog && summary != null) {
        val s = summary!!
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Informasi Arsip — FinRAR") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nama: ${s.file.name}")
                    Text("Format: ${s.format.label}")
                    Text("Total File: ${s.totalFiles}")
                    Text("Total Folder: ${s.totalFolders}")
                    Text("Ukuran Asli: ${FinRarEngine.formatBytes(s.totalUncompressedBytes)}")
                    Text("Ukuran File Arsip: ${FinRarEngine.formatBytes(s.file.length())}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }
}

@Composable
private fun WinRarToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

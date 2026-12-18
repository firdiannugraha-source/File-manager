package com.firdian.winfilemanager.finrar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.graphics.BitmapFactory
import android.os.Environment
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WinSurfaceBg = Color(0xFFF0F0F0)
private val WinHeaderGray = Color(0xFFE4E4E4)
private val WinBorderGray = Color(0xFFA0A0A0)
private val WinDarkText = Color(0xFF1A1A1A)
private val WinMutedText = Color(0xFF555555)
private val WinSelectBlue = Color(0xFF0078D7)
private val WinSelectSubtle = Color(0xFFD9ECFF)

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
    var selectedPath by remember { mutableStateOf<String?>(null) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isExtracting by remember { mutableStateOf(false) }
    var progressLabel by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showExtractDialog by remember { mutableStateOf(false) }
    var extractToSubfolder by remember { mutableStateOf(true) }
    var customFolderInput by remember { mutableStateOf("") }
    var showHelpDialog by remember { mutableStateOf(false) }
    var previewEntry by remember { mutableStateOf<FinRarEntry?>(null) }
    var previewBytes by remember { mutableStateOf<ByteArray?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var isLoadingPreview by remember { mutableStateOf(false) }
    var nestedArchiveFile by remember { mutableStateOf<File?>(null) }

    val dateFormatter = remember { SimpleDateFormat("MM/dd/yyyy HH:mm", Locale.US) }

    LaunchedEffect(archiveFile) {
        isLoading = true
        statusMessage = null
        currentPath = ""
        selectedPath = null
        selectedPaths = emptySet()
        try {
            val (sum, entries) = FinRarEngine.inspectArchive(archiveFile)
            summary = sum
            allEntries = entries
            statusMessage = "Ready"
        } catch (e: Exception) {
            statusMessage = "Gagal membuka arsip: ${e.message ?: "error tidak diketahui"}"
        } finally {
            isLoading = false
        }
    }

    val visibleEntries = remember(allEntries, currentPath, searchQuery) {
        FinRarEngine.entriesAtPath(allEntries, currentPath, searchQuery)
    }

    fun navigateUp() {
        selectedPath = null
        if (currentPath.isEmpty()) {
            onDismiss()
        } else {
            val idx = currentPath.lastIndexOf('/')
            currentPath = if (idx >= 0) currentPath.substring(0, idx) else ""
        }
    }

    fun startExtractWithPath(toSubfolder: Boolean, customFolderName: String = "") {
        if (isExtracting) return
        val baseDir = archiveFile.parentFile ?: File("/sdcard/Download")
        val trimmedCustom = customFolderName.trim().trim('/', '\\')
        val destDir = when {
            trimmedCustom.isNotEmpty() -> {
                val candidate = File(trimmedCustom)
                if (candidate.isAbsolute) candidate else File(baseDir, trimmedCustom)
            }
            toSubfolder -> File(baseDir, archiveFile.nameWithoutExtension)
            else -> baseDir
        }
        val targets = when {
            selectedPaths.isNotEmpty() -> selectedPaths
            selectedPath != null -> setOf(selectedPath!!)
            else -> null
        }

        scope.launch {
            isExtracting = true
            statusMessage = "Extracting..."
            val result = FinRarEngine.extractEntries(
                archiveFile = archiveFile,
                destinationDir = destDir,
                selectedPaths = targets,
                onProgress = { item -> progressLabel = item }
            )
            isExtracting = false
            progressLabel = ""
            result.onSuccess { out ->
                statusMessage = "Extracted to ${out.name}"
                onExtracted(out)
            }.onFailure { err ->
                statusMessage = "Extract failed: ${err.message}"
            }
        }
    }

    fun openEntryViewer(entry: FinRarEntry) {
        previewEntry = entry
        previewBytes = null
        previewError = null
        isLoadingPreview = true
        scope.launch {
            val res = FinRarEngine.readEntryBytes(archiveFile, entry.fullPath)
            isLoadingPreview = false
            res.onSuccess { bytes ->
                previewBytes = bytes
                val lower = entry.name.lowercase(Locale.ROOT)
                if (lower.endsWith(".zip") || lower.endsWith(".tar") || lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".7z")) {
                    val cacheSub = File(File(archiveFile.parentFile ?: File("/sdcard/Download"), ".finrar_cache"), entry.name)
                    cacheSub.parentFile?.mkdirs()
                    cacheSub.writeBytes(bytes)
                    nestedArchiveFile = cacheSub
                }
            }.onFailure { err ->
                previewError = err.message ?: "Gagal membaca isi file"
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = WinSurfaceBg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Classic Window Title Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFF7A2E8E),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "R",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = archiveFile.name,
                    color = WinDarkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = WinDarkText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Color(0xFFD0D0D0))

            // 3. Classic Toolbar Icons (Extract To, Test, View, Find, Info, Select)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WinSurfaceBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WinToolbarButton(
                    icon = Icons.Default.FolderZip,
                    iconTint = Color(0xFF1E6BB8),
                    label = "Extract To",
                    onClick = { extractToSubfolder = true; customFolderInput = archiveFile.nameWithoutExtension; showExtractDialog = true }
                )
                WinToolbarButton(
                    icon = Icons.Default.MenuBook,
                    iconTint = Color(0xFF2E7D32),
                    label = "View",
                    onClick = {
                        val target = allEntries.firstOrNull { it.fullPath == selectedPath }
                            ?: visibleEntries.firstOrNull { !it.isDirectory }
                        if (target != null) {
                            if (target.isDirectory) {
                                currentPath = target.fullPath
                                selectedPath = null
                            } else {
                                openEntryViewer(target)
                            }
                        }
                    }
                )
                WinToolbarButton(
                    icon = Icons.Default.Search,
                    iconTint = Color(0xFF1565C0),
                    label = "Find",
                    onClick = { showSearchBar = !showSearchBar }
                )
                WinToolbarButton(
                    icon = Icons.Default.Info,
                    iconTint = Color(0xFF0277BD),
                    label = "Info",
                    onClick = { showInfoDialog = true }
                )
                WinToolbarButton(
                    icon = Icons.Default.SelectAll,
                    iconTint = Color(0xFF6A1B9A),
                    label = "Select All",
                    onClick = {
                        val filePaths = visibleEntries.filter { !it.isDirectory }.map { it.fullPath }.toSet()
                        selectedPaths = if (selectedPaths.containsAll(filePaths) && filePaths.isNotEmpty()) {
                            emptySet()
                        } else {
                            filePaths
                        }
                    }
                )
            }

            if (showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text("Find file in archive...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        IconButton(onClick = {
                            searchQuery = ""
                            showSearchBar = false
                        }) {
                            Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // 4. Up Arrow + Classic Address / Path Box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WinSurfaceBg)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White,
                    border = BorderStroke(1.dp, WinBorderGray),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .size(30.dp)
                        .clickable { navigateUp() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Up",
                            tint = WinDarkText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .background(Color.White)
                        .border(1.dp, WinBorderGray)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color(0xFF1976D2),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    val displayPath = if (currentPath.isEmpty()) {
                        archiveFile.absolutePath
                    } else {
                        "${archiveFile.absolutePath}\\${currentPath.replace('/', '\\')}"
                    }
                    Text(
                        text = displayPath,
                        color = WinDarkText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = WinMutedText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (isExtracting) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }

            // 5. Classic 4-Column List View (Name | Size | Type | Modified)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.White)
                    .border(1.dp, Color(0xFFD0D0D0))
            ) {
                // Table Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WinHeaderGray)
                        .border(0.5.dp, Color(0xFFC0C0C0))
                        .padding(vertical = 5.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Name",
                        color = WinDarkText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        modifier = Modifier.weight(1.45f)
                    )
                    Text(
                        text = "Size",
                        color = WinDarkText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        modifier = Modifier.weight(0.65f)
                    )
                    Text(
                        text = "Type",
                        color = WinDarkText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        modifier = Modifier.weight(1.05f)
                    )
                    Text(
                        text = "Modified",
                        color = WinDarkText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.95f)
                    )
                }

                if (isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        // Parent folder `..` row just like classic WinRAR
                        item(key = ".._parent") {
                            val isParentSelected = selectedPath == ".."
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isParentSelected) WinSelectBlue else Color.Transparent)
                                    .clickable {
                                        if (isParentSelected) {
                                            navigateUp()
                                        } else {
                                            selectedPath = ".."
                                        }
                                    }
                                    .padding(vertical = 4.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1.45f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = if (isParentSelected) Color.White else Color(0xFFE6B800),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "..",
                                        color = if (isParentSelected) Color.White else WinDarkText,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.weight(0.65f))
                                Text(
                                    text = "System Folder",
                                    color = if (isParentSelected) Color.White else WinDarkText,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.05f)
                                )
                                Spacer(Modifier.weight(0.95f))
                            }
                        }

                        items(visibleEntries, key = { it.fullPath }) { entry ->
                            val isHighlighted = selectedPath == entry.fullPath || entry.fullPath in selectedPaths
                            val rowBg = when {
                                selectedPath == entry.fullPath -> WinSelectBlue
                                entry.fullPath in selectedPaths -> WinSelectSubtle
                                else -> Color.Transparent
                            }
                            val textColor = if (selectedPath == entry.fullPath) Color.White else WinDarkText

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .clickable {
                                        if (entry.isDirectory) {
                                            if (selectedPath == entry.fullPath) {
                                                currentPath = entry.fullPath
                                                selectedPath = null
                                            } else {
                                                selectedPath = entry.fullPath
                                            }
                                        } else {
                                            if (selectedPath == entry.fullPath) {
                                                openEntryViewer(entry)
                                            } else {
                                                selectedPath = entry.fullPath
                                            }
                                        }
                                    }
                                    .padding(vertical = 4.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1.45f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (entry.isDirectory) {
                                            Icons.Default.Folder
                                        } else {
                                            Icons.AutoMirrored.Filled.InsertDriveFile
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            selectedPath == entry.fullPath -> Color.White
                                            entry.isDirectory -> Color(0xFFE6B800)
                                            else -> Color(0xFF607D8B)
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = entry.name,
                                        color = textColor,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = if (entry.isDirectory) "" else FinRarEngine.formatBytes(entry.size),
                                    color = if (selectedPath == entry.fullPath) Color.White else WinMutedText,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.65f)
                                )

                                Text(
                                    text = describeEntryType(entry),
                                    color = textColor,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.05f)
                                )

                                Text(
                                    text = dateFormatter.format(Date(entry.lastModifiedMs)),
                                    color = if (selectedPath == entry.fullPath) Color.White else WinMutedText,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.95f)
                                )
                            }
                        }
                    }
                }
            }

            // 6. Classic Split Status Bar at Bottom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WinSurfaceBg)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(24.dp)
                        .background(Color.White)
                        .border(1.dp, Color(0xFFC5C5C5))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = WinMutedText,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (progressLabel.isNotEmpty()) progressLabel else (statusMessage ?: "Ready"),
                        color = WinDarkText,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(6.dp))

                Row(
                    modifier = Modifier
                        .weight(1.3f)
                        .height(24.dp)
                        .background(Color.White)
                        .border(1.dp, Color(0xFFC5C5C5))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val s = summary
                    val summaryText = if (s != null) {
                        "Total ${s.totalUncompressedBytes} bytes in ${s.totalFiles} files"
                    } else {
                        "0 bytes in 0 files"
                    }
                    Text(
                        text = summaryText,
                        color = WinDarkText,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showExtractDialog) {
        val baseDir = archiveFile.parentFile ?: File(Environment.getExternalStorageDirectory(), "Download")
        var browseDir by remember(showExtractDialog) { mutableStateOf(baseDir) }
        val presets = remember {
            listOf(
                "Download" to File(Environment.getExternalStorageDirectory(), "Download"),
                "Documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                "Storage" to Environment.getExternalStorageDirectory(),
                "Folder Arsip" to baseDir
            )
        }
        val subDirs = remember(browseDir) {
            (browseDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: emptyList())
                .sortedBy { it.name.lowercase(Locale.ROOT) }
        }
        AlertDialog(
            onDismissRequest = { showExtractDialog = false },
            title = { Text("Extract To Folder", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        lazyItems(presets) { (label, dir) ->
                            FilterChip(
                                selected = browseDir.absolutePath == dir.absolutePath,
                                onClick = {
                                    browseDir = dir
                                    customFolderInput = dir.absolutePath
                                },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = browseDir.absolutePath,
                            fontSize = 11.sp,
                            color = WinMutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        browseDir.parentFile?.let { parent ->
                            TextButton(onClick = {
                                browseDir = parent
                                customFolderInput = parent.absolutePath
                            }) { Text("Up", fontSize = 11.sp) }
                        }
                    }

                    Surface(
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFD0D0D0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp)
                    ) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            subDirs.forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (customFolderInput == folder.absolutePath) WinSelectSubtle else Color.Transparent
                                        )
                                        .clickable {
                                            browseDir = folder
                                            customFolderInput = folder.absolutePath
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, null, tint = Color(0xFFE6B800), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(folder.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = extractToSubfolder,
                            onCheckedChange = { extractToSubfolder = it }
                        )
                        Text("Buat subfolder nama arsip di dalam tujuan", fontSize = 12.sp)
                    }

                    OutlinedTextField(
                        value = customFolderInput,
                        onValueChange = { customFolderInput = it },
                        singleLine = true,
                        label = { Text("Path tujuan ekstrak", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = customFolderInput.ifBlank { browseDir.absolutePath }
                    val target = if (extractToSubfolder) File(chosen, archiveFile.nameWithoutExtension) else File(chosen)
                    showExtractDialog = false
                    startExtractWithPath(false, target.absolutePath)
                }) { Text("Extract") }
            },
            dismissButton = {
                TextButton(onClick = { showExtractDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showInfoDialog && summary != null) {
        val s = summary!!
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Archive Information", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Name: ${s.file.name}", fontSize = 13.sp)
                    Text("Format: ${s.format.label}", fontSize = 13.sp)
                    Text("Files: ${s.totalFiles} | Folders: ${s.totalFolders}", fontSize = 13.sp)
                    Text("Packed size: ${FinRarEngine.formatBytes(s.totalPackedBytes)}", fontSize = 13.sp)
                    Text("Unpacked size: ${FinRarEngine.formatBytes(s.totalUncompressedBytes)}", fontSize = 13.sp)
                    Text("Path: ${s.file.absolutePath}", fontSize = 12.sp, color = WinMutedText)
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("OK") }
            }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("FinRAR Classic Help", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Tap 1x untuk memilih item, tap 2x (tap lagi saat terpilih) untuk membuka folder atau melihat info file. Gunakan Extract To untuk mengekstrak ke folder baru.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) { Text("OK") }
            }
        )
    }

    previewEntry?.let { item ->
        val lower = item.name.lowercase(Locale.ROOT)
        val isImage = lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") || lower.endsWith(".gif")
        val bitmap = remember(previewBytes, isImage) {
            if (isImage && previewBytes != null) {
                BitmapFactory.decodeByteArray(previewBytes, 0, previewBytes!!.size)?.asImageBitmap()
            } else null
        }
        AlertDialog(
            onDismissRequest = {
                previewEntry = null
                previewBytes = null
                previewError = null
            },
            title = { Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Type: ${describeEntryType(item)} • ${FinRarEngine.formatBytes(item.size)}",
                        fontSize = 11.sp,
                        color = WinMutedText
                    )
                    when {
                        isLoadingPreview -> {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(strokeWidth = 2.dp)
                            }
                        }
                        previewError != null -> {
                            Text("Error: $previewError", fontSize = 12.sp, color = Color(0xFFC62828))
                        }
                        bitmap != null -> {
                            Image(
                                bitmap = bitmap,
                                contentDescription = item.name,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)
                            )
                        }
                        previewBytes != null -> {
                            val textPreview = remember(previewBytes) {
                                String(previewBytes!!, Charsets.UTF_8)
                            }
                            Surface(
                                color = Color(0xFFF7F7F7),
                                border = BorderStroke(1.dp, Color(0xFFD0D0D0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = textPreview,
                                    fontSize = 11.sp,
                                    color = WinDarkText,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                nestedArchiveFile?.let { nested ->
                    TextButton(onClick = {
                        val f = nested
                        previewEntry = null
                        nestedArchiveFile = null
                        onExtracted(f)
                    }) { Text("Buka Arsip") }
                }
                TextButton(onClick = {
                    previewEntry = null
                    previewBytes = null
                    previewError = null
                    nestedArchiveFile = null
                }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun WinToolbarButton(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = WinDarkText,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun describeEntryType(entry: FinRarEntry): String {
    if (entry.isDirectory) return "File folder"
    val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
        "" -> "File"
        "ini", "cfg", "conf", "prop" -> "Configuration settings"
        "txt", "log", "md" -> "Text Document"
        "kt", "java", "xml", "json", "html", "js", "py" -> "${ext.uppercase(Locale.ROOT)} Source File"
        "png", "jpg", "jpeg", "webp", "gif" -> "${ext.uppercase(Locale.ROOT)} Image"
        "mp4", "mkv", "avi" -> "${ext.uppercase(Locale.ROOT)} Video"
        "mp3", "wav", "ogg" -> "${ext.uppercase(Locale.ROOT)} Audio"
        "apk" -> "Android Package"
        "zip", "rar", "7z", "tar", "gz" -> "${ext.uppercase(Locale.ROOT)} Archive"
        else -> "${ext.uppercase(Locale.ROOT)} File"
    }
}

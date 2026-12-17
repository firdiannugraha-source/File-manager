package com.firdian.winfilemanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.firdian.winfilemanager.ui.theme.WinFileManagerTheme
import kotlinx.coroutines.launch
import java.io.File

enum class ClipboardAction { COPY, MOVE }

data class FileClipboard(
    val file: File,
    val action: ClipboardAction
)

data class QuickAccessItem(
    val label: String,
    val icon: ImageVector,
    val dir: File
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Minta izin All Files Access di Android 11+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }

        setContent {
            var isDarkMode by remember { mutableStateOf(true) }
            WinFileManagerTheme(darkTheme = isDarkMode) {
                FileExplorerApp(
                    isDarkMode = isDarkMode,
                    onToggleTheme = { isDarkMode = !isDarkMode }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerApp(
    isDarkMode: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val rootDir = remember { Environment.getExternalStorageDirectory() }
    var currentDir by remember { mutableStateOf(rootDir) }
    var refreshTrigger by remember { mutableStateOf(0) }

    var isGridView by remember { mutableStateOf(false) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var clipboard by remember { mutableStateOf<FileClipboard?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var fileToDelete by remember { mutableStateOf<File?>(null) }
    var fileToRename by remember { mutableStateOf<File?>(null) }
    var renameText by remember { mutableStateOf("") }

    val quickAccessItems = remember {
        listOf(
            QuickAccessItem("Internal Storage", Icons.Rounded.PhoneAndroid, rootDir),
            QuickAccessItem("Downloads", Icons.Rounded.Download, File(rootDir, "Download")),
            QuickAccessItem("Documents", Icons.Rounded.Description, File(rootDir, "Documents")),
            QuickAccessItem("Pictures", Icons.Rounded.Image, File(rootDir, "Pictures")),
            QuickAccessItem("Videos", Icons.Rounded.VideoFile, File(rootDir, "Movies")),
            QuickAccessItem("Music", Icons.Rounded.AudioFile, File(rootDir, "Music"))
        )
    }

    val allFiles = remember(currentDir, refreshTrigger) {
        currentDir.listFiles()?.sortedWith(
            compareBy({ !it.isDirectory }, { it.name.lowercase() })
        ) ?: emptyList()
    }

    val displayedFiles = remember(allFiles, searchQuery) {
        if (searchQuery.isBlank()) allFiles
        else allFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    val storageInfo = remember(refreshTrigger) { getStorageSummary(rootDir) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(280.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 20.dp)
                    ) {
                        Icon(
                            Icons.Rounded.FolderCopy,
                            contentDescription = null,
                            tint = Color(0xFFFFCA28),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "File Explorer",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = "Quick Access",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
                    )

                    quickAccessItems.forEach { item ->
                        val isSelected = currentDir.absolutePath == item.dir.absolutePath
                        NavigationDrawerItem(
                            label = { Text(item.label, fontSize = 14.sp) },
                            icon = { Icon(item.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            selected = isSelected,
                            onClick = {
                                if (!item.dir.exists()) item.dir.mkdirs()
                                currentDir = item.dir
                                searchQuery = ""
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(vertical = 2.dp),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Text(
                        text = "Internal Storage",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { storageInfo.usedRatio },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${storageInfo.freeText} free of ${storageInfo.totalText}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 1. Top Command Bar (ala Windows 11)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Menu")
                }

                if (isSearchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search in folder...", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    )
                    IconButton(onClick = {
                        searchQuery = ""
                        isSearchActive = false
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Search")
                    }
                } else {
                    IconButton(
                        onClick = {
                            currentDir.parentFile?.let {
                                if (it.absolutePath.startsWith(rootDir.absolutePath)) {
                                    currentDir = it
                                    searchQuery = ""
                                }
                            }
                        },
                        enabled = currentDir.absolutePath != rootDir.absolutePath
                    ) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }

                    Text(
                        text = if (currentDir == rootDir) "Internal Storage" else currentDir.name,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(onClick = { isSearchActive = true }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = { showNewFolderDialog = true }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder")
                    }
                    IconButton(onClick = { isGridView = !isGridView }) {
                        Icon(
                            if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "Toggle View"
                        )
                    }
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle Theme"
                        )
                    }
                }
            }

            // 2. Breadcrumb Path Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "This Device > " + currentDir.absolutePath
                        .removePrefix(rootDir.absolutePath)
                        .trimStart('/')
                        .replace("/", " > ")
                        .ifEmpty { "Internal Storage" },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 3. Clipboard Bar (muncul saat Copy / Move aktif)
            clipboard?.let { clip ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${if (clip.action == ClipboardAction.COPY) "Copy" else "Move"}: ${clip.file.name}",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Row {
                        TextButton(onClick = { clipboard = null }) {
                            Text("Cancel", fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                val target = File(currentDir, clip.file.name)
                                val success = try {
                                    if (clip.file.absolutePath == target.absolutePath) {
                                        false
                                    } else if (clip.action == ClipboardAction.COPY) {
                                        if (clip.file.isDirectory) clip.file.copyRecursively(target, overwrite = true)
                                        else { clip.file.copyTo(target, overwrite = true); true }
                                    } else {
                                        val moved = clip.file.renameTo(target)
                                        if (moved) true
                                        else {
                                            if (clip.file.isDirectory) {
                                                clip.file.copyRecursively(target, overwrite = true)
                                                clip.file.deleteRecursively()
                                            } else {
                                                clip.file.copyTo(target, overwrite = true)
                                                clip.file.delete()
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                    false
                                }
                                Toast.makeText(
                                    context,
                                    if (success) "Berhasil ditempel" else "Gagal menempel file",
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (success) {
                                    clipboard = null
                                    refreshTrigger++
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Paste Here", fontSize = 12.sp)
                        }
                    }
                }
            }

            // 4. Daftar File & Folder
            if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(displayedFiles) { file ->
                        FileItemGrid(
                            file = file,
                            onClick = {
                                if (file.isDirectory) {
                                    currentDir = file
                                    searchQuery = ""
                                } else {
                                    openFile(context, file)
                                }
                            },
                            onRename = {
                                fileToRename = file
                                renameText = file.name
                            },
                            onCopy = { clipboard = FileClipboard(file, ClipboardAction.COPY) },
                            onMove = { clipboard = FileClipboard(file, ClipboardAction.MOVE) },
                            onDelete = { fileToDelete = file }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(displayedFiles) { file ->
                        FileItemRow(
                            file = file,
                            onClick = {
                                if (file.isDirectory) {
                                    currentDir = file
                                    searchQuery = ""
                                } else {
                                    openFile(context, file)
                                }
                            },
                            onRename = {
                                fileToRename = file
                                renameText = file.name
                            },
                            onCopy = { clipboard = FileClipboard(file, ClipboardAction.COPY) },
                            onMove = { clipboard = FileClipboard(file, ClipboardAction.MOVE) },
                            onDelete = { fileToDelete = file }
                        )
                    }
                }
            }

            // 5. Status Bar Bawah
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${displayedFiles.size} items",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Text(
                    text = "firdian nugraha",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                )
            }
        }
    }

    // Dialog Buat Folder Baru
    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text("Nama folder") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = newFolderName.trim()
                    if (trimmed.isNotEmpty()) {
                        val folder = File(currentDir, trimmed)
                        val created = folder.mkdir()
                        Toast.makeText(
                            context,
                            if (created) "Folder dibuat" else "Gagal membuat folder",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (created) refreshTrigger++
                    }
                    newFolderName = ""
                    showNewFolderDialog = false
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    newFolderName = ""
                    showNewFolderDialog = false
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Dialog Konfirmasi Hapus
    fileToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text("Delete?") },
            text = { Text("Yakin mau menghapus \"${target.name}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
                    Toast.makeText(
                        context,
                        if (deleted) "Berhasil dihapus" else "Gagal menghapus",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (deleted) refreshTrigger++
                    fileToDelete = null
                }) {
                    Text("Delete", color = Color(0xFFE53935))
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Dialog Rename File / Folder
    fileToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { fileToRename = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    placeholder = { Text("Nama baru") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = renameText.trim()
                    if (trimmed.isNotEmpty() && trimmed != target.name) {
                        val newFile = File(target.parentFile, trimmed)
                        val renamed = target.renameTo(newFile)
                        Toast.makeText(
                            context,
                            if (renamed) "Berhasil diubah" else "Gagal mengubah nama",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (renamed) refreshTrigger++
                    }
                    fileToRename = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToRename = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun FileItemRow(
    file: File,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (file.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
            contentDescription = null,
            tint = if (file.isDirectory) Color(0xFFFFCA28) else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (file.isDirectory) "Folder" else formatSize(file.length()),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = { menuExpanded = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text("Copy") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    onClick = { menuExpanded = false; onCopy() }
                )
                DropdownMenuItem(
                    text = { Text("Move") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
                    onClick = { menuExpanded = false; onMove() }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = Color(0xFFE53935)) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color(0xFFE53935)) },
                    onClick = { menuExpanded = false; onDelete() }
                )
            }
        }
    }
}

@Composable
fun FileItemGrid(
    file: File,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = if (file.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                contentDescription = null,
                tint = if (file.isDirectory) Color(0xFFFFCA28) else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp).align(Alignment.Center)
            )
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options", modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("Copy") },
                        onClick = { menuExpanded = false; onCopy() }
                    )
                    DropdownMenuItem(
                        text = { Text("Move") },
                        onClick = { menuExpanded = false; onMove() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = Color(0xFFE53935)) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = file.name,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

data class StorageSummary(val usedRatio: Float, val freeText: String, val totalText: String)

fun getStorageSummary(dir: File): StorageSummary {
    return try {
        val stat = StatFs(dir.path)
        val total = stat.totalBytes
        val free = stat.availableBytes
        val used = total - free
        val ratio = if (total > 0) used.toFloat() / total.toFloat() else 0f
        StorageSummary(ratio, formatSize(free), formatSize(total))
    } catch (e: Exception) {
        StorageSummary(0f, "0 B", "0 B")
    }
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.1f GB", gb)
}

fun openFile(context: Context, file: File) {
    try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )
        val ext = file.extension.lowercase()
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open with"))
    } catch (e: Exception) {
        Toast.makeText(context, "Tidak ada aplikasi untuk membuka file ini", Toast.LENGTH_SHORT).show()
    }
}

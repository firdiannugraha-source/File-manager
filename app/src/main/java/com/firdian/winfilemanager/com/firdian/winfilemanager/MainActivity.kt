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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.firdian.winfilemanager.ui.theme.WinFileManagerTheme
import java.io.File

enum class ClipboardAction { COPY, MOVE }
enum class SortOption(val label: String) {
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    SIZE_DESC("Size (Largest)"),
    DATE_DESC("Date (Newest)")
}

data class FileClipboard(val file: File, val action: ClipboardAction)

data class ExplorerTab(
    val id: Int,
    val isHome: Boolean = true,
    val dir: File
)

data class PinnedItem(
    val label: String,
    val icon: ImageVector,
    val iconTint: Color,
    val dir: File
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }

        setContent {
            var isDarkMode by remember { mutableStateOf(false) }
            WinFileManagerTheme(darkTheme = isDarkMode) {
                TabletFilesApp(
                    isDarkMode = isDarkMode,
                    onToggleTheme = { isDarkMode = !isDarkMode }
                )
            }
        }
    }
}

@Composable
fun TabletFilesApp(
    isDarkMode: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val rootDir = remember { Environment.getExternalStorageDirectory() }

    // Manajemen Multi-Tab
    var nextTabId by remember { mutableStateOf(2) }
    var tabs by remember { mutableStateOf(listOf(ExplorerTab(id = 1, isHome = true, dir = rootDir))) }
    var activeTabId by remember { mutableStateOf(1) }
    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.first()

    var refreshTrigger by remember { mutableStateOf(0) }
    var isGridView by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(SortOption.NAME_ASC) }

    // State Pilihan Mouse (Single Click = Select, Double Click = Open)
    var selectedFile by remember { mutableStateOf<File?>(null) }

    // State Menu Klik Kanan Area Kosong
    var showBgMenu by remember { mutableStateOf(false) }
    var showSortSubmenu by remember { mutableStateOf(false) }

    // State Clipboard & Dialog
    var clipboard by remember { mutableStateOf<FileClipboard?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showNewTextFileDialog by remember { mutableStateOf(false) }
    var newTextFileName by remember { mutableStateOf("") }
    var showPropertiesDialog by remember { mutableStateOf(false) }
    var fileToDelete by remember { mutableStateOf<File?>(null) }
    var fileToRename by remember { mutableStateOf<File?>(null) }
    var renameText by remember { mutableStateOf("") }

    // Palet warna lembut ala Windows 11 / Files App
    val windowBg = if (isDarkMode) Color(0xFF1C1C1C) else Color(0xFFF3F5F9)
    val sidebarBg = if (isDarkMode) Color(0xFF202020) else Color(0xFFECEFF4)
    val cardBg = if (isDarkMode) Color(0xFF2B2B2B) else Color(0xFFFFFFFF)
    val borderColor = if (isDarkMode) Color(0xFF3A3A3A) else Color(0xFFE1E5EC)
    val accentBlue = Color(0xFF0067C0)
    val selectedBg = if (isDarkMode) Color(0xFF004578) else Color(0xFFE3F2FD)

    val pinnedItems = remember {
        listOf(
            PinnedItem("Internal", Icons.Rounded.PhoneAndroid, Color(0xFF00A2ED), rootDir),
            PinnedItem("Downloads", Icons.Rounded.Download, Color(0xFF26A69A), File(rootDir, "Download")),
            PinnedItem("Documents", Icons.Rounded.Description, Color(0xFF5C6BC0), File(rootDir, "Documents")),
            PinnedItem("Pictures", Icons.Rounded.Image, Color(0xFF0288D1), File(rootDir, "Pictures")),
            PinnedItem("Music", Icons.Rounded.MusicNote, Color(0xFFE65100), File(rootDir, "Music")),
            PinnedItem("Videos", Icons.Rounded.VideoLibrary, Color(0xFF7B1FA2), File(rootDir, "Movies"))
        )
    }

    fun updateActiveTab(isHome: Boolean, dir: File) {
        tabs = tabs.map {
            if (it.id == activeTab.id) it.copy(isHome = isHome, dir = dir) else it
        }
        searchQuery = ""
        selectedFile = null
    }

    fun pasteClipboard() {
        val clip = clipboard ?: return
        if (activeTab.isHome) return
        val target = File(activeTab.dir, clip.file.name)
        val success = try {
            if (clip.file.absolutePath == target.absolutePath) false
            else if (clip.action == ClipboardAction.COPY) {
                if (clip.file.isDirectory) clip.file.copyRecursively(target, true)
                else { clip.file.copyTo(target, true); true }
            } else {
                if (clip.file.renameTo(target)) true
                else {
                    if (clip.file.isDirectory) {
                        clip.file.copyRecursively(target, true)
                        clip.file.deleteRecursively()
                    } else {
                        clip.file.copyTo(target, true)
                        clip.file.delete()
                    }
                }
            }
        } catch (e: Exception) { false }
        Toast.makeText(context, if (success) "Berhasil ditempel" else "Gagal menempel", Toast.LENGTH_SHORT).show()
        if (success) { clipboard = null; refreshTrigger++ }
    }

    val storageInfo = remember(refreshTrigger) { getStorageSummary(rootDir) }

    val recentFiles = remember(refreshTrigger) {
        listOf(File(rootDir, "Download"), File(rootDir, "Documents"))
            .filter { it.exists() && it.isDirectory }
            .flatMap { it.listFiles()?.toList() ?: emptyList() }
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .take(8)
    }

    val folderFiles = remember(activeTab.dir, activeTab.isHome, refreshTrigger, sortOption) {
        if (activeTab.isHome) emptyList()
        else {
            val raw = activeTab.dir.listFiles()?.toList() ?: emptyList()
            when (sortOption) {
                SortOption.NAME_ASC -> raw.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                SortOption.NAME_DESC -> raw.sortedWith(compareBy<File> { !it.isDirectory }.thenByDescending { it.name.lowercase() })
                SortOption.SIZE_DESC -> raw.sortedWith(compareBy<File> { !it.isDirectory }.thenByDescending { it.length() })
                SortOption.DATE_DESC -> raw.sortedWith(compareBy<File> { !it.isDirectory }.thenByDescending { it.lastModified() })
            }
        }
    }

    val displayedFiles = remember(folderFiles, searchQuery) {
        if (searchQuery.isBlank()) folderFiles
        else folderFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sidebarBg)
    ) {
        // 1. TAB BAR ALA WINDOWS 11
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(sidebarBg)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isSelected = tab.id == activeTab.id
                    val tabTitle = if (tab.isHome) "Home" else if (tab.dir == rootDir) "Internal" else tab.dir.name
                    Surface(
                        color = if (isSelected) cardBg else Color.Transparent,
                        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                        border = if (isSelected) BorderStroke(1.dp, borderColor) else null,
                        modifier = Modifier
                            .height(34.dp)
                            .widthIn(min = 120.dp, max = 200.dp)
                            .clickable { activeTabId = tab.id; searchQuery = ""; selectedFile = null }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (tab.isHome) Icons.Rounded.Home else Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = if (tab.isHome) accentBlue else Color(0xFFFFCA28),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tabTitle,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (tabs.size > 1) {
                                IconButton(
                                    onClick = {
                                        val remaining = tabs.filter { it.id != tab.id }
                                        tabs = remaining
                                        if (activeTabId == tab.id) {
                                            activeTabId = remaining.last().id
                                        }
                                        selectedFile = null
                                    },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close Tab", modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    val newTab = ExplorerTab(id = nextTabId++, isHome = true, dir = rootDir)
                    tabs = tabs + newTab
                    activeTabId = newTab.id
                    selectedFile = null
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New Tab", modifier = Modifier.size(18.dp))
            }

            IconButton(onClick = onToggleTheme, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Theme",
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 2. ADDRESS BAR & TOOLBAR
        Surface(
            color = cardBg,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (!activeTab.isHome) {
                            val parent = activeTab.dir.parentFile
                            if (parent != null && parent.absolutePath.startsWith(rootDir.absolutePath)) {
                                updateActiveTab(false, parent)
                            } else {
                                updateActiveTab(true, rootDir)
                            }
                        }
                    },
                    enabled = !activeTab.isHome,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = { updateActiveTab(true, rootDir) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = "Home", modifier = Modifier.size(18.dp), tint = accentBlue)
                }

                IconButton(
                    onClick = { refreshTrigger++ },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Breadcrumb Address Pill
                Surface(
                    color = windowBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (activeTab.isHome) Icons.Rounded.Home else Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = if (activeTab.isHome) accentBlue else Color(0xFFFFCA28),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val pathText = if (activeTab.isHome) "Home"
                        else "Home > Internal Storage" + activeTab.dir.absolutePath
                            .removePrefix(rootDir.absolutePath)
                            .replace("/", " > ")
                        Text(
                            text = pathText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (!activeTab.isHome) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search...", fontSize = 12.sp) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .width(180.dp)
                            .height(48.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(onClick = { showNewFolderDialog = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { isGridView = !isGridView }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "View",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 3. BODY UTAMA 2-PANEL
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // --- PANEL KIRI: SIDEBAR PERMANEN ---
            Column(
                modifier = Modifier
                    .width(210.dp)
                    .fillMaxHeight()
                    .background(sidebarBg)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 12.dp)
            ) {
                SidebarRow(
                    label = "Home",
                    icon = Icons.Rounded.Home,
                    iconTint = accentBlue,
                    isSelected = activeTab.isHome,
                    showPin = false,
                    selectedBg = cardBg,
                    onClick = { updateActiveTab(true, rootDir) }
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Pinned",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
                )

                pinnedItems.forEach { item ->
                    val isSelected = !activeTab.isHome && activeTab.dir.absolutePath == item.dir.absolutePath
                    SidebarRow(
                        label = item.label,
                        icon = item.icon,
                        iconTint = item.iconTint,
                        isSelected = isSelected,
                        showPin = true,
                        selectedBg = cardBg,
                        onClick = {
                            if (!item.dir.exists()) item.dir.mkdirs()
                            updateActiveTab(false, item.dir)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Drives",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
                )
                SidebarRow(
                    label = "Internal Storage",
                    icon = Icons.Rounded.Storage,
                    iconTint = Color(0xFF455A64),
                    isSelected = !activeTab.isHome && activeTab.dir.absolutePath == rootDir.absolutePath,
                    showPin = false,
                    selectedBg = cardBg,
                    onClick = { updateActiveTab(false, rootDir) }
                )

                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "firdian nugraha",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                    modifier = Modifier.padding(start = 10.dp, top = 16.dp)
                )
            }

            // --- PANEL KANAN: KONTEN UTAMA (MENDUKUNG KLIK KANAN DI AREA KOSONG) ---
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Surface(
                    color = windowBg,
                    shape = RoundedCornerShape(topStart = 12.dp),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.buttons.isSecondaryPressed) {
                                        showSortSubmenu = false
                                        showBgMenu = true
                                    }
                                }
                            }
                        }
                        .clickable { selectedFile = null }
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Clipboard Bar
                        clipboard?.let { clip ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accentBlue.copy(alpha = 0.12f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${if (clip.action == ClipboardAction.COPY) "Copy" else "Move"}: ${clip.file.name}",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { clipboard = null }) { Text("Cancel", fontSize = 12.sp) }
                                Button(
                                    enabled = !activeTab.isHome,
                                    onClick = { pasteClipboard() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("Paste Here", fontSize = 12.sp) }
                            }
                        }

                        if (activeTab.isHome) {
                            // ===== HALAMAN HOME =====
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(20.dp)
                            ) {
                                Text(
                                    text = "Quick access",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    pinnedItems.chunked(3).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowItems.forEach { item ->
                                                val isSelected = selectedFile?.absolutePath == item.dir.absolutePath
                                                QuickAccessCard(
                                                    item = item,
                                                    isSelected = isSelected,
                                                    cardBg = if (isSelected) selectedBg else cardBg,
                                                    borderColor = if (isSelected) accentBlue else borderColor,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = { selectedFile = item.dir },
                                                    onDoubleClick = {
                                                        if (!item.dir.exists()) item.dir.mkdirs()
                                                        updateActiveTab(false, item.dir)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                Text(
                                    text = "Drives",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )

                                val isDriveSelected = selectedFile?.absolutePath == rootDir.absolutePath
                                @OptIn(ExperimentalFoundationApi::class)
                                Surface(
                                    color = if (isDriveSelected) selectedBg else cardBg,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (isDriveSelected) accentBlue else borderColor),
                                    modifier = Modifier
                                        .widthIn(min = 260.dp, max = 340.dp)
                                        .combinedClickable(
                                            onClick = { selectedFile = rootDir },
                                            onDoubleClick = { updateActiveTab(false, rootDir) }
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.Storage,
                                            contentDescription = null,
                                            tint = Color(0xFF455A64),
                                            modifier = Modifier.size(34.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Internal Storage",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            LinearProgressIndicator(
                                                progress = { storageInfo.usedRatio },
                                                color = accentBlue,
                                                trackColor = borderColor,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(3.dp))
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

                                Spacer(modifier = Modifier.height(24.dp))

                                Text(
                                    text = "Recent files",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )

                                if (recentFiles.isEmpty()) {
                                    Text(
                                        text = "Belum ada file terbaru di Downloads atau Documents.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    )
                                } else {
                                    recentFiles.forEach { file ->
                                        val isRecentSelected = selectedFile?.absolutePath == file.absolutePath
                                        @OptIn(ExperimentalFoundationApi::class)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (isRecentSelected) selectedBg else Color.Transparent)
                                                .combinedClickable(
                                                    onClick = { selectedFile = file },
                                                    onDoubleClick = { openFile(context, file) }
                                                )
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Rounded.InsertDriveFile,
                                                contentDescription = null,
                                                tint = accentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = file.name,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = file.parentFile?.name ?: "",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // ===== HALAMAN ISI FOLDER =====
                            if (isGridView) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 120.dp),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(displayedFiles) { file ->
                                        val isSelected = selectedFile?.absolutePath == file.absolutePath
                                        FileItemGrid(
                                            file = file,
                                            isSelected = isSelected,
                                            cardBg = if (isSelected) selectedBg else cardBg,
                                            borderColor = if (isSelected) accentBlue else borderColor,
                                            onClick = { selectedFile = file },
                                            onDoubleClick = {
                                                if (file.isDirectory) updateActiveTab(false, file)
                                                else openFile(context, file)
                                            },
                                            onRename = { fileToRename = file; renameText = file.name },
                                            onCopy = { clipboard = FileClipboard(file, ClipboardAction.COPY) },
                                            onMove = { clipboard = FileClipboard(file, ClipboardAction.MOVE) },
                                            onDelete = { fileToDelete = file }
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(displayedFiles) { file ->
                                        val isSelected = selectedFile?.absolutePath == file.absolutePath
                                        FileItemRow(
                                            file = file,
                                            isSelected = isSelected,
                                            cardBg = if (isSelected) selectedBg else cardBg,
                                            borderColor = if (isSelected) accentBlue else borderColor,
                                            onClick = { selectedFile = file },
                                            onDoubleClick = {
                                                if (file.isDirectory) updateActiveTab(false, file)
                                                else openFile(context, file)
                                            },
                                            onRename = { fileToRename = file; renameText = file.name },
                                            onCopy = { clipboard = FileClipboard(file, ClipboardAction.COPY) },
                                            onMove = { clipboard = FileClipboard(file, ClipboardAction.MOVE) },
                                            onDelete = { fileToDelete = file }
                                        )
                                    }
                                }
                            }
                        }

                        // Status Bar Bawah
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cardBg)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val statusText = when {
                                activeTab.isHome && selectedFile != null -> "Selected: ${selectedFile?.name} (Double-click to open)"
                                activeTab.isHome -> "Double-click folder or file to open  |  Right-click for menu"
                                selectedFile != null -> "${displayedFiles.size} items  |  Selected: ${selectedFile?.name}"
                                else -> "${displayedFiles.size} items  |  Sort: ${sortOption.label}"
                            }
                            Text(
                                text = statusText,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }

                // ===== MENU KONTEKS KLIK KANAN AREA KOSONG =====
                Box(modifier = Modifier.align(Alignment.Center)) {
                    DropdownMenu(
                        expanded = showBgMenu,
                        onDismissRequest = { showBgMenu = false; showSortSubmenu = false }
                    ) {
                        if (!activeTab.isHome) {
                            DropdownMenuItem(
                                text = { Text("New Folder") },
                                leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                                onClick = { showBgMenu = false; showNewFolderDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("New Text File") },
                                leadingIcon = { Icon(Icons.Rounded.NoteAdd, contentDescription = null) },
                                onClick = { showBgMenu = false; showNewTextFileDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Paste") },
                                leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                                enabled = clipboard != null,
                                onClick = { showBgMenu = false; pasteClipboard() }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("View: ${if (isGridView) "Switch to List" else "Switch to Grid"}") },
                                leadingIcon = {
                                    Icon(
                                        if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                        contentDescription = null
                                    )
                                },
                                onClick = { showBgMenu = false; isGridView = !isGridView }
                            )
                            DropdownMenuItem(
                                text = { Text(if (showSortSubmenu) "Sort by ▾" else "Sort by ▸") },
                                leadingIcon = { Icon(Icons.Rounded.Sort, contentDescription = null) },
                                onClick = { showSortSubmenu = !showSortSubmenu }
                            )
                            if (showSortSubmenu) {
                                SortOption.values().forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (sortOption == option) "  ✓ ${option.label}" else "     ${option.label}",
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            sortOption = option
                                            showSortSubmenu = false
                                            showBgMenu = false
                                        }
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                        DropdownMenuItem(
                            text = { Text("Refresh") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            onClick = { showBgMenu = false; refreshTrigger++ }
                        )
                        DropdownMenuItem(
                            text = { Text("Properties") },
                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                            onClick = { showBgMenu = false; showPropertiesDialog = true }
                        )
                    }
                }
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
                        val created = File(activeTab.dir, trimmed).mkdir()
                        Toast.makeText(context, if (created) "Folder dibuat" else "Gagal membuat folder", Toast.LENGTH_SHORT).show()
                        if (created) refreshTrigger++
                    }
                    newFolderName = ""
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { newFolderName = ""; showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Dialog Buat File Teks Baru
    if (showNewTextFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewTextFileDialog = false },
            title = { Text("New Text File") },
            text = {
                OutlinedTextField(
                    value = newTextFileName,
                    onValueChange = { newTextFileName = it },
                    placeholder = { Text("catatan.txt") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val raw = newTextFileName.trim()
                    if (raw.isNotEmpty()) {
                        val finalName = if (raw.contains(".")) raw else "$raw.txt"
                        val created = try {
                            File(activeTab.dir, finalName).createNewFile()
                        } catch (e: Exception) { false }
                        Toast.makeText(context, if (created) "File dibuat: $finalName" else "Gagal membuat file", Toast.LENGTH_SHORT).show()
                        if (created) refreshTrigger++
                    }
                    newTextFileName = ""
                    showNewTextFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { newTextFileName = ""; showNewTextFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Dialog Properties (Free Space & Info Memori)
    if (showPropertiesDialog) {
        val currentInfo = getStorageSummary(rootDir)
        AlertDialog(
            onDismissRequest = { showPropertiesDialog = false },
            title = { Text("Properties") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (activeTab.isHome) "Location: Home" else "Folder: ${activeTab.dir.name}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    if (!activeTab.isHome) {
                        Text(
                            text = "Items: ${displayedFiles.size}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Internal Storage", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    LinearProgressIndicator(
                        progress = { currentInfo.usedRatio },
                        color = accentBlue,
                        trackColor = borderColor,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Text("Free space: ${currentInfo.freeText}", fontSize = 13.sp)
                    Text("Total capacity: ${currentInfo.totalText}", fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showPropertiesDialog = false }) { Text("OK") }
            }
        )
    }

    // Dialog Hapus
    fileToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text("Delete?") },
            text = { Text("Yakin mau menghapus \"${target.name}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
                    Toast.makeText(context, if (deleted) "Berhasil dihapus" else "Gagal menghapus", Toast.LENGTH_SHORT).show()
                    if (deleted) {
                        if (selectedFile?.absolutePath == target.absolutePath) selectedFile = null
                        refreshTrigger++
                    }
                    fileToDelete = null
                }) { Text("Delete", color = Color(0xFFE53935)) }
            },
            dismissButton = {
                TextButton(onClick = { fileToDelete = null }) { Text("Cancel") }
            }
        )
    }

    // Dialog Rename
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
                        Toast.makeText(context, if (renamed) "Berhasil diubah" else "Gagal mengubah nama", Toast.LENGTH_SHORT).show()
                        if (renamed) {
                            if (selectedFile?.absolutePath == target.absolutePath) selectedFile = newFile
                            refreshTrigger++
                        }
                    }
                    fileToRename = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { fileToRename = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SidebarRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    isSelected: Boolean,
    showPin: Boolean,
    selectedBg: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) selectedBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showPin) {
            Icon(
                Icons.Rounded.PushPin,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickAccessCard(
    item: PinnedItem,
    isSelected: Boolean,
    cardBg: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit
) {
    Surface(
        color = cardBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .height(90.dp)
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick
            )
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            Icon(
                Icons.Rounded.PushPin,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(14.dp).align(Alignment.TopEnd)
            )
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(item.icon, contentDescription = null, tint = item.iconTint, modifier = Modifier.size(30.dp))
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = item.label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemRow(
    file: File,
    isSelected: Boolean,
    cardBg: Color,
    borderColor: Color,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.buttons.isSecondaryPressed) {
                            onClick()
                            menuExpanded = true
                        }
                    }
                }
            }
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick
            )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (file.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                contentDescription = null,
                tint = if (file.isDirectory) Color(0xFFFFCA28) else Color(0xFF0067C0),
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Open") }, onClick = { menuExpanded = false; onDoubleClick() })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                    DropdownMenuItem(text = { Text("Copy") }, onClick = { menuExpanded = false; onCopy() })
                    DropdownMenuItem(text = { Text("Move") }, onClick = { menuExpanded = false; onMove() })
                    DropdownMenuItem(text = { Text("Delete", color = Color(0xFFE53935)) }, onClick = { menuExpanded = false; onDelete() })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemGrid(
    file: File,
    isSelected: Boolean,
    cardBg: Color,
    borderColor: Color,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.buttons.isSecondaryPressed) {
                            onClick()
                            menuExpanded = true
                        }
                    }
                }
            }
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick
            )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = if (file.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = if (file.isDirectory) Color(0xFFFFCA28) else Color(0xFF0067C0),
                    modifier = Modifier.size(38.dp).align(Alignment.Center)
                )
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Open") }, onClick = { menuExpanded = false; onDoubleClick() })
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                        DropdownMenuItem(text = { Text("Copy") }, onClick = { menuExpanded = false; onCopy() })
                        DropdownMenuItem(text = { Text("Move") }, onClick = { menuExpanded = false; onMove() })
                        DropdownMenuItem(text = { Text("Delete", color = Color(0xFFE53935)) }, onClick = { menuExpanded = false; onDelete() })
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = file.name, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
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
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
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

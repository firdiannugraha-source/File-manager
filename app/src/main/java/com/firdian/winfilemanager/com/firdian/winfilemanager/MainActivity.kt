package com.firdian.winfilemanager

import android.app.Activity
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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.firdian.winfilemanager.ui.theme.WinFileManagerTheme
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.min

enum class ClipboardAction { COPY, MOVE }
enum class SortOption(val label: String) {
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    SIZE_DESC("Size (Largest)"),
    DATE_DESC("Date (Newest)")
}

data class FileClipboard(val files: List<File>, val action: ClipboardAction)

data class ExplorerTab(
    val id: Int,
    val isHome: Boolean = true,
    val isRecycleBin: Boolean = false,
    val dir: File
)

data class PinnedItem(
    val label: String,
    val icon: ImageVector,
    val iconTint: Color,
    val dir: File,
    val isDefault: Boolean = false
)

data class TrashEntry(
    val id: String,
    val originalName: String,
    val originalPath: String,
    val trashFilePath: String,
    val isDirectory: Boolean,
    val deletedAt: Long
)

data class ArchiveEntryItem(
    val name: String,
    val isDirectory: Boolean,
    val size: Long
)

private const val PREFS_NAME = "win_file_manager_prefs"
private const val KEY_CUSTOM_PINS = "custom_pinned_paths"
private const val KEY_TRASH_ENTRIES = "recycle_bin_entries"

fun getRecycleBinDir(rootDir: File): File {
    val dir = File(rootDir, ".FinManagerRecycleBin")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

fun loadCustomPinnedPaths(context: Context): List<String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_CUSTOM_PINS, "") ?: ""
    if (raw.isBlank()) return emptyList()
    return raw.split("\n").filter { it.isNotBlank() }
}

fun saveCustomPinnedPaths(context: Context, paths: List<String>) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_CUSTOM_PINS, paths.distinct().joinToString("\n")).apply()
}

fun loadTrashEntries(context: Context): List<TrashEntry> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_TRASH_ENTRIES, "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        val list = mutableListOf<TrashEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val trashPath = obj.getString("trashFilePath")
            if (File(trashPath).exists()) {
                list.add(
                    TrashEntry(
                        id = obj.getString("id"),
                        originalName = obj.getString("originalName"),
                        originalPath = obj.getString("originalPath"),
                        trashFilePath = trashPath,
                        isDirectory = obj.optBoolean("isDirectory", false),
                        deletedAt = obj.optLong("deletedAt", System.currentTimeMillis())
                    )
                )
            }
        }
        list
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveTrashEntries(context: Context, entries: List<TrashEntry>) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val arr = JSONArray()
    entries.forEach { e ->
        val obj = JSONObject().apply {
            put("id", e.id)
            put("originalName", e.originalName)
            put("originalPath", e.originalPath)
            put("trashFilePath", e.trashFilePath)
            put("isDirectory", e.isDirectory)
            put("deletedAt", e.deletedAt)
        }
        arr.put(obj)
    }
    prefs.edit().putString(KEY_TRASH_ENTRIES, arr.toString()).apply()
}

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

fun Modifier.adaptiveItemPointer(
    onPointerTypeDetected: (PointerType) -> Unit
): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val firstChange = event.changes.firstOrNull()
            if (firstChange != null && firstChange.pressed) {
                onPointerTypeDetected(firstChange.type)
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
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val rootDir = remember { Environment.getExternalStorageDirectory() }
    val recycleBinDir = remember { getRecycleBinDir(rootDir) }

    // Manajemen Multi-Tab
    var nextTabId by remember { mutableStateOf(2) }
    var tabs by remember { mutableStateOf(listOf(ExplorerTab(id = 1, isHome = true, isRecycleBin = false, dir = rootDir))) }
    var activeTabId by remember { mutableStateOf(1) }
    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.first()

    var refreshTrigger by remember { mutableStateOf(0) }
    var isGridView by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBarCompact by remember { mutableStateOf(false) }
    var sortOption by remember { mutableStateOf(SortOption.NAME_ASC) }

    // State Custom Pinned Folders & Recycle Bin
    var customPinnedPaths by remember { mutableStateOf(loadCustomPinnedPaths(context)) }
    var trashEntries by remember { mutableStateOf(loadTrashEntries(context)) }

    // State Archive Viewer (bisa lihat isi dulu & ekstrak satu per satu)
    var archiveToOpen by remember { mutableStateOf<File?>(null) }
    var archiveEntries by remember { mutableStateOf<List<ArchiveEntryItem>>(emptyList()) }
    var isLoadingArchive by remember { mutableStateOf(false) }

    LaunchedEffect(archiveToOpen) {
        val file = archiveToOpen
        if (file != null) {
            isLoadingArchive = true
            archiveEntries = listArchiveEntries(file)
            isLoadingArchive = false
        } else {
            archiveEntries = emptyList()
        }
    }

    // State Multi-Select & Kotak Blok (khusus Mouse)
    var selectedFiles by remember { mutableStateOf<Set<File>>(emptySet()) }
    val itemBounds = remember { mutableStateMapOf<File, Rect>() }
    var isDraggingBox by remember { mutableStateOf(false) }
    var dragStartInRoot by remember { mutableStateOf(Offset.Zero) }
    var dragCurrentInRoot by remember { mutableStateOf(Offset.Zero) }
    var containerOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    // State Menu & Dialog
    var showBgMenu by remember { mutableStateOf(false) }
    var showSortSubmenu by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showEmptyBinDialog by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var compressTargetFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var compressZipName by remember { mutableStateOf("") }

    // State Clipboard & Dialog File
    var clipboard by remember { mutableStateOf<FileClipboard?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showNewTextFileDialog by remember { mutableStateOf(false) }
    var newTextFileName by remember { mutableStateOf("") }
    var showPropertiesDialog by remember { mutableStateOf(false) }
    var filesToDelete by remember { mutableStateOf<List<File>>(emptyList()) }
    var fileToRename by remember { mutableStateOf<File?>(null) }
    var renameText by remember { mutableStateOf("") }

    // Palet warna
    val windowBg = if (isDarkMode) Color(0xFF1C1C1C) else Color(0xFFF3F5F9)
    val sidebarBg = if (isDarkMode) Color(0xFF202020) else Color(0xFFECEFF4)
    val cardBg = if (isDarkMode) Color(0xFF2B2B2B) else Color(0xFFFFFFFF)
    val borderColor = if (isDarkMode) Color(0xFF3A3A3A) else Color(0xFFE1E5EC)
    val accentBlue = Color(0xFF0067C0)
    val selectedBg = if (isDarkMode) Color(0xFF004578) else Color(0xFFE3F2FD)

    val defaultPinnedItems = remember {
        listOf(
            PinnedItem("Internal", Icons.Rounded.PhoneAndroid, Color(0xFF00A2ED), rootDir, isDefault = true),
            PinnedItem("Downloads", Icons.Rounded.Download, Color(0xFF26A69A), File(rootDir, "Download"), isDefault = true),
            PinnedItem("Documents", Icons.Rounded.Description, Color(0xFF5C6BC0), File(rootDir, "Documents"), isDefault = true),
            PinnedItem("Pictures", Icons.Rounded.Image, Color(0xFF0288D1), File(rootDir, "Pictures"), isDefault = true),
            PinnedItem("Music", Icons.Rounded.MusicNote, Color(0xFFE65100), File(rootDir, "Music"), isDefault = true),
            PinnedItem("Videos", Icons.Rounded.VideoLibrary, Color(0xFF7B1FA2), File(rootDir, "Movies"), isDefault = true)
        )
    }

    val pinnedItems = remember(customPinnedPaths) {
        val defaultPaths = defaultPinnedItems.map { it.dir.absolutePath }.toSet()
        val customs = customPinnedPaths
            .filter { it !in defaultPaths }
            .map { path ->
                val f = File(path)
                PinnedItem(
                    label = f.name.ifEmpty { path },
                    icon = Icons.Rounded.Folder,
                    iconTint = Color(0xFFFFCA28),
                    dir = f,
                    isDefault = false
                )
            }
        defaultPinnedItems + customs
    }

    fun isFolderPinned(dir: File): Boolean = pinnedItems.any { it.dir.absolutePath == dir.absolutePath }

    fun togglePinFolder(dir: File) {
        val defaultPaths = defaultPinnedItems.map { it.dir.absolutePath }.toSet()
        if (dir.absolutePath in defaultPaths) {
            Toast.makeText(context, "Folder bawaan tidak dapat di-unpin", Toast.LENGTH_SHORT).show()
            return
        }
        val path = dir.absolutePath
        if (path in customPinnedPaths) {
            customPinnedPaths = customPinnedPaths.filter { it != path }
            saveCustomPinnedPaths(context, customPinnedPaths)
            Toast.makeText(context, "Dihapus dari Quick access: ${dir.name}", Toast.LENGTH_SHORT).show()
        } else {
            customPinnedPaths = customPinnedPaths + path
            saveCustomPinnedPaths(context, customPinnedPaths)
            Toast.makeText(context, "Disematkan ke Quick access: ${dir.name}", Toast.LENGTH_SHORT).show()
        }
    }

    fun moveToRecycleBin(targets: List<File>) {
        if (!recycleBinDir.exists()) recycleBinDir.mkdirs()
        val updated = trashEntries.toMutableList()
        var movedCount = 0
        targets.forEach { src ->
            if (src.absolutePath == recycleBinDir.absolutePath) return@forEach
            val entryId = "${System.currentTimeMillis()}_${movedCount}_${src.name.hashCode()}"
            val dest = File(recycleBinDir, "${entryId}_${src.name}")
            val ok = try {
                if (src.renameTo(dest)) true
                else {
                    if (src.isDirectory) {
                        src.copyRecursively(dest, true)
                        src.deleteRecursively()
                    } else {
                        src.copyTo(dest, true)
                        src.delete()
                    }
                }
            } catch (e: Exception) {
                false
            }
            if (ok) {
                updated.add(
                    TrashEntry(
                        id = entryId,
                        originalName = src.name,
                        originalPath = src.absolutePath,
                        trashFilePath = dest.absolutePath,
                        isDirectory = dest.isDirectory,
                        deletedAt = System.currentTimeMillis()
                    )
                )
                movedCount++
            }
        }
        if (movedCount > 0) {
            trashEntries = updated
            saveTrashEntries(context, updated)
            selectedFiles = emptySet()
            refreshTrigger++
            Toast.makeText(context, "$movedCount item dipindahkan ke Recycle Bin", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Gagal memindahkan ke Recycle Bin", Toast.LENGTH_SHORT).show()
        }
    }

    fun restoreFromRecycleBin(targets: List<TrashEntry>) {
        val remaining = trashEntries.toMutableList()
        var restoredCount = 0
        targets.forEach { entry ->
            val src = File(entry.trashFilePath)
            var dest = File(entry.originalPath)
            dest.parentFile?.mkdirs()
            if (dest.exists()) {
                val base = dest.nameWithoutExtension
                val ext = if (dest.extension.isNotEmpty()) ".${dest.extension}" else ""
                dest = File(dest.parentFile, "${base}_restored_${System.currentTimeMillis()}$ext")
            }
            val ok = try {
                if (src.renameTo(dest)) true
                else {
                    if (src.isDirectory) {
                        src.copyRecursively(dest, true)
                        src.deleteRecursively()
                    } else {
                        src.copyTo(dest, true)
                        src.delete()
                    }
                }
            } catch (e: Exception) {
                false
            }
            if (ok) {
                remaining.removeAll { it.id == entry.id }
                restoredCount++
            }
        }
        if (restoredCount > 0) {
            trashEntries = remaining
            saveTrashEntries(context, remaining)
            selectedFiles = emptySet()
            refreshTrigger++
            Toast.makeText(context, "$restoredCount item berhasil dipulihkan", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Gagal memulihkan item", Toast.LENGTH_SHORT).show()
        }
    }

    fun deletePermanentlyFromBin(targets: List<TrashEntry>) {
        val remaining = trashEntries.toMutableList()
        var deletedCount = 0
        targets.forEach { entry ->
            val f = File(entry.trashFilePath)
            val ok = if (!f.exists()) true else if (f.isDirectory) f.deleteRecursively() else f.delete()
            if (ok) {
                remaining.removeAll { it.id == entry.id }
                deletedCount++
            }
        }
        trashEntries = remaining
        saveTrashEntries(context, remaining)
        selectedFiles = emptySet()
        refreshTrigger++
        Toast.makeText(
            context,
            if (deletedCount > 0) "$deletedCount item dihapus permanen" else "Gagal menghapus",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun emptyRecycleBin() {
        trashEntries.forEach { entry ->
            val f = File(entry.trashFilePath)
            if (f.exists()) {
                if (f.isDirectory) f.deleteRecursively() else f.delete()
            }
        }
        trashEntries = emptyList()
        saveTrashEntries(context, emptyList())
        selectedFiles = emptySet()
        refreshTrigger++
        Toast.makeText(context, "Recycle Bin berhasil dikosongkan", Toast.LENGTH_SHORT).show()
    }

    fun updateActiveTab(isHome: Boolean, dir: File, isRecycleBin: Boolean = false) {
        tabs = tabs.map {
            if (it.id == activeTab.id) it.copy(isHome = isHome, isRecycleBin = isRecycleBin, dir = dir) else it
        }
        searchQuery = ""
        showSearchBarCompact = false
        selectedFiles = emptySet()
        itemBounds.clear()
    }

    BackHandler(enabled = true) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            selectedFiles.isNotEmpty() -> selectedFiles = emptySet()
            activeTab.isRecycleBin -> updateActiveTab(isHome = true, dir = rootDir, isRecycleBin = false)
            !activeTab.isHome -> {
                val parent = activeTab.dir.parentFile
                if (parent != null && parent.absolutePath.startsWith(rootDir.absolutePath)) {
                    updateActiveTab(false, parent)
                } else {
                    updateActiveTab(true, rootDir)
                }
            }
            else -> showExitDialog = true
        }
    }

    fun pasteClipboard() {
        val clip = clipboard ?: return
        if (activeTab.isHome || activeTab.isRecycleBin) return
        var successCount = 0
        clip.files.forEach { src ->
            val target = File(activeTab.dir, src.name)
            val ok = try {
                if (src.absolutePath == target.absolutePath) false
                else if (clip.action == ClipboardAction.COPY) {
                    if (src.isDirectory) src.copyRecursively(target, true)
                    else { src.copyTo(target, true); true }
                } else {
                    if (src.renameTo(target)) true
                    else {
                        if (src.isDirectory) {
                            src.copyRecursively(target, true)
                            src.deleteRecursively()
                        } else {
                            src.copyTo(target, true)
                            src.delete()
                        }
                    }
                }
            } catch (e: Exception) { false }
            if (ok) successCount++
        }
        Toast.makeText(
            context,
            if (successCount > 0) "$successCount item berhasil ditempel" else "Gagal menempel item",
            Toast.LENGTH_SHORT
        ).show()
        if (successCount > 0) {
            clipboard = null
            selectedFiles = emptySet()
            refreshTrigger++
        }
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

    val folderFiles = remember(activeTab.dir, activeTab.isHome, activeTab.isRecycleBin, refreshTrigger, sortOption) {
        if (activeTab.isHome || activeTab.isRecycleBin) emptyList()
        else {
            val raw = activeTab.dir.listFiles()?.toList()
                ?.filter { it.absolutePath != recycleBinDir.absolutePath }
                ?: emptyList()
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

    val displayedTrash = remember(trashEntries, searchQuery) {
        val sorted = trashEntries.sortedByDescending { it.deletedAt }
        if (searchQuery.isBlank()) sorted
        else sorted.filter { it.originalName.contains(searchQuery, ignoreCase = true) }
    }

    @Composable
    fun SidebarContent(onItemSelected: () -> Unit = {}) {
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                onClick = { updateActiveTab(true, rootDir, false); onItemSelected() }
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
                val isSelected = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath == item.dir.absolutePath
                SidebarRow(
                    label = item.label,
                    icon = item.icon,
                    iconTint = item.iconTint,
                    isSelected = isSelected,
                    showPin = true,
                    selectedBg = cardBg,
                    onClick = {
                        if (!item.dir.exists()) item.dir.mkdirs()
                        updateActiveTab(false, item.dir, false)
                        onItemSelected()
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
                isSelected = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath == rootDir.absolutePath,
                showPin = false,
                selectedBg = cardBg,
                onClick = { updateActiveTab(false, rootDir, false); onItemSelected() }
            )

            Spacer(modifier = Modifier.height(8.dp))
            SidebarRow(
                label = if (trashEntries.isNotEmpty()) "Recycle Bin (${trashEntries.size})" else "Recycle Bin",
                icon = Icons.Rounded.DeleteOutline,
                iconTint = Color(0xFFE53935),
                isSelected = activeTab.isRecycleBin,
                showPin = false,
                selectedBg = cardBg,
                onClick = { updateActiveTab(false, recycleBinDir, true); onItemSelected() }
            )

            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "firdian nugraha",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                modifier = Modifier.padding(start = 10.dp, top = 16.dp)
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 700.dp

        @Composable
        fun MainScaffoldBody() {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(sidebarBg)
            ) {
                // 1. TAB BAR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(sidebarBg)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isCompact) {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = "Menu", modifier = Modifier.size(20.dp))
                        }
                    }

                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(tabs, key = { it.id }) { tab ->
                            val isSelected = tab.id == activeTab.id
                            val tabTitle = when {
                                tab.isHome -> "Home"
                                tab.isRecycleBin -> "Recycle Bin"
                                tab.dir == rootDir -> "Internal"
                                else -> tab.dir.name
                            }
                            Surface(
                                color = if (isSelected) cardBg else Color.Transparent,
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                                border = if (isSelected) BorderStroke(1.dp, borderColor) else null,
                                modifier = Modifier
                                    .height(34.dp)
                                    .widthIn(min = 100.dp, max = 180.dp)
                                    .clickable {
                                        activeTabId = tab.id
                                        searchQuery = ""
                                        showSearchBarCompact = false
                                        selectedFiles = emptySet()
                                        itemBounds.clear()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when {
                                            tab.isHome -> Icons.Rounded.Home
                                            tab.isRecycleBin -> Icons.Rounded.DeleteOutline
                                            else -> Icons.Rounded.Folder
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            tab.isHome -> accentBlue
                                            tab.isRecycleBin -> Color(0xFFE53935)
                                            else -> Color(0xFFFFCA28)
                                        },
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
                                                if (activeTabId == tab.id) activeTabId = remaining.last().id
                                                selectedFiles = emptySet()
                                                itemBounds.clear()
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
                            val newTab = ExplorerTab(id = nextTabId++, isHome = true, isRecycleBin = false, dir = rootDir)
                            tabs = tabs + newTab
                            activeTabId = newTab.id
                            selectedFiles = emptySet()
                            itemBounds.clear()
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
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (activeTab.isRecycleBin) {
                                        updateActiveTab(true, rootDir, false)
                                    } else if (!activeTab.isHome) {
                                        val parent = activeTab.dir.parentFile
                                        if (parent != null && parent.absolutePath.startsWith(rootDir.absolutePath)) {
                                            updateActiveTab(false, parent, false)
                                        } else {
                                            updateActiveTab(true, rootDir, false)
                                        }
                                    }
                                },
                                enabled = !activeTab.isHome,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = { updateActiveTab(true, rootDir, false) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Home, contentDescription = "Home", modifier = Modifier.size(18.dp), tint = accentBlue)
                            }

                            if (!isCompact) {
                                IconButton(
                                    onClick = { refreshTrigger++ },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                                }
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            Surface(
                                color = windowBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        when {
                                            activeTab.isHome -> Icons.Rounded.Home
                                            activeTab.isRecycleBin -> Icons.Rounded.DeleteOutline
                                            else -> Icons.Rounded.Folder
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            activeTab.isHome -> accentBlue
                                            activeTab.isRecycleBin -> Color(0xFFE53935)
                                            else -> Color(0xFFFFCA28)
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val pathText = when {
                                        activeTab.isHome -> "Home"
                                        activeTab.isRecycleBin -> "Home > Recycle Bin"
                                        isCompact -> activeTab.dir.name.ifEmpty { "Internal Storage" }
                                        else -> "Home > Internal Storage" + activeTab.dir.absolutePath
                                            .removePrefix(rootDir.absolutePath)
                                            .replace("/", " > ")
                                    }
                                    Text(
                                        text = pathText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            if (activeTab.isRecycleBin) {
                                if (trashEntries.isNotEmpty()) {
                                    TextButton(
                                        onClick = { showEmptyBinDialog = true },
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFE53935), modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Empty", fontSize = 12.sp, color = Color(0xFFE53935))
                                    }
                                }
                            } else if (!activeTab.isHome) {
                                if (!isCompact) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Search...", fontSize = 12.sp) },
                                        singleLine = true,
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.width(180.dp).height(48.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                } else {
                                    IconButton(
                                        onClick = { showSearchBarCompact = !showSearchBarCompact },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            if (showSearchBarCompact) Icons.Rounded.SearchOff else Icons.Rounded.Search,
                                            contentDescription = "Search",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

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

                        if (isCompact && !activeTab.isHome && !activeTab.isRecycleBin && showSearchBarCompact) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Cari file di folder ini...", fontSize = 13.sp) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 3. BODY UTAMA
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (!isCompact) {
                        Box(modifier = Modifier.width(210.dp).fillMaxHeight()) {
                            SidebarContent()
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onGloballyPositioned { coords -> containerOffsetInRoot = coords.boundsInRoot().topLeft }
                            .pointerInput(activeTab.isHome, activeTab.isRecycleBin, displayedFiles) {
                                if (!activeTab.isHome && !activeTab.isRecycleBin) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        if (down.type == PointerType.Mouse && currentEvent.buttons.isPrimaryPressed) {
                                            val startRoot = down.position + containerOffsetInRoot
                                            var startedDragging = false
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) {
                                                    if (startedDragging) change.consume()
                                                    isDraggingBox = false
                                                    break
                                                }
                                                val currentRoot = change.position + containerOffsetInRoot
                                                if (!startedDragging && (currentRoot - startRoot).getDistance() > 10f) {
                                                    startedDragging = true
                                                    isDraggingBox = true
                                                    dragStartInRoot = startRoot
                                                    dragCurrentInRoot = currentRoot
                                                    selectedFiles = emptySet()
                                                }
                                                if (startedDragging) {
                                                    change.consume()
                                                    dragCurrentInRoot = currentRoot
                                                    val selectionRect = Rect(
                                                        left = min(dragStartInRoot.x, dragCurrentInRoot.x),
                                                        top = min(dragStartInRoot.y, dragCurrentInRoot.y),
                                                        right = maxOf(dragStartInRoot.x, dragCurrentInRoot.x),
                                                        bottom = maxOf(dragStartInRoot.y, dragCurrentInRoot.y)
                                                    )
                                                    selectedFiles = displayedFiles.filter { file ->
                                                        val bounds = itemBounds[file]
                                                        bounds != null && selectionRect.overlaps(bounds)
                                                    }.toSet()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        val bgInteractionSource = remember { MutableInteractionSource() }
                        Surface(
                            color = windowBg,
                            shape = if (isCompact) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 12.dp),
                            border = if (isCompact) null else BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(activeTab.isHome, activeTab.isRecycleBin) {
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
                                .clickable(interactionSource = bgInteractionSource, indication = null) { selectedFiles = emptySet() }
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Clipboard Bar
                                clipboard?.let { clip ->
                                    if (!activeTab.isRecycleBin) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(accentBlue.copy(alpha = 0.12f))
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val label = if (clip.files.size == 1) clip.files.first().name else "${clip.files.size} items"
                                            Text(
                                                text = "${if (clip.action == ClipboardAction.COPY) "Copy" else "Move"}: $label",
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
                                            ) { Text("Paste", fontSize = 12.sp) }
                                        }
                                    }
                                }

                                // Action Bar Massal
                                if (!activeTab.isHome && !activeTab.isRecycleBin && selectedFiles.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(selectedBg)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${selectedFiles.size} selected",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.COPY) },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Copy", fontSize = 12.sp) }
                                        TextButton(
                                            onClick = { clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE) },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Move", fontSize = 12.sp) }
                                        TextButton(
                                            onClick = {
                                                compressTargetFiles = selectedFiles.toList()
                                                compressZipName = if (selectedFiles.size == 1) selectedFiles.first().nameWithoutExtension else "archive"
                                                showCompressDialog = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Zip", fontSize = 12.sp) }
                                        TextButton(
                                            onClick = { filesToDelete = selectedFiles.toList() },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Delete", fontSize = 12.sp, color = Color(0xFFE53935)) }
                                        IconButton(onClick = { selectedFiles = emptySet() }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                if (activeTab.isHome) {
                                    // HALAMAN HOME
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(if (isCompact) 14.dp else 20.dp)
                                    ) {
                                        Text(
                                            text = "Quick access",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            modifier = Modifier.padding(bottom = 12.dp)
                                        )

                                        val columns = if (isCompact) 2 else 3
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            pinnedItems.chunked(columns).forEach { rowItems ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    rowItems.forEach { item ->
                                                        val isSelected = selectedFiles.any { it.absolutePath == item.dir.absolutePath }
                                                        QuickAccessCard(
                                                            item = item,
                                                            isSelected = isSelected,
                                                            cardBg = if (isSelected) selectedBg else cardBg,
                                                            borderColor = if (isSelected) accentBlue else borderColor,
                                                            modifier = Modifier.weight(1f),
                                                            onSelect = { selectedFiles = setOf(item.dir) },
                                                            onOpen = {
                                                                if (!item.dir.exists()) item.dir.mkdirs()
                                                                updateActiveTab(false, item.dir, false)
                                                            },
                                                            onUnpin = if (!item.isDefault) { { togglePinFolder(item.dir) } } else null
                                                        )
                                                    }
                                                    if (rowItems.size < columns) {
                                                        repeat(columns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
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

                                        val isDriveSelected = selectedFiles.any { it.absolutePath == rootDir.absolutePath }
                                        var drivePointerType by remember { mutableStateOf(PointerType.Touch) }
                                        @OptIn(ExperimentalFoundationApi::class)
                                        Surface(
                                            color = if (isDriveSelected) selectedBg else cardBg,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, if (isDriveSelected) accentBlue else borderColor),
                                            modifier = Modifier
                                                .then(if (isCompact) Modifier.fillMaxWidth() else Modifier.widthIn(min = 260.dp, max = 340.dp))
                                                .adaptiveItemPointer { drivePointerType = it }
                                                .combinedClickable(
                                                    onClick = {
                                                        if (drivePointerType == PointerType.Mouse) selectedFiles = setOf(rootDir)
                                                        else updateActiveTab(false, rootDir, false)
                                                    },
                                                    onDoubleClick = { updateActiveTab(false, rootDir, false) }
                                                )
                                        ) {
                                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.Storage, contentDescription = null, tint = Color(0xFF455A64), modifier = Modifier.size(34.dp))
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(text = "Internal Storage", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    LinearProgressIndicator(
                                                        progress = { storageInfo.usedRatio },
                                                        color = accentBlue,
                                                        trackColor = borderColor,
                                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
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
                                                val isRecentSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                var recentPointerType by remember { mutableStateOf(PointerType.Touch) }
                                                @OptIn(ExperimentalFoundationApi::class)
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isRecentSelected) selectedBg else Color.Transparent)
                                                        .adaptiveItemPointer { recentPointerType = it }
                                                        .combinedClickable(
                                                            onClick = {
                                                                if (recentPointerType == PointerType.Mouse) {
                                                                    selectedFiles = setOf(file)
                                                                } else {
                                                                    if (isArchiveFile(file)) archiveToOpen = file else openFile(context, file)
                                                                }
                                                            },
                                                            onDoubleClick = {
                                                                if (isArchiveFile(file)) archiveToOpen = file else openFile(context, file)
                                                            }
                                                        )
                                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = if (isArchiveFile(file)) Icons.Rounded.FolderZip else Icons.Rounded.InsertDriveFile,
                                                        contentDescription = null,
                                                        tint = if (isArchiveFile(file)) Color(0xFF7B1FA2) else accentBlue,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(text = file.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(text = file.parentFile?.name ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                                }
                                            }
                                        }
                                    }
                                } else if (activeTab.isRecycleBin) {
                                    // HALAMAN RECYCLE BIN
                                    if (displayedTrash.isEmpty()) {
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                                    modifier = Modifier.size(64.dp)
                                                )
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Text(
                                                    text = "Recycle Bin kosong",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                )
                                            }
                                        }
                                    } else {
                                        LazyColumn(
                                            contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            items(displayedTrash, key = { it.id }) { entry ->
                                                TrashItemRow(
                                                    entry = entry,
                                                    cardBg = cardBg,
                                                    borderColor = borderColor,
                                                    onRestore = { restoreFromRecycleBin(listOf(entry)) },
                                                    onDeleteForever = { deletePermanentlyFromBin(listOf(entry)) }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    // HALAMAN ISI FOLDER
                                    if (isGridView) {
                                        LazyVerticalGrid(
                                            columns = GridCells.Adaptive(minSize = if (isCompact) 105.dp else 120.dp),
                                            contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            items(displayedFiles, key = { it.absolutePath }) { file ->
                                                val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                FileItemGrid(
                                                    file = file,
                                                    isSelected = isSelected,
                                                    isPinned = file.isDirectory && isFolderPinned(file),
                                                    cardBg = if (isSelected) selectedBg else cardBg,
                                                    borderColor = if (isSelected) accentBlue else borderColor,
                                                    onBoundsChanged = { rect -> itemBounds[file] = rect },
                                                    onSelect = { selectedFiles = setOf(file) },
                                                    onOpen = {
                                                        when {
                                                            file.isDirectory -> updateActiveTab(false, file, false)
                                                            isArchiveFile(file) -> archiveToOpen = file
                                                            else -> openFile(context, file)
                                                        }
                                                    },
                                                    onContextTrigger = { if (file !in selectedFiles) selectedFiles = setOf(file) },
                                                    onTogglePin = { togglePinFolder(file) },
                                                    onExtract = {
                                                        scope.launch {
                                                            Toast.makeText(context, "Mengekstrak ${file.name}...", Toast.LENGTH_SHORT).show()
                                                            val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension))
                                                            Toast.makeText(
                                                                context,
                                                                if (ok) "Berhasil diekstrak ke folder ${file.nameWithoutExtension}" else "Gagal mengekstrak (file rusak/berpassword)",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                            if (ok) refreshTrigger++
                                                        }
                                                    },
                                                    onCompress = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        compressTargetFiles = targets
                                                        compressZipName = if (targets.size == 1) targets.first().nameWithoutExtension else "archive"
                                                        showCompressDialog = true
                                                    },
                                                    onRename = { fileToRename = file; renameText = file.name },
                                                    onCopy = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        clipboard = FileClipboard(targets, ClipboardAction.COPY)
                                                    },
                                                    onMove = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        clipboard = FileClipboard(targets, ClipboardAction.MOVE)
                                                    },
                                                    onDelete = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        filesToDelete = targets
                                                    }
                                                )
                                            }
                                        }
                                    } else {
                                        LazyColumn(
                                            contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            items(displayedFiles, key = { it.absolutePath }) { file ->
                                                val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                FileItemRow(
                                                    file = file,
                                                    isSelected = isSelected,
                                                    isPinned = file.isDirectory && isFolderPinned(file),
                                                    cardBg = if (isSelected) selectedBg else cardBg,
                                                    borderColor = if (isSelected) accentBlue else borderColor,
                                                    onBoundsChanged = { rect -> itemBounds[file] = rect },
                                                    onSelect = { selectedFiles = setOf(file) },
                                                    onOpen = {
                                                        when {
                                                            file.isDirectory -> updateActiveTab(false, file, false)
                                                            isArchiveFile(file) -> archiveToOpen = file
                                                            else -> openFile(context, file)
                                                        }
                                                    },
                                                    onContextTrigger = { if (file !in selectedFiles) selectedFiles = setOf(file) },
                                                    onTogglePin = { togglePinFolder(file) },
                                                    onExtract = {
                                                        scope.launch {
                                                            Toast.makeText(context, "Mengekstrak ${file.name}...", Toast.LENGTH_SHORT).show()
                                                            val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension))
                                                            Toast.makeText(
                                                                context,
                                                                if (ok) "Berhasil diekstrak ke folder ${file.nameWithoutExtension}" else "Gagal mengekstrak (file rusak/berpassword)",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                            if (ok) refreshTrigger++
                                                        }
                                                    },
                                                    onCompress = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        compressTargetFiles = targets
                                                        compressZipName = if (targets.size == 1) targets.first().nameWithoutExtension else "archive"
                                                        showCompressDialog = true
                                                    },
                                                    onRename = { fileToRename = file; renameText = file.name },
                                                    onCopy = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        clipboard = FileClipboard(targets, ClipboardAction.COPY)
                                                    },
                                                    onMove = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        clipboard = FileClipboard(targets, ClipboardAction.MOVE)
                                                    },
                                                    onDelete = {
                                                        val targets = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file)
                                                        filesToDelete = targets
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Status Bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(cardBg)
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val statusText = when {
                                        activeTab.isRecycleBin -> "${displayedTrash.size} items di Recycle Bin"
                                        activeTab.isHome && selectedFiles.isNotEmpty() -> "Selected: ${selectedFiles.first().name}"
                                        activeTab.isHome -> "Tap untuk membuka (Touch)  |  2x klik (Mouse)"
                                        selectedFiles.size > 1 -> "${displayedFiles.size} items  |  ${selectedFiles.size} dipilih"
                                        selectedFiles.size == 1 -> "${displayedFiles.size} items  |  ${selectedFiles.first().name}"
                                        else -> "${displayedFiles.size} items  |  Sort: ${sortOption.label}"
                                    }
                                    Text(
                                        text = statusText,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }

                        if (isDraggingBox) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val localStart = dragStartInRoot - containerOffsetInRoot
                                val localCurrent = dragCurrentInRoot - containerOffsetInRoot
                                val topLeft = Offset(min(localStart.x, localCurrent.x), min(localStart.y, localCurrent.y))
                                val size = Size(abs(localCurrent.x - localStart.x), abs(localCurrent.y - localStart.y))
                                drawRect(color = Color(0x330078D4), topLeft = topLeft, size = size)
                                drawRect(color = Color(0xFF0078D4), topLeft = topLeft, size = size, style = Stroke(width = 1.5f))
                            }
                        }

                        Box(modifier = Modifier.align(Alignment.Center)) {
                            DropdownMenu(
                                expanded = showBgMenu,
                                onDismissRequest = { showBgMenu = false; showSortSubmenu = false }
                            ) {
                                if (activeTab.isRecycleBin) {
                                    DropdownMenuItem(
                                        text = { Text("Empty Recycle Bin", color = Color(0xFFE53935)) },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFE53935)) },
                                        enabled = trashEntries.isNotEmpty(),
                                        onClick = { showBgMenu = false; showEmptyBinDialog = true }
                                    )
                                    HorizontalDivider()
                                } else if (!activeTab.isHome) {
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
                                        leadingIcon = { Icon(if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = null) },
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
        }

        if (isCompact) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.width(250.dp), drawerContainerColor = sidebarBg) {
                        SidebarContent(onItemSelected = { scope.launch { drawerState.close() } })
                    }
                }
            ) { MainScaffoldBody() }
        } else {
            MainScaffoldBody()
        }
    }

    // Dialog Archive Viewer (Lihat isi & ekstrak satu per satu)
    archiveToOpen?.let { archive ->
        AlertDialog(
            onDismissRequest = { archiveToOpen = null },
            title = {
                Column {
                    Text(archive.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (isLoadingArchive) "Membaca isi arsip..." else "${archiveEntries.size} item ditemukan",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            },
            text = {
                if (isLoadingArchive) {
                    Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (archiveEntries.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        Text("Arsip kosong atau terkunci password / format RAR5.", fontSize = 12.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(archiveEntries) { entry ->
                            val shortName = entry.name.trimEnd('/').substringAfterLast('/')
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (entry.isDirectory) Color(0xFFFFCA28) else Color(0xFF0067C0),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(shortName, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = if (entry.isDirectory) "Folder" else formatSize(entry.size),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                        )
                                    }
                                    if (!entry.isDirectory) {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    Toast.makeText(context, "Mengekstrak $shortName...", Toast.LENGTH_SHORT).show()
                                                    val destDir = archive.parentFile ?: activeTab.dir
                                                    val ok = extractSingleEntry(archive, entry.name, destDir)
                                                    Toast.makeText(
                                                        context,
                                                        if (ok) "Berhasil: $shortName diekstrak ke ${destDir.name}" else "Gagal mengekstrak $shortName",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    if (ok) refreshTrigger++
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("Ekstrak", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (archiveEntries.isNotEmpty()) {
                    TextButton(onClick = {
                        val targetArchive = archive
                        archiveToOpen = null
                        scope.launch {
                            Toast.makeText(context, "Mengekstrak semua isi...", Toast.LENGTH_SHORT).show()
                            val destDir = File(targetArchive.parentFile ?: activeTab.dir, targetArchive.nameWithoutExtension)
                            val ok = extractArchive(targetArchive, destDir)
                            Toast.makeText(
                                context,
                                if (ok) "Berhasil diekstrak ke ${destDir.name}" else "Gagal mengekstrak",
                                Toast.LENGTH_SHORT
                            ).show()
                            if (ok) refreshTrigger++
                        }
                    }) { Text("Ekstrak Semua") }
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        val f = archive
                        archiveToOpen = null
                        openFile(context, f)
                    }) { Text("Open with...") }
                    TextButton(onClick = { archiveToOpen = null }) { Text("Tutup") }
                }
            }
        )
    }

    // Dialog Konfirmasi Keluar
    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Keluar dari aplikasi?") },
            text = { Text("Apakah Anda yakin ingin menutup FinManager?") },
            confirmButton = {
                TextButton(onClick = { showExitDialog = false; activity?.finish() }) {
                    Text("Keluar", color = Color(0xFFE53935))
                }
            },
            dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("Batal") } }
        )
    }

    // Dialog Kosongkan Recycle Bin
    if (showEmptyBinDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyBinDialog = false },
            title = { Text("Kosongkan Recycle Bin?") },
            text = { Text("Semua ${trashEntries.size} item di dalam Recycle Bin akan dihapus permanen dan tidak dapat dipulihkan.") },
            confirmButton = {
                TextButton(onClick = { showEmptyBinDialog = false; emptyRecycleBin() }) {
                    Text("Kosongkan", color = Color(0xFFE53935))
                }
            },
            dismissButton = { TextButton(onClick = { showEmptyBinDialog = false }) { Text("Batal") } }
        )
    }

    // Dialog Compress to ZIP
    if (showCompressDialog) {
        AlertDialog(
            onDismissRequest = { showCompressDialog = false },
            title = { Text("Compress to ZIP") },
            text = {
                OutlinedTextField(
                    value = compressZipName,
                    onValueChange = { compressZipName = it },
                    placeholder = { Text("Nama file arsip") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val raw = compressZipName.trim().ifEmpty { "archive" }
                    val finalName = if (raw.lowercase().endsWith(".zip")) raw else "$raw.zip"
                    val targets = compressTargetFiles
                    showCompressDialog = false
                    scope.launch {
                        Toast.makeText(context, "Mengompres ke $finalName...", Toast.LENGTH_SHORT).show()
                        val ok = compressToZip(targets, File(activeTab.dir, finalName))
                        Toast.makeText(
                            context,
                            if (ok) "Berhasil dibuat: $finalName" else "Gagal mengompres file",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (ok) {
                            selectedFiles = emptySet()
                            refreshTrigger++
                        }
                    }
                }) { Text("Create ZIP") }
            },
            dismissButton = {
                TextButton(onClick = { showCompressDialog = false }) { Text("Cancel") }
            }
        )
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
            dismissButton = { TextButton(onClick = { newFolderName = ""; showNewFolderDialog = false }) { Text("Cancel") } }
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
                        val created = try { File(activeTab.dir, finalName).createNewFile() } catch (e: Exception) { false }
                        Toast.makeText(context, if (created) "File dibuat: $finalName" else "Gagal membuat file", Toast.LENGTH_SHORT).show()
                        if (created) refreshTrigger++
                    }
                    newTextFileName = ""
                    showNewTextFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newTextFileName = ""; showNewTextFileDialog = false }) { Text("Cancel") } }
        )
    }

    // Dialog Properties
    if (showPropertiesDialog) {
        val currentInfo = getStorageSummary(rootDir)
        AlertDialog(
            onDismissRequest = { showPropertiesDialog = false },
            title = { Text("Properties") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when {
                            activeTab.isHome -> "Location: Home"
                            activeTab.isRecycleBin -> "Location: Recycle Bin"
                            else -> "Folder: ${activeTab.dir.name}"
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    if (activeTab.isRecycleBin) {
                        Text(text = "Items: ${displayedTrash.size}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    } else if (!activeTab.isHome) {
                        Text(text = "Items: ${displayedFiles.size}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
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
            confirmButton = { TextButton(onClick = { showPropertiesDialog = false }) { Text("OK") } }
        )
    }

    // Dialog Hapus -> Recycle Bin
    if (filesToDelete.isNotEmpty()) {
        val label = if (filesToDelete.size == 1) "\"${filesToDelete.first().name}\"" else "${filesToDelete.size} item"
        AlertDialog(
            onDismissRequest = { filesToDelete = emptyList() },
            title = { Text("Pindahkan ke Recycle Bin?") },
            text = { Text("Pindahkan $label ke Recycle Bin? Anda masih dapat memulihkannya nanti.") },
            confirmButton = {
                TextButton(onClick = {
                    val targets = filesToDelete
                    filesToDelete = emptyList()
                    moveToRecycleBin(targets)
                }) { Text("Hapus", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { filesToDelete = emptyList() }) { Text("Batal") } }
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
                            selectedFiles = setOf(newFile)
                            refreshTrigger++
                        }
                    }
                    fileToRename = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { fileToRename = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun TrashItemRow(
    entry: TrashEntry,
    cardBg: Color,
    borderColor: Color,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    val file = File(entry.trashFilePath)
    Surface(
        color = cardBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                contentDescription = null,
                tint = if (entry.isDirectory) Color(0xFFFFCA28) else Color(0xFF0067C0),
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = entry.originalName, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = (if (entry.isDirectory) "Folder" else formatSize(file.length())) +
                        " • Asal: " + (File(entry.originalPath).parentFile?.name ?: "Internal"),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
            IconButton(onClick = onRestore) {
                Icon(Icons.Rounded.Restore, contentDescription = "Restore", tint = Color(0xFF2E7D32))
            }
            IconButton(onClick = onDeleteForever) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete Forever", tint = Color(0xFFE53935))
            }
        }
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
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onUnpin: (() -> Unit)? = null
) {
    var pointerType by remember { mutableStateOf(PointerType.Touch) }
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            color = cardBg,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp)
                .adaptiveItemPointer { pointerType = it }
                .pointerInput(onUnpin) {
                    if (onUnpin != null) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.buttons.isSecondaryPressed) menuExpanded = true
                            }
                        }
                    }
                }
                .combinedClickable(
                    onClick = { if (pointerType == PointerType.Mouse) onSelect() else onOpen() },
                    onDoubleClick = onOpen,
                    onLongClick = { if (onUnpin != null) menuExpanded = true }
                )
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    modifier = Modifier.size(14.dp).align(Alignment.TopEnd)
                )
                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(item.icon, contentDescription = null, tint = item.iconTint, modifier = Modifier.size(30.dp))
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = item.label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (onUnpin != null) {
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(text = { Text("Open") }, onClick = { menuExpanded = false; onOpen() })
                DropdownMenuItem(text = { Text("Unpin from Quick access") }, onClick = { menuExpanded = false; onUnpin() })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemRow(
    file: File,
    isSelected: Boolean,
    isPinned: Boolean,
    cardBg: Color,
    borderColor: Color,
    onBoundsChanged: (Rect) -> Unit,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onContextTrigger: () -> Unit,
    onTogglePin: () -> Unit,
    onExtract: () -> Unit,
    onCompress: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var pointerType by remember { mutableStateOf(PointerType.Touch) }

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .adaptiveItemPointer { pointerType = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.buttons.isSecondaryPressed) {
                            onContextTrigger()
                            menuExpanded = true
                        }
                    }
                }
            }
            .combinedClickable(
                onClick = { if (pointerType == PointerType.Mouse) onSelect() else onOpen() },
                onDoubleClick = onOpen,
                onLongClick = { onContextTrigger(); menuExpanded = true }
            )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when {
                    file.isDirectory -> Icons.Rounded.Folder
                    isArchiveFile(file) -> Icons.Rounded.FolderZip
                    else -> Icons.Rounded.InsertDriveFile
                },
                contentDescription = null,
                tint = when {
                    file.isDirectory -> Color(0xFFFFCA28)
                    isArchiveFile(file) -> Color(0xFF7B1FA2)
                    else -> Color(0xFF0067C0)
                },
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = file.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    DropdownMenuItem(text = { Text("Open") }, onClick = { menuExpanded = false; onOpen() })
                    if (isArchiveFile(file)) {
                        DropdownMenuItem(text = { Text("Extract here") }, onClick = { menuExpanded = false; onExtract() })
                    }
                    DropdownMenuItem(text = { Text("Compress to ZIP") }, onClick = { menuExpanded = false; onCompress() })
                    if (file.isDirectory) {
                        DropdownMenuItem(
                            text = { Text(if (isPinned) "Unpin from Quick access" else "Pin to Quick access") },
                            onClick = { menuExpanded = false; onTogglePin() }
                        )
                    }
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
    isPinned: Boolean,
    cardBg: Color,
    borderColor: Color,
    onBoundsChanged: (Rect) -> Unit,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onContextTrigger: () -> Unit,
    onTogglePin: () -> Unit,
    onExtract: () -> Unit,
    onCompress: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var pointerType by remember { mutableStateOf(PointerType.Touch) }

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .adaptiveItemPointer { pointerType = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.buttons.isSecondaryPressed) {
                            onContextTrigger()
                            menuExpanded = true
                        }
                    }
                }
            }
            .combinedClickable(
                onClick = { if (pointerType == PointerType.Mouse) onSelect() else onOpen() },
                onDoubleClick = onOpen,
                onLongClick = { onContextTrigger(); menuExpanded = true }
            )
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = when {
                        file.isDirectory -> Icons.Rounded.Folder
                        isArchiveFile(file) -> Icons.Rounded.FolderZip
                        else -> Icons.Rounded.InsertDriveFile
                    },
                    contentDescription = null,
                    tint = when {
                        file.isDirectory -> Color(0xFFFFCA28)
                        isArchiveFile(file) -> Color(0xFF7B1FA2)
                        else -> Color(0xFF0067C0)
                    },
                    modifier = Modifier.size(38.dp).align(Alignment.Center)
                )
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Open") }, onClick = { menuExpanded = false; onOpen() })
                        if (isArchiveFile(file)) {
                            DropdownMenuItem(text = { Text("Extract here") }, onClick = { menuExpanded = false; onExtract() })
                        }
                        DropdownMenuItem(text = { Text("Compress to ZIP") }, onClick = { menuExpanded = false; onCompress() })
                        if (file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text(if (isPinned) "Unpin from Quick access" else "Pin to Quick access") },
                                onClick = { menuExpanded = false; onTogglePin() }
                            )
                        }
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

fun isArchiveFile(file: File): Boolean {
    if (!file.isFile) return false
    val ext = file.extension.lowercase()
    return ext in setOf("zip", "rar", "7z", "tar", "gz", "tgz")
}

suspend fun listArchiveEntries(archiveFile: File): List<ArchiveEntryItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<ArchiveEntryItem>()
    val ext = archiveFile.extension.lowercase()
    val nameLower = archiveFile.name.lowercase()
    try {
        when {
            ext == "zip" -> {
                ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        result.add(ArchiveEntryItem(entry.name, entry.isDirectory, entry.size.coerceAtLeast(0L)))
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            ext == "7z" -> {
                SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                    var entry = sevenZ.nextEntry
                    while (entry != null) {
                        result.add(ArchiveEntryItem(entry.name, entry.isDirectory, entry.size.coerceAtLeast(0L)))
                        entry = sevenZ.nextEntry
                    }
                }
            }
            ext == "rar" -> {
                Archive(archiveFile).use { archive ->
                    var header = archive.nextFileHeader()
                    while (header != null) {
                        val cleanName = header.fileName.replace("\\", "/")
                        result.add(ArchiveEntryItem(cleanName, header.isDirectory, header.fullUnpackSize.coerceAtLeast(0L)))
                        header = archive.nextFileHeader()
                    }
                }
            }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
                    TarArchiveInputStream(gzis).use { tais ->
                        var entry = tais.nextEntry
                        while (entry != null) {
                            result.add(ArchiveEntryItem(entry.name, entry.isDirectory, entry.size.coerceAtLeast(0L)))
                            entry = tais.nextEntry
                        }
                    }
                }
            }
            ext == "tar" -> {
                TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { tais ->
                    var entry = tais.nextEntry
                    while (entry != null) {
                        result.add(ArchiveEntryItem(entry.name, entry.isDirectory, entry.size.coerceAtLeast(0L)))
                        entry = tais.nextEntry
                    }
                }
            }
            ext == "gz" -> {
                val outName = archiveFile.nameWithoutExtension.ifEmpty { "extracted" }
                result.add(ArchiveEntryItem(outName, false, archiveFile.length()))
            }
        }
    } catch (e: Exception) {
        return@withContext emptyList()
    }
    result.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
}

suspend fun extractSingleEntry(
    archiveFile: File,
    targetEntryName: String,
    destDir: File
): Boolean = withContext(Dispatchers.IO) {
    try {
        if (!destDir.exists()) destDir.mkdirs()
        val ext = archiveFile.extension.lowercase()
        val nameLower = archiveFile.name.lowercase()
        val fileNameOnly = File(targetEntryName.trimEnd('/')).name
        val outFile = File(destDir, fileNameOnly)

        when {
            ext == "zip" -> {
                ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (entry.name == targetEntryName && !entry.isDirectory) {
                            FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                            return@withContext true
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                false
            }
            ext == "7z" -> {
                SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                    var entry = sevenZ.nextEntry
                    val buffer = ByteArray(8192)
                    while (entry != null) {
                        if (entry.name == targetEntryName && !entry.isDirectory) {
                            FileOutputStream(outFile).use { fos ->
                                var read: Int
                                while (sevenZ.read(buffer).also { read = it } != -1) fos.write(buffer, 0, read)
                            }
                            return@withContext true
                        }
                        entry = sevenZ.nextEntry
                    }
                }
                false
            }
            ext == "rar" -> {
                Archive(archiveFile).use { archive ->
                    var header = archive.nextFileHeader()
                    while (header != null) {
                        val cleanName = header.fileName.replace("\\", "/")
                        if (cleanName == targetEntryName && !header.isDirectory) {
                            FileOutputStream(outFile).use { fos -> archive.extractFile(header, fos) }
                            return@withContext true
                        }
                        header = archive.nextFileHeader()
                    }
                }
                false
            }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
                    TarArchiveInputStream(gzis).use { tais ->
                        var entry = tais.nextEntry
                        while (entry != null) {
                            if (entry.name == targetEntryName && !entry.isDirectory) {
                                FileOutputStream(outFile).use { fos -> tais.copyTo(fos) }
                                return@withContext true
                            }
                            entry = tais.nextEntry
                        }
                    }
                }
                false
            }
            ext == "tar" -> {
                TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { tais ->
                    var entry = tais.nextEntry
                    while (entry != null) {
                        if (entry.name == targetEntryName && !entry.isDirectory) {
                            FileOutputStream(outFile).use { fos -> tais.copyTo(fos) }
                            return@withContext true
                        }
                        entry = tais.nextEntry
                    }
                }
                false
            }
            ext == "gz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
                    FileOutputStream(outFile).use { fos -> gzis.copyTo(fos) }
                }
                true
            }
            else -> false
        }
    } catch (e: Exception) {
        false
    }
}

suspend fun extractArchive(archiveFile: File, destDir: File): Boolean = withContext(Dispatchers.IO) {
    try {
        if (!destDir.exists()) destDir.mkdirs()
        val ext = archiveFile.extension.lowercase()
        val nameLower = archiveFile.name.lowercase()
        when {
            ext == "zip" -> {
                ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(destDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException("Zip slip detected")
                        if (entry.isDirectory) outFile.mkdirs()
                        else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                true
            }
            ext == "7z" -> {
                SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                    var entry = sevenZ.nextEntry
                    val buffer = ByteArray(8192)
                    while (entry != null) {
                        val outFile = File(destDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException("Path traversal detected")
                        if (entry.isDirectory) outFile.mkdirs()
                        else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                var read: Int
                                while (sevenZ.read(buffer).also { read = it } != -1) fos.write(buffer, 0, read)
                            }
                        }
                        entry = sevenZ.nextEntry
                    }
                }
                true
            }
            ext == "rar" -> {
                Archive(archiveFile).use { archive ->
                    var header = archive.nextFileHeader()
                    while (header != null) {
                        val outFile = File(destDir, header.fileName.replace("\\", "/"))
                        if (!outFile.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException("Path traversal detected")
                        if (header.isDirectory) outFile.mkdirs()
                        else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos -> archive.extractFile(header, fos) }
                        }
                        header = archive.nextFileHeader()
                    }
                }
                true
            }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
                    TarArchiveInputStream(gzis).use { tais ->
                        var entry = tais.nextEntry
                        while (entry != null) {
                            val outFile = File(destDir, entry.name)
                            if (!outFile.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException("Path traversal detected")
                            if (entry.isDirectory) outFile.mkdirs()
                            else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos -> tais.copyTo(fos) }
                            }
                            entry = tais.nextEntry
                        }
                    }
                }
                true
            }
            ext == "tar" -> {
                TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { tais ->
                    var entry = tais.nextEntry
                    while (entry != null) {
                        val outFile = File(destDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException("Path traversal detected")
                        if (entry.isDirectory) outFile.mkdirs()
                        else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos -> tais.copyTo(fos) }
                        }
                        entry = tais.nextEntry
                    }
                }
                true
            }
            ext == "gz" -> {
                val outName = archiveFile.nameWithoutExtension.ifEmpty { "extracted" }
                val outFile = File(destDir, outName)
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
                    FileOutputStream(outFile).use { fos -> gzis.copyTo(fos) }
                }
                true
            }
            else -> false
        }
    } catch (e: Exception) {
        false
    }
}

suspend fun compressToZip(files: List<File>, outputZip: File): Boolean = withContext(Dispatchers.IO) {
    try {
        ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
            fun addFile(file: File, baseName: String) {
                if (file.isDirectory) {
                    val children = file.listFiles() ?: emptyArray()
                    if (children.isEmpty()) {
                        zos.putNextEntry(ZipEntry("$baseName/"))
                        zos.closeEntry()
                    } else {
                        children.forEach { child -> addFile(child, "$baseName/${child.name}") }
                    }
                } else {
                    zos.putNextEntry(ZipEntry(baseName))
                    FileInputStream(file).use { fis -> fis.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            files.forEach { f -> addFile(f, f.name) }
        }
        true
    } catch (e: Exception) {
        false
    }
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

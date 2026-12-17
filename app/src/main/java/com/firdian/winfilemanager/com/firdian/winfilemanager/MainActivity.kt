package com.firdian.winfilemanager

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.firdian.winfilemanager.ui.theme.WinFileManagerTheme
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.min

enum class ClipboardAction { COPY, MOVE }
enum class ViewMode { LIST, GRID, DETAILS }
enum class ConflictChoice { REPLACE, SKIP, KEEP_BOTH }
enum class SortOption(val label: String) {
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    SIZE_DESC("Size (Largest)"),
    SIZE_ASC("Size (Smallest)"),
    DATE_DESC("Date (Newest)"),
    DATE_ASC("Date (Oldest)"),
    TYPE_ASC("Type")
}

sealed class UndoAction {
    data class Rename(val oldFile: File, val newFile: File) : UndoAction()
    data class BatchRename(val pairs: List<Pair<File, File>>) : UndoAction()
    data class Move(val moves: List<Pair<File, File>>) : UndoAction()
    data class DeleteToBin(val entries: List<TrashEntry>) : UndoAction()
}

data class FileClipboard(val files: List<File>, val action: ClipboardAction)

data class ExplorerTab(
    val id: Int,
    val isHome: Boolean = true,
    val isRecycleBin: Boolean = false,
    val dir: File,
    val backStack: List<File> = emptyList(),
    val forwardStack: List<File> = emptyList()
)

data class PinnedItem(
    val label: String,
    val icon: ImageVector,
    val iconTint: Color,
    val dir: File,
    val isDefault: Boolean = false
)

data class DriveItem(
    val label: String,
    val dir: File,
    val isInternal: Boolean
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

data class FileStats(
    val totalSize: Long,
    val fileCount: Int,
    val folderCount: Int
)

data class ApkDetails(
    val packageName: String,
    val versionName: String,
    val versionCode: Long
)

private const val PREFS_NAME = "win_file_manager_prefs"
private const val KEY_CUSTOM_PINS = "custom_pinned_paths"
private const val KEY_TRASH_ENTRIES = "recycle_bin_entries"
private const val KEY_RECENT_FOLDERS = "recent_folder_paths"

fun getRecycleBinDir(rootDir: File): File {
    val dir = File(rootDir, ".FinManagerRecycleBin")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

fun getAvailableDrives(context: Context, internalRoot: File): List<DriveItem> {
    val drives = mutableListOf(DriveItem("Internal Storage", internalRoot, true))
    try {
        val extDirs = context.getExternalFilesDirs(null)
        extDirs.drop(1).forEachIndexed { idx, appDir ->
            if (appDir != null) {
                val rootPath = appDir.absolutePath.substringBefore("/Android/data")
                val sdRoot = File(rootPath)
                if (sdRoot.exists() && sdRoot.canRead()) {
                    drives.add(DriveItem("External / OTG ${idx + 1}", sdRoot, false))
                }
            }
        }
    } catch (_: Exception) {}
    return drives
}

fun loadStringListPref(context: Context, key: String): List<String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(key, "") ?: ""
    if (raw.isBlank()) return emptyList()
    return raw.split("\n").filter { it.isNotBlank() }
}

fun saveStringListPref(context: Context, key: String, items: List<String>) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(key, items.distinct().joinToString("\n")).apply()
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
    val availableDrives = remember { getAvailableDrives(context, rootDir) }
    val rootFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }

    // Manajemen Multi-Tab & Dual Pane (Split View)
    var nextTabId by remember { mutableStateOf(2) }
    var tabs by remember { mutableStateOf(listOf(ExplorerTab(id = 1, isHome = true, isRecycleBin = false, dir = rootDir))) }
    var activeTabId by remember { mutableStateOf(1) }
    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.first()

    var splitViewEnabled by remember { mutableStateOf(false) }
    var secondaryDir by remember { mutableStateOf(File(rootDir, "Download").takeIf { it.exists() } ?: rootDir) }

    var refreshTrigger by remember { mutableStateOf(0) }
    var viewMode by remember { mutableStateOf(ViewMode.LIST) }
    var showHiddenItems by remember { mutableStateOf(false) }
    var showPreviewPane by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var deepSearchEnabled by remember { mutableStateOf(false) }
    var showSearchBarCompact by remember { mutableStateOf(false) }
    var sortOption by remember { mutableStateOf(SortOption.NAME_ASC) }

    // Progress overlay state + persentase nyata (0f..1f) + Cancel Job
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var busyProgress by remember { mutableStateOf<Float?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    // Undo Stack
    var undoStack by remember { mutableStateOf<List<UndoAction>>(emptyList()) }

    // State Custom Pinned Folders, Recent Folders, Sidebar Tree & Recycle Bin
    var customPinnedPaths by remember { mutableStateOf(loadStringListPref(context, KEY_CUSTOM_PINS)) }
    var recentFolderPaths by remember { mutableStateOf(loadStringListPref(context, KEY_RECENT_FOLDERS)) }
    var expandedSidebarPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var trashEntries by remember { mutableStateOf(loadTrashEntries(context)) }

    // State Conflict Dialog saat Paste
    var pendingPasteConflict by remember { mutableStateOf<Pair<FileClipboard, Int>?>(null) }

    // State Batch Rename Dialog
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var batchRenamePrefix by remember { mutableStateOf("") }

    // State Archive Viewer + Password Input
    var archiveToOpen by remember { mutableStateOf<File?>(null) }
    var archivePassword by remember { mutableStateOf("") }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var archiveEntries by remember { mutableStateOf<List<ArchiveEntryItem>>(emptyList()) }
    var isLoadingArchive by remember { mutableStateOf(false) }
    var archiveNeedsPassword by remember { mutableStateOf(false) }

    LaunchedEffect(archiveToOpen, archivePassword) {
        val file = archiveToOpen
        if (file != null) {
            isLoadingArchive = true
            val (entries, locked) = listArchiveEntries(file, archivePassword.ifBlank { null })
            archiveEntries = entries
            archiveNeedsPassword = locked
            if (locked) showPasswordDialog = true
            isLoadingArchive = false
        } else {
            archiveEntries = emptyList()
            archiveNeedsPassword = false
        }
    }

    // State Multi-Select & Kotak Blok (khusus Mouse)
    var selectedFiles by remember { mutableStateOf<Set<File>>(emptySet()) }
    var lastClickedFile by remember { mutableStateOf<File?>(null) }
    var isCtrlDown by remember { mutableStateOf(false) }
    var isShiftDown by remember { mutableStateOf(false) }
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
    var propertiesTarget by remember { mutableStateOf<File?>(null) }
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
            saveStringListPref(context, KEY_CUSTOM_PINS, customPinnedPaths)
            Toast.makeText(context, "Dihapus dari Quick access: ${dir.name}", Toast.LENGTH_SHORT).show()
        } else {
            customPinnedPaths = customPinnedPaths + path
            saveStringListPref(context, KEY_CUSTOM_PINS, customPinnedPaths)
            Toast.makeText(context, "Disematkan ke Quick access: ${dir.name}", Toast.LENGTH_SHORT).show()
        }
    }

    fun recordRecentFolder(dir: File) {
        if (dir.absolutePath == rootDir.absolutePath || dir.absolutePath == recycleBinDir.absolutePath) return
        val updated = (listOf(dir.absolutePath) + recentFolderPaths.filter { it != dir.absolutePath }).take(6)
        recentFolderPaths = updated
        saveStringListPref(context, KEY_RECENT_FOLDERS, updated)
    }

    fun navigateTo(isHome: Boolean, dir: File, isRecycleBin: Boolean = false, recordHistory: Boolean = true) {
        if (!isHome && !isRecycleBin) recordRecentFolder(dir)
        tabs = tabs.map { tab ->
            if (tab.id == activeTab.id) {
                val newBack = if (recordHistory && !tab.isHome && !tab.isRecycleBin && tab.dir.absolutePath != dir.absolutePath) {
                    (tab.backStack + tab.dir).takeLast(30)
                } else tab.backStack
                tab.copy(
                    isHome = isHome,
                    isRecycleBin = isRecycleBin,
                    dir = dir,
                    backStack = if (isHome || isRecycleBin) emptyList() else newBack,
                    forwardStack = if (recordHistory) emptyList() else tab.forwardStack
                )
            } else tab
        }
        searchQuery = ""
        showSearchBarCompact = false
        selectedFiles = emptySet()
        lastClickedFile = null
        itemBounds.clear()
    }

    fun goBack() {
        if (activeTab.isRecycleBin) {
            navigateTo(isHome = true, dir = rootDir, isRecycleBin = false, recordHistory = false)
            return
        }
        if (activeTab.backStack.isNotEmpty()) {
            val prev = activeTab.backStack.last()
            tabs = tabs.map { tab ->
                if (tab.id == activeTab.id) {
                    tab.copy(
                        isHome = false,
                        isRecycleBin = false,
                        dir = prev,
                        backStack = tab.backStack.dropLast(1),
                        forwardStack = (tab.forwardStack + tab.dir).takeLast(30)
                    )
                } else tab
            }
            selectedFiles = emptySet()
            itemBounds.clear()
        } else if (!activeTab.isHome) {
            val parent = activeTab.dir.parentFile
            if (parent != null && parent.absolutePath.startsWith(rootDir.absolutePath)) {
                navigateTo(false, parent, false, recordHistory = false)
            } else {
                navigateTo(true, rootDir, false, recordHistory = false)
            }
        }
    }

    fun goForward() {
        if (activeTab.forwardStack.isNotEmpty()) {
            val next = activeTab.forwardStack.last()
            tabs = tabs.map { tab ->
                if (tab.id == activeTab.id) {
                    tab.copy(
                        isHome = false,
                        isRecycleBin = false,
                        dir = next,
                        backStack = (tab.backStack + tab.dir).takeLast(30),
                        forwardStack = tab.forwardStack.dropLast(1)
                    )
                } else tab
            }
            selectedFiles = emptySet()
            itemBounds.clear()
        }
    }

    fun goUp() {
        if (activeTab.isHome || activeTab.isRecycleBin) return
        val parent = activeTab.dir.parentFile
        if (parent != null && parent.absolutePath.startsWith(rootDir.absolutePath)) {
            navigateTo(false, parent, false)
        } else {
            navigateTo(true, rootDir, false)
        }
    }

    fun openNewTab() {
        val newTab = ExplorerTab(id = nextTabId++, isHome = true, isRecycleBin = false, dir = rootDir)
        tabs = tabs + newTab
        activeTabId = newTab.id
        selectedFiles = emptySet()
        itemBounds.clear()
    }

    fun closeActiveTab() {
        if (tabs.size <= 1) return
        val remaining = tabs.filter { it.id != activeTab.id }
        tabs = remaining
        activeTabId = remaining.last().id
        selectedFiles = emptySet()
        itemBounds.clear()
    }

    fun moveActiveTab(delta: Int) {
        val idx = tabs.indexOfFirst { it.id == activeTab.id }
        val targetIdx = idx + delta
        if (idx >= 0 && targetIdx in tabs.indices) {
            val mutable = tabs.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(targetIdx, item)
            tabs = mutable
        }
    }

    fun handleMouseSelection(file: File, displayedList: List<File>) {
        when {
            isShiftDown && lastClickedFile != null -> {
                val startIdx = displayedList.indexOf(lastClickedFile)
                val endIdx = displayedList.indexOf(file)
                if (startIdx >= 0 && endIdx >= 0) {
                    val range = if (startIdx <= endIdx) startIdx..endIdx else endIdx..startIdx
                    selectedFiles = displayedList.slice(range).toSet()
                } else {
                    selectedFiles = setOf(file)
                }
            }
            isCtrlDown -> {
                selectedFiles = if (file in selectedFiles) selectedFiles - file else selectedFiles + file
                lastClickedFile = file
            }
            else -> {
                selectedFiles = setOf(file)
                lastClickedFile = file
            }
        }
    }

    fun performUndo() {
        val action = undoStack.lastOrNull()
        if (action == null) {
            Toast.makeText(context, "Tidak ada aksi untuk di-undo", Toast.LENGTH_SHORT).show()
            return
        }
        undoStack = undoStack.dropLast(1)
        when (action) {
            is UndoAction.Rename -> {
                if (action.newFile.exists() && action.newFile.renameTo(action.oldFile)) {
                    Toast.makeText(context, "Undo rename: ${action.oldFile.name}", Toast.LENGTH_SHORT).show()
                    refreshTrigger++
                }
            }
            is UndoAction.BatchRename -> {
                var ok = 0
                action.pairs.reversed().forEach { (oldFile, newFile) ->
                    if (newFile.exists() && newFile.renameTo(oldFile)) ok++
                }
                Toast.makeText(context, "Undo batch rename: $ok item dikembalikan", Toast.LENGTH_SHORT).show()
                refreshTrigger++
            }
            is UndoAction.Move -> {
                var ok = 0
                action.moves.forEach { (orig, moved) ->
                    if (moved.exists() && moved.renameTo(orig)) ok++
                }
                Toast.makeText(context, "Undo move: $ok item dikembalikan", Toast.LENGTH_SHORT).show()
                refreshTrigger++
            }
            is UndoAction.DeleteToBin -> {
                val remaining = trashEntries.toMutableList()
                var ok = 0
                action.entries.forEach { entry ->
                    val src = File(entry.trashFilePath)
                    val dest = File(entry.originalPath)
                    dest.parentFile?.mkdirs()
                    if (src.exists() && src.renameTo(dest)) {
                        remaining.removeAll { it.id == entry.id }
                        ok++
                    }
                }
                trashEntries = remaining
                saveTrashEntries(context, remaining)
                Toast.makeText(context, "Undo delete: $ok item dipulihkan", Toast.LENGTH_SHORT).show()
                refreshTrigger++
            }
        }
    }

    fun executePasteWithConflict(clip: FileClipboard, targetDir: File = activeTab.dir, conflictChoice: ConflictChoice? = null) {
        if (targetDir.absolutePath == recycleBinDir.absolutePath) return
        val hasConflict = conflictChoice == null && clip.files.any { File(targetDir, it.name).exists() && it.parentFile?.absolutePath != targetDir.absolutePath }
        if (hasConflict && targetDir.absolutePath == activeTab.dir.absolutePath) {
            pendingPasteConflict = clip to clip.files.count { File(targetDir, it.name).exists() }
            return
        }
        val mode = conflictChoice ?: ConflictChoice.KEEP_BOTH
        activeJob = scope.launch {
            val total = clip.files.size.coerceAtLeast(1)
            busyProgress = 0f
            busyMessage = "${if (clip.action == ClipboardAction.COPY) "Menyalin" else "Memindahkan"} $total item..."
            val movedPairs = mutableListOf<Pair<File, File>>()
            val successCount = withContext(Dispatchers.IO) {
                var count = 0
                clip.files.forEachIndexed { idx, src ->
                    withContext(Dispatchers.Main) {
                        busyMessage = "${if (clip.action == ClipboardAction.COPY) "Menyalin" else "Memindahkan"}: ${src.name}"
                        busyProgress = idx.toFloat() / total.toFloat()
                    }
                    var target = File(targetDir, src.name)
                    if (target.exists()) {
                        when (mode) {
                            ConflictChoice.SKIP -> return@forEachIndexed
                            ConflictChoice.REPLACE -> {
                                if (target.absolutePath == src.absolutePath) return@forEachIndexed
                                if (target.isDirectory) target.deleteRecursively() else target.delete()
                            }
                            ConflictChoice.KEEP_BOTH -> {
                                val base = src.nameWithoutExtension
                                val ext = if (src.extension.isNotEmpty() && !src.isDirectory) ".${src.extension}" else ""
                                target = File(targetDir, "${base}_copy_${System.currentTimeMillis() % 10000}$ext")
                            }
                        }
                    }
                    val ok = try {
                        if (clip.action == ClipboardAction.COPY) {
                            if (src.isDirectory) src.copyRecursively(target, true)
                            else { src.copyTo(target, true); true }
                        } else {
                            if (src.renameTo(target)) {
                                movedPairs.add(src to target)
                                true
                            } else {
                                if (src.isDirectory) {
                                    src.copyRecursively(target, true)
                                    src.deleteRecursively()
                                } else {
                                    src.copyTo(target, true)
                                    src.delete()
                                }
                                movedPairs.add(src to target)
                                true
                            }
                        }
                    } catch (e: Exception) { false }
                    if (ok) count++
                }
                count
            }
            busyProgress = 1f
            busyMessage = null
            busyProgress = null
            activeJob = null
            if (movedPairs.isNotEmpty()) {
                undoStack = (undoStack + UndoAction.Move(movedPairs)).takeLast(15)
            }
            Toast.makeText(
                context,
                if (successCount > 0) "$successCount item berhasil ditempel ke ${targetDir.name}" else "Tidak ada item yang ditempel",
                Toast.LENGTH_SHORT
            ).show()
            if (successCount > 0) {
                if (clip.action == ClipboardAction.MOVE) clipboard = null
                selectedFiles = emptySet()
                refreshTrigger++
            }
        }
    }

    fun moveToRecycleBin(targets: List<File>) {
        if (!recycleBinDir.exists()) recycleBinDir.mkdirs()
        activeJob = scope.launch {
            val total = targets.size.coerceAtLeast(1)
            busyProgress = 0f
            busyMessage = "Memindahkan $total item ke Recycle Bin..."
            val newlyAdded = mutableListOf<TrashEntry>()
            val movedCount = withContext(Dispatchers.IO) {
                val updated = trashEntries.toMutableList()
                var count = 0
                targets.forEachIndexed { idx, src ->
                    if (src.absolutePath == recycleBinDir.absolutePath) return@forEachIndexed
                    withContext(Dispatchers.Main) {
                        busyMessage = "Menghapus: ${src.name}"
                        busyProgress = idx.toFloat() / total.toFloat()
                    }
                    val entryId = "${System.currentTimeMillis()}_${count}_${src.name.hashCode()}"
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
                        val entry = TrashEntry(
                            id = entryId,
                            originalName = src.name,
                            originalPath = src.absolutePath,
                            trashFilePath = dest.absolutePath,
                            isDirectory = dest.isDirectory,
                            deletedAt = System.currentTimeMillis()
                        )
                        updated.add(entry)
                        newlyAdded.add(entry)
                        count++
                    }
                }
                if (count > 0) {
                    withContext(Dispatchers.Main) {
                        trashEntries = updated
                        saveTrashEntries(context, updated)
                    }
                }
                count
            }
            busyMessage = null
            busyProgress = null
            activeJob = null
            if (movedCount > 0) {
                undoStack = (undoStack + UndoAction.DeleteToBin(newlyAdded)).takeLast(15)
                selectedFiles = emptySet()
                refreshTrigger++
                Toast.makeText(context, "$movedCount item dipindahkan ke Recycle Bin (Ctrl+Z untuk Undo)", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Gagal memindahkan ke Recycle Bin", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun restoreFromRecycleBin(targets: List<TrashEntry>) {
        activeJob = scope.launch {
            busyMessage = "Memulihkan ${targets.size} item..."
            busyProgress = null
            val restoredCount = withContext(Dispatchers.IO) {
                val remaining = trashEntries.toMutableList()
                var count = 0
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
                        count++
                    }
                }
                if (count > 0) {
                    withContext(Dispatchers.Main) {
                        trashEntries = remaining
                        saveTrashEntries(context, remaining)
                    }
                }
                count
            }
            busyMessage = null
            activeJob = null
            if (restoredCount > 0) {
                selectedFiles = emptySet()
                refreshTrigger++
                Toast.makeText(context, "$restoredCount item berhasil dipulihkan", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Gagal memulihkan item", Toast.LENGTH_SHORT).show()
            }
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
        activeJob = scope.launch {
            busyMessage = "Mengosongkan Recycle Bin..."
            busyProgress = null
            withContext(Dispatchers.IO) {
                trashEntries.forEach { entry ->
                    val f = File(entry.trashFilePath)
                    if (f.exists()) {
                        if (f.isDirectory) f.deleteRecursively() else f.delete()
                    }
                }
            }
            trashEntries = emptyList()
            saveTrashEntries(context, emptyList())
            selectedFiles = emptySet()
            refreshTrigger++
            busyMessage = null
            activeJob = null
            Toast.makeText(context, "Recycle Bin berhasil dikosongkan", Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(enabled = true) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            selectedFiles.isNotEmpty() -> selectedFiles = emptySet()
            activeTab.isRecycleBin -> navigateTo(isHome = true, dir = rootDir, isRecycleBin = false, recordHistory = false)
            !activeTab.isHome -> goBack()
            else -> showExitDialog = true
        }
    }

    LaunchedEffect(Unit) {
        try { rootFocusRequester.requestFocus() } catch (_: Exception) {}
    }

    val recentFiles = remember(refreshTrigger, showHiddenItems) {
        listOf(File(rootDir, "Download"), File(rootDir, "Documents"))
            .filter { it.exists() && it.isDirectory }
            .flatMap { it.listFiles()?.toList() ?: emptyList() }
            .filter { it.isFile && (showHiddenItems || !it.name.startsWith(".")) }
            .sortedByDescending { it.lastModified() }
            .take(8)
    }

    val recentFolders = remember(recentFolderPaths) {
        recentFolderPaths.map { File(it) }.filter { it.exists() && it.isDirectory }
    }

    val folderFiles = remember(activeTab.dir, activeTab.isHome, activeTab.isRecycleBin, refreshTrigger, sortOption, showHiddenItems) {
        if (activeTab.isHome || activeTab.isRecycleBin) emptyList()
        else {
            val raw = activeTab.dir.listFiles()?.toList()
                ?.filter { it.absolutePath != recycleBinDir.absolutePath }
                ?.filter { showHiddenItems || !it.name.startsWith(".") }
                ?: emptyList()
            sortFilesList(raw, sortOption)
        }
    }

    val secondaryFiles = remember(secondaryDir, splitViewEnabled, refreshTrigger, sortOption, showHiddenItems) {
        if (!splitViewEnabled) emptyList()
        else {
            val raw = secondaryDir.listFiles()?.toList()
                ?.filter { it.absolutePath != recycleBinDir.absolutePath }
                ?.filter { showHiddenItems || !it.name.startsWith(".") }
                ?: emptyList()
            sortFilesList(raw, sortOption)
        }
    }

    var deepSearchResults by remember { mutableStateOf<List<File>>(emptyList()) }
    var isSearchingDeep by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, deepSearchEnabled, activeTab.dir, showHiddenItems) {
        if (deepSearchEnabled && searchQuery.isNotBlank() && !activeTab.isHome && !activeTab.isRecycleBin) {
            isSearchingDeep = true
            deepSearchResults = withContext(Dispatchers.IO) {
                val found = mutableListOf<File>()
                val q = searchQuery.lowercase()
                try {
                    activeTab.dir.walkTopDown()
                        .onEnter { dir ->
                            dir.absolutePath != recycleBinDir.absolutePath && (showHiddenItems || !dir.name.startsWith("."))
                        }
                        .forEach { file ->
                            if (file.absolutePath != activeTab.dir.absolutePath &&
                                (showHiddenItems || !file.name.startsWith(".")) &&
                                file.name.lowercase().contains(q)
                            ) {
                                found.add(file)
                                if (found.size >= 200) return@withContext found
                            }
                        }
                } catch (_: Exception) {}
                found
            }
            isSearchingDeep = false
        } else {
            deepSearchResults = emptyList()
            isSearchingDeep = false
        }
    }

    val displayedFiles = remember(folderFiles, searchQuery, deepSearchEnabled, deepSearchResults, sortOption) {
        when {
            searchQuery.isBlank() -> folderFiles
            deepSearchEnabled -> sortFilesList(deepSearchResults, sortOption)
            else -> folderFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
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
                onClick = { navigateTo(true, rootDir, false); onItemSelected() }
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
                val isExpanded = item.dir.absolutePath in expandedSidebarPaths
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                expandedSidebarPaths = if (isExpanded) expandedSidebarPaths - item.dir.absolutePath
                                else expandedSidebarPaths + item.dir.absolutePath
                            },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                                contentDescription = "Expand",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            SidebarRow(
                                label = item.label,
                                icon = item.icon,
                                iconTint = item.iconTint,
                                isSelected = isSelected,
                                showPin = true,
                                selectedBg = cardBg,
                                onClick = {
                                    if (!item.dir.exists()) item.dir.mkdirs()
                                    navigateTo(false, item.dir, false)
                                    onItemSelected()
                                }
                            )
                        }
                    }
                    if (isExpanded && item.dir.exists()) {
                        val subDirs = remember(item.dir, refreshTrigger, showHiddenItems) {
                            item.dir.listFiles()
                                ?.filter { it.isDirectory && it.absolutePath != recycleBinDir.absolutePath && (showHiddenItems || !it.name.startsWith(".")) }
                                ?.sortedBy { it.name.lowercase() }
                                ?.take(12)
                                ?: emptyList()
                        }
                        subDirs.forEach { sub ->
                            val subSelected = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath == sub.absolutePath
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (subSelected) cardBg else Color.Transparent)
                                    .clickable {
                                        navigateTo(false, sub, false)
                                        onItemSelected()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFFFFCA28), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(sub.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Drives",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
            )
            availableDrives.forEach { drive ->
                SidebarRow(
                    label = drive.label,
                    icon = if (drive.isInternal) Icons.Rounded.Storage else Icons.Rounded.Usb,
                    iconTint = if (drive.isInternal) Color(0xFF455A64) else Color(0xFF00897B),
                    isSelected = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath == drive.dir.absolutePath,
                    showPin = false,
                    selectedBg = cardBg,
                    onClick = { navigateTo(false, drive.dir, false); onItemSelected() }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            SidebarRow(
                label = if (trashEntries.isNotEmpty()) "Recycle Bin (${trashEntries.size})" else "Recycle Bin",
                icon = Icons.Rounded.DeleteOutline,
                iconTint = Color(0xFFE53935),
                isSelected = activeTab.isRecycleBin,
                showPin = false,
                selectedBg = cardBg,
                onClick = { navigateTo(false, recycleBinDir, true); onItemSelected() }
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                isCtrlDown = keyEvent.isCtrlPressed
                isShiftDown = keyEvent.isShiftPressed
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val ctrl = keyEvent.isCtrlPressed
                val alt = keyEvent.isAltPressed
                when {
                    ctrl && keyEvent.key == Key.Z -> {
                        performUndo()
                        true
                    }
                    ctrl && keyEvent.key == Key.F && !activeTab.isHome && !activeTab.isRecycleBin -> {
                        showSearchBarCompact = true
                        try { searchFocusRequester.requestFocus() } catch (_: Exception) {}
                        true
                    }
                    ctrl && keyEvent.key == Key.A && !activeTab.isHome && !activeTab.isRecycleBin -> {
                        selectedFiles = displayedFiles.toSet()
                        true
                    }
                    ctrl && keyEvent.key == Key.C && selectedFiles.isNotEmpty() -> {
                        clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.COPY)
                        Toast.makeText(context, "${selectedFiles.size} item disalin", Toast.LENGTH_SHORT).show()
                        true
                    }
                    ctrl && keyEvent.key == Key.X && selectedFiles.isNotEmpty() -> {
                        clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE)
                        Toast.makeText(context, "${selectedFiles.size} item dipotong", Toast.LENGTH_SHORT).show()
                        true
                    }
                    ctrl && keyEvent.key == Key.V && clipboard != null && !activeTab.isHome && !activeTab.isRecycleBin -> {
                        executePasteWithConflict(clipboard!!)
                        true
                    }
                    ctrl && keyEvent.key == Key.T -> {
                        openNewTab()
                        true
                    }
                    ctrl && keyEvent.key == Key.W && tabs.size > 1 -> {
                        closeActiveTab()
                        true
                    }
                    keyEvent.key == Key.Delete && selectedFiles.isNotEmpty() && !activeTab.isHome && !activeTab.isRecycleBin -> {
                        filesToDelete = selectedFiles.toList()
                        true
                    }
                    keyEvent.key == Key.F2 && selectedFiles.size == 1 && !activeTab.isHome && !activeTab.isRecycleBin -> {
                        val f = selectedFiles.first()
                        fileToRename = f
                        renameText = f.name
                        true
                    }
                    keyEvent.key == Key.F5 -> {
                        refreshTrigger++
                        true
                    }
                    keyEvent.key == Key.Escape && selectedFiles.isNotEmpty() -> {
                        selectedFiles = emptySet()
                        true
                    }
                    alt && keyEvent.key == Key.DirectionLeft -> {
                        goBack()
                        true
                    }
                    alt && keyEvent.key == Key.DirectionRight -> {
                        goForward()
                        true
                    }
                    alt && keyEvent.key == Key.DirectionUp -> {
                        goUp()
                        true
                    }
                    else -> false
                }
            }
    ) {
        val isCompact = maxWidth < 700.dp

        @Composable
        fun MainScaffoldBody() {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(sidebarBg)
            ) {
                // 1. TAB BAR (+ Geser Urutan Tab)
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

                    if (tabs.size > 1) {
                        IconButton(onClick = { moveActiveTab(-1) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Move Tab Left", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { moveActiveTab(1) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Move Tab Right", modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(onClick = { openNewTab() }, modifier = Modifier.size(32.dp)) {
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
                                onClick = { goBack() },
                                enabled = !activeTab.isHome,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(17.dp))
                            }
                            if (!isCompact) {
                                IconButton(
                                    onClick = { goForward() },
                                    enabled = activeTab.forwardStack.isNotEmpty(),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = "Forward", modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = { goUp() },
                                    enabled = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath != rootDir.absolutePath,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up", modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = { refreshTrigger++ },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", modifier = Modifier.size(17.dp))
                                }
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            // Breadcrumb Bar
                            Surface(
                                color = windowBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BreadcrumbChip(
                                        text = "Home",
                                        onClick = { navigateTo(true, rootDir, false) }
                                    )
                                    if (activeTab.isRecycleBin) {
                                        Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                        BreadcrumbChip(text = "Recycle Bin", onClick = {})
                                    } else if (!activeTab.isHome) {
                                        Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                        BreadcrumbChip(
                                            text = "Storage",
                                            onClick = { navigateTo(false, rootDir, false) }
                                        )
                                        val rel = activeTab.dir.absolutePath.removePrefix(rootDir.absolutePath).trim('/')
                                        if (rel.isNotEmpty() && activeTab.dir.absolutePath.startsWith(rootDir.absolutePath)) {
                                            val parts = rel.split("/")
                                            var built = rootDir
                                            parts.forEach { part ->
                                                built = File(built, part)
                                                val targetDir = built
                                                Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                                BreadcrumbChip(
                                                    text = part,
                                                    onClick = { navigateTo(false, targetDir, false) }
                                                )
                                            }
                                        }
                                    }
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
                                        placeholder = { Text(if (deepSearchEnabled) "Deep search..." else "Search...", fontSize = 12.sp) },
                                        singleLine = true,
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        trailingIcon = {
                                            Text(
                                                text = if (deepSearchEnabled) "ALL" else "DIR",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (deepSearchEnabled) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .clickable { deepSearchEnabled = !deepSearchEnabled }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.width(180.dp).height(48.dp).focusRequester(searchFocusRequester)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                } else {
                                    IconButton(
                                        onClick = { showSearchBarCompact = !showSearchBarCompact },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            if (showSearchBarCompact) Icons.Rounded.SearchOff else Icons.Rounded.Search,
                                            contentDescription = "Search",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (undoStack.isNotEmpty()) {
                                    IconButton(onClick = { performUndo() }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                                    }
                                }

                                IconButton(onClick = { showNewFolderDialog = true }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        viewMode = when (viewMode) {
                                            ViewMode.LIST -> ViewMode.DETAILS
                                            ViewMode.DETAILS -> ViewMode.GRID
                                            ViewMode.GRID -> ViewMode.LIST
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = when (viewMode) {
                                            ViewMode.LIST -> Icons.Rounded.TableRows
                                            ViewMode.DETAILS -> Icons.Rounded.GridView
                                            ViewMode.GRID -> Icons.Rounded.ViewList
                                        },
                                        contentDescription = "Cycle View",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (!isCompact) {
                                    IconButton(
                                        onClick = { splitViewEnabled = !splitViewEnabled },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Splitscreen,
                                            contentDescription = "Split View",
                                            tint = if (splitViewEnabled) accentBlue else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showPreviewPane = !showPreviewPane },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.VerticalSplit,
                                            contentDescription = "Preview Pane",
                                            tint = if (showPreviewPane) accentBlue else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (isCompact && !activeTab.isHome && !activeTab.isRecycleBin && showSearchBarCompact) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(if (deepSearchEnabled) "Cari di semua sub-folder..." else "Cari di folder ini...", fontSize = 13.sp) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (deepSearchEnabled) "ALL" else "DIR",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (deepSearchEnabled) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .clickable { deepSearchEnabled = !deepSearchEnabled }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).focusRequester(searchFocusRequester)
                            )
                        }
                    }
                }

                // 3. BODY UTAMA
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (!isCompact) {
                        Box(modifier = Modifier.width(215.dp).fillMaxHeight()) {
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
                                                onClick = { executePasteWithConflict(clip) },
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
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${selectedFiles.size} selected",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                        TextButton(
                                            onClick = { clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.COPY) },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Copy", fontSize = 12.sp) }
                                        TextButton(
                                            onClick = { clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE) },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Move", fontSize = 12.sp) }
                                        if (splitViewEnabled) {
                                            TextButton(
                                                onClick = {
                                                    executePasteWithConflict(
                                                        FileClipboard(selectedFiles.toList(), ClipboardAction.COPY),
                                                        targetDir = secondaryDir,
                                                        conflictChoice = ConflictChoice.KEEP_BOTH
                                                    )
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) { Text("Copy → Pane 2", fontSize = 12.sp) }
                                            TextButton(
                                                onClick = {
                                                    executePasteWithConflict(
                                                        FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE),
                                                        targetDir = secondaryDir,
                                                        conflictChoice = ConflictChoice.KEEP_BOTH
                                                    )
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) { Text("Move → Pane 2", fontSize = 12.sp) }
                                        }
                                        if (selectedFiles.size > 1) {
                                            TextButton(
                                                onClick = {
                                                    batchRenamePrefix = "File"
                                                    showBatchRenameDialog = true
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) { Text("Batch Rename", fontSize = 12.sp) }
                                        }
                                        TextButton(
                                            onClick = {
                                                compressTargetFiles = selectedFiles.toList()
                                                compressZipName = if (selectedFiles.size == 1) selectedFiles.first().nameWithoutExtension else "archive"
                                                showCompressDialog = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Zip", fontSize = 12.sp) }
                                        if (selectedFiles.size == 1) {
                                            TextButton(
                                                onClick = {
                                                    propertiesTarget = selectedFiles.first()
                                                    showPropertiesDialog = true
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) { Text("Info", fontSize = 12.sp) }
                                        }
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
                                                                navigateTo(false, item.dir, false)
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

                                        if (recentFolders.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(22.dp))
                                            Text(
                                                text = "Recent folders",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                modifier = Modifier.padding(bottom = 8.dp)
                                            )
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                items(recentFolders) { folder ->
                                                    Surface(
                                                        color = cardBg,
                                                        shape = RoundedCornerShape(8.dp),
                                                        border = BorderStroke(1.dp, borderColor),
                                                        modifier = Modifier.clickable { navigateTo(false, folder, false) }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFFFFCA28), modifier = Modifier.size(18.dp))
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(folder.name, fontSize = 12.sp, maxLines = 1)
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(22.dp))
                                        Text(
                                            text = "Drives",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            modifier = Modifier.padding(bottom = 12.dp)
                                        )

                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(availableDrives) { drive ->
                                                val info = remember(drive, refreshTrigger) { getStorageSummary(drive.dir) }
                                                val isDriveSelected = selectedFiles.any { it.absolutePath == drive.dir.absolutePath }
                                                var drivePointerType by remember { mutableStateOf(PointerType.Touch) }
                                                @OptIn(ExperimentalFoundationApi::class)
                                                Surface(
                                                    color = if (isDriveSelected) selectedBg else cardBg,
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, if (isDriveSelected) accentBlue else borderColor),
                                                    modifier = Modifier
                                                        .widthIn(min = 250.dp, max = 310.dp)
                                                        .adaptiveItemPointer { drivePointerType = it }
                                                        .combinedClickable(
                                                            onClick = {
                                                                if (drivePointerType == PointerType.Mouse) selectedFiles = setOf(drive.dir)
                                                                else navigateTo(false, drive.dir, false)
                                                            },
                                                            onDoubleClick = { navigateTo(false, drive.dir, false) }
                                                        )
                                                ) {
                                                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            if (drive.isInternal) Icons.Rounded.Storage else Icons.Rounded.Usb,
                                                            contentDescription = null,
                                                            tint = if (drive.isInternal) Color(0xFF455A64) else Color(0xFF00897B),
                                                            modifier = Modifier.size(34.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(text = drive.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            LinearProgressIndicator(
                                                                progress = { info.usedRatio },
                                                                color = accentBlue,
                                                                trackColor = borderColor,
                                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                                            )
                                                            Spacer(modifier = Modifier.height(4.dp))
                                                            Text(
                                                                text = "${info.freeText} free of ${info.totalText}",
                                                                fontSize = 11.sp,
                                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(22.dp))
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
                                                                    if (isArchiveFile(file)) { archivePassword = ""; archiveToOpen = file } else openFile(context, file)
                                                                }
                                                            },
                                                            onDoubleClick = {
                                                                if (isArchiveFile(file)) { archivePassword = ""; archiveToOpen = file } else openFile(context, file)
                                                            }
                                                        )
                                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    FileIconOrThumb(file = file, sizeDp = 22)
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
                                    if (isSearchingDeep) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
                                    }
                                    when (viewMode) {
                                        ViewMode.GRID -> {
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
                                                        onSelect = { handleMouseSelection(file, displayedFiles) },
                                                        onOpen = {
                                                            when {
                                                                file.isDirectory -> navigateTo(false, file, false)
                                                                isArchiveFile(file) -> { archivePassword = ""; archiveToOpen = file }
                                                                else -> openFile(context, file)
                                                            }
                                                        },
                                                        onContextTrigger = { if (file !in selectedFiles) selectedFiles = setOf(file) },
                                                        onTogglePin = { togglePinFolder(file) },
                                                        onExtract = {
                                                            activeJob = scope.launch {
                                                                busyMessage = "Mengekstrak ${file.name}..."
                                                                busyProgress = null
                                                                val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension), archivePassword.ifBlank { null })
                                                                busyMessage = null
                                                                activeJob = null
                                                                Toast.makeText(
                                                                    context,
                                                                    if (ok) "Berhasil diekstrak ke folder ${file.nameWithoutExtension}" else "Gagal mengekstrak (mungkin berpassword)",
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
                                                        onProperties = { propertiesTarget = file; showPropertiesDialog = true },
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
                                        ViewMode.DETAILS -> {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(cardBg)
                                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Name",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.weight(2.2f).clickable {
                                                            sortOption = if (sortOption == SortOption.NAME_ASC) SortOption.NAME_DESC else SortOption.NAME_ASC
                                                        }
                                                    )
                                                    Text(
                                                        text = "Date modified",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.weight(1.3f).clickable {
                                                            sortOption = if (sortOption == SortOption.DATE_DESC) SortOption.DATE_ASC else SortOption.DATE_DESC
                                                        }
                                                    )
                                                    Text(
                                                        text = "Type",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.weight(0.9f).clickable { sortOption = SortOption.TYPE_ASC }
                                                    )
                                                    Text(
                                                        text = "Size",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.weight(0.7f).clickable {
                                                            sortOption = if (sortOption == SortOption.SIZE_DESC) SortOption.SIZE_ASC else SortOption.SIZE_DESC
                                                        }
                                                    )
                                                }
                                                HorizontalDivider(color = borderColor)
                                                LazyColumn(
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    items(displayedFiles, key = { it.absolutePath }) { file ->
                                                        val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                        FileItemDetailsRow(
                                                            file = file,
                                                            isSelected = isSelected,
                                                            isPinned = file.isDirectory && isFolderPinned(file),
                                                            selectedBg = selectedBg,
                                                            onBoundsChanged = { rect -> itemBounds[file] = rect },
                                                            onSelect = { handleMouseSelection(file, displayedFiles) },
                                                            onOpen = {
                                                                when {
                                                                    file.isDirectory -> navigateTo(false, file, false)
                                                                    isArchiveFile(file) -> { archivePassword = ""; archiveToOpen = file }
                                                                    else -> openFile(context, file)
                                                                }
                                                            },
                                                            onContextTrigger = { if (file !in selectedFiles) selectedFiles = setOf(file) },
                                                            onTogglePin = { togglePinFolder(file) },
                                                            onExtract = {
                                                                activeJob = scope.launch {
                                                                    busyMessage = "Mengekstrak ${file.name}..."
                                                                    busyProgress = null
                                                                    val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension), archivePassword.ifBlank { null })
                                                                    busyMessage = null
                                                                    activeJob = null
                                                                    Toast.makeText(
                                                                        context,
                                                                        if (ok) "Berhasil diekstrak" else "Gagal mengekstrak (mungkin berpassword)",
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
                                                            onProperties = { propertiesTarget = file; showPropertiesDialog = true },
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
                                        ViewMode.LIST -> {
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
                                                        onSelect = { handleMouseSelection(file, displayedFiles) },
                                                        onOpen = {
                                                            when {
                                                                file.isDirectory -> navigateTo(false, file, false)
                                                                isArchiveFile(file) -> { archivePassword = ""; archiveToOpen = file }
                                                                else -> openFile(context, file)
                                                            }
                                                        },
                                                        onContextTrigger = { if (file !in selectedFiles) selectedFiles = setOf(file) },
                                                        onTogglePin = { togglePinFolder(file) },
                                                        onExtract = {
                                                            activeJob = scope.launch {
                                                                busyMessage = "Mengekstrak ${file.name}..."
                                                                busyProgress = null
                                                                val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension), archivePassword.ifBlank { null })
                                                                busyMessage = null
                                                                activeJob = null
                                                                Toast.makeText(
                                                                    context,
                                                                    if (ok) "Berhasil diekstrak ke folder ${file.nameWithoutExtension}" else "Gagal mengekstrak (mungkin berpassword)",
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
                                                        onProperties = { propertiesTarget = file; showPropertiesDialog = true },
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
                                        onClick = { showBgMenu = false; clipboard?.let { executePasteWithConflict(it) } }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(if (showHiddenItems) "✓ Show hidden items" else "Show hidden items") },
                                        leadingIcon = { Icon(Icons.Rounded.Visibility, contentDescription = null) },
                                        onClick = { showBgMenu = false; showHiddenItems = !showHiddenItems }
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
                                    onClick = {
                                        showBgMenu = false
                                        propertiesTarget = null
                                        showPropertiesDialog = true
                                    }
                                )
                            }
                        }
                    }

                    // DUAL PANE / SPLIT VIEW PANEL KANAN
                    if (!isCompact && splitViewEnabled && !activeTab.isHome && !activeTab.isRecycleBin) {
                        Surface(
                            color = windowBg,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier.weight(0.9f).fillMaxHeight()
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(cardBg)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            val parent = secondaryDir.parentFile
                                            if (parent != null && parent.exists()) secondaryDir = parent
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up", modifier = Modifier.size(16.dp))
                                    }
                                    Text(
                                        text = "Pane 2: ${secondaryDir.name.ifEmpty { secondaryDir.absolutePath }}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                                    )
                                    if (clipboard != null) {
                                        TextButton(
                                            onClick = {
                                                clipboard?.let { executePasteWithConflict(it, targetDir = secondaryDir, conflictChoice = ConflictChoice.KEEP_BOTH) }
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("Paste Here", fontSize = 11.sp) }
                                    }
                                    IconButton(onClick = { splitViewEnabled = false }, modifier = Modifier.size(26.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close Split", modifier = Modifier.size(15.dp))
                                    }
                                }
                                HorizontalDivider(color = borderColor)
                                LazyColumn(
                                    contentPadding = PaddingValues(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(secondaryFiles, key = { it.absolutePath }) { file ->
                                        Surface(
                                            color = cardBg,
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, borderColor),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (file.isDirectory) secondaryDir = file
                                                    else if (isArchiveFile(file)) { archivePassword = ""; archiveToOpen = file }
                                                    else openFile(context, file)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                FileIconOrThumb(file = file, sizeDp = 22)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(file.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // PREVIEW PANE (Khusus Tablet / Layar Lebar)
                    if (!isCompact && showPreviewPane && !activeTab.isHome && !activeTab.isRecycleBin) {
                        PreviewPane(
                            file = selectedFiles.singleOrNull(),
                            cardBg = cardBg,
                            borderColor = borderColor
                        )
                    }
                }
            }
        }

        if (isCompact) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.width(260.dp), drawerContainerColor = sidebarBg) {
                        SidebarContent(onItemSelected = { scope.launch { drawerState.close() } })
                    }
                }
            ) { MainScaffoldBody() }
        } else {
            MainScaffoldBody()
        }
    }

    // Dialog Input Password Archive
    if (showPasswordDialog && archiveToOpen != null) {
        var tempPwd by remember { mutableStateOf(archivePassword) }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Arsip Terkunci Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Masukkan password untuk membuka ${archiveToOpen?.name}:", fontSize = 12.sp)
                    OutlinedTextField(
                        value = tempPwd,
                        onValueChange = { tempPwd = it },
                        placeholder = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    archivePassword = tempPwd
                    showPasswordDialog = false
                }) { Text("Buka") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text("Batal") }
            }
        )
    }

    // Dialog Konflik Nama File
    pendingPasteConflict?.let { (clip, count) ->
        AlertDialog(
            onDismissRequest = { pendingPasteConflict = null },
            title = { Text("Konflik Nama File") },
            text = { Text("Ditemukan $count file/folder dengan nama yang sama di folder tujuan. Apa yang ingin Anda lakukan?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingPasteConflict = null
                    executePasteWithConflict(clip, activeTab.dir, ConflictChoice.REPLACE)
                }) { Text("Replace", color = Color(0xFFE53935)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        pendingPasteConflict = null
                        executePasteWithConflict(clip, activeTab.dir, ConflictChoice.SKIP)
                    }) { Text("Skip") }
                    TextButton(onClick = {
                        pendingPasteConflict = null
                        executePasteWithConflict(clip, activeTab.dir, ConflictChoice.KEEP_BOTH)
                    }) { Text("Keep both") }
                }
            }
        )
    }

    // Dialog Batch Rename (+ Undo Stack!)
    if (showBatchRenameDialog) {
        AlertDialog(
            onDismissRequest = { showBatchRenameDialog = false },
            title = { Text("Batch Rename (${selectedFiles.size} items)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hasil akan menjadi: ${batchRenamePrefix.ifBlank { "File" }} (1).ext, dst.", fontSize = 12.sp)
                    OutlinedTextField(
                        value = batchRenamePrefix,
                        onValueChange = { batchRenamePrefix = it },
                        placeholder = { Text("Nama dasar (contoh: Foto)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val prefix = batchRenamePrefix.trim().ifEmpty { "File" }
                    val targets = selectedFiles.toList().sortedBy { it.name.lowercase() }
                    showBatchRenameDialog = false
                    val renamedPairs = mutableListOf<Pair<File, File>>()
                    targets.forEachIndexed { idx, file ->
                        val ext = if (!file.isDirectory && file.extension.isNotEmpty()) ".${file.extension}" else ""
                        val newFile = File(file.parentFile, "$prefix (${idx + 1})$ext")
                        if (!newFile.exists() && file.renameTo(newFile)) {
                            renamedPairs.add(file to newFile)
                        }
                    }
                    if (renamedPairs.isNotEmpty()) {
                        undoStack = (undoStack + UndoAction.BatchRename(renamedPairs)).takeLast(15)
                    }
                    Toast.makeText(context, "${renamedPairs.size} file berhasil di-rename (Ctrl+Z untuk Undo)", Toast.LENGTH_SHORT).show()
                    selectedFiles = emptySet()
                    refreshTrigger++
                }) { Text("Rename All") }
            },
            dismissButton = { TextButton(onClick = { showBatchRenameDialog = false }) { Text("Batal") } }
        )
    }

    // Dialog Progress Operasi File (dengan Persentase Nyata 0–100% + Cancel)
    busyMessage?.let { msg ->
        val progressVal = busyProgress
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Memproses...", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(msg, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (progressVal != null) {
                        LinearProgressIndicator(
                            progress = { progressVal.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "${(progressVal * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    activeJob?.cancel()
                    activeJob = null
                    busyMessage = null
                    busyProgress = null
                    Toast.makeText(context, "Operasi dibatalkan", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Cancel", color = Color(0xFFE53935))
                }
            }
        )
    }

    // Dialog Archive Viewer
    archiveToOpen?.let { archive ->
        AlertDialog(
            onDismissRequest = { archiveToOpen = null; archivePassword = "" },
            title = {
                Column {
                    Text(archive.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = when {
                            isLoadingArchive -> "Membaca isi arsip..."
                            archiveNeedsPassword -> "Memerlukan password"
                            else -> "${archiveEntries.size} item ditemukan"
                        },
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
                    Column(
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            if (archiveNeedsPassword) "Arsip terkunci password atau password salah." else "Arsip kosong atau format RAR5 belum didukung.",
                            fontSize = 12.sp
                        )
                        if (archiveNeedsPassword) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = { showPasswordDialog = true }) { Text("Masukkan Password") }
                        }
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
                                                activeJob = scope.launch {
                                                    busyMessage = "Mengekstrak $shortName..."
                                                    busyProgress = null
                                                    val destDir = archive.parentFile ?: activeTab.dir
                                                    val ok = extractSingleEntry(archive, entry.name, destDir, archivePassword.ifBlank { null })
                                                    busyMessage = null
                                                    activeJob = null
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
                        val pwd = archivePassword.ifBlank { null }
                        archiveToOpen = null
                        activeJob = scope.launch {
                            busyMessage = "Mengekstrak semua isi ${targetArchive.name}..."
                            busyProgress = null
                            val destDir = File(targetArchive.parentFile ?: activeTab.dir, targetArchive.nameWithoutExtension)
                            val ok = extractArchive(targetArchive, destDir, pwd)
                            busyMessage = null
                            activeJob = null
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
                    TextButton(onClick = { archiveToOpen = null; archivePassword = "" }) { Text("Tutup") }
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

    // Dialog Compress to ZIP (+ Progress 0–100%)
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
                    activeJob = scope.launch {
                        busyMessage = "Mengompres ke $finalName..."
                        busyProgress = 0f
                        val ok = compressToZip(targets, File(activeTab.dir, finalName)) { pct, name ->
                            scope.launch(Dispatchers.Main) {
                                busyProgress = pct
                                busyMessage = "Mengompres: $name"
                            }
                        }
                        busyMessage = null
                        busyProgress = null
                        activeJob = null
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
            dismissButton = { TextButton(onClick = { showCompressDialog = false }) { Text("Cancel") } }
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

    // Dialog Properties + APK Info + MD5/SHA-256 Checksum
    if (showPropertiesDialog) {
        val target = propertiesTarget
        var stats by remember(target) { mutableStateOf<FileStats?>(null) }
        var apkDetails by remember(target) { mutableStateOf<ApkDetails?>(null) }
        var md5Text by remember(target) { mutableStateOf<String?>(null) }
        var sha256Text by remember(target) { mutableStateOf<String?>(null) }
        var isHashing by remember(target) { mutableStateOf(false) }

        LaunchedEffect(target) {
            if (target != null) {
                stats = calculateFileStats(target)
                if (target.extension.equals("apk", ignoreCase = true)) {
                    apkDetails = readApkDetails(context, target)
                }
            }
        }
        val currentInfo = getStorageSummary(rootDir)
        AlertDialog(
            onDismissRequest = { showPropertiesDialog = false; propertiesTarget = null },
            title = { Text(if (target != null) "${target.name} Properties" else "Properties", fontSize = 15.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (target != null) {
                        Text("Type: ${getFileTypeLabel(target)}", fontSize = 12.sp)
                        Text("Location: ${target.parent ?: rootDir.absolutePath}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        Text("Modified: ${formatDate(target.lastModified())}", fontSize = 12.sp)
                        apkDetails?.let { apk ->
                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                            Text("APK Info", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Package: ${apk.packageName}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Text("Version: ${apk.versionName} (${apk.versionCode})", fontSize = 11.sp)
                            TextButton(
                                onClick = { installApk(context, target) },
                                contentPadding = PaddingValues(0.dp)
                            ) { Text("Install APK", fontSize = 12.sp) }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        val s = stats
                        if (s == null) {
                            Text("Menghitung ukuran...", fontSize = 12.sp)
                        } else {
                            Text("Size: ${formatSize(s.totalSize)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            if (target.isDirectory) {
                                Text("Contains: ${s.fileCount} files, ${s.folderCount} folders", fontSize = 12.sp)
                            }
                        }
                        if (!target.isDirectory) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                            if (md5Text == null && !isHashing) {
                                TextButton(
                                    onClick = {
                                        isHashing = true
                                        scope.launch {
                                            md5Text = computeChecksum(target, "MD5")
                                            sha256Text = computeChecksum(target, "SHA-256")
                                            isHashing = false
                                        }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) { Text("Hitung Checksum (MD5 / SHA-256)", fontSize = 12.sp) }
                            } else if (isHashing) {
                                Text("Menghitung checksum...", fontSize = 11.sp)
                            } else {
                                Text("MD5: $md5Text", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text("SHA-256: $sha256Text", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    } else {
                        Text(
                            text = when {
                                activeTab.isHome -> "Location: Home"
                                activeTab.isRecycleBin -> "Location: Recycle Bin"
                                else -> "Folder: ${activeTab.dir.name}"
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        if (activeTab.isRecycleBin) {
                            Text(text = "Items: ${displayedTrash.size}", fontSize = 12.sp)
                        } else if (!activeTab.isHome) {
                            Text(text = "Items: ${displayedFiles.size}", fontSize = 12.sp)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Text("Internal Storage", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        LinearProgressIndicator(
                            progress = { currentInfo.usedRatio },
                            color = accentBlue,
                            trackColor = borderColor,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        Text("Free space: ${currentInfo.freeText}", fontSize = 12.sp)
                        Text("Total capacity: ${currentInfo.totalText}", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPropertiesDialog = false; propertiesTarget = null }) { Text("OK") } }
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
                        Toast.makeText(context, if (renamed) "Berhasil diubah (Ctrl+Z untuk Undo)" else "Gagal mengubah nama", Toast.LENGTH_SHORT).show()
                        if (renamed) {
                            undoStack = (undoStack + UndoAction.Rename(target, newFile)).takeLast(15)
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
fun BreadcrumbChip(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
fun PreviewPane(file: File?, cardBg: Color, borderColor: Color) {
    Surface(
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.width(260.dp).fillMaxHeight()
    ) {
        if (file == null) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Pilih 1 file untuk melihat pratinjau",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
        } else {
            var previewBitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
            var textPreview by remember(file) { mutableStateOf<String?>(null) }

            LaunchedEffect(file) {
                previewBitmap = null
                textPreview = null
                when {
                    isImageFile(file) -> previewBitmap = loadThumbnail(file, 512)
                    isVideoFile(file) -> previewBitmap = loadVideoThumbnail(file)
                    isTextFile(file) -> {
                        textPreview = withContext(Dispatchers.IO) {
                            try {
                                file.bufferedReader().use { reader ->
                                    val buf = CharArray(2000)
                                    val read = reader.read(buf)
                                    if (read > 0) String(buf, 0, read) else "(File kosong)"
                                }
                            } catch (e: Exception) {
                                "Gagal membaca isi file."
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(file.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                HorizontalDivider(color = borderColor)
                when {
                    previewBitmap != null -> {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = file.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                    textPreview != null -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = textPreview!!,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    else -> {
                        Box(modifier = Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                            FileIconOrThumb(file = file, sizeDp = 56)
                        }
                    }
                }
                HorizontalDivider(color = borderColor)
                Text("Type: ${getFileTypeLabel(file)}", fontSize = 11.sp)
                if (!file.isDirectory) Text("Size: ${formatSize(file.length())}", fontSize = 11.sp)
                Text("Modified: ${formatDate(file.lastModified())}", fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun FileIconOrThumb(file: File, sizeDp: Int) {
    var thumb by remember(file) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file) {
        when {
            isImageFile(file) -> thumb = loadThumbnail(file, 128)
            isVideoFile(file) -> thumb = loadVideoThumbnail(file)
        }
    }
    if (thumb != null) {
        Image(
            bitmap = thumb!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(4.dp))
        )
    } else {
        Icon(
            imageVector = when {
                file.isDirectory -> Icons.Rounded.Folder
                isArchiveFile(file) -> Icons.Rounded.FolderZip
                isImageFile(file) -> Icons.Rounded.Image
                isVideoFile(file) -> Icons.Rounded.VideoFile
                isAudioFile(file) -> Icons.Rounded.AudioFile
                else -> Icons.Rounded.InsertDriveFile
            },
            contentDescription = null,
            tint = when {
                file.isDirectory -> Color(0xFFFFCA28)
                isArchiveFile(file) -> Color(0xFF7B1FA2)
                isImageFile(file) -> Color(0xFF0288D1)
                isVideoFile(file) -> Color(0xFFE53935)
                isAudioFile(file) -> Color(0xFFE65100)
                else -> Color(0xFF0067C0)
            },
            modifier = Modifier.size(sizeDp.dp)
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
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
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
fun FileItemDetailsRow(
    file: File,
    isSelected: Boolean,
    isPinned: Boolean,
    selectedBg: Color,
    onBoundsChanged: (Rect) -> Unit,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onContextTrigger: () -> Unit,
    onTogglePin: () -> Unit,
    onExtract: () -> Unit,
    onCompress: () -> Unit,
    onProperties: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var pointerType by remember { mutableStateOf(PointerType.Touch) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(if (isSelected) selectedBg else Color.Transparent)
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(modifier = Modifier.weight(2.2f), verticalAlignment = Alignment.CenterVertically) {
                FileIconOrThumb(file = file, sizeDp = 18)
                Spacer(modifier = Modifier.width(8.dp))
                Text(file.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                formatDate(file.lastModified()),
                fontSize = 11.sp,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.weight(1.3f)
            )
            Text(
                getFileTypeLabel(file),
                fontSize = 11.sp,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.weight(0.9f)
            )
            Text(
                if (file.isDirectory) "" else formatSize(file.length()),
                fontSize = 11.sp,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.weight(0.7f)
            )
        }
        FileContextDropdown(
            expanded = menuExpanded,
            file = file,
            isPinned = isPinned,
            onDismiss = { menuExpanded = false },
            onOpen = onOpen,
            onExtract = onExtract,
            onCompress = onCompress,
            onTogglePin = onTogglePin,
            onProperties = onProperties,
            onRename = onRename,
            onCopy = onCopy,
            onMove = onMove,
            onDelete = onDelete
        )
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
    onProperties: () -> Unit,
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
            FileIconOrThumb(file = file, sizeDp = 28)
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
                FileContextDropdown(
                    expanded = menuExpanded,
                    file = file,
                    isPinned = isPinned,
                    onDismiss = { menuExpanded = false },
                    onOpen = onOpen,
                    onExtract = onExtract,
                    onCompress = onCompress,
                    onTogglePin = onTogglePin,
                    onProperties = onProperties,
                    onRename = onRename,
                    onCopy = onCopy,
                    onMove = onMove,
                    onDelete = onDelete
                )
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
    onProperties: () -> Unit,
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
                Box(modifier = Modifier.align(Alignment.Center)) {
                    FileIconOrThumb(file = file, sizeDp = 42)
                }
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", modifier = Modifier.size(16.dp))
                    }
                    FileContextDropdown(
                        expanded = menuExpanded,
                        file = file,
                        isPinned = isPinned,
                        onDismiss = { menuExpanded = false },
                        onOpen = onOpen,
                        onExtract = onExtract,
                        onCompress = onCompress,
                        onTogglePin = onTogglePin,
                        onProperties = onProperties,
                        onRename = onRename,
                        onCopy = onCopy,
                        onMove = onMove,
                        onDelete = onDelete
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = file.name, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun FileContextDropdown(
    expanded: Boolean,
    file: File,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onExtract: () -> Unit,
    onCompress: () -> Unit,
    onTogglePin: () -> Unit,
    onProperties: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("Open") }, onClick = { onDismiss(); onOpen() })
        if (isArchiveFile(file)) {
            DropdownMenuItem(text = { Text("Extract here") }, onClick = { onDismiss(); onExtract() })
        }
        DropdownMenuItem(text = { Text("Compress to ZIP") }, onClick = { onDismiss(); onCompress() })
        if (file.isDirectory) {
            DropdownMenuItem(
                text = { Text(if (isPinned) "Unpin from Quick access" else "Pin to Quick access") },
                onClick = { onDismiss(); onTogglePin() }
            )
        }
        DropdownMenuItem(text = { Text("Rename") }, onClick = { onDismiss(); onRename() })
        DropdownMenuItem(text = { Text("Copy") }, onClick = { onDismiss(); onCopy() })
        DropdownMenuItem(text = { Text("Move") }, onClick = { onDismiss(); onMove() })
        DropdownMenuItem(text = { Text("Properties") }, onClick = { onDismiss(); onProperties() })
        DropdownMenuItem(text = { Text("Delete", color = Color(0xFFE53935)) }, onClick = { onDismiss(); onDelete() })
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

fun formatDate(millis: Long): String {
    return try {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(millis))
    } catch (_: Exception) {
        "-"
    }
}

fun getFileTypeLabel(file: File): String {
    if (file.isDirectory) return "Folder"
    val ext = file.extension.uppercase()
    return if (ext.isNotEmpty()) "$ext File" else "File"
}

fun sortFilesList(raw: List<File>, sortOption: SortOption): List<File> = when (sortOption) {
    SortOption.NAME_ASC -> raw.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    SortOption.NAME_DESC -> raw.sortedWith(compareBy<File> { !it.isDirectory }.thenByDescending { it.name.lowercase() })
    SortOption.SIZE_DESC -> raw.sortedWith(compareBy<File> { !it.isDirectory }.thenByDescending { it.length() })
    SortOption.SIZE_ASC -> raw.sortedWith(compareBy({ !it.isDirectory }, { it.length() }))
    SortOption.DATE_DESC -> raw.sortedWith(compareBy<File> { !it.isDirectory }.thenByDescending { it.lastModified() })
    SortOption.DATE_ASC -> raw.sortedWith(compareBy({ !it.isDirectory }, { it.lastModified() }))
    SortOption.TYPE_ASC -> raw.sortedWith(compareBy({ !it.isDirectory }, { it.extension.lowercase() }, { it.name.lowercase() }))
}

fun isArchiveFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("zip", "rar", "7z", "tar", "gz", "tgz")
fun isImageFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
fun isVideoFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("mp4", "mkv", "avi", "mov", "webm")
fun isAudioFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("mp3", "wav", "m4a", "flac", "ogg")
fun isTextFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("txt", "md", "json", "xml", "kt", "java", "html", "css", "js", "csv", "log", "ini", "gradle")

fun readApkDetails(context: Context, apkFile: File): ApkDetails? {
    return try {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } ?: return null
        val verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        ApkDetails(
            packageName = info.packageName ?: "-",
            versionName = info.versionName ?: "-",
            versionCode = verCode
        )
    } catch (_: Exception) {
        null
    }
}

fun installApk(context: Context, apkFile: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Gagal membuka installer APK", Toast.LENGTH_SHORT).show()
    }
}

suspend fun loadThumbnail(file: File, targetSize: Int): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > targetSize * 2 || opts.outHeight / sample > targetSize * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    } catch (_: Exception) {
        null
    }
}

suspend fun loadVideoThumbnail(file: File): Bitmap? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        retriever.getFrameAtTime(1000000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } catch (_: Exception) {
        null
    } finally {
        try { retriever.release() } catch (_: Exception) {}
    }
}

suspend fun computeChecksum(file: File, algorithm: String): String = withContext(Dispatchers.IO) {
    try {
        val digest = MessageDigest.getInstance(algorithm)
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8192)
            var read: Int
            while (fis.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        "Gagal menghitung"
    }
}

suspend fun calculateFileStats(target: File): FileStats = withContext(Dispatchers.IO) {
    if (!target.isDirectory) return@withContext FileStats(target.length(), 1, 0)
    var size = 0L
    var files = 0
    var folders = 0
    try {
        target.walkTopDown().forEach { f ->
            if (f.absolutePath != target.absolutePath) {
                if (f.isDirectory) folders++
                else {
                    files++
                    size += f.length()
                }
            }
        }
    } catch (_: Exception) {}
    FileStats(size, files, folders)
}

suspend fun listArchiveEntries(archiveFile: File, password: String? = null): Pair<List<ArchiveEntryItem>, Boolean> = withContext(Dispatchers.IO) {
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
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sevenZ ->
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
        val msg = e.message?.lowercase() ?: ""
        val locked = msg.contains("password") || msg.contains("encrypted") || ext == "7z"
        return@withContext emptyList<ArchiveEntryItem>() to locked
    }
    result.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) to false
}

suspend fun extractSingleEntry(
    archiveFile: File,
    targetEntryName: String,
    destDir: File,
    password: String? = null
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
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sevenZ ->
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

suspend fun extractArchive(archiveFile: File, destDir: File, password: String? = null): Boolean = withContext(Dispatchers.IO) {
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
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sevenZ ->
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

suspend fun compressToZip(
    files: List<File>,
    outputZip: File,
    onProgress: (Float, String) -> Unit = { _, _ -> }
): Boolean = withContext(Dispatchers.IO) {
    try {
        val total = files.size.coerceAtLeast(1)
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
            files.forEachIndexed { idx, f ->
                onProgress(idx.toFloat() / total.toFloat(), f.name)
                addFile(f, f.name)
            }
        }
        onProgress(1f, outputZip.name)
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

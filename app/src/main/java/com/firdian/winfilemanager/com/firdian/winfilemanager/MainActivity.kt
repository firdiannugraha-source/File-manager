package com.firdian.winfilemanager

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.util.Xml
import android.webkit.MimeTypeMap
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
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
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.FileProvider
import com.firdian.winfilemanager.ui.theme.WinFileManagerTheme
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

enum class ClipboardAction { COPY, MOVE }

enum class ViewMode(val label: String, val icon: ImageVector, val isGrid: Boolean, val cellMinDp: Int) {
    EXTRA_LARGE_ICONS("Extra large icons", Icons.Rounded.PhotoSizeSelectLarge, true, 160),
    LARGE_ICONS("Large icons", Icons.Rounded.GridView, true, 124),
    MEDIUM_ICONS("Medium icons", Icons.Rounded.Apps, true, 96),
    SMALL_ICONS("Small icons", Icons.Rounded.ViewModule, true, 76),
    LIST("List", Icons.Rounded.FormatListBulleted, false, 120),
    DETAILS("Details", Icons.Rounded.TableRows, false, 120),
    TILES("Tiles", Icons.Rounded.Dashboard, true, 140),
    CONTENT("Content", Icons.Rounded.ViewStream, false, 120)
}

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

data class NetworkServer(
    val id: String,
    val name: String,
    val url: String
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

data class DuplicateGroup(
    val hash: String,
    val size: Long,
    val files: List<File>
)

data class StorageAnalysisResult(
    val categories: List<Pair<String, Long>>,
    val largeFiles: List<File>
)

data class SpreadsheetPreviewData(
    val sheetName: String,
    val rows: List<List<String>>,
    val truncated: Boolean
)

private const val PREFS_NAME = "win_file_manager_prefs"
private const val KEY_CUSTOM_PINS = "custom_pinned_paths"
private const val KEY_FAVORITE_PATHS = "favorite_item_paths"
private const val KEY_TRASH_ENTRIES = "recycle_bin_entries"
private const val KEY_RECENT_FOLDERS = "recent_folder_paths"
private const val KEY_NETWORK_SERVERS = "network_servers_json"
private const val KEY_SESSION_TABS = "session_tabs_json"
private const val KEY_SESSION_ACTIVE_ID = "session_active_tab_id"
private const val KEY_VIEW_MODE = "pref_view_mode"
private const val KEY_SORT_OPTION = "pref_sort_option"
private const val KEY_DARK_MODE = "pref_dark_mode"
private const val KEY_HOME_QUICK_EXPANDED = "home_quick_access_expanded"
private const val KEY_HOME_FAV_EXPANDED = "home_favorites_expanded"
private const val KEY_HOME_RECENT_EXPANDED = "home_recent_expanded"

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

fun loadNetworkServers(context: Context): List<NetworkServer> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_NETWORK_SERVERS, "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            NetworkServer(o.getString("id"), o.getString("name"), o.getString("url"))
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveNetworkServers(context: Context, servers: List<NetworkServer>) {
    val arr = JSONArray()
    servers.forEach { s ->
        arr.put(JSONObject().apply {
            put("id", s.id)
            put("name", s.name)
            put("url", s.url)
        })
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit().putString(KEY_NETWORK_SERVERS, arr.toString()).apply()
}

fun loadSessionTabs(context: Context, rootDir: File): Pair<List<ExplorerTab>, Int> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_SESSION_TABS, "") ?: ""
    if (raw.isBlank()) return listOf(ExplorerTab(id = 1, isHome = true, dir = rootDir)) to 1
    return try {
        val arr = JSONArray(raw)
        val loaded = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val d = File(o.optString("path", rootDir.absolutePath)).takeIf { it.exists() } ?: rootDir
            ExplorerTab(
                id = o.getInt("id"),
                isHome = o.optBoolean("isHome", true),
                isRecycleBin = o.optBoolean("isRecycleBin", false),
                dir = d
            )
        }
        val activeId = prefs.getInt(KEY_SESSION_ACTIVE_ID, loaded.firstOrNull()?.id ?: 1)
        if (loaded.isEmpty()) listOf(ExplorerTab(id = 1, isHome = true, dir = rootDir)) to 1
        else loaded to (if (loaded.any { it.id == activeId }) activeId else loaded.first().id)
    } catch (_: Exception) {
        listOf(ExplorerTab(id = 1, isHome = true, dir = rootDir)) to 1
    }
}

fun saveSessionTabs(context: Context, tabs: List<ExplorerTab>, activeTabId: Int) {
    val arr = JSONArray()
    tabs.forEach { t ->
        arr.put(JSONObject().apply {
            put("id", t.id)
            put("isHome", t.isHome)
            put("isRecycleBin", t.isRecycleBin)
            put("path", t.dir.absolutePath)
        })
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SESSION_TABS, arr.toString())
        .putInt(KEY_SESSION_ACTIVE_ID, activeTabId)
        .apply()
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
    } catch (_: Exception) {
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

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDark = prefs.getBoolean(KEY_DARK_MODE, false)

        setContent {
            var isDarkMode by remember { mutableStateOf(savedDark) }
            WinFileManagerTheme(darkTheme = isDarkMode) {
                TabletFilesApp(
                    isDarkMode = isDarkMode,
                    onToggleTheme = {
                        isDarkMode = !isDarkMode
                        prefs.edit().putBoolean(KEY_DARK_MODE, isDarkMode).apply()
                    }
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
    val focusManager = LocalFocusManager.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val rootDir = remember { Environment.getExternalStorageDirectory() }
    val recycleBinDir = remember { getRecycleBinDir(rootDir) }
    val availableDrives = remember { getAvailableDrives(context, rootDir) }
    val rootFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }

    val initialSession = remember { loadSessionTabs(context, rootDir) }
    var tabs by remember { mutableStateOf(initialSession.first) }
    var activeTabId by remember { mutableStateOf(initialSession.second) }
    var nextTabId by remember { mutableStateOf((tabs.maxOfOrNull { it.id } ?: 1) + 1) }
    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.first()

    var viewMode by remember {
        mutableStateOf(
            try { ViewMode.valueOf(prefs.getString(KEY_VIEW_MODE, ViewMode.LIST.name) ?: ViewMode.LIST.name) }
            catch (_: Exception) { ViewMode.LIST }
        )
    }
    var sortOption by remember {
        mutableStateOf(
            try { SortOption.valueOf(prefs.getString(KEY_SORT_OPTION, SortOption.NAME_ASC.name) ?: SortOption.NAME_ASC.name) }
            catch (_: Exception) { SortOption.NAME_ASC }
        )
    }

    var showDetailsPane by remember { mutableStateOf(false) }
    var showPreviewPane by remember { mutableStateOf(false) }
    var compactView by remember { mutableStateOf(false) }
    var showItemCheckboxes by remember { mutableStateOf(false) }
    var showFileExtensions by remember { mutableStateOf(true) }
    var showHiddenItems by remember { mutableStateOf(false) }

    var quickAccessExpanded by remember { mutableStateOf(prefs.getBoolean(KEY_HOME_QUICK_EXPANDED, true)) }
    var favoritesExpanded by remember { mutableStateOf(prefs.getBoolean(KEY_HOME_FAV_EXPANDED, true)) }
    var recentExpanded by remember { mutableStateOf(prefs.getBoolean(KEY_HOME_RECENT_EXPANDED, true)) }

    LaunchedEffect(tabs, activeTabId) { saveSessionTabs(context, tabs, activeTabId) }
    LaunchedEffect(viewMode) { prefs.edit().putString(KEY_VIEW_MODE, viewMode.name).apply() }
    LaunchedEffect(sortOption) { prefs.edit().putString(KEY_SORT_OPTION, sortOption.name).apply() }
    LaunchedEffect(quickAccessExpanded) { prefs.edit().putBoolean(KEY_HOME_QUICK_EXPANDED, quickAccessExpanded).apply() }
    LaunchedEffect(favoritesExpanded) { prefs.edit().putBoolean(KEY_HOME_FAV_EXPANDED, favoritesExpanded).apply() }
    LaunchedEffect(recentExpanded) { prefs.edit().putBoolean(KEY_HOME_RECENT_EXPANDED, recentExpanded).apply() }

    var splitViewEnabled by remember { mutableStateOf(false) }
    var secondaryDir by remember { mutableStateOf(File(rootDir, "Download").takeIf { it.exists() } ?: rootDir) }
    var secondarySearchQuery by remember { mutableStateOf("") }

    var refreshTrigger by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var deepSearchEnabled by remember { mutableStateOf(false) }
    var showSearchBarCompact by remember { mutableStateOf(false) }

    var busyMessage by remember { mutableStateOf<String?>(null) }
    var busyProgress by remember { mutableStateOf<Float?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    var undoStack by remember { mutableStateOf<List<UndoAction>>(emptyList()) }

    var customPinnedPaths by remember { mutableStateOf(loadStringListPref(context, KEY_CUSTOM_PINS)) }
    var favoritePaths by remember { mutableStateOf(loadStringListPref(context, KEY_FAVORITE_PATHS)) }
    var recentFolderPaths by remember { mutableStateOf(loadStringListPref(context, KEY_RECENT_FOLDERS)) }
    var networkServers by remember { mutableStateOf(loadNetworkServers(context)) }
    var expandedSidebarPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var trashEntries by remember { mutableStateOf(loadTrashEntries(context)) }

    var showAddServerDialog by remember { mutableStateOf(false) }
    var serverToBrowse by remember { mutableStateOf<NetworkServer?>(null) }

    var pendingPasteConflict by remember { mutableStateOf<Pair<FileClipboard, Int>?>(null) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var batchRenamePrefix by remember { mutableStateOf("") }

    var textEditorTarget by remember { mutableStateOf<File?>(null) }
    var textEditorContent by remember { mutableStateOf("") }
    var isLoadingTextEditor by remember { mutableStateOf(false) }

    var audioPlayerTarget by remember { mutableStateOf<File?>(null) }
    var videoPlayerTarget by remember { mutableStateOf<File?>(null) }

    var imageViewerList by remember { mutableStateOf<List<File>>(emptyList()) }
    var imageViewerIndex by remember { mutableStateOf(0) }
    var showImageViewer by remember { mutableStateOf(false) }

    var showStorageAnalysis by remember { mutableStateOf(false) }
    var analysisTab by remember { mutableStateOf(0) }
    var analysisResult by remember { mutableStateOf<StorageAnalysisResult?>(null) }
    var duplicateGroups by remember { mutableStateOf<List<DuplicateGroup>>(emptyList()) }
    var isAnalyzingStorage by remember { mutableStateOf(false) }
    var isScanningDuplicates by remember { mutableStateOf(false) }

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

    var selectedFiles by remember { mutableStateOf<Set<File>>(emptySet()) }
    val isSelectionMode = selectedFiles.isNotEmpty() || showItemCheckboxes
    var lastClickedFile by remember { mutableStateOf<File?>(null) }
    var isCtrlDown by remember { mutableStateOf(false) }
    var isShiftDown by remember { mutableStateOf(false) }
    val itemBounds = remember { mutableStateMapOf<File, Rect>() }
    val dropTargetBounds = remember { mutableStateMapOf<File, Rect>() }
    var isDraggingBox by remember { mutableStateOf(false) }
    var dragStartInRoot by remember { mutableStateOf(Offset.Zero) }
    var dragCurrentInRoot by remember { mutableStateOf(Offset.Zero) }
    var containerOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    var draggingFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredDropFolder by remember { mutableStateOf<File?>(null) }

    var showBgMenu by remember { mutableStateOf(false) }
    var bgMenuOffset by remember { mutableStateOf(IntOffset.Zero) }
    var showSortSubmenu by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showEmptyBinDialog by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var compressTargetFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var compressZipName by remember { mutableStateOf("") }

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
                PinnedItem(f.name.ifEmpty { path }, Icons.Rounded.Folder, Color(0xFFFFCA28), f, isDefault = false)
            }
        defaultPinnedItems + customs
    }

    val favoriteFiles = remember(favoritePaths, refreshTrigger) {
        favoritePaths
            .map { File(it) }
            .filter { it.exists() }
    }

    fun displayNameFor(file: File): String {
        if (file.isDirectory || showFileExtensions) return file.name
        val withoutExt = file.nameWithoutExtension
        return withoutExt.ifEmpty { file.name }
    }

    fun isFavorite(file: File): Boolean = file.absolutePath in favoritePaths

    fun toggleFavorite(file: File) {
        val path = file.absolutePath
        if (path in favoritePaths) {
            favoritePaths = favoritePaths.filter { it != path }
            saveStringListPref(context, KEY_FAVORITE_PATHS, favoritePaths)
            Toast.makeText(context, "Dihapus dari Favorites: ${file.name}", Toast.LENGTH_SHORT).show()
        } else {
            favoritePaths = (listOf(path) + favoritePaths).distinct()
            saveStringListPref(context, KEY_FAVORITE_PATHS, favoritePaths)
            Toast.makeText(context, "Ditambahkan ke Favorites: ${file.name}", Toast.LENGTH_SHORT).show()
        }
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

    fun toggleFileSelection(file: File) {
        focusManager.clearFocus()
        selectedFiles = if (file in selectedFiles) selectedFiles - file else selectedFiles + file
        lastClickedFile = file
    }

    fun openTextEditor(file: File) {
        focusManager.clearFocus()
        textEditorTarget = file
        isLoadingTextEditor = true
        scope.launch {
            textEditorContent = withContext(Dispatchers.IO) { try { file.readText() } catch (_: Exception) { "" } }
            isLoadingTextEditor = false
        }
    }

    fun openImageViewer(file: File, sourceList: List<File>) {
        focusManager.clearFocus()
        val imgs = sourceList.filter { isImageFile(it) }
        val idx = imgs.indexOfFirst { it.absolutePath == file.absolutePath }.coerceAtLeast(0)
        imageViewerList = if (imgs.isNotEmpty()) imgs else listOf(file)
        imageViewerIndex = idx
        showImageViewer = true
    }

    fun startStorageAnalysis() {
        focusManager.clearFocus()
        showStorageAnalysis = true
        analysisTab = 0
        isAnalyzingStorage = true
        analysisResult = null
        scope.launch {
            analysisResult = analyzeStorage(rootDir, recycleBinDir)
            isAnalyzingStorage = false
        }
    }

    fun startDuplicateScan() {
        isScanningDuplicates = true
        duplicateGroups = emptyList()
        scope.launch {
            duplicateGroups = findDuplicateFiles(rootDir, recycleBinDir)
            isScanningDuplicates = false
        }
    }

    fun navigateTo(isHome: Boolean, dir: File, isRecycleBin: Boolean = false, recordHistory: Boolean = true) {
        focusManager.clearFocus()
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
        focusManager.clearFocus()
        if (activeTab.isRecycleBin) {
            navigateTo(isHome = true, dir = rootDir, isRecycleBin = false, recordHistory = false)
            return
        }
        if (activeTab.backStack.isNotEmpty()) {
            val prev = activeTab.backStack.last()
            tabs = tabs.map { tab ->
                if (tab.id == activeTab.id) {
                    tab.copy(isHome = false, isRecycleBin = false, dir = prev, backStack = tab.backStack.dropLast(1), forwardStack = (tab.forwardStack + tab.dir).takeLast(30))
                } else tab
            }
            selectedFiles = emptySet(); itemBounds.clear()
        } else if (!activeTab.isHome) {
            val parent = activeTab.dir.parentFile
            if (parent != null && parent.absolutePath.startsWith(rootDir.absolutePath)) navigateTo(false, parent, false, recordHistory = false)
            else navigateTo(true, rootDir, false, recordHistory = false)
        }
    }

    fun goForward() {
        focusManager.clearFocus()
        if (activeTab.forwardStack.isNotEmpty()) {
            val next = activeTab.forwardStack.last()
            tabs = tabs.map { tab ->
                if (tab.id == activeTab.id) {
                    tab.copy(isHome = false, isRecycleBin = false, dir = next, backStack = (tab.backStack + tab.dir).takeLast(30), forwardStack = tab.forwardStack.dropLast(1))
                } else tab
            }
            selectedFiles = emptySet(); itemBounds.clear()
        }
    }

    fun goUp() {
        focusManager.clearFocus()
        if (activeTab.isHome || activeTab.isRecycleBin) return
        val parent = activeTab.dir.parentFile
        if (parent != null && parent.absolutePath.startsWith(rootDir.absolutePath)) navigateTo(false, parent, false)
        else navigateTo(true, rootDir, false)
    }

    fun openNewTab() {
        focusManager.clearFocus()
        val newTab = ExplorerTab(id = nextTabId++, isHome = true, isRecycleBin = false, dir = rootDir)
        tabs = tabs + newTab; activeTabId = newTab.id; selectedFiles = emptySet(); itemBounds.clear()
    }

    fun closeActiveTab() {
        focusManager.clearFocus()
        if (tabs.size <= 1) return
        val remaining = tabs.filter { it.id != activeTab.id }
        tabs = remaining; activeTabId = remaining.last().id; selectedFiles = emptySet(); itemBounds.clear()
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
        focusManager.clearFocus()
        when {
            isShiftDown && lastClickedFile != null -> {
                val startIdx = displayedList.indexOf(lastClickedFile)
                val endIdx = displayedList.indexOf(file)
                if (startIdx >= 0 && endIdx >= 0) {
                    val range = if (startIdx <= endIdx) startIdx..endIdx else endIdx..startIdx
                    selectedFiles = displayedList.slice(range).toSet()
                } else selectedFiles = setOf(file)
            }
            isCtrlDown -> {
                toggleFileSelection(file)
            }
            else -> {
                selectedFiles = setOf(file)
                lastClickedFile = file
            }
        }
    }

    fun performUndo() {
        val action = undoStack.lastOrNull()
        if (action == null) { Toast.makeText(context, "Tidak ada aksi untuk di-undo", Toast.LENGTH_SHORT).show(); return }
        undoStack = undoStack.dropLast(1)
        when (action) {
            is UndoAction.Rename -> if (action.newFile.exists() && action.newFile.renameTo(action.oldFile)) { Toast.makeText(context, "Undo rename: ${action.oldFile.name}", Toast.LENGTH_SHORT).show(); refreshTrigger++ }
            is UndoAction.BatchRename -> {
                var ok = 0; action.pairs.reversed().forEach { (o, n) -> if (n.exists() && n.renameTo(o)) ok++ }
                Toast.makeText(context, "Undo batch rename: $ok item dikembalikan", Toast.LENGTH_SHORT).show(); refreshTrigger++
            }
            is UndoAction.Move -> {
                var ok = 0; action.moves.forEach { (o, m) -> if (m.exists() && m.renameTo(o)) ok++ }
                Toast.makeText(context, "Undo move: $ok item dikembalikan", Toast.LENGTH_SHORT).show(); refreshTrigger++
            }
            is UndoAction.DeleteToBin -> {
                val remaining = trashEntries.toMutableList(); var ok = 0
                action.entries.forEach { e ->
                    val src = File(e.trashFilePath); val dest = File(e.originalPath); dest.parentFile?.mkdirs()
                    if (src.exists() && src.renameTo(dest)) { remaining.removeAll { it.id == e.id }; ok++ }
                }
                trashEntries = remaining; saveTrashEntries(context, remaining)
                Toast.makeText(context, "Undo delete: $ok item dipulihkan", Toast.LENGTH_SHORT).show(); refreshTrigger++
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
                    if (src.absolutePath == targetDir.absolutePath) return@forEachIndexed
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
                            if (src.isDirectory) src.copyRecursively(target, true) else { src.copyTo(target, true); true }
                        } else {
                            if (src.renameTo(target)) { movedPairs.add(src to target); true }
                            else {
                                if (src.isDirectory) { src.copyRecursively(target, true); src.deleteRecursively() }
                                else { src.copyTo(target, true); src.delete() }
                                movedPairs.add(src to target); true
                            }
                        }
                    } catch (_: Exception) { false }
                    if (ok) count++
                }
                count
            }
            busyMessage = null; busyProgress = null; activeJob = null
            if (movedPairs.isNotEmpty()) undoStack = (undoStack + UndoAction.Move(movedPairs)).takeLast(15)
            Toast.makeText(context, if (successCount > 0) "$successCount item berhasil diproses ke ${targetDir.name}" else "Tidak ada item yang diproses", Toast.LENGTH_SHORT).show()
            if (successCount > 0) { if (clip.action == ClipboardAction.MOVE) clipboard = null; selectedFiles = emptySet(); refreshTrigger++ }
        }
    }

    fun moveToRecycleBin(targets: List<File>) {
        if (!recycleBinDir.exists()) recycleBinDir.mkdirs()
        activeJob = scope.launch {
            val total = targets.size.coerceAtLeast(1)
            busyProgress = 0f; busyMessage = "Memindahkan $total item ke Recycle Bin..."
            val newlyAdded = mutableListOf<TrashEntry>()
            val movedCount = withContext(Dispatchers.IO) {
                val updated = trashEntries.toMutableList(); var count = 0
                targets.forEachIndexed { idx, src ->
                    if (src.absolutePath == recycleBinDir.absolutePath) return@forEachIndexed
                    withContext(Dispatchers.Main) { busyMessage = "Menghapus: ${src.name}"; busyProgress = idx.toFloat() / total.toFloat() }
                    val entryId = "${System.currentTimeMillis()}_${count}_${src.name.hashCode()}"
                    val dest = File(recycleBinDir, "${entryId}_${src.name}")
                    val ok = try {
                        if (src.renameTo(dest)) true
                        else {
                            if (src.isDirectory) { src.copyRecursively(dest, true); src.deleteRecursively() }
                            else { src.copyTo(dest, true); src.delete() }
                        }
                    } catch (_: Exception) { false }
                    if (ok) {
                        val entry = TrashEntry(entryId, src.name, src.absolutePath, dest.absolutePath, dest.isDirectory, System.currentTimeMillis())
                        updated.add(entry); newlyAdded.add(entry); count++
                    }
                }
                if (count > 0) withContext(Dispatchers.Main) { trashEntries = updated; saveTrashEntries(context, updated) }
                count
            }
            busyMessage = null; busyProgress = null; activeJob = null
            if (movedCount > 0) {
                undoStack = (undoStack + UndoAction.DeleteToBin(newlyAdded)).takeLast(15)
                selectedFiles = emptySet(); refreshTrigger++
                Toast.makeText(context, "$movedCount item dipindahkan ke Recycle Bin (Ctrl+Z untuk Undo)", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context, "Gagal memindahkan ke Recycle Bin", Toast.LENGTH_SHORT).show()
        }
    }

    fun restoreFromRecycleBin(targets: List<TrashEntry>) {
        activeJob = scope.launch {
            busyMessage = "Memulihkan ${targets.size} item..."; busyProgress = null
            val restoredCount = withContext(Dispatchers.IO) {
                val remaining = trashEntries.toMutableList(); var count = 0
                targets.forEach { entry ->
                    val src = File(entry.trashFilePath); var dest = File(entry.originalPath); dest.parentFile?.mkdirs()
                    if (dest.exists()) {
                        val ext = if (dest.extension.isNotEmpty()) ".${dest.extension}" else ""
                        dest = File(dest.parentFile, "${dest.nameWithoutExtension}_restored_${System.currentTimeMillis()}$ext")
                    }
                    val ok = try {
                        if (src.renameTo(dest)) true
                        else {
                            if (src.isDirectory) { src.copyRecursively(dest, true); src.deleteRecursively() }
                            else { src.copyTo(dest, true); src.delete() }
                        }
                    } catch (_: Exception) { false }
                    if (ok) { remaining.removeAll { it.id == entry.id }; count++ }
                }
                if (count > 0) withContext(Dispatchers.Main) { trashEntries = remaining; saveTrashEntries(context, remaining) }
                count
            }
            busyMessage = null; activeJob = null
            if (restoredCount > 0) { selectedFiles = emptySet(); refreshTrigger++; Toast.makeText(context, "$restoredCount item berhasil dipulihkan", Toast.LENGTH_SHORT).show() }
        }
    }

    fun deletePermanentlyFromBin(targets: List<TrashEntry>) {
        val remaining = trashEntries.toMutableList(); var deletedCount = 0
        targets.forEach { entry ->
            val f = File(entry.trashFilePath)
            val ok = if (!f.exists()) true else if (f.isDirectory) f.deleteRecursively() else f.delete()
            if (ok) { remaining.removeAll { it.id == entry.id }; deletedCount++ }
        }
        trashEntries = remaining; saveTrashEntries(context, remaining); selectedFiles = emptySet(); refreshTrigger++
        Toast.makeText(context, if (deletedCount > 0) "$deletedCount item dihapus permanen" else "Gagal menghapus", Toast.LENGTH_SHORT).show()
    }

    fun emptyRecycleBin() {
        activeJob = scope.launch {
            busyMessage = "Mengosongkan Recycle Bin..."; busyProgress = null
            withContext(Dispatchers.IO) {
                trashEntries.forEach { entry ->
                    val f = File(entry.trashFilePath)
                    if (f.exists()) { if (f.isDirectory) f.deleteRecursively() else f.delete() }
                }
            }
            trashEntries = emptyList(); saveTrashEntries(context, emptyList()); selectedFiles = emptySet(); refreshTrigger++
            busyMessage = null; activeJob = null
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

    LaunchedEffect(Unit) { try { rootFocusRequester.requestFocus() } catch (_: Exception) {} }

    val recentFiles = remember(refreshTrigger, showHiddenItems) {
        listOf(File(rootDir, "Download"), File(rootDir, "Documents"))
            .filter { it.exists() && it.isDirectory }
            .flatMap { it.listFiles()?.toList() ?: emptyList() }
            .filter { it.isFile && (showHiddenItems || !it.name.startsWith(".")) }
            .sortedByDescending { it.lastModified() }
            .take(8)
    }

    val recentFolders = remember(recentFolderPaths) { recentFolderPaths.map { File(it) }.filter { it.exists() && it.isDirectory } }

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

    val secondaryFiles = remember(secondaryDir, splitViewEnabled, refreshTrigger, sortOption, showHiddenItems, secondarySearchQuery) {
        if (!splitViewEnabled) emptyList()
        else {
            val raw = secondaryDir.listFiles()?.toList()
                ?.filter { it.absolutePath != recycleBinDir.absolutePath }
                ?.filter { showHiddenItems || !it.name.startsWith(".") }
                ?.filter { secondarySearchQuery.isBlank() || it.name.contains(secondarySearchQuery, ignoreCase = true) }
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
                val found = mutableListOf<File>(); val q = searchQuery.lowercase()
                try {
                    activeTab.dir.walkTopDown()
                        .onEnter { dir -> dir.absolutePath != recycleBinDir.absolutePath && (showHiddenItems || !dir.name.startsWith(".")) }
                        .forEach { file ->
                            if (file.absolutePath != activeTab.dir.absolutePath && (showHiddenItems || !file.name.startsWith(".")) && file.name.lowercase().contains(q)) {
                                found.add(file)
                                if (found.size >= 200) return@withContext found
                            }
                        }
                } catch (_: Exception) {}
                found
            }
            isSearchingDeep = false
        } else { deepSearchResults = emptyList(); isSearchingDeep = false }
    }

    val displayedFiles = remember(folderFiles, searchQuery, deepSearchEnabled, deepSearchResults, sortOption) {
        when {
            searchQuery.isBlank() -> folderFiles
            deepSearchEnabled -> sortFilesList(deepSearchResults, sortOption)
            else -> folderFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
    }

    val currentDisplayedFiles by rememberUpdatedState(displayedFiles)
    val currentSelectedFiles by rememberUpdatedState(selectedFiles)

    val displayedTrash = remember(trashEntries, searchQuery) {
        val sorted = trashEntries.sortedByDescending { it.deletedAt }
        if (searchQuery.isBlank()) sorted else sorted.filter { it.originalName.contains(searchQuery, ignoreCase = true) }
    }

    fun openFileSmart(file: File, listContext: List<File>) {
        focusManager.clearFocus()
        when {
            file.isDirectory -> navigateTo(false, file, false)
            isArchiveFile(file) -> { archivePassword = ""; archiveToOpen = file }
            isImageFile(file) -> openImageViewer(file, listContext)
            isAudioFile(file) -> audioPlayerTarget = file
            isVideoFile(file) -> videoPlayerTarget = file
            isTextFile(file) -> openTextEditor(file)
            else -> openFile(context, file)
        }
    }

    fun shareFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
            val mime = resolveMimeType(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        } catch (_: Exception) {
            Toast.makeText(context, "Tidak dapat membagikan item ini", Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    fun SidebarContent(onItemSelected: () -> Unit = {}) {
        Column(modifier = Modifier.fillMaxSize().background(sidebarBg).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 12.dp)) {
            SidebarRow("Home", Icons.Rounded.Home, accentBlue, activeTab.isHome, false, false, cardBg) { navigateTo(true, rootDir, false); onItemSelected() }

            Spacer(modifier = Modifier.height(14.dp))
            Text("Pinned", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), modifier = Modifier.padding(start = 10.dp, bottom = 6.dp))

            pinnedItems.forEach { item ->
                val isSelected = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath == item.dir.absolutePath
                val isExpanded = item.dir.absolutePath in expandedSidebarPaths
                val isDropHovered = hoveredDropFolder?.absolutePath == item.dir.absolutePath
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { expandedSidebarPaths = if (isExpanded) expandedSidebarPaths - item.dir.absolutePath else expandedSidebarPaths + item.dir.absolutePath }, modifier = Modifier.size(20.dp)) {
                            Icon(if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight, contentDescription = "Expand", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))
                        }
                        Box(modifier = Modifier.weight(1f).onGloballyPositioned { coords -> dropTargetBounds[item.dir] = coords.boundsInRoot() }) {
                            SidebarRow(item.label, item.icon, item.iconTint, isSelected, isDropHovered, true, cardBg) {
                                if (!item.dir.exists()) item.dir.mkdirs()
                                navigateTo(false, item.dir, false); onItemSelected()
                            }
                        }
                    }
                    if (isExpanded && item.dir.exists()) {
                        val subDirs = remember(item.dir, refreshTrigger, showHiddenItems) {
                            item.dir.listFiles()?.filter { it.isDirectory && it.absolutePath != recycleBinDir.absolutePath && (showHiddenItems || !it.name.startsWith(".")) }?.sortedBy { it.name.lowercase() }?.take(12) ?: emptyList()
                        }
                        subDirs.forEach { sub ->
                            val subSelected = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath == sub.absolutePath
                            val subDropHovered = hoveredDropFolder?.absolutePath == sub.absolutePath
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 26.dp).onGloballyPositioned { coords -> dropTargetBounds[sub] = coords.boundsInRoot() }.clip(RoundedCornerShape(6.dp))
                                    .background(if (subDropHovered) accentBlue.copy(alpha = 0.25f) else if (subSelected) cardBg else Color.Transparent)
                                    .clickable { navigateTo(false, sub, false); onItemSelected() }.padding(horizontal = 8.dp, vertical = 5.dp),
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
            Text("Drives", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), modifier = Modifier.padding(start = 10.dp, bottom = 6.dp))
            availableDrives.forEach { drive ->
                SidebarRow(drive.label, if (drive.isInternal) Icons.Rounded.Storage else Icons.Rounded.Usb, if (drive.isInternal) Color(0xFF455A64) else Color(0xFF00897B), !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath == drive.dir.absolutePath, hoveredDropFolder?.absolutePath == drive.dir.absolutePath, false, cardBg) { navigateTo(false, drive.dir, false); onItemSelected() }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth().padding(start = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Network", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                IconButton(onClick = { showAddServerDialog = true }, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Server", modifier = Modifier.size(15.dp))
                }
            }
            networkServers.forEach { srv ->
                SidebarRow(srv.name, Icons.Rounded.Cloud, Color(0xFF0288D1), false, false, false, cardBg) {
                    serverToBrowse = srv; onItemSelected()
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            SidebarRow(if (trashEntries.isNotEmpty()) "Recycle Bin (${trashEntries.size})" else "Recycle Bin", Icons.Rounded.DeleteOutline, Color(0xFFE53935), activeTab.isRecycleBin, false, false, cardBg) { navigateTo(false, recycleBinDir, true); onItemSelected() }

            Spacer(modifier = Modifier.weight(1f))
            Text("firdian nugraha", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), modifier = Modifier.padding(start = 10.dp, top = 16.dp))
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().focusRequester(rootFocusRequester).focusable()
            .onPreviewKeyEvent { keyEvent ->
                isCtrlDown = keyEvent.isCtrlPressed; isShiftDown = keyEvent.isShiftPressed
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val ctrl = keyEvent.isCtrlPressed; val alt = keyEvent.isAltPressed
                when {
                    ctrl && keyEvent.key == Key.Z -> { performUndo(); true }
                    ctrl && keyEvent.key == Key.F && !activeTab.isHome && !activeTab.isRecycleBin -> { showSearchBarCompact = true; try { searchFocusRequester.requestFocus() } catch (_: Exception) {}; true }
                    ctrl && keyEvent.key == Key.A && !activeTab.isHome && !activeTab.isRecycleBin -> { selectedFiles = displayedFiles.toSet(); true }
                    ctrl && keyEvent.key == Key.C && selectedFiles.isNotEmpty() -> { clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.COPY); Toast.makeText(context, "${selectedFiles.size} item disalin", Toast.LENGTH_SHORT).show(); true }
                    ctrl && keyEvent.key == Key.X && selectedFiles.isNotEmpty() -> { clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE); Toast.makeText(context, "${selectedFiles.size} item dipotong", Toast.LENGTH_SHORT).show(); true }
                    ctrl && keyEvent.key == Key.V && clipboard != null && !activeTab.isHome && !activeTab.isRecycleBin -> { executePasteWithConflict(clipboard!!); true }
                    ctrl && keyEvent.key == Key.T -> { openNewTab(); true }
                    ctrl && keyEvent.key == Key.W && tabs.size > 1 -> { closeActiveTab(); true }
                    keyEvent.key == Key.Delete && selectedFiles.isNotEmpty() && !activeTab.isHome && !activeTab.isRecycleBin -> { filesToDelete = selectedFiles.toList(); true }
                    keyEvent.key == Key.F2 && selectedFiles.size == 1 && !activeTab.isHome && !activeTab.isRecycleBin -> { val f = selectedFiles.first(); fileToRename = f; renameText = f.name; true }
                    keyEvent.key == Key.F5 -> { refreshTrigger++; true }
                    keyEvent.key == Key.Escape && selectedFiles.isNotEmpty() -> { selectedFiles = emptySet(); focusManager.clearFocus(); true }
                    alt && keyEvent.key == Key.DirectionLeft -> { goBack(); true }
                    alt && keyEvent.key == Key.DirectionRight -> { goForward(); true }
                    alt && keyEvent.key == Key.DirectionUp -> { goUp(); true }
                    else -> false
                }
            }
    ) {
        val isCompact = maxWidth < 700.dp

        @Composable
        fun MainScaffoldBody() {
            Column(modifier = Modifier.fillMaxSize().background(sidebarBg)) {
                // 1. TAB BAR
                Row(modifier = Modifier.fillMaxWidth().background(sidebarBg).padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isCompact) IconButton(onClick = { focusManager.clearFocus(); scope.launch { drawerState.open() } }, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.Menu, contentDescription = "Menu", modifier = Modifier.size(20.dp)) }
                    LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        items(tabs, key = { it.id }) { tab ->
                            val isSelected = tab.id == activeTab.id
                            val tabTitle = when { tab.isHome -> "Home"; tab.isRecycleBin -> "Recycle Bin"; tab.dir == rootDir -> "Internal"; else -> tab.dir.name }
                            Surface(
                                color = if (isSelected) cardBg else Color.Transparent,
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                                border = if (isSelected) BorderStroke(1.dp, borderColor) else null,
                                modifier = Modifier.height(34.dp).widthIn(min = 100.dp, max = 180.dp).clickable { focusManager.clearFocus(); activeTabId = tab.id; searchQuery = ""; showSearchBarCompact = false; selectedFiles = emptySet(); itemBounds.clear() }
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(when { tab.isHome -> Icons.Rounded.Home; tab.isRecycleBin -> Icons.Rounded.DeleteOutline; else -> Icons.Rounded.Folder }, contentDescription = null, tint = when { tab.isHome -> accentBlue; tab.isRecycleBin -> Color(0xFFE53935); else -> Color(0xFFFFCA28) }, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tabTitle, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (tabs.size > 1) IconButton(onClick = { val r = tabs.filter { it.id != tab.id }; tabs = r; if (activeTabId == tab.id) activeTabId = r.last().id; selectedFiles = emptySet(); itemBounds.clear() }, modifier = Modifier.size(20.dp)) { Icon(Icons.Rounded.Close, contentDescription = "Close Tab", modifier = Modifier.size(13.dp)) }
                                }
                            }
                        }
                    }
                    if (tabs.size > 1) {
                        IconButton(onClick = { moveActiveTab(-1) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Move Tab Left", modifier = Modifier.size(16.dp)) }
                        IconButton(onClick = { moveActiveTab(1) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Move Tab Right", modifier = Modifier.size(16.dp)) }
                    }
                    IconButton(onClick = { openNewTab() }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, contentDescription = "New Tab", modifier = Modifier.size(18.dp)) }
                    IconButton(onClick = { startStorageAnalysis() }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.PieChart, contentDescription = "Storage Analysis", modifier = Modifier.size(18.dp)) }
                    IconButton(onClick = onToggleTheme, modifier = Modifier.size(32.dp)) { Icon(if (isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, contentDescription = "Theme", modifier = Modifier.size(18.dp)) }
                }

                // 2. ADDRESS BAR & WINDOWS 11 COMMAND BAR
                Surface(color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { goBack() }, enabled = !activeTab.isHome, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(17.dp)) }
                            if (!isCompact) {
                                IconButton(onClick = { goForward() }, enabled = activeTab.forwardStack.isNotEmpty(), modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowForward, contentDescription = "Forward", modifier = Modifier.size(17.dp)) }
                                IconButton(onClick = { goUp() }, enabled = !activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.absolutePath != rootDir.absolutePath, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up", modifier = Modifier.size(17.dp)) }
                                IconButton(onClick = { focusManager.clearFocus(); refreshTrigger++ }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", modifier = Modifier.size(17.dp)) }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(color = windowBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, borderColor), modifier = Modifier.weight(1f).height(34.dp)) {
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    BreadcrumbChip("Home") { navigateTo(true, rootDir, false) }
                                    if (activeTab.isRecycleBin) { Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)); BreadcrumbChip("Recycle Bin") {} }
                                    else if (!activeTab.isHome) {
                                        Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                        BreadcrumbChip("Storage") { navigateTo(false, rootDir, false) }
                                        val rel = activeTab.dir.absolutePath.removePrefix(rootDir.absolutePath).trim('/')
                                        if (rel.isNotEmpty() && activeTab.dir.absolutePath.startsWith(rootDir.absolutePath)) {
                                            var built = rootDir
                                            rel.split("/").forEach { part ->
                                                built = File(built, part); val targetDir = built
                                                Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                                BreadcrumbChip(part) { navigateTo(false, targetDir, false) }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            if (!activeTab.isHome && !activeTab.isRecycleBin) {
                                if (!isCompact) {
                                    Surface(
                                        color = windowBg,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, borderColor),
                                        modifier = Modifier.width(185.dp).height(34.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Rounded.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (searchQuery.isEmpty()) {
                                                    Text(
                                                        if (deepSearchEnabled) "Deep search..." else "Search ${activeTab.dir.name.ifEmpty { "Storage" }}",
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                BasicTextField(
                                                    value = searchQuery,
                                                    onValueChange = { searchQuery = it },
                                                    singleLine = true,
                                                    textStyle = TextStyle(
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontSize = 12.sp
                                                    ),
                                                    cursorBrush = SolidColor(accentBlue),
                                                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
                                                )
                                            }
                                            if (searchQuery.isNotEmpty()) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Clear search",
                                                    modifier = Modifier.size(14.dp).clickable { searchQuery = "" },
                                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                if (deepSearchEnabled) "ALL" else "DIR",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (deepSearchEnabled) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { deepSearchEnabled = !deepSearchEnabled }.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(onClick = { showSearchBarCompact = !showSearchBarCompact }, modifier = Modifier.size(32.dp)) {
                                        Icon(if (showSearchBarCompact) Icons.Rounded.SearchOff else Icons.Rounded.Search, contentDescription = "Search", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = borderColor.copy(alpha = 0.6f))
                        WindowsCommandBar(
                            isHome = activeTab.isHome,
                            isRecycleBin = activeTab.isRecycleBin,
                            hasSelection = selectedFiles.isNotEmpty(),
                            hasSingleSelection = selectedFiles.size == 1,
                            hasClipboard = clipboard != null,
                            hasTrashItems = trashEntries.isNotEmpty(),
                            canUndo = undoStack.isNotEmpty(),
                            displayedCount = displayedFiles.size,
                            selectedCount = selectedFiles.size,
                            showDetailsPane = showDetailsPane,
                            showPreviewPane = showPreviewPane,
                            compactView = compactView,
                            showItemCheckboxes = showItemCheckboxes,
                            showFileExtensions = showFileExtensions,
                            showHiddenItems = showHiddenItems,
                            sortOption = sortOption,
                            viewMode = viewMode,
                            onNewFolder = { showNewFolderDialog = true },
                            onNewTextFile = { showNewTextFileDialog = true },
                            onCut = {
                                if (selectedFiles.isNotEmpty()) {
                                    clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE)
                                    Toast.makeText(context, "${selectedFiles.size} item dipotong", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onCopy = {
                                if (selectedFiles.isNotEmpty()) {
                                    clipboard = FileClipboard(selectedFiles.toList(), ClipboardAction.COPY)
                                    Toast.makeText(context, "${selectedFiles.size} item disalin", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onPaste = { clipboard?.let { executePasteWithConflict(it) } },
                            onRename = {
                                val f = selectedFiles.singleOrNull()
                                if (f != null) { fileToRename = f; renameText = f.name }
                            },
                            onShare = {
                                val f = selectedFiles.firstOrNull()
                                if (f != null) shareFile(f)
                            },
                            onDelete = {
                                if (selectedFiles.isNotEmpty()) filesToDelete = selectedFiles.toList()
                            },
                            onSelectSort = { sortOption = it },
                            onSelectView = { viewMode = it },
                            onToggleDetailsPane = {
                                showDetailsPane = !showDetailsPane
                                if (showDetailsPane) showPreviewPane = false
                            },
                            onTogglePreviewPane = {
                                showPreviewPane = !showPreviewPane
                                if (showPreviewPane) showDetailsPane = false
                            },
                            onToggleCompactView = { compactView = !compactView },
                            onToggleItemCheckboxes = { showItemCheckboxes = !showItemCheckboxes },
                            onToggleFileExtensions = { showFileExtensions = !showFileExtensions },
                            onToggleHidden = { showHiddenItems = !showHiddenItems },
                            onSelectAll = { selectedFiles = displayedFiles.toSet() },
                            onSelectNone = { selectedFiles = emptySet() },
                            onInvertSelection = {
                                val currentSet = selectedFiles
                                selectedFiles = displayedFiles.filter { it !in currentSet }.toSet()
                            },
                            onCompressZip = {
                                val t = if (selectedFiles.isNotEmpty()) selectedFiles.toList() else displayedFiles
                                if (t.isNotEmpty()) {
                                    compressTargetFiles = t
                                    compressZipName = if (t.size == 1) t.first().nameWithoutExtension else "archive"
                                    showCompressDialog = true
                                }
                            },
                            onBatchRename = { batchRenamePrefix = "File"; showBatchRenameDialog = true },
                            onProperties = {
                                propertiesTarget = selectedFiles.singleOrNull()
                                showPropertiesDialog = true
                            },
                            onToggleSplitView = { splitViewEnabled = !splitViewEnabled },
                            onOpenStorageAnalysis = { startStorageAnalysis() },
                            onUndo = { performUndo() },
                            onEmptyRecycleBin = { showEmptyBinDialog = true },
                            onToggleRightDetails = {
                                showPreviewPane = !showPreviewPane
                                if (showPreviewPane) showDetailsPane = false
                            }
                        )

                        if (isCompact && !activeTab.isHome && !activeTab.isRecycleBin && showSearchBarCompact) {
                            OutlinedTextField(
                                value = searchQuery, onValueChange = { searchQuery = it },
                                placeholder = { Text(if (deepSearchEnabled) "Cari di semua sub-folder..." else "Cari di folder ini...", fontSize = 13.sp) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).focusRequester(searchFocusRequester)
                            )
                        }
                    }
                }

                // 3. BODY UTAMA
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (!isCompact) Box(modifier = Modifier.width(215.dp).fillMaxHeight()) { SidebarContent() }

                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight()
                            .onGloballyPositioned { coords -> containerOffsetInRoot = coords.boundsInRoot().topLeft }
                            .pointerInput(activeTab.isHome, activeTab.isRecycleBin) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            val pressChange = event.changes.firstOrNull { it.pressed }
                                            if (pressChange != null) {
                                                val pressRoot = pressChange.position + containerOffsetInRoot
                                                val clickedItem = if (!activeTab.isHome && !activeTab.isRecycleBin) {
                                                    currentDisplayedFiles.firstOrNull { f -> itemBounds[f]?.contains(pressRoot) == true }
                                                } else null
                                                if (clickedItem == null) {
                                                    focusManager.clearFocus()
                                                    bgMenuOffset = IntOffset(
                                                        pressChange.position.x.roundToInt(),
                                                        pressChange.position.y.roundToInt()
                                                    )
                                                    showSortSubmenu = false
                                                    showBgMenu = true
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            .pointerInput(activeTab.isHome, activeTab.isRecycleBin) {
                                if (!activeTab.isHome && !activeTab.isRecycleBin) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        if (down.type == PointerType.Mouse && currentEvent.buttons.isSecondaryPressed) {
                                            return@awaitEachGesture
                                        }
                                        val startRoot = down.position + containerOffsetInRoot
                                        val filesNow = currentDisplayedFiles
                                        val selectedNow = currentSelectedFiles
                                        val hitItem = filesNow.firstOrNull { f -> itemBounds[f]?.contains(startRoot) == true }
                                        if (hitItem != null && (down.type != PointerType.Mouse || currentEvent.buttons.isPrimaryPressed)) {
                                            val isTouch = down.type != PointerType.Mouse
                                            val downTime = System.currentTimeMillis()
                                            var isDraggingFile = false
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                val currentRoot = change.position + containerOffsetInRoot
                                                if (!change.pressed) {
                                                    if (isDraggingFile) {
                                                        val target = hoveredDropFolder
                                                        if (target != null && target.isDirectory) {
                                                            val toMove = draggingFiles.filter { it.absolutePath != target.absolutePath }
                                                            if (toMove.isNotEmpty()) executePasteWithConflict(FileClipboard(toMove, ClipboardAction.MOVE), target, ConflictChoice.KEEP_BOTH)
                                                        }
                                                        draggingFiles = emptyList(); hoveredDropFolder = null; change.consume()
                                                    }
                                                    break
                                                }
                                                val dist = (currentRoot - startRoot).getDistance()
                                                val heldLongEnough = !isTouch || (System.currentTimeMillis() - downTime) >= 350L
                                                if (!isDraggingFile && dist > 24f && heldLongEnough) {
                                                    isDraggingFile = true
                                                    draggingFiles = if (hitItem in selectedNow) selectedNow.toList() else listOf(hitItem)
                                                }
                                                if (isDraggingFile) {
                                                    dragPointerInRoot = currentRoot
                                                    val sidebarHit = dropTargetBounds.entries.firstOrNull { it.value.contains(currentRoot) }?.key
                                                    val folderHit = currentDisplayedFiles.firstOrNull { f -> f.isDirectory && f !in draggingFiles && itemBounds[f]?.contains(currentRoot) == true }
                                                    hoveredDropFolder = sidebarHit ?: folderHit
                                                    change.consume()
                                                }
                                            }
                                        } else if (down.type == PointerType.Mouse && currentEvent.buttons.isPrimaryPressed) {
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
                                                    focusManager.clearFocus()
                                                }
                                                if (startedDragging) {
                                                    change.consume()
                                                    dragCurrentInRoot = currentRoot
                                                    val rect = Rect(
                                                        min(dragStartInRoot.x, dragCurrentInRoot.x),
                                                        min(dragStartInRoot.y, dragCurrentInRoot.y),
                                                        maxOf(dragStartInRoot.x, dragCurrentInRoot.x),
                                                        maxOf(dragStartInRoot.y, dragCurrentInRoot.y)
                                                    )
                                                    selectedFiles = currentDisplayedFiles.filter { f -> itemBounds[f]?.overlaps(rect) == true }.toSet()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        val bgInteractionSource = remember { MutableInteractionSource() }
                        Surface(
                            color = windowBg, shape = if (isCompact) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 12.dp), border = if (isCompact) null else BorderStroke(1.dp, borderColor),
                            modifier = Modifier.fillMaxSize()
                                .clickable(interactionSource = bgInteractionSource, indication = null) {
                                    focusManager.clearFocus()
                                    selectedFiles = emptySet()
                                }
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (splitViewEnabled && selectedFiles.isNotEmpty() && !activeTab.isHome && !activeTab.isRecycleBin) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(selectedBg).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${selectedFiles.size} selected", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { executePasteWithConflict(FileClipboard(selectedFiles.toList(), ClipboardAction.COPY), secondaryDir, ConflictChoice.KEEP_BOTH) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Copy → Pane 2", fontSize = 12.sp) }
                                        TextButton(onClick = { executePasteWithConflict(FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE), secondaryDir, ConflictChoice.KEEP_BOTH) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Move → Pane 2", fontSize = 12.sp) }
                                    }
                                }

                                if (activeTab.isHome) {
                                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (isCompact) 14.dp else 20.dp)) {
                                        CollapsibleSectionHeader(
                                            title = "Quick access",
                                            count = pinnedItems.size,
                                            expanded = quickAccessExpanded,
                                            onToggle = { quickAccessExpanded = !quickAccessExpanded }
                                        )
                                        if (quickAccessExpanded) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            val columns = if (isCompact) 2 else 3
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                pinnedItems.chunked(columns).forEach { rowItems ->
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                        rowItems.forEach { item ->
                                                            val isSelected = selectedFiles.any { it.absolutePath == item.dir.absolutePath }
                                                            QuickAccessCard(item, isSelected, if (isSelected) selectedBg else cardBg, if (isSelected) accentBlue else borderColor, Modifier.weight(1f), { selectedFiles = setOf(item.dir) }, { if (!item.dir.exists()) item.dir.mkdirs(); navigateTo(false, item.dir, false) }, if (!item.isDefault) { { togglePinFolder(item.dir) } } else null)
                                                        }
                                                        if (rowItems.size < columns) repeat(columns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(18.dp))
                                        CollapsibleSectionHeader(
                                            title = "Favorites",
                                            count = favoriteFiles.size,
                                            expanded = favoritesExpanded,
                                            onToggle = { favoritesExpanded = !favoritesExpanded }
                                        )
                                        if (favoritesExpanded) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            if (favoriteFiles.isEmpty()) {
                                                Surface(
                                                    color = cardBg.copy(alpha = 0.7f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, borderColor),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        "Belum ada item di Favorites. Pilih \"Add to Favorites\" dari menu item untuk menyematkannya di sini.",
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                                    )
                                                }
                                            } else {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    favoriteFiles.forEach { favFile ->
                                                        val isFavSelected = selectedFiles.any { it.absolutePath == favFile.absolutePath }
                                                        var favPointerType by remember { mutableStateOf(PointerType.Touch) }
                                                        @OptIn(ExperimentalFoundationApi::class)
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(if (isFavSelected) selectedBg else cardBg.copy(alpha = 0.65f))
                                                                .adaptiveItemPointer { favPointerType = it }
                                                                .combinedClickable(
                                                                    onClick = { if (favPointerType == PointerType.Mouse) selectedFiles = setOf(favFile) else openFileSmart(favFile, favoriteFiles) },
                                                                    onDoubleClick = { openFileSmart(favFile, favoriteFiles) }
                                                                )
                                                                .padding(horizontal = 10.dp, vertical = if (compactView) 5.dp else 7.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            FileIconOrThumb(favFile, 20)
                                                            Spacer(modifier = Modifier.width(10.dp))
                                                            Text(displayNameFor(favFile), fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.8f))
                                                            if (!isCompact) {
                                                                Text(formatDate(favFile.lastModified()), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), maxLines = 1, modifier = Modifier.weight(1f))
                                                            }
                                                            Text(favFile.parentFile?.name ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                            IconButton(onClick = { toggleFavorite(favFile) }, modifier = Modifier.size(26.dp)) {
                                                                Icon(Icons.Rounded.Star, contentDescription = "Remove from Favorites", tint = Color(0xFFFFB300), modifier = Modifier.size(16.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(18.dp))
                                        CollapsibleSectionHeader(
                                            title = "Recent",
                                            count = recentFolders.size + recentFiles.size,
                                            expanded = recentExpanded,
                                            onToggle = { recentExpanded = !recentExpanded }
                                        )
                                        if (recentExpanded) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            if (recentFolders.isNotEmpty()) {
                                                Text("Recent folders", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 8.dp))
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(recentFolders) { folder ->
                                                        Surface(color = cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, borderColor), modifier = Modifier.clickable { navigateTo(false, folder, false) }) {
                                                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFFFFCA28), modifier = Modifier.size(18.dp))
                                                                Spacer(modifier = Modifier.width(6.dp))
                                                                Text(folder.name, fontSize = 12.sp, maxLines = 1)
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(12.dp))
                                            }
                                            Text("Recent files", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 6.dp))
                                            recentFiles.forEach { file ->
                                                val isRecentSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                var recentPointerType by remember { mutableStateOf(PointerType.Touch) }
                                                @OptIn(ExperimentalFoundationApi::class)
                                                Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (isRecentSelected) selectedBg else Color.Transparent).adaptiveItemPointer { recentPointerType = it }.combinedClickable(onClick = { if (recentPointerType == PointerType.Mouse) selectedFiles = setOf(file) else openFileSmart(file, recentFiles) }, onDoubleClick = { openFileSmart(file, recentFiles) }).padding(horizontal = 8.dp, vertical = if (compactView) 5.dp else 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    FileIconOrThumb(file, 22); Spacer(modifier = Modifier.width(10.dp))
                                                    Text(displayNameFor(file), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.8f))
                                                    if (!isCompact) {
                                                        Text(formatDate(file.lastModified()), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), maxLines = 1, modifier = Modifier.weight(1f))
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(file.parentFile?.name ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), modifier = Modifier.weight(0.8f))
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(20.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Drives", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                                            TextButton(onClick = { startStorageAnalysis() }) { Icon(Icons.Rounded.PieChart, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("Analyze Storage", fontSize = 12.sp) }
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(availableDrives) { drive ->
                                                val info = remember(drive, refreshTrigger) { getStorageSummary(drive.dir) }
                                                val isDriveSelected = selectedFiles.any { it.absolutePath == drive.dir.absolutePath }
                                                var drivePointerType by remember { mutableStateOf(PointerType.Touch) }
                                                @OptIn(ExperimentalFoundationApi::class)
                                                Surface(color = if (isDriveSelected) selectedBg else cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, if (isDriveSelected) accentBlue else borderColor), modifier = Modifier.widthIn(min = 250.dp, max = 310.dp).adaptiveItemPointer { drivePointerType = it }.combinedClickable(onClick = { if (drivePointerType == PointerType.Mouse) selectedFiles = setOf(drive.dir) else navigateTo(false, drive.dir, false) }, onDoubleClick = { navigateTo(false, drive.dir, false) })) {
                                                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(if (drive.isInternal) Icons.Rounded.Storage else Icons.Rounded.Usb, contentDescription = null, tint = if (drive.isInternal) Color(0xFF455A64) else Color(0xFF00897B), modifier = Modifier.size(34.dp))
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(drive.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            LinearProgressIndicator(progress = { info.usedRatio }, color = accentBlue, trackColor = borderColor, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                                                            Spacer(modifier = Modifier.height(4.dp))
                                                            Text("${info.freeText} free of ${info.totalText}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (activeTab.isRecycleBin) {
                                    if (displayedTrash.isEmpty()) {
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), modifier = Modifier.size(64.dp)); Spacer(modifier = Modifier.height(10.dp)); Text("Recycle Bin kosong", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
                                        }
                                    } else {
                                        LazyColumn(contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                            items(displayedTrash, key = { it.id }) { entry -> TrashItemRow(entry, cardBg, borderColor, { restoreFromRecycleBin(listOf(entry)) }, { deletePermanentlyFromBin(listOf(entry)) }) }
                                        }
                                    }
                                } else {
                                    if (isSearchingDeep) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
                                    when {
                                        viewMode.isGrid -> {
                                            val minCell = if (isCompact) (viewMode.cellMinDp * 0.85f).dp else viewMode.cellMinDp.dp
                                            val iconSz = when (viewMode) {
                                                ViewMode.EXTRA_LARGE_ICONS -> 64
                                                ViewMode.LARGE_ICONS -> 46
                                                ViewMode.MEDIUM_ICONS -> 34
                                                ViewMode.SMALL_ICONS -> 24
                                                ViewMode.TILES -> 36
                                                else -> 40
                                            }
                                            LazyVerticalGrid(
                                                columns = GridCells.Adaptive(minSize = minCell),
                                                contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp),
                                                verticalArrangement = Arrangement.spacedBy(if (compactView) 6.dp else 10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(if (compactView) 6.dp else 10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                items(displayedFiles, key = { it.absolutePath }) { file ->
                                                    val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                    val isDropHover = hoveredDropFolder?.absolutePath == file.absolutePath
                                                    FileItemGrid(
                                                        file = file,
                                                        label = displayNameFor(file),
                                                        iconSizeDp = iconSz,
                                                        isTile = viewMode == ViewMode.TILES,
                                                        isSelected = isSelected,
                                                        isSelectionMode = isSelectionMode,
                                                        isDropHovered = isDropHover,
                                                        isPinned = file.isDirectory && isFolderPinned(file),
                                                        isFavorite = isFavorite(file),
                                                        cardBg = if (isSelected) selectedBg else cardBg,
                                                        borderColor = if (isDropHover || isSelected) accentBlue else borderColor,
                                                        onBoundsChanged = { itemBounds[file] = it },
                                                        onSelect = { handleMouseSelection(file, displayedFiles) },
                                                        onToggleSelect = { toggleFileSelection(file) },
                                                        onOpen = { openFileSmart(file, displayedFiles) },
                                                        onEditText = { openTextEditor(file) },
                                                        onToggleFavorite = { toggleFavorite(file) },
                                                        onContextTrigger = { focusManager.clearFocus(); showBgMenu = false; if (file !in selectedFiles) selectedFiles = setOf(file) },
                                                        onTogglePin = { togglePinFolder(file) },
                                                        onExtract = { activeJob = scope.launch { busyMessage = "Mengekstrak ${file.name}..."; busyProgress = null; val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension), archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } },
                                                        onCompress = { val t = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file); compressTargetFiles = t; compressZipName = if (t.size == 1) t.first().nameWithoutExtension else "archive"; showCompressDialog = true },
                                                        onProperties = { propertiesTarget = file; showPropertiesDialog = true },
                                                        onRename = { fileToRename = file; renameText = file.name },
                                                        onCopy = { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.COPY) },
                                                        onMove = { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.MOVE) },
                                                        onDelete = { filesToDelete = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file) }
                                                    )
                                                }
                                            }
                                        }
                                        viewMode == ViewMode.DETAILS -> {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(modifier = Modifier.fillMaxWidth().background(cardBg).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text("Name", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(2.2f).clickable { sortOption = if (sortOption == SortOption.NAME_ASC) SortOption.NAME_DESC else SortOption.NAME_ASC })
                                                    Text("Date modified", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.3f).clickable { sortOption = if (sortOption == SortOption.DATE_DESC) SortOption.DATE_ASC else SortOption.DATE_DESC })
                                                    Text("Type", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.9f).clickable { sortOption = if (sortOption == SortOption.TYPE_ASC) SortOption.NAME_ASC else SortOption.TYPE_ASC })
                                                    Text("Size", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.7f).clickable { sortOption = if (sortOption == SortOption.SIZE_DESC) SortOption.SIZE_ASC else SortOption.SIZE_DESC })
                                                }
                                                HorizontalDivider(color = borderColor)
                                                LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(if (compactView) 0.dp else 2.dp), modifier = Modifier.weight(1f)) {
                                                    items(displayedFiles, key = { it.absolutePath }) { file ->
                                                        val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                        val isDropHover = hoveredDropFolder?.absolutePath == file.absolutePath
                                                        FileItemDetailsRow(file, displayNameFor(file), compactView, isSelected, isSelectionMode, isDropHover, file.isDirectory && isFolderPinned(file), isFavorite(file), selectedBg, { itemBounds[file] = it }, { handleMouseSelection(file, displayedFiles) }, { toggleFileSelection(file) }, { openFileSmart(file, displayedFiles) }, { openTextEditor(file) }, { toggleFavorite(file) }, { focusManager.clearFocus(); showBgMenu = false; if (file !in selectedFiles) selectedFiles = setOf(file) }, { togglePinFolder(file) }, { activeJob = scope.launch { busyMessage = "Mengekstrak ${file.name}..."; busyProgress = null; val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension), archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }, { val t = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file); compressTargetFiles = t; compressZipName = if (t.size == 1) t.first().nameWithoutExtension else "archive"; showCompressDialog = true }, { propertiesTarget = file; showPropertiesDialog = true }, { fileToRename = file; renameText = file.name }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.COPY) }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.MOVE) }, { filesToDelete = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file) })
                                                    }
                                                }
                                            }
                                        }
                                        else -> {
                                            val isContentMode = viewMode == ViewMode.CONTENT
                                            LazyColumn(contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (compactView) 2.dp else 4.dp), modifier = Modifier.weight(1f)) {
                                                items(displayedFiles, key = { it.absolutePath }) { file ->
                                                    val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                    val isDropHover = hoveredDropFolder?.absolutePath == file.absolutePath
                                                    FileItemRow(file, displayNameFor(file), compactView, isContentMode, isSelected, isSelectionMode, isDropHover, file.isDirectory && isFolderPinned(file), isFavorite(file), if (isSelected) selectedBg else cardBg, if (isDropHover || isSelected) accentBlue else borderColor, { itemBounds[file] = it }, { handleMouseSelection(file, displayedFiles) }, { toggleFileSelection(file) }, { openFileSmart(file, displayedFiles) }, { openTextEditor(file) }, { toggleFavorite(file) }, { focusManager.clearFocus(); showBgMenu = false; if (file !in selectedFiles) selectedFiles = setOf(file) }, { togglePinFolder(file) }, { activeJob = scope.launch { busyMessage = "Mengekstrak ${file.name}..."; busyProgress = null; val ok = extractArchive(file, File(activeTab.dir, file.nameWithoutExtension), archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }, { val t = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file); compressTargetFiles = t; compressZipName = if (t.size == 1) t.first().nameWithoutExtension else "archive"; showCompressDialog = true }, { propertiesTarget = file; showPropertiesDialog = true }, { fileToRename = file; renameText = file.name }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.COPY) }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.MOVE) }, { filesToDelete = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file) })
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth().background(cardBg).padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    val statusText = when {
                                        draggingFiles.isNotEmpty() && hoveredDropFolder != null -> "Lepaskan untuk memindahkan ke \"${hoveredDropFolder!!.name}\""
                                        draggingFiles.isNotEmpty() -> "Menyeret ${draggingFiles.size} item..."
                                        activeTab.isRecycleBin -> "${displayedTrash.size} items di Recycle Bin"
                                        activeTab.isHome -> "Tap untuk membuka (Touch)  |  2x klik (Mouse)"
                                        selectedFiles.size > 1 -> "${displayedFiles.size} items  |  ${selectedFiles.size} dipilih"
                                        selectedFiles.size == 1 -> "${displayedFiles.size} items  |  ${selectedFiles.first().name}"
                                        else -> "${displayedFiles.size} items  |  ${viewMode.label}"
                                    }
                                    Text(statusText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                }
                            }
                        }

                        if (isDraggingBox) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val ls = dragStartInRoot - containerOffsetInRoot; val lc = dragCurrentInRoot - containerOffsetInRoot
                                drawRect(Color(0x330078D4), Offset(min(ls.x, lc.x), min(ls.y, lc.y)), Size(abs(lc.x - ls.x), abs(lc.y - ls.y)))
                                drawRect(Color(0xFF0078D4), Offset(min(ls.x, lc.x), min(ls.y, lc.y)), Size(abs(lc.x - ls.x), abs(lc.y - ls.y)), style = Stroke(1.5f))
                            }
                        }

                        if (draggingFiles.isNotEmpty()) {
                            val localPos: Offset = dragPointerInRoot - containerOffsetInRoot
                            val badgeX = (localPos.x + 14f).roundToInt()
                            val badgeY = (localPos.y - 28f).roundToInt()
                            Surface(color = accentBlue, shape = RoundedCornerShape(8.dp), shadowElevation = 6.dp, modifier = Modifier.offset { IntOffset(badgeX, badgeY) }) {
                                Text(if (hoveredDropFolder != null) "Move → ${hoveredDropFolder!!.name}" else "Drag ${draggingFiles.size} item", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }

                        Box(modifier = Modifier.offset { bgMenuOffset }) {
                            DropdownMenu(expanded = showBgMenu, onDismissRequest = { showBgMenu = false; showSortSubmenu = false }) {
                                if (activeTab.isRecycleBin) {
                                    DropdownMenuItem(text = { Text("Empty Recycle Bin", color = Color(0xFFE53935)) }, leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFE53935)) }, enabled = trashEntries.isNotEmpty(), onClick = { showBgMenu = false; showEmptyBinDialog = true })
                                    HorizontalDivider()
                                } else if (!activeTab.isHome) {
                                    DropdownMenuItem(text = { Text("New Folder") }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) }, onClick = { showBgMenu = false; showNewFolderDialog = true })
                                    DropdownMenuItem(text = { Text("New Text File") }, leadingIcon = { Icon(Icons.Rounded.NoteAdd, contentDescription = null) }, onClick = { showBgMenu = false; showNewTextFileDialog = true })
                                    DropdownMenuItem(text = { Text("Paste") }, leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) }, enabled = clipboard != null, onClick = { showBgMenu = false; clipboard?.let { executePasteWithConflict(it) } })
                                    HorizontalDivider()
                                    DropdownMenuItem(text = { Text(if (showHiddenItems) "✓ Show hidden items" else "Show hidden items") }, leadingIcon = { Icon(Icons.Rounded.Visibility, contentDescription = null) }, onClick = { showBgMenu = false; showHiddenItems = !showHiddenItems })
                                    DropdownMenuItem(text = { Text(if (showSortSubmenu) "Sort by ▾" else "Sort by ▸") }, leadingIcon = { Icon(Icons.Rounded.Sort, contentDescription = null) }, onClick = { showSortSubmenu = !showSortSubmenu })
                                    if (showSortSubmenu) SortOption.values().forEach { opt -> DropdownMenuItem(text = { Text(if (sortOption == opt) "  ✓ ${opt.label}" else "     ${opt.label}", fontSize = 13.sp) }, onClick = { sortOption = opt; showSortSubmenu = false; showBgMenu = false }) }
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(text = { Text("Refresh") }, leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) }, onClick = { showBgMenu = false; refreshTrigger++ })
                                DropdownMenuItem(text = { Text("Properties") }, leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) }, onClick = { showBgMenu = false; propertiesTarget = null; showPropertiesDialog = true })
                            }
                        }
                    }

                    if (!isCompact && splitViewEnabled && !activeTab.isHome && !activeTab.isRecycleBin) {
                        Surface(color = windowBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.weight(0.9f).fillMaxHeight()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(modifier = Modifier.fillMaxWidth().background(cardBg).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { val p = secondaryDir.parentFile; if (p != null && p.exists()) { secondaryDir = p; secondarySearchQuery = "" } }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up", modifier = Modifier.size(16.dp)) }
                                    Text("Pane 2: ${secondaryDir.name.ifEmpty { secondaryDir.absolutePath }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
                                    if (clipboard != null) TextButton(onClick = { clipboard?.let { executePasteWithConflict(it, secondaryDir, ConflictChoice.KEEP_BOTH) } }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Paste Here", fontSize = 11.sp) }
                                    IconButton(onClick = { splitViewEnabled = false }, modifier = Modifier.size(26.dp)) { Icon(Icons.Rounded.Close, contentDescription = "Close Split", modifier = Modifier.size(15.dp)) }
                                }
                                OutlinedTextField(value = secondarySearchQuery, onValueChange = { secondarySearchQuery = it }, placeholder = { Text("Search di Pane 2...", fontSize = 11.sp) }, singleLine = true, leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(15.dp)) }, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp))
                                HorizontalDivider(color = borderColor)
                                LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                    items(secondaryFiles, key = { it.absolutePath }) { file ->
                                        Surface(color = cardBg, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth().clickable { if (file.isDirectory) { secondaryDir = file; secondarySearchQuery = "" } else openFileSmart(file, secondaryFiles) }) {
                                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { FileIconOrThumb(file, 22); Spacer(modifier = Modifier.width(8.dp)); Text(displayNameFor(file), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!isCompact && (showPreviewPane || showDetailsPane) && !activeTab.isHome && !activeTab.isRecycleBin) {
                        PreviewPane(selectedFiles.singleOrNull(), cardBg, borderColor) { openTextEditor(it) }
                    }
                }
            }
        }

        if (isCompact) {
            ModalNavigationDrawer(drawerState = drawerState, drawerContent = { ModalDrawerSheet(modifier = Modifier.width(260.dp), drawerContainerColor = sidebarBg) { SidebarContent { scope.launch { drawerState.close() } } } }) { MainScaffoldBody() }
        } else MainScaffoldBody()
    }

    if (showAddServerDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("http://") }
        AlertDialog(
            onDismissRequest = { showAddServerDialog = false },
            title = { Text("Tambah Server Jaringan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Server") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL File / HTTP / FTP") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (url.isNotBlank()) {
                        val srv = NetworkServer(System.currentTimeMillis().toString(), name.ifBlank { url }, url.trim())
                        networkServers = networkServers + srv
                        saveNetworkServers(context, networkServers)
                        showAddServerDialog = false
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddServerDialog = false }) { Text("Batal") } }
        )
    }

    serverToBrowse?.let { srv ->
        AlertDialog(
            onDismissRequest = { serverToBrowse = null },
            title = { Text(srv.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(srv.url, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text("Klik Unduh untuk mengambil file dari URL ini ke folder Download.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    serverToBrowse = null
                    activeJob = scope.launch {
                        busyMessage = "Mengunduh dari ${srv.name}..."; busyProgress = null
                        val outName = srv.url.substringAfterLast('/').ifBlank { "download_${System.currentTimeMillis()}" }
                        val dest = File(File(rootDir, "Download").apply { mkdirs() }, outName)
                        val ok = downloadFromUrl(srv.url, dest)
                        busyMessage = null; activeJob = null
                        Toast.makeText(context, if (ok) "Diunduh ke Download/$outName" else "Gagal mengunduh dari server", Toast.LENGTH_SHORT).show()
                        if (ok) refreshTrigger++
                    }
                }) { Text("Unduh") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        networkServers = networkServers.filter { it.id != srv.id }
                        saveNetworkServers(context, networkServers)
                        serverToBrowse = null
                    }) { Text("Hapus", color = Color(0xFFE53935)) }
                    TextButton(onClick = { serverToBrowse = null }) { Text("Tutup") }
                }
            }
        )
    }

    audioPlayerTarget?.let { audioFile ->
        var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
        var isPlaying by remember { mutableStateOf(false) }
        var positionMs by remember { mutableStateOf(0) }
        var durationMs by remember { mutableStateOf(1) }

        DisposableEffect(audioFile) {
            val mp = MediaPlayer().apply { setDataSource(audioFile.absolutePath); prepare(); start() }
            mediaPlayer = mp; isPlaying = true; durationMs = mp.duration.coerceAtLeast(1)
            onDispose { mp.release() }
        }
        LaunchedEffect(mediaPlayer, isPlaying) {
            while (isPlaying && mediaPlayer != null) {
                positionMs = try { mediaPlayer!!.currentPosition } catch (_: Exception) { 0 }
                delay(400)
            }
        }
        AlertDialog(
            onDismissRequest = { audioPlayerTarget = null },
            title = { Text(audioFile.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Slider(value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()), onValueChange = { positionMs = it.toInt(); mediaPlayer?.seekTo(positionMs) }, valueRange = 0f..durationMs.toFloat())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDuration(positionMs), fontSize = 11.sp)
                        Text(formatDuration(durationMs), fontSize = 11.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        IconButton(onClick = { mediaPlayer?.let { if (it.isPlaying) { it.pause(); isPlaying = false } else { it.start(); isPlaying = true } } }) {
                            Icon(if (isPlaying) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle, contentDescription = "Play/Pause", modifier = Modifier.size(44.dp), tint = Color(0xFF0067C0))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { audioPlayerTarget = null }) { Text("Tutup") } }
        )
    }

    videoPlayerTarget?.let { videoFile ->
        Dialog(onDismissRequest = { videoPlayerTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val mc = MediaController(ctx)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setVideoURI(Uri.fromFile(videoFile))
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier.fillMaxSize().align(Alignment.Center)
                )
                IconButton(onClick = { videoPlayerTarget = null }, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).background(Color(0x88000000), RoundedCornerShape(50))) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }

    if (showImageViewer && imageViewerList.isNotEmpty()) {
        val currentImg = imageViewerList[imageViewerIndex.coerceIn(imageViewerList.indices)]
        var fullBitmap by remember(currentImg) { mutableStateOf<Bitmap?>(null) }
        var scale by remember(currentImg) { mutableStateOf(1f) }
        var offset by remember(currentImg) { mutableStateOf(Offset.Zero) }
        LaunchedEffect(currentImg) { fullBitmap = loadThumbnail(currentImg, 1440) }
        Dialog(onDismissRequest = { showImageViewer = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black)
                    .pointerInput(currentImg) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) offset + pan else Offset.Zero
                        }
                    }
            ) {
                fullBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(), contentDescription = currentImg.name, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(16.dp).graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
                    )
                } ?: CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))

                Row(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Color(0x88000000)).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(currentImg.name, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (scale > 1.05f) TextButton(onClick = { scale = 1f; offset = Offset.Zero }) { Text("Reset Zoom", color = Color.Cyan, fontSize = 11.sp) }
                    Text("${imageViewerIndex + 1} / ${imageViewerList.size}", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    IconButton(onClick = { showImageViewer = false }) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
                }

                if (imageViewerList.size > 1) {
                    IconButton(onClick = { imageViewerIndex = if (imageViewerIndex > 0) imageViewerIndex - 1 else imageViewerList.lastIndex }, modifier = Modifier.align(Alignment.CenterStart).padding(12.dp).background(Color(0x66000000), RoundedCornerShape(50))) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(32.dp)) }
                    IconButton(onClick = { imageViewerIndex = (imageViewerIndex + 1) % imageViewerList.size }, modifier = Modifier.align(Alignment.CenterEnd).padding(12.dp).background(Color(0x66000000), RoundedCornerShape(50))) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(32.dp)) }
                }
            }
        }
    }

    textEditorTarget?.let { targetFile ->
        Dialog(onDismissRequest = { textEditorTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize().padding(18.dp), shape = RoundedCornerShape(12.dp), color = cardBg) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(targetFile.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton(onClick = { textEditorTarget = null }) { Text("Batal") }
                        Button(onClick = { scope.launch { val ok = withContext(Dispatchers.IO) { try { targetFile.writeText(textEditorContent); true } catch (_: Exception) { false } }; Toast.makeText(context, if (ok) "File disimpan" else "Gagal menyimpan", Toast.LENGTH_SHORT).show(); if (ok) { refreshTrigger++; textEditorTarget = null } } }) { Text("Save") }
                    }
                    HorizontalDivider(color = borderColor, modifier = Modifier.padding(vertical = 6.dp))
                    if (isLoadingTextEditor) Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else OutlinedTextField(value = textEditorContent, onValueChange = { textEditorContent = it }, textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp), modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }

    if (showStorageAnalysis) {
        AlertDialog(
            onDismissRequest = { showStorageAnalysis = false },
            title = {
                Column {
                    Text("Storage Analysis", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = analysisTab == 0, onClick = { analysisTab = 0 }, label = { Text("Kategori", fontSize = 11.sp) })
                        FilterChip(selected = analysisTab == 1, onClick = { analysisTab = 1; if (duplicateGroups.isEmpty() && !isScanningDuplicates) startDuplicateScan() }, label = { Text("Duplikat", fontSize = 11.sp) })
                    }
                }
            },
            text = {
                if (analysisTab == 0) {
                    if (isAnalyzingStorage) Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else {
                        val res = analysisResult
                        if (res == null) Text("Gagal menganalisis.", fontSize = 12.sp)
                        else {
                            val totalCat = res.categories.sumOf { it.second }.coerceAtLeast(1L)
                            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                res.categories.forEach { (cat, size) ->
                                    Column {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(cat, fontSize = 12.sp, fontWeight = FontWeight.Medium); Text(formatSize(size), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)) }
                                        LinearProgressIndicator(progress = { size.toFloat() / totalCat.toFloat() }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                                    }
                                }
                                if (res.largeFiles.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text("File Besar (>50 MB)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    res.largeFiles.take(8).forEach { lf ->
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) { Text(lf.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(formatSize(lf.length()), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
                                            TextButton(onClick = { showStorageAnalysis = false; filesToDelete = listOf(lf) }) { Text("Delete", fontSize = 11.sp, color = Color(0xFFE53935)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (isScanningDuplicates) Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Spacer(modifier = Modifier.height(6.dp)); Text("Mencari file duplikat...", fontSize = 12.sp) } }
                    else if (duplicateGroups.isEmpty()) Text("Tidak ditemukan file duplikat.", fontSize = 12.sp)
                    else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(duplicateGroups) { grp ->
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("${grp.files.size} file identik • ${formatSize(grp.size)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        grp.files.forEach { df ->
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text(df.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                TextButton(onClick = { showStorageAnalysis = false; filesToDelete = listOf(df) }, contentPadding = PaddingValues(4.dp)) { Text("Delete", fontSize = 10.sp, color = Color(0xFFE53935)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStorageAnalysis = false }) { Text("Tutup") } }
        )
    }

    if (showPasswordDialog && archiveToOpen != null) {
        var tempPwd by remember { mutableStateOf(archivePassword) }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Arsip Terkunci Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Masukkan password untuk ${archiveToOpen?.name}:", fontSize = 12.sp)
                    OutlinedTextField(value = tempPwd, onValueChange = { tempPwd = it }, placeholder = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { archivePassword = tempPwd; showPasswordDialog = false }) { Text("Buka") } },
            dismissButton = { TextButton(onClick = { showPasswordDialog = false }) { Text("Batal") } }
        )
    }

    pendingPasteConflict?.let { (clip, count) ->
        AlertDialog(
            onDismissRequest = { pendingPasteConflict = null }, title = { Text("Konflik Nama File") }, text = { Text("Ditemukan $count file/folder dengan nama yang sama di folder tujuan.") },
            confirmButton = { TextButton(onClick = { pendingPasteConflict = null; executePasteWithConflict(clip, activeTab.dir, ConflictChoice.REPLACE) }) { Text("Replace", color = Color(0xFFE53935)) } },
            dismissButton = { Row { TextButton(onClick = { pendingPasteConflict = null; executePasteWithConflict(clip, activeTab.dir, ConflictChoice.SKIP) }) { Text("Skip") }; TextButton(onClick = { pendingPasteConflict = null; executePasteWithConflict(clip, activeTab.dir, ConflictChoice.KEEP_BOTH) }) { Text("Keep both") } } }
        )
    }

    if (showBatchRenameDialog) {
        AlertDialog(
            onDismissRequest = { showBatchRenameDialog = false }, title = { Text("Batch Rename (${selectedFiles.size} items)") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Hasil: ${batchRenamePrefix.ifBlank { "File" }} (1).ext, dst.", fontSize = 12.sp); OutlinedTextField(value = batchRenamePrefix, onValueChange = { batchRenamePrefix = it }, singleLine = true) } },
            confirmButton = {
                TextButton(onClick = {
                    val prefix = batchRenamePrefix.trim().ifEmpty { "File" }; val targets = selectedFiles.toList().sortedBy { it.name.lowercase() }; showBatchRenameDialog = false
                    val renamedPairs = mutableListOf<Pair<File, File>>()
                    targets.forEachIndexed { idx, file -> val ext = if (!file.isDirectory && file.extension.isNotEmpty()) ".${file.extension}" else ""; val nf = File(file.parentFile, "$prefix (${idx + 1})$ext"); if (!nf.exists() && file.renameTo(nf)) renamedPairs.add(file to nf) }
                    if (renamedPairs.isNotEmpty()) undoStack = (undoStack + UndoAction.BatchRename(renamedPairs)).takeLast(15)
                    Toast.makeText(context, "${renamedPairs.size} file di-rename (Ctrl+Z untuk Undo)", Toast.LENGTH_SHORT).show(); selectedFiles = emptySet(); refreshTrigger++
                }) { Text("Rename All") }
            },
            dismissButton = { TextButton(onClick = { showBatchRenameDialog = false }) { Text("Batal") } }
        )
    }

    busyMessage?.let { msg ->
        val progressVal = busyProgress
        AlertDialog(
            onDismissRequest = {}, title = { Text("Memproses...", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(msg, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis); if (progressVal != null) { LinearProgressIndicator(progress = { progressVal.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))); Text("${(progressVal * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) } else LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) } },
            confirmButton = { TextButton(onClick = { activeJob?.cancel(); activeJob = null; busyMessage = null; busyProgress = null; Toast.makeText(context, "Operasi dibatalkan", Toast.LENGTH_SHORT).show() }) { Text("Cancel", color = Color(0xFFE53935)) } }
        )
    }

    archiveToOpen?.let { archive ->
        AlertDialog(
            onDismissRequest = { archiveToOpen = null; archivePassword = "" },
            title = { Column { Text(archive.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(when { isLoadingArchive -> "Membaca isi arsip..."; archiveNeedsPassword -> "Memerlukan password"; else -> "${archiveEntries.size} item ditemukan" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) } },
            text = {
                if (isLoadingArchive) Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else if (archiveEntries.isEmpty()) Column(modifier = Modifier.fillMaxWidth().height(110.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Alignment.Center) { Text(if (archiveNeedsPassword) "Arsip terkunci password atau password salah." else "Arsip kosong atau format RAR5 belum didukung.", fontSize = 12.sp); if (archiveNeedsPassword) { Spacer(modifier = Modifier.height(6.dp)); TextButton(onClick = { showPasswordDialog = true }) { Text("Masukkan Password") } } }
                else LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(archiveEntries) { entry ->
                        val shortName = entry.name.trimEnd('/').substringAfterLast('/')
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile, contentDescription = null, tint = if (entry.isDirectory) Color(0xFFFFCA28) else Color(0xFF0067C0), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) { Text(shortName, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (entry.isDirectory) "Folder" else formatSize(entry.size), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)) }
                                if (!entry.isDirectory) TextButton(onClick = { activeJob = scope.launch { busyMessage = "Mengekstrak $shortName..."; busyProgress = null; val ok = extractSingleEntry(archive, entry.name, archive.parentFile ?: activeTab.dir, archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil: $shortName diekstrak" else "Gagal mengekstrak $shortName", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) { Text("Ekstrak", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = { if (archiveEntries.isNotEmpty()) TextButton(onClick = { val ta = archive; val pwd = archivePassword.ifBlank { null }; archiveToOpen = null; activeJob = scope.launch { busyMessage = "Mengekstrak ${ta.name}..."; busyProgress = null; val dest = File(ta.parentFile ?: activeTab.dir, ta.nameWithoutExtension); val ok = extractArchive(ta, dest, pwd); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak ke ${dest.name}" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }) { Text("Ekstrak Semua") } },
            dismissButton = { Row { TextButton(onClick = { val f = archive; archiveToOpen = null; openFile(context, f) }) { Text("Open with...") }; TextButton(onClick = { archiveToOpen = null; archivePassword = "" }) { Text("Tutup") } } }
        )
    }

    if (showExitDialog) AlertDialog(onDismissRequest = { showExitDialog = false }, title = { Text("Keluar dari aplikasi?") }, text = { Text("Apakah Anda yakin ingin menutup FinManager?") }, confirmButton = { TextButton(onClick = { showExitDialog = false; activity?.finish() }) { Text("Keluar", color = Color(0xFFE53935)) } }, dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("Batal") } })
    if (showEmptyBinDialog) AlertDialog(onDismissRequest = { showEmptyBinDialog = false }, title = { Text("Kosongkan Recycle Bin?") }, text = { Text("Semua ${trashEntries.size} item di dalam Recycle Bin akan dihapus permanen.") }, confirmButton = { TextButton(onClick = { showEmptyBinDialog = false; emptyRecycleBin() }) { Text("Kosongkan", color = Color(0xFFE53935)) } }, dismissButton = { TextButton(onClick = { showEmptyBinDialog = false }) { Text("Batal") } })

    if (showCompressDialog) {
        AlertDialog(
            onDismissRequest = { showCompressDialog = false }, title = { Text("Compress to ZIP") },
            text = { OutlinedTextField(value = compressZipName, onValueChange = { compressZipName = it }, placeholder = { Text("Nama file arsip") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val raw = compressZipName.trim().ifEmpty { "archive" }; val finalName = if (raw.lowercase().endsWith(".zip")) raw else "$raw.zip"; val targets = compressTargetFiles; showCompressDialog = false
                    activeJob = scope.launch { busyMessage = "Mengompres ke $finalName..."; busyProgress = 0f; val ok = compressToZip(targets, File(activeTab.dir, finalName)) { p, n -> scope.launch(Dispatchers.Main) { busyProgress = p; busyMessage = "Mengompres: $n" } }; busyMessage = null; busyProgress = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil dibuat: $finalName" else "Gagal mengompres file", Toast.LENGTH_SHORT).show(); if (ok) { selectedFiles = emptySet(); refreshTrigger++ } }
                }) { Text("Create ZIP") }
            },
            dismissButton = { TextButton(onClick = { showCompressDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNewFolderDialog) AlertDialog(onDismissRequest = { showNewFolderDialog = false }, title = { Text("New Folder") }, text = { OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, singleLine = true) }, confirmButton = { TextButton(onClick = { val t = newFolderName.trim(); if (t.isNotEmpty() && File(activeTab.dir, t).mkdir()) refreshTrigger++; newFolderName = ""; showNewFolderDialog = false }) { Text("Create") } }, dismissButton = { TextButton(onClick = { newFolderName = ""; showNewFolderDialog = false }) { Text("Cancel") } })
    if (showNewTextFileDialog) AlertDialog(onDismissRequest = { showNewTextFileDialog = false }, title = { Text("New Text File") }, text = { OutlinedTextField(value = newTextFileName, onValueChange = { newTextFileName = it }, placeholder = { Text("catatan.txt") }, singleLine = true) }, confirmButton = { TextButton(onClick = { val r = newTextFileName.trim(); if (r.isNotEmpty()) { val fn = if (r.contains(".")) r else "$r.txt"; if (try { File(activeTab.dir, fn).createNewFile() } catch (_: Exception) { false }) refreshTrigger++ }; newTextFileName = ""; showNewTextFileDialog = false }) { Text("Create") } }, dismissButton = { TextButton(onClick = { newTextFileName = ""; showNewTextFileDialog = false }) { Text("Cancel") } })

    if (showPropertiesDialog) {
        val target = propertiesTarget
        var stats by remember(target) { mutableStateOf<FileStats?>(null) }
        var apkDetails by remember(target) { mutableStateOf<ApkDetails?>(null) }
        var md5Text by remember(target) { mutableStateOf<String?>(null) }
        var sha256Text by remember(target) { mutableStateOf<String?>(null) }
        var isHashing by remember(target) { mutableStateOf(false) }
        LaunchedEffect(target) { if (target != null) { stats = calculateFileStats(target); if (target.extension.equals("apk", true)) apkDetails = readApkDetails(context, target) } }
        val currentInfo = getStorageSummary(rootDir)
        AlertDialog(
            onDismissRequest = { showPropertiesDialog = false; propertiesTarget = null }, title = { Text(if (target != null) "${target.name} Properties" else "Properties", fontSize = 15.sp) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (target != null) {
                        Text("Type: ${getFileTypeLabel(target)}", fontSize = 12.sp)
                        Text("Location: ${target.parent ?: rootDir.absolutePath}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        Text("Modified: ${formatDate(target.lastModified())}", fontSize = 12.sp)
                        apkDetails?.let { apk -> HorizontalDivider(); Text("APK Info", fontSize = 12.sp, fontWeight = FontWeight.SemiBold); Text("Package: ${apk.packageName}", fontSize = 11.sp, fontFamily = FontFamily.Monospace); Text("Version: ${apk.versionName} (${apk.versionCode})", fontSize = 11.sp); TextButton(onClick = { installApk(context, target) }, contentPadding = PaddingValues(0.dp)) { Text("Install APK", fontSize = 12.sp) } }
                        HorizontalDivider()
                        val s = stats; if (s == null) Text("Menghitung ukuran...", fontSize = 12.sp) else { Text("Size: ${formatSize(s.totalSize)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold); if (target.isDirectory) Text("Contains: ${s.fileCount} files, ${s.folderCount} folders", fontSize = 12.sp) }
                        if (!target.isDirectory) { HorizontalDivider(); if (md5Text == null && !isHashing) TextButton(onClick = { isHashing = true; scope.launch { md5Text = computeChecksum(target, "MD5"); sha256Text = computeChecksum(target, "SHA-256"); isHashing = false } }, contentPadding = PaddingValues(0.dp)) { Text("Hitung Checksum (MD5 / SHA-256)", fontSize = 12.sp) } else if (isHashing) Text("Menghitung checksum...", fontSize = 11.sp) else { Text("MD5: $md5Text", fontSize = 10.sp, fontFamily = FontFamily.Monospace); Text("SHA-256: $sha256Text", fontSize = 10.sp, fontFamily = FontFamily.Monospace) } }
                    } else {
                        Text(when { activeTab.isHome -> "Location: Home"; activeTab.isRecycleBin -> "Location: Recycle Bin"; else -> "Folder: ${activeTab.dir.name}" }, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        HorizontalDivider()
                        Text("Internal Storage", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        LinearProgressIndicator(progress = { currentInfo.usedRatio }, color = Color(0xFF0067C0), trackColor = borderColor, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                        Text("Free space: ${currentInfo.freeText}", fontSize = 12.sp); Text("Total capacity: ${currentInfo.totalText}", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPropertiesDialog = false; propertiesTarget = null }) { Text("OK") } }
        )
    }

    if (filesToDelete.isNotEmpty()) {
        val label = if (filesToDelete.size == 1) "\"${filesToDelete.first().name}\"" else "${filesToDelete.size} item"
        AlertDialog(onDismissRequest = { filesToDelete = emptyList() }, title = { Text("Pindahkan ke Recycle Bin?") }, text = { Text("Pindahkan $label ke Recycle Bin?") }, confirmButton = { TextButton(onClick = { val t = filesToDelete; filesToDelete = emptyList(); moveToRecycleBin(t) }) { Text("Hapus", color = Color(0xFFE53935)) } }, dismissButton = { TextButton(onClick = { filesToDelete = emptyList() }) { Text("Batal") } })
    }

    fileToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { fileToRename = null }, title = { Text("Rename") }, text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { val t = renameText.trim(); if (t.isNotEmpty() && t != target.name) { val nf = File(target.parentFile, t); if (target.renameTo(nf)) { undoStack = (undoStack + UndoAction.Rename(target, nf)).takeLast(15); selectedFiles = setOf(nf); refreshTrigger++ } }; fileToRename = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { fileToRename = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun WindowsCommandBar(
    isHome: Boolean,
    isRecycleBin: Boolean,
    hasSelection: Boolean,
    hasSingleSelection: Boolean,
    hasClipboard: Boolean,
    hasTrashItems: Boolean,
    canUndo: Boolean,
    displayedCount: Int,
    selectedCount: Int,
    showDetailsPane: Boolean,
    showPreviewPane: Boolean,
    compactView: Boolean,
    showItemCheckboxes: Boolean,
    showFileExtensions: Boolean,
    showHiddenItems: Boolean,
    sortOption: SortOption,
    viewMode: ViewMode,
    onNewFolder: () -> Unit,
    onNewTextFile: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onSelectView: (ViewMode) -> Unit,
    onToggleDetailsPane: () -> Unit,
    onTogglePreviewPane: () -> Unit,
    onToggleCompactView: () -> Unit,
    onToggleItemCheckboxes: () -> Unit,
    onToggleFileExtensions: () -> Unit,
    onToggleHidden: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onInvertSelection: () -> Unit,
    onCompressZip: () -> Unit,
    onBatchRename: () -> Unit,
    onProperties: () -> Unit,
    onToggleSplitView: () -> Unit,
    onOpenStorageAnalysis: () -> Unit,
    onUndo: () -> Unit,
    onEmptyRecycleBin: () -> Unit,
    onToggleRightDetails: () -> Unit
) {
    val density = LocalDensity.current
    val hostView = LocalView.current

    var newMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }
    var showSubmenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    var showRowBoundsInWindow by remember { mutableStateOf<Rect?>(null) }
    var menuCardBoundsInWindow by remember { mutableStateOf<Rect?>(null) }

    val activeColor = MaterialTheme.colorScheme.onSurface
    val disabledColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val menuBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val accentBlue = Color(0xFF0067C0)

    fun closeAllViewMenus() {
        viewMenuExpanded = false
        showSubmenuExpanded = false
    }

    @Composable
    fun CmdIconButton(
        icon: ImageVector,
        contentDescription: String,
        enabled: Boolean = true,
        tint: Color? = null,
        onClick: () -> Unit
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint ?: if (enabled) activeColor else disabledColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    @Composable
    fun CmdVerticalDivider() {
        Box(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .width(1.dp)
                .height(18.dp)
                .background(dividerColor)
        )
    }

    @Composable
    fun ActiveDot(active: Boolean) {
        Box(
            modifier = Modifier.size(14.dp),
            contentAlignment = Alignment.Center
        ) {
            if (active) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accentBlue)
                )
            }
        }
    }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !isHome && !isRecycleBin) { newMenuExpanded = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddCircleOutline,
                        contentDescription = "New",
                        tint = if (!isHome && !isRecycleBin) accentBlue else disabledColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "New",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (!isHome && !isRecycleBin) activeColor else disabledColor
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = if (!isHome && !isRecycleBin) activeColor.copy(alpha = 0.7f) else disabledColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                DropdownMenu(expanded = newMenuExpanded, onDismissRequest = { newMenuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Folder", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = Color(0xFFFFCA28)) },
                        onClick = { newMenuExpanded = false; onNewFolder() }
                    )
                    DropdownMenuItem(
                        text = { Text("Text Document (.txt)", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.NoteAdd, contentDescription = null) },
                        onClick = { newMenuExpanded = false; onNewTextFile() }
                    )
                }
            }

            if (isRecycleBin) {
                CmdVerticalDivider()
                TextButton(onClick = onEmptyRecycleBin, enabled = hasTrashItems) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = if (hasTrashItems) Color(0xFFE53935) else disabledColor, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Empty Recycle Bin", fontSize = 12.sp, color = if (hasTrashItems) Color(0xFFE53935) else disabledColor)
                }
            } else {
                CmdVerticalDivider()

                CmdIconButton(Icons.Rounded.ContentCut, "Cut", enabled = !isHome && hasSelection, onClick = onCut)
                CmdIconButton(Icons.Rounded.ContentCopy, "Copy", enabled = !isHome && hasSelection, onClick = onCopy)
                CmdIconButton(Icons.Rounded.ContentPaste, "Paste", enabled = !isHome && hasClipboard, onClick = onPaste)

                CmdIconButton(Icons.Rounded.DriveFileRenameOutline, "Rename", enabled = !isHome && hasSingleSelection, onClick = onRename)
                CmdIconButton(Icons.Rounded.Share, "Share", enabled = !isHome && hasSelection, onClick = onShare)
                CmdIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete",
                    enabled = !isHome && hasSelection,
                    tint = if (!isHome && hasSelection) Color(0xFFE53935) else disabledColor,
                    onClick = onDelete
                )

                CmdVerticalDivider()

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = !isHome) { sortMenuExpanded = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.SwapVert, "Sort", tint = if (!isHome) activeColor else disabledColor, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Sort", fontSize = 12.sp, color = if (!isHome) activeColor else disabledColor)
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(Icons.Rounded.ExpandMore, null, tint = if (!isHome) activeColor.copy(alpha = 0.7f) else disabledColor, modifier = Modifier.size(15.dp))
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        SortOption.values().forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (sortOption == opt) "✓ ${opt.label}" else opt.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (sortOption == opt) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                onClick = { onSelectSort(opt); sortMenuExpanded = false }
                            )
                        }
                    }
                }

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (viewMenuExpanded) accentBlue.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable(enabled = !isHome) {
                                showSubmenuExpanded = false
                                viewMenuExpanded = !viewMenuExpanded
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.FormatListBulleted, "View", tint = if (!isHome) activeColor else disabledColor, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("View", fontSize = 12.sp, color = if (!isHome) activeColor else disabledColor)
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(Icons.Rounded.ExpandMore, null, tint = if (!isHome) activeColor.copy(alpha = 0.7f) else disabledColor, modifier = Modifier.size(15.dp))
                    }

                    DropdownMenu(
                        expanded = viewMenuExpanded,
                        onDismissRequest = { closeAllViewMenus() },
                        offset = DpOffset(0.dp, 4.dp),
                        containerColor = menuBg
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(min = 215.dp)
                                .onGloballyPositioned { menuCardBoundsInWindow = it.boundsInWindow() }
                        ) {
                            ViewMode.values().forEach { mode ->
                                val selected = viewMode == mode
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ActiveDot(selected)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(mode.icon, null, modifier = Modifier.size(16.dp), tint = activeColor.copy(alpha = 0.8f))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(mode.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                        }
                                    },
                                    onClick = { onSelectView(mode); closeAllViewMenus() }
                                )
                            }

                            HorizontalDivider(color = dividerColor, modifier = Modifier.padding(vertical = 4.dp))

                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ActiveDot(showDetailsPane)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(Icons.Rounded.Info, null, modifier = Modifier.size(16.dp), tint = activeColor.copy(alpha = 0.8f))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Details pane", fontSize = 12.sp, fontWeight = if (showDetailsPane) FontWeight.SemiBold else FontWeight.Normal)
                                    }
                                },
                                onClick = { onToggleDetailsPane(); closeAllViewMenus() }
                            )

                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ActiveDot(showPreviewPane)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(Icons.Rounded.VerticalSplit, null, modifier = Modifier.size(16.dp), tint = activeColor.copy(alpha = 0.8f))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Preview pane", fontSize = 12.sp, fontWeight = if (showPreviewPane) FontWeight.SemiBold else FontWeight.Normal)
                                    }
                                },
                                onClick = { onTogglePreviewPane(); closeAllViewMenus() }
                            )

                            HorizontalDivider(color = dividerColor, modifier = Modifier.padding(vertical = 4.dp))

                            DropdownMenuItem(
                                modifier = Modifier
                                    .background(if (showSubmenuExpanded) accentBlue.copy(alpha = 0.12f) else Color.Transparent)
                                    .onGloballyPositioned { showRowBoundsInWindow = it.boundsInWindow() },
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Spacer(modifier = Modifier.width(22.dp))
                                            Text("Show", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(16.dp))
                                    }
                                },
                                onClick = { showSubmenuExpanded = !showSubmenuExpanded }
                            )
                        }
                    }
                }

                Box {
                    IconButton(onClick = { moreMenuExpanded = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.MoreHoriz, "See more", tint = activeColor, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false },
                        offset = DpOffset(0.dp, 4.dp)
                    ) {
                        if (!isHome) {
                            DropdownMenuItem(
                                text = { Text("Select all", fontSize = 12.sp) },
                                enabled = displayedCount > 0,
                                leadingIcon = { Icon(Icons.Rounded.SelectAll, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onSelectAll() }
                            )
                            DropdownMenuItem(
                                text = { Text("Select none", fontSize = 12.sp) },
                                enabled = selectedCount > 0,
                                leadingIcon = { Icon(Icons.Rounded.Deselect, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onSelectNone() }
                            )
                            DropdownMenuItem(
                                text = { Text("Invert selection", fontSize = 12.sp) },
                                enabled = displayedCount > 0,
                                leadingIcon = { Icon(Icons.Rounded.FlipCameraAndroid, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onInvertSelection() }
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text("Compress to ZIP", fontSize = 12.sp) },
                                enabled = hasSelection || displayedCount > 0,
                                leadingIcon = { Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onCompressZip() }
                            )
                            DropdownMenuItem(
                                text = { Text("Batch rename", fontSize = 12.sp) },
                                enabled = hasSelection,
                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onBatchRename() }
                            )
                            DropdownMenuItem(
                                text = { Text("Properties", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Info, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onProperties() }
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text(if (showHiddenItems) "✓ Show hidden items" else "Show hidden items", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onToggleHidden() }
                            )
                            DropdownMenuItem(
                                text = { Text("Split pane", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Rounded.ViewColumn, null, modifier = Modifier.size(17.dp)) },
                                onClick = { moreMenuExpanded = false; onToggleSplitView() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Storage analysis", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Rounded.PieChart, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onOpenStorageAnalysis() }
                        )
                        DropdownMenuItem(
                            text = { Text("Undo", fontSize = 12.sp) },
                            enabled = canUndo,
                            leadingIcon = { Icon(Icons.Rounded.Undo, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onUndo() }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            val rightDetailsActive = showPreviewPane && !isHome && !isRecycleBin
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isHome && !isRecycleBin) { onToggleRightDetails() }
                    .background(if (rightDetailsActive) accentBlue.copy(alpha = 0.14f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerticalSplit,
                    contentDescription = "Details",
                    tint = if (rightDetailsActive) accentBlue else if (!isHome && !isRecycleBin) activeColor else disabledColor,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Details",
                    fontSize = 12.sp,
                    fontWeight = if (rightDetailsActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (rightDetailsActive) accentBlue else if (!isHome && !isRecycleBin) activeColor else disabledColor
                )
            }
        }

        if (viewMenuExpanded && showSubmenuExpanded && showRowBoundsInWindow != null) {
            val rowRect = showRowBoundsInWindow!!
            val cardRect = menuCardBoundsInWindow
            val subWidthPx = with(density) { 196.dp.roundToPx() }
            val gapPx = with(density) { 6.dp.roundToPx() }
            val screenWidthPx = hostView.width.coerceAtLeast(subWidthPx + gapPx * 2)

            val anchorRightX = ((cardRect?.right ?: rowRect.right) + gapPx).roundToInt()
            val leftFallbackX = ((cardRect?.left ?: rowRect.left) - subWidthPx - gapPx).roundToInt()
            val popupX = if (anchorRightX + subWidthPx <= screenWidthPx) {
                anchorRightX
            } else {
                leftFallbackX.coerceAtLeast(gapPx)
            }
            val popupY = rowRect.top.roundToInt()

            Popup(
                offset = IntOffset(popupX, popupY),
                onDismissRequest = { showSubmenuExpanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    color = menuBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, dividerColor.copy(alpha = 0.25f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.width(196.dp)
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(compactView)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Rounded.DensitySmall, null, modifier = Modifier.size(15.dp), tint = if (compactView) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Compact view", fontSize = 12.sp, fontWeight = if (compactView) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleCompactView(); closeAllViewMenus() }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showItemCheckboxes)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(if (showItemCheckboxes) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, modifier = Modifier.size(15.dp), tint = if (showItemCheckboxes) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Item check boxes", fontSize = 12.sp, fontWeight = if (showItemCheckboxes) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleItemCheckboxes(); closeAllViewMenus() }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showFileExtensions)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(15.dp), tint = if (showFileExtensions) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("File name extensions", fontSize = 12.sp, fontWeight = if (showFileExtensions) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleFileExtensions(); closeAllViewMenus() }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showHiddenItems)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(if (showHiddenItems) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(15.dp), tint = if (showHiddenItems) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Hidden items", fontSize = 12.sp, fontWeight = if (showHiddenItems) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleHidden(); closeAllViewMenus() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CollapsibleSectionHeader(
    title: String,
    count: Int? = null,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
            contentDescription = if (expanded) "Minimize $title" else "Expand $title",
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
        if (count != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "($count)",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
fun BreadcrumbChip(text: String, onClick: () -> Unit) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp))
}

@Composable
fun PreviewPane(
    file: File?,
    cardBg: Color,
    borderColor: Color,
    onEditText: (File) -> Unit
) {
    val context = LocalContext.current
    Surface(
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.width(290.dp).fillMaxHeight()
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
            var sheetPreview by remember(file) { mutableStateOf<SpreadsheetPreviewData?>(null) }
            var isLoadingPreview by remember(file) { mutableStateOf(false) }

            val ext = file.extension.lowercase()
            val isSpreadsheet = !file.isDirectory && ext in setOf("xlsx", "csv")
            val isLegacyOfficeOrSheet = !file.isDirectory && ext in setOf("xls", "ods", "doc", "docx", "ppt", "pptx", "pdf")

            LaunchedEffect(file) {
                previewBitmap = null
                textPreview = null
                sheetPreview = null
                isLoadingPreview = true
                when {
                    isImageFile(file) -> previewBitmap = loadThumbnail(file, 512)
                    isVideoFile(file) -> previewBitmap = loadVideoThumbnail(file)
                    isSpreadsheet -> sheetPreview = loadSpreadsheetPreview(file)
                    isTextFile(file) -> textPreview = withContext(Dispatchers.IO) {
                        try {
                            file.bufferedReader().use { r ->
                                val b = CharArray(2000)
                                val n = r.read(b)
                                if (n > 0) String(b, 0, n) else "(Kosong)"
                            }
                        } catch (_: Exception) { "Gagal membaca." }
                    }
                }
                isLoadingPreview = false
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    file.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                HorizontalDivider(color = borderColor)

                when {
                    isLoadingPreview -> {
                        Box(modifier = Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                    sheetPreview != null -> {
                        val sp = sheetPreview!!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Sheet: ${sp.sheetName}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF2E7D32)
                            )
                            Text(
                                "${sp.rows.size} rows${if (sp.truncated) "+" else ""}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }

                        if (sp.rows.isEmpty()) {
                            Text(
                                "Tidak ada data sel yang dapat ditampilkan.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                Column(modifier = Modifier.padding(6.dp)) {
                                    sp.rows.forEachIndexed { rIdx, rowCells ->
                                        val isHeader = rIdx == 0
                                        Row(
                                            modifier = Modifier
                                                .background(
                                                    if (isHeader) Color(0xFF2E7D32).copy(alpha = 0.14f)
                                                    else Color.Transparent
                                                )
                                                .padding(vertical = 3.dp)
                                        ) {
                                            rowCells.forEach { cellText ->
                                                Box(
                                                    modifier = Modifier
                                                        .width(86.dp)
                                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = cellText,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (rIdx < sp.rows.lastIndex) {
                                            HorizontalDivider(color = borderColor.copy(alpha = 0.45f))
                                        }
                                    }
                                }
                            }
                        }

                        TextButton(
                            onClick = { openFile(context, file) },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Buka penuh di aplikasi spreadsheet", fontSize = 11.sp)
                        }
                    }
                    previewBitmap != null -> {
                        Image(
                            previewBitmap!!.asImageBitmap(),
                            file.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                    textPreview != null -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                textPreview!!,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        TextButton(onClick = { onEditText(file) }) {
                            Text("Edit di Built-in Editor", fontSize = 12.sp)
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FileIconOrThumb(file, 56)
                        }
                        if (isLegacyOfficeOrSheet) {
                            Text(
                                "Pratinjau isi langsung tersedia untuk .xlsx dan .csv.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            TextButton(
                                onClick = { openFile(context, file) },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Buka dengan aplikasi terkait", fontSize = 11.sp)
                            }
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

fun getFileIconAndTint(file: File): Pair<ImageVector, Color> {
    if (file.isDirectory) return Icons.Rounded.Folder to Color(0xFFFFCA28)
    return when (file.extension.lowercase()) {
        "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz" -> Icons.Rounded.FolderZip to Color(0xFF7B1FA2)
        "pdf" -> Icons.Rounded.PictureAsPdf to Color(0xFFD32F2F)
        "doc", "docx", "rtf", "odt" -> Icons.Rounded.Article to Color(0xFF1976D2)
        "xls", "xlsx", "csv", "ods" -> Icons.Rounded.TableChart to Color(0xFF2E7D32)
        "ppt", "pptx", "odp" -> Icons.Rounded.Slideshow to Color(0xFFE65100)
        "txt", "md", "log", "ini", "cfg", "conf" -> Icons.Rounded.TextSnippet to Color(0xFF546E7A)
        "html", "htm", "css", "js", "ts", "jsx", "tsx", "kt", "java", "json", "xml", "gradle", "py", "php", "c", "cpp", "h", "sh", "yaml", "yml" -> Icons.Rounded.Code to Color(0xFF00897B)
        "apk", "xapk", "apks" -> Icons.Rounded.Android to Color(0xFF3DDC84)
        "ttf", "otf", "woff", "woff2" -> Icons.Rounded.FontDownload to Color(0xFF3949AB)
        "db", "sql", "sqlite", "sqlite3" -> Icons.Rounded.Storage to Color(0xFF6D4C41)
        "epub", "mobi", "azw3" -> Icons.Rounded.MenuBook to Color(0xFF5E35B1)
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic" -> Icons.Rounded.Image to Color(0xFF0288D1)
        "mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "3gp" -> Icons.Rounded.VideoFile to Color(0xFFE53935)
        "mp3", "wav", "m4a", "flac", "ogg", "aac", "wma" -> Icons.Rounded.AudioFile to Color(0xFFF57C00)
        else -> Icons.Rounded.InsertDriveFile to Color(0xFF78909C)
    }
}

@Composable
fun FileIconOrThumb(file: File, sizeDp: Int) {
    var thumb by remember(file) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file) {
        when {
            isImageFile(file) -> thumb = loadThumbnail(file, sizeDp.coerceAtLeast(128) * 2)
            isVideoFile(file) -> thumb = loadVideoThumbnail(file)
        }
    }
    if (thumb != null) {
        Image(
            thumb!!.asImageBitmap(),
            null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(4.dp))
        )
    } else {
        val (icon, tint) = getFileIconAndTint(file)
        Icon(icon, null, tint = tint, modifier = Modifier.size(sizeDp.dp))
    }
}

@Composable
fun TrashItemRow(entry: TrashEntry, cardBg: Color, borderColor: Color, onRestore: () -> Unit, onDeleteForever: () -> Unit) {
    val file = File(entry.trashFilePath)
    Surface(color = cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile, null, tint = if (entry.isDirectory) Color(0xFFFFCA28) else Color(0xFF0067C0), modifier = Modifier.size(26.dp)); Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) { Text(entry.originalName, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text((if (entry.isDirectory) "Folder" else formatSize(file.length())) + " • Asal: " + (File(entry.originalPath).parentFile?.name ?: "Internal"), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)) }
            IconButton(onClick = onRestore) { Icon(Icons.Rounded.Restore, "Restore", tint = Color(0xFF2E7D32)) }
            IconButton(onClick = onDeleteForever) { Icon(Icons.Rounded.DeleteForever, "Delete Forever", tint = Color(0xFFE53935)) }
        }
    }
}

@Composable
fun SidebarRow(label: String, icon: ImageVector, iconTint: Color, isSelected: Boolean, isDropHovered: Boolean, showPin: Boolean, selectedBg: Color, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (isDropHovered) Color(0xFF0067C0).copy(alpha = 0.25f) else if (isSelected) selectedBg else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp)); Spacer(modifier = Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = if (isSelected || isDropHovered) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (showPin) Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), modifier = Modifier.size(13.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickAccessCard(item: PinnedItem, isSelected: Boolean, cardBg: Color, borderColor: Color, modifier: Modifier = Modifier, onSelect: () -> Unit, onOpen: () -> Unit, onUnpin: (() -> Unit)? = null) {
    var pointerType by remember { mutableStateOf(PointerType.Touch) }
    var menuExpanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(color = cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor), modifier = Modifier.fillMaxWidth().height(90.dp).adaptiveItemPointer { pointerType = it }.pointerInput(onUnpin) { if (onUnpin != null) awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); if (ev.type == PointerEventType.Press && ev.buttons.isSecondaryPressed) { ev.changes.forEach { it.consume() }; menuExpanded = true } } } }.combinedClickable(onClick = { if (pointerType == PointerType.Mouse) onSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { if (onUnpin != null) menuExpanded = true })) {
            Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), modifier = Modifier.size(14.dp).align(Alignment.TopEnd))
                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { Icon(item.icon, null, tint = item.iconTint, modifier = Modifier.size(30.dp)); Spacer(modifier = Modifier.height(6.dp)); Text(item.label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        if (onUnpin != null) DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) { DropdownMenuItem(text = { Text("Open") }, onClick = { menuExpanded = false; onOpen() }); DropdownMenuItem(text = { Text("Unpin from Quick access") }, onClick = { menuExpanded = false; onUnpin() }) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemDetailsRow(file: File, label: String, compactView: Boolean, isSelected: Boolean, isSelectionMode: Boolean, isDropHovered: Boolean, isPinned: Boolean, isFavorite: Boolean, selectedBg: Color, onBoundsChanged: (Rect) -> Unit, onSelect: () -> Unit, onToggleSelect: () -> Unit, onOpen: () -> Unit, onEditText: () -> Unit, onToggleFavorite: () -> Unit, onContextTrigger: () -> Unit, onTogglePin: () -> Unit, onExtract: () -> Unit, onCompress: () -> Unit, onProperties: () -> Unit, onRename: () -> Unit, onCopy: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var menuExpanded by remember { mutableStateOf(false) }; var pointerType by remember { mutableStateOf(PointerType.Touch) }
    val vPad = if (compactView) 3.dp else 6.dp
    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(if (isDropHovered) Color(0xFF0067C0).copy(alpha = 0.2f) else if (isSelected) selectedBg else Color.Transparent).onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }.adaptiveItemPointer { pointerType = it }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val event = awaitPointerEvent(); if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) { event.changes.forEach { it.consume() }; onContextTrigger(); menuExpanded = true } } } }.combinedClickable(onClick = { if (pointerType == PointerType.Mouse) onSelect() else if (isSelectionMode) onToggleSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { onContextTrigger(); menuExpanded = true })) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = vPad), verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(2.2f), verticalAlignment = Alignment.CenterVertically) {
                FileIconOrThumb(file, if (compactView) 16 else 18); Spacer(modifier = Modifier.width(8.dp)); Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isFavorite) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Rounded.Star, contentDescription = "Favorite", tint = Color(0xFFFFB300), modifier = Modifier.size(13.dp))
                }
            }
            Text(formatDate(file.lastModified()), fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.weight(1.3f))
            Text(getFileTypeLabel(file), fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.weight(0.9f))
            Text(if (file.isDirectory) "" else formatSize(file.length()), fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.weight(0.7f))
        }
        FileContextDropdown(menuExpanded, file, isPinned, isFavorite, { menuExpanded = false }, onOpen, onEditText, onToggleFavorite, onExtract, onCompress, onTogglePin, onProperties, onRename, onCopy, onMove, onDelete)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemRow(file: File, label: String, compactView: Boolean, isContentMode: Boolean, isSelected: Boolean, isSelectionMode: Boolean, isDropHovered: Boolean, isPinned: Boolean, isFavorite: Boolean, cardBg: Color, borderColor: Color, onBoundsChanged: (Rect) -> Unit, onSelect: () -> Unit, onToggleSelect: () -> Unit, onOpen: () -> Unit, onEditText: () -> Unit, onToggleFavorite: () -> Unit, onContextTrigger: () -> Unit, onTogglePin: () -> Unit, onExtract: () -> Unit, onCompress: () -> Unit, onProperties: () -> Unit, onRename: () -> Unit, onCopy: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var menuExpanded by remember { mutableStateOf(false) }; var pointerType by remember { mutableStateOf(PointerType.Touch) }
    val vPad = if (compactView) 4.dp else 8.dp
    val iconSz = if (isContentMode) 34 else if (compactView) 22 else 28
    Surface(color = if (isDropHovered) Color(0xFF0067C0).copy(alpha = 0.16f) else cardBg, shape = RoundedCornerShape(6.dp), border = BorderStroke(if (isSelected || isDropHovered) 1.5.dp else 1.dp, borderColor), modifier = Modifier.fillMaxWidth().onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }.adaptiveItemPointer { pointerType = it }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val event = awaitPointerEvent(); if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) { event.changes.forEach { it.consume() }; onContextTrigger(); menuExpanded = true } } } }.combinedClickable(onClick = { if (pointerType == PointerType.Mouse) onSelect() else if (isSelectionMode) onToggleSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { onContextTrigger(); menuExpanded = true })) {
        Row(modifier = Modifier.padding(start = 12.dp, top = vPad, bottom = vPad, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FileIconOrThumb(file, iconSz); Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (isFavorite) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Rounded.Star, contentDescription = "Favorite", tint = Color(0xFFFFB300), modifier = Modifier.size(14.dp))
                    }
                }
                val subText = if (isContentMode) {
                    "${getFileTypeLabel(file)}${if (!file.isDirectory) " • ${formatSize(file.length())}" else ""} • ${formatDate(file.lastModified())}"
                } else {
                    if (file.isDirectory) "Folder" else formatSize(file.length())
                }
                Text(subText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            }
            Box { IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Rounded.MoreVert, "Options") }; FileContextDropdown(menuExpanded, file, isPinned, isFavorite, { menuExpanded = false }, onOpen, onEditText, onToggleFavorite, onExtract, onCompress, onTogglePin, onProperties, onRename, onCopy, onMove, onDelete) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemGrid(file: File, label: String, iconSizeDp: Int, isTile: Boolean, isSelected: Boolean, isSelectionMode: Boolean, isDropHovered: Boolean, isPinned: Boolean, isFavorite: Boolean, cardBg: Color, borderColor: Color, onBoundsChanged: (Rect) -> Unit, onSelect: () -> Unit, onToggleSelect: () -> Unit, onOpen: () -> Unit, onEditText: () -> Unit, onToggleFavorite: () -> Unit, onContextTrigger: () -> Unit, onTogglePin: () -> Unit, onExtract: () -> Unit, onCompress: () -> Unit, onProperties: () -> Unit, onRename: () -> Unit, onCopy: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var menuExpanded by remember { mutableStateOf(false) }; var pointerType by remember { mutableStateOf(PointerType.Touch) }
    Surface(color = if (isDropHovered) Color(0xFF0067C0).copy(alpha = 0.16f) else cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(if (isSelected || isDropHovered) 1.5.dp else 1.dp, borderColor), modifier = Modifier.onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }.adaptiveItemPointer { pointerType = it }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val event = awaitPointerEvent(); if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) { event.changes.forEach { it.consume() }; onContextTrigger(); menuExpanded = true } } } }.combinedClickable(onClick = { if (pointerType == PointerType.Mouse) onSelect() else if (isSelectionMode) onToggleSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { onContextTrigger(); menuExpanded = true })) {
        if (isTile) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FileIconOrThumb(file, iconSizeDp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (file.isDirectory) "Folder" else formatSize(file.length()), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(22.dp)) { Icon(Icons.Rounded.MoreVert, "Options", modifier = Modifier.size(16.dp)) }
                    FileContextDropdown(menuExpanded, file, isPinned, isFavorite, { menuExpanded = false }, onOpen, onEditText, onToggleFavorite, onExtract, onCompress, onTogglePin, onProperties, onRename, onCopy, onMove, onDelete)
                }
            }
        } else {
            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (isFavorite) {
                        Icon(Icons.Rounded.Star, contentDescription = "Favorite", tint = Color(0xFFFFB300), modifier = Modifier.size(15.dp).align(Alignment.TopStart))
                    }
                    Box(modifier = Modifier.align(Alignment.Center)) { FileIconOrThumb(file, iconSizeDp) }
                    Box(modifier = Modifier.align(Alignment.TopEnd)) { IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(22.dp)) { Icon(Icons.Rounded.MoreVert, "Options", modifier = Modifier.size(16.dp)) }; FileContextDropdown(menuExpanded, file, isPinned, isFavorite, { menuExpanded = false }, onOpen, onEditText, onToggleFavorite, onExtract, onCompress, onTogglePin, onProperties, onRename, onCopy, onMove, onDelete) }
                }
                Spacer(modifier = Modifier.height(6.dp)); Text(label, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun FileContextDropdown(expanded: Boolean, file: File, isPinned: Boolean, isFavorite: Boolean, onDismiss: () -> Unit, onOpen: () -> Unit, onEditText: () -> Unit, onToggleFavorite: () -> Unit, onExtract: () -> Unit, onCompress: () -> Unit, onTogglePin: () -> Unit, onProperties: () -> Unit, onRename: () -> Unit, onCopy: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("Open") }, onClick = { onDismiss(); onOpen() })
        DropdownMenuItem(text = { Text(if (isFavorite) "Remove from Favorites" else "Add to Favorites") }, onClick = { onDismiss(); onToggleFavorite() })
        if (isTextFile(file)) DropdownMenuItem(text = { Text("Edit Text") }, onClick = { onDismiss(); onEditText() })
        if (isArchiveFile(file)) DropdownMenuItem(text = { Text("Extract here") }, onClick = { onDismiss(); onExtract() })
        DropdownMenuItem(text = { Text("Compress to ZIP") }, onClick = { onDismiss(); onCompress() })
        if (file.isDirectory) DropdownMenuItem(text = { Text(if (isPinned) "Unpin from Quick access" else "Pin to Quick access") }, onClick = { onDismiss(); onTogglePin() })
        DropdownMenuItem(text = { Text("Rename") }, onClick = { onDismiss(); onRename() })
        DropdownMenuItem(text = { Text("Copy") }, onClick = { onDismiss(); onCopy() })
        DropdownMenuItem(text = { Text("Move") }, onClick = { onDismiss(); onMove() })
        DropdownMenuItem(text = { Text("Properties") }, onClick = { onDismiss(); onProperties() })
        DropdownMenuItem(text = { Text("Delete", color = Color(0xFFE53935)) }, onClick = { onDismiss(); onDelete() })
    }
}

data class StorageSummary(val usedRatio: Float, val freeText: String, val totalText: String)

fun getStorageSummary(dir: File): StorageSummary = try { val s = StatFs(dir.path); val t = s.totalBytes; val f = s.availableBytes; StorageSummary(if (t > 0) (t - f).toFloat() / t.toFloat() else 0f, formatSize(f), formatSize(t)) } catch (_: Exception) { StorageSummary(0f, "0 B", "0 B") }
fun formatSize(bytes: Long): String { if (bytes < 1024) return "$bytes B"; val kb = bytes / 1024.0; if (kb < 1024) return String.format("%.1f KB", kb); val mb = kb / 1024.0; if (mb < 1024) return String.format("%.1f MB", mb); return String.format("%.1f GB", mb / 1024.0) }
fun formatDuration(ms: Int): String { val s = (ms / 1000).coerceAtLeast(0); return String.format("%d:%02d", s / 60, s % 60) }
fun formatDate(millis: Long): String = try { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(millis)) } catch (_: Exception) { "-" }
fun getFileTypeLabel(file: File): String = if (file.isDirectory) "Folder" else if (file.extension.isNotEmpty()) "${file.extension.uppercase()} File" else "File"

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

suspend fun loadSpreadsheetPreview(
    file: File,
    maxRows: Int = 18,
    maxCols: Int = 6
): SpreadsheetPreviewData? = withContext(Dispatchers.IO) {
    try {
        if (!file.isFile || file.length() > 15L * 1024L * 1024L) return@withContext null
        val ext = file.extension.lowercase()
        if (ext == "csv") {
            val parsedRows = mutableListOf<List<String>>()
            var totalLines = 0
            file.bufferedReader().useLines { lines ->
                for (line in lines) {
                    totalLines++
                    if (parsedRows.size < maxRows) {
                        val cells = line.split(Regex(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)"))
                            .take(maxCols)
                            .map { it.trim().removeSurrounding("\"") }
                        parsedRows.add(cells)
                    }
                }
            }
            return@withContext SpreadsheetPreviewData(
                sheetName = "CSV",
                rows = parsedRows,
                truncated = totalLines > maxRows
            )
        }

        if (ext == "xlsx") {
            val sharedStrings = mutableListOf<String>()
            var sheetXmlBytes: ByteArray? = null
            var sheetLabel = "Sheet 1"

            ZipFile(file).use { zf ->
                zf.getEntry("xl/sharedStrings.xml")?.let { ssEntry ->
                    zf.getInputStream(ssEntry).use { inp ->
                        val parser = Xml.newPullParser()
                        parser.setInput(inp, null)
                        var eventType = parser.eventType
                        val currentString = StringBuilder()
                        while (eventType != XmlPullParser.END_DOCUMENT) {
                            when (eventType) {
                                XmlPullParser.START_TAG -> {
                                    if (parser.name == "si") currentString.clear()
                                    else if (parser.name == "t") currentString.append(parser.nextText())
                                }
                                XmlPullParser.END_TAG -> {
                                    if (parser.name == "si") sharedStrings.add(currentString.toString())
                                }
                            }
                            eventType = parser.next()
                        }
                    }
                }

                zf.getEntry("xl/workbook.xml")?.let { wbEntry ->
                    zf.getInputStream(wbEntry).use { inp ->
                        val parser = Xml.newPullParser()
                        parser.setInput(inp, null)
                        var eventType = parser.eventType
                        while (eventType != XmlPullParser.END_DOCUMENT) {
                            if (eventType == XmlPullParser.START_TAG && parser.name == "sheet") {
                                val nm = parser.getAttributeValue(null, "name")
                                if (!nm.isNullOrBlank()) {
                                    sheetLabel = nm
                                    break
                                }
                            }
                            eventType = parser.next()
                        }
                    }
                }

                val sheetEntry = zf.getEntry("xl/worksheets/sheet1.xml")
                if (sheetEntry != null) {
                    sheetXmlBytes = zf.getInputStream(sheetEntry).use { it.readBytes() }
                }
            }

            if (sheetXmlBytes == null) return@withContext null

            val rows = mutableListOf<List<String>>()
            var currentRow = mutableListOf<String>()
            var cellType: String? = null
            var cellValue: String? = null
            var inInlineStr = false
            var hitRowLimit = false

            val parser = Xml.newPullParser()
            parser.setInput(sheetXmlBytes!!.inputStream(), null)
            var eventType = parser.eventType

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "row" -> {
                                if (rows.size >= maxRows) {
                                    hitRowLimit = true
                                    break
                                }
                                currentRow = mutableListOf()
                            }
                            "c" -> {
                                cellType = parser.getAttributeValue(null, "t")
                                cellValue = null
                                inInlineStr = false
                            }
                            "is" -> inInlineStr = true
                            "v", "t" -> {
                                if (parser.name == "v" || inInlineStr) {
                                    cellValue = parser.nextText()
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "c" -> {
                                if (currentRow.size < maxCols) {
                                    val displayVal = when (cellType) {
                                        "s" -> {
                                            val idx = cellValue?.toIntOrNull()
                                            if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else (cellValue ?: "")
                                        }
                                        "inlineStr" -> cellValue ?: ""
                                        else -> cellValue ?: ""
                                    }
                                    currentRow.add(displayVal)
                                }
                                cellType = null
                                cellValue = null
                            }
                            "is" -> inInlineStr = false
                            "row" -> rows.add(currentRow)
                        }
                    }
                }
                eventType = parser.next()
            }

            return@withContext SpreadsheetPreviewData(
                sheetName = sheetLabel,
                rows = rows,
                truncated = hitRowLimit
            )
        }

        null
    } catch (_: Exception) {
        null
    }
}

suspend fun downloadFromUrl(urlStr: String, dest: File): Boolean = withContext(Dispatchers.IO) {
    try {
        val conn = URL(urlStr).openConnection() as? HttpURLConnection
        if (conn != null) { conn.connectTimeout = 10000; conn.readTimeout = 15000; conn.inputStream.use { inp -> FileOutputStream(dest).use { out -> inp.copyTo(out) } } }
        else URL(urlStr).openStream().use { inp -> FileOutputStream(dest).use { out -> inp.copyTo(out) } }
        true
    } catch (_: Exception) { false }
}

suspend fun analyzeStorage(rootDir: File, recycleBinDir: File): StorageAnalysisResult = withContext(Dispatchers.IO) {
    var vid = 0L; var img = 0L; var aud = 0L; var doc = 0L; var apk = 0L; var arc = 0L; var other = 0L
    val large = mutableListOf<File>()
    try {
        rootDir.walkTopDown().onEnter { d -> d.absolutePath != recycleBinDir.absolutePath && !d.name.startsWith(".") }.forEach { f ->
            if (f.isFile) {
                val len = f.length(); if (len >= 50L * 1024L * 1024L) large.add(f)
                when { isVideoFile(f) -> vid += len; isImageFile(f) -> img += len; isAudioFile(f) -> aud += len; isArchiveFile(f) -> arc += len; f.extension.equals("apk", true) -> apk += len; isTextFile(f) || f.extension.lowercase() in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx") -> doc += len; else -> other += len }
            }
        }
    } catch (_: Exception) {}
    StorageAnalysisResult(listOf("Video" to vid, "Gambar" to img, "Audio" to aud, "Dokumen" to doc, "APK" to apk, "Arsip" to arc, "Lainnya" to other).sortedByDescending { it.second }, large.sortedByDescending { it.length() }.take(20))
}

suspend fun findDuplicateFiles(rootDir: File, recycleBinDir: File): List<DuplicateGroup> = withContext(Dispatchers.IO) {
    val bySize = mutableMapOf<Long, MutableList<File>>()
    try {
        rootDir.walkTopDown().onEnter { d -> d.absolutePath != recycleBinDir.absolutePath && !d.name.startsWith(".") }.forEach { f ->
            if (f.isFile && f.length() in 1024L..(100L * 1024L * 1024L)) bySize.getOrPut(f.length()) { mutableListOf() }.add(f)
        }
    } catch (_: Exception) {}
    val result = mutableListOf<DuplicateGroup>()
    bySize.filter { it.value.size > 1 }.forEach { (size, list) ->
        val byHash = mutableMapOf<String, MutableList<File>>()
        list.forEach { f -> val h = computeChecksum(f, "MD5"); if (h != "Gagal menghitung") byHash.getOrPut(h) { mutableListOf() }.add(f) }
        byHash.filter { it.value.size > 1 }.forEach { (h, dups) -> result.add(DuplicateGroup(h, size, dups)) }
    }
    result.sortedByDescending { it.size * it.files.size }.take(30)
}

fun readApkDetails(context: Context, apkFile: File): ApkDetails? = try {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0)) else @Suppress("DEPRECATION") pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
    if (info == null) null else ApkDetails(info.packageName ?: "-", info.versionName ?: "-", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong())
} catch (_: Exception) { null }

fun installApk(context: Context, apkFile: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, "application/vnd.android.package-archive"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK) })
    } catch (_: Exception) { Toast.makeText(context, "Gagal membuka installer APK", Toast.LENGTH_SHORT).show() }
}

suspend fun loadThumbnail(file: File, targetSize: Int): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1; while (opts.outWidth / sample > targetSize * 2 || opts.outHeight / sample > targetSize * 2) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: Exception) { null }
}

suspend fun loadVideoThumbnail(file: File): Bitmap? = withContext(Dispatchers.IO) {
    val r = MediaMetadataRetriever()
    try { r.setDataSource(file.absolutePath); r.getFrameAtTime(1000000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } catch (_: Exception) { null } finally { try { r.release() } catch (_: Exception) {} }
}

suspend fun computeChecksum(file: File, algorithm: String): String = withContext(Dispatchers.IO) {
    try { val d = MessageDigest.getInstance(algorithm); FileInputStream(file).use { f -> val b = ByteArray(8192); var r: Int; while (f.read(b).also { r = it } != -1) d.update(b, 0, r) }; d.digest().joinToString("") { "%02x".format(it) } } catch (_: Exception) { "Gagal menghitung" }
}

suspend fun calculateFileStats(target: File): FileStats = withContext(Dispatchers.IO) {
    if (!target.isDirectory) return@withContext FileStats(target.length(), 1, 0)
    var size = 0L; var files = 0; var folders = 0
    try { target.walkTopDown().forEach { f -> if (f.absolutePath != target.absolutePath) { if (f.isDirectory) folders++ else { files++; size += f.length() } } } } catch (_: Exception) {}
    FileStats(size, files, folders)
}

suspend fun listArchiveEntries(archiveFile: File, password: String? = null): Pair<List<ArchiveEntryItem>, Boolean> = withContext(Dispatchers.IO) {
    val result = mutableListOf<ArchiveEntryItem>(); val ext = archiveFile.extension.lowercase(); val nameLower = archiveFile.name.lowercase()
    try {
        when {
            ext == "zip" -> {
                ZipFile(archiveFile).use { zf ->
                    val entries = zf.entries()
                    while (entries.hasMoreElements()) {
                        val e = entries.nextElement()
                        result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L)))
                    }
                }
            }
            ext == "7z" -> { val b = SevenZFile.builder().setFile(archiveFile); if (!password.isNullOrEmpty()) b.setPassword(password.toCharArray()); b.get().use { sz -> var e = sz.nextEntry; while (e != null) { result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L))); e = sz.nextEntry } } }
            ext == "rar" -> Archive(archiveFile).use { a -> var h = a.nextFileHeader(); while (h != null) { result.add(ArchiveEntryItem(h.fileName.replace("\\", "/"), h.isDirectory, h.fullUnpackSize.coerceAtLeast(0L))); h = a.nextFileHeader() } }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g -> TarArchiveInputStream(g).use { t -> var e = t.nextEntry; while (e != null) { result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L))); e = t.nextEntry } } }
            ext == "tar" -> TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { t -> var e = t.nextEntry; while (e != null) { result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L))); e = t.nextEntry } }
            ext == "gz" -> result.add(ArchiveEntryItem(archiveFile.nameWithoutExtension.ifEmpty { "extracted" }, false, archiveFile.length()))
        }
    } catch (e: Exception) {
        val msg = e.message?.lowercase() ?: ""
        return@withContext emptyList<ArchiveEntryItem>() to (msg.contains("password") || msg.contains("encrypted") || ext == "7z" || ext == "zip")
    }
    result.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) to false
}

suspend fun extractSingleEntry(archiveFile: File, targetEntryName: String, destDir: File, password: String? = null): Boolean = withContext(Dispatchers.IO) {
    try {
        if (!destDir.exists()) destDir.mkdirs()
        val ext = archiveFile.extension.lowercase(); val nameLower = archiveFile.name.lowercase()
        val outFile = File(destDir, File(targetEntryName.trimEnd('/')).name)
        when {
            ext == "zip" -> { ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { z -> var e = z.nextEntry; while (e != null) { if (e.name == targetEntryName && !e.isDirectory) { FileOutputStream(outFile).use { z.copyTo(it) }; return@withContext true }; z.closeEntry(); e = z.nextEntry } }; false }
            ext == "7z" -> { val b = SevenZFile.builder().setFile(archiveFile); if (!password.isNullOrEmpty()) b.setPassword(password.toCharArray()); b.get().use { sz -> var e = sz.nextEntry; val buf = ByteArray(8192); while (e != null) { if (e.name == targetEntryName && !e.isDirectory) { FileOutputStream(outFile).use { f -> var r: Int; while (sz.read(buf).also { r = it } != -1) f.write(buf, 0, r) }; return@withContext true }; e = sz.nextEntry } }; false }
            ext == "rar" -> { Archive(archiveFile).use { a -> var h = a.nextFileHeader(); while (h != null) { if (h.fileName.replace("\\", "/") == targetEntryName && !h.isDirectory) { FileOutputStream(outFile).use { a.extractFile(h, it) }; return@withContext true }; h = a.nextFileHeader() } }; false }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> { GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g -> TarArchiveInputStream(g).use { t -> var e = t.nextEntry; while (e != null) { if (e.name == targetEntryName && !e.isDirectory) { FileOutputStream(outFile).use { t.copyTo(it) }; return@withContext true }; e = t.nextEntry } } }; false }
            ext == "tar" -> { TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { t -> var e = t.nextEntry; while (e != null) { if (e.name == targetEntryName && !e.isDirectory) { FileOutputStream(outFile).use { t.copyTo(it) }; return@withContext true }; e = t.nextEntry } }; false }
            ext == "gz" -> { GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g -> FileOutputStream(outFile).use { g.copyTo(it) } }; true }
            else -> false
        }
    } catch (_: Exception) { false }
}

suspend fun extractArchive(archiveFile: File, destDir: File, password: String? = null): Boolean = withContext(Dispatchers.IO) {
    try {
        if (!destDir.exists()) destDir.mkdirs()
        val ext = archiveFile.extension.lowercase(); val nameLower = archiveFile.name.lowercase()
        when {
            ext == "zip" -> {
                if (!password.isNullOrEmpty()) {
                    try {
                        val cls = Class.forName("net.lingala.zip4j.ZipFile")
                        val ctor = cls.getConstructor(File::class.java, CharArray::class.java)
                        val zf = ctor.newInstance(archiveFile, password.toCharArray())
                        cls.getMethod("extractAll", String::class.java).invoke(zf, destDir.absolutePath)
                        return@withContext true
                    } catch (_: Exception) { }
                }
                ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { z -> var e = z.nextEntry; while (e != null) { val out = File(destDir, e.name); if (!out.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException(); if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { z.copyTo(it) } }; z.closeEntry(); e = z.nextEntry } }; true
            }
            ext == "7z" -> { val b = SevenZFile.builder().setFile(archiveFile); if (!password.isNullOrEmpty()) b.setPassword(password.toCharArray()); b.get().use { sz -> var e = sz.nextEntry; val buf = ByteArray(8192); while (e != null) { val out = File(destDir, e.name); if (!out.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException(); if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { f -> var r: Int; while (sz.read(buf).also { r = it } != -1) f.write(buf, 0, r) } }; e = sz.nextEntry } }; true }
            ext == "rar" -> { Archive(archiveFile).use { a -> var h = a.nextFileHeader(); while (h != null) { val out = File(destDir, h.fileName.replace("\\", "/")); if (!out.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException(); if (h.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { a.extractFile(h, it) } }; h = a.nextFileHeader() } }; true }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> { GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g -> TarArchiveInputStream(g).use { t -> var e = t.nextEntry; while (e != null) { val out = File(destDir, e.name); if (!out.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException(); if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { t.copyTo(it) } }; e = t.nextEntry } } }; true }
            ext == "tar" -> { TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { t -> var e = t.nextEntry; while (e != null) { val out = File(destDir, e.name); if (!out.canonicalPath.startsWith(destDir.canonicalPath)) throw SecurityException(); if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { t.copyTo(it) } }; e = t.nextEntry } }; true }
            ext == "gz" -> { GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g -> FileOutputStream(File(destDir, archiveFile.nameWithoutExtension.ifEmpty { "extracted" })).use { g.copyTo(it) } }; true }
            else -> false
        }
    } catch (_: Exception) { false }
}

suspend fun compressToZip(files: List<File>, outputZip: File, onProgress: (Float, String) -> Unit = { _, _ -> }): Boolean = withContext(Dispatchers.IO) {
    try {
        val total = files.size.coerceAtLeast(1)
        ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
            fun addFile(file: File, baseName: String) {
                if (file.isDirectory) {
                    val children = file.listFiles() ?: emptyArray()
                    if (children.isEmpty()) { zos.putNextEntry(ZipEntry("$baseName/")); zos.closeEntry() }
                    else children.forEach { addFile(it, "$baseName/${it.name}") }
                } else {
                    zos.putNextEntry(ZipEntry(baseName)); FileInputStream(file).use { it.copyTo(zos) }; zos.closeEntry()
                }
            }
            files.forEachIndexed { idx, f -> onProgress(idx.toFloat() / total.toFloat(), f.name); addFile(f, f.name) }
        }
        onProgress(1f, outputZip.name); true
    } catch (_: Exception) { false }
}

fun resolveMimeType(file: File): String {
    return when (file.extension.lowercase()) {
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "xls" -> "application/vnd.ms-excel"
        "csv" -> "text/csv"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "doc" -> "application/msword"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pdf" -> "application/pdf"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
    }
}

fun openFile(context: Context, file: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val mime = resolveMimeType(file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Open with")
        context.startActivity(chooser)
    } catch (_: Exception) {
        Toast.makeText(context, "Tidak ada aplikasi untuk membuka file ini", Toast.LENGTH_SHORT).show()
    }
}

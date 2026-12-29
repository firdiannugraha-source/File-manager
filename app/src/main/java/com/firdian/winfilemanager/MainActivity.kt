package com.firdian.winfilemanager

import android.Manifest
import androidx.lifecycle.lifecycleScope
import androidx.core.graphics.drawable.IconCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.compose.ui.platform.LocalView
import android.view.View
import android.view.DragEvent
import com.caverock.androidsvg.SVG
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer
import android.database.sqlite.SQLiteDatabase
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import android.content.ClipboardManager
import android.content.ClipData
import android.app.WallpaperManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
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
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.core.content.FileProvider
import com.firdian.winfilemanager.ui.theme.WinFileManagerTheme
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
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
import javax.xml.parsers.DocumentBuilderFactory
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
    val isThisDevice: Boolean = false,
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
private const val KEY_GROUP_BY = "pref_group_by"
private const val KEY_FOLDERS_MODE = "pref_folders_mode"
private const val KEY_FILE_TAGS = "pref_file_tags"
private const val KEY_DARK_MODE = "pref_dark_mode"
private const val KEY_HOME_QUICK_EXPANDED = "home_quick_access_expanded"
private const val KEY_HOME_FAV_EXPANDED = "home_favorites_expanded"
private const val KEY_HOME_RECENT_EXPANDED = "home_recent_expanded"

private const val MAX_EDITABLE_BYTES = 2L * 1024L * 1024L

/** Nama file/folder yang aman dipakai: tidak kosong, bukan "." / "..", tanpa "/". */
fun isValidFileName(name: String): Boolean =
    name.isNotBlank() && name != "." && name != ".." && !name.contains('/') && !name.contains('\u0000')

/** Nama bebas bentrok: "nama.ext" -> "nama (2).ext" bila sudah ada. */
fun uniqueFile(dir: File, base: String, ext: String, suffix: String = ""): File {
    var candidate = File(dir, "$base$suffix$ext")
    var n = 2
    while (candidate.exists()) {
        candidate = File(dir, "$base$suffix ($n)$ext")
        n++
    }
    return candidate
}

/** true jika [child] sama dengan / berada di dalam [parent] (dibandingkan per segmen path). */
fun isUnderDir(child: File, parent: File): Boolean {
    val c = child.absolutePath.trimEnd('/')
    val p = parent.absolutePath.trimEnd('/')
    return c == p || c.startsWith("$p/")
}

/** Versi canonical (anti path-traversal / symlink) untuk validasi ekstraksi arsip. */
fun isPathInside(child: File, parent: File): Boolean {
    val c = child.canonicalPath
    val p = parent.canonicalPath
    return c == p || c.startsWith(p + File.separator)
}

fun archiveBaseName(archive: File): String {
    val n = archive.name
    return if (n.lowercase().endsWith(".tar.gz")) n.dropLast(7) else archive.nameWithoutExtension.ifEmpty { n }
}

fun extractDestFor(parent: File, archive: File): File = uniqueFile(parent, archiveBaseName(archive), "")

/** Urut alami: file2 < file10. */
fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            var ei = i
            while (ei < a.length && a[ei].isDigit()) ei++
            var ej = j
            while (ej < b.length && b[ej].isDigit()) ej++
            val na = a.substring(i, ei).trimStart('0')
            val nb = b.substring(j, ej).trimStart('0')
            if (na.length != nb.length) return na.length - nb.length
            val c = na.compareTo(nb)
            if (c != 0) return c
            i = ei
            j = ej
        } else {
            if (ca != cb) return ca.compareTo(cb)
            i++
            j++
        }
    }
    return (a.length - i) - (b.length - j)
}

enum class GroupBy(val label: String) {
    NONE("Tanpa grup"), NAME("Nama"), TYPE("Jenis"), DATE("Tanggal diubah"), SIZE("Ukuran")
}

enum class FoldersMode(val label: String) {
    FIRST("Folder di atas"), LAST("File di atas"), MIXED("Campur folder & file")
}

data class GroupHeader(val title: String, val count: Int)

data class TagDef(val id: Int, val name: String, val color: Color)

val FILE_TAGS = listOf(
    TagDef(1, "Merah", Color(0xFFE53935)),
    TagDef(2, "Oranye", Color(0xFFFB8C00)),
    TagDef(3, "Kuning", Color(0xFFFDD835)),
    TagDef(4, "Hijau", Color(0xFF43A047)),
    TagDef(5, "Biru", Color(0xFF1E88E5)),
    TagDef(6, "Ungu", Color(0xFF8E24AA))
)

class PaletteCmd(val label: String, val hint: String = "", val enabled: Boolean = true, val action: () -> Unit)

/** Aksi tambahan untuk menu konteks item, disediakan oleh TabletFilesApp. */
val LocalFileActions = compositionLocalOf<(File) -> List<Pair<String, () -> Unit>>> { { emptyList() } }
val LocalFileTags = compositionLocalOf<Map<String, Int>> { emptyMap() }
val LocalFolderSizes = compositionLocalOf<Map<String, Long>> { emptyMap() }

fun loadFileTags(context: Context): Map<String, Int> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_FILE_TAGS, "") ?: ""
    if (raw.isBlank()) return emptyMap()
    return try {
        val o = JSONObject(raw)
        val out = HashMap<String, Int>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = o.optInt(k, 0)
            if (v > 0 && File(k).exists()) out[k] = v
        }
        out
    } catch (_: Exception) { emptyMap() }
}

fun saveFileTags(context: Context, tags: Map<String, Int>) {
    val o = JSONObject()
    for ((k, v) in tags) o.put(k, v)
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_FILE_TAGS, o.toString()).apply()
}

private class GKey(val order: Int, val label: String)

private class DateBounds(val today: Long, val yesterday: Long, val week: Long, val lastWeek: Long, val month: Long, val lastMonth: Long, val year: Long)

private fun computeDateBounds(): DateBounds {
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0)
    cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
    val today = cal.timeInMillis
    val day = 86_400_000L
    cal.set(java.util.Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
    val week = cal.timeInMillis
    cal.timeInMillis = today; cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
    val month = cal.timeInMillis
    cal.add(java.util.Calendar.MONTH, -1)
    val lastMonth = cal.timeInMillis
    cal.timeInMillis = today; cal.set(java.util.Calendar.DAY_OF_YEAR, 1)
    val year = cal.timeInMillis
    return DateBounds(today, today - day, week, week - 7 * day, month, lastMonth, year)
}

private fun dateGroupKey(ms: Long, b: DateBounds): GKey = when {
    ms >= b.today -> GKey(0, "Hari ini")
    ms >= b.yesterday -> GKey(1, "Kemarin")
    ms >= b.week -> GKey(2, "Awal minggu ini")
    ms >= b.lastWeek -> GKey(3, "Minggu lalu")
    ms >= b.month -> GKey(4, "Awal bulan ini")
    ms >= b.lastMonth -> GKey(5, "Bulan lalu")
    ms >= b.year -> GKey(6, "Awal tahun ini")
    else -> GKey(7, "Sudah lama")
}

private fun sizeGroupKey(len: Long): GKey = when {
    len == 0L -> GKey(1, "Kosong (0 B)")
    len <= 16L * 1024L -> GKey(2, "Sangat kecil (0–16 KB)")
    len <= 1024L * 1024L -> GKey(3, "Kecil (16 KB–1 MB)")
    len <= 128L * 1024L * 1024L -> GKey(4, "Sedang (1–128 MB)")
    len <= 1024L * 1024L * 1024L -> GKey(5, "Besar (128 MB–1 GB)")
    len <= 4096L * 1024L * 1024L -> GKey(6, "Sangat besar (1–4 GB)")
    else -> GKey(7, "Raksasa (>4 GB)")
}

private fun groupKeyOf(f: File, g: GroupBy, b: DateBounds): GKey = when (g) {
    GroupBy.NONE -> GKey(0, "")
    GroupBy.NAME -> {
        val c = f.name.firstOrNull()?.uppercaseChar()
        if (c != null && c.isLetter()) GKey(1, c.toString()) else GKey(0, "#")
    }
    GroupBy.TYPE -> if (f.isDirectory) GKey(0, "Folder") else GKey(1, getFileTypeLabel(f))
    GroupBy.DATE -> dateGroupKey(f.lastModified(), b)
    GroupBy.SIZE -> if (f.isDirectory) GKey(0, "Folder") else sizeGroupKey(f.length())
}

/** Urutkan ulang (stabil) menurut grup; urutan di dalam grup tetap mengikuti sort aktif. */
private fun groupFiles(base: List<File>, g: GroupBy): List<File> {
    val b = computeDateBounds()
    val keys = HashMap<File, GKey>()
    base.forEach { keys[it] = groupKeyOf(it, g, b) }
    return base.sortedWith(compareBy<File>({ keys[it]!!.order }, { keys[it]!!.label }))
}

/** Sisipkan header grup di antara file yang sudah dikelompokkan. */
private fun buildGroupRows(files: List<File>, g: GroupBy): List<Any> {
    if (g == GroupBy.NONE) return files
    val b = computeDateBounds()
    val labels = files.map { groupKeyOf(it, g, b).label }
    val counts = LinkedHashMap<String, Int>()
    labels.forEach { counts[it] = (counts[it] ?: 0) + 1 }
    val out = ArrayList<Any>()
    var last: String? = null
    files.forEachIndexed { i, f ->
        val l = labels[i]
        if (l != last) { out.add(GroupHeader(l, counts[l] ?: 0)); last = l }
        out.add(f)
    }
    return out
}

@Composable
fun GroupHeaderRow(h: GroupHeader) {
    Row(modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(h.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0067C0))
        Spacer(modifier = Modifier.width(6.dp))
        Text("${h.count}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
    }
}

suspend fun compressToSevenZip(files: List<File>, outputFile: File, onProgress: (Float, String) -> Unit = { _, _ -> }): Boolean = withContext(Dispatchers.IO) {
    try {
        val total = files.size.coerceAtLeast(1)
        SevenZOutputFile(outputFile).use { sz ->
            fun addEntry(file: File, entryName: String) {
                ensureActive()
                if (file.absolutePath == outputFile.absolutePath) return
                val entry = sz.createArchiveEntry(file, entryName)
                sz.putArchiveEntry(entry)
                if (file.isFile) {
                    FileInputStream(file).use { input ->
                        val buf = ByteArray(8192)
                        var r: Int
                        while (input.read(buf).also { r = it } != -1) sz.write(buf, 0, r)
                    }
                }
                sz.closeArchiveEntry()
                if (file.isDirectory) file.listFiles()?.forEach { addEntry(it, "$entryName/${it.name}") }
            }
            files.forEachIndexed { idx, f ->
                ensureActive()
                onProgress(idx.toFloat() / total.toFloat(), f.name)
                addEntry(f, f.name)
            }
            sz.finish()
        }
        onProgress(1f, outputFile.name)
        true
    } catch (e: CancellationException) {
        outputFile.delete()
        throw e
    } catch (_: Exception) {
        outputFile.delete()
        false
    }
}

const val ACTION_OPEN_DIR = "com.firdian.winfilemanager.action.OPEN_DIR"
const val EXTRA_OPEN_DIR = "open_dir"
const val EXTRA_NEW_WINDOW = "new_window"
private const val KEY_KEY_BINDINGS = "pref_key_bindings"
private const val KEY_CONFIRM_DELETE = "pref_confirm_delete"
private const val KEY_DRAG_IN = "pref_drag_in"
private const val KEY_DYNAMIC_SHORTCUTS = "pref_dynamic_shortcuts"

/** Penanda drag yang berasal dari aplikasi ini sendiri (supaya tidak menyalin file ke dirinya sendiri). */
val DRAG_OUT_TOKEN = Any()

data class KeyBinding(val keyCode: Int, val ctrl: Boolean = false, val shift: Boolean = false, val alt: Boolean = false)

enum class ShortcutAction(val label: String, val default: KeyBinding) {
    COPY("Salin", KeyBinding(android.view.KeyEvent.KEYCODE_C, ctrl = true)),
    CUT("Potong", KeyBinding(android.view.KeyEvent.KEYCODE_X, ctrl = true)),
    PASTE("Tempel", KeyBinding(android.view.KeyEvent.KEYCODE_V, ctrl = true)),
    SELECT_ALL("Pilih semua", KeyBinding(android.view.KeyEvent.KEYCODE_A, ctrl = true)),
    DELETE("Hapus ke Recycle Bin", KeyBinding(android.view.KeyEvent.KEYCODE_FORWARD_DEL)),
    RENAME("Ganti nama", KeyBinding(android.view.KeyEvent.KEYCODE_F2)),
    PROPERTIES("Properti", KeyBinding(android.view.KeyEvent.KEYCODE_ENTER, alt = true)),
    REFRESH("Refresh", KeyBinding(android.view.KeyEvent.KEYCODE_F5)),
    UNDO("Undo", KeyBinding(android.view.KeyEvent.KEYCODE_Z, ctrl = true)),
    REDO("Redo", KeyBinding(android.view.KeyEvent.KEYCODE_Y, ctrl = true)),
    FIND("Cari", KeyBinding(android.view.KeyEvent.KEYCODE_F, ctrl = true)),
    GO_TO_PATH("Pergi ke path", KeyBinding(android.view.KeyEvent.KEYCODE_L, ctrl = true)),
    PALETTE("Palet perintah", KeyBinding(android.view.KeyEvent.KEYCODE_P, ctrl = true, shift = true)),
    COPY_PATH("Salin path", KeyBinding(android.view.KeyEvent.KEYCODE_C, ctrl = true, shift = true)),
    FOLDER_FROM_SELECTION("Folder baru dari item terpilih", KeyBinding(android.view.KeyEvent.KEYCODE_N, ctrl = true, shift = true)),
    SMART_EXTRACT("Ekstrak pintar", KeyBinding(android.view.KeyEvent.KEYCODE_E, ctrl = true, shift = true)),
    TOGGLE_PREVIEW("Panel pratinjau", KeyBinding(android.view.KeyEvent.KEYCODE_SPACE)),
    NEW_TAB("Tab baru", KeyBinding(android.view.KeyEvent.KEYCODE_T, ctrl = true)),
    CLOSE_TAB("Tutup tab", KeyBinding(android.view.KeyEvent.KEYCODE_W, ctrl = true)),
    REOPEN_TAB("Buka kembali tab ditutup", KeyBinding(android.view.KeyEvent.KEYCODE_T, ctrl = true, shift = true)),
    NEW_WINDOW("Jendela baru", KeyBinding(android.view.KeyEvent.KEYCODE_N, ctrl = true)),
    BACK("Kembali", KeyBinding(android.view.KeyEvent.KEYCODE_DPAD_LEFT, alt = true)),
    FORWARD("Maju", KeyBinding(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, alt = true)),
    UP("Naik satu folder", KeyBinding(android.view.KeyEvent.KEYCODE_DPAD_UP, alt = true)),
    SETTINGS("Pengaturan", KeyBinding(android.view.KeyEvent.KEYCODE_COMMA, ctrl = true))
}

fun defaultBindings(): Map<ShortcutAction, KeyBinding> = ShortcutAction.values().associateWith { it.default }

/** Format simpan: "AKSI=kode,ctrl,shift,alt;AKSI=..." (hanya yang berbeda dari bawaan). */
internal fun encodeBindings(map: Map<ShortcutAction, KeyBinding>): String =
    ShortcutAction.values().filter { map[it] != null && map[it] != it.default }.joinToString(";") { a ->
        val b = map[a]!!
        "${a.name}=${b.keyCode},${if (b.ctrl) 1 else 0},${if (b.shift) 1 else 0},${if (b.alt) 1 else 0}"
    }

internal fun parseBindings(raw: String): Map<ShortcutAction, KeyBinding> {
    val out = LinkedHashMap<ShortcutAction, KeyBinding>()
    ShortcutAction.values().forEach { out[it] = it.default }
    raw.split(';').forEach { part ->
        val kv = part.split('=')
        if (kv.size != 2) return@forEach
        val a = ShortcutAction.values().firstOrNull { it.name == kv[0].trim() } ?: return@forEach
        val n = kv[1].split(',')
        if (n.size != 4) return@forEach
        val code = n[0].trim().toIntOrNull() ?: return@forEach
        out[a] = KeyBinding(code, n[1].trim() == "1", n[2].trim() == "1", n[3].trim() == "1")
    }
    // Jika ada dua aksi dengan kombinasi sama (data rusak), aksi yang diubah dikembalikan ke bawaan.
    val seen = HashSet<KeyBinding>()
    ShortcutAction.values().forEach { a ->
        val b = out[a]!!
        if (!seen.add(b)) { out[a] = a.default; seen.add(a.default) }
    }
    return out
}

fun loadKeyBindings(context: Context): Map<ShortcutAction, KeyBinding> =
    parseBindings(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_KEY_BINDINGS, "") ?: "")

fun saveKeyBindings(context: Context, map: Map<ShortcutAction, KeyBinding>) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_KEY_BINDINGS, encodeBindings(map)).apply()
}

internal fun isModifierKeyCode(code: Int): Boolean = code in setOf(
    android.view.KeyEvent.KEYCODE_CTRL_LEFT, android.view.KeyEvent.KEYCODE_CTRL_RIGHT,
    android.view.KeyEvent.KEYCODE_SHIFT_LEFT, android.view.KeyEvent.KEYCODE_SHIFT_RIGHT,
    android.view.KeyEvent.KEYCODE_ALT_LEFT, android.view.KeyEvent.KEYCODE_ALT_RIGHT,
    android.view.KeyEvent.KEYCODE_META_LEFT, android.view.KeyEvent.KEYCODE_META_RIGHT,
    android.view.KeyEvent.KEYCODE_CAPS_LOCK, android.view.KeyEvent.KEYCODE_SCROLL_LOCK, android.view.KeyEvent.KEYCODE_NUM_LOCK
)

/** Kombinasi tanpa Ctrl/Alt hanya boleh untuk F1-F12, Delete, dan Spasi (supaya tidak mengganggu pengetikan). */
internal fun isAllowedBinding(b: KeyBinding): Boolean =
    b.ctrl || b.alt || b.keyCode in android.view.KeyEvent.KEYCODE_F1..android.view.KeyEvent.KEYCODE_F12 ||
        b.keyCode == android.view.KeyEvent.KEYCODE_FORWARD_DEL || b.keyCode == android.view.KeyEvent.KEYCODE_SPACE

internal fun prettyKeyName(raw: String): String {
    val n = raw.removePrefix("KEYCODE_")
    return when (n) {
        "DPAD_LEFT" -> "←"; "DPAD_RIGHT" -> "→"; "DPAD_UP" -> "↑"; "DPAD_DOWN" -> "↓"
        "FORWARD_DEL" -> "Delete"; "DEL" -> "Backspace"; "SPACE" -> "Space"; "ENTER" -> "Enter"
        "ESCAPE" -> "Esc"; "TAB" -> "Tab"; "COMMA" -> ","; "PERIOD" -> "."; "MINUS" -> "-"; "EQUALS" -> "="
        "SLASH" -> "/"; "PAGE_UP" -> "PgUp"; "PAGE_DOWN" -> "PgDn"; "MOVE_HOME" -> "Home"; "MOVE_END" -> "End"
        else -> if (n.all { it.isDigit() }) "Key $n" else n
    }
}

fun bindingLabel(b: KeyBinding): String {
    val parts = ArrayList<String>()
    if (b.ctrl) parts.add("Ctrl")
    if (b.alt) parts.add("Alt")
    if (b.shift) parts.add("Shift")
    parts.add(prettyKeyName(android.view.KeyEvent.keyCodeToString(b.keyCode)))
    return parts.joinToString("+")
}

internal fun sanitizeDroppedName(raw: String?): String {
    val cleaned = (raw ?: "").substringAfterLast('/').replace(Regex("[\\\\/:*?\"<>|\u0000]"), "_").trim()
    return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "berkas" else cleaned
}

private fun queryDisplayName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
} catch (_: Exception) { null }

/** Salin isi ClipData hasil drop dari aplikasi lain ke [dir]. Mengembalikan jumlah item yang berhasil. */
fun copyDroppedClip(context: Context, clip: ClipData, dir: File): Int {
    var count = 0
    for (i in 0 until clip.itemCount) {
        val item = clip.getItemAt(i)
        val uri = item.uri
        try {
            if (uri != null) {
                if (uri.scheme == "file") {
                    val src = File(uri.path ?: continue)
                    if (!src.isFile) continue
                    val dot = src.name.lastIndexOf('.')
                    val out = uniqueFile(dir, if (dot > 0) src.name.substring(0, dot) else src.name, if (dot > 0) src.name.substring(dot) else "")
                    src.copyTo(out, false)
                    count++
                    continue
                }
                if (context.contentResolver.getType(uri) == "vnd.android.document/directory") continue
                val clean = sanitizeDroppedName(queryDisplayName(context, uri) ?: uri.lastPathSegment)
                val dot = clean.lastIndexOf('.')
                val out = uniqueFile(dir, if (dot > 0) clean.substring(0, dot) else clean, if (dot > 0) clean.substring(dot) else "")
                val input = context.contentResolver.openInputStream(uri) ?: continue
                try {
                    input.use { ins -> FileOutputStream(out).use { ins.copyTo(it) } }
                    count++
                } catch (e: Exception) {
                    out.delete()
                    throw e
                }
            } else {
                val text = item.text?.toString()
                if (!text.isNullOrBlank()) {
                    uniqueFile(dir, "Teks seret", ".txt").writeText(text)
                    count++
                }
            }
        } catch (_: Exception) {}
    }
    return count
}

fun buildFolderShortcut(context: Context, dir: File, id: String, rank: Int = 0): ShortcutInfoCompat {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = ACTION_OPEN_DIR
        putExtra(EXTRA_OPEN_DIR, dir.absolutePath)
    }
    val label = dir.name.ifEmpty { "Penyimpanan" }
    return ShortcutInfoCompat.Builder(context, id)
        .setShortLabel(label.take(12))
        .setLongLabel(label)
        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_folder))
        .setIntent(intent)
        .setRank(rank)
        .build()
}

fun getRecycleBinDir(rootDir: File): File {
    val dir = File(rootDir, ".FinManagerRecycleBin")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

fun getAvailableDrives(context: Context, internalRoot: File): List<DriveItem> {
    val drives = mutableListOf(DriveItem("Internal Storage", internalRoot, true))
    val seen = mutableSetOf<String>()
    try { seen.add(internalRoot.canonicalPath) } catch (_: Exception) { seen.add(internalRoot.absolutePath) }

    fun tryAddDrive(dir: File?, labelHint: String? = null) {
        if (dir == null || !dir.exists()) return
        val key = try { dir.canonicalPath } catch (_: Exception) { dir.absolutePath }
        if (key in seen) return
        if (dir.canRead() || dir.listFiles() != null) {
            seen.add(key)
            val label = labelHint?.takeIf { it.isNotBlank() } ?: "USB / OTG ${drives.size}"
            drives.add(DriveItem(label, dir, false))
        }
    }

    // 1. StorageManager (paling akurat di Android 11–15 / Xiaomi HyperOS / Samsung OneUI untuk USB OTG & SD Card)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        try {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? android.os.storage.StorageManager
            sm?.storageVolumes?.forEach { vol ->
                if (!vol.isPrimary && vol.state == Environment.MEDIA_MOUNTED) {
                    val volDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        vol.directory
                    } else {
                        try {
                            val m = vol.javaClass.getMethod("getPathFile")
                            m.invoke(vol) as? File
                        } catch (_: Exception) {
                            vol.uuid?.let { File("/storage/$it") }
                        }
                    }
                    val desc = try { vol.getDescription(context) } catch (_: Exception) { null }
                    tryAddDrive(volDir, desc)
                }
            }
        } catch (_: Exception) {}
    }

    // 2. Fallback: scan langsung /storage/<UUID> (untuk OTG yang tidak melapor di getExternalFilesDirs)
    try {
        File("/storage").listFiles()?.forEach { child ->
            val n = child.name.lowercase()
            if (child.isDirectory && n !in setOf("emulated", "self", "knox-emulated", "enc_emulated", "sdcard0")) {
                tryAddDrive(child, "USB / OTG (${child.name})")
            }
        }
    } catch (_: Exception) {}

    // 3. Fallback: getExternalFilesDirs(null)
    try {
        val extDirs = context.getExternalFilesDirs(null)
        extDirs.drop(1).forEachIndexed { idx, appDir ->
            if (appDir != null) {
                val rootPath = appDir.absolutePath.substringBefore("/Android/data")
                tryAddDrive(File(rootPath), "External / OTG ${idx + 1}")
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
    private val incomingUriState = mutableStateOf<Uri?>(null)
    private val resumeTick = mutableStateOf(0)
    private val incomingDirState = mutableStateOf<String?>(null)
    private val dragInHoverState = mutableStateOf(false)
    private val safGrantedUriState = mutableStateOf<Uri?>(null)
    private val cloudOpenUrisState = mutableStateOf<List<Uri>>(emptyList())
    private val cloudSaveUriState = mutableStateOf<Uri?>(null)
    private val googleDriveAccountState = mutableStateOf<GoogleSignInAccount?>(null)
    private val googleDriveAuthTickState = mutableStateOf(0)
    private val backgroundLockTick = mutableStateOf(0)
    private var suppressNextAutoLock = false
    private var isSecondaryWindow = false

    private val safTreeLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> safGrantedUriState.value = uri }
        }
    }

    private val cloudOpenLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uris = mutableListOf<Uri>()
            val data = result.data
            val clip = data?.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i).uri?.let { uris.add(it) }
                }
            } else {
                data?.data?.let { uris.add(it) }
            }
            if (uris.isNotEmpty()) cloudOpenUrisState.value = uris
        }
    }

    private val cloudSaveLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> cloudSaveUriState.value = uri }
        }
    }

    private val googleDriveSignInLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            try {
                val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                val acc = task.result
                googleDriveAccountState.value = acc
                googleDriveAuthTickState.value++
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Login Google gagal: ${e.message ?: "Pastikan SHA-1 & OAuth Client Android sudah terdaftar di Google Cloud Console"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private val googleDriveConsentLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            googleDriveAuthTickState.value++
        }
    }

    // Diisi TabletFilesApp: folder tujuan untuk file yang dijatuhkan dari aplikasi lain (null = tidak ada folder terbuka).
    var dropTargetDirProvider: (() -> File?)? = null

    override fun onResume() {
        super.onResume()
        // Dipakai untuk me-refresh daftar file setelah user kembali dari layar izin/Settings.
        resumeTick.value++
    }

    override fun onStop() {
        super.onStop()
        if (suppressNextAutoLock) {
            suppressNextAutoLock = false
        } else {
            backgroundLockTick.value++
        }
    }

    // Handler shortcut keyboard yang dipasang oleh TabletFilesApp.
    // Dipanggil dari dispatchKeyEvent supaya shortcut tetap jalan walau fokus Compose hilang
    // (mis. setelah klik file / area kosong yang memanggil focusManager.clearFocus()).
    var shortcutHandler: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val handled = shortcutHandler?.invoke(androidx.compose.ui.input.key.KeyEvent(event)) == true
        return handled || super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // savedInstanceState == null: hanya saat peluncuran baru, bukan saat rotasi/recreate.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager() && savedInstanceState == null) {
                val settingsIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                try {
                    startActivity(settingsIntent)
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        } else {
            // Android 8-10: izin penyimpanan harus diminta saat runtime.
            val needed = arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (needed.isNotEmpty() && savedInstanceState == null) {
                registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resumeTick.value++ }
                    .launch(needed.toTypedArray())
            }
        }

        if (savedInstanceState == null && intent?.action == Intent.ACTION_VIEW) {
            incomingUriState.value = intent.data
        }

        isSecondaryWindow = intent?.getBooleanExtra(EXTRA_NEW_WINDOW, false) == true
        if (savedInstanceState == null && intent?.action == ACTION_OPEN_DIR) {
            incomingDirState.value = intent.getStringExtra(EXTRA_OPEN_DIR)
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDark = prefs.getBoolean(KEY_DARK_MODE, false)

        setContent {
            var isDarkMode by remember { mutableStateOf(savedDark) }
            val incomingUri by incomingUriState
            val resumeCount by resumeTick
            val incomingDir by incomingDirState
            val dragIn by dragInHoverState
            val safGranted by safGrantedUriState
            val cloudOpenUris by cloudOpenUrisState
            val cloudSaveUri by cloudSaveUriState
            val googleDriveAccount by googleDriveAccountState
            val googleDriveAuthTick by googleDriveAuthTickState
            val bgLockCount by backgroundLockTick
            LaunchedEffect(Unit) {
                googleDriveAccountState.value = GoogleSignIn.getLastSignedInAccount(this@MainActivity)
            }
            var appLanguage by remember { mutableStateOf(loadSavedAppLanguage(this@MainActivity)) }
            val currentStrings = remember(appLanguage) { resolveAppStrings(appLanguage) }
            WinFileManagerTheme(darkTheme = isDarkMode) {
                androidx.compose.runtime.CompositionLocalProvider(LocalAppStrings provides currentStrings) {
                TabletFilesApp(
                    appLanguage = appLanguage,
                    onAppLanguageChange = { lang ->
                        appLanguage = lang
                        saveAppLanguage(this@MainActivity, lang)
                    },
                    isDarkMode = isDarkMode,
                    onToggleTheme = {
                        isDarkMode = !isDarkMode
                        prefs.edit().putBoolean(KEY_DARK_MODE, isDarkMode).apply()
                    },
                    incomingUri = incomingUri,
                    resumeTick = resumeCount,
                    incomingDir = incomingDir,
                    isSecondaryWindow = isSecondaryWindow,
                    dragInHover = dragIn,
                    safGrantedUri = safGranted,
                    cloudOpenUris = cloudOpenUris,
                    cloudSaveUri = cloudSaveUri,
                    backgroundLockTick = bgLockCount,
                    onSafGrantHandled = { safGrantedUriState.value = null },
                    onCloudOpenHandled = { cloudOpenUrisState.value = emptyList() },
                    onCloudSaveHandled = { cloudSaveUriState.value = null },
                    onRequestSafTree = { intent ->
                        suppressNextAutoLock = true
                        try {
                            safTreeLauncher.launch(intent)
                        } catch (_: Exception) {
                            suppressNextAutoLock = false
                            Toast.makeText(this@MainActivity, tr("Tidak dapat membuka pemilih folder SAF"), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRequestCloudOpen = {
                        suppressNextAutoLock = true
                        try {
                            val pickerIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            }
                            cloudOpenLauncher.launch(pickerIntent)
                        } catch (_: Exception) {
                            suppressNextAutoLock = false
                            Toast.makeText(this@MainActivity, tr("Tidak dapat membuka pemilih file sistem"), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRequestCloudSave = { fileName, mimeType ->
                        suppressNextAutoLock = true
                        try {
                            val saveIntent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = mimeType.ifBlank { "*/*" }
                                putExtra(Intent.EXTRA_TITLE, fileName)
                            }
                            cloudSaveLauncher.launch(saveIntent)
                        } catch (_: Exception) {
                            suppressNextAutoLock = false
                            Toast.makeText(this@MainActivity, tr("Tidak dapat membuka pemilih tujuan simpan"), Toast.LENGTH_SHORT).show()
                        }
                    },
                    googleDriveAccount = googleDriveAccount,
                    googleDriveAuthTick = googleDriveAuthTick,
                    onRequestGoogleDriveSignIn = {
                        suppressNextAutoLock = true
                        try {
                            googleDriveSignInLauncher.launch(buildGoogleDriveSignInIntent(this@MainActivity))
                        } catch (_: Exception) {
                            suppressNextAutoLock = false
                            Toast.makeText(this@MainActivity, tr("Tidak dapat membuka Google Sign-In"), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRequestGoogleDriveConsent = { intent ->
                        suppressNextAutoLock = true
                        try {
                            googleDriveConsentLauncher.launch(intent)
                        } catch (_: Exception) {
                            suppressNextAutoLock = false
                        }
                    },
                    onGoogleDriveSignedOut = {
                        googleDriveAccountState.value = null
                        googleDriveAuthTickState.value++
                    },
                    onIncomingDirHandled = { incomingDirState.value = null },
                    onIncomingUriHandled = { incomingUriState.value = null }
                )
                }
            }
        }
        setupDragIn()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW) {
            incomingUriState.value = intent.data
        }
        if (intent.action == ACTION_OPEN_DIR) {
            incomingDirState.value = intent.getStringExtra(EXTRA_OPEN_DIR)
        }
    }

    /** Menerima file yang diseret dari aplikasi lain (split-screen / freeform / desktop mode). */
    private fun setupDragIn() {
        findViewById<View>(android.R.id.content)?.setOnDragListener { _, event ->
            val enabled = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DRAG_IN, true)
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> enabled && event.localState !== DRAG_OUT_TOKEN && event.clipDescription != null
                DragEvent.ACTION_DRAG_ENTERED -> { dragInHoverState.value = true; true }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> { dragInHoverState.value = false; true }
                DragEvent.ACTION_DRAG_LOCATION -> true
                DragEvent.ACTION_DROP -> { dragInHoverState.value = false; handleDrop(event) }
                else -> false
            }
        }
    }

    private fun handleDrop(event: DragEvent): Boolean {
        if (event.localState === DRAG_OUT_TOKEN) return false
        val target = dropTargetDirProvider?.invoke()
        if (target == null) {
            Toast.makeText(this, tr("Buka sebuah folder dulu untuk menerima file"), Toast.LENGTH_SHORT).show()
            return false
        }
        val clip = event.clipData ?: return false
        val permissions = try { requestDragAndDropPermissions(event) } catch (_: Exception) { null }
        lifecycleScope.launch {
            val n = withContext(Dispatchers.IO) { copyDroppedClip(this@MainActivity, clip, target) }
            try { permissions?.release() } catch (_: Exception) {}
            Toast.makeText(
                this@MainActivity,
                if (n > 0) "$n item disalin ke ${target.name.ifEmpty { "penyimpanan" }}" else "Tidak ada file yang dapat disalin",
                Toast.LENGTH_SHORT
            ).show()
            resumeTick.value++
        }
        return true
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
    onToggleTheme: () -> Unit,
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    onAppLanguageChange: (AppLanguage) -> Unit = {},
    incomingUri: Uri? = null,
    resumeTick: Int = 0,
    incomingDir: String? = null,
    isSecondaryWindow: Boolean = false,
    dragInHover: Boolean = false,
    safGrantedUri: Uri? = null,
    cloudOpenUris: List<Uri> = emptyList(),
    cloudSaveUri: Uri? = null,
    backgroundLockTick: Int = 0,
    onSafGrantHandled: () -> Unit = {},
    onCloudOpenHandled: () -> Unit = {},
    onCloudSaveHandled: () -> Unit = {},
    onRequestSafTree: (Intent) -> Unit = {},
    onRequestCloudOpen: () -> Unit = {},
    onRequestCloudSave: (String, String) -> Unit = { _, _ -> },
    googleDriveAccount: GoogleSignInAccount? = null,
    googleDriveAuthTick: Int = 0,
    onRequestGoogleDriveSignIn: () -> Unit = {},
    onRequestGoogleDriveConsent: (Intent) -> Unit = {},
    onGoogleDriveSignedOut: () -> Unit = {},
    onIncomingDirHandled: () -> Unit = {},
    onIncomingUriHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val activity = context as? Activity
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val rootDir = remember { Environment.getExternalStorageDirectory() }
    val recycleBinDir = remember { getRecycleBinDir(rootDir) }
    var driveRefreshTick by remember { mutableStateOf(0) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                driveRefreshTick++
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        } catch (_: Exception) {}
        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
        }
    }
    val availableDrives = remember(resumeTick, driveRefreshTick) { getAvailableDrives(context, rootDir) }
    val rootFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }

    // ================= State Brankas (Vault), Kunci Aplikasi & SAF =================
    val shizukuInstalled = remember { isShizukuInstalled(context) }
    val biometricAvailable = remember { BiometricAuthHelper.canAuthenticate(context) }
    var pinConfigured by remember { mutableStateOf(VaultCrypto.isPinConfigured(context)) }
    var appLockEnabled by remember { mutableStateOf(VaultCrypto.isAppLockEnabled(context)) }
    var biometricEnabled by remember { mutableStateOf(VaultCrypto.isBiometricEnabled(context)) }
    var autoLockBg by remember { mutableStateOf(VaultCrypto.isAutoLockOnBackground(context)) }
    var isAppLocked by remember { mutableStateOf(VaultCrypto.isAppLockEnabled(context)) }
    var vaultMasterKey by remember { mutableStateOf<ByteArray?>(null) }
    var vaultEntries by remember { mutableStateOf<List<VaultEntry>>(emptyList()) }
    var isLoadingVault by remember { mutableStateOf(false) }
    var vaultRefreshTick by remember { mutableStateOf(0) }
    var showVaultDialog by remember { mutableStateOf(false) }
    var showVaultUnlockOverlay by remember { mutableStateOf(false) }
    var showSetupPinDialog by remember { mutableStateOf(false) }
    var pendingVaultFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var pendingOpenVault by remember { mutableStateOf(false) }

    var safGrants by remember { mutableStateOf(loadSafGrants(context)) }
    var activeSafGrant by remember { mutableStateOf<SafGrant?>(null) }
    var safPathStack by remember { mutableStateOf<List<Pair<String, Uri>>>(emptyList()) }
    var safItems by remember { mutableStateOf<List<SafItem>>(emptyList()) }
    var isLoadingSaf by remember { mutableStateOf(false) }
    var safReloadTick by remember { mutableStateOf(0) }
    var showSafBrowserDialog by remember { mutableStateOf(false) }
    var showSafPackageDialog by remember { mutableStateOf(false) }
    var showCloudDriveDialog by remember { mutableStateOf(false) }
    var showDonateDialog by remember { mutableStateOf(false) }
    var cloudSaveSourceFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(backgroundLockTick) {
        if (backgroundLockTick > 0 && autoLockBg) {
            if (vaultMasterKey != null || showVaultDialog) {
                vaultMasterKey = null
                vaultEntries = emptyList()
                showVaultDialog = false
                VaultCrypto.wipeVaultTempCache(context)
            }
            if (appLockEnabled && pinConfigured) {
                isAppLocked = true
            }
        }
    }

    LaunchedEffect(safGrantedUri) {
        val u = safGrantedUri ?: return@LaunchedEffect
        val grant = persistSafGrant(context, u)
        safGrants = loadSafGrants(context)
        activeSafGrant = grant
        safPathStack = listOf(grant.label to grant.uri)
        showSafBrowserDialog = true
        Toast.makeText(context, "Akses SAF diberikan: ${grant.label}", Toast.LENGTH_SHORT).show()
        onSafGrantHandled()
    }

    LaunchedEffect(showSafBrowserDialog, activeSafGrant, safPathStack, safReloadTick) {
        if (showSafBrowserDialog && safPathStack.isNotEmpty()) {
            val cur = safPathStack.last()
            isLoadingSaf = true
            try {
                safItems = listSafChildren(context, cur.second, safPathStack.size == 1)
            } finally {
                isLoadingSaf = false
            }
        } else {
            safItems = emptyList()
        }
    }

    LaunchedEffect(showVaultDialog, vaultMasterKey, vaultRefreshTick) {
        val mk = vaultMasterKey
        if (showVaultDialog && mk != null) {
            isLoadingVault = true
            try {
                vaultEntries = VaultCrypto.listVaultEntries(context, mk)
            } finally {
                isLoadingVault = false
            }
        }
    }

    val initialSession = remember {
        if (isSecondaryWindow) {
            // Jendela baru: hanya satu tab di folder yang diminta, dan tidak menimpa sesi jendela utama.
            val d = incomingDir?.let { File(it) }?.takeIf { it.isDirectory } ?: rootDir
            listOf(ExplorerTab(id = 1, isHome = false, dir = d)) to 1
        } else loadSessionTabs(context, rootDir)
    }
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

    LaunchedEffect(tabs, activeTabId) { if (!isSecondaryWindow) saveSessionTabs(context, tabs, activeTabId) }
    LaunchedEffect(viewMode) { prefs.edit().putString(KEY_VIEW_MODE, viewMode.name).apply() }
    LaunchedEffect(sortOption) { prefs.edit().putString(KEY_SORT_OPTION, sortOption.name).apply() }
    var groupBy by remember {
        mutableStateOf(try { GroupBy.valueOf(prefs.getString(KEY_GROUP_BY, GroupBy.NONE.name) ?: GroupBy.NONE.name) } catch (_: Exception) { GroupBy.NONE })
    }
    var foldersMode by remember {
        mutableStateOf(try { FoldersMode.valueOf(prefs.getString(KEY_FOLDERS_MODE, FoldersMode.FIRST.name) ?: FoldersMode.FIRST.name) } catch (_: Exception) { FoldersMode.FIRST })
    }
    LaunchedEffect(groupBy) { prefs.edit().putString(KEY_GROUP_BY, groupBy.name).apply() }
    LaunchedEffect(foldersMode) { prefs.edit().putString(KEY_FOLDERS_MODE, foldersMode.name).apply() }
    val fileTags = remember { mutableStateMapOf<String, Int>().apply { putAll(loadFileTags(context)) } }
    var tagVersion by remember { mutableStateOf(0) }
    val folderSizes = remember { mutableStateMapOf<String, Long>() }
    var redoStack by remember { mutableStateOf<List<UndoAction>>(emptyList()) }
    var closedTabs by remember { mutableStateOf<List<ExplorerTab>>(emptyList()) }
    var showPalette by remember { mutableStateOf(false) }
    var paletteQuery by remember { mutableStateOf("") }
    var showGoToPath by remember { mutableStateOf(false) }
    var goToPathText by remember { mutableStateOf("") }
    var folderFromSelectionTargets by remember { mutableStateOf<List<File>>(emptyList()) }
    var folderFromSelectionName by remember { mutableStateOf("") }
    var flattenTarget by remember { mutableStateOf<File?>(null) }
    var tagTargets by remember { mutableStateOf<List<File>>(emptyList()) }
    var showSettings by remember { mutableStateOf(false) }
    var capturingAction by remember { mutableStateOf<ShortcutAction?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var keyBindings by remember { mutableStateOf(loadKeyBindings(context)) }
    var confirmDelete by remember { mutableStateOf(prefs.getBoolean(KEY_CONFIRM_DELETE, true)) }
    var dragInEnabled by remember { mutableStateOf(prefs.getBoolean(KEY_DRAG_IN, true)) }
    var dynamicShortcutsEnabled by remember { mutableStateOf(prefs.getBoolean(KEY_DYNAMIC_SHORTCUTS, true)) }
    LaunchedEffect(quickAccessExpanded) { prefs.edit().putBoolean(KEY_HOME_QUICK_EXPANDED, quickAccessExpanded).apply() }
    LaunchedEffect(favoritesExpanded) { prefs.edit().putBoolean(KEY_HOME_FAV_EXPANDED, favoritesExpanded).apply() }
    LaunchedEffect(recentExpanded) { prefs.edit().putBoolean(KEY_HOME_RECENT_EXPANDED, recentExpanded).apply() }

    var splitViewEnabled by remember { mutableStateOf(false) }
    var secondaryDir by remember { mutableStateOf(File(rootDir, "Download").takeIf { it.exists() } ?: rootDir) }
    var secondarySearchQuery by remember { mutableStateOf("") }

    var refreshTrigger by remember { mutableStateOf(0) }
    LaunchedEffect(resumeTick) { if (resumeTick > 0) refreshTrigger++ }
    var searchQuery by remember { mutableStateOf("") }
    var deepSearchEnabled by remember { mutableStateOf(false) }
    var showSearchBarCompact by remember { mutableStateOf(false) }

    var busyMessage by remember { mutableStateOf<String?>(null) }
    var busyProgress by remember { mutableStateOf<Float?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(cloudOpenUris) {
        if (cloudOpenUris.isEmpty()) return@LaunchedEffect
        val targetDir = if (!activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.isDirectory && activeTab.dir.canWrite()) {
            activeTab.dir
        } else {
            File(rootDir, "Download").apply { mkdirs() }
        }
        val uris = cloudOpenUris.toList()
        onCloudOpenHandled()
        activeJob = scope.launch {
            busyMessage = "Mengunduh ${uris.size} file dari Cloud..."
            busyProgress = null
            val self = coroutineContext[Job]
            val copiedCount = try {
                withContext(Dispatchers.IO) {
                    var ok = 0
                    for (u in uris) {
                        try {
                            val clean = sanitizeDroppedName(queryDisplayName(context, u) ?: u.lastPathSegment)
                            val dot = clean.lastIndexOf('.')
                            val out = uniqueFile(
                                targetDir,
                                if (dot > 0) clean.substring(0, dot) else clean,
                                if (dot > 0) clean.substring(dot) else ""
                            )
                            context.contentResolver.openInputStream(u)?.use { input ->
                                out.outputStream().use { output -> input.copyTo(output) }
                            }
                            if (out.exists() && out.length() >= 0L) ok++
                        } catch (_: Exception) {}
                    }
                    ok
                }
            } finally {
                if (activeJob === self || activeJob == null) { busyMessage = null; activeJob = null }
            }
            if (copiedCount > 0) {
                refreshTrigger++
                Toast.makeText(context, "$copiedCount file disimpan ke ${targetDir.name}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, tr("Gagal mengambil file dari Google Drive / Cloud"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(cloudSaveUri) {
        val destUri = cloudSaveUri ?: return@LaunchedEffect
        val srcFile = cloudSaveSourceFile
        onCloudSaveHandled()
        cloudSaveSourceFile = null
        if (srcFile == null || !srcFile.isFile) {
            Toast.makeText(context, tr("File sumber tidak ditemukan"), Toast.LENGTH_SHORT).show()
            return@LaunchedEffect
        }
        activeJob = scope.launch {
            busyMessage = "Menyimpan ${srcFile.name} ke Cloud..."
            busyProgress = null
            val self = coroutineContext[Job]
            val ok = try {
                withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(destUri)?.use { output ->
                            srcFile.inputStream().use { input -> input.copyTo(output) }
                        } != null
                    } catch (_: Exception) {
                        false
                    }
                }
            } finally {
                if (activeJob === self || activeJob == null) { busyMessage = null; activeJob = null }
            }
            Toast.makeText(
                context,
                if (ok) "${srcFile.name} berhasil disimpan ke Cloud / Google Drive" else "Gagal menyimpan ke Cloud / Google Drive",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    var undoStack by remember { mutableStateOf<List<UndoAction>>(emptyList()) }

    var customPinnedPaths by remember { mutableStateOf(loadStringListPref(context, KEY_CUSTOM_PINS)) }
    var favoritePaths by remember { mutableStateOf(loadStringListPref(context, KEY_FAVORITE_PATHS)) }
    var recentFolderPaths by remember { mutableStateOf(loadStringListPref(context, KEY_RECENT_FOLDERS)) }
    var networkServers by remember { mutableStateOf(loadNetworkServers(context)) }
    var smbServers by remember { mutableStateOf(loadSmbServers(context)) }
    var activeSmbServer by remember { mutableStateOf<SmbServerConfig?>(null) }
    var editingSmbServer by remember { mutableStateOf<SmbServerConfig?>(null) }
    var ftpServers by remember { mutableStateOf(loadFtpServers(context)) }
    var activeFtpServer by remember { mutableStateOf<FtpServerConfig?>(null) }
    var editingFtpServer by remember { mutableStateOf<FtpServerConfig?>(null) }
    var showFtpConfigDialog by remember { mutableStateOf(false) }
    var showWifiServerDialog by remember { mutableStateOf(false) }
    var pdfViewerTarget by remember { mutableStateOf<File?>(null) }
    var showShizukuBrowser by remember { mutableStateOf(false) }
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
    var textEditorStartInEdit by remember { mutableStateOf(false) }
    // Peta salinan cache -> URI asli (file yang dibuka dari aplikasi lain) supaya Save bisa menulis balik.
    val externalSources = remember { mutableMapOf<String, Uri>() }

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
    var textInputFocused by remember { mutableStateOf(false) }
    val itemBounds = remember { mutableStateMapOf<File, Rect>() }
    val dropTargetBounds = remember { mutableStateMapOf<File, Rect>() }
    var isDraggingBox by remember { mutableStateOf(false) }
    var dragStartInRoot by remember { mutableStateOf(Offset.Zero) }
    var dragCurrentInRoot by remember { mutableStateOf(Offset.Zero) }
    var containerOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    var draggingFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredDropFolder by remember { mutableStateOf<File?>(null) }
    // Selama menyeret (dan sesaat setelah drop) navigasi/pembukaan folder diblok agar drop tidak memicu buka folder.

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
    val selectedBg = if (isDarkMode) Color(0xFF005A9E) else Color(0xFFBBDEFB)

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

    // Pintasan di launcher (tekan lama ikon aplikasi): folder yang disematkan, pilihan pengguna lebih dulu.
    LaunchedEffect(pinnedItems, dynamicShortcutsEnabled) {
        withContext(Dispatchers.IO) {
            try {
                if (!dynamicShortcutsEnabled) {
                    ShortcutManagerCompat.removeAllDynamicShortcuts(context)
                } else {
                    val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(4)
                    val ordered = pinnedItems.filter { !it.isDefault } + pinnedItems.filter { it.isDefault }
                    val list = ordered.filter { it.dir.exists() }.take(max).mapIndexed { i, p ->
                        buildFolderShortcut(context, p.dir, "dir:" + p.dir.absolutePath, i)
                    }
                    ShortcutManagerCompat.setDynamicShortcuts(context, list)
                }
            } catch (_: Exception) {}
        }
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
            Toast.makeText(context, tr("Folder bawaan tidak dapat di-unpin"), Toast.LENGTH_SHORT).show()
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

    fun openTextEditor(file: File, startInEditMode: Boolean = true) {
        focusManager.clearFocus()
        if (file.length() > MAX_EDITABLE_BYTES) {
            Toast.makeText(context, tr("File terlalu besar untuk editor bawaan, dibuka dengan aplikasi lain"), Toast.LENGTH_SHORT).show()
            openFile(context, file)
            return
        }
        textEditorContent = ""
        textEditorStartInEdit = startInEditMode
        textEditorTarget = file
        isLoadingTextEditor = true
        scope.launch {
            val text = withContext(Dispatchers.IO) { try { file.readText() } catch (_: Exception) { null } }
            if (textEditorTarget?.absolutePath == file.absolutePath) {
                if (text == null) {
                    // Gagal baca: jangan buka editor, supaya Save tidak menimpa file dengan isi kosong.
                    textEditorTarget = null
                    Toast.makeText(context, tr("Gagal membaca file"), Toast.LENGTH_SHORT).show()
                } else {
                    textEditorContent = text
                }
                isLoadingTextEditor = false
            }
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

    fun navigateTo(isHome: Boolean, dir: File, isRecycleBin: Boolean = false, recordHistory: Boolean = true, isThisDevice: Boolean = false) {
        showCloudDriveDialog = false
        activeSmbServer = null
        focusManager.clearFocus()
        if (!isHome && !isRecycleBin && !isThisDevice) recordRecentFolder(dir)
        tabs = tabs.map { tab ->
            if (tab.id == activeTab.id) {
                val newBack = if (recordHistory && !tab.isHome && !tab.isRecycleBin && !tab.isThisDevice && tab.dir.absolutePath != dir.absolutePath) {
                    (tab.backStack + tab.dir).takeLast(30)
                } else tab.backStack
                tab.copy(
                    isHome = isHome,
                    isRecycleBin = isRecycleBin,
                    isThisDevice = isThisDevice,
                    dir = dir,
                    backStack = if (isHome || isRecycleBin || isThisDevice) emptyList() else newBack,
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
        if (activeSmbServer != null || showCloudDriveDialog) {
            activeSmbServer = null
            showCloudDriveDialog = false
            return
        }
        if (activeTab.isRecycleBin || activeTab.isThisDevice) {
            navigateTo(isHome = true, dir = rootDir, isRecycleBin = false, recordHistory = false, isThisDevice = false)
            return
        }
        if (activeTab.backStack.isNotEmpty()) {
            val prev = activeTab.backStack.last()
            tabs = tabs.map { tab ->
                if (tab.id == activeTab.id) {
                    tab.copy(isHome = false, isRecycleBin = false, isThisDevice = false, dir = prev, backStack = tab.backStack.dropLast(1), forwardStack = (tab.forwardStack + tab.dir).takeLast(30))
                } else tab
            }
            selectedFiles = emptySet(); itemBounds.clear()
        } else if (!activeTab.isHome) {
            val parent = activeTab.dir.parentFile
            if (parent != null && availableDrives.any { isUnderDir(parent, it.dir) }) navigateTo(false, parent, false, recordHistory = false)
            else navigateTo(true, rootDir, false, recordHistory = false)
        }
    }

    fun goForward() {
        focusManager.clearFocus()
        if (activeTab.forwardStack.isNotEmpty()) {
            val next = activeTab.forwardStack.last()
            tabs = tabs.map { tab ->
                if (tab.id == activeTab.id) {
                    tab.copy(isHome = false, isRecycleBin = false, isThisDevice = false, dir = next, backStack = (tab.backStack + tab.dir).takeLast(30), forwardStack = tab.forwardStack.dropLast(1))
                } else tab
            }
            selectedFiles = emptySet(); itemBounds.clear()
        }
    }

    fun goUp() {
        focusManager.clearFocus()
        if (activeTab.isHome || activeTab.isRecycleBin) return
        val parent = activeTab.dir.parentFile
        if (parent != null && availableDrives.any { isUnderDir(parent, it.dir) }) navigateTo(false, parent, false)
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
        closedTabs = (closedTabs + activeTab).takeLast(10)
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

    // Seret file dengan mouse lalu tahan di atas folder: folder dibuka dulu supaya file bisa dijatuhkan di dalamnya.
    LaunchedEffect(hoveredDropFolder, draggingFiles.isNotEmpty()) {
        val f = hoveredDropFolder
        if (f != null && f.isDirectory && draggingFiles.isNotEmpty()) {
            delay(700)
            if (hoveredDropFolder?.absolutePath == f.absolutePath && draggingFiles.isNotEmpty()) {
                hoveredDropFolder = null
                navigateTo(false, f, false)
            }
        }
    }

    fun performUndo() {
        val action = undoStack.lastOrNull()
        if (action == null) { Toast.makeText(context, tr("Tidak ada aksi untuk di-undo"), Toast.LENGTH_SHORT).show(); return }
        undoStack = undoStack.dropLast(1)
        redoStack = redoStack + action
        when (action) {
            is UndoAction.Rename -> if (action.newFile.exists() && !action.oldFile.exists() && action.newFile.renameTo(action.oldFile)) { Toast.makeText(context, "Undo rename: ${action.oldFile.name}", Toast.LENGTH_SHORT).show(); refreshTrigger++ } else { Toast.makeText(context, tr("Undo rename gagal (nama lama sudah dipakai atau file tidak ada)"), Toast.LENGTH_SHORT).show() }
            is UndoAction.BatchRename -> {
                var ok = 0; action.pairs.reversed().forEach { (o, n) -> if (n.exists() && !o.exists() && n.renameTo(o)) ok++ }
                Toast.makeText(context, "Undo batch rename: $ok item dikembalikan", Toast.LENGTH_SHORT).show(); refreshTrigger++
            }
            is UndoAction.Move -> {
                var ok = 0; action.moves.forEach { (o, m) -> if (m.exists() && !o.exists() && m.renameTo(o)) ok++ }
                Toast.makeText(context, "Undo move: $ok item dikembalikan", Toast.LENGTH_SHORT).show(); refreshTrigger++
            }
            is UndoAction.DeleteToBin -> {
                val remaining = trashEntries.toMutableList(); var ok = 0
                action.entries.forEach { e ->
                    val src = File(e.trashFilePath); val dest = File(e.originalPath); dest.parentFile?.mkdirs()
                    if (src.exists() && !dest.exists() && src.renameTo(dest)) { remaining.removeAll { it.id == e.id }; ok++ }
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
        val isCopy = clip.action == ClipboardAction.COPY
        val verb = if (isCopy) "Menyalin" else "Memindahkan"
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            val total = clip.files.size.coerceAtLeast(1)
            busyProgress = 0f
            busyMessage = "$verb $total item..."
            val movedPairs = mutableListOf<Pair<File, File>>()
            var successCount = 0
            var blockedNested = 0
            try {
                withContext(Dispatchers.IO) {
                    clip.files.forEachIndexed { idx, src ->
                        ensureActive()
                        if (!src.exists() || src.absolutePath == targetDir.absolutePath) return@forEachIndexed
                        // Folder tidak boleh disalin/dipindah ke dalam dirinya sendiri (A -> A/B).
                        if (src.isDirectory && isUnderDir(targetDir, src)) { blockedNested++; return@forEachIndexed }
                        // Cut + paste di folder yang sama: tidak ada yang perlu dilakukan.
                        if (!isCopy && src.parentFile?.absolutePath == targetDir.absolutePath) return@forEachIndexed
                        withContext(Dispatchers.Main) {
                            busyMessage = "$verb: ${src.name}"
                            busyProgress = idx.toFloat() / total.toFloat()
                        }
                        var target = File(targetDir, src.name)
                        if (target.exists()) {
                            when (mode) {
                                ConflictChoice.SKIP -> return@forEachIndexed
                                ConflictChoice.REPLACE -> {
                                    if (target.absolutePath == src.absolutePath || isUnderDir(src, target)) return@forEachIndexed
                                    if (target.isDirectory) target.deleteRecursively() else target.delete()
                                }
                                ConflictChoice.KEEP_BOTH -> {
                                    val base = if (src.isDirectory) src.name else src.nameWithoutExtension
                                    val ext = if (!src.isDirectory && src.extension.isNotEmpty()) ".${src.extension}" else ""
                                    target = uniqueFile(targetDir, base, ext, " - Copy")
                                }
                            }
                        }
                        val ok = try {
                            if (isCopy) {
                                if (src.isDirectory) src.copyRecursively(target, true) else { src.copyTo(target, true); true }
                            } else if (src.renameTo(target)) {
                                movedPairs.add(src to target); true
                            } else {
                                val copied = if (src.isDirectory) src.copyRecursively(target, true) else { src.copyTo(target, true); true }
                                if (copied) {
                                    if (src.isDirectory) src.deleteRecursively() else src.delete()
                                    movedPairs.add(src to target)
                                }
                                copied
                            }
                        } catch (_: Exception) { false }
                        if (ok) successCount++ else target.deleteRecursively()
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    if (movedPairs.isNotEmpty()) undoStack = (undoStack + UndoAction.Move(movedPairs)).takeLast(15); redoStack = emptyList()
                    if (successCount > 0) { if (!isCopy) clipboard = null; selectedFiles = emptySet() }
                    refreshTrigger++
                    val msg = when {
                        successCount > 0 -> "$successCount item berhasil diproses ke ${targetDir.name}"
                        blockedNested > 0 -> "Folder tidak dapat disalin/dipindahkan ke dalam dirinya sendiri"
                        else -> "Tidak ada item yang diproses"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun moveToRecycleBin(targets: List<File>) {
        if (!recycleBinDir.exists()) recycleBinDir.mkdirs()
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            val total = targets.size.coerceAtLeast(1)
            busyProgress = 0f; busyMessage = "Memindahkan $total item ke Recycle Bin..."
            val newlyAdded = mutableListOf<TrashEntry>()
            val updated = trashEntries.toMutableList()
            var movedCount = 0
            try {
                withContext(Dispatchers.IO) {
                    targets.forEachIndexed { idx, src ->
                        ensureActive()
                        if (src.absolutePath == recycleBinDir.absolutePath || !src.exists()) return@forEachIndexed
                        withContext(Dispatchers.Main) { busyMessage = "Menghapus: ${src.name}"; busyProgress = idx.toFloat() / total.toFloat() }
                        val entryId = "${System.currentTimeMillis()}_${movedCount}_${src.name.hashCode()}"
                        val dest = File(recycleBinDir, "${entryId}_${src.name}")
                        val wasDir = src.isDirectory
                        val ok = try {
                            if (src.renameTo(dest)) true
                            else {
                                val copied = if (wasDir) src.copyRecursively(dest, true) else { src.copyTo(dest, true); true }
                                if (copied) { if (wasDir) src.deleteRecursively() else src.delete() }
                                copied
                            }
                        } catch (_: Exception) { false }
                        if (ok) {
                            val entry = TrashEntry(entryId, src.name, src.absolutePath, dest.absolutePath, wasDir, System.currentTimeMillis())
                            updated.add(entry); newlyAdded.add(entry); movedCount++
                        } else {
                            dest.deleteRecursively()
                        }
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    // Simpan entri walau dibatalkan di tengah jalan, supaya item yang sudah pindah tetap bisa dipulihkan.
                    if (newlyAdded.isNotEmpty()) { trashEntries = updated; saveTrashEntries(context, updated) }
                    if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    if (movedCount > 0) {
                        undoStack = (undoStack + UndoAction.DeleteToBin(newlyAdded)).takeLast(15); redoStack = emptyList()
                        selectedFiles = emptySet()
                        Toast.makeText(context, "$movedCount item dipindahkan ke Recycle Bin (Ctrl+Z untuk Undo)", Toast.LENGTH_SHORT).show()
                    } else if (self?.isCancelled != true) {
                        Toast.makeText(context, tr("Gagal memindahkan ke Recycle Bin"), Toast.LENGTH_SHORT).show()
                    }
                    refreshTrigger++
                }
            }
        }
    }

    fun restoreFromRecycleBin(targets: List<TrashEntry>) {
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            busyMessage = "Memulihkan ${targets.size} item..."; busyProgress = null
            val remaining = trashEntries.toMutableList()
            var count = 0
            try {
                withContext(Dispatchers.IO) {
                    targets.forEach { entry ->
                        ensureActive()
                        val src = File(entry.trashFilePath)
                        var dest = File(entry.originalPath)
                        dest.parentFile?.mkdirs()
                        if (!src.exists()) { remaining.removeAll { it.id == entry.id }; return@forEach }
                        if (dest.exists()) {
                            val base = if (entry.isDirectory) dest.name else dest.nameWithoutExtension
                            val ext = if (!entry.isDirectory && dest.extension.isNotEmpty()) ".${dest.extension}" else ""
                            dest = uniqueFile(dest.parentFile ?: rootDir, base, ext, " (restored)")
                        }
                        val ok = try {
                            if (src.renameTo(dest)) true
                            else {
                                val copied = if (src.isDirectory) src.copyRecursively(dest, true) else { src.copyTo(dest, true); true }
                                if (copied) { if (src.isDirectory) src.deleteRecursively() else src.delete() }
                                copied
                            }
                        } catch (_: Exception) { false }
                        if (ok) { remaining.removeAll { it.id == entry.id }; count++ } else dest.deleteRecursively()
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    trashEntries = remaining; saveTrashEntries(context, remaining)
                    if (activeJob === self || activeJob == null) { busyMessage = null; activeJob = null }
                    if (count > 0) { selectedFiles = emptySet(); Toast.makeText(context, "$count item berhasil dipulihkan", Toast.LENGTH_SHORT).show() }
                    refreshTrigger++
                }
            }
        }
    }

    fun deletePermanentlyFromBin(targets: List<TrashEntry>) {
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            busyMessage = "Menghapus permanen ${targets.size} item..."; busyProgress = null
            val remaining = trashEntries.toMutableList()
            var deletedCount = 0
            try {
                withContext(Dispatchers.IO) {
                    targets.forEach { entry ->
                        ensureActive()
                        val f = File(entry.trashFilePath)
                        val ok = if (!f.exists()) true else if (f.isDirectory) f.deleteRecursively() else f.delete()
                        if (ok) { remaining.removeAll { it.id == entry.id }; deletedCount++ }
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    trashEntries = remaining; saveTrashEntries(context, remaining)
                    selectedFiles = emptySet(); refreshTrigger++
                    if (activeJob === self || activeJob == null) { busyMessage = null; activeJob = null }
                    Toast.makeText(context, if (deletedCount > 0) "$deletedCount item dihapus permanen" else "Gagal menghapus", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun emptyRecycleBin() {
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            busyMessage = "Mengosongkan Recycle Bin..."; busyProgress = null
            try {
                withContext(Dispatchers.IO) {
                    // Hapus semua isi folder bin (termasuk sisa yang tidak tercatat lagi di prefs).
                    recycleBinDir.listFiles()?.forEach { f ->
                        ensureActive()
                        if (f.isDirectory) f.deleteRecursively() else f.delete()
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    val left = trashEntries.filter { File(it.trashFilePath).exists() }
                    trashEntries = left; saveTrashEntries(context, left)
                    selectedFiles = emptySet(); refreshTrigger++
                    if (activeJob === self || activeJob == null) { busyMessage = null; activeJob = null }
                    Toast.makeText(context, if (left.isEmpty()) "Recycle Bin berhasil dikosongkan" else "Sebagian item tidak dapat dihapus", Toast.LENGTH_SHORT).show()
                }
            }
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

    val picturesRootDir = remember(rootDir) { File(rootDir, "Pictures") }
    val isPicturesAllPhotosView = !activeTab.isHome && !activeTab.isRecycleBin &&
        activeTab.dir.absolutePath == picturesRootDir.absolutePath

    var allDrivePhotos by remember { mutableStateOf<List<File>>(emptyList()) }
    var isLoadingAllPhotos by remember { mutableStateOf(false) }

    LaunchedEffect(isPicturesAllPhotosView, refreshTrigger, showHiddenItems, availableDrives) {
        if (isPicturesAllPhotosView) {
            isLoadingAllPhotos = true
            try { allDrivePhotos = withContext(Dispatchers.IO) {
                val found = LinkedHashMap<String, File>()
                availableDrives.forEach { drive ->
                    try {
                        drive.dir.walkTopDown()
                            .onEnter { d ->
                                d.absolutePath != recycleBinDir.absolutePath &&
                                    (showHiddenItems || !d.name.startsWith(".")) &&
                                    !d.absolutePath.contains("/Android/data") &&
                                    !d.absolutePath.contains("/Android/obb")
                            }
                            .forEach { f ->
                                if (f.isFile && isImageFile(f) && (showHiddenItems || !f.name.startsWith("."))) {
                                    found[f.absolutePath] = f
                                }
                            }
                    } catch (_: Exception) {}
                }
                found.values.sortedByDescending { it.lastModified() }
            } } finally { isLoadingAllPhotos = false }
        }
    }

    val folderFiles = remember(
        activeTab.dir, activeTab.isHome, activeTab.isRecycleBin,
        refreshTrigger, sortOption, foldersMode, showHiddenItems,
        isPicturesAllPhotosView, allDrivePhotos
    ) {
        if (activeTab.isHome || activeTab.isRecycleBin) emptyList()
        else if (isPicturesAllPhotosView) {
            sortFilesList(allDrivePhotos, sortOption, foldersMode)
        } else {
            val raw = activeTab.dir.listFiles()?.toList()
                ?.filter { it.absolutePath != recycleBinDir.absolutePath }
                ?.filter { showHiddenItems || !it.name.startsWith(".") }
                ?: emptyList()
            sortFilesList(raw, sortOption, foldersMode)
        }
    }

    val secondaryFiles = remember(secondaryDir, splitViewEnabled, refreshTrigger, sortOption, foldersMode, showHiddenItems, secondarySearchQuery) {
        if (!splitViewEnabled) emptyList()
        else {
            val raw = secondaryDir.listFiles()?.toList()
                ?.filter { it.absolutePath != recycleBinDir.absolutePath }
                ?.filter { showHiddenItems || !it.name.startsWith(".") }
                ?.filter { secondarySearchQuery.isBlank() || it.name.contains(secondarySearchQuery, ignoreCase = true) }
                ?: emptyList()
            sortFilesList(raw, sortOption, foldersMode)
        }
    }

    var deepSearchResults by remember { mutableStateOf<List<File>>(emptyList()) }
    var isSearchingDeep by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, deepSearchEnabled, activeTab.dir, showHiddenItems) {
        if (deepSearchEnabled && searchQuery.isNotBlank() && !activeTab.isHome && !activeTab.isRecycleBin) {
            isSearchingDeep = true
            try { deepSearchResults = withContext(Dispatchers.IO) {
                val found = mutableListOf<File>(); val q = searchQuery.lowercase()
                try {
                    activeTab.dir.walkTopDown()
                        .onEnter { dir -> dir.absolutePath != recycleBinDir.absolutePath && (showHiddenItems || !dir.name.startsWith(".")) }
                        .forEach { file ->
                            ensureActive()
                            if (file.absolutePath != activeTab.dir.absolutePath && (showHiddenItems || !file.name.startsWith(".")) && file.name.lowercase().contains(q)) {
                                found.add(file)
                                if (found.size >= 200) return@withContext found
                            }
                        }
                } catch (_: Exception) {}
                found
            } } finally { isSearchingDeep = false }
        } else { deepSearchResults = emptyList(); isSearchingDeep = false }
    }

    val displayedFiles = remember(folderFiles, searchQuery, deepSearchEnabled, deepSearchResults, sortOption, foldersMode, groupBy, tagVersion) {
        val base = when {
            searchQuery.isBlank() -> folderFiles
            deepSearchEnabled -> sortFilesList(deepSearchResults, sortOption, foldersMode)
            searchQuery.trim().startsWith("tag:", ignoreCase = true) -> {
                // Cari berdasarkan tag, mis. "tag:merah" (kosongkan nama untuk semua item bertag)
                val name = searchQuery.trim().substring(4).trim()
                val ids = FILE_TAGS.filter { name.isEmpty() || it.name.contains(name, ignoreCase = true) }.map { it.id }.toSet()
                folderFiles.filter { (fileTags[it.absolutePath] ?: 0) in ids }
            }
            else -> folderFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
        if (groupBy == GroupBy.NONE) base else groupFiles(base, groupBy)
    }
    val displayedRows = remember(displayedFiles, groupBy) { buildGroupRows(displayedFiles, groupBy) }

    val currentDisplayedFiles by rememberUpdatedState(displayedFiles)
    val currentSelectedFiles by rememberUpdatedState(selectedFiles)
    val currentActiveDir by rememberUpdatedState(activeTab.dir)

    val displayedTrash = remember(trashEntries, searchQuery) {
        val sorted = trashEntries.sortedByDescending { it.deletedAt }
        if (searchQuery.isBlank()) sorted else sorted.filter { it.originalName.contains(searchQuery, ignoreCase = true) }
    }

    fun openFileSmart(file: File, listContext: List<File>) {
        focusManager.clearFocus()
        when {
            file.isDirectory -> navigateTo(false, file, false)
            isArchiveFile(file) -> openFile(context, file)
            isImageFile(file) -> openImageViewer(file, listContext)
            isAudioFile(file) -> audioPlayerTarget = file
            isVideoFile(file) -> videoPlayerTarget = file
            file.isFile && file.extension.equals("pdf", ignoreCase = true) -> pdfViewerTarget = file
            isTextFile(file) -> openTextEditor(file, startInEditMode = false)
            else -> openFile(context, file)
        }
    }

    LaunchedEffect(incomingUri) {
        val uri = incomingUri ?: return@LaunchedEffect
        val targetFile = withContext(Dispatchers.IO) { resolveUriToFile(context, uri) }
        onIncomingUriHandled()
        if (targetFile != null && uri.scheme?.lowercase() == "content") externalSources[targetFile.absolutePath] = uri
        if (targetFile != null && targetFile.exists()) {
            if (targetFile.isDirectory) {
                navigateTo(isHome = false, dir = targetFile, isRecycleBin = false)
            } else {
                val parent = targetFile.parentFile
                val siblings = if (parent != null && parent.exists() &&
                    !parent.absolutePath.startsWith(context.cacheDir.absolutePath)
                ) {
                    navigateTo(isHome = false, dir = parent, isRecycleBin = false)
                    parent.listFiles()?.toList() ?: listOf(targetFile)
                } else {
                    listOf(targetFile)
                }
                openFileSmart(targetFile, siblings)
            }
        } else {
            Toast.makeText(context, tr("Tidak dapat membuka file dari aplikasi luar"), Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFiles(files: List<File>) {
        val shareable = files.filter { it.isFile }
        if (shareable.isEmpty()) {
            Toast.makeText(context, tr("Folder tidak dapat dibagikan langsung. Kompres menjadi ZIP dulu."), Toast.LENGTH_SHORT).show()
            return
        }
        if (shareable.size < files.size) Toast.makeText(context, tr("Folder dilewati (hanya file yang dibagikan)"), Toast.LENGTH_SHORT).show()
        try {
            val uris = ArrayList<Uri>(shareable.map { FileProvider.getUriForFile(context, "${context.packageName}.provider", it) })
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = resolveMimeType(shareable.first())
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "Share"))
        } catch (_: Exception) {
            Toast.makeText(context, tr("Tidak dapat membagikan item ini"), Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFile(file: File) = shareFiles(listOf(file))

    val s = LocalAppStrings.current
    var pendingAppUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val found = checkGitHubAppUpdate(context, includeSkipped = false)
        if (found != null) pendingAppUpdate = found
    }

    @Composable
    fun SidebarContent(onItemSelected: () -> Unit = {}) {
        val isVirtualPaneOpen = showCloudDriveDialog || activeSmbServer != null
        Surface(color = sidebarBg, contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 12.dp)) {
            // 1. Quick access (bintang kuning, menggantikan Home & tanpa label Pinned)
            SidebarRow(s.quickAccess, Icons.Rounded.Star, Color(0xFFFFC107), !isVirtualPaneOpen && activeTab.isHome && !activeTab.isThisDevice, false, false, cardBg) {
                navigateTo(isHome = true, dir = rootDir, isRecycleBin = false, isThisDevice = false)
                onItemSelected()
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Folder yang disematkan langsung di bawah Quick access
            pinnedItems.forEach { item ->
                val isSelected = !isVirtualPaneOpen && !activeTab.isHome && !activeTab.isRecycleBin && !activeTab.isThisDevice && activeTab.dir.absolutePath == item.dir.absolutePath
                val isExpanded = item.dir.absolutePath in expandedSidebarPaths
                val isDropHovered = hoveredDropFolder?.absolutePath == item.dir.absolutePath
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { expandedSidebarPaths = if (isExpanded) expandedSidebarPaths - item.dir.absolutePath else expandedSidebarPaths + item.dir.absolutePath }, modifier = Modifier.size(20.dp)) {
                            Icon(if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight, contentDescription = tr("Expand"), modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))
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
                            val subSelected = !isVirtualPaneOpen && !activeTab.isHome && !activeTab.isRecycleBin && !activeTab.isThisDevice && activeTab.dir.absolutePath == sub.absolutePath
                            val subDropHovered = hoveredDropFolder?.absolutePath == sub.absolutePath
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 26.dp).onGloballyPositioned { coords -> dropTargetBounds[sub] = coords.boundsInRoot() }.clip(RoundedCornerShape(6.dp))
                                    .background(if (subDropHovered) accentBlue.copy(alpha = 0.25f) else if (subSelected) cardBg else Color.Transparent)
                                    .clickable { navigateTo(false, sub, false); onItemSelected() }.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFFFFCA28), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(sub.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Recycle Bin di dalam daftar Quick access
            Box(modifier = Modifier.fillMaxWidth().padding(start = 20.dp)) {
                SidebarRow(
                    if (trashEntries.isNotEmpty()) "${s.recycleBin} (${trashEntries.size})" else s.recycleBin,
                    Icons.Rounded.DeleteOutline,
                    Color(0xFFE53935),
                    !isVirtualPaneOpen && activeTab.isRecycleBin,
                    false,
                    true,
                    cardBg
                ) {
                    navigateTo(false, recycleBinDir, true)
                    onItemSelected()
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Google Drive (logo resmi warna-warni)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (showCloudDriveDialog) cardBg else Color.Transparent)
                    .clickable {
                        activeSmbServer = null
                        showCloudDriveDialog = true
                        onItemSelected()
                    }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_google_drive),
                    contentDescription = "Google Drive",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    s.googleDrive,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = if (showCloudDriveDialog) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 3. This device (membuka daftar Internal Storage, SD Card, USB + bar storage di panel kanan)
            SidebarRow(
                s.thisDevice,
                Icons.Rounded.Computer,
                accentBlue,
                !isVirtualPaneOpen && activeTab.isThisDevice,
                false,
                false,
                cardBg
            ) {
                navigateTo(isHome = false, dir = rootDir, isRecycleBin = false, isThisDevice = true)
                onItemSelected()
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 4. Network (SMB2/SMB3 Share & HTTP Server)
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = Color(0xFF0288D1), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(s.network, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { editingSmbServer = null; showAddServerDialog = true }, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = tr("Add Server"), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                }
            }
            smbServers.forEach { smb ->
                Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp)) {
                    SidebarRow(
                        smb.name,
                        Icons.Rounded.Dns,
                        Color(0xFF00897B),
                        activeSmbServer?.id == smb.id,
                        false,
                        false,
                        cardBg
                    ) {
                        showCloudDriveDialog = false
                        activeSmbServer = smb
                        onItemSelected()
                    }
                }
            }
            networkServers.forEach { srv ->
                Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp)) {
                    SidebarRow(srv.name, Icons.Rounded.Cloud, Color(0xFF0288D1), false, false, false, cardBg) {
                        serverToBrowse = srv; onItemSelected()
                    }
                }
            }
            ftpServers.forEach { ftp ->
                Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp)) {
                    SidebarRow(ftp.name, Icons.Rounded.SwapHoriz, Color(0xFF0288D1), activeFtpServer?.id == ftp.id, false, false, cardBg) {
                        activeFtpServer = ftp; onItemSelected()
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp)) {
                SidebarRow("Wi-Fi File Server", Icons.Rounded.Wifi, Color(0xFF2E7D32), WifiFileServerManager.currentState().running, false, false, cardBg) {
                    showWifiServerDialog = true; onItemSelected()
                }
            }
            Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp)) {
                SidebarRow("+ FTP / FTPS", Icons.Rounded.AddLink, Color(0xFF0288D1), false, false, false, cardBg) {
                    editingFtpServer = null; showFtpConfigDialog = true; onItemSelected()
                }
            }

            Spacer(modifier = Modifier.weight(1f))
            SidebarRow(s.donate, Icons.Rounded.QrCode2, accentBlue, false, false, false, cardBg) {
                showDonateDialog = true
                onItemSelected()
            }
            Text("firdian nugraha", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), modifier = Modifier.padding(start = 10.dp, top = 10.dp))
        }
        }
    }

    // ================= Helper Brankas Terenkripsi (Vault) =================
    fun lockFilesIntoVault(targets: List<File>, masterKey: ByteArray) {
        val filesOnly = targets.filter { it.isFile && it.exists() }
        if (filesOnly.isEmpty()) return
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            var encrypted = 0
            try {
                filesOnly.forEachIndexed { idx, file ->
                    ensureActive()
                    busyMessage = "Mengenkripsi ${file.name} (${idx + 1}/${filesOnly.size})..."
                    busyProgress = 0f
                    val ok = VaultCrypto.encryptFileToVault(context, file, masterKey, deleteOriginal = true) { p, n ->
                        scope.launch(Dispatchers.Main) {
                            busyProgress = p
                            busyMessage = "Mengenkripsi: $n (${idx + 1}/${filesOnly.size})"
                        }
                    }
                    if (ok) encrypted++
                }
            } finally {
                withContext(NonCancellable) {
                    if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    Toast.makeText(
                        context,
                        if (encrypted > 0) "$encrypted file dikunci ke Brankas (AES-256-GCM)" else "Gagal mengenkripsi file ke Brankas",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (encrypted > 0) { selectedFiles = emptySet(); vaultRefreshTick++; refreshTrigger++ }
                }
            }
        }
    }

    fun requestLockFilesIntoVault(targets: List<File>) {
        val filesOnly = targets.filter { it.isFile && it.exists() }
        if (filesOnly.isEmpty()) {
            Toast.makeText(context, tr("Pilih file untuk dikunci ke Brankas (folder belum didukung)"), Toast.LENGTH_SHORT).show()
            return
        }
        val mk = vaultMasterKey
        when {
            !pinConfigured -> {
                pendingVaultFiles = filesOnly
                pendingOpenVault = false
                showSetupPinDialog = true
            }
            mk == null -> {
                pendingVaultFiles = filesOnly
                pendingOpenVault = false
                showVaultUnlockOverlay = true
            }
            else -> lockFilesIntoVault(filesOnly, mk)
        }
    }

    fun requestOpenVault() {
        when {
            !pinConfigured -> {
                pendingVaultFiles = emptyList()
                pendingOpenVault = true
                showSetupPinDialog = true
            }
            vaultMasterKey == null -> {
                pendingVaultFiles = emptyList()
                pendingOpenVault = true
                showVaultUnlockOverlay = true
            }
            else -> showVaultDialog = true
        }
    }

    // ================= Fitur hasil port dari proyek "Files" =================
    fun copyPathToClipboard(files: List<File>, quoted: Boolean) {
        if (files.isEmpty()) return
        val text = files.joinToString("\n") { if (quoted) "\"${it.absolutePath}\"" else it.absolutePath }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("path", text))
        Toast.makeText(context, if (files.size == 1) "Path disalin" else "${files.size} path disalin", Toast.LENGTH_SHORT).show()
    }

    fun setFileTag(files: List<File>, tagId: Int?) {
        files.forEach { f -> if (tagId == null) fileTags.remove(f.absolutePath) else fileTags[f.absolutePath] = tagId }
        saveFileTags(context, fileTags)
        tagVersion++
    }

    fun calculateFolderSizes(folders: List<File>) {
        val targets = folders.filter { it.isDirectory }
        if (targets.isEmpty()) { Toast.makeText(context, tr("Tidak ada folder untuk dihitung"), Toast.LENGTH_SHORT).show(); return }
        scope.launch {
            Toast.makeText(context, tr("Menghitung ukuran folder..."), Toast.LENGTH_SHORT).show()
            targets.forEach { dir ->
                val size = withContext(Dispatchers.IO) {
                    var total = 0L
                    try {
                        dir.walkTopDown().onEnter { it.absolutePath != recycleBinDir.absolutePath }.forEach { f ->
                            ensureActive()
                            if (f.isFile) total += f.length()
                        }
                    } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                    total
                }
                folderSizes[dir.absolutePath] = size
            }
            if (targets.size == 1) Toast.makeText(context, "${targets.first().name}: ${formatSize(folderSizes[targets.first().absolutePath] ?: 0L)}", Toast.LENGTH_SHORT).show()
        }
    }

    fun flattenFolder(root: File) {
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            busyMessage = "Meratakan ${root.name}..."; busyProgress = null
            var moved = 0
            try {
                withContext(Dispatchers.IO) {
                    val files = root.walkTopDown().filter { it.isFile && it.parentFile?.absolutePath != root.absolutePath }.toList()
                    files.forEach { f ->
                        ensureActive()
                        val ext = if (f.extension.isNotEmpty()) ".${f.extension}" else ""
                        val dest = uniqueFile(root, f.nameWithoutExtension, ext)
                        val ok = f.renameTo(dest) || (try { f.copyTo(dest, false); f.delete(); true } catch (_: Exception) { false })
                        if (ok) moved++
                    }
                    root.walkBottomUp().filter { it.isDirectory && it.absolutePath != root.absolutePath }.forEach { d ->
                        if (d.listFiles().isNullOrEmpty()) d.delete()
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    refreshTrigger++
                    Toast.makeText(context, "$moved file dipindahkan ke ${root.name}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun createFolderWithSelection(items: List<File>, name: String) {
        val n = name.trim()
        if (!isValidFileName(n)) { Toast.makeText(context, tr("Nama folder tidak valid"), Toast.LENGTH_SHORT).show(); return }
        val folder = uniqueFile(activeTab.dir, n, "")
        if (!folder.mkdir()) { Toast.makeText(context, tr("Gagal membuat folder"), Toast.LENGTH_SHORT).show(); return }
        executePasteWithConflict(FileClipboard(items, ClipboardAction.MOVE), folder, ConflictChoice.KEEP_BOTH)
    }

    fun extractSmart(archive: File) {
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            busyMessage = "Mengekstrak ${archive.name}..."; busyProgress = null
            var ok = false
            var needsPassword = false
            try {
                val (entries, locked) = listArchiveEntries(archive, null)
                if (locked) {
                    needsPassword = true
                } else {
                    val roots = entries.map { it.name.trim('/').substringBefore('/') }.filter { it.isNotEmpty() }.distinct()
                    val parent = archive.parentFile ?: activeTab.dir
                    // Satu item tingkat atas -> ekstrak langsung; selain itu buat folder baru (kecuali bentrok nama)
                    val dest = if (roots.size == 1 && !File(parent, roots.first()).exists()) parent else extractDestFor(parent, archive)
                    ok = extractArchive(archive, dest, null)
                }
            } finally {
                withContext(NonCancellable) {
                    if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    if (needsPassword) {
                        archiveToOpen = archive
                        Toast.makeText(context, tr("Arsip terkunci password"), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, if (ok) "Berhasil diekstrak" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show()
                    }
                    refreshTrigger++
                }
            }
        }
    }

    fun compressSevenZip(targets: List<File>) {
        if (targets.isEmpty()) return
        val out = uniqueFile(activeTab.dir, if (targets.size == 1) targets.first().nameWithoutExtension.ifEmpty { "archive" } else "archive", ".7z")
        activeJob = scope.launch {
            val self = coroutineContext[Job]
            busyMessage = "Mengompres ke ${out.name}..."; busyProgress = 0f
            val ok = try {
                compressToSevenZip(targets, out) { p, n -> scope.launch(Dispatchers.Main) { busyProgress = p; busyMessage = "Mengompres: $n" } }
            } finally {
                if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
            }
            Toast.makeText(context, if (ok) "Berhasil dibuat: ${out.name}" else "Gagal mengompres file", Toast.LENGTH_SHORT).show()
            if (ok) { selectedFiles = emptySet(); refreshTrigger++ }
        }
    }

    fun pasteIntoFolder(folder: File) {
        clipboard?.let { executePasteWithConflict(it, folder, ConflictChoice.KEEP_BOTH) }
    }

    fun openFolderInNewTab(dir: File) {
        focusManager.clearFocus()
        val nt = ExplorerTab(id = nextTabId++, isHome = false, isRecycleBin = false, dir = dir)
        tabs = tabs + nt; activeTabId = nt.id; selectedFiles = emptySet(); itemBounds.clear()
    }

    fun openFolderInOtherPane(dir: File) {
        secondaryDir = dir; secondarySearchQuery = ""; splitViewEnabled = true
    }

    fun duplicateActiveTab() {
        val nt = activeTab.copy(id = nextTabId++)
        tabs = tabs + nt; activeTabId = nt.id; selectedFiles = emptySet(); itemBounds.clear()
    }

    fun reopenClosedTab() {
        val t = closedTabs.lastOrNull()
        if (t == null) { Toast.makeText(context, tr("Tidak ada tab yang baru ditutup"), Toast.LENGTH_SHORT).show(); return }
        closedTabs = closedTabs.dropLast(1)
        val nt = t.copy(id = nextTabId++)
        tabs = tabs + nt; activeTabId = nt.id; selectedFiles = emptySet(); itemBounds.clear()
    }

    fun closeOtherTabs() {
        val keep = activeTab
        val others = tabs.filter { it.id != keep.id }
        if (others.isEmpty()) return
        closedTabs = (closedTabs + others).takeLast(10)
        tabs = listOf(keep); selectedFiles = emptySet(); itemBounds.clear()
    }

    fun closeTabsToRight() {
        val idx = tabs.indexOfFirst { it.id == activeTab.id }
        val right = tabs.drop(idx + 1)
        if (right.isEmpty()) return
        closedTabs = (closedTabs + right).takeLast(10)
        tabs = tabs.take(idx + 1)
    }

    fun setAsWallpaper(file: File, lockScreen: Boolean) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    FileInputStream(file).use { input ->
                        val wm = WallpaperManager.getInstance(context)
                        wm.setStream(input, null, true, if (lockScreen) WallpaperManager.FLAG_LOCK else WallpaperManager.FLAG_SYSTEM)
                    }
                    true
                } catch (_: Exception) { false }
            }
            Toast.makeText(context, if (ok) (if (lockScreen) "Layar kunci diganti" else "Wallpaper diganti") else "Gagal mengatur wallpaper", Toast.LENGTH_SHORT).show()
        }
    }

    fun goToPath(raw: String) {
        val t = raw.trim().trim('"')
        if (t.isEmpty()) return
        val f = if (t.startsWith("/")) File(t) else File(activeTab.dir, t)
        val parent = f.parentFile
        when {
            f.isDirectory -> navigateTo(false, f, false)
            f.isFile && parent != null -> { navigateTo(false, parent, false); selectedFiles = setOf(f) }
            else -> Toast.makeText(context, tr("Path tidak ditemukan"), Toast.LENGTH_SHORT).show()
        }
    }

    fun performRedo() {
        val action = redoStack.lastOrNull()
        if (action == null) { Toast.makeText(context, tr("Tidak ada aksi untuk di-redo"), Toast.LENGTH_SHORT).show(); return }
        redoStack = redoStack.dropLast(1)
        var applied = false
        when (action) {
            is UndoAction.Rename -> if (action.oldFile.exists() && !action.newFile.exists() && action.oldFile.renameTo(action.newFile)) applied = true
            is UndoAction.BatchRename -> {
                var ok = 0
                action.pairs.forEach { (o, n) -> if (o.exists() && !n.exists() && o.renameTo(n)) ok++ }
                applied = ok > 0
            }
            is UndoAction.Move -> {
                var ok = 0
                action.moves.forEach { (o, m) -> if (o.exists() && !m.exists() && o.renameTo(m)) ok++ }
                applied = ok > 0
            }
            is UndoAction.DeleteToBin -> {
                val updated = trashEntries.toMutableList()
                var ok = 0
                action.entries.forEach { e ->
                    val orig = File(e.originalPath)
                    val bin = File(e.trashFilePath)
                    if (orig.exists() && !bin.exists()) {
                        bin.parentFile?.mkdirs()
                        if (orig.renameTo(bin)) { if (updated.none { it.id == e.id }) updated.add(e); ok++ }
                    }
                }
                if (ok > 0) { trashEntries = updated; saveTrashEntries(context, updated); applied = true }
            }
        }
        if (applied) {
            undoStack = (undoStack + action).takeLast(15)
            refreshTrigger++
            Toast.makeText(context, tr("Redo berhasil"), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, tr("Redo gagal (file sudah berubah)"), Toast.LENGTH_SHORT).show()
        }
    }

    fun openNewWindow(dir: File?) {
        val target = dir ?: if (!activeTab.isHome && !activeTab.isRecycleBin) activeTab.dir else rootDir
        val i = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_DIR
            putExtra(EXTRA_OPEN_DIR, target.absolutePath)
            putExtra(EXTRA_NEW_WINDOW, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        }
        try { context.startActivity(i) } catch (_: Exception) {
            Toast.makeText(context, tr("Tidak dapat membuka jendela baru"), Toast.LENGTH_SHORT).show()
        }
    }

    fun pinFolderShortcut(dir: File) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            Toast.makeText(context, tr("Launcher tidak mendukung pintasan di layar utama"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            ShortcutManagerCompat.requestPinShortcut(context, buildFolderShortcut(context, dir, "pin:" + dir.absolutePath), null)
        } catch (_: Exception) {
            Toast.makeText(context, tr("Gagal membuat pintasan"), Toast.LENGTH_SHORT).show()
        }
    }

    /** Tentukan MIME type akurat agar drag lintas aplikasi (WhatsApp, Chrome/GitHub, dll.) menerima semua jenis file. */
    fun resolveDragMimeType(file: File): String {
        val ext = file.extension.lowercase()
        val mapped = when (ext) {
            "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "c", "cpp", "h", "hpp",
            "cs", "go", "rs", "php", "rb", "swift", "sql", "sh", "bat", "ps1", "ini",
            "cfg", "conf", "toml", "yaml", "yml", "gradle", "pro", "properties", "md",
            "log", "env", "txt" -> "text/plain"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "xml", "svg" -> if (ext == "svg") "image/svg+xml" else "text/xml"
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "zip" -> "application/zip"
            "rar" -> "application/x-rar-compressed"
            "7z" -> "application/x-7z-compressed"
            "tar" -> "application/x-tar"
            "gz", "tgz" -> "application/gzip"
            "apk" -> "application/vnd.android.package-archive"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "mkv" -> "video/x-matroska"
            else -> null
        }
        return mapped
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    /** Mulai drag sistem (lintas aplikasi). Hanya file; folder tidak bisa diberikan lewat URI. */
    fun startSystemDrag(files: List<File>): Boolean {
        val validFiles = files.filter { it.isFile && it.exists() }
        if (validFiles.isEmpty()) return false
        return try {
            val uris = validFiles.map { FileProvider.getUriForFile(context, "${context.packageName}.provider", it) }
            val mimeTypes = LinkedHashSet<String>()
            validFiles.forEach { f ->
                mimeTypes.add(resolveDragMimeType(f))
            }
            // Pastikan selalu ada MIME fallback agar browser/GitHub & WhatsApp tidak menolak file
            mimeTypes.add("*/*")
            val desc = android.content.ClipDescription(
                if (validFiles.size == 1) validFiles.first().name else "${validFiles.size} file",
                mimeTypes.toTypedArray()
            )
            val clip = ClipData(desc, ClipData.Item(uris.first()))
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            val label = android.widget.TextView(context).apply {
                text = if (validFiles.size == 1) validFiles.first().name else "${validFiles.size} file"
                setPadding(24, 14, 24, 14)
                textSize = 13f
                setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(0xCC1E88E5.toInt())
                measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                layout(0, 0, measuredWidth, measuredHeight)
            }
            hostView.startDragAndDrop(
                clip,
                View.DragShadowBuilder(label),
                DRAG_OUT_TOKEN,
                View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal menyeret file: ${e.message ?: "tidak didukung"}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun hint(a: ShortcutAction): String = bindingLabel(keyBindings[a] ?: a.default)

    val inFolderNow = !activeTab.isHome && !activeTab.isRecycleBin
    val selNow = selectedFiles.toList()
    val paletteCommands = listOf(
        PaletteCmd(tr("Undo"), hint(ShortcutAction.UNDO), undoStack.isNotEmpty()) { performUndo() },
        PaletteCmd(tr("Redo"), hint(ShortcutAction.REDO), redoStack.isNotEmpty()) { performRedo() },
        PaletteCmd(tr("Salin path"), hint(ShortcutAction.COPY_PATH), selNow.isNotEmpty()) { copyPathToClipboard(selNow, false) },
        PaletteCmd(tr("Salin path dengan tanda kutip"), "", selNow.isNotEmpty()) { copyPathToClipboard(selNow, true) },
        PaletteCmd(tr("Pergi ke path..."), hint(ShortcutAction.GO_TO_PATH)) { goToPathText = activeTab.dir.absolutePath; showGoToPath = true },
        PaletteCmd(tr("Hitung ukuran folder"), "", inFolderNow) {
            val dirs = selNow.filter { it.isDirectory }
            calculateFolderSizes(if (dirs.isNotEmpty()) dirs else displayedFiles.filter { it.isDirectory })
        },
        PaletteCmd(tr("Folder baru dari item terpilih"), hint(ShortcutAction.FOLDER_FROM_SELECTION), inFolderNow && selNow.isNotEmpty()) { folderFromSelectionTargets = selNow; folderFromSelectionName = "Folder baru" },
        PaletteCmd(tr("Ratakan folder (flatten)"), "", inFolderNow && selNow.size == 1 && selNow.first().isDirectory) { flattenTarget = selNow.first() },
        PaletteCmd(tr("Ekstrak pintar (smart)"), hint(ShortcutAction.SMART_EXTRACT), selNow.size == 1 && isArchiveFile(selNow.first())) { extractSmart(selNow.first()) },
        PaletteCmd(tr("Kompres ke 7z"), "", inFolderNow && selNow.isNotEmpty()) { compressSevenZip(selNow) },
        PaletteCmd(tr("Kompres dengan enkripsi / split..."), "", inFolderNow && selNow.isNotEmpty()) {
            compressTargetFiles = selNow
            compressZipName = if (selNow.size == 1) selNow.first().nameWithoutExtension else "archive"
            showCompressDialog = true
        },
        PaletteCmd(tr("Akses Android/data & obb (Shizuku)"), "") { showShizukuBrowser = true },
        PaletteCmd(tr("Wi-Fi File Server (HP ↔ PC)"), "") { showWifiServerDialog = true },
        PaletteCmd(tr("Tambah Server FTP / FTPS"), "") { editingFtpServer = null; showFtpConfigDialog = true },
        PaletteCmd(tr("Akses Android/data & obb (SAF)"), "") {
            safGrants = loadSafGrants(context)
            if (activeSafGrant == null) {
                activeSafGrant = safGrants.firstOrNull()
                activeSafGrant?.let { safPathStack = listOf(it.label to it.uri) }
            }
            showSafBrowserDialog = true
        },
        PaletteCmd(tr("Tampilkan item bertag"), "", inFolderNow) { searchQuery = "tag:"; showSearchBarCompact = true },
        PaletteCmd(tr("Tag: beri tag pada item terpilih"), "", selNow.isNotEmpty()) { tagTargets = selNow },
        PaletteCmd(tr("Tab: duplikat tab ini"), "") { duplicateActiveTab() },
        PaletteCmd(tr("Tab: buka kembali tab yang ditutup"), hint(ShortcutAction.REOPEN_TAB), closedTabs.isNotEmpty()) { reopenClosedTab() },
        PaletteCmd(tr("Tab: tutup tab lain"), "", tabs.size > 1) { closeOtherTabs() },
        PaletteCmd(tr("Tab: tutup tab di sebelah kanan"), "", tabs.indexOfFirst { it.id == activeTab.id } < tabs.size - 1) { closeTabsToRight() },
        PaletteCmd(tr("Pilih semua"), hint(ShortcutAction.SELECT_ALL), inFolderNow) { selectedFiles = displayedFiles.toSet() },
        PaletteCmd(tr("Kosongkan pilihan"), "Esc", selNow.isNotEmpty()) { selectedFiles = emptySet() },
        PaletteCmd(tr("Balik pilihan"), "", inFolderNow) {
            val cur = selectedFiles.map { it.absolutePath }.toSet()
            selectedFiles = displayedFiles.filter { it.absolutePath !in cur }.toSet()
        },
        PaletteCmd(tr("Refresh"), hint(ShortcutAction.REFRESH)) { refreshTrigger++ },
        PaletteCmd(tr("Panel pratinjau"), hint(ShortcutAction.TOGGLE_PREVIEW), inFolderNow) { showPreviewPane = !showPreviewPane; if (showPreviewPane) showDetailsPane = false },
        PaletteCmd(tr("Panel detail"), "", inFolderNow) { showDetailsPane = !showDetailsPane; if (showDetailsPane) showPreviewPane = false },
        PaletteCmd(tr("Split pane"), "") { splitViewEnabled = !splitViewEnabled },
        PaletteCmd(tr("Tampilkan item tersembunyi"), "") { showHiddenItems = !showHiddenItems },
        PaletteCmd(tr("Analisis penyimpanan"), "") { startStorageAnalysis() },
        PaletteCmd(tr("Pengaturan"), hint(ShortcutAction.SETTINGS)) { showSettings = true },
        PaletteCmd(tr("Jendela baru"), hint(ShortcutAction.NEW_WINDOW)) { openNewWindow(null) },
        PaletteCmd(tr("Buka folder terpilih di jendela baru"), "", selNow.size == 1 && selNow.first().isDirectory) { openNewWindow(selNow.first()) },
        PaletteCmd(tr("Pasang pintasan folder ini ke layar utama"), "", inFolderNow) { pinFolderShortcut(activeTab.dir) },
        PaletteCmd(tr("Properti item terpilih"), hint(ShortcutAction.PROPERTIES), selNow.size == 1) { propertiesTarget = selNow.first() },
        PaletteCmd(tr("Jadikan wallpaper"), "", selNow.size == 1 && isImageFile(selNow.first())) { setAsWallpaper(selNow.first(), false) },
        PaletteCmd(tr("Jadikan layar kunci"), "", selNow.size == 1 && isImageFile(selNow.first())) { setAsWallpaper(selNow.first(), true) }
    ) + GroupBy.values().map { g -> PaletteCmd("${tr("Kelompokkan")}: ${tr(g.label)}", "", inFolderNow) { groupBy = g } } +
        FoldersMode.values().map { m -> PaletteCmd("${tr("Urutan folder")}: ${tr(m.label)}", "", inFolderNow) { foldersMode = m } }

    // Aksi tambahan untuk menu konteks item (dibaca FileContextDropdown lewat CompositionLocal)
    val fileActionsProvider: (File) -> List<Pair<String, () -> Unit>> = { f ->
        val targets = if (selectedFiles.size > 1 && selectedFiles.any { it.absolutePath == f.absolutePath }) selectedFiles.toList() else listOf(f)
        val list = mutableListOf<Pair<String, () -> Unit>>()
        list.add(tr("Tag...") to { tagTargets = targets })
        list.add(tr("Salin path") to { copyPathToClipboard(targets, false) })
        list.add(tr("Salin path (dengan kutip)") to { copyPathToClipboard(targets, true) })
        if (f.isDirectory) {
            list.add(tr("Buka di tab baru") to { openFolderInNewTab(f) })
            list.add(tr("Buka di panel lain") to { openFolderInOtherPane(f) })
            list.add(tr("Buka di jendela baru") to { openNewWindow(f) })
            list.add(tr("Pasang pintasan ke layar utama") to { pinFolderShortcut(f) })
            list.add(tr("Hitung ukuran folder") to { calculateFolderSizes(targets.filter { it.isDirectory }) })
            if (clipboard != null) list.add(tr("Tempel ke dalam folder ini") to { pasteIntoFolder(f) })
            list.add(tr("Ratakan folder (flatten)") to { flattenTarget = f })
        }
        list.add(tr("Folder baru dari item terpilih") to { folderFromSelectionTargets = targets; folderFromSelectionName = "Folder baru" })
        if (isArchiveFile(f)) list.add(tr("Ekstrak pintar") to { extractSmart(f) })
        list.add(tr("Kompres ke 7z") to { compressSevenZip(targets) })
        if (isImageFile(f)) {
            list.add(tr("Jadikan wallpaper") to { setAsWallpaper(f, false) })
            list.add(tr("Jadikan layar kunci") to { setAsWallpaper(f, true) })
        }
        list
    }

    fun runShortcutAction(a: ShortcutAction, editing: Boolean, inFolder: Boolean): Boolean {
        val sel = selectedFiles
        return when (a) {
            ShortcutAction.PALETTE -> { paletteQuery = ""; showPalette = true; true }
            ShortcutAction.UNDO -> if (!editing) { performUndo(); true } else false
            ShortcutAction.REDO -> if (!editing) { performRedo(); true } else false
            ShortcutAction.REOPEN_TAB -> { reopenClosedTab(); true }
            ShortcutAction.COPY_PATH -> if (sel.isNotEmpty() && !editing) { copyPathToClipboard(sel.toList(), false); true } else false
            ShortcutAction.FOLDER_FROM_SELECTION ->
                if (inFolder && sel.isNotEmpty() && !editing) { folderFromSelectionTargets = sel.toList(); folderFromSelectionName = "Folder baru"; true } else false
            ShortcutAction.SMART_EXTRACT ->
                if (sel.size == 1 && isArchiveFile(sel.first()) && !editing) { extractSmart(sel.first()); true } else false
            ShortcutAction.GO_TO_PATH -> if (!editing) { goToPathText = activeTab.dir.absolutePath; showGoToPath = true; true } else false
            ShortcutAction.TOGGLE_PREVIEW ->
                if (sel.size == 1 && inFolder && !editing) { showPreviewPane = !showPreviewPane; if (showPreviewPane) showDetailsPane = false; true } else false
            ShortcutAction.FIND -> if (inFolder) { showSearchBarCompact = true; try { searchFocusRequester.requestFocus() } catch (_: Exception) {}; true } else false
            ShortcutAction.SELECT_ALL -> if (inFolder && !editing) { selectedFiles = displayedFiles.toSet(); true } else false
            ShortcutAction.COPY ->
                if (sel.isNotEmpty() && !editing) {
                    clipboard = FileClipboard(sel.toList(), ClipboardAction.COPY)
                    Toast.makeText(context, "${sel.size} item disalin", Toast.LENGTH_SHORT).show(); true
                } else false
            ShortcutAction.CUT ->
                if (sel.isNotEmpty() && !editing) {
                    clipboard = FileClipboard(sel.toList(), ClipboardAction.MOVE)
                    Toast.makeText(context, "${sel.size} item dipotong", Toast.LENGTH_SHORT).show(); true
                } else false
            ShortcutAction.PASTE -> {
                val c = clipboard
                if (c != null && inFolder && !editing) { executePasteWithConflict(c); true } else false
            }
            ShortcutAction.NEW_TAB -> { openNewTab(); true }
            ShortcutAction.CLOSE_TAB -> if (tabs.size > 1) { closeActiveTab(); true } else false
            ShortcutAction.DELETE -> if (sel.isNotEmpty() && inFolder && !editing) { filesToDelete = sel.toList(); true } else false
            ShortcutAction.RENAME ->
                if (sel.size == 1 && inFolder && !editing) { val f = sel.first(); fileToRename = f; renameText = f.name; true } else false
            ShortcutAction.PROPERTIES -> if (sel.size == 1 && inFolder && !editing) { propertiesTarget = sel.first(); true } else false
            ShortcutAction.REFRESH -> { refreshTrigger++; true }
            ShortcutAction.BACK -> { goBack(); true }
            ShortcutAction.FORWARD -> { goForward(); true }
            ShortcutAction.UP -> { goUp(); true }
            ShortcutAction.NEW_WINDOW -> { openNewWindow(null); true }
            ShortcutAction.SETTINGS -> { showSettings = true; true }
        }
    }

    // Shortcut keyboard: tombol bisa diubah di Pengaturan (Esc dan Ctrl+Shift+Z bersifat tetap).
    val onShortcutKey: (KeyEvent) -> Boolean = shortcut@{ keyEvent ->
        isCtrlDown = keyEvent.isCtrlPressed; isShiftDown = keyEvent.isShiftPressed
        if (keyEvent.type != KeyEventType.KeyDown) return@shortcut false
        // Abaikan auto-repeat supaya menahan Ctrl+V tidak menempel berkali-kali
        if (keyEvent.nativeKeyEvent.repeatCount > 0) return@shortcut false
        val ctrl = keyEvent.isCtrlPressed; val alt = keyEvent.isAltPressed
        // Saat mengetik di kolom pencarian, Ctrl+C/X/V/A/Z, Delete & F2 harus mengedit teks, bukan file
        val editing = textInputFocused
        val inFolder = !activeTab.isHome && !activeTab.isRecycleBin
        val dialogOpen = showPalette || showGoToPath || folderFromSelectionTargets.isNotEmpty() || flattenTarget != null ||
            tagTargets.isNotEmpty() || showSettings || capturingAction != null
        if (dialogOpen) return@shortcut false
        val pressed = KeyBinding(keyEvent.nativeKeyEvent.keyCode, ctrl, keyEvent.isShiftPressed, alt)
        val bound = keyBindings.entries.firstOrNull { it.value == pressed }?.key
        when {
            bound != null && runShortcutAction(bound, editing, inFolder) -> true
            // Alias bawaan (tidak bisa diubah)
            ctrl && keyEvent.isShiftPressed && keyEvent.key == Key.Z && !editing -> { performRedo(); true }
            keyEvent.key == Key.Escape && (selectedFiles.isNotEmpty() || editing) -> { selectedFiles = emptySet(); focusManager.clearFocus(); true }
            else -> false
        }
    }
    val latestShortcutHandler by rememberUpdatedState(onShortcutKey)
    val latestDropDir by rememberUpdatedState(if (!activeTab.isHome && !activeTab.isRecycleBin) activeTab.dir else null)
    DisposableEffect(activity) {
        val host = activity as? MainActivity
        host?.shortcutHandler = { latestShortcutHandler(it) }
        host?.dropTargetDirProvider = { latestDropDir }
        onDispose { host?.shortcutHandler = null; host?.dropTargetDirProvider = null }
    }

    // Folder dari pintasan launcher / jendela baru
    LaunchedEffect(incomingDir) {
        val p = incomingDir
        if (p != null) {
            val d = File(p)
            if (!isSecondaryWindow && d.isDirectory) navigateTo(false, d, false)
            onIncomingDirHandled()
        }
    }

    CompositionLocalProvider(LocalFileActions provides fileActionsProvider, LocalFileTags provides fileTags, LocalFolderSizes provides folderSizes) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().focusRequester(rootFocusRequester).focusable()
    ) {
        val isCompact = maxWidth < 700.dp

        @Composable
        fun MainScaffoldBody() {
            Column(modifier = Modifier.fillMaxSize().background(sidebarBg)) {
                // 1. TAB BAR
                Row(modifier = Modifier.fillMaxWidth().background(sidebarBg).padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isCompact) IconButton(onClick = { focusManager.clearFocus(); scope.launch { drawerState.open() } }, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.Menu, contentDescription = tr("Menu"), modifier = Modifier.size(20.dp)) }
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        LazyRow(modifier = Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            items(tabs, key = { it.id }) { tab ->
                                val isSelected = tab.id == activeTab.id
                                val tabTitle = when { tab.isThisDevice -> s.thisDevice; tab.isHome -> s.quickAccess; tab.isRecycleBin -> s.recycleBin; tab.dir == rootDir -> "Internal"; else -> tab.dir.name }
                                Surface(
                                    color = if (isSelected) cardBg else Color.Transparent,
                                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                                    border = if (isSelected) BorderStroke(1.dp, borderColor) else null,
                                    modifier = Modifier.height(34.dp).widthIn(min = 100.dp, max = 180.dp).clickable { focusManager.clearFocus(); activeTabId = tab.id; searchQuery = ""; showSearchBarCompact = false; selectedFiles = emptySet(); itemBounds.clear() }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(when { tab.isThisDevice -> Icons.Rounded.Computer; tab.isHome -> Icons.Rounded.Star; tab.isRecycleBin -> Icons.Rounded.DeleteOutline; else -> Icons.Rounded.Folder }, contentDescription = null, tint = when { tab.isThisDevice -> accentBlue; tab.isHome -> Color(0xFFFFC107); tab.isRecycleBin -> Color(0xFFE53935); else -> Color(0xFFFFCA28) }, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tabTitle, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        if (tabs.size > 1) IconButton(onClick = { closedTabs = (closedTabs + tab).takeLast(10); val r = tabs.filter { it.id != tab.id }; tabs = r; if (activeTabId == tab.id) activeTabId = r.last().id; selectedFiles = emptySet(); itemBounds.clear() }, modifier = Modifier.size(20.dp)) { Icon(Icons.Rounded.Close, contentDescription = tr("Close Tab"), modifier = Modifier.size(13.dp)) }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(onClick = { openNewTab() }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, contentDescription = tr("New Tab"), modifier = Modifier.size(18.dp)) }
                    }
                    IconButton(onClick = { startStorageAnalysis() }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.PieChart, contentDescription = tr("Storage Analysis"), modifier = Modifier.size(18.dp)) }
                    IconButton(onClick = onToggleTheme, modifier = Modifier.size(32.dp)) { Icon(if (isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, contentDescription = tr("Theme"), modifier = Modifier.size(18.dp)) }
                }

                // 2. ADDRESS BAR & WINDOWS 11 COMMAND BAR
                Surface(color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { goBack() }, enabled = !activeTab.isHome || showCloudDriveDialog || activeSmbServer != null, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowBack, contentDescription = tr("Back"), modifier = Modifier.size(17.dp)) }
                            if (!isCompact) {
                                IconButton(onClick = { goForward() }, enabled = activeTab.forwardStack.isNotEmpty(), modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowForward, contentDescription = tr("Forward"), modifier = Modifier.size(17.dp)) }
                                IconButton(onClick = { goUp() }, enabled = !showCloudDriveDialog && activeSmbServer == null && !activeTab.isHome && !activeTab.isRecycleBin && !activeTab.isThisDevice && activeTab.dir.absolutePath != rootDir.absolutePath, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowUpward, contentDescription = tr("Up"), modifier = Modifier.size(17.dp)) }
                                IconButton(onClick = { focusManager.clearFocus(); refreshTrigger++ }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh"), modifier = Modifier.size(17.dp)) }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(color = windowBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, borderColor), modifier = Modifier.weight(1f).height(34.dp)) {
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (activeTab.isThisDevice && !showCloudDriveDialog && activeSmbServer == null) {
                                        BreadcrumbChip(s.thisDevice) { navigateTo(false, rootDir, false, isThisDevice = true) }
                                    } else {
                                        BreadcrumbChip(s.quickAccess) { navigateTo(true, rootDir, false) }
                                    }
                                    if (showCloudDriveDialog) { Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)); BreadcrumbChip(s.googleDrive) {} }
                                    else if (activeSmbServer != null) {
                                        Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                        BreadcrumbChip(s.network) {}
                                        Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                        BreadcrumbChip(activeSmbServer!!.name) {}
                                    }
                                    else if (activeTab.isRecycleBin) { Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)); BreadcrumbChip(s.recycleBin) {} }
                                    else if (!activeTab.isHome && !activeTab.isThisDevice) {
                                        Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                        val baseDrive = availableDrives.firstOrNull { isUnderDir(activeTab.dir, it.dir) } ?: DriveItem("Internal Storage", rootDir, true)
                                        BreadcrumbChip(if (baseDrive.isInternal) "Storage" else baseDrive.label) { navigateTo(false, baseDrive.dir, false) }
                                        val rel = activeTab.dir.absolutePath.removePrefix(baseDrive.dir.absolutePath).trim('/')
                                        if (rel.isNotEmpty() && isUnderDir(activeTab.dir, baseDrive.dir)) {
                                            var built = baseDrive.dir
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
                                                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester).onFocusChanged { textInputFocused = it.isFocused }
                                                )
                                            }
                                            if (searchQuery.isNotEmpty()) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = tr("Clear search"),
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
                                        Icon(if (showSearchBarCompact) Icons.Rounded.SearchOff else Icons.Rounded.Search, contentDescription = tr("Search"), modifier = Modifier.size(18.dp))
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
                                if (selectedFiles.isNotEmpty()) shareFiles(selectedFiles.toList())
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
                            groupBy = groupBy,
                            foldersMode = foldersMode,
                            canRedo = redoStack.isNotEmpty(),
                            onSelectGroup = { groupBy = it },
                            onSelectFoldersMode = { foldersMode = it },
                            onRedo = { performRedo() },
                            onOpenPalette = { paletteQuery = ""; showPalette = true },
                            onOpenSettings = { showSettings = true },
                            onNewWindow = { openNewWindow(null) },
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
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).focusRequester(searchFocusRequester).onFocusChanged { textInputFocused = it.isFocused }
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
                                        // Layar sentuh: tidak ada drag & drop / seleksi blok (hanya mouse).
                                        if (down.type != PointerType.Mouse) return@awaitEachGesture
                                        if (currentEvent.buttons.isSecondaryPressed) {
                                            return@awaitEachGesture
                                        }
                                        val startRoot = down.position + containerOffsetInRoot
                                        val filesNow = currentDisplayedFiles
                                        val selectedNow = currentSelectedFiles
                                        val hitItem = filesNow.firstOrNull { f -> itemBounds[f]?.contains(startRoot) == true }
                                        if (hitItem != null && (down.type != PointerType.Mouse || currentEvent.buttons.isPrimaryPressed)) {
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
                                                        if (target == null || !target.isDirectory) {
                                                            // Dilepas di area kosong: pindahkan ke folder yang sedang terbuka (mis. setelah folder dibuka otomatis).
                                                            val dir = currentActiveDir
                                                            val toMoveHere = draggingFiles.filter { it.parentFile?.absolutePath != dir.absolutePath && it.absolutePath != dir.absolutePath }
                                                            if (toMoveHere.isNotEmpty()) executePasteWithConflict(FileClipboard(toMoveHere, ClipboardAction.MOVE), dir, ConflictChoice.KEEP_BOTH)
                                                        }
                                                        event.changes.forEach { it.consume() }; draggingFiles = emptyList(); hoveredDropFolder = null
                                                    }
                                                    break
                                                }
                                                val dist = (currentRoot - startRoot).getDistance()
                                                if (!isDraggingFile && dist > 24f) {
                                                    isDraggingFile = true
                                                    draggingFiles = if (hitItem in selectedNow) selectedNow.toList() else listOf(hitItem)
                                                }
                                                if (isDraggingFile) {
                                                    dragPointerInRoot = currentRoot
                                                    val sidebarHit = dropTargetBounds.entries.firstOrNull { it.value.contains(currentRoot) }?.key
                                                    val folderHit = currentDisplayedFiles.firstOrNull { f -> f.isDirectory && f !in draggingFiles && itemBounds[f]?.contains(currentRoot) == true }
                                                    hoveredDropFolder = sidebarHit ?: folderHit
                                                    // Kursor keluar dari jendela: serahkan ke drag sistem agar bisa dijatuhkan di aplikasi lain.
                                                    if (currentRoot.x < -6f || currentRoot.y < -6f || currentRoot.x > hostView.width + 6f || currentRoot.y > hostView.height + 6f) {
                                                        val outFiles = draggingFiles.filter { it.isFile }
                                                        if (outFiles.isNotEmpty()) {
                                                            draggingFiles = emptyList(); hoveredDropFolder = null
                                                            if (startSystemDrag(outFiles)) { change.consume(); break }
                                                        }
                                                    }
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
                                        TextButton(onClick = { executePasteWithConflict(FileClipboard(selectedFiles.toList(), ClipboardAction.COPY), secondaryDir, ConflictChoice.KEEP_BOTH) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(tr("Copy → Pane 2"), fontSize = 12.sp) }
                                        TextButton(onClick = { executePasteWithConflict(FileClipboard(selectedFiles.toList(), ClipboardAction.MOVE), secondaryDir, ConflictChoice.KEEP_BOTH) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(tr("Move → Pane 2"), fontSize = 12.sp) }
                                    }
                                }

                                if (showCloudDriveDialog) {
                                    val selectedSingleFile = selectedFiles.singleOrNull()?.takeIf { it.isFile }
                                    val targetDir = if (!activeTab.isHome && !activeTab.isRecycleBin && activeTab.dir.isDirectory && activeTab.dir.canWrite()) {
                                        activeTab.dir
                                    } else {
                                        File(rootDir, "Download").apply { mkdirs() }
                                    }
                                    GoogleDriveExplorerPane(
                                        account = googleDriveAccount,
                                        localTargetDir = targetDir,
                                        selectedLocalFile = selectedSingleFile,
                                        authSignalTick = googleDriveAuthTick,
                                        cardBg = cardBg,
                                        borderColor = borderColor,
                                        accentBlue = accentBlue,
                                        onRequestSignIn = onRequestGoogleDriveSignIn,
                                        onRequestConsent = onRequestGoogleDriveConsent,
                                        onSignedOut = onGoogleDriveSignedOut,
                                        onDownloaded = { refreshTrigger++ }
                                    )
                                } else if (activeSmbServer != null) {
                                    val smbTargetDir = if (!activeTab.isHome && !activeTab.isRecycleBin && !activeTab.isThisDevice && activeTab.dir.isDirectory && activeTab.dir.canWrite()) {
                                        activeTab.dir
                                    } else {
                                        File(rootDir, "Download").apply { mkdirs() }
                                    }
                                    SmbExplorerPane(
                                        server = activeSmbServer!!,
                                        localTargetDir = smbTargetDir,
                                        selectedLocalFiles = selectedFiles.toList(),
                                        cardBg = cardBg,
                                        borderColor = borderColor,
                                        accentBlue = accentBlue,
                                        onOpenLocalCachedFile = { cachedFile -> openFileSmart(cachedFile, listOf(cachedFile)) },
                                        onDownloadedToLocal = { refreshTrigger++ },
                                        onEditServerConfig = { srvToEdit -> editingSmbServer = srvToEdit },
                                        onDeleteServerConfig = { srvToDel ->
                                            smbServers = smbServers.filter { it.id != srvToDel.id }
                                            saveSmbServers(context, smbServers)
                                            if (activeSmbServer?.id == srvToDel.id) activeSmbServer = null
                                        },
                                        onClosePane = { activeSmbServer = null }
                                    )
                                } else if (activeTab.isThisDevice) {
                                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (isCompact) 14.dp else 20.dp)) {
                                        Text(
                                            "${s.folders} (${defaultPinnedItems.size})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                            modifier = Modifier.padding(bottom = 10.dp)
                                        )
                                        val folderCols = if (isCompact) 2 else 3
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            defaultPinnedItems.chunked(folderCols).forEach { rowItems ->
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    rowItems.forEach { item ->
                                                        val isSelected = selectedFiles.any { it.absolutePath == item.dir.absolutePath }
                                                        Surface(
                                                            color = if (isSelected) selectedBg else cardBg,
                                                            shape = RoundedCornerShape(8.dp),
                                                            border = BorderStroke(1.dp, if (isSelected) accentBlue else borderColor),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clickable {
                                                                    if (!item.dir.exists()) item.dir.mkdirs()
                                                                    navigateTo(false, item.dir, false)
                                                                }
                                                        ) {
                                                            Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                Icon(item.icon, contentDescription = null, tint = item.iconTint, modifier = Modifier.size(28.dp))
                                                                Spacer(modifier = Modifier.width(12.dp))
                                                                Text(item.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            }
                                                        }
                                                    }
                                                    if (rowItems.size < folderCols) repeat(folderCols - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(24.dp))

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "${s.devicesAndDrives} (${availableDrives.size})",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                            )
                                            TextButton(onClick = { startStorageAnalysis() }) {
                                                Icon(Icons.Rounded.PieChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(s.analyzeStorage, fontSize = 12.sp)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val driveCols = if (isCompact) 1 else 2
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            availableDrives.chunked(driveCols).forEach { driveRow ->
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    driveRow.forEach { drive ->
                                                        val info = remember(drive, refreshTrigger) { getStorageSummary(drive.dir) }
                                                        val isDriveSelected = selectedFiles.any { it.absolutePath == drive.dir.absolutePath }
                                                        val barColor = if (info.usedRatio >= 0.9f) Color(0xFFE53935) else accentBlue
                                                        var drivePointerType by remember { mutableStateOf(PointerType.Touch) }
                                                        @OptIn(ExperimentalFoundationApi::class)
                                                        Surface(
                                                            color = if (isDriveSelected) selectedBg else cardBg,
                                                            shape = RoundedCornerShape(8.dp),
                                                            border = BorderStroke(1.dp, if (isDriveSelected) accentBlue else borderColor),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .adaptiveItemPointer { drivePointerType = it }
                                                                .combinedClickable(
                                                                    onClick = { if (drivePointerType == PointerType.Mouse) selectedFiles = setOf(drive.dir) else navigateTo(false, drive.dir, false) },
                                                                    onDoubleClick = { navigateTo(false, drive.dir, false) }
                                                                )
                                                        ) {
                                                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                Icon(
                                                                    if (drive.isInternal) Icons.Rounded.Storage else Icons.Rounded.Usb,
                                                                    contentDescription = null,
                                                                    tint = if (drive.isInternal) Color(0xFF78909C) else Color(0xFF00897B),
                                                                    modifier = Modifier.size(36.dp)
                                                                )
                                                                Spacer(modifier = Modifier.width(14.dp))
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Row(
                                                                        modifier = Modifier.fillMaxWidth(),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                                    ) {
                                                                        Text(drive.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                                        Surface(
                                                                            color = (if (drive.isInternal) accentBlue else Color(0xFF00897B)).copy(alpha = 0.16f),
                                                                            shape = RoundedCornerShape(4.dp)
                                                                        ) {
                                                                            Text(
                                                                                if (drive.isInternal) s.internalBadge else s.externalBadge,
                                                                                fontSize = 9.sp,
                                                                                fontWeight = FontWeight.Bold,
                                                                                color = if (drive.isInternal) accentBlue else Color(0xFF00897B),
                                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                    if (!drive.isInternal) {
                                                                        Row(
                                                                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                                                            horizontalArrangement = Arrangement.End
                                                                        ) {
                                                                            TextButton(
                                                                                onClick = {
                                                                                    try {
                                                                                        context.startActivity(Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
                                                                                        Toast.makeText(context, s.ejectHint, Toast.LENGTH_LONG).show()
                                                                                    } catch (_: Exception) {
                                                                                        Toast.makeText(context, s.ejectHint, Toast.LENGTH_LONG).show()
                                                                                    }
                                                                                },
                                                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                                                modifier = Modifier.height(24.dp)
                                                                            ) {
                                                                                Icon(Icons.Rounded.Eject, contentDescription = s.eject, modifier = Modifier.size(13.dp))
                                                                                Spacer(modifier = Modifier.width(3.dp))
                                                                                Text(s.eject, fontSize = 10.sp)
                                                                            }
                                                                        }
                                                                    }
                                                                    Spacer(modifier = Modifier.height(7.dp))
                                                                    LinearProgressIndicator(
                                                                        progress = { info.usedRatio.coerceIn(0f, 1f) },
                                                                        color = barColor,
                                                                        trackColor = borderColor,
                                                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                                                    )
                                                                    Spacer(modifier = Modifier.height(5.dp))
                                                                    Text(
                                                                        String.format(s.freeOfFormat, info.freeText, info.totalText),
                                                                        fontSize = 11.sp,
                                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    if (driveRow.size < driveCols) repeat(driveCols - driveRow.size) { Spacer(modifier = Modifier.weight(1f)) }
                                                }
                                            }
                                        }
                                    }
                                } else if (activeTab.isHome) {
                                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (isCompact) 14.dp else 20.dp)) {
                                        CollapsibleSectionHeader(
                                            title = tr("Quick access"),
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
                                            title = tr("Favorites"),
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
                                                        tr("Belum ada item di Favorites. Pilih \"Add to Favorites\" dari menu item untuk menyematkannya di sini."),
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
                                                                Icon(Icons.Rounded.Star, contentDescription = tr("Remove from Favorites"), tint = Color(0xFFFFB300), modifier = Modifier.size(16.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(18.dp))
                                        CollapsibleSectionHeader(
                                            title = tr("Recent"),
                                            count = recentFolders.size + recentFiles.size,
                                            expanded = recentExpanded,
                                            onToggle = { recentExpanded = !recentExpanded }
                                        )
                                        if (recentExpanded) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            if (recentFolders.isNotEmpty()) {
                                                Text(tr("Recent folders"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 8.dp))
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
                                            Text(tr("Recent files"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 6.dp))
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
                                            Text(tr("Drives"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                                            TextButton(onClick = { startStorageAnalysis() }) { Icon(Icons.Rounded.PieChart, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(modifier = Modifier.width(4.dp)); Text(s.analyzeStorage, fontSize = 12.sp) }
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
                                                            Text(String.format(s.freeOfFormat, info.freeText, info.totalText), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (activeTab.isRecycleBin) {
                                    if (displayedTrash.isEmpty()) {
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), modifier = Modifier.size(64.dp)); Spacer(modifier = Modifier.height(10.dp)); Text(s.recycleBinEmpty, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
                                        }
                                    } else {
                                        LazyColumn(contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                            items(displayedTrash, key = { it.id }) { entry -> TrashItemRow(entry, cardBg, borderColor, { restoreFromRecycleBin(listOf(entry)) }, { deletePermanentlyFromBin(listOf(entry)) }) }
                                        }
                                    }
                                } else {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && isRestrictedAndroidPath(activeTab.dir)) {
                                        val info = restrictedTargetInfo(activeTab.dir)
                                        RestrictedFolderBanner(
                                            targetBucket = info?.first ?: "data",
                                            targetPackage = info?.second,
                                            grantCount = safGrants.size,
                                            shizukuInstalled = shizukuInstalled,
                                            onRequestSaf = {
                                                onRequestSafTree(buildSafTreeIntent(info?.first ?: "data", info?.second))
                                            },
                                            onRequestByPackage = {
                                                showSafPackageDialog = true
                                            },
                                            onOpenSafBrowser = {
                                                safGrants = loadSafGrants(context)
                                                if (activeSafGrant == null) {
                                                    activeSafGrant = safGrants.firstOrNull()
                                                    activeSafGrant?.let { safPathStack = listOf(it.label to it.uri) }
                                                }
                                                showSafBrowserDialog = true
                                            },
                                            onOpenShizuku = { showShizukuBrowser = true }
                                        )
                                    }
                                    if (isSearchingDeep || isLoadingAllPhotos) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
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
                                                items(displayedRows, key = { if (it is File) it.absolutePath else "hdr:" + (it as GroupHeader).title }, span = { row -> if (row is GroupHeader) GridItemSpan(maxLineSpan) else GridItemSpan(1) }) { row ->
                                                    if (row is GroupHeader) { GroupHeaderRow(row); return@items }
                                                    val file = row as File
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
                                                        onExtract = { activeJob = scope.launch { busyMessage = "Mengekstrak ${file.name}..."; busyProgress = null; val ok = extractArchive(file, extractDestFor(activeTab.dir, file), archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } },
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
                                                    Text(tr("Name"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(2.2f).clickable { sortOption = if (sortOption == SortOption.NAME_ASC) SortOption.NAME_DESC else SortOption.NAME_ASC })
                                                    Text(tr("Date modified"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.3f).clickable { sortOption = if (sortOption == SortOption.DATE_DESC) SortOption.DATE_ASC else SortOption.DATE_DESC })
                                                    Text(tr("Type"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.9f).clickable { sortOption = if (sortOption == SortOption.TYPE_ASC) SortOption.NAME_ASC else SortOption.TYPE_ASC })
                                                    Text(tr("Size"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.7f).clickable { sortOption = if (sortOption == SortOption.SIZE_DESC) SortOption.SIZE_ASC else SortOption.SIZE_DESC })
                                                }
                                                HorizontalDivider(color = borderColor)
                                                LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(if (compactView) 0.dp else 2.dp), modifier = Modifier.weight(1f)) {
                                                    items(displayedRows, key = { if (it is File) it.absolutePath else "hdr:" + (it as GroupHeader).title }) { row ->
                                                    if (row is GroupHeader) { GroupHeaderRow(row); return@items }
                                                    val file = row as File
                                                        val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                        val isDropHover = hoveredDropFolder?.absolutePath == file.absolutePath
                                                        FileItemDetailsRow(file, displayNameFor(file), compactView, isSelected, isSelectionMode, isDropHover, file.isDirectory && isFolderPinned(file), isFavorite(file), selectedBg, { itemBounds[file] = it }, { handleMouseSelection(file, displayedFiles) }, { toggleFileSelection(file) }, { openFileSmart(file, displayedFiles) }, { openTextEditor(file) }, { toggleFavorite(file) }, { focusManager.clearFocus(); showBgMenu = false; if (file !in selectedFiles) selectedFiles = setOf(file) }, { togglePinFolder(file) }, { activeJob = scope.launch { busyMessage = "Mengekstrak ${file.name}..."; busyProgress = null; val ok = extractArchive(file, extractDestFor(activeTab.dir, file), archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }, { val t = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file); compressTargetFiles = t; compressZipName = if (t.size == 1) t.first().nameWithoutExtension else "archive"; showCompressDialog = true }, { propertiesTarget = file; showPropertiesDialog = true }, { fileToRename = file; renameText = file.name }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.COPY) }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.MOVE) }, { filesToDelete = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file) })
                                                    }
                                                }
                                            }
                                        }
                                        else -> {
                                            val isContentMode = viewMode == ViewMode.CONTENT
                                            LazyColumn(contentPadding = PaddingValues(if (isCompact) 12.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (compactView) 2.dp else 4.dp), modifier = Modifier.weight(1f)) {
                                                items(displayedRows, key = { if (it is File) it.absolutePath else "hdr:" + (it as GroupHeader).title }) { row ->
                                                    if (row is GroupHeader) { GroupHeaderRow(row); return@items }
                                                    val file = row as File
                                                    val isSelected = selectedFiles.any { it.absolutePath == file.absolutePath }
                                                    val isDropHover = hoveredDropFolder?.absolutePath == file.absolutePath
                                                    FileItemRow(file, displayNameFor(file), compactView, isContentMode, isSelected, isSelectionMode, isDropHover, file.isDirectory && isFolderPinned(file), isFavorite(file), if (isSelected) selectedBg else cardBg, if (isDropHover || isSelected) accentBlue else borderColor, { itemBounds[file] = it }, { handleMouseSelection(file, displayedFiles) }, { toggleFileSelection(file) }, { openFileSmart(file, displayedFiles) }, { openTextEditor(file) }, { toggleFavorite(file) }, { focusManager.clearFocus(); showBgMenu = false; if (file !in selectedFiles) selectedFiles = setOf(file) }, { togglePinFolder(file) }, { activeJob = scope.launch { busyMessage = "Mengekstrak ${file.name}..."; busyProgress = null; val ok = extractArchive(file, extractDestFor(activeTab.dir, file), archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }, { val t = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file); compressTargetFiles = t; compressZipName = if (t.size == 1) t.first().nameWithoutExtension else "archive"; showCompressDialog = true }, { propertiesTarget = file; showPropertiesDialog = true }, { fileToRename = file; renameText = file.name }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.COPY) }, { clipboard = FileClipboard(if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file), ClipboardAction.MOVE) }, { filesToDelete = if (selectedFiles.size > 1 && file in selectedFiles) selectedFiles.toList() else listOf(file) })
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth().background(cardBg).padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    val statusText = when {
                                        draggingFiles.isNotEmpty() && hoveredDropFolder != null -> "Lepaskan untuk memindahkan ke \"${hoveredDropFolder!!.name}\" (tahan sebentar untuk membuka folder)"
                                        draggingFiles.isNotEmpty() -> "Menyeret ${draggingFiles.size} item... lepaskan di area kosong untuk memindahkan ke folder ini"
                                        activeTab.isRecycleBin -> "${displayedTrash.size} items di Recycle Bin"
                                        activeTab.isHome -> "Tap untuk membuka (Touch)  |  2x klik (Mouse)"
                                        selectedFiles.size > 1 -> "${displayedFiles.size} items  |  ${selectedFiles.size} dipilih"
                                        selectedFiles.size == 1 -> "${displayedFiles.size} items  |  ${selectedFiles.first().name}"
                                        else -> "${displayedFiles.size} items  |  ${tr(viewMode.label)}"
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
                            val localPos = dragPointerInRoot - containerOffsetInRoot
                            Surface(color = accentBlue, shape = RoundedCornerShape(8.dp), shadowElevation = 6.dp, modifier = Modifier.offset { IntOffset(localPos.x.roundToInt() + 14, localPos.y.roundToInt() - 28) }) {
                                Text(if (hoveredDropFolder != null) "Move → ${hoveredDropFolder!!.name}" else "Drag ${draggingFiles.size} item", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }

                        Box(modifier = Modifier.offset { bgMenuOffset }) {
                            DropdownMenu(expanded = showBgMenu, onDismissRequest = { showBgMenu = false; showSortSubmenu = false }) {
                                if (activeTab.isRecycleBin) {
                                    DropdownMenuItem(text = { Text(tr("Empty Recycle Bin"), color = Color(0xFFE53935)) }, leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFE53935)) }, enabled = trashEntries.isNotEmpty(), onClick = { showBgMenu = false; showEmptyBinDialog = true })
                                    HorizontalDivider()
                                } else if (!activeTab.isHome) {
                                    DropdownMenuItem(text = { Text(tr("New Folder")) }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) }, onClick = { showBgMenu = false; showNewFolderDialog = true })
                                    DropdownMenuItem(text = { Text(tr("New Text File")) }, leadingIcon = { Icon(Icons.Rounded.NoteAdd, contentDescription = null) }, onClick = { showBgMenu = false; showNewTextFileDialog = true })
                                    DropdownMenuItem(text = { Text(tr("Paste")) }, leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) }, enabled = clipboard != null, onClick = { showBgMenu = false; clipboard?.let { executePasteWithConflict(it) } })
                                    HorizontalDivider()
                                    DropdownMenuItem(text = { Text(if (showHiddenItems) "✓ Show hidden items" else "Show hidden items") }, leadingIcon = { Icon(Icons.Rounded.Visibility, contentDescription = null) }, onClick = { showBgMenu = false; showHiddenItems = !showHiddenItems })
                                    DropdownMenuItem(text = { Text(if (showSortSubmenu) "Sort by ▾" else "Sort by ▸") }, leadingIcon = { Icon(Icons.Rounded.Sort, contentDescription = null) }, onClick = { showSortSubmenu = !showSortSubmenu })
                                    if (showSortSubmenu) SortOption.values().forEach { opt -> DropdownMenuItem(text = { Text(if (sortOption == opt) "  ✓ ${tr(opt.label)}" else "     ${tr(opt.label)}", fontSize = 13.sp) }, onClick = { sortOption = opt; showSortSubmenu = false; showBgMenu = false }) }
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(text = { Text(tr("Refresh")) }, leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) }, onClick = { showBgMenu = false; refreshTrigger++ })
                                DropdownMenuItem(text = { Text(tr("Properties")) }, leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) }, onClick = { showBgMenu = false; propertiesTarget = null; showPropertiesDialog = true })
                            }
                        }
                    }

                    if (!isCompact && splitViewEnabled && !activeTab.isHome && !activeTab.isRecycleBin) {
                        Surface(color = windowBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.weight(0.9f).fillMaxHeight()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(modifier = Modifier.fillMaxWidth().background(cardBg).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { val p = secondaryDir.parentFile; if (p != null && p.exists()) { secondaryDir = p; secondarySearchQuery = "" } }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.ArrowUpward, contentDescription = tr("Up"), modifier = Modifier.size(16.dp)) }
                                    Text("Pane 2: ${secondaryDir.name.ifEmpty { secondaryDir.absolutePath }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
                                    if (clipboard != null) TextButton(onClick = { clipboard?.let { executePasteWithConflict(it, secondaryDir, ConflictChoice.KEEP_BOTH) } }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(tr("Paste Here"), fontSize = 11.sp) }
                                    IconButton(onClick = { splitViewEnabled = false }, modifier = Modifier.size(26.dp)) { Icon(Icons.Rounded.Close, contentDescription = tr("Close Split"), modifier = Modifier.size(15.dp)) }
                                }
                                OutlinedTextField(value = secondarySearchQuery, onValueChange = { secondarySearchQuery = it }, placeholder = { Text(tr("Search di Pane 2..."), fontSize = 11.sp) }, singleLine = true, leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(15.dp)) }, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).onFocusChanged { textInputFocused = it.isFocused })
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

                    if (!isCompact && !showCloudDriveDialog && activeSmbServer == null && !activeTab.isHome && !activeTab.isRecycleBin) {
                        if (showDetailsPane) {
                            DetailsPane(selectedFiles.singleOrNull(), cardBg, borderColor)
                        } else if (showPreviewPane) {
                            PreviewPane(selectedFiles.singleOrNull(), cardBg, borderColor) { openTextEditor(it, startInEditMode = false) }
                        }
                    }
                }
            }
        }

        if (isCompact) {
            ModalNavigationDrawer(drawerState = drawerState, drawerContent = { ModalDrawerSheet(modifier = Modifier.width(260.dp), drawerContainerColor = sidebarBg) { SidebarContent { scope.launch { drawerState.close() } } } }) { MainScaffoldBody() }
        } else MainScaffoldBody()
        if (dragInHover) {
            Box(
                modifier = Modifier.fillMaxSize().padding(6.dp)
                    .background(Color(0xFF0067C0).copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                    .border(2.dp, Color(0xFF0067C0), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Surface(color = Color(0xFF0067C0), shape = RoundedCornerShape(20.dp)) {
                    Text(
                        if (!activeTab.isHome && !activeTab.isRecycleBin) "Lepaskan untuk menyalin ke \"${activeTab.dir.name.ifEmpty { "Penyimpanan" }}\""
                        else "Buka sebuah folder dulu untuk menerima file",
                        color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
    }

    if (showAddServerDialog || editingSmbServer != null) {
        AddOrEditNetworkServerDialog(
            editingSmb = editingSmbServer,
            accentBlue = accentBlue,
            onDismiss = {
                showAddServerDialog = false
                editingSmbServer = null
            },
            onSaveSmb = { savedConfig ->
                val exists = smbServers.any { it.id == savedConfig.id }
                smbServers = if (exists) {
                    smbServers.map { if (it.id == savedConfig.id) savedConfig else it }
                } else {
                    smbServers + savedConfig
                }
                saveSmbServers(context, smbServers)
                showAddServerDialog = false
                editingSmbServer = null
                showCloudDriveDialog = false
                activeSmbServer = savedConfig
            },
            onSaveHttp = { name, url ->
                val srv = NetworkServer(System.currentTimeMillis().toString(), name, url)
                networkServers = networkServers + srv
                saveNetworkServers(context, networkServers)
                showAddServerDialog = false
                editingSmbServer = null
            }
        )
    }

    serverToBrowse?.let { srv ->
        AlertDialog(
            onDismissRequest = { serverToBrowse = null },
            title = { Text(srv.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(srv.url, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text(tr("Klik Unduh untuk mengambil file dari URL ini ke folder Download."), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    serverToBrowse = null
                    activeJob = scope.launch {
                        busyMessage = "Mengunduh dari ${srv.name}..."; busyProgress = null
                        val self = coroutineContext[Job]
                        val rawName = try {
                            java.net.URLDecoder.decode(srv.url.substringBefore('#').substringBefore('?').trimEnd('/').substringAfterLast('/'), "UTF-8")
                        } catch (_: Exception) { "" }
                        val safeName = if (isValidFileName(rawName)) rawName else "download_${System.currentTimeMillis()}"
                        val dot = safeName.lastIndexOf('.')
                        val dest = uniqueFile(File(rootDir, "Download").apply { mkdirs() }, if (dot > 0) safeName.substring(0, dot) else safeName, if (dot > 0) safeName.substring(dot) else "")
                        val ok = try { downloadFromUrl(srv.url, dest) } finally { if (activeJob === self || activeJob == null) { busyMessage = null; activeJob = null } }
                        Toast.makeText(context, if (ok) "Diunduh ke Download/${dest.name}" else if (srv.url.startsWith("http://", ignoreCase = true)) "Gagal mengunduh. Android memblokir http://, gunakan https://" else "Gagal mengunduh dari server", Toast.LENGTH_SHORT).show()
                        if (ok) refreshTrigger++
                    }
                }) { Text(tr("Unduh")) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        networkServers = networkServers.filter { it.id != srv.id }
                        saveNetworkServers(context, networkServers)
                        serverToBrowse = null
                    }) { Text(tr("Hapus"), color = Color(0xFFE53935)) }
                    TextButton(onClick = { serverToBrowse = null }) { Text(tr("Tutup")) }
                }
            }
        )
    }



    if (showDonateDialog) {
        AlertDialog(
            onDismissRequest = { showDonateDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = accentBlue, modifier = Modifier.size(22.dp))
                    Text(tr("Donate"), fontWeight = FontWeight.SemiBold)
                }
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        tr("Terima kasih sudah menggunakan FinManager! Dukungan sukarela lewat QRIS di bawah sangat membantu pengembangan aplikasi ini."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.qr_donate),
                            contentDescription = tr("QRIS Donate FinManager"),
                            contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth().padding(8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        val outDir = File(rootDir, "Download").apply { mkdirs() }
                        val outFile = File(outDir, "QRIS_FinManager.jpg")
                        val bmp = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.qr_donate)
                        outFile.outputStream().use { fos ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, fos)
                        }
                        Toast.makeText(context, tr("QRIS disimpan ke Download/QRIS_FinManager.jpg"), Toast.LENGTH_SHORT).show()
                        refreshTrigger++
                    } catch (e: Exception) {
                        Toast.makeText(context, "Gagal menyimpan QR: ${e.message ?: ""}", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Simpan QR"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDonateDialog = false }) { Text(tr("Tutup")) }
            }
        )
    }

    audioPlayerTarget?.let { audioFile ->
        var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
        var isPlaying by remember { mutableStateOf(false) }
        var positionMs by remember { mutableStateOf(0) }
        var durationMs by remember { mutableStateOf(1) }

        DisposableEffect(audioFile) {
            val mp = MediaPlayer()
            val ready = try { mp.setDataSource(audioFile.absolutePath); mp.prepare(); mp.start(); true } catch (_: Exception) { false }
            if (ready) {
                mediaPlayer = mp; isPlaying = true; durationMs = mp.duration.coerceAtLeast(1)
            } else {
                try { mp.release() } catch (_: Exception) {}
                Toast.makeText(context, tr("Tidak dapat memutar file audio ini"), Toast.LENGTH_SHORT).show()
                audioPlayerTarget = null
            }
            onDispose { if (ready) mp.release() }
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
                            Icon(if (isPlaying) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle, contentDescription = tr("Play/Pause"), modifier = Modifier.size(44.dp), tint = Color(0xFF0067C0))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { audioPlayerTarget = null }) { Text(tr("Tutup")) } }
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
                    Icon(Icons.Rounded.Close, contentDescription = tr("Close"), tint = Color.White)
                }
            }
        }
    }

    if (showImageViewer && imageViewerList.isNotEmpty()) {
        val currentImg = imageViewerList[imageViewerIndex.coerceIn(imageViewerList.indices)]
        var fullBitmap by remember(currentImg) { mutableStateOf<Bitmap?>(null) }
        var isImgLoading by remember(currentImg) { mutableStateOf(true) }
        var scale by remember(currentImg) { mutableStateOf(1f) }
        var offset by remember(currentImg) { mutableStateOf(Offset.Zero) }
        LaunchedEffect(currentImg) {
            isImgLoading = true
            fullBitmap = loadThumbnail(currentImg, 1440)
            isImgLoading = false
        }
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
                val bmp = fullBitmap
                when {
                    bmp != null -> {
                        Image(
                            bitmap = bmp.asImageBitmap(), contentDescription = currentImg.name, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(16.dp).graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
                        )
                    }
                    isImgLoading -> {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
                    }
                    else -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(56.dp))
                            Text(
                                "Gambar gagal dimuat (${currentImg.extension.uppercase().ifEmpty { "UNKNOWN" }})",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Button(onClick = { openFile(context, currentImg) }) {
                                Text(tr("Buka di Aplikasi Lain"))
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Color(0x88000000)).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(currentImg.name, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (scale > 1.05f) TextButton(onClick = { scale = 1f; offset = Offset.Zero }) { Text(tr("Reset Zoom"), color = Color.Cyan, fontSize = 11.sp) }
                    Text("${imageViewerIndex + 1} / ${imageViewerList.size}", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    IconButton(onClick = { showImageViewer = false }) { Icon(Icons.Rounded.Close, contentDescription = tr("Close"), tint = Color.White) }
                }

                if (imageViewerList.size > 1) {
                    IconButton(onClick = { imageViewerIndex = if (imageViewerIndex > 0) imageViewerIndex - 1 else imageViewerList.lastIndex }, modifier = Modifier.align(Alignment.CenterStart).padding(12.dp).background(Color(0x66000000), RoundedCornerShape(50))) { Icon(Icons.Rounded.ChevronLeft, contentDescription = tr("Prev"), tint = Color.White, modifier = Modifier.size(32.dp)) }
                    IconButton(onClick = { imageViewerIndex = (imageViewerIndex + 1) % imageViewerList.size }, modifier = Modifier.align(Alignment.CenterEnd).padding(12.dp).background(Color(0x66000000), RoundedCornerShape(50))) { Icon(Icons.Rounded.ChevronRight, contentDescription = tr("Next"), tint = Color.White, modifier = Modifier.size(32.dp)) }
                }
            }
        }
    }

    textEditorTarget?.let { targetFile ->
        CodeEditorDialog(
            fileName = targetFile.name,
            initialContent = textEditorContent,
            isLoading = isLoadingTextEditor,
            cardBg = cardBg,
            borderColor = borderColor,
            accentBlue = accentBlue,
            startInEditMode = textEditorStartInEdit,
            onDismiss = { textEditorTarget = null },
            onSave = { content ->
                val ok = withContext(Dispatchers.IO) {
                    try {
                        targetFile.writeText(content)
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                var note = ""
                if (ok) {
                    textEditorContent = content
                    val src = externalSources[targetFile.absolutePath]
                    if (src != null) {
                        val wrote = withContext(Dispatchers.IO) {
                            try {
                                context.contentResolver.openOutputStream(src, "wt")?.use {
                                    it.write(content.toByteArray())
                                    true
                                } ?: false
                            } catch (_: Exception) {
                                false
                            }
                        }
                        if (!wrote) note = " (hanya salinan lokal, file asli tidak bisa ditulis)"
                    }
                    refreshTrigger++
                }
                ok to (if (ok) "File disimpan$note" else "Gagal menyimpan")
            }
        )
    }

    if (showStorageAnalysis) {
        AlertDialog(
            onDismissRequest = { showStorageAnalysis = false },
            title = {
                Column {
                    Text(tr("Storage Analysis"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = analysisTab == 0, onClick = { analysisTab = 0 }, label = { Text(tr("Kategori"), fontSize = 11.sp) })
                        FilterChip(selected = analysisTab == 1, onClick = { analysisTab = 1; if (duplicateGroups.isEmpty() && !isScanningDuplicates) startDuplicateScan() }, label = { Text(tr("Duplikat"), fontSize = 11.sp) })
                    }
                }
            },
            text = {
                if (analysisTab == 0) {
                    if (isAnalyzingStorage) Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else {
                        val res = analysisResult
                        if (res == null) Text(tr("Gagal menganalisis."), fontSize = 12.sp)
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
                                    Text(tr("File Besar (>50 MB)"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    res.largeFiles.take(8).forEach { lf ->
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) { Text(lf.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(formatSize(lf.length()), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
                                            TextButton(onClick = { showStorageAnalysis = false; filesToDelete = listOf(lf) }) { Text(tr("Delete"), fontSize = 11.sp, color = Color(0xFFE53935)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (isScanningDuplicates) Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Spacer(modifier = Modifier.height(6.dp)); Text(tr("Mencari file duplikat..."), fontSize = 12.sp) } }
                    else if (duplicateGroups.isEmpty()) Text(tr("Tidak ditemukan file duplikat."), fontSize = 12.sp)
                    else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(duplicateGroups) { grp ->
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("${grp.files.size} file identik • ${formatSize(grp.size)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        grp.files.forEach { df ->
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text(df.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                TextButton(onClick = { showStorageAnalysis = false; filesToDelete = listOf(df) }, contentPadding = PaddingValues(4.dp)) { Text(tr("Delete"), fontSize = 10.sp, color = Color(0xFFE53935)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStorageAnalysis = false }) { Text(tr("Tutup")) } }
        )
    }

    if (showPasswordDialog && archiveToOpen != null) {
        var tempPwd by remember { mutableStateOf(archivePassword) }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text(tr("Arsip Terkunci Password")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Masukkan password untuk ${archiveToOpen?.name}:", fontSize = 12.sp)
                    OutlinedTextField(value = tempPwd, onValueChange = { tempPwd = it }, placeholder = { Text(tr("Password")) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { archivePassword = tempPwd; showPasswordDialog = false }) { Text(tr("Buka")) } },
            dismissButton = { TextButton(onClick = { showPasswordDialog = false }) { Text(tr("Batal")) } }
        )
    }

    pendingPasteConflict?.let { (clip, count) ->
        AlertDialog(
            onDismissRequest = { pendingPasteConflict = null }, title = { Text(tr("Konflik Nama File")) }, text = { Text("Ditemukan $count file/folder dengan nama yang sama di folder tujuan.") },
            confirmButton = { TextButton(onClick = { pendingPasteConflict = null; executePasteWithConflict(clip, activeTab.dir, ConflictChoice.REPLACE) }) { Text(tr("Replace"), color = Color(0xFFE53935)) } },
            dismissButton = { Row { TextButton(onClick = { pendingPasteConflict = null; executePasteWithConflict(clip, activeTab.dir, ConflictChoice.SKIP) }) { Text(tr("Skip")) }; TextButton(onClick = { pendingPasteConflict = null; executePasteWithConflict(clip, activeTab.dir, ConflictChoice.KEEP_BOTH) }) { Text(tr("Keep both")) } } }
        )
    }

    if (showBatchRenameDialog) {
        AdvancedBatchRenameDialog(
            targets = selectedFiles.toList(),
            onDismiss = { showBatchRenameDialog = false },
            onApply = { renamedPairs ->
                showBatchRenameDialog = false
                if (renamedPairs.isNotEmpty()) {
                    undoStack = (undoStack + UndoAction.BatchRename(renamedPairs)).takeLast(15)
                    redoStack = emptyList()
                    renamedPairs.forEach { (oldF, newF) ->
                        fileTags[oldF.absolutePath]?.let { tg ->
                            fileTags[newF.absolutePath] = tg
                            fileTags.remove(oldF.absolutePath)
                        }
                    }
                    saveFileTags(context, fileTags)
                    tagVersion++
                }
                Toast.makeText(context, "${renamedPairs.size} file di-rename (Ctrl+Z untuk Undo)", Toast.LENGTH_SHORT).show()
                selectedFiles = emptySet()
                refreshTrigger++
            }
        )
    }

    busyMessage?.let { msg ->
        val progressVal = busyProgress
        AlertDialog(
            onDismissRequest = {}, title = { Text(tr("Memproses..."), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(msg, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis); if (progressVal != null) { LinearProgressIndicator(progress = { progressVal.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))); Text("${(progressVal * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) } else LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) } },
            confirmButton = { TextButton(onClick = { activeJob?.cancel(); activeJob = null; busyMessage = null; busyProgress = null; Toast.makeText(context, tr("Operasi dibatalkan"), Toast.LENGTH_SHORT).show() }) { Text(tr("Cancel"), color = Color(0xFFE53935)) } }
        )
    }

    archiveToOpen?.let { archive ->
        AlertDialog(
            onDismissRequest = { archiveToOpen = null; archivePassword = "" },
            title = { Column { Text(archive.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(when { isLoadingArchive -> "Membaca isi arsip..."; archiveNeedsPassword -> "Memerlukan password"; else -> "${archiveEntries.size} item ditemukan" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) } },
            text = {
                if (isLoadingArchive) Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else if (archiveEntries.isEmpty()) Column(modifier = Modifier.fillMaxWidth().height(124.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val isRar5 = remember(archive) { isRar5Archive(archive) }
                    Text(
                        when {
                            archiveNeedsPassword -> "Arsip terkunci password atau password salah."
                            isRar5 -> "Format RAR5 terdeteksi. Ekstraktor internal hanya mendukung RAR4; gunakan tombol \"Open with...\" untuk membuka dengan aplikasi lain (mis. RAR / ZArchiver)."
                            else -> "Arsip kosong atau format tidak didukung."
                        },
                        fontSize = 12.sp
                    )
                    if (archiveNeedsPassword) { Spacer(modifier = Modifier.height(6.dp)); TextButton(onClick = { showPasswordDialog = true }) { Text(tr("Masukkan Password")) } }
                }
                else LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(archiveEntries) { entry ->
                        val shortName = entry.name.trimEnd('/').substringAfterLast('/')
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile, contentDescription = null, tint = if (entry.isDirectory) Color(0xFFFFCA28) else Color(0xFF0067C0), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) { Text(shortName, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (entry.isDirectory) "Folder" else formatSize(entry.size), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)) }
                                if (!entry.isDirectory) TextButton(onClick = { activeJob = scope.launch { busyMessage = "Mengekstrak $shortName..."; busyProgress = null; val ok = extractSingleEntry(archive, entry.name, archive.parentFile ?: activeTab.dir, archivePassword.ifBlank { null }); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil: $shortName diekstrak" else "Gagal mengekstrak $shortName", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) { Text(tr("Ekstrak"), fontSize = 11.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = { if (archiveEntries.isNotEmpty()) TextButton(onClick = { val ta = archive; val pwd = archivePassword.ifBlank { null }; archiveToOpen = null; activeJob = scope.launch { busyMessage = "Mengekstrak ${ta.name}..."; busyProgress = null; val dest = extractDestFor(ta.parentFile ?: activeTab.dir, ta); val ok = extractArchive(ta, dest, pwd); busyMessage = null; activeJob = null; Toast.makeText(context, if (ok) "Berhasil diekstrak ke ${dest.name}" else "Gagal mengekstrak", Toast.LENGTH_SHORT).show(); if (ok) refreshTrigger++ } }) { Text(tr("Ekstrak Semua")) } },
            dismissButton = { Row { TextButton(onClick = { val f = archive; archiveToOpen = null; openFile(context, f) }) { Text(tr("Open with...")) }; TextButton(onClick = { archiveToOpen = null; archivePassword = "" }) { Text(tr("Tutup")) } } }
        )
    }


    // Jika konfirmasi hapus dimatikan, langsung pindahkan ke Recycle Bin
    LaunchedEffect(filesToDelete) {
        if (!confirmDelete && filesToDelete.isNotEmpty()) {
            val t = filesToDelete
            filesToDelete = emptyList()
            moveToRecycleBin(t)
        }
    }

    pendingAppUpdate?.let { updateInfo ->
        UpdateAvailableDialog(
            context = context,
            info = updateInfo,
            accentBlue = accentBlue,
            onDismiss = { pendingAppUpdate = null },
            onSkip = {
                setSkippedUpdateVersion(context, updateInfo.latestVersion)
                pendingAppUpdate = null
            }
        )
    }

    if (showSettings) {
        SettingsDialog(
            isDarkMode = isDarkMode, onToggleTheme = onToggleTheme,
            appLanguage = appLanguage,
            onAppLanguageChange = onAppLanguageChange,
            installedVersion = remember { getInstalledVersionName(context) },
            isCheckingUpdate = isCheckingUpdate,
            onCheckUpdates = {
                if (!isCheckingUpdate) {
                    isCheckingUpdate = true
                    scope.launch {
                        val found = checkGitHubAppUpdate(context, includeSkipped = true)
                        isCheckingUpdate = false
                        if (found != null) {
                            pendingAppUpdate = found
                        } else {
                            Toast.makeText(context, s.upToDateToast, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            showHiddenItems = showHiddenItems, onShowHiddenChange = { showHiddenItems = it },
            showFileExtensions = showFileExtensions, onShowExtensionsChange = { showFileExtensions = it },
            showItemCheckboxes = showItemCheckboxes, onShowCheckboxesChange = { showItemCheckboxes = it },
            groupBy = groupBy, onGroupByChange = { groupBy = it },
            foldersMode = foldersMode, onFoldersModeChange = { foldersMode = it },
            confirmDelete = confirmDelete, onConfirmDeleteChange = { confirmDelete = it; prefs.edit().putBoolean(KEY_CONFIRM_DELETE, it).apply() },
            dragInEnabled = dragInEnabled, onDragInChange = { dragInEnabled = it; prefs.edit().putBoolean(KEY_DRAG_IN, it).apply() },
            dynamicShortcuts = dynamicShortcutsEnabled, onDynamicShortcutsChange = { dynamicShortcutsEnabled = it; prefs.edit().putBoolean(KEY_DYNAMIC_SHORTCUTS, it).apply() },
            pinConfigured = pinConfigured,
            appLockEnabled = appLockEnabled,
            onAppLockChange = { enabled ->
                if (enabled && !pinConfigured) {
                    Toast.makeText(context, tr("Buat PIN terlebih dahulu untuk mengaktifkan Kunci Aplikasi"), Toast.LENGTH_SHORT).show()
                    showSetupPinDialog = true
                } else {
                    appLockEnabled = enabled
                    VaultCrypto.setAppLockEnabled(context, enabled)
                }
            },
            biometricAvailable = biometricAvailable,
            biometricEnabled = biometricEnabled,
            onBiometricChange = { enabled ->
                if (!enabled) {
                    VaultCrypto.disableBiometricUnlock(context)
                    biometricEnabled = false
                } else if (!pinConfigured) {
                    Toast.makeText(context, tr("Buat PIN terlebih dahulu"), Toast.LENGTH_SHORT).show()
                    showSetupPinDialog = true
                } else {
                    val mk = vaultMasterKey
                    if (mk != null) {
                        val ok = VaultCrypto.enableBiometricUnlock(context, mk)
                        biometricEnabled = ok
                        Toast.makeText(context, if (ok) "Biometrik diaktifkan" else "Gagal mengaktifkan biometrik", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, tr("Buka Brankas dengan PIN terlebih dahulu untuk mengaktifkan biometrik"), Toast.LENGTH_SHORT).show()
                        pendingOpenVault = true
                        showVaultUnlockOverlay = true
                    }
                }
            },
            autoLockBg = autoLockBg,
            onAutoLockBgChange = { autoLockBg = it; VaultCrypto.setAutoLockOnBackground(context, it) },
            onSetupOrChangePin = { showSetupPinDialog = true },
            onOpenVault = { showSettings = false; requestOpenVault() },
            onOpenSafBrowser = { showSettings = false; safGrants = loadSafGrants(context); if (activeSafGrant == null) { activeSafGrant = safGrants.firstOrNull(); activeSafGrant?.let { safPathStack = listOf(it.label to it.uri) } }; showSafBrowserDialog = true },
            onOpenShizukuBrowser = { showSettings = false; showShizukuBrowser = true },
            onOpenWifiServer = { showSettings = false; showWifiServerDialog = true },
            shizukuInstalled = shizukuInstalled,
            bindings = keyBindings,
            onRebind = { captureError = null; capturingAction = it },
            onResetBinding = { a -> keyBindings = keyBindings + (a to a.default); saveKeyBindings(context, keyBindings) },
            onResetAllBindings = { keyBindings = defaultBindings(); saveKeyBindings(context, keyBindings) },
            onOpenNewWindow = { openNewWindow(null) },
            onPinFolderShortcut = { pinFolderShortcut(if (!activeTab.isHome && !activeTab.isRecycleBin) activeTab.dir else rootDir) },
            onDismiss = { showSettings = false }
        )
    }

    capturingAction?.let { act ->
        val captureFocus = remember { FocusRequester() }
        Dialog(onDismissRequest = { capturingAction = null }) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
                Column(
                    modifier = Modifier
                        .onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                            val code = e.nativeKeyEvent.keyCode
                            when {
                                code == android.view.KeyEvent.KEYCODE_ESCAPE -> { capturingAction = null; true }
                                isModifierKeyCode(code) -> true
                                else -> {
                                    val nb = KeyBinding(code, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed)
                                    val clash = keyBindings.entries.firstOrNull { it.key != act && it.value == nb }?.key
                                    when {
                                        !isAllowedBinding(nb) -> captureError = "Gunakan Ctrl atau Alt, atau tombol F1–F12, Delete, Spasi"
                                        clash != null -> captureError = "Sudah dipakai oleh: ${tr(clash.label)}"
                                        else -> {
                                            keyBindings = keyBindings + (act to nb)
                                            saveKeyBindings(context, keyBindings)
                                            capturingAction = null
                                        }
                                    }
                                    true
                                }
                            }
                        }
                        .focusRequester(captureFocus).focusable()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("${tr(act.label)}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("Tekan kombinasi tombol yang baru."), fontSize = 13.sp)
                    Text("Saat ini: ${bindingLabel(keyBindings[act] ?: act.default)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    captureError?.let { Text(it, fontSize = 12.sp, color = Color(0xFFE53935)) }
                    Text(tr("Esc untuk membatalkan"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    LaunchedEffect(Unit) { try { captureFocus.requestFocus() } catch (_: Exception) {} }
                }
            }
        }
    }

    if (showPalette) {
        val paletteFocus = remember { FocusRequester() }
        val q = paletteQuery.trim()
        val filtered = paletteCommands.filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
        Dialog(onDismissRequest = { showPalette = false }) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    OutlinedTextField(
                        value = paletteQuery, onValueChange = { paletteQuery = it }, singleLine = true,
                        placeholder = { Text(tr("Ketik perintah..."), fontSize = 13.sp) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { filtered.firstOrNull { it.enabled }?.let { showPalette = false; it.action() } }),
                        modifier = Modifier.fillMaxWidth().focusRequester(paletteFocus)
                    )
                    LaunchedEffect(Unit) { try { paletteFocus.requestFocus() } catch (_: Exception) {} }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(filtered) { cmd ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable(enabled = cmd.enabled) { showPalette = false; cmd.action() }.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(cmd.label, fontSize = 13.sp, modifier = Modifier.weight(1f), color = if (cmd.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                                if (cmd.hint.isNotEmpty()) Text(cmd.hint, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGoToPath) {
        AlertDialog(
            onDismissRequest = { showGoToPath = false },
            title = { Text(tr("Pergi ke path")) },
            text = { OutlinedTextField(value = goToPathText, onValueChange = { goToPathText = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { val p = goToPathText; showGoToPath = false; goToPath(p) }) { Text(tr("Buka")) } },
            dismissButton = { TextButton(onClick = { showGoToPath = false }) { Text(tr("Batal")) } }
        )
    }

    if (folderFromSelectionTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { folderFromSelectionTargets = emptyList() },
            title = { Text("Folder baru dari ${folderFromSelectionTargets.size} item") },
            text = { OutlinedTextField(value = folderFromSelectionName, onValueChange = { folderFromSelectionName = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { val items = folderFromSelectionTargets; val n = folderFromSelectionName; folderFromSelectionTargets = emptyList(); createFolderWithSelection(items, n) }) { Text(tr("Buat")) } },
            dismissButton = { TextButton(onClick = { folderFromSelectionTargets = emptyList() }) { Text(tr("Batal")) } }
        )
    }

    flattenTarget?.let { root ->
        AlertDialog(
            onDismissRequest = { flattenTarget = null },
            title = { Text(tr("Ratakan folder?")) },
            text = { Text("Semua file di dalam subfolder \"${root.name}\" akan dipindahkan ke folder tersebut, lalu subfolder yang kosong dihapus. Aksi ini tidak bisa di-undo.") },
            confirmButton = { TextButton(onClick = { flattenTarget = null; flattenFolder(root) }) { Text(tr("Ratakan"), color = Color(0xFFE53935)) } },
            dismissButton = { TextButton(onClick = { flattenTarget = null }) { Text(tr("Batal")) } }
        )
    }

    if (tagTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { tagTargets = emptyList() },
            title = { Text(if (tagTargets.size == 1) "Tag: ${tagTargets.first().name}" else "Tag untuk ${tagTargets.size} item") },
            text = {
                Column {
                    FILE_TAGS.forEach { tg ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { setFileTag(tagTargets, tg.id); tagTargets = emptyList() }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(tg.color))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(tg.name, fontSize = 14.sp)
                        }
                    }
                    Text(tr("Hapus tag"), fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { setFileTag(tagTargets, null); tagTargets = emptyList() }.padding(vertical = 10.dp))
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { tagTargets = emptyList() }) { Text(tr("Batal")) } }
        )
    }

    if (showExitDialog) AlertDialog(onDismissRequest = { showExitDialog = false }, title = { Text(tr("Keluar dari aplikasi?")) }, text = { Text(tr("Apakah Anda yakin ingin menutup FinManager?")) }, confirmButton = { TextButton(onClick = { showExitDialog = false; activity?.finish() }) { Text(tr("Keluar"), color = Color(0xFFE53935)) } }, dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text(tr("Batal")) } })
    if (showEmptyBinDialog) AlertDialog(onDismissRequest = { showEmptyBinDialog = false }, title = { Text(tr("Kosongkan Recycle Bin?")) }, text = { Text("Semua ${trashEntries.size} item di dalam Recycle Bin akan dihapus permanen.") }, confirmButton = { TextButton(onClick = { showEmptyBinDialog = false; emptyRecycleBin() }) { Text(tr("Kosongkan"), color = Color(0xFFE53935)) } }, dismissButton = { TextButton(onClick = { showEmptyBinDialog = false }) { Text(tr("Batal")) } })

    if (showCompressDialog) {
        CompressArchiveDialog(
            initialName = compressZipName,
            targetCount = compressTargetFiles.size,
            onDismiss = { showCompressDialog = false },
            onConfirm = { stem, format, options ->
                val targets = compressTargetFiles
                showCompressDialog = false
                val outFile = uniqueFile(activeTab.dir, stem, format.ext)
                val finalName = outFile.name
                activeJob = scope.launch {
                    val self = coroutineContext[Job]
                    busyMessage = "Mengompres ke $finalName..."
                    busyProgress = 0f
                    val ok = try {
                        if (format == CompressFormat.SEVEN_Z) {
                            compressToSevenZip(targets, outFile) { p, n ->
                                scope.launch(Dispatchers.Main) { busyProgress = p; busyMessage = "Mengompres: $n" }
                            }
                        } else {
                            compressToZipAdvanced(targets, outFile, options) { p, n ->
                                scope.launch(Dispatchers.Main) { busyProgress = p; busyMessage = "Mengompres: $n" }
                            }
                        }
                    } finally {
                        if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    }
                    val suffix = when {
                        !ok -> ""
                        format == CompressFormat.ZIP && !options.password.isNullOrEmpty() && options.splitSizeBytes > 0L -> " (AES-256 & Split)"
                        format == CompressFormat.ZIP && !options.password.isNullOrEmpty() -> " (AES-256)"
                        format == CompressFormat.ZIP && options.splitSizeBytes > 0L -> " (Split ${listSplitParts(outFile).size} bagian)"
                        else -> ""
                    }
                    Toast.makeText(
                        context,
                        if (ok) "Berhasil dibuat: $finalName$suffix" else "Gagal mengompres file",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (ok) { selectedFiles = emptySet(); refreshTrigger++ }
                }
            }
        )
    }

    if (showNewFolderDialog) AlertDialog(onDismissRequest = { showNewFolderDialog = false }, title = { Text(tr("New Folder")) }, text = { OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, singleLine = true) }, confirmButton = { TextButton(onClick = { val t = newFolderName.trim(); if (t.isNotEmpty()) { val nd = File(activeTab.dir, t); if (!isValidFileName(t)) { Toast.makeText(context, tr("Nama folder tidak valid"), Toast.LENGTH_SHORT).show() } else if (nd.exists()) { Toast.makeText(context, "\"$t\" sudah ada", Toast.LENGTH_SHORT).show() } else if (nd.mkdir()) { refreshTrigger++ } else { Toast.makeText(context, tr("Gagal membuat folder"), Toast.LENGTH_SHORT).show() } }; newFolderName = ""; showNewFolderDialog = false }) { Text(tr("Create")) } }, dismissButton = { TextButton(onClick = { newFolderName = ""; showNewFolderDialog = false }) { Text(tr("Cancel")) } })
    if (showNewTextFileDialog) AlertDialog(onDismissRequest = { showNewTextFileDialog = false }, title = { Text(tr("New Text File")) }, text = { OutlinedTextField(value = newTextFileName, onValueChange = { newTextFileName = it }, placeholder = { Text("catatan.txt") }, singleLine = true) }, confirmButton = { TextButton(onClick = { val r = newTextFileName.trim(); if (r.isNotEmpty()) { val fn = if (r.contains(".")) r else "$r.txt"; val nf = File(activeTab.dir, fn); if (!isValidFileName(fn)) { Toast.makeText(context, tr("Nama file tidak valid"), Toast.LENGTH_SHORT).show() } else if (nf.exists()) { Toast.makeText(context, "\"$fn\" sudah ada", Toast.LENGTH_SHORT).show() } else if (try { nf.createNewFile() } catch (_: Exception) { false }) { refreshTrigger++ } else { Toast.makeText(context, tr("Gagal membuat file"), Toast.LENGTH_SHORT).show() } }; newTextFileName = ""; showNewTextFileDialog = false }) { Text(tr("Create")) } }, dismissButton = { TextButton(onClick = { newTextFileName = ""; showNewTextFileDialog = false }) { Text(tr("Cancel")) } })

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
                        apkDetails?.let { apk -> HorizontalDivider(); Text(tr("APK Info"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold); Text("Package: ${apk.packageName}", fontSize = 11.sp, fontFamily = FontFamily.Monospace); Text("Version: ${apk.versionName} (${apk.versionCode})", fontSize = 11.sp); TextButton(onClick = { installApk(context, target) }, contentPadding = PaddingValues(0.dp)) { Text(tr("Install APK"), fontSize = 12.sp) } }
                        HorizontalDivider()
                        val s = stats; if (s == null) Text(tr("Menghitung ukuran..."), fontSize = 12.sp) else { Text("Size: ${formatSize(s.totalSize)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold); if (target.isDirectory) Text("Contains: ${s.fileCount} files, ${s.folderCount} folders", fontSize = 12.sp) }
                        if (!target.isDirectory) { HorizontalDivider(); if (md5Text == null && !isHashing) TextButton(onClick = { isHashing = true; scope.launch { md5Text = computeChecksum(target, "MD5"); sha256Text = computeChecksum(target, "SHA-256"); isHashing = false } }, contentPadding = PaddingValues(0.dp)) { Text(tr("Hitung Checksum (MD5 / SHA-256)"), fontSize = 12.sp) } else if (isHashing) Text(tr("Menghitung checksum..."), fontSize = 11.sp) else { Text("MD5: $md5Text", fontSize = 10.sp, fontFamily = FontFamily.Monospace); Text("SHA-256: $sha256Text", fontSize = 10.sp, fontFamily = FontFamily.Monospace) } }
                    } else {
                        Text(when { activeTab.isHome -> "Location: Home"; activeTab.isRecycleBin -> "Location: Recycle Bin"; else -> "Folder: ${activeTab.dir.name}" }, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        HorizontalDivider()
                        Text(tr("Internal Storage"), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        LinearProgressIndicator(progress = { currentInfo.usedRatio }, color = Color(0xFF0067C0), trackColor = borderColor, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                        Text("Free space: ${currentInfo.freeText}", fontSize = 12.sp); Text("Total capacity: ${currentInfo.totalText}", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPropertiesDialog = false; propertiesTarget = null }) { Text("OK") } }
        )
    }

    if (filesToDelete.isNotEmpty() && confirmDelete) {
        val label = if (filesToDelete.size == 1) "\"${filesToDelete.first().name}\"" else "${filesToDelete.size} item"
        AlertDialog(onDismissRequest = { filesToDelete = emptyList() }, title = { Text(tr("Pindahkan ke Recycle Bin?")) }, text = { Text("Pindahkan $label ke Recycle Bin?") }, confirmButton = { TextButton(onClick = { val t = filesToDelete; filesToDelete = emptyList(); moveToRecycleBin(t) }) { Text(tr("Hapus"), color = Color(0xFFE53935)) } }, dismissButton = { TextButton(onClick = { filesToDelete = emptyList() }) { Text(tr("Batal")) } })
    }

    fileToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { fileToRename = null }, title = { Text(tr("Rename")) }, text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { val t = renameText.trim(); if (t.isNotEmpty() && t != target.name) { val nf = File(target.parentFile, t); if (!isValidFileName(t)) { Toast.makeText(context, tr("Nama tidak valid"), Toast.LENGTH_SHORT).show() } else if (nf.exists() && !t.equals(target.name, ignoreCase = true)) { Toast.makeText(context, "Nama \"$t\" sudah dipakai", Toast.LENGTH_SHORT).show() } else if (target.renameTo(nf)) { undoStack = (undoStack + UndoAction.Rename(target, nf)).takeLast(15); redoStack = emptyList(); fileTags[target.absolutePath]?.let { tg -> fileTags[nf.absolutePath] = tg; fileTags.remove(target.absolutePath); saveFileTags(context, fileTags); tagVersion++ }; selectedFiles = setOf(nf); refreshTrigger++ } else { Toast.makeText(context, tr("Gagal mengganti nama"), Toast.LENGTH_SHORT).show() } }; fileToRename = null }) { Text(tr("Save")) } },
            dismissButton = { TextButton(onClick = { fileToRename = null }) { Text(tr("Cancel")) } }
        )
    }

    if (showSetupPinDialog) {
        val isChange = pinConfigured
        SetupPinDialog(
            isChangeMode = isChange,
            onDismiss = { showSetupPinDialog = false; pendingVaultFiles = emptyList() },
            onSetup = { newPin ->
                val mk = VaultCrypto.setupPin(context, newPin)
                pinConfigured = true
                vaultMasterKey = mk
                Toast.makeText(context, tr("PIN berhasil dibuat"), Toast.LENGTH_SHORT).show()
                if (pendingVaultFiles.isNotEmpty()) {
                    val queue = pendingVaultFiles
                    pendingVaultFiles = emptyList()
                    lockFilesIntoVault(queue, mk)
                } else if (pendingOpenVault) {
                    pendingOpenVault = false
                    showVaultDialog = true
                }
            },
            onChange = { oldPin, newPin ->
                val ok = VaultCrypto.changePin(context, oldPin, newPin)
                Toast.makeText(context, if (ok) "PIN berhasil diperbarui" else "PIN saat ini salah", Toast.LENGTH_SHORT).show()
                ok
            }
        )
    }

    if (showVaultDialog && vaultMasterKey != null) {
        val mk = vaultMasterKey!!
        VaultScreenDialog(
            entries = vaultEntries,
            isLoading = isLoadingVault,
            onLockNow = {
                vaultMasterKey = null
                vaultEntries = emptyList()
                showVaultDialog = false
                VaultCrypto.wipeVaultTempCache(context)
                Toast.makeText(context, tr("Brankas dikunci"), Toast.LENGTH_SHORT).show()
            },
            onChangePin = { showSetupPinDialog = true },
            onPreviewEntry = { entry ->
                activeJob = scope.launch {
                    val self = coroutineContext[Job]
                    busyMessage = "Mendekripsi ${entry.originalName}..."; busyProgress = 0f
                    val tmpDir = VaultCrypto.getVaultTempDir(context)
                    val safeName = sanitizeDroppedName(entry.originalName)
                    val out = File(tmpDir, safeName)
                    val ok = try {
                        VaultCrypto.decryptVaultEntry(entry, out, mk, deleteFromVault = false) { p, n ->
                            scope.launch(Dispatchers.Main) { busyProgress = p; busyMessage = "Membuka: $n" }
                        }
                    } finally {
                        if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    }
                    if (ok) openFile(context, out)
                    else Toast.makeText(context, tr("Gagal mendekripsi file"), Toast.LENGTH_SHORT).show()
                }
            },
            onRestoreEntry = { entry ->
                val destDir = if (!activeTab.isHome && !activeTab.isRecycleBin) activeTab.dir else File(rootDir, "Download").apply { mkdirs() }
                val safeName = sanitizeDroppedName(entry.originalName)
                val dot = safeName.lastIndexOf('.')
                val out = uniqueFile(
                    destDir,
                    if (dot > 0) safeName.substring(0, dot) else safeName,
                    if (dot > 0) safeName.substring(dot) else ""
                )
                activeJob = scope.launch {
                    val self = coroutineContext[Job]
                    busyMessage = "Memulihkan ${entry.originalName}..."; busyProgress = 0f
                    val ok = try {
                        VaultCrypto.decryptVaultEntry(entry, out, mk, deleteFromVault = true) { p, n ->
                            scope.launch(Dispatchers.Main) { busyProgress = p; busyMessage = "Memulihkan: $n" }
                        }
                    } finally {
                        if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    }
                    Toast.makeText(context, if (ok) "Dipulihkan ke ${destDir.name}/${out.name}" else "Gagal memulihkan file", Toast.LENGTH_SHORT).show()
                    if (ok) { vaultRefreshTick++; refreshTrigger++ }
                }
            },
            onDeleteEntry = { entry ->
                val ok = VaultCrypto.deleteVaultEntry(entry)
                Toast.makeText(context, if (ok) "Dihapus permanen dari Brankas" else "Gagal menghapus", Toast.LENGTH_SHORT).show()
                if (ok) vaultRefreshTick++
            },
            onDismiss = {
                showVaultDialog = false
                VaultCrypto.wipeVaultTempCache(context)
            }
        )
    }

    if (showSafPackageDialog) {
        val info = restrictedTargetInfo(activeTab.dir)
        SafPackagePromptDialog(
            defaultBucket = info?.first ?: "data",
            initialPackage = info?.second,
            onDismiss = { showSafPackageDialog = false },
            onLaunch = { bucket, pkg ->
                onRequestSafTree(buildSafTreeIntent(bucket, pkg))
            }
        )
    }

    if (showSafBrowserDialog) {
        val localDest = if (!activeTab.isHome && !activeTab.isRecycleBin && !isRestrictedAndroidPath(activeTab.dir)) activeTab.dir else File(rootDir, "Download").apply { mkdirs() }
        SafBrowserDialog(
            grants = safGrants,
            activeGrant = activeSafGrant,
            currentItems = safItems,
            pathStack = safPathStack,
            isLoading = isLoadingSaf,
            localDestLabel = localDest.name.ifEmpty { "Penyimpanan" },
            onSelectGrant = { g ->
                activeSafGrant = g
                safPathStack = listOf(g.label to g.uri)
            },
            onRevokeGrant = { g ->
                revokeSafGrant(context, g)
                safGrants = loadSafGrants(context)
                if (activeSafGrant?.uriString == g.uriString) {
                    val next = safGrants.firstOrNull()
                    activeSafGrant = next
                    safPathStack = if (next != null) listOf(next.label to next.uri) else emptyList()
                }
            },
            onAddGrant = {
                val info = restrictedTargetInfo(activeTab.dir)
                onRequestSafTree(buildSafTreeIntent(info?.first ?: "data", info?.second))
            },
            onAddPackageGrant = { showSafPackageDialog = true },
            onNavigateUp = {
                if (safPathStack.size > 1) safPathStack = safPathStack.dropLast(1)
            },
            onOpenItem = { item ->
                if (item.isDirectory) {
                    safPathStack = safPathStack + (item.name to item.uri)
                } else {
                    openSafItemExternally(context, item)
                }
            },
            onCopyToLocal = { item ->
                activeJob = scope.launch {
                    val self = coroutineContext[Job]
                    busyMessage = "Menyalin ${item.name}..."; busyProgress = null
                    val saved = try {
                        copySafFileToLocal(context, item, localDest)
                    } finally {
                        if (activeJob === self || activeJob == null) { busyMessage = null; busyProgress = null; activeJob = null }
                    }
                    Toast.makeText(context, if (saved != null) "Disalin ke ${localDest.name}/${saved.name}" else "Gagal menyalin dari SAF", Toast.LENGTH_SHORT).show()
                    if (saved != null) refreshTrigger++
                }
            },
            onCreateFolder = { folderName ->
                val cur = safPathStack.lastOrNull() ?: return@SafBrowserDialog
                val isRoot = safPathStack.size == 1
                scope.launch {
                    val ok = createSafSubfolder(context, cur.second, isRoot, folderName)
                    Toast.makeText(context, if (ok) "Folder \"$folderName\" dibuat" else "Gagal membuat folder SAF", Toast.LENGTH_SHORT).show()
                    if (ok) safReloadTick++
                }
            },
            onDeleteItem = { item ->
                scope.launch {
                    val ok = deleteSafDocument(context, item.uri)
                    Toast.makeText(context, if (ok) "\"${item.name}\" dihapus" else "Gagal menghapus item SAF", Toast.LENGTH_SHORT).show()
                    if (ok) safReloadTick++
                }
            },
            onDismiss = { showSafBrowserDialog = false }
        )
    }

    // Overlay kunci Brankas atau Kunci Aplikasi
    if (isAppLocked && pinConfigured) {
        val showBio = biometricAvailable && biometricEnabled && activity != null
        PinLockOverlay(
            title = tr("FinManager Terkunci"),
            subtitle = tr("Masukkan PIN atau gunakan biometrik untuk melanjutkan"),
            showBiometricButton = showBio,
            dismissible = false,
            onRequestBiometric = if (showBio) {
                {
                    BiometricAuthHelper.promptBiometric(
                        activity = activity!!,
                        title = tr("Buka FinManager"),
                        subtitle = tr("Verifikasi identitas untuk membuka aplikasi"),
                        onSuccess = {
                            isAppLocked = false
                            val bioMk = VaultCrypto.unlockMasterKeyWithBiometric(context)
                            if (bioMk != null) vaultMasterKey = bioMk
                        },
                        onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                    )
                }
            } else null,
            onVerifyPin = { pin ->
                val mk = VaultCrypto.verifyPinAndUnlock(context, pin)
                if (mk != null) {
                    isAppLocked = false
                    vaultMasterKey = mk
                    true
                } else false
            }
        )
    } else if (showVaultUnlockOverlay && pinConfigured) {
        val showBio = biometricAvailable && biometricEnabled && activity != null
        PinLockOverlay(
            title = tr("Buka Brankas Terenkripsi"),
            subtitle = if (pendingVaultFiles.isNotEmpty()) "Masukkan PIN untuk mengunci ${pendingVaultFiles.size} file ke Brankas" else "Masukkan PIN atau biometrik untuk mengakses Brankas",
            showBiometricButton = showBio,
            dismissible = true,
            onDismiss = {
                showVaultUnlockOverlay = false
                pendingVaultFiles = emptyList()
                pendingOpenVault = false
            },
            onRequestBiometric = if (showBio) {
                {
                    BiometricAuthHelper.promptBiometric(
                        activity = activity!!,
                        title = tr("Buka Brankas FinManager"),
                        subtitle = tr("Verifikasi identitas untuk mendekripsi Brankas"),
                        onSuccess = {
                            val bioMk = VaultCrypto.unlockMasterKeyWithBiometric(context)
                            if (bioMk != null) {
                                vaultMasterKey = bioMk
                                showVaultUnlockOverlay = false
                                if (pendingVaultFiles.isNotEmpty()) {
                                    val q = pendingVaultFiles; pendingVaultFiles = emptyList()
                                    lockFilesIntoVault(q, bioMk)
                                } else if (pendingOpenVault) {
                                    pendingOpenVault = false
                                    showVaultDialog = true
                                }
                            } else {
                                biometricEnabled = false
                                Toast.makeText(context, tr("Biometrik perlu diaktifkan ulang; gunakan PIN"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                    )
                }
            } else null,
            onVerifyPin = { pin ->
                val mk = VaultCrypto.verifyPinAndUnlock(context, pin)
                if (mk != null) {
                    vaultMasterKey = mk
                    showVaultUnlockOverlay = false
                    if (pendingVaultFiles.isNotEmpty()) {
                        val q = pendingVaultFiles; pendingVaultFiles = emptyList()
                        lockFilesIntoVault(q, mk)
                    } else if (pendingOpenVault) {
                        pendingOpenVault = false
                        showVaultDialog = true
                    }
                    true
                } else false
            }
        )
    }

    if (showWifiServerDialog) {
        val curDir = if (!activeTab.isHome && !activeTab.isRecycleBin && !activeTab.isThisDevice && !isRestrictedAndroidPath(activeTab.dir)) activeTab.dir else null
        WifiFileServerDialog(
            context = context,
            defaultRootDir = rootDir,
            currentDir = curDir,
            onDismiss = { showWifiServerDialog = false; refreshTrigger++ }
        )
    }

    if (showFtpConfigDialog) {
        FtpServerConfigDialog(
            editing = editingFtpServer,
            onDismiss = { showFtpConfigDialog = false; editingFtpServer = null },
            onSave = { cfg ->
                val exists = ftpServers.any { it.id == cfg.id }
                ftpServers = if (exists) ftpServers.map { if (it.id == cfg.id) cfg else it } else ftpServers + cfg
                saveFtpServers(context, ftpServers)
                showFtpConfigDialog = false
                editingFtpServer = null
                activeFtpServer = cfg
            }
        )
    }

    activeFtpServer?.let { srv ->
        val localDest = if (!activeTab.isHome && !activeTab.isRecycleBin && !activeTab.isThisDevice && !isRestrictedAndroidPath(activeTab.dir)) activeTab.dir else File(rootDir, "Download").apply { mkdirs() }
        FtpExplorerDialog(
            server = srv,
            localDestDir = localDest,
            onEditServer = { editingFtpServer = srv; showFtpConfigDialog = true },
            onDeleteServer = {
                ftpServers = ftpServers.filter { it.id != srv.id }
                saveFtpServers(context, ftpServers)
                activeFtpServer = null
            },
            onDownloadDone = { refreshTrigger++ },
            onOpenDownloaded = { f -> openFileSmart(f, listOf(f)) },
            onDismiss = { activeFtpServer = null }
        )
    }

    pdfViewerTarget?.let { pdf ->
        PdfViewerDialog(
            context = context,
            pdfFile = pdf,
            onShare = { shareFile(it) },
            onOpenExternal = { openFile(context, it) },
            onDismiss = { pdfViewerTarget = null }
        )
    }

    if (showShizukuBrowser) {
        val localDest = if (!activeTab.isHome && !activeTab.isRecycleBin && !activeTab.isThisDevice && !isRestrictedAndroidPath(activeTab.dir)) activeTab.dir else File(rootDir, "Download").apply { mkdirs() }
        val initPath = if (isRestrictedAndroidPath(activeTab.dir)) activeTab.dir.absolutePath else "/storage/emulated/0/Android/data"
        ShizukuBrowserDialog(
            context = context,
            initialPath = initPath,
            localDestDir = localDest,
            onOpenLocalTemp = { f -> openFileSmart(f, listOf(f)) },
            onCopyDone = { refreshTrigger++ },
            onDismiss = { showShizukuBrowser = false }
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
    onToggleRightDetails: () -> Unit,
    groupBy: GroupBy = GroupBy.NONE,
    foldersMode: FoldersMode = FoldersMode.FIRST,
    canRedo: Boolean = false,
    onSelectGroup: (GroupBy) -> Unit = {},
    onSelectFoldersMode: (FoldersMode) -> Unit = {},
    onRedo: () -> Unit = {},
    onOpenPalette: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onNewWindow: () -> Unit = {}
) {
    var newMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }
    var showSubmenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    val activeColor = MaterialTheme.colorScheme.onSurface
    val disabledColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val accentBlue = Color(0xFF0067C0)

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
                    contentDescription = tr("New"),
                    tint = if (!isHome && !isRecycleBin) accentBlue else disabledColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tr("New"),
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
                    text = { Text(tr("Folder"), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = Color(0xFFFFCA28)) },
                    onClick = { newMenuExpanded = false; onNewFolder() }
                )
                DropdownMenuItem(
                    text = { Text(tr("Text Document (.txt)"), fontSize = 13.sp) },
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
                Text(tr("Empty Recycle Bin"), fontSize = 12.sp, color = if (hasTrashItems) Color(0xFFE53935) else disabledColor)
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
                contentDescription = tr("Delete"),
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
                    Text(LocalAppStrings.current.sort, fontSize = 12.sp, color = if (!isHome) activeColor else disabledColor)
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(Icons.Rounded.ExpandMore, null, tint = if (!isHome) activeColor.copy(alpha = 0.7f) else disabledColor, modifier = Modifier.size(15.dp))
                }
                DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                    SortOption.values().forEach { opt ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (sortOption == opt) "✓ ${tr(opt.label)}" else tr(opt.label),
                                    fontSize = 13.sp,
                                    fontWeight = if (sortOption == opt) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            onClick = { onSelectSort(opt); sortMenuExpanded = false }
                        )
                    }

                    HorizontalDivider()
                    Text(LocalAppStrings.current.groupBy, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    GroupBy.values().forEach { g ->
                        DropdownMenuItem(
                            text = { Text(if (groupBy == g) "✓ ${tr(g.label)}" else tr(g.label), fontSize = 13.sp, fontWeight = if (groupBy == g) FontWeight.SemiBold else FontWeight.Normal) },
                            onClick = { onSelectGroup(g); sortMenuExpanded = false }
                        )
                    }
                    HorizontalDivider()
                    Text(LocalAppStrings.current.folderOrder, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    FoldersMode.values().forEach { m ->
                        DropdownMenuItem(
                            text = { Text(if (foldersMode == m) "✓ ${tr(m.label)}" else tr(m.label), fontSize = 13.sp, fontWeight = if (foldersMode == m) FontWeight.SemiBold else FontWeight.Normal) },
                            onClick = { onSelectFoldersMode(m); sortMenuExpanded = false }
                        )
                    }
                }
            }

            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !isHome) { showSubmenuExpanded = false; viewMenuExpanded = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.FormatListBulleted, "View", tint = if (!isHome) activeColor else disabledColor, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(LocalAppStrings.current.view, fontSize = 12.sp, color = if (!isHome) activeColor else disabledColor)
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(Icons.Rounded.ExpandMore, null, tint = if (!isHome) activeColor.copy(alpha = 0.7f) else disabledColor, modifier = Modifier.size(15.dp))
                }
                DropdownMenu(
                    expanded = viewMenuExpanded,
                    onDismissRequest = { viewMenuExpanded = false; showSubmenuExpanded = false },
                    offset = DpOffset(0.dp, 4.dp)
                ) {
                    if (!showSubmenuExpanded) {
                        ViewMode.values().forEach { mode ->
                            val selected = viewMode == mode
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ActiveDot(selected)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(mode.icon, null, modifier = Modifier.size(16.dp), tint = activeColor.copy(alpha = 0.8f))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(tr(mode.label), fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                    }
                                },
                                onClick = { onSelectView(mode); viewMenuExpanded = false; showSubmenuExpanded = false }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showDetailsPane)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Rounded.Info, null, modifier = Modifier.size(16.dp), tint = activeColor.copy(alpha = 0.8f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(tr("Details pane"), fontSize = 12.sp, fontWeight = if (showDetailsPane) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleDetailsPane(); viewMenuExpanded = false; showSubmenuExpanded = false }
                        )

                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showPreviewPane)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Rounded.VerticalSplit, null, modifier = Modifier.size(16.dp), tint = activeColor.copy(alpha = 0.8f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(tr("Preview pane"), fontSize = 12.sp, fontWeight = if (showPreviewPane) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onTogglePreviewPane(); viewMenuExpanded = false; showSubmenuExpanded = false }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(modifier = Modifier.width(22.dp))
                                        Text(tr("Show"), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(16.dp))
                                }
                            },
                            onClick = { showSubmenuExpanded = true }
                        )
                    } else {
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.ChevronLeft, null, modifier = Modifier.size(16.dp), tint = accentBlue)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(tr("Show"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentBlue)
                                }
                            },
                            onClick = { showSubmenuExpanded = false }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(compactView)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Rounded.DensitySmall, null, modifier = Modifier.size(15.dp), tint = if (compactView) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(tr("Compact view"), fontSize = 12.sp, fontWeight = if (compactView) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleCompactView(); viewMenuExpanded = false; showSubmenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showItemCheckboxes)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(if (showItemCheckboxes) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, modifier = Modifier.size(15.dp), tint = if (showItemCheckboxes) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(tr("Item check boxes"), fontSize = 12.sp, fontWeight = if (showItemCheckboxes) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleItemCheckboxes(); viewMenuExpanded = false; showSubmenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showFileExtensions)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(15.dp), tint = if (showFileExtensions) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(tr("File name extensions"), fontSize = 12.sp, fontWeight = if (showFileExtensions) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleFileExtensions(); viewMenuExpanded = false; showSubmenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ActiveDot(showHiddenItems)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(if (showHiddenItems) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(15.dp), tint = if (showHiddenItems) accentBlue else activeColor.copy(alpha = 0.75f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(tr("Hidden items"), fontSize = 12.sp, fontWeight = if (showHiddenItems) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            },
                            onClick = { onToggleHidden(); viewMenuExpanded = false; showSubmenuExpanded = false }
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
                            text = { Text(tr("Select all"), fontSize = 12.sp) },
                            enabled = displayedCount > 0,
                            leadingIcon = { Icon(Icons.Rounded.SelectAll, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onSelectAll() }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Select none"), fontSize = 12.sp) },
                            enabled = selectedCount > 0,
                            leadingIcon = { Icon(Icons.Rounded.Deselect, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onSelectNone() }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Invert selection"), fontSize = 12.sp) },
                            enabled = displayedCount > 0,
                            leadingIcon = { Icon(Icons.Rounded.FlipCameraAndroid, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onInvertSelection() }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text(tr("Compress to ZIP"), fontSize = 12.sp) },
                            enabled = hasSelection || displayedCount > 0,
                            leadingIcon = { Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onCompressZip() }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Batch rename"), fontSize = 12.sp) },
                            enabled = hasSelection,
                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onBatchRename() }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Properties"), fontSize = 12.sp) },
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
                            text = { Text(tr("Split pane"), fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Rounded.ViewColumn, null, modifier = Modifier.size(17.dp)) },
                            onClick = { moreMenuExpanded = false; onToggleSplitView() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(tr("Storage analysis"), fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.PieChart, null, modifier = Modifier.size(17.dp)) },
                        onClick = { moreMenuExpanded = false; onOpenStorageAnalysis() }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Undo"), fontSize = 12.sp) },
                        enabled = canUndo,
                        leadingIcon = { Icon(Icons.Rounded.Undo, null, modifier = Modifier.size(17.dp)) },
                        onClick = { moreMenuExpanded = false; onUndo() }
                    )

                    DropdownMenuItem(
                        text = { Text(tr("Redo"), fontSize = 12.sp) },
                        enabled = canRedo,
                        leadingIcon = { Icon(Icons.Rounded.Redo, null, modifier = Modifier.size(17.dp)) },
                        onClick = { moreMenuExpanded = false; onRedo() }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Palet perintah"), fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(17.dp)) },
                        onClick = { moreMenuExpanded = false; onOpenPalette() }
                    )

                    DropdownMenuItem(
                        text = { Text(tr("Jendela baru"), fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(17.dp)) },
                        onClick = { moreMenuExpanded = false; onNewWindow() }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Pengaturan"), fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(17.dp)) },
                        onClick = { moreMenuExpanded = false; onOpenSettings() }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))

        val rightPreviewActive = showPreviewPane && !isHome && !isRecycleBin
        val rightDetailsActive = showDetailsPane && !isHome && !isRecycleBin
        val isRightPaneActive = rightPreviewActive || rightDetailsActive
        val rightIcon = if (rightPreviewActive) Icons.Rounded.Preview else Icons.Rounded.VerticalSplit
        val rightLabel = if (rightPreviewActive) tr("Preview") else tr("Details")
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(enabled = !isHome && !isRecycleBin) { onToggleRightDetails() }
                .background(if (isRightPaneActive) accentBlue.copy(alpha = 0.14f) else Color.Transparent)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = rightIcon,
                contentDescription = rightLabel,
                tint = if (isRightPaneActive) accentBlue else if (!isHome && !isRecycleBin) activeColor else disabledColor,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = rightLabel,
                fontSize = 12.sp,
                fontWeight = if (isRightPaneActive) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isRightPaneActive) accentBlue else if (!isHome && !isRecycleBin) activeColor else disabledColor
            )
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
fun DetailsPane(file: File?, cardBg: Color, borderColor: Color) {
    Surface(color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.width(260.dp).fillMaxHeight()) {
        if (file == null) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Text(tr("Pilih 1 item untuk melihat detail"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
        } else {
            val childCount = remember(file) {
                if (file.isDirectory) file.listFiles()?.size ?: 0 else null
            }
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                    FileIconOrThumb(file, 52)
                }
                Text(file.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                HorizontalDivider(color = borderColor)
                Text("Type: ${getFileTypeLabel(file)}", fontSize = 11.sp)
                if (file.isDirectory) {
                    Text("Items: ${childCount ?: 0}", fontSize = 11.sp)
                } else {
                    Text("Size: ${formatSize(file.length())}", fontSize = 11.sp)
                }
                Text("Modified: ${formatDate(file.lastModified())}", fontSize = 11.sp)
                Text("Path: ${file.absolutePath}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f))
            }
        }
    }
}

@Composable
fun PreviewPane(file: File?, cardBg: Color, borderColor: Color, onEditText: (File) -> Unit) {
    Surface(color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.width(305.dp).fillMaxHeight()) {
        if (file == null) Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) { Text(LocalAppStrings.current.selectFileToPreview, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)) }
        else {
            var previewBitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
            var codeSnapshot by remember(file) { mutableStateOf<LoadedCodeSnapshot?>(null) }
            var tablePreview by remember(file) { mutableStateOf<List<List<String>>?>(null) }
            var tableError by remember(file) { mutableStateOf<String?>(null) }
            var rich by remember(file) { mutableStateOf<RichPreview?>(null) }
            val ctx = LocalContext.current
            LaunchedEffect(file) {
                previewBitmap = null; codeSnapshot = null; tablePreview = null; tableError = null; rich = null
                val ext = file.extension.lowercase()
                val useSpecialRich = ext in setOf("svg", "srt", "vtt", "vcf", "ics", "csv")
                when {
                    isImageFile(file) -> { previewBitmap = loadThumbnail(file, 512); rich = buildMediaFacts(file) }
                    isVideoFile(file) -> { previewBitmap = loadVideoThumbnail(file); rich = buildMediaFacts(file) }
                    isSpreadsheetFile(file) -> {
                        if (ext == "xls") {
                            tableError = "Format .xls biner tidak didukung untuk pratinjau langsung. Buka dengan aplikasi Excel/WPS."
                        } else {
                            val rows = readSpreadsheetPreview(file)
                            if (rows.isNotEmpty()) tablePreview = rows
                            else tableError = "Isi spreadsheet kosong atau gagal dibaca."
                        }
                    }
                    !useSpecialRich && (isCodeOrPlainTextFile(file) || isTextFile(file)) -> {
                        codeSnapshot = loadCodePreviewSnapshot(file)
                    }
                    else -> {
                        rich = buildRichPreview(ctx, file)
                    }
                }
            }
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(file.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis); HorizontalDivider(color = borderColor)
                when {
                    previewBitmap != null -> Image(previewBitmap!!.asImageBitmap(), file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(8.dp)))
                    tablePreview != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                                .horizontalScroll(rememberScrollState())
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            tablePreview!!.forEachIndexed { rowIdx, row ->
                                Row(
                                    modifier = Modifier
                                        .background(if (rowIdx == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    row.forEach { cell ->
                                        Text(
                                            text = cell,
                                            fontSize = 10.sp,
                                            fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(min = 56.dp, max = 140.dp).padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = borderColor.copy(alpha = 0.45f))
                            }
                        }
                    }
                    tableError != null -> Text(tableError!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                    codeSnapshot != null -> CodeTextPreviewSection(file, codeSnapshot!!, borderColor) { onEditText(it) }
                    rich != null && rich!!.hasBody -> RichPreviewBody(rich!!, file, borderColor, onEditText)
                    else -> Box(modifier = Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) { FileIconOrThumb(file, 56) }
                }
                HorizontalDivider(color = borderColor)
                Text("Type: ${getFileTypeLabel(file)}", fontSize = 11.sp)
                if (!file.isDirectory) Text("Size: ${formatSize(file.length())}", fontSize = 11.sp)
                Text("Modified: ${formatDate(file.lastModified())}", fontSize = 11.sp)
                rich?.facts?.forEach { (k, v) -> Text("$k: $v", fontSize = 11.sp) }
            }
        }
    }
}

// ================= Pratinjau kaya: PDF, audio, arsip, APK, SVG, Office, font, EPUB, Markdown, kode, dll. =================
class RichPreview(
    val bitmap: Bitmap? = null,
    val title: String? = null,
    val facts: List<Pair<String, String>> = emptyList(),
    val text: String? = null,
    val styled: AnnotatedString? = null,
    val lines: List<String> = emptyList(),
    val linesTitle: String? = null,
    val table: List<List<String>>? = null,
    val typeface: android.graphics.Typeface? = null,
    val note: String? = null,
    val monospace: Boolean = false,
    val editable: Boolean = false
) {
    val hasBody: Boolean
        get() = bitmap != null || title != null || text != null || styled != null || lines.isNotEmpty() ||
            table != null || typeface != null || note != null
}

private val C_COMMENT = Color(0xFF6A737D)
private val C_STRING = Color(0xFF2E7D32)
private val C_NUMBER = Color(0xFF1565C0)
private val C_KEYWORD = Color(0xFF7B1FA2)
private val C_TAG = Color(0xFFE65100)

private val CODE_EXT = setOf(
    "kt", "kts", "java", "js", "ts", "tsx", "jsx", "vue", "css", "py", "rb", "sh", "bat", "c", "cpp", "h", "hpp", "cs",
    "go", "rs", "php", "sql", "swift", "dart", "lua", "yaml", "yml", "toml", "ini", "conf", "cfg", "properties", "gradle"
)
private val XML_EXT = setOf("xml", "html", "htm", "xhtml")
private val HASH_COMMENT_EXT = setOf("py", "sh", "yaml", "yml", "toml", "ini", "conf", "cfg", "properties", "rb")

private val CODE_KEYWORDS = setOf(
    "abstract", "as", "break", "case", "catch", "class", "const", "continue", "def", "default", "do", "else", "enum", "export",
    "extends", "false", "final", "finally", "for", "fun", "function", "if", "implements", "import", "in", "interface", "is",
    "let", "new", "null", "object", "override", "package", "private", "protected", "public", "return", "static", "super",
    "switch", "this", "throw", "true", "try", "typeof", "val", "var", "void", "when", "while", "with", "yield", "from", "async",
    "await", "None", "True", "False", "elif", "lambda", "pass", "raise", "self", "struct", "impl", "fn", "mut", "pub", "use",
    "mod", "go", "func", "type", "select", "where", "and", "or", "not", "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE",
    "CREATE", "TABLE", "JOIN", "ORDER", "GROUP", "BY", "INTO", "VALUES", "echo", "fi", "then", "esac", "done", "include",
    "namespace", "using", "int", "long", "float", "double", "boolean", "char", "string", "String", "Int", "Long", "Boolean"
)

private fun readHead(file: File, maxChars: Int): String = try {
    file.bufferedReader().use { r ->
        val buf = CharArray(maxChars)
        var total = 0
        while (total < maxChars) {
            val n = r.read(buf, total, maxChars - total)
            if (n <= 0) break
            total += n
        }
        String(buf, 0, total)
    }
} catch (_: Exception) { "" }

private fun decodeSampledBytes(bytes: ByteArray, target: Int): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sample = 1
    while (o.outWidth > 0 && o.outWidth / sample > target * 2) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

internal fun resolveZipPath(baseDir: String, rel: String): String {
    val parts = ArrayList<String>()
    if (baseDir.isNotEmpty()) parts.addAll(baseDir.split('/').filter { it.isNotEmpty() })
    for (seg in rel.split('/')) {
        when (seg) {
            "", "." -> {}
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
            else -> parts.add(seg)
        }
    }
    return parts.joinToString("/")
}

internal class SubtitleCue(val start: String, val end: String, val body: String)

internal fun parseSubtitleCues(text: String): List<SubtitleCue> {
    fun clock(v: String) = v.trim().substringBefore(" ").substringBefore(",").substringBefore(".")
    val out = ArrayList<SubtitleCue>()
    for (block in text.replace("\r", "").split(Regex("\n\\s*\n"))) {
        val ls = block.lines().filter { it.isNotBlank() }
        val ti = ls.indexOfFirst { it.contains("-->") }
        if (ti < 0) continue
        val start = clock(ls[ti].substringBefore("-->"))
        val end = clock(ls[ti].substringAfter("-->"))
        val body = ls.drop(ti + 1).joinToString(" ").replace(Regex("<[^>]+>"), "").trim()
        out.add(SubtitleCue(start, end, body))
    }
    return out
}

internal fun parseVcardSummaries(text: String): Pair<Int, List<String>> {
    val cards = text.replace("\r", "").split("BEGIN:VCARD").drop(1)
    val summaries = cards.take(6).map { c ->
        fun field(name: String): String =
            c.lines().firstOrNull { it.uppercase().startsWith(name) }?.substringAfter(":")?.trim().orEmpty()
        val fn = field("FN").ifEmpty { field("N").replace(";", " ").trim() }
        listOf(fn, field("TEL"), field("EMAIL"), field("ORG").replace(";", " ").trim()).filter { it.isNotEmpty() }.joinToString(" · ")
    }
    return cards.size to summaries
}

internal fun icsDate(v: String): String {
    val d = v.trim()
    if (d.length < 8 || !d.take(8).all { it.isDigit() }) return d
    val date = "${d.substring(0, 4)}-${d.substring(4, 6)}-${d.substring(6, 8)}"
    return if (d.length >= 13 && d[8] == 'T') "$date ${d.substring(9, 11)}:${d.substring(11, 13)}" else date
}

internal fun parseIcsSummaries(text: String): Pair<Int, List<String>> {
    val events = text.replace("\r\n ", "").replace("\n ", "").replace("\r", "").split("BEGIN:VEVENT").drop(1)
    val summaries = events.take(6).map { e ->
        fun field(name: String): String =
            e.lines().firstOrNull { it.startsWith(name) }?.substringAfter(":")?.trim().orEmpty()
        val start = e.lines().firstOrNull { it.startsWith("DTSTART") }?.substringAfterLast(":")?.let { icsDate(it) }.orEmpty()
        val loc = field("LOCATION")
        listOf(start, field("SUMMARY").ifEmpty { "(tanpa judul)" }, loc).filter { it.isNotEmpty() }.joinToString(" · ")
    }
    return events.size to summaries
}

internal fun hexDump(bytes: ByteArray, n: Int, perLine: Int = 8): String {
    val sb = StringBuilder()
    var off = 0
    while (off < n) {
        val end = minOf(off + perLine, n)
        sb.append("%04X  ".format(off))
        for (i in off until off + perLine) {
            if (i < end) sb.append("%02X ".format(bytes[i])) else sb.append("   ")
        }
        sb.append(' ')
        for (i in off until end) {
            val c = bytes[i].toInt() and 0xFF
            sb.append(if (c in 32..126) c.toChar() else '.')
        }
        sb.append('\n')
        off += perLine
    }
    return sb.toString().trimEnd()
}

private fun nextNonSpace(text: String, from: Int): Char? {
    var i = from
    while (i < text.length && text[i].isWhitespace()) i++
    return if (i < text.length) text[i] else null
}

private fun highlightJson(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    Regex("\"(?:\\\\.|[^\"\\\\])*\"|-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b|\\b(?:true|false|null)\\b").findAll(text).forEach { m ->
        val v = m.value
        val color = when {
            v.startsWith("\"") -> if (nextNonSpace(text, m.range.last + 1) == ':') C_TAG else C_STRING
            v == "true" || v == "false" || v == "null" -> C_KEYWORD
            else -> C_NUMBER
        }
        addStyle(SpanStyle(color = color), m.range.first, m.range.last + 1)
    }
}

private fun highlightXml(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    Regex("<!--.*?-->|<[^>]+>", RegexOption.DOT_MATCHES_ALL).findAll(text).forEach { m ->
        if (m.value.startsWith("<!--")) {
            addStyle(SpanStyle(color = C_COMMENT), m.range.first, m.range.last + 1)
        } else {
            addStyle(SpanStyle(color = C_TAG), m.range.first, m.range.last + 1)
            Regex("\"[^\"]*\"|'[^']*'").findAll(m.value).forEach { q ->
                addStyle(SpanStyle(color = C_STRING), m.range.first + q.range.first, m.range.first + q.range.last + 1)
            }
        }
    }
}

private fun highlightCode(text: String, ext: String): AnnotatedString = buildAnnotatedString {
    append(text)
    val comment = when {
        ext in HASH_COMMENT_EXT -> "#[^\\n]*"
        ext == "sql" || ext == "lua" -> "--[^\\n]*|/\\*.*?\\*/"
        else -> "//[^\\n]*|/\\*.*?\\*/"
    }
    val re = Regex(
        "($comment)|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'|\\b\\d+(?:\\.\\d+)?\\b|\\b[A-Za-z_]\\w*\\b",
        RegexOption.DOT_MATCHES_ALL
    )
    re.findAll(text).forEach { m ->
        val v = m.value
        val color = when {
            m.groups[1] != null -> C_COMMENT
            v.startsWith("\"") || v.startsWith("'") -> C_STRING
            v[0].isDigit() -> C_NUMBER
            v in CODE_KEYWORDS -> C_KEYWORD
            else -> null
        }
        if (color != null) addStyle(SpanStyle(color = color), m.range.first, m.range.last + 1)
    }
}

private val MD_INLINE = Regex("\\*\\*([^*]+)\\*\\*|\\*([^*]+)\\*|`([^`]+)`|\\[([^\\]]+)\\]\\(([^)]+)\\)")
private val MD_RULE = Regex("^(-{3,}|\\*{3,}|_{3,})$")

private fun AnnotatedString.Builder.appendInline(t: String) {
    var last = 0
    MD_INLINE.findAll(t).forEach { m ->
        if (m.range.first > last) append(t.substring(last, m.range.first))
        when {
            m.groups[1] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
            m.groups[2] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[2]) }
            m.groups[3] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33888888))) { append(m.groupValues[3]) }
            else -> withStyle(SpanStyle(color = C_NUMBER, textDecoration = TextDecoration.Underline)) { append(m.groupValues[4]) }
        }
        last = m.range.last + 1
    }
    if (last < t.length) append(t.substring(last))
}

private fun renderMarkdown(src: String): AnnotatedString = buildAnnotatedString {
    var inFence = false
    for (raw in src.lineSequence()) {
        val line = raw.trimEnd()
        if (line.trimStart().startsWith("```")) { inFence = !inFence; continue }
        if (inFence) {
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x22888888))) { append(line) }
            append("\n")
            continue
        }
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("#") -> {
                val lvl = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 6)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = (20 - lvl * 2).sp)) { appendInline(trimmed.drop(lvl).trim()) }
                append("\n")
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                append("  • "); appendInline(trimmed.drop(2)); append("\n")
            }
            trimmed.startsWith(">") -> withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = C_COMMENT)) {
                append("▎ "); appendInline(trimmed.drop(1).trim()); append("\n")
            }
            MD_RULE.matches(trimmed) -> append("────────────\n")
            else -> { appendInline(line); append("\n") }
        }
    }
}

private fun collectXmlText(stream: java.io.InputStream, paraTags: Set<String>, textTags: Set<String>?, limit: Int): String {
    val p = xmlParser(stream)
    val sb = StringBuilder()
    var paraDepth = 0
    var inText = false
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT && sb.length < limit) {
        when (ev) {
            XmlPullParser.START_TAG -> {
                val n = p.name
                if (n in paraTags) paraDepth++
                else if (textTags != null && n in textTags) inText = true
                else if (n == "w:tab") sb.append('\t')
                else if (n == "w:br" || n == "text:line-break") sb.append('\n')
            }
            XmlPullParser.TEXT -> {
                if (textTags == null) { if (paraDepth > 0) sb.append(p.text) } else if (inText) sb.append(p.text)
            }
            XmlPullParser.END_TAG -> {
                val n = p.name
                if (n in paraTags) {
                    paraDepth = (paraDepth - 1).coerceAtLeast(0)
                    if ((textTags != null || paraDepth == 0) && sb.isNotEmpty() && sb[sb.length - 1] != '\n') sb.append('\n')
                } else if (textTags != null && n in textTags) inText = false
            }
        }
        ev = p.next()
    }
    return sb.toString()
}

private fun previewPdf(file: File): RichPreview {
    return try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                val pages = renderer.pageCount
                if (pages == 0) return@use RichPreview(note = "PDF tidak memiliki halaman.")
                val page = renderer.openPage(0)
                try {
                    var w = 600
                    var h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    if (h > 1000) { w = (w * 1000f / h).toInt().coerceAtLeast(1); h = 1000 }
                    val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bm.eraseColor(0xFFFFFFFF.toInt())
                    page.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    RichPreview(bitmap = bm, facts = listOf("Halaman" to "$pages"))
                } finally { page.close() }
            } finally { renderer.close() }
        }
    } catch (_: SecurityException) {
        RichPreview(note = "PDF dilindungi password, pratinjau tidak tersedia.")
    }
}

private fun previewAudio(file: File): RichPreview {
    val mmr = MediaMetadataRetriever()
    try {
        mmr.setDataSource(file.absolutePath)
        fun md(key: Int): String? = mmr.extractMetadata(key)?.takeIf { it.isNotBlank() }
        val cover = mmr.embeddedPicture?.let { decodeSampledBytes(it, 512) }
        val facts = mutableListOf<Pair<String, String>>()
        md(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { facts.add("Judul" to it) }
        md(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { facts.add("Artis" to it) }
        md(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { facts.add("Album" to it) }
        md(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let { facts.add("Genre" to it) }
        md(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let { facts.add("Tahun" to it) }
        md(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { facts.add("Durasi" to formatDuration(it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())) }
        md(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { facts.add("Bitrate" to "${it / 1000} kbps") }
        return RichPreview(bitmap = cover, facts = facts)
    } finally {
        try { mmr.release() } catch (_: Exception) {}
    }
}

private suspend fun previewArchive(file: File): RichPreview {
    val (entries, locked) = listArchiveEntries(file, null)
    if (locked) return RichPreview(note = "Arsip dilindungi password. Buka arsip untuk memasukkan password.")
    if (entries.isEmpty()) return RichPreview(note = "Arsip kosong atau tidak dapat dibaca (mis. RAR5 belum didukung).")
    val dirs = entries.count { it.isDirectory }
    val total = entries.filter { !it.isDirectory }.sumOf { it.size }
    val top = LinkedHashMap<String, Boolean>()
    entries.forEach { e ->
        val clean = e.name.trim('/')
        if (clean.isEmpty()) return@forEach
        val first = clean.substringBefore('/')
        val isDir = e.isDirectory || clean.contains('/')
        top[first] = (top[first] ?: false) || isDir
    }
    val lines = top.entries.take(15).map { (n, isDir) -> if (isDir) "▸ $n/" else "· $n" } +
        (if (top.size > 15) listOf("… dan ${top.size - 15} lainnya") else emptyList())
    return RichPreview(
        lines = lines, linesTitle = "Isi (tingkat atas)",
        facts = listOf("Item" to "${entries.size} (${entries.size - dirs} file, $dirs folder)", "Ukuran asli" to formatSize(total))
    )
}

private fun previewApk(context: Context, file: File): RichPreview {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) pm.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(0))
    else @Suppress("DEPRECATION") pm.getPackageArchiveInfo(file.absolutePath, 0)
    if (info == null) return RichPreview(note = "APK tidak valid atau rusak.")
    val ai = info.applicationInfo ?: return RichPreview(facts = listOf("Package" to (info.packageName ?: "-")))
    ai.sourceDir = file.absolutePath
    ai.publicSourceDir = file.absolutePath
    val label = try { pm.getApplicationLabel(ai).toString() } catch (_: Exception) { file.nameWithoutExtension }
    val icon = try { ai.loadIcon(pm).toBitmap(128, 128) } catch (_: Exception) { null }
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    val facts = mutableListOf("Package" to (info.packageName ?: "-"), "Versi" to "${info.versionName ?: "-"} ($code)")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) facts.add("Min SDK" to "${ai.minSdkVersion}")
    facts.add("Target SDK" to "${ai.targetSdkVersion}")
    return RichPreview(bitmap = icon, title = label, facts = facts)
}

private fun previewSvg(file: File): RichPreview {
    if (file.length() > 5_000_000L) return RichPreview(note = "SVG terlalu besar untuk pratinjau.")
    val svg = FileInputStream(file).use { SVG.getFromInputStream(it) }
    val dw = svg.documentWidth
    val dh = svg.documentHeight
    val ratio = if (dw > 0f && dh > 0f) dh / dw else {
        val vb = svg.documentViewBox
        if (vb != null && vb.width() > 0f) vb.height() / vb.width() else 1f
    }
    val w = 512
    val h = (w * ratio).toInt().coerceIn(32, 1024)
    val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bm)
    canvas.drawColor(0xFFFFFFFF.toInt())
    canvas.drawPicture(svg.renderToPicture(w, h))
    return RichPreview(bitmap = bm, facts = listOf("Format" to "SVG (vektor)"))
}

private fun previewOffice(file: File, ext: String): RichPreview {
    ZipFile(file).use { zf ->
        val thumbEntry = listOf("docProps/thumbnail.jpeg", "docProps/thumbnail.png", "Thumbnails/thumbnail.png", "Thumbnails/thumbnail.jpg")
            .firstNotNullOfOrNull { zf.getEntry(it) }
        val thumb = thumbEntry?.takeIf { it.size in 1..8_000_000L }?.let { e -> zf.getInputStream(e).use { decodeSampledBytes(it.readBytes(), 512) } }
        val facts = mutableListOf<Pair<String, String>>()
        val text = when (ext) {
            "docx" -> zf.getEntry("word/document.xml")?.let { e -> zf.getInputStream(e).use { collectXmlText(it, setOf("w:p"), setOf("w:t"), 1200) } }
            "pptx" -> {
                val slides = zf.entries().asSequence().map { it.name }
                    .filter { Regex("ppt/slides/slide\\d+\\.xml").matches(it) }
                    .sortedBy { Regex("\\d+").find(it.substringAfterLast('/'))!!.value.toInt() }.toList()
                facts.add("Slide" to "${slides.size}")
                slides.take(3).mapIndexed { i, name ->
                    val body = zf.getInputStream(zf.getEntry(name)).use { collectXmlText(it, setOf("a:p"), setOf("a:t"), 500) }.trim()
                    "— Slide ${i + 1} —\n$body"
                }.joinToString("\n\n")
            }
            else -> zf.getEntry("content.xml")?.let { e -> zf.getInputStream(e).use { collectXmlText(it, setOf("text:p", "text:h"), null, 1200) } }
        }?.trim().orEmpty()
        facts.add("Jenis" to when (ext) { "docx" -> "Dokumen Word"; "pptx" -> "Presentasi PowerPoint"; "odt" -> "Dokumen OpenDocument"; else -> "Presentasi OpenDocument" })
        return RichPreview(
            bitmap = thumb, text = text.ifEmpty { null }, facts = facts,
            note = if (text.isEmpty() && thumb == null) "Tidak ada teks yang bisa ditampilkan." else null
        )
    }
}

private fun previewFont(file: File): RichPreview {
    val tf = android.graphics.Typeface.createFromFile(file)
    return RichPreview(typeface = tf, facts = listOf("Format" to file.extension.uppercase()))
}

private fun previewEpub(file: File): RichPreview {
    ZipFile(file).use { zf ->
        val container = zf.getEntry("META-INF/container.xml") ?: return RichPreview(note = "EPUB tidak valid.")
        var opfPath: String? = null
        zf.getInputStream(container).use { s ->
            val p = xmlParser(s)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT && opfPath == null) {
                if (ev == XmlPullParser.START_TAG && p.name == "rootfile") opfPath = p.getAttributeValue(null, "full-path")
                ev = p.next()
            }
        }
        val opf = opfPath ?: return RichPreview(note = "EPUB tidak valid.")
        val opfEntry = zf.getEntry(opf) ?: return RichPreview(note = "EPUB tidak valid.")
        val dir = opf.substringBeforeLast('/', "")
        var title: String? = null
        var author: String? = null
        var lang: String? = null
        var publisher: String? = null
        var coverId: String? = null
        class Item(val id: String, val href: String, val props: String)
        val items = ArrayList<Item>()
        zf.getInputStream(opfEntry).use { s ->
            val p = xmlParser(s)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "dc:title", "title" -> if (title == null) title = p.nextText().trim()
                        "dc:creator", "creator" -> if (author == null) author = p.nextText().trim()
                        "dc:language", "language" -> if (lang == null) lang = p.nextText().trim()
                        "dc:publisher", "publisher" -> if (publisher == null) publisher = p.nextText().trim()
                        "meta" -> if (p.getAttributeValue(null, "name") == "cover") coverId = p.getAttributeValue(null, "content")
                        "item" -> items.add(Item(p.getAttributeValue(null, "id") ?: "", p.getAttributeValue(null, "href") ?: "", p.getAttributeValue(null, "properties") ?: ""))
                    }
                }
                ev = p.next()
            }
        }
        val coverItem = items.firstOrNull { it.props.contains("cover-image") } ?: items.firstOrNull { it.id == coverId }
        val cover = coverItem?.let { ci ->
            val path = resolveZipPath(dir, android.net.Uri.decode(ci.href))
            zf.getEntry(path)?.takeIf { it.size in 1..8_000_000L }?.let { e -> zf.getInputStream(e).use { decodeSampledBytes(it.readBytes(), 512) } }
        }
        val facts = mutableListOf<Pair<String, String>>()
        author?.takeIf { it.isNotEmpty() }?.let { facts.add("Penulis" to it) }
        publisher?.takeIf { it.isNotEmpty() }?.let { facts.add("Penerbit" to it) }
        lang?.takeIf { it.isNotEmpty() }?.let { facts.add("Bahasa" to it) }
        return RichPreview(bitmap = cover, title = title?.takeIf { it.isNotEmpty() } ?: file.nameWithoutExtension, facts = facts)
    }
}

private fun previewMarkdown(file: File): RichPreview =
    RichPreview(styled = renderMarkdown(readHead(file, 4000)), editable = true)

private fun previewJson(file: File): RichPreview {
    val raw = readHead(file, 200_000)
    val big = file.length() > 200_000L
    val t = raw.trim()
    val root: Any? = if (big) null else try { if (t.startsWith("[")) JSONArray(t) else JSONObject(t) } catch (_: Exception) { null }
    val pretty = when (root) {
        is JSONObject -> root.toString(2).replace("\\/", "/")
        is JSONArray -> root.toString(2).replace("\\/", "/")
        else -> raw
    }
    val facts = mutableListOf<Pair<String, String>>()
    when (root) {
        is JSONObject -> facts.add("Struktur" to "Objek (${root.length()} kunci)")
        is JSONArray -> facts.add("Struktur" to "Array (${root.length()} elemen)")
        else -> facts.add("Struktur" to if (big) "File besar, ditampilkan apa adanya" else "Bukan JSON valid")
    }
    return RichPreview(styled = highlightJson(pretty.take(5000)), monospace = true, editable = true, facts = facts)
}

private fun previewCode(file: File, ext: String): RichPreview {
    val head = readHead(file, 6000)
    val styled = if (ext in XML_EXT) highlightXml(head) else highlightCode(head, ext)
    return RichPreview(styled = styled, monospace = true, editable = true, facts = listOf("Bahasa" to ext.uppercase()))
}

private fun previewSubtitle(file: File): RichPreview {
    val cues = parseSubtitleCues(readHead(file, 200_000))
    if (cues.isEmpty()) return RichPreview(note = "Tidak ada baris subtitle yang dikenali.", editable = true)
    val count = if (file.length() > 200_000L) "${cues.size}+" else "${cues.size}"
    return RichPreview(
        lines = cues.take(10).map { "${it.start}  ${it.body}" }, linesTitle = "Subtitle awal", editable = true,
        facts = listOf("Jumlah baris" to count, "Berakhir pada" to cues.last().end)
    )
}

private fun previewVcard(file: File): RichPreview {
    val (count, lines) = parseVcardSummaries(readHead(file, 200_000))
    if (count == 0) return RichPreview(note = "Tidak ada kontak yang dikenali.", editable = true)
    return RichPreview(lines = lines, linesTitle = "Kontak", facts = listOf("Jumlah kontak" to "$count"), editable = true)
}

private fun previewIcs(file: File): RichPreview {
    val (count, lines) = parseIcsSummaries(readHead(file, 200_000))
    if (count == 0) return RichPreview(note = "Tidak ada acara yang dikenali.", editable = true)
    return RichPreview(lines = lines, linesTitle = "Acara", facts = listOf("Jumlah acara" to "$count"), editable = true)
}

private fun previewSqlite(file: File): RichPreview {
    val db = try {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    } catch (_: Exception) {
        return RichPreview(note = "Bukan database SQLite, atau terenkripsi.")
    }
    try {
        val tables = ArrayList<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name", null).use { c ->
            while (c.moveToNext()) tables.add(c.getString(0))
        }
        fun q(name: String) = "\"" + name.replace("\"", "\"\"") + "\""
        val lines = tables.take(25).map { t ->
            val n = try { db.rawQuery("SELECT COUNT(*) FROM ${q(t)}", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L } } catch (_: Exception) { -1L }
            if (n >= 0) "$t  ($n baris)" else t
        }
        var rows: List<List<String>>? = null
        tables.firstOrNull()?.let { t ->
            db.rawQuery("SELECT * FROM ${q(t)} LIMIT 6", null).use { c ->
                val cols = minOf(c.columnCount, 6)
                val out = ArrayList<List<String>>()
                out.add(c.columnNames.take(cols))
                while (c.moveToNext()) {
                    out.add((0 until cols).map { i -> try { c.getString(i) ?: "NULL" } catch (_: Exception) { "‹blob›" } })
                }
                rows = out
            }
        }
        return RichPreview(
            lines = lines, linesTitle = "Tabel", table = rows,
            facts = listOf("Jumlah tabel" to "${tables.size}"),
            note = if (tables.isEmpty()) "Database tidak memiliki tabel." else null
        )
    } catch (_: Exception) {
        return RichPreview(note = "Database tidak dapat dibaca.")
    } finally {
        try { db.close() } catch (_: Exception) {}
    }
}

private fun previewHex(file: File): RichPreview? {
    if (file.length() == 0L) return null
    val buf = ByteArray(128)
    val n = FileInputStream(file).use { it.read(buf) }
    if (n <= 0) return null
    return RichPreview(
        text = hexDump(buf, n), monospace = true,
        facts = listOf("Pratinjau" to "Hex, ${n} byte pertama")
    )
}

suspend fun buildMediaFacts(file: File): RichPreview? = withContext(Dispatchers.IO) {
    try {
        if (isImageFile(file)) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, o)
            if (o.outWidth > 0) RichPreview(facts = listOf("Resolusi" to "${o.outWidth} × ${o.outHeight}")) else null
        } else {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(file.absolutePath)
                val facts = mutableListOf<Pair<String, String>>()
                val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                if (w != null && h != null) facts.add("Resolusi" to "$w × $h")
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?.let { facts.add("Durasi" to formatDuration(it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())) }
                if (facts.isEmpty()) null else RichPreview(facts = facts)
            } finally {
                try { mmr.release() } catch (_: Exception) {}
            }
        }
    } catch (_: Exception) { null }
}

suspend fun buildRichPreview(context: Context, file: File): RichPreview? = withContext(Dispatchers.IO) {
    if (!file.isFile) return@withContext null
    val ext = file.extension.lowercase()
    try {
        when {
            ext == "pdf" -> previewPdf(file)
            isAudioFile(file) -> previewAudio(file)
            isArchiveFile(file) -> previewArchive(file)
            ext == "apk" -> previewApk(context, file)
            ext == "svg" -> previewSvg(file)
            ext == "docx" || ext == "pptx" || ext == "odt" || ext == "odp" -> previewOffice(file, ext)
            ext == "ttf" || ext == "otf" -> previewFont(file)
            ext == "epub" -> previewEpub(file)
            ext == "md" || ext == "markdown" -> previewMarkdown(file)
            ext == "json" -> previewJson(file)
            ext == "srt" || ext == "vtt" -> previewSubtitle(file)
            ext == "vcf" -> previewVcard(file)
            ext == "ics" -> previewIcs(file)
            ext == "db" || ext == "sqlite" || ext == "sqlite3" || ext == "db3" -> previewSqlite(file)
            ext in XML_EXT || ext in CODE_EXT -> previewCode(file, ext)
            isTextFile(file) -> null
            else -> previewHex(file)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        RichPreview(note = "Pratinjau tidak dapat dibuat untuk file ini.")
    }
}

@Composable
fun PreviewTableView(rows: List<List<String>>, borderColor: Color) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .horizontalScroll(rememberScrollState()).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        rows.forEachIndexed { idx, row ->
            Row(
                modifier = Modifier.background(if (idx == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent).padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { cell ->
                    Text(
                        cell, fontSize = 10.sp, fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(min = 56.dp, max = 140.dp).padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            HorizontalDivider(color = borderColor.copy(alpha = 0.45f))
        }
    }
}

@Composable
fun RichPreviewBody(r: RichPreview, file: File, borderColor: Color, onEditText: (File) -> Unit) {
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        r.bitmap?.let {
            Image(it.asImageBitmap(), file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(8.dp)))
        }
        r.title?.let { Text(it, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        r.typeface?.let { tf ->
            val ff = FontFamily(tf)
            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("The quick brown fox jumps over the lazy dog", fontFamily = ff, fontSize = 16.sp)
                    Text("ABCDEFGHIJKLMNOPQRSTUVWXYZ", fontFamily = ff, fontSize = 14.sp)
                    Text("abcdefghijklmnopqrstuvwxyz", fontFamily = ff, fontSize = 14.sp)
                    Text("0123456789 !?@#%&*()", fontFamily = ff, fontSize = 14.sp)
                }
            }
        }
        r.styled?.let {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                Text(it, fontSize = 11.sp, fontFamily = if (r.monospace) FontFamily.Monospace else null, modifier = Modifier.padding(8.dp))
            }
        }
        r.text?.let {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                Text(it, fontSize = if (r.monospace) 9.sp else 11.sp, fontFamily = if (r.monospace) FontFamily.Monospace else null, modifier = Modifier.padding(8.dp))
            }
        }
        if (r.lines.isNotEmpty()) {
            r.linesTitle?.let { Text(it, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = soft) }
            r.lines.forEach { Text(it, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        r.table?.let { if (it.isNotEmpty()) PreviewTableView(it, borderColor) }
        r.note?.let { Text(it, fontSize = 11.sp, color = soft) }
        if (r.editable) TextButton(onClick = { onEditText(file) }) { Text(tr("Edit di Built-in Editor"), fontSize = 12.sp) }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0067C0), modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
}

@Composable
private fun SettingsSwitchRow(title: String, desc: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 14.sp)
            if (desc != null) Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> SettingsChoiceRow(title: String, options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, fontSize = 14.sp)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (label, value) ->
                val sel = value == selected
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.clickable { onSelect(value) }
                ) { Text(label, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    isDarkMode: Boolean, onToggleTheme: () -> Unit,
    showHiddenItems: Boolean, onShowHiddenChange: (Boolean) -> Unit,
    showFileExtensions: Boolean, onShowExtensionsChange: (Boolean) -> Unit,
    showItemCheckboxes: Boolean, onShowCheckboxesChange: (Boolean) -> Unit,
    groupBy: GroupBy, onGroupByChange: (GroupBy) -> Unit,
    foldersMode: FoldersMode, onFoldersModeChange: (FoldersMode) -> Unit,
    confirmDelete: Boolean, onConfirmDeleteChange: (Boolean) -> Unit,
    dragInEnabled: Boolean, onDragInChange: (Boolean) -> Unit,
    dynamicShortcuts: Boolean, onDynamicShortcutsChange: (Boolean) -> Unit,
    pinConfigured: Boolean,
    appLockEnabled: Boolean, onAppLockChange: (Boolean) -> Unit,
    biometricAvailable: Boolean,
    biometricEnabled: Boolean, onBiometricChange: (Boolean) -> Unit,
    autoLockBg: Boolean, onAutoLockBgChange: (Boolean) -> Unit,
    onSetupOrChangePin: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenSafBrowser: () -> Unit,
    onOpenShizukuBrowser: () -> Unit = {},
    onOpenWifiServer: () -> Unit = {},
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    onAppLanguageChange: (AppLanguage) -> Unit = {},
    installedVersion: String = "1.0",
    isCheckingUpdate: Boolean = false,
    onCheckUpdates: () -> Unit = {},
    shizukuInstalled: Boolean,
    bindings: Map<ShortcutAction, KeyBinding>,
    onRebind: (ShortcutAction) -> Unit, onResetBinding: (ShortcutAction) -> Unit, onResetAllBindings: () -> Unit,
    onOpenNewWindow: () -> Unit, onPinFolderShortcut: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.settings, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = s.close) }
                    }
                    HorizontalDivider()
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
                        SettingsSectionTitle(s.setAppearance)
                        SettingsSwitchRow(s.setDarkMode, null, isDarkMode) { onToggleTheme() }
                        SettingsSwitchRow(s.setShowHidden, s.setShowHiddenDesc, showHiddenItems, onShowHiddenChange)
                        SettingsSwitchRow(s.setShowExt, null, showFileExtensions, onShowExtensionsChange)
                        SettingsSwitchRow(s.setShowCheckboxes, s.setShowCheckboxesDesc, showItemCheckboxes, onShowCheckboxesChange)
                        SettingsChoiceRow(s.groupBy, GroupBy.values().map { tr(it.label) to it }, groupBy, onGroupByChange)
                        SettingsChoiceRow(s.folderOrder, FoldersMode.values().map { tr(it.label) to it }, foldersMode, onFoldersModeChange)

                        SettingsSectionTitle(s.setBehavior)
                        SettingsSwitchRow(s.setConfirmDelete, s.setConfirmDeleteDesc, confirmDelete, onConfirmDeleteChange)

                        SettingsSectionTitle(s.setSecurity)
                        SettingsSwitchRow(
                            s.setAppLock,
                            if (pinConfigured) s.setAppLockDescOn else s.setAppLockDescOff,
                            appLockEnabled,
                            onAppLockChange
                        )
                        if (biometricAvailable) {
                            SettingsSwitchRow(
                                s.setBiometric,
                                s.setBiometricDesc,
                                biometricEnabled,
                                onBiometricChange
                            )
                        }
                        SettingsSwitchRow(
                            s.setAutoLockBg,
                            s.setAutoLockBgDesc,
                            autoLockBg,
                            onAutoLockBgChange
                        )
                        Row(modifier = Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onSetupOrChangePin) {
                                Text(if (pinConfigured) s.setChangePin else s.setCreatePin, fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = onOpenVault) {
                                Text(s.setOpenVault, fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = onOpenShizukuBrowser) {
                                Text("Shizuku Explorer", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = onOpenSafBrowser) {
                                Text(s.setSafBrowser, fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = onOpenWifiServer) {
                                Text("Wi-Fi Server", fontSize = 12.sp)
                            }
                        }
                        Text(
                            if (shizukuInstalled) "Shizuku terdeteksi dan siap dihubungkan lewat tombol Shizuku Explorer di atas."
                            else s.setSafInfo,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                        )

                        SettingsSectionTitle(s.windowAndSystem)
                        SettingsSwitchRow(s.setAcceptDragIn, s.setAcceptDragInDesc, dragInEnabled, onDragInChange)
                        SettingsSwitchRow(s.setLauncherShortcuts, s.setLauncherShortcutsDesc, dynamicShortcuts, onDynamicShortcutsChange)
                        Text(
                            s.setDragOutHint,
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 4.dp)
                        )
                        Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenNewWindow) { Text(s.setOpenNewWindow, fontSize = 12.sp) }
                            OutlinedButton(onClick = onPinFolderShortcut) { Text(s.setPinFolderShortcut, fontSize = 12.sp) }
                        }

                        SettingsSectionTitle(s.languageSection)
                        Text(
                            s.languageHint,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppLanguage.values().forEach { lang ->
                                val selected = appLanguage == lang
                                FilterChip(
                                    selected = selected,
                                    onClick = { onAppLanguageChange(lang) },
                                    label = { Text(lang.label, fontSize = 12.sp) }
                                )
                            }
                        }

                        SettingsSectionTitle(s.appUpdatesSection)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${s.installedVersionPrefix}$installedVersion",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                            )
                            OutlinedButton(
                                enabled = !isCheckingUpdate,
                                onClick = onCheckUpdates
                            ) {
                                Text(if (isCheckingUpdate) s.checkingUpdates else s.checkUpdates, fontSize = 12.sp)
                            }
                        }

                        SettingsSectionTitle(s.aboutSection)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("FinManager v$installedVersion", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("Desktop Explorer–style Android file manager • firdian nugraha", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val ctx = LocalContext.current
                                    OutlinedButton(onClick = {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/firdiannugraha-source/File-manager")))
                                    }) {
                                        Text(s.viewGitHub, fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/firdiannugraha-source/File-manager/blob/main/CHANGELOG.md")))
                                    }) {
                                        Text(s.viewChangelog, fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/firdiannugraha-source/File-manager/issues/new")))
                                    }) {
                                        Text(s.reportBug, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        SettingsSectionTitle(s.keyboardShortcuts)
                        Text(
                            tr("Ketuk kombinasi untuk mengubahnya. Esc (batalkan pilihan) bersifat tetap."),
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 6.dp)
                        )
                        ShortcutAction.values().forEach { a ->
                            val current = bindings[a] ?: a.default
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr(a.label), fontSize = 13.sp, modifier = Modifier.weight(1f))
                                if (current != a.default) TextButton(onClick = { onResetBinding(a) }) { Text(tr("Reset"), fontSize = 11.sp) }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.clickable { onRebind(a) }
                                ) {
                                    Text(bindingLabel(current), fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                        TextButton(onClick = onResetAllBindings, modifier = Modifier.padding(top = 6.dp)) { Text(tr("Kembalikan semua pintasan ke bawaan"), fontSize = 12.sp) }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

fun getFileIconAndTint(file: File): Pair<ImageVector, Color> {
    if (file.isDirectory) return Icons.Rounded.Folder to Color(0xFFFFCA28)
    return when (file.extension.lowercase()) {
        "ttf", "otf" -> Icons.Rounded.TextFields to Color(0xFF455A64)
        "srt", "vtt" -> Icons.Rounded.Subtitles to Color(0xFF00897B)
        "vcf" -> Icons.Rounded.Contacts to Color(0xFF5C6BC0)
        "ics" -> Icons.Rounded.Event to Color(0xFFD81B60)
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
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic", "heif" -> Icons.Rounded.Image to Color(0xFF0288D1)
        "mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "3gp" -> Icons.Rounded.VideoFile to Color(0xFFE53935)
        "mp3", "wav", "m4a", "flac", "ogg", "aac", "wma" -> Icons.Rounded.AudioFile to Color(0xFFF57C00)
        else -> Icons.Rounded.InsertDriveFile to Color(0xFF78909C)
    }
}

@Composable
fun FileIconOrThumb(file: File, sizeDp: Int) {
    val context = LocalContext.current
    var thumb by remember(file) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file) {
        when {
            isImageFile(file) -> thumb = ThumbnailCache.loadCached(context, file, sizeDp.coerceAtLeast(128) * 2, isVideo = false)
            isVideoFile(file) -> thumb = ThumbnailCache.loadCached(context, file, sizeDp.coerceAtLeast(128) * 2, isVideo = true)
        }
    }
    val tagId = LocalFileTags.current[file.absolutePath]
    val tagColor = FILE_TAGS.firstOrNull { it.id == tagId }?.color
    Box {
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
        if (tagColor != null) {
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).size((sizeDp * 0.45f).coerceIn(7f, 12f).dp)
                    .clip(CircleShape).background(tagColor).border(1.dp, Color.White, CircleShape)
            )
        }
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
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = if (isSelected || isDropHovered) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (showPin) Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), modifier = Modifier.size(13.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickAccessCard(item: PinnedItem, isSelected: Boolean, cardBg: Color, borderColor: Color, modifier: Modifier = Modifier, onSelect: () -> Unit, onOpen: () -> Unit, onUnpin: (() -> Unit)? = null) {
    var pointerType by remember { mutableStateOf(PointerType.Touch) }
    var menuExpanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(color = cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor), modifier = Modifier.fillMaxWidth().height(90.dp).adaptiveItemPointer { pointerType = it }.pointerInput(onUnpin) { if (onUnpin != null) awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); if (ev.type == PointerEventType.Press && ev.buttons.isSecondaryPressed) { ev.changes.forEach { it.consume() }; menuExpanded = true } } } }.combinedClickable(onClick = { if (pointerType == PointerType.Mouse) onSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { if (pointerType != PointerType.Mouse && onUnpin != null) menuExpanded = true })) {
            Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), modifier = Modifier.size(14.dp).align(Alignment.TopEnd))
                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { Icon(item.icon, null, tint = item.iconTint, modifier = Modifier.size(30.dp)); Spacer(modifier = Modifier.height(6.dp)); Text(item.label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        if (onUnpin != null) DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) { DropdownMenuItem(text = { Text(tr("Open")) }, onClick = { menuExpanded = false; onOpen() }); DropdownMenuItem(text = { Text(tr("Unpin from Quick access")) }, onClick = { menuExpanded = false; onUnpin() }) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemDetailsRow(file: File, label: String, compactView: Boolean, isSelected: Boolean, isSelectionMode: Boolean, isDropHovered: Boolean, isPinned: Boolean, isFavorite: Boolean, selectedBg: Color, onBoundsChanged: (Rect) -> Unit, onSelect: () -> Unit, onToggleSelect: () -> Unit, onOpen: () -> Unit, onEditText: () -> Unit, onToggleFavorite: () -> Unit, onContextTrigger: () -> Unit, onTogglePin: () -> Unit, onExtract: () -> Unit, onCompress: () -> Unit, onProperties: () -> Unit, onRename: () -> Unit, onCopy: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var menuExpanded by remember { mutableStateOf(false) }; var pointerType by remember { mutableStateOf(PointerType.Touch) }; var ctxJustOpened by remember { mutableStateOf(false) }
    val vPad = if (compactView) 3.dp else 6.dp
    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(if (isDropHovered) Color(0xFF0067C0).copy(alpha = 0.2f) else if (isSelected) selectedBg else Color.Transparent).onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }.adaptiveItemPointer { pointerType = it }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val event = awaitPointerEvent(); if (event.type == PointerEventType.Press) { if (event.buttons.isSecondaryPressed) { event.changes.forEach { it.consume() }; ctxJustOpened = true; onContextTrigger(); menuExpanded = true } else ctxJustOpened = false } } } }.combinedClickable(onClick = { if (ctxJustOpened) ctxJustOpened = false else if (pointerType == PointerType.Mouse) onSelect() else if (isSelectionMode) onToggleSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { if (pointerType != PointerType.Mouse) { onContextTrigger(); menuExpanded = true } })) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = vPad), verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(2.2f), verticalAlignment = Alignment.CenterVertically) {
                FileIconOrThumb(file, if (compactView) 16 else 18); Spacer(modifier = Modifier.width(8.dp)); Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isFavorite) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Rounded.Star, contentDescription = tr("Favorite"), tint = Color(0xFFFFB300), modifier = Modifier.size(13.dp))
                }
            }
            Text(formatDate(file.lastModified()), fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.weight(1.3f))
            Text(getFileTypeLabel(file), fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.weight(0.9f))
            Text(if (file.isDirectory) (LocalFolderSizes.current[file.absolutePath]?.let { formatSize(it) } ?: "") else formatSize(file.length()), fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.weight(0.7f))
        }
        FileContextDropdown(menuExpanded, file, isPinned, isFavorite, { menuExpanded = false }, onOpen, onEditText, onToggleFavorite, onExtract, onCompress, onTogglePin, onProperties, onRename, onCopy, onMove, onDelete)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemRow(file: File, label: String, compactView: Boolean, isContentMode: Boolean, isSelected: Boolean, isSelectionMode: Boolean, isDropHovered: Boolean, isPinned: Boolean, isFavorite: Boolean, cardBg: Color, borderColor: Color, onBoundsChanged: (Rect) -> Unit, onSelect: () -> Unit, onToggleSelect: () -> Unit, onOpen: () -> Unit, onEditText: () -> Unit, onToggleFavorite: () -> Unit, onContextTrigger: () -> Unit, onTogglePin: () -> Unit, onExtract: () -> Unit, onCompress: () -> Unit, onProperties: () -> Unit, onRename: () -> Unit, onCopy: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var menuExpanded by remember { mutableStateOf(false) }; var pointerType by remember { mutableStateOf(PointerType.Touch) }; var ctxJustOpened by remember { mutableStateOf(false) }
    val vPad = if (compactView) 4.dp else 8.dp
    val iconSz = if (isContentMode) 34 else if (compactView) 22 else 28
    Surface(color = if (isDropHovered) Color(0xFF0067C0).copy(alpha = 0.16f) else cardBg, shape = RoundedCornerShape(6.dp), border = BorderStroke(if (isSelected || isDropHovered) 1.5.dp else 1.dp, borderColor), modifier = Modifier.fillMaxWidth().onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }.adaptiveItemPointer { pointerType = it }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val event = awaitPointerEvent(); if (event.type == PointerEventType.Press) { if (event.buttons.isSecondaryPressed) { event.changes.forEach { it.consume() }; ctxJustOpened = true; onContextTrigger(); menuExpanded = true } else ctxJustOpened = false } } } }.combinedClickable(onClick = { if (ctxJustOpened) ctxJustOpened = false else if (pointerType == PointerType.Mouse) onSelect() else if (isSelectionMode) onToggleSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { if (pointerType != PointerType.Mouse) { onContextTrigger(); menuExpanded = true } })) {
        Row(modifier = Modifier.padding(start = 12.dp, top = vPad, bottom = vPad, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FileIconOrThumb(file, iconSz); Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (isFavorite) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Rounded.Star, contentDescription = tr("Favorite"), tint = Color(0xFFFFB300), modifier = Modifier.size(14.dp))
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
    var menuExpanded by remember { mutableStateOf(false) }; var pointerType by remember { mutableStateOf(PointerType.Touch) }; var ctxJustOpened by remember { mutableStateOf(false) }
    Surface(color = if (isDropHovered) Color(0xFF0067C0).copy(alpha = 0.16f) else cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(if (isSelected || isDropHovered) 1.5.dp else 1.dp, borderColor), modifier = Modifier.onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }.adaptiveItemPointer { pointerType = it }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val event = awaitPointerEvent(); if (event.type == PointerEventType.Press) { if (event.buttons.isSecondaryPressed) { event.changes.forEach { it.consume() }; ctxJustOpened = true; onContextTrigger(); menuExpanded = true } else ctxJustOpened = false } } } }.combinedClickable(onClick = { if (ctxJustOpened) ctxJustOpened = false else if (pointerType == PointerType.Mouse) onSelect() else if (isSelectionMode) onToggleSelect() else onOpen() }, onDoubleClick = onOpen, onLongClick = { if (pointerType != PointerType.Mouse) { onContextTrigger(); menuExpanded = true } })) {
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
                        Icon(Icons.Rounded.Star, contentDescription = tr("Favorite"), tint = Color(0xFFFFB300), modifier = Modifier.size(15.dp).align(Alignment.TopStart))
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
        DropdownMenuItem(text = { Text(tr("Open")) }, onClick = { onDismiss(); onOpen() })
        DropdownMenuItem(text = { Text(if (isFavorite) "Remove from Favorites" else "Add to Favorites") }, onClick = { onDismiss(); onToggleFavorite() })
        if (isTextFile(file)) DropdownMenuItem(text = { Text(tr("Edit Text")) }, onClick = { onDismiss(); onEditText() })
        if (isArchiveFile(file)) DropdownMenuItem(text = { Text(tr("Extract here")) }, onClick = { onDismiss(); onExtract() })
        DropdownMenuItem(text = { Text(tr("Compress to ZIP")) }, onClick = { onDismiss(); onCompress() })
        if (file.isDirectory) DropdownMenuItem(text = { Text(if (isPinned) "Unpin from Quick access" else "Pin to Quick access") }, onClick = { onDismiss(); onTogglePin() })
        DropdownMenuItem(text = { Text(tr("Rename")) }, onClick = { onDismiss(); onRename() })
        DropdownMenuItem(text = { Text(tr("Copy")) }, onClick = { onDismiss(); onCopy() })
        DropdownMenuItem(text = { Text(tr("Move")) }, onClick = { onDismiss(); onMove() })
        DropdownMenuItem(text = { Text(tr("Properties")) }, onClick = { onDismiss(); onProperties() })
        val extraActions = LocalFileActions.current(file)
        if (extraActions.isNotEmpty()) HorizontalDivider()
        extraActions.forEach { (label, action) ->
            DropdownMenuItem(text = { Text(label, fontSize = 13.sp) }, onClick = { onDismiss(); action() })
        }
        HorizontalDivider()
        DropdownMenuItem(text = { Text(tr("Delete"), color = Color(0xFFE53935)) }, onClick = { onDismiss(); onDelete() })
    }
}

data class StorageSummary(val usedRatio: Float, val freeText: String, val totalText: String)

fun getStorageSummary(dir: File): StorageSummary = try { val s = StatFs(dir.path); val t = s.totalBytes; val f = s.availableBytes; StorageSummary(if (t > 0) (t - f).toFloat() / t.toFloat() else 0f, formatSize(f), formatSize(t)) } catch (_: Exception) { StorageSummary(0f, "0 B", "0 B") }
fun formatSize(bytes: Long): String { if (bytes < 1024) return "$bytes B"; val kb = bytes / 1024.0; if (kb < 1024) return String.format("%.1f KB", kb); val mb = kb / 1024.0; if (mb < 1024) return String.format("%.1f MB", mb); return String.format("%.1f GB", mb / 1024.0) }
fun formatDuration(ms: Int): String { val s = (ms / 1000).coerceAtLeast(0); return String.format("%d:%02d", s / 60, s % 60) }
fun formatDate(millis: Long): String = try { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(millis)) } catch (_: Exception) { "-" }
fun getFileTypeLabel(file: File): String = if (file.isDirectory) "Folder" else if (file.extension.isNotEmpty()) "${file.extension.uppercase()} File" else "File"

fun sortFilesList(raw: List<File>, sortOption: SortOption, foldersMode: FoldersMode = FoldersMode.FIRST): List<File> {
    // Ambil atribut file sekali saja (bukan di dalam comparator) supaya sorting folder besar tidak lambat.
    class Row(val file: File, val isDir: Boolean, val name: String, val size: Long, val modified: Long)
    val needSize = sortOption == SortOption.SIZE_DESC || sortOption == SortOption.SIZE_ASC
    val needDate = sortOption == SortOption.DATE_DESC || sortOption == SortOption.DATE_ASC
    val rows = raw.map { f ->
        val dir = f.isDirectory
        Row(f, dir, f.name.lowercase(), if (needSize && !dir) f.length() else 0L, if (needDate) f.lastModified() else 0L)
    }
    val byName = Comparator<Row> { a, b -> naturalCompare(a.name, b.name) }
    val byNameDesc = Comparator<Row> { a, b -> naturalCompare(b.name, a.name) }
    val dirsFirst: Comparator<Row> = when (foldersMode) {
        FoldersMode.FIRST -> Comparator { a, b -> if (a.isDir == b.isDir) 0 else if (a.isDir) -1 else 1 }
        FoldersMode.LAST -> Comparator { a, b -> if (a.isDir == b.isDir) 0 else if (a.isDir) 1 else -1 }
        FoldersMode.MIXED -> Comparator { _, _ -> 0 }
    }
    val main: Comparator<Row> = when (sortOption) {
        SortOption.NAME_ASC -> byName
        SortOption.NAME_DESC -> byNameDesc
        SortOption.SIZE_DESC -> compareByDescending<Row> { it.size }.then(byName)
        SortOption.SIZE_ASC -> compareBy<Row> { it.size }.then(byName)
        SortOption.DATE_DESC -> compareByDescending<Row> { it.modified }.then(byName)
        SortOption.DATE_ASC -> compareBy<Row> { it.modified }.then(byName)
        SortOption.TYPE_ASC -> compareBy<Row> { if (it.isDir) "" else it.file.extension.lowercase() }.then(byName)
    }
    return rows.sortedWith(dirsFirst.then(main)).map { it.file }
}

fun isArchiveFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("zip", "rar", "7z", "tar", "gz", "tgz")
fun isImageFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
fun isSpreadsheetFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("xlsx", "xls", "csv")
fun isVideoFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("mp4", "mkv", "avi", "mov", "webm")
fun isAudioFile(file: File): Boolean = file.isFile && file.extension.lowercase() in setOf("mp3", "wav", "m4a", "flac", "ogg")
fun isTextFile(file: File): Boolean = isCodeOrPlainTextFile(file) || (file.isFile && file.extension.lowercase() in setOf(
    "txt", "md", "markdown", "json", "xml", "kt", "kts", "java", "html", "htm", "xhtml", "css", "js", "ts", "tsx", "jsx", "vue",
    "csv", "log", "ini", "conf", "cfg", "properties", "gradle", "yaml", "yml", "toml", "sh", "bat", "py", "rb",
    "c", "cpp", "h", "hpp", "cs", "go", "rs", "php", "sql", "swift", "dart", "lua", "srt", "vtt", "vcf", "ics", "tex"
))

suspend fun downloadFromUrl(urlStr: String, dest: File): Boolean = withContext(Dispatchers.IO) {
    val tmp = File(dest.parentFile, dest.name + ".part")
    try {
        var current = URL(urlStr)
        var redirects = 0
        while (true) {
            val conn = current.openConnection() as HttpURLConnection
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc == null) return@withContext false
                current = URL(current, loc)
                redirects++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext false
            }
            conn.inputStream.use { inp -> FileOutputStream(tmp).use { out -> inp.copyTo(out) } }
            conn.disconnect()
            break
        }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    } catch (e: CancellationException) {
        tmp.delete()
        throw e
    } catch (_: Exception) {
        tmp.delete()
        false
    }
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
    } catch (_: Exception) { Toast.makeText(context, tr("Gagal membuka installer APK"), Toast.LENGTH_SHORT).show() }
}

suspend fun loadThumbnail(file: File, targetSize: Int): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > targetSize * 2 || opts.outHeight / sample > targetSize * 2) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        if (decoded != null) return@withContext decoded

        if (file.extension.lowercase() in setOf("heic", "heif")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(file)
                return@withContext ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = maxOf(info.size.width, info.size.height)
                    if (maxDim > targetSize) {
                        val ratio = maxDim.toFloat() / targetSize.toFloat()
                        decoder.setTargetSize(
                            (info.size.width / ratio).toInt().coerceAtLeast(1),
                            (info.size.height / ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val retriever = MediaMetadataRetriever()
                return@withContext try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.frameAtTime
                } finally {
                    try { retriever.release() } catch (_: Exception) {}
                }
            }
        }
        null
    } catch (_: Throwable) { null }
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

private fun openRar(archiveFile: File, password: String?): Archive =
    if (password.isNullOrEmpty()) Archive(archiveFile) else Archive(archiveFile, password)

suspend fun listArchiveEntries(archiveFile: File, password: String? = null): Pair<List<ArchiveEntryItem>, Boolean> = withContext(Dispatchers.IO) {
    val result = mutableListOf<ArchiveEntryItem>()
    val ext = archiveFile.extension.lowercase()
    val nameLower = archiveFile.name.lowercase()
    try {
        when {
            ext == "zip" -> {
                val z4j = net.lingala.zip4j.ZipFile(archiveFile)
                val encrypted = z4j.use { it.isEncrypted }
                val isSplit = try { net.lingala.zip4j.ZipFile(archiveFile).use { it.isSplitArchive } } catch (_: Exception) { false }
                if (encrypted && password.isNullOrEmpty()) return@withContext emptyList<ArchiveEntryItem>() to true
                if (isSplit || encrypted) {
                    val opener = if (!password.isNullOrEmpty()) net.lingala.zip4j.ZipFile(archiveFile, password.toCharArray()) else net.lingala.zip4j.ZipFile(archiveFile)
                    opener.use { zf ->
                        zf.fileHeaders.forEach { fh ->
                            ensureActive()
                            result.add(ArchiveEntryItem(fh.fileName, fh.isDirectory, fh.uncompressedSize.coerceAtLeast(0L)))
                        }
                    }
                } else {
                    ZipFile(archiveFile).use { zf ->
                        val entries = zf.entries()
                        while (entries.hasMoreElements()) {
                            val e = entries.nextElement()
                            result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L)))
                        }
                    }
                }
            }
            ext == "7z" -> {
                val b = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) b.setPassword(password.toCharArray())
                b.get().use { sz ->
                    var e = sz.nextEntry
                    while (e != null) {
                        ensureActive()
                        result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L)))
                        e = sz.nextEntry
                    }
                }
            }
            ext == "rar" -> {
                if (isRar5Archive(archiveFile)) {
                    return@withContext emptyList<ArchiveEntryItem>() to false
                }
                openRar(archiveFile, password).use { a ->
                    var h = a.nextFileHeader()
                    while (h != null) {
                        ensureActive()
                        result.add(ArchiveEntryItem(h.fileName.replace("\\", "/"), h.isDirectory, h.fullUnpackSize.coerceAtLeast(0L)))
                        h = a.nextFileHeader()
                    }
                }
            }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g ->
                TarArchiveInputStream(g).use { t ->
                    var e = t.nextEntry
                    while (e != null) {
                        ensureActive()
                        result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L)))
                        e = t.nextEntry
                    }
                }
            }
            ext == "tar" -> TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { t ->
                var e = t.nextEntry
                while (e != null) {
                    ensureActive()
                    result.add(ArchiveEntryItem(e.name, e.isDirectory, e.size.coerceAtLeast(0L)))
                    e = t.nextEntry
                }
            }
            ext == "gz" -> result.add(ArchiveEntryItem(archiveFile.nameWithoutExtension.ifEmpty { "extracted" }, false, archiveFile.length()))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Hanya anggap "butuh password" kalau memang tanda-tandanya password; arsip rusak bukan masalah password.
        val msg = e.message?.lowercase() ?: ""
        val locked = e is org.apache.commons.compress.PasswordRequiredException ||
            msg.contains("password") || msg.contains("encrypted") ||
            (ext == "7z" && !password.isNullOrEmpty())
        return@withContext emptyList<ArchiveEntryItem>() to locked
    }
    result.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) to false
}

suspend fun extractSingleEntry(archiveFile: File, targetEntryName: String, destDir: File, password: String? = null): Boolean = withContext(Dispatchers.IO) {
    try {
        if (!destDir.exists()) destDir.mkdirs()
        val ext = archiveFile.extension.lowercase()
        val nameLower = archiveFile.name.lowercase()
        val plainName = File(targetEntryName.trimEnd('/')).name
        val dot = plainName.lastIndexOf('.')
        // Jangan menimpa file yang sudah ada di folder tujuan.
        val outFile = uniqueFile(destDir, if (dot > 0) plainName.substring(0, dot) else plainName, if (dot > 0) plainName.substring(dot) else "")
        when {
            ext == "zip" -> {
                if (!password.isNullOrEmpty()) {
                    net.lingala.zip4j.ZipFile(archiveFile, password.toCharArray()).use { it.extractFile(targetEntryName, destDir.absolutePath, outFile.name) }
                    return@withContext true
                }
                ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        ensureActive()
                        if (e.name == targetEntryName && !e.isDirectory) {
                            FileOutputStream(outFile).use { z.copyTo(it) }
                            return@withContext true
                        }
                        z.closeEntry()
                        e = z.nextEntry
                    }
                }
                false
            }
            ext == "7z" -> {
                val b = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) b.setPassword(password.toCharArray())
                b.get().use { sz ->
                    var e = sz.nextEntry
                    val buf = ByteArray(8192)
                    while (e != null) {
                        ensureActive()
                        if (e.name == targetEntryName && !e.isDirectory) {
                            FileOutputStream(outFile).use { f -> var r: Int; while (sz.read(buf).also { r = it } != -1) f.write(buf, 0, r) }
                            return@withContext true
                        }
                        e = sz.nextEntry
                    }
                }
                false
            }
            ext == "rar" -> {
                openRar(archiveFile, password).use { a ->
                    var h = a.nextFileHeader()
                    while (h != null) {
                        ensureActive()
                        if (h.fileName.replace("\\", "/") == targetEntryName && !h.isDirectory) {
                            FileOutputStream(outFile).use { a.extractFile(h, it) }
                            return@withContext true
                        }
                        h = a.nextFileHeader()
                    }
                }
                false
            }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g ->
                    TarArchiveInputStream(g).use { t ->
                        var e = t.nextEntry
                        while (e != null) {
                            ensureActive()
                            if (e.name == targetEntryName && !e.isDirectory) {
                                FileOutputStream(outFile).use { t.copyTo(it) }
                                return@withContext true
                            }
                            e = t.nextEntry
                        }
                    }
                }
                false
            }
            ext == "tar" -> {
                TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { t ->
                    var e = t.nextEntry
                    while (e != null) {
                        ensureActive()
                        if (e.name == targetEntryName && !e.isDirectory) {
                            FileOutputStream(outFile).use { t.copyTo(it) }
                            return@withContext true
                        }
                        e = t.nextEntry
                    }
                }
                false
            }
            ext == "gz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g -> FileOutputStream(outFile).use { g.copyTo(it) } }
                true
            }
            else -> false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

suspend fun extractArchive(archiveFile: File, destDir: File, password: String? = null): Boolean = withContext(Dispatchers.IO) {
    val createdDest = !destDir.exists()
    try {
        if (createdDest) destDir.mkdirs()
        val ext = archiveFile.extension.lowercase()
        val nameLower = archiveFile.name.lowercase()
        when {
            ext == "zip" -> {
                val isSplit = try { net.lingala.zip4j.ZipFile(archiveFile).use { it.isSplitArchive } } catch (_: Exception) { false }
                if (!password.isNullOrEmpty() || isSplit) {
                    // zip4j mendukung ZIP terenkripsi & split archive (.z01/.zip) dan memvalidasi path traversal sendiri.
                    val zf = if (!password.isNullOrEmpty()) net.lingala.zip4j.ZipFile(archiveFile, password.toCharArray()) else net.lingala.zip4j.ZipFile(archiveFile)
                    zf.use { it.extractAll(destDir.absolutePath) }
                } else {
                    ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { z ->
                        var e = z.nextEntry
                        while (e != null) {
                            ensureActive()
                            val out = File(destDir, e.name)
                            if (!isPathInside(out, destDir)) throw SecurityException("Path traversal: ${e.name}")
                            if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { z.copyTo(it) } }
                            z.closeEntry()
                            e = z.nextEntry
                        }
                    }
                }
                true
            }
            ext == "7z" -> {
                val b = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) b.setPassword(password.toCharArray())
                b.get().use { sz ->
                    var e = sz.nextEntry
                    val buf = ByteArray(8192)
                    while (e != null) {
                        ensureActive()
                        val out = File(destDir, e.name)
                        if (!isPathInside(out, destDir)) throw SecurityException("Path traversal: ${e.name}")
                        if (e.isDirectory) out.mkdirs() else {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { f -> var r: Int; while (sz.read(buf).also { r = it } != -1) f.write(buf, 0, r) }
                        }
                        e = sz.nextEntry
                    }
                }
                true
            }
            ext == "rar" -> {
                if (isRar5Archive(archiveFile)) {
                    if (createdDest) destDir.deleteRecursively()
                    return@withContext false
                }
                openRar(archiveFile, password).use { a ->
                    var h = a.nextFileHeader()
                    while (h != null) {
                        ensureActive()
                        val out = File(destDir, h.fileName.replace("\\", "/"))
                        if (!isPathInside(out, destDir)) throw SecurityException("Path traversal: ${h.fileName}")
                        if (h.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { a.extractFile(h, it) } }
                        h = a.nextFileHeader()
                    }
                }
                true
            }
            nameLower.endsWith(".tar.gz") || ext == "tgz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g ->
                    TarArchiveInputStream(g).use { t ->
                        var e = t.nextEntry
                        while (e != null) {
                            ensureActive()
                            val out = File(destDir, e.name)
                            if (!isPathInside(out, destDir)) throw SecurityException("Path traversal: ${e.name}")
                            if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { t.copyTo(it) } }
                            e = t.nextEntry
                        }
                    }
                }
                true
            }
            ext == "tar" -> {
                TarArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { t ->
                    var e = t.nextEntry
                    while (e != null) {
                        ensureActive()
                        val out = File(destDir, e.name)
                        if (!isPathInside(out, destDir)) throw SecurityException("Path traversal: ${e.name}")
                        if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); FileOutputStream(out).use { t.copyTo(it) } }
                        e = t.nextEntry
                    }
                }
                true
            }
            ext == "gz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { g ->
                    FileOutputStream(File(destDir, archiveFile.nameWithoutExtension.ifEmpty { "extracted" })).use { g.copyTo(it) }
                }
                true
            }
            else -> false
        }
    } catch (e: CancellationException) {
        if (createdDest) destDir.deleteRecursively()
        throw e
    } catch (_: Exception) {
        // Hapus folder hasil ekstraksi setengah jadi (hanya jika folder ini dibuat oleh proses ini).
        if (createdDest) destDir.deleteRecursively()
        false
    }
}

suspend fun compressToZip(files: List<File>, outputZip: File, onProgress: (Float, String) -> Unit = { _, _ -> }): Boolean = withContext(Dispatchers.IO) {
    try {
        val total = files.size.coerceAtLeast(1)
        ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
            fun addFile(file: File, baseName: String) {
                ensureActive()
                if (file.absolutePath == outputZip.absolutePath) return
                if (file.isDirectory) {
                    val children = file.listFiles() ?: emptyArray()
                    if (children.isEmpty()) { zos.putNextEntry(ZipEntry("$baseName/")); zos.closeEntry() }
                    else children.forEach { addFile(it, "$baseName/${it.name}") }
                } else {
                    zos.putNextEntry(ZipEntry(baseName)); FileInputStream(file).use { it.copyTo(zos) }; zos.closeEntry()
                }
            }
            files.forEachIndexed { idx, f -> ensureActive(); onProgress(idx.toFloat() / total.toFloat(), f.name); addFile(f, f.name) }
        }
        onProgress(1f, outputZip.name)
        true
    } catch (e: CancellationException) {
        outputZip.delete()
        throw e
    } catch (_: Exception) {
        // Jangan tinggalkan ZIP rusak/setengah jadi.
        outputZip.delete()
        false
    }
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
        Toast.makeText(context, tr("Tidak ada aplikasi untuk membuka file ini"), Toast.LENGTH_SHORT).show()
    }
}


fun resolveUriToFile(context: Context, uri: Uri): File? {
    return try {
        when (uri.scheme?.lowercase()) {
            "file" -> uri.path?.let { File(it) }
            "content" -> {
                var displayName: String? = null
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx)
                    }
                }
                val safeName = (displayName?.takeIf { it.isNotBlank() } ?: "opened_${System.currentTimeMillis()}").replace(Regex("[\\\\/:*?\"<>|]"), "_").let { if (it == "." || it == "..") "opened_${System.currentTimeMillis()}" else it }
                val outDir = File(context.cacheDir, "opened_external").apply { if (!exists()) mkdirs() }
                val now = System.currentTimeMillis()
                outDir.listFiles()?.forEach { if (now - it.lastModified() > 24L * 60L * 60L * 1000L) it.deleteRecursively() }
                val outFile = File(outDir, safeName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                if (outFile.exists()) outFile else null
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }
}

private class RawCell(val col: Int, val type: String, val text: String)

private fun xmlParser(stream: java.io.InputStream): XmlPullParser =
    android.util.Xml.newPullParser().apply { setInput(stream, null) }

private fun colIndexFromRef(ref: String): Int {
    var n = 0
    for (ch in ref) {
        if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1)
        else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1)
        else break
    }
    return n - 1
}

/** Baca sheet secara streaming (hemat memori) dan hormati posisi kolom dari atribut r="B3". */
private fun parseSheetRows(stream: java.io.InputStream, maxRows: Int, maxCols: Int): List<List<RawCell>> {
    val p = xmlParser(stream)
    val rows = mutableListOf<List<RawCell>>()
    var current: MutableList<RawCell>? = null
    var nextCol = 0
    var cellType = ""
    var cellCol = 0
    var inV = false
    var inIs = false
    var inT = false
    val sb = StringBuilder()
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
        when (ev) {
            XmlPullParser.START_TAG -> when (p.name) {
                "row" -> { if (rows.size >= maxRows) return rows; current = mutableListOf(); nextCol = 0 }
                "c" -> {
                    cellType = p.getAttributeValue(null, "t") ?: ""
                    val ref = p.getAttributeValue(null, "r")
                    val idx = if (ref != null) colIndexFromRef(ref) else -1
                    cellCol = if (idx >= 0) idx else nextCol
                    nextCol = cellCol + 1
                    sb.setLength(0)
                }
                "v" -> inV = true
                "is" -> inIs = true
                "t" -> if (inIs) inT = true
            }
            XmlPullParser.TEXT -> if (inV || inT) sb.append(p.text)
            XmlPullParser.END_TAG -> when (p.name) {
                "v" -> inV = false
                "t" -> inT = false
                "is" -> inIs = false
                "c" -> if (cellCol < maxCols) current?.add(RawCell(cellCol, cellType, sb.toString()))
                "row" -> { current?.let { rows.add(it) }; current = null }
            }
        }
        ev = p.next()
    }
    return rows
}

private fun readSharedStrings(stream: java.io.InputStream, needed: Set<Int>): Map<Int, String> {
    val maxNeeded = needed.maxOrNull() ?: return emptyMap()
    val out = HashMap<Int, String>()
    val p = xmlParser(stream)
    var idx = -1
    var inT = false
    var inPhonetic = false
    val sb = StringBuilder()
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
        when (ev) {
            XmlPullParser.START_TAG -> when (p.name) {
                "si" -> { idx++; sb.setLength(0) }
                "rPh" -> inPhonetic = true
                "t" -> if (!inPhonetic) inT = true
            }
            XmlPullParser.TEXT -> if (inT) sb.append(p.text)
            XmlPullParser.END_TAG -> when (p.name) {
                "t" -> inT = false
                "rPh" -> inPhonetic = false
                "si" -> {
                    if (idx in needed) out[idx] = sb.toString()
                    if (idx >= maxNeeded) return out
                }
            }
        }
        ev = p.next()
    }
    return out
}

private fun findFirstSheetPath(zf: ZipFile): String? {
    try {
        val wb = zf.getEntry("xl/workbook.xml")
        val rels = zf.getEntry("xl/_rels/workbook.xml.rels")
        if (wb != null && rels != null) {
            var rid: String? = null
            zf.getInputStream(wb).use { s ->
                val p = xmlParser(s)
                var ev = p.eventType
                while (ev != XmlPullParser.END_DOCUMENT && rid == null) {
                    if (ev == XmlPullParser.START_TAG && p.name == "sheet") rid = p.getAttributeValue(null, "r:id")
                    ev = p.next()
                }
            }
            val wanted = rid
            if (wanted != null) {
                var target: String? = null
                zf.getInputStream(rels).use { s ->
                    val p = xmlParser(s)
                    var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT && target == null) {
                        if (ev == XmlPullParser.START_TAG && p.name == "Relationship" && p.getAttributeValue(null, "Id") == wanted) {
                            target = p.getAttributeValue(null, "Target")
                        }
                        ev = p.next()
                    }
                }
                val t = target
                if (t != null) {
                    val path = if (t.startsWith("/")) t.removePrefix("/") else "xl/$t"
                    if (zf.getEntry(path) != null) return path
                }
            }
        }
    } catch (_: Exception) {}
    return zf.entries().asSequence().map { it.name }
        .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
        .sorted().firstOrNull()
}

private fun parseCsvPreview(file: File, maxRows: Int, maxCols: Int): List<List<String>> {
    val text = file.bufferedReader().use { r ->
        val buf = CharArray(256 * 1024)
        val n = r.read(buf)
        if (n <= 0) "" else String(buf, 0, n)
    }.removePrefix("\uFEFF")
    val firstLine = text.lineSequence().firstOrNull() ?: return emptyList()
    val delim = listOf(',', ';', '\t').maxByOrNull { d -> firstLine.count { it == d } }
        ?.takeIf { firstLine.contains(it) } ?: ','
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val sb = StringBuilder()
    var inQuotes = false
    fun endField() { row.add(sb.toString().trim()); sb.setLength(0) }
    fun endRow() {
        endField()
        if (row.any { it.isNotBlank() }) rows.add(row.take(maxCols))
        row = mutableListOf()
    }
    var i = 0
    while (i < text.length && rows.size < maxRows) {
        val ch = text[i]
        when {
            inQuotes -> if (ch == '"') {
                if (i + 1 < text.length && text[i + 1] == '"') { sb.append('"'); i++ } else inQuotes = false
            } else sb.append(ch)
            ch == '"' -> inQuotes = true
            ch == delim -> endField()
            ch == '\r' -> {}
            ch == '\n' -> endRow()
            else -> sb.append(ch)
        }
        i++
    }
    if (rows.size < maxRows && (sb.isNotEmpty() || row.isNotEmpty())) endRow()
    return rows
}

suspend fun readSpreadsheetPreview(file: File, maxRows: Int = 25, maxCols: Int = 8): List<List<String>> = withContext(Dispatchers.IO) {
    try {
        when (file.extension.lowercase()) {
            "csv" -> parseCsvPreview(file, maxRows, maxCols)
            "xlsx" -> ZipFile(file).use { zf ->
                val sheetPath = findFirstSheetPath(zf) ?: return@use emptyList<List<String>>()
                val sheetEntry = zf.getEntry(sheetPath) ?: return@use emptyList<List<String>>()
                val raw = zf.getInputStream(sheetEntry).use { parseSheetRows(it, maxRows, maxCols) }
                val needed = HashSet<Int>()
                raw.forEach { row -> row.forEach { c -> if (c.type == "s") c.text.trim().toIntOrNull()?.let { needed.add(it) } } }
                val shared: Map<Int, String> = zf.getEntry("xl/sharedStrings.xml")
                    ?.let { e -> zf.getInputStream(e).use { readSharedStrings(it, needed) } } ?: emptyMap()
                raw.mapNotNull { row ->
                    if (row.isEmpty()) return@mapNotNull null
                    val width = (row.maxOf { it.col } + 1).coerceAtMost(maxCols)
                    val cells = MutableList(width) { "" }
                    row.forEach { c ->
                        if (c.col in 0 until width) {
                            cells[c.col] = when (c.type) {
                                "s" -> c.text.trim().toIntOrNull()?.let { shared[it] } ?: ""
                                "b" -> if (c.text.trim() == "1") "TRUE" else "FALSE"
                                else -> c.text
                            }
                        }
                    }
                    if (cells.any { it.isNotBlank() }) cells else null
                }
            }
            else -> emptyList()
        }
    } catch (_: Exception) {
        emptyList()
    }
}

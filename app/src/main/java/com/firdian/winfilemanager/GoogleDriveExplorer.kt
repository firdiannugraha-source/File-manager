package com.firdian.winfilemanager

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

const val GDRIVE_SCOPE_URL = "https://www.googleapis.com/auth/drive"
private const val GDRIVE_OAUTH_SCOPE = "oauth2:$GDRIVE_SCOPE_URL"
private const val GDRIVE_FOLDER_MIME = "application/vnd.google-apps.folder"

data class GDriveItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val size: Long,
    val modifiedTime: String
) {
    val isFolder: Boolean get() = mimeType == GDRIVE_FOLDER_MIME
    val isGoogleDocType: Boolean get() = mimeType.startsWith("application/vnd.google-apps.") && !isFolder
}

data class GDriveQuota(
    val usage: Long,
    val limit: Long
)

fun buildGoogleDriveSignInIntent(context: Context): Intent {
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .requestScopes(Scope(GDRIVE_SCOPE_URL))
        .build()
    return GoogleSignIn.getClient(context, gso).signInIntent
}

fun signOutGoogleDrive(context: Context, onDone: () -> Unit) {
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .build()
    GoogleSignIn.getClient(context, gso).signOut().addOnCompleteListener { onDone() }
}

sealed class GDriveTokenResult {
    data class Success(val token: String) : GDriveTokenResult()
    data class NeedsConsent(val intent: Intent) : GDriveTokenResult()
    data class Error(val message: String) : GDriveTokenResult()
}

suspend fun getGoogleDriveToken(context: Context, account: Account): GDriveTokenResult =
    withContext(Dispatchers.IO) {
        try {
            val token = GoogleAuthUtil.getToken(context, account, GDRIVE_OAUTH_SCOPE)
            GDriveTokenResult.Success(token)
        } catch (e: UserRecoverableAuthException) {
            val recover = e.intent
            if (recover != null) GDriveTokenResult.NeedsConsent(recover)
            else GDriveTokenResult.Error(e.message ?: "Izin Google Drive diperlukan")
        } catch (e: Exception) {
            GDriveTokenResult.Error(
                e.message ?: "Gagal mengambil token Google Drive. Pastikan SHA-1 & OAuth Client Android sudah terdaftar."
            )
        }
    }

private fun readStreamText(conn: HttpURLConnection): String {
    val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
    return if (stream != null) BufferedReader(InputStreamReader(stream)).use { it.readText() } else ""
}

suspend fun gdriveGetStorageQuota(token: String): GDriveQuota? =
    withContext(Dispatchers.IO) {
        try {
            val url = URL("https://www.googleapis.com/drive/v3/about?fields=storageQuota")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 10000
                readTimeout = 10000
            }
            val code = conn.responseCode
            val body = readStreamText(conn)
            conn.disconnect()
            if (code !in 200..299) return@withContext null
            val q = JSONObject(body).optJSONObject("storageQuota") ?: return@withContext null
            val usage = q.optString("usage", "0").toLongOrNull() ?: 0L
            val limit = q.optString("limit", "0").toLongOrNull() ?: 0L
            if (limit > 0L) GDriveQuota(usage, limit) else null
        } catch (_: Exception) {
            null
        }
    }

suspend fun gdriveListFiles(token: String, folderId: String): Result<List<GDriveItem>> =
    withContext(Dispatchers.IO) {
        runCatching {
            val safeId = folderId.replace("'", "\\'")
            val q = URLEncoder.encode("'$safeId' in parents and trashed = false", "UTF-8")
            val fields = URLEncoder.encode("files(id,name,mimeType,size,modifiedTime)", "UTF-8")
            val orderBy = URLEncoder.encode("folder,name_natural", "UTF-8")
            val url = URL("https://www.googleapis.com/drive/v3/files?q=$q&fields=$fields&orderBy=$orderBy&pageSize=200&supportsAllDrives=true&includeItemsFromAllDrives=true")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 20000
            }
            val code = conn.responseCode
            val body = readStreamText(conn)
            conn.disconnect()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: $body")
            }
            val json = JSONObject(body)
            val arr = json.optJSONArray("files") ?: return@runCatching emptyList()
            val out = mutableListOf<GDriveItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(
                    GDriveItem(
                        id = obj.getString("id"),
                        name = obj.optString("name", "(tanpa nama)"),
                        mimeType = obj.optString("mimeType", "application/octet-stream"),
                        size = obj.optString("size", "0").toLongOrNull() ?: 0L,
                        modifiedTime = obj.optString("modifiedTime", "")
                    )
                )
            }
            out.sortedWith(compareByDescending<GDriveItem> { it.isFolder }.thenBy { it.name.lowercase() })
        }
    }

suspend fun gdriveDownloadFile(token: String, item: GDriveItem, destDir: File): Result<File> =
    withContext(Dispatchers.IO) {
        runCatching {
            destDir.mkdirs()
            val (downloadUrl, outName) = when (item.mimeType) {
                "application/vnd.google-apps.document" ->
                    "https://www.googleapis.com/drive/v3/files/${item.id}/export?mimeType=application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "${item.name}.docx"
                "application/vnd.google-apps.spreadsheet" ->
                    "https://www.googleapis.com/drive/v3/files/${item.id}/export?mimeType=application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "${item.name}.xlsx"
                "application/vnd.google-apps.presentation" ->
                    "https://www.googleapis.com/drive/v3/files/${item.id}/export?mimeType=application/vnd.openxmlformats-officedocument.presentationml.presentation" to "${item.name}.pptx"
                else ->
                    "https://www.googleapis.com/drive/v3/files/${item.id}?alt=media&supportsAllDrives=true" to item.name
            }
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 60000
            }
            if (conn.responseCode !in 200..299) {
                val err = readStreamText(conn)
                val code = conn.responseCode
                conn.disconnect()
                throw IllegalStateException("HTTP $code: $err")
            }
            val safe = sanitizeDroppedName(outName)
            val dot = safe.lastIndexOf('.')
            val target = uniqueFile(
                destDir,
                if (dot > 0) safe.substring(0, dot) else safe,
                if (dot > 0) safe.substring(dot) else ""
            )
            conn.inputStream.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            conn.disconnect()
            target
        }
    }

suspend fun gdriveCreateFolder(token: String, name: String, parentId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files?supportsAllDrives=true")
            val payload = JSONObject().apply {
                put("name", name)
                put("mimeType", GDRIVE_FOLDER_MIME)
                put("parents", JSONArray().put(parentId))
            }.toString()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 15000
                readTimeout = 20000
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readStreamText(conn)
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: $body")
        }
    }

suspend fun gdriveRenameItem(token: String, fileId: String, newName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?supportsAllDrives=true")
            val payload = JSONObject().put("name", newName).toString()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 15000
                readTimeout = 20000
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readStreamText(conn)
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: $body")
        }
    }

suspend fun gdriveTrashItem(token: String, fileId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?supportsAllDrives=true")
            val payload = JSONObject().put("trashed", true).toString()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 15000
                readTimeout = 20000
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readStreamText(conn)
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: $body")
        }
    }

suspend fun gdriveUploadFile(token: String, localFile: File, parentId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            val boundary = "===FinManagerBoundary${System.currentTimeMillis()}==="
            val mime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(localFile.extension.lowercase())
                ?: "application/octet-stream"
            val metadataJson = JSONObject().apply {
                put("name", localFile.name)
                put("parents", JSONArray().put(parentId))
            }.toString()

            val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&supportsAllDrives=true")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                connectTimeout = 15000
                readTimeout = 120000
            }
            DataOutputStream(conn.outputStream).use { out ->
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                out.write(metadataJson.toByteArray(Charsets.UTF_8))
                out.writeBytes("\r\n--$boundary\r\n")
                out.writeBytes("Content-Type: $mime\r\n\r\n")
                localFile.inputStream().use { it.copyTo(out) }
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = conn.responseCode
            val body = readStreamText(conn)
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: $body")
        }
    }

private fun formatGDriveDate(iso: String): String {
    if (iso.isBlank()) return ""
    return try {
        val inFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val d = inFmt.parse(iso.substringBefore('.').substringBefore('Z')) ?: return iso.take(10)
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(d)
    } catch (_: Exception) {
        iso.take(10)
    }
}

private fun formatQuotaGb(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 10) String.format(Locale.US, "%.0f GB", gb)
    else if (gb >= 1) String.format(Locale.US, "%.1f GB", gb)
    else formatSize(bytes)
}

private data class GDriveVisualStyle(
    val icon: ImageVector,
    val tint: Color,
    val badgeBg: Color?,
    val badgeText: String?
)

private fun gdriveVisualFor(item: GDriveItem): GDriveVisualStyle {
    if (item.isFolder) {
        return GDriveVisualStyle(Icons.Rounded.Folder, Color(0xFFF6D258), null, null)
    }
    val ext = item.name.substringAfterLast('.', "").lowercase()
    return when {
        item.mimeType == "application/vnd.google-apps.spreadsheet" || ext in listOf("xlsx", "xls", "csv") ->
            GDriveVisualStyle(Icons.Rounded.TableChart, Color.White, Color(0xFF0F9D58), null)
        item.mimeType == "application/vnd.google-apps.document" || ext in listOf("doc", "docx") ->
            GDriveVisualStyle(Icons.Rounded.Description, Color.White, Color(0xFF4285F4), null)
        item.mimeType == "application/vnd.google-apps.presentation" || ext in listOf("ppt", "pptx") ->
            GDriveVisualStyle(Icons.Rounded.Slideshow, Color.White, Color(0xFFF4B400), null)
        item.mimeType == "application/pdf" || ext == "pdf" ->
            GDriveVisualStyle(Icons.Rounded.PictureAsPdf, Color.White, Color(0xFFD93025), null)
        item.mimeType.startsWith("image/") || ext in listOf("jpg", "jpeg", "png", "webp", "gif") ->
            GDriveVisualStyle(Icons.Rounded.Image, Color.White, Color(0xFF00ACC1), null)
        item.mimeType.startsWith("video/") || ext in listOf("mp4", "mkv", "avi", "mov") ->
            GDriveVisualStyle(Icons.Rounded.VideoFile, Color.White, Color(0xFF8E24AA), null)
        item.mimeType.startsWith("audio/") || ext in listOf("mp3", "wav", "m4a", "flac") ->
            GDriveVisualStyle(Icons.Rounded.AudioFile, Color.White, Color(0xFFEF6C00), null)
        ext in listOf("zip", "rar", "7z", "tar", "gz") ->
            GDriveVisualStyle(Icons.Rounded.FolderZip, Color.White, Color(0xFF6D4C41), null)
        ext == "apk" ->
            GDriveVisualStyle(Icons.Rounded.Android, Color.White, Color(0xFF3DDC84), null)
        else ->
            GDriveVisualStyle(Icons.Rounded.InsertDriveFile, Color.White, Color(0xFF5F6368), null)
    }
}

@Composable
private fun GDriveFileIcon(item: GDriveItem, sizeDp: Int = 40) {
    val style = remember(item.id, item.mimeType, item.name) { gdriveVisualFor(item) }
    if (item.isFolder) {
        Icon(
            imageVector = style.icon,
            contentDescription = null,
            tint = style.tint,
            modifier = Modifier.size((sizeDp + 6).dp)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(style.badgeBg ?: Color(0xFF5F6368)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = style.icon,
                contentDescription = null,
                tint = style.tint,
                modifier = Modifier.size((sizeDp * 0.56f).dp)
            )
        }
    }
}

@Composable
fun GoogleDriveBrowserDialog(
    account: GoogleSignInAccount?,
    localTargetDir: File,
    selectedLocalFile: File?,
    authSignalTick: Int,
    onRequestSignIn: () -> Unit,
    onRequestConsent: (Intent) -> Unit,
    onSignedOut: () -> Unit,
    onDownloaded: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current

    var folderStack by remember { mutableStateOf(listOf("My Drive" to "root")) }
    var items by remember { mutableStateOf<List<GDriveItem>>(emptyList()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var quota by remember { mutableStateOf<GDriveQuota?>(null) }
    var isGridView by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableStateOf(0) }
    var accessToken by remember { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GDriveItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val currentFolder = folderStack.last()
    val selectedItems = items.filter { it.id in selectedIds }

    LaunchedEffect(account, currentFolder.second, reloadTick, authSignalTick) {
        val acc = account?.account
        if (acc == null) {
            accessToken = null
            items = emptyList()
            selectedIds = emptySet()
            quota = null
            errorText = null
            return@LaunchedEffect
        }
        isLoading = true
        errorText = null
        selectedIds = emptySet()
        val tokResult = getGoogleDriveToken(context, acc)
        when (tokResult) {
            is GDriveTokenResult.NeedsConsent -> {
                isLoading = false
                onRequestConsent(tokResult.intent)
            }
            is GDriveTokenResult.Error -> {
                isLoading = false
                errorText = tokResult.message
            }
            is GDriveTokenResult.Success -> {
                accessToken = tokResult.token
                if (quota == null) {
                    quota = gdriveGetStorageQuota(tokResult.token)
                }
                val listRes = gdriveListFiles(tokResult.token, currentFolder.second)
                isLoading = false
                listRes.onSuccess { items = it }
                    .onFailure { errorText = it.message ?: "Gagal memuat daftar file" }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top App Bar (bersih seperti Cx File Explorer)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            when {
                                selectedIds.isNotEmpty() -> selectedIds = emptySet()
                                folderStack.size > 1 -> folderStack = folderStack.dropLast(1)
                                else -> onDismiss()
                            }
                        }) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali")
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (selectedIds.isNotEmpty()) "${selectedIds.size} dipilih" else "Google Drive",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (account?.email != null && selectedIds.isEmpty()) {
                                Text(
                                    account.email ?: "",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (account != null) {
                            IconButton(onClick = { isGridView = !isGridView }) {
                                Icon(
                                    if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                    contentDescription = "Ubah tampilan"
                                )
                            }
                            Box {
                                IconButton(onClick = { showOverflowMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Menu lainnya")
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(s.gdRefresh) },
                                        leadingIcon = { Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(19.dp)) },
                                        onClick = { showOverflowMenu = false; reloadTick++ }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(s.gdNewFolder) },
                                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(19.dp)) },
                                        onClick = {
                                            showOverflowMenu = false
                                            newFolderName = ""
                                            showNewFolderDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (selectedLocalFile != null) "Upload '${selectedLocalFile.name}'" else "Upload File Terpilih",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(19.dp)) },
                                        onClick = {
                                            showOverflowMenu = false
                                            val tok = accessToken
                                            if (tok == null) {
                                                Toast.makeText(context, "Token belum siap", Toast.LENGTH_SHORT).show()
                                            } else if (selectedLocalFile == null) {
                                                Toast.makeText(context, "Pilih 1 file di FinManager dulu sebelum Upload", Toast.LENGTH_SHORT).show()
                                            } else {
                                                scope.launch {
                                                    statusText = "Mengunggah ${selectedLocalFile.name}..."
                                                    val res = gdriveUploadFile(tok, selectedLocalFile, currentFolder.second)
                                                    statusText = null
                                                    res.onSuccess {
                                                        Toast.makeText(context, "${selectedLocalFile.name} berhasil diunggah", Toast.LENGTH_SHORT).show()
                                                        reloadTick++
                                                    }.onFailure {
                                                        errorText = it.message ?: "Gagal mengunggah file"
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    if (items.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text(if (selectedIds.size == items.size) "Batal Pilih Semua" else "Pilih Semua") },
                                            leadingIcon = { Icon(Icons.Rounded.SelectAll, null, modifier = Modifier.size(19.dp)) },
                                            onClick = {
                                                showOverflowMenu = false
                                                selectedIds = if (selectedIds.size == items.size) emptySet() else items.map { it.id }.toSet()
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(s.gdSignOut, color = Color(0xFFE53935)) },
                                        leadingIcon = { Icon(Icons.Rounded.Logout, null, tint = Color(0xFFE53935), modifier = Modifier.size(19.dp)) },
                                        onClick = {
                                            showOverflowMenu = false
                                            signOutGoogleDrive(context) {
                                                accessToken = null
                                                items = emptyList()
                                                selectedIds = emptySet()
                                                quota = null
                                                folderStack = listOf("My Drive" to "root")
                                                onSignedOut()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (account == null) {
                    // Halaman Login
                    Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CloudQueue,
                                contentDescription = null,
                                tint = Color(0xFF1A73E8),
                                modifier = Modifier.size(64.dp)
                            )
                            Text(s.gdConnectTitle, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Login dengan akun Google untuk melihat folder, mengunduh, mengunggah, mengganti nama, dan menghapus file langsung di dalam FinManager.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            )
                            Button(
                                onClick = onRequestSignIn,
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(s.gdSignIn)
                            }
                        }
                    }
                } else {
                    // Breadcrumb + Info Kapasitas (mis. 22 GB / 429 GB)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Home,
                                    contentDescription = "Tutup",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { onDismiss() }
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    folderStack.forEachIndexed { idx, pair ->
                                        Icon(
                                            Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (idx == 0) "Drive" else pair.first,
                                            fontSize = 12.sp,
                                            fontWeight = if (idx == folderStack.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (idx == folderStack.lastIndex) Color(0xFF1A73E8) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            modifier = Modifier
                                                .clickable {
                                                    if (idx < folderStack.lastIndex) {
                                                        folderStack = folderStack.take(idx + 1)
                                                    }
                                                }
                                                .padding(horizontal = 2.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (quota != null) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "${formatQuotaGb(quota!!.usage)} / ${formatQuotaGb(quota!!.limit)}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                        maxLines = 1
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        }
                    }

                    if (statusText != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1A73E8).copy(alpha = 0.08f))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF1A73E8))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(statusText!!, fontSize = 12.sp)
                        }
                    }

                    if (errorText != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                errorText!!,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Daftar File & Folder
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (isLoading) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color(0xFF1A73E8))
                            }
                        } else if (items.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.FolderOpen, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), modifier = Modifier.size(48.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(s.gdEmptyFolder, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                                }
                            }
                        } else if (isGridView) {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 104.dp),
                                contentPadding = PaddingValues(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                gridItems(items, key = { it.id }) { item ->
                                    val checked = item.id in selectedIds
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (checked) Color(0xFF1A73E8).copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable {
                                                if (selectedIds.isNotEmpty()) {
                                                    selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                                } else if (item.isFolder) {
                                                    folderStack = folderStack + (item.name to item.id)
                                                } else {
                                                    selectedIds = setOf(item.id)
                                                }
                                            }
                                            .padding(8.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.TopEnd) {
                                            Box(modifier = Modifier.padding(top = 4.dp, end = 4.dp)) {
                                                GDriveFileIcon(item, sizeDp = 46)
                                            }
                                            if (checked) {
                                                Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF1A73E8), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            item.name,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(items, key = { it.id }) { item ->
                                    val checked = item.id in selectedIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (checked) Color(0xFF1A73E8).copy(alpha = 0.09f) else Color.Transparent)
                                            .clickable {
                                                if (selectedIds.isNotEmpty()) {
                                                    selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                                } else if (item.isFolder) {
                                                    folderStack = folderStack + (item.name to item.id)
                                                } else {
                                                    val tok = accessToken ?: return@clickable
                                                    scope.launch {
                                                        statusText = "Mengunduh ${item.name}..."
                                                        val res = gdriveDownloadFile(tok, item, localTargetDir)
                                                        statusText = null
                                                        res.onSuccess { file ->
                                                            Toast.makeText(context, "Disimpan ke ${localTargetDir.name}/${file.name}", Toast.LENGTH_SHORT).show()
                                                            onDownloaded()
                                                        }.onFailure {
                                                            errorText = it.message ?: "Gagal mengunduh file"
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GDriveFileIcon(item, sizeDp = 40)
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                item.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subtitle = if (item.isFolder) {
                                                val d = formatGDriveDate(item.modifiedTime)
                                                if (d.isNotEmpty()) "Folder • $d" else "Folder"
                                            } else {
                                                val sz = if (item.isGoogleDocType || item.size == 0L) "Google Docs" else formatSize(item.size)
                                                val d = formatGDriveDate(item.modifiedTime)
                                                if (d.isNotEmpty()) "$sz • $d" else sz
                                            }
                                            Text(
                                                subtitle,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                                                maxLines = 1
                                            )
                                        }
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { isChecked ->
                                                selectedIds = if (isChecked) selectedIds + item.id else selectedIds - item.id
                                            }
                                        )
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 68.dp),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Action Bar muncul saat ada item dicentang
                    if (selectedIds.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 6.dp,
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val downloadable = selectedItems.filter { !it.isFolder }
                                if (downloadable.isNotEmpty()) {
                                    TextButton(onClick = {
                                        val tok = accessToken ?: return@TextButton
                                        selectedIds = emptySet()
                                        scope.launch {
                                            statusText = "Mengunduh ${downloadable.size} file..."
                                            var okCount = 0
                                            for (f in downloadable) {
                                                val res = gdriveDownloadFile(tok, f, localTargetDir)
                                                if (res.isSuccess) okCount++
                                            }
                                            statusText = null
                                            if (okCount > 0) {
                                                Toast.makeText(context, "$okCount file disimpan ke ${localTargetDir.name}", Toast.LENGTH_SHORT).show()
                                                onDownloaded()
                                            } else {
                                                errorText = "Gagal mengunduh file"
                                            }
                                        }
                                    }) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(20.dp))
                                            Text(s.gdDownload, fontSize = 11.sp)
                                        }
                                    }
                                }
                                if (selectedItems.size == 1) {
                                    TextButton(onClick = {
                                        val target = selectedItems.first()
                                        renameTarget = target
                                        renameText = target.name
                                    }) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(20.dp))
                                            Text(s.gdRename, fontSize = 11.sp)
                                        }
                                    }
                                }
                                TextButton(onClick = { showDeleteConfirm = true }) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Rounded.Delete, null, tint = Color(0xFFE53935), modifier = Modifier.size(20.dp))
                                        Text(s.gdDelete, fontSize = 11.sp, color = Color(0xFFE53935))
                                    }
                                }
                                TextButton(onClick = { selectedIds = emptySet() }) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Rounded.Close, null, modifier = Modifier.size(20.dp))
                                        Text(s.gdCancel, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(s.gdNewFolder) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text(s.gdFolderName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val tok = accessToken ?: return@TextButton
                    val name = newFolderName.trim()
                    if (name.isEmpty()) return@TextButton
                    showNewFolderDialog = false
                    scope.launch {
                        statusText = "Membuat folder..."
                        val res = gdriveCreateFolder(tok, name, currentFolder.second)
                        statusText = null
                        res.onSuccess { reloadTick++ }
                            .onFailure { errorText = it.message ?: "Gagal membuat folder" }
                    }
                }) { Text(s.gdCreate) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text(s.gdCancel) }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(s.gdRename) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val tok = accessToken ?: return@TextButton
                    val name = renameText.trim()
                    if (name.isEmpty()) return@TextButton
                    renameTarget = null
                    selectedIds = emptySet()
                    scope.launch {
                        statusText = "Mengganti nama..."
                        val res = gdriveRenameItem(tok, target.id, name)
                        statusText = null
                        res.onSuccess { reloadTick++ }
                            .onFailure { errorText = it.message ?: "Gagal mengganti nama" }
                    }
                }) { Text(s.gdSave) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(s.gdCancel) }
            }
        )
    }

    if (showDeleteConfirm && selectedItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(s.gdDeleteConfirmTitle) },
            text = {
                Text(
                    if (selectedItems.size == 1) "Pindahkan '${selectedItems.first().name}' ke Sampah Google Drive?"
                    else "Pindahkan ${selectedItems.size} item ke Sampah Google Drive?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val tok = accessToken ?: return@TextButton
                    val toDelete = selectedItems.toList()
                    showDeleteConfirm = false
                    selectedIds = emptySet()
                    scope.launch {
                        statusText = "Menghapus ${toDelete.size} item..."
                        var failMsg: String? = null
                        for (t in toDelete) {
                            val res = gdriveTrashItem(tok, t.id)
                            res.onFailure { failMsg = it.message }
                        }
                        statusText = null
                        if (failMsg != null) errorText = failMsg
                        reloadTick++
                    }
                }) { Text(s.gdDelete, color = Color(0xFFE53935)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(s.gdCancel) }
            }
        )
    }
}

package com.firdian.winfilemanager

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

suspend fun gdriveListFiles(token: String, folderId: String): Result<List<GDriveItem>> =
    withContext(Dispatchers.IO) {
        runCatching {
            val safeId = folderId.replace("'", "\\'")
            val q = URLEncoder.encode("'$safeId' in parents and trashed = false", "UTF-8")
            val fields = URLEncoder.encode("files(id,name,mimeType,size,modifiedTime)", "UTF-8")
            val orderBy = URLEncoder.encode("folder,name_natural", "UTF-8")
            val url = URL("https://www.googleapis.com/drive/v3/files?q=$q&fields=$fields&orderBy=$orderBy&pageSize=100&supportsAllDrives=true&includeItemsFromAllDrives=true")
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
                put("parents", org.json.JSONArray().put(parentId))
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
                put("parents", org.json.JSONArray().put(parentId))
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
    if (iso.isBlank()) return "-"
    return try {
        val inFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val d = inFmt.parse(iso.substringBefore('.').substringBefore('Z')) ?: return iso
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(d)
    } catch (_: Exception) {
        iso.take(10)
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

    var folderStack by remember { mutableStateOf(listOf("My Drive" to "root")) }
    var items by remember { mutableStateOf<List<GDriveItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableStateOf(0) }
    var accessToken by remember { mutableStateOf<String?>(null) }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GDriveItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<GDriveItem?>(null) }

    val currentFolder = folderStack.last()

    LaunchedEffect(account, currentFolder.second, reloadTick, authSignalTick) {
        val acc = account?.account
        if (acc == null) {
            accessToken = null
            items = emptyList()
            errorText = null
            return@LaunchedEffect
        }
        isLoading = true
        errorText = null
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
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Cloud, contentDescription = null, tint = Color(0xFF1A73E8), modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Drive", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            account?.email ?: "Belum login",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (account != null) {
                        IconButton(onClick = { reloadTick++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                        TextButton(onClick = {
                            signOutGoogleDrive(context) {
                                accessToken = null
                                items = emptyList()
                                folderStack = listOf("My Drive" to "root")
                                onSignedOut()
                            }
                        }) { Text("Keluar", fontSize = 12.sp) }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                    }
                }
                HorizontalDivider()

                if (account == null) {
                    // Login view
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = Color(0xFF1A73E8), modifier = Modifier.size(56.dp))
                            Text("Hubungkan Google Drive", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Login dengan akun Google untuk melihat folder, mengunduh, mengunggah, mengganti nama, dan menghapus file langsung dari FinManager.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            )
                            Button(onClick = onRequestSignIn) {
                                Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Login dengan Google")
                            }
                        }
                    }
                } else {
                    // Toolbar: Back / Breadcrumb / New Folder / Upload
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (folderStack.size > 1) {
                            IconButton(onClick = { folderStack = folderStack.dropLast(1) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            folderStack.joinToString(" / ") { it.first },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = {
                                newFolderName = ""
                                showNewFolderDialog = true
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Folder Baru", modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        FilledTonalButton(
                            onClick = {
                                val tok = accessToken
                                if (tok == null) {
                                    Toast.makeText(context, "Token belum siap", Toast.LENGTH_SHORT).show()
                                    return@FilledTonalButton
                                }
                                if (selectedLocalFile == null) {
                                    Toast.makeText(context, "Pilih 1 file di FinManager dulu sebelum klik Upload", Toast.LENGTH_SHORT).show()
                                    return@FilledTonalButton
                                }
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
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Upload", fontSize = 12.sp)
                        }
                    }

                    if (statusText != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(statusText!!, fontSize = 12.sp)
                        }
                    }

                    if (errorText != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                errorText!!,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    HorizontalDivider()

                    if (isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (items.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Folder ini kosong", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(items, key = { it.id }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (item.isFolder) {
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
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (item.isFolder) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (item.isFolder) Color(0xFFFFCA28) else Color(0xFF1A73E8),
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            if (item.isFolder) "Folder • ${formatGDriveDate(item.modifiedTime)}"
                                            else "${if (item.isGoogleDocType) "Google Docs" else formatSize(item.size)} • ${formatGDriveDate(item.modifiedTime)}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                    if (!item.isFolder) {
                                        IconButton(
                                            onClick = {
                                                val tok = accessToken ?: return@IconButton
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
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Unduh", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            renameTarget = item
                                            renameText = item.name
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Rename", modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { deleteTarget = item },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = Color(0xFFE53935), modifier = Modifier.size(17.dp))
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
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
            title = { Text("Folder Baru di Google Drive") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Nama folder") },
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
                }) { Text("Buat") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Batal") }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ganti Nama") },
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
                    scope.launch {
                        statusText = "Mengganti nama..."
                        val res = gdriveRenameItem(tok, target.id, name)
                        statusText = null
                        res.onSuccess { reloadTick++ }
                            .onFailure { errorText = it.message ?: "Gagal mengganti nama" }
                    }
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Batal") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus ke Sampah Drive?") },
            text = { Text("Pindahkan '${target.name}' ke Sampah Google Drive?") },
            confirmButton = {
                TextButton(onClick = {
                    val tok = accessToken ?: return@TextButton
                    deleteTarget = null
                    scope.launch {
                        statusText = "Menghapus..."
                        val res = gdriveTrashItem(tok, target.id)
                        statusText = null
                        res.onSuccess { reloadTick++ }
                            .onFailure { errorText = it.message ?: "Gagal menghapus" }
                    }
                }) { Text("Hapus", color = Color(0xFFE53935)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Batal") }
            }
        )
    }
}

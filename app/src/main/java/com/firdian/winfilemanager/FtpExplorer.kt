package com.firdian.winfilemanager

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val FTP_PREFS_NAME = "win_file_manager_ftp"
private const val KEY_FTP_SERVERS = "ftp_servers_json"
private const val KEYSTORE_ALIAS_FTP = "finmanager_ftp_creds_key"

data class FtpServerConfig(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 21,
    val username: String = "anonymous",
    val password: String = "",
    val initialPath: String = "/",
    val useFtps: Boolean = false,
    val passiveMode: Boolean = true
)

data class FtpRemoteItem(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedMs: Long
)

private fun getOrCreateFtpKey(): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getKey(KEYSTORE_ALIAS_FTP, null) as? SecretKey)?.let { return it }
    val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    kg.init(
        KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS_FTP,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
    )
    return kg.generateKey()
}

private fun encryptFtpPassword(plain: String): Pair<String, String> {
    if (plain.isEmpty()) return "" to ""
    return try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, getOrCreateFtpKey())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(c.iv, Base64.NO_WRAP) to Base64.encodeToString(ct, Base64.NO_WRAP)
    } catch (_: Exception) {
        "" to ""
    }
}

private fun decryptFtpPassword(ivB64: String, ctB64: String): String {
    if (ivB64.isEmpty() || ctB64.isEmpty()) return ""
    return try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, getOrCreateFtpKey(), GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(ctB64, Base64.NO_WRAP)), Charsets.UTF_8)
    } catch (_: Exception) {
        ""
    }
}

fun loadFtpServers(context: Context): List<FtpServerConfig> {
    val raw = context.getSharedPreferences(FTP_PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_FTP_SERVERS, "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            FtpServerConfig(
                id = o.getString("id"),
                name = o.optString("name", o.optString("host")),
                host = o.getString("host"),
                port = o.optInt("port", 21),
                username = o.optString("username", "anonymous"),
                password = decryptFtpPassword(o.optString("pwIv", ""), o.optString("pwCt", "")),
                initialPath = o.optString("initialPath", "/").ifBlank { "/" },
                useFtps = o.optBoolean("useFtps", false),
                passiveMode = o.optBoolean("passiveMode", true)
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveFtpServers(context: Context, servers: List<FtpServerConfig>) {
    val arr = JSONArray()
    servers.forEach { s ->
        val (iv, ct) = encryptFtpPassword(s.password)
        arr.put(JSONObject().apply {
            put("id", s.id)
            put("name", s.name)
            put("host", s.host)
            put("port", s.port)
            put("username", s.username)
            put("pwIv", iv)
            put("pwCt", ct)
            put("initialPath", s.initialPath)
            put("useFtps", s.useFtps)
            put("passiveMode", s.passiveMode)
        })
    }
    context.getSharedPreferences(FTP_PREFS_NAME, Context.MODE_PRIVATE)
        .edit().putString(KEY_FTP_SERVERS, arr.toString()).apply()
}

private fun <T> withFtpClient(cfg: FtpServerConfig, block: (FTPClient) -> T): Result<T> {
    val client: FTPClient = if (cfg.useFtps) FTPSClient(false) else FTPClient()
    return try {
        client.connectTimeout = 10_000
        client.defaultTimeout = 15_000
        client.controlEncoding = "UTF-8"
        client.connect(cfg.host.trim(), cfg.port)
        val reply = client.replyCode
        if (!FTPReply.isPositiveCompletion(reply)) {
            return Result.failure(IllegalStateException("Server menolak koneksi (kode $reply)"))
        }
        val user = cfg.username.ifBlank { "anonymous" }
        val pass = if (user == "anonymous" && cfg.password.isEmpty()) "finmanager@local" else cfg.password
        if (!client.login(user, pass)) {
            return Result.failure(IllegalStateException("Login FTP gagal: periksa username/password"))
        }
        if (cfg.useFtps && client is FTPSClient) {
            client.execPBSZ(0)
            client.execPROT("P")
        }
        client.setFileType(FTP.BINARY_FILE_TYPE)
        if (cfg.passiveMode) client.enterLocalPassiveMode() else client.enterLocalActiveMode()
        Result.success(block(client))
    } catch (e: Exception) {
        Result.failure(e)
    } finally {
        try { if (client.isConnected) { client.logout(); client.disconnect() } } catch (_: Exception) {}
    }
}

suspend fun ftpTestConnection(cfg: FtpServerConfig): Result<String> = withContext(Dispatchers.IO) {
    withFtpClient(cfg) { c ->
        val pwd = c.printWorkingDirectory() ?: "/"
        "Terhubung ke ${cfg.host}:${cfg.port} ($pwd)"
    }
}

private fun joinFtpPath(dir: String, name: String): String {
    val cleanDir = if (dir == "/") "" else dir.trimEnd('/')
    return "$cleanDir/$name"
}

suspend fun ftpListDirectory(cfg: FtpServerConfig, remotePath: String): Result<List<FtpRemoteItem>> = withContext(Dispatchers.IO) {
    withFtpClient(cfg) { c ->
        val target = remotePath.ifBlank { "/" }
        val files: Array<FTPFile> = c.listFiles(target) ?: emptyArray()
        files
            .filter { it.name != "." && it.name != ".." && it.name.isNotBlank() }
            .map { f ->
                FtpRemoteItem(
                    name = f.name,
                    fullPath = joinFtpPath(target, f.name),
                    isDirectory = f.isDirectory,
                    size = f.size.coerceAtLeast(0L),
                    modifiedMs = f.timestamp?.timeInMillis ?: 0L
                )
            }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }
}

suspend fun ftpDownloadFile(cfg: FtpServerConfig, item: FtpRemoteItem, destDir: File): Result<File> = withContext(Dispatchers.IO) {
    withFtpClient(cfg) { c ->
        if (!destDir.exists()) destDir.mkdirs()
        val safe = sanitizeDroppedName(item.name)
        val dot = safe.lastIndexOf('.')
        val dest = uniqueFile(destDir, if (dot > 0) safe.substring(0, dot) else safe, if (dot > 0) safe.substring(dot) else "")
        val ok = FileOutputStream(dest).use { fos -> c.retrieveFile(item.fullPath, fos) }
        if (!ok) {
            dest.delete()
            throw IllegalStateException("Gagal mengunduh ${item.name} (${c.replyString?.trim() ?: ""})")
        }
        dest
    }
}

suspend fun ftpUploadFile(cfg: FtpServerConfig, localFile: File, remoteDir: String): Result<Unit> = withContext(Dispatchers.IO) {
    withFtpClient(cfg) { c ->
        val remoteTarget = joinFtpPath(remoteDir, localFile.name)
        val ok = FileInputStream(localFile).use { fis -> c.storeFile(remoteTarget, fis) }
        if (!ok) {
            throw IllegalStateException("Gagal mengunggah ${localFile.name} (${c.replyString?.trim() ?: ""})")
        }
    }
}

suspend fun ftpCreateFolder(cfg: FtpServerConfig, remoteDir: String, folderName: String): Result<Unit> = withContext(Dispatchers.IO) {
    withFtpClient(cfg) { c ->
        val target = joinFtpPath(remoteDir, folderName)
        if (!c.makeDirectory(target)) {
            throw IllegalStateException("Gagal membuat folder \"$folderName\"")
        }
    }
}

suspend fun ftpRenameItem(cfg: FtpServerConfig, item: FtpRemoteItem, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
    withFtpClient(cfg) { c ->
        val parent = item.fullPath.substringBeforeLast('/', "").ifEmpty { "/" }
        val newPath = joinFtpPath(parent, newName)
        if (!c.rename(item.fullPath, newPath)) {
            throw IllegalStateException("Gagal mengganti nama ke \"$newName\"")
        }
    }
}

suspend fun ftpDeleteItem(cfg: FtpServerConfig, item: FtpRemoteItem): Result<Unit> = withContext(Dispatchers.IO) {
    withFtpClient(cfg) { c ->
        val ok = if (item.isDirectory) c.removeDirectory(item.fullPath) else c.deleteFile(item.fullPath)
        if (!ok) {
            throw IllegalStateException("Gagal menghapus \"${item.name}\" (folder harus kosong)")
        }
    }
}

@Composable
fun FtpServerConfigDialog(
    editing: FtpServerConfig?,
    onDismiss: () -> Unit,
    onSave: (FtpServerConfig) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(editing) { mutableStateOf(editing?.name ?: "") }
    var host by remember(editing) { mutableStateOf(editing?.host ?: "") }
    var portText by remember(editing) { mutableStateOf((editing?.port ?: 21).toString()) }
    var username by remember(editing) { mutableStateOf(editing?.username ?: "anonymous") }
    var password by remember(editing) { mutableStateOf(editing?.password ?: "") }
    var showPassword by remember { mutableStateOf(false) }
    var initialPath by remember(editing) { mutableStateOf(editing?.initialPath ?: "/") }
    var useFtps by remember(editing) { mutableStateOf(editing?.useFtps ?: false) }
    var passiveMode by remember(editing) { mutableStateOf(editing?.passiveMode ?: true) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember { mutableStateOf(false) }

    fun buildConfig(): FtpServerConfig = FtpServerConfig(
        id = editing?.id ?: System.currentTimeMillis().toString(),
        name = name.trim().ifBlank { host.trim() },
        host = host.trim().removePrefix("ftp://").removePrefix("ftps://").substringBefore('/'),
        port = portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: 21,
        username = username.trim().ifBlank { "anonymous" },
        password = password,
        initialPath = initialPath.trim().ifBlank { "/" }.let { if (it.startsWith("/")) it else "/$it" },
        useFtps = useFtps,
        passiveMode = passiveMode
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Tambah Server FTP / FTPS" else "Edit Server FTP / FTPS", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Server") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = host, onValueChange = { host = it; testResult = null }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = portText, onValueChange = { portText = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(86.dp))
                }
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (kosong = anonymous)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { showPassword = !showPassword }) { Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Tampilkan") } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = initialPath, onValueChange = { initialPath = it }, label = { Text("Folder awal (mis. /)") }, singleLine = true, textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = useFtps, onClick = { useFtps = !useFtps }, label = { Text("FTPS (TLS)", fontSize = 11.sp) })
                    FilterChip(selected = passiveMode, onClick = { passiveMode = !passiveMode }, label = { Text("Passive Mode", fontSize = 11.sp) })
                }
                OutlinedButton(
                    enabled = host.isNotBlank() && !testing,
                    onClick = {
                        testing = true
                        testResult = null
                        val cfg = buildConfig()
                        scope.launch {
                            val r = ftpTestConnection(cfg)
                            testResult = if (r.isSuccess) true to (r.getOrNull() ?: "OK")
                            else false to (r.exceptionOrNull()?.message ?: "Gagal terhubung")
                            testing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testing) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Tes Koneksi", fontSize = 12.sp)
                }
                testResult?.let { (ok, msg) ->
                    Text(msg, fontSize = 11.sp, color = if (ok) Color(0xFF2E7D32) else Color(0xFFE53935))
                }
            }
        },
        confirmButton = {
            Button(enabled = host.isNotBlank(), onClick = { onSave(buildConfig()) }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun FtpExplorerDialog(
    server: FtpServerConfig,
    localDestDir: File,
    onEditServer: () -> Unit,
    onDeleteServer: () -> Unit,
    onDownloadDone: (File) -> Unit,
    onOpenDownloaded: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var currentPath by remember(server.id) { mutableStateOf(server.initialPath.ifBlank { "/" }) }
    var items by remember { mutableStateOf<List<FtpRemoteItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableStateOf(0) }
    var showMkdir by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<FtpRemoteItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<FtpRemoteItem?>(null) }
    var showUploadPicker by remember { mutableStateOf(false) }

    LaunchedEffect(server, currentPath, reloadTick) {
        isLoading = true
        errorMsg = null
        val r = ftpListDirectory(server, currentPath)
        if (r.isSuccess) items = r.getOrDefault(emptyList())
        else { items = emptyList(); errorMsg = r.exceptionOrNull()?.message ?: "Gagal membaca folder FTP" }
        isLoading = false
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth().fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Dns, contentDescription = null, tint = Color(0xFF0288D1), modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${server.name} (${if (server.useFtps) "FTPS" else "FTP"})", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${server.host}:${server.port} • ${server.username}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        IconButton(onClick = { showUploadPicker = true }) { Icon(Icons.Rounded.UploadFile, contentDescription = "Upload file lokal") }
                        IconButton(onClick = { showMkdir = true }) { Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Folder baru") }
                        IconButton(onClick = { reloadTick++ }) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
                        IconButton(onClick = onEditServer) { Icon(Icons.Rounded.Edit, contentDescription = "Edit server") }
                        IconButton(onClick = onDeleteServer) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus server", tint = Color(0xFFE53935)) }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Tutup") }
                    }

                    // Breadcrumb path
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            enabled = currentPath != "/",
                            onClick = {
                                val p = currentPath.trimEnd('/').substringBeforeLast('/', "")
                                currentPath = if (p.isEmpty()) "/" else p
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Naik", modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            currentPath,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        )
                    }

                    statusMsg?.let {
                        Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                    }
                    HorizontalDivider()

                    when {
                        isLoading -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        errorMsg != null -> Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(errorMsg!!, fontSize = 13.sp, color = Color(0xFFE53935))
                                Button(onClick = { reloadTick++ }) { Text("Coba Lagi") }
                            }
                        }
                        items.isEmpty() -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Folder FTP kosong.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        else -> LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(items, key = { it.fullPath }) { item ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        if (item.isDirectory) {
                                            currentPath = item.fullPath
                                        } else {
                                            scope.launch {
                                                statusMsg = "Mengunduh ${item.name}..."
                                                val r = ftpDownloadFile(server, item, localDestDir)
                                                statusMsg = if (r.isSuccess) "Diunduh ke ${localDestDir.name}/${r.getOrNull()?.name}" else (r.exceptionOrNull()?.message ?: "Gagal mengunduh")
                                                r.getOrNull()?.let { f -> onDownloadDone(f); onOpenDownloaded(f) }
                                            }
                                        }
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (item.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (item.isDirectory) Color(0xFFFFCA28) else Color(0xFF0288D1),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                if (item.isDirectory) "Folder" else "${formatSize(item.size)}${if (item.modifiedMs > 0) " • ${formatDate(item.modifiedMs)}" else ""}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                        if (!item.isDirectory) {
                                            IconButton(onClick = {
                                                scope.launch {
                                                    statusMsg = "Mengunduh ${item.name}..."
                                                    val r = ftpDownloadFile(server, item, localDestDir)
                                                    statusMsg = if (r.isSuccess) "Diunduh ke ${localDestDir.name}/${r.getOrNull()?.name}" else (r.exceptionOrNull()?.message ?: "Gagal mengunduh")
                                                    r.getOrNull()?.let(onDownloadDone)
                                                }
                                            }) { Icon(Icons.Rounded.Download, contentDescription = "Unduh", modifier = Modifier.size(18.dp)) }
                                        }
                                        IconButton(onClick = { renameTarget = item; renameText = item.name }) {
                                            Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Ganti nama", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { deleteTarget = item }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = Color(0xFFE53935), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMkdir) {
        AlertDialog(
            onDismissRequest = { showMkdir = false; newFolderName = "" },
            title = { Text("Folder Baru (FTP)") },
            text = { OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, singleLine = true, label = { Text("Nama folder") }) },
            confirmButton = {
                TextButton(onClick = {
                    val t = newFolderName.trim()
                    showMkdir = false; newFolderName = ""
                    if (isValidFileName(t)) scope.launch {
                        statusMsg = "Membuat folder..."
                        val r = ftpCreateFolder(server, currentPath, t)
                        statusMsg = if (r.isSuccess) "Folder \"$t\" dibuat" else r.exceptionOrNull()?.message
                        if (r.isSuccess) reloadTick++
                    }
                }) { Text("Buat") }
            },
            dismissButton = { TextButton(onClick = { showMkdir = false; newFolderName = "" }) { Text("Batal") } }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ganti Nama (FTP)") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = renameText.trim()
                    renameTarget = null
                    if (isValidFileName(n) && n != target.name) scope.launch {
                        statusMsg = "Mengganti nama..."
                        val r = ftpRenameItem(server, target, n)
                        statusMsg = if (r.isSuccess) "Berhasil diubah ke \"$n\"" else r.exceptionOrNull()?.message
                        if (r.isSuccess) reloadTick++
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Batal") } }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus di Server FTP?") },
            text = { Text("\"${target.name}\" akan dihapus permanen dari server.", fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        statusMsg = "Menghapus ${target.name}..."
                        val r = ftpDeleteItem(server, target)
                        statusMsg = if (r.isSuccess) "\"${target.name}\" dihapus" else r.exceptionOrNull()?.message
                        if (r.isSuccess) reloadTick++
                    }
                }) { Text("Hapus", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } }
        )
    }

    if (showUploadPicker) {
        val localFiles = remember(localDestDir) {
            (localDestDir.listFiles()?.toList() ?: emptyList()).filter { it.isFile }.sortedBy { it.name.lowercase() }
        }
        AlertDialog(
            onDismissRequest = { showUploadPicker = false },
            title = { Text("Upload ke $currentPath", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                if (localFiles.isEmpty()) Text("Tidak ada file di folder lokal (${localDestDir.name}).", fontSize = 12.sp)
                else LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(localFiles, key = { it.absolutePath }) { lf ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                showUploadPicker = false
                                scope.launch {
                                    statusMsg = "Mengunggah ${lf.name}..."
                                    val r = ftpUploadFile(server, lf, currentPath)
                                    statusMsg = if (r.isSuccess) "Berhasil diunggah: ${lf.name}" else r.exceptionOrNull()?.message
                                    if (r.isSuccess) reloadTick++
                                }
                            }.padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(lf.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(formatSize(lf.length()), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUploadPicker = false }) { Text("Tutup") } }
        )
    }
}

package com.firdian.winfilemanager

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader

enum class ShizukuStatus(val label: String) {
    NOT_INSTALLED("Shizuku belum terpasang"),
    NOT_RUNNING("Shizuku terpasang, belum berjalan"),
    NEEDS_PERMISSION("Shizuku aktif, perlu izin"),
    READY("Shizuku siap dipakai")
}

data class ShizukuFileItem(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedEpochSec: Long
)

object ShizukuHelper {
    const val REQUEST_CODE = 42077
    private const val SHIZUKU_PKG = "moe.shizuku.privileged.api"

    fun getStatus(context: Context): ShizukuStatus {
        val installed = isShizukuInstalled(context)
        val running = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        if (!running) {
            return if (installed) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
        }
        val granted = try {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        return if (granted) ShizukuStatus.READY else ShizukuStatus.NEEDS_PERMISSION
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        } catch (_: Exception) {
        }
    }

    fun openShizukuApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PKG)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /** Akses Shizuku.newProcess via refleksi (kompatibel penuh dengan Shizuku API 11–13+). */
    private fun startProcess(cmd: Array<String>): Process {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        return method.invoke(null, cmd, null, null) as Process
    }

    private fun isProtectedRoot(path: String): Boolean {
        val p = path.trimEnd('/').ifEmpty { "/" }
        return p in setOf(
            "/", "/storage", "/storage/emulated", "/storage/emulated/0",
            "/storage/emulated/0/Android", "/storage/emulated/0/Android/data", "/storage/emulated/0/Android/obb",
            "/sdcard", "/sdcard/Android", "/sdcard/Android/data", "/sdcard/Android/obb"
        )
    }

    suspend fun listDirectory(path: String): Result<List<ShizukuFileItem>> = withContext(Dispatchers.IO) {
        try {
            // Memakai argumen posisional "$1" agar aman terhadap spasi/kutip/karakter khusus di nama file
            val script = """
                dir="${'$'}1"
                [ -d "${'$'}dir" ] || exit 2
                for f in "${'$'}dir"/* "${'$'}dir"/.*; do
                    [ -e "${'$'}f" ] || [ -L "${'$'}f" ] || continue
                    base="${'$'}{f##*/}"
                    [ "${'$'}base" = "." ] || [ "${'$'}base" = ".." ] && continue
                    if [ -d "${'$'}f" ]; then t="D"; else t="F"; fi
                    sz=${'$'}(stat -c '%s' "${'$'}f" 2>/dev/null || echo 0)
                    mt=${'$'}(stat -c '%Y' "${'$'}f" 2>/dev/null || echo 0)
                    printf '%s\t%s\t%s\t%s\n' "${'$'}t" "${'$'}sz" "${'$'}mt" "${'$'}base"
                done
            """.trimIndent()
            val proc = startProcess(arrayOf("sh", "-c", script, "sh", path))
            val items = mutableListOf<ShizukuFileItem>()
            BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { br ->
                var line = br.readLine()
                while (line != null) {
                    val parts = line.split('\t', limit = 4)
                    if (parts.size == 4) {
                        val isDir = parts[0] == "D"
                        val size = parts[1].toLongOrNull() ?: 0L
                        val mtime = parts[2].toLongOrNull() ?: 0L
                        val name = parts[3]
                        val full = "${path.trimEnd('/')}/$name"
                        items.add(ShizukuFileItem(name, full, isDir, size, mtime))
                    }
                    line = br.readLine()
                }
            }
            val err = try { proc.errorStream.bufferedReader().readText().trim() } catch (_: Exception) { "" }
            val exit = proc.waitFor()
            if (exit != 0 && items.isEmpty()) {
                return@withContext Result.failure(IllegalStateException(err.ifBlank { "Folder tidak dapat dibaca (kode $exit)" }))
            }
            Result.success(items.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun copyOutToLocal(remotePath: String, destDir: File, fileName: String): Result<File> = withContext(Dispatchers.IO) {
        try {
            if (!destDir.exists()) destDir.mkdirs()
            val safe = sanitizeDroppedName(fileName)
            val dot = safe.lastIndexOf('.')
            val dest = uniqueFile(destDir, if (dot > 0) safe.substring(0, dot) else safe, if (dot > 0) safe.substring(dot) else "")
            val proc = startProcess(arrayOf("sh", "-c", "cat -- \"\$1\"", "sh", remotePath))
            FileOutputStream(dest).use { fos ->
                proc.inputStream.copyTo(fos)
            }
            val exit = proc.waitFor()
            if (exit != 0) {
                dest.delete()
                return@withContext Result.failure(IllegalStateException("Gagal menyalin file (kode $exit)"))
            }
            Result.success(dest)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun copyLocalIn(localFile: File, remoteDir: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val remoteTarget = "${remoteDir.trimEnd('/')}/${localFile.name}"
            val proc = startProcess(arrayOf("sh", "-c", "cat > \"\$1\"", "sh", remoteTarget))
            FileInputStream(localFile).use { fis ->
                proc.outputStream.use { pos ->
                    fis.copyTo(pos)
                }
            }
            val exit = proc.waitFor()
            if (exit != 0) {
                return@withContext Result.failure(IllegalStateException("Gagal menulis ke $remoteTarget (kode $exit)"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun mkdir(parentDir: String, folderName: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val target = "${parentDir.trimEnd('/')}/$folderName"
            val proc = startProcess(arrayOf("mkdir", "-p", "--", target))
            val exit = proc.waitFor()
            if (exit != 0) Result.failure(IllegalStateException("Gagal membuat folder (kode $exit)"))
            else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun delete(remotePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (isProtectedRoot(remotePath)) {
            return@withContext Result.failure(SecurityException("Folder sistem utama dilindungi dan tidak boleh dihapus"))
        }
        try {
            val proc = startProcess(arrayOf("rm", "-rf", "--", remotePath))
            val exit = proc.waitFor()
            if (exit != 0) Result.failure(IllegalStateException("Gagal menghapus (kode $exit)"))
            else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

@Composable
fun ShizukuBrowserDialog(
    context: Context,
    initialPath: String = "/storage/emulated/0/Android/data",
    localDestDir: File,
    onOpenLocalTemp: (File) -> Unit,
    onCopyDone: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(ShizukuHelper.getStatus(context)) }
    var currentPath by remember(initialPath) { mutableStateOf(initialPath) }
    var items by remember { mutableStateOf<List<ShizukuFileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableStateOf(0) }
    var showMkdir by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ShizukuFileItem?>(null) }
    var showImportPicker by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val binderRx = Shizuku.OnBinderReceivedListener { status = ShizukuHelper.getStatus(context) }
        val binderDead = Shizuku.OnBinderDeadListener { status = ShizukuHelper.getStatus(context) }
        val permListener = Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code == ShizukuHelper.REQUEST_CODE) {
                status = if (result == PackageManager.PERMISSION_GRANTED) ShizukuStatus.READY else ShizukuHelper.getStatus(context)
                reloadTick++
            }
        }
        try {
            Shizuku.addBinderReceivedListener(binderRx)
            Shizuku.addBinderDeadListener(binderDead)
            Shizuku.addRequestPermissionResultListener(permListener)
        } catch (_: Exception) {
        }
        onDispose {
            try {
                Shizuku.removeBinderReceivedListener(binderRx)
                Shizuku.removeBinderDeadListener(binderDead)
                Shizuku.removeRequestPermissionResultListener(permListener)
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(status, currentPath, reloadTick) {
        if (status != ShizukuStatus.READY) {
            items = emptyList()
            return@LaunchedEffect
        }
        isLoading = true
        errorMsg = null
        val r = ShizukuHelper.listDirectory(currentPath)
        if (r.isSuccess) items = r.getOrDefault(emptyList())
        else { items = emptyList(); errorMsg = r.exceptionOrNull()?.message ?: "Gagal membaca folder" }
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
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = Color(0xFF7B1FA2), modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shizuku Explorer (Android/data & obb)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(status.label, fontSize = 11.sp, color = if (status == ShizukuStatus.READY) Color(0xFF2E7D32) else Color(0xFFF57C00))
                        }
                        if (status == ShizukuStatus.READY) {
                            IconButton(onClick = { showImportPicker = true }) { Icon(Icons.Rounded.UploadFile, contentDescription = "Impor file lokal") }
                            IconButton(onClick = { showMkdir = true }) { Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Folder baru") }
                            IconButton(onClick = { reloadTick++ }) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Tutup") }
                    }

                    if (status == ShizukuStatus.READY) {
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = currentPath.startsWith("/storage/emulated/0/Android/data"),
                                    onClick = { currentPath = "/storage/emulated/0/Android/data" },
                                    label = { Text("Android/data", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = currentPath.startsWith("/storage/emulated/0/Android/obb"),
                                    onClick = { currentPath = "/storage/emulated/0/Android/obb" },
                                    label = { Text("Android/obb", fontSize = 11.sp) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canGoUp = currentPath.trimEnd('/') != "/storage/emulated/0" && currentPath.trimEnd('/') != "/storage/emulated/0/Android"
                            IconButton(
                                enabled = canGoUp,
                                onClick = { currentPath = currentPath.trimEnd('/').substringBeforeLast('/').ifEmpty { "/storage/emulated/0/Android/data" } },
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Naik", modifier = Modifier.size(18.dp)) }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(currentPath, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    statusMsg?.let {
                        Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                    }
                    HorizontalDivider()

                    when {
                        status != ShizukuStatus.READY -> Box(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(52.dp), tint = Color(0xFF7B1FA2))
                                Text(status.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    when (status) {
                                        ShizukuStatus.NOT_INSTALLED -> "Pasang aplikasi Shizuku dari Play Store / GitHub, aktifkan lewat Wireless Debugging (tanpa root), lalu kembali ke sini."
                                        ShizukuStatus.NOT_RUNNING -> "Buka aplikasi Shizuku dan tekan Start (melalui Wireless Debugging / ADB) agar FinManager bisa membaca Android/data & obb di Android 14+."
                                        ShizukuStatus.NEEDS_PERMISSION -> "Shizuku sudah berjalan. Ketuk tombol di bawah untuk memberi izin akses ke FinManager."
                                        ShizukuStatus.READY -> ""
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (status == ShizukuStatus.NEEDS_PERMISSION) {
                                        Button(onClick = { ShizukuHelper.requestPermission() }) { Text("Beri Izin Shizuku") }
                                    }
                                    if (status == ShizukuStatus.NOT_RUNNING) {
                                        Button(onClick = { ShizukuHelper.openShizukuApp(context) }) { Text("Buka Shizuku") }
                                    }
                                    OutlinedButton(onClick = { status = ShizukuHelper.getStatus(context); reloadTick++ }) { Text("Cek Ulang") }
                                }
                            }
                        }
                        isLoading -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        errorMsg != null -> Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(errorMsg!!, fontSize = 13.sp, color = Color(0xFFE53935))
                                Button(onClick = { reloadTick++ }) { Text("Coba Lagi") }
                            }
                        }
                        items.isEmpty() -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Folder kosong.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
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
                                                statusMsg = "Membuka ${item.name}..."
                                                val tmpDir = File(context.cacheDir, "shizuku_tmp")
                                                val r = ShizukuHelper.copyOutToLocal(item.fullPath, tmpDir, item.name)
                                                if (r.isSuccess) {
                                                    statusMsg = null
                                                    onOpenLocalTemp(r.getOrThrow())
                                                } else {
                                                    statusMsg = r.exceptionOrNull()?.message
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (item.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (item.isDirectory) Color(0xFFFFCA28) else Color(0xFF7B1FA2),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                if (item.isDirectory) "Folder" else "${formatSize(item.size)}${if (item.modifiedEpochSec > 0) " • ${formatDate(item.modifiedEpochSec * 1000L)}" else ""}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                        if (!item.isDirectory) {
                                            IconButton(onClick = {
                                                scope.launch {
                                                    statusMsg = "Menyalin ${item.name}..."
                                                    val r = ShizukuHelper.copyOutToLocal(item.fullPath, localDestDir, item.name)
                                                    statusMsg = if (r.isSuccess) "Disalin ke ${localDestDir.name}/${r.getOrNull()?.name}" else r.exceptionOrNull()?.message
                                                    r.getOrNull()?.let(onCopyDone)
                                                }
                                            }) { Icon(Icons.Rounded.Download, contentDescription = "Salin keluar", modifier = Modifier.size(18.dp)) }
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
            title = { Text("Folder Baru (Shizuku)") },
            text = { OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, singleLine = true, label = { Text("Nama folder") }) },
            confirmButton = {
                TextButton(onClick = {
                    val t = newFolderName.trim()
                    showMkdir = false; newFolderName = ""
                    if (isValidFileName(t)) scope.launch {
                        val r = ShizukuHelper.mkdir(currentPath, t)
                        statusMsg = if (r.isSuccess) "Folder \"$t\" dibuat" else r.exceptionOrNull()?.message
                        if (r.isSuccess) reloadTick++
                    }
                }) { Text("Buat") }
            },
            dismissButton = { TextButton(onClick = { showMkdir = false; newFolderName = "" }) { Text("Batal") } }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus via Shizuku?") },
            text = { Text("\"${target.name}\" akan dihapus permanen (tidak masuk Recycle Bin).", fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        val r = ShizukuHelper.delete(target.fullPath)
                        statusMsg = if (r.isSuccess) "\"${target.name}\" dihapus" else r.exceptionOrNull()?.message
                        if (r.isSuccess) reloadTick++
                    }
                }) { Text("Hapus", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } }
        )
    }

    if (showImportPicker) {
        val localFiles = remember(localDestDir) {
            (localDestDir.listFiles()?.toList() ?: emptyList()).filter { it.isFile }.sortedBy { it.name.lowercase() }
        }
        AlertDialog(
            onDismissRequest = { showImportPicker = false },
            title = { Text("Salin ke $currentPath", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                if (localFiles.isEmpty()) Text("Tidak ada file di folder lokal (${localDestDir.name}).", fontSize = 12.sp)
                else LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(localFiles, key = { it.absolutePath }) { lf ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                showImportPicker = false
                                scope.launch {
                                    statusMsg = "Menyalin ${lf.name}..."
                                    val r = ShizukuHelper.copyLocalIn(lf, currentPath)
                                    statusMsg = if (r.isSuccess) "Berhasil disalin: ${lf.name}" else r.exceptionOrNull()?.message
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
            confirmButton = { TextButton(onClick = { showImportPicker = false }) { Text("Tutup") } }
        )
    }
}

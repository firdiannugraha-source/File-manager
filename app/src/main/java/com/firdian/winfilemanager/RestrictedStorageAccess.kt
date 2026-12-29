package com.firdian.winfilemanager

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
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
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private const val SAF_PREFS_NAME = "win_file_manager_saf"
private const val KEY_SAF_GRANTS = "saf_tree_grants_json"
private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

data class SafGrant(
    val uriString: String,
    val label: String,
    val grantedAt: Long
) {
    val uri: Uri get() = Uri.parse(uriString)
}

data class SafItem(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val uri: Uri,
    val mimeType: String?
)

/** Cek apakah path berada di area terbatas Android 11+ (`Android/data` atau `Android/obb`). */
fun isRestrictedAndroidPath(dir: File): Boolean {
    val normalized = dir.absolutePath.replace('\\', '/')
    return normalized.endsWith("/Android/data") ||
        normalized.contains("/Android/data/") ||
        normalized.endsWith("/Android/obb") ||
        normalized.contains("/Android/obb/")
}

/** Kembalikan tipe ("data" atau "obb") dan nama paket opsional dari path Android/data atau Android/obb. */
fun restrictedTargetInfo(dir: File): Pair<String, String?>? {
    val normalized = dir.absolutePath.replace('\\', '/')
    val dataIdx = normalized.indexOf("/Android/data")
    if (dataIdx >= 0) {
        val rest = normalized.substring(dataIdx + "/Android/data".length).trim('/')
        val pkg = rest.substringBefore('/').takeIf { it.isNotBlank() }
        return "data" to pkg
    }
    val obbIdx = normalized.indexOf("/Android/obb")
    if (obbIdx >= 0) {
        val rest = normalized.substring(obbIdx + "/Android/obb".length).trim('/')
        val pkg = rest.substringBefore('/').takeIf { it.isNotBlank() }
        return "obb" to pkg
    }
    return null
}

fun isShizukuInstalled(context: Context): Boolean {
    return try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.GET_ACTIVITIES)
        true
    } catch (_: Exception) {
        false
    }
}

/** Bangun Intent ACTION_OPEN_DOCUMENT_TREE yang langsung mengarah ke Android/data atau Android/obb/<pkg>. */
fun buildSafTreeIntent(bucket: String, packageName: String? = null): Intent {
    val relPath = buildString {
        append("Android/").append(bucket)
        val pkg = packageName?.trim()?.trim('/')
        if (!pkg.isNullOrEmpty()) append("/").append(pkg)
    }
    val initialUri = DocumentsContract.buildDocumentUri(
        "com.android.externalstorage.documents",
        "primary:$relPath"
    )
    return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
        addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
        }
    }
}

fun safDisplayLabelForUri(uri: Uri): String {
    val raw = try {
        val docId = DocumentsContract.getTreeDocumentId(uri)
        docId.substringAfter(':', docId)
    } catch (_: Exception) {
        uri.lastPathSegment ?: uri.toString()
    }
    return raw.ifBlank { "Folder SAF" }
}

fun persistSafGrant(context: Context, uri: Uri): SafGrant {
    try {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, flags)
    } catch (_: Exception) {
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
    }
    val newGrant = SafGrant(uri.toString(), safDisplayLabelForUri(uri), System.currentTimeMillis())
    val existing = loadSafGrants(context).filter { it.uriString != newGrant.uriString }
    val updated = listOf(newGrant) + existing
    saveSafGrants(context, updated)
    return newGrant
}

fun revokeSafGrant(context: Context, grant: SafGrant) {
    try {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.releasePersistableUriPermission(grant.uri, flags)
    } catch (_: Exception) {
    }
    val updated = loadSafGrants(context).filter { it.uriString != grant.uriString }
    saveSafGrants(context, updated)
}

fun loadSafGrants(context: Context): List<SafGrant> {
    val prefs = context.getSharedPreferences(SAF_PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_SAF_GRANTS, "") ?: ""
    val activeUris = try {
        context.contentResolver.persistedUriPermissions.map { it.uri.toString() }.toSet()
    } catch (_: Exception) {
        emptySet()
    }
    val list = mutableListOf<SafGrant>()
    if (raw.isNotBlank()) {
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val u = o.optString("uri", "")
                if (u.isNotBlank() && (activeUris.isEmpty() || u in activeUris)) {
                    list.add(
                        SafGrant(
                            uriString = u,
                            label = o.optString("label", u),
                            grantedAt = o.optLong("grantedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
    }
    // Sinkronkan grant sistem yang belum tercatat
    activeUris.forEach { u ->
        if (list.none { it.uriString == u }) {
            list.add(SafGrant(u, safDisplayLabelForUri(Uri.parse(u)), System.currentTimeMillis()))
        }
    }
    return list
}

private fun saveSafGrants(context: Context, grants: List<SafGrant>) {
    val arr = JSONArray()
    grants.forEach { g ->
        arr.put(JSONObject().apply {
            put("uri", g.uriString)
            put("label", g.label)
            put("grantedAt", g.grantedAt)
        })
    }
    context.getSharedPreferences(SAF_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SAF_GRANTS, arr.toString())
        .apply()
}

suspend fun listSafChildren(context: Context, dirUri: Uri, isTreeRoot: Boolean): List<SafItem> = withContext(Dispatchers.IO) {
    try {
        val doc = if (isTreeRoot) DocumentFile.fromTreeUri(context, dirUri) else DocumentFile.fromTreeUri(context, dirUri)
        val root = if (isTreeRoot) doc else {
            val docId = DocumentsContract.getDocumentId(dirUri)
            val parentTree = try {
                DocumentFile.fromTreeUri(context, dirUri)
            } catch (_: Exception) {
                null
            }
            if (parentTree != null && docId.isNotBlank()) DocumentFile.fromSingleUri(context, dirUri) else parentTree
        }
        // Gunakan DocumentsContract query langsung agar cepat & bekerja baik untuk subfolder tree URI
        val parentDocId = if (isTreeRoot) DocumentsContract.getTreeDocumentId(dirUri) else DocumentsContract.getDocumentId(dirUri)
        val treeUri = if (isTreeRoot) dirUri else {
            val authority = dirUri.authority ?: "com.android.externalstorage.documents"
            val treeId = DocumentsContract.getTreeDocumentId(dirUri)
            DocumentsContract.buildTreeDocumentUri(authority, treeId)
        }
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val items = mutableListOf<SafItem>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                ensureActive()
                val childId = c.getString(0) ?: continue
                val name = c.getString(1) ?: childId
                val mime = c.getString(2)
                val size = if (!c.isNull(3)) c.getLong(3) else 0L
                val lm = if (!c.isNull(4)) c.getLong(4) else 0L
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                items.add(SafItem(name, isDir, size, lm, childUri, mime))
            }
        } ?: run {
            root?.listFiles()?.forEach { df ->
                items.add(
                    SafItem(
                        name = df.name ?: "item",
                        isDirectory = df.isDirectory,
                        size = df.length(),
                        lastModified = df.lastModified(),
                        uri = df.uri,
                        mimeType = df.type
                    )
                )
            }
        }
        items.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

suspend fun copySafFileToLocal(context: Context, item: SafItem, destDir: File): File? = withContext(Dispatchers.IO) {
    if (item.isDirectory) return@withContext null
    try {
        if (!destDir.exists()) destDir.mkdirs()
        val safeName = sanitizeDroppedName(item.name)
        val dot = safeName.lastIndexOf('.')
        val target = uniqueFile(
            destDir,
            if (dot > 0) safeName.substring(0, dot) else safeName,
            if (dot > 0) safeName.substring(dot) else ""
        )
        val ok = context.contentResolver.openInputStream(item.uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
            true
        } ?: false
        if (ok) target else {
            target.delete()
            null
        }
    } catch (_: Exception) {
        null
    }
}

suspend fun createSafSubfolder(context: Context, parentUri: Uri, isTreeRoot: Boolean, folderName: String): Boolean = withContext(Dispatchers.IO) {
    try {
        val parentDocId = if (isTreeRoot) DocumentsContract.getTreeDocumentId(parentUri) else DocumentsContract.getDocumentId(parentUri)
        val authority = parentUri.authority ?: "com.android.externalstorage.documents"
        val treeUri = DocumentsContract.buildTreeDocumentUri(authority, DocumentsContract.getTreeDocumentId(parentUri))
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        DocumentsContract.createDocument(context.contentResolver, docUri, DocumentsContract.Document.MIME_TYPE_DIR, folderName) != null
    } catch (_: Exception) {
        false
    }
}

suspend fun deleteSafDocument(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    try {
        DocumentsContract.deleteDocument(context.contentResolver, uri)
    } catch (_: Exception) {
        false
    }
}

fun openSafItemExternally(context: Context, item: SafItem) {
    val ext = item.name.substringAfterLast('.', "").lowercase()
    val mime = item.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(item.uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Buka dengan"))
    } catch (_: Exception) {
        android.widget.Toast.makeText(context, "Tidak ada aplikasi untuk membuka file ini", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun RestrictedFolderBanner(
    targetBucket: String,
    targetPackage: String?,
    grantCount: Int,
    shizukuInstalled: Boolean,
    onRequestSaf: () -> Unit,
    onRequestByPackage: () -> Unit,
    onOpenSafBrowser: () -> Unit,
    onOpenShizuku: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFF8E1),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFD54F)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = Color(0xFFF57C00), modifier = Modifier.size(20.dp))
                Text(
                    "Folder dibatasi Android 11+ (Android/$targetBucket${targetPackage?.let { "/$it" } ?: ""})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF4E342E)
                )
            }
            Text(
                "Android memblokir akses langsung ke Android/$targetBucket meski izin 'Semua file' aktif. Gunakan Shizuku (disarankan untuk Android 14+/One UI) atau Storage Access Framework (SAF).",
                fontSize = 11.sp,
                color = Color(0xFF5D4037)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenShizuku != null) {
                    item {
                        Button(
                            onClick = onOpenShizuku,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7B1FA2)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (shizukuInstalled) "Buka via Shizuku" else "Akses Shizuku", fontSize = 11.sp)
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onRequestSaf,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Beri Akses SAF", fontSize = 11.sp)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onRequestByPackage,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Pilih Nama Paket", fontSize = 11.sp)
                    }
                }
                if (grantCount > 0) {
                    item {
                        FilledTonalButton(
                            onClick = onOpenSafBrowser,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Browser SAF ($grantCount)", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SafPackagePromptDialog(
    defaultBucket: String,
    initialPackage: String?,
    onDismiss: () -> Unit,
    onLaunch: (bucket: String, packageName: String) -> Unit
) {
    var bucket by remember { mutableStateOf(defaultBucket) }
    var pkg by remember { mutableStateOf(initialPackage ?: "") }
    val presets = listOf("com.whatsapp", "org.telegram.messenger", "com.android.chrome")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Akses Paket via SAF", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Di Android 13/14+, pemilih folder terkadang menolak root Android/data. Masukkan nama paket aplikasi untuk langsung membuka subfolder paket tersebut.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = bucket == "data", onClick = { bucket = "data" }, label = { Text("Android/data") })
                    FilterChip(selected = bucket == "obb", onClick = { bucket = "obb" }, label = { Text("Android/obb") })
                }
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it.trim() },
                    label = { Text("Nama paket (mis. com.whatsapp)") },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { p ->
                        AssistChip(onClick = { pkg = p }, label = { Text(p.substringAfterLast('.'), fontSize = 11.sp) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onLaunch(bucket, pkg); onDismiss() }, enabled = pkg.isNotBlank()) {
                Text("Buka Pemilih SAF")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun SafBrowserDialog(
    grants: List<SafGrant>,
    activeGrant: SafGrant?,
    currentItems: List<SafItem>,
    pathStack: List<Pair<String, Uri>>,
    isLoading: Boolean,
    localDestLabel: String,
    onSelectGrant: (SafGrant) -> Unit,
    onRevokeGrant: (SafGrant) -> Unit,
    onAddGrant: () -> Unit,
    onAddPackageGrant: () -> Unit,
    onNavigateUp: () -> Unit,
    onOpenItem: (SafItem) -> Unit,
    onCopyToLocal: (SafItem) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteItem: (SafItem) -> Unit,
    onDismiss: () -> Unit
) {
    var showNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<SafItem?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth().fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = Color(0xFFF57C00), modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Browser SAF (Android/data & obb)", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Salinan keluar disimpan ke: $localDestLabel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (activeGrant != null) {
                            IconButton(onClick = { showNewFolder = true }) { Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Folder baru") }
                        }
                        IconButton(onClick = onAddPackageGrant) { Icon(Icons.Rounded.AddLink, contentDescription = "Tambah paket SAF") }
                        IconButton(onClick = onAddGrant) { Icon(Icons.Rounded.Add, contentDescription = "Tambah folder SAF") }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Tutup") }
                    }

                    if (grants.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(grants, key = { it.uriString }) { g ->
                                val selected = activeGrant?.uriString == g.uriString
                                InputChip(
                                    selected = selected,
                                    onClick = { onSelectGrant(g) },
                                    label = { Text(g.label, fontSize = 11.sp, maxLines = 1) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Cabut izin",
                                            modifier = Modifier.size(14.dp).clickable { onRevokeGrant(g) }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (activeGrant != null && pathStack.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onNavigateUp, enabled = pathStack.size > 1, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Naik", modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                pathStack.joinToString(" / ") { it.first },
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider()

                    when {
                        grants.isEmpty() -> Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.FolderOff, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
                                Text("Belum ada akses folder SAF", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onAddGrant) { Text("Pilih Folder", fontSize = 12.sp) }
                                    OutlinedButton(onClick = onAddPackageGrant) { Text("Masukkan Paket", fontSize = 12.sp) }
                                }
                            }
                        }
                        isLoading -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        currentItems.isEmpty() -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Folder kosong atau tidak dapat dibaca.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        else -> LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(currentItems, key = { it.uri.toString() }) { item ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenItem(item) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (item.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (item.isDirectory) Color(0xFFFFCA28) else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                if (item.isDirectory) "Folder" else "${formatSize(item.size)} • ${formatDate(item.lastModified)}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                        if (!item.isDirectory) {
                                            IconButton(onClick = { onCopyToLocal(item) }) {
                                                Icon(Icons.Rounded.Download, contentDescription = "Salin ke penyimpanan", modifier = Modifier.size(19.dp))
                                            }
                                        }
                                        IconButton(onClick = { pendingDelete = item }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = Color(0xFFE53935), modifier = Modifier.size(19.dp))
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

    if (showNewFolder) {
        AlertDialog(
            onDismissRequest = { showNewFolder = false; newFolderName = "" },
            title = { Text("Folder Baru (SAF)") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    label = { Text("Nama folder") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = newFolderName.trim()
                    if (isValidFileName(t)) {
                        onCreateFolder(t)
                        newFolderName = ""
                        showNewFolder = false
                    }
                }) { Text("Buat") }
            },
            dismissButton = { TextButton(onClick = { showNewFolder = false; newFolderName = "" }) { Text("Batal") } }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus dari SAF?") },
            text = { Text("\"${target.name}\" akan dihapus permanen (tidak masuk Recycle Bin).", fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    val item = target
                    pendingDelete = null
                    onDeleteItem(item)
                }) { Text("Hapus", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Batal") } }
        )
    }
}

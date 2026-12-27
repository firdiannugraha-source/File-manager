package com.firdian.winfilemanager

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jcifs.CIFSContext
import jcifs.SmbConstants
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.coroutineContext

// ================= Penyimpanan Terenkripsi & Model Server SMB =================

private const val SMB_PREFS_NAME = "finmanager_smb_servers"
private const val KEY_SMB_SERVERS_JSON = "smb_servers_v1"
private const val SMB_KEYSTORE_ALIAS = "finmanager_smb_cred_aes_key"

data class SmbServerConfig(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 445,
    val sharePath: String = "", // Kosong = tampilkan daftar semua Share di host
    val domain: String = "",
    val username: String = "",
    val password: String = "",
    val isGuest: Boolean = true,
    val allowSmb1: Boolean = false
) {
    val displayEndpoint: String
        get() {
            val portPart = if (port != 445 && port > 0) ":$port" else ""
            val cleanShare = sharePath.trim('/').trim('\\').replace('\\', '/')
            return if (cleanShare.isEmpty()) "smb://$host$portPart/" else "smb://$host$portPart/$cleanShare/"
        }
}

data class SmbEntryItem(
    val name: String,
    val fullUrl: String,
    val isDirectory: Boolean,
    val isShare: Boolean,
    val size: Long,
    val lastModified: Long
)

private object SmbCredentialCrypto {
    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getEntry(SMB_KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            SMB_KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(1 + iv.size + enc.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(enc, 0, combined, 1 + iv.size, enc.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        return try {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            if (raw.size < 14) return ""
            val ivLen = raw[0].toInt() and 0xFF
            if (ivLen <= 0 || 1 + ivLen > raw.size) return ""
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val cipherBytes = raw.copyOfRange(1 + ivLen, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}

fun loadSmbServers(context: Context): List<SmbServerConfig> {
    val prefs = context.getSharedPreferences(SMB_PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_SMB_SERVERS_JSON, "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        val out = ArrayList<SmbServerConfig>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                SmbServerConfig(
                    id = o.optString("id", System.currentTimeMillis().toString()),
                    name = o.optString("name", "SMB Server"),
                    host = o.optString("host", ""),
                    port = o.optInt("port", 445),
                    sharePath = o.optString("sharePath", ""),
                    domain = o.optString("domain", ""),
                    username = o.optString("username", ""),
                    password = SmbCredentialCrypto.decrypt(o.optString("encPassword", "")),
                    isGuest = o.optBoolean("isGuest", true),
                    allowSmb1 = o.optBoolean("allowSmb1", false)
                )
            )
        }
        out.filter { it.host.isNotBlank() }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveSmbServers(context: Context, servers: List<SmbServerConfig>) {
    val arr = JSONArray()
    servers.forEach { s ->
        arr.put(
            JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("host", s.host)
                put("port", s.port)
                put("sharePath", s.sharePath)
                put("domain", s.domain)
                put("username", s.username)
                put("encPassword", SmbCredentialCrypto.encrypt(s.password))
                put("isGuest", s.isGuest)
                put("allowSmb1", s.allowSmb1)
            }
        )
    }
    context.getSharedPreferences(SMB_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SMB_SERVERS_JSON, arr.toString())
        .apply()
}

/**
 * Memecah input fleksibel dari user:
 * - "192.168.1.10"
 * - "\\192.168.1.10\Movies\Sub"
 * - "smb://192.168.1.10:445/SharedDocs"
 */
fun parseSmbHostAndShare(rawHostInput: String, rawShareInput: String, rawPortInput: String): Triple<String, Int, String> {
    var cleaned = rawHostInput.trim()
    cleaned = cleaned.removePrefix("smb://").removePrefix("SMB://")
    cleaned = cleaned.trimStart('\\', '/')
    cleaned = cleaned.replace('\\', '/')

    val hostAndPort = cleaned.substringBefore('/').trim()
    val inlineShare = cleaned.substringAfter('/', "").trim('/')

    var host = hostAndPort
    var parsedPort = rawPortInput.trim().toIntOrNull() ?: 445
    if (hostAndPort.contains(':') && !hostAndPort.startsWith("[")) {
        val p = hostAndPort.substringAfterLast(':').toIntOrNull()
        if (p != null && p in 1..65535) {
            parsedPort = p
            host = hostAndPort.substringBeforeLast(':')
        }
    }

    val explicitShare = rawShareInput.trim().replace('\\', '/').trim('/')
    val finalShare = when {
        explicitShare.isNotEmpty() && inlineShare.isNotEmpty() -> "$inlineShare/$explicitShare"
        explicitShare.isNotEmpty() -> explicitShare
        else -> inlineShare
    }
    return Triple(host.trim(), parsedPort, finalShare)
}

// ================= Mesin Client SMB (SMB2 / SMB3 + Opsional SMB1) =================

private fun buildCifsContext(config: SmbServerConfig, forceGuestFallback: Boolean = false): CIFSContext {
    val props = Properties().apply {
        setProperty("jcifs.smb.client.minVersion", if (config.allowSmb1) "SMB1" else "SMB202")
        setProperty("jcifs.smb.client.maxVersion", "SMB311")
        setProperty("jcifs.smb.client.connTimeout", "7000")
        setProperty("jcifs.smb.client.soTimeout", "20000")
        setProperty("jcifs.smb.client.responseTimeout", "15000")
        setProperty("jcifs.smb.client.ipcSigningEnforced", "false")
        setProperty("jcifs.smb.client.dfs.disabled", "false")
        setProperty("jcifs.resolveOrder", "DNS,BCAST")
    }
    val base = BaseContext(PropertyConfiguration(props))
    return if (config.isGuest) {
        if (forceGuestFallback) {
            base.withCredentials(NtlmPasswordAuthenticator("", "guest", ""))
        } else {
            base.withAnonymousCredentials()
        }
    } else {
        base.withCredentials(
            NtlmPasswordAuthenticator(
                config.domain.trim().ifEmpty { null },
                config.username.trim(),
                config.password
            )
        )
    }
}

private fun encodeSmbPathSegment(segment: String): String {
    // Biarkan karakter umum nama file aman di URL jcifs-ng, encode karakter spesial URL seperti '#' atau '?'
    return segment
        .replace("%", "%25")
        .replace("#", "%23")
        .replace("?", "%3F")
}

fun buildSmbDirectoryUrl(config: SmbServerConfig, relativeSubPath: String): String {
    val portPart = if (config.port != 445 && config.port in 1..65535) ":${config.port}" else ""
    val baseShare = config.sharePath.replace('\\', '/').trim('/')
    val sub = relativeSubPath.replace('\\', '/').trim('/')
    val combined = listOf(baseShare, sub).filter { it.isNotEmpty() }.joinToString("/")
    return if (combined.isEmpty()) {
        "smb://${config.host.trim()}$portPart/"
    } else {
        val encodedPath = combined.split('/').filter { it.isNotEmpty() }.joinToString("/") { encodeSmbPathSegment(it) }
        "smb://${config.host.trim()}$portPart/$encodedPath/"
    }
}

private fun buildSmbChildUrl(dirUrl: String, childName: String, isDir: Boolean): String {
    val base = if (dirUrl.endsWith("/")) dirUrl else "$dirUrl/"
    val cleanChild = encodeSmbPathSegment(childName.trim('/'))
    return if (isDir) "$base$cleanChild/" else "$base$cleanChild"
}

private fun friendlySmbError(e: Throwable, config: SmbServerConfig): String {
    val msg = e.message.orEmpty()
    return when {
        e is SmbAuthException || msg.contains("Logon failure", true) || msg.contains("STATUS_LOGON_FAILURE", true) || msg.contains("Access is denied", true) ->
            "Autentikasi ditolak oleh ${config.host}. Cek Username/Password atau izin Share di Windows/NAS."
        msg.contains("Failed to connect", true) || msg.contains("Connection refused", true) || msg.contains("timed out", true) || msg.contains("No route to host", true) ->
            "Tidak dapat terhubung ke ${config.host}:${config.port}. Pastikan tablet & server di Wi-Fi/LAN yang sama dan File Sharing (port 445) aktif."
        msg.contains("network name cannot be found", true) || msg.contains("STATUS_BAD_NETWORK_NAME", true) ->
            "Nama Share '${config.sharePath}' tidak ditemukan di ${config.host}."
        msg.contains("dialect", true) || msg.contains("SMB1", true) ->
            "Server hanya mendukung protokol SMBv1 lama. Aktifkan opsi 'Kompatibilitas SMBv1' di Pengaturan Server."
        else -> msg.ifBlank { e.javaClass.simpleName }
    }
}

private inline fun <T> withSmbContextRetry(config: SmbServerConfig, block: (CIFSContext) -> T): T {
    val primary = buildCifsContext(config, forceGuestFallback = false)
    return try {
        block(primary)
    } catch (e: SmbAuthException) {
        if (config.isGuest) {
            val fallback = buildCifsContext(config, forceGuestFallback = true)
            block(fallback)
        } else {
            throw e
        }
    }
}

suspend fun smbListDirectory(config: SmbServerConfig, dirUrl: String): Result<List<SmbEntryItem>> =
    withContext(Dispatchers.IO) {
        runCatching {
            withSmbContextRetry(config) { ctx ->
                val normalizedUrl = if (dirUrl.endsWith("/")) dirUrl else "$dirUrl/"
                SmbFile(normalizedUrl, ctx).use { dir ->
                    val children = dir.listFiles() ?: emptyArray()
                    val list = ArrayList<SmbEntryItem>(children.size)
                    for (child in children) {
                        child.use childUse@{ f ->
                            val rawName = f.name.trimEnd('/')
                            if (rawName.isEmpty() || rawName == "." || rawName == "..") return@childUse
                            val type = try { f.type } catch (_: Exception) { SmbConstants.TYPE_FILESYSTEM }
                            // Abaikan IPC$, printer, atau named pipe saat menampilkan daftar share di root host
                            if (rawName.equals("IPC$", ignoreCase = true) ||
                                type == SmbConstants.TYPE_PRINTER ||
                                type == SmbConstants.TYPE_NAMED_PIPE ||
                                type == SmbConstants.TYPE_COMM
                            ) {
                                return@childUse
                            }
                            val isShare = type == SmbConstants.TYPE_SHARE
                            val isDir = isShare || (try { f.isDirectory } catch (_: Exception) { f.name.endsWith("/") })
                            val size = if (isDir) 0L else (try { f.length() } catch (_: Exception) { 0L })
                            val mod = if (isShare) 0L else (try { f.lastModified() } catch (_: Exception) { 0L })
                            list.add(
                                SmbEntryItem(
                                    name = rawName,
                                    fullUrl = f.path,
                                    isDirectory = isDir,
                                    isShare = isShare,
                                    size = size,
                                    lastModified = mod
                                )
                            )
                        }
                    }
                    list.sortedWith(
                        compareByDescending<SmbEntryItem> { it.isDirectory }
                            .thenComparator { a, b -> naturalCompare(a.name.lowercase(), b.name.lowercase()) }
                    )
                }
            }
        }.recoverCatching { e ->
            throw IllegalStateException(friendlySmbError(e, config), e)
        }
    }

suspend fun smbTestConnection(config: SmbServerConfig): Result<Int> =
    smbListDirectory(config, buildSmbDirectoryUrl(config, "")).map { it.size }

suspend fun smbCreateFolder(config: SmbServerConfig, currentDirUrl: String, folderName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            withSmbContextRetry(config) { ctx ->
                val targetUrl = buildSmbChildUrl(currentDirUrl, folderName, isDir = true)
                SmbFile(targetUrl, ctx).use { f ->
                    if (!f.exists()) f.mkdir()
                }
            }
        }.recoverCatching { e ->
            throw IllegalStateException(friendlySmbError(e, config), e)
        }
    }

suspend fun smbRenameItem(config: SmbServerConfig, item: SmbEntryItem, parentDirUrl: String, newName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            withSmbContextRetry(config) { ctx ->
                val destUrl = buildSmbChildUrl(parentDirUrl, newName, isDir = item.isDirectory)
                SmbFile(item.fullUrl, ctx).use { src ->
                    SmbFile(destUrl, ctx).use { dst ->
                        src.renameTo(dst)
                    }
                }
            }
        }.recoverCatching { e ->
            throw IllegalStateException(friendlySmbError(e, config), e)
        }
    }

suspend fun smbDeleteItem(config: SmbServerConfig, item: SmbEntryItem): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            withSmbContextRetry(config) { ctx ->
                val targetUrl = if (item.isDirectory && !item.fullUrl.endsWith("/")) "${item.fullUrl}/" else item.fullUrl
                SmbFile(targetUrl, ctx).use { f -> f.delete() }
            }
        }.recoverCatching { e ->
            throw IllegalStateException(friendlySmbError(e, config), e)
        }
    }

suspend fun smbDownloadFile(
    config: SmbServerConfig,
    item: SmbEntryItem,
    destDir: File,
    overwriteExactFile: File? = null,
    onProgress: (Float) -> Unit = {}
): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
        if (!destDir.exists()) destDir.mkdirs()
        val finalFile = overwriteExactFile ?: run {
            val dot = item.name.lastIndexOf('.')
            val base = if (dot > 0) item.name.substring(0, dot) else item.name
            val ext = if (dot > 0) item.name.substring(dot) else ""
            uniqueFile(destDir, base, ext)
        }
        val partFile = File(finalFile.parentFile, "${finalFile.name}.smbpart")

        try {
            withSmbContextRetry(config) { ctx ->
                SmbFile(item.fullUrl, ctx).use { remote ->
                    val total = item.size.takeIf { it > 0L } ?: (try { remote.length() } catch (_: Exception) { 0L })
                    BufferedInputStream(remote.inputStream, 64 * 1024).use { input ->
                        BufferedOutputStream(FileOutputStream(partFile), 64 * 1024).use { output ->
                            val buf = ByteArray(64 * 1024)
                            var copied = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                copied += n
                                if (total > 0L) {
                                    onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                            output.flush()
                        }
                    }
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            finalFile
        } catch (e: Throwable) {
            try { partFile.delete() } catch (_: Exception) {}
            throw e
        }
    }.recoverCatching { e ->
        throw IllegalStateException(friendlySmbError(e, config), e)
    }
}

suspend fun smbUploadLocalFile(
    config: SmbServerConfig,
    localFile: File,
    remoteDirUrl: String,
    remoteFileName: String = localFile.name,
    onProgress: (Float) -> Unit = {}
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        withSmbContextRetry(config) { ctx ->
            val destUrl = buildSmbChildUrl(remoteDirUrl, remoteFileName, isDir = false)
            SmbFile(destUrl, ctx).use { remote ->
                val total = localFile.length().coerceAtLeast(1L)
                BufferedInputStream(FileInputStream(localFile), 64 * 1024).use { input ->
                    BufferedOutputStream(remote.outputStream, 64 * 1024).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var sent = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            sent += n
                            onProgress((sent.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                        output.flush()
                    }
                }
            }
        }
    }.recoverCatching { e ->
        throw IllegalStateException(friendlySmbError(e, config), e)
    }
}

suspend fun smbWriteTextDirect(
    config: SmbServerConfig,
    remoteFileUrl: String,
    content: String
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        withSmbContextRetry(config) { ctx ->
            SmbFile(remoteFileUrl, ctx).use { remote ->
                BufferedOutputStream(remote.outputStream, 32 * 1024).use { out ->
                    out.write(bytes)
                    out.flush()
                }
            }
        }
    }.recoverCatching { e ->
        throw IllegalStateException(friendlySmbError(e, config), e)
    }
}

// ================= Dialog Tambah / Edit Server Jaringan (SMB & HTTP) =================

@Composable
fun AddOrEditNetworkServerDialog(
    editingSmb: SmbServerConfig? = null,
    accentBlue: Color = Color(0xFF0067C0),
    onDismiss: () -> Unit,
    onSaveSmb: (SmbServerConfig) -> Unit,
    onSaveHttp: ((name: String, url: String) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var isHttpMode by remember { mutableStateOf(false) }

    // State SMB
    var smbName by remember(editingSmb) { mutableStateOf(editingSmb?.name.orEmpty()) }
    var smbHost by remember(editingSmb) { mutableStateOf(editingSmb?.host.orEmpty()) }
    var smbPort by remember(editingSmb) { mutableStateOf((editingSmb?.port ?: 445).toString()) }
    var smbShare by remember(editingSmb) { mutableStateOf(editingSmb?.sharePath.orEmpty()) }
    var isGuest by remember(editingSmb) { mutableStateOf(editingSmb?.isGuest ?: true) }
    var smbUsername by remember(editingSmb) { mutableStateOf(editingSmb?.username.orEmpty()) }
    var smbPassword by remember(editingSmb) { mutableStateOf(editingSmb?.password.orEmpty()) }
    var smbDomain by remember(editingSmb) { mutableStateOf(editingSmb?.domain.orEmpty()) }
    var allowSmb1 by remember(editingSmb) { mutableStateOf(editingSmb?.allowSmb1 ?: false) }
    var showPassword by remember { mutableStateOf(false) }

    var isTesting by remember { mutableStateOf(false) }
    var testResultMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    // State HTTP legacy
    var httpName by remember { mutableStateOf("") }
    var httpUrl by remember { mutableStateOf("https://") }

    fun buildCurrentSmbConfig(): SmbServerConfig? {
        val (host, port, share) = parseSmbHostAndShare(smbHost, smbShare, smbPort)
        if (host.isEmpty()) return null
        val defaultLabel = if (share.isNotEmpty()) "$host/$share" else host
        return SmbServerConfig(
            id = editingSmb?.id ?: System.currentTimeMillis().toString(),
            name = smbName.trim().ifEmpty { defaultLabel },
            host = host,
            port = port,
            sharePath = share,
            domain = smbDomain.trim(),
            username = if (isGuest) "" else smbUsername.trim(),
            password = if (isGuest) "" else smbPassword,
            isGuest = isGuest,
            allowSmb1 = allowSmb1
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = accentBlue, modifier = Modifier.size(22.dp))
                Text(
                    if (editingSmb != null) tr("Edit Server SMB") else tr("Tambah Server Jaringan"),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editingSmb == null && onSaveHttp != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isHttpMode,
                            onClick = { isHttpMode = false },
                            label = { Text(tr("SMB / Windows / NAS"), fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        FilterChip(
                            selected = isHttpMode,
                            onClick = { isHttpMode = true },
                            label = { Text(tr("HTTP / URL File"), fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }

                if (isHttpMode) {
                    OutlinedTextField(
                        value = httpName,
                        onValueChange = { httpName = it },
                        label = { Text(tr("Nama Server")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = httpUrl,
                        onValueChange = { httpUrl = it },
                        label = { Text(tr("URL File / HTTP / FTP")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = smbName,
                        onValueChange = { smbName = it },
                        label = { Text(tr("Nama Server")) },
                        placeholder = { Text("PC Kantor / NAS Rumah", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = smbHost,
                            onValueChange = { smbHost = it; testResultMsg = null },
                            label = { Text(tr("Host / IP Address")) },
                            placeholder = { Text("192.168.1.10 / \\\\PC\\Share", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = smbPort,
                            onValueChange = { smbPort = it.filter(Char::isDigit).take(5); testResultMsg = null },
                            label = { Text(tr("Port")) },
                            singleLine = true,
                            modifier = Modifier.width(86.dp)
                        )
                    }
                    OutlinedTextField(
                        value = smbShare,
                        onValueChange = { smbShare = it; testResultMsg = null },
                        label = { Text(tr("Share Name (opsional)")) },
                        placeholder = { Text("SharedDocs / Movies", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { isGuest = !isGuest; testResultMsg = null }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(checked = isGuest, onCheckedChange = { isGuest = it; testResultMsg = null })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Login sebagai Guest / Tanpa Password"), fontSize = 13.sp)
                    }

                    if (!isGuest) {
                        OutlinedTextField(
                            value = smbUsername,
                            onValueChange = { smbUsername = it; testResultMsg = null },
                            label = { Text(tr("Username")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = smbPassword,
                            onValueChange = { smbPassword = it; testResultMsg = null },
                            label = { Text(tr("Password")) },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = smbDomain,
                            onValueChange = { smbDomain = it; testResultMsg = null },
                            label = { Text(tr("Domain / Workgroup (opsional)")) },
                            placeholder = { Text("WORKGROUP", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { allowSmb1 = !allowSmb1; testResultMsg = null }
                            .padding(vertical = 2.dp)
                    ) {
                        Switch(checked = allowSmb1, onCheckedChange = { allowSmb1 = it; testResultMsg = null })
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(tr("Kompatibilitas SMBv1 (Router / NAS lama)"), fontSize = 12.sp)
                    }

                    // Tombol Tes Koneksi Langsung
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            enabled = !isTesting && smbHost.isNotBlank(),
                            onClick = {
                                val cfg = buildCurrentSmbConfig() ?: return@OutlinedButton
                                scope.launch {
                                    isTesting = true
                                    testResultMsg = null
                                    val res = smbTestConnection(cfg)
                                    isTesting = false
                                    res.onSuccess { count ->
                                        testResultMsg = true to "Terhubung ke ${cfg.host}! ($count item/share ditemukan)"
                                    }.onFailure { err ->
                                        testResultMsg = false to (err.message ?: "Gagal terhubung")
                                    }
                                }
                            }
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Menguji..."), fontSize = 12.sp)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Tes Koneksi"), fontSize = 12.sp)
                            }
                        }
                    }

                    testResultMsg?.let { (ok, msg) ->
                        Surface(
                            color = if (ok) Color(0xFF2E7D32).copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                msg,
                                fontSize = 11.sp,
                                color = if (ok) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isHttpMode) {
                        if (httpUrl.isNotBlank()) {
                            onSaveHttp?.invoke(httpName.trim().ifEmpty { httpUrl.trim() }, httpUrl.trim())
                        }
                    } else {
                        val cfg = buildCurrentSmbConfig()
                        if (cfg != null) onSaveSmb(cfg)
                    }
                },
                enabled = if (isHttpMode) httpUrl.isNotBlank() else smbHost.isNotBlank()
            ) {
                Text(tr("Simpan"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Batal")) }
        }
    )
}

// ================= Komponen Inline SMB Explorer Pane (Selaras dengan GoogleDriveExplorerPane) =================

@Composable
fun SmbExplorerPane(
    server: SmbServerConfig,
    localTargetDir: File,
    selectedLocalFiles: List<File>,
    cardBg: Color,
    borderColor: Color,
    accentBlue: Color,
    onOpenLocalCachedFile: (File) -> Unit,
    onDownloadedToLocal: () -> Unit,
    onEditServerConfig: (SmbServerConfig) -> Unit,
    onDeleteServerConfig: (SmbServerConfig) -> Unit,
    onClosePane: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val rootUrl = remember(server) { buildSmbDirectoryUrl(server, "") }
    val rootLabel = remember(server) {
        val sh = server.sharePath.trim('/').trim('\\')
        if (sh.isEmpty()) server.name else "${server.name} ($sh)"
    }

    var folderStack by remember(server.id, rootUrl) {
        mutableStateOf(listOf(rootLabel to rootUrl))
    }
    val currentFolder = folderStack.last()

    var items by remember(server.id) { mutableStateOf<List<SmbEntryItem>>(emptyList()) }
    var isLoading by remember(server.id) { mutableStateOf(false) }
    var errorText by remember(server.id) { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var transferProgress by remember { mutableStateOf<Float?>(null) }
    var reloadTick by remember { mutableStateOf(0) }

    var isGridView by remember { mutableStateOf(false) }
    var filterQuery by remember(currentFolder.second) { mutableStateOf("") }
    var selectedUrls by remember(currentFolder.second) { mutableStateOf<Set<String>>(emptySet()) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var rowMenuItem by remember { mutableStateOf<SmbEntryItem?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SmbEntryItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTargets by remember { mutableStateOf<List<SmbEntryItem>>(emptyList()) }

    // State untuk Remote Code/Text Preview & Edit langsung di SMB!
    var remoteEditorItem by remember { mutableStateOf<SmbEntryItem?>(null) }
    var remoteEditorContent by remember { mutableStateOf("") }
    var remoteEditorLoading by remember { mutableStateOf(false) }
    var remoteEditorStartEdit by remember { mutableStateOf(false) }

    val isAtHostShareRoot = remember(server, currentFolder.second) {
        server.sharePath.trim('/').isEmpty() && folderStack.size == 1
    }

    LaunchedEffect(server, currentFolder.second, reloadTick) {
        isLoading = true
        errorText = null
        val res = smbListDirectory(server, currentFolder.second)
        isLoading = false
        res.onSuccess { items = it }
            .onFailure {
                items = emptyList()
                errorText = it.message ?: "Gagal memuat direktori SMB"
            }
    }

    val displayedItems = remember(items, filterQuery) {
        if (filterQuery.isBlank()) items
        else items.filter { it.name.contains(filterQuery.trim(), ignoreCase = true) }
    }

    fun openRemoteCodeViewer(item: SmbEntryItem, editMode: Boolean) {
        if (item.size > 2L * 1024L * 1024L) {
            Toast.makeText(context, "File lebih dari 2 MB. Unduh ke tablet terlebih dahulu.", Toast.LENGTH_SHORT).show()
            return
        }
        remoteEditorItem = item
        remoteEditorContent = ""
        remoteEditorStartEdit = editMode
        remoteEditorLoading = true
        scope.launch {
            val cacheDir = File(context.cacheDir, "smb_cache").apply { mkdirs() }
            val tempFile = File(cacheDir, "edit_${System.currentTimeMillis()}_${item.name}")
            val res = smbDownloadFile(server, item, cacheDir, overwriteExactFile = tempFile)
            res.onSuccess { f ->
                val text = withContext(Dispatchers.IO) {
                    try { f.readText(StandardCharsets.UTF_8) } catch (_: Exception) { "" }
                }
                try { f.delete() } catch (_: Exception) {}
                remoteEditorContent = text
                remoteEditorLoading = false
            }.onFailure { err ->
                remoteEditorLoading = false
                remoteEditorItem = null
                errorText = err.message ?: "Gagal membaca file SMB"
            }
        }
    }

    fun previewOrOpenSmbFile(item: SmbEntryItem) {
        if (isCodeOrPlainTextName(item.name) && item.size <= 2L * 1024L * 1024L) {
            openRemoteCodeViewer(item, editMode = false)
            return
        }
        scope.launch {
            statusText = "Membuka ${item.name}..."
            transferProgress = 0f
            val cacheDir = File(context.cacheDir, "smb_cache").apply { mkdirs() }
            val targetCacheFile = File(cacheDir, item.name)
            val res = smbDownloadFile(server, item, cacheDir, overwriteExactFile = targetCacheFile) { p ->
                transferProgress = p
            }
            statusText = null
            transferProgress = null
            res.onSuccess { cached ->
                onOpenLocalCachedFile(cached)
            }.onFailure { err ->
                errorText = err.message ?: "Gagal membuka file SMB"
            }
        }
    }

    fun downloadSmbItemsToTablet(targets: List<SmbEntryItem>) {
        val filesOnly = targets.filter { !it.isDirectory }
        if (filesOnly.isEmpty()) {
            Toast.makeText(context, "Pilih file (bukan share/folder) untuk diunduh", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            var okCount = 0
            filesOnly.forEachIndexed { idx, item ->
                statusText = "Mengunduh (${idx + 1}/${filesOnly.size}) ${item.name}..."
                transferProgress = 0f
                val res = smbDownloadFile(server, item, localTargetDir) { p -> transferProgress = p }
                if (res.isSuccess) okCount++ else errorText = res.exceptionOrNull()?.message
            }
            statusText = null
            transferProgress = null
            selectedUrls = emptySet()
            if (okCount > 0) {
                Toast.makeText(
                    context,
                    "$okCount file disimpan ke ${localTargetDir.name}",
                    Toast.LENGTH_SHORT
                ).show()
                onDownloadedToLocal()
            }
        }
    }

    fun uploadSelectedLocalFiles() {
        if (isAtHostShareRoot) {
            Toast.makeText(context, "Buka salah satu folder Share dulu sebelum mengunggah file.", Toast.LENGTH_SHORT).show()
            return
        }
        val localFiles = selectedLocalFiles.filter { it.isFile }
        if (localFiles.isEmpty()) {
            Toast.makeText(context, tr("Pilih 1 file lokal di Storage dulu sebelum Upload"), Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            var okCount = 0
            localFiles.forEachIndexed { idx, f ->
                statusText = "Mengunggah (${idx + 1}/${localFiles.size}) ${f.name}..."
                transferProgress = 0f
                val res = smbUploadLocalFile(server, f, currentFolder.second) { p -> transferProgress = p }
                if (res.isSuccess) okCount++ else errorText = res.exceptionOrNull()?.message
            }
            statusText = null
            transferProgress = null
            if (okCount > 0) {
                Toast.makeText(context, "$okCount file berhasil diunggah ke ${server.name}", Toast.LENGTH_SHORT).show()
                reloadTick++
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. Toolbar SMB Inline Explorer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (folderStack.size > 1) {
                IconButton(
                    onClick = { folderStack = folderStack.dropLast(1) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Naik"), modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            Icon(Icons.Rounded.Dns, contentDescription = null, tint = accentBlue, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))

            // Breadcrumbs SMB
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                folderStack.forEachIndexed { idx, pair ->
                    if (idx > 0) {
                        Text(" › ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    }
                    Text(
                        text = pair.first,
                        fontSize = 12.sp,
                        fontWeight = if (idx == folderStack.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (idx == folderStack.lastIndex) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                if (idx < folderStack.lastIndex) folderStack = folderStack.take(idx + 1)
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            // Filter Cepat
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.width(155.dp).height(30.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                    Spacer(modifier = Modifier.width(4.dp))
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(accentBlue),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (filterQuery.isEmpty()) {
                                Text(tr("Filter di folder ini..."), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), maxLines = 1)
                            }
                            inner()
                        }
                    )
                    if (filterQuery.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp).clickable { filterQuery = "" },
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            if (selectedUrls.isNotEmpty()) {
                val chosenItems = items.filter { it.fullUrl in selectedUrls }
                IconButton(
                    onClick = { downloadSmbItemsToTablet(chosenItems) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = tr("Unduh ke Tablet"), tint = accentBlue, modifier = Modifier.size(18.dp))
                }
                if (!isAtHostShareRoot) {
                    IconButton(
                        onClick = { deleteTargets = chosenItems },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Delete"), tint = Color(0xFFE53935), modifier = Modifier.size(18.dp))
                    }
                }
            }

            IconButton(onClick = { reloadTick++ }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh"), modifier = Modifier.size(18.dp))
            }
            if (!isAtHostShareRoot) {
                IconButton(
                    onClick = { newFolderName = ""; showNewFolderDialog = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = tr("Folder Baru"), modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = { isGridView = !isGridView }, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = tr("Ubah tampilan"),
                    modifier = Modifier.size(18.dp)
                )
            }

            Box {
                IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = tr("Menu lainnya"), modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                    if (!isAtHostShareRoot) {
                        val localFilesCount = selectedLocalFiles.count { it.isFile }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (localFilesCount == 1) "Upload '${selectedLocalFiles.first { it.isFile }.name}'"
                                    else if (localFilesCount > 1) "Upload $localFilesCount File Terpilih"
                                    else tr("Unggah File Terpilih"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showOverflowMenu = false
                                uploadSelectedLocalFiles()
                            }
                        )
                    }
                    if (displayedItems.isNotEmpty() && !isAtHostShareRoot) {
                        DropdownMenuItem(
                            text = { Text(if (selectedUrls.size == displayedItems.size) tr("Select none") else tr("Select all")) },
                            leadingIcon = { Icon(Icons.Rounded.SelectAll, null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showOverflowMenu = false
                                selectedUrls = if (selectedUrls.size == displayedItems.size) emptySet()
                                else displayedItems.map { it.fullUrl }.toSet()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(tr("Pengaturan Server")) },
                        leadingIcon = { Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showOverflowMenu = false
                            onEditServerConfig(server)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Putuskan / Tutup SMB")) },
                        leadingIcon = { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showOverflowMenu = false
                            onClosePane()
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(tr("Hapus Server"), color = Color(0xFFE53935)) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFE53935), modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showOverflowMenu = false
                            onDeleteServerConfig(server)
                        }
                    )
                }
            }
        }

        // Info Tujuan Unduhan & Status Transfer
        if (statusText != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentBlue.copy(alpha = 0.08f))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = accentBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(statusText!!, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    transferProgress?.let { p ->
                        Text("${(p * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentBlue)
                    }
                }
                transferProgress?.let { p ->
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { p },
                        color = accentBlue,
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                    )
                }
            }
        }

        if (errorText != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        errorText!!,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onEditServerConfig(server) }) {
                        Text(tr("Pengaturan Server"), fontSize = 11.sp)
                    }
                }
            }
        }

        // 2. Daftar Item / Share SMB
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accentBlue)
                }
            } else if (displayedItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            tr("Folder SMB kosong"),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 145.dp),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(displayedItems, key = { it.fullUrl }) { item ->
                        val isSelected = item.fullUrl in selectedUrls
                        Surface(
                            color = if (isSelected) accentBlue.copy(alpha = 0.14f) else cardBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isSelected) accentBlue else borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (selectedUrls.isNotEmpty()) {
                                        selectedUrls = if (isSelected) selectedUrls - item.fullUrl else selectedUrls + item.fullUrl
                                    } else if (item.isDirectory) {
                                        folderStack = folderStack + (item.name to item.fullUrl)
                                    } else {
                                        previewOrOpenSmbFile(item)
                                    }
                                }
                        ) {
                            Box(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    SmbItemIcon(item, sizeDp = 42, accentBlue = accentBlue)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        item.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        when {
                                            item.isShare -> "SMB Share"
                                            item.isDirectory -> "Folder"
                                            else -> formatSize(item.size)
                                        },
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        maxLines = 1
                                    )
                                }
                                if (!item.isShare) {
                                    Box(modifier = Modifier.align(Alignment.TopEnd)) {
                                        IconButton(
                                            onClick = { rowMenuItem = item },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.MoreVert,
                                                contentDescription = tr("Opsi"),
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(displayedItems, key = { it.fullUrl }) { item ->
                        val isSelected = item.fullUrl in selectedUrls
                        Surface(
                            color = if (isSelected) accentBlue.copy(alpha = 0.14f) else cardBg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isSelected) accentBlue else borderColor.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (selectedUrls.isNotEmpty()) {
                                        selectedUrls = if (isSelected) selectedUrls - item.fullUrl else selectedUrls + item.fullUrl
                                    } else if (item.isDirectory) {
                                        folderStack = folderStack + (item.name to item.fullUrl)
                                    } else {
                                        previewOrOpenSmbFile(item)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!item.isShare) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedUrls = if (checked) selectedUrls + item.fullUrl else selectedUrls - item.fullUrl
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                SmbItemIcon(item, sizeDp = 24, accentBlue = accentBlue)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = buildString {
                                        append(
                                            when {
                                                item.isShare -> "Network Share"
                                                item.isDirectory -> "Folder"
                                                else -> formatSize(item.size)
                                            }
                                        )
                                        if (item.lastModified > 0L) {
                                            append("  ·  ")
                                            append(
                                                try {
                                                    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(item.lastModified))
                                                } catch (_: Exception) { "" }
                                            )
                                        }
                                    }
                                    Text(
                                        meta,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        maxLines = 1
                                    )
                                }

                                if (!item.isDirectory) {
                                    if (isCodeOrPlainTextName(item.name)) {
                                        IconButton(
                                            onClick = { openRemoteCodeViewer(item, editMode = true) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Code,
                                                contentDescription = tr("Edit Kode / Teks"),
                                                tint = accentBlue,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { downloadSmbItemsToTablet(listOf(item)) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = tr("Unduh ke Tablet"),
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                if (!item.isShare) {
                                    IconButton(
                                        onClick = { rowMenuItem = item },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.MoreVert,
                                            contentDescription = tr("Opsi"),
                                            modifier = Modifier.size(17.dp),
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Footer Bar Status SMB
        HorizontalDivider(color = borderColor)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBg)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${displayedItems.size} item  ·  ${server.displayEndpoint}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Download → ${localTargetDir.name}",
                fontSize = 11.sp,
                color = accentBlue,
                fontWeight = FontWeight.Medium
            )
        }
    }

    // Context Dialog Opsi Per-Item
    rowMenuItem?.let { target ->
        AlertDialog(
            onDismissRequest = { rowMenuItem = null },
            title = { Text(target.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (target.isDirectory) {
                        TextButton(
                            onClick = {
                                rowMenuItem = null
                                folderStack = folderStack + (target.name to target.fullUrl)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("Open"), modifier = Modifier.weight(1f))
                        }
                    } else {
                        TextButton(
                            onClick = {
                                rowMenuItem = null
                                previewOrOpenSmbFile(target)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Visibility, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("Buka / Pratinjau"), modifier = Modifier.weight(1f))
                        }
                        if (isCodeOrPlainTextName(target.name)) {
                            TextButton(
                                onClick = {
                                    rowMenuItem = null
                                    openRemoteCodeViewer(target, editMode = true)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Code, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(tr("Edit Kode / Teks"), modifier = Modifier.weight(1f))
                            }
                        }
                        TextButton(
                            onClick = {
                                rowMenuItem = null
                                downloadSmbItemsToTablet(listOf(target))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${tr("Unduh ke Tablet")} (${localTargetDir.name})", modifier = Modifier.weight(1f))
                        }
                    }
                    TextButton(
                        onClick = {
                            rowMenuItem = null
                            renameTarget = target
                            renameText = target.name
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.DriveFileRenameOutline, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("Rename"), modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            rowMenuItem = null
                            deleteTargets = listOf(target)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFE53935), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("Delete"), color = Color(0xFFE53935), modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { rowMenuItem = null }) { Text(tr("Tutup")) }
            }
        )
    }

    // Dialog Folder Baru SMB
    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(tr("Folder Baru")) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text(tr("Folder Baru")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = isValidFileName(newFolderName.trim()),
                    onClick = {
                        val name = newFolderName.trim()
                        showNewFolderDialog = false
                        scope.launch {
                            statusText = "Membuat folder '$name'..."
                            val res = smbCreateFolder(server, currentFolder.second, name)
                            statusText = null
                            res.onSuccess { reloadTick++ }
                                .onFailure { errorText = it.message ?: "Gagal membuat folder" }
                        }
                    }
                ) { Text(tr("Simpan")) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text(tr("Batal")) }
            }
        )
    }

    // Dialog Rename SMB
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(tr("Rename")) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = isValidFileName(renameText.trim()) && renameText.trim() != target.name,
                    onClick = {
                        val updatedName = renameText.trim()
                        renameTarget = null
                        scope.launch {
                            statusText = "Mengubah nama menjadi '$updatedName'..."
                            val res = smbRenameItem(server, target, currentFolder.second, updatedName)
                            statusText = null
                            res.onSuccess { reloadTick++ }
                                .onFailure { errorText = it.message ?: "Gagal mengubah nama" }
                        }
                    }
                ) { Text(tr("Simpan")) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(tr("Batal")) }
            }
        )
    }

    // Dialog Konfirmasi Hapus SMB
    if (deleteTargets.isNotEmpty()) {
        val targets = deleteTargets
        AlertDialog(
            onDismissRequest = { deleteTargets = emptyList() },
            title = { Text(tr("Delete")) },
            text = {
                Text(
                    if (targets.size == 1) "Hapus permanen '${targets.first().name}' dari server SMB ${server.name}?"
                    else "Hapus permanen ${targets.size} item dari server SMB ${server.name}?",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    onClick = {
                        deleteTargets = emptyList()
                        scope.launch {
                            targets.forEachIndexed { idx, t ->
                                statusText = "Menghapus (${idx + 1}/${targets.size}) ${t.name}..."
                                val res = smbDeleteItem(server, t)
                                if (res.isFailure) errorText = res.exceptionOrNull()?.message
                            }
                            statusText = null
                            selectedUrls = emptySet()
                            reloadTick++
                        }
                    }
                ) { Text(tr("Delete"), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = emptyList() }) { Text(tr("Batal")) }
            }
        )
    }

    // Remote Code & Text Viewer/Editor langsung menulis balik ke Server SMB!
    remoteEditorItem?.let { item ->
        CodeEditorDialog(
            fileName = item.name,
            initialContent = remoteEditorContent,
            isLoading = remoteEditorLoading,
            cardBg = cardBg,
            borderColor = borderColor,
            accentBlue = accentBlue,
            subtitleBadge = "SMB · ${server.name}",
            startInEditMode = remoteEditorStartEdit,
            onDismiss = { remoteEditorItem = null },
            onSave = { updatedContent ->
                val res = smbWriteTextDirect(server, item.fullUrl, updatedContent)
                if (res.isSuccess) {
                    reloadTick++
                    true to "Tersimpan langsung ke SMB (${server.name})"
                } else {
                    false to (res.exceptionOrNull()?.message ?: "Gagal menyimpan ke SMB")
                }
            }
        )
    }
}

@Composable
private fun SmbItemIcon(item: SmbEntryItem, sizeDp: Int, accentBlue: Color) {
    val ext = item.name.substringAfterLast('.', "").lowercase()
    val (icon, tint) = when {
        item.isShare -> Icons.Rounded.FolderShared to accentBlue
        item.isDirectory -> Icons.Rounded.Folder to Color(0xFFFFB300)
        isCodeOrPlainTextName(item.name) -> Icons.Rounded.Code to Color(0xFF00897B)
        ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg") -> Icons.Rounded.Image to Color(0xFF26A69A)
        ext in setOf("mp4", "mkv", "avi", "mov", "webm") -> Icons.Rounded.Movie to Color(0xFF7E57C2)
        ext in setOf("mp3", "wav", "m4a", "flac", "ogg") -> Icons.Rounded.AudioFile to Color(0xFFEC407A)
        ext == "pdf" -> Icons.Rounded.PictureAsPdf to Color(0xFFE53935)
        ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Rounded.FolderZip to Color(0xFF8D6E63)
        ext == "apk" -> Icons.Rounded.Android to Color(0xFF43A047)
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile to Color(0xFF78909C)
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(sizeDp.dp))
}

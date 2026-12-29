package com.firdian.winfilemanager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Base64
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class WifiServerState(
    val running: Boolean = false,
    val url: String = "",
    val port: Int = 8080,
    val rootDir: File? = null,
    val readOnly: Boolean = false,
    val passwordEnabled: Boolean = false,
    val requestsServed: Int = 0,
    val lastEvent: String = ""
)

/** Mendapatkan alamat IPv4 LAN/Wi-Fi/Hotspot perangkat saat ini. */
fun getLocalIpv4Addresses(): List<String> {
    val result = mutableListOf<String>()
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            val name = intf.name.lowercase()
            val addrs = intf.inetAddresses
            for (addr in addrs) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val ip = addr.hostAddress ?: continue
                    // Prioritaskan wlan / ap / eth / rndis
                    if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("eth")) {
                        result.add(0, ip)
                    } else {
                        result.add(ip)
                    }
                }
            }
        }
    } catch (_: Exception) {
    }
    return result.distinct()
}

/**
 * Server HTTP/1.1 lokal ringan tanpa dependensi eksternal.
 * Mendukung browse folder, download streaming, upload multipart, buat folder, hapus,
 * mode read-only, proteksi HTTP Basic Auth, dan validasi path-traversal kanonis.
 */
object WifiFileServerManager {
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val executor = Executors.newCachedThreadPool()
    private val isRunningFlag = AtomicBoolean(false)
    private val requestCounter = AtomicInteger(0)

    private var currentRoot: File? = null
    private var currentPort: Int = 8080
    private var currentReadOnly: Boolean = false
    private var currentPassword: String = ""
    private var currentUrl: String = ""
    private var lastEventText: String = ""

    var onStateChanged: ((WifiServerState) -> Unit)? = null

    fun currentState(): WifiServerState = WifiServerState(
        running = isRunningFlag.get(),
        url = currentUrl,
        port = currentPort,
        rootDir = currentRoot,
        readOnly = currentReadOnly,
        passwordEnabled = currentPassword.isNotEmpty(),
        requestsServed = requestCounter.get(),
        lastEvent = lastEventText
    )

    private fun emitState(event: String? = null) {
        if (event != null) lastEventText = event
        onStateChanged?.invoke(currentState())
    }

    @Synchronized
    fun start(rootDir: File, preferredPort: Int = 8080, readOnly: Boolean = false, password: String = ""): Result<WifiServerState> {
        stop()
        if (!rootDir.exists() || !rootDir.isDirectory) {
            return Result.failure(IllegalArgumentException("Folder server tidak valid"))
        }
        val socket = tryBind(preferredPort)
            ?: return Result.failure(IllegalStateException("Port $preferredPort tidak tersedia"))

        currentRoot = rootDir.canonicalFile
        currentPort = socket.localPort
        currentReadOnly = readOnly
        currentPassword = password.trim()
        requestCounter.set(0)

        val ip = getLocalIpv4Addresses().firstOrNull() ?: "127.0.0.1"
        currentUrl = "http://$ip:$currentPort"
        serverSocket = socket
        isRunningFlag.set(true)

        acceptThread = Thread {
            while (isRunningFlag.get()) {
                try {
                    val client = socket.accept()
                    client.soTimeout = 60_000
                    executor.execute { handleClient(client) }
                } catch (_: Exception) {
                    if (!isRunningFlag.get()) break
                }
            }
        }.apply {
            isDaemon = true
            name = "FinManager-WifiServer"
            start()
        }

        emitState("Server aktif di $currentUrl")
        return Result.success(currentState())
    }

    @Synchronized
    fun stop() {
        isRunningFlag.set(false)
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        acceptThread = null
        currentUrl = ""
        emitState("Server dihentikan")
    }

    private fun tryBind(preferred: Int): ServerSocket? {
        val candidates = listOf(preferred, 8080, 8081, 8888, 9090, 0).distinct()
        for (p in candidates) {
            try {
                return ServerSocket(p).apply { reuseAddress = true }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun safeResolve(relPath: String): File? {
        val root = currentRoot ?: return null
        val cleaned = relPath.replace('\\', '/').trimStart('/')
        return try {
            val candidate = if (cleaned.isEmpty()) root else File(root, cleaned)
            val canon = candidate.canonicalFile
            val rootPath = root.canonicalPath
            if (canon.path == rootPath || canon.path.startsWith(rootPath + File.separator)) canon else null
        } catch (_: Exception) {
            null
        }
    }

    private fun readLineAscii(ins: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        while (true) {
            val b = ins.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            if (baos.size() > 16_384) break
        }
        return baos.toString("UTF-8")
    }

    private fun checkBasicAuth(headers: Map<String, String>): Boolean {
        val pwd = currentPassword
        if (pwd.isEmpty()) return true
        val auth = headers["authorization"] ?: return false
        if (!auth.startsWith("Basic ", ignoreCase = true)) return false
        return try {
            val decoded = String(Base64.decode(auth.substring(6).trim(), Base64.DEFAULT), Charsets.UTF_8)
            val passPart = decoded.substringAfter(':', "")
            passPart == pwd
        } catch (_: Exception) {
            false
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { pair ->
            val k = pair.substringBefore('=')
            val v = pair.substringAfter('=', "")
            try {
                map[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8")
            } catch (_: Exception) {
            }
        }
        return map
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                val ins = BufferedInputStream(s.getInputStream(), 32 * 1024)
                val out = BufferedOutputStream(s.getOutputStream(), 32 * 1024)

                val requestLine = readLineAscii(ins) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val fullTarget = parts[1]
                val rawPath = fullTarget.substringBefore('?')
                val query = parseQuery(fullTarget.substringAfter('?', ""))

                val headers = HashMap<String, String>()
                while (true) {
                    val line = readLineAscii(ins) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase(Locale.US)] = line.substring(idx + 1).trim()
                    }
                }

                if (!checkBasicAuth(headers)) {
                    sendUnauthorized(out)
                    return
                }

                requestCounter.incrementAndGet()
                val reqPath = try { URLDecoder.decode(rawPath, "UTF-8") } catch (_: Exception) { rawPath }

                when {
                    method == "GET" && (reqPath == "/" || reqPath == "/browse") -> {
                        val rel = query["path"].orEmpty()
                        val target = safeResolve(rel)
                        if (target == null || !target.exists()) {
                            sendText(out, 404, "Not Found", "Folder tidak ditemukan.")
                        } else if (target.isFile) {
                            sendFileDownload(out, target)
                        } else {
                            sendDirectoryHtml(out, target, rel, query["msg"])
                            emitState("GET $rel")
                        }
                    }
                    method == "GET" && reqPath == "/download" -> {
                        val rel = query["path"].orEmpty()
                        val target = safeResolve(rel)
                        if (target == null || !target.isFile) {
                            sendText(out, 404, "Not Found", "File tidak ditemukan.")
                        } else {
                            sendFileDownload(out, target)
                            emitState("Unduh: ${target.name}")
                        }
                    }
                    method == "POST" && reqPath == "/upload" -> {
                        if (currentReadOnly) {
                            sendText(out, 403, "Forbidden", "Server dalam mode read-only.")
                            return
                        }
                        val rel = query["path"].orEmpty()
                        val targetDir = safeResolve(rel)
                        if (targetDir == null || !targetDir.isDirectory) {
                            sendText(out, 400, "Bad Request", "Folder tujuan tidak valid.")
                            return
                        }
                        val contentType = headers["content-type"].orEmpty()
                        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                        val boundary = extractBoundary(contentType)
                        if (boundary == null || contentLength <= 0L) {
                            sendRedirect(out, "/browse?path=${enc(rel)}&msg=${enc("Upload gagal: format tidak didukung")}")
                            return
                        }
                        val uploaded = handleMultipartUpload(ins, contentLength, boundary, targetDir)
                        emitState("Upload: $uploaded file")
                        sendRedirect(out, "/browse?path=${enc(rel)}&msg=${enc("$uploaded file berhasil diunggah")}")
                    }
                    method == "POST" && reqPath == "/mkdir" -> {
                        if (currentReadOnly) {
                            sendText(out, 403, "Forbidden", "Server dalam mode read-only.")
                            return
                        }
                        val bodyLen = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
                        val body = readExactBytes(ins, bodyLen).toString(Charsets.UTF_8)
                        val form = parseQuery(body)
                        val rel = form["path"].orEmpty()
                        val name = form["name"].orEmpty().trim()
                        val dir = safeResolve(rel)
                        val msg = if (dir != null && dir.isDirectory && isValidFileName(name)) {
                            val nf = File(dir, name)
                            when {
                                nf.exists() -> "Folder \"$name\" sudah ada"
                                nf.mkdir() -> { emitState("Buat folder: $name"); "Folder \"$name\" dibuat" }
                                else -> "Gagal membuat folder"
                            }
                        } else "Nama folder tidak valid"
                        sendRedirect(out, "/browse?path=${enc(rel)}&msg=${enc(msg)}")
                    }
                    method == "POST" && reqPath == "/delete" -> {
                        if (currentReadOnly) {
                            sendText(out, 403, "Forbidden", "Server dalam mode read-only.")
                            return
                        }
                        val bodyLen = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
                        val body = readExactBytes(ins, bodyLen).toString(Charsets.UTF_8)
                        val form = parseQuery(body)
                        val rel = form["path"].orEmpty()
                        val parentRel = form["parent"].orEmpty()
                        val target = safeResolve(rel)
                        val root = currentRoot
                        val msg = if (target != null && root != null && target.canonicalPath != root.canonicalPath && target.exists()) {
                            val n = target.name
                            val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
                            if (ok) { emitState("Hapus: $n"); "\"$n\" dihapus" } else "Gagal menghapus \"$n\""
                        } else "Target tidak valid"
                        sendRedirect(out, "/browse?path=${enc(parentRel)}&msg=${enc(msg)}")
                    }
                    else -> sendText(out, 404, "Not Found", "Halaman tidak ditemukan.")
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun extractBoundary(contentType: String): String? {
        val idx = contentType.indexOf("boundary=", ignoreCase = true)
        if (idx < 0) return null
        return contentType.substring(idx + 9).substringBefore(';').trim().trim('"').takeIf { it.isNotEmpty() }
    }

    private fun readExactBytes(ins: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var off = 0
        while (off < count) {
            val r = ins.read(out, off, count - off)
            if (r == -1) break
            off += r
        }
        return if (off == count) out else out.copyOf(off)
    }

    /**
     * Streaming multipart/form-data parser untuk mengunggah file besar langsung ke disk tanpa OOM.
     */
    private fun handleMultipartUpload(ins: InputStream, contentLength: Long, boundary: String, targetDir: File): Int {
        val limited = LimitedInputStream(ins, contentLength)
        val boundaryBytes = "--$boundary".toByteArray(Charsets.ISO_8859_1)
        val crlfBoundary = "\r\n--$boundary".toByteArray(Charsets.ISO_8859_1)
        var savedCount = 0

        // Baca preamble hingga boundary pertama
        if (!skipUntil(limited, boundaryBytes)) return 0

        while (true) {
            val b1 = limited.read()
            val b2 = limited.read()
            if (b1 == -1 || b2 == -1) break
            if (b1 == '-'.code && b2 == '-'.code) break // Closing boundary
            // Lewati \r\n setelah boundary
            if (!(b1 == '\r'.code && b2 == '\n'.code)) {
                readLineAscii(limited)
            }

            // Baca header part
            var disposition = ""
            while (true) {
                val line = readLineAscii(limited) ?: return savedCount
                if (line.isEmpty()) break
                if (line.startsWith("Content-Disposition:", ignoreCase = true)) {
                    disposition = line
                }
            }

            val rawFileName = extractQuotedAttr(disposition, "filename")
            if (!rawFileName.isNullOrBlank()) {
                val cleanName = sanitizeDroppedName(rawFileName.substringAfterLast('/').substringAfterLast('\\'))
                val dot = cleanName.lastIndexOf('.')
                val dest = uniqueFile(
                    targetDir,
                    if (dot > 0) cleanName.substring(0, dot) else cleanName,
                    if (dot > 0) cleanName.substring(dot) else ""
                )
                val ok = try {
                    FileOutputStream(dest).use { fos ->
                        copyUntilBoundary(limited, crlfBoundary, fos)
                    }
                    true
                } catch (_: Exception) {
                    dest.delete()
                    false
                }
                if (ok) savedCount++
            } else {
                copyUntilBoundary(limited, crlfBoundary, null)
            }
        }
        return savedCount
    }

    private fun extractQuotedAttr(header: String, attr: String): String? {
        val needle = "$attr=\""
        val idx = header.indexOf(needle, ignoreCase = true)
        if (idx < 0) return null
        val start = idx + needle.length
        val end = header.indexOf('"', start)
        return if (end > start) header.substring(start, end) else null
    }

    private fun skipUntil(ins: InputStream, pattern: ByteArray): Boolean {
        var matched = 0
        while (true) {
            val b = ins.read()
            if (b == -1) return false
            if (b.toByte() == pattern[matched]) {
                matched++
                if (matched == pattern.size) return true
            } else {
                matched = if (b.toByte() == pattern[0]) 1 else 0
            }
        }
    }

    private fun copyUntilBoundary(ins: InputStream, boundary: ByteArray, out: OutputStream?) {
        val buf = ByteArray(16 * 1024)
        var pending = ByteArray(0)
        val bLen = boundary.size
        while (true) {
            val read = ins.read(buf)
            if (read == -1) {
                if (pending.isNotEmpty()) out?.write(pending)
                return
            }
            val combined = if (pending.isEmpty()) {
                buf.copyOf(read)
            } else {
                ByteArray(pending.size + read).also {
                    System.arraycopy(pending, 0, it, 0, pending.size)
                    System.arraycopy(buf, 0, it, pending.size, read)
                }
            }
            val foundAt = indexOfBytes(combined, boundary)
            if (foundAt >= 0) {
                if (foundAt > 0) out?.write(combined, 0, foundAt)
                // Push back tidak perlu karena kita hanya proses sampai akhir stream/limit;
                // gunakan pushback reader sederhana bila multi-file:
                val leftoverStart = foundAt + bLen
                if (leftoverStart < combined.size && ins is LimitedInputStream) {
                    ins.unread(combined, leftoverStart, combined.size - leftoverStart)
                }
                return
            } else {
                val safeLen = (combined.size - (bLen - 1)).coerceAtLeast(0)
                if (safeLen > 0) out?.write(combined, 0, safeLen)
                pending = combined.copyOfRange(safeLen, combined.size)
            }
        }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private class LimitedInputStream(private val delegate: InputStream, private var remaining: Long) : InputStream() {
        private var pushback: ByteArray = ByteArray(0)
        private var pbPos = 0

        fun unread(data: ByteArray, offset: Int, length: Int) {
            val remPb = pushback.size - pbPos
            val next = ByteArray(length + remPb)
            System.arraycopy(data, offset, next, 0, length)
            if (remPb > 0) System.arraycopy(pushback, pbPos, next, length, remPb)
            pushback = next
            pbPos = 0
        }

        override fun read(): Int {
            if (pbPos < pushback.size) return pushback[pbPos++].toInt() and 0xFF
            if (remaining <= 0) return -1
            val v = delegate.read()
            if (v != -1) remaining--
            return v
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pbPos < pushback.size) {
                val n = minOf(len, pushback.size - pbPos)
                System.arraycopy(pushback, pbPos, b, off, n)
                pbPos += n
                return n
            }
            if (remaining <= 0) return -1
            val toRead = minOf(len.toLong(), remaining).toInt()
            val n = delegate.read(b, off, toRead)
            if (n > 0) remaining -= n
            return n
        }
    }

    private fun sendUnauthorized(out: OutputStream) {
        val body = "Autentikasi diperlukan.".toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 401 Unauthorized\r\n")
            append("WWW-Authenticate: Basic realm=\"FinManager Wi-Fi Server\"\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        out.write(header); out.write(body); out.flush()
    }

    private fun sendRedirect(out: OutputStream, location: String) {
        val header = "HTTP/1.1 303 See Other\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun sendText(out: OutputStream, code: Int, reason: String, text: String) {
        val body = text.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8)); out.write(body); out.flush()
    }

    private fun sendFileDownload(out: OutputStream, file: File) {
        val ext = file.extension.lowercase(Locale.US)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        val encodedName = enc(file.name)
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mime\r\n")
            append("Content-Length: ${file.length()}\r\n")
            append("Content-Disposition: attachment; filename*=UTF-8''$encodedName\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        out.write(header)
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32 * 1024)
            var r: Int
            while (fis.read(buf).also { r = it } != -1) {
                out.write(buf, 0, r)
            }
        }
        out.flush()
    }

    private fun sendDirectoryHtml(out: OutputStream, dir: File, relPath: String, message: String?) {
        val cleanRel = relPath.replace('\\', '/').trim('/')
        val children = (dir.listFiles()?.toList() ?: emptyList())
            .filter { !it.name.equals(".FinManagerRecycleBin", ignoreCase = true) }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase(Locale.getDefault()) }))
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        val parentRel = if (cleanRel.contains('/')) cleanRel.substringBeforeLast('/') else ""

        val html = buildString {
            append("<!DOCTYPE html><html lang='id'><head><meta charset='utf-8'>")
            append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
            append("<title>FinManager — /${esc(cleanRel)}</title>")
            append("<style>")
            append("body{font-family:system-ui,-apple-system,sans-serif;margin:0;background:#f4f6f9;color:#1a1a1a;}")
            append("header{background:#0067c0;color:#fff;padding:14px 20px;display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;}")
            append("header h1{margin:0;font-size:18px;}main{max-width:960px;margin:18px auto;padding:0 16px;}")
            append(".card{background:#fff;border:1px solid #e1e5eb;border-radius:10px;padding:14px 16px;margin-bottom:14px;box-shadow:0 1px 3px rgba(0,0,0,.04);}")
            append(".msg{background:#e3f2fd;color:#0d47a1;border-color:#90caf9;font-size:13px;}")
            append("table{width:100%;border-collapse:collapse;}th,td{padding:10px 8px;text-align:left;border-bottom:1px solid #edf0f5;font-size:14px;}")
            append("th{font-size:12px;color:#5f6b7a;font-weight:600;}a{color:#0067c0;text-decoration:none;}a:hover{text-decoration:underline;}")
            append(".row-actions{display:flex;gap:8px;align-items:center;flex-wrap:wrap;}")
            append("button,.btn{background:#0067c0;color:#fff;border:none;border-radius:6px;padding:7px 12px;font-size:13px;cursor:pointer;}")
            append(".btn-del{background:#e53935;padding:4px 9px;font-size:12px;}input[type=text],input[type=file]{padding:6px 8px;border:1px solid #cbd2d9;border-radius:6px;font-size:13px;}")
            append("@media(prefers-color-scheme:dark){body{background:#181818;color:#eee;}.card{background:#242424;border-color:#383838;}th,td{border-color:#333;}th{color:#aaa;}a{color:#60cdff;}.msg{background:#1e3a5f;color:#d6e9ff;border-color:#2b5482;}input[type=text]{background:#1e1e1e;color:#eee;border-color:#444;}}")
            append("</style></head><body>")
            append("<header><h1>FinManager Wi-Fi Transfer</h1><span>${if (currentReadOnly) "Mode Read-Only" else "Upload & Download Aktif"}</span></header>")
            append("<main>")
            if (!message.isNullOrBlank()) {
                append("<div class='card msg'>${esc(message)}</div>")
            }
            append("<div class='card'><strong>Path:</strong> /${esc(cleanRel)}")
            if (cleanRel.isNotEmpty()) {
                append(" &nbsp;·&nbsp; <a href='/browse?path=${enc(parentRel)}'>⬆ Naik satu folder</a>")
            }
            append("</div>")

            if (!currentReadOnly) {
                append("<div class='card row-actions'>")
                append("<form method='post' action='/upload?path=${enc(cleanRel)}' enctype='multipart/form-data' class='row-actions'>")
                append("<input type='file' name='file' multiple required>")
                append("<button type='submit'>Upload File</button></form>")
                append("<form method='post' action='/mkdir' class='row-actions'>")
                append("<input type='hidden' name='path' value='${esc(cleanRel)}'>")
                append("<input type='text' name='name' placeholder='Nama folder baru' required>")
                append("<button type='submit'>Buat Folder</button></form>")
                append("</div>")
            }

            append("<div class='card'><table><thead><tr><th>Nama</th><th>Ukuran</th><th>Diubah</th><th>Aksi</th></tr></thead><tbody>")
            if (children.isEmpty()) {
                append("<tr><td colspan='4' style='text-align:center;color:#888;'>Folder kosong</td></tr>")
            } else {
                for (f in children) {
                    val childRel = if (cleanRel.isEmpty()) f.name else "$cleanRel/${f.name}"
                    val link = if (f.isDirectory) "/browse?path=${enc(childRel)}" else "/download?path=${enc(childRel)}"
                    val icon = if (f.isDirectory) "📁" else "📄"
                    append("<tr>")
                    append("<td>$icon <a href='$link'>${esc(f.name)}</a></td>")
                    append("<td>${if (f.isDirectory) "-" else formatSize(f.length())}</td>")
                    append("<td>${df.format(Date(f.lastModified()))}</td>")
                    append("<td class='row-actions'>")
                    if (!f.isDirectory) append("<a href='/download?path=${enc(childRel)}'>Unduh</a>")
                    if (!currentReadOnly) {
                        append("<form method='post' action='/delete' onsubmit=\"return confirm('Hapus ${escJs(f.name)}?')\" style='margin:0;'>")
                        append("<input type='hidden' name='path' value='${esc(childRel)}'>")
                        append("<input type='hidden' name='parent' value='${esc(cleanRel)}'>")
                        append("<button type='submit' class='btn-del'>Hapus</button></form>")
                    }
                    append("</td></tr>")
                }
            }
            append("</tbody></table></div></main></body></html>")
        }

        val body = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8)); out.write(body); out.flush()
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")
    private fun escJs(s: String): String = esc(s.replace("\\", "\\\\").replace("'", "\\'"))
}

@Composable
fun WifiFileServerDialog(
    context: Context,
    defaultRootDir: File,
    currentDir: File?,
    onDismiss: () -> Unit
) {
    var serverState by remember { mutableStateOf(WifiFileServerManager.currentState()) }
    var portText by remember { mutableStateOf(serverState.port.toString()) }
    var readOnly by remember { mutableStateOf(serverState.readOnly) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var useCurrentDir by remember { mutableStateOf(currentDir != null && currentDir.absolutePath != defaultRootDir.absolutePath) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener: (WifiServerState) -> Unit = { st -> serverState = st }
        WifiFileServerManager.onStateChanged = listener
        onDispose {
            if (WifiFileServerManager.onStateChanged === listener) {
                WifiFileServerManager.onStateChanged = null
            }
        }
    }

    val localIps = remember(serverState.running) { getLocalIpv4Addresses() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, tint = if (serverState.running) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary)
                Column {
                    Text("Wi-Fi File Server", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (serverState.running) "Aktif • ${serverState.requestsServed} permintaan" else "Transfer HP ↔ PC lewat browser tanpa kabel",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (serverState.running) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF2E7D32).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF2E7D32)))
                                Text("Buka alamat ini di browser PC:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    serverState.url,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF2E7D32),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("FinManager URL", serverState.url))
                                    Toast.makeText(context, "URL disalin ke clipboard", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin URL", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (localIps.size > 1) {
                                Text(
                                    "IP lain: ${localIps.drop(1).joinToString { "http://$it:${serverState.port}" }}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                )
                            }
                            Text(
                                "Folder: ${serverState.rootDir?.absolutePath ?: "-"}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                            if (serverState.passwordEnabled) {
                                Text("Password aktif (username bebas, isi password yang sama).", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                            }
                            if (serverState.lastEvent.isNotBlank()) {
                                Text("Status: ${serverState.lastEvent}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                        }
                    }
                } else {
                    Text(
                        "Pastikan HP dan PC berada di Wi-Fi atau hotspot yang sama. Browser PC bisa langsung mengunduh, mengunggah, membuat folder, dan menghapus file.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter(Char::isDigit).take(5); errorMsg = null },
                        label = { Text("Port (default 8080)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password opsional (HTTP Basic Auth)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Tampilkan")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (currentDir != null && currentDir.absolutePath != defaultRootDir.absolutePath) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !useCurrentDir, onClick = { useCurrentDir = false }, label = { Text("Semua penyimpanan", fontSize = 11.sp) })
                            FilterChip(selected = useCurrentDir, onClick = { useCurrentDir = true }, label = { Text(currentDir.name, fontSize = 11.sp) })
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Mode Read-Only", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Hanya izinkan lihat & unduh (blokir upload/hapus)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Switch(checked = readOnly, onCheckedChange = { readOnly = it })
                    }
                }
                errorMsg?.let { Text(it, fontSize = 11.sp, color = Color(0xFFE53935)) }
            }
        },
        confirmButton = {
            if (serverState.running) {
                Button(
                    onClick = { WifiFileServerManager.stop() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935))
                ) {
                    Text("Hentikan Server")
                }
            } else {
                Button(onClick = {
                    val port = portText.toIntOrNull()?.takeIf { it in 1024..65535 } ?: 8080
                    val root = if (useCurrentDir && currentDir != null) currentDir else defaultRootDir
                    val res = WifiFileServerManager.start(root, port, readOnly, password)
                    if (res.isFailure) {
                        errorMsg = res.exceptionOrNull()?.message ?: "Gagal memulai server"
                    } else {
                        errorMsg = null
                    }
                }) {
                    Text("Mulai Server")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

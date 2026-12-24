package com.firdian.winfilemanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val GITHUB_RELEASES_API = "https://api.github.com/repos/firdiannugraha-source/File-manager/releases/latest"
private const val GITHUB_RELEASES_PAGE = "https://github.com/firdiannugraha-source/File-manager/releases/latest"
private const val PREF_UPDATE_NAME = "finmanager_updater"
private const val KEY_SKIPPED_VERSION = "skipped_update_version"

data class AppUpdateInfo(
    val latestTag: String,
    val latestVersion: String,
    val currentVersion: String,
    val title: String,
    val notes: String,
    val apkUrl: String?,
    val apkFileName: String?,
    val releasePageUrl: String
)

fun getInstalledVersionName(context: Context): String {
    return try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        info.versionName?.trim().orEmpty().ifEmpty { "0.0.0" }
    } catch (_: Exception) {
        "0.0.0"
    }
}

private fun normalizeVersionParts(raw: String): List<Int> {
    val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore(" ")
    return clean.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
}

private fun isNewerVersion(latest: String, current: String): Boolean {
    val l = normalizeVersionParts(latest)
    val c = normalizeVersionParts(current)
    if (l.isEmpty()) return false
    val maxLen = maxOf(l.size, c.size)
    for (i in 0 until maxLen) {
        val lv = l.getOrElse(i) { 0 }
        val cv = c.getOrElse(i) { 0 }
        if (lv != cv) return lv > cv
    }
    return false
}

fun getSkippedUpdateVersion(context: Context): String? {
    return context.getSharedPreferences(PREF_UPDATE_NAME, Context.MODE_PRIVATE)
        .getString(KEY_SKIPPED_VERSION, null)
}

fun setSkippedUpdateVersion(context: Context, version: String) {
    context.getSharedPreferences(PREF_UPDATE_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SKIPPED_VERSION, version)
        .apply()
}

suspend fun checkGitHubAppUpdate(context: Context, includeSkipped: Boolean = false): AppUpdateInfo? =
    withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val currentVer = getInstalledVersionName(context)
            conn = (URL(GITHUB_RELEASES_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "FinManager-Android")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            if (tag.isEmpty()) return@withContext null

            val latestClean = tag.removePrefix("v").removePrefix("V")
            if (!isNewerVersion(latestClean, currentVer)) return@withContext null

            if (!includeSkipped && getSkippedUpdateVersion(context) == latestClean) {
                return@withContext null
            }

            val title = json.optString("name").trim().ifEmpty { "FinManager $tag" }
            val notes = json.optString("body").trim().ifEmpty { "Pembaruan dan perbaikan performa." }
            val htmlUrl = json.optString("html_url").trim().ifEmpty { GITHUB_RELEASES_PAGE }

            var apkUrl: String? = null
            var apkName: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                        apkName = name
                        break
                    }
                }
            }

            AppUpdateInfo(
                latestTag = tag,
                latestVersion = latestClean,
                currentVersion = currentVer,
                title = title,
                notes = notes,
                apkUrl = apkUrl,
                apkFileName = apkName,
                releasePageUrl = htmlUrl
            )
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

private suspend fun downloadAndInstallApk(
    context: Context,
    apkUrl: String,
    fileName: String,
    onProgress: (Float, String) -> Unit
): Result<File> = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Bersihkan file APK update lama agar tidak menumpuk
        dir.listFiles()?.forEach { if (it.isFile && it.name.endsWith(".apk")) it.delete() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(dir, safeName.ifEmpty { "FinManager-update.apk" })

        conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("User-Agent", "FinManager-Android")
        }
        if (conn.responseCode !in 200..299) {
            return@withContext Result.failure(IllegalStateException("HTTP ${conn.responseCode}"))
        }
        val total = conn.contentLengthLong
        var downloaded = 0L
        conn.inputStream.use { input ->
            FileOutputStream(outFile).use { output ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    output.write(buf, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        val ratio = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        val pct = (ratio * 100).toInt()
                        withContext(Dispatchers.Main) {
                            onProgress(ratio, "Mengunduh... $pct%")
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            onProgress(-1f, "Mengunduh... ${downloaded / 1024} KB")
                        }
                    }
                }
            }
        }
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

private fun launchApkInstaller(context: Context, apkFile: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

@Composable
fun UpdateAvailableDialog(
    context: Context,
    info: AppUpdateInfo,
    accentBlue: Color,
    onDismiss: () -> Unit,
    onSkip: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current
    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var statusText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        icon = {
            Icon(
                Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = accentBlue,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(s.updateAvailable, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${info.title} (${info.currentVersion} → ${info.latestVersion})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = accentBlue
                )
                HorizontalDivider()
                Text(
                    s.whatsNew,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    info.notes
                        .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
                        .replace("**", "")
                        .trim(),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                )
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = accentBlue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = accentBlue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                    Text(statusText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isDownloading,
                onClick = {
                    val url = info.apkUrl
                    if (url != null) {
                        isDownloading = true
                        statusText = s.preparingDownload
                        scope.launch {
                            val res = downloadAndInstallApk(
                                context = context,
                                apkUrl = url,
                                fileName = info.apkFileName ?: "FinManager-${info.latestTag}.apk",
                                onProgress = { r, txt ->
                                    progress = r
                                    statusText = txt
                                }
                            )
                            isDownloading = false
                            res.onSuccess { apkFile ->
                                try {
                                    launchApkInstaller(context, apkFile)
                                    onDismiss()
                                } catch (_: Exception) {
                                    Toast.makeText(context, tr("Gagal membuka installer, membuka GitHub..."), Toast.LENGTH_SHORT).show()
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releasePageUrl)))
                                }
                            }.onFailure { err ->
                                Toast.makeText(context, "Gagal mengunduh: ${err.message ?: "Error"}", Toast.LENGTH_SHORT).show()
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releasePageUrl)))
                            }
                        }
                    } else {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releasePageUrl)))
                        onDismiss()
                    }
                }
            ) {
                Text(if (info.apkUrl != null) s.updateNow else s.openGitHub)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(enabled = !isDownloading, onClick = onSkip) {
                    Text(s.skip)
                }
                TextButton(enabled = !isDownloading, onClick = onDismiss) {
                    Text(s.later)
                }
            }
        }
    )
}

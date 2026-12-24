package com.firdian.winfilemanager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

object ThumbnailCache {
    private const val MAX_DISK_BYTES = 60L * 1024L * 1024L // 60 MB
    private val maxMemKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L).toInt().coerceIn(4096, 16384)

    private val memCache = object : LruCache<String, Bitmap>(maxMemKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private fun cacheDir(context: Context): File = File(context.cacheDir, "thumbs").apply {
        if (!exists()) mkdirs()
    }

    private fun keyFor(file: File, targetSize: Int, isVideo: Boolean): String {
        val raw = "${if (isVideo) "v" else "i"}|${file.absolutePath}|${file.length()}|${file.lastModified()}|$targetSize"
        val md = MessageDigest.getInstance("MD5").digest(raw.toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }

    private fun diskFile(context: Context, key: String): File = File(cacheDir(context), "$key.jpg")

    private fun pruneIfNeeded(dir: File) {
        try {
            val files = dir.listFiles()?.filter { it.isFile } ?: return
            var total = files.sumOf { it.length() }
            if (total <= MAX_DISK_BYTES) return
            val target = (MAX_DISK_BYTES * 0.75).toLong()
            for (f in files.sortedBy { it.lastModified() }) {
                if (total <= target) break
                val len = f.length()
                if (f.delete()) total -= len
            }
        } catch (_: Exception) {}
    }

    private fun saveToDisk(context: Context, key: String, bmp: Bitmap) {
        try {
            val dir = cacheDir(context)
            val out = File(dir, "$key.jpg")
            FileOutputStream(out).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            if (Math.random() < 0.05) pruneIfNeeded(dir)
        } catch (_: Exception) {}
    }

    suspend fun loadCached(context: Context, file: File, targetSize: Int, isVideo: Boolean): Bitmap? =
        withContext(Dispatchers.IO) {
            val key = keyFor(file, targetSize, isVideo)

            // 1. In-memory hit
            memCache.get(key)?.let { return@withContext it }

            // 2. Disk cache hit
            val df = diskFile(context, key)
            if (df.exists() && df.length() > 0L) {
                val diskBmp = try {
                    BitmapFactory.decodeFile(df.absolutePath)
                } catch (_: Throwable) { null }
                if (diskBmp != null) {
                    df.setLastModified(System.currentTimeMillis())
                    memCache.put(key, diskBmp)
                    return@withContext diskBmp
                }
            }

            // 3. Decode fresh thumbnail
            val fresh = try {
                if (isVideo) {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(file.absolutePath)
                        val frame = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: r.frameAtTime
                        frame?.let { scaleDown(it, targetSize) }
                    } finally {
                        try { r.release() } catch (_: Exception) {}
                    }
                } else {
                    decodeImageScaled(file, targetSize)
                }
            } catch (_: Throwable) { null }

            if (fresh != null) {
                memCache.put(key, fresh)
                saveToDisk(context, key, fresh)
            }
            fresh
        }

    private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        val largest = maxOf(w, h)
        if (largest <= maxDim || maxDim <= 0) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    private fun decodeImageScaled(file: File, targetSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > targetSize * 2 || opts.outHeight / sample > targetSize * 2) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        if (decoded != null) return scaleDown(decoded, targetSize)

        if (file.extension.lowercase() in setOf("heic", "heif") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(file)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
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
        }
        return null
    }
}

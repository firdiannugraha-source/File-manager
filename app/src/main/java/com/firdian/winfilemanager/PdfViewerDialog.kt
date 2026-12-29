package com.firdian.winfilemanager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

private fun printPdfFile(context: Context, pdfFile: File) {
    try {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("Tujuan cetak tidak tersedia")
                    return
                }
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message ?: "Gagal mencetak PDF")
                }
            }
        }
        pm.print(pdfFile.name, adapter, PrintAttributes.Builder().build())
    } catch (_: Exception) {
        Toast.makeText(context, "Tidak dapat membuka layanan cetak", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun PdfViewerDialog(
    context: Context,
    pdfFile: File,
    onShare: (File) -> Unit,
    onOpenExternal: (File) -> Unit,
    onDismiss: () -> Unit
) {
    var pageCount by remember(pdfFile) { mutableStateOf(0) }
    var currentPage by remember(pdfFile) { mutableStateOf(0) }
    var pageBitmap by remember(pdfFile) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(pdfFile) { mutableStateOf(true) }
    var errorMsg by remember(pdfFile) { mutableStateOf<String?>(null) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var jumpText by remember { mutableStateOf("") }

    var scale by remember(currentPage, pdfFile) { mutableStateOf(1f) }
    var offset by remember(currentPage, pdfFile) { mutableStateOf(Offset.Zero) }

    val pageCache = remember(pdfFile) {
        object : LruCache<Int, Bitmap>(6) {}
    }

    LaunchedEffect(pdfFile, currentPage) {
        val cached = pageCache.get(currentPage)
        if (cached != null && !cached.isRecycled) {
            pageBitmap = cached
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        errorMsg = null
        val res = withContext(Dispatchers.IO) {
            try {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val renderer = PdfRenderer(pfd)
                    try {
                        val total = renderer.pageCount
                        if (total <= 0) return@withContext Triple(0, null, "Dokumen PDF tidak memiliki halaman.")
                        val idx = currentPage.coerceIn(0, total - 1)
                        val page = renderer.openPage(idx)
                        try {
                            val targetW = 1440
                            var w = targetW
                            var h = (w.toFloat() * page.height / page.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                            if (h > 2200) {
                                h = 2200
                                w = (h.toFloat() * page.width / page.height.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                            }
                            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bm.eraseColor(0xFFFFFFFF.toInt())
                            page.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            Triple(total, bm, null)
                        } finally {
                            page.close()
                        }
                    } finally {
                        renderer.close()
                    }
                }
            } catch (_: SecurityException) {
                Triple(0, null, "PDF dilindungi password. Gunakan tombol \"Open with...\" untuk membukanya.")
            } catch (e: Exception) {
                Triple(0, null, "Gagal membuka PDF: ${e.message ?: "file rusak"}")
            }
        }
        pageCount = res.first
        if (res.second != null) {
            pageCache.put(currentPage, res.second)
            pageBitmap = res.second
        } else {
            errorMsg = res.third
        }
        isLoading = false
    }

    DisposableEffect(pdfFile) {
        onDispose { pageCache.evictAll() }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1A1A1A))) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC000000))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pdfFile.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (pageCount > 0) {
                            Text("Halaman ${currentPage + 1} dari $pageCount • ${formatSize(pdfFile.length())}", color = Color.LightGray, fontSize = 11.sp)
                        }
                    }
                    if (scale > 1.05f) {
                        TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                            Text("Reset", color = Color(0xFF60CDFF), fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = { printPdfFile(context, pdfFile) }) {
                        Icon(Icons.Rounded.Print, contentDescription = "Cetak PDF", tint = Color.White)
                    }
                    IconButton(onClick = { onShare(pdfFile) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Bagikan", tint = Color.White)
                    }
                    IconButton(onClick = { onOpenExternal(pdfFile) }) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "Buka di aplikasi lain", tint = Color.White)
                    }
                }

                // Content area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(currentPage, pdfFile) {
                            detectTapGestures(onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.4f
                                }
                            })
                        }
                        .pointerInput(currentPage, pdfFile) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1.01f) offset + pan else Offset.Zero
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> CircularProgressIndicator(color = Color.White)
                        errorMsg != null -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(48.dp))
                            Text(errorMsg!!, color = Color.White, fontSize = 13.sp)
                            Button(onClick = { onOpenExternal(pdfFile) }) { Text("Open with...") }
                        }
                        pageBitmap != null -> Image(
                            bitmap = pageBitmap!!.asImageBitmap(),
                            contentDescription = "Halaman PDF ${currentPage + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }
                }

                // Bottom navigation bar
                if (pageCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xCC000000))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(enabled = currentPage > 0, onClick = { currentPage = 0 }) {
                            Icon(Icons.Rounded.FirstPage, contentDescription = "Halaman pertama", tint = if (currentPage > 0) Color.White else Color.Gray)
                        }
                        IconButton(enabled = currentPage > 0, onClick = { currentPage-- }) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Sebelumnya", tint = if (currentPage > 0) Color.White else Color.Gray)
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF333333),
                            onClick = { jumpText = (currentPage + 1).toString(); showJumpDialog = true }
                        ) {
                            Text(
                                "${currentPage + 1} / $pageCount",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                            )
                        }
                        IconButton(enabled = currentPage < pageCount - 1, onClick = { currentPage++ }) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Berikutnya", tint = if (currentPage < pageCount - 1) Color.White else Color.Gray)
                        }
                        IconButton(enabled = currentPage < pageCount - 1, onClick = { currentPage = pageCount - 1 }) {
                            Icon(Icons.Rounded.LastPage, contentDescription = "Halaman terakhir", tint = if (currentPage < pageCount - 1) Color.White else Color.Gray)
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Loncat ke Halaman") },
            text = {
                OutlinedTextField(
                    value = jumpText,
                    onValueChange = { jumpText = it.filter(Char::isDigit).take(6) },
                    label = { Text("Nomor halaman (1–$pageCount)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = jumpText.toIntOrNull()
                    if (target != null && target in 1..pageCount) {
                        currentPage = target - 1
                    }
                    showJumpDialog = false
                }) { Text("Pergi") }
            },
            dismissButton = { TextButton(onClick = { showJumpDialog = false }) { Text("Batal") } }
        )
    }
}

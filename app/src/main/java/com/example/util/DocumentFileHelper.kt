package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ExtractedDocumentContent(
    val fileName: String,
    val images: List<Bitmap>,
    val extractedText: String
)

object DocumentFileHelper {

    fun getFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIdx) ?: "dokumen"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "dokumen"
    }

    fun extractFromUri(context: Context, uri: Uri): ExtractedDocumentContent {
        val fileName = getFileName(context, uri)
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val lower = fileName.lowercase()

        return when {
            mime.contains("pdf") || lower.endsWith(".pdf") -> {
                val tempFile = File(context.cacheDir, "doc_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                } ?: error("Gagal membuka file PDF")
                try {
                    val bitmaps = renderPdfToBitmaps(tempFile, maxWidth = 1080, maxPages = 14)
                    ExtractedDocumentContent(fileName = fileName, images = bitmaps, extractedText = "")
                } finally {
                    tempFile.delete()
                }
            }
            mime.contains("wordprocessingml") || lower.endsWith(".docx") -> {
                val text = context.contentResolver.openInputStream(uri)?.use { input ->
                    extractDocxText(input)
                } ?: error("Gagal membuka file DOCX")
                ExtractedDocumentContent(fileName = fileName, images = emptyList(), extractedText = text)
            }
            mime.startsWith("text/") || lower.endsWith(".txt") -> {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Gagal membuka file teks")
                ExtractedDocumentContent(fileName = fileName, images = emptyList(), extractedText = text)
            }
            else -> {
                val bmp = decodeBitmapFromUri(context, uri, maxDim = 1400)
                    ?: error("Format gambar tidak dapat dibaca")
                ExtractedDocumentContent(fileName = fileName, images = listOf(bmp), extractedText = "")
            }
        }
    }

    fun extractFromAssetPdf(context: Context, assetName: String): ExtractedDocumentContent {
        val tempFile = File(context.cacheDir, "asset_${System.currentTimeMillis()}_$assetName")
        context.assets.open(assetName).use { input ->
            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        }
        return try {
            val bitmaps = renderPdfToBitmaps(tempFile, maxWidth = 1080, maxPages = 14)
            ExtractedDocumentContent(fileName = assetName, images = bitmaps, extractedText = "")
        } finally {
            tempFile.delete()
        }
    }

    private fun renderPdfToBitmaps(
        file: File,
        maxWidth: Int = 1080,
        maxPages: Int = 14
    ): List<Bitmap> {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(maxPages)
                val result = mutableListOf<Bitmap>()
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val scale = maxWidth.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val targetW = (page.width * scale).toInt().coerceAtLeast(400)
                        val targetH = (page.height * scale).toInt().coerceAtLeast(400)
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        result.add(bitmap)
                    }
                }
                return result
            }
        }
    }

    fun extractDocxText(inputStream: InputStream): String {
        val sb = StringBuilder()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val parser = Xml.newPullParser()
                    parser.setInput(zis, "UTF-8")
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> {
                                val name = parser.name
                                if (name == "w:p" || name == "w:tr") sb.append("\n")
                                else if (name == "w:tc") sb.append(" | ")
                            }
                            XmlPullParser.TEXT -> {
                                sb.append(parser.text)
                            }
                        }
                        event = parser.next()
                    }
                    break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return sb.toString().trim()
    }

    fun decodeBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        return scaleBitmap(decoded, maxDim)
    }

    fun scaleBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        val matrix = Matrix().apply { postScale(newW.toFloat() / w, newH.toFloat() / h) }
        return Bitmap.createBitmap(bitmap, 0, 0, w, h, matrix, true)
    }

    fun saveAnswerSheetPhoto(
        context: Context,
        userId: String,
        assessmentId: String,
        studentId: String,
        tag: String,
        bitmap: Bitmap
    ): String {
        val dir = File(context.filesDir, "answer_sheets/${sanitizeSegment(userId)}/${sanitizeSegment(assessmentId)}/${sanitizeSegment(studentId)}")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "${tag}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        return file.absolutePath
    }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "default" }
}

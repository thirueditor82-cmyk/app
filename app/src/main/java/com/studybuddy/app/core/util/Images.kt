package com.studybuddy.app.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.studybuddy.app.ai.Attachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loading, rotating and shrinking images/PDFs before sending them to Gemini. */
object Images {
    private const val MAX_SIDE = 1600
    const val MAX_PDF_BYTES = 15 * 1024 * 1024

    fun prepare(source: Bitmap, rotationDegrees: Int = 0): Bitmap {
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(source.width, source.height))
        if (scale >= 1f && rotationDegrees == 0) return source
        val m = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
    }

    fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    suspend fun loadBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 28) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > MAX_SIDE) {
                        val f = MAX_SIDE.toFloat() / longest
                        decoder.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt())
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    ?.let { prepare(it) }
            }
        }.getOrNull()
    }

    /** Turns a picked file (image or PDF) into an [Attachment], or null if unsupported/too big. */
    suspend fun loadAttachment(context: Context, uri: Uri): Attachment? = withContext(Dispatchers.IO) {
        val type = context.contentResolver.getType(uri) ?: ""
        val name = displayName(context, uri) ?: "File"
        when {
            type == "application/pdf" || name.endsWith(".pdf", true) -> {
                val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                if (bytes == null || bytes.size > MAX_PDF_BYTES) null else Attachment.Pdf(bytes, name)
            }
            type.startsWith("image/") -> loadBitmap(context, uri)?.let { Attachment.Image(it, name) }
            else -> null
        }
    }
}

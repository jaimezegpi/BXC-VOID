package com.bxc.voidline.feature

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Image IO for AI jobs. Originals are only read; results are always written as new files. */
object MediaIO {
    /** Reads an image and re-encodes it as JPEG with the long side ≤ [maxSide]. */
    fun readForUpload(context: Context, uri: String, maxSide: Int = 1536): ByteArray? = runCatching {
        val u = Uri.parse(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        // Camera photos keep orientation in EXIF; apply it so uploads and lens renders are upright.
        val deg = runCatching {
            context.contentResolver.openInputStream(u)?.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }
        }.getOrNull().let { when (it) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f } }
        val out = if (deg == 0f) scaled else Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
        ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }.getOrNull()

    /** Saves bytes as a new image in Pictures/BXC. Returns its content URI. */
    fun saveImage(context: Context, bytes: ByteArray, prefix: String, mime: String = "image/jpeg"): String? = runCatching {
        val ext = if (mime.contains("png")) "png" else "jpg"
        val name = prefix + "_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + "." + ext
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BXC")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        uri.toString()
    }.getOrNull()

    fun isVideo(context: Context, uri: String): Boolean =
        uri.endsWith(".mp4") || (runCatching { context.contentResolver.getType(Uri.parse(uri)) }.getOrNull()?.startsWith("video") == true)

    /** First frame of a video, for thumbnails. */
    fun videoFrame(context: Context, uri: String): Bitmap? = runCatching {
        val r = android.media.MediaMetadataRetriever()
        try {
            if (uri.startsWith("file:") || uri.startsWith("/")) r.setDataSource(Uri.parse(uri).path) else r.setDataSource(context, Uri.parse(uri))
            r.getFrameAtTime(0)
        } finally { r.release() }
    }.getOrNull()

    fun videoDurationMs(context: Context, uri: String): Long? = runCatching {
        val r = android.media.MediaMetadataRetriever()
        try { r.setDataSource(context, Uri.parse(uri)); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() } finally { r.release() }
    }.getOrNull()

    /** Reads raw bytes; returns null above [maxBytes]. */
    fun readBytes(context: Context, uri: String, maxBytes: Long): ByteArray? = runCatching {
        val u = Uri.parse(uri)
        val size = context.contentResolver.openFileDescriptor(u, "r")?.use { it.statSize } ?: -1L
        if (size > maxBytes) return null
        context.contentResolver.openInputStream(u)?.use { it.readBytes() }
    }.getOrNull()

    /** Saves bytes as a new video in Movies/BXC. Returns its content URI. */
    fun saveVideo(context: Context, bytes: ByteArray, prefix: String): String? = runCatching {
        val name = prefix + "_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/BXC")
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        uri.toString()
    }.getOrNull()

    /** Opens a video or image in the system viewer. */
    fun open(context: Context, uri: String, video: Boolean) {
        val i = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uri), if (video) "video/*" else "image/*")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(i) }
    }
}

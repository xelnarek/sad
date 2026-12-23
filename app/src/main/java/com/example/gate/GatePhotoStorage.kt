package com.example.gate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val GATE_PHOTOS_SUBDIR = "gate/photos"
private const val GATE_CAMERA_CACHE_SUBDIR = "gate_camera"
private const val MAX_PHOTO_DIMENSION_PX = 1600
private const val PHOTO_JPEG_QUALITY = 88
private const val MAX_BASE64_RAW_BYTES = 680 * 1024
private const val MAX_BASE64_DIMENSION_PX = 1280

/**
 * Copies, normalizes EXIF orientation, scales down to max 1600px, and compresses
 * a user-selected or system-camera captured image into high-clarity JPEG inside app-private
 * storage (`filesDir/gate/photos/`).
 */
fun copyGatePhotoToPrivateStorage(context: Context, uri: Uri): String? {
    return try {
        val directory = File(context.filesDir, GATE_PHOTOS_SUBDIR).apply { mkdirs() }
        val compressedBitmap = decodeOrientedAndScaledBitmap(context, uri, MAX_PHOTO_DIMENSION_PX)
        if (compressedBitmap != null) {
            val target = File(directory, "${UUID.randomUUID()}.jpg")
            try {
                FileOutputStream(target).use { output ->
                    compressedBitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, output)
                }
            } finally {
                compressedBitmap.recycle()
            }
            if (target.length() <= 0L) {
                target.delete()
                null
            } else {
                "$GATE_PHOTOS_SUBDIR/${target.name}"
            }
        } else {
            val target = File(directory, "${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (target.length() <= 0L) {
                target.delete()
                null
            } else {
                "$GATE_PHOTOS_SUBDIR/${target.name}"
            }
        }
    } catch (_: Exception) {
        null
    }
}

fun createGateCameraTempUri(context: Context): Pair<Uri, File>? {
    return try {
        val dir = File(context.cacheDir, GATE_CAMERA_CACHE_SUBDIR).apply { mkdirs() }
        val file = File(dir, "gate_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        uri to file
    } catch (_: Exception) {
        null
    }
}

fun resolveGatePhotoFile(context: Context, relativePath: String): File? {
    if (relativePath.isBlank()) return null
    val baseDir = File(context.filesDir, GATE_PHOTOS_SUBDIR).canonicalFile
    val candidate = File(context.filesDir, relativePath).canonicalFile
    if (!candidate.path.startsWith(baseDir.path)) return null
    return candidate.takeIf { it.exists() && it.isFile }
}

fun resolveGatePhotoDestination(context: Context, relativePath: String): File? {
    if (relativePath.isBlank()) return null
    val baseDir = File(context.filesDir, GATE_PHOTOS_SUBDIR).apply { mkdirs() }.canonicalFile
    val candidate = File(context.filesDir, relativePath).canonicalFile
    if (!candidate.path.startsWith(baseDir.path)) return null
    candidate.parentFile?.mkdirs()
    return candidate
}

fun saveDownloadedGatePhotoBytes(context: Context, relativePath: String, bytes: ByteArray): File? {
    if (bytes.isEmpty()) return null
    val dest = resolveGatePhotoDestination(context, relativePath) ?: return null
    return runCatching {
        dest.writeBytes(bytes)
        dest.takeIf { it.exists() && it.length() > 0L }
    }.getOrNull()
}

fun deleteGatePhotoFile(context: Context, relativePath: String): Boolean {
    val file = resolveGatePhotoFile(context, relativePath) ?: return false
    return runCatching { file.delete() }.getOrDefault(false)
}

fun clearAllGatePhotoFiles(context: Context): Int {
    val directory = File(context.filesDir, GATE_PHOTOS_SUBDIR)
    if (!directory.exists() || !directory.isDirectory) return 0
    var removed = 0
    directory.listFiles()?.forEach { child ->
        if (child.isFile && runCatching { child.delete() }.getOrDefault(false)) {
            removed++
        }
    }
    return removed
}

fun readGatePhotoBase64(context: Context, relativePath: String): String? {
    val file = resolveGatePhotoFile(context, relativePath) ?: return null
    return runCatching {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return null
        if (bytes.size <= MAX_BASE64_RAW_BYTES) {
            return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) > MAX_BASE64_DIMENSION_PX ||
            (bounds.outHeight / sampleSize) > MAX_BASE64_DIMENSION_PX
        ) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        var current = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
        } catch (_: OutOfMemoryError) {
            null
        } ?: return null

        try {
            val stream = java.io.ByteArrayOutputStream()
            for (quality in intArrayOf(78, 66, 54, 42)) {
                stream.reset()
                current.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                if (stream.size() <= MAX_BASE64_RAW_BYTES) {
                    return android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
                }
            }
            val reducedW = (current.width * 0.72f).toInt().coerceAtLeast(320)
            val reducedH = (current.height * 0.72f).toInt().coerceAtLeast(320)
            val scaled = Bitmap.createScaledBitmap(current, reducedW, reducedH, true)
            if (scaled !== current) {
                current.recycle()
                current = scaled
            }
            stream.reset()
            current.compress(Bitmap.CompressFormat.JPEG, 52, stream)
            val finalBytes = stream.toByteArray()
            if (finalBytes.size <= MAX_BASE64_RAW_BYTES) {
                android.util.Base64.encodeToString(finalBytes, android.util.Base64.NO_WRAP)
            } else {
                null
            }
        } finally {
            if (!current.isRecycled) current.recycle()
        }
    }.getOrNull()
}

fun saveGatePhotoFromBase64(context: Context, relativePath: String, base64: String): File? {
    if (base64.isBlank()) return null
    return runCatching {
        val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
        saveDownloadedGatePhotoBytes(context, relativePath, bytes)
    }.getOrNull()
}

fun buildGateStoragePath(deliveryId: String, photoId: String): String =
    "gate_photos/$deliveryId/$photoId.jpg"

private fun decodeOrientedAndScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    val orientation = readExifOrientation(context, uri)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    } ?: return null

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
        sampleSize *= 2
    }

    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (_: OutOfMemoryError) {
        null
    } ?: return null

    val oriented = applyExifOrientation(decoded, orientation)
    if (oriented !== decoded && !decoded.isRecycled) decoded.recycle()

    val maxActual = maxOf(oriented.width, oriented.height)
    if (maxActual <= maxDim) return oriented

    val scale = maxDim.toFloat() / maxActual.toFloat()
    val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
    val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
    val scaled = try {
        Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
    } catch (_: OutOfMemoryError) {
        oriented
    }
    if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
    return scaled
}

private fun readExifOrientation(context: Context, uri: Uri): Int {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
}

private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.setRotate(180f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        else -> return bitmap
    }
    return runCatching {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
}

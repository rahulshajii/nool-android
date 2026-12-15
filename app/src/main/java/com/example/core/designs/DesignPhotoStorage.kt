package com.example.core.designs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Stores customer cloth & design photos exclusively inside UID-isolated app-private storage
 * (`files/design_images/<uid>/`). Never exposes private photos to public media galleries.
 */
class DesignPhotoStorage(private val context: Context) {

    fun imagesRootDir(ownerUid: String? = null): File {
        val base = File(context.filesDir, IMAGES_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        val uid = ownerUid?.trim()?.takeIf { it.matches(UID_REGEX) }
        return if (uid != null) {
            File(base, uid).apply { if (!exists()) mkdirs() }
        } else {
            base
        }
    }

    fun resolveFile(relativePath: String): File? {
        val normalized = relativePath.replace("\\", "/").trimStart('/')
        if (normalized.contains("..") || !normalized.startsWith("$IMAGES_DIR_NAME/")) {
            return null
        }
        val candidate = File(context.filesDir, normalized)
        val canonicalRoot = File(context.filesDir, IMAGES_DIR_NAME).canonicalPath
        val canonicalCandidate = candidate.canonicalPath
        if (!canonicalCandidate.startsWith(canonicalRoot + File.separator)) {
            return null
        }
        return candidate
    }

    /**
     * Copies and downscales an image from Photo Picker or Camera URI into UID-isolated private
     * storage as a clean JPEG (stripping EXIF metadata). Returns Pair(fileName, sizeBytes).
     */
    suspend fun copyFromUriToPrivateStorage(
        sourceUri: Uri,
        ownerUid: String? = null
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "img_${UUID.randomUUID()}.jpg"
            val destFile = File(imagesRootDir(ownerUid), fileName)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: error("Unable to read selected image")

            val maxDim = 1600
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Unable to decode image")

            try {
                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
            } finally {
                bitmap.recycle()
            }

            fileName to destFile.length()
        }
    }

    fun countLocalPhotos(ownerUid: String): Int {
        val dir = imagesRootDir(ownerUid)
        return dir.listFiles()?.count { it.isFile } ?: 0
    }

    fun createTempCameraUri(): Pair<Uri, File> {
        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(cameraDir, "capture_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    fun deleteRelativeFile(relativePath: String) {
        resolveFile(relativePath)?.let { file ->
            if (file.exists()) {
                file.delete()
            }
        }
    }

    companion object {
        const val IMAGES_DIR_NAME = "design_images"
        private val UID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}

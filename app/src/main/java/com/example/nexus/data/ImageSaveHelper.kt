package com.example.nexus.data

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object ImageSaveHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Downloads image bytes from [imageUrl] and saves to the device Pictures/NEXUS gallery
     * via MediaStore (zero broad storage permissions required on Android 10+).
     */
    suspend fun saveImageToGallery(
        context: Context,
        imageUrl: String,
        titleHint: String = "nexus_image"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Downloading image...", Toast.LENGTH_SHORT).show()
            }

            val req = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", "Mozilla/5.0 NEXUS-Android/3.0")
                .build()

            val response = client.newCall(req).execute()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }

            val contentType = response.header("Content-Type")?.lowercase() ?: "image/jpeg"
            val bytes = response.body?.bytes() ?: throw IllegalStateException("Empty image body")
            if (bytes.size < 200) throw IllegalStateException("Invalid image payload")

            val ext = when {
                contentType.contains("png") -> "png"
                contentType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val mime = when (ext) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val safeBase = titleHint
                .replace("[^A-Za-z0-9_-]".toRegex(), "_")
                .take(36)
                .ifBlank { "nexus_image" }
            val filename = "${safeBase}_${System.currentTimeMillis()}.$ext"

            val resolver = context.contentResolver
            var savedUri: android.net.Uri? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NEXUS")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry")

                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                } ?: throw IllegalStateException("Unable to open gallery output stream")

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                savedUri = uri
            } else {
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Could not decode downloaded image")
                @Suppress("DEPRECATION")
                val str = MediaStore.Images.Media.insertImage(resolver, bitmap, filename, "Saved from NEXUS Search")
                    ?: throw IllegalStateException("Could not save image to Gallery")
                savedUri = runCatching { android.net.Uri.parse(str) }.getOrNull()
            }

            NexusDownloadManager.recordExternalSavedFile(
                context = context,
                fileName = filename,
                sourceUrl = imageUrl,
                mimeType = mime,
                localUri = savedUri,
                sizeBytes = bytes.size.toLong(),
                notify = true
            )

            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Saved to Pictures/NEXUS", Toast.LENGTH_SHORT).show()
            }
            Result.success(filename)
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            Result.failure(e)
        }
    }
}

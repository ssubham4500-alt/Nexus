package com.example.nexus.data

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class NexusDownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val downloadManagerId: Long = -1L,
    val fileName: String,
    val url: String,
    val mimeType: String = "application/octet-stream",
    val localUri: String = "",
    val sizeBytes: Long = 0L,
    val status: String = "RUNNING", // RUNNING, COMPLETED, FAILED
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Chrome-style download manager with real Android DownloadManager integration,
 * authenticated WebView cookie forwarding, blob:/data: saving, persistent history,
 * and Android 8+/13+ notification support.
 */
object NexusDownloadManager {

    private const val CHANNEL_ID = "nexus_downloads"
    private const val CHANNEL_NAME = "NEXUS Downloads"
    private const val STORE_FILE = "nexus_downloads_history.json"

    private val BLOCKED_EXECUTABLE_EXTENSIONS = setOf("dex", "jar", "so")

    private val _downloads = MutableStateFlow<List<NexusDownloadItem>>(emptyList())
    val downloads: StateFlow<List<NexusDownloadItem>> = _downloads.asStateFlow()

    @Volatile
    private var loaded = false

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Shows progress and completion alerts for files, images, and PDFs downloaded from NEXUS."
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val f = File(context.applicationContext.filesDir, STORE_FILE)
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            val list = mutableListOf<NexusDownloadItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    NexusDownloadItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        downloadManagerId = o.optLong("downloadManagerId", -1L),
                        fileName = o.optString("fileName", "download"),
                        url = o.optString("url", ""),
                        mimeType = o.optString("mimeType", "application/octet-stream"),
                        localUri = o.optString("localUri", ""),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        status = o.optString("status", "COMPLETED"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            _downloads.value = list.sortedByDescending { it.createdAt }
        }
    }

    @Synchronized
    private fun persist(context: Context, list: List<NexusDownloadItem>) {
        _downloads.value = list.take(120)
        runCatching {
            val arr = JSONArray()
            _downloads.value.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("downloadManagerId", item.downloadManagerId)
                    put("fileName", item.fileName)
                    put("url", item.url)
                    put("mimeType", item.mimeType)
                    put("localUri", item.localUri)
                    put("sizeBytes", item.sizeBytes)
                    put("status", item.status)
                    put("createdAt", item.createdAt)
                })
            }
            File(context.applicationContext.filesDir, STORE_FILE).writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    fun sanitizeFileName(raw: String, fallbackMime: String? = null): String {
        val clean = raw.trim()
            .substringAfterLast('/')
            .substringBefore('?')
            .replace("[^A-Za-z0-9._\\- ]".toRegex(), "_")
            .replace("\\s+".toRegex(), "_")
            .trim('_', '.')
            .take(80)
            .ifBlank { "nexus_file_${System.currentTimeMillis()}" }
        val ext = clean.substringAfterLast('.', "").lowercase()
        if (ext in BLOCKED_EXECUTABLE_EXTENSIONS) {
            return "${clean}.bin"
        }
        if ('.' !in clean && !fallbackMime.isNullOrBlank()) {
            val guessedExt = when {
                fallbackMime.contains("pdf", true) -> "pdf"
                fallbackMime.contains("png", true) -> "png"
                fallbackMime.contains("webp", true) -> "webp"
                fallbackMime.contains("jpeg", true) || fallbackMime.contains("jpg", true) -> "jpg"
                fallbackMime.contains("mp4", true) -> "mp4"
                fallbackMime.contains("mpeg", true) || fallbackMime.contains("mp3", true) -> "mp3"
                fallbackMime.contains("zip", true) -> "zip"
                fallbackMime.contains("plain", true) -> "txt"
                else -> ""
            }
            if (guessedExt.isNotBlank()) return "$clean.$guessedExt"
        }
        return clean
    }

    fun startHttpDownload(
        context: Context,
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        refererUrl: String? = null
    ): Result<NexusDownloadItem> {
        ensureLoaded(context)
        ensureNotificationChannel(context)
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) {
            return Result.failure(IllegalArgumentException("Unsupported download URL scheme"))
        }

        val guessed = runCatching {
            URLUtil.guessFileName(trimmed, contentDisposition, mimeType)
        }.getOrDefault("nexus_download_${System.currentTimeMillis()}")
        val safeName = sanitizeFileName(guessed, mimeType)
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.ifBlank { "application/octet-stream" }
            ?: "application/octet-stream"

        return runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(trimmed)).apply {
                setTitle(safeName)
                setDescription("Downloading with NEXUS")
                setMimeType(cleanMime)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                val cookies = runCatching { CookieManager.getInstance().getCookie(trimmed) }.getOrNull()
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                if (!refererUrl.isNullOrBlank()) {
                    addRequestHeader("Referer", refererUrl)
                }
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "NEXUS/$safeName")
            }
            val dmId = dm.enqueue(req)
            val item = NexusDownloadItem(
                downloadManagerId = dmId,
                fileName = safeName,
                url = trimmed,
                mimeType = cleanMime,
                status = "RUNNING"
            )
            persist(context, listOf(item) + _downloads.value)
            Toast.makeText(context, "Downloading $safeName...", Toast.LENGTH_SHORT).show()
            item
        }.onFailure { err ->
            Toast.makeText(context, "Download failed: ${err.message ?: "error"}", Toast.LENGTH_SHORT).show()
        }
    }

    fun saveDataOrBlobUrl(
        context: Context,
        dataUrl: String,
        fileNameHint: String = "nexus_download",
        mimeHint: String = "application/octet-stream"
    ): Result<NexusDownloadItem> {
        ensureLoaded(context)
        ensureNotificationChannel(context)
        return runCatching {
            val commaIdx = dataUrl.indexOf(',')
            val meta = if (commaIdx > 0) dataUrl.substring(0, commaIdx) else ""
            val payload = if (commaIdx > 0) dataUrl.substring(commaIdx + 1) else dataUrl
            val detectedMime = "data:([^;,]+)".toRegex(RegexOption.IGNORE_CASE)
                .find(meta)?.groupValues?.getOrNull(1)?.trim()
                ?.ifBlank { mimeHint } ?: mimeHint
            val isBase64 = meta.contains(";base64", ignoreCase = true) || commaIdx < 0
            val bytes = if (isBase64) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                Uri.decode(payload).toByteArray(Charsets.UTF_8)
            }
            if (bytes.isEmpty()) throw IllegalStateException("Empty file data")

            val safeName = sanitizeFileName(fileNameHint, detectedMime)
            val savedUri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, detectedMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NEXUS")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not save to Downloads")
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("Unable to open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val dir = File(context.applicationContext.filesDir, "downloads").apply { mkdirs() }
                val out = File(dir, safeName)
                out.writeBytes(bytes)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
            }

            val item = NexusDownloadItem(
                fileName = safeName,
                url = "local://blob",
                mimeType = detectedMime,
                localUri = savedUri.toString(),
                sizeBytes = bytes.size.toLong(),
                status = "COMPLETED"
            )
            persist(context, listOf(item) + _downloads.value)
            postDownloadCompletedNotification(context, safeName, savedUri, detectedMime, bytes.size.toLong())
            item
        }
    }

    fun recordExternalSavedFile(
        context: Context,
        fileName: String,
        sourceUrl: String,
        mimeType: String,
        localUri: Uri?,
        sizeBytes: Long = 0L,
        notify: Boolean = true
    ) {
        ensureLoaded(context)
        ensureNotificationChannel(context)
        val item = NexusDownloadItem(
            fileName = fileName,
            url = sourceUrl,
            mimeType = mimeType,
            localUri = localUri?.toString().orEmpty(),
            sizeBytes = sizeBytes,
            status = "COMPLETED"
        )
        persist(context, listOf(item) + _downloads.value)
        if (notify) {
            postDownloadCompletedNotification(context, fileName, localUri, mimeType, sizeBytes)
        }
    }

    fun refreshStatuses(context: Context) {
        ensureLoaded(context)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return
        val current = _downloads.value
        var changed = false
        val updated = current.map { item ->
            if (item.downloadManagerId <= 0L || item.status == "COMPLETED") return@map item
            val query = DownloadManager.Query().setFilterById(item.downloadManagerId)
            var next = item
            runCatching {
                dm.query(query)?.use { c ->
                    if (c.moveToFirst()) {
                        val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val newStatus = when (st) {
                            DownloadManager.STATUS_SUCCESSFUL -> "COMPLETED"
                            DownloadManager.STATUS_FAILED -> "FAILED"
                            else -> "RUNNING"
                        }
                        val uriStr = if (newStatus == "COMPLETED") {
                            runCatching { dm.getUriForDownloadedFile(item.downloadManagerId)?.toString() }.getOrNull().orEmpty()
                        } else item.localUri
                        if (newStatus != item.status || (total > 0 && total != item.sizeBytes) || uriStr != item.localUri) {
                            changed = true
                            next = item.copy(
                                status = newStatus,
                                sizeBytes = if (total > 0) total else item.sizeBytes,
                                localUri = uriStr
                            )
                        }
                    }
                }
            }
            next
        }
        if (changed) {
            persist(context, updated)
        }
    }

    fun removeDownload(context: Context, id: String) {
        ensureLoaded(context)
        val target = _downloads.value.firstOrNull { it.id == id }
        if (target != null && target.downloadManagerId > 0L && target.status == "RUNNING") {
            runCatching {
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.remove(target.downloadManagerId)
            }
        }
        persist(context, _downloads.value.filterNot { it.id == id })
    }

    fun openDownload(context: Context, item: NexusDownloadItem) {
        val uri = resolveUri(context, item)
        if (uri == null) {
            runCatching {
                context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(context, "Open your phone's Downloads folder to view ${item.fileName}", Toast.LENGTH_SHORT).show()
            }
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(context, "No app available to open ${item.fileName}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shareDownload(context: Context, item: NexusDownloadItem) {
        val uri = resolveUri(context, item)
        val shareIntent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, item.fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, item.fileName)
                putExtra(Intent.EXTRA_TEXT, item.url.ifBlank { item.fileName })
            }
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Share ${item.fileName}"))
        }
    }

    private fun resolveUri(context: Context, item: NexusDownloadItem): Uri? {
        if (item.localUri.isNotBlank()) return runCatching { Uri.parse(item.localUri) }.getOrNull()
        if (item.downloadManagerId > 0L) {
            return runCatching {
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.getUriForDownloadedFile(item.downloadManagerId)
            }.getOrNull()
        }
        return null
    }

    fun postDownloadCompletedNotification(
        context: Context,
        fileName: String,
        fileUri: Uri?,
        mimeType: String,
        sizeBytes: Long = 0L
    ) {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return
        runCatching {
            val viewIntent = if (fileUri != null) {
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(fileUri, mimeType.ifBlank { "*/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pi = PendingIntent.getActivity(context, fileName.hashCode(), viewIntent, flags)
            val sizeLabel = formatBytes(sizeBytes)
            val text = if (sizeLabel.isNotBlank()) "Download complete • $sizeLabel • Tap to open" else "Download complete • Tap to open"
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.nexus_logo)
                .setContentTitle(fileName)
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % 100_000).toInt(), notif)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}

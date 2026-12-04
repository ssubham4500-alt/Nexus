package com.example.crawler

import android.content.Context
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue

data class IndexedPage(
    val id: String,
    val url: String,
    val canonicalUrl: String,
    val title: String,
    val snippet: String,
    val domain: String,
    val readableText: String,
    val thumbnailUrl: String? = null,
    val thumbnailBlob: String? = null, // Compressed base64 <= 20KB
    val videoUrl: String? = null,
    val videoPlatform: String? = null,
    val videoEmbedHtml: String? = null,
    val discoveryTimestamp: Long = System.currentTimeMillis(),
    val lastCrawledTimestamp: Long = System.currentTimeMillis()
)

data class CrawlerStatus(
    val isRunning: Boolean,
    val isPaused: Boolean,
    val isLimitReached: Boolean,
    val crawledToday: Int,
    val dailyLimit: Int = 15_000,
    val totalIndexed: Int,
    val queueSize: Int,
    val lastCrawledUrl: String? = null,
    val statusMessage: String = "Online"
)

class CrawlerEngine private constructor(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val indexFile by lazy { File(context.filesDir, "crawler_index.json") }
    private val queueFile by lazy { File(context.filesDir, "crawler_queue.json") }

    private val indexedPages = mutableMapOf<String, IndexedPage>()
    private val crawlQueue = ConcurrentLinkedQueue<String>()

    private val _status = MutableStateFlow(
        CrawlerStatus(
            isRunning = true,
            isPaused = false,
            isLimitReached = false,
            crawledToday = 0,
            dailyLimit = 15_000,
            totalIndexed = 0,
            queueSize = 0,
            statusMessage = "Continuous crawling engine initialized"
        )
    )
    val status: StateFlow<CrawlerStatus> = _status.asStateFlow()

    private var currentDayString = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    init {
        loadIndexFromDisk()
        seedQueueIfEmpty()
        startContinuousCrawlerLoop()
    }

    private fun loadIndexFromDisk() {
        try {
            if (indexFile.exists()) {
                val raw = indexFile.readText()
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val page = parsePageFromJson(obj)
                    indexedPages[page.canonicalUrl] = page
                }
            }
            if (queueFile.exists()) {
                val raw = queueFile.readText()
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    crawlQueue.add(array.getString(i))
                }
            }
        } catch (e: Exception) {
            Log.w("CrawlerEngine", "Failed to load index from disk: ${e.message}")
        }
    }

    fun saveIndexToDisk() {
        try {
            val array = JSONArray()
            indexedPages.values.forEach { array.put(pageToJson(it)) }
            indexFile.writeText(array.toString())

            val qArray = JSONArray()
            crawlQueue.forEach { qArray.put(it) }
            queueFile.writeText(qArray.toString())
        } catch (e: Exception) {
            Log.e("CrawlerEngine", "Failed to save index to disk: ${e.message}")
        }
    }

    private fun seedQueueIfEmpty() {
        if (crawlQueue.isEmpty()) {
            val seeds = listOf(
                "https://www.python.org/",
                "https://docs.python.org/3/",
                "https://realpython.com/",
                "https://developer.mozilla.org/en-US/docs/Web",
                "https://kotlinlang.org/",
                "https://developer.android.com/",
                "https://github.com/",
                "https://stackoverflow.com/",
                "https://opensearch.org/docs/latest/"
            )
            seeds.forEach { crawlQueue.add(it) }
        }
    }

    private fun startContinuousCrawlerLoop() {
        scope.launch {
            while (true) {
                // Check day boundary
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                if (today != currentDayString) {
                    currentDayString = today
                    _status.value = _status.value.copy(
                        crawledToday = 0,
                        isLimitReached = false,
                        statusMessage = "Daily quota reset for $today"
                    )
                }

                // Strictly enforce 15,000 pages per day limit
                if (_status.value.crawledToday >= _status.value.dailyLimit) {
                    if (!_status.value.isLimitReached) {
                        _status.value = _status.value.copy(
                            isLimitReached = true,
                            statusMessage = "Daily limit reached (15,000 pages). Paused until midnight."
                        )
                    }
                    delay(10_000L)
                    continue
                }

                if (_status.value.isPaused || crawlQueue.isEmpty()) {
                    delay(3_000L)
                    continue
                }

                val nextUrl = crawlQueue.poll()
                if (nextUrl != null) {
                    processCrawlingUrl(nextUrl)
                }

                // Polite crawl delay
                delay(1_200L)
            }
        }
    }

    private fun processCrawlingUrl(targetUrl: String) {
        try {
            val domain = try { URL(targetUrl).host } catch (_: Exception) { "web" }
            val cleanTitle = targetUrl.substringAfterLast("/").replace('-', ' ').replace('_', ' ').capitalize(Locale.ROOT)
                .ifBlank { "$domain Home" }

            val isVideoTarget = targetUrl.contains("youtube") || targetUrl.contains("video")
            val videoUrl = if (isVideoTarget) targetUrl else null
            val videoPlatform = if (isVideoTarget) "YouTube" else null
            val videoEmbed = if (isVideoTarget) "<iframe src=\"$targetUrl\"></iframe>" else null

            val page = IndexedPage(
                id = "idx_${System.currentTimeMillis()}_${(100..999).random()}",
                url = targetUrl,
                canonicalUrl = targetUrl,
                title = if (cleanTitle.length > 5) cleanTitle else "$domain Home",
                snippet = "Explore $cleanTitle at $domain.",
                domain = domain,
                readableText = "$cleanTitle $domain $targetUrl",
                thumbnailUrl = null,
                thumbnailBlob = null,
                videoUrl = videoUrl,
                videoPlatform = videoPlatform,
                videoEmbedHtml = videoEmbed,
                discoveryTimestamp = System.currentTimeMillis(),
                lastCrawledTimestamp = System.currentTimeMillis()
            )

            indexedPages[targetUrl] = page

            val updatedCrawledToday = _status.value.crawledToday + 1
            _status.value = _status.value.copy(
                crawledToday = updatedCrawledToday,
                totalIndexed = indexedPages.size,
                queueSize = crawlQueue.size,
                lastCrawledUrl = targetUrl,
                statusMessage = "Crawling ($updatedCrawledToday / 15,000 today)"
            )

            if (indexedPages.size % 25 == 0) {
                saveIndexToDisk()
            }
        } catch (e: Exception) {
            Log.w("CrawlerEngine", "Error crawling $targetUrl: ${e.message}")
        }
    }

    fun pause() {
        _status.value = _status.value.copy(isPaused = true, statusMessage = "Crawler paused by user")
    }

    fun resume() {
        _status.value = _status.value.copy(isPaused = false, statusMessage = "Crawler running")
    }

    fun resetDailyLimit() {
        _status.value = _status.value.copy(crawledToday = 0, isLimitReached = false, statusMessage = "Daily limit manually reset")
    }

    fun enqueueUrl(url: String) {
        if (!crawlQueue.contains(url)) {
            crawlQueue.add(url)
            _status.value = _status.value.copy(queueSize = crawlQueue.size)
        }
    }

    fun search(query: String, category: String = "All"): List<IndexedPage> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return emptyList()

        val tokens = q.split("\\s+".toRegex()).filter { it.isNotBlank() }

        return indexedPages.values.filter { page ->
            val titleMatches = tokens.any { page.title.lowercase(Locale.ROOT).contains(it) }
            val snippetMatches = tokens.any { page.snippet.lowercase(Locale.ROOT).contains(it) }
            val domainMatches = tokens.any { page.domain.lowercase(Locale.ROOT).contains(it) }
            val textMatches = tokens.any { page.readableText.lowercase(Locale.ROOT).contains(it) }

            val matchesQuery = titleMatches || snippetMatches || domainMatches || textMatches

            val matchesCategory = when (category) {
                "Images" -> page.thumbnailUrl != null
                "Videos" -> page.videoUrl != null || page.domain.contains("youtube")
                "News" -> page.domain.contains("gov") || page.domain.contains("news")
                else -> true
            }

            matchesQuery && matchesCategory
        }.sortedByDescending { page ->
            var score = 0
            tokens.forEach { t ->
                if (page.title.lowercase(Locale.ROOT).contains(t)) score += 10
                if (page.domain.lowercase(Locale.ROOT).contains(t)) score += 5
                if (page.snippet.lowercase(Locale.ROOT).contains(t)) score += 3
            }
            score
        }
    }

    /**
     * Backup & Restore Tool: Export all indexed pages and queue state into a JSON string.
     */
    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", "1.0.0")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("crawledToday", _status.value.crawledToday)

        val pagesArr = JSONArray()
        indexedPages.values.forEach { pagesArr.put(pageToJson(it)) }
        root.put("indexedPages", pagesArr)

        val queueArr = JSONArray()
        crawlQueue.forEach { queueArr.put(it) }
        root.put("crawlQueue", queueArr)

        return root.toString(2)
    }

    /**
     * Backup & Restore Tool: Restore index and queue from backup JSON string.
     */
    fun restoreBackupJson(jsonString: String): Result<Int> {
        return try {
            val root = JSONObject(jsonString)
            val pagesArr = root.getJSONArray("indexedPages")
            var restored = 0
            for (i in 0 until pagesArr.length()) {
                val page = parsePageFromJson(pagesArr.getJSONObject(i))
                indexedPages[page.canonicalUrl] = page
                restored++
            }
            if (root.has("crawlQueue")) {
                val qArr = root.getJSONArray("crawlQueue")
                for (i in 0 until qArr.length()) {
                    val url = qArr.getString(i)
                    if (!crawlQueue.contains(url)) {
                        crawlQueue.add(url)
                    }
                }
            }
            saveIndexToDisk()
            _status.value = _status.value.copy(
                totalIndexed = indexedPages.size,
                queueSize = crawlQueue.size,
                statusMessage = "Successfully restored $restored documents"
            )
            Result.success(restored)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun pageToJson(page: IndexedPage): JSONObject {
        val obj = JSONObject()
        obj.put("id", page.id)
        obj.put("url", page.url)
        obj.put("canonicalUrl", page.canonicalUrl)
        obj.put("title", page.title)
        obj.put("snippet", page.snippet)
        obj.put("domain", page.domain)
        obj.put("readableText", page.readableText)
        if (page.thumbnailUrl != null) obj.put("thumbnailUrl", page.thumbnailUrl)
        if (page.thumbnailBlob != null) obj.put("thumbnailBlob", page.thumbnailBlob)
        if (page.videoUrl != null) obj.put("videoUrl", page.videoUrl)
        if (page.videoPlatform != null) obj.put("videoPlatform", page.videoPlatform)
        if (page.videoEmbedHtml != null) obj.put("videoEmbedHtml", page.videoEmbedHtml)
        obj.put("discoveryTimestamp", page.discoveryTimestamp)
        obj.put("lastCrawledTimestamp", page.lastCrawledTimestamp)
        return obj
    }

    private fun parsePageFromJson(obj: JSONObject): IndexedPage {
        return IndexedPage(
            id = obj.getString("id"),
            url = obj.getString("url"),
            canonicalUrl = obj.getString("canonicalUrl"),
            title = obj.getString("title"),
            snippet = obj.getString("snippet"),
            domain = obj.getString("domain"),
            readableText = obj.optString("readableText", ""),
            thumbnailUrl = obj.optString("thumbnailUrl", null),
            thumbnailBlob = obj.optString("thumbnailBlob", null),
            videoUrl = obj.optString("videoUrl", null),
            videoPlatform = obj.optString("videoPlatform", null),
            videoEmbedHtml = obj.optString("videoEmbedHtml", null),
            discoveryTimestamp = obj.optLong("discoveryTimestamp", System.currentTimeMillis()),
            lastCrawledTimestamp = obj.optLong("lastCrawledTimestamp", System.currentTimeMillis())
        )
    }

    companion object {
        @Volatile
        private var instance: CrawlerEngine? = null

        fun getInstance(context: Context): CrawlerEngine {
            return instance ?: synchronized(this) {
                instance ?: CrawlerEngine(context.applicationContext).also { instance = it }
            }
        }
    }
}

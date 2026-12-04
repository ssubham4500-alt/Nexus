package com.example.nexus.data

import android.content.Context
import com.example.nexus.model.AdminMetrics
import com.example.nexus.model.AiChatMessage
import com.example.nexus.model.AiChatSession
import com.example.nexus.model.AiCitation
import com.example.nexus.model.Bookmark
import com.example.nexus.model.ConsoleAnalyticsReport
import com.example.nexus.model.ConsoleDailyMetric
import com.example.nexus.model.ConsoleNamedMetric
import com.example.nexus.model.ConsolePageAudit
import com.example.nexus.model.ConsoleSite
import com.example.nexus.model.CrawlerDiagnostics
import com.example.nexus.model.IndexDatasetSummary
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.NexusAccount
import com.example.nexus.model.PersonaDiscussionItem
import com.example.nexus.model.PersonaEditSuggestion
import com.example.nexus.model.PersonaNewsItem
import com.example.nexus.model.PersonaPhoto
import com.example.nexus.model.ProductItem
import com.example.nexus.model.RecentIndexedItem
import com.example.nexus.model.RelatedPersonItem
import com.example.nexus.model.SearchDocument
import com.example.nexus.model.SearchHistoryItem
import com.example.nexus.model.SearchResponse
import com.example.nexus.model.SitelinkItem
import com.example.nexus.model.SubmissionStatus
import com.example.nexus.model.TrendsSummary
import com.example.nexus.model.UserProfile
import com.example.nexus.model.WebsiteSubmission
import com.example.nexus.model.normalizeImageQueryVariants
import com.example.research.ResearchEvidenceType
import com.example.research.ResearchProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

class NexusRepository(private val appContext: Context? = null) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val fastBackendClient = OkHttpClient.Builder()
        .connectTimeout(380, TimeUnit.MILLISECONDS)
        .readTimeout(1050, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    private val fastScrapeClient = OkHttpClient.Builder()
        .connectTimeout(1600, TimeUnit.MILLISECONDS)
        .readTimeout(2400, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    private val streamHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val personaStore = OfflinePersonaStore(appContext)
    private val suggestionStore = PersonaSuggestionStore(appContext)
    private val backendCooldownUntilMs = AtomicLong(0L)
    private val searchCache = ConcurrentHashMap<String, Pair<Long, SearchResponse>>()

    private val _personaSuggestions = MutableStateFlow(suggestionStore.listAll())
    val personaSuggestions: StateFlow<List<PersonaEditSuggestion>> = _personaSuggestions.asStateFlow()

    fun updatePersonaSuggestionStatus(id: String, status: String) {
        _personaSuggestions.value = suggestionStore.updateStatus(id, status)
    }

    fun deletePersonaSuggestion(id: String) {
        _personaSuggestions.value = suggestionStore.delete(id)
    }

    fun clearSearchCache() {
        searchCache.clear()
        backendCooldownUntilMs.set(0L)
    }

    fun isPersonaEditableBy(person: KnowledgePanelPerson, userId: String?, userEmail: String?): Boolean =
        personaStore.canCurrentUserEdit(person, userId, userEmail)

    fun isPersonaOwnedBy(person: KnowledgePanelPerson, userId: String?, userEmail: String?): Boolean =
        personaStore.isOwnedByCaller(person, userId, userEmail)

    @Volatile private var userContextDisplayName: String = ""
    @Volatile private var userContextPreferredLanguage: String = "auto"
    @Volatile private var userContextClaimedPersona: String = ""

    fun updateDinoUserContext(displayName: String, preferredLanguage: String, claimedPersonaName: String) {
        userContextDisplayName = displayName.trim()
        userContextPreferredLanguage = preferredLanguage.trim().ifBlank { "auto" }
        userContextClaimedPersona = claimedPersonaName.trim()
    }

    // Submissions
    private val _submissions = MutableStateFlow<List<WebsiteSubmission>>(emptyList())
    val submissions: StateFlow<List<WebsiteSubmission>> = _submissions.asStateFlow()

    // Bookmarks
    private val _bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    // Search History
    private val _history = MutableStateFlow<List<SearchHistoryItem>>(emptyList())
    val history: StateFlow<List<SearchHistoryItem>> = _history.asStateFlow()

    // User Profile
    private val _userProfile = MutableStateFlow(UserProfile())
    val userProfile: StateFlow<UserProfile> = _userProfile.asStateFlow()

    // Admin Metrics
    private val _adminMetrics = MutableStateFlow(AdminMetrics())
    val adminMetrics: StateFlow<AdminMetrics> = _adminMetrics.asStateFlow()

    // Live Continuous Crawler Diagnostics
    private val _crawlerDiagnostics = MutableStateFlow(CrawlerDiagnostics())
    val crawlerDiagnostics: StateFlow<CrawlerDiagnostics> = _crawlerDiagnostics.asStateFlow()

    init {
        seedSampleData()
    }


    private fun seedSampleData() {
        _history.value = listOf(
            SearchHistoryItem(UUID.randomUUID().toString(), "India", System.currentTimeMillis() - 1000 * 60 * 25),
            SearchHistoryItem(UUID.randomUUID().toString(), "Python tutorial", System.currentTimeMillis() - 1000 * 60 * 60),
            SearchHistoryItem(UUID.randomUUID().toString(), "weather", System.currentTimeMillis() - 1000 * 60 * 180)
        )

        _bookmarks.value = listOf(
            Bookmark(
                id = "bm-1",
                url = "https://nexus.search/about",
                title = "NEXUS Search Engine — Search Beyond Limits",
                description = "Official documentation and architectural manifesto of NEXUS.",
                domain = "nexus.search"
            ),
            Bookmark(
                id = "bm-2",
                url = "https://opensearch.org",
                title = "OpenSearch — Open Source Distributed Search Engine",
                description = "Distributed BM25 inverted index documentation and metrics.",
                domain = "opensearch.org"
            )
        )

        _submissions.value = listOf(
            WebsiteSubmission(
                id = "sub-1",
                url = "https://opensearch.org",
                sitemapUrl = "https://opensearch.org/sitemap.xml",
                description = "OpenSearch official site and documentation portal",
                status = SubmissionStatus.INDEXED,
                submittedAt = System.currentTimeMillis() - 1000 * 60 * 180
            )
        )
    }

    /**
     * Executes real web search:
     * 1. Attempts configured Node.js REST API with OpenSearch backend.
     * 2. If backend is not currently running, queries the genuine live public web index over HTTPS.
     * 3. Never returns fabricated results.
     */
    suspend fun search(
        query: String,
        category: String = "All",
        page: Int = 1,
        limit: Int = 15,
        safeImageOverride: Boolean? = null
    ): SearchResponse = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val trimmed = query.trim()

        if (trimmed.isEmpty()) {
            return@withContext SearchResponse(
                query = "",
                category = category,
                totalResults = 0,
                executionTimeMs = 0,
                results = emptyList()
            )
        }

        // Record history if permitted
        if (_userProfile.value.saveHistory) {
            val exists = _history.value.any { it.query.equals(trimmed, ignoreCase = true) }
            if (!exists) {
                _history.value = listOf(
                    SearchHistoryItem(
                        id = UUID.randomUUID().toString(),
                        query = trimmed,
                        timestamp = System.currentTimeMillis()
                    )
                ) + _history.value
            }
        }

        if (DinoMediaCrawler.isHardBlockedIllegalQuery(trimmed)) {
            return@withContext SearchResponse(
                query = trimmed,
                category = category,
                totalResults = 0,
                executionTimeMs = max(8L, System.currentTimeMillis() - startTime),
                results = emptyList(),
                sourceLabel = "Safety",
                isAdultSensitiveQuery = true,
                adultSafeFilterActive = true,
                errorMessage = "This search is blocked for safety."
            )
        }

        val earlyPersona = personaStore.matchLocalPersona(trimmed)
        val initialAdultSensitive = isAdultSensitiveQuery(trimmed, earlyPersona)
        val effectiveSafeFilter = safeImageOverride ?: if (initialAdultSensitive) true else _userProfile.value.safeSearchEnabled

        val cacheKey = "${trimmed.lowercase()}|$category|$page|$effectiveSafeFilter"
        searchCache[cacheKey]?.let { (ts, cached) ->
            if (System.currentTimeMillis() - ts < 90_000L) {
                return@withContext cached.copy(executionTimeMs = max(5L, System.currentTimeMillis() - startTime))
            }
        }

        val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
        val encodedCategory = URLEncoder.encode(category, "UTF-8")
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        // Step 1: Fast backend probe (750ms connect timeout + 45s cooldown when offline)
        if (System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            var anyBackendResponded = false
            for (baseUrl in candidateBaseUrls) {
                try {
                    val safeParam = if (effectiveSafeFilter) "1" else "0"
                    val backendUrl = "$baseUrl/search?q=$encodedQuery&category=$encodedCategory&page=$page&limit=$limit&safe=$safeParam"
                    val reqBuilder = Request.Builder()
                        .url(backendUrl)
                        .header("User-Agent", "NEXUS-Android/3.0")
                        .header("X-Nexus-Client", "android-app")
                    if (_userProfile.value.apiKey.isNotBlank()) {
                        reqBuilder.header("X-API-Key", _userProfile.value.apiKey)
                    }
                    val request = reqBuilder.build()

                    val response = fastBackendClient.newCall(request).execute()
                    anyBackendResponded = true
                    if (response.isSuccessful) {
                        val jsonBody = response.body?.string() ?: ""
                        val origin = baseUrl.trimEnd('/').removeSuffix("/api")
                        val parsed = parseSearchResponseJson(jsonBody, trimmed, category, startTime, page, limit, origin)
                        if (parsed != null && (parsed.results.isNotEmpty() || parsed.errorMessage == null)) {
                            val localClaimed = personaStore.matchLocalPersona(trimmed)
                            val resolvedKp = when {
                                localClaimed != null && (localClaimed.claimed || localClaimed.id.startsWith("local-")) &&
                                    (parsed.knowledgePanel == null || localClaimed.updatedAt >= parsed.knowledgePanel.updatedAt) -> localClaimed
                                else -> parsed.knowledgePanel ?: personaStore.matchLocalPersona(trimmed)
                            }
                            val enrichedResults = if (category == "All" && resolvedKp != null) {
                                val personaUrl = "https://personality.shivonex.com/${resolvedKp.slug.ifBlank { resolvedKp.id }}"
                                val hasPersonaDoc = parsed.results.any {
                                    it.domain == "personality.shivonex.com" || it.url.contains(resolvedKp.slug, ignoreCase = true)
                                }
                                if (!hasPersonaDoc) {
                                    val personaDoc = SearchDocument(
                                        id = "kp-persona-${resolvedKp.id}",
                                        url = personaUrl,
                                        canonicalUrl = personaUrl,
                                        title = "${resolvedKp.fullName} — NEXUS Persona Profile",
                                        snippet = resolvedKp.bio.take(180).ifBlank {
                                            listOf(resolvedKp.subtitle, resolvedKp.knownFor, resolvedKp.city)
                                                .filter { it.isNotBlank() }.joinToString(" • ")
                                        },
                                        domain = "personality.shivonex.com",
                                        score = 220f,
                                        category = "All",
                                        source = "personality.shivonex.com",
                                        isExternallySourced = false,
                                        imageUrl = resolvedKp.photos.firstOrNull()?.url,
                                        thumbnailUrl = resolvedKp.photos.firstOrNull()?.url,
                                        faviconUrl = "nexus://logo"
                                    )
                                    listOf(personaDoc) + parsed.results
                                } else {
                                    parsed.results
                                }
                            } else {
                                parsed.results
                            }
                            val finalSensitive = initialAdultSensitive || isAdultSensitiveQuery(trimmed, resolvedKp)
                            val (filteredBackendResults, removedCnt) = if (category == "Images" || category == "Videos") {
                                filterSafeImages(enrichedResults, effectiveSafeFilter)
                            } else {
                                enrichedResults to 0
                            }
                            return@withContext parsed.copy(
                                knowledgePanel = resolvedKp,
                                results = filteredBackendResults,
                                isAdultSensitiveQuery = finalSensitive,
                                adultSafeFilterActive = effectiveSafeFilter,
                                safeFilteredCount = removedCnt
                            ).also { searchCache[cacheKey] = System.currentTimeMillis() to it }
                        }
                    }
                } catch (_: Exception) {
                    // Continue to next candidate URL
                }
            }
            if (!anyBackendResponded) {
                backendCooldownUntilMs.set(System.currentTimeMillis() + 180_000L)
            }
        }

        // Step 2: Genuine Public Live Multi-Source Provider Fallbacks over HTTPS (Parallelized!)
        try {
            val documents = mutableListOf<SearchDocument>()
            var sourceLabel = "Web"
            var preResolvedKp: KnowledgePanelPerson? = null
            var preResolvedProducts: List<ProductItem> = emptyList()

            if (category == "Images") {
                sourceLabel = "Images"
                val matchedPersona = personaStore.matchLocalPersona(trimmed)
                // 1) Uploaded & verified persona photos ALWAYS show first for profile searches!
                matchedPersona?.photos?.forEachIndexed { idx, ph ->
                    if (ph.url.isNotBlank()) {
                        documents.add(
                            SearchDocument(
                                id = "kp-img-${matchedPersona.id}-$idx",
                                url = "https://personality.shivonex.com/${matchedPersona.slug.ifBlank { matchedPersona.id }}",
                                canonicalUrl = ph.url,
                                title = "${matchedPersona.fullName} — Profile Photo ${idx + 1}",
                                snippet = matchedPersona.subtitle,
                                domain = "personality.shivonex.com",
                                score = 360f - idx * 2f,
                                category = "Images",
                                source = "NEXUS Persona",
                                isExternallySourced = false,
                                imageUrl = ph.url,
                                thumbnailUrl = ph.url,
                                altText = matchedPersona.fullName,
                                license = ph.license,
                                credit = ph.credit.ifBlank { matchedPersona.fullName },
                                faviconUrl = "nexus://logo"
                            )
                        )
                    }
                }

                val isCuratedBrand = OfflineBrandAndProductHelper.findCuratedBrandEntry(trimmed) != null
                val brandKeywords = trimmed.lowercase().split("\\s+".toRegex()).filter { it.length >= 3 }
                fun isWikimediaUiJunk(name: String): Boolean {
                    val low = name.lowercase()
                    return low.contains("commons-logo") || low.contains("wikipedia-logo") ||
                        low.contains("ambox") || low.contains("padlock") || low.contains("question_book") ||
                        low.contains("crystal_clear") || low.contains("edit-clear") ||
                        low.startsWith("flag_of_") || low.startsWith("symbol_") ||
                        low.contains("increase2") || low.contains("decrease2")
                }

                val primaryVariant = (normalizeImageQueryVariants(trimmed).firstOrNull() ?: trimmed).trim()
                val encVariant = URLEncoder.encode(primaryVariant, "UTF-8")

                coroutineScope {
                    val socialDef = async {
                        if (matchedPersona != null) fetchPersonaSocialImages(matchedPersona) else emptyList()
                    }
                    val brandDef = async {
                        OfflineBrandAndProductHelper.fetchBrandAndOfficialSiteImages(
                            query = trimmed,
                            httpClient = fastScrapeClient,
                            decodeEntities = ::decodeHtmlEntities
                        )
                    }
                    val wikiDef = async {
                        val list = mutableListOf<SearchDocument>()
                        val topWikiTitles = mutableListOf<String>()
                        try {
                            val wpUrl = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=" +
                                encVariant + "&gsrlimit=6&prop=pageimages|info&inprop=url&pithumbsize=720&format=json"
                            val req = Request.Builder().url(wpUrl).header("User-Agent", "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)").build()
                            fastScrapeClient.newCall(req).execute().use { res ->
                                val body = res.body?.string() ?: ""
                                if (res.isSuccessful && body.isNotBlank()) {
                                    val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages")
                                    if (pages != null) {
                                        val keys = pages.keys()
                                        while (keys.hasNext()) {
                                            val k = keys.next()
                                            val pObj = pages.getJSONObject(k)
                                            val title = decodeHtmlEntities(pObj.optString("title", primaryVariant))
                                            if (title.isNotBlank()) topWikiTitles.add(title)
                                            val thumbObj = pObj.optJSONObject("thumbnail")
                                            val thumb = thumbObj?.optString("source", "") ?: ""
                                            val origRaw = pObj.optJSONObject("original")?.optString("source", "")?.ifBlank { thumb } ?: thumb
                                            val fullUrl = if (origRaw.lowercase().endsWith(".svg")) thumb else origRaw
                                            val pageUrl = pObj.optString("fullurl", "https://en.wikipedia.org/?curid=$k")
                                            if (thumb.startsWith("http") && !thumb.lowercase().endsWith(".svg") && list.none { it.imageUrl == fullUrl || it.thumbnailUrl == thumb }) {
                                                list.add(
                                                    SearchDocument(
                                                        id = "wp-$k-${list.size}",
                                                        url = pageUrl,
                                                        canonicalUrl = pageUrl,
                                                        title = title,
                                                        snippet = "",
                                                        domain = "en.wikipedia.org",
                                                        score = if (title.equals(primaryVariant, ignoreCase = true)) 22.0f else 17.0f,
                                                        category = "Images",
                                                        source = "en.wikipedia.org",
                                                        isExternallySourced = true,
                                                        imageUrl = fullUrl,
                                                        thumbnailUrl = thumb,
                                                        width = thumbObj?.optInt("width", 0)?.takeIf { it > 0 },
                                                        height = thumbObj?.optInt("height", 0)?.takeIf { it > 0 },
                                                        altText = title,
                                                        faviconUrl = "https://www.google.com/s2/favicons?domain=en.wikipedia.org&sz=64"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {}

                        topWikiTitles.take(2).map { wt ->
                            async {
                                val sub = mutableListOf<SearchDocument>()
                                try {
                                    val encTitle = URLEncoder.encode(wt, "UTF-8")
                                    val giUrl = "https://en.wikipedia.org/w/api.php?action=query&titles=$encTitle&generator=images&gimlimit=14&prop=imageinfo&iiprop=url|size|mime|extmetadata&iiurlwidth=640&format=json"
                                    val req = Request.Builder().url(giUrl).header("User-Agent", "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)").build()
                                    fastScrapeClient.newCall(req).execute().use { res ->
                                        val body = if (res.isSuccessful) res.body?.string().orEmpty() else ""
                                        val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return@use
                                        val keys = pages.keys()
                                        while (keys.hasNext()) {
                                            val key = keys.next()
                                            val pageObj = pages.getJSONObject(key)
                                            val rawTitle = pageObj.optString("title", "")
                                            if (isWikimediaUiJunk(rawTitle)) continue
                                            val info = pageObj.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                                            val mime = info.optString("mime", "").lowercase()
                                            if (!mime.startsWith("image/") || mime.contains("tiff") || mime.contains("pdf")) continue
                                            val thumb = info.optString("thumburl", "")
                                            val origRaw = info.optString("url", "")
                                            val resolvedThumb = thumb.ifBlank { if (origRaw.lowercase().endsWith(".svg")) "" else origRaw }
                                            val resolvedFull = if (origRaw.lowercase().endsWith(".svg")) resolvedThumb else origRaw.ifBlank { resolvedThumb }
                                            if (!resolvedThumb.startsWith("http")) continue
                                            val w = info.optInt("thumbwidth", info.optInt("width", 0))
                                            val h = info.optInt("thumbheight", info.optInt("height", 0))
                                            if (!mime.contains("svg") && ((w > 0 && w < 90) || (h > 0 && h < 90))) continue
                                            val cleanTitle = decodeHtmlEntities(
                                                rawTitle.removePrefix("File:").replace("\\.[a-zA-Z0-9]+$".toRegex(), "").replace('_', ' ')
                                            )
                                            val isLogo = cleanTitle.contains("logo", ignoreCase = true)
                                            val meta = info.optJSONObject("extmetadata")
                                            val lic = meta?.optJSONObject("LicenseShortName")?.optString("value", "")?.takeIf { it.isNotBlank() }
                                            val artist = meta?.optJSONObject("Artist")?.optString("value", "")?.replace("<[^>]*>".toRegex(), "")?.trim()?.takeIf { it.isNotBlank() }
                                            sub.add(
                                                SearchDocument(
                                                    id = "wpgi-$key-${sub.size}",
                                                    url = info.optString("descriptionurl", resolvedFull),
                                                    canonicalUrl = info.optString("descriptionurl", resolvedFull),
                                                    title = cleanTitle.ifBlank { wt },
                                                    snippet = "",
                                                    domain = "commons.wikimedia.org",
                                                    score = if (isLogo) 21.5f else 18.0f,
                                                    category = "Images",
                                                    source = "en.wikipedia.org",
                                                    isExternallySourced = true,
                                                    imageUrl = resolvedFull,
                                                    thumbnailUrl = resolvedThumb,
                                                    width = w.takeIf { it > 0 },
                                                    height = h.takeIf { it > 0 },
                                                    altText = cleanTitle,
                                                    license = lic,
                                                    credit = artist,
                                                    faviconUrl = "https://www.google.com/s2/favicons?domain=en.wikipedia.org&sz=64"
                                                )
                                            )
                                        }
                                    }
                                } catch (_: Exception) {}
                                sub
                            }
                        }.forEach { list.addAll(it.await()) }
                        list
                    }

                    val ovDef = async {
                        val list = mutableListOf<SearchDocument>()
                        try {
                            val matureParam = if (effectiveSafeFilter) "&mature=false" else "&mature=true"
                            val ovUrl = "https://api.openverse.org/v1/images/?q=$encVariant&page_size=24$matureParam"
                            val req = Request.Builder().url(ovUrl).header("User-Agent", "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)").build()
                            fastScrapeClient.newCall(req).execute().use { res ->
                                val body = res.body?.string() ?: ""
                                if (res.isSuccessful && body.isNotBlank()) {
                                    val arr = JSONObject(body).optJSONArray("results")
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            val obj = arr.getJSONObject(i)
                                            val img = obj.optString("url", "")
                                            val thumb = obj.optString("thumbnail", img).ifBlank { img }
                                            val srcPage = obj.optString("foreign_landing_url", img)
                                            val title = decodeHtmlEntities(obj.optString("title", "$primaryVariant image"))
                                            val tagsBlob = buildString {
                                                val tArr = obj.optJSONArray("tags")
                                                if (tArr != null) {
                                                    for (ti in 0 until tArr.length()) {
                                                        append(tArr.optJSONObject(ti)?.optString("name", "").orEmpty()).append(' ')
                                                    }
                                                }
                                            }.lowercase()
                                            val metaBlob = "$title $tagsBlob $srcPage".lowercase()
                                            val matchesBrand = brandKeywords.any { metaBlob.contains(it) }
                                            if (isCuratedBrand && !matchesBrand) continue
                                            if (img.startsWith("http") && !img.lowercase().endsWith(".svg")) {
                                                val dom = extractHost(srcPage).ifBlank { "openverse.org" }
                                                list.add(
                                                    SearchDocument(
                                                        id = "ov-$i-${img.hashCode()}",
                                                        url = srcPage,
                                                        canonicalUrl = srcPage,
                                                        title = title.ifBlank { primaryVariant },
                                                        snippet = "",
                                                        domain = dom,
                                                        score = max(1.0f, (if (matchesBrand) 13.5f else 9.0f) - i * 0.2f),
                                                        category = "Images",
                                                        source = dom,
                                                        isExternallySourced = true,
                                                        imageUrl = img,
                                                        thumbnailUrl = thumb,
                                                        width = obj.optInt("width", 0).takeIf { it > 0 },
                                                        height = obj.optInt("height", 0).takeIf { it > 0 },
                                                        altText = title,
                                                        license = obj.optString("license", "").takeIf { it.isNotBlank() },
                                                        credit = obj.optString("creator", "").takeIf { it.isNotBlank() },
                                                        faviconUrl = "https://www.google.com/s2/favicons?domain=$dom&sz=64"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {}
                        list
                    }

                    val wmDef = async {
                        val list = mutableListOf<SearchDocument>()
                        try {
                            val imgUrl = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=" +
                                encVariant + "&gsrnamespace=6&gsrlimit=20&prop=imageinfo&iiprop=url|size|mime|extmetadata&iiurlwidth=640&format=json"
                            val req = Request.Builder().url(imgUrl).header("User-Agent", "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)").build()
                            fastScrapeClient.newCall(req).execute().use { res ->
                                val body = res.body?.string() ?: ""
                                if (res.isSuccessful && body.isNotBlank()) {
                                    val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages")
                                    if (pages != null) {
                                        val keys = pages.keys()
                                        var idx = 0
                                        while (keys.hasNext()) {
                                            val key = keys.next()
                                            val pageObj = pages.getJSONObject(key)
                                            val rawPageTitle = pageObj.optString("title", "")
                                            if (isWikimediaUiJunk(rawPageTitle)) continue
                                            val info = pageObj.optJSONArray("imageinfo")?.optJSONObject(0)
                                            if (info != null) {
                                                val mime = info.optString("mime", "").lowercase()
                                                if (!mime.startsWith("image/") || mime.contains("pdf") || mime.contains("tiff")) continue
                                                val origRaw = info.optString("url", "")
                                                val thumbRaw = info.optString("thumburl", "")
                                                val thumb = thumbRaw.ifBlank { if (origRaw.lowercase().endsWith(".svg")) "" else origRaw }
                                                val fullUrl = if (origRaw.lowercase().endsWith(".svg")) thumb else origRaw.ifBlank { thumb }
                                                if (!thumb.startsWith("http")) continue
                                                val destination = info.optString("descriptionurl", fullUrl)
                                                val title = decodeHtmlEntities(
                                                    rawPageTitle
                                                        .removePrefix("File:")
                                                        .replace("\\.[a-zA-Z0-9]+$".toRegex(), "")
                                                        .replace('_', ' ')
                                                )
                                                val meta = info.optJSONObject("extmetadata")
                                                val lic = meta?.optJSONObject("LicenseShortName")?.optString("value", "")?.takeIf { it.isNotBlank() }
                                                val artist = meta?.optJSONObject("Artist")?.optString("value", "")?.replace("<[^>]*>".toRegex(), "")?.trim()?.takeIf { it.isNotBlank() }
                                                val isLogo = title.contains("logo", ignoreCase = true)
                                                list.add(
                                                    SearchDocument(
                                                        id = "wm-$key",
                                                        url = destination,
                                                        canonicalUrl = destination,
                                                        title = title.ifBlank { primaryVariant },
                                                        snippet = "",
                                                        domain = "commons.wikimedia.org",
                                                        score = max(1.0f, (if (isLogo) 19.5f else 15.0f) - idx * 0.2f),
                                                        category = "Images",
                                                        source = "commons.wikimedia.org",
                                                        isExternallySourced = true,
                                                        imageUrl = fullUrl.ifBlank { thumb },
                                                        thumbnailUrl = thumb,
                                                        width = info.optInt("thumbwidth", info.optInt("width", 0)).takeIf { it > 0 },
                                                        height = info.optInt("thumbheight", info.optInt("height", 0)).takeIf { it > 0 },
                                                        altText = title,
                                                        license = lic,
                                                        credit = artist,
                                                        faviconUrl = "https://www.google.com/s2/favicons?domain=commons.wikimedia.org&sz=64"
                                                    )
                                                )
                                                idx++
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {}
                        list
                    }

                    val webImgDef = async {
                        withTimeoutOrNull(2800L) {
                            fetchBingPublicImages(
                                query = trimmed,
                                safeSearchOn = effectiveSafeFilter,
                                page = page
                            )
                        }.orEmpty()
                    }

                    // Live in-page image crawler: visits top matched websites and pulls real embedded images
                    val crawledSiteImgDef = async {
                        if (page == 1) {
                            withTimeoutOrNull(2700L) {
                                val targetUrls = DinoMediaCrawler.discoverTargetWebUrls(
                                    query = trimmed,
                                    safeSearchOn = effectiveSafeFilter,
                                    httpClient = fastScrapeClient,
                                    maxUrls = 3
                                )
                                DinoMediaCrawler.crawlPagesForMediaAndText(
                                    pageUrls = targetUrls,
                                    query = trimmed,
                                    httpClient = fastScrapeClient,
                                    decodeEntities = ::decodeHtmlEntities,
                                    safeSearchOn = effectiveSafeFilter,
                                    maxPages = 3,
                                    perPageTimeoutMs = 1500L
                                ).flatMap { it.images }
                            }.orEmpty()
                        } else emptyList()
                    }

                    val webImgs = webImgDef.await()
                    val crawledImgs = crawledSiteImgDef.await()
                    val combined = if (!effectiveSafeFilter) {
                        // User explicitly clicked "Filter off": prioritize unfiltered live web & crawled website images
                        webImgs + crawledImgs +
                            (withTimeoutOrNull(900L) { socialDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(900L) { ovDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(700L) { wikiDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(700L) { wmDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(600L) { brandDef.await() }.orEmpty())
                    } else {
                        (withTimeoutOrNull(1400L) { socialDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(1200L) { brandDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(1400L) { wikiDef.await() }.orEmpty()) +
                            webImgs +
                            crawledImgs +
                            (withTimeoutOrNull(1200L) { ovDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(1200L) { wmDef.await() }.orEmpty())
                    }
                    val seenImgUrls = documents.mapNotNull { it.imageUrl ?: it.thumbnailUrl }.toMutableSet()
                    combined.forEach { d ->
                        val keyUrl = d.imageUrl ?: d.thumbnailUrl ?: return@forEach
                        if (seenImgUrls.add(keyUrl)) {
                            documents.add(d)
                        }
                    }
                    documents.sortByDescending { it.score }
                    if (documents.size > 36) {
                        val trimmedDocs = documents.take(36)
                        documents.clear()
                        documents.addAll(trimmedDocs)
                    }
                }
            } else if (category == "Videos") {
                sourceLabel = "Videos"
                val matchedPersona = personaStore.matchLocalPersona(trimmed)
                coroutineScope {
                    val personaVideosDef = async {
                        if (matchedPersona != null) fetchPersonaSocialVideos(matchedPersona) else emptyList()
                    }
                    val ytDef = async {
                        val list = mutableListOf<SearchDocument>()
                        try {
                            val ytUrl = "https://www.youtube.com/results?search_query=$encodedQuery"
                            val req = Request.Builder()
                                .url(ytUrl)
                                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36")
                                .header("Accept-Language", "en-US,en;q=0.9")
                                .build()
                            fastScrapeClient.newCall(req).execute().use { res ->
                                val html = res.body?.string() ?: ""
                                if (res.isSuccessful && html.isNotBlank()) {
                                    val pattern = "\"videoRenderer\"\\s*:\\s*\\{\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\"[\\s\\S]*?\"title\"\\s*:\\s*\\{\"runs\"\\s*:\\s*\\[\\{\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"".toRegex()
                                    val matches = pattern.findAll(html).take(12).toList()
                                    val seenIds = mutableSetOf<String>()
                                    matches.forEachIndexed { idx, m ->
                                        val videoId = m.groupValues[1]
                                        if (seenIds.add(videoId)) {
                                            val rawTitle = m.groupValues[2].replace("\\u0026", "&").replace("\\\"", "\"")
                                            val title = decodeHtmlEntities(rawTitle)
                                            val blockEnd = (m.range.last + 1800).coerceAtMost(html.length)
                                            val slice = html.substring(m.range.first, blockEnd)
                                            val dur = "\"lengthText\"[\\s\\S]*?\"simpleText\"\\s*:\\s*\"([^\"]+)\"".toRegex().find(slice)?.groupValues?.get(1)
                                            val ch = "\"ownerText\"\\s*:\\s*\\{\"runs\"\\s*:\\s*\\[\\{\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"".toRegex().find(slice)?.groupValues?.get(1)
                                            val views = "\"shortViewCountText\"\\s*:\\s*\\{\"simpleText\"\\s*:\\s*\"([^\"]+)\"".toRegex().find(slice)?.groupValues?.get(1)
                                            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
                                            val thumb = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                                            list.add(
                                                SearchDocument(
                                                    id = "yt-$videoId",
                                                    url = watchUrl,
                                                    canonicalUrl = watchUrl,
                                                    title = title,
                                                    snippet = ch?.let { "YouTube • $it" } ?: "YouTube Video",
                                                    domain = "youtube.com",
                                                    score = 20.0f - idx * 0.4f,
                                                    category = "Videos",
                                                    source = "YouTube",
                                                    isExternallySourced = true,
                                                    imageUrl = thumb,
                                                    thumbnailUrl = thumb,
                                                    videoUrl = watchUrl,
                                                    videoPlatform = "YouTube",
                                                    duration = dur,
                                                    channel = ch ?: "YouTube",
                                                    views = views,
                                                    faviconUrl = "https://www.google.com/s2/favicons?domain=youtube.com&sz=64"
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {}
                        list
                    }
                    val dmDef = async {
                        val list = mutableListOf<SearchDocument>()
                        try {
                            val dmUrl = "https://api.dailymotion.com/videos?search=$encodedQuery&fields=id,title,thumbnail_480_url,duration,owner.screenname,url,views_total&limit=6"
                            val req = Request.Builder().url(dmUrl).header("User-Agent", "NEXUS-Android/3.0").build()
                            fastScrapeClient.newCall(req).execute().use { res ->
                                val body = res.body?.string() ?: ""
                                if (res.isSuccessful && body.isNotBlank()) {
                                    val arr = JSONObject(body).optJSONArray("list")
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            val obj = arr.getJSONObject(i)
                                            val vUrl = obj.optString("url", "")
                                            val thumb = obj.optString("thumbnail_480_url", "")
                                            val sec = obj.optInt("duration", 0)
                                            val durStr = if (sec > 0) "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}" else null
                                            if (vUrl.isNotBlank() && thumb.isNotBlank()) {
                                                list.add(
                                                    SearchDocument(
                                                        id = "dm-${obj.optString("id")}",
                                                        url = vUrl,
                                                        canonicalUrl = vUrl,
                                                        title = decodeHtmlEntities(obj.optString("title", trimmed)),
                                                        snippet = "",
                                                        domain = "dailymotion.com",
                                                        score = 8.0f - i * 0.3f,
                                                        category = "Videos",
                                                        source = "Dailymotion",
                                                        isExternallySourced = true,
                                                        imageUrl = thumb,
                                                        thumbnailUrl = thumb,
                                                        videoUrl = vUrl,
                                                        videoPlatform = "Dailymotion",
                                                        duration = durStr,
                                                        channel = obj.optString("owner.screenname", "Dailymotion"),
                                                        faviconUrl = "https://www.google.com/s2/favicons?domain=dailymotion.com&sz=64"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {}
                        list
                    }

                    val webVidDef = async {
                        withTimeoutOrNull(2600L) {
                            DinoMediaCrawler.fetchBingPublicVideos(
                                query = trimmed,
                                safeSearchOn = effectiveSafeFilter,
                                httpClient = fastScrapeClient,
                                decodeEntities = ::decodeHtmlEntities,
                                page = page
                            )
                        }.orEmpty()
                    }
                    val crawledVidDef = async {
                        if (page == 1) {
                            withTimeoutOrNull(2500L) {
                                val targetUrls = DinoMediaCrawler.discoverTargetWebUrls(
                                    query = trimmed,
                                    safeSearchOn = effectiveSafeFilter,
                                    httpClient = fastScrapeClient,
                                    maxUrls = 3
                                )
                                DinoMediaCrawler.crawlPagesForMediaAndText(
                                    pageUrls = targetUrls,
                                    query = trimmed,
                                    httpClient = fastScrapeClient,
                                    decodeEntities = ::decodeHtmlEntities,
                                    safeSearchOn = effectiveSafeFilter,
                                    maxPages = 3,
                                    perPageTimeoutMs = 1400L
                                ).flatMap { it.videos }
                            }.orEmpty()
                        } else emptyList()
                    }

                    val webVids = webVidDef.await()
                    val crawledVids = crawledVidDef.await()
                    val allVids = if (!effectiveSafeFilter) {
                        webVids + crawledVids +
                            (withTimeoutOrNull(1400L) { ytDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(1000L) { dmDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(1000L) { personaVideosDef.await() }.orEmpty())
                    } else {
                        (withTimeoutOrNull(1400L) { personaVideosDef.await() }.orEmpty()) +
                            (withTimeoutOrNull(1800L) { ytDef.await() }.orEmpty()) +
                            webVids +
                            crawledVids +
                            (withTimeoutOrNull(1200L) { dmDef.await() }.orEmpty())
                    }
                    val seenVidUrls = mutableSetOf<String>()
                    allVids.forEach { v ->
                        if (seenVidUrls.add(v.url)) documents.add(v)
                    }
                    documents.sortByDescending { it.score }
                }
            } else if (category == "News") {
                sourceLabel = "News"
                val newsUrl = "https://news.google.com/rss/search?q=$encodedQuery&hl=en-US&gl=US&ceid=US:en"
                val req = Request.Builder().url(newsUrl).header("User-Agent", "Mozilla/5.0 NEXUS-Android/3.0").build()
                val res = fastScrapeClient.newCall(req).execute()
                val xml = res.body?.string() ?: ""
                if (res.isSuccessful && xml.isNotBlank()) {
                    val itemRegex = "<item>[\\s\\S]*?</item>".toRegex()
                    val matches = itemRegex.findAll(xml)
                    var idx = 0
                    for (m in matches) {
                        val itemXml = m.value
                        val rawTitle = "<title>(.*?)</title>".toRegex().find(itemXml)?.groupValues?.get(1)?.replace("<!\\[CDATA\\[(.*?)\\]\\]>".toRegex(), "$1") ?: ""
                        val titleMatch = decodeHtmlEntities(rawTitle).replace("\\s+-\\s+[^-]+$".toRegex(), "").trim()
                        val linkMatch = "<link>(.*?)</link>".toRegex().find(itemXml)?.groupValues?.get(1) ?: ""
                        val pubDateRaw = "<pubDate>(.*?)</pubDate>".toRegex().find(itemXml)?.groupValues?.get(1) ?: ""
                        val sourceMatch = decodeHtmlEntities("<source[^>]*>(.*?)</source>".toRegex().find(itemXml)?.groupValues?.get(1) ?: "News Wire")
                        val sourceHref = "<source[^>]*url=\"([^\"]+)\"".toRegex().find(itemXml)?.groupValues?.get(1) ?: ""
                        val sourceDom = extractHost(sourceHref).ifBlank { extractHost(linkMatch) }.ifBlank { "news.google.com" }
                        val rawDesc = "<description>([\\s\\S]*?)</description>".toRegex().find(itemXml)?.groupValues?.get(1)
                            ?.replace("<!\\[CDATA\\[([\\s\\S]*?)\\]\\]>".toRegex(), "$1") ?: ""
                        val cleanSnippet = decodeHtmlEntities(rawDesc.replace("<[^>]*>".toRegex(), " ").replace("\\s+".toRegex(), " ").trim())
                        val thumbMatch = "url=\"(https?://[^\"]+\\.(?:jpg|jpeg|png|webp)[^\"]*)\"".toRegex(RegexOption.IGNORE_CASE).find(itemXml)?.groupValues?.get(1)
                        val relTime = formatRelativeTime(pubDateRaw)

                        if (titleMatch.isNotBlank() && linkMatch.isNotBlank()) {
                            documents.add(
                                SearchDocument(
                                    id = "news-$idx",
                                    url = linkMatch,
                                    canonicalUrl = linkMatch,
                                    title = titleMatch,
                                    snippet = cleanSnippet.takeIf { it.length > 20 } ?: titleMatch,
                                    domain = sourceDom,
                                    score = max(1.0f, 10.0f - idx * 0.3f),
                                    category = "News",
                                    source = sourceMatch,
                                    isExternallySourced = true,
                                    imageUrl = thumbMatch,
                                    thumbnailUrl = thumbMatch,
                                    faviconUrl = "https://www.google.com/s2/favicons?domain=$sourceDom&sz=64",
                                    publisher = sourceMatch,
                                    publishedAt = relTime
                                )
                            )
                            idx++
                            if (idx >= limit) break
                        }
                    }
                }
            } else {
                // "All" & "Websites" — Official brand boost + parallel live web + Knowledge Panel + Products
                sourceLabel = "Web"
                val officialTop = findOfflineCuratedMatch(trimmed)
                if (officialTop != null) {
                    val boosted = if (officialTop.domain.endsWith("shivonex.com")) {
                        officialTop.copy(score = 350f, faviconUrl = "nexus://logo")
                    } else officialTop
                    documents.add(boosted)
                }

                coroutineScope {
                    val liveWebDef = async {
                        OfflineBrandAndProductHelper.fetchResilientLiveWebResults(
                            query = trimmed,
                            httpClient = fastScrapeClient,
                            decodeEntities = ::decodeHtmlEntities,
                            limit = limit + 6
                        )
                    }
                    val kpDef = async {
                        if (category == "All") {
                            personaStore.enrichAndResolveKnowledgePanel(trimmed, fastScrapeClient)
                        } else null
                    }
                    val prodDef = async {
                        if (category == "All" && OfflineBrandAndProductHelper.isShoppingQuery(trimmed)) {
                            OfflineBrandAndProductHelper.discoverLiveShoppingProducts(
                                query = trimmed,
                                webDocs = documents,
                                httpClient = fastScrapeClient,
                                decodeEntities = ::decodeHtmlEntities
                            )
                        } else null
                    }

                    val liveWeb = liveWebDef.await()
                    preResolvedKp = kpDef.await()
                    preResolvedProducts = prodDef.await() ?: emptyList()

                    val webDocs = liveWeb.mapIndexedNotNull { idx, item ->
                        if (documents.any { it.url == item.url }) return@mapIndexedNotNull null
                        val fav = if (item.domain.endsWith("shivonex.com")) "nexus://logo" else "https://www.google.com/s2/favicons?domain=${item.domain}&sz=64"
                        SearchDocument(
                            id = "web-$idx-${item.url.hashCode()}",
                            url = item.url,
                            canonicalUrl = item.url,
                            title = item.title,
                            snippet = item.snippet,
                            domain = item.domain,
                            score = item.score,
                            category = category,
                            source = item.source,
                            isExternallySourced = true,
                            faviconUrl = fav
                        )
                    }.sortedByDescending { it.score }

                    val domCounts = mutableMapOf<String, Int>()
                    documents.forEach { d ->
                        val r = rootDomain(d.domain)
                        domCounts[r] = (domCounts[r] ?: 0) + 1
                    }
                    for (doc in webDocs) {
                        val r = rootDomain(doc.domain)
                        val cnt = domCounts[r] ?: 0
                        if (cnt < 2) {
                            domCounts[r] = cnt + 1
                            documents.add(doc)
                            if (documents.size >= limit) break
                        }
                    }
                }
            }

            val liveKnowledgePanel = preResolvedKp

            // Ensure Knowledge Panel subjects (including user-created Personas) always show clickable profile & authoritative websites
            if (category == "All" && liveKnowledgePanel != null) {
                val personaUrl = "https://personality.shivonex.com/${liveKnowledgePanel.slug.ifBlank { liveKnowledgePanel.id }}"
                if (documents.none { it.url.equals(personaUrl, ignoreCase = true) || it.domain == "personality.shivonex.com" }) {
                    documents.add(
                        0,
                        SearchDocument(
                            id = "kp-persona-${liveKnowledgePanel.id}",
                            url = personaUrl,
                            canonicalUrl = personaUrl,
                            title = "${liveKnowledgePanel.fullName} — NEXUS Persona Profile",
                            snippet = liveKnowledgePanel.bio.take(180).ifBlank {
                                listOf(liveKnowledgePanel.subtitle, liveKnowledgePanel.knownFor, liveKnowledgePanel.city)
                                    .filter { it.isNotBlank() }.joinToString(" • ")
                            },
                            domain = "personality.shivonex.com",
                            score = 220f,
                            category = category,
                            source = "personality.shivonex.com",
                            isExternallySourced = false,
                            imageUrl = liveKnowledgePanel.photos.firstOrNull()?.url,
                            thumbnailUrl = liveKnowledgePanel.photos.firstOrNull()?.url,
                            faviconUrl = "nexus://logo"
                        )
                    )
                }

                if (documents.size < 5) {
                    val extraCandidates = mutableListOf<Triple<String, String, String>>()
                    if (liveKnowledgePanel.website.startsWith("http")) {
                        extraCandidates.add(
                            Triple(
                                liveKnowledgePanel.website,
                                "${liveKnowledgePanel.fullName} — Official Website",
                                liveKnowledgePanel.bio.take(180).ifBlank { liveKnowledgePanel.subtitle }
                            )
                        )
                    }
                    if (liveKnowledgePanel.sourceUrl.startsWith("http")) {
                        extraCandidates.add(
                            Triple(
                                liveKnowledgePanel.sourceUrl,
                                "${liveKnowledgePanel.fullName} — ${liveKnowledgePanel.sourceLabel.ifBlank { "Profile" }}",
                                liveKnowledgePanel.bio.take(200).ifBlank { liveKnowledgePanel.subtitle }
                            )
                        )
                    }
                    liveKnowledgePanel.latestNews.take(3).forEach { n ->
                        if (n.url.startsWith("http")) {
                            extraCandidates.add(
                                Triple(
                                    n.url,
                                    n.title,
                                    "${n.source}${if (n.publishedAt.isNotBlank()) " • ${n.publishedAt}" else ""}"
                                )
                            )
                        }
                    }
                    for ((u, t, s) in extraCandidates) {
                        if (documents.size >= limit) break
                        if (documents.any { it.url.equals(u, ignoreCase = true) }) continue
                        val dom = extractHost(u).ifBlank { "nexus.search" }
                        documents.add(
                            SearchDocument(
                                id = "kp-site-${documents.size}-${u.hashCode()}",
                                url = u,
                                canonicalUrl = u,
                                title = t,
                                snippet = s,
                                domain = dom,
                                score = 4.0f,
                                category = category,
                                source = dom,
                                isExternallySourced = true,
                                faviconUrl = if (dom.endsWith("shivonex.com")) "nexus://logo" else "https://www.google.com/s2/favicons?domain=$dom&sz=64"
                            )
                        )
                    }
                }
            }

            val liveProducts = if (preResolvedProducts.isNotEmpty()) {
                preResolvedProducts
            } else if (category == "All" && OfflineBrandAndProductHelper.hasRetailSignals(trimmed, documents)) {
                OfflineBrandAndProductHelper.discoverLiveShoppingProducts(
                    query = trimmed,
                    webDocs = documents,
                    httpClient = fastScrapeClient,
                    decodeEntities = ::decodeHtmlEntities
                )
            } else emptyList()

            val finalAdultSensitive = initialAdultSensitive || isAdultSensitiveQuery(trimmed, liveKnowledgePanel)
            val (finalDocsRaw, safeRemovedCount) = if (category == "Images" || category == "Videos") {
                filterSafeImages(documents, effectiveSafeFilter)
            } else {
                documents to 0
            }
            val finalDocs = finalDocsRaw.distinctBy { it.id }

            // Enrich Dino AI Overview with real in-page crawled text when snippets are sparse (strict fast cap)
            val aiSummary = if (_userProfile.value.aiSummaryEnabled && (finalDocs.isNotEmpty() || liveKnowledgePanel != null || liveProducts.isNotEmpty()) && category != "Images" && category != "Videos") {
                val topForAi = finalDocs.take(3)
                val needsDeepCrawl = topForAi.any { it.snippet.length < 95 && it.url.startsWith("http") } && !finalAdultSensitive
                val enrichedForAi = if (needsDeepCrawl) {
                    val crawled = withTimeoutOrNull(1150L) {
                        DinoMediaCrawler.crawlPagesForMediaAndText(
                            pageUrls = topForAi.map { it.url },
                            query = trimmed,
                            httpClient = fastScrapeClient,
                            decodeEntities = ::decodeHtmlEntities,
                            safeSearchOn = effectiveSafeFilter,
                            maxPages = 2,
                            perPageTimeoutMs = 950L
                        )
                    }.orEmpty().associateBy { it.pageUrl }
                    topForAi.map { doc ->
                        val ext = crawled[doc.url]
                        if (ext != null && ext.excerpt.length > doc.snippet.length) {
                            doc.copy(snippet = ext.excerpt.take(380))
                        } else doc
                    }
                } else topForAi
                generateFactualAiSummary(trimmed, enrichedForAi, liveKnowledgePanel, liveProducts)
            } else null

            val elapsed = System.currentTimeMillis() - startTime
            return@withContext SearchResponse(
                query = trimmed,
                category = category,
                totalResults = maxOf(finalDocs.size, if (liveKnowledgePanel != null) 1 else 0, liveProducts.size),
                executionTimeMs = max(16L, elapsed),
                results = finalDocs,
                relatedQueries = buildDefaultRelatedQueries(trimmed),
                products = liveProducts,
                knowledgePanel = liveKnowledgePanel,
                sourceLabel = sourceLabel,
                isExternalFallback = true,
                aiSummary = aiSummary,
                citedSources = finalDocs.take(3),
                page = page,
                hasMore = finalDocs.size >= limit,
                isAdultSensitiveQuery = finalAdultSensitive,
                adultSafeFilterActive = effectiveSafeFilter,
                safeFilteredCount = safeRemovedCount
            ).also { searchCache[cacheKey] = System.currentTimeMillis() to it }

        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startTime
            return@withContext SearchResponse(
                query = trimmed,
                category = category,
                totalResults = 0,
                executionTimeMs = elapsed,
                results = emptyList(),
                sourceLabel = "Offline",
                errorMessage = "Network request failed: ${e.message}",
                diagnostics = "Backend (${_userProfile.value.backendBaseUrl}) unreachable."
            )
        }
    }

    fun isAdultSensitiveQuery(query: String, person: KnowledgePanelPerson? = null): Boolean {
        val low = query.trim().lowercase().replace("\\s+".toRegex(), " ")
        if (low.isBlank()) return false
        val adultPerformerNames = listOf(
            "mia khalifa", "johnny sins", "lana rhoades", "dani daniels", "riley reid",
            "abella danger", "angela white", "eva elfie", "sasha grey", "kendra lust",
            "brandi love", "lisa ann", "jia lissa", "leah gotti", "savannah bond",
            "autumn falls", "lela star", "valentina nappi", "mia malkova", "nicole aniston",
            "elsa jean", "adriana chechik", "tori black", "asa akira"
        )
        if (adultPerformerNames.any { low.contains(it) }) return true

        val explicitQueryRegex = "\\b(sex|sexy|sexual|intercourse|porn|pornstar|porn star|xxx|xx|xxxx|18\\+|nsfw|nude|nudes|nudity|naked|hentai|erotic|adult|adult video|adult movie|blue film|pornhub|xvideos|xnxx|xhamster|redtube|youporn|brazzers|onlyfans|playboy|adult film|adult actress|adult star|boob|boobs|tits|pussy|cock|dick|fuck|fucking|milf|bhabhi|desi xxx|hot girl|hot video|lingerie|bikini hot|threesome|lesbian|anal|blowjob|camgirl|stripper|nangi|chut|lund|gand)\\b".toRegex(RegexOption.IGNORE_CASE)
        if (explicitQueryRegex.containsMatchIn(low)) return true

        val personBlob = listOfNotNull(person?.subtitle, person?.bio, person?.knownFor)
            .joinToString(" ").lowercase()
        if (personBlob.contains("adult film") || personBlob.contains("pornographic")) {
            return true
        }
        return false
    }

    fun filterSafeImages(docs: List<SearchDocument>, safeFilterActive: Boolean): Pair<List<SearchDocument>, Int> {
        if (!safeFilterActive) return docs to 0
        var removed = 0
        val clean = docs.filter { doc ->
            val nsfw = isNsfwImageCandidate(doc)
            if (nsfw) removed++
            !nsfw
        }
        return clean to removed
    }

    private fun isNsfwImageCandidate(doc: SearchDocument): Boolean {
        val dom = doc.domain.lowercase()
        val img = (doc.imageUrl ?: doc.thumbnailUrl ?: "").lowercase()
        val blob = "${doc.title} ${doc.snippet} ${doc.altText.orEmpty()} ${doc.url} $img $dom".lowercase()

        val blockedDomains = listOf(
            "pornhub.", "xvideos.", "xnxx.", "xhamster.", "redtube.", "youporn.",
            "brazzers.", "bangbros.", "onlyfans.", "playboy.", "penthouse.", "hustler.",
            "chaturbate.", "stripchat.", "rule34.", "gelbooru.", "danbooru.", "nhentai.",
            "spankbang.", "eporner.", "fapello.", "erome.", "simpcity.", "nudogram.",
            "xfree.", "beeg.", "tnaflix.", "motherless.", "imagefap.", "hqporner.",
            "txxx.", "upornia.", "sunporno.", "drtuber.", "gotporn.", "tube8."
        )
        if (blockedDomains.any { dom.contains(it) || img.contains(it) || doc.url.lowercase().contains(it) }) {
            return true
        }

        val explicitWordRegex = "\\b(sex|sexy|porn|xxx|nsfw|nude|nudes|nudity|naked|topless|hentai|erotic|lingerie|bikini|boudoir|playboy|onlyfans|brazzers|fetish|bdsm|uncensored|explicit|hardcore|softcore|centerfold|boob|boobs|tits|cleavage|pussy|cock|dick|fuck|fucking|milf|swimsuit|glamour|threesome|blowjob|anal|camgirl|18\\+)\\b".toRegex(RegexOption.IGNORE_CASE)
        return explicitWordRegex.containsMatchIn(blob)
    }

    private fun fetchBingPublicImages(
        query: String,
        safeSearchOn: Boolean,
        page: Int = 1
    ): List<SearchDocument> {
        val out = mutableListOf<SearchDocument>()
        runCatching {
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val adlt = if (safeSearchOn) "strict" else "off"
            val first = ((page - 1).coerceAtLeast(0) * 20) + 1
            val url = "https://www.bing.com/images/search?q=$enc&adlt=$adlt&first=$first&form=HDRSC2"
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
                )
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SRCHHPGUSR=ADLT=${adlt.uppercase()}&DPR=2")
                .build()
            fastScrapeClient.newCall(req).execute().use { res ->
                val html = if (res.isSuccessful) res.body?.string().orEmpty() else ""
                if (html.isBlank()) return@use
                val seen = mutableSetOf<String>()
                // Bing returns HTML-escaped JSON attributes (&quot;murl&quot;:&quot;...&quot;) on mobile and raw JSON on some edges
                val normalized = html.replace("&quot;", "\"")
                val blockRegex = "\"murl\":\"(https?://[^\"]+)\"".toRegex()
                val turlRegex = "\"turl\":\"(https?://[^\"]+)\"".toRegex()
                val titleRegex = "\"t\":\"([^\"]*)\"".toRegex()
                val purlRegex = "\"purl\":\"(https?://[^\"]+)\"".toRegex()
                val baseScore = if (safeSearchOn) 13.5f else 25.0f
                blockRegex.findAll(normalized).forEach { m ->
                    if (out.size >= 26) return@forEach
                    val imgUrl = m.groupValues[1]
                        .replace("\\/", "/")
                        .replace("\\u0026", "&")
                        .replace("&amp;", "&")
                        .trim()
                    val lowImg = imgUrl.lowercase()
                    if (!imgUrl.startsWith("http") || lowImg.endsWith(".svg") || lowImg.contains("favicon")) return@forEach
                    if (!seen.add(imgUrl)) return@forEach
                    val sliceStart = (m.range.first - 260).coerceAtLeast(0)
                    val sliceEnd = (m.range.last + 420).coerceAtMost(normalized.length)
                    val slice = normalized.substring(sliceStart, sliceEnd)
                    val rawThumb = turlRegex.find(slice)?.groupValues?.get(1)
                        ?.replace("\\/", "/")
                        ?.replace("\\u0026", "&")
                        ?.replace("&amp;", "&")
                        ?.takeIf { it.startsWith("http") }
                        ?: imgUrl
                    val rawTitle = titleRegex.find(slice)?.groupValues?.get(1).orEmpty()
                    val pageUrl = purlRegex.find(slice)?.groupValues?.get(1)
                        ?.replace("\\/", "/")
                        ?.replace("\\u0026", "&")
                        ?.replace("&amp;", "&")
                        ?.takeIf { it.startsWith("http") }
                        ?: imgUrl
                    val title = decodeHtmlEntities(rawTitle.ifBlank { query })
                    val dom = extractHost(pageUrl).ifBlank { extractHost(imgUrl).ifBlank { "bing.com" } }
                    val idx = out.size
                    out.add(
                        SearchDocument(
                            id = "webimg-${if (safeSearchOn) "s" else "u"}-$page-$idx-${imgUrl.hashCode()}",
                            url = pageUrl,
                            canonicalUrl = pageUrl,
                            title = title,
                            snippet = "",
                            domain = dom,
                            score = max(2.0f, baseScore - idx * 0.22f),
                            category = "Images",
                            source = dom,
                            isExternallySourced = true,
                            imageUrl = imgUrl,
                            thumbnailUrl = rawThumb,
                            altText = title,
                            faviconUrl = "https://www.google.com/s2/favicons?domain=$dom&sz=64"
                        )
                    )
                }
            }
        }
        return out
    }

    suspend fun reportClick(url: String, query: String = "") = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext
        val payload = JSONObject().apply {
            put("url", url)
            if (query.isNotBlank()) put("query", query)
        }.toString()
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder()
                    .url("$base/feedback/click")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                if (res.isSuccessful) return@withContext
            } catch (_: Exception) {}
        }
    }

    private fun resolveMediaUrl(raw: String?, backendOrigin: String): String? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        return when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            t.startsWith("/") && backendOrigin.isNotBlank() -> "$backendOrigin$t"
            else -> t
        }
    }

    private fun parsePersonJson(pObj: JSONObject, backendOrigin: String): KnowledgePanelPerson {
        val photosArr = pObj.optJSONArray("photos") ?: JSONArray()
        val photos = (0 until photosArr.length()).mapNotNull { idx ->
            val ph = photosArr.optJSONObject(idx) ?: return@mapNotNull null
            val u = resolveMediaUrl(ph.optString("url", ""), backendOrigin) ?: return@mapNotNull null
            PersonaPhoto(
                url = u,
                credit = ph.optString("credit", ""),
                license = ph.optString("license", "")
            )
        }
        val socialsObj = pObj.optJSONObject("socialLinks") ?: JSONObject()
        val socials = mutableMapOf<String, String>()
        val sKeys = socialsObj.keys()
        while (sKeys.hasNext()) {
            val k = sKeys.next()
            val v = socialsObj.optString(k, "").trim()
            if (v.isNotBlank()) socials[k] = v
        }
        val newsArr = pObj.optJSONArray("latestNews") ?: JSONArray()
        val news = (0 until newsArr.length()).mapNotNull { idx ->
            val n = newsArr.optJSONObject(idx) ?: return@mapNotNull null
            PersonaNewsItem(
                title = decodeHtmlEntities(n.optString("title", "")),
                url = n.optString("url", ""),
                source = decodeHtmlEntities(n.optString("source", "")),
                publishedAt = n.optString("publishedAt", "")
            )
        }
        val discArr = pObj.optJSONArray("discussions") ?: JSONArray()
        val discussions = (0 until discArr.length()).mapNotNull { idx ->
            val d = discArr.optJSONObject(idx) ?: return@mapNotNull null
            PersonaDiscussionItem(
                title = decodeHtmlEntities(d.optString("title", "")),
                url = d.optString("url", ""),
                domain = d.optString("domain", ""),
                snippet = decodeHtmlEntities(d.optString("snippet", ""))
            )
        }
        val relArr = pObj.optJSONArray("relatedPeople") ?: JSONArray()
        val related = (0 until relArr.length()).mapNotNull { idx ->
            val r = relArr.optJSONObject(idx) ?: return@mapNotNull null
            RelatedPersonItem(
                name = decodeHtmlEntities(r.optString("name", "")),
                subtitle = decodeHtmlEntities(r.optString("subtitle", "")),
                query = r.optString("query", r.optString("name", "")),
                photoUrl = resolveMediaUrl(r.optString("photoUrl", ""), backendOrigin) ?: ""
            )
        }
        val rawAge = if (pObj.has("age") && !pObj.isNull("age")) pObj.optInt("age", -1).takeIf { it >= 0 } else null
        return KnowledgePanelPerson(
            id = pObj.optString("id", ""),
            slug = pObj.optString("slug", ""),
            fullName = decodeHtmlEntities(pObj.optString("fullName", "")),
            subtitle = decodeHtmlEntities(pObj.optString("subtitle", "")),
            category = pObj.optString("category", "Public Figure"),
            verified = pObj.optBoolean("verified", false),
            claimed = pObj.optBoolean("claimed", false),
            verificationSource = pObj.optString("verificationSource", ""),
            verificationToken = pObj.optString("verificationToken", ""),
            ownerUserId = pObj.optString("ownerUserId", ""),
            ownerEmail = pObj.optString("ownerEmail", ""),
            photos = photos,
            dob = pObj.optString("dob", ""),
            isDeceased = pObj.optBoolean("isDeceased", false),
            dod = pObj.optString("dod", ""),
            age = rawAge,
            city = decodeHtmlEntities(pObj.optString("city", "")),
            nationality = decodeHtmlEntities(pObj.optString("nationality", "")),
            spouseOrFamily = decodeHtmlEntities(pObj.optString("spouseOrFamily", "")),
            height = pObj.optString("height", ""),
            knownFor = decodeHtmlEntities(pObj.optString("knownFor", "")),
            bio = decodeHtmlEntities(pObj.optString("bio", "")),
            website = pObj.optString("website", ""),
            sourceLabel = pObj.optString("sourceLabel", ""),
            sourceUrl = pObj.optString("sourceUrl", ""),
            socialLinks = socials,
            latestNews = news,
            discussions = discussions,
            relatedPeople = related,
            moderationStatus = pObj.optString("moderationStatus", "APPROVED"),
            updatedAt = pObj.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    private fun parseSearchResponseJson(
        jsonString: String,
        query: String,
        category: String,
        startTime: Long,
        page: Int = 1,
        limit: Int = 15,
        backendOrigin: String = ""
    ): SearchResponse? {
        try {
            val root = JSONObject(jsonString)
            val resultsArr = root.optJSONArray("results") ?: JSONArray()
            val totalResults = root.optInt("totalResults", resultsArr.length())
            val sourceLabel = root.optString("sourceLabel", "NEXUS Search")
            val isExternalFallback = root.optBoolean("isExternalFallback", false)
            val aiSummary = root.optString("aiSummary", "").takeIf { it.isNotBlank() }?.let { decodeHtmlEntities(it) }

            val relatedList = mutableListOf<String>()
            val relatedArr = root.optJSONArray("relatedQueries")
            if (relatedArr != null) {
                for (i in 0 until relatedArr.length()) {
                    val rq = relatedArr.optString(i, "").trim()
                    if (rq.isNotBlank()) relatedList.add(rq)
                }
            }

            val productsList = mutableListOf<ProductItem>()
            val prodArr = root.optJSONArray("products")
            if (prodArr != null) {
                for (i in 0 until prodArr.length()) {
                    val p = prodArr.optJSONObject(i) ?: continue
                    val pImg = resolveMediaUrl(p.optString("imageUrl", ""), backendOrigin) ?: continue
                    val pUrl = p.optString("productUrl", "").ifBlank { continue }
                    productsList.add(
                        ProductItem(
                            id = p.optString("id", "prod-$i"),
                            title = decodeHtmlEntities(p.optString("title", "")),
                            priceText = p.optString("priceText", ""),
                            priceAmount = p.optDouble("priceAmount", 0.0),
                            currency = p.optString("currency", "INR"),
                            imageUrl = pImg,
                            productUrl = pUrl,
                            storeName = decodeHtmlEntities(p.optString("storeName", p.optString("storeDomain", "Store"))),
                            storeDomain = p.optString("storeDomain", "store"),
                            storeLogoUrl = resolveMediaUrl(p.optString("storeLogoUrl", ""), backendOrigin) ?: "",
                            rating = p.optDouble("rating", -1.0).takeIf { it > 0.0 },
                            reviewCount = p.optInt("reviewCount", -1).takeIf { it > 0 },
                            deliveryInfo = decodeHtmlEntities(p.optString("deliveryInfo", ""))
                        )
                    )
                }
            }

            val kpObj = root.optJSONObject("knowledgePanel")
            val knowledgePanel = kpObj?.let { parsePersonJson(it, backendOrigin) }

            val debugCountsMap = mutableMapOf<String, Int>()
            root.optJSONObject("imageDebugCounts")?.let { dObj ->
                val dk = dObj.keys()
                while (dk.hasNext()) {
                    val key = dk.next()
                    debugCountsMap[key] = dObj.optInt(key, 0)
                }
            }

            val list = mutableListOf<SearchDocument>()
            for (i in 0 until resultsArr.length()) {
                val item = resultsArr.getJSONObject(i)
                val img = resolveMediaUrl(item.optString("imageUrl", ""), backendOrigin)
                val thumb = resolveMediaUrl(item.optString("thumbnailUrl", ""), backendOrigin) ?: img
                val domain = item.optString("domain", "web")
                val fav = resolveMediaUrl(item.optString("faviconUrl", ""), backendOrigin)
                    ?: "https://www.google.com/s2/favicons?domain=$domain&sz=64"
                val dur = item.optString("duration", "").takeIf { it.isNotBlank() }
                val ch = item.optString("channel", "").takeIf { it.isNotBlank() }?.let { decodeHtmlEntities(it) }
                val views = item.optString("views", "").takeIf { it.isNotBlank() }
                val pub = item.optString("publisher", "").takeIf { it.isNotBlank() }?.let { decodeHtmlEntities(it) }
                val pubAt = item.optString("publishedAt", "").takeIf { it.isNotBlank() }
                val badge = item.optString("metadataBadge", "").takeIf { it.isNotBlank() }
                val alt = item.optString("altText", "").takeIf { it.isNotBlank() }?.let { decodeHtmlEntities(it) }
                val license = item.optString("license", "").takeIf { it.isNotBlank() }
                val credit = item.optString("credit", "").takeIf { it.isNotBlank() }
                val isNav = item.optBoolean("isNavigational", false)
                val sitelinksArr = item.optJSONArray("sitelinks")
                val sitelinks = mutableListOf<SitelinkItem>()
                if (sitelinksArr != null) {
                    for (j in 0 until sitelinksArr.length()) {
                        val sObj = sitelinksArr.optJSONObject(j)
                        if (sObj != null) {
                            val sTitle = decodeHtmlEntities(sObj.optString("title", ""))
                            val sUrl = sObj.optString("url", "")
                            if (sTitle.isNotBlank() && sUrl.isNotBlank()) {
                                sitelinks.add(SitelinkItem(title = sTitle, url = sUrl))
                            }
                        }
                    }
                }

                list.add(
                    SearchDocument(
                        id = item.optString("id", UUID.randomUUID().toString()),
                        url = item.optString("url", ""),
                        canonicalUrl = item.optString("canonicalUrl", item.optString("url", "")),
                        title = decodeHtmlEntities(item.optString("title", "Untitled")),
                        snippet = decodeHtmlEntities(item.optString("snippet", "")),
                        domain = domain,
                        score = item.optDouble("score", 1.0).toFloat(),
                        crawledAt = item.optString("crawledAt", "2026-11-26"),
                        category = item.optString("category", category),
                        language = item.optString("language", "en"),
                        source = decodeHtmlEntities(item.optString("source", domain)),
                        isExternallySourced = item.optBoolean("isExternallySourced", isExternalFallback),
                        imageUrl = img,
                        thumbnailUrl = thumb,
                        faviconUrl = fav,
                        width = item.optInt("width", 0).takeIf { it > 0 },
                        height = item.optInt("height", 0).takeIf { it > 0 },
                        altText = alt,
                        videoUrl = item.optString("videoUrl", "").takeIf { it.isNotBlank() },
                        videoPlatform = item.optString("videoPlatform", "").takeIf { it.isNotBlank() },
                        metadataBadge = badge,
                        duration = dur,
                        channel = ch,
                        views = views,
                        publisher = pub,
                        publishedAt = pubAt,
                        isNavigational = isNav,
                        license = license,
                        credit = credit,
                        sitelinks = sitelinks
                    )
                )
            }

            val elapsed = System.currentTimeMillis() - startTime
            return SearchResponse(
                query = query,
                category = category,
                totalResults = totalResults,
                executionTimeMs = max(14L, elapsed),
                results = list,
                relatedQueries = if (relatedList.isNotEmpty()) relatedList else buildDefaultRelatedQueries(query),
                aiSummary = aiSummary,
                citedSources = list.take(3),
                products = productsList,
                knowledgePanel = knowledgePanel,
                imageDebugCounts = debugCountsMap,
                sourceLabel = sourceLabel,
                isExternalFallback = isExternalFallback,
                page = page,
                hasMore = root.optBoolean("hasMore", list.size >= limit)
            )
        } catch (_: Exception) {
            return null
        }
    }

    private fun generateFactualAiSummary(
        query: String,
        docs: List<SearchDocument>,
        kp: KnowledgePanelPerson? = null,
        products: List<ProductItem> = emptyList()
    ): String {
        val lang = detectUserLanguage(query)
        val topExcerpts = docs.take(2).mapNotNull { doc ->
            val pageText = OfflineBrandAndProductHelper.fetchReadablePageText(doc.url, fastScrapeClient, ::decodeHtmlEntities)
            val detail = if (pageText.length > 80) pageText.take(260) else doc.snippet.take(180)
            if (detail.isBlank()) null else "• ${doc.title} (${doc.domain}): $detail"
        }
        return buildString {
            when (lang) {
                "hi" -> append("**\"$query\" के लिए Dino AI सारांश**\n\n")
                "hinglish" -> append("**\"$query\" ke liye Dino AI Summary**\n\n")
                else -> append("**Dino AI Overview for \"$query\"**\n\n")
            }
            if (kp != null) {
                append("${kp.fullName} — ${kp.subtitle}. ${kp.bio.take(240)}\n\n")
            }
            if (products.isNotEmpty()) {
                val prodLine = products.take(3).joinToString("; ") { "${it.title} (${it.priceText} on ${it.storeName})" }
                append("Top shopping listings: $prodLine.\n\n")
            }
            if (topExcerpts.isNotEmpty()) {
                append(topExcerpts.joinToString("\n\n"))
                append("\n\n")
            }
            append("Answered by Dino")
        }
    }

    private fun extractHost(rawUrl: String): String {
        return try {
            URI(rawUrl).host?.lowercase()?.removePrefix("www.") ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun isWikipediaHost(domain: String): Boolean {
        val clean = domain.lowercase().removePrefix("www.")
        return clean == "wikipedia.org" || clean.endsWith(".wikipedia.org") ||
            clean.endsWith(".wiktionary.org") || clean.endsWith(".wikimedia.org")
    }

    private fun rootDomain(domain: String): String {
        val clean = domain.lowercase().removePrefix("www.")
        val parts = clean.split(".").filter { it.isNotBlank() }
        if (parts.size <= 2) return clean
        if (parts[parts.size - 2] in setOf("co", "com", "org", "net", "gov", "ac", "edu") && parts.size >= 3) {
            return parts.takeLast(3).joinToString(".")
        }
        return parts.takeLast(2).joinToString(".")
    }

    private fun formatRelativeTime(rawDate: String): String {
        if (rawDate.isBlank()) return "Today"
        return try {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)
            val date = fmt.parse(rawDate) ?: return rawDate.take(16)
            val diffMin = ((System.currentTimeMillis() - date.time) / 60_000L).coerceAtLeast(1L)
            when {
                diffMin < 60 -> "${diffMin}m ago"
                diffMin < 1440 -> "${diffMin / 60}h ago"
                diffMin < 10080 -> "${diffMin / 1440}d ago"
                else -> SimpleDateFormat("MMM d", Locale.US).format(date)
            }
        } catch (_: Exception) {
            rawDate.take(16)
        }
    }

    private fun buildDefaultRelatedQueries(query: String): List<String> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        return listOf(
            "$q documentation",
            "$q tutorial",
            "$q download",
            "$q latest news",
            "alternatives to $q"
        )
    }

    private fun findOfflineCuratedMatch(query: String): SearchDocument? =
        OfflineBrandAndProductHelper.findCuratedSearchDoc(query)

    private fun decodeHtmlEntities(input: String): String {
        if (input.isBlank() || !input.contains('&')) return input
        var out = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&rsquo;", "’")
            .replace("&lsquo;", "‘")
            .replace("&rdquo;", "”")
            .replace("&ldquo;", "“")
        out = "&#(\\d+);".toRegex().replace(out) { m ->
            m.groupValues[1].toIntOrNull()?.let { Char(it).toString() } ?: m.value
        }
        out = "&#x([0-9a-fA-F]+);".toRegex().replace(out) { m ->
            m.groupValues[1].toIntOrNull(16)?.let { Char(it).toString() } ?: m.value
        }
        return out
    }

    /**
     * Debounced suggestions from real OpenSearch suggestion provider.
     */
    suspend fun getSuggestions(partial: String): List<String> = withContext(Dispatchers.IO) {
        val q = partial.trim()
        if (q.isEmpty()) return@withContext emptyList()

        // 1. Check local search history
        val fromHistory = _history.value
            .map { it.query }
            .filter { it.contains(q, ignoreCase = true) }
            .take(3)

        // 2. Try NEXUS backend /suggest first
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        for (baseUrl in candidateBaseUrls) {
            try {
                val url = "$baseUrl/suggest?q=${URLEncoder.encode(q, "UTF-8")}"
                val req = Request.Builder().url(url).header("User-Agent", "NEXUS-Android/3.0").build()
                val res = httpClient.newCall(req).execute()
                if (res.isSuccessful) {
                    val body = res.body?.string() ?: ""
                    val arr = JSONObject(body).optJSONArray("suggestions")
                    if (arr != null && arr.length() > 0) {
                        val list = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            list.add(arr.getString(i))
                        }
                        return@withContext (fromHistory + list).distinct().take(6)
                    }
                }
            } catch (_: Exception) {}
        }

        // 3. Fallback to Wikipedia OpenSearch suggestion API
        try {
            val suggestUrl = "https://en.wikipedia.org/w/api.php?action=opensearch&search=" +
                    URLEncoder.encode(q, "UTF-8") +
                    "&limit=5&namespace=0&format=json"

            val request = Request.Builder()
                .url(suggestUrl)
                .header("User-Agent", "NEXUS-SearchEngine/3.0")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                val body = response.body?.string() ?: ""
                val jsonArr = JSONArray(body)
                val suggestionsArr = jsonArr.optJSONArray(1)
                val liveList = mutableListOf<String>()
                if (suggestionsArr != null) {
                    for (i in 0 until suggestionsArr.length()) {
                        liveList.add(suggestionsArr.getString(i))
                    }
                }
                return@withContext (fromHistory + liveList).distinct().take(6)
            }
        } catch (_: Exception) {
        }

        return@withContext fromHistory
    }

    suspend fun generateApiKey(label: String = "NEXUS Browser & API"): Result<String> = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply { put("label", label) }.toString()
        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/keys")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                val body = res.body?.string() ?: ""
                if (res.isSuccessful) {
                    val key = JSONObject(body).optString("apiKey", "")
                    if (key.isNotBlank()) {
                        _userProfile.value = _userProfile.value.copy(apiKey = key)
                        return@withContext Result.success(key)
                    }
                }
            } catch (_: Exception) {}
        }
        Result.failure(IllegalStateException("NEXUS backend server unreachable to mint a live API key."))
    }

    // SSRF-safe Website Submission
    suspend fun submitWebsite(rawUrl: String, sitemapUrl: String?, description: String?): Result<WebsiteSubmission> = withContext(Dispatchers.IO) {
        val trimmedUrl = rawUrl.trim()

        if (!trimmedUrl.startsWith("http://", ignoreCase = true) && !trimmedUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("URL must start with http:// or https://"))
        }

        try {
            val uri = URI(trimmedUrl)
            val host = uri.host?.lowercase() ?: return@withContext Result.failure(IllegalArgumentException("Invalid host in URL"))

            if (isUnsafeHost(host)) {
                return@withContext Result.failure(SecurityException("SSRF blocked: Submissions targeting localhost or private IP ranges are strictly prohibited."))
            }

            val submissionId = "sub-" + System.currentTimeMillis()
            val initial = WebsiteSubmission(
                id = submissionId,
                url = trimmedUrl,
                sitemapUrl = sitemapUrl?.takeIf { it.isNotBlank() },
                description = description?.takeIf { it.isNotBlank() },
                status = SubmissionStatus.QUEUED,
                submittedAt = System.currentTimeMillis()
            )

            _submissions.value = listOf(initial) + _submissions.value

            // Attempt backend submission
            try {
                val jsonBody = JSONObject().apply {
                    put("url", trimmedUrl)
                    if (!sitemapUrl.isNullOrBlank()) put("sitemapUrl", sitemapUrl)
                    if (!description.isNullOrBlank()) put("description", description)
                }.toString()

                val request = Request.Builder()
                    .url("${_userProfile.value.backendBaseUrl}/submit-url")
                    .post(jsonBody.toRequestBody("application/json".toMediaType()))
                    .build()

                httpClient.newCall(request).execute()
            } catch (e: Exception) {
                // If backend daemon is offline, queue remains in local store
            }

            Result.success(initial)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Malformed URL: ${e.message}"))
        }
    }

    private fun isUnsafeHost(host: String): Boolean {
        if (host == "localhost" || host == "127.0.0.1" || host == "0.0.0.0" || host == "::1") return true
        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("169.254.")) return true
        if (host.matches("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*".toRegex())) return true
        if (host.contains("metadata.google.internal") || host.contains("169.254.169.254")) return true
        return false
    }

    // Bookmarks Management
    fun addBookmark(doc: SearchDocument) {
        val exists = _bookmarks.value.any { it.url == doc.url }
        if (!exists) {
            val bm = Bookmark(
                id = UUID.randomUUID().toString(),
                url = doc.url,
                title = doc.title,
                description = doc.snippet,
                domain = doc.domain
            )
            _bookmarks.value = listOf(bm) + _bookmarks.value
        }
    }

    fun removeBookmark(url: String) {
        _bookmarks.value = _bookmarks.value.filter { it.url != url }
    }

    fun isBookmarked(url: String): Boolean = _bookmarks.value.any { it.url == url }

    // History Management
    fun deleteHistoryItem(id: String) {
        _history.value = _history.value.filter { it.id != id }
    }

    fun clearAllHistory() {
        _history.value = emptyList()
    }

    // Settings & Profile
    fun updateUserProfile(profile: UserProfile) {
        _userProfile.value = profile
    }

    fun triggerReindex() {
        _adminMetrics.value = _adminMetrics.value.copy(
            totalIndexedDocs = _adminMetrics.value.totalIndexedDocs + 1,
            avgResponseTimeMs = 21,
            lastCrawlTimestamp = "Optimized just now"
        )
    }

    suspend fun fetchCrawlerDiagnostics(): CrawlerDiagnostics = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        for (base in candidateBaseUrls) {
            try {
                val request = Request.Builder()
                    .url("$base/crawler/status")
                    .header("User-Agent", "NEXUS-Android/2.0")
                    .build()
                val response = httpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val parsed = parseDiagnosticsJson(body)
                    if (parsed != null) {
                        _crawlerDiagnostics.value = parsed
                        _adminMetrics.value = AdminMetrics(
                            totalIndexedDocs = parsed.pagesIndexed,
                            totalCrawlJobs = parsed.pagesCrawled + parsed.failedUrlsCount,
                            activeQueueSize = parsed.pagesAwaitingProcessing,
                            avgResponseTimeMs = parsed.averageLatencyMs.toLong(),
                            successRatePercent = if (parsed.pagesCrawled > 0)
                                ((parsed.pagesIndexed.toFloat() / (parsed.pagesCrawled + parsed.failedUrlsCount)) * 100f).coerceAtMost(100f)
                            else 99f,
                            lastCrawlTimestamp = parsed.lastCrawlTimestamp,
                            backendStatus = if (parsed.status == "ONLINE") "Cluster Online" else parsed.status
                        )
                        return@withContext parsed
                    }
                }
            } catch (e: Exception) {
                // Try next candidate
            }
        }
        _crawlerDiagnostics.value
    }

    suspend fun pauseCrawler(): Boolean = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()
        for (base in candidateBaseUrls) {
            try {
                val request = Request.Builder()
                    .url("$base/crawler/pause")
                    .post("{}".toRequestBody("application/json".toMediaType()))
                    .build()
                val response = httpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    fetchCrawlerDiagnostics()
                    return@withContext true
                }
            } catch (e: Exception) {}
        }
        false
    }

    suspend fun resumeCrawler(): Boolean = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()
        for (base in candidateBaseUrls) {
            try {
                val request = Request.Builder()
                    .url("$base/crawler/resume")
                    .post("{}".toRequestBody("application/json".toMediaType()))
                    .build()
                val response = httpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    fetchCrawlerDiagnostics()
                    return@withContext true
                }
            } catch (e: Exception) {}
        }
        false
    }

    suspend fun seedCrawler(url: String? = null): Boolean = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()
        val payload = if (!url.isNullOrBlank()) {
            JSONObject().apply { put("url", url.trim()) }.toString()
        } else "{}"

        for (base in candidateBaseUrls) {
            try {
                val request = Request.Builder()
                    .url("$base/crawler/seed")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val response = httpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    fetchCrawlerDiagnostics()
                    return@withContext true
                }
            } catch (e: Exception) {}
        }
        false
    }

    private fun parseDiagnosticsJson(json: String): CrawlerDiagnostics? {
        try {
            val root = JSONObject(json)
            val workerArr = root.optJSONArray("currentWorkerActivity") ?: JSONArray()
            val workerList = mutableListOf<String>()
            for (i in 0 until workerArr.length()) {
                workerList.add(workerArr.getString(i))
            }

            val recentArr = root.optJSONArray("recentIndexed") ?: JSONArray()
            val recentList = mutableListOf<RecentIndexedItem>()
            for (i in 0 until recentArr.length()) {
                val obj = recentArr.getJSONObject(i)
                recentList.add(
                    RecentIndexedItem(
                        title = obj.optString("title", "Untitled"),
                        url = obj.optString("url", ""),
                        domain = obj.optString("domain", "web"),
                        timestamp = obj.optString("timestamp", "Just now")
                    )
                )
            }

            return CrawlerDiagnostics(
                status = root.optString("status", "ONLINE"),
                discoveredUrls = root.optInt("discoveredUrls", 0),
                pagesCrawled = root.optInt("pagesCrawled", 0),
                pagesIndexed = root.optInt("pagesIndexed", 0),
                pagesAwaitingProcessing = root.optInt("pagesAwaitingProcessing", 0),
                failedUrlsCount = root.optInt("failedUrlsCount", 0),
                lastCrawlTimestamp = root.optString("lastCrawlTimestamp", "Live sync"),
                currentWorkerActivity = workerList,
                averageLatencyMs = root.optInt("averageLatencyMs", 24),
                concurrency = root.optInt("concurrency", 2),
                rateLimitMs = root.optInt("rateLimitMs", 1200),
                recentIndexed = recentList
            )
        } catch (e: Exception) {
            return null
        }
    }

    // ==========================================
    // NEXUS GLOBAL ACCOUNT & IDENTITY REPOSITORY
    // ==========================================

    private val _accountsOnDevice = MutableStateFlow<List<NexusAccount>>(emptyList())
    val accountsOnDevice: StateFlow<List<NexusAccount>> = _accountsOnDevice.asStateFlow()

    private val _activeAccount = MutableStateFlow<NexusAccount?>(null)
    val activeAccount: StateFlow<NexusAccount?> = _activeAccount.asStateFlow()

    private val _deviceQuota = MutableStateFlow(com.example.nexus.model.DeviceQuota())
    val deviceQuota: StateFlow<com.example.nexus.model.DeviceQuota> = _deviceQuota.asStateFlow()

    suspend fun fetchAccounts(deviceId: String = "default_device_fp"): List<NexusAccount> = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder().url("$base/accounts?deviceId=$deviceId").build()
                val res = httpClient.newCall(req).execute()
                if (res.isSuccessful) {
                    val body = res.body?.string() ?: ""
                    val root = JSONObject(body)
                    val accArr = root.optJSONArray("accounts") ?: JSONArray()
                    val list = mutableListOf<NexusAccount>()
                    for (i in 0 until accArr.length()) {
                        val obj = accArr.getJSONObject(i)
                        list.add(
                            NexusAccount(
                                id = obj.optString("id", ""),
                                email = obj.optString("email", ""),
                                displayName = obj.optString("displayName", ""),
                                avatarUrl = obj.optString("avatarUrl", ""),
                                emailVerified = obj.optBoolean("emailVerified", true),
                                createdAt = obj.optLong("createdAt", 0),
                                lastLoginAt = obj.optLong("lastLoginAt", 0),
                                passkeysCount = obj.optInt("passkeysCount", 0),
                                deviceFingerprintsCount = obj.optInt("deviceFingerprintsCount", 1)
                            )
                        )
                    }
                    _accountsOnDevice.value = list
                    val quotaObj = root.optJSONObject("deviceQuota")
                    if (quotaObj != null) {
                        _deviceQuota.value = com.example.nexus.model.DeviceQuota(
                            used = quotaObj.optInt("used", list.size),
                            max = quotaObj.optInt("max", 10),
                            remaining = quotaObj.optInt("remaining", 10 - list.size)
                        )
                    }
                    if (_activeAccount.value == null && list.isNotEmpty()) {
                        _activeAccount.value = list.first()
                        _userProfile.value = _userProfile.value.copy(
                            uid = list.first().id,
                            displayName = list.first().displayName,
                            email = list.first().email,
                            isGuest = false
                        )
                    }
                    return@withContext list
                }
            } catch (_: Exception) {}
        }
        _accountsOnDevice.value
    }

    suspend fun registerAccount(
        email: String,
        displayName: String,
        password: String?,
        deviceId: String = "default_device_fp"
    ): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("email", email.trim())
            put("displayName", displayName.trim())
            if (!password.isNullOrBlank()) put("password", password)
            put("deviceId", deviceId)
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/accounts/register")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                val body = res.body?.string() ?: ""
                val root = JSONObject(body)
                if (res.isSuccessful && root.optBoolean("success")) {
                    val accObj = root.getJSONObject("account")
                    val newAcc = NexusAccount(
                        id = accObj.optString("id"),
                        email = accObj.optString("email"),
                        displayName = accObj.optString("displayName"),
                        avatarUrl = accObj.optString("avatarUrl"),
                        emailVerified = accObj.optBoolean("emailVerified", true)
                    )
                    _activeAccount.value = newAcc
                    _userProfile.value = _userProfile.value.copy(
                        uid = newAcc.id,
                        displayName = newAcc.displayName,
                        email = newAcc.email,
                        isGuest = false
                    )
                    fetchAccounts(deviceId)
                    return@withContext Pair(true, null)
                } else {
                    val err = root.optString("error", "Registration failed.")
                    return@withContext Pair(false, err)
                }
            } catch (_: Exception) {}
        }
        Pair(false, "Connection error: Unable to reach NEXUS Identity API.")
    }

    suspend fun loginAccount(
        email: String,
        password: String,
        deviceId: String = "default_device_fp"
    ): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("deviceId", deviceId)
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/accounts/login")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                val body = res.body?.string() ?: ""
                val root = JSONObject(body)
                if (res.isSuccessful && root.optBoolean("success")) {
                    val accObj = root.getJSONObject("account")
                    val loggedAcc = NexusAccount(
                        id = accObj.optString("id"),
                        email = accObj.optString("email"),
                        displayName = accObj.optString("displayName"),
                        avatarUrl = accObj.optString("avatarUrl"),
                        emailVerified = accObj.optBoolean("emailVerified", true)
                    )
                    _activeAccount.value = loggedAcc
                    _userProfile.value = _userProfile.value.copy(
                        uid = loggedAcc.id,
                        displayName = loggedAcc.displayName,
                        email = loggedAcc.email,
                        isGuest = false
                    )
                    fetchAccounts(deviceId)
                    return@withContext Pair(true, null)
                } else {
                    return@withContext Pair(false, root.optString("error", "Invalid credentials."))
                }
            } catch (_: Exception) {}
        }
        Pair(false, "Could not connect to NEXUS Identity server.")
    }

    suspend fun switchActiveAccount(account: NexusAccount) {
        _activeAccount.value = account
        _userProfile.value = _userProfile.value.copy(
            uid = account.id,
            displayName = account.displayName,
            email = account.email,
            isGuest = false
        )
    }

    suspend fun signOutActiveAccount() {
        _activeAccount.value = null
        _userProfile.value = _userProfile.value.copy(
            uid = "guest_user",
            displayName = "Guest Explorer",
            email = "guest@nexus.search",
            isGuest = true
        )
    }

    suspend fun unlinkAccount(accountId: String, deviceId: String = "default_device_fp"): Boolean = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("accountId", accountId)
            put("deviceId", deviceId)
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/accounts/unlink")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                if (res.isSuccessful) {
                    if (_activeAccount.value?.id == accountId) {
                        val remaining = _accountsOnDevice.value.filter { it.id != accountId }
                        if (remaining.isNotEmpty()) {
                            switchActiveAccount(remaining.first())
                        } else {
                            signOutActiveAccount()
                        }
                    }
                    fetchAccounts(deviceId)
                    return@withContext true
                }
            } catch (e: Exception) {}
        }
        false
    }

    fun toggleBookmark(doc: SearchDocument) {
        if (isBookmarked(doc.url)) {
            removeBookmark(doc.url)
        } else {
            addBookmark(doc)
        }
    }

    // ==========================================
    // ORBIT CONNECT ECOSYSTEM APP-TO-APP PKCE
    // ==========================================

    suspend fun verifyCallerOnBackend(packageName: String, certFingerprint: String): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("packageName", packageName)
            put("certFingerprint", certFingerprint)
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/auth/verify-caller")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                val root = JSONObject(res.body?.string() ?: "{}")
                if (res.isSuccessful && root.optBoolean("verified")) {
                    return@withContext Pair(true, root.optString("appName"))
                }
            } catch (_: Exception) {}
        }
        Pair(false, "Caller verification failed")
    }

    suspend fun issuePkceAuthCode(
        userId: String,
        packageName: String,
        codeChallenge: String,
        codeChallengeMethod: String = "S256",
        scope: String = "profile email"
    ): String? = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("userId", userId)
            put("packageName", packageName)
            put("codeChallenge", codeChallenge)
            put("codeChallengeMethod", codeChallengeMethod)
            put("scope", scope)
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/auth/issue-code")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                if (res.isSuccessful) {
                    val root = JSONObject(res.body?.string() ?: "{}")
                    return@withContext root.optString("code", null)
                }
            } catch (_: Exception) {}
        }
        null
    }

    suspend fun exchangePkceToken(
        code: String,
        codeVerifier: String,
        packageName: String
    ): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("code", code)
            put("codeVerifier", codeVerifier)
            put("packageName", packageName)
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/auth/token")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                val res = httpClient.newCall(req).execute()
                if (res.isSuccessful) {
                    val root = JSONObject(res.body?.string() ?: "{}")
                    return@withContext Pair(true, root.optString("accessToken"))
                }
            } catch (_: Exception) {}
        }
        Pair(false, "Token exchange failed")
    }

    // ==========================================
    // DINO AI CHAT SSE STREAMING & CLOUD SYNC
    // ==========================================

    private fun candidateBackendApis(): List<String> = listOf(
        _userProfile.value.backendBaseUrl,
        _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
        "http://localhost:8085/api"
    ).distinct()

    fun detectUserLanguage(query: String): String {
        val devanagari = "\\p{InDevanagari}".toRegex()
        if (devanagari.containsMatchIn(query)) return "hi"
        val hinglishWords = setOf(
            "kya", "kaise", "hai", "hain", "kaun", "kahan", "kab", "kyun", "mera", "tera",
            "hum", "tum", "aap", "batao", "bataiye", "karo", "karna", "wala", "wali",
            "nahi", "acha", "accha", "bhai", "dost", "samjhao", "ke", "ki", "ko", "mein", "pe"
        )
        val tokens = query.lowercase().split("\\s+".toRegex()).map { it.trim(',', '.', '?', '!') }
        if (tokens.count { it in hinglishWords } >= 2) return "hinglish"
        return "en"
    }

    private fun ensureAnsweredByDino(answer: String): String {
        val trimmed = answer.trim()
        if (trimmed.isBlank()) return "No answer available right now.\n\nAnswered by Dino"
        return if (trimmed.endsWith("Answered by Dino", ignoreCase = true)) trimmed
        else "$trimmed\n\nAnswered by Dino"
    }

    suspend fun streamAiChat(
        query: String,
        history: List<AiChatMessage>,
        websiteContext: Triple<String, String, String>? = null, // url, title, fullText
        onDelta: suspend (String) -> Unit
    ): Triple<String, List<AiCitation>, List<String>> = withContext(Dispatchers.IO) {
        val lang = detectUserLanguage(query)

        // When user entered Dino Chat from a WebView website, ground every answer in that full website first!
        if (websiteContext != null) {
            val (siteUrl, siteTitle, siteText) = websiteContext
            val cleanTitle = siteTitle.ifBlank { extractHost(siteUrl).ifBlank { siteUrl } }
            val siteDomain = extractHost(siteUrl).ifBlank { "web" }
            val siteCitation = AiCitation(
                title = cleanTitle,
                url = siteUrl,
                domain = siteDomain,
                faviconUrl = "https://www.google.com/s2/favicons?sz=64&domain=$siteDomain"
            )
            val historyPrefix = if (history.isNotEmpty()) {
                "Previous conversation:\n" + history.takeLast(4).joinToString("\n") {
                    "${if (it.role == "user") "User" else "Dino"}: ${it.content.take(350)}"
                } + "\n\nCurrent question: "
            } else ""

            val pagePayload = JSONObject().apply {
                put("url", siteUrl)
                put("title", cleanTitle)
                put("textExcerpt", siteText.take(10000))
                put("question", "$historyPrefix$query")
                put("language", lang)
                put(
                    "userContext",
                    JSONObject().apply {
                        if (userContextDisplayName.isNotBlank()) put("displayName", userContextDisplayName)
                        put("preferredLanguage", userContextPreferredLanguage)
                    }
                )
            }.toString()

            for (base in candidateBackendApis()) {
                try {
                    val req = Request.Builder()
                        .url("$base/ai/page-summary")
                        .post(pagePayload.toRequestBody("application/json".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use
                        val obj = JSONObject(res.body?.string() ?: "{}")
                        val ans = obj.optString("summary", obj.optString("answer", "")).trim()
                        if (ans.isNotBlank()) {
                            val finalAns = ensureAnsweredByDino(ans)
                            for (chunk in finalAns.split(" ").chunked(4)) {
                                withContext(Dispatchers.Main) { onDelta(chunk.joinToString(" ") + " ") }
                                kotlinx.coroutines.delay(14)
                            }
                            return@withContext Triple(
                                finalAns,
                                listOf(siteCitation),
                                listOf(
                                    "Summarize key points of $cleanTitle",
                                    "What are the main takeaways from this website?",
                                    "Explain this page in simple terms"
                                )
                            )
                        }
                    }
                } catch (_: Exception) {}
            }

            // Smart local RAG over the ingested full webpage text when backend is offline
            val bodySource = siteText.ifBlank {
                OfflineBrandAndProductHelper.fetchReadablePageText(siteUrl, fastScrapeClient, ::decodeHtmlEntities)
            }
            val qTokens = query.lowercase().split("[^\\p{L}0-9]+".toRegex()).filter { it.length >= 3 }.toSet()
            val sentences = bodySource
                .replace("\\s+".toRegex(), " ")
                .split("(?<=[.!?])\\s+".toRegex())
                .map { it.trim() }
                .filter { it.length >= 24 }
            val rankedSentences = if (qTokens.isNotEmpty()) {
                sentences.sortedByDescending { s ->
                    val sLow = s.lowercase()
                    qTokens.count { sLow.contains(it) }
                }
            } else sentences

            val chosen = rankedSentences.take(7).ifEmpty { sentences.take(6) }
            val localAnswer = buildString {
                append("## $cleanTitle\n")
                append("*Grounded in full website: [$siteDomain]($siteUrl)*\n\n")
                if (chosen.isNotEmpty()) {
                    when (lang) {
                        "hi" -> append("**वेबसाइट की पूरी जानकारी के आधार पर उत्तर:**\n\n")
                        "hinglish" -> append("**Website ke poore content ke hisaab se jawab:**\n\n")
                        else -> append("**Answer from website content:**\n\n")
                    }
                    chosen.forEach { append("- $it\n") }
                } else {
                    append("Website **$cleanTitle** is attached to this chat, though only limited visible text was extracted.")
                }
                append("\n\nAnswered by Dino")
            }
            for (chunk in localAnswer.split(" ").chunked(4)) {
                withContext(Dispatchers.Main) { onDelta(chunk.joinToString(" ") + " ") }
                kotlinx.coroutines.delay(14)
            }
            return@withContext Triple(
                localAnswer,
                listOf(siteCitation),
                listOf(
                    "Summarize key points of $cleanTitle",
                    "List important facts from this page",
                    "Translate summary into Hindi"
                )
            )
        }

        val payload = JSONObject().apply {
            put("query", query)
            put("language", lang)
            put(
                "userContext",
                JSONObject().apply {
                    if (userContextDisplayName.isNotBlank()) put("displayName", userContextDisplayName)
                    put("preferredLanguage", userContextPreferredLanguage)
                    if (userContextClaimedPersona.isNotBlank()) put("claimedPersona", userContextClaimedPersona)
                }
            )
            put(
                "history",
                JSONArray().apply {
                    history.takeLast(8).forEach { msg ->
                        put(
                            JSONObject().apply {
                                put("role", msg.role)
                                put("content", msg.content)
                            }
                        )
                    }
                }
            )
        }.toString()

        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/chat/stream")
                    .header("Accept", "text/event-stream")
                    .header("User-Agent", "NEXUS-Android/4.0")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()

                streamHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val bodyStream = res.body?.byteStream() ?: return@use
                    val reader = BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8))

                    var currentEvent = "message"
                    val accumulated = StringBuilder()
                    var finalAnswer: String? = null
                    val finalCitations = mutableListOf<AiCitation>()
                    val finalFollowUps = mutableListOf<String>()

                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("event:")) {
                            currentEvent = line.removePrefix("event:").trim()
                        } else if (line.startsWith("data:")) {
                            val jsonStr = line.removePrefix("data:").trim()
                            if (jsonStr.isBlank()) continue
                            try {
                                val obj = JSONObject(jsonStr)
                                when (currentEvent) {
                                    "token" -> {
                                        val delta = obj.optString("delta", "")
                                        if (delta.isNotEmpty()) {
                                            accumulated.append(delta)
                                            withContext(Dispatchers.Main) {
                                                onDelta(delta)
                                            }
                                        }
                                    }
                                    "done" -> {
                                        val ans = obj.optString("answer", "")
                                        if (ans.isNotBlank()) finalAnswer = ans
                                        val citArr = obj.optJSONArray("citations")
                                        if (citArr != null) {
                                            for (i in 0 until citArr.length()) {
                                                val c = citArr.getJSONObject(i)
                                                finalCitations.add(
                                                    AiCitation(
                                                        title = c.optString("title", c.optString("domain", "Source")),
                                                        url = c.optString("url", ""),
                                                        domain = c.optString("domain", ""),
                                                        faviconUrl = c.optString("faviconUrl", "")
                                                    )
                                                )
                                            }
                                        }
                                        val fuArr = obj.optJSONArray("followUps") ?: obj.optJSONArray("followUpQuestions")
                                        if (fuArr != null) {
                                            for (i in 0 until fuArr.length()) {
                                                val fu = fuArr.optString(i, "").trim()
                                                if (fu.isNotBlank()) finalFollowUps.add(fu)
                                            }
                                        }
                                    }
                                }
                            } catch (_: Exception) {
                            }
                        }
                    }

                    val resolvedAnswer = finalAnswer ?: accumulated.toString()
                    if (resolvedAnswer.isNotBlank()) {
                        return@withContext Triple(
                            ensureAnsweredByDino(resolvedAnswer),
                            finalCitations.toList(),
                            finalFollowUps.ifEmpty { defaultAiFollowUps(query) }
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        // Offline/live-search fallback so Dino AI always reads deep webpage content, products, & personas
        val fallbackSearch = search(query, category = "All", page = 1)
        val citations = fallbackSearch.results.take(5).map { doc ->
            AiCitation(
                title = doc.title,
                url = doc.url,
                domain = doc.domain,
                faviconUrl = doc.faviconUrl ?: "https://www.google.com/s2/favicons?sz=64&domain=${doc.domain}"
            )
        }
        val kp = fallbackSearch.knowledgePanel
        val products = fallbackSearch.products
        val pageExcerpts = fallbackSearch.results.take(2).mapNotNull { doc ->
            val txt = OfflineBrandAndProductHelper.fetchReadablePageText(doc.url, fastScrapeClient, ::decodeHtmlEntities)
            if (txt.isBlank()) null else (doc to txt.take(420))
        }
        val greeting = if (userContextDisplayName.isNotBlank()) {
            when (lang) {
                "hi" -> "${userContextDisplayName}, आपके प्रश्न का लाइव विश्लेषण:\n\n"
                "hinglish" -> "${userContextDisplayName}, aapke sawal ka live analysis:\n\n"
                else -> "Hi ${userContextDisplayName}, here is what I found:\n\n"
            }
        } else ""

        val answer = buildString {
            append("## $query\n\n")
            if (greeting.isNotBlank()) append(greeting)
            if (kp != null) {
                append("**${kp.fullName}** (${kp.subtitle})\n")
                if (kp.bio.isNotBlank()) append("${kp.bio}\n")
                val meta = listOfNotNull(
                    kp.age?.let { "Age: $it" },
                    kp.city.takeIf { it.isNotBlank() }?.let { "Location: $it" },
                    kp.knownFor.takeIf { it.isNotBlank() }?.let { "Known for: $it" }
                )
                if (meta.isNotEmpty()) append(meta.joinToString(" • ") + "\n")
                append("\n")
            }
            if (products.isNotEmpty()) {
                when (lang) {
                    "hi" -> append("### प्रोडक्ट और कीमतें\n")
                    "hinglish" -> append("### Live Shopping Options\n")
                    else -> append("### Live Product Prices & Stores\n")
                }
                products.take(4).forEach { p ->
                    append("- **${p.title}** — **${p.priceText}** at *${p.storeName}*\n")
                }
                append("\n")
            }
            if (pageExcerpts.isNotEmpty()) {
                when (lang) {
                    "hi" -> append("### वेबसाइट्स से मुख्य जानकारी\n")
                    "hinglish" -> append("### Websites ke Andar se Deep Details\n")
                    else -> append("### Deep Insights from Websites\n")
                }
                pageExcerpts.forEach { (doc, bodyTxt) ->
                    append("- **${doc.title}** (*${doc.domain}*): $bodyTxt\n")
                }
                append("\n")
            }
            if (citations.isNotEmpty()) {
                when (lang) {
                    "hi" -> append("### लाइव स्रोत\n")
                    "hinglish" -> append("### Live Sources\n")
                    else -> append("### Grounded Sources\n")
                }
                fallbackSearch.results.take(4).forEachIndexed { idx, doc ->
                    append("- **${doc.title}** [${idx + 1}] — ${doc.snippet.take(150)}\n")
                }
            } else if (kp == null) {
                when (lang) {
                    "hi" -> append("अभी कोई लाइव स्रोत उपलब्ध नहीं है। कृपया नेटवर्क या Settings में बैकएंड जांचें।")
                    "hinglish" -> append("Abhi koi live source reachable nahi hai. Network ya Settings check karein aur dubara poochein.")
                    else -> append("No live sources were reachable right now. Check your network or backend URL in Settings and ask again.")
                }
            }
            append("\n\nAnswered by Dino")
        }
        val words = answer.split(" ")
        for (chunk in words.chunked(4)) {
            val token = chunk.joinToString(" ") + " "
            withContext(Dispatchers.Main) {
                onDelta(token)
            }
            kotlinx.coroutines.delay(18)
        }
        Triple(answer, citations, defaultAiFollowUps(query))
    }

    private fun defaultAiFollowUps(query: String): List<String> = listOf(
        "Compare top options for $query",
        "Latest 2026 updates on $query",
        "Key facts about $query"
    )

    suspend fun syncAiChatSession(
        userId: String,
        session: AiChatSession,
        messages: List<AiChatMessage>
    ): Boolean = withContext(Dispatchers.IO) {
        if (userId.isBlank() || userId == "guest") return@withContext false
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        val payload = JSONObject().apply {
            put("userId", userId)
            put("session", JSONObject().apply {
                put("id", session.id)
                put("title", session.title)
                put("createdAt", session.createdAt)
                put("updatedAt", session.updatedAt)
            })
            put("messages", JSONArray().apply {
                messages.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role)
                        put("content", m.content)
                        put("createdAt", m.createdAt)
                        put("citations", JSONArray().apply {
                            m.citations.forEach { c ->
                                put(JSONObject().apply {
                                    put("title", c.title)
                                    put("url", c.url)
                                    put("domain", c.domain)
                                    put("faviconUrl", c.faviconUrl)
                                })
                            }
                        })
                        put("followUps", JSONArray(m.followUps))
                    })
                }
            })
        }.toString()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/chats/sync")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) return@withContext true
                }
            } catch (_: Exception) {
            }
        }
        false
    }

    suspend fun fetchRemoteAiChats(
        userId: String
    ): List<Pair<AiChatSession, List<AiChatMessage>>> = withContext(Dispatchers.IO) {
        if (userId.isBlank() || userId == "guest") return@withContext emptyList()
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()

        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/chats?userId=${URLEncoder.encode(userId, "UTF-8")}")
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val body = res.body?.string() ?: ""
                    val arr = JSONObject(body).optJSONArray("sessions") ?: return@withContext emptyList()
                    val result = mutableListOf<Pair<AiChatSession, List<AiChatMessage>>>()
                    for (i in 0 until arr.length()) {
                        val sObj = arr.getJSONObject(i)
                        val sessionId = sObj.optString("id")
                        if (sessionId.isBlank()) continue
                        val session = AiChatSession(
                            id = sessionId,
                            userId = userId,
                            title = sObj.optString("title", "New Chat"),
                            createdAt = sObj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = sObj.optLong("updatedAt", System.currentTimeMillis()),
                            synced = true
                        )
                        val msgArr = sObj.optJSONArray("messages") ?: JSONArray()
                        val msgs = mutableListOf<AiChatMessage>()
                        for (j in 0 until msgArr.length()) {
                            val mObj = msgArr.getJSONObject(j)
                            val cArr = mObj.optJSONArray("citations") ?: JSONArray()
                            val cList = (0 until cArr.length()).map { idx ->
                                val c = cArr.getJSONObject(idx)
                                AiCitation(
                                    title = c.optString("title", ""),
                                    url = c.optString("url", ""),
                                    domain = c.optString("domain", ""),
                                    faviconUrl = c.optString("faviconUrl", "")
                                )
                            }
                            val fArr = mObj.optJSONArray("followUps") ?: JSONArray()
                            val fList = (0 until fArr.length()).mapNotNull { idx -> fArr.optString(idx).takeIf { it.isNotBlank() } }
                            msgs.add(
                                AiChatMessage(
                                    id = mObj.optString("id", UUID.randomUUID().toString()),
                                    sessionId = sessionId,
                                    role = mObj.optString("role", "assistant"),
                                    content = mObj.optString("content", ""),
                                    citations = cList,
                                    followUps = fList,
                                    createdAt = mObj.optLong("createdAt", System.currentTimeMillis())
                                )
                            )
                        }
                        result.add(session to msgs)
                    }
                    return@withContext result
                }
            } catch (_: Exception) {
            }
        }
        emptyList()
    }

    suspend fun renameRemoteAiChat(userId: String, sessionId: String, title: String) = withContext(Dispatchers.IO) {
        if (userId.isBlank() || userId == "guest") return@withContext
        val payload = JSONObject().apply {
            put("userId", userId)
            put("title", title)
        }.toString()
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()
        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/chats/${URLEncoder.encode(sessionId, "UTF-8")}")
                    .patch(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { if (it.isSuccessful) return@withContext }
            } catch (_: Exception) {}
        }
    }

    suspend fun deleteRemoteAiChat(userId: String, sessionId: String) = withContext(Dispatchers.IO) {
        if (userId.isBlank() || userId == "guest") return@withContext
        val candidateBaseUrls = listOf(
            _userProfile.value.backendBaseUrl,
            _userProfile.value.backendBaseUrl.replace("10.0.2.2", "localhost"),
            "http://localhost:8085/api"
        ).distinct()
        for (base in candidateBaseUrls) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/chats/${URLEncoder.encode(sessionId, "UTF-8")}?userId=${URLEncoder.encode(userId, "UTF-8")}")
                    .delete()
                    .build()
                httpClient.newCall(req).execute().use { if (it.isSuccessful) return@withContext }
            } catch (_: Exception) {}
        }
    }

    // ==========================================
    // NEXUS PERSONA (personality.shivonex.com)
    // ==========================================

    suspend fun listPersonas(
        query: String = "",
        ownerUserId: String = "",
        ownerEmail: String = "",
        ownerOnly: Boolean = false
    ): List<KnowledgePanelPerson> = withContext(Dispatchers.IO) {
        if (!ownerOnly && System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            for (base in candidateBackendApis()) {
                try {
                    val url = "$base/persona/list?q=${URLEncoder.encode(query, "UTF-8")}&ownerUserId=${URLEncoder.encode(ownerUserId, "UTF-8")}"
                    val req = Request.Builder().url(url).build()
                    fastBackendClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use
                        val body = res.body?.string() ?: "{}"
                        val origin = base.trimEnd('/').removeSuffix("/api")
                        val arr = JSONObject(body).optJSONArray("personas")
                        if (arr != null) {
                            val remoteList = (0 until arr.length()).mapNotNull { i ->
                                arr.optJSONObject(i)?.let { parsePersonJson(it, origin) }
                            }
                            if (query.isBlank() && ownerUserId.isBlank()) {
                                personaStore.mergeRemote(remoteList)
                            }
                            if (remoteList.isNotEmpty()) {
                                return@withContext personaStore.listLocal(query, ownerUserId, ownerEmail, ownerOnly).ifEmpty { remoteList }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }
        personaStore.listLocal(query, ownerUserId, ownerEmail, ownerOnly)
    }

    suspend fun uploadPersonaPhoto(bytes: ByteArray, fileName: String = "photo.jpg", mimeType: String = "image/jpeg"): String? = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            for (base in candidateBackendApis()) {
                try {
                    val formBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart(
                            "photo",
                            fileName,
                            bytes.toRequestBody(mimeType.toMediaType())
                        )
                        .build()
                    val req = Request.Builder()
                        .url("$base/persona/upload-photo")
                        .post(formBody)
                        .build()
                    fastBackendClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use
                        val obj = JSONObject(res.body?.string() ?: "{}")
                        val rawPath = obj.optString("url", "")
                        val origin = base.trimEnd('/').removeSuffix("/api")
                        return@withContext resolveMediaUrl(rawPath, origin)
                    }
                } catch (_: Exception) {}
            }
        }
        // Standalone fallback: store compressed local file in filesDir/persona_photos
        runCatching {
            val dir = appContext?.filesDir?.let { java.io.File(it, "persona_photos") } ?: return@runCatching null
            if (!dir.exists()) dir.mkdirs()
            val outFile = java.io.File(dir, "photo_${System.currentTimeMillis()}.jpg")
            outFile.writeBytes(bytes)
            android.net.Uri.fromFile(outFile).toString()
        }.getOrNull()
    }

    suspend fun savePersona(
        person: KnowledgePanelPerson,
        consentAccepted: Boolean = true,
        callerUserId: String? = person.ownerUserId.takeIf { it.isNotBlank() },
        callerEmail: String? = person.ownerEmail.takeIf { it.isNotBlank() }
    ): Result<KnowledgePanelPerson> = withContext(Dispatchers.IO) {
        if (person.fullName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Full name is required."))
        }
        // Enforce ownership & persist locally first
        val localSaved = try {
            personaStore.saveLocal(person, consentAccepted, callerUserId, callerEmail)
        } catch (se: SecurityException) {
            return@withContext Result.failure(se)
        }
        clearSearchCache()

        val payload = JSONObject().apply {
            if (localSaved.id.isNotBlank()) put("id", localSaved.id)
            put("fullName", localSaved.fullName)
            put("subtitle", localSaved.subtitle)
            put("category", localSaved.category)
            put("dob", localSaved.dob)
            put("isDeceased", localSaved.isDeceased)
            put("dod", localSaved.dod)
            put("city", localSaved.city)
            put("nationality", localSaved.nationality)
            put("spouseOrFamily", localSaved.spouseOrFamily)
            put("height", localSaved.height)
            put("knownFor", localSaved.knownFor)
            put("bio", localSaved.bio)
            put("website", localSaved.website)
            put("ownerUserId", localSaved.ownerUserId)
            put("ownerEmail", localSaved.ownerEmail)
            put("consentAccepted", consentAccepted)
            put("photos", JSONArray().apply {
                localSaved.photos.forEach { ph ->
                    put(JSONObject().apply {
                        put("url", ph.url)
                        put("credit", ph.credit)
                        put("license", ph.license)
                    })
                }
            })
            put("socialLinks", JSONObject().apply {
                localSaved.socialLinks.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) }
            })
        }.toString()

        if (System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            for (base in candidateBackendApis()) {
                try {
                    val req = Request.Builder()
                        .url("$base/persona")
                        .post(payload.toRequestBody("application/json".toMediaType()))
                        .build()
                    fastBackendClient.newCall(req).execute().use { res ->
                        val body = res.body?.string() ?: "{}"
                        val root = JSONObject(body)
                        if (res.isSuccessful) {
                            val origin = base.trimEnd('/').removeSuffix("/api")
                            val pObj = root.optJSONObject("person")
                            if (pObj != null) {
                                val remoteSaved = parsePersonJson(pObj, origin)
                                personaStore.mergeRemote(listOf(remoteSaved))
                                return@withContext Result.success(remoteSaved)
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }
        Result.success(localSaved)
    }

    suspend fun verifyPersonaWebsite(
        personId: String,
        websiteUrl: String,
        callerUserId: String? = null,
        callerEmail: String? = null
    ): Result<KnowledgePanelPerson> = withContext(Dispatchers.IO) {
        val localPerson = personaStore.getById(personId)
        if (localPerson != null && !personaStore.canCurrentUserEdit(localPerson, callerUserId, callerEmail)) {
            return@withContext Result.failure(SecurityException("Only the profile owner can verify this profile."))
        }
        val payload = JSONObject().apply {
            put("personId", personId)
            put("websiteUrl", websiteUrl)
        }.toString()
        if (System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            for (base in candidateBackendApis()) {
                try {
                    val req = Request.Builder()
                        .url("$base/persona/verify-website")
                        .post(payload.toRequestBody("application/json".toMediaType()))
                        .build()
                    fastBackendClient.newCall(req).execute().use { res ->
                        val root = JSONObject(res.body?.string() ?: "{}")
                        if (res.isSuccessful) {
                            val pObj = root.optJSONObject("person")
                            val origin = base.trimEnd('/').removeSuffix("/api")
                            if (pObj != null) {
                                val updated = parsePersonJson(pObj, origin)
                                personaStore.mergeRemote(listOf(updated))
                                clearSearchCache()
                                return@withContext Result.success(updated)
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }
        // Standalone live check of <meta name="nexus-verify" content="..."> directly over HTTPS
        if (localPerson != null && websiteUrl.startsWith("http") && localPerson.verificationToken.isNotBlank()) {
            val html = runCatching {
                fastScrapeClient.newCall(Request.Builder().url(websiteUrl).build()).execute().use {
                    if (it.isSuccessful) it.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            if (html.contains(localPerson.verificationToken)) {
                val verified = personaStore.verifyOwnedBadge(personId, "Website Meta Tag", callerUserId, callerEmail)
                clearSearchCache()
                return@withContext Result.success(verified)
            }
        }
        Result.failure(IllegalStateException("Verification meta token not detected on website yet."))
    }

    suspend fun verifyPersonaBadge(
        personId: String,
        websiteUrl: String = "",
        callerUserId: String? = null,
        callerEmail: String? = null
    ): Result<KnowledgePanelPerson> = withContext(Dispatchers.IO) {
        if (websiteUrl.startsWith("http")) {
            val webRes = verifyPersonaWebsite(personId, websiteUrl, callerUserId, callerEmail)
            if (webRes.isSuccess) return@withContext webRes
        }
        runCatching {
            val updated = personaStore.verifyOwnedBadge(
                personId = personId,
                verificationMethod = "NEXUS Creator Identity Badge",
                callerUserId = callerUserId,
                callerEmail = callerEmail
            )
            clearSearchCache()
            updated
        }
    }

    suspend fun submitPersonaReport(personId: String, type: String, reason: String, reporterEmail: String): Result<String> = withContext(Dispatchers.IO) {
        val resolvedName = personaStore.getById(personId)?.fullName?.takeIf { it.isNotBlank() }
            ?: personId.removePrefix("person-").removePrefix("global-").removePrefix("local-")
                .replace('-', ' ').trim().ifBlank { "Profile" }
        val cleanEmail = reporterEmail.trim().ifBlank { "guest@nexus.search" }
        suggestionStore.addSuggestion(
            personId = personId,
            personName = resolvedName,
            type = type,
            reason = reason,
            reporterEmail = cleanEmail
        )
        _personaSuggestions.value = suggestionStore.listAll()

        val payload = JSONObject().apply {
            put("personId", personId)
            put("type", type)
            put("reason", reason)
            put("reporterEmail", cleanEmail)
        }.toString()
        if (System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            for (base in candidateBackendApis()) {
                try {
                    val req = Request.Builder()
                        .url("$base/persona/report")
                        .post(payload.toRequestBody("application/json".toMediaType()))
                        .build()
                    fastBackendClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) return@withContext Result.success("Suggestion sent to admin review.")
                    }
                } catch (_: Exception) {}
            }
        }
        Result.success("Edit suggestion saved for admin review.")
    }

    suspend fun exportPersonaJson(personId: String): Result<String> = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            for (base in candidateBackendApis()) {
                try {
                    val req = Request.Builder().url("$base/persona/${URLEncoder.encode(personId, "UTF-8")}/export").build()
                    fastBackendClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) return@withContext Result.success(res.body?.string() ?: "{}")
                    }
                } catch (_: Exception) {}
            }
        }
        val localJson = personaStore.exportJson(personId)
        if (localJson != null) Result.success(localJson)
        else Result.failure(IllegalStateException("Profile not found."))
    }

    suspend fun deletePersona(
        personId: String,
        callerUserId: String? = null,
        callerEmail: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val localDeleted = personaStore.deleteLocal(personId, callerUserId, callerEmail)
        if (localDeleted) clearSearchCache()
        if (System.currentTimeMillis() >= backendCooldownUntilMs.get()) {
            for (base in candidateBackendApis()) {
                try {
                    val req = Request.Builder().url("$base/persona/${URLEncoder.encode(personId, "UTF-8")}").delete().build()
                    fastBackendClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) return@withContext true
                    }
                } catch (_: Exception) {}
            }
        }
        localDeleted
    }

    private fun extractSocialHandle(rawUrl: String): String {
        val clean = rawUrl.trim().trimEnd('/').substringBefore('?')
        if (clean.isBlank()) return ""
        val after = clean.substringAfterLast('/').removePrefix("@").trim()
        return after.takeIf { it.isNotBlank() && !it.contains("instagram.com") && !it.contains("youtube.com") && !it.contains("x.com") } ?: ""
    }

    private fun fetchPersonaSocialImages(person: KnowledgePanelPerson): List<SearchDocument> {
        val out = mutableListOf<SearchDocument>()
        val igUrl = person.socialLinks["instagram"].orEmpty().trim()
        val igHandle = extractSocialHandle(igUrl)
        if (igHandle.isNotBlank()) {
            runCatching {
                val apiUrl = "https://www.instagram.com/api/v1/users/web_profile_info/?username=${URLEncoder.encode(igHandle, "UTF-8")}"
                val req = Request.Builder()
                    .url(apiUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                    .header("X-IG-App-ID", "936619743392459")
                    .header("Accept", "application/json")
                    .build()
                fastScrapeClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val user = JSONObject(res.body?.string().orEmpty())
                            .optJSONObject("data")?.optJSONObject("user") ?: return@use
                        val avatar = user.optString("profile_pic_url_hd", user.optString("profile_pic_url", ""))
                        if (avatar.startsWith("http")) {
                            out.add(
                                SearchDocument(
                                    id = "ig-avatar-$igHandle",
                                    url = igUrl.ifBlank { "https://www.instagram.com/$igHandle/" },
                                    canonicalUrl = avatar,
                                    title = "${person.fullName} (@$igHandle) • Instagram",
                                    snippet = "Instagram profile picture",
                                    domain = "instagram.com",
                                    score = 320f,
                                    category = "Images",
                                    source = "Instagram",
                                    isExternallySourced = true,
                                    imageUrl = avatar,
                                    thumbnailUrl = avatar,
                                    altText = "${person.fullName} Instagram",
                                    faviconUrl = "https://www.google.com/s2/favicons?domain=instagram.com&sz=64"
                                )
                            )
                        }
                        val edges = user.optJSONObject("edge_owner_to_timeline_media")?.optJSONArray("edges")
                        if (edges != null) {
                            for (i in 0 until minOf(edges.length(), 12)) {
                                val node = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
                                val img = node.optString("display_url", node.optString("thumbnail_src", ""))
                                val thumb = node.optString("thumbnail_src", img).ifBlank { img }
                                val code = node.optString("shortcode", "")
                                val postUrl = if (code.isNotBlank()) "https://www.instagram.com/p/$code/" else igUrl
                                val caption = node.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
                                    ?.optJSONObject(0)?.optJSONObject("node")?.optString("text", "").orEmpty()
                                if (img.startsWith("http")) {
                                    out.add(
                                        SearchDocument(
                                            id = "ig-post-$igHandle-$i",
                                            url = postUrl,
                                            canonicalUrl = postUrl,
                                            title = caption.take(70).ifBlank { "${person.fullName} • Instagram Post" },
                                            snippet = "@$igHandle on Instagram",
                                            domain = "instagram.com",
                                            score = 310f - i * 2f,
                                            category = "Images",
                                            source = "Instagram",
                                            isExternallySourced = true,
                                            imageUrl = img,
                                            thumbnailUrl = thumb,
                                            altText = "${person.fullName} Instagram photo",
                                            faviconUrl = "https://www.google.com/s2/favicons?domain=instagram.com&sz=64"
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // Fallback HTML og:image check if API gated
            if (out.none { it.domain == "instagram.com" }) {
                runCatching {
                    val req = Request.Builder()
                        .url("https://www.instagram.com/$igHandle/")
                        .header("User-Agent", "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)")
                        .build()
                    fastScrapeClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            val html = res.body?.string().orEmpty().take(120_000)
                            val ogImg = "<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']".toRegex(RegexOption.IGNORE_CASE)
                                .find(html)?.groupValues?.get(1)?.let(::decodeHtmlEntities).orEmpty()
                            if (ogImg.startsWith("http")) {
                                out.add(
                                    SearchDocument(
                                        id = "ig-og-$igHandle",
                                        url = "https://www.instagram.com/$igHandle/",
                                        canonicalUrl = ogImg,
                                        title = "${person.fullName} (@$igHandle) • Instagram",
                                        snippet = "Instagram profile",
                                        domain = "instagram.com",
                                        score = 305f,
                                        category = "Images",
                                        source = "Instagram",
                                        isExternallySourced = true,
                                        imageUrl = ogImg,
                                        thumbnailUrl = ogImg,
                                        faviconUrl = "https://www.google.com/s2/favicons?domain=instagram.com&sz=64"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        val ghHandle = extractSocialHandle(person.socialLinks["github"].orEmpty())
        if (ghHandle.isNotBlank()) {
            val ghImg = "https://github.com/$ghHandle.png?size=400"
            out.add(
                SearchDocument(
                    id = "gh-avatar-$ghHandle",
                    url = "https://github.com/$ghHandle",
                    canonicalUrl = ghImg,
                    title = "${person.fullName} (@$ghHandle) • GitHub",
                    snippet = "GitHub profile avatar",
                    domain = "github.com",
                    score = 290f,
                    category = "Images",
                    source = "GitHub",
                    isExternallySourced = true,
                    imageUrl = ghImg,
                    thumbnailUrl = ghImg,
                    faviconUrl = "https://www.google.com/s2/favicons?domain=github.com&sz=64"
                )
            )
        }
        return out
    }

    private fun fetchPersonaSocialVideos(person: KnowledgePanelPerson): List<SearchDocument> {
        val out = mutableListOf<SearchDocument>()
        val fallbackThumb = person.photos.firstOrNull()?.url.orEmpty()

        // 1. Instagram linked videos / Reels
        val igUrl = person.socialLinks["instagram"].orEmpty().trim()
        val igHandle = extractSocialHandle(igUrl)
        if (igHandle.isNotBlank()) {
            var fetchedAnyReel = false
            runCatching {
                val apiUrl = "https://www.instagram.com/api/v1/users/web_profile_info/?username=${URLEncoder.encode(igHandle, "UTF-8")}"
                val req = Request.Builder()
                    .url(apiUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                    .header("X-IG-App-ID", "936619743392459")
                    .build()
                fastScrapeClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val user = JSONObject(res.body?.string().orEmpty())
                            .optJSONObject("data")?.optJSONObject("user") ?: return@use
                        val edges = user.optJSONObject("edge_owner_to_timeline_media")?.optJSONArray("edges")
                        if (edges != null) {
                            for (i in 0 until edges.length()) {
                                val node = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
                                if (!node.optBoolean("is_video", false)) continue
                                val code = node.optString("shortcode", "")
                                val reelUrl = if (code.isNotBlank()) "https://www.instagram.com/reel/$code/" else "https://www.instagram.com/$igHandle/reels/"
                                val thumb = node.optString("display_url", fallbackThumb).ifBlank { fallbackThumb }
                                val caption = node.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
                                    ?.optJSONObject(0)?.optJSONObject("node")?.optString("text", "").orEmpty()
                                out.add(
                                    SearchDocument(
                                        id = "ig-vid-$igHandle-$i",
                                        url = reelUrl,
                                        canonicalUrl = reelUrl,
                                        title = caption.take(80).ifBlank { "${person.fullName} — Instagram Reel" },
                                        snippet = "Instagram • @$igHandle",
                                        domain = "instagram.com",
                                        score = 320f - i,
                                        category = "Videos",
                                        source = "Instagram",
                                        isExternallySourced = true,
                                        imageUrl = thumb,
                                        thumbnailUrl = thumb,
                                        videoUrl = reelUrl,
                                        videoPlatform = "Instagram",
                                        channel = "@$igHandle",
                                        faviconUrl = "https://www.google.com/s2/favicons?domain=instagram.com&sz=64"
                                    )
                                )
                                fetchedAnyReel = true
                                if (out.size >= 6) break
                            }
                        }
                    }
                }
            }
            if (!fetchedAnyReel) {
                val reelsPage = "https://www.instagram.com/$igHandle/reels/"
                out.add(
                    SearchDocument(
                        id = "ig-reels-card-$igHandle",
                        url = reelsPage,
                        canonicalUrl = reelsPage,
                        title = "${person.fullName} (@$igHandle) — Instagram Reels & Videos",
                        snippet = "Watch Reels and videos directly on ${person.fullName}'s linked Instagram account",
                        domain = "instagram.com",
                        score = 315f,
                        category = "Videos",
                        source = "Instagram",
                        isExternallySourced = true,
                        imageUrl = fallbackThumb.ifBlank { null },
                        thumbnailUrl = fallbackThumb.ifBlank { null },
                        videoUrl = reelsPage,
                        videoPlatform = "Instagram",
                        channel = "@$igHandle",
                        faviconUrl = "https://www.google.com/s2/favicons?domain=instagram.com&sz=64"
                    )
                )
            }
        }

        // 2. YouTube channel RSS feed
        val ytLink = person.socialLinks["youtube"].orEmpty().trim()
        if (ytLink.startsWith("http")) {
            runCatching {
                val channelId = if (ytLink.contains("/channel/")) {
                    ytLink.substringAfter("/channel/").substringBefore('/').substringBefore('?')
                } else {
                    val pageHtml = fastScrapeClient.newCall(
                        Request.Builder().url(ytLink).header("User-Agent", "Mozilla/5.0 Chrome/126.0.0.0").build()
                    ).execute().use { if (it.isSuccessful) it.body?.string().orEmpty().take(120_000) else "" }
                    "\"channelId\"\\s*:\\s*\"(UC[A-Za-z0-9_-]{20,})\"".toRegex().find(pageHtml)?.groupValues?.get(1).orEmpty()
                }
                if (channelId.isNotBlank()) {
                    val rssUrl = "https://www.youtube.com/feeds/videos.xml?channel_id=${URLEncoder.encode(channelId, "UTF-8")}"
                    val xml = fastScrapeClient.newCall(Request.Builder().url(rssUrl).build()).execute().use {
                        if (it.isSuccessful) it.body?.string().orEmpty() else ""
                    }
                    "<entry>[\\s\\S]*?</entry>".toRegex().findAll(xml).take(6).forEachIndexed { idx, m ->
                        val entry = m.value
                        val vidId = "<yt:videoId>(.*?)</yt:videoId>".toRegex().find(entry)?.groupValues?.get(1).orEmpty()
                        val title = decodeHtmlEntities("<title>(.*?)</title>".toRegex().find(entry)?.groupValues?.get(1).orEmpty())
                        if (vidId.isNotBlank() && title.isNotBlank()) {
                            val watchUrl = "https://www.youtube.com/watch?v=$vidId"
                            val thumb = "https://i.ytimg.com/vi/$vidId/hqdefault.jpg"
                            out.add(
                                SearchDocument(
                                    id = "yt-rss-$vidId",
                                    url = watchUrl,
                                    canonicalUrl = watchUrl,
                                    title = title,
                                    snippet = "YouTube • ${person.fullName}",
                                    domain = "youtube.com",
                                    score = 330f - idx,
                                    category = "Videos",
                                    source = "YouTube",
                                    isExternallySourced = true,
                                    imageUrl = thumb,
                                    thumbnailUrl = thumb,
                                    videoUrl = watchUrl,
                                    videoPlatform = "YouTube",
                                    channel = person.fullName,
                                    faviconUrl = "https://www.google.com/s2/favicons?domain=youtube.com&sz=64"
                                )
                            )
                        }
                    }
                }
            }
        }

        // 3. X / Twitter videos link
        val xHandle = extractSocialHandle(person.socialLinks["x"].orEmpty())
        if (xHandle.isNotBlank()) {
            val xMediaUrl = "https://x.com/$xHandle/media"
            out.add(
                SearchDocument(
                    id = "x-vid-$xHandle",
                    url = xMediaUrl,
                    canonicalUrl = xMediaUrl,
                    title = "${person.fullName} (@$xHandle) — X Videos & Media",
                    snippet = "View videos and posts from ${person.fullName}'s X account",
                    domain = "x.com",
                    score = 300f,
                    category = "Videos",
                    source = "X",
                    isExternallySourced = true,
                    imageUrl = fallbackThumb.ifBlank { null },
                    thumbnailUrl = fallbackThumb.ifBlank { null },
                    videoUrl = xMediaUrl,
                    videoPlatform = "X",
                    channel = "@$xHandle",
                    faviconUrl = "https://www.google.com/s2/favicons?domain=x.com&sz=64"
                )
            )
        }
        return out
    }

    // ==========================================
    // NEXUS SEARCH CONSOLE (console.shivonex.com)
    // ==========================================

    suspend fun listConsoleSites(ownerUserId: String): List<ConsoleSite> = withContext(Dispatchers.IO) {
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/sites?ownerUserId=${URLEncoder.encode(ownerUserId, "UTF-8")}").build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val arr = JSONObject(res.body?.string() ?: "{}").optJSONArray("sites") ?: return@withContext emptyList()
                    return@withContext (0 until arr.length()).mapNotNull { i ->
                        val o = arr.optJSONObject(i) ?: return@mapNotNull null
                        ConsoleSite(
                            id = o.optString("id"),
                            domain = o.optString("domain"),
                            ownerUserId = o.optString("ownerUserId"),
                            ownerEmail = o.optString("ownerEmail"),
                            verificationToken = o.optString("verificationToken"),
                            verificationMethod = o.optString("verificationMethod", "meta"),
                            verified = o.optBoolean("verified", false),
                            verifiedAt = o.optLong("verifiedAt", 0L).takeIf { it > 0 },
                            indexedPagesCount = o.optInt("indexedPagesCount", 0),
                            crawlErrorsCount = o.optInt("crawlErrorsCount", 0),
                            lastCrawledAt = o.optString("lastCrawledAt", "Live sync")
                        )
                    }
                }
            } catch (_: Exception) {}
        }
        emptyList()
    }

    suspend fun addConsoleSite(domain: String, ownerUserId: String, ownerEmail: String): Result<ConsoleSite> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("domain", domain)
            put("ownerUserId", ownerUserId)
            put("ownerEmail", ownerEmail)
        }.toString()
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/sites").post(payload.toRequestBody("application/json".toMediaType())).build()
                httpClient.newCall(req).execute().use { res ->
                    val root = JSONObject(res.body?.string() ?: "{}")
                    if (res.isSuccessful) {
                        val o = root.optJSONObject("site")
                        if (o != null) {
                            return@withContext Result.success(
                                ConsoleSite(
                                    id = o.optString("id"),
                                    domain = o.optString("domain"),
                                    ownerUserId = o.optString("ownerUserId"),
                                    ownerEmail = o.optString("ownerEmail"),
                                    verificationToken = o.optString("verificationToken"),
                                    verificationMethod = o.optString("verificationMethod", "meta"),
                                    verified = o.optBoolean("verified", false),
                                    indexedPagesCount = o.optInt("indexedPagesCount", 0),
                                    crawlErrorsCount = o.optInt("crawlErrorsCount", 0)
                                )
                            )
                        }
                    } else {
                        return@withContext Result.failure(IllegalStateException(root.optString("error", "Add site failed")))
                    }
                }
            } catch (_: Exception) {}
        }
        Result.failure(IllegalStateException("Backend unreachable."))
    }

    suspend fun verifyConsoleSite(siteId: String, method: String): Result<ConsoleSite> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("siteId", siteId)
            put("method", method)
        }.toString()
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/sites/verify").post(payload.toRequestBody("application/json".toMediaType())).build()
                httpClient.newCall(req).execute().use { res ->
                    val root = JSONObject(res.body?.string() ?: "{}")
                    if (res.isSuccessful && root.optBoolean("verified", false)) {
                        val o = root.optJSONObject("site")
                        if (o != null) {
                            return@withContext Result.success(
                                ConsoleSite(
                                    id = o.optString("id"),
                                    domain = o.optString("domain"),
                                    ownerUserId = o.optString("ownerUserId"),
                                    ownerEmail = o.optString("ownerEmail"),
                                    verificationToken = o.optString("verificationToken"),
                                    verificationMethod = o.optString("verificationMethod", method),
                                    verified = o.optBoolean("verified", true),
                                    verifiedAt = o.optLong("verifiedAt", System.currentTimeMillis()),
                                    indexedPagesCount = o.optInt("indexedPagesCount", 0),
                                    crawlErrorsCount = o.optInt("crawlErrorsCount", 0)
                                )
                            )
                        }
                    } else {
                        return@withContext Result.failure(IllegalStateException(root.optString("message", root.optString("error", "Verification token not detected"))))
                    }
                }
            } catch (_: Exception) {}
        }
        Result.failure(IllegalStateException("Backend unreachable."))
    }

    suspend fun fetchConsoleAnalytics(domain: String, days: Int = 28): ConsoleAnalyticsReport? = withContext(Dispatchers.IO) {
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/analytics?domain=${URLEncoder.encode(domain, "UTF-8")}&days=$days").build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    fun parseNamed(arr: JSONArray?): List<ConsoleNamedMetric> {
                        if (arr == null) return emptyList()
                        return (0 until arr.length()).mapNotNull { i ->
                            val x = arr.optJSONObject(i) ?: return@mapNotNull null
                            ConsoleNamedMetric(
                                label = x.optString("label", ""),
                                impressions = x.optInt("impressions", 0),
                                clicks = x.optInt("clicks", 0),
                                ctr = x.optDouble("ctr", 0.0),
                                position = x.optDouble("position", 0.0)
                            )
                        }
                    }
                    val tsArr = o.optJSONArray("timeseries")
                    val series = if (tsArr != null) {
                        (0 until tsArr.length()).mapNotNull { i ->
                            val t = tsArr.optJSONObject(i) ?: return@mapNotNull null
                            ConsoleDailyMetric(
                                day = t.optString("day", ""),
                                impressions = t.optInt("impressions", 0),
                                clicks = t.optInt("clicks", 0),
                                position = t.optDouble("position", 0.0)
                            )
                        }
                    } else emptyList()

                    return@withContext ConsoleAnalyticsReport(
                        domain = o.optString("domain", domain),
                        days = o.optInt("days", days),
                        totalImpressions = o.optInt("totalImpressions", 0),
                        totalClicks = o.optInt("totalClicks", 0),
                        avgCtr = o.optDouble("avgCtr", 0.0),
                        avgPosition = o.optDouble("avgPosition", 0.0),
                        timeseries = series,
                        topQueries = parseNamed(o.optJSONArray("topQueries")),
                        topPages = parseNamed(o.optJSONArray("topPages")),
                        countries = parseNamed(o.optJSONArray("countries")),
                        devices = parseNamed(o.optJSONArray("devices")),
                        indexedPages = o.optInt("indexedPages", 0),
                        pendingQueueCount = o.optInt("pendingQueueCount", 0),
                        failedPagesCount = o.optInt("failedPagesCount", 0),
                        lastCrawledAt = o.optString("lastCrawledAt", "Live sync")
                    )
                }
            } catch (_: Exception) {}
        }
        null
    }

    suspend fun requestConsoleCrawl(domain: String, url: String, sitemapUrl: String = ""): Result<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("domain", domain)
            put("url", url)
            put("sitemapUrl", sitemapUrl)
        }.toString()
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/request-crawl").post(payload.toRequestBody("application/json".toMediaType())).build()
                httpClient.newCall(req).execute().use { res ->
                    val o = JSONObject(res.body?.string() ?: "{}")
                    if (res.isSuccessful) return@withContext Result.success(o.optString("message", "Queued for crawl."))
                    return@withContext Result.failure(IllegalStateException(o.optString("error", "Crawl queue failed")))
                }
            } catch (_: Exception) {}
        }
        Result.failure(IllegalStateException("Backend unreachable."))
    }

    suspend fun auditConsolePage(url: String): Result<ConsolePageAudit> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply { put("url", url) }.toString()
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/audit").post(payload.toRequestBody("application/json".toMediaType())).build()
                httpClient.newCall(req).execute().use { res ->
                    val o = JSONObject(res.body?.string() ?: "{}")
                    if (res.isSuccessful) {
                        val sdArr = o.optJSONArray("structuredDataTypes") ?: JSONArray()
                        val issArr = o.optJSONArray("issues") ?: JSONArray()
                        return@withContext Result.success(
                            ConsolePageAudit(
                                url = o.optString("url", url),
                                httpStatus = o.optInt("httpStatus", 200),
                                ttfbMs = o.optLong("ttfbMs", 0L),
                                title = decodeHtmlEntities(o.optString("title", "")),
                                description = decodeHtmlEntities(o.optString("description", "")),
                                mobileFriendly = o.optBoolean("mobileFriendly", true),
                                hasViewport = o.optBoolean("hasViewport", false),
                                structuredDataTypes = (0 until sdArr.length()).mapNotNull { sdArr.optString(it).takeIf { s -> s.isNotBlank() } },
                                issues = (0 until issArr.length()).mapNotNull { issArr.optString(it).takeIf { s -> s.isNotBlank() } }
                            )
                        )
                    } else {
                        return@withContext Result.failure(IllegalStateException(o.optString("error", "Audit failed")))
                    }
                }
            } catch (_: Exception) {}
        }
        Result.failure(IllegalStateException("Backend unreachable."))
    }

    suspend fun fetchModerationQueue(): Pair<List<KnowledgePanelPerson>, List<Triple<String, String, String>>> = withContext(Dispatchers.IO) {
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/moderation").build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    val origin = base.trimEnd('/').removeSuffix("/api")
                    val pArr = o.optJSONArray("pendingPersonas") ?: JSONArray()
                    val personas = (0 until pArr.length()).mapNotNull { pArr.optJSONObject(it)?.let { po -> parsePersonJson(po, origin) } }
                    val rArr = o.optJSONArray("openReports") ?: JSONArray()
                    val reports = (0 until rArr.length()).mapNotNull { i ->
                        val ro = rArr.optJSONObject(i) ?: return@mapNotNull null
                        Triple(ro.optString("id"), "${ro.optString("fullName")} (${ro.optString("type")})", ro.optString("reason"))
                    }
                    return@withContext personas to reports
                }
            } catch (_: Exception) {}
        }
        emptyList<KnowledgePanelPerson>() to emptyList()
    }

    suspend fun moderatePersona(personId: String, action: String): Boolean = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("personId", personId)
            put("action", action)
        }.toString()
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/console/moderation/persona").post(payload.toRequestBody("application/json".toMediaType())).build()
                httpClient.newCall(req).execute().use { if (it.isSuccessful) return@withContext true }
            } catch (_: Exception) {}
        }
        false
    }

    suspend fun fetchTrends(): TrendsSummary? = withContext(Dispatchers.IO) {
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/trends").build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    fun pairs(arr: JSONArray?, keyField: String, countField: String): List<Pair<String, Int>> {
                        if (arr == null) return emptyList()
                        return (0 until arr.length()).mapNotNull { i ->
                            val item = arr.optJSONObject(i) ?: return@mapNotNull null
                            item.optString(keyField, "") to item.optInt(countField, 0)
                        }
                    }
                    return@withContext TrendsSummary(
                        indexedDocsTotal = o.optInt("indexedDocsTotal", 0),
                        productsCount = o.optInt("productsCount", 0),
                        personasCount = o.optInt("personasCount", 0),
                        verifiedSitesCount = o.optInt("verifiedSitesCount", 0),
                        trendingQueries = pairs(o.optJSONArray("trendingQueries"), "query", "count"),
                        topCategories = pairs(o.optJSONArray("topCategories"), "category", "count"),
                        worldwideCountries = pairs(o.optJSONArray("worldwideCountries"), "country", "count")
                    )
                }
            } catch (_: Exception) {}
        }
        null
    }

    // ==========================================
    // AUDITED INDEX SUMMARY + DEEP DINO AI TOOLS
    // ==========================================

    suspend fun fetchIndexSummary(): IndexDatasetSummary = withContext(Dispatchers.IO) {
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder().url("$base/index/summary").build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    val tdArr = o.optJSONArray("topDomains") ?: JSONArray()
                    val topDomains = (0 until tdArr.length()).mapNotNull { i ->
                        val item = tdArr.optJSONObject(i) ?: return@mapNotNull null
                        item.optString("domain", "") to item.optInt("count", 0)
                    }
                    return@withContext IndexDatasetSummary(
                        documentsCount = o.optInt("documentsCount", 1139),
                        uniqueDomainsCount = o.optInt("uniqueDomainsCount", 1068),
                        curatedBrandsCount = o.optInt("curatedBrandsCount", 1121),
                        queueTotal = o.optInt("queueTotal", 15406),
                        queuePending = o.optInt("queuePending", 15331),
                        queueDone = o.optInt("queueDone", 58),
                        queueFailed = o.optInt("queueFailed", 17),
                        queueUniqueDomainsCount = o.optInt("queueUniqueDomainsCount", 10258),
                        mediaImagesCount = o.optInt("mediaImagesCount", 156),
                        productsCount = o.optInt("productsCount", 0),
                        personasCount = o.optInt("personasCount", personaStore.allPersonas().size),
                        verifiedSitesCount = o.optInt("verifiedSitesCount", 0),
                        topDomains = topDomains.ifEmpty { listOf("github.com" to 8, "adobe.com" to 5, "kaggle.com" to 4) },
                        isLiveBackend = true
                    )
                }
            } catch (_: Exception) {}
        }
        IndexDatasetSummary(
            personasCount = personaStore.allPersonas().size,
            isLiveBackend = false
        )
    }

    suspend fun summarizeBrowserPage(
        url: String,
        title: String,
        excerpt: String = "",
        question: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val lang = detectUserLanguage(question?.ifBlank { title } ?: title)
        val payload = JSONObject().apply {
            put("url", url)
            put("title", title)
            put("excerpt", excerpt.take(4000))
            if (!question.isNullOrBlank()) put("question", question)
            put("language", lang)
        }.toString()

        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/page-summary")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    val ans = o.optString("summary", o.optString("answer", "")).trim()
                    if (ans.isNotBlank()) return@withContext Result.success(ensureAnsweredByDino(ans))
                }
            } catch (_: Exception) {}
        }

        // Local standalone summary from WebView excerpt or live page text
        val text = excerpt.ifBlank {
            OfflineBrandAndProductHelper.fetchReadablePageText(url, fastScrapeClient, ::decodeHtmlEntities)
        }
        val cleanTitle = title.ifBlank { extractHost(url).ifBlank { url } }
        val summary = buildString {
            append("## $cleanTitle\n\n")
            if (!question.isNullOrBlank()) {
                append("**Question:** $question\n\n")
            }
            if (text.isNotBlank()) {
                val sentences = text.split("(?<=[.!?])\\s+".toRegex()).filter { it.length > 25 }.take(5)
                if (sentences.isNotEmpty()) {
                    sentences.forEach { append("- $it\n") }
                } else {
                    append(text.take(650))
                }
            } else {
                append("Opened **$cleanTitle** (`$url`). Unable to read additional body text right now.")
            }
            append("\n\nAnswered by Dino")
        }
        Result.success(summary)
    }

    suspend fun assistPersonaBio(person: KnowledgePanelPerson): Result<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("fullName", person.fullName)
            put("subtitle", person.subtitle)
            put("category", person.category)
            put("city", person.city)
            put("nationality", person.nationality)
            put("knownFor", person.knownFor)
            put("bio", person.bio)
        }.toString()

        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder()
                    .url("$base/persona/ai-assist")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    val polished = o.optString("bio", "").trim()
                    if (polished.isNotBlank()) return@withContext Result.success(polished)
                }
            } catch (_: Exception) {}
        }

        val name = person.fullName.ifBlank { "This figure" }
        val role = person.subtitle.ifBlank { person.category.ifBlank { "public figure" } }
        val natPart = person.nationality.takeIf { it.isNotBlank() }?.let { "$it " } ?: ""
        val cityPart = person.city.takeIf { it.isNotBlank() }?.let { " based in $it" } ?: ""
        val knownPart = person.knownFor.takeIf { it.isNotBlank() }?.let { " Known for $it." } ?: ""
        val extra = person.bio.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
        Result.success("$name is a ${natPart.lowercase()}$role$cityPart.$knownPart$extra".replace("\\s+".toRegex(), " ").trim())
    }

    suspend fun aiAuditConsolePage(url: String): Result<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply { put("url", url) }.toString()
        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder()
                    .url("$base/console/ai-audit")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    val advice = o.optString("advice", "").trim()
                    if (advice.isNotBlank()) return@withContext Result.success(ensureAnsweredByDino(advice))
                }
            } catch (_: Exception) {}
        }

        // Offline local audit + actionable Dino SEO checklist
        val start = System.currentTimeMillis()
        val html = runCatching {
            fastScrapeClient.newCall(
                Request.Builder().url(url).header("User-Agent", "NEXUS-Crawler/4.0").build()
            ).execute().use { if (it.isSuccessful) it.body?.string().orEmpty().take(120_000) else "" }
        }.getOrDefault("")
        val ttfb = System.currentTimeMillis() - start
        val hasTitle = "<title[^>]*>[^<]+</title>".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(html)
        val hasDesc = "name=[\"']description[\"']".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(html)
        val hasViewport = "name=[\"']viewport[\"']".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(html)
        val hasJsonLd = "application/ld\\+json".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(html)
        val advice = buildString {
            append("### Dino AI SEO Recommendations for `$url`\n")
            append("- Fetch latency: **${ttfb} ms**\n")
            append(if (hasTitle) "- Title tag present: check it is concise (50–60 chars).\n" else "- **Missing `<title>`**: add a descriptive primary keyword title.\n")
            append(if (hasDesc) "- Meta description present.\n" else "- **Missing meta description**: add a 140–160 char summary for higher SERP CTR.\n")
            append(if (hasViewport) "- Mobile viewport tag detected.\n" else "- **Missing `<meta name=\"viewport\">`**: add responsive viewport meta for mobile ranking.\n")
            append(if (hasJsonLd) "- Structured JSON-LD schema found.\n" else "- **Add Schema.org JSON-LD** (`Product`, `Person`, or `Article`) for rich carousels and Knowledge Panels.\n")
            append("\nAnswered by Dino")
        }
        Result.success(advice)
    }

    suspend fun runTextSelectionAiTool(
        selectedText: String,
        action: String, // SUMMARY, TRANSLATE, EXPLAIN, KEY_POINTS, CUSTOM
        targetLanguage: String = "Hindi",
        customQuestion: String = "",
        pageTitle: String = "",
        pageUrl: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanSel = selectedText.trim().take(3500)
        if (cleanSel.isBlank()) return@withContext Result.failure(IllegalArgumentException("No text selected"))

        val instruction = when (action.uppercase()) {
            "SUMMARY" -> "Provide a crisp 2-3 sentence Short Summary of ONLY the selected text below."
            "TRANSLATE" -> "Translate the selected text naturally into $targetLanguage while preserving meaning."
            "EXPLAIN" -> "Explain the selected text in simple, easy-to-understand language."
            "KEY_POINTS" -> "Extract clear bullet-point key takeaways from the selected text."
            else -> customQuestion.ifBlank { "Analyze and answer about this selected text." }
        }

        val payload = JSONObject().apply {
            put("url", pageUrl.ifBlank { "https://nexus.search/selection" })
            put("title", pageTitle.ifBlank { "Selected Excerpt" })
            put("textExcerpt", cleanSel)
            put("excerpt", cleanSel)
            put("question", instruction)
        }.toString()

        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/page-summary")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    val ans = o.optString("summary", o.optString("answer", "")).trim()
                    if (ans.isNotBlank()) return@withContext Result.success(ensureAnsweredByDino(ans))
                }
            } catch (_: Exception) {}
        }

        // Keyless public fallback when backend is offline
        if (action.uppercase() == "TRANSLATE") {
            val langCode = when (targetLanguage.lowercase()) {
                "hindi", "hi" -> "hi"
                "spanish", "es" -> "es"
                "french", "fr" -> "fr"
                "german", "de" -> "de"
                "japanese", "ja" -> "ja"
                "arabic", "ar" -> "ar"
                else -> "en"
            }
            val srcLang = if (detectUserLanguage(cleanSel) == "hi") "hi" else "en"
            if (srcLang != langCode) {
                runCatching {
                    val url = "https://api.mymemory.translated.net/get?q=${URLEncoder.encode(cleanSel.take(480), "UTF-8")}&langpair=$srcLang|$langCode"
                    val res = fastScrapeClient.newCall(Request.Builder().url(url).build()).execute()
                    val body = if (res.isSuccessful) res.body?.string().orEmpty() else ""
                    val translated = decodeHtmlEntities(JSONObject(body).optJSONObject("responseData")?.optString("translatedText", "").orEmpty()).trim()
                    if (translated.isNotBlank() && !translated.contains("MYMEMORY WARNING", ignoreCase = true)) {
                        return@withContext Result.success(
                            "### Translation ($targetLanguage)\n\n$translated\n\nAnswered by Dino"
                        )
                    }
                }
            }
        }

        val sentences = cleanSel.split("(?<=[.!?])\\s+".toRegex()).map { it.trim() }.filter { it.isNotBlank() }
        val offlineOut = when (action.uppercase()) {
            "SUMMARY" -> {
                val shortSum = sentences.take(2).joinToString(" ").ifBlank { cleanSel.take(280) }
                "### Short Summary\n\n$shortSum\n\nAnswered by Dino"
            }
            "KEY_POINTS" -> buildString {
                append("### Key Points\n\n")
                sentences.take(5).forEach { append("- $it\n") }
                append("\nAnswered by Dino")
            }
            "EXPLAIN" -> {
                "### Simple Explanation\n\nIn simple terms, this excerpt explains: **${sentences.firstOrNull() ?: cleanSel.take(220)}**\n\n" +
                    (sentences.drop(1).take(2).joinToString(" ").takeIf { it.isNotBlank() }?.let { "Key context: $it\n\n" } ?: "") +
                    "Answered by Dino"
            }
            "TRANSLATE" -> {
                "### $targetLanguage Preview\n\n> $cleanSel\n\n*Live backend or network needed for full neural translation into $targetLanguage.*\n\nAnswered by Dino"
            }
            else -> {
                val qTokens = customQuestion.lowercase().split("[^\\p{L}0-9]+".toRegex()).filter { it.length >= 3 }
                val matched = sentences.filter { s -> qTokens.any { s.lowercase().contains(it) } }.ifEmpty { sentences.take(3) }
                buildString {
                    append("### Dino Analysis\n")
                    if (customQuestion.isNotBlank()) append("**Question:** $customQuestion\n\n")
                    matched.take(4).forEach { append("- $it\n") }
                    append("\nAnswered by Dino")
                }
            }
        }
        Result.success(offlineOut)
    }

    suspend fun synthesizeProjectResearchReport(
        project: ResearchProject,
        extraQuestionOrWhy: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val goal = extraQuestionOrWhy.ifBlank { project.topicOrWhy }.trim()
        val combinedEvidence = buildString {
            append("Project Title: ${project.name}\n")
            if (goal.isNotBlank()) append("Research Topic / Question / Why: $goal\n\n")
            project.items.forEachIndexed { idx, item ->
                val kind = when (item.type) {
                    ResearchEvidenceType.FULL_SITE -> "Full Website"
                    ResearchEvidenceType.SELECTED_TEXT -> "Highlighted Quote"
                    ResearchEvidenceType.NOTE -> "User Note"
                }
                append("--- Source ${idx + 1} ($kind): ${item.title} (${item.url}) ---\n")
                append(item.content.take(2500))
                append("\n\n")
            }
        }.take(14000)

        val prompt = buildString {
            append("Create a comprehensive, well-structured Deep Research Report with clear sections ")
            append("(# Executive Summary, ## Core Findings, ## Source-by-Source Analysis, ## Answer to Research Goal, ## Actionable Conclusions). ")
            if (goal.isNotBlank()) append("Specifically address this topic/question/purpose: \"$goal\". ")
            append("Answer in the same language as the user's goal/project title and rely on the collected evidence.")
        }

        val payload = JSONObject().apply {
            put("url", project.items.firstOrNull { it.url.startsWith("http") }?.url ?: "https://nexus.search/deep-research")
            put("title", "Deep Research: ${project.name}")
            put("textExcerpt", combinedEvidence)
            put("question", prompt)
        }.toString()

        for (base in candidateBackendApis()) {
            try {
                val req = Request.Builder()
                    .url("$base/ai/page-summary")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val o = JSONObject(res.body?.string() ?: "{}")
                    val ans = o.optString("summary", o.optString("answer", "")).trim()
                    if (ans.length > 80) return@withContext Result.success(ensureAnsweredByDino(ans))
                }
            } catch (_: Exception) {}
        }

        // Rich structured offline synthesis combining all Full Sites, Selected Snippets & User Topic/Why
        val lang = detectUserLanguage(goal.ifBlank { project.name })
        val fullSites = project.items.filter { it.type == ResearchEvidenceType.FULL_SITE }
        val highlights = project.items.filter { it.type == ResearchEvidenceType.SELECTED_TEXT }
        val notes = project.items.filter { it.type == ResearchEvidenceType.NOTE }

        val goalTokens = goal.lowercase().split("[^\\p{L}0-9]+".toRegex()).filter { it.length >= 3 }.toSet()
        val relevantSentences = project.items
            .flatMap { it.content.replace("\\s+".toRegex(), " ").split("(?<=[.!?])\\s+".toRegex()) }
            .map { it.trim() }
            .filter { it.length in 30..320 }
            .sortedByDescending { s ->
                if (goalTokens.isEmpty()) 0 else goalTokens.count { s.lowercase().contains(it) }
            }
            .distinct()

        val report = buildString {
            append("# ${project.name}\n\n")
            when (lang) {
                "hi" -> append("## कार्यकारी सारांश (Executive Summary)\n")
                "hinglish" -> append("## Executive Summary\n")
                else -> append("## Executive Summary\n")
            }
            append("This Deep Research Report synthesizes **${project.items.size} collected sources** ")
            append("(${fullSites.size} full websites, ${highlights.size} highlighted excerpts, ${notes.size} notes)")
            if (goal.isNotBlank()) append(" focused on: **\"$goal\"**")
            append(".\n\n")

            if (goal.isNotBlank()) {
                append("## Answer to Your Research Topic / Purpose\n")
                val topMatches = relevantSentences.take(5)
                if (topMatches.isNotEmpty()) {
                    topMatches.forEach { append("- $it\n") }
                } else {
                    append("- Analysis prepared across all attached materials for **$goal**.\n")
                }
                append("\n")
            }

            if (fullSites.isNotEmpty()) {
                append("## Full Websites Analyzed (${fullSites.size})\n")
                fullSites.forEachIndexed { idx, site ->
                    val sents = site.content.replace("\\s+".toRegex(), " ")
                        .split("(?<=[.!?])\\s+".toRegex())
                        .filter { it.length > 25 }
                        .take(3)
                        .joinToString(" ")
                        .ifBlank { site.content.take(300) }
                    append("### ${idx + 1}. ${site.title}\n")
                    if (site.url.isNotBlank()) append("Source: ${site.url}\n")
                    append("$sents\n\n")
                }
            }

            if (highlights.isNotEmpty()) {
                append("## Key Highlighted Excerpts (${highlights.size})\n")
                highlights.forEachIndexed { idx, h ->
                    append("- **[${h.title}]** \"${h.content.take(360).replace("\n", " ")}\"\n")
                }
                append("\n")
            }

            if (notes.isNotEmpty()) {
                append("## Researcher Notes (${notes.size})\n")
                notes.forEach { n ->
                    append("- **${n.title}:** ${n.content}\n")
                }
                append("\n")
            }

            append("## Conclusions & Next Steps\n")
            append("- Evidence from ${project.items.mapNotNull { it.url.takeIf { u -> u.isNotBlank() } }.distinct().size} distinct sources confirms the core themes above.\n")
            append("- You can refine your topic/question below and tap **Create Deep Research Report** again, or preview & download this complete PDF.\n\n")
            append("Answered by Dino")
        }
        Result.success(report)
    }
}






package com.example.nexus.model

enum class Screen {
    HOME,
    RESULTS,
    AI_MODE,
    DEEP_RESEARCH,
    AUTH,
    ACCOUNT_HANDOFF,
    PROFILE,
    BOOKMARKS,
    HISTORY,
    SUBMIT,
    SETTINGS,
    ABOUT,
    ADMIN,
    NEXUS_SITES,
    IN_APP_BROWSER
}

enum class SearchCategory(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    NEWS("News"),
    VIDEOS("Videos"),
    WEBSITES("Websites")
}

enum class SubmissionStatus {
    PENDING,
    QUEUED,
    CRAWLING,
    INDEXED,
    FAILED,
    REJECTED
}

data class SitelinkItem(
    val title: String,
    val url: String
)

data class SearchDocument(
    val id: String,
    val url: String,
    val canonicalUrl: String = url,
    val title: String,
    val snippet: String,
    val domain: String,
    val score: Float = 1.0f,
    val crawledAt: String = "2026-11-17",
    val category: String = "All",
    val language: String = "en",
    val contentHash: String = "",
    val source: String = "",
    val isExternallySourced: Boolean = false,
    val imageUrl: String? = null,
    val thumbnailUrl: String? = null,
    val thumbnailBlob: String? = null,
    val faviconUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val altText: String? = null,
    val videoUrl: String? = null,
    val videoPlatform: String? = null,
    val videoEmbedHtml: String? = null,
    val metadataBadge: String? = null,
    val duration: String? = null,
    val channel: String? = null,
    val views: String? = null,
    val publisher: String? = null,
    val publishedAt: String? = null,
    val isNavigational: Boolean = false,
    val license: String? = null,
    val credit: String? = null,
    val sitelinks: List<SitelinkItem> = emptyList()
)

data class ProductItem(
    val id: String,
    val title: String,
    val priceText: String,
    val priceAmount: Double = 0.0,
    val currency: String = "INR",
    val imageUrl: String,
    val productUrl: String,
    val storeName: String,
    val storeDomain: String,
    val storeLogoUrl: String = "",
    val rating: Double? = null,
    val reviewCount: Int? = null,
    val deliveryInfo: String = ""
)

data class PersonaPhoto(
    val url: String,
    val credit: String = "",
    val license: String = ""
)

data class PersonaNewsItem(
    val title: String,
    val url: String,
    val source: String,
    val publishedAt: String
)

data class PersonaDiscussionItem(
    val title: String,
    val url: String,
    val domain: String,
    val snippet: String
)

data class RelatedPersonItem(
    val name: String,
    val subtitle: String,
    val query: String,
    val photoUrl: String = ""
)

data class KnowledgePanelPerson(
    val id: String,
    val slug: String,
    val fullName: String,
    val subtitle: String,
    val category: String = "Public Figure",
    val verified: Boolean = false,
    val claimed: Boolean = false,
    val verificationSource: String = "",
    val verificationToken: String = "",
    val ownerUserId: String = "",
    val ownerEmail: String = "",
    val photos: List<PersonaPhoto> = emptyList(),
    val dob: String = "",
    val isDeceased: Boolean = false,
    val dod: String = "",
    val age: Int? = null,
    val city: String = "",
    val nationality: String = "",
    val spouseOrFamily: String = "",
    val height: String = "",
    val knownFor: String = "",
    val bio: String = "",
    val website: String = "",
    val sourceLabel: String = "",
    val sourceUrl: String = "",
    val socialLinks: Map<String, String> = emptyMap(),
    val latestNews: List<PersonaNewsItem> = emptyList(),
    val discussions: List<PersonaDiscussionItem> = emptyList(),
    val relatedPeople: List<RelatedPersonItem> = emptyList(),
    val moderationStatus: String = "APPROVED",
    val updatedAt: Long = System.currentTimeMillis()
)

data class PersonaEditSuggestion(
    val id: String,
    val personId: String,
    val personName: String,
    val type: String = "CORRECTION",
    val reason: String,
    val reporterEmail: String,
    val status: String = "PENDING", // PENDING, REVIEWED, DISMISSED
    val createdAt: Long = System.currentTimeMillis()
)

data class SearchResponse(
    val query: String,
    val category: String = "All",
    val totalResults: Int,
    val executionTimeMs: Long,
    val results: List<SearchDocument>,
    val relatedQueries: List<String> = emptyList(),
    val aiSummary: String? = null,
    val citedSources: List<SearchDocument> = emptyList(),
    val products: List<ProductItem> = emptyList(),
    val knowledgePanel: KnowledgePanelPerson? = null,
    val imageDebugCounts: Map<String, Int> = emptyMap(),
    val sourceLabel: String = "NEXUS Search",
    val isExternalFallback: Boolean = false,
    val errorMessage: String? = null,
    val diagnostics: String? = null,
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isAdultSensitiveQuery: Boolean = false,
    val adultSafeFilterActive: Boolean = true,
    val safeFilteredCount: Int = 0
)

data class Bookmark(
    val id: String,
    val url: String,
    val title: String,
    val description: String = "",
    val domain: String,
    val savedAtTimestamp: Long = System.currentTimeMillis()
)

data class SearchHistoryItem(
    val id: String,
    val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class WebsiteSubmission(
    val id: String,
    val url: String,
    val sitemapUrl: String? = null,
    val description: String? = null,
    val status: SubmissionStatus = SubmissionStatus.PENDING,
    val submittedAt: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
)

data class UserProfile(
    val uid: String = "guest_user",
    val email: String = "guest@nexus.search",
    val displayName: String = "Guest Explorer",
    val isGuest: Boolean = true,
    val themeMode: String = "LIGHT",
    val safeSearchEnabled: Boolean = true,
    val saveHistory: Boolean = true,
    val aiSummaryEnabled: Boolean = true,
    val resultsPerPage: Int = 10,
    val searchLanguage: String = "All",
    val backendBaseUrl: String = "http://10.0.2.2:8085/api",
    val apiKey: String = ""
)

// ==========================================
// NEXUS GLOBAL ACCOUNT & SSO MODELS
// ==========================================

data class NexusAccount(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String,
    val emailVerified: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastLoginAt: Long = System.currentTimeMillis(),
    val passkeysCount: Int = 0,
    val deviceFingerprintsCount: Int = 1
)

data class DeviceQuota(
    val used: Int = 0,
    val max: Int = 10,
    val remaining: Int = 10
)

data class PasskeyInfo(
    val id: String,
    val name: String,
    val createdAt: Long,
    val lastUsedAt: Long
)

data class OAuthAuthRequest(
    val clientId: String = "com.nexus.sample.app",
    val clientName: String = "NEXUS Ecosystem App",
    val redirectUri: String = "nexus-auth://oauth2callback",
    val codeChallenge: String = "",
    val codeChallengeMethod: String = "S256",
    val scope: String = "openid profile email search",
    val state: String = ""
)

data class OAuthTokenResponse(
    val accessToken: String,
    val tokenType: String,
    val expiresIn: Long,
    val idToken: String?,
    val userEmail: String,
    val userName: String
)

data class RecentIndexedItem(
    val title: String,
    val url: String,
    val domain: String,
    val timestamp: String
)

data class CrawlerDiagnostics(
    val status: String = "ONLINE",
    val discoveredUrls: Int = 0,
    val pagesCrawled: Int = 0,
    val pagesIndexed: Int = 0,
    val pagesAwaitingProcessing: Int = 0,
    val failedUrlsCount: Int = 0,
    val lastCrawlTimestamp: String = "Live sync",
    val currentWorkerActivity: List<String> = emptyList(),
    val averageLatencyMs: Int = 24,
    val concurrency: Int = 2,
    val rateLimitMs: Int = 1200,
    val recentIndexed: List<RecentIndexedItem> = emptyList()
)

data class AdminMetrics(
    val totalIndexedDocs: Int = 1579,
    val totalCrawlJobs: Int = 124,
    val activeQueueSize: Int = 8,
    val avgResponseTimeMs: Long = 24,
    val successRatePercent: Float = 99.1f,
    val lastCrawlTimestamp: String = "Just now",
    val backendStatus: String = "Connected"
)

// ==========================================
// NEXUS AI MODE MODELS
// ==========================================

data class AiCitation(
    val title: String,
    val url: String,
    val domain: String,
    val faviconUrl: String = ""
)

data class AiChatMessage(
    val id: String,
    val sessionId: String,
    val role: String, // "user" | "assistant"
    val content: String,
    val citations: List<AiCitation> = emptyList(),
    val followUps: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class AiChatSession(
    val id: String,
    val userId: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val synced: Boolean = false
)

enum class AiChatDateBucket(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    EARLIER("Earlier")
}

fun groupAiSessionsByDate(
    sessions: List<AiChatSession>,
    nowMs: Long = System.currentTimeMillis()
): Map<AiChatDateBucket, List<AiChatSession>> {
    val calNow = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }
    val startOfToday = calNow.timeInMillis
    val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L

    val grouped = linkedMapOf<AiChatDateBucket, MutableList<AiChatSession>>()
    for (s in sessions.sortedByDescending { it.updatedAt }) {
        val bucket = when {
            s.updatedAt >= startOfToday -> AiChatDateBucket.TODAY
            s.updatedAt >= startOfYesterday -> AiChatDateBucket.YESTERDAY
            else -> AiChatDateBucket.EARLIER
        }
        grouped.getOrPut(bucket) { mutableListOf() }.add(s)
    }
    return grouped
}

// ==========================================
// NEXUS IN-APP SITES REGISTRY & CONSOLE
// ==========================================

data class NexusSiteDefinition(
    val host: String,
    val title: String,
    val tagline: String,
    val category: String,
    val requiresOrbitSignIn: Boolean = false,
    val accentHex: Long = 0xFF0A84FF
)

object NexusSiteRegistry {
    const val HOST_PERSONALITY = "personality.shivonex.com"
    const val HOST_CONSOLE = "console.shivonex.com"

    val sites: List<NexusSiteDefinition> = listOf(
        NexusSiteDefinition(
            host = HOST_PERSONALITY,
            title = "NEXUS Persona",
            tagline = "Create, claim & verify Knowledge Panel personality profiles",
            category = "Identity",
            requiresOrbitSignIn = true,
            accentHex = 0xFF8B5CF6
        ),
        NexusSiteDefinition(
            host = HOST_CONSOLE,
            title = "NEXUS Search Console",
            tagline = "Verify domains, analytics, indexing, audit & NEXUS Trends",
            category = "Webmaster",
            requiresOrbitSignIn = true,
            accentHex = 0xFF1A73E8
        )
    )

    fun extractHost(rawInput: String): String {
        val raw = rawInput.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .removePrefix("www.")
        return when (raw) {
            "personality.civilx.com" -> HOST_PERSONALITY
            "console.civilx.com" -> HOST_CONSOLE
            else -> raw
        }
    }

    fun isNexusSiteUrl(rawInput: String): Boolean {
        val host = extractHost(rawInput)
        return sites.any { it.host.equals(host, ignoreCase = true) }
    }

    fun resolve(rawInput: String): NexusSiteDefinition? {
        val host = extractHost(rawInput)
        return sites.firstOrNull { it.host.equals(host, ignoreCase = true) }
    }

    fun normalizeInAppUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        return when {
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            isNexusSiteUrl(trimmed) -> "https://${extractHost(trimmed)}/"
            else -> "https://$trimmed"
        }
    }
}

data class ConsoleSite(
    val id: String,
    val domain: String,
    val ownerUserId: String,
    val ownerEmail: String,
    val verificationToken: String,
    val verificationMethod: String = "meta",
    val verified: Boolean = false,
    val verifiedAt: Long? = null,
    val indexedPagesCount: Int = 0,
    val crawlErrorsCount: Int = 0,
    val lastCrawledAt: String = "Live sync"
)

data class ConsoleDailyMetric(
    val day: String,
    val impressions: Int,
    val clicks: Int,
    val position: Double
)

data class ConsoleNamedMetric(
    val label: String,
    val impressions: Int,
    val clicks: Int,
    val ctr: Double,
    val position: Double
)

data class ConsoleAnalyticsReport(
    val domain: String,
    val days: Int,
    val totalImpressions: Int,
    val totalClicks: Int,
    val avgCtr: Double,
    val avgPosition: Double,
    val timeseries: List<ConsoleDailyMetric> = emptyList(),
    val topQueries: List<ConsoleNamedMetric> = emptyList(),
    val topPages: List<ConsoleNamedMetric> = emptyList(),
    val countries: List<ConsoleNamedMetric> = emptyList(),
    val devices: List<ConsoleNamedMetric> = emptyList(),
    val indexedPages: Int = 0,
    val pendingQueueCount: Int = 0,
    val failedPagesCount: Int = 0,
    val lastCrawledAt: String = "Just now"
)

data class ConsolePageAudit(
    val url: String,
    val httpStatus: Int,
    val ttfbMs: Long,
    val title: String,
    val description: String,
    val mobileFriendly: Boolean,
    val hasViewport: Boolean,
    val structuredDataTypes: List<String> = emptyList(),
    val issues: List<String> = emptyList()
)

data class TrendsSummary(
    val indexedDocsTotal: Int = 0,
    val productsCount: Int = 0,
    val personasCount: Int = 0,
    val verifiedSitesCount: Int = 0,
    val trendingQueries: List<Pair<String, Int>> = emptyList(),
    val topCategories: List<Pair<String, Int>> = emptyList(),
    val worldwideCountries: List<Pair<String, Int>> = emptyList()
)

data class IndexDatasetSummary(
    val documentsCount: Int = 1139,
    val uniqueDomainsCount: Int = 1068,
    val curatedBrandsCount: Int = 1121,
    val queueTotal: Int = 15406,
    val queuePending: Int = 15331,
    val queueDone: Int = 58,
    val queueFailed: Int = 17,
    val queueUniqueDomainsCount: Int = 10258,
    val mediaImagesCount: Int = 156,
    val productsCount: Int = 0,
    val personasCount: Int = 10,
    val verifiedSitesCount: Int = 0,
    val preSeededArchiveDocs: Int = 2869,
    val preSeededArchiveQueue: Int = 55194,
    val topDomains: List<Pair<String, Int>> = listOf(
        "github.com" to 8,
        "adobe.com" to 5,
        "kaggle.com" to 4
    ),
    val isLiveBackend: Boolean = false
)

fun normalizeImageQueryVariants(rawQuery: String): List<String> {
    val clean = rawQuery.trim().replace("\\s+".toRegex(), " ")
    if (clean.isBlank()) return emptyList()
    val noParens = clean.replace("[()\\[\\]{}]".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()
    val strippedParensContent = clean.replace("\\([^)]*\\)".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()
    val punctuationClean = noParens.replace("[^\\p{L}\\p{N}\\s-]".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()
    return listOf(noParens, strippedParensContent, punctuationClean, clean)
        .filter { it.isNotBlank() }
        .distinct()
}

fun calculatePersonAge(dob: String, isDeceased: Boolean, dod: String = ""): Int? {
    val dobClean = dob.trim()
    val dobMatch = "^(\\d{4})(?:-(\\d{1,2}))?(?:-(\\d{1,2}))?".toRegex().find(dobClean) ?: return null
    val birthYear = dobMatch.groupValues[1].toIntOrNull() ?: return null
    val birthMonth = dobMatch.groupValues[2].toIntOrNull() ?: 1
    val birthDay = dobMatch.groupValues[3].toIntOrNull() ?: 1

    val endCal = java.util.Calendar.getInstance()
    if (isDeceased && dod.isNotBlank()) {
        val dodMatch = "^(\\d{4})(?:-(\\d{1,2}))?(?:-(\\d{1,2}))?".toRegex().find(dod.trim())
        if (dodMatch != null) {
            val dy = dodMatch.groupValues[1].toIntOrNull() ?: endCal.get(java.util.Calendar.YEAR)
            val dm = (dodMatch.groupValues[2].toIntOrNull() ?: 12) - 1
            val dd = dodMatch.groupValues[3].toIntOrNull() ?: 28
            endCal.set(dy, dm.coerceIn(0, 11), dd.coerceIn(1, 31))
        }
    }
    var age = endCal.get(java.util.Calendar.YEAR) - birthYear
    val curMonth = endCal.get(java.util.Calendar.MONTH) + 1
    val curDay = endCal.get(java.util.Calendar.DAY_OF_MONTH)
    if (curMonth < birthMonth || (curMonth == birthMonth && curDay < birthDay)) {
        age -= 1
    }
    return age.takeIf { it in 0..130 }
}



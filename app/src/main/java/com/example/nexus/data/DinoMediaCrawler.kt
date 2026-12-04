package com.example.nexus.data

import com.example.nexus.model.SearchDocument
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import kotlin.math.max

/**
 * Lightweight parallel page crawler used by Dino AI and the Images/Videos tabs.
 * Extracts real images, videos, and readable text directly from matching websites
 * with strict per-page timeouts so searches stay fast.
 */
internal object DinoMediaCrawler {

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Safari/537.36"
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"

    private val JUNK_IMAGE_HINTS = listOf(
        "favicon", "spacer", "pixel", "1x1", "blank.gif", "transparent.png", "doubleclick",
        "googletagmanager", "analytics", "facebook.com/tr", "badge", "sprite", "icon-",
        "/icons/", "spinner", "loader", "avatar-default", "data:image"
    )

    // Illegal/non-consensual content is ALWAYS blocked even when SafeSearch is turned off.
    private val HARD_BLOCKED_ILLEGAL_REGEX =
        "\\b(cp|csam|child\\s*porn|child\\s*sex|kid\\s*porn|minor\\s*sex|underage\\s*(sex|porn|nude)|loli\\s*porn|rape\\s*video|bestiality|zoophilia|necrophilia)\\b"
            .toRegex(RegexOption.IGNORE_CASE)

    fun isHardBlockedIllegalQuery(query: String): Boolean =
        HARD_BLOCKED_ILLEGAL_REGEX.containsMatchIn(query.trim())

    data class PageExtraction(
        val pageUrl: String,
        val title: String,
        val excerpt: String,
        val images: List<SearchDocument>,
        val videos: List<SearchDocument>
    )

    /**
     * Fetches real web video results from Bing Videos honoring SafeSearch strict vs off.
     */
    fun fetchBingPublicVideos(
        query: String,
        safeSearchOn: Boolean,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String,
        page: Int = 1
    ): List<SearchDocument> {
        if (isHardBlockedIllegalQuery(query)) return emptyList()
        val out = mutableListOf<SearchDocument>()
        runCatching {
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val adlt = if (safeSearchOn) "strict" else "off"
            val first = ((page - 1).coerceAtLeast(0) * 14) + 1
            val url = "https://www.bing.com/videos/search?q=$enc&adlt=$adlt&first=$first&FORM=HDRSC4"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SRCHHPGUSR=ADLT=${adlt.uppercase()}")
                .build()
            httpClient.newCall(req).execute().use { res ->
                val html = if (res.isSuccessful) res.body?.string().orEmpty() else ""
                if (html.isBlank()) return@use
                val normalized = html.replace("&quot;", "\"").replace("&amp;", "&")
                val seen = mutableSetOf<String>()

                // Bing Video cards embed JSON vrhm/m blobs with murl (video page), turl (CDN thumb), titl/t, du
                val murlRegex = "\"(?:murl|purl|rurl)\":\"(https?://[^\"]+)\"".toRegex()
                val turlRegex = "\"turl\":\"(https?://[^\"]+)\"".toRegex()
                val titleRegex = "\"(?:titl|t)\":\"([^\"]{3,180})\"".toRegex()
                val durRegex = "\"(?:du|l)\":\"([0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?)\"".toRegex()
                val baseScore = if (safeSearchOn) 14.5f else 25.0f

                murlRegex.findAll(normalized).forEach { m ->
                    if (out.size >= 18) return@forEach
                    val videoUrl = m.groupValues[1]
                        .replace("\\/", "/")
                        .replace("\\u0026", "&")
                        .trim()
                    val lowUrl = videoUrl.lowercase()
                    if (!videoUrl.startsWith("http") || lowUrl.contains("bing.com/videos") ||
                        lowUrl.endsWith(".jpg") || lowUrl.endsWith(".png") || lowUrl.endsWith(".svg") ||
                        lowUrl.endsWith(".webp") || lowUrl.contains("mm.bing.net")
                    ) return@forEach
                    if (!seen.add(videoUrl)) return@forEach

                    val start = (m.range.first - 320).coerceAtLeast(0)
                    val end = (m.range.last + 500).coerceAtMost(normalized.length)
                    val slice = normalized.substring(start, end)
                    val thumb = turlRegex.find(slice)?.groupValues?.get(1)
                        ?.replace("\\/", "/")
                        ?.replace("\\u0026", "&")
                        ?.takeIf { it.startsWith("http") }
                        ?: ""
                    val rawTitle = titleRegex.find(slice)?.groupValues?.get(1).orEmpty()
                    val title = decodeEntities(rawTitle.ifBlank { "$query video" })
                    val dur = durRegex.find(slice)?.groupValues?.get(1)
                    val dom = runCatching { URI(videoUrl).host?.removePrefix("www.").orEmpty() }.getOrDefault("web")
                    if (dom.isBlank()) return@forEach
                    val platform = when {
                        dom.contains("youtube") || dom.contains("youtu.be") -> "YouTube"
                        dom.contains("dailymotion") -> "Dailymotion"
                        dom.contains("vimeo") -> "Vimeo"
                        dom.contains("instagram") -> "Instagram"
                        dom.contains("tiktok") -> "TikTok"
                        else -> dom
                    }
                    val idx = out.size
                    out.add(
                        SearchDocument(
                            id = "webvid-${if (safeSearchOn) "s" else "u"}-$page-$idx-${videoUrl.hashCode()}",
                            url = videoUrl,
                            canonicalUrl = videoUrl,
                            title = title,
                            snippet = "$platform${dur?.let { " • $it" } ?: ""}",
                            domain = dom,
                            score = max(3.0f, baseScore - idx * 0.35f),
                            category = "Videos",
                            source = platform,
                            isExternallySourced = true,
                            imageUrl = thumb.ifBlank { null },
                            thumbnailUrl = thumb.ifBlank { null },
                            videoUrl = videoUrl,
                            videoPlatform = platform,
                            duration = dur,
                            channel = platform,
                            faviconUrl = "https://www.google.com/s2/favicons?domain=$dom&sz=64"
                        )
                    )
                }
            }
        }
        return out
    }

    /**
     * Fetches real page URLs for a query (honoring SafeSearch) so Dino AI can crawl inside
     * actual websites to pull live images, videos, and factual text excerpts.
     */
    fun discoverTargetWebUrls(
        query: String,
        safeSearchOn: Boolean,
        httpClient: OkHttpClient,
        maxUrls: Int = 3
    ): List<String> {
        if (isHardBlockedIllegalQuery(query)) return emptyList()
        val urls = mutableListOf<String>()
        runCatching {
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val adlt = if (safeSearchOn) "strict" else "off"
            val req = Request.Builder()
                .url("https://www.bing.com/search?q=$enc&adlt=$adlt&count=8")
                .header("User-Agent", MOBILE_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SRCHHPGUSR=ADLT=${adlt.uppercase()}")
                .build()
            httpClient.newCall(req).execute().use { res ->
                val html = if (res.isSuccessful) res.body?.string().orEmpty() else ""
                if (html.isBlank()) return@use
                val hrefRegex = "<li class=\"b_algo\"[\\s\\S]{0,600}?href=\"(https?://[^\"]+)\"".toRegex(RegexOption.IGNORE_CASE)
                val seen = mutableSetOf<String>()
                for (m in hrefRegex.findAll(html)) {
                    val u = m.groupValues[1].replace("&amp;", "&").trim()
                    val low = u.lowercase()
                    if (low.contains("bing.com/") || low.contains("microsoft.com/en-us/bing") || low.contains("go.microsoft.com")) continue
                    val host = runCatching { URI(u).host?.lowercase().orEmpty() }.getOrDefault("")
                    if (host.isBlank() || !seen.add(host)) continue
                    urls.add(u)
                    if (urls.size >= maxUrls) break
                }
            }
        }
        return urls
    }

    /**
     * Crawls up to [maxPages] web pages in parallel (with strict timeout) and extracts:
     * - readable text excerpt (for Dino AI)
     * - real embedded high-value images (og:image, twitter:image, <img>)
     * - real embedded videos (og:video, <video>, <source>, video iframes)
     */
    suspend fun crawlPagesForMediaAndText(
        pageUrls: List<String>,
        query: String,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String,
        safeSearchOn: Boolean,
        maxPages: Int = 3,
        perPageTimeoutMs: Long = 1900L
    ): List<PageExtraction> = coroutineScope {
        if (isHardBlockedIllegalQuery(query) || pageUrls.isEmpty()) return@coroutineScope emptyList()
        pageUrls
            .asSequence()
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
            .take(maxPages)
            .map { targetUrl ->
                async {
                    withTimeoutOrNull(perPageTimeoutMs) {
                        extractSinglePage(targetUrl, query, httpClient, decodeEntities, safeSearchOn)
                    }
                }
            }
            .toList()
            .awaitAll()
            .filterNotNull()
    }

    private fun extractSinglePage(
        pageUrl: String,
        query: String,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String,
        safeSearchOn: Boolean
    ): PageExtraction? = runCatching {
        val baseUri = URI(pageUrl)
        val host = baseUri.host?.removePrefix("www.").orEmpty()
        if (host.isBlank() || host == "localhost" || host.startsWith("127.") || host.startsWith("10.") || host.startsWith("192.168.")) {
            return@runCatching null
        }

        val req = Request.Builder()
            .url(pageUrl)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val html = httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@runCatching null
            val ct = res.header("Content-Type").orEmpty().lowercase()
            if (ct.isNotBlank() && !ct.contains("html") && !ct.contains("xml")) return@runCatching null
            res.body?.source()?.let { src ->
                src.request(160_000L)
                src.buffer.clone().readUtf8().take(160_000)
            }.orEmpty()
        }
        if (html.length < 150) return@runCatching null

        val pageTitle = decodeEntities(
            "<title[^>]*>([\\s\\S]{1,180}?)</title>".toRegex(RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.replace("\\s+".toRegex(), " ")?.trim().orEmpty()
        ).ifBlank { host }

        val metaDesc = decodeEntities(
            "<meta[^>]+(?:name=\"description\"|property=\"og:description\")[^>]+content=\"([^\"]{12,420})\""
                .toRegex(RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1).orEmpty()
        )

        val paragraphs = "<p[^>]*>([\\s\\S]{40,520}?)</p>".toRegex(RegexOption.IGNORE_CASE)
            .findAll(html)
            .map { decodeEntities(it.groupValues[1].replace("<[^>]+>".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()) }
            .filter { it.length >= 45 && !it.contains("cookie", ignoreCase = true) }
            .take(4)
            .joinToString(" ")
        val excerpt = listOf(metaDesc, paragraphs).filter { it.isNotBlank() }.joinToString(" ").take(650)

        val imgUrls = linkedSetOf<String>()
        val metaImgRegex = "<meta[^>]+(?:property|name)=[\"'](?:og:image|og:image:secure_url|twitter:image)[\"'][^>]+content=[\"']([^\"']+)[\"']"
            .toRegex(RegexOption.IGNORE_CASE)
        metaImgRegex.findAll(html).forEach { m ->
            resolveHttpUrl(baseUri, m.groupValues[1])?.let { if (isGoodImageUrl(it)) imgUrls.add(it) }
        }
        val imgTagRegex = "<img[^>]+(?:data-src|data-lazy-src|data-original|src)=[\"']([^\"']+)[\"']"
            .toRegex(RegexOption.IGNORE_CASE)
        for (m in imgTagRegex.findAll(html)) {
            if (imgUrls.size >= 8) break
            resolveHttpUrl(baseUri, m.groupValues[1])?.let { if (isGoodImageUrl(it)) imgUrls.add(it) }
        }

        val imgBaseScore = if (safeSearchOn) 13.0f else 21.5f
        val images = imgUrls.mapIndexed { idx, imgUrl ->
            SearchDocument(
                id = "crawlimg-${host.hashCode()}-$idx-${imgUrl.hashCode()}",
                url = pageUrl,
                canonicalUrl = pageUrl,
                title = pageTitle,
                snippet = metaDesc.take(120),
                domain = host,
                score = max(2.5f, imgBaseScore - idx * 0.4f),
                category = "Images",
                source = host,
                isExternallySourced = true,
                imageUrl = imgUrl,
                thumbnailUrl = imgUrl,
                altText = "$pageTitle • $query",
                faviconUrl = "https://www.google.com/s2/favicons?domain=$host&sz=64"
            )
        }

        val vidUrls = linkedSetOf<String>()
        val ogVideoRegex = "<meta[^>]+property=[\"'](?:og:video|og:video:url|og:video:secure_url)[\"'][^>]+content=[\"']([^\"']+)[\"']"
            .toRegex(RegexOption.IGNORE_CASE)
        ogVideoRegex.findAll(html).forEach { m ->
            resolveHttpUrl(baseUri, m.groupValues[1])?.let { vidUrls.add(it) }
        }
        val videoSrcRegex = "<(?:video|source)[^>]+src=[\"']([^\"']+\\.(?:mp4|webm|m3u8)[^\"']*)[\"']"
            .toRegex(RegexOption.IGNORE_CASE)
        for (m in videoSrcRegex.findAll(html)) {
            if (vidUrls.size >= 4) break
            resolveHttpUrl(baseUri, m.groupValues[1])?.let { vidUrls.add(it) }
        }
        val iframeVidRegex = "<iframe[^>]+src=[\"']([^\"']*(?:youtube\\.com/embed/|player\\.vimeo\\.com|dailymotion\\.com/embed)[^\"']*)[\"']"
            .toRegex(RegexOption.IGNORE_CASE)
        for (m in iframeVidRegex.findAll(html)) {
            if (vidUrls.size >= 4) break
            resolveHttpUrl(baseUri, m.groupValues[1])?.let { vidUrls.add(it) }
        }

        val firstThumb = imgUrls.firstOrNull()
        val vidBaseScore = if (safeSearchOn) 11.5f else 20.5f
        val videos = vidUrls.mapIndexed { idx, vUrl ->
            val vHost = runCatching { URI(vUrl).host?.removePrefix("www.").orEmpty() }.getOrDefault(host).ifBlank { host }
            SearchDocument(
                id = "crawlvid-${host.hashCode()}-$idx-${vUrl.hashCode()}",
                url = pageUrl,
                canonicalUrl = pageUrl,
                title = pageTitle,
                snippet = "Video found on $host",
                domain = host,
                score = max(2.5f, vidBaseScore - idx * 0.5f),
                category = "Videos",
                source = host,
                isExternallySourced = true,
                imageUrl = firstThumb,
                thumbnailUrl = firstThumb,
                videoUrl = pageUrl,
                videoPlatform = vHost,
                channel = host,
                faviconUrl = "https://www.google.com/s2/favicons?domain=$host&sz=64"
            )
        }

        PageExtraction(
            pageUrl = pageUrl,
            title = pageTitle,
            excerpt = excerpt,
            images = images,
            videos = videos
        )
    }.getOrNull()

    private fun resolveHttpUrl(base: URI, raw: String): String? {
        val cleaned = raw.replace("&amp;", "&").trim()
        if (cleaned.isBlank() || cleaned.startsWith("data:", true) || cleaned.startsWith("javascript:", true)) return null
        return runCatching {
            val resolved = when {
                cleaned.startsWith("//") -> "https:$cleaned"
                cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true) -> cleaned
                else -> base.resolve(cleaned).toString()
            }
            if (resolved.startsWith("http://", true) || resolved.startsWith("https://", true)) resolved else null
        }.getOrNull()
    }

    private fun isGoodImageUrl(url: String): Boolean {
        val low = url.lowercase()
        if (low.length > 600) return false
        if (low.endsWith(".svg") || low.contains(".svg?") || low.endsWith(".ico")) return false
        return JUNK_IMAGE_HINTS.none { low.contains(it) }
    }
}

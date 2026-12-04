package com.example.nexus.data

import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.PersonaNewsItem
import com.example.nexus.model.PersonaPhoto
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import kotlin.math.roundToLong

/**
 * Keyless live creator resolver that checks:
 * 1. YouTube channels with >= 200,000 subscribers (via public YouTube channel search)
 * 2. Instagram public profiles with >= 100,000 followers (via public Instagram meta snippets)
 *
 * Works alongside Wikidata/Wikipedia (11M+ human entities) so any film star, global celebrity,
 * YouTuber (200K+), or Instagram creator (100K+) resolves silently on demand and is auto-cached.
 */
internal object LiveCreatorLookup {

    const val MIN_YOUTUBE_SUBSCRIBERS = 200_000L
    const val MIN_INSTAGRAM_FOLLOWERS = 100_000L

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val NON_CREATOR_TERMS = setOf(
        "recipe", "recipes", "weather", "news", "song", "songs", "lyrics", "movie", "movies",
        "film", "trailer", "download", "price", "review", "login", "signup", "apk", "game",
        "meaning", "translate", "calculator", "map", "maps", "bank", "hospital", "school",
        "college", "university", "stock", "share", "cricket score", "ipl", "live score",
        "tutorial", "course", "pdf", "wallpaper", "status", "meme", "memes", "shorts"
    )

    fun isLikelyGenericBrandOrTopic(query: String): Boolean {
        val low = query.trim().lowercase()
        if (low.length < 3) return true
        val words = low.split("\\s+".toRegex()).filter { it.isNotBlank() }
        if (words.size > 4) return true
        return words.any { it in NON_CREATOR_TERMS }
    }

    /**
     * Parses compact social follower/subscriber counts such as:
     * "6.64M subscribers" -> 6_640_000
     * "245K subscribers"  -> 245_000
     * "1.2B followers"    -> 1_200_000_000
     * "185,400 followers" -> 185_400
     */
    fun parseSocialCount(raw: String): Long {
        val clean = raw.trim().lowercase()
        if (clean.isBlank()) return 0L
        val compact = "([0-9]+(?:\\.[0-9]+)?)\\s*(billion|million|thousand|crore|lakh|b|m|k)\\b".toRegex()
            .find(clean)
        if (compact != null) {
            val value = compact.groupValues[1].toDoubleOrNull() ?: return 0L
            val mult = when (compact.groupValues[2]) {
                "b", "billion" -> 1_000_000_000.0
                "m", "million" -> 1_000_000.0
                "crore" -> 10_000_000.0
                "lakh" -> 100_000.0
                "k", "thousand" -> 1_000.0
                else -> 1.0
            }
            return (value * mult).roundToLong()
        }
        val plain = "\\b([0-9][0-9,]{2,})\\b".toRegex().find(clean)
        if (plain != null) {
            return plain.groupValues[1].replace(",", "").toLongOrNull() ?: 0L
        }
        return 0L
    }

    fun formatCompactCount(count: Long): String = when {
        count >= 1_000_000_000L -> String.format("%.2fB", count / 1_000_000_000.0).replace(".00", "")
        count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0).replace(".0", "")
        count >= 1_000L -> String.format("%.0fK", count / 1_000.0)
        else -> count.toString()
    }

    fun isStrongNameMatch(query: String, candidateTitle: String, handle: String = ""): Boolean {
        val qNorm = normalizeAlpha(query)
        val cNorm = normalizeAlpha(candidateTitle)
        val hNorm = normalizeAlpha(handle.removePrefix("/").removePrefix("@"))
        if (qNorm.length < 3) return false
        if (cNorm == qNorm || (hNorm.isNotBlank() && hNorm == qNorm)) return true
        val qTight = qNorm.replace(" ", "")
        val cTight = cNorm.replace(" ", "")
        val hTight = hNorm.replace(" ", "")
        if (qTight.length >= 4 && (cTight == qTight || hTight == qTight)) return true

        val qWords = qNorm.split(" ").filter { it.length >= 2 }
        val cWords = cNorm.split(" ").filter { it.length >= 2 }
        if (qWords.isEmpty()) return false

        // Reject unrelated fan/shorts clones when query is much more specific
        val qInC = qWords.all { qw -> cWords.any { cw -> cw == qw || (qw.length >= 4 && cw.startsWith(qw)) } }
        val extraWords = (cWords.size - qWords.size).coerceAtLeast(0)
        if (qInC && extraWords <= 2) return true

        // Handle starts with joined query (e.g. "thugesh" -> "thugesh", "gyan gaming" -> "gyangaming")
        if (qTight.length >= 6 && (cTight.startsWith(qTight) || hTight.startsWith(qTight))) return true
        return false
    }

    private fun normalizeAlpha(raw: String): String = raw
        .lowercase()
        .replace("[^a-z0-9 ]".toRegex(), " ")
        .replace("\\s+".toRegex(), " ")
        .trim()

    private fun slugify(text: String): String = text.trim().lowercase()
        .replace("[^a-z0-9]+".toRegex(), "-")
        .trim('-')
        .ifBlank { "creator-${System.currentTimeMillis()}" }

    private fun decodeHtml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("\\u0026", "&")
        .replace("\\\"", "\"")
        .replace("\\/", "/")
        .replace("\\n", " ")
        .replace("\\s+".toRegex(), " ")
        .trim()

    /**
     * Resolves any real YouTube creator with >= 200K subscribers directly from YouTube channel search.
     */
    fun lookupYouTubeCreator(
        query: String,
        httpClient: OkHttpClient,
        news: List<PersonaNewsItem> = emptyList()
    ): KnowledgePanelPerson? {
        if (isLikelyGenericBrandOrTopic(query)) return null
        return runCatching {
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://www.youtube.com/results?search_query=$enc&sp=EgIQAg%253D%253D"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val html = httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string().orEmpty() else ""
            }
            if (html.isBlank()) return@runCatching null

            val startRegex = """"channelRenderer":\{"channelId":"([^"]+)","title":\{"simpleText":"((?:[^"\\]|\\.)+)"\}""".toRegex()
            val handleRegex = """"canonicalBaseUrl":"(/[^"]+)"""".toRegex()
            val thumbRegex = """"url":"((?:https?:)?//yt3\.[^"]+)"""".toRegex()
            val subSimpleRegex = """"(?:videoCountText|subscriberCountText)":\{[^}]*"simpleText":"([^"]*subscriber[^"]*)"""".toRegex(RegexOption.IGNORE_CASE)
            val subLabelRegex = """"label":"([^"]*subscriber[^"]*)"""".toRegex(RegexOption.IGNORE_CASE)
            val descBlockRegex = """"descriptionSnippet":\{"runs":\[(.*?)]\}""".toRegex()
            val runTextRegex = """"text":"((?:[^"\\]|\\.)*)"""".toRegex()

            var bestPerson: KnowledgePanelPerson? = null
            var bestSubs = 0L

            for (m in startRegex.findAll(html).take(6)) {
                val channelId = m.groupValues[1].trim()
                val rawTitle = decodeHtml(m.groupValues[2])
                    .replace("\u3164", "") // strip invisible hangul filler some gamers use
                    .trim()
                if (rawTitle.isBlank()) continue
                val chunkEnd = (m.range.first + 2800).coerceAtMost(html.length)
                val chunk = html.substring(m.range.first, chunkEnd)
                val handle = handleRegex.find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
                if (!isStrongNameMatch(query, rawTitle, handle)) continue

                // Reject corporate topic / fan-shorts channels unless query explicitly asks for shorts
                val lowTitle = rawTitle.lowercase()
                if ((lowTitle.endsWith(" - topic") || lowTitle.contains("shorts") && !query.lowercase().contains("shorts")) && bestPerson != null) {
                    continue
                }

                val subText = subSimpleRegex.find(chunk)?.groupValues?.get(1)
                    ?: subLabelRegex.find(chunk)?.groupValues?.get(1)
                    ?: ""
                val subs = parseSocialCount(subText)
                if (subs < MIN_YOUTUBE_SUBSCRIBERS) continue
                if (subs <= bestSubs) continue

                val rawThumb = thumbRegex.findAll(chunk).lastOrNull()?.groupValues?.get(1).orEmpty()
                val hdAvatar = rawThumb
                    .let { if (it.startsWith("//")) "https:$it" else it }
                    .replace("=s\\d+-".toRegex(), "=s800-")
                    .replace("-mo$", "")

                val descRuns = descBlockRegex.find(chunk)?.groupValues?.get(1).orEmpty()
                val desc = runTextRegex.findAll(descRuns)
                    .map { decodeHtml(it.groupValues[1]) }
                    .joinToString("")
                    .trim()

                val isVerified = chunk.contains("BADGE_STYLE_TYPE_VERIFIED")
                val channelUrl = if (handle.startsWith("/@")) {
                    "https://www.youtube.com$handle"
                } else {
                    "https://www.youtube.com/channel/$channelId"
                }
                val formattedSubs = formatCompactCount(subs)
                val photos = buildList {
                    if (hdAvatar.startsWith("https://")) {
                        add(PersonaPhoto(url = hdAvatar, credit = "YouTube", license = "Channel Portrait"))
                    }
                    add(OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(rawTitle, "Creator"))
                }
                val bioText = if (desc.isNotBlank()) {
                    "$rawTitle is a YouTube creator with $formattedSubs subscribers. $desc"
                } else {
                    "$rawTitle is a digital content creator on YouTube with $formattedSubs subscribers (${handle.removePrefix("/").ifBlank { channelId }})."
                }
                val slug = slugify(rawTitle)
                bestSubs = subs
                bestPerson = KnowledgePanelPerson(
                    id = "global-yt-$slug",
                    slug = slug,
                    fullName = rawTitle,
                    subtitle = "YouTube Creator • $formattedSubs subscribers",
                    category = "Creator",
                    verified = isVerified || subs >= 500_000L,
                    claimed = false,
                    verificationSource = "YouTube & NEXUS Creator Graph",
                    verificationToken = "nx-verify-yt-$slug",
                    photos = photos,
                    knownFor = "$formattedSubs YouTube subscribers${if (handle.startsWith("/@")) " • ${handle.removePrefix("/")}" else ""}",
                    bio = bioText,
                    website = channelUrl,
                    sourceLabel = "YouTube",
                    sourceUrl = channelUrl,
                    socialLinks = mapOf("youtube" to channelUrl),
                    latestNews = news,
                    updatedAt = System.currentTimeMillis()
                )
            }
            bestPerson
        }.getOrNull()
    }

    /**
     * Resolves any real Instagram public creator with >= 100K followers via public Instagram meta snippets.
     */
    fun lookupInstagramCreator(
        query: String,
        httpClient: OkHttpClient,
        news: List<PersonaNewsItem> = emptyList()
    ): KnowledgePanelPerson? {
        if (isLikelyGenericBrandOrTopic(query)) return null
        return runCatching {
            val enc = URLEncoder.encode("${query.trim()} instagram followers", "UTF-8")
            val url = "https://html.duckduckgo.com/html/?q=$enc"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val html = httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string().orEmpty() else ""
            }
            if (html.isBlank()) return@runCatching null

            val snippetRegex = """class="result__snippet"[^>]*>(.*?)</a>""".toRegex(RegexOption.DOT_MATCHES_ALL)
            val igMetaRegex =
                """([0-9]+(?:\.[0-9]+)?\s*[KMBkmb]|[0-9][0-9,]{4,})\s+Followers,\s*[0-9,.KMBkmb]+\s+Following,\s*[0-9,.KMBkmb]+\s+Posts\s*-\s*([^(]{2,60}?)\s*\(@([A-Za-z0-9_.]{2,40})\)\s*on Instagram(?::\s*"([^"]*)")?"""
                    .toRegex(RegexOption.IGNORE_CASE)

            var bestPerson: KnowledgePanelPerson? = null
            var bestFollowers = 0L

            for (sm in snippetRegex.findAll(html).take(8)) {
                val plain = decodeHtml(sm.groupValues[1].replace("<[^>]+>".toRegex(), ""))
                val im = igMetaRegex.find(plain) ?: continue
                val followers = parseSocialCount(im.groupValues[1])
                if (followers < MIN_INSTAGRAM_FOLLOWERS) continue
                val displayName = im.groupValues[2].trim().removePrefix("See Instagram photos and videos from").trim()
                val handle = im.groupValues[3].trim()
                val igBio = im.groupValues[4].trim()
                if (!isStrongNameMatch(query, displayName, handle)) continue
                if (followers <= bestFollowers) continue

                val formatted = formatCompactCount(followers)
                val profileUrl = "https://www.instagram.com/$handle/"
                val finalName = if (displayName.length in 2..45) displayName else query.trim()
                val slug = slugify(finalName)
                val bioText = if (igBio.isNotBlank()) {
                    "$finalName (@$handle) is a digital creator on Instagram with $formatted followers. Bio: $igBio"
                } else {
                    "$finalName (@$handle) is a public figure and digital creator on Instagram with $formatted followers."
                }
                bestFollowers = followers
                bestPerson = KnowledgePanelPerson(
                    id = "global-ig-$slug",
                    slug = slug,
                    fullName = finalName,
                    subtitle = "Instagram Creator • $formatted followers",
                    category = "Creator",
                    verified = followers >= 250_000L,
                    claimed = false,
                    verificationSource = "Instagram & NEXUS Creator Graph",
                    verificationToken = "nx-verify-ig-$slug",
                    photos = listOf(OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(finalName, "Creator")),
                    knownFor = "$formatted Instagram followers • @$handle",
                    bio = bioText,
                    website = profileUrl,
                    sourceLabel = "Instagram",
                    sourceUrl = profileUrl,
                    socialLinks = mapOf("instagram" to profileUrl),
                    latestNews = news,
                    updatedAt = System.currentTimeMillis()
                )
            }
            bestPerson
        }.getOrNull()
    }
}

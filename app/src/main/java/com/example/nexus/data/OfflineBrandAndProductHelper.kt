package com.example.nexus.data

import com.example.nexus.model.ProductItem
import com.example.nexus.model.SearchDocument
import com.example.nexus.model.SitelinkItem
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import kotlin.math.max

internal object OfflineBrandAndProductHelper {

    private val networkExecutor = Executors.newFixedThreadPool(6)

    data class CuratedBrandEntry(
        val id: String,
        val keys: Set<String>,
        val officialUrl: String,
        val title: String,
        val snippet: String,
        val domain: String,
        val sitelinks: List<SitelinkItem>
    )

    private val curatedBrands = listOf(
        CuratedBrandEntry(
            id = "curated-github",
            keys = setOf("github", "githubcom", "guthub"),
            officialUrl = "https://github.com/",
            title = "GitHub · Build and ship software",
            snippet = "GitHub is where over 100 million developers shape the future of software, together. Host repositories, review code, run CI/CD Actions, and collaborate.",
            domain = "github.com",
            sitelinks = listOf(
                SitelinkItem("Explore", "https://github.com/explore"),
                SitelinkItem("Trending", "https://github.com/trending"),
                SitelinkItem("Features", "https://github.com/features"),
                SitelinkItem("Docs", "https://docs.github.com/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-python",
            keys = setOf("python", "python3", "pythonorg"),
            officialUrl = "https://www.python.org/",
            title = "Welcome to Python.org",
            snippet = "The official home of the Python Programming Language. Download Python, read official documentation, and explore tutorials and PyPI packages.",
            domain = "python.org",
            sitelinks = listOf(
                SitelinkItem("Downloads", "https://www.python.org/downloads/"),
                SitelinkItem("Documentation", "https://docs.python.org/3/"),
                SitelinkItem("Python Tutorial", "https://docs.python.org/3/tutorial/"),
                SitelinkItem("PyPI", "https://pypi.org/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-instagram",
            keys = setOf("instagram", "insta"),
            officialUrl = "https://www.instagram.com/",
            title = "Instagram",
            snippet = "Create an account or log in to Instagram — Share photos, Reels, and stories with friends and creators.",
            domain = "instagram.com",
            sitelinks = listOf(
                SitelinkItem("Log In", "https://www.instagram.com/accounts/login/"),
                SitelinkItem("Explore", "https://www.instagram.com/explore/"),
                SitelinkItem("Reels", "https://www.instagram.com/reels/"),
                SitelinkItem("Help Center", "https://help.instagram.com/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-youtube",
            keys = setOf("youtube", "yt"),
            officialUrl = "https://www.youtube.com/",
            title = "YouTube",
            snippet = "Enjoy the videos and music you love, upload original content, and share it all with friends, family, and the world on YouTube.",
            domain = "youtube.com",
            sitelinks = listOf(
                SitelinkItem("Trending", "https://www.youtube.com/feed/trending"),
                SitelinkItem("Music", "https://music.youtube.com/"),
                SitelinkItem("YouTube Kids", "https://www.youtubekids.com/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-google",
            keys = setOf("google"),
            officialUrl = "https://www.google.com/",
            title = "Google",
            snippet = "Search the world's information, including webpages, images, videos and more.",
            domain = "google.com",
            sitelinks = listOf(
                SitelinkItem("About", "https://about.google/"),
                SitelinkItem("Gmail", "https://mail.google.com/"),
                SitelinkItem("Maps", "https://maps.google.com/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-openai",
            keys = setOf("openai", "chatgpt"),
            officialUrl = "https://openai.com/",
            title = "OpenAI",
            snippet = "OpenAI is an AI research and deployment company building safe, beneficial artificial intelligence and ChatGPT.",
            domain = "openai.com",
            sitelinks = listOf(
                SitelinkItem("ChatGPT", "https://chatgpt.com/"),
                SitelinkItem("API Platform", "https://platform.openai.com/"),
                SitelinkItem("Research", "https://openai.com/research/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-android",
            keys = setOf("android", "androiddev", "androidstudio"),
            officialUrl = "https://www.android.com/",
            title = "Android | The platform pushing what's possible",
            snippet = "Discover Android phones, tablets, Wear OS, Jetpack Compose developer tools, and platform updates.",
            domain = "android.com",
            sitelinks = listOf(
                SitelinkItem("Developers", "https://developer.android.com/"),
                SitelinkItem("Jetpack Compose", "https://developer.android.com/compose"),
                SitelinkItem("Devices", "https://www.android.com/phones-and-tablets/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-kotlin",
            keys = setOf("kotlin", "kotlinlang"),
            officialUrl = "https://kotlinlang.org/",
            title = "Kotlin Programming Language",
            snippet = "A modern, concise, and multiplatform programming language backed by JetBrains and Google for Android and server-side development.",
            domain = "kotlinlang.org",
            sitelinks = listOf(
                SitelinkItem("Docs", "https://kotlinlang.org/docs/home.html"),
                SitelinkItem("Playground", "https://play.kotlinlang.org/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-spacex",
            keys = setOf("spacex", "starship", "falcon9"),
            officialUrl = "https://www.spacex.com/",
            title = "SpaceX",
            snippet = "SpaceX designs, manufactures and launches the world's most advanced rockets and spacecraft including Falcon 9, Falcon Heavy, Dragon, and Starship.",
            domain = "spacex.com",
            sitelinks = listOf(
                SitelinkItem("Starship", "https://www.spacex.com/vehicles/starship/"),
                SitelinkItem("Falcon 9", "https://www.spacex.com/vehicles/falcon-9/"),
                SitelinkItem("Launches", "https://www.spacex.com/launches/"),
                SitelinkItem("Starlink", "https://www.starlink.com/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-tesla",
            keys = setOf("tesla", "teslamotors"),
            officialUrl = "https://www.tesla.com/",
            title = "Tesla | Electric Cars, Solar & Clean Energy",
            snippet = "Tesla is accelerating the world's transition to sustainable energy with electric vehicles, solar, and integrated renewable energy solutions.",
            domain = "tesla.com",
            sitelinks = listOf(
                SitelinkItem("Model 3", "https://www.tesla.com/model3"),
                SitelinkItem("Model Y", "https://www.tesla.com/modely"),
                SitelinkItem("Cybertruck", "https://www.tesla.com/cybertruck")
            )
        ),
        CuratedBrandEntry(
            id = "curated-nasa",
            keys = setOf("nasa"),
            officialUrl = "https://www.nasa.gov/",
            title = "NASA",
            snippet = "NASA.gov brings you the latest images, videos and news from America's space agency including Artemis, James Webb Space Telescope, and ISS missions.",
            domain = "nasa.gov",
            sitelinks = listOf(
                SitelinkItem("Missions", "https://www.nasa.gov/missions/"),
                SitelinkItem("Image of the Day", "https://www.nasa.gov/image-of-the-day/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-isro",
            keys = setOf("isro"),
            officialUrl = "https://www.isro.gov.in/",
            title = "ISRO — Indian Space Research Organisation",
            snippet = "Official portal of ISRO covering Chandrayaan, Aditya-L1, Gaganyaan, PSLV, and LVM3 missions.",
            domain = "isro.gov.in",
            sitelinks = listOf(
                SitelinkItem("Missions", "https://www.isro.gov.in/Missions.html"),
                SitelinkItem("Gallery", "https://www.isro.gov.in/Gallery.html")
            )
        ),
        CuratedBrandEntry(
            id = "curated-apple",
            keys = setOf("apple", "applecom"),
            officialUrl = "https://www.apple.com/",
            title = "Apple",
            snippet = "Discover iPhone, iPad, Mac, Apple Watch, AirPods, and Apple services.",
            domain = "apple.com",
            sitelinks = listOf(
                SitelinkItem("iPhone", "https://www.apple.com/iphone/"),
                SitelinkItem("Mac", "https://www.apple.com/mac/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-microsoft",
            keys = setOf("microsoft"),
            officialUrl = "https://www.microsoft.com/",
            title = "Microsoft — Cloud, Computers, Apps & Gaming",
            snippet = "Explore Microsoft products and services for your home or business including Windows, Microsoft 365, Azure, and Copilot.",
            domain = "microsoft.com",
            sitelinks = listOf(
                SitelinkItem("Azure", "https://azure.microsoft.com/"),
                SitelinkItem("Microsoft 365", "https://www.microsoft.com/microsoft-365")
            )
        ),
        CuratedBrandEntry(
            id = "curated-amazon",
            keys = setOf("amazon", "amazonin", "amazoncom"),
            officialUrl = "https://www.amazon.in/",
            title = "Amazon — Online Shopping",
            snippet = "Online shopping from the earth's biggest selection of electronics, books, fashion, and everyday essentials.",
            domain = "amazon.in",
            sitelinks = listOf(
                SitelinkItem("Today's Deals", "https://www.amazon.in/gp/goldbox")
            )
        ),
        CuratedBrandEntry(
            id = "curated-flipkart",
            keys = setOf("flipkart"),
            officialUrl = "https://www.flipkart.com/",
            title = "Flipkart Online Shopping India",
            snippet = "Shop electronics, smartphones, fashion, home appliances and more on Flipkart.",
            domain = "flipkart.com",
            sitelinks = emptyList()
        ),
        CuratedBrandEntry(
            id = "curated-meta",
            keys = setOf("meta", "facebook"),
            officialUrl = "https://www.meta.com/",
            title = "Meta",
            snippet = "Building technologies that help people connect, find communities, and grow businesses.",
            domain = "meta.com",
            sitelinks = listOf(
                SitelinkItem("Meta AI", "https://ai.meta.com/")
            )
        ),
        CuratedBrandEntry(
            id = "curated-netflix",
            keys = setOf("netflix"),
            officialUrl = "https://www.netflix.com/",
            title = "Netflix",
            snippet = "Watch Netflix movies & TV shows online or stream right to your smart TV, game console, PC, mobile and more.",
            domain = "netflix.com",
            sitelinks = emptyList()
        ),
        CuratedBrandEntry(
            id = "curated-personality-shivonex",
            keys = setOf(
                "personalityshivonex",
                "shivonexpersonality",
                "personalityshivonexcom",
                "nexuspersona",
                "shivonex",
                "shivonexpersona"
            ),
            officialUrl = "https://personality.shivonex.com/",
            title = "NEXUS Persona — Personality Shivonex",
            snippet = "Official Shivonex NEXUS Persona portal. Create, verify, and manage your public Knowledge Panel profile with photos, bio, and social links.",
            domain = "personality.shivonex.com",
            sitelinks = listOf(
                SitelinkItem("Persona Directory", "https://personality.shivonex.com/directory"),
                SitelinkItem("Create / Claim Profile", "https://personality.shivonex.com/create"),
                SitelinkItem("Search Console", "https://console.shivonex.com/")
            )
        )
    )

    fun findCuratedBrandEntry(query: String): CuratedBrandEntry? {
        val key = query.trim().lowercase().replace("[^a-z0-9]".toRegex(), "")
        return curatedBrands.firstOrNull { key in it.keys }
    }

    fun findCuratedSearchDoc(query: String): SearchDocument? {
        val b = findCuratedBrandEntry(query) ?: return null
        return SearchDocument(
            id = b.id,
            url = b.officialUrl,
            canonicalUrl = b.officialUrl,
            title = b.title,
            snippet = b.snippet,
            domain = b.domain,
            score = 250f,
            source = b.title,
            faviconUrl = "https://www.google.com/s2/favicons?domain=${b.domain}&sz=64",
            isNavigational = true,
            sitelinks = b.sitelinks
        )
    }

    private val retailDomainRegex =
        "(amazon\\.|flipkart\\.|myntra\\.|ajio\\.|nykaa\\.|meesho\\.|tatacliq\\.|croma\\.|reliancedigital\\.|vijaysales\\.|purplle\\.|1mg\\.|pharmeasy\\.|bigbasket\\.|blinkit\\.|zepto\\.|snapdeal\\.|nike\\.|adidas\\.|puma\\.|muuchstac\\.|mamaearth\\.|beardo\\.|beminimalist\\.|mcaffeine\\.|apple\\.|samsung\\.|mi\\.com|vivo\\.|realme\\.|oneplus\\.|bestbuy\\.|walmart\\.)".toRegex(RegexOption.IGNORE_CASE)

    fun isShoppingQuery(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isBlank()) return false
        val shoppingRegex = "\\b(buy|price|cost|under|below|above|around|best|cheap|affordable|budget|deal|deals|discount|offer|offers|sale|shop|shopping|order|online|review|specs|unboxing|combo|pack|kit|shoes|sneakers|sandals|slippers|phone|smartphone|mobile|laptop|macbook|tablet|ipad|watch|smartwatch|headphones|earbuds|earphones|airpods|tws|neckband|tv|television|camera|monitor|keyboard|mouse|speaker|jacket|hoodie|jeans|shirt|tshirt|kurta|saree|bag|backpack|bottle|perfume|deo|deodorant|charger|adapter|powerbank|ac|fridge|refrigerator|trimmer|razor|shaver|facewash|face\\s*wash|cleanser|moisturizer|moisturiser|serum|cream|lotion|shampoo|conditioner|soap|oil|gel|scrub|sunscreen|toner|mask|beard|skincare|skin\\s*care|haircare|grooming|cosmetics|lipstick|protein|whey|supplement|vitamin|creatine|muuchstac|muchstac|beardo|ustraa|mamaearth|minimalist|cetaphil|nivea|garnier|loreal|mcaffeine|plum|dermaco|dotandkey)\\b".toRegex()
        val deviceModelRegex = "\\b(vivo|oppo|realme|redmi|xiaomi|poco|iqoo|oneplus|iphone|samsung|galaxy|pixel|motorola|moto|nothing|nokia|lenovo|asus|dell|hp|acer|sony|bose|jbl|boat|noise|fireboltt|fastrack|titan)\\s+[a-z0-9+]{1,10}\\b".toRegex()
        val currencyRegex = "(₹|\\$|€|£|rs\\.?|inr)\\s*\\d+".toRegex(RegexOption.IGNORE_CASE)
        return shoppingRegex.containsMatchIn(q) || deviceModelRegex.containsMatchIn(q) || currencyRegex.containsMatchIn(q)
    }

    fun hasRetailSignals(query: String, webDocs: List<SearchDocument>): Boolean {
        if (isShoppingQuery(query)) return true
        return webDocs.any { d ->
            val urlLow = d.url.lowercase()
            val txt = "${d.title} ${d.snippet}"
            retailDomainRegex.containsMatchIn(d.domain) ||
                "/(product|products|dp|gp/product|p/itm|shop|buy)\\b".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(urlLow) ||
                "(₹|Rs\\.?\\s*[0-9]+|Add to cart|Buy online)".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(txt)
        }
    }

    fun fetchBrandAndOfficialSiteImages(
        query: String,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String
    ): List<SearchDocument> {
        val out = mutableListOf<SearchDocument>()
        val seenUrls = mutableSetOf<String>()

        fun addDoc(imgUrl: String, pageUrl: String, title: String, domain: String, score: Float) {
            if (!imgUrl.startsWith("http") || !seenUrls.add(imgUrl)) return
            val low = imgUrl.lowercase()
            // Skip raw un-rasterized SVG unless served via Wikimedia Special:FilePath?width=
            if (low.endsWith(".svg") && !low.contains("special:filepath")) return
            if (low.contains("1x1") || low.contains("pixel") || low.contains("spacer")) return
            out.add(
                SearchDocument(
                    id = "brand-${out.size}-${imgUrl.hashCode()}",
                    url = pageUrl,
                    canonicalUrl = pageUrl,
                    title = decodeEntities(title).ifBlank { "$query official visual" },
                    snippet = "",
                    domain = domain,
                    score = score,
                    category = "Images",
                    source = domain,
                    isExternallySourced = true,
                    imageUrl = imgUrl,
                    thumbnailUrl = imgUrl,
                    altText = decodeEntities(title).ifBlank { query },
                    faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=64"
                )
            )
        }

        // 1. Curated brand official page + sitelinks (e.g., github.com, github.com/explore, github.com/features)
        val curated = findCuratedBrandEntry(query)
        val targetPages = mutableListOf<Pair<String, String>>()
        if (curated != null) {
            targetPages.add(curated.officialUrl to curated.domain)
            curated.sitelinks.take(4).forEach { sl ->
                targetPages.add(sl.url to extractHostSafe(sl.url).ifBlank { curated.domain })
            }
        } else {
            // Try top 2 resilient live web links for the query to grab official site OG/hero images
            fetchResilientLiveWebResults(query, httpClient, decodeEntities, limit = 6)
                .filter { !it.domain.contains("wikipedia.org") }
                .take(2)
                .forEach { res ->
                    if (res.domain.isNotBlank()) {
                        targetPages.add(res.url to res.domain)
                    }
                }
        }

        for ((idx, pair) in targetPages.take(4).withIndex()) {
            val (pageUrl, domain) = pair
            runCatching {
                val req = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0.0.0 Mobile Safari/537.36")
                    .build()
                val html = httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) "" else (res.body?.string().orEmpty()).take(180_000)
                }
                if (html.isNotBlank()) {
                    val pageTitle = "<title[^>]*>([\\s\\S]*?)</title>".toRegex(RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.get(1)?.trim().orEmpty()
                        .ifBlank { "$query • $domain" }

                    // og:image / twitter:image / apple-touch-icon
                    val metaPatterns = listOf(
                        "<meta[^>]+(?:property|name)=[\"'](?:og:image|og:image:url|twitter:image|twitter:image:src)[\"'][^>]+content=[\"']([^\"']+)[\"']",
                        "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"'](?:og:image|og:image:url|twitter:image|twitter:image:src)[\"']",
                        "<link[^>]+rel=[\"'][^\"']*apple-touch-icon[^\"']*[\"'][^>]+href=[\"']([^\"']+)[\"']"
                    )
                    for (pat in metaPatterns) {
                        for (m in pat.toRegex(RegexOption.IGNORE_CASE).findAll(html).take(4)) {
                            val resolved = resolveAbsoluteUrl(pageUrl, m.groupValues[1])
                            if (resolved != null) {
                                addDoc(resolved, pageUrl, pageTitle, domain, 24.0f - idx * 0.4f)
                            }
                        }
                    }

                    // Prominent hero/feature <img> tags on the official page
                    val imgRegex = "<img[^>]+(?:src|data-src)=[\"']([^\"']+)[\"'][^>]*>".toRegex(RegexOption.IGNORE_CASE)
                    var count = 0
                    for (m in imgRegex.findAll(html)) {
                        val tag = m.value
                        val resolved = resolveAbsoluteUrl(pageUrl, m.groupValues[1]) ?: continue
                        val low = resolved.lowercase()
                        if (low.endsWith(".svg") || low.contains("avatar") || low.contains("emoji") ||
                            low.contains("spinner") || low.contains("badge")
                        ) continue
                        val altMatch = "alt=[\"']([^\"']*)[\"']".toRegex(RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1).orEmpty()
                        val imgTitle = if (altMatch.length >= 3) "$altMatch — $domain" else pageTitle
                        addDoc(resolved, pageUrl, imgTitle, domain, 21.0f - idx * 0.3f - count * 0.2f)
                        count++
                        if (count >= 4) break
                    }
                }
            }
        }

        // 2. Wikidata P154 (official logo) + P18 (entity visual), served as rasterized PNG via Special:FilePath?width=720
        runCatching {
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val searchUrl = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$enc&language=en&limit=2&format=json"
            val sBody = httpClient.newCall(Request.Builder().url(searchUrl).header("User-Agent", "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)").build())
                .execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val qids = mutableListOf<String>()
            val sArr = JSONObject(sBody).optJSONArray("search")
            if (sArr != null) {
                for (i in 0 until sArr.length()) {
                    sArr.optJSONObject(i)?.optString("id", "")?.takeIf { it.isNotBlank() }?.let { qids.add(it) }
                }
            }
            if (qids.isNotEmpty()) {
                val eUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${qids.joinToString("|")}&props=claims|labels&languages=en&format=json"
                val eBody = httpClient.newCall(Request.Builder().url(eUrl).header("User-Agent", "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)").build())
                    .execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
                val entities = JSONObject(eBody).optJSONObject("entities")
                for (qid in qids) {
                    val ent = entities?.optJSONObject(qid) ?: continue
                    val claims = ent.optJSONObject("claims") ?: continue
                    val label = ent.optJSONObject("labels")?.optJSONObject("en")?.optString("value", query) ?: query
                    for ((prop, score) in listOf("P154" to 25.0f, "P18" to 19.5f)) {
                        val arr = claims.optJSONArray(prop) ?: continue
                        for (j in 0 until arr.length().coerceAtMost(2)) {
                            val fileName = arr.optJSONObject(j)?.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.opt("value") as? String ?: continue
                            val thumbUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/${URLEncoder.encode(fileName.replace(' ', '_'), "UTF-8")}?width=720"
                            val descPage = "https://commons.wikimedia.org/wiki/File:${URLEncoder.encode(fileName.replace(' ', '_'), "UTF-8")}"
                            val dom = curated?.domain ?: "commons.wikimedia.org"
                            addDoc(thumbUrl, curated?.officialUrl ?: descPage, "$label Official Logo / Visual", dom, score)
                        }
                    }
                }
            }
        }

        return out
    }

    data class LiveWebResult(
        val url: String,
        val title: String,
        val snippet: String,
        val domain: String,
        val source: String,
        val score: Float
    )

    fun fetchResilientLiveWebResults(
        query: String,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String,
        limit: Int = 15
    ): List<LiveWebResult> {
        val out = mutableListOf<LiveWebResult>()
        val seen = mutableSetOf<String>()
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")

        fun push(url: String, title: String, snippet: String, source: String, score: Float) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) return
            val norm = url.lowercase().trimEnd('/')
            if (!seen.add(norm)) return
            val dom = extractHostSafe(url).ifBlank { return }
            out.add(
                LiveWebResult(
                    url = url,
                    title = decodeEntities(title).ifBlank { dom },
                    snippet = decodeEntities(snippet).ifBlank { title.ifBlank { dom } },
                    domain = dom,
                    source = decodeEntities(source).ifBlank { dom },
                    score = score
                )
            )
        }

        // Run DuckDuckGo, Bing, and Wikipedia IN PARALLEL for fast <1.5s results
        val ddgFuture = CompletableFuture.supplyAsync({
            val list = mutableListOf<LiveWebResult>()
            runCatching {
                val req = Request.Builder()
                    .url("https://html.duckduckgo.com/html/?q=$encoded")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                    .header("Accept-Language", "en-IN,en;q=0.9")
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (res.code == 200) {
                        val html = res.body?.string().orEmpty()
                        if (html.isNotBlank() && !html.contains("anomaly-modal")) {
                            val titleRegex = "<h2 class=\"result__title\">[\\s\\S]*?<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</a>".toRegex()
                            val snippetRegex = "<a class=\"result__snippet\"[^>]*>([\\s\\S]*?)</a>".toRegex()
                            val titles = titleRegex.findAll(html).map { m ->
                                var rawUrl = m.groupValues[1]
                                if (rawUrl.contains("uddg=")) {
                                    runCatching {
                                        val uri = URI(if (rawUrl.startsWith("http")) rawUrl else "https://duckduckgo.com$rawUrl")
                                        uri.rawQuery.split("&").forEach { kv ->
                                            val parts = kv.split("=")
                                            if (parts[0] == "uddg" && parts.size > 1) {
                                                rawUrl = java.net.URLDecoder.decode(parts[1], "UTF-8")
                                            }
                                        }
                                    }
                                }
                                rawUrl to m.groupValues[2].replace("<[^>]*>".toRegex(), "").trim()
                            }.toList()
                            val snippets = snippetRegex.findAll(html).map {
                                it.groupValues[1].replace("<[^>]*>".toRegex(), "").trim()
                            }.toList()
                            for (i in titles.indices) {
                                val (u, t) = titles[i]
                                val dom = extractHostSafe(u)
                                val wiki = dom.contains("wikipedia.org")
                                val baseScore = max(1.0f, 12.0f - i * 0.4f)
                                if (u.startsWith("http") && dom.isNotBlank()) {
                                    list.add(
                                        LiveWebResult(
                                            url = u,
                                            title = decodeEntities(t).ifBlank { dom },
                                            snippet = decodeEntities(snippets.getOrNull(i).orEmpty()).ifBlank { t },
                                            domain = dom,
                                            source = dom,
                                            score = if (wiki) baseScore * 0.35f else baseScore
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            list
        }, networkExecutor)

        val bingFuture = CompletableFuture.supplyAsync({
            val list = mutableListOf<LiveWebResult>()
            runCatching {
                val req = Request.Builder()
                    .url("https://www.bing.com/search?q=$encoded&cc=IN&setlang=en")
                    .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                    .header("Accept-Language", "en-IN,en;q=0.9")
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val html = res.body?.string().orEmpty()
                        val algoRegex = "<li[^>]*class=\"[^\"]*\\bb_algo\\b[^\"]*\"[^>]*>([\\s\\S]*?)</li>".toRegex(RegexOption.IGNORE_CASE)
                        var idx = 0
                        for (bm in algoRegex.findAll(html)) {
                            val block = bm.groupValues[1]
                            val linkMatch = ("<h2[^>]*>[\\s\\S]*?<a[^>]*href=\"(https?://[^\"]+)\"[^>]*>([\\s\\S]*?)</a>".toRegex(RegexOption.IGNORE_CASE).find(block)
                                ?: "<a[^>]*href=\"(https?://[^\"]+)\"[^>]*>([\\s\\S]*?)</a>".toRegex(RegexOption.IGNORE_CASE).find(block))
                                ?: continue
                            var destUrl = decodeEntities(linkMatch.groupValues[1])
                            if (destUrl.contains("bing.com/ck/a") && destUrl.contains("u=")) {
                                runCatching {
                                    val qPart = URI(destUrl).rawQuery.orEmpty().split("&")
                                        .firstOrNull { it.startsWith("u=") }?.substringAfter("u=").orEmpty()
                                    val b64 = if (qPart.startsWith("a1")) qPart.drop(2) else qPart
                                    val decoded = String(
                                        android.util.Base64.decode(
                                            b64.replace('-', '+').replace('_', '/'),
                                            android.util.Base64.DEFAULT
                                        ),
                                        Charsets.UTF_8
                                    )
                                    if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                                        destUrl = decoded
                                    }
                                }
                            }
                            val host = extractHostSafe(destUrl)
                            if (host.isBlank() || host.endsWith("bing.com")) continue
                            val cleanTitle = linkMatch.groupValues[2].replace("<[^>]*>".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()
                            val snipMatch = ("<div class=\"b_caption\"[^>]*>[\\s\\S]*?<p[^>]*>([\\s\\S]*?)</p>".toRegex(RegexOption.IGNORE_CASE).find(block)
                                ?: "<p[^>]*>([\\s\\S]*?)</p>".toRegex(RegexOption.IGNORE_CASE).find(block))
                            val snip = snipMatch?.groupValues?.get(1)?.replace("<[^>]*>".toRegex(), " ")?.replace("\\s+".toRegex(), " ")?.trim().orEmpty()
                            val wiki = host.contains("wikipedia.org")
                            val score = max(1.0f, 11.5f - idx * 0.4f)
                            list.add(
                                LiveWebResult(
                                    url = destUrl,
                                    title = decodeEntities(cleanTitle).ifBlank { host },
                                    snippet = decodeEntities(snip).ifBlank { cleanTitle },
                                    domain = host,
                                    source = host,
                                    score = if (wiki) score * 0.4f else score
                                )
                            )
                            idx++
                            if (list.size >= limit + 4) break
                        }
                    }
                }
            }
            list
        }, networkExecutor)

        val wpFuture = CompletableFuture.supplyAsync({
            val list = mutableListOf<LiveWebResult>()
            runCatching {
                val wpUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&utf8=1&srlimit=5&srprop=snippet|timestamp"
                val req = Request.Builder()
                    .url(wpUrl)
                    .header("User-Agent", "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)")
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val arr = JSONObject(res.body?.string().orEmpty()).optJSONObject("query")?.optJSONArray("search")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val title = obj.optString("title", "")
                                if (title.isBlank()) continue
                                val slug = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "_")
                                val snip = obj.optString("snippet", "").replace("<[^>]*>".toRegex(), "").trim()
                                list.add(
                                    LiveWebResult(
                                        url = "https://en.wikipedia.org/wiki/$slug",
                                        title = decodeEntities(title),
                                        snippet = decodeEntities(snip).ifBlank { title },
                                        domain = "en.wikipedia.org",
                                        source = "Wikipedia",
                                        score = max(1.2f, 3.8f - i * 0.2f)
                                    )
                                )
                            }
                        }
                    }
                }
            }
            list
        }, networkExecutor)

        ddgFuture.get().forEach { push(it.url, it.title, it.snippet, it.source, it.score) }
        bingFuture.get().forEach { push(it.url, it.title, it.snippet, it.source, it.score) }
        wpFuture.get().forEach { push(it.url, it.title, it.snippet, it.source, it.score) }

        // Only hit Google News RSS if the 3 parallel web providers returned fewer than 4 docs
        if (out.size < 4) {
            runCatching {
                val rssUrl = "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
                val req = Request.Builder().url(rssUrl).header("User-Agent", "NEXUS-Search/4.0").build()
                httpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val xml = res.body?.string().orEmpty()
                        var idx = 0
                        for (m in "<item>[\\s\\S]*?</item>".toRegex().findAll(xml)) {
                            val x = m.value
                            val title = "<title>(.*?)</title>".toRegex().find(x)?.groupValues?.get(1)
                                ?.replace("<!\\[CDATA\\[(.*?)\\]\\]>".toRegex(), "$1")?.trim().orEmpty()
                            val link = "<link>(.*?)</link>".toRegex().find(x)?.groupValues?.get(1)?.trim().orEmpty()
                            val src = "<source[^>]*>(.*?)</source>".toRegex().find(x)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "News" }
                            if (title.isNotBlank() && link.isNotBlank()) {
                                push(link, title, "$title ($src)", src, max(1.0f, 5.2f - idx * 0.3f))
                                idx++
                                if (idx >= 5) break
                            }
                        }
                    }
                }
            }
        }

        return out
    }

    private fun fetchAmazonIndiaProducts(
        query: String,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String
    ): List<ProductItem> {
        val out = mutableListOf<ProductItem>()
        runCatching {
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val req = Request.Builder()
                .url("https://www.amazon.in/s?k=$enc")
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-IN,en;q=0.9")
                .build()
            val html = httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) "" else res.body?.string().orEmpty().take(500_000)
            }
            if (html.isBlank()) return out
            val blocks = html.split("data-component-type=\"s-search-result\"").drop(1).take(14)
            val seenAsin = mutableSetOf<String>()
            for (b in blocks) {
                val asin = "data-asin=\"(B[A-Z0-9]{9})\"".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1) ?: continue
                if (!seenAsin.add(asin)) continue

                val altTitle = "class=\"s-image\"[^>]*alt=\"([^\"]+)\"".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?: "alt=\"([^\"]+)\"[^>]*class=\"s-image\"".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?: "aria-label=\"([^\"]+)\"".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?: ""
                val h2Title = "<h2[^>]*>([\\s\\S]*?)</h2>".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?.replace("<[^>]+>".toRegex(), " ")?.replace("\\s+".toRegex(), " ")?.trim().orEmpty()
                val rawTitle = if (altTitle.length > h2Title.length + 4) altTitle else h2Title.ifBlank { altTitle }
                val title = decodeEntities(rawTitle).replace("^Sponsored Ad\\s*-\\s*".toRegex(RegexOption.IGNORE_CASE), "").trim()

                val img = "class=\"s-image\"[^>]*src=\"(https://[^\"]+)\"".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?: "src=\"(https://m\\.media-amazon\\.com/images/I/[^\"]+)\"".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?: ""
                val wholePrice = "class=\"a-price-whole\">([^<]+)<".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1).orEmpty()
                val priceAmt = wholePrice.replace("[^\\d.]".toRegex(), "").toDoubleOrNull() ?: 0.0
                if (title.isBlank() || !img.startsWith("http") || priceAmt <= 0.0) continue

                val rating = "class=\"a-icon-alt\">([0-9.]+)\\s+out of 5".toRegex(RegexOption.IGNORE_CASE)
                    .find(b)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 0.1..5.0 }
                val revStr = "aria-label=\"([0-9,]+)\\s+ratings?\"".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?: "class=\"a-size-base s-underline-text\">([0-9,]+)<".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?: ""
                val reviews = revStr.replace(",", "").toIntOrNull()?.takeIf { it > 0 }
                val delivery = "(FREE delivery[^<]{0,45})".toRegex(RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)
                    ?.replace("\\s+".toRegex(), " ")?.trim() ?: "Amazon India"

                out.add(
                    ProductItem(
                        id = "amz-$asin",
                        title = title.take(110),
                        priceText = formatPrice(priceAmt, "INR"),
                        priceAmount = priceAmt,
                        currency = "INR",
                        imageUrl = img,
                        productUrl = "https://www.amazon.in/dp/$asin",
                        storeName = "Amazon.in",
                        storeDomain = "amazon.in",
                        storeLogoUrl = "https://www.google.com/s2/favicons?domain=amazon.in&sz=64",
                        rating = rating,
                        reviewCount = reviews,
                        deliveryInfo = delivery
                    )
                )
                if (out.size >= 6) break
            }
        }
        return out
    }

    private fun fetchFlipkartProducts(
        query: String,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String
    ): List<ProductItem> {
        val out = mutableListOf<ProductItem>()
        runCatching {
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val req = Request.Builder()
                .url("https://www.flipkart.com/search?q=$enc")
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-IN,en;q=0.9")
                .build()
            val html = httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) "" else res.body?.string().orEmpty().take(480_000)
            }
            if (html.isBlank()) return out
            val linkRegex = "href=\"(/[^\"#]*/p/itm[^\"?#]+[^\"]*)\"".toRegex(RegexOption.IGNORE_CASE)
            val seenPaths = mutableSetOf<String>()
            for (m in linkRegex.findAll(html)) {
                val rel = decodeEntities(m.groupValues[1])
                val basePath = rel.substringBefore('?')
                if (!seenPaths.add(basePath)) continue

                val start = (m.range.first - 450).coerceAtLeast(0)
                val end = (m.range.last + 3600).coerceAtMost(html.length)
                val slice = html.substring(start, end)
                val img = "(https://rukminim[0-9]*\\.flixcart\\.com/image/[^\"'\\\\]+)".toRegex(RegexOption.IGNORE_CASE)
                    .find(slice)?.groupValues?.get(1).orEmpty()
                val rawTitle = "alt=\"([^\"]{6,140})\"".toRegex(RegexOption.IGNORE_CASE).find(slice)?.groupValues?.get(1)
                    ?: "title=\"([^\"]{6,140})\"".toRegex(RegexOption.IGNORE_CASE).find(slice)?.groupValues?.get(1)
                    ?: ""
                val decodedSlice = decodeEntities(slice)
                val priceMatch = "₹\\s*([0-9,]{2,8})".toRegex().find(decodedSlice)
                val priceAmt = priceMatch?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
                if (!img.startsWith("http") || rawTitle.isBlank()) continue

                out.add(
                    ProductItem(
                        id = "fk-${basePath.hashCode()}",
                        title = decodeEntities(rawTitle).take(110),
                        priceText = if (priceAmt > 0.0) formatPrice(priceAmt, "INR") else "Check on Flipkart",
                        priceAmount = priceAmt,
                        currency = "INR",
                        imageUrl = img,
                        productUrl = "https://www.flipkart.com$rel",
                        storeName = "Flipkart",
                        storeDomain = "flipkart.com",
                        storeLogoUrl = "https://www.google.com/s2/favicons?domain=flipkart.com&sz=64",
                        deliveryInfo = if (slice.contains("free delivery", ignoreCase = true)) "Free delivery" else "Flipkart"
                    )
                )
                if (out.size >= 5) break
            }
        }
        return out
    }

    fun discoverLiveShoppingProducts(
        query: String,
        webDocs: List<SearchDocument>,
        httpClient: OkHttpClient,
        decodeEntities: (String) -> String
    ): List<ProductItem> {
        if (!hasRetailSignals(query, webDocs)) return emptyList()
        val products = mutableListOf<ProductItem>()
        val seenKeys = mutableSetOf<String>()

        fun pushProd(p: ProductItem) {
            val k = "${p.storeDomain}:${p.title.lowercase().take(36)}"
            if (seenKeys.add(k)) {
                products.add(p)
            }
        }

        // 1. Live retail search from Amazon.in & Flipkart in parallel
        val amzFuture = CompletableFuture.supplyAsync({
            fetchAmazonIndiaProducts(query, httpClient, decodeEntities)
        }, networkExecutor)
        val fkFuture = CompletableFuture.supplyAsync({
            fetchFlipkartProducts(query, httpClient, decodeEntities)
        }, networkExecutor)
        val amz = amzFuture.get()
        val fk = fkFuture.get()
        val maxLen = max(amz.size, fk.size)
        for (i in 0 until maxLen) {
            if (i < amz.size) pushProd(amz[i])
            if (i < fk.size) pushProd(fk[i])
        }

        val retailDomains = setOf(
            "amazon.in", "amazon.com", "flipkart.com", "myntra.com", "ajio.com",
            "nykaa.com", "meesho.com", "tatacliq.com", "croma.com", "reliancedigital.in",
            "vijaysales.com", "snapdeal.com", "shopclues.com", "decathlon.in", "purplle.com",
            "1mg.com", "bigbasket.com", "muuchstac.com", "mamaearth.in", "beardo.in",
            "nike.com", "adidas.co.in", "puma.com", "vivo.com", "samsung.com",
            "apple.com", "mi.com", "realme.com", "oneplus.in", "gsmarena.com",
            "91mobiles.com", "smartprix.com", "gadgets360.com", "bestbuy.com", "walmart.com"
        )

        val candidates = mutableListOf<Triple<String, String, String>>() // url, title, snippet
        for (d in webDocs) {
            candidates.add(Triple(d.url, d.title, d.snippet))
        }
        if (products.size < 4) {
            fetchResilientLiveWebResults("${query.trim()} price buy india", httpClient, decodeEntities, limit = 8)
                .forEach { r ->
                    if (candidates.none { it.first == r.url }) {
                        candidates.add(Triple(r.url, r.title, r.snippet))
                    }
                }
        }

        // Prioritize real retail / electronics product pages first
        val prioritized = candidates.sortedByDescending { (url, _, _) ->
            val dom = extractHostSafe(url)
            if (retailDomains.any { dom == it || dom.endsWith(".$it") }) 2 else 0
        }.take(6)

        val seenUrls = mutableSetOf<String>()

        if (products.size < 4) {
            for ((idx, item) in prioritized.withIndex()) {
                val (pageUrl, fallbackTitle, fallbackSnippet) = item
                if (!seenUrls.add(pageUrl)) continue
                val domain = extractHostSafe(pageUrl).ifBlank { "store" }
                val storeName = domain.substringBefore('.').replaceFirstChar { it.uppercase() }
                val logoUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=64"

                runCatching {
                    val req = Request.Builder()
                        .url(pageUrl)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0.0.0 Mobile Safari/537.36")
                        .header("Accept-Language", "en-IN,en;q=0.9")
                        .build()
                    val html = httpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) "" else (res.body?.string().orEmpty()).take(200_000)
                    }

                    var extractedTitle = fallbackTitle
                    var extractedPriceText = ""
                    var extractedAmount = 0.0
                    var extractedCurrency = "INR"
                    var extractedImage = ""
                    var extractedRating: Double? = null
                    var extractedReviews: Int? = null
                    var extractedDelivery = ""

                    if (html.isNotBlank()) {
                        // 1. JSON-LD Product / Offer / AggregateOffer
                        val ldRegex = "<script[^>]+type=[\"']application/ld\\+json[\"'][^>]*>([\\s\\S]*?)</script>".toRegex(RegexOption.IGNORE_CASE)
                        for (m in ldRegex.findAll(html)) {
                            val rawJson = m.groupValues[1].trim()
                            parseProductJsonLd(rawJson)?.let { parsed ->
                                if (parsed.title.isNotBlank()) extractedTitle = parsed.title
                                if (parsed.priceText.isNotBlank()) {
                                    extractedPriceText = parsed.priceText
                                    extractedAmount = parsed.priceAmount
                                    extractedCurrency = parsed.currency
                                }
                                if (parsed.imageUrl.isNotBlank()) extractedImage = resolveAbsoluteUrl(pageUrl, parsed.imageUrl).orEmpty()
                                if (parsed.rating != null) extractedRating = parsed.rating
                                if (parsed.reviewCount != null) extractedReviews = parsed.reviewCount
                            }
                        }

                        // 2. OG meta fallback
                        if (extractedTitle.isBlank()) {
                            extractedTitle = extractMetaContent(html, "og:title")
                                ?: "<title[^>]*>([\\s\\S]*?)</title>".toRegex(RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.trim().orEmpty()
                        }
                        if (extractedImage.isBlank()) {
                            val ogImg = extractMetaContent(html, "og:image") ?: extractMetaContent(html, "twitter:image")
                            if (!ogImg.isNullOrBlank()) {
                                extractedImage = resolveAbsoluteUrl(pageUrl, ogImg).orEmpty()
                            }
                        }
                        if (extractedImage.isBlank()) {
                            for (im in "<img[^>]+(?:src|data-src)=[\"']([^\"']+)[\"']".toRegex(RegexOption.IGNORE_CASE).findAll(html)) {
                                val cand = resolveAbsoluteUrl(pageUrl, im.groupValues[1]) ?: continue
                                if (!isGenericStoreLogo(cand)) {
                                    extractedImage = cand
                                    break
                                }
                            }
                        }

                        if (extractedPriceText.isBlank()) {
                            val metaPrice = extractMetaContent(html, "product:price:amount")
                                ?: extractMetaContent(html, "og:price:amount")
                                ?: "itemprop=[\"']price[\"'][^>]+content=[\"']([0-9.,]+)[\"']".toRegex(RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
                            val metaCurr = extractMetaContent(html, "product:price:currency")
                                ?: extractMetaContent(html, "og:price:currency")
                                ?: "INR"
                            val amt = metaPrice?.replace(",", "")?.toDoubleOrNull() ?: 0.0
                            if (amt > 0.0) {
                                extractedAmount = amt
                                extractedCurrency = metaCurr
                                extractedPriceText = formatPrice(amt, metaCurr)
                            }
                        }

                        if (extractedPriceText.isBlank()) {
                            val cleanBody = html.replace("<script[\\s\\S]*?</script>".toRegex(RegexOption.IGNORE_CASE), " ")
                                .replace("<style[\\s\\S]*?</style>".toRegex(RegexOption.IGNORE_CASE), " ")
                                .replace("<[^>]+>".toRegex(), " ")
                                .replace("\\s+".toRegex(), " ")
                            extractPriceFromText(cleanBody)?.let { (pt, amt, cur) ->
                                extractedPriceText = pt
                                extractedAmount = amt
                                extractedCurrency = cur
                            }
                        }

                        if (html.contains("free delivery", ignoreCase = true) || html.contains("free shipping", ignoreCase = true)) {
                            extractedDelivery = "Free delivery"
                        }
                    }

                    if (extractedPriceText.isBlank()) {
                        extractPriceFromText("$fallbackTitle $fallbackSnippet")?.let { (pt, amt, cur) ->
                            extractedPriceText = pt
                            extractedAmount = amt
                            extractedCurrency = cur
                        }
                    }

                    if (isGenericStoreLogo(extractedImage)) {
                        extractedImage = ""
                    }

                    val cleanTitle = decodeEntities(extractedTitle)
                        .replace("\\s+".toRegex(), " ")
                        .trim()
                        .take(90)

                    if (cleanTitle.isNotBlank() && extractedImage.isNotBlank() && (extractedPriceText.isNotBlank() || idx < 4)) {
                        pushProd(
                            ProductItem(
                                id = "prod-${products.size}-${pageUrl.hashCode()}",
                                title = cleanTitle,
                                priceText = extractedPriceText.ifBlank { "Check price on $storeName" },
                                priceAmount = extractedAmount,
                                currency = extractedCurrency,
                                imageUrl = extractedImage,
                                productUrl = pageUrl,
                                storeName = storeName,
                                storeDomain = domain,
                                storeLogoUrl = logoUrl,
                                rating = extractedRating,
                                reviewCount = extractedReviews,
                                deliveryInfo = extractedDelivery
                            )
                        )
                    }
                }
                if (products.size >= 8) break
            }
        }

        // If shopping query returned < 2 real products with extracted images, supplement via Wikimedia/Openverse product visual + price docs
        if (products.isEmpty() && webDocs.isNotEmpty()) {
            val fallbackImg = fetchFirstProductThumbnail(query, httpClient)
            webDocs.take(4).forEachIndexed { idx, doc ->
                val priceFromSnip = extractPriceFromText("${doc.title} ${doc.snippet}")
                val img = doc.imageUrl ?: doc.thumbnailUrl ?: fallbackImg
                if (!img.isNullOrBlank()) {
                    val storeName = doc.domain.substringBefore('.').replaceFirstChar { it.uppercase() }
                    products.add(
                        ProductItem(
                            id = "prod-fb-$idx",
                            title = decodeEntities(doc.title).take(90),
                            priceText = priceFromSnip?.first ?: "View price on $storeName",
                            priceAmount = priceFromSnip?.second ?: 0.0,
                            currency = priceFromSnip?.third ?: "INR",
                            imageUrl = img,
                            productUrl = doc.url,
                            storeName = storeName,
                            storeDomain = doc.domain,
                            storeLogoUrl = doc.faviconUrl ?: "https://www.google.com/s2/favicons?domain=${doc.domain}&sz=64"
                        )
                    )
                }
            }
        }

        return products
    }

    fun fetchReadablePageText(url: String, httpClient: OkHttpClient, decodeEntities: (String) -> String): String {
        if (!url.startsWith("http")) return ""
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                .build()
            val html = httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) "" else (res.body?.string().orEmpty()).take(180_000)
            }
            if (html.isBlank()) return ""
            val stripped = html
                .replace("<script[\\s\\S]*?</script>".toRegex(RegexOption.IGNORE_CASE), " ")
                .replace("<style[\\s\\S]*?</style>".toRegex(RegexOption.IGNORE_CASE), " ")
                .replace("<header[\\s\\S]*?</header>".toRegex(RegexOption.IGNORE_CASE), " ")
                .replace("<nav[\\s\\S]*?</nav>".toRegex(RegexOption.IGNORE_CASE), " ")
                .replace("<aside[\\s\\S]*?</aside>".toRegex(RegexOption.IGNORE_CASE), " ")
                .replace("<form[\\s\\S]*?</form>".toRegex(RegexOption.IGNORE_CASE), " ")
                .replace("<footer[\\s\\S]*?</footer>".toRegex(RegexOption.IGNORE_CASE), " ")
                .replace("<svg[\\s\\S]*?</svg>".toRegex(RegexOption.IGNORE_CASE), " ")

            val paragraphs = mutableListOf<String>()
            for (pm in "<p[^>]*>([\\s\\S]*?)</p>".toRegex(RegexOption.IGNORE_CASE).findAll(stripped)) {
                val pText = decodeEntities(pm.groupValues[1].replace("<[^>]+>".toRegex(), " "))
                    .replace("\\s+".toRegex(), " ")
                    .trim()
                if (pText.length >= 45 && !"^(cookie|sign in|log in|skip to|menu|search)".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(pText)) {
                    paragraphs.add(pText)
                    if (paragraphs.joinToString(" ").length >= 1500) break
                }
            }
            if (paragraphs.isNotEmpty()) {
                return@runCatching paragraphs.joinToString(" ").take(1500)
            }
            decodeEntities(stripped.replace("<[^>]+>".toRegex(), " ")).replace("\\s+".toRegex(), " ").trim().take(1200)
        }.getOrDefault("")
    }

    private fun fetchFirstProductThumbnail(query: String, httpClient: OkHttpClient): String? {
        return runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val ovUrl = "https://api.openverse.org/v1/images/?q=$enc&page_size=4"
            val body = httpClient.newCall(Request.Builder().url(ovUrl).header("User-Agent", "NEXUS-Android/4.0").build())
                .execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val arr = JSONObject(body).optJSONArray("results") ?: return null
            for (i in 0 until arr.length()) {
                val u = arr.optJSONObject(i)?.optString("thumbnail", "")?.takeIf { it.startsWith("http") }
                if (u != null) return u
            }
            null
        }.getOrNull()
    }

    private fun fetchDuckDuckGoLinks(query: String, httpClient: OkHttpClient): List<Pair<String, String>> {
        return runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://html.duckduckgo.com/html/?q=$enc")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/125.0.0.0 Safari/537.36")
                .build()
            val html = httpClient.newCall(req).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            if (html.isBlank()) return emptyList()
            val titleRegex = "<h2 class=\"result__title\">[\\s\\S]*?<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</a>".toRegex()
            titleRegex.findAll(html).mapNotNull { m ->
                var rawUrl = m.groupValues[1]
                if (rawUrl.contains("uddg=")) {
                    runCatching {
                        val uri = URI(if (rawUrl.startsWith("http")) rawUrl else "https://duckduckgo.com$rawUrl")
                        uri.rawQuery.split("&").forEach { kv ->
                            val parts = kv.split("=")
                            if (parts[0] == "uddg" && parts.size > 1) {
                                rawUrl = java.net.URLDecoder.decode(parts[1], "UTF-8")
                            }
                        }
                    }
                }
                val title = m.groupValues[2].replace("<[^>]*>".toRegex(), "").trim()
                if (rawUrl.startsWith("http")) rawUrl to title else null
            }.take(10).toList()
        }.getOrDefault(emptyList())
    }

    private data class ParsedLdProduct(
        val title: String,
        val priceText: String,
        val priceAmount: Double,
        val currency: String,
        val imageUrl: String,
        val rating: Double?,
        val reviewCount: Int?
    )

    private fun parseProductJsonLd(rawJson: String): ParsedLdProduct? {
        return runCatching {
            val nodes = mutableListOf<JSONObject>()
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { nodes.add(it) }
            } else if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                nodes.add(obj)
                obj.optJSONArray("@graph")?.let { g ->
                    for (i in 0 until g.length()) g.optJSONObject(i)?.let { nodes.add(it) }
                }
            }
            for (n in nodes) {
                val typeStr = n.opt("@type")?.toString()?.lowercase().orEmpty()
                if (!typeStr.contains("product")) continue
                val name = n.optString("name", "")
                val imgField = n.opt("image")
                val image = when (imgField) {
                    is String -> imgField
                    is JSONArray -> imgField.optString(0, "")
                    is JSONObject -> imgField.optString("url", "")
                    else -> ""
                }
                val offersRaw = n.opt("offers")
                val offerObj = when (offersRaw) {
                    is JSONObject -> offersRaw
                    is JSONArray -> offersRaw.optJSONObject(0)
                    else -> null
                }
                val priceRaw = offerObj?.optString("price", "")?.ifBlank { offerObj.optString("lowPrice", "") }.orEmpty()
                val priceAmt = priceRaw.replace(",", "").toDoubleOrNull() ?: 0.0
                val curr = offerObj?.optString("priceCurrency", "INR")?.ifBlank { "INR" } ?: "INR"
                val ratingObj = n.optJSONObject("aggregateRating")
                val rating = ratingObj?.optDouble("ratingValue", -1.0)?.takeIf { it in 0.1..5.0 }
                val reviews = ratingObj?.optInt("reviewCount", -1)?.takeIf { it > 0 }
                    ?: ratingObj?.optInt("ratingCount", -1)?.takeIf { it > 0 }
                return ParsedLdProduct(
                    title = name,
                    priceText = if (priceAmt > 0.0) formatPrice(priceAmt, curr) else "",
                    priceAmount = priceAmt,
                    currency = curr,
                    imageUrl = image,
                    rating = rating,
                    reviewCount = reviews
                )
            }
            null
        }.getOrNull()
    }

    private fun extractMetaContent(html: String, key: String): String? {
        val esc = Regex.escape(key)
        val r1 = "<meta[^>]+(?:property|name)=[\"']$esc[\"'][^>]+content=[\"']([^\"']+)[\"']".toRegex(RegexOption.IGNORE_CASE)
        val r2 = "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']$esc[\"']".toRegex(RegexOption.IGNORE_CASE)
        return (r1.find(html) ?: r2.find(html))?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun extractPriceFromText(text: String): Triple<String, Double, String>? {
        val m = "(₹|Rs\\.?|INR|\\$|USD|€|£)\\s*([0-9][0-9,]{1,9}(?:\\.[0-9]{1,2})?)".toRegex(RegexOption.IGNORE_CASE)
            .find(text) ?: return null
        val sym = m.groupValues[1].uppercase()
        val num = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: return null
        if (num <= 1.0) return null
        val cur = when {
            sym.contains("$") || sym.contains("USD") -> "USD"
            sym.contains("€") -> "EUR"
            sym.contains("£") -> "GBP"
            else -> "INR"
        }
        return Triple(formatPrice(num, cur), num, cur)
    }

    private fun formatPrice(amount: Double, currency: String): String {
        val sym = when (currency.uppercase()) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            else -> "₹"
        }
        val rounded = if (amount % 1.0 == 0.0) amount.toLong().toString() else String.format(Locale.US, "%.2f", amount)
        return "$sym$rounded"
    }

    private fun isGenericStoreLogo(url: String): Boolean {
        if (url.isBlank()) return true
        val low = url.lowercase()
        return low.endsWith(".svg") ||
            low.contains("favicon") ||
            low.contains("sprite") ||
            low.contains("placeholder") ||
            low.contains("/logo") ||
            low.contains("brand-logo") ||
            low.contains("site-logo")
    }

    private fun resolveAbsoluteUrl(baseUrl: String, candidate: String): String? {
        val c = candidate.trim()
        if (c.isBlank() || c.startsWith("data:")) return null
        return runCatching {
            when {
                c.startsWith("http://") || c.startsWith("https://") -> c
                c.startsWith("//") -> "https:$c"
                else -> URI(baseUrl).resolve(c).toString()
            }
        }.getOrNull()
    }

    private fun extractHostSafe(rawUrl: String): String {
        return runCatching { URI(rawUrl).host?.lowercase()?.removePrefix("www.") ?: "" }.getOrDefault("")
    }
}

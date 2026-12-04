package com.example.nexus.data

import android.content.Context
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.PersonaDiscussionItem
import com.example.nexus.model.PersonaNewsItem
import com.example.nexus.model.PersonaPhoto
import com.example.nexus.model.RelatedPersonItem
import com.example.nexus.model.calculatePersonAge
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

internal class OfflinePersonaStore(private val appContext: Context?) {

    private val storeFile: File? = appContext?.filesDir?.let { File(it, "nexus_personas.json") }
    private val ownedIdsFile: File? = appContext?.filesDir?.let { File(it, "nexus_owned_personas.json") }
    private val personas = CopyOnWriteArrayList<KnowledgePanelPerson>()
    private val ownedPersonaIds = ConcurrentHashMap.newKeySet<String>()
    private val liveKpCache = ConcurrentHashMap<String, Pair<Long, KnowledgePanelPerson>>()
    private val lookupExecutor = Executors.newFixedThreadPool(4)

    init {
        loadOwnedIds()
        loadOrSeed()
    }

    @Synchronized
    private fun loadOrSeed() {
        val loaded = mutableListOf<KnowledgePanelPerson>()
        val f = storeFile
        if (f != null && f.exists()) {
            runCatching {
                val arr = JSONArray(f.readText(Charsets.UTF_8))
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { loaded.add(fromJson(it)) }
                }
            }
        }
        if (loaded.isEmpty()) {
            personas.addAll(defaultNotablePersonas())
            persistLocked()
        } else {
            // Merge any missing seeded defaults and auto-heal legacy unresized/broken Wikimedia URLs on unclaimed entries
            val byId = loaded.associateBy { it.id.lowercase() }.toMutableMap()
            var dirty = false
            for (seed in defaultNotablePersonas()) {
                val key = seed.id.lowercase()
                val existing = byId[key]
                if (existing == null) {
                    byId[key] = seed
                    dirty = true
                } else if (!existing.claimed) {
                    val isNewerSeed = seed.updatedAt > existing.updatedAt
                    val migratePhoto = needsPhotoMigration(existing.photos)
                    val migrateRelated = existing.relatedPeople.isEmpty() ||
                        (existing.relatedPeople.any { it.photoUrl.isBlank() } && seed.relatedPeople.any { it.photoUrl.isNotBlank() })
                    if (isNewerSeed || migratePhoto || migrateRelated) {
                        val healedPhotos = when {
                            migratePhoto -> seed.photos
                            seed.id.startsWith("global-") && existing.photos.isEmpty() -> seed.photos
                            else -> existing.photos
                        }
                        val healedRelated = if (migrateRelated) {
                            seed.relatedPeople.ifEmpty { existing.relatedPeople }
                        } else {
                            existing.relatedPeople
                        }
                        byId[key] = if (isNewerSeed) {
                            seed.copy(
                                photos = healedPhotos.ifEmpty { seed.photos },
                                relatedPeople = healedRelated,
                                latestNews = existing.latestNews.ifEmpty { seed.latestNews }
                            )
                        } else {
                            existing.copy(photos = healedPhotos, relatedPeople = healedRelated)
                        }
                        dirty = true
                    }
                }
            }
            personas.clear()
            personas.addAll(byId.values)
            if (dirty) persistLocked()
        }
    }

    private fun needsPhotoMigration(photos: List<PersonaPhoto>): Boolean {
        if (photos.isEmpty()) return true
        return photos.any { ph ->
            val u = ph.url.trim()
            u.isBlank() ||
                (u.startsWith("https://upload.wikimedia.org/wikipedia/commons/", ignoreCase = true) && !u.contains("/thumb/")) ||
                u.contains("Rohit_Gurunath_Sharma_%28cropped%29", ignoreCase = false) ||
                u.contains("Shah_Rukh_Khan_grace_the_launch", ignoreCase = true)
        }
    }

    @Synchronized
    private fun loadOwnedIds() {
        val f = ownedIdsFile ?: return
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "").trim()
                if (id.isNotBlank()) ownedPersonaIds.add(id)
            }
        }
    }

    @Synchronized
    private fun persistOwnedIds() {
        val f = ownedIdsFile ?: return
        runCatching {
            val arr = JSONArray()
            ownedPersonaIds.forEach { arr.put(it) }
            f.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    fun isPublicCatalogProfile(person: KnowledgePanelPerson): Boolean {
        return person.id.startsWith("person-") ||
            person.id.startsWith("global-") ||
            person.id.startsWith("wd-") ||
            person.verificationSource.contains("Wikipedia", ignoreCase = true) ||
            person.verificationSource.contains("Wikidata", ignoreCase = true)
    }

    fun isAdminEditor(userEmail: String?): Boolean =
        userEmail?.trim().equals(PersonaSuggestionStore.ADMIN_SUGGESTIONS_EMAIL, ignoreCase = true)

    fun isOwnedByCaller(person: KnowledgePanelPerson, userId: String?, userEmail: String?): Boolean {
        if (isAdminEditor(userEmail)) return true
        val hasRecordedOwner = person.ownerUserId.isNotBlank() || person.ownerEmail.isNotBlank()
        if (!userId.isNullOrBlank() && person.ownerUserId.isNotBlank()) {
            return person.ownerUserId == userId
        }
        if (!userEmail.isNullOrBlank() && person.ownerEmail.isNotBlank()) {
            return person.ownerEmail.equals(userEmail, ignoreCase = true)
        }
        if (hasRecordedOwner) return false
        if (person.id in ownedPersonaIds) return true
        if (person.id.startsWith("local-")) return true
        return false
    }

    /**
     * Strictly restricts editing existing profiles to the sole authorized admin account
     * (swainom879@gmail.com). Everyone else must use "Suggest Edit".
     */
    fun canCurrentUserEdit(person: KnowledgePanelPerson, userId: String?, userEmail: String?): Boolean {
        return isAdminEditor(userEmail)
    }

    @Synchronized
    private fun persistLocked() {
        val f = storeFile ?: return
        runCatching {
            val arr = JSONArray()
            personas.forEach { arr.put(toJson(it)) }
            f.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    fun allPersonas(): List<KnowledgePanelPerson> = personas.toList()

    fun listLocal(
        query: String = "",
        ownerUserId: String = "",
        ownerEmail: String = "",
        ownerOnly: Boolean = false
    ): List<KnowledgePanelPerson> {
        val q = query.trim().lowercase()
        return personas
            .asSequence()
            .filter { p ->
                val matchesOwner = when {
                    ownerOnly -> isOwnedByCaller(p, ownerUserId, ownerEmail)
                    ownerUserId.isNotBlank() -> p.ownerUserId == ownerUserId || isOwnedByCaller(p, ownerUserId, ownerEmail)
                    else -> true
                }
                val matchesQuery = q.isBlank() ||
                    p.fullName.lowercase().contains(q) ||
                    p.subtitle.lowercase().contains(q) ||
                    p.knownFor.lowercase().contains(q) ||
                    p.category.lowercase().contains(q)
                matchesOwner && matchesQuery
            }
            .sortedWith(
                compareByDescending<KnowledgePanelPerson> { isOwnedByCaller(it, ownerUserId, ownerEmail) }
                    .thenByDescending { it.claimed }
                    .thenByDescending { it.updatedAt }
                    .thenByDescending { it.verified }
            )
            .toList()
    }

    @Synchronized
    fun mergeRemote(remote: List<KnowledgePanelPerson>) {
        if (remote.isEmpty()) return
        val merged = personas.associateBy { it.id }.toMutableMap()
        for (r in remote) {
            val existing = merged[r.id]
                ?: merged.values.firstOrNull { it.fullName.equals(r.fullName, ignoreCase = true) }
            if (existing == null) {
                merged[r.id] = r
            } else {
                val keepRemote = r.updatedAt > existing.updatedAt || (!existing.claimed && r.claimed)
                if (keepRemote) {
                    merged.remove(existing.id)
                    merged[r.id] = r
                }
            }
        }
        personas.clear()
        personas.addAll(merged.values)
        persistLocked()
    }

    @Synchronized
    fun saveLocal(
        person: KnowledgePanelPerson,
        consentAccepted: Boolean = true,
        callerUserId: String? = person.ownerUserId.takeIf { it.isNotBlank() },
        callerEmail: String? = person.ownerEmail.takeIf { it.isNotBlank() }
    ): KnowledgePanelPerson {
        val cleanName = person.fullName.trim()
        val slug = slugify(person.slug.ifBlank { cleanName })
        val existingById = person.id.takeIf { it.isNotBlank() }?.let { pid ->
            personas.firstOrNull { it.id == pid }
        }
        val existingByName = personas.firstOrNull {
            it.fullName.equals(cleanName, ignoreCase = true) || it.slug.equals(slug, ignoreCase = true)
        }
        val existing = existingById ?: existingByName

        if (existing != null && !isAdminEditor(callerEmail)) {
            throw SecurityException(
                "Only ${PersonaSuggestionStore.ADMIN_SUGGESTIONS_EMAIL} can edit profiles. Submit an edit suggestion instead."
            )
        }

        val finalId = existing?.id ?: person.id.takeIf { it.startsWith("local-") }
            ?: "local-$slug-${System.currentTimeMillis() % 10000}"
        val token = person.verificationToken.ifBlank {
            existing?.verificationToken?.ifBlank { "nx-verify-$slug" } ?: "nx-verify-$slug"
        }
        val computedAge = person.age ?: calculatePersonAge(person.dob, person.isDeceased, person.dod)
        val mergedPhotos = if (person.photos.isNotEmpty()) person.photos else (existing?.photos ?: emptyList())
        val mergedNews = if (person.latestNews.isNotEmpty()) person.latestNews else (existing?.latestNews ?: emptyList())
        val mergedDiscussions = if (person.discussions.isNotEmpty()) person.discussions else (existing?.discussions ?: emptyList())
        val mergedRelated = if (person.relatedPeople.isNotEmpty()) person.relatedPeople else (existing?.relatedPeople ?: emptyList())
        val resolvedVerified = person.verified || (existing?.verified == true)
        val resolvedVerifSource = when {
            person.verified && person.verificationSource.isNotBlank() -> person.verificationSource
            existing?.verified == true -> existing.verificationSource
            else -> person.verificationSource.ifBlank { existing?.verificationSource ?: "NEXUS Persona Portal" }
        }
        val saved = person.copy(
            id = finalId,
            slug = slug,
            fullName = cleanName,
            claimed = true,
            verified = resolvedVerified,
            verificationSource = resolvedVerifSource,
            verificationToken = token,
            ownerUserId = person.ownerUserId.ifBlank { existing?.ownerUserId.orEmpty().ifBlank { callerUserId.orEmpty() } },
            ownerEmail = person.ownerEmail.ifBlank { existing?.ownerEmail.orEmpty().ifBlank { callerEmail.orEmpty() } },
            photos = mergedPhotos,
            age = computedAge,
            sourceLabel = person.sourceLabel.ifBlank { existing?.sourceLabel ?: "NEXUS Persona" },
            sourceUrl = person.sourceUrl.ifBlank { existing?.sourceUrl ?: "https://personality.shivonex.com/" },
            latestNews = mergedNews,
            discussions = mergedDiscussions,
            relatedPeople = mergedRelated,
            moderationStatus = if (consentAccepted) "APPROVED" else "PENDING",
            updatedAt = System.currentTimeMillis()
        )
        personas.removeAll { it.id == finalId }
        personas.add(0, saved)
        ownedPersonaIds.add(finalId)
        persistOwnedIds()
        persistLocked()
        return saved
    }

    @Synchronized
    fun verifyOwnedBadge(
        personId: String,
        verificationMethod: String = "Verified NEXUS Owner Badge",
        callerUserId: String? = null,
        callerEmail: String? = null
    ): KnowledgePanelPerson {
        val existing = personas.firstOrNull { it.id == personId }
            ?: throw IllegalStateException("Profile not found. Save your profile first.")
        if (!isAdminEditor(callerEmail)) {
            throw SecurityException("Only ${PersonaSuggestionStore.ADMIN_SUGGESTIONS_EMAIL} can verify profile badges.")
        }
        val updated = existing.copy(
            verified = true,
            verificationSource = verificationMethod,
            updatedAt = System.currentTimeMillis()
        )
        personas.removeAll { it.id == personId }
        personas.add(0, updated)
        persistLocked()
        return updated
    }

    @Synchronized
    fun deleteLocal(
        personId: String,
        callerUserId: String? = null,
        callerEmail: String? = null
    ): Boolean {
        val target = personas.firstOrNull { it.id == personId } ?: return false
        if (!canCurrentUserEdit(target, callerUserId, callerEmail)) return false
        val removed = personas.removeAll { it.id == personId }
        if (removed) {
            ownedPersonaIds.remove(personId)
            persistOwnedIds()
            persistLocked()
        }
        return removed
    }

    fun getById(personId: String): KnowledgePanelPerson? =
        personas.firstOrNull { it.id == personId }

    fun exportJson(personId: String): String? =
        getById(personId)?.let { toJson(it).toString(2) }

    fun matchLocalPersona(rawQuery: String): KnowledgePanelPerson? {
        val norm = normalizePersonQuery(rawQuery)
        if (norm.isBlank()) return null

        // Resolve well-known stage names, single-word mononyms, real names, and common aliases
        val cleanKey = norm.lowercase().replace("[^a-z0-9 ]".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()
        val aliasTarget = PERSONA_ALIAS_MAP[cleanKey] ?: PERSONA_ALIAS_MAP[cleanKey.replace(" ", "")]
        if (!aliasTarget.isNullOrBlank()) {
            personas.firstOrNull {
                it.moderationStatus.uppercase() != "REJECTED" &&
                    it.fullName.equals(aliasTarget, ignoreCase = true)
            }?.let { return it }
        }

        val slugNorm = slugify(norm)
        val exact = personas
            .filter {
                val baseName = it.fullName.replace("\\s*\\([^)]*\\)".toRegex(), "").trim()
                val parenAlias = "\\(([^)]+)\\)".toRegex().find(it.fullName)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                it.moderationStatus.uppercase() != "REJECTED" && (
                    it.fullName.equals(norm, ignoreCase = true) ||
                        baseName.equals(norm, ignoreCase = true) ||
                        (parenAlias.isNotBlank() && parenAlias.equals(norm, ignoreCase = true)) ||
                        it.slug.equals(slugNorm, ignoreCase = true) ||
                        it.fullName.lowercase().replace(".", "").trim() == norm.replace(".", "").trim()
                    )
            }
            .sortedWith(
                compareByDescending<KnowledgePanelPerson> { it.claimed }
                    .thenByDescending { it.updatedAt }
                    .thenByDescending { it.verified }
            )
            .firstOrNull()
        if (exact != null) return exact

        // Substring / token match (supports user-created 1-word names, parenthetical aliases, and famous single-token surnames)
        val queryTokens = norm.lowercase().replace("[^a-z0-9 ]".toRegex(), " ").split(" ").filter { it.length >= 2 }
        val queryTokenSet = queryTokens.toSet()
        if (queryTokenSet.isNotEmpty()) {
            val tokenMatched = personas
                .filter { p ->
                    p.moderationStatus.uppercase() != "REJECTED" && run {
                        val nameTokens = p.fullName.lowercase().replace("[^a-z0-9 ]".toRegex(), " ").split(" ").filter { it.length >= 2 }
                        val baseTokens = p.fullName.replace("\\s*\\([^)]*\\)".toRegex(), "")
                            .lowercase().replace("[^a-z0-9 ]".toRegex(), " ").split(" ").filter { it.length >= 2 }
                        val isUserOwned = p.claimed || p.id.startsWith("local-") || p.ownerEmail.isNotBlank()
                        when {
                            nameTokens.size >= 2 && queryTokenSet.size >= 2 ->
                                nameTokens.all { it in queryTokenSet } ||
                                    (baseTokens.size >= 2 && baseTokens.all { it in queryTokenSet })
                            nameTokens.size == 1 && isUserOwned -> nameTokens.first() in queryTokenSet
                            isUserOwned && queryTokenSet.size == 1 && queryTokenSet.first().length >= 3 ->
                                nameTokens.any { it == queryTokenSet.first() || it.startsWith(queryTokenSet.first()) }
                            else -> false
                        }
                    }
                }
                .sortedWith(
                    compareByDescending<KnowledgePanelPerson> { it.claimed || it.id.startsWith("local-") }
                        .thenByDescending { it.updatedAt }
                        .thenByDescending { it.verified }
                )
                .firstOrNull()
            if (tokenMatched != null) return tokenMatched
        }

        // Fuzzy & phonetic celebrity typo tolerance (e.g. "amir khan" -> "Aamir Khan", "tiger soff" -> "Tiger Shroff")
        val cleanLower = norm.lowercase().replace("[^a-z0-9 ]".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()
        if (cleanLower.length >= 4) {
            val queryPhonetic = phoneticKey(cleanLower)
            val fuzzyMatched = personas
                .asSequence()
                .filter { it.moderationStatus.uppercase() != "REJECTED" }
                .mapNotNull { p ->
                    val candLower = p.fullName.lowercase().replace("[^a-z0-9 ]".toRegex(), " ").replace("\\s+".toRegex(), " ").trim()
                    if (candLower.isBlank()) return@mapNotNull null
                    val candPhonetic = phoneticKey(candLower)
                    if (queryPhonetic.length >= 5 && queryPhonetic == candPhonetic) {
                        return@mapNotNull p to 0
                    }
                    val qWords = cleanLower.split(" ").filter { it.isNotBlank() }
                    val cWords = candLower.split(" ").filter { it.isNotBlank() }
                    if (qWords.size == cWords.size && qWords.isNotEmpty()) {
                        val allWordsClose = qWords.indices.all { i ->
                            val qw = qWords[i]
                            val cw = cWords[i]
                            if (qw == cw) true
                            else if (qw.firstOrNull() != cw.firstOrNull()) false
                            else {
                                val dist = levenshtein(qw, cw)
                                val phDist = levenshtein(phoneticKey(qw), phoneticKey(cw))
                                val maxWordDist = if (cw.length >= 6) 2 else 1
                                dist <= maxWordDist || phDist <= 1
                            }
                        }
                        if (allWordsClose) {
                            return@mapNotNull p to levenshtein(cleanLower, candLower)
                        }
                    }
                    // Also handle single-word joined queries like "shahrukhkhan" or "akshaykumar"
                    val joinedQ = cleanLower.replace(" ", "")
                    val joinedC = candLower.replace(" ", "")
                    if (joinedQ.length >= 6 && joinedC.length >= 6) {
                        val maxTotal = if (joinedC.length >= 10) 2 else 1
                        val d = levenshtein(joinedQ, joinedC)
                        if (d <= maxTotal && joinedQ.firstOrNull() == joinedC.firstOrNull()) {
                            return@mapNotNull p to d
                        }
                    }
                    null
                }
                .sortedWith(
                    compareBy<Pair<KnowledgePanelPerson, Int>> { it.second }
                        .thenByDescending { it.first.claimed }
                        .thenByDescending { it.first.verified }
                )
                .firstOrNull()
                ?.first
            if (fuzzyMatched != null) return fuzzyMatched
        }
        return null
    }

    private fun phoneticKey(raw: String): String {
        return raw.lowercase()
            .replace("[^a-z0-9]".toRegex(), "")
            .replace("ph", "f")
            .replace("sh", "s")
            .replace("kh", "k")
            .replace("bh", "b")
            .replace("gh", "g")
            .replace("th", "t")
            .replace("dh", "d")
            .replace("ch", "c")
            .replace("aa", "a")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("y", "i")
            .replace("w", "v")
            .replace("(.)\\1+".toRegex(), "$1")
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    fun enrichAndResolveKnowledgePanel(rawQuery: String, httpClient: OkHttpClient): KnowledgePanelPerson? {
        val local = matchLocalPersona(rawQuery)
        if (local != null) {
            val isPersonSeed = local.id.startsWith("person-")
            val onlyFallbackPhotos = local.photos.isEmpty() ||
                local.photos.all { it.url.contains("tse2.mm.bing.net", ignoreCase = true) }
            val needsLivePhotos = !local.claimed && (
                needsPhotoMigration(local.photos) ||
                    (!isPersonSeed && onlyFallbackPhotos)
                )

            val wpSlug = extractWpSlugFromPerson(local)
            val thumbFuture = if (needsLivePhotos) {
                CompletableFuture.supplyAsync({
                    fetchWikipediaSummaryThumb(wpSlug, httpClient)
                        ?: if (!wpSlug.equals(local.fullName, ignoreCase = true)) {
                            fetchWikipediaSummaryThumb(local.fullName, httpClient)
                        } else null
                }, lookupExecutor)
            } else null

            val bingFuture = if (needsLivePhotos && !isPersonSeed) {
                CompletableFuture.supplyAsync({
                    fetchBingPortraitPhotos(local.fullName, local.category, httpClient)
                }, lookupExecutor)
            } else null

            val newsFuture = if (local.latestNews.isEmpty()) {
                CompletableFuture.supplyAsync({ fetchPersonNews(local.fullName, httpClient) }, lookupExecutor)
            } else null

            val wpThumb = runCatching { thumbFuture?.get(1400L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
            val bingThumbs = runCatching { bingFuture?.get(1400L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull().orEmpty()

            val healedPhotos = if (needsLivePhotos) {
                if (isPersonSeed) {
                    wpThumb?.let { listOf(PersonaPhoto(url = it, credit = "Wikipedia", license = "Wikimedia Commons")) }
                        ?: local.photos
                } else {
                    val combined = mutableListOf<PersonaPhoto>()
                    val seenUrls = mutableSetOf<String>()
                    fun addUnique(ph: PersonaPhoto) {
                        val u = ph.url.trim()
                        if (u.isNotBlank() && seenUrls.add(u)) {
                            combined.add(ph)
                        }
                    }
                    wpThumb?.let {
                        addUnique(PersonaPhoto(url = it, credit = "Wikipedia", license = "Wikimedia Commons"))
                    }
                    bingThumbs.take(2).forEach { addUnique(it) }
                    local.photos.forEach { addUnique(it) }
                    if (combined.isEmpty()) {
                        addUnique(OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(local.fullName, local.category))
                    }
                    combined.take(4)
                }
            } else {
                local.photos
            }

            val enrichedRelated = local.relatedPeople.map { rel ->
                if (rel.photoUrl.isNotBlank()) rel
                else {
                    val matchedPhoto = matchLocalPersona(rel.name)?.photos?.firstOrNull()?.url.orEmpty()
                    if (matchedPhoto.isNotBlank()) rel.copy(photoUrl = matchedPhoto)
                    else rel.copy(photoUrl = OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(rel.name, "").url)
                }
            }
            val liveNews = runCatching { newsFuture?.get(900L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull() ?: local.latestNews
            val result = local.copy(
                photos = healedPhotos,
                relatedPeople = enrichedRelated,
                latestNews = liveNews
            )
            // Persist resolved portraits for global seeded profiles so subsequent views are instant
            if (needsLivePhotos && healedPhotos.isNotEmpty() && local.id.startsWith("global-")) {
                personas.indexOfFirst { it.id == local.id }.takeIf { it >= 0 }?.let { idx ->
                    personas[idx] = result
                }
            }
            return result
        }

        // Dynamic live Wikidata + Wikipedia person resolution across millions/billions of global profiles
        val clean = normalizePersonQuery(rawQuery)
        val cacheKey = clean.lowercase()
        liveKpCache[cacheKey]?.let { (ts, cachedKp) ->
            if (System.currentTimeMillis() - ts < 10 * 60_000L) return cachedKp
        }

        val words = clean.split(" ").filter { it.isNotBlank() }
        if (words.size !in 1..5) return null
        val low = clean.lowercase()
        if (OfflineBrandAndProductHelper.findCuratedBrandEntry(clean) != null ||
            OfflineBrandAndProductHelper.isShoppingQuery(clean) ||
            low.contains("how to") || low.contains("tutorial") || low.contains("download") ||
            low.contains("weather") || low.contains("login") || low.contains("meaning") ||
            low.contains("calculator") || low.contains("recipe") || low.contains("definition")
        ) return null

        return lookupLiveNotablePersona(clean, httpClient)?.let { resolved ->
            val withFallbackPhoto = if (resolved.photos.isEmpty()) {
                resolved.copy(photos = listOf(OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(resolved.fullName, resolved.category)))
            } else {
                resolved
            }
            liveKpCache[cacheKey] = System.currentTimeMillis() to withFallbackPhoto
            autoSaveDiscoveredCelebrity(withFallbackPhoto)
            withFallbackPhoto
        }
    }

    private fun extractWpSlugFromPerson(person: KnowledgePanelPerson): String {
        val wpCandidate = listOf(person.sourceUrl, person.website)
            .firstOrNull { it.contains("wikipedia.org/wiki/", ignoreCase = true) }
        if (!wpCandidate.isNullOrBlank()) {
            val slugPart = wpCandidate.substringAfter("/wiki/").substringBefore("#").substringBefore("?").trim()
            if (slugPart.isNotBlank()) return runCatching { java.net.URLDecoder.decode(slugPart, "UTF-8") }.getOrDefault(slugPart)
        }
        return person.fullName.replace("\\s*\\([^)]*\\)".toRegex(), "").trim()
    }

    private fun fetchBingPortraitPhotos(name: String, category: String, httpClient: OkHttpClient): List<PersonaPhoto> {
        val cleanName = name.replace("\\s*\\([^)]*\\)".toRegex(), "").trim()
        val queryHint = when {
            category.equals("Creator", ignoreCase = true) -> "$cleanName youtuber portrait"
            category.equals("Athlete", ignoreCase = true) -> "$cleanName athlete portrait"
            else -> "$cleanName portrait"
        }
        val out = mutableListOf<PersonaPhoto>()
        runCatching {
            val enc = URLEncoder.encode(queryHint, "UTF-8")
            val req = Request.Builder()
                .url("https://www.bing.com/images/search?q=$enc&adlt=strict&first=1")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use
                val html = res.body?.string().orEmpty()
                val murlRegex1 = """murl&quot;:&quot;(https?://[^&"]+)&quot;""".toRegex()
                val murlRegex2 = """"murl":"(https?://[^"]+)"""".toRegex()
                val matches = (murlRegex1.findAll(html) + murlRegex2.findAll(html))
                    .map { it.groupValues[1].replace("\\/", "/") }
                    .filter { u ->
                        val lowU = u.lowercase()
                        !lowU.endsWith(".svg") &&
                            !lowU.contains("favicon") &&
                            !lowU.contains("logo") &&
                            !lowU.contains("pornhub") &&
                            !lowU.contains("xvideos") &&
                            !lowU.contains("xnxx") &&
                            u.startsWith("https://")
                    }
                    .distinct()
                    .take(2)
                matches.forEach { u ->
                    val dom = runCatching { java.net.URI(u).host?.removePrefix("www.") ?: "Web" }.getOrDefault("Web")
                    out.add(PersonaPhoto(url = u, credit = dom, license = "Web Portrait"))
                }
            }
        }
        return out
    }

    @Synchronized
    private fun autoSaveDiscoveredCelebrity(person: KnowledgePanelPerson) {
        if (person.fullName.isBlank()) return
        val slug = slugify(person.slug.ifBlank { person.fullName })
        val alreadyExists = personas.any {
            it.id.equals(person.id, ignoreCase = true) ||
                it.slug.equals(slug, ignoreCase = true) ||
                it.fullName.equals(person.fullName, ignoreCase = true)
        }
        if (!alreadyExists) {
            val catalogEntry = person.copy(
                id = "global-$slug",
                slug = slug,
                claimed = false,
                verified = true,
                moderationStatus = "APPROVED",
                updatedAt = System.currentTimeMillis()
            )
            personas.add(catalogEntry)
            persistLocked()
        }
    }

    private fun fetchWikipediaSummaryThumb(nameOrSlug: String, httpClient: OkHttpClient): String? {
        return runCatching {
            val encTitle = URLEncoder.encode(nameOrSlug.trim().replace(' ', '_'), "UTF-8")
            val sumUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$encTitle"
            httpClient.newCall(
                Request.Builder()
                    .url(sumUrl)
                    .header("User-Agent", WIKIMEDIA_USER_AGENT)
                    .build()
            ).execute().use { r ->
                if (!r.isSuccessful) return null
                val o = JSONObject(r.body?.string().orEmpty())
                val thumb = o.optJSONObject("thumbnail")?.optString("source", "").orEmpty()
                val orig = o.optJSONObject("originalimage")?.optString("source", "").orEmpty()
                thumb.ifBlank { orig }.takeIf { it.startsWith("http") && !it.endsWith(".svg", ignoreCase = true) }
            }
        }.getOrNull()
    }

    private fun lookupLiveNotablePersona(name: String, httpClient: OkHttpClient): KnowledgePanelPerson? {
        return runCatching {
            val enc = URLEncoder.encode(name, "UTF-8")

            // Run Wikidata Search (top 6 hits) + Wikipedia Page Summary + News RSS in parallel!
            val wdFuture = CompletableFuture.supplyAsync({
                runCatching {
                    val wdSearchUrl = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$enc&language=en&limit=6&format=json"
                    val req = Request.Builder().url(wdSearchUrl).header("User-Agent", WIKIMEDIA_USER_AGENT).build()
                    httpClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) res.body?.string().orEmpty() else ""
                    }
                }.getOrDefault("")
            }, lookupExecutor)

            val wpDirectFuture = CompletableFuture.supplyAsync({
                runCatching {
                    val encSlug = URLEncoder.encode(name.trim().replace(' ', '_'), "UTF-8")
                    val sumUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$encSlug"
                    httpClient.newCall(Request.Builder().url(sumUrl).header("User-Agent", WIKIMEDIA_USER_AGENT).build()).execute().use { r ->
                        if (r.isSuccessful) r.body?.string().orEmpty() else ""
                    }
                }.getOrDefault("")
            }, lookupExecutor)

            val newsFuture = CompletableFuture.supplyAsync({
                fetchPersonNews(name, httpClient)
            }, lookupExecutor)

            val wpSearchFuture = CompletableFuture.supplyAsync({
                runCatching {
                    val wpSearchUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$enc&srlimit=3&format=json"
                    httpClient.newCall(Request.Builder().url(wpSearchUrl).header("User-Agent", WIKIMEDIA_USER_AGENT).build()).execute().use { r ->
                        if (!r.isSuccessful) return@use ""
                        val arr = JSONObject(r.body?.string().orEmpty()).optJSONObject("query")?.optJSONArray("search")
                        arr?.optJSONObject(0)?.optString("title", "").orEmpty()
                    }
                }.getOrDefault("")
            }, lookupExecutor)

            val wdBody = runCatching { wdFuture.get(1600L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault("")
            val hits = if (wdBody.isNotBlank()) JSONObject(wdBody).optJSONArray("search") else null
            val candidateQids = buildList {
                if (hits != null) {
                    for (i in 0 until hits.length()) {
                        hits.optJSONObject(i)?.optString("id", "")?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }

            var matchedQid = ""
            var matchedLabel = name
            var matchedDesc = ""
            var matchedEntity: JSONObject? = null

            if (candidateQids.isNotEmpty()) {
                val batchIds = candidateQids.joinToString("|")
                val entityUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${URLEncoder.encode(batchIds, "UTF-8")}&props=claims|sitelinks|descriptions|labels&languages=en&format=json"
                val eBody = httpClient.newCall(
                    Request.Builder().url(entityUrl).header("User-Agent", WIKIMEDIA_USER_AGENT).build()
                ).execute().use { res ->
                    if (!res.isSuccessful) "" else res.body?.string().orEmpty()
                }
                val entitiesObj = if (eBody.isNotBlank()) JSONObject(eBody).optJSONObject("entities") else null
                if (entitiesObj != null) {
                    for (qid in candidateQids) {
                        val entity = entitiesObj.optJSONObject(qid) ?: continue
                        val claims = entity.optJSONObject("claims") ?: continue
                        val p31Arr = claims.optJSONArray("P31") ?: continue
                        var isHuman = false
                        for (i in 0 until p31Arr.length()) {
                            val id = p31Arr.optJSONObject(i)
                                ?.optJSONObject("mainsnak")
                                ?.optJSONObject("datavalue")
                                ?.optJSONObject("value")
                                ?.optString("id", "")
                            if (id == "Q5") {
                                isHuman = true
                                break
                            }
                        }
                        if (isHuman) {
                            matchedQid = qid
                            matchedEntity = entity
                            matchedLabel = entity.optJSONObject("labels")?.optJSONObject("en")?.optString("value", name) ?: name
                            matchedDesc = entity.optJSONObject("descriptions")?.optJSONObject("en")?.optString("value", "") ?: ""
                            break
                        }
                    }
                }
            }

            val wpDirectBody = runCatching { wpDirectFuture.get(1200L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault("")
            var wpDirectJson = if (wpDirectBody.isNotBlank()) runCatching { JSONObject(wpDirectBody) }.getOrNull() else null
            val wpSuggestedTitle = runCatching { wpSearchFuture.get(1200L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault("")
            if (wpDirectJson == null && wpSuggestedTitle.isNotBlank()) {
                val sumJson = runCatching {
                    val encSlug = URLEncoder.encode(wpSuggestedTitle.trim().replace(' ', '_'), "UTF-8")
                    val sumUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$encSlug"
                    httpClient.newCall(Request.Builder().url(sumUrl).header("User-Agent", WIKIMEDIA_USER_AGENT).build()).execute().use { r ->
                        if (r.isSuccessful) JSONObject(r.body?.string().orEmpty()) else null
                    }
                }.getOrNull()
                if (sumJson != null) {
                    wpDirectJson = sumJson
                }
            }

            // If Wikidata batch missed human Q5 (e.g. typo in search), check Wikipedia direct or spell-corrected summary
            if (matchedEntity == null) {
                val wpType = wpDirectJson?.optString("type", "").orEmpty()
                val wpExtract = wpDirectJson?.optString("extract", "").orEmpty()
                val wpDesc = wpDirectJson?.optString("description", "").orEmpty()
                val bioSignal = "(born\\s+\\d{4}|is an?\\s+(?:indian|american|british|odia|hindi|telugu|tamil|kannada|malayalam|bengali|marathi|punjabi|lebanese|canadian)|actor|actress|singer|cricketer|footballer|politician|entrepreneur|author|youtuber|influencer|model|athlete|scientist|musician|director|producer|rapper|comedian|journalist|chief minister|member of parliament)".toRegex(RegexOption.IGNORE_CASE)
                if (wpType == "standard" && (bioSignal.containsMatchIn(wpDesc) || bioSignal.containsMatchIn(wpExtract))) {
                    val title = wpDirectJson?.optString("title", name) ?: name
                    val thumb = wpDirectJson?.optJSONObject("thumbnail")?.optString("source", "")
                        ?.ifBlank { wpDirectJson.optJSONObject("originalimage")?.optString("source", "").orEmpty() }.orEmpty()
                    val wpUrl = wpDirectJson?.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page", "")
                        ?: "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                    val photos = if (thumb.startsWith("http") && !thumb.endsWith(".svg", ignoreCase = true)) {
                        listOf(PersonaPhoto(url = thumb, credit = "Wikipedia", license = "Wikimedia Commons"))
                    } else emptyList()
                    val slug = slugify(title)
                    return@runCatching KnowledgePanelPerson(
                        id = "global-$slug",
                        slug = slug,
                        fullName = title,
                        subtitle = wpDesc.replaceFirstChar { it.uppercase() }.ifBlank { "Public Figure" },
                        category = inferPersonCategory("$wpDesc $wpExtract"),
                        verified = true,
                        claimed = false,
                        verificationSource = "Wikipedia & Global Knowledge Graph",
                        photos = photos,
                        knownFor = wpDesc.ifBlank { title },
                        bio = wpExtract,
                        website = wpUrl,
                        sourceLabel = "Wikipedia",
                        sourceUrl = wpUrl,
                        latestNews = runCatching { newsFuture.get(1200L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault(emptyList())
                    )
                }
                // Fallback: resolve live YouTube creators (>= 200K subs) and Instagram creators (>= 100K followers)
                val liveNews = runCatching { newsFuture.get(1000L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault(emptyList())
                val ytFuture = CompletableFuture.supplyAsync({
                    LiveCreatorLookup.lookupYouTubeCreator(name, httpClient, liveNews)
                }, lookupExecutor)
                val igFuture = CompletableFuture.supplyAsync({
                    LiveCreatorLookup.lookupInstagramCreator(name, httpClient, liveNews)
                }, lookupExecutor)
                val ytPerson = runCatching { ytFuture.get(1900L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
                if (ytPerson != null) return@runCatching ytPerson
                val igPerson = runCatching { igFuture.get(1500L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
                if (igPerson != null) return@runCatching igPerson
                return@runCatching null
            }

            val claims = matchedEntity.optJSONObject("claims") ?: JSONObject()
            val dob = extractWikidataTime(claims, "P569")
            val dod = extractWikidataTime(claims, "P570")
            val isDeceased = dod.isNotBlank()
            val imgFile = extractWikidataStringClaim(claims, "P18")
            val website = extractWikidataStringClaim(claims, "P856")
            val igUser = extractWikidataStringClaim(claims, "P2003")
            val xUser = extractWikidataStringClaim(claims, "P2002")
            val ytChannel = extractWikidataStringClaim(claims, "P2397")
            val socialLinks = buildMap {
                if (igUser.isNotBlank()) put("instagram", "https://www.instagram.com/$igUser/")
                if (xUser.isNotBlank()) put("x", "https://x.com/$xUser")
                if (ytChannel.isNotBlank()) put("youtube", "https://www.youtube.com/channel/$ytChannel")
            }

            val wpTitle = matchedEntity.optJSONObject("sitelinks")?.optJSONObject("enwiki")?.optString("title", matchedLabel) ?: matchedLabel
            var bio = matchedDesc
            var wpThumb = ""
            var wpPageUrl = "https://en.wikipedia.org/wiki/${URLEncoder.encode(wpTitle.replace(' ', '_'), "UTF-8")}"

            val wpSumJson = if (wpDirectJson != null && wpDirectJson.optString("title", "").equals(wpTitle, ignoreCase = true)) {
                wpDirectJson
            } else {
                runCatching {
                    val sumUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/${URLEncoder.encode(wpTitle.replace(' ', '_'), "UTF-8")}"
                    httpClient.newCall(Request.Builder().url(sumUrl).header("User-Agent", WIKIMEDIA_USER_AGENT).build()).execute().use { r ->
                        if (r.isSuccessful) JSONObject(r.body?.string().orEmpty()) else null
                    }
                }.getOrNull()
            }

            if (wpSumJson != null) {
                bio = wpSumJson.optString("extract", bio).takeIf { it.isNotBlank() } ?: bio
                wpThumb = wpSumJson.optJSONObject("thumbnail")?.optString("source", "")
                    ?.ifBlank { wpSumJson.optJSONObject("originalimage")?.optString("source", "").orEmpty() }
                    .orEmpty()
                wpPageUrl = wpSumJson.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page", wpPageUrl) ?: wpPageUrl
            }

            val photos = buildList {
                if (wpThumb.startsWith("http") && !wpThumb.endsWith(".svg", ignoreCase = true)) {
                    add(PersonaPhoto(url = wpThumb, credit = "Wikipedia", license = "Wikimedia Commons"))
                } else if (imgFile.isNotBlank()) {
                    val fileUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/${URLEncoder.encode(imgFile.replace(' ', '_'), "UTF-8")}?width=720"
                    add(PersonaPhoto(url = fileUrl, credit = "Wikimedia Commons", license = "CC"))
                }
            }

            KnowledgePanelPerson(
                id = "wd-$matchedQid",
                slug = slugify(matchedLabel),
                fullName = matchedLabel,
                subtitle = matchedDesc.replaceFirstChar { it.uppercase() }.ifBlank { "Public Figure" },
                category = inferPersonCategory("$matchedDesc $bio"),
                verified = true,
                claimed = false,
                verificationSource = "Wikidata & Wikipedia",
                photos = photos,
                dob = dob,
                isDeceased = isDeceased,
                dod = dod,
                age = calculatePersonAge(dob, isDeceased, dod),
                knownFor = matchedDesc,
                bio = bio,
                website = website,
                sourceLabel = "Wikipedia",
                sourceUrl = wpPageUrl,
                socialLinks = socialLinks,
                latestNews = runCatching { newsFuture.get(1000L, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault(emptyList())
            )
        }.getOrNull()
    }

    private fun extractWikidataStringClaim(claims: JSONObject, prop: String): String {
        val raw = claims.optJSONArray(prop)
            ?.optJSONObject(0)
            ?.optJSONObject("mainsnak")
            ?.optJSONObject("datavalue")
            ?.opt("value")
        return (raw as? String)?.trim().orEmpty()
    }

    private fun inferPersonCategory(text: String): String {
        val low = text.lowercase()
        return when {
            "cricketer" in low || "footballer" in low || "athlete" in low || "olympic" in low -> "Athlete"
            "actor" in low || "actress" in low || "film" in low || "bollywood" in low -> "Actor"
            "singer" in low || "musician" in low || "rapper" in low -> "Artist"
            "youtuber" in low || "influencer" in low || "media personality" in low || "creator" in low -> "Creator"
            "ceo" in low || "founder" in low || "entrepreneur" in low || "business" in low -> "Founder"
            "president" in low || "prime minister" in low || "politician" in low -> "Politician"
            else -> "Public Figure"
        }
    }

    private fun extractWikidataTime(claims: JSONObject, prop: String): String {
        val raw = claims.optJSONArray(prop)
            ?.optJSONObject(0)
            ?.optJSONObject("mainsnak")
            ?.optJSONObject("datavalue")
            ?.optJSONObject("value")
            ?.optString("time", "") ?: return ""
        return "^[+-]?(\\d{4}-\\d{2}-\\d{2})".toRegex().find(raw)?.groupValues?.get(1) ?: ""
    }

    private fun fetchPersonNews(name: String, httpClient: OkHttpClient): List<PersonaNewsItem> {
        return runCatching {
            val enc = URLEncoder.encode(name, "UTF-8")
            val rssUrl = "https://news.google.com/rss/search?q=$enc&hl=en-US&gl=US&ceid=US:en"
            val req = Request.Builder().url(rssUrl).header("User-Agent", "NEXUS-Android/4.0").build()
            val xml = httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) "" else res.body?.string().orEmpty()
            }
            if (xml.isBlank()) return emptyList()
            val items = mutableListOf<PersonaNewsItem>()
            for (m in "<item>[\\s\\S]*?</item>".toRegex().findAll(xml).take(3)) {
                val x = m.value
                val title = "<title>(.*?)</title>".toRegex().find(x)?.groupValues?.get(1)
                    ?.replace("<!\\[CDATA\\[(.*?)\\]\\]>".toRegex(), "$1")
                    ?.replace("\\s+-\\s+[^-]+$".toRegex(), "")
                    ?.trim().orEmpty()
                val link = "<link>(.*?)</link>".toRegex().find(x)?.groupValues?.get(1)?.trim().orEmpty()
                val source = "<source[^>]*>(.*?)</source>".toRegex().find(x)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "News" }
                val pubDate = "<pubDate>(.*?)</pubDate>".toRegex().find(x)?.groupValues?.get(1)?.trim().orEmpty().take(16)
                if (title.isNotBlank() && link.isNotBlank()) {
                    items.add(PersonaNewsItem(title = title, url = link, source = source, publishedAt = pubDate))
                }
            }
            items
        }.getOrDefault(emptyList())
    }

    private fun normalizePersonQuery(raw: String): String {
        return raw.trim()
            .replace("^(who is|about|biography of|profile of)\\s+".toRegex(RegexOption.IGNORE_CASE), "")
            .replace("\\s+(biography|bio|wiki|wikipedia|age|height|wife|profile|net worth|news)$".toRegex(RegexOption.IGNORE_CASE), "")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    private fun slugify(text: String): String {
        return text.trim().lowercase()
            .replace("[^a-z0-9]+".toRegex(), "-")
            .trim('-')
            .ifBlank { "person-${System.currentTimeMillis()}" }
    }

    private fun toJson(p: KnowledgePanelPerson): JSONObject {
        return JSONObject().apply {
            put("id", p.id)
            put("slug", p.slug)
            put("fullName", p.fullName)
            put("subtitle", p.subtitle)
            put("category", p.category)
            put("verified", p.verified)
            put("claimed", p.claimed)
            put("verificationSource", p.verificationSource)
            put("verificationToken", p.verificationToken)
            put("ownerUserId", p.ownerUserId)
            put("ownerEmail", p.ownerEmail)
            put("dob", p.dob)
            put("isDeceased", p.isDeceased)
            put("dod", p.dod)
            p.age?.let { put("age", it) }
            put("city", p.city)
            put("nationality", p.nationality)
            put("spouseOrFamily", p.spouseOrFamily)
            put("height", p.height)
            put("knownFor", p.knownFor)
            put("bio", p.bio)
            put("website", p.website)
            put("sourceLabel", p.sourceLabel)
            put("sourceUrl", p.sourceUrl)
            put("moderationStatus", p.moderationStatus)
            put("updatedAt", p.updatedAt)
            put("photos", JSONArray().apply {
                p.photos.forEach { ph ->
                    put(JSONObject().apply {
                        put("url", ph.url)
                        put("credit", ph.credit)
                        put("license", ph.license)
                    })
                }
            })
            put("socialLinks", JSONObject().apply {
                p.socialLinks.forEach { (k, v) -> put(k, v) }
            })
            put("latestNews", JSONArray().apply {
                p.latestNews.forEach { n ->
                    put(JSONObject().apply {
                        put("title", n.title)
                        put("url", n.url)
                        put("source", n.source)
                        put("publishedAt", n.publishedAt)
                    })
                }
            })
            put("discussions", JSONArray().apply {
                p.discussions.forEach { d ->
                    put(JSONObject().apply {
                        put("title", d.title)
                        put("url", d.url)
                        put("domain", d.domain)
                        put("snippet", d.snippet)
                    })
                }
            })
            put("relatedPeople", JSONArray().apply {
                p.relatedPeople.forEach { r ->
                    put(JSONObject().apply {
                        put("name", r.name)
                        put("subtitle", r.subtitle)
                        put("query", r.query)
                        put("photoUrl", r.photoUrl)
                    })
                }
            })
        }
    }

    private fun fromJson(o: JSONObject): KnowledgePanelPerson {
        val photosArr = o.optJSONArray("photos") ?: JSONArray()
        val photos = (0 until photosArr.length()).mapNotNull { i ->
            val ph = photosArr.optJSONObject(i) ?: return@mapNotNull null
            val u = ph.optString("url", "").trim()
            if (u.isBlank()) null else PersonaPhoto(u, ph.optString("credit", ""), ph.optString("license", ""))
        }
        val socialsObj = o.optJSONObject("socialLinks") ?: JSONObject()
        val socials = mutableMapOf<String, String>()
        socialsObj.keys().forEach { k ->
            val v = socialsObj.optString(k, "").trim()
            if (v.isNotBlank()) socials[k] = v
        }
        val newsArr = o.optJSONArray("latestNews") ?: JSONArray()
        val news = (0 until newsArr.length()).mapNotNull { i ->
            val n = newsArr.optJSONObject(i) ?: return@mapNotNull null
            PersonaNewsItem(n.optString("title"), n.optString("url"), n.optString("source"), n.optString("publishedAt"))
        }
        val discArr = o.optJSONArray("discussions") ?: JSONArray()
        val discussions = (0 until discArr.length()).mapNotNull { i ->
            val d = discArr.optJSONObject(i) ?: return@mapNotNull null
            PersonaDiscussionItem(d.optString("title"), d.optString("url"), d.optString("domain"), d.optString("snippet"))
        }
        val relArr = o.optJSONArray("relatedPeople") ?: JSONArray()
        val related = (0 until relArr.length()).mapNotNull { i ->
            val r = relArr.optJSONObject(i) ?: return@mapNotNull null
            RelatedPersonItem(r.optString("name"), r.optString("subtitle"), r.optString("query"), r.optString("photoUrl"))
        }
        val rawAge = if (o.has("age") && !o.isNull("age")) o.optInt("age", -1).takeIf { it >= 0 } else null
        return KnowledgePanelPerson(
            id = o.optString("id"),
            slug = o.optString("slug"),
            fullName = o.optString("fullName"),
            subtitle = o.optString("subtitle"),
            category = o.optString("category", "Public Figure"),
            verified = o.optBoolean("verified", false),
            claimed = o.optBoolean("claimed", false),
            verificationSource = o.optString("verificationSource", ""),
            verificationToken = o.optString("verificationToken", ""),
            ownerUserId = o.optString("ownerUserId", ""),
            ownerEmail = o.optString("ownerEmail", ""),
            photos = photos,
            dob = o.optString("dob"),
            isDeceased = o.optBoolean("isDeceased", false),
            dod = o.optString("dod"),
            age = rawAge,
            city = o.optString("city"),
            nationality = o.optString("nationality"),
            spouseOrFamily = o.optString("spouseOrFamily"),
            height = o.optString("height"),
            knownFor = o.optString("knownFor"),
            bio = o.optString("bio"),
            website = o.optString("website"),
            sourceLabel = o.optString("sourceLabel"),
            sourceUrl = o.optString("sourceUrl"),
            socialLinks = socials,
            latestNews = news,
            discussions = discussions,
            relatedPeople = related,
            moderationStatus = o.optString("moderationStatus", "APPROVED"),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    private fun defaultNotablePersonas(): List<KnowledgePanelPerson> = listOf(
        KnowledgePanelPerson(
            id = "person-virat-kohli",
            slug = "virat-kohli",
            fullName = "Virat Kohli",
            subtitle = "Indian Cricketer • Former Captain",
            category = "Athlete",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia & ICC Records",
            verificationToken = "nx-verify-virat-kohli",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_VIRAT_KOHLI,
                    credit = "Wikimedia Commons",
                    license = "CC BY 4.0"
                )
            ),
            dob = "1988-11-05",
            age = calculatePersonAge("1988-11-05", false),
            city = "Delhi / Mumbai, India",
            nationality = "Indian",
            spouseOrFamily = "Anushka Sharma (m. 2017)",
            height = "1.75 m",
            knownFor = "Record ODI centuries, Chase Master, ICC Cricketer of the Decade",
            bio = "Virat Kohli is an Indian international cricketer and former captain of the India national cricket team. Widely regarded as one of the greatest batsmen of the modern era, he holds the record for the most ODI centuries in international cricket.",
            website = "https://en.wikipedia.org/wiki/Virat_Kohli",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Virat_Kohli",
            socialLinks = mapOf(
                "instagram" to "https://www.instagram.com/virat.kohli/",
                "x" to "https://x.com/imVkohli"
            ),
            relatedPeople = listOf(
                RelatedPersonItem("MS Dhoni", "Indian Cricketer", "MS Dhoni", THUMB_MS_DHONI),
                RelatedPersonItem("Rohit Sharma", "Indian Captain", "Rohit Sharma", THUMB_ROHIT_SHARMA),
                RelatedPersonItem("Sachin Tendulkar", "Cricket Legend", "Sachin Tendulkar", THUMB_SACHIN_TENDULKAR)
            ),
            updatedAt = 1_700_000_001_000L
        ),
        KnowledgePanelPerson(
            id = "person-ms-dhoni",
            slug = "ms-dhoni",
            fullName = "MS Dhoni",
            subtitle = "Indian Cricketer • Former Captain",
            category = "Athlete",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia & ICC Records",
            verificationToken = "nx-verify-ms-dhoni",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_MS_DHONI,
                    credit = "Wikimedia Commons",
                    license = "CC BY 4.0"
                )
            ),
            dob = "1981-07-07",
            age = calculatePersonAge("1981-07-07", false),
            city = "Ranchi, India",
            nationality = "Indian",
            spouseOrFamily = "Sakshi Singh (m. 2010)",
            height = "1.78 m",
            knownFor = "Winning 2007 T20 World Cup, 2011 ODI World Cup, 2013 Champions Trophy, Chennai Super Kings",
            bio = "Mahendra Singh Dhoni is an Indian professional cricketer and former captain of the Indian national team, celebrated for his calm leadership, wicketkeeping, and finishing ability, as well as captaining Chennai Super Kings in the IPL.",
            website = "https://en.wikipedia.org/wiki/MS_Dhoni",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/MS_Dhoni",
            socialLinks = mapOf(
                "instagram" to "https://www.instagram.com/mahi7781/",
                "x" to "https://x.com/msdhoni"
            ),
            relatedPeople = listOf(
                RelatedPersonItem("Virat Kohli", "Indian Cricketer", "Virat Kohli", THUMB_VIRAT_KOHLI),
                RelatedPersonItem("Rohit Sharma", "Indian Captain", "Rohit Sharma", THUMB_ROHIT_SHARMA),
                RelatedPersonItem("Sachin Tendulkar", "Cricket Legend", "Sachin Tendulkar", THUMB_SACHIN_TENDULKAR)
            ),
            updatedAt = 1_700_000_000_900L
        ),
        KnowledgePanelPerson(
            id = "person-narendra-modi",
            slug = "narendra-modi",
            fullName = "Narendra Modi",
            subtitle = "Prime Minister of India",
            category = "Politician",
            verified = true,
            claimed = false,
            verificationSource = "Government of India / Wikipedia",
            verificationToken = "nx-verify-narendra-modi",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_NARENDRA_MODI,
                    credit = "PMO India / Wikimedia Commons",
                    license = "GODL-India"
                )
            ),
            dob = "1950-09-17",
            age = calculatePersonAge("1950-09-17", false),
            city = "New Delhi, India",
            nationality = "Indian",
            knownFor = "14th Prime Minister of India (2014–present), Digital India",
            bio = "Narendra Damodardas Modi is an Indian politician serving as the Prime Minister of India since May 2014 after previously serving as Chief Minister of Gujarat from 2001 to 2014.",
            website = "https://www.pmindia.gov.in/",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Narendra_Modi",
            socialLinks = mapOf("x" to "https://x.com/narendramodi"),
            updatedAt = 1_700_000_000_800L
        ),
        KnowledgePanelPerson(
            id = "person-sachin-tendulkar",
            slug = "sachin-tendulkar",
            fullName = "Sachin Tendulkar",
            subtitle = "Former Indian Cricketer • Bharat Ratna",
            category = "Athlete",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia",
            verificationToken = "nx-verify-sachin-tendulkar",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_SACHIN_TENDULKAR,
                    credit = "Wikimedia Commons",
                    license = "CC BY-SA 2.0"
                )
            ),
            dob = "1973-04-24",
            age = calculatePersonAge("1973-04-24", false),
            city = "Mumbai, India",
            nationality = "Indian",
            spouseOrFamily = "Anjali Mehta (m. 1995)",
            knownFor = "100 international centuries, highest run-scorer in Tests & ODIs",
            bio = "Sachin Ramesh Tendulkar is an Indian former international cricketer widely revered as one of the greatest batsmen in cricket history and the only player to score 100 international centuries.",
            website = "https://en.wikipedia.org/wiki/Sachin_Tendulkar",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Sachin_Tendulkar",
            relatedPeople = listOf(
                RelatedPersonItem("Virat Kohli", "Indian Cricketer", "Virat Kohli", THUMB_VIRAT_KOHLI),
                RelatedPersonItem("MS Dhoni", "Indian Cricketer", "MS Dhoni", THUMB_MS_DHONI)
            ),
            updatedAt = 1_700_000_000_700L
        ),
        KnowledgePanelPerson(
            id = "person-sundar-pichai",
            slug = "sundar-pichai",
            fullName = "Sundar Pichai",
            subtitle = "CEO of Alphabet Inc. and Google",
            category = "Founder",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia",
            verificationToken = "nx-verify-sundar-pichai",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_SUNDAR_PICHAI,
                    credit = "Wikimedia Commons",
                    license = "CC BY 4.0"
                )
            ),
            dob = "1972-06-10",
            age = calculatePersonAge("1972-06-10", false),
            city = "Mountain View, California, US",
            nationality = "American (born in Madurai, India)",
            knownFor = "CEO of Google & Alphabet, Google Chrome",
            bio = "Pichai Sundararajan, known as Sundar Pichai, is an Indian-born American business executive serving as chief executive officer of Alphabet Inc. and its subsidiary Google.",
            website = "https://blog.google/",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Sundar_Pichai",
            updatedAt = 1_700_000_000_600L
        ),
        KnowledgePanelPerson(
            id = "person-rohit-sharma",
            slug = "rohit-sharma",
            fullName = "Rohit Sharma",
            subtitle = "Indian Cricketer • Captain",
            category = "Athlete",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia",
            verificationToken = "nx-verify-rohit-sharma",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_ROHIT_SHARMA,
                    credit = "Wikimedia Commons",
                    license = "GODL-India"
                )
            ),
            dob = "1987-04-30",
            age = calculatePersonAge("1987-04-30", false),
            city = "Mumbai, India",
            nationality = "Indian",
            spouseOrFamily = "Ritika Sajdeh (m. 2015)",
            knownFor = "Three ODI double centuries, 2024 T20 World Cup & 2025 Champions Trophy winning captain",
            bio = "Rohit Gurunath Sharma is an Indian international cricketer and captain of India in ODI cricket, noted for his timing, six-hitting, and leadership of both India and Mumbai Indians.",
            website = "https://en.wikipedia.org/wiki/Rohit_Sharma",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Rohit_Sharma",
            relatedPeople = listOf(
                RelatedPersonItem("Virat Kohli", "Indian Cricketer", "Virat Kohli", THUMB_VIRAT_KOHLI),
                RelatedPersonItem("MS Dhoni", "Indian Cricketer", "MS Dhoni", THUMB_MS_DHONI)
            ),
            updatedAt = 1_700_000_000_500L
        ),
        KnowledgePanelPerson(
            id = "person-apj-abdul-kalam",
            slug = "apj-abdul-kalam",
            fullName = "A. P. J. Abdul Kalam",
            subtitle = "Aerospace Scientist • 11th President of India",
            category = "Public Figure",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia",
            verificationToken = "nx-verify-apj-abdul-kalam",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_ABDUL_KALAM,
                    credit = "Wikimedia Commons",
                    license = "GODL-India"
                )
            ),
            dob = "1931-10-15",
            isDeceased = true,
            dod = "2015-07-27",
            age = calculatePersonAge("1931-10-15", true, "2015-07-27"),
            city = "Rameswaram / New Delhi, India",
            nationality = "Indian",
            knownFor = "Missile Man of India, Agni & Prithvi missiles, 11th President of India",
            bio = "Avul Pakir Jainulabdeen Abdul Kalam was an Indian aerospace scientist and statesman who served as the 11th President of India from 2002 to 2007 and played a leading role in India's space and missile programs.",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/A._P._J._Abdul_Kalam",
            updatedAt = 1_700_000_000_400L
        ),
        KnowledgePanelPerson(
            id = "person-shah-rukh-khan",
            slug = "shah-rukh-khan",
            fullName = "Shah Rukh Khan",
            subtitle = "Indian Actor & Film Producer",
            category = "Actor",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia",
            verificationToken = "nx-verify-shah-rukh-khan",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_SHAH_RUKH_KHAN,
                    credit = "Wikimedia Commons",
                    license = "CC BY 3.0"
                )
            ),
            dob = "1965-11-02",
            age = calculatePersonAge("1965-11-02", false),
            city = "Mumbai, India",
            nationality = "Indian",
            spouseOrFamily = "Gauri Khan (m. 1991)",
            knownFor = "King of Bollywood, Red Chillies Entertainment",
            bio = "Shah Rukh Khan is an Indian actor and film producer working in Hindi cinema, honored with the Padma Shri and France's Ordre des Arts et des Lettres and Legion of Honour.",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Shah_Rukh_Khan",
            updatedAt = 1_700_000_000_300L
        ),
        KnowledgePanelPerson(
            id = "person-ratan-tata",
            slug = "ratan-tata",
            fullName = "Ratan Tata",
            subtitle = "Indian Industrialist & Philanthropist",
            category = "Founder",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia",
            verificationToken = "nx-verify-ratan-tata",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_RATAN_TATA,
                    credit = "Wikimedia Commons",
                    license = "CC BY-SA 2.0"
                )
            ),
            dob = "1937-12-28",
            isDeceased = true,
            dod = "2024-10-09",
            age = calculatePersonAge("1937-12-28", true, "2024-10-09"),
            city = "Mumbai, India",
            nationality = "Indian",
            knownFor = "Chairman of Tata Group (1991–2012), Padma Vibhushan",
            bio = "Ratan Naval Tata was an Indian industrialist and philanthropist who served as chairman of Tata Sons and Tata Group, guiding its global expansion and charitable trusts.",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Ratan_Tata",
            updatedAt = 1_700_000_000_200L
        ),
        KnowledgePanelPerson(
            id = "person-elon-musk",
            slug = "elon-musk",
            fullName = "Elon Musk",
            subtitle = "CEO of SpaceX and Tesla",
            category = "Founder",
            verified = true,
            claimed = false,
            verificationSource = "Wikipedia",
            verificationToken = "nx-verify-elon-musk",
            photos = listOf(
                PersonaPhoto(
                    url = THUMB_ELON_MUSK,
                    credit = "Royal Society / Wikimedia Commons",
                    license = "CC BY-SA 3.0"
                )
            ),
            dob = "1971-06-28",
            age = calculatePersonAge("1971-06-28", false),
            city = "Austin, Texas, US",
            nationality = "American / Canadian / South African",
            knownFor = "SpaceX, Tesla, xAI, Neuralink",
            bio = "Elon Reeve Musk is a businessman and entrepreneur known for leading SpaceX, Tesla, X Corp., and xAI.",
            website = "https://www.tesla.com/",
            sourceLabel = "Wikipedia",
            sourceUrl = "https://en.wikipedia.org/wiki/Elon_Musk",
            updatedAt = 1_700_000_000_100L
        ),
        // Expanded global icons (Salman Khan, Mia Khalifa, Bollywood, Football, Music, Tech & History)
        globalSeedPerson(
            slug = "salman-khan",
            name = "Salman Khan",
            subtitle = "Indian Actor & Film Producer",
            category = "Actor",
            dob = "1965-12-27",
            city = "Mumbai, India",
            nationality = "Indian",
            height = "1.74 m",
            knownFor = "Bajrangi Bhaijaan, Sultan, Tiger franchise, Bigg Boss",
            bio = "Abdul Rashid Salim Salman Khan is an Indian actor, film producer, and television personality who works predominantly in Hindi films.",
            wpSlug = "Salman_Khan",
            socials = mapOf("instagram" to "https://www.instagram.com/beingsalmankhan/", "x" to "https://x.com/BeingSalmanKhan")
        ),
        globalSeedPerson(
            slug = "mia-khalifa",
            name = "Mia Khalifa",
            subtitle = "Lebanese-American Media Personality & Podcaster",
            category = "Creator",
            dob = "1993-02-10",
            city = "Los Angeles, California, US",
            nationality = "Lebanese-American",
            height = "1.57 m",
            knownFor = "Media commentary, sports podcasting, social media creator",
            bio = "Mia Khalifa is a Lebanese-American media personality, social media creator, and former adult film actress who later transitioned to sports broadcasting and entrepreneurship.",
            wpSlug = "Mia_Khalifa",
            socials = mapOf("instagram" to "https://www.instagram.com/miakhalifa/", "x" to "https://x.com/miakhalifa")
        ),
        globalSeedPerson(
            slug = "aamir-khan",
            name = "Aamir Khan",
            subtitle = "Indian Actor & Filmmaker",
            category = "Actor",
            dob = "1965-03-14",
            city = "Mumbai, India",
            nationality = "Indian",
            knownFor = "3 Idiots, Dangal, Lagaan, Taare Zameen Par",
            bio = "Mohammed Aamir Hussain Khan is an Indian actor, filmmaker, and television talk show host known for critically acclaimed Hindi cinema.",
            wpSlug = "Aamir_Khan"
        ),
        globalSeedPerson(
            slug = "akshay-kumar",
            name = "Akshay Kumar",
            subtitle = "Indian Actor & Film Producer",
            category = "Actor",
            dob = "1967-09-09",
            city = "Mumbai, India",
            nationality = "Indian",
            knownFor = "Hera Pheri, Airlift, Kesari, Padma Shri",
            bio = "Rajiv Hari Om Bhatia, known professionally as Akshay Kumar, is an Indian actor and film producer working in Hindi cinema.",
            wpSlug = "Akshay_Kumar",
            socials = mapOf("instagram" to "https://www.instagram.com/akshaykumar/", "x" to "https://x.com/akshaykumar")
        ),
        globalSeedPerson(
            slug = "amitabh-bachchan",
            name = "Amitabh Bachchan",
            subtitle = "Indian Actor • Dadasaheb Phalke Awardee",
            category = "Actor",
            dob = "1942-10-11",
            city = "Mumbai, India",
            nationality = "Indian",
            knownFor = "Sholay, Deewaar, Kaun Banega Crorepati",
            bio = "Amitabh Bachchan is an Indian actor who works in Hindi cinema and is widely regarded as one of the most influential figures in Indian film history.",
            wpSlug = "Amitabh_Bachchan",
            socials = mapOf("x" to "https://x.com/SrBachchan")
        ),
        globalSeedPerson(
            slug = "deepika-padukone",
            name = "Deepika Padukone",
            subtitle = "Indian Actress & Producer",
            category = "Actor",
            dob = "1986-01-05",
            city = "Mumbai, India",
            nationality = "Indian",
            knownFor = "Padmaavat, Piku, Chennai Express, Pathaan",
            bio = "Deepika Padukone is an Indian actress who works predominantly in Hindi films and is one of India's highest-paid actresses.",
            wpSlug = "Deepika_Padukone",
            socials = mapOf("instagram" to "https://www.instagram.com/deepikapadukone/")
        ),
        globalSeedPerson(
            slug = "priyanka-chopra",
            name = "Priyanka Chopra",
            subtitle = "Indian Actress & Producer",
            category = "Actor",
            dob = "1982-07-18",
            city = "Los Angeles / Mumbai",
            nationality = "Indian",
            spouseOrFamily = "Nick Jonas (m. 2018)",
            knownFor = "Miss World 2000, Bajirao Mastani, Quantico",
            bio = "Priyanka Chopra Jonas is an Indian actress and producer who won Miss World 2000 and works in Hindi and Hollywood productions.",
            wpSlug = "Priyanka_Chopra",
            socials = mapOf("instagram" to "https://www.instagram.com/priyankachopra/")
        ),
        globalSeedPerson(
            slug = "alia-bhatt",
            name = "Alia Bhatt",
            subtitle = "Indian Actress & Singer",
            category = "Actor",
            dob = "1993-03-15",
            city = "Mumbai, India",
            nationality = "British-Indian",
            spouseOrFamily = "Ranbir Kapoor (m. 2022)",
            knownFor = "Gangubai Kathiawadi, Raazi, Highway, RRR",
            bio = "Alia Bhatt is a British actress of Indian descent who works predominantly in Hindi films and has won the National Film Award.",
            wpSlug = "Alia_Bhatt",
            socials = mapOf("instagram" to "https://www.instagram.com/aliaabhatt/")
        ),
        globalSeedPerson(
            slug = "allu-arjun",
            name = "Allu Arjun",
            subtitle = "Indian Actor • Telugu Cinema",
            category = "Actor",
            dob = "1982-04-08",
            city = "Hyderabad, India",
            nationality = "Indian",
            knownFor = "Pushpa: The Rise, Ala Vaikunthapurramuloo, National Film Award",
            bio = "Allu Arjun is an Indian actor who works in Telugu cinema and is the first Telugu actor to win the National Film Award for Best Actor.",
            wpSlug = "Allu_Arjun",
            socials = mapOf("instagram" to "https://www.instagram.com/alluarjunonline/")
        ),
        globalSeedPerson(
            slug = "prabhas",
            name = "Prabhas",
            subtitle = "Indian Actor • Baahubali & Kalki 2898 AD",
            category = "Actor",
            dob = "1979-10-23",
            city = "Hyderabad, India",
            nationality = "Indian",
            knownFor = "Baahubali 1 & 2, Salaar, Kalki 2898 AD",
            bio = "Uppalapati Venkata Suryanarayana Prabhas Raju is an Indian actor known primarily for Telugu cinema and pan-Indian blockbusters.",
            wpSlug = "Prabhas"
        ),
        globalSeedPerson(
            slug = "cristiano-ronaldo",
            name = "Cristiano Ronaldo",
            subtitle = "Portuguese Footballer • Forward",
            category = "Athlete",
            dob = "1985-02-05",
            city = "Riyadh / Madeira",
            nationality = "Portuguese",
            height = "1.87 m",
            knownFor = "5 Ballon d'Or awards, Al-Nassr & Portugal captain, all-time top scorer",
            bio = "Cristiano Ronaldo dos Santos Aveiro is a Portuguese professional footballer who plays as a forward for Al-Nassr and captains the Portugal national team.",
            wpSlug = "Cristiano_Ronaldo",
            socials = mapOf("instagram" to "https://www.instagram.com/cristiano/", "youtube" to "https://www.youtube.com/@cristiano")
        ),
        globalSeedPerson(
            slug = "lionel-messi",
            name = "Lionel Messi",
            subtitle = "Argentine Footballer • Forward",
            category = "Athlete",
            dob = "1987-06-24",
            city = "Miami, Florida / Rosario",
            nationality = "Argentine",
            height = "1.70 m",
            knownFor = "8 Ballon d'Or awards, 2022 FIFA World Cup Champion, Inter Miami & FC Barcelona legend",
            bio = "Lionel Andrés Messi is an Argentine professional footballer who plays as a forward for Inter Miami and captains the Argentina national team.",
            wpSlug = "Lionel_Messi",
            socials = mapOf("instagram" to "https://www.instagram.com/leomessi/")
        ),
        globalSeedPerson(
            slug = "neymar",
            name = "Neymar",
            subtitle = "Brazilian Footballer • Forward",
            category = "Athlete",
            dob = "1992-02-05",
            city = "Santos / Sao Paulo, Brazil",
            nationality = "Brazilian",
            knownFor = "Brazil all-time top scorer, Santos, Barcelona, PSG",
            bio = "Neymar da Silva Santos Júnior is a Brazilian professional footballer who plays as a forward and represents the Brazil national team.",
            wpSlug = "Neymar",
            socials = mapOf("instagram" to "https://www.instagram.com/neymarjr/")
        ),
        globalSeedPerson(
            slug = "taylor-swift",
            name = "Taylor Swift",
            subtitle = "American Singer-Songwriter",
            category = "Artist",
            dob = "1989-12-13",
            city = "Nashville / New York, US",
            nationality = "American",
            knownFor = "14 Grammy Awards, The Eras Tour, Folklore, 1989",
            bio = "Taylor Alison Swift is an American singer-songwriter known for autobiographical songwriting and artistic reinventions across pop, country, and indie folk.",
            wpSlug = "Taylor_Swift",
            socials = mapOf("instagram" to "https://www.instagram.com/taylorswift/", "youtube" to "https://www.youtube.com/@TaylorSwift")
        ),
        globalSeedPerson(
            slug = "billie-eilish",
            name = "Billie Eilish",
            subtitle = "American Singer-Songwriter",
            category = "Artist",
            dob = "2001-12-18",
            city = "Los Angeles, US",
            nationality = "American",
            knownFor = "9 Grammy Awards, 2 Academy Awards, Bad Guy, Birds of a Feather",
            bio = "Billie Eilish Pirate Baird O'Connell is an American singer-songwriter who rose to global prominence with Ocean Eyes and When We All Fall Asleep, Where Do We Go?.",
            wpSlug = "Billie_Eilish",
            socials = mapOf("instagram" to "https://www.instagram.com/billieeilish/")
        ),
        globalSeedPerson(
            slug = "dwayne-johnson",
            name = "Dwayne Johnson",
            subtitle = "American Actor & Former Pro Wrestler (The Rock)",
            category = "Actor",
            dob = "1972-05-02",
            city = "Los Angeles, US",
            nationality = "American",
            knownFor = "WWE Champion, Fast & Furious, Jumanji, Moana",
            bio = "Dwayne Douglas Johnson, also known by his ring name The Rock, is an American actor, businessman, and former professional wrestler.",
            wpSlug = "Dwayne_Johnson",
            socials = mapOf("instagram" to "https://www.instagram.com/therock/")
        ),
        globalSeedPerson(
            slug = "robert-downey-jr",
            name = "Robert Downey Jr.",
            subtitle = "American Actor • Iron Man & Academy Award Winner",
            category = "Actor",
            dob = "1965-04-04",
            city = "Los Angeles, US",
            nationality = "American",
            knownFor = "Iron Man / MCU, Oppenheimer, Sherlock Holmes",
            bio = "Robert John Downey Jr. is an American actor celebrated for portraying Tony Stark in the Marvel Cinematic Universe and winning the Academy Award for Oppenheimer.",
            wpSlug = "Robert_Downey_Jr."
        ),
        globalSeedPerson(
            slug = "keanu-reeves",
            name = "Keanu Reeves",
            subtitle = "Canadian Actor • John Wick & The Matrix",
            category = "Actor",
            dob = "1964-09-02",
            city = "Los Angeles, US",
            nationality = "Canadian",
            knownFor = "The Matrix, John Wick, Speed",
            bio = "Keanu Charles Reeves is a Canadian actor best known for starring in the John Wick and The Matrix film franchises.",
            wpSlug = "Keanu_Reeves"
        ),
        globalSeedPerson(
            slug = "sam-altman",
            name = "Sam Altman",
            subtitle = "CEO of OpenAI",
            category = "Founder",
            dob = "1985-04-22",
            city = "San Francisco, US",
            nationality = "American",
            knownFor = "OpenAI, ChatGPT, Y Combinator",
            bio = "Samuel Harris Altman is an American entrepreneur and investor who is the chief executive officer of OpenAI and previously served as president of Y Combinator.",
            wpSlug = "Sam_Altman",
            socials = mapOf("x" to "https://x.com/sama")
        ),
        globalSeedPerson(
            slug = "jensen-huang",
            name = "Jensen Huang",
            subtitle = "Co-founder & CEO of NVIDIA",
            category = "Founder",
            dob = "1963-02-17",
            city = "Santa Clara, California, US",
            nationality = "Taiwanese-American",
            knownFor = "NVIDIA, GPU & AI Computing",
            bio = "Jen-Hsun Huang is a Taiwanese-American business executive who co-founded NVIDIA in 1993 and serves as its president and CEO.",
            wpSlug = "Jensen_Huang"
        ),
        globalSeedPerson(
            slug = "mark-zuckerberg",
            name = "Mark Zuckerberg",
            subtitle = "Co-founder & CEO of Meta",
            category = "Founder",
            dob = "1984-05-14",
            city = "Palo Alto, California, US",
            nationality = "American",
            knownFor = "Meta, Facebook, Instagram, WhatsApp",
            bio = "Mark Elliot Zuckerberg is an American technology executive and co-founder of Meta Platforms (formerly Facebook).",
            wpSlug = "Mark_Zuckerberg",
            socials = mapOf("instagram" to "https://www.instagram.com/zuck/")
        ),
        globalSeedPerson(
            slug = "bill-gates",
            name = "Bill Gates",
            subtitle = "Co-founder of Microsoft & Philanthropist",
            category = "Founder",
            dob = "1955-10-28",
            city = "Medina, Washington, US",
            nationality = "American",
            knownFor = "Microsoft, Gates Foundation",
            bio = "William Henry Gates III is an American businessman, investor, philanthropist, and co-founder of Microsoft Corporation.",
            wpSlug = "Bill_Gates",
            socials = mapOf("x" to "https://x.com/BillGates")
        ),
        globalSeedPerson(
            slug = "steve-jobs",
            name = "Steve Jobs",
            subtitle = "Co-founder of Apple Inc.",
            category = "Founder",
            dob = "1955-02-24",
            isDeceased = true,
            dod = "2011-10-05",
            city = "Palo Alto, California, US",
            nationality = "American",
            knownFor = "Apple, Macintosh, iPod, iPhone, iPad, Pixar",
            bio = "Steven Paul Jobs was an American businessman and inventor who co-founded Apple Inc. and pioneered the personal computer and smartphone revolutions.",
            wpSlug = "Steve_Jobs"
        ),
        globalSeedPerson(
            slug = "albert-einstein",
            name = "Albert Einstein",
            subtitle = "Theoretical Physicist • Nobel Laureate",
            category = "Public Figure",
            dob = "1879-03-14",
            isDeceased = true,
            dod = "1955-04-18",
            city = "Princeton / Ulm",
            nationality = "German / Swiss / American",
            knownFor = "Theory of Relativity, E = mc², Photoelectric Effect",
            bio = "Albert Einstein was a German-born theoretical physicist widely held to be one of the greatest and most influential scientists of all time.",
            wpSlug = "Albert_Einstein"
        ),
        globalSeedPerson(
            slug = "nikola-tesla",
            name = "Nikola Tesla",
            subtitle = "Serbian-American Inventor & Electrical Engineer",
            category = "Public Figure",
            dob = "1856-07-10",
            isDeceased = true,
            dod = "1943-01-07",
            city = "New York City, US",
            nationality = "Serbian-American",
            knownFor = "Alternating Current (AC), Tesla Coil, Induction Motor",
            bio = "Nikola Tesla was a Serbian-American inventor and electrical engineer best known for his contributions to the design of the modern alternating current electricity supply system.",
            wpSlug = "Nikola_Tesla"
        ),
        globalSeedPerson(
            slug = "neeraj-chopra",
            name = "Neeraj Chopra",
            subtitle = "Indian Track & Field Athlete • Olympic Gold Medalist",
            category = "Athlete",
            dob = "1997-12-24",
            city = "Panipat, Haryana, India",
            nationality = "Indian",
            knownFor = "Tokyo 2020 Olympic Gold & Paris 2024 Silver in Javelin Throw",
            bio = "Neeraj Chopra is an Indian track and field athlete who won India's first Olympic gold medal in athletics in the javelin throw.",
            wpSlug = "Neeraj_Chopra",
            socials = mapOf("instagram" to "https://www.instagram.com/neeraj____chopra/")
        ),
        globalSeedPerson(
            slug = "hardik-pandya",
            name = "Hardik Pandya",
            subtitle = "Indian Cricketer • All-rounder",
            category = "Athlete",
            dob = "1993-10-11",
            city = "Vadodara / Mumbai, India",
            nationality = "Indian",
            knownFor = "2024 T20 World Cup champion, Mumbai Indians captain",
            bio = "Hardik Himanshu Pandya is an Indian international cricketer and all-rounder who captains Mumbai Indians in the IPL.",
            wpSlug = "Hardik_Pandya",
            socials = mapOf("instagram" to "https://www.instagram.com/hardikpandya93/")
        ),
        globalSeedPerson(
            slug = "jasprit-bumrah",
            name = "Jasprit Bumrah",
            subtitle = "Indian Cricketer • Fast Bowler",
            category = "Athlete",
            dob = "1993-12-06",
            city = "Ahmedabad, India",
            nationality = "Indian",
            knownFor = "2024 T20 World Cup Player of the Tournament",
            bio = "Jasprit Jasbirsingh Bumrah is an Indian international cricketer who plays for India in all formats and is regarded among the finest fast bowlers of his era.",
            wpSlug = "Jasprit_Bumrah",
            socials = mapOf("instagram" to "https://www.instagram.com/jaspritb1/")
        ),
        globalSeedPerson(
            slug = "barack-obama",
            name = "Barack Obama",
            subtitle = "44th President of the United States",
            category = "Politician",
            dob = "1961-08-04",
            city = "Washington, D.C. / Chicago, US",
            nationality = "American",
            knownFor = "44th US President, Nobel Peace Prize",
            bio = "Barack Hussein Obama II is an American politician who served as the 44th president of the United States from 2009 to 2017.",
            wpSlug = "Barack_Obama"
        ),
        globalSeedPerson(
            slug = "donald-trump",
            name = "Donald Trump",
            subtitle = "45th & 47th President of the United States",
            category = "Politician",
            dob = "1946-06-14",
            city = "Palm Beach / Washington, D.C., US",
            nationality = "American",
            knownFor = "President of the United States, Trump Organization",
            bio = "Donald John Trump is an American politician, media personality, and businessman serving as President of the United States.",
            wpSlug = "Donald_Trump"
        )
    ) + OfflineSeedPersonasCatalog.expandedIndianAndOdishaSeeds()

    private fun globalSeedPerson(
        slug: String,
        name: String,
        subtitle: String,
        category: String,
        dob: String = "",
        isDeceased: Boolean = false,
        dod: String = "",
        city: String = "",
        nationality: String = "",
        spouseOrFamily: String = "",
        height: String = "",
        knownFor: String = "",
        bio: String = "",
        wpSlug: String = name.replace(' ', '_'),
        socials: Map<String, String> = emptyMap()
    ): KnowledgePanelPerson = KnowledgePanelPerson(
        id = "global-$slug",
        slug = slug,
        fullName = name,
        subtitle = subtitle,
        category = category,
        verified = true,
        claimed = false,
        verificationSource = "Wikipedia & Global Knowledge Graph",
        verificationToken = "nx-verify-$slug",
        photos = listOf(OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(name, category)),
        dob = dob,
        isDeceased = isDeceased,
        dod = dod,
        age = calculatePersonAge(dob, isDeceased, dod),
        city = city,
        nationality = nationality,
        spouseOrFamily = spouseOrFamily,
        height = height,
        knownFor = knownFor,
        bio = bio,
        website = "https://en.wikipedia.org/wiki/$wpSlug",
        sourceLabel = "Wikipedia",
        sourceUrl = "https://en.wikipedia.org/wiki/$wpSlug",
        socialLinks = socials,
        updatedAt = 1_700_000_000_000L
    )

    companion object {
        private const val WIKIMEDIA_USER_AGENT =
            "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)"

        private val PERSONA_ALIAS_MAP = mapOf(
            "ronaldo" to "Cristiano Ronaldo",
            "cr7" to "Cristiano Ronaldo",
            "cristiano" to "Cristiano Ronaldo",
            "cristiano ronaldo" to "Cristiano Ronaldo",
            "messi" to "Lionel Messi",
            "leo messi" to "Lionel Messi",
            "neymar" to "Neymar",
            "neymar jr" to "Neymar",
            "neymar junior" to "Neymar",
            "mbappe" to "Kylian Mbappé",
            "kylian mbappe" to "Kylian Mbappé",
            "haaland" to "Erling Haaland",
            "vinicius" to "Vinícius Júnior",
            "vini jr" to "Vinícius Júnior",
            "bellingham" to "Jude Bellingham",
            "lebron" to "LeBron James",
            "steph curry" to "Stephen Curry",
            "virat" to "Virat Kohli",
            "kohli" to "Virat Kohli",
            "dhoni" to "MS Dhoni",
            "mahi" to "MS Dhoni",
            "mahendra singh dhoni" to "MS Dhoni",
            "rohit" to "Rohit Sharma",
            "hitman" to "Rohit Sharma",
            "sachin" to "Sachin Tendulkar",
            "bumrah" to "Jasprit Bumrah",
            "hardik" to "Hardik Pandya",
            "shubman" to "Shubman Gill",
            "suryakumar" to "Suryakumar Yadav",
            "sky cricketer" to "Suryakumar Yadav",
            "modi" to "Narendra Modi",
            "pm modi" to "Narendra Modi",
            "ambani" to "Mukesh Ambani",
            "adani" to "Gautam Adani",
            "elon" to "Elon Musk",
            "srk" to "Shah Rukh Khan",
            "shahrukh" to "Shah Rukh Khan",
            "shahrukh khan" to "Shah Rukh Khan",
            "salman" to "Salman Khan",
            "amir" to "Aamir Khan",
            "amir khan" to "Aamir Khan",
            "akshay" to "Akshay Kumar",
            "hrithik" to "Hrithik Roshan",
            "tiger soff" to "Tiger Shroff",
            "tiger shrof" to "Tiger Shroff",
            "karenjit kaur" to "Sunny Leone",
            "the rock" to "Dwayne Johnson",
            "rock" to "Dwayne Johnson",
            "rdj" to "Robert Downey Jr.",
            "robert downey" to "Robert Downey Jr.",
            "roman" to "Roman Reigns",
            "tribal chief" to "Roman Reigns",
            "ajey nagar" to "CarryMinati",
            "carry" to "CarryMinati",
            "carry minati" to "CarryMinati",
            "bb ki vines" to "Bhuvan Bam",
            "bhuvan" to "Bhuvan Bam",
            "ujjwal" to "Techno Gamerz",
            "ujjwal chaurasia" to "Techno Gamerz",
            "ujjwal gamer" to "Techno Gamerz",
            "ajjubhai" to "Total Gaming",
            "ajju bhai" to "Total Gaming",
            "ajendra variya" to "Total Gaming",
            "nischay malhan" to "Triggered Insaan",
            "live insaan" to "Triggered Insaan",
            "abhishek malhan" to "Fukra Insaan",
            "sourav joshi vlogs" to "Sourav Joshi",
            "saurav joshi" to "Sourav Joshi",
            "gaurav chaudhary" to "Technical Guruji",
            "technicalguruji" to "Technical Guruji",
            "gaurav taneja" to "Flying Beast",
            "shlok srivastava" to "Tech Burner",
            "arun prabhudesai" to "Trakin Tech",
            "mithilesh patankar" to "Mythpat",
            "beerbiceps" to "Ranveer Allahbadia",
            "beer biceps" to "Ranveer Allahbadia",
            "physics wallah" to "Alakh Pandey",
            "physicswallah" to "Alakh Pandey",
            "pw" to "Alakh Pandey",
            "apna college" to "Shradha Khapra",
            "mostly sane" to "Prajakta Koli",
            "mostlysane" to "Prajakta Koli",
            "mr faisu" to "Faisal Shaikh (Mr. Faisu)",
            "faisu" to "Faisal Shaikh (Mr. Faisu)",
            "faisal shaikh" to "Faisal Shaikh (Mr. Faisu)",
            "urfi javed" to "Uorfi Javed",
            "urfi" to "Uorfi Javed",
            "uorfi" to "Uorfi Javed",
            "orhan awatramani" to "Orry (Orhan Awatramani)",
            "orry" to "Orry (Orhan Awatramani)",
            "jannat zubair" to "Jannat Zubair Rahmani",
            "jimmy donaldson" to "MrBeast",
            "mr beast" to "MrBeast",
            "darren watkins" to "IShowSpeed",
            "speed" to "IShowSpeed",
            "felix kjellberg" to "PewDiePie",
            "marques brownlee" to "MKBHD (Marques Brownlee)",
            "mkbhd" to "MKBHD (Marques Brownlee)",
            "arun maini" to "Mrwhosetheboss (Arun Maini)",
            "mrwhosetheboss" to "Mrwhosetheboss (Arun Maini)",
            "jungkook" to "Jungkook (BTS)",
            "naman mathur" to "Mortal",
            "tanmay singh" to "ScoutOP",
            "scout" to "ScoutOP",
            "jonathan amaral" to "Jonathan Gaming",
            "payal dhare" to "Payal Gaming",
            "haris ali khan" to "CodeWithHarry",
            "code with harry" to "CodeWithHarry",
            "raj vikramaditya" to "Striver",
            "finance with sharan" to "Sharan Hegde",
            "kabitas kitchen" to "Kabita Singh",
            "kabita s kitchen" to "Kabita Singh",
            "ranveer brar" to "Chef Ranveer Brar",
            "vivek bindra" to "Dr. Vivek Bindra",
            "tatwa prakash satapathy" to "Papu Pom Pom",
            "anubhav" to "Anubhav Mohanty",
            "babushan" to "Babushan Mohanty",
            "sabyasachi" to "Sabyasachi Mishra",
            "mr indian hacker" to "MR. INDIAN HACKER",
            "dilraj singh rawat" to "MR. INDIAN HACKER",
            "dilraj singh" to "MR. INDIAN HACKER",
            "crazy xyz" to "Crazy XYZ",
            "mahesh keshwala" to "Thugesh",
            "uk07 rider" to "The UK07 Rider",
            "anurag dobhal" to "The UK07 Rider",
            "sujan mistri" to "Gyan Gaming",
            "shubham saini" to "BeastBoyShub",
            "bbs" to "BeastBoyShub",
            "anshu bisht" to "GamerFleet",
            "smartypie" to "YesSmartyPie",
            "rawknee" to "The RawKnee Show",
            "prerna malhan" to "Wanderers Hub",
            "vikas divyakirti" to "Dr. Vikas Divyakirti",
            "drishti ias" to "Dr. Vikas Divyakirti",
            "chai aur code" to "Hitesh Choudhary",
            "sanjyot keer" to "Sanjyot Keer (Your Food Lab)",
            "your food lab" to "Sanjyot Keer (Your Food Lab)",
            "rakesh mohanty" to "Mr. Gulua",
            "gulua" to "Mr. Gulua",
            "jeetu bhaiya" to "Jitendra Kumar",
            "gima ashi" to "Garima Chaurasia (Gima Ashi)",
            "garima chaurasia" to "Garima Chaurasia (Gima Ashi)",
            "the rebel kid" to "Apoorva Mukhija (The Rebel Kid)",
            "rebel kid" to "Apoorva Mukhija (The Rebel Kid)",
            "apoorva mukhija" to "Apoorva Mukhija (The Rebel Kid)",
            "that boho girl" to "Kritika Khurana (That Boho Girl)",
            "kritika khurana" to "Kritika Khurana (That Boho Girl)",
            "big b" to "Amitabh Bachchan",
            "amitabh" to "Amitabh Bachchan",
            "nirahua" to "Dinesh Lal Yadav (Nirahua)",
            "dinesh lal yadav" to "Dinesh Lal Yadav (Nirahua)",
            "dev adhikari" to "Dev (Deepak Adhikari)",
            "deepak adhikari" to "Dev (Deepak Adhikari)",
            "vikram" to "Chiyaan Vikram",
            "sudeep" to "Kiccha Sudeep",
            "madhavan" to "R. Madhavan",
            "babu rao" to "Paresh Rawal",
            "jack sparrow" to "Johnny Depp",
            "thomas shelby" to "Cillian Murphy",
            "deadpool" to "Ryan Reynolds",
            "wolverine" to "Hugh Jackman",
            "khesari" to "Khesari Lal Yadav",
            "nagarjuna" to "Nagarjuna Akkineni"
        )

        private const val THUMB_VIRAT_KOHLI =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/e/ef/Virat_Kohli_during_the_India_vs_Aus_4th_Test_match_at_Narendra_Modi_Stadium_on_09_March_2023.jpg/500px-Virat_Kohli_during_the_India_vs_Aus_4th_Test_match_at_Narendra_Modi_Stadium_on_09_March_2023.jpg"
        private const val THUMB_MS_DHONI =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d5/MS_Dhoni_%28Prabhav_%2723_-_RiGI_2023%29.jpg/500px-MS_Dhoni_%28Prabhav_%2723_-_RiGI_2023%29.jpg"
        private const val THUMB_NARENDRA_MODI =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/5/5f/The_official_portrait_of_Shri_Narendra_Modi%2C_the_Prime_Minister_of_the_Republic_of_India.jpg/500px-The_official_portrait_of_Shri_Narendra_Modi%2C_the_Prime_Minister_of_the_Republic_of_India.jpg"
        private const val THUMB_SACHIN_TENDULKAR =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3e/The_cricket_legend_Sachin_Tendulkar_at_the_Oval_Maidan_in_Mumbai_During_the_Duke_and_Duchess_of_Cambridge_Visit%2826271019082%29.jpg/500px-The_cricket_legend_Sachin_Tendulkar_at_the_Oval_Maidan_in_Mumbai_During_the_Duke_and_Duchess_of_Cambridge_Visit%2826271019082%29.jpg"
        private const val THUMB_SUNDAR_PICHAI =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c3/Sundar_Pichai_-_2023_%28cropped%29.jpg/500px-Sundar_Pichai_-_2023_%28cropped%29.jpg"
        private const val THUMB_ROHIT_SHARMA =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/1e/Prime_Minister_Of_Bharat_Shri_Narendra_Damodardas_Modi_with_Shri_Rohit_Gurunath_Sharma_%28Cropped%29.jpg/500px-Prime_Minister_Of_Bharat_Shri_Narendra_Damodardas_Modi_with_Shri_Rohit_Gurunath_Sharma_%28Cropped%29.jpg"
        private const val THUMB_ABDUL_KALAM =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/6e/A._P._J._Abdul_Kalam.jpg/500px-A._P._J._Abdul_Kalam.jpg"
        private const val THUMB_SHAH_RUKH_KHAN =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/6e/Shah_Rukh_Khan_graces_the_launch_of_the_new_Santro.jpg/500px-Shah_Rukh_Khan_graces_the_launch_of_the_new_Santro.jpg"
        private const val THUMB_RATAN_TATA =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/18/Shri_Ratan_Naval_Tata.jpg/500px-Shri_Ratan_Naval_Tata.jpg"
        private const val THUMB_ELON_MUSK =
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/69/Elon_Musk_-_54820081119_%283x4_cropped%2C_Rule_of_thirds%29.jpg/500px-Elon_Musk_-_54820081119_%283x4_cropped%2C_Rule_of_thirds%29.jpg"
    }
}

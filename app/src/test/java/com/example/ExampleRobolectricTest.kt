package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.auth.OrbitAppRegistry
import com.example.nexus.data.NexusRepository
import com.example.nexus.model.AiChatDateBucket
import com.example.nexus.model.AiChatSession
import com.example.nexus.data.OfflineBrandAndProductHelper
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.NexusSiteRegistry
import com.example.nexus.model.SearchDocument
import com.example.nexus.model.calculatePersonAge
import com.example.nexus.model.groupAiSessionsByDate
import com.example.nexus.model.normalizeImageQueryVariants
import com.example.nexus.widgets.WidgetIntentHelper
import com.example.research.ResearchEvidenceItem
import com.example.research.ResearchEvidenceType
import com.example.research.ResearchProject
import com.example.research.ResearchProjectsManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExampleRobolectricTest {

  @Test
  fun `empty query returns zero results without network`() = runBlocking {
    val repository = NexusRepository()
    val response = repository.search("")
    assertNotNull(response)
    assertEquals(0, response.totalResults)
    assertTrue(response.results.isEmpty())
  }

  @Test
  fun `blank query returns zero results`() = runBlocking {
    val repository = NexusRepository()
    val response = repository.search("   ")
    assertNotNull(response)
    assertEquals(0, response.totalResults)
    assertTrue("Whitespace query must return empty list", response.results.isEmpty())
  }

  @Test
  fun `repository blocks ssrf host submissions`() = runBlocking {
    val repository = NexusRepository()
    val result = repository.submitWebsite("http://localhost:8080/admin", null, "Localhost test")
    assertTrue("SSRF submission must fail", result.isFailure)
  }

  @Test
  fun `bookmarks add remove and verify`() {
    val repository = NexusRepository()
    val doc = SearchDocument(
      id = "test-1",
      url = "https://example.com/test",
      title = "Test Page",
      snippet = "Test snippet",
      domain = "example.com"
    )

    repository.addBookmark(doc)
    assertTrue("Should be bookmarked", repository.isBookmarked(doc.url))

    repository.removeBookmark(doc.url)
    assertFalse("Should not be bookmarked after removal", repository.isBookmarked(doc.url))
  }

  @Test
  fun `orbit registry registers companion apps with sha256 verification`() {
    val dinoApp = OrbitAppRegistry.REGISTERED_COMPANIONS.find { it.name == "Dino Intelligence" }
    assertNotNull("Dino Intelligence must be registered", dinoApp)
    assertEquals("com.orbitconnect.dino", dinoApp?.packageName)

    val primeApp = OrbitAppRegistry.REGISTERED_COMPANIONS.find { it.name == "Prime Browser" }
    assertNotNull("Prime Browser must be registered", primeApp)

    val myLabApp = OrbitAppRegistry.REGISTERED_COMPANIONS.find { it.name == "My Lab" }
    assertNotNull("My Lab must be registered", myLabApp)
  }

  @Test
  fun `groupAiSessionsByDate categorizes Today Yesterday and Earlier properly`() {
    val now = 1_760_000_000_000L
    val oneDayMs = 86_400_000L
    val sessions = listOf(
      AiChatSession("s1", "u1", "Today chat", now - 60_000L, now - 60_000L, true),
      AiChatSession("s2", "u1", "Yesterday chat", now - oneDayMs - 1_000L, now - oneDayMs - 1_000L, true),
      AiChatSession("s3", "u1", "Older chat", now - (5 * oneDayMs), now - (5 * oneDayMs), false)
    )

    val grouped = groupAiSessionsByDate(sessions, nowMs = now)
    assertEquals(1, grouped[AiChatDateBucket.TODAY]?.size)
    assertEquals("s1", grouped[AiChatDateBucket.TODAY]?.firstOrNull()?.id)
    assertEquals(1, grouped[AiChatDateBucket.YESTERDAY]?.size)
    assertEquals("s2", grouped[AiChatDateBucket.YESTERDAY]?.firstOrNull()?.id)
    assertEquals(1, grouped[AiChatDateBucket.EARLIER]?.size)
    assertEquals("s3", grouped[AiChatDateBucket.EARLIER]?.firstOrNull()?.id)
  }

  @Test
  fun `widget intent helper builds unique explicit MainActivity intents`() {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    val aiIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_AI_MODE)
    val voiceIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_VOICE)
    val queryIntent = WidgetIntentHelper.buildMainIntent(
      context,
      WidgetIntentHelper.ACTION_WIDGET_QUERY,
      query = "Deep Research AI"
    )

    assertEquals("com.example.MainActivity", aiIntent.component?.className)
    assertEquals(WidgetIntentHelper.ACTION_WIDGET_AI_MODE, aiIntent.action)
    assertEquals(WidgetIntentHelper.ACTION_WIDGET_VOICE, voiceIntent.action)
    assertNotEquals(aiIntent.data, voiceIntent.data)

    assertEquals(WidgetIntentHelper.ACTION_WIDGET_QUERY, queryIntent.action)
    assertEquals("Deep Research AI", queryIntent.getStringExtra(WidgetIntentHelper.EXTRA_WIDGET_QUERY))
  }

  @Test
  fun `normalizeImageQueryVariants cleans parenthetical qualifiers`() {
    val variants = normalizeImageQueryVariants("Pralay (missile)")
    assertTrue(variants.contains("Pralay missile"))
    assertTrue(variants.contains("Pralay"))
    assertTrue(variants.contains("Pralay (missile)"))
  }

  @Test
  fun `nexus site registry resolves personality and console domains including civilx aliases`() {
    assertTrue(NexusSiteRegistry.isNexusSiteUrl("https://personality.shivonex.com/dir"))
    assertTrue(NexusSiteRegistry.isNexusSiteUrl("https://personality.civilx.com/dir"))
    assertTrue(NexusSiteRegistry.isNexusSiteUrl("console.shivonex.com"))
    assertTrue(NexusSiteRegistry.isNexusSiteUrl("console.civilx.com"))
    assertFalse(NexusSiteRegistry.isNexusSiteUrl("https://example.com"))
    assertEquals("NEXUS Persona", NexusSiteRegistry.resolve("personality.shivonex.com")?.title)
    assertEquals("NEXUS Persona", NexusSiteRegistry.resolve("personality.civilx.com")?.title)
    assertEquals("NEXUS Search Console", NexusSiteRegistry.resolve("https://console.shivonex.com/trends")?.title)
    assertEquals("NEXUS Search Console", NexusSiteRegistry.resolve("https://console.civilx.com/trends")?.title)
  }

  @Test
  fun `calculatePersonAge handles living and deceased dates`() {
    val living = calculatePersonAge("1988-11-05", isDeceased = false)
    assertNotNull(living)
    assertTrue(living!! >= 37)

    val deceased = calculatePersonAge("1931-10-15", isDeceased = true, dod = "2015-07-27")
    assertEquals(83, deceased)
  }

  @Test
  fun `dino ai detects english hindi and hinglish queries`() {
    val repo = NexusRepository()
    assertEquals("en", repo.detectUserLanguage("Best running shoes under 500"))
    assertEquals("hi", repo.detectUserLanguage("प्रलय मिसाइल क्या है"))
    assertEquals("hinglish", repo.detectUserLanguage("Pralay missile kya hai aur kaise kaam karta hai"))
  }

  @Test
  fun `offline persona store locks public profiles, saves owned edits, and verifies badge`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val repo = NexusRepository(context)

    val seeded = repo.listPersonas("Virat Kohli")
    val virat = seeded.firstOrNull { it.fullName.equals("Virat Kohli", ignoreCase = true) }
    assertNotNull("Virat Kohli should exist in seeded notable personas", virat)
    assertFalse("Public celebrity profile must not be editable by random user", repo.isPersonaEditableBy(virat!!, "user-123", "user@example.com"))

    // Trying to overwrite Virat Kohli's profile must fail with SecurityException
    val hijackAttempt = repo.savePersona(
      virat.copy(bio = "Unauthorized overwrite"),
      consentAccepted = true,
      callerUserId = "user-123",
      callerEmail = "user@example.com"
    )
    assertTrue("Overwriting another persona must be blocked", hijackAttempt.isFailure)

    // Creating own profile should succeed, allow editing in place, and allow verification badge activation
    val ownProfile = KnowledgePanelPerson(
      id = "",
      slug = "",
      fullName = "Om Malik",
      subtitle = "Digital Creator & Developer",
      category = "Creator",
      bio = "Builds Android apps and web experiences.",
      socialLinks = mapOf("instagram" to "https://instagram.com/ommalik")
    )
    val created = repo.savePersona(ownProfile, consentAccepted = true, callerUserId = "user-123", callerEmail = "om@example.com")
    assertTrue("Creating own persona must succeed", created.isSuccess)
    val saved = created.getOrThrow()
    assertTrue(saved.id.startsWith("local-"))
    // Strict admin-only policy: ONLY swainom879@gmail.com can edit or verify existing profiles
    assertFalse(repo.isPersonaEditableBy(saved, "user-123", "om@example.com"))
    assertFalse(repo.isPersonaEditableBy(saved, "other-999", "other@example.com"))
    assertTrue(repo.isPersonaEditableBy(saved, "admin-1", "swainom879@gmail.com"))

    val nonAdminVerify = repo.verifyPersonaBadge(saved.id, callerUserId = "user-123", callerEmail = "om@example.com")
    assertTrue("Verify badge must be blocked for non-admin accounts", nonAdminVerify.isFailure)

    val verifiedRes = repo.verifyPersonaBadge(saved.id, callerUserId = "admin-1", callerEmail = "swainom879@gmail.com")
    assertTrue("Verify badge must succeed for admin swainom879@gmail.com", verifiedRes.isSuccess)
    assertTrue("Verified badge must be true", verifiedRes.getOrThrow().verified)

    val repoReloaded = NexusRepository(context)
    val reloadedList = repoReloaded.listPersonas("Om Malik")
    val top = reloadedList.firstOrNull { it.id == saved.id }
    assertNotNull(top)
    assertTrue("Verified badge must persist after reload", top?.verified == true)

    val exported = repoReloaded.exportPersonaJson(saved.id)
    assertTrue("Offline JSON export should succeed", exported.isSuccess)
    assertTrue(exported.getOrThrow().contains("Om Malik"))
  }

  @Test
  fun `shopping intent detection and curated brand sitelinks work offline`() {
    assertTrue(OfflineBrandAndProductHelper.isShoppingQuery("vivo v80"))
    assertTrue(OfflineBrandAndProductHelper.isShoppingQuery("best shoes under 500"))
    assertTrue(OfflineBrandAndProductHelper.isShoppingQuery("muchstac ocean face wash"))
    assertTrue(OfflineBrandAndProductHelper.isShoppingQuery("nivea moisturizer cream"))
    assertFalse(OfflineBrandAndProductHelper.isShoppingQuery("Virat Kohli"))
    assertFalse(OfflineBrandAndProductHelper.isShoppingQuery("GitHub"))

    val githubDoc = OfflineBrandAndProductHelper.findCuratedSearchDoc("GitHub")
    assertNotNull(githubDoc)
    assertEquals("github.com", githubDoc?.domain)
    assertTrue((githubDoc?.sitelinks?.size ?: 0) >= 4)
  }

  @Test
  fun `offline dataset summary and dino bio assist return expected data`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val repo = NexusRepository(context)

    val summary = repo.fetchIndexSummary()
    assertEquals(1139, summary.documentsCount)
    assertEquals(1121, summary.curatedBrandsCount)
    assertTrue(summary.personasCount >= 10)

    val bioResult = repo.assistPersonaBio(
      KnowledgePanelPerson(
        id = "person-ms-dhoni",
        slug = "ms-dhoni",
        fullName = "MS Dhoni",
        subtitle = "Indian Cricketer",
        category = "Sports",
        city = "Ranchi",
        nationality = "Indian",
        knownFor = "Captaincy & finishing"
      )
    )
    assertTrue(bioResult.isSuccess)
    assertTrue(bioResult.getOrThrow().contains("MS Dhoni"))
  }

  @Test
  fun `application provides custom Coil ImageLoader and seeded personas use lightweight thumb urls`() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    assertTrue("NexusApplication must implement ImageLoaderFactory", app is coil.ImageLoaderFactory)
    val loader = (app as coil.ImageLoaderFactory).newImageLoader()
    assertNotNull(loader)

    // Write legacy unclaimed persona JSON to simulate upgrading an older APK install
    val legacyFile = java.io.File(app.filesDir, "nexus_personas.json")
    legacyFile.writeText(
      """
      [
        {
          "id": "person-ms-dhoni",
          "slug": "ms-dhoni",
          "fullName": "MS Dhoni",
          "claimed": false,
          "photos": [
            {
              "url": "https://upload.wikimedia.org/wikipedia/commons/d/d5/MS_Dhoni_%28Prabhav_%2723_-_RiGI_2023%29.jpg",
              "credit": "Wikimedia Commons",
              "license": "CC BY 4.0"
            }
          ]
        },
        {
          "id": "person-virat-kohli",
          "slug": "virat-kohli",
          "fullName": "Virat Kohli",
          "claimed": true,
          "photos": [
            {
              "url": "https://custom.example.com/virat-custom.jpg",
              "credit": "Owner",
              "license": "Owner"
            }
          ]
        }
      ]
      """.trimIndent()
    )

    val repo = NexusRepository(app)
    val personas = repo.listPersonas()
    assertTrue("At least 10 notable personas must be loaded", personas.size >= 10)

    val dhoni = personas.firstOrNull { it.id == "person-ms-dhoni" }
    assertNotNull(dhoni)
    val dhoniPhoto = dhoni?.photos?.firstOrNull()?.url.orEmpty()
    assertTrue(
      "Unclaimed MS Dhoni should auto-migrate to lightweight thumb.wikimedia.org URL",
      dhoniPhoto.startsWith("https://thumb.wikimedia.org/wikipedia/commons/thumb/")
    )

    val virat = personas.firstOrNull { it.id == "person-virat-kohli" }
    assertEquals(
      "Claimed user photo must NOT be overwritten during migration",
      "https://custom.example.com/virat-custom.jpg",
      virat?.photos?.firstOrNull()?.url
    )

    val allUnclaimedSeeded = personas.filter { !it.claimed && it.id.startsWith("person-") }
    allUnclaimedSeeded.forEach { p ->
      val url = p.photos.firstOrNull()?.url.orEmpty()
      assertTrue(
        "${p.fullName} must have a lightweight thumb.wikimedia.org URL (got: $url)",
        url.startsWith("https://thumb.wikimedia.org/wikipedia/commons/thumb/")
      )
    }
  }

  @Test
  fun `research projects manager persists projects and generates valid pdf`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val manager = ResearchProjectsManager(context)
    val project = ResearchProject(
      id = "proj-test-1",
      name = "SpaceX Starship Study",
      topicOrWhy = "Analyze launch cadence and orbital payload capability",
      items = listOf(
        ResearchEvidenceItem(
          type = ResearchEvidenceType.FULL_SITE,
          title = "SpaceX Official",
          url = "https://www.spacex.com/",
          content = "SpaceX designs, manufactures and launches rockets and spacecraft."
        ),
        ResearchEvidenceItem(
          type = ResearchEvidenceType.SELECTED_TEXT,
          title = "Starship Highlight",
          url = "https://www.spacex.com/vehicles/starship/",
          content = "Starship is the world's most powerful launch vehicle ever developed."
        )
      ),
      generatedReportMarkdown = "# Deep Research Report\n\n## Executive Summary\nStarship architecture enables rapid reusability.\n\nAnswered by Dino"
    )

    manager.saveProjects(listOf(project))
    val loaded = manager.loadProjects()
    assertEquals(1, loaded.size)
    assertEquals("SpaceX Starship Study", loaded.first().name)
    assertEquals(2, loaded.first().items.size)

    val pdfFile = manager.generateProjectPdf(loaded.first())
    assertTrue("Generated PDF file must exist", pdfFile.exists())
    assertTrue("Generated PDF file must be non-empty", pdfFile.length() > 100L)
    val header = pdfFile.inputStream().use { input ->
      val buf = ByteArray(5)
      val read = input.read(buf)
      if (read > 0) String(buf, 0, read) else ""
    }
    assertTrue("File must start with %PDF header (got '$header')", header.startsWith("%PDF"))
  }

  @Test
  fun `user created single word persona resolves in search and curated spacex brand matches`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val repo = NexusRepository(context)
    val custom = KnowledgePanelPerson(
      id = "",
      slug = "",
      fullName = "Aarav",
      subtitle = "Android Systems Developer",
      category = "Technology",
      bio = "Creator of open-source mobile search tooling.",
      ownerEmail = "aarav@example.com",
      claimed = true
    )
    val saved = repo.savePersona(custom, consentAccepted = true).getOrThrow()
    assertTrue(saved.claimed)

    val store = com.example.nexus.data.OfflinePersonaStore(context)
    val exact = store.matchLocalPersona("Aarav")
    val contextual = store.matchLocalPersona("Aarav developer")
    assertNotNull("Exact 1-word created persona must match in search", exact)
    assertNotNull("Contextual query must match created persona", contextual)
    assertEquals("Aarav", exact?.fullName)

    val spaceX = OfflineBrandAndProductHelper.findCuratedBrandEntry("SpaceX")
    assertNotNull("SpaceX must match curated brand entry", spaceX)
    assertEquals("spacex.com", spaceX?.domain)

    val shivonexDoc = OfflineBrandAndProductHelper.findCuratedSearchDoc("Personality Shivonex")
    assertNotNull("Personality Shivonex must resolve as top curated site", shivonexDoc)
    assertEquals("personality.shivonex.com", shivonexDoc?.domain)
    assertEquals("https://personality.shivonex.com/", shivonexDoc?.url)

    val salman = store.matchLocalPersona("Salman Khan")
    val mia = store.matchLocalPersona("Mia Khalifa")
    assertNotNull("Salman Khan must resolve in notable personas", salman)
    assertNotNull("Mia Khalifa must resolve in notable personas", mia)
  }

  @Test
  fun `fuzzy celebrity resolution matches misspellings and odisha notable seeds`() {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val store = com.example.nexus.data.OfflinePersonaStore(context)

    val amir = store.matchLocalPersona("amir khan")
    assertNotNull("amir khan fuzzy spelling must resolve to Aamir Khan", amir)
    assertEquals("Aamir Khan", amir?.fullName)

    val tiger = store.matchLocalPersona("tiger soff")
    assertNotNull("tiger soff fuzzy spelling must resolve to Tiger Shroff", tiger)
    assertEquals("Tiger Shroff", tiger?.fullName)

    val sunny = store.matchLocalPersona("Sunny Leone")
    assertNotNull("Sunny Leone must resolve in notable personas", sunny)
    assertTrue("Sunny Leone city must reference India", sunny?.city?.contains("India") == true)
    assertTrue("Sunny Leone nationality must include Indian", sunny?.nationality?.contains("Indian") == true)

    listOf("Naveen Patnaik", "Anubhav Mohanty", "Babushan Mohanty", "Sudarsan Pattnaik", "Droupadi Murmu").forEach { name ->
      val found = store.matchLocalPersona(name)
      assertNotNull("$name must exist in Odisha/India seeds", found)
    }
  }

  @Test
  fun `adult sensitive query detection and safe image filter protect default image results`() {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val repo = NexusRepository(context)

    assertTrue(repo.isAdultSensitiveQuery("Mia Khalifa"))
    assertTrue(repo.isAdultSensitiveQuery("pornstar wallpaper"))
    assertFalse(repo.isAdultSensitiveQuery("Virat Kohli"))

    val cleanPortrait = SearchDocument(
      id = "img-clean",
      url = "https://commons.wikimedia.org/wiki/File:Portrait.jpg",
      title = "Public Event Portrait 2023",
      snippet = "Press appearance",
      domain = "commons.wikimedia.org",
      imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a1/Portrait.jpg/480px-Portrait.jpg"
    )
    val explicitDomain = SearchDocument(
      id = "img-nsfw-1",
      url = "https://www.pornhub.com/model/sample",
      title = "Model gallery",
      snippet = "Explicit",
      domain = "pornhub.com",
      imageUrl = "https://cdn.pornhub.com/thumb/sample.jpg"
    )
    val explicitTitle = SearchDocument(
      id = "img-nsfw-2",
      url = "https://example-gallery.com/pic1",
      title = "Hot lingerie photoshoot",
      snippet = "Glamour",
      domain = "example-gallery.com",
      imageUrl = "https://example-gallery.com/pic1.jpg"
    )

    val docs = listOf(cleanPortrait, explicitDomain, explicitTitle)
    val (filteredDocs, removedCount) = repo.filterSafeImages(docs, safeFilterActive = true)
    assertEquals(2, removedCount)
    assertEquals(listOf("img-clean"), filteredDocs.map { it.id })

    val (unfilteredDocs, unfilteredRemoved) = repo.filterSafeImages(docs, safeFilterActive = false)
    assertEquals(0, unfilteredRemoved)
    assertEquals(3, unfilteredDocs.size)
  }

  @Test
  fun `persona edit suggestions persist locally for admin inbox`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    assertEquals("swainom879@gmail.com", com.example.nexus.data.PersonaSuggestionStore.ADMIN_SUGGESTIONS_EMAIL)

    val repo = NexusRepository(context)
    val submitResult = repo.submitPersonaReport(
      personId = "global-sunny-leone",
      type = "CORRECTION",
      reason = "Update filmography and Mumbai base details",
      reporterEmail = "tester@nexus.search"
    )
    assertTrue(submitResult.isSuccess)
    assertTrue(repo.personaSuggestions.value.any {
      it.personId == "global-sunny-leone" && it.reason.contains("Mumbai base")
    })

    val reloaded = NexusRepository(context)
    val persisted = reloaded.personaSuggestions.value.firstOrNull { it.personId == "global-sunny-leone" }
    assertNotNull("Suggestion must survive repository reload", persisted)
    assertEquals("PENDING", persisted?.status)

    reloaded.updatePersonaSuggestionStatus(persisted!!.id, "REVIEWED")
    assertEquals("REVIEWED", reloaded.personaSuggestions.value.first { it.id == persisted.id }.status)

    reloaded.deletePersonaSuggestion(persisted.id)
    assertFalse(reloaded.personaSuggestions.value.any { it.id == persisted.id })
  }

  @Test
  fun `global sports icons, indian youtubers, and instagram creators resolve with valid portrait photos`() {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val store = com.example.nexus.data.OfflinePersonaStore(context)

    val expectedMatches = listOf(
      "Ronaldo" to "Cristiano Ronaldo",
      "CR7" to "Cristiano Ronaldo",
      "Neymar" to "Neymar",
      "Neymar Jr" to "Neymar",
      "Messi" to "Lionel Messi",
      "CarryMinati" to "CarryMinati",
      "Ajey Nagar" to "CarryMinati",
      "Sourav Joshi" to "Sourav Joshi",
      "Techno Gamerz" to "Techno Gamerz",
      "Ujjwal Chaurasia" to "Techno Gamerz",
      "Total Gaming" to "Total Gaming",
      "Ajjubhai" to "Total Gaming",
      "Triggered Insaan" to "Triggered Insaan",
      "Fukra Insaan" to "Fukra Insaan",
      "Elvish Yadav" to "Elvish Yadav",
      "Technical Guruji" to "Technical Guruji",
      "Gaurav Chaudhary" to "Technical Guruji",
      "Flying Beast" to "Flying Beast",
      "Tech Burner" to "Tech Burner",
      "CodeWithHarry" to "CodeWithHarry",
      "Jannat Zubair" to "Jannat Zubair Rahmani",
      "Avneet Kaur" to "Avneet Kaur",
      "Mr Faisu" to "Faisal Shaikh (Mr. Faisu)",
      "Riyaz Aly" to "Riyaz Aly",
      "Anushka Sen" to "Anushka Sen",
      "MrBeast" to "MrBeast",
      "IShowSpeed" to "IShowSpeed",
      "Papu Pom Pom" to "Papu Pom Pom"
    )

    expectedMatches.forEach { (query, expectedName) ->
      val person = store.matchLocalPersona(query)
      assertNotNull("Query '$query' must resolve to a persona", person)
      assertEquals("Query '$query' mismatch", expectedName, person?.fullName)
      val photoUrl = person?.photos?.firstOrNull()?.url.orEmpty()
      assertTrue(
        "Persona '${person?.fullName}' must have an HTTPS portrait URL (got '$photoUrl')",
        photoUrl.startsWith("https://")
      )
    }
  }

  @Test
  fun `live creator lookup enforces 200k youtube and 100k instagram thresholds and parses counts`() {
    assertEquals(200_000L, com.example.nexus.data.LiveCreatorLookup.MIN_YOUTUBE_SUBSCRIBERS)
    assertEquals(100_000L, com.example.nexus.data.LiveCreatorLookup.MIN_INSTAGRAM_FOLLOWERS)

    assertEquals(6_640_000L, com.example.nexus.data.LiveCreatorLookup.parseSocialCount("6.64M subscribers"))
    assertEquals(245_000L, com.example.nexus.data.LiveCreatorLookup.parseSocialCount("245K subscribers"))
    assertEquals(150_000L, com.example.nexus.data.LiveCreatorLookup.parseSocialCount("150K followers"))
    assertEquals(185_400L, com.example.nexus.data.LiveCreatorLookup.parseSocialCount("185,400 followers"))
    assertEquals(1_200_000_000L, com.example.nexus.data.LiveCreatorLookup.parseSocialCount("1.2B"))
    assertEquals(0L, com.example.nexus.data.LiveCreatorLookup.parseSocialCount("no count here"))

    assertTrue(com.example.nexus.data.LiveCreatorLookup.isStrongNameMatch("Thugesh", "Thugesh", "/@Thugesh"))
    assertTrue(com.example.nexus.data.LiveCreatorLookup.isStrongNameMatch("Gyan Gaming", "Gyan Gaming Live", "/@GyanGaming"))
    assertFalse(com.example.nexus.data.LiveCreatorLookup.isStrongNameMatch("Nagma Mirajkar", "Random Comedy Channel", "/@random"))

    assertTrue(com.example.nexus.data.LiveCreatorLookup.isLikelyGenericBrandOrTopic("paneer recipe"))
    assertTrue(com.example.nexus.data.LiveCreatorLookup.isLikelyGenericBrandOrTopic("ipl live score"))
    assertFalse(com.example.nexus.data.LiveCreatorLookup.isLikelyGenericBrandOrTopic("Lakshay Chaudhary"))
  }

  @Test
  fun `expanded film stars, regional icons, youtubers, and instagram creators resolve with portraits`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val store = com.example.nexus.data.OfflinePersonaStore(context)
    val repo = NexusRepository(context)

    val allPersonas = repo.listPersonas()
    assertTrue(
      "Expanded bundled catalog must include at least 220 instant profiles (got ${allPersonas.size})",
      allPersonas.size >= 220
    )

    val expectedExpanded = listOf(
      "MR. INDIAN HACKER" to "MR. INDIAN HACKER",
      "dilraj singh rawat" to "MR. INDIAN HACKER",
      "Crazy XYZ" to "Crazy XYZ",
      "Thugesh" to "Thugesh",
      "Gyan Gaming" to "Gyan Gaming",
      "Nagma Mirajkar" to "Nagma Mirajkar",
      "Arishfa Khan" to "Arishfa Khan",
      "Amitabh Bachchan" to "Amitabh Bachchan",
      "Big B" to "Amitabh Bachchan",
      "Pawan Singh" to "Pawan Singh",
      "Nirahua" to "Dinesh Lal Yadav (Nirahua)",
      "Cillian Murphy" to "Cillian Murphy",
      "Thomas Shelby" to "Cillian Murphy",
      "Brad Pitt" to "Brad Pitt",
      "Mr. Gulua" to "Mr. Gulua",
      "The Rebel Kid" to "Apoorva Mukhija (The Rebel Kid)"
    )

    expectedExpanded.forEach { (query, expectedName) ->
      val person = store.matchLocalPersona(query)
      assertNotNull("Expanded query '$query' must resolve to a persona", person)
      assertEquals("Expanded query '$query' mismatch", expectedName, person?.fullName)
      val photoUrl = person?.photos?.firstOrNull()?.url.orEmpty()
      assertTrue(
        "Persona '${person?.fullName}' must have an HTTPS portrait URL (got '$photoUrl')",
        photoUrl.startsWith("https://")
      )
    }
  }

  @Test
  fun `only admin email swainom879 can edit existing personas`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val store = com.example.nexus.data.OfflinePersonaStore(context)
    val repo = NexusRepository(context)

    val virat = store.matchLocalPersona("Virat Kohli")
    assertNotNull("Virat Kohli seed must exist", virat)
    val person = virat!!

    assertTrue(
      "Admin email must be allowed to edit existing profiles",
      repo.isPersonaEditableBy(person, "uid-admin", "swainom879@gmail.com")
    )
    assertTrue(
      "Admin email check must be case-insensitive",
      repo.isPersonaEditableBy(person, "uid-admin", "  SWAINOM879@GMAIL.COM  ")
    )
    assertFalse(
      "Other user email must NOT edit existing profiles",
      repo.isPersonaEditableBy(person, "uid-other", "other@example.com")
    )
    assertFalse(
      "Signed-out user must NOT edit existing profiles",
      repo.isPersonaEditableBy(person, null, null)
    )

    val tampered = person.copy(
      bio = "Unauthorized edit attempt",
      ownerEmail = "other@example.com"
    )
    val result = repo.savePersona(tampered, consentAccepted = true)
    assertTrue("Non-admin save on existing profile must fail", result.isFailure)
    assertTrue(
      "Failure must be SecurityException (got ${result.exceptionOrNull()})",
      result.exceptionOrNull() is SecurityException
    )
  }

  @Test
  fun `safe search detects adult queries, hard-blocks illegal terms, and download manager sanitizes executables`() {
    val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    val repo = NexusRepository(context)

    assertTrue("bare 'sex' query must trigger SafeSearch filter toggle", repo.isAdultSensitiveQuery("sex"))
    assertTrue("'adult video' must trigger SafeSearch filter toggle", repo.isAdultSensitiveQuery("adult video"))
    assertFalse("normal tech query must not trigger SafeSearch toggle", repo.isAdultSensitiveQuery("kotlin coroutines"))

    assertTrue(
      "illegal query must be hard blocked",
      com.example.nexus.data.DinoMediaCrawler.isHardBlockedIllegalQuery("child porn")
    )
    assertFalse(
      "normal adult search term is handled by SafeSearch toggle, not hard illegal block",
      com.example.nexus.data.DinoMediaCrawler.isHardBlockedIllegalQuery("Mia Khalifa")
    )

    val dexSanitized = com.example.nexus.data.NexusDownloadManager.sanitizeFileName("payload.dex", null)
    val jarSanitized = com.example.nexus.data.NexusDownloadManager.sanitizeFileName("lib.jar", null)
    val soSanitized = com.example.nexus.data.NexusDownloadManager.sanitizeFileName("native.so", null)
    assertFalse(".dex extension must be neutralized", dexSanitized.endsWith(".dex", ignoreCase = true))
    assertFalse(".jar extension must be neutralized", jarSanitized.endsWith(".jar", ignoreCase = true))
    assertFalse(".so extension must be neutralized", soSanitized.endsWith(".so", ignoreCase = true))

    val pdfInferred = com.example.nexus.data.NexusDownloadManager.sanitizeFileName("report", "application/pdf")
    val jpgInferred = com.example.nexus.data.NexusDownloadManager.sanitizeFileName("photo", "image/jpeg")
    assertTrue("PDF extension must be inferred from MIME (got $pdfInferred)", pdfInferred.endsWith(".pdf"))
    assertTrue("JPG extension must be inferred from MIME (got $jpgInferred)", jpgInferred.endsWith(".jpg"))
  }
}



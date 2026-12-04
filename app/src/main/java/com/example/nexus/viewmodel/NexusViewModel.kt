package com.example.nexus.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.AccountManager
import com.example.auth.OrbitAppRegistry
import com.example.auth.OrbitUser
import com.example.auth.PkceAuthRequest
import com.example.auth.SsoHandoffManager
import com.example.crawler.CrawlerEngine
import com.example.crawler.CrawlerStatus
import com.example.crawler.IndexedPage
import com.example.nexus.data.NexusRepository
import com.example.nexus.data.local.ChatMessageEntity
import com.example.nexus.data.local.ChatSessionEntity
import com.example.nexus.data.local.NexusDatabase
import com.example.nexus.model.AiChatMessage
import com.example.nexus.model.AiChatSession
import com.example.nexus.model.AiCitation
import com.example.nexus.model.Bookmark
import com.example.nexus.model.ConsoleAnalyticsReport
import com.example.nexus.model.ConsolePageAudit
import com.example.nexus.model.ConsoleSite
import com.example.nexus.model.IndexDatasetSummary
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.NexusSiteRegistry
import com.example.nexus.model.PersonaEditSuggestion
import com.example.nexus.model.Screen
import com.example.nexus.model.SearchDocument
import com.example.nexus.model.SearchHistoryItem
import com.example.nexus.model.SearchResponse
import com.example.nexus.model.TrendsSummary
import com.example.nexus.model.UserProfile
import com.example.nexus.model.WebsiteSubmission
import com.example.research.DeepResearchEngine
import com.example.research.DeepResearchJob
import com.example.research.ResearchEvidenceItem
import com.example.research.ResearchEvidenceType
import com.example.research.ResearchProject
import com.example.research.ResearchProjectsManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class NexusViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository = NexusRepository(application)
    private val accountManager = AccountManager.getInstance(application)
    private val crawlerEngine = CrawlerEngine.getInstance(application)
    private val deepResearchEngine = DeepResearchEngine.getInstance(application)
    private val researchProjectsManager = ResearchProjectsManager(application)
    private val aiChatDao = NexusDatabase.getInstance(application).aiChatDao()

    // Screen Navigation & Backstack
    private val screenStack = mutableListOf(Screen.HOME)
    private val _currentScreen = MutableStateFlow(Screen.HOME)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    // Search state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _categoryFilter = MutableStateFlow("All")
    val categoryFilter: StateFlow<String> = _categoryFilter.asStateFlow()

    private val _searchResponse = MutableStateFlow<SearchResponse?>(null)
    val searchResponse: StateFlow<SearchResponse?> = _searchResponse.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _isAiOverviewExpanded = MutableStateFlow(true)
    val isAiOverviewExpanded: StateFlow<Boolean> = _isAiOverviewExpanded.asStateFlow()

    // Submissions, Bookmarks, History, Profile from Repository
    val submissions: StateFlow<List<WebsiteSubmission>> = repository.submissions
    val bookmarks: StateFlow<List<Bookmark>> = repository.bookmarks
    val history: StateFlow<List<SearchHistoryItem>> = repository.history
    val userProfile: StateFlow<UserProfile> = repository.userProfile
    val adminMetrics = repository.adminMetrics
    val personaSuggestions: StateFlow<List<PersonaEditSuggestion>> = repository.personaSuggestions

    private val _safeImageFilterOverride = MutableStateFlow<Boolean?>(null)

    // Crawler Engine State
    val crawlerStatus: StateFlow<CrawlerStatus> = crawlerEngine.status

    // Deep Research State
    val currentResearchJob: StateFlow<DeepResearchJob?> = deepResearchEngine.currentJob
    val pastResearchJobs: StateFlow<List<DeepResearchJob>> = deepResearchEngine.pastJobs

    // Orbit Connect Ecosystem User & Active Sessions
    val currentUser: StateFlow<OrbitUser?> = accountManager.currentUser

    // Pending App-to-App Handoff Request
    private val _pendingHandoff = MutableStateFlow<PkceAuthRequest?>(null)
    val pendingHandoff: StateFlow<PkceAuthRequest?> = _pendingHandoff.asStateFlow()

    private val _handoffError = MutableStateFlow<String?>(null)
    val handoffError: StateFlow<String?> = _handoffError.asStateFlow()

    // UI Feedback
    private val _submissionFeedback = MutableStateFlow<String?>(null)
    val submissionFeedback: StateFlow<String?> = _submissionFeedback.asStateFlow()

    private var searchDebounceJob: Job? = null

    private val _apiKeyStatus = MutableStateFlow<String?>(null)
    val apiKeyStatus: StateFlow<String?> = _apiKeyStatus.asStateFlow()

    // ==========================================
    // NEXUS AI MODE STATE (ROOM + SSE + SYNC)
    // ==========================================
    private val _activeAiSessionId = MutableStateFlow<String?>(null)
    val activeAiSessionId: StateFlow<String?> = _activeAiSessionId.asStateFlow()

    private val _aiChatSearchQuery = MutableStateFlow("")
    val aiChatSearchQuery: StateFlow<String> = _aiChatSearchQuery.asStateFlow()

    private val _isAiStreaming = MutableStateFlow(false)
    val isAiStreaming: StateFlow<Boolean> = _isAiStreaming.asStateFlow()

    private val _streamingAnswerText = MutableStateFlow("")
    val streamingAnswerText: StateFlow<String> = _streamingAnswerText.asStateFlow()

    private val _aiErrorMessage = MutableStateFlow<String?>(null)
    val aiErrorMessage: StateFlow<String?> = _aiErrorMessage.asStateFlow()

    private var lastFailedAiPrompt: String? = null

    private var aiStreamJob: Job? = null

    private val sessionWebsiteContextMap = mutableMapOf<String, Triple<String, String, String>>()
    private var pendingNewSessionWebsiteContext: Triple<String, String, String>? = null
    private val _activeAiWebsiteContext = MutableStateFlow<Triple<String, String, String>?>(null)
    val activeAiWebsiteContext: StateFlow<Triple<String, String, String>?> = _activeAiWebsiteContext.asStateFlow()

    private val _selectionAiToolBusy = MutableStateFlow(false)
    val selectionAiToolBusy: StateFlow<Boolean> = _selectionAiToolBusy.asStateFlow()

    private val _selectionAiToolResult = MutableStateFlow<String?>(null)
    val selectionAiToolResult: StateFlow<String?> = _selectionAiToolResult.asStateFlow()

    private val _researchProjects = MutableStateFlow<List<ResearchProject>>(emptyList())
    val researchProjects: StateFlow<List<ResearchProject>> = _researchProjects.asStateFlow()

    private val _activeResearchProjectId = MutableStateFlow<String?>(null)
    val activeResearchProjectId: StateFlow<String?> = _activeResearchProjectId.asStateFlow()

    private val _projectSynthesisBusy = MutableStateFlow(false)
    val projectSynthesisBusy: StateFlow<Boolean> = _projectSynthesisBusy.asStateFlow()

    private val _projectMessage = MutableStateFlow<String?>(null)
    val projectMessage: StateFlow<String?> = _projectMessage.asStateFlow()

    // ==========================================
    // IN-APP BROWSER & NEXUS SITES (*.shivonex.com)
    // ==========================================
    private val browserBackStack = mutableListOf<String>()
    private val browserForwardStack = mutableListOf<String>()
    private val _browserUrl = MutableStateFlow("https://${NexusSiteRegistry.HOST_PERSONALITY}/")
    val browserUrl: StateFlow<String> = _browserUrl.asStateFlow()
    private val _browserCanGoBack = MutableStateFlow(false)
    val browserCanGoBack: StateFlow<Boolean> = _browserCanGoBack.asStateFlow()
    private val _browserCanGoForward = MutableStateFlow(false)
    val browserCanGoForward: StateFlow<Boolean> = _browserCanGoForward.asStateFlow()
    private val _browserReloadNonce = MutableStateFlow(0)
    val browserReloadNonce: StateFlow<Int> = _browserReloadNonce.asStateFlow()

    // ==========================================
    // NEXUS PERSONA & CONSOLE STATE
    // ==========================================
    private val _personasList = MutableStateFlow<List<KnowledgePanelPerson>>(emptyList())
    val personasList: StateFlow<List<KnowledgePanelPerson>> = _personasList.asStateFlow()

    private val _personaBusy = MutableStateFlow(false)
    val personaBusy: StateFlow<Boolean> = _personaBusy.asStateFlow()

    private val _personaMessage = MutableStateFlow<String?>(null)
    val personaMessage: StateFlow<String?> = _personaMessage.asStateFlow()

    private val _pendingPersonaClaimName = MutableStateFlow<String?>(null)
    val pendingPersonaClaimName: StateFlow<String?> = _pendingPersonaClaimName.asStateFlow()

    private val _consoleSites = MutableStateFlow<List<ConsoleSite>>(emptyList())
    val consoleSites: StateFlow<List<ConsoleSite>> = _consoleSites.asStateFlow()

    private val _selectedConsoleDomain = MutableStateFlow<String?>(null)
    val selectedConsoleDomain: StateFlow<String?> = _selectedConsoleDomain.asStateFlow()

    private val _consoleAnalytics = MutableStateFlow<ConsoleAnalyticsReport?>(null)
    val consoleAnalytics: StateFlow<ConsoleAnalyticsReport?> = _consoleAnalytics.asStateFlow()

    private val _consoleAudit = MutableStateFlow<ConsolePageAudit?>(null)
    val consoleAudit: StateFlow<ConsolePageAudit?> = _consoleAudit.asStateFlow()

    private val _moderationQueue = MutableStateFlow<Pair<List<KnowledgePanelPerson>, List<Triple<String, String, String>>>>(emptyList<KnowledgePanelPerson>() to emptyList())
    val moderationQueue: StateFlow<Pair<List<KnowledgePanelPerson>, List<Triple<String, String, String>>>> = _moderationQueue.asStateFlow()

    private val _trendsSummary = MutableStateFlow<TrendsSummary?>(null)
    val trendsSummary: StateFlow<TrendsSummary?> = _trendsSummary.asStateFlow()

    private val _consoleBusy = MutableStateFlow(false)
    val consoleBusy: StateFlow<Boolean> = _consoleBusy.asStateFlow()

    private val _consoleMessage = MutableStateFlow<String?>(null)
    val consoleMessage: StateFlow<String?> = _consoleMessage.asStateFlow()

    private val _indexSummary = MutableStateFlow<IndexDatasetSummary?>(null)
    val indexSummary: StateFlow<IndexDatasetSummary?> = _indexSummary.asStateFlow()

    private val _consoleAiAuditAdvice = MutableStateFlow<String?>(null)
    val consoleAiAuditAdvice: StateFlow<String?> = _consoleAiAuditAdvice.asStateFlow()

    private val _pageSummaryResult = MutableStateFlow<String?>(null)
    val pageSummaryResult: StateFlow<String?> = _pageSummaryResult.asStateFlow()

    private val _pageSummaryBusy = MutableStateFlow(false)
    val pageSummaryBusy: StateFlow<Boolean> = _pageSummaryBusy.asStateFlow()

    val aiChatSessions: StateFlow<List<AiChatSession>> = combine(
        currentUser,
        _aiChatSearchQuery
    ) { user, query ->
        Pair(user?.id, query.trim())
    }.flatMapLatest { (uid, q) ->
        val flow = if (q.isBlank()) {
            aiChatDao.observeSessionsForUser(uid)
        } else {
            aiChatDao.searchSessionsForUser(uid, q)
        }
        flow.map { entities ->
            entities.map { e ->
                AiChatSession(
                    id = e.id,
                    userId = e.userId,
                    title = e.title,
                    createdAt = e.createdAt,
                    updatedAt = e.updatedAt,
                    synced = e.synced
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeAiMessages: StateFlow<List<AiChatMessage>> = _activeAiSessionId
        .flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                aiChatDao.observeMessagesForSession(sessionId).map { list ->
                    list.map { it.toDomain() }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        val initialProjects = researchProjectsManager.loadProjects()
        _researchProjects.value = initialProjects
        _activeResearchProjectId.value = initialProjects.firstOrNull()?.id

        viewModelScope.launch {
            currentUser.collect { user ->
                syncDinoUserContext()
                if (user != null) {
                    runCatching {
                        aiChatDao.assignGuestChatsToUser(user.id)
                        syncAiChatsForUser(user.id)
                    }
                }
            }
        }
        viewModelScope.launch {
            userProfile.collect { syncDinoUserContext() }
        }
        viewModelScope.launch {
            _personasList.collect { syncDinoUserContext() }
        }
    }

    private fun syncDinoUserContext() {
        val user = currentUser.value
        val name = user?.displayName?.takeIf { it.isNotBlank() }
            ?: userProfile.value.displayName.takeIf { !userProfile.value.isGuest }
            ?: ""
        val uid = user?.id.orEmpty()
        val claimedName = _personasList.value
            .firstOrNull { it.claimed && (uid.isBlank() || it.ownerUserId == uid || it.ownerEmail == user?.email) }
            ?.fullName
            .orEmpty()
        repository.updateDinoUserContext(
            displayName = name,
            preferredLanguage = userProfile.value.searchLanguage,
            claimedPersonaName = claimedName
        )
    }

    fun navigateTo(screen: Screen) {
        if (_currentScreen.value != screen) {
            screenStack.add(screen)
            _currentScreen.value = screen
        }
    }

    fun navigateBack(): Boolean {
        if (_currentScreen.value == Screen.IN_APP_BROWSER && browserGoBack()) {
            return true
        }
        return if (screenStack.size > 1) {
            screenStack.removeAt(screenStack.lastIndex)
            _currentScreen.value = screenStack.last()
            true
        } else {
            false
        }
    }

    fun openInAppUrl(rawUrl: String) {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return
        val normalized = NexusSiteRegistry.normalizeInAppUrl(clean)
        if (_currentScreen.value == Screen.IN_APP_BROWSER && _browserUrl.value != normalized) {
            browserBackStack.add(_browserUrl.value)
            browserForwardStack.clear()
        } else if (_currentScreen.value != Screen.IN_APP_BROWSER) {
            browserBackStack.clear()
            browserForwardStack.clear()
        }
        _browserUrl.value = normalized
        _browserCanGoBack.value = browserBackStack.isNotEmpty()
        _browserCanGoForward.value = browserForwardStack.isNotEmpty()
        navigateTo(Screen.IN_APP_BROWSER)
    }

    fun openPersonalitySiteForClaim(personName: String? = null) {
        _pendingPersonaClaimName.value = personName?.trim()?.takeIf { it.isNotBlank() }
        openInAppUrl("https://${NexusSiteRegistry.HOST_PERSONALITY}/")
    }

    fun clearPendingPersonaClaim() {
        _pendingPersonaClaimName.value = null
    }

    fun browserGoBack(): Boolean {
        if (browserBackStack.isEmpty()) return false
        browserForwardStack.add(_browserUrl.value)
        _browserUrl.value = browserBackStack.removeAt(browserBackStack.lastIndex)
        _browserCanGoBack.value = browserBackStack.isNotEmpty()
        _browserCanGoForward.value = browserForwardStack.isNotEmpty()
        return true
    }

    fun browserGoForward(): Boolean {
        if (browserForwardStack.isEmpty()) return false
        browserBackStack.add(_browserUrl.value)
        _browserUrl.value = browserForwardStack.removeAt(browserForwardStack.lastIndex)
        _browserCanGoBack.value = browserBackStack.isNotEmpty()
        _browserCanGoForward.value = browserForwardStack.isNotEmpty()
        return true
    }

    fun browserReload() {
        _browserReloadNonce.value += 1
    }

    fun submitSearchOrNavigate(query: String = _searchQuery.value, category: String = _categoryFilter.value) {
        val q = query.trim()
        if (q.isBlank()) return
        if (
            NexusSiteRegistry.isNexusSiteUrl(q) ||
            q.startsWith("https://", ignoreCase = true) ||
            q.startsWith("http://", ignoreCase = true)
        ) {
            _suggestions.value = emptyList()
            openInAppUrl(q)
        } else {
            executeSearch(q, category)
        }
    }

    fun onQueryChanged(newQuery: String) {
        _searchQuery.value = newQuery
        searchDebounceJob?.cancel()

        if (newQuery.isBlank()) {
            _suggestions.value = emptyList()
            return
        }

        searchDebounceJob = viewModelScope.launch {
            delay(250)
            val direct = repository.getSuggestions(newQuery)
            if (direct.isNotEmpty()) {
                _suggestions.value = direct
            } else {
                _suggestions.value = listOf(
                    "$newQuery official site",
                    "$newQuery overview",
                    "$newQuery news",
                    "$newQuery research",
                    "$newQuery documentation"
                )
            }
        }
    }

    fun onCategorySelected(category: String) {
        _categoryFilter.value = category
        if (_searchQuery.value.isNotBlank()) {
            executeSearch(_searchQuery.value, category)
        }
    }

    private var activeSearchJob: kotlinx.coroutines.Job? = null

    fun toggleAdultSafeImageFilter(enabled: Boolean) {
        _safeImageFilterOverride.value = enabled
        val activeTab = _categoryFilter.value.takeIf { it == "Images" || it == "Videos" } ?: "Images"
        if (_searchQuery.value.isNotBlank()) {
            executeSearch(
                query = _searchQuery.value,
                category = activeTab,
                safeImageOverride = enabled
            )
        }
    }

    fun executeSearch(
        query: String = _searchQuery.value,
        category: String = _categoryFilter.value,
        safeImageOverride: Boolean? = null
    ) {
        val q = query.trim()
        if (q.isBlank()) return

        val effectiveOverride = if (safeImageOverride != null) {
            safeImageOverride
        } else if (!q.equals(_searchQuery.value.trim(), ignoreCase = true)) {
            _safeImageFilterOverride.value = null
            null
        } else {
            _safeImageFilterOverride.value
        }

        _searchQuery.value = q
        _categoryFilter.value = category
        _isSearching.value = true
        _suggestions.value = emptyList()

        if (_currentScreen.value != Screen.RESULTS) {
            navigateTo(Screen.RESULTS)
        }

        activeSearchJob?.cancel()
        activeSearchJob = viewModelScope.launch {
            try {
                // Query live NEXUS backend & public providers first (ranked, entity-decoded, Wikipedia-dampened)
                val remoteRes = repository.search(q, category, page = 1, safeImageOverride = effectiveOverride)

                val finalResults = if (remoteRes.results.isNotEmpty()) {
                    remoteRes.results
                } else if (remoteRes.isAdultSensitiveQuery && remoteRes.adultSafeFilterActive) {
                    emptyList()
                } else {
                    // Offline fallback only when live search returns nothing
                    runCatching {
                        crawlerEngine.search(q, category).map { page ->
                            SearchDocument(
                                id = page.id,
                                url = page.url,
                                canonicalUrl = page.canonicalUrl,
                                title = page.title,
                                snippet = page.snippet,
                                domain = page.domain,
                                score = 1.0f,
                                crawledAt = "Today",
                                category = category,
                                source = page.domain,
                                faviconUrl = "https://www.google.com/s2/favicons?domain=${page.domain}&sz=64",
                                imageUrl = page.thumbnailUrl,
                                thumbnailUrl = page.thumbnailUrl,
                                thumbnailBlob = page.thumbnailBlob,
                                videoUrl = page.videoUrl,
                                videoPlatform = page.videoPlatform,
                                videoEmbedHtml = page.videoEmbedHtml
                            )
                        }
                    }.getOrDefault(emptyList())
                }

                _searchResponse.value = remoteRes.copy(
                    results = finalResults.distinctBy { it.id },
                    totalResults = if (remoteRes.totalResults > 0) remoteRes.totalResults else finalResults.size
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _searchResponse.value = SearchResponse(
                    query = q,
                    category = category,
                    totalResults = 0,
                    executionTimeMs = 10L,
                    results = emptyList(),
                    sourceLabel = "Offline",
                    errorMessage = "Search encountered an issue: ${e.message ?: "Please retry."}"
                )
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun loadMoreResults() {
        val current = _searchResponse.value ?: return
        if (_isSearching.value || _isLoadingMore.value || !current.hasMore) return
        val nextPage = current.page + 1

        _isLoadingMore.value = true
        viewModelScope.launch {
            try {
                val nextRes = repository.search(
                    current.query,
                    current.category,
                    page = nextPage,
                    safeImageOverride = _safeImageFilterOverride.value
                )
                val existingUrls = current.results.map { it.url }.toHashSet()
                val combined = current.results + nextRes.results.filter { it.url !in existingUrls }
                _searchResponse.value = current.copy(
                    results = combined,
                    page = nextPage,
                    hasMore = nextRes.hasMore && nextRes.results.isNotEmpty(),
                    totalResults = maxOf(current.totalResults, combined.size)
                )
            } catch (_: Exception) {
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    fun onResultClicked(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            repository.reportClick(url, _searchQuery.value)
        }
    }

    // ==========================================
    // DEEP RESEARCH ENGINE
    // ==========================================

    fun startDeepResearch(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        deepResearchEngine.startResearch(q)
        navigateTo(Screen.DEEP_RESEARCH)
    }

    // ==========================================
    // CONTINUOUS CRAWLER ENGINE
    // ==========================================

    fun pauseCrawler() = crawlerEngine.pause()
    fun resumeCrawler() = crawlerEngine.resume()
    fun resetCrawlerDailyLimit() = crawlerEngine.resetDailyLimit()

    fun exportCrawlerBackup(): String = crawlerEngine.exportBackupJson()

    fun restoreCrawlerBackup(jsonString: String): Result<Int> {
        return crawlerEngine.restoreBackupJson(jsonString)
    }

    // ==========================================
    // ORBIT CONNECT ECOSYSTEM SSO HANDOFF
    // ==========================================

    fun handleIncomingHandoffIntent(context: Context, intent: Intent?, callingPackage: String?) {
        val parseResult = SsoHandoffManager.parseHandoffIntent(context, intent, callingPackage)
        if (parseResult.isSuccess) {
            _pendingHandoff.value = parseResult.getOrThrow()
            _handoffError.value = null
            navigateTo(Screen.ACCOUNT_HANDOFF)
        } else {
            _handoffError.value = parseResult.exceptionOrNull()?.message ?: "Caller security verification failed"
        }
    }

    fun approveHandoff(userId: String): Intent {
        val req = _pendingHandoff.value ?: throw IllegalStateException("No pending handoff request")
        val code = SsoHandoffManager.issueAuthorizationCode(userId, req)
        _pendingHandoff.value = null
        navigateBack()
        return SsoHandoffManager.buildSuccessResultIntent(code, req.state)
    }

    fun denyHandoff(): Intent {
        val req = _pendingHandoff.value
        _pendingHandoff.value = null
        navigateBack()
        return SsoHandoffManager.buildErrorResultIntent("access_denied", "User rejected authorization for ${req?.appInfo?.name ?: "app"}")
    }

    // ==========================================
    // USER AUTHENTICATION
    // ==========================================

    fun registerWithEmail(email: String, pass: String, name: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val res = accountManager.registerWithEmail(email, pass, name)
            if (res.isSuccess) {
                onResult(true, null)
            } else {
                onResult(false, res.exceptionOrNull()?.message)
            }
        }
    }

    fun loginWithEmail(email: String, pass: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val res = accountManager.loginWithEmail(email, pass)
            if (res.isSuccess) {
                onResult(true, null)
            } else {
                onResult(false, res.exceptionOrNull()?.message)
            }
        }
    }

    fun signInWithGoogle(webClientId: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val res = accountManager.signInWithGoogle(webClientId)
            if (res.isSuccess) {
                onResult(true, null)
            } else {
                onResult(false, res.exceptionOrNull()?.message)
            }
        }
    }

    fun signOut() {
        accountManager.signOut()
    }

    // ==========================================
    // BOOKMARKS & HISTORY
    // ==========================================

    fun toggleBookmark(doc: SearchDocument) {
        repository.toggleBookmark(doc)
    }

    fun isBookmarked(url: String): Boolean {
        return repository.isBookmarked(url)
    }

    fun deleteHistoryItem(id: String) {
        repository.deleteHistoryItem(id)
    }

    fun clearSearchHistory() {
        repository.clearAllHistory()
    }

    fun submitWebsite(url: String, sitemapUrl: String? = null, description: String? = null) {
        crawlerEngine.enqueueUrl(url)
        viewModelScope.launch {
            repository.submitWebsite(url, sitemapUrl, description)
            _submissionFeedback.value = "Website '$url' queued for indexing."
        }
    }

    fun clearSubmissionFeedback() {
        _submissionFeedback.value = null
    }

    fun toggleAiOverviewExpanded() {
        _isAiOverviewExpanded.value = !_isAiOverviewExpanded.value
    }

    fun updateSettings(
        themeMode: String = "LIGHT",
        safeSearch: Boolean,
        saveHistory: Boolean,
        aiSummaryEnabled: Boolean = userProfile.value.aiSummaryEnabled,
        backendBaseUrl: String = userProfile.value.backendBaseUrl
    ) {
        repository.updateUserProfile(
            userProfile.value.copy(
                themeMode = "LIGHT",
                safeSearchEnabled = safeSearch,
                saveHistory = saveHistory,
                aiSummaryEnabled = aiSummaryEnabled,
                backendBaseUrl = backendBaseUrl.trim().ifBlank { userProfile.value.backendBaseUrl }
            )
        )
        repository.clearSearchCache()
    }

    fun generateApiKey() {
        viewModelScope.launch {
            _apiKeyStatus.value = "Generating key..."
            val res = repository.generateApiKey()
            _apiKeyStatus.value = if (res.isSuccess) {
                "API key active"
            } else {
                res.exceptionOrNull()?.message ?: "Backend offline"
            }
        }
    }

    // ==========================================
    // DINO AI CHAT ACTIONS
    // ==========================================

    fun clearAiError() {
        _aiErrorMessage.value = null
    }

    fun retryLastAiMessage() {
        val retryPrompt = lastFailedAiPrompt ?: return
        _aiErrorMessage.value = null
        sendAiModeMessage(retryPrompt)
    }

    fun clearActiveAiWebsiteContext() {
        _activeAiSessionId.value?.let { sessionWebsiteContextMap.remove(it) }
        pendingNewSessionWebsiteContext = null
        _activeAiWebsiteContext.value = null
    }

    fun openAiModeWithWebsiteContext(url: String, title: String, fullPageText: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val cleanTitle = title.trim().ifBlank { cleanUrl }
        val ctxTriple = Triple(cleanUrl, cleanTitle, fullPageText.trim().take(12000))
        aiStreamJob?.cancel()
        _isAiStreaming.value = false
        _streamingAnswerText.value = ""
        _aiErrorMessage.value = null
        _activeAiSessionId.value = null
        pendingNewSessionWebsiteContext = ctxTriple
        _activeAiWebsiteContext.value = ctxTriple
        navigateTo(Screen.AI_MODE)
        sendAiModeMessage(
            "I added \"$cleanTitle\" ($cleanUrl) to this chat. Summarize what this website is about and highlight its key details so I can ask follow-up questions."
        )
    }

    fun openAiMode(initialPrompt: String? = null) {
        try {
            _aiErrorMessage.value = null
            val clean = initialPrompt?.trim()
            if (!clean.isNullOrBlank()) {
                _activeAiSessionId.value = null
                pendingNewSessionWebsiteContext = null
                _activeAiWebsiteContext.value = null
                navigateTo(Screen.AI_MODE)
                sendAiModeMessage(clean)
            } else {
                navigateTo(Screen.AI_MODE)
            }
        } catch (e: Exception) {
            _aiErrorMessage.value = "Unable to open Dino AI: ${e.message ?: "Unknown error"}"
            navigateTo(Screen.AI_MODE)
        }
    }

    fun startNewAiChat() {
        aiStreamJob?.cancel()
        _isAiStreaming.value = false
        _streamingAnswerText.value = ""
        _aiErrorMessage.value = null
        pendingNewSessionWebsiteContext = null
        _activeAiWebsiteContext.value = null
        _activeAiSessionId.value = null
    }

    fun selectAiChatSession(sessionId: String) {
        aiStreamJob?.cancel()
        _isAiStreaming.value = false
        _streamingAnswerText.value = ""
        _aiErrorMessage.value = null
        pendingNewSessionWebsiteContext = null
        _activeAiWebsiteContext.value = sessionWebsiteContextMap[sessionId]
        _activeAiSessionId.value = sessionId
    }

    fun updateAiChatSearchQuery(query: String) {
        _aiChatSearchQuery.value = query
    }

    fun renameAiChatSession(sessionId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                aiChatDao.renameSession(sessionId, trimmed, now)
                val uid = currentUser.value?.id
                if (!uid.isNullOrBlank()) {
                    repository.renameRemoteAiChat(uid, sessionId, trimmed)
                }
            }
        }
    }

    fun deleteAiChatSession(sessionId: String) {
        viewModelScope.launch {
            runCatching {
                sessionWebsiteContextMap.remove(sessionId)
                if (_activeAiSessionId.value == sessionId) {
                    startNewAiChat()
                }
                aiChatDao.deleteSession(sessionId)
                val uid = currentUser.value?.id
                if (!uid.isNullOrBlank()) {
                    repository.deleteRemoteAiChat(uid, sessionId)
                }
            }
        }
    }

    fun sendAiModeMessage(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank() || _isAiStreaming.value) return

        aiStreamJob?.cancel()
        _aiErrorMessage.value = null
        lastFailedAiPrompt = cleanPrompt

        aiStreamJob = viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val uid = currentUser.value?.id ?: "guest"
                val sessionId = _activeAiSessionId.value ?: ("chat_" + UUID.randomUUID().toString().take(12)).also { newId ->
                    val siteTitleForLabel = pendingNewSessionWebsiteContext?.second?.take(36)
                    val title = if (!siteTitleForLabel.isNullOrBlank()) "Web: $siteTitleForLabel" else cleanPrompt.take(48).ifBlank { "New Chat" }
                    aiChatDao.upsertSession(
                        ChatSessionEntity(
                            id = newId,
                            userId = uid,
                            title = title,
                            createdAt = now,
                            updatedAt = now,
                            synced = false
                        )
                    )
                    pendingNewSessionWebsiteContext?.let {
                        sessionWebsiteContextMap[newId] = it
                        _activeAiWebsiteContext.value = it
                        pendingNewSessionWebsiteContext = null
                    }
                    _activeAiSessionId.value = newId
                }

                val attachedSiteContext = sessionWebsiteContextMap[sessionId] ?: _activeAiWebsiteContext.value
                val priorMessages = aiChatDao.getMessagesForSession(sessionId).map { it.toDomain() }
                val userMsg = ChatMessageEntity(
                    id = "msg_u_${UUID.randomUUID().toString().take(10)}",
                    sessionId = sessionId,
                    role = "user",
                    content = cleanPrompt,
                    citationsJson = "[]",
                    followUpsJson = "[]",
                    createdAt = now
                )
                aiChatDao.insertMessage(userMsg)
                aiChatDao.touchSession(sessionId, now)

                _isAiStreaming.value = true
                _streamingAnswerText.value = ""

                val buf = StringBuilder()
                val (finalAnswer, citations, followUps) = repository.streamAiChat(
                    query = cleanPrompt,
                    history = priorMessages,
                    websiteContext = attachedSiteContext
                ) { delta ->
                    buf.append(delta)
                    _streamingAnswerText.value = buf.toString()
                }

                val resolvedText = finalAnswer.ifBlank { buf.toString() }.ifBlank {
                    "Sorry, Dino AI couldn't complete that request right now.\n\nAnswered by Dino"
                }

                val assistantTs = System.currentTimeMillis()
                val assistantMsg = ChatMessageEntity(
                    id = "msg_a_${UUID.randomUUID().toString().take(10)}",
                    sessionId = sessionId,
                    role = "assistant",
                    content = resolvedText,
                    citationsJson = encodeCitations(citations),
                    followUpsJson = encodeFollowUps(followUps),
                    createdAt = assistantTs
                )
                aiChatDao.insertMessage(assistantMsg)
                aiChatDao.touchSession(sessionId, assistantTs)

                _isAiStreaming.value = false
                _streamingAnswerText.value = ""
                lastFailedAiPrompt = null

                if (uid != "guest") {
                    val sess = aiChatDao.getSessionById(sessionId)
                    val allMsgs = aiChatDao.getMessagesForSession(sessionId).map { it.toDomain() }
                    if (sess != null) {
                        val domainSession = AiChatSession(
                            id = sess.id,
                            userId = sess.userId,
                            title = sess.title,
                            createdAt = sess.createdAt,
                            updatedAt = sess.updatedAt,
                            synced = sess.synced
                        )
                        if (repository.syncAiChatSession(uid, domainSession, allMsgs)) {
                            aiChatDao.markSessionSynced(sessionId)
                        }
                    }
                }
            } catch (e: Exception) {
                _isAiStreaming.value = false
                _streamingAnswerText.value = ""
                _aiErrorMessage.value = "Dino AI encountered an error: ${e.message ?: "Network unreachable"}"
            }
        }
    }

    private suspend fun syncAiChatsForUser(userId: String) {
        runCatching {
            val remote = repository.fetchRemoteAiChats(userId)
            for ((rSession, rMsgs) in remote) {
                val local = aiChatDao.getSessionById(rSession.id)
                if (local == null || rSession.updatedAt > local.updatedAt) {
                    aiChatDao.upsertSession(
                        ChatSessionEntity(
                            id = rSession.id,
                            userId = userId,
                            title = rSession.title,
                            createdAt = rSession.createdAt,
                            updatedAt = rSession.updatedAt,
                            synced = true
                        )
                    )
                    aiChatDao.insertMessages(
                        rMsgs.map { m ->
                            ChatMessageEntity(
                                id = m.id,
                                sessionId = rSession.id,
                                role = m.role,
                                content = m.content,
                                citationsJson = encodeCitations(m.citations),
                                followUpsJson = encodeFollowUps(m.followUps),
                                createdAt = m.createdAt
                            )
                        }
                    )
                }
            }
            val localSessions = aiChatDao.getAllSessionsOnce().filter { !it.synced && (it.userId == userId || it.userId == "guest") }
            for (s in localSessions) {
                val msgs = aiChatDao.getMessagesForSession(s.id).map { it.toDomain() }
                val domainSession = AiChatSession(
                    id = s.id,
                    userId = userId,
                    title = s.title,
                    createdAt = s.createdAt,
                    updatedAt = s.updatedAt,
                    synced = s.synced
                )
                if (repository.syncAiChatSession(userId, domainSession, msgs)) {
                    aiChatDao.markSessionSynced(s.id)
                }
            }
        }
    }

    // ==========================================
    // NEXUS PERSONA (personality.shivonex.com)
    // ==========================================

    fun canEditPersona(person: KnowledgePanelPerson): Boolean {
        val user = currentUser.value
        return repository.isPersonaEditableBy(person, user?.id, user?.email)
    }

    fun isPersonaOwnedByCurrentUser(person: KnowledgePanelPerson): Boolean {
        val user = currentUser.value
        return repository.isPersonaOwnedBy(person, user?.id, user?.email)
    }

    fun loadPersonas(query: String = "", ownerOnly: Boolean = false) {
        viewModelScope.launch {
            _personaBusy.value = true
            val user = currentUser.value
            val ownerId = if (ownerOnly) user?.id.orEmpty() else ""
            val ownerEmail = if (ownerOnly) user?.email.orEmpty() else ""
            _personasList.value = repository.listPersonas(
                query = query,
                ownerUserId = ownerId,
                ownerEmail = ownerEmail,
                ownerOnly = ownerOnly
            )
            _personaBusy.value = false
        }
    }

    fun uploadPersonaPhotoBytes(bytes: ByteArray, fileName: String, mimeType: String, onUploaded: (String?) -> Unit) {
        viewModelScope.launch {
            _personaBusy.value = true
            val url = repository.uploadPersonaPhoto(bytes, fileName, mimeType)
            _personaBusy.value = false
            onUploaded(url)
        }
    }

    fun savePersonaProfile(person: KnowledgePanelPerson, consentAccepted: Boolean, onDone: (Result<KnowledgePanelPerson>) -> Unit) {
        viewModelScope.launch {
            _personaBusy.value = true
            val owner = currentUser.value
            val enriched = person.copy(
                ownerUserId = person.ownerUserId.ifBlank { owner?.id.orEmpty() },
                ownerEmail = person.ownerEmail.ifBlank { owner?.email.orEmpty() }
            )
            val res = repository.savePersona(
                person = enriched,
                consentAccepted = consentAccepted,
                callerUserId = owner?.id,
                callerEmail = owner?.email
            )
            _personaMessage.value = res.fold(
                onSuccess = { saved ->
                    loadPersonas()
                    val currentResp = _searchResponse.value
                    if (currentResp != null && currentResp.query.trim().contains(saved.fullName, ignoreCase = true)) {
                        _searchResponse.value = currentResp.copy(knowledgePanel = saved)
                    }
                    "Saved ${saved.fullName} (${saved.moderationStatus})"
                },
                onFailure = { it.message ?: "Save failed" }
            )
            _personaBusy.value = false
            onDone(res)
        }
    }

    fun assistPersonaBio(person: KnowledgePanelPerson, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            _personaBusy.value = true
            val res = repository.assistPersonaBio(person)
            _personaBusy.value = false
            onDone(res)
        }
    }

    fun verifyPersonaWebsite(personId: String, websiteUrl: String, onDone: (Result<KnowledgePanelPerson>) -> Unit) {
        viewModelScope.launch {
            _personaBusy.value = true
            val owner = currentUser.value
            val res = repository.verifyPersonaWebsite(
                personId = personId,
                websiteUrl = websiteUrl,
                callerUserId = owner?.id,
                callerEmail = owner?.email
            )
            _personaMessage.value = res.fold(
                onSuccess = { saved ->
                    loadPersonas()
                    val currentResp = _searchResponse.value
                    if (currentResp != null && currentResp.knowledgePanel?.id == saved.id) {
                        _searchResponse.value = currentResp.copy(knowledgePanel = saved)
                    }
                    "Verified website for ${saved.fullName}"
                },
                onFailure = { it.message ?: "Verification failed" }
            )
            _personaBusy.value = false
            onDone(res)
        }
    }

    fun verifyPersonaBadge(personId: String, websiteUrl: String = "", onDone: (Result<KnowledgePanelPerson>) -> Unit = {}) {
        viewModelScope.launch {
            _personaBusy.value = true
            val owner = currentUser.value
            val res = repository.verifyPersonaBadge(
                personId = personId,
                websiteUrl = websiteUrl,
                callerUserId = owner?.id,
                callerEmail = owner?.email
            )
            _personaMessage.value = res.fold(
                onSuccess = { saved ->
                    loadPersonas()
                    val currentResp = _searchResponse.value
                    if (currentResp != null &&
                        (currentResp.knowledgePanel?.id == saved.id || currentResp.query.trim().contains(saved.fullName, ignoreCase = true))
                    ) {
                        _searchResponse.value = currentResp.copy(knowledgePanel = saved)
                    }
                    "Verified badge enabled for ${saved.fullName}!"
                },
                onFailure = { it.message ?: "Verification failed" }
            )
            _personaBusy.value = false
            onDone(res)
        }
    }

    fun submitPersonaReport(personId: String, type: String, reason: String, onDone: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            _personaBusy.value = true
            val email = currentUser.value?.email?.takeIf { it.isNotBlank() }
                ?: userProfile.value.email.takeIf { !userProfile.value.isGuest && it.isNotBlank() }
                ?: "guest@nexus.search"
            val res = repository.submitPersonaReport(personId, type, reason, email)
            _personaMessage.value = res.fold(onSuccess = { it }, onFailure = { it.message ?: "Failed" })
            _personaBusy.value = false
            onDone(res)
        }
    }

    fun updatePersonaSuggestionStatus(id: String, status: String) {
        repository.updatePersonaSuggestionStatus(id, status)
    }

    fun deletePersonaSuggestion(id: String) {
        repository.deletePersonaSuggestion(id)
    }

    fun exportPersonaJson(personId: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = repository.exportPersonaJson(personId)
            onDone(res)
        }
    }

    fun deletePersonaProfile(personId: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _personaBusy.value = true
            val owner = currentUser.value
            val ok = repository.deletePersona(
                personId = personId,
                callerUserId = owner?.id,
                callerEmail = owner?.email
            )
            _personaMessage.value = if (ok) "Profile deleted." else "Only the profile owner can delete this profile."
            if (ok) loadPersonas()
            _personaBusy.value = false
            onDone(ok)
        }
    }

    fun clearPersonaMessage() {
        _personaMessage.value = null
    }

    // ==========================================
    // NEXUS SEARCH CONSOLE (console.shivonex.com)
    // ==========================================

    fun loadConsoleSites() {
        viewModelScope.launch {
            _consoleBusy.value = true
            val uid = currentUser.value?.id ?: ""
            val list = repository.listConsoleSites(uid)
            _consoleSites.value = list
            if (_selectedConsoleDomain.value == null && list.isNotEmpty()) {
                _selectedConsoleDomain.value = list.first().domain
                loadConsoleAnalytics(list.first().domain, 28)
            }
            _consoleBusy.value = false
        }
    }

    fun addConsoleSite(domain: String) {
        viewModelScope.launch {
            val user = currentUser.value
            if (user == null) {
                _consoleMessage.value = "Sign in with Orbit to add and verify domains."
                return@launch
            }
            _consoleBusy.value = true
            val res = repository.addConsoleSite(domain, user.id, user.email)
            _consoleMessage.value = res.fold(
                onSuccess = { site ->
                    _selectedConsoleDomain.value = site.domain
                    loadConsoleSites()
                    "Added ${site.domain}. Complete verification below."
                },
                onFailure = { it.message ?: "Could not add domain" }
            )
            _consoleBusy.value = false
        }
    }

    fun verifyConsoleSite(siteId: String, method: String) {
        viewModelScope.launch {
            _consoleBusy.value = true
            val res = repository.verifyConsoleSite(siteId, method)
            _consoleMessage.value = res.fold(
                onSuccess = {
                    loadConsoleSites()
                    "Domain ${it.domain} verified!"
                },
                onFailure = { it.message ?: "Verification failed" }
            )
            _consoleBusy.value = false
        }
    }

    fun selectConsoleDomain(domain: String, days: Int = 28) {
        _selectedConsoleDomain.value = domain
        loadConsoleAnalytics(domain, days)
    }

    fun loadConsoleAnalytics(domain: String, days: Int = 28) {
        viewModelScope.launch {
            _consoleAnalytics.value = repository.fetchConsoleAnalytics(domain, days)
        }
    }

    fun requestConsoleCrawl(domain: String, url: String, sitemapUrl: String = "") {
        viewModelScope.launch {
            _consoleBusy.value = true
            val res = repository.requestConsoleCrawl(domain, url, sitemapUrl)
            _consoleMessage.value = res.fold(onSuccess = { it }, onFailure = { it.message ?: "Crawl queue failed" })
            _consoleBusy.value = false
        }
    }

    fun auditConsolePage(url: String) {
        viewModelScope.launch {
            _consoleBusy.value = true
            val res = repository.auditConsolePage(url)
            res.fold(
                onSuccess = {
                    _consoleAudit.value = it
                    _consoleMessage.value = "Audit complete: HTTP ${it.httpStatus} (${it.ttfbMs} ms)"
                },
                onFailure = {
                    _consoleMessage.value = it.message ?: "Audit failed"
                }
            )
            _consoleBusy.value = false
        }
    }

    fun loadModerationQueue() {
        viewModelScope.launch {
            _moderationQueue.value = repository.fetchModerationQueue()
        }
    }

    fun moderatePersona(personId: String, action: String) {
        viewModelScope.launch {
            if (repository.moderatePersona(personId, action)) {
                _consoleMessage.value = "Moderation status updated: $action"
                loadModerationQueue()
                loadPersonas()
            }
        }
    }

    fun loadTrends() {
        viewModelScope.launch {
            _trendsSummary.value = repository.fetchTrends()
            _indexSummary.value = repository.fetchIndexSummary()
        }
    }

    fun loadIndexSummary() {
        viewModelScope.launch {
            _indexSummary.value = repository.fetchIndexSummary()
        }
    }

    fun runAiAuditOnConsolePage(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _consoleBusy.value = true
            val res = repository.aiAuditConsolePage(url)
            res.fold(
                onSuccess = { _consoleAiAuditAdvice.value = it },
                onFailure = { _consoleMessage.value = it.message ?: "AI SEO audit failed" }
            )
            _consoleBusy.value = false
        }
    }

    fun summarizeBrowserPage(url: String, title: String, excerpt: String, question: String? = null) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _pageSummaryBusy.value = true
            val res = repository.summarizeBrowserPage(url, title, excerpt, question)
            _pageSummaryResult.value = res.getOrElse {
                "Unable to analyze page right now: ${it.message}\n\nAnswered by Dino"
            }
            _pageSummaryBusy.value = false
        }
    }

    fun clearPageSummary() {
        _pageSummaryResult.value = null
    }

    fun clearConsoleMessage() {
        _consoleMessage.value = null
    }

    fun runSelectionAiTool(
        selectedText: String,
        action: String,
        targetLanguage: String = "Hindi",
        customQuestion: String = "",
        pageTitle: String = "",
        pageUrl: String = ""
    ) {
        if (selectedText.isBlank()) return
        viewModelScope.launch {
            _selectionAiToolBusy.value = true
            val res = repository.runTextSelectionAiTool(
                selectedText = selectedText,
                action = action,
                targetLanguage = targetLanguage,
                customQuestion = customQuestion,
                pageTitle = pageTitle,
                pageUrl = pageUrl
            )
            _selectionAiToolResult.value = res.getOrElse {
                "Unable to process selected text: ${it.message}\n\nAnswered by Dino"
            }
            _selectionAiToolBusy.value = false
        }
    }

    fun clearSelectionAiToolResult() {
        _selectionAiToolResult.value = null
    }

    // ==========================================
    // DEEP RESEARCH PROJECTS & PDF GENERATOR
    // ==========================================

    fun createResearchProject(name: String, topicOrWhy: String = ""): ResearchProject {
        val cleanName = name.trim().ifBlank { "Untitled Research" }
        val now = System.currentTimeMillis()
        val proj = ResearchProject(
            id = "proj_${UUID.randomUUID().toString().take(10)}",
            name = cleanName,
            topicOrWhy = topicOrWhy.trim(),
            createdAt = now,
            updatedAt = now
        )
        val updated = listOf(proj) + _researchProjects.value
        _researchProjects.value = updated
        _activeResearchProjectId.value = proj.id
        researchProjectsManager.saveProjects(updated)
        _projectMessage.value = "Created Deep Research project \"$cleanName\""
        return proj
    }

    fun selectResearchProject(projectId: String) {
        _activeResearchProjectId.value = projectId
    }

    fun deleteResearchProject(projectId: String) {
        val updated = _researchProjects.value.filterNot { it.id == projectId }
        _researchProjects.value = updated
        if (_activeResearchProjectId.value == projectId) {
            _activeResearchProjectId.value = updated.firstOrNull()?.id
        }
        researchProjectsManager.saveProjects(updated)
        _projectMessage.value = "Project deleted"
    }

    fun updateResearchProjectTopicOrWhy(projectId: String, topicOrWhy: String) {
        val now = System.currentTimeMillis()
        val updated = _researchProjects.value.map { p ->
            if (p.id == projectId) p.copy(topicOrWhy = topicOrWhy, updatedAt = now) else p
        }
        _researchProjects.value = updated
        researchProjectsManager.saveProjects(updated)
    }

    fun addEvidenceToProject(
        projectId: String,
        type: ResearchEvidenceType,
        title: String,
        url: String,
        content: String
    ) {
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) {
            _projectMessage.value = "Nothing to add — content was empty."
            return
        }
        val now = System.currentTimeMillis()
        val item = ResearchEvidenceItem(
            id = "ev_${UUID.randomUUID().toString().take(10)}",
            type = type,
            title = title.trim().ifBlank { url.ifBlank { "Web Source" } },
            url = url.trim(),
            content = cleanContent.take(12000),
            addedAt = now
        )
        val updated = _researchProjects.value.map { p ->
            if (p.id == projectId) {
                p.copy(items = p.items + item, updatedAt = now)
            } else p
        }.sortedByDescending { it.updatedAt }
        _researchProjects.value = updated
        _activeResearchProjectId.value = projectId
        researchProjectsManager.saveProjects(updated)
        val kindLabel = when (type) {
            ResearchEvidenceType.FULL_SITE -> "Full site"
            ResearchEvidenceType.SELECTED_TEXT -> "Selected text"
            ResearchEvidenceType.NOTE -> "Note"
        }
        _projectMessage.value = "$kindLabel added to Deep Research project"
    }

    fun removeEvidenceFromProject(projectId: String, itemId: String) {
        val now = System.currentTimeMillis()
        val updated = _researchProjects.value.map { p ->
            if (p.id == projectId) p.copy(items = p.items.filterNot { it.id == itemId }, updatedAt = now) else p
        }
        _researchProjects.value = updated
        researchProjectsManager.saveProjects(updated)
    }

    fun generateProjectReportAndPdf(projectId: String, extraTopicOrWhy: String = "") {
        val target = _researchProjects.value.firstOrNull { it.id == projectId } ?: return
        if (target.items.isEmpty() && extraTopicOrWhy.isBlank() && target.topicOrWhy.isBlank()) {
            _projectMessage.value = "Add websites, quotes, or a research question first."
            return
        }
        viewModelScope.launch {
            _projectSynthesisBusy.value = true
            val effectiveTopic = extraTopicOrWhy.trim().ifBlank { target.topicOrWhy }
            val updatedInputProj = target.copy(topicOrWhy = effectiveTopic)
            val mdRes = repository.synthesizeProjectResearchReport(updatedInputProj, effectiveTopic)
            val markdown = mdRes.getOrElse {
                "# ${target.name}\n\nUnable to synthesize online; generated local summary from ${target.items.size} sources.\n\nAnswered by Dino"
            }
            val readyProj = updatedInputProj.copy(
                generatedReportMarkdown = markdown,
                updatedAt = System.currentTimeMillis()
            )
            val pdfFile = runCatching { researchProjectsManager.generateProjectPdf(readyProj) }.getOrNull()
            val finalProj = readyProj.copy(generatedPdfPath = pdfFile?.absolutePath.orEmpty())
            val newList = _researchProjects.value.map { if (it.id == projectId) finalProj else it }
                .sortedByDescending { it.updatedAt }
            _researchProjects.value = newList
            researchProjectsManager.saveProjects(newList)
            _projectSynthesisBusy.value = false
            _projectMessage.value = if (pdfFile != null) {
                "Deep Research Report & PDF ready (${pdfFile.name})"
            } else {
                "Report generated (PDF rendering unavailable)"
            }
        }
    }

    fun getProjectPdfFile(project: ResearchProject) = researchProjectsManager.getPdfFileForProject(project)

    fun renderProjectPdfBitmaps(project: ResearchProject, onReady: (List<android.graphics.Bitmap>) -> Unit) {
        val file = researchProjectsManager.getPdfFileForProject(project)
        if (file == null) {
            onReady(emptyList())
            return
        }
        viewModelScope.launch {
            val pages = researchProjectsManager.renderPdfPagesToBitmaps(file)
            onReady(pages)
        }
    }

    fun downloadProjectPdf(project: ResearchProject, onResult: (Result<String>) -> Unit) {
        val file = researchProjectsManager.getPdfFileForProject(project)
        if (file == null) {
            onResult(Result.failure(IllegalStateException("Generate the report PDF first.")))
            return
        }
        viewModelScope.launch {
            val res = researchProjectsManager.savePdfToDownloads(file, project.name)
            onResult(res)
        }
    }

    fun clearProjectMessage() {
        _projectMessage.value = null
    }

    private fun ChatMessageEntity.toDomain(): AiChatMessage {
        val citList = mutableListOf<AiCitation>()
        runCatching {
            val arr = JSONArray(citationsJson)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                citList.add(
                    AiCitation(
                        title = o.optString("title", ""),
                        url = o.optString("url", ""),
                        domain = o.optString("domain", ""),
                        faviconUrl = o.optString("faviconUrl", "")
                    )
                )
            }
        }
        val fuList = mutableListOf<String>()
        runCatching {
            val arr = JSONArray(followUpsJson)
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotBlank()) fuList.add(s)
            }
        }
        return AiChatMessage(
            id = id,
            sessionId = sessionId,
            role = role,
            content = content,
            citations = citList,
            followUps = fuList,
            createdAt = createdAt
        )
    }

    private fun encodeCitations(list: List<AiCitation>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("title", c.title)
                put("url", c.url)
                put("domain", c.domain)
                put("faviconUrl", c.faviconUrl)
            })
        }
        return arr.toString()
    }

    private fun encodeFollowUps(list: List<String>): String = JSONArray(list).toString()
}

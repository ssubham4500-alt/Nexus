package com.example

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nexus.model.Screen
import com.example.nexus.model.SearchDocument
import com.example.nexus.ui.components.NexusHeader
import com.example.nexus.ui.screens.AboutScreen
import com.example.nexus.ui.screens.AccountHandoffScreen
import com.example.nexus.ui.screens.AdminScreen
import com.example.nexus.ui.screens.AiModeScreen
import com.example.nexus.ui.screens.AuthScreen
import com.example.nexus.ui.screens.BookmarksScreen
import com.example.nexus.ui.screens.DeepResearchScreen
import com.example.nexus.ui.screens.HistoryScreen
import com.example.nexus.ui.screens.HomeScreen
import com.example.nexus.ui.screens.NexusSiteBrowserScreen
import com.example.nexus.ui.screens.NexusSitesScreen
import com.example.nexus.ui.screens.ProfileScreen
import com.example.nexus.ui.screens.ResultsScreen
import com.example.nexus.ui.screens.SettingsScreen
import com.example.nexus.ui.screens.SubmitScreen
import com.example.nexus.viewmodel.NexusViewModel
import com.example.nexus.widgets.WidgetIntentHelper
import com.example.ui.theme.LiquidGlassBackdrop
import com.example.ui.theme.LocalAnimatedVisibilityScope
import com.example.ui.theme.LocalSharedTransitionScope
import com.example.ui.theme.NexusTheme
import com.example.ui.theme.liquidGlassBackdropSource
import com.example.ui.theme.nexus3dScreenTransform
import com.example.ui.theme.rememberLiquidGlassBackdropHolder
import com.example.ui.theme.rememberReduceMotion

class MainActivity : ComponentActivity() {

    private val _latestIntent = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        _latestIntent.value = intent

        setContent {
            val vm: NexusViewModel = viewModel()
            val activeIntent by _latestIntent

            NexusAppRoot(
                viewModel = vm,
                incomingIntent = activeIntent,
                onIntentConsumed = {
                    _latestIntent.value = null
                },
                onOrbitHandoff = { handoffIntent ->
                    val caller = callingPackage
                        ?: callingActivity?.packageName
                        ?: handoffIntent.getStringExtra("client_id")
                    vm.handleIncomingHandoffIntent(this, handoffIntent, caller)
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        _latestIntent.value = intent
    }
}

@Composable
fun NexusAppRoot(
    viewModel: NexusViewModel,
    incomingIntent: Intent? = null,
    onIntentConsumed: () -> Unit = {},
    onOrbitHandoff: (Intent) -> Unit = {}
) {
    NexusTheme {
        NexusApp(
            viewModel = viewModel,
            incomingIntent = incomingIntent,
            onIntentConsumed = onIntentConsumed,
            onOrbitHandoff = onOrbitHandoff
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NexusApp(
    viewModel: NexusViewModel,
    incomingIntent: Intent? = null,
    onIntentConsumed: () -> Unit = {},
    onOrbitHandoff: (Intent) -> Unit = {}
) {
    val context = LocalContext.current
    val currentScreen by viewModel.currentScreen.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    val searchResponse by viewModel.searchResponse.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val isAiExpanded by viewModel.isAiOverviewExpanded.collectAsState()

    val submissions by viewModel.submissions.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val history by viewModel.history.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val adminMetrics by viewModel.adminMetrics.collectAsState()
    val submissionFeedback by viewModel.submissionFeedback.collectAsState()
    val apiKeyStatus by viewModel.apiKeyStatus.collectAsState()

    // Dino AI state
    val aiChatSessions by viewModel.aiChatSessions.collectAsState()
    val activeAiSessionId by viewModel.activeAiSessionId.collectAsState()
    val activeAiMessages by viewModel.activeAiMessages.collectAsState()
    val isAiStreaming by viewModel.isAiStreaming.collectAsState()
    val streamingAnswerText by viewModel.streamingAnswerText.collectAsState()
    val aiChatSearchQuery by viewModel.aiChatSearchQuery.collectAsState()
    val aiErrorMessage by viewModel.aiErrorMessage.collectAsState()
    val activeAiWebsiteContext by viewModel.activeAiWebsiteContext.collectAsState()
    val selectionAiToolBusy by viewModel.selectionAiToolBusy.collectAsState()
    val selectionAiToolResult by viewModel.selectionAiToolResult.collectAsState()
    val researchProjects by viewModel.researchProjects.collectAsState()
    val activeResearchProjectId by viewModel.activeResearchProjectId.collectAsState()

    // In-App Browser, Persona & Console states
    val browserUrl by viewModel.browserUrl.collectAsState()
    val browserCanGoBack by viewModel.browserCanGoBack.collectAsState()
    val browserCanGoForward by viewModel.browserCanGoForward.collectAsState()
    val browserReloadNonce by viewModel.browserReloadNonce.collectAsState()
    val personasList by viewModel.personasList.collectAsState()
    val personaSuggestions by viewModel.personaSuggestions.collectAsState()
    val personaBusy by viewModel.personaBusy.collectAsState()
    val personaMessage by viewModel.personaMessage.collectAsState()
    val pendingPersonaClaimName by viewModel.pendingPersonaClaimName.collectAsState()
    val consoleSites by viewModel.consoleSites.collectAsState()
    val selectedConsoleDomain by viewModel.selectedConsoleDomain.collectAsState()
    val consoleAnalytics by viewModel.consoleAnalytics.collectAsState()
    val consoleAudit by viewModel.consoleAudit.collectAsState()
    val moderationQueue by viewModel.moderationQueue.collectAsState()
    val trendsSummary by viewModel.trendsSummary.collectAsState()
    val consoleBusy by viewModel.consoleBusy.collectAsState()
    val consoleMessage by viewModel.consoleMessage.collectAsState()
    val indexSummary by viewModel.indexSummary.collectAsState()
    val consoleAiAuditAdvice by viewModel.consoleAiAuditAdvice.collectAsState()
    val pageSummaryResult by viewModel.pageSummaryResult.collectAsState()
    val pageSummaryBusy by viewModel.pageSummaryBusy.collectAsState()

    // Collapsing global header progress on ResultsScreen
    var resultsHeaderCollapseFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(currentScreen, isSearching) {
        if (currentScreen != Screen.RESULTS || isSearching) {
            resultsHeaderCollapseFraction = 0f
        }
    }

    // Voice recognition without RECORD_AUDIO permission via system RecognizerIntent
    var routeVoiceToAiMode by remember { mutableStateOf(false) }
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                if (routeVoiceToAiMode) {
                    if (currentScreen == Screen.AI_MODE) {
                        viewModel.sendAiModeMessage(spoken)
                    } else {
                        viewModel.openAiMode(spoken)
                    }
                } else {
                    viewModel.executeSearch(spoken)
                }
            }
        }
    }

    fun launchVoiceSearch(forAiMode: Boolean) {
        routeVoiceToAiMode = forAiMode
        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (forAiMode) "Ask Dino AI" else "Search NEXUS"
            )
        }
        try {
            voiceLauncher.launch(speechIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "Voice recognition unavailable on this device",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Handle widget intents and Orbit Connect SSO handoff intents
    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val action = intent.action
        when {
            action == "com.orbitconnect.action.AUTHENTICATE" || intent.hasExtra("code_challenge") -> {
                onOrbitHandoff(intent)
            }
            action == WidgetIntentHelper.ACTION_WIDGET_SEARCH -> {
                viewModel.navigateTo(Screen.HOME)
            }
            action == WidgetIntentHelper.ACTION_WIDGET_AI_MODE -> {
                viewModel.openAiMode(null)
            }
            action == WidgetIntentHelper.ACTION_WIDGET_VOICE -> {
                launchVoiceSearch(forAiMode = false)
            }
            action == WidgetIntentHelper.ACTION_WIDGET_DEEP_RESEARCH -> {
                viewModel.navigateTo(Screen.DEEP_RESEARCH)
            }
            action == WidgetIntentHelper.ACTION_WIDGET_SAVED -> {
                viewModel.navigateTo(Screen.BOOKMARKS)
            }
            action == WidgetIntentHelper.ACTION_WIDGET_RECENTS -> {
                viewModel.navigateTo(Screen.HISTORY)
            }
            action == WidgetIntentHelper.ACTION_WIDGET_QUERY -> {
                val widgetQuery = intent.getStringExtra(WidgetIntentHelper.EXTRA_WIDGET_QUERY)
                if (!widgetQuery.isNullOrBlank()) {
                    viewModel.executeSearch(widgetQuery)
                } else {
                    viewModel.navigateTo(Screen.HOME)
                }
            }
            action == Intent.ACTION_WEB_SEARCH -> {
                val webQuery = intent.getStringExtra(SearchManager.QUERY)?.trim()
                if (!webQuery.isNullOrBlank()) {
                    viewModel.onQueryChanged(webQuery)
                    viewModel.executeSearch(webQuery)
                } else {
                    viewModel.navigateTo(Screen.HOME)
                }
            }
            action == Intent.ACTION_VIEW -> {
                val data = intent.data
                val scheme = data?.scheme?.lowercase()
                val host = data?.host?.lowercase()
                val path = data?.path?.lowercase().orEmpty()
                val isNexusSearchLink =
                    (scheme == "nexus" && (host == "search" || path.startsWith("/search"))) ||
                        ((scheme == "https" || scheme == "http") &&
                            host == "search.shivonex.com" &&
                            (path.isBlank() || path == "/" || path.startsWith("/search")))
                if (isNexusSearchLink && data != null) {
                    val q = (data.getQueryParameter("q")
                        ?: data.getQueryParameter("query")
                        ?: data.getQueryParameter("s"))?.trim().orEmpty()
                    val rawCat = data.getQueryParameter("category")
                        ?: data.getQueryParameter("tab")
                    val normalizedCat = when (rawCat?.trim()?.lowercase()) {
                        "images", "image", "img" -> "Images"
                        "videos", "video", "vid" -> "Videos"
                        "news" -> "News"
                        "web" -> "Web"
                        else -> "All"
                    }
                    val safeParam = data.getQueryParameter("safe")?.trim()?.lowercase()
                    val safeOverride: Boolean? = when (safeParam) {
                        "0", "off", "false" -> false
                        "1", "on", "true", "strict" -> true
                        else -> null
                    }
                    if (q.isNotBlank()) {
                        viewModel.onQueryChanged(q)
                        viewModel.executeSearch(
                            query = q,
                            category = normalizedCat,
                            safeImageOverride = safeOverride
                        )
                    } else {
                        viewModel.navigateTo(Screen.HOME)
                    }
                }
            }
        }
        onIntentConsumed()
    }

    BackHandler(enabled = currentScreen != Screen.HOME) {
        viewModel.navigateBack()
    }

    val backdropHolder = rememberLiquidGlassBackdropHolder()

    LiquidGlassBackdrop(
        holder = backdropHolder,
        showAmbientBlobs = true,
        modifier = Modifier.fillMaxSize()
    ) {
        SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                // Layer 1: Edge-to-Edge Screens captured into `content` backdrop so floating glass bars refract real content
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidGlassBackdropSource(backdropHolder.content)
                ) {
                    val screenModifier = Modifier.fillMaxSize()

                    val reduceMotion = rememberReduceMotion()
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = nexus3dScreenTransform(reduceMotion),
                        label = "nexusScreenNav"
                    ) { screen ->
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            when (screen) {
                                Screen.HOME -> {
                                    HomeScreen(
                                        query = searchQuery,
                                        activeCategory = categoryFilter,
                                        suggestions = suggestions,
                                        recentHistory = history,
                                        bookmarksCount = bookmarks.size,
                                        onQueryChange = { viewModel.onQueryChanged(it) },
                                        onCategoryChange = { viewModel.onCategorySelected(it) },
                                        onSearch = { customQuery ->
                                            viewModel.submitSearchOrNavigate(customQuery ?: searchQuery)
                                        },
                                        onNavigate = { viewModel.navigateTo(it) },
                                        onOpenAiMode = { initialPrompt ->
                                            viewModel.openAiMode(initialPrompt)
                                        },
                                        onVoiceSearch = { launchVoiceSearch(forAiMode = false) },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.RESULTS -> {
                                    ResultsScreen(
                                        query = searchQuery,
                                        activeCategory = categoryFilter,
                                        response = searchResponse,
                                        isSearching = isSearching,
                                        isLoadingMore = isLoadingMore,
                                        isAiExpanded = isAiExpanded,
                                        headerCollapseFraction = resultsHeaderCollapseFraction,
                                        onHeaderCollapseFractionChange = {
                                            resultsHeaderCollapseFraction = it
                                        },
                                        onQueryChange = { viewModel.onQueryChanged(it) },
                                        onSearch = { customQuery ->
                                            viewModel.submitSearchOrNavigate(customQuery ?: searchQuery)
                                        },
                                        onCategoryChange = { viewModel.onCategorySelected(it) },
                                        onToggleAi = { viewModel.toggleAiOverviewExpanded() },
                                        onToggleAdultSafeFilter = { enabled ->
                                            viewModel.toggleAdultSafeImageFilter(enabled)
                                        },
                                        onLoadMore = { viewModel.loadMoreResults() },
                                        isBookmarked = { viewModel.isBookmarked(it) },
                                        onToggleBookmark = { viewModel.toggleBookmark(it) },
                                        onGoHome = { viewModel.navigateTo(Screen.HOME) },
                                        onAskAiMode = { prompt -> viewModel.openAiMode(prompt) },
                                        onVoiceSearch = { launchVoiceSearch(forAiMode = false) },
                                        onResultClick = { url -> viewModel.onResultClicked(url) },
                                        onOpenUrl = { url -> viewModel.openInAppUrl(url) },
                                        onClaimOrEditPerson = { name -> viewModel.openPersonalitySiteForClaim(name) },
                                        onReportPersonError = { person, reason ->
                                            viewModel.submitPersonaReport(person.id, "CORRECTION", reason)
                                        },
                                        canEditPerson = { person -> viewModel.canEditPersona(person) },
                                        onVerifyPersonBadge = { pid, site, cb ->
                                            viewModel.verifyPersonaBadge(pid, site, cb)
                                        },
                                        onNavigate = { target -> viewModel.navigateTo(target) },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.AI_MODE -> {
                                    AiModeScreen(
                                        sessions = aiChatSessions,
                                        activeSessionId = activeAiSessionId,
                                        messages = activeAiMessages,
                                        isStreaming = isAiStreaming,
                                        streamingAnswerText = streamingAnswerText,
                                        chatSearchQuery = aiChatSearchQuery,
                                        currentUser = currentUser,
                                        errorMessage = aiErrorMessage,
                                        websiteContext = activeAiWebsiteContext,
                                        onClearWebsiteContext = { viewModel.clearActiveAiWebsiteContext() },
                                        onRetry = { viewModel.retryLastAiMessage() },
                                        onBack = { viewModel.navigateBack() },
                                        onStartNewChat = { viewModel.startNewAiChat() },
                                        onSelectSession = { viewModel.selectAiChatSession(it) },
                                        onSendMessage = { viewModel.sendAiModeMessage(it) },
                                        onRenameSession = { id, title ->
                                            viewModel.renameAiChatSession(id, title)
                                        },
                                        onDeleteSession = { viewModel.deleteAiChatSession(it) },
                                        onChatSearchQueryChange = {
                                            viewModel.updateAiChatSearchQuery(it)
                                        },
                                        onVoiceInput = { launchVoiceSearch(forAiMode = true) },
                                        onOpenAuth = { viewModel.navigateTo(Screen.AUTH) },
                                        onOpenUrl = { url -> viewModel.openInAppUrl(url) },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.DEEP_RESEARCH -> {
                                    DeepResearchScreen(
                                        viewModel = viewModel,
                                        modifier = screenModifier
                                    )
                                }
                                Screen.ACCOUNT_HANDOFF -> {
                                    AccountHandoffScreen(
                                        viewModel = viewModel,
                                        modifier = screenModifier
                                    )
                                }
                                Screen.AUTH -> {
                                    AuthScreen(
                                        viewModel = viewModel,
                                        modifier = screenModifier
                                    )
                                }
                                Screen.PROFILE -> {
                                    ProfileScreen(
                                        viewModel = viewModel,
                                        modifier = screenModifier
                                    )
                                }
                                Screen.BOOKMARKS -> {
                                    BookmarksScreen(
                                        bookmarks = bookmarks,
                                        onRemoveBookmark = {
                                            viewModel.toggleBookmark(
                                                SearchDocument(
                                                    id = "",
                                                    url = it,
                                                    title = "",
                                                    snippet = "",
                                                    domain = ""
                                                )
                                            )
                                        },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.HISTORY -> {
                                    HistoryScreen(
                                        history = history,
                                        isHistoryEnabled = userProfile.saveHistory,
                                        onQueryClick = { query ->
                                            viewModel.onQueryChanged(query)
                                            viewModel.executeSearch(query)
                                        },
                                        onDeleteItem = { id -> viewModel.deleteHistoryItem(id) },
                                        onClearAll = { viewModel.clearSearchHistory() },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.SUBMIT -> {
                                    SubmitScreen(
                                        submissions = submissions,
                                        feedbackMessage = submissionFeedback,
                                        onSubmit = { url, sitemap, desc ->
                                            viewModel.submitWebsite(url, sitemap, desc)
                                        },
                                        onClearFeedback = { viewModel.clearSubmissionFeedback() },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.ADMIN -> {
                                    AdminScreen(
                                        metrics = adminMetrics,
                                        crawlerDiagnostics = com.example.nexus.model.CrawlerDiagnostics(),
                                        onRefreshDiagnostics = { },
                                        onPauseCrawler = { viewModel.pauseCrawler() },
                                        onResumeCrawler = { viewModel.resumeCrawler() },
                                        onSeedCrawler = { },
                                        onTriggerReindex = { },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.SETTINGS -> {
                                    SettingsScreen(
                                        profile = userProfile,
                                        apiKeyStatus = apiKeyStatus,
                                        onSaveSettings = { _, safeSearch, saveHistory, aiSummary, _, _, backendUrl ->
                                            viewModel.updateSettings(
                                                themeMode = "LIGHT",
                                                safeSearch = safeSearch,
                                                saveHistory = saveHistory,
                                                aiSummaryEnabled = aiSummary,
                                                backendBaseUrl = backendUrl
                                            )
                                        },
                                        onGenerateApiKey = { viewModel.generateApiKey() },
                                        onClearAllHistory = { viewModel.clearSearchHistory() },
                                        currentUser = currentUser,
                                        personaSuggestions = personaSuggestions,
                                        onUpdateSuggestionStatus = { id, status ->
                                            viewModel.updatePersonaSuggestionStatus(id, status)
                                        },
                                        onDeleteSuggestion = { id ->
                                            viewModel.deletePersonaSuggestion(id)
                                        },
                                        onOpenSuggestedPerson = { personName ->
                                            viewModel.executeSearch(personName, "All")
                                        },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.ABOUT -> {
                                    AboutScreen(modifier = screenModifier)
                                }
                                Screen.NEXUS_SITES -> {
                                    NexusSitesScreen(
                                        currentUser = currentUser,
                                        onOpenSiteUrl = { url -> viewModel.openInAppUrl(url) },
                                        onOpenAuth = { viewModel.navigateTo(Screen.AUTH) },
                                        modifier = screenModifier
                                    )
                                }
                                Screen.IN_APP_BROWSER -> {
                                    NexusSiteBrowserScreen(
                                        url = browserUrl,
                                        canGoBack = browserCanGoBack,
                                        canGoForward = browserCanGoForward,
                                        reloadNonce = browserReloadNonce,
                                        currentUser = currentUser,
                                        personas = personasList,
                                        personaBusy = personaBusy,
                                        personaMessage = personaMessage,
                                        pendingClaimName = pendingPersonaClaimName,
                                        consoleSites = consoleSites,
                                        selectedConsoleDomain = selectedConsoleDomain,
                                        consoleAnalytics = consoleAnalytics,
                                        consoleAudit = consoleAudit,
                                        moderationQueue = moderationQueue,
                                        trendsSummary = trendsSummary,
                                        consoleBusy = consoleBusy,
                                        consoleMessage = consoleMessage,
                                        onNavigateUrl = { url -> viewModel.openInAppUrl(url) },
                                        onGoBack = { viewModel.navigateBack() },
                                        onGoForward = { viewModel.browserGoForward() },
                                        onReload = { viewModel.browserReload() },
                                        onCloseBrowser = { viewModel.navigateBack() },
                                        onClearPendingClaim = { viewModel.clearPendingPersonaClaim() },
                                        onLoadPersonas = { q, ownerOnly -> viewModel.loadPersonas(q, ownerOnly) },
                                        onUploadPhoto = { bytes, name, mime, cb ->
                                            viewModel.uploadPersonaPhotoBytes(bytes, name, mime, cb)
                                        },
                                        onSavePersona = { p, consent, cb ->
                                            viewModel.savePersonaProfile(p, consent, cb)
                                        },
                                        onVerifyPersonaWebsite = { pid, site, cb ->
                                            viewModel.verifyPersonaWebsite(pid, site, cb)
                                        },
                                        onSubmitPersonaReport = { pid, type, reason ->
                                            viewModel.submitPersonaReport(pid, type, reason)
                                        },
                                        onExportPersonaJson = { pid, cb ->
                                            viewModel.exportPersonaJson(pid, cb)
                                        },
                                        onDeletePersona = { pid -> viewModel.deletePersonaProfile(pid) },
                                        onLoadConsoleSites = { viewModel.loadConsoleSites() },
                                        onAddConsoleSite = { dom -> viewModel.addConsoleSite(dom) },
                                        onVerifyConsoleSite = { sid, method -> viewModel.verifyConsoleSite(sid, method) },
                                        onSelectConsoleDomain = { dom, days -> viewModel.selectConsoleDomain(dom, days) },
                                        onRequestConsoleCrawl = { dom, u, s -> viewModel.requestConsoleCrawl(dom, u, s) },
                                        onAuditConsolePage = { u -> viewModel.auditConsolePage(u) },
                                        onLoadModeration = { viewModel.loadModerationQueue() },
                                        onModeratePersona = { pid, act -> viewModel.moderatePersona(pid, act) },
                                        onLoadTrends = { viewModel.loadTrends() },
                                        onOpenAuth = { viewModel.navigateTo(Screen.AUTH) },
                                        onSearchInNexus = { q -> viewModel.executeSearch(q, "All") },
                                        indexSummary = indexSummary,
                                        consoleAiAuditAdvice = consoleAiAuditAdvice,
                                        pageSummaryResult = pageSummaryResult,
                                        pageSummaryBusy = pageSummaryBusy,
                                        onAssistPersonaBio = { person, cb -> viewModel.assistPersonaBio(person, cb) },
                                        onLoadIndexSummary = { viewModel.loadIndexSummary() },
                                        onRunConsoleAiAudit = { u -> viewModel.runAiAuditOnConsolePage(u) },
                                        onSummarizePage = { u, t, ex, q -> viewModel.summarizeBrowserPage(u, t, ex, q) },
                                        onClearPageSummary = { viewModel.clearPageSummary() },
                                        onContinueInDinoChat = { prompt -> viewModel.openAiMode(prompt) },
                                        onOpenDinoWithFullWebsite = { siteUrl, siteTitle, fullText ->
                                            viewModel.openAiModeWithWebsiteContext(siteUrl, siteTitle, fullText)
                                        },
                                        selectionAiBusy = selectionAiToolBusy,
                                        selectionAiResult = selectionAiToolResult,
                                        onRunSelectionAiTool = { sel, action, lang, customQ, title, siteUrl ->
                                            viewModel.runSelectionAiTool(sel, action, lang, customQ, title, siteUrl)
                                        },
                                        onClearSelectionAiResult = { viewModel.clearSelectionAiToolResult() },
                                        researchProjects = researchProjects,
                                        activeResearchProjectId = activeResearchProjectId,
                                        onCreateResearchProject = { name, topic ->
                                            viewModel.createResearchProject(name, topic)
                                        },
                                        onAddEvidenceToProject = { pid, evType, title, evUrl, content ->
                                            viewModel.addEvidenceToProject(pid, evType, title, evUrl, content)
                                        },
                                        onOpenDeepResearchScreen = { viewModel.navigateTo(Screen.DEEP_RESEARCH) },
                                        isBookmarked = viewModel.isBookmarked(browserUrl),
                                        onToggleBookmark = { bmUrl, bmTitle ->
                                            val dom = com.example.nexus.model.NexusSiteRegistry.extractHost(bmUrl).ifBlank { "web" }
                                            viewModel.toggleBookmark(
                                                SearchDocument(
                                                    id = "bm-${bmUrl.hashCode()}",
                                                    url = bmUrl,
                                                    canonicalUrl = bmUrl,
                                                    title = bmTitle.ifBlank { dom },
                                                    snippet = "",
                                                    domain = dom
                                                )
                                            )
                                        },
                                        canEditPersona = { person -> viewModel.canEditPersona(person) },
                                        isOwnedPersona = { person -> viewModel.isPersonaOwnedByCurrentUser(person) },
                                        onVerifyPersonaBadge = { pid, site, cb ->
                                            viewModel.verifyPersonaBadge(pid, site, cb)
                                        },
                                        modifier = screenModifier
                                    )
                                }
                            }
                        }
                    }
                }

                // Layer 2: Floating Real Liquid Glass Top Header (hides on AI_MODE and IN_APP_BROWSER, collapses on Results scroll)
                val activeCollapse = if (currentScreen == Screen.RESULTS) resultsHeaderCollapseFraction else 0f
                if (currentScreen != Screen.AI_MODE && currentScreen != Screen.IN_APP_BROWSER && activeCollapse < 0.98f) {
                    NexusHeader(
                        currentScreen = currentScreen,
                        userProfile = userProfile,
                        activeUser = currentUser,
                        onNavigate = { viewModel.navigateTo(it) },
                        onBack = { viewModel.navigateBack() },
                        onShowAuth = { viewModel.navigateTo(Screen.AUTH) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(10f)
                            .graphicsLayer {
                                alpha = (1f - activeCollapse * 1.15f).coerceIn(0f, 1f)
                                translationY = -activeCollapse * 180f
                            }
                    )
                }
            }
        }
    }
}

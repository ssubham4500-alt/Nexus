package com.example.nexus.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.auth.OrbitUser
import com.example.nexus.model.ConsoleAnalyticsReport
import com.example.nexus.model.ConsolePageAudit
import com.example.nexus.model.ConsoleSite
import com.example.nexus.model.IndexDatasetSummary
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.NexusSiteRegistry
import com.example.nexus.model.TrendsSummary
import com.example.research.ResearchEvidenceType
import com.example.research.ResearchProject
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassIconButton
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassRadius
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LiquidGlass
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.nexus.data.NexusDownloadManager
import com.example.nexus.ui.components.DownloadsBottomSheet
import com.example.ui.theme.Typography
import com.example.ui.theme.rememberNexusMultiColorBrush

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Safari/537.36"

private fun openInSecureCustomTab(context: Context, targetUrl: String) {
    val clean = targetUrl.trim()
    if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
        val extras = Bundle().apply {
            putBinder("android.support.customtabs.extra.SESSION", null)
            putInt("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFFFFFFFF.toInt())
            putBoolean("android.support.customtabs.extra.TITLE_VISIBILITY", true)
        }
        putExtras(extras)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(context, "Unable to open secure browser", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun toDesktopVariantUrl(rawUrl: String): String {
    return rawUrl
        .replace("://m.instagram.com", "://www.instagram.com", ignoreCase = true)
        .replace("://m.facebook.com", "://www.facebook.com", ignoreCase = true)
        .replace("://m.youtube.com", "://www.youtube.com", ignoreCase = true)
        .replace("://mobile.twitter.com", "://x.com", ignoreCase = true)
        .replace("://en.m.wikipedia.org", "://en.wikipedia.org", ignoreCase = true)
}

private fun desktopRequestHeaders(): Map<String, String> = mapOf(
    "Sec-CH-UA-Mobile" to "?0",
    "Sec-CH-UA-Platform" to "\"Windows\"",
    "Accept-Language" to "en-US,en;q=0.9"
)

private class NexusActionWebView(context: Context) : WebView(context) {
    var onAiToolsAction: (() -> Unit)? = null
    var onAddToDeepResearchAction: (() -> Unit)? = null
    var onPasteIntoEditableAction: (() -> Unit)? = null

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? {
        if (callback == null) return super.startActionMode(null, type)
        val aiId = 900101
        val drId = 900102
        val wrapped = object : ActionMode.Callback2() {
            override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
                val created = callback.onCreateActionMode(mode, menu)
                if (menu != null) {
                    menu.add(Menu.NONE, aiId, 0, "AI Tools").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                    menu.add(Menu.NONE, drId, 1, "+ Deep Research").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                }
                return created
            }

            override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean =
                callback.onPrepareActionMode(mode, menu)

            override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
                return when (item?.itemId) {
                    aiId -> {
                        onAiToolsAction?.invoke()
                        mode?.finish()
                        true
                    }
                    drId -> {
                        onAddToDeepResearchAction?.invoke()
                        mode?.finish()
                        true
                    }
                    else -> callback.onActionItemClicked(mode, item)
                }
            }

            override fun onDestroyActionMode(mode: ActionMode?) {
                callback.onDestroyActionMode(mode)
            }

            override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: android.graphics.Rect?) {
                if (callback is ActionMode.Callback2) {
                    callback.onGetContentRect(mode, view, outRect)
                } else {
                    super.onGetContentRect(mode, view, outRect)
                }
            }
        }
        return super.startActionMode(wrapped, type)
    }
}

private class WebSelectionJsBridge(
    private val mainHandler: Handler,
    private val onSelectionUpdate: (selectedText: String, isEditable: Boolean) -> Unit,
    private val onPasskeyRequested: (pageUrl: String) -> Unit,
    private val onBlankPageDetected: (pageUrl: String) -> Unit,
    private val onBlobDataReceived: (dataUrl: String, fileName: String, mimeType: String) -> Unit
) {
    @JavascriptInterface
    fun onSelectionChanged(text: String?, editable: Boolean) {
        mainHandler.post {
            onSelectionUpdate(text?.trim().orEmpty(), editable)
        }
    }

    @JavascriptInterface
    fun notifyPasskeyRequested(pageUrl: String?) {
        mainHandler.post {
            onPasskeyRequested(pageUrl?.trim().orEmpty())
        }
    }

    @JavascriptInterface
    fun notifyBlankPage(pageUrl: String?) {
        mainHandler.post {
            onBlankPageDetected(pageUrl?.trim().orEmpty())
        }
    }

    @JavascriptInterface
    fun saveBlobDownload(dataUrl: String?, fileName: String?, mimeType: String?) {
        if (dataUrl.isNullOrBlank()) return
        mainHandler.post {
            onBlobDataReceived(
                dataUrl,
                fileName?.ifBlank { "nexus_download" } ?: "nexus_download",
                mimeType?.ifBlank { "application/octet-stream" } ?: "application/octet-stream"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun NexusSiteBrowserScreen(
    url: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    reloadNonce: Int,
    currentUser: OrbitUser?,
    personas: List<KnowledgePanelPerson>,
    personaBusy: Boolean,
    personaMessage: String?,
    pendingClaimName: String?,
    consoleSites: List<ConsoleSite>,
    selectedConsoleDomain: String?,
    consoleAnalytics: ConsoleAnalyticsReport?,
    consoleAudit: ConsolePageAudit?,
    moderationQueue: Pair<List<KnowledgePanelPerson>, List<Triple<String, String, String>>>,
    trendsSummary: TrendsSummary?,
    consoleBusy: Boolean,
    consoleMessage: String?,
    onNavigateUrl: (String) -> Unit,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onReload: () -> Unit,
    onCloseBrowser: () -> Unit,
    onClearPendingClaim: () -> Unit,
    onLoadPersonas: (String, Boolean) -> Unit,
    onUploadPhoto: (ByteArray, String, String, (String?) -> Unit) -> Unit,
    onSavePersona: (KnowledgePanelPerson, Boolean, (Result<KnowledgePanelPerson>) -> Unit) -> Unit,
    onVerifyPersonaWebsite: (String, String, (Result<KnowledgePanelPerson>) -> Unit) -> Unit,
    onSubmitPersonaReport: (String, String, String) -> Unit,
    onExportPersonaJson: (String, (Result<String>) -> Unit) -> Unit,
    onDeletePersona: (String) -> Unit,
    onLoadConsoleSites: () -> Unit,
    onAddConsoleSite: (String) -> Unit,
    onVerifyConsoleSite: (String, String) -> Unit,
    onSelectConsoleDomain: (String, Int) -> Unit,
    onRequestConsoleCrawl: (String, String, String) -> Unit,
    onAuditConsolePage: (String) -> Unit,
    onLoadModeration: () -> Unit,
    onModeratePersona: (String, String) -> Unit,
    onLoadTrends: () -> Unit,
    onOpenAuth: () -> Unit,
    onSearchInNexus: (String) -> Unit,
    indexSummary: IndexDatasetSummary? = null,
    consoleAiAuditAdvice: String? = null,
    pageSummaryResult: String? = null,
    pageSummaryBusy: Boolean = false,
    onAssistPersonaBio: (KnowledgePanelPerson, (Result<String>) -> Unit) -> Unit = { _, _ -> },
    onLoadIndexSummary: () -> Unit = {},
    onRunConsoleAiAudit: (String) -> Unit = {},
    onSummarizePage: (String, String, String, String?) -> Unit = { _, _, _, _ -> },
    onClearPageSummary: () -> Unit = {},
    onContinueInDinoChat: (String) -> Unit = {},
    // New integrated WebView -> Dino Chat / AI Tools / Deep Research callbacks
    onOpenDinoWithFullWebsite: (url: String, title: String, fullPageText: String) -> Unit = { _, _, _ -> },
    selectionAiBusy: Boolean = false,
    selectionAiResult: String? = null,
    onRunSelectionAiTool: (selectedText: String, action: String, targetLanguage: String, customQuestion: String, pageTitle: String, pageUrl: String) -> Unit = { _, _, _, _, _, _ -> },
    onClearSelectionAiResult: () -> Unit = {},
    researchProjects: List<ResearchProject> = emptyList(),
    activeResearchProjectId: String? = null,
    onCreateResearchProject: (name: String, topicOrWhy: String) -> ResearchProject = { n, t -> ResearchProject(name = n, topicOrWhy = t) },
    onAddEvidenceToProject: (projectId: String, type: ResearchEvidenceType, title: String, url: String, content: String) -> Unit = { _, _, _, _, _ -> },
    onOpenDeepResearchScreen: () -> Unit = {},
    isBookmarked: Boolean = false,
    onToggleBookmark: (url: String, title: String) -> Unit = { _, _ -> },
    canEditPersona: (KnowledgePanelPerson) -> Boolean = { false },
    isOwnedPersona: (KnowledgePanelPerson) -> Boolean = { false },
    onVerifyPersonaBadge: (String, String, (Result<KnowledgePanelPerson>) -> Unit) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    val resolvedSite = remember(url) { NexusSiteRegistry.resolve(url) }
    var addressInput by remember(url) { mutableStateOf(url) }
    var webTitle by remember(url) { mutableStateOf(resolvedSite?.title ?: NexusSiteRegistry.extractHost(url)) }
    var webLoading by remember(url) { mutableStateOf(resolvedSite == null) }
    var webViewRef by remember { mutableStateOf<NexusActionWebView?>(null) }
    var lastLoadedComposeUrl by remember { mutableStateOf("") }
    var webProgress by remember { mutableIntStateOf(0) }

    // Chrome-style 3-dot Menu + Desktop Mode + Zoom + Find in Page + Downloads + Passkey recovery
    var overflowExpanded by remember { mutableStateOf(false) }
    var desktopSiteMode by remember { mutableStateOf(false) }
    var findInPageVisible by remember { mutableStateOf(false) }
    var findInPageQuery by remember { mutableStateOf("") }
    var findMatchCounter by remember { mutableStateOf("") }
    var downloadsSheetVisible by remember { mutableStateOf(false) }
    var passkeyBannerUrl by remember { mutableStateOf<String?>(null) }
    var pageErrorBanner by remember { mutableStateOf<String?>(null) }
    var longPressTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // (url, isImage)
    var fullscreenVideoView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewRecreationKey by remember { mutableIntStateOf(0) }
    val downloadHistory by NexusDownloadManager.downloads.collectAsState()

    val isDarkMediaRoute = remember(addressInput, desktopSiteMode) {
        val low = addressInput.lowercase()
        !desktopSiteMode && (low.contains("instagram.com/stories") || low.contains("instagram.com/reel"))
    }

    LaunchedEffect(Unit) {
        NexusDownloadManager.ensureLoaded(context)
        NexusDownloadManager.ensureNotificationChannel(context)
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(context, "Download notifications enabled", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NexusDownloadManager.hasNotificationPermission(context)
        ) {
            runCatching { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    // WebView selection floating quick-action bar
    var selectedPageText by remember(url) { mutableStateOf("") }
    var isSelectionEditable by remember(url) { mutableStateOf(false) }

    // AI Tools Sheet state
    var aiToolsSheetText by remember { mutableStateOf<String?>(null) }
    var aiToolsLanguage by remember { mutableStateOf("Hindi") }
    var aiToolsCustomQ by remember { mutableStateOf("") }

    // Deep Research Picker Sheet state (type, title, url, content)
    var pendingResearchCapture by remember { mutableStateOf<Pair<ResearchEvidenceType, Triple<String, String, String>>?>(null) }
    var newProjectName by remember { mutableStateOf("") }
    var newProjectTopic by remember { mutableStateOf("") }

    fun unescapeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        val inner = raw.trim().removeSurrounding("\"")
        return inner
            .replace("\\\\n", "\n")
            .replace("\\n", "\n")
            .replace("\\t", " ")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .trim()
    }

    fun extractFullPageText(onExtracted: (String) -> Unit) {
        val wv = webViewRef
        if (resolvedSite == null && wv != null) {
            runCatching {
                wv.evaluateJavascript(
                    "(function(){var t=(document.body&&document.body.innerText)?document.body.innerText:(document.documentElement?document.documentElement.innerText:'');return t.slice(0,14000);})()"
                ) { raw ->
                    onExtracted(unescapeJsString(raw))
                }
            }.onFailure {
                onExtracted("Page: $webTitle ($url)")
            }
        } else {
            val portalSummary = when (resolvedSite?.host) {
                NexusSiteRegistry.HOST_PERSONALITY -> buildString {
                    append("NEXUS Persona Portal (${personas.size} profiles).\n")
                    personas.take(10).forEach { p ->
                        append("- ${p.fullName} (${p.subtitle}): ${p.bio.take(180)}\n")
                    }
                }
                NexusSiteRegistry.HOST_CONSOLE ->
                    "NEXUS Search Console with ${consoleSites.size} domains and live search telemetry."
                else -> "Webpage $webTitle ($url)"
            }
            onExtracted(portalSummary)
        }
    }

    fun fetchCurrentSelectionAndDo(onGot: (String) -> Unit) {
        if (selectedPageText.isNotBlank()) {
            onGot(selectedPageText)
            return
        }
        val wv = webViewRef
        if (wv != null) {
            wv.evaluateJavascript("(window.getSelection ? window.getSelection().toString() : '')") { raw ->
                val sel = unescapeJsString(raw)
                if (sel.isNotBlank()) {
                    selectedPageText = sel
                    onGot(sel)
                } else {
                    Toast.makeText(context, "Select some text first", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun injectBrowserEnhancements(wv: WebView, isDesktop: Boolean, pageUrl: String) {
        val desktopFlag = if (isDesktop) "true" else "false"
        val isIgStory = !isDesktop && (
            pageUrl.contains("instagram.com/stories", ignoreCase = true) ||
                pageUrl.contains("instagram.com/reel", ignoreCase = true)
            )
        val isIgHost = pageUrl.contains("instagram.com", ignoreCase = true)
        val igStoryFlag = if (isIgStory) "true" else "false"
        val igHostFlag = if (isIgHost) "true" else "false"
        val js = """
            (function(){
              try {
                // 1. Desktop viewport override so pages truly render desktop width and allow pinch zoom-in/out
                var head = document.head || document.getElementsByTagName('head')[0];
                if ($desktopFlag && head) {
                  var vp = document.querySelector('meta[name="viewport"]');
                  if (!vp) {
                    vp = document.createElement('meta');
                    vp.name = 'viewport';
                    head.appendChild(vp);
                  }
                  vp.setAttribute('content', 'width=1280, initial-scale=0.32, minimum-scale=0.22, maximum-scale=5.0, user-scalable=yes');
                  var dStyle = document.getElementById('__nexus_desktop_css');
                  if (!dStyle) {
                    dStyle = document.createElement('style');
                    dStyle.id = '__nexus_desktop_css';
                    dStyle.textContent = 'html { min-width: 1200px !important; overflow-x: auto !important; touch-action: pan-x pan-y pinch-zoom !important; } body { min-width: 1200px !important; }';
                    head.appendChild(dStyle);
                  }
                } else {
                  var oldD = document.getElementById('__nexus_desktop_css');
                  if (oldD) oldD.remove();
                  // Allow pinch-zoom even when sites lock user-scalable=no
                  var mvp = document.querySelector('meta[name="viewport"]');
                  if (mvp && mvp.content && mvp.content.indexOf('user-scalable=no') !== -1) {
                    mvp.setAttribute('content', mvp.content.replace(/user-scalable=no/gi, 'user-scalable=yes').replace(/maximum-scale=1(\.0)?/gi, 'maximum-scale=5.0'));
                  }
                }

                // 2. Instagram Stories / Reels mobile fit fix (eliminates top clipping and bottom white gap)
                var igStyle = document.getElementById('__nexus_ig_story_css');
                if ($igStoryFlag && head) {
                  if (!igStyle) {
                    igStyle = document.createElement('style');
                    igStyle.id = '__nexus_ig_story_css';
                    igStyle.textContent =
                      'html, body { background: #000000 !important; height: 100% !important; max-height: 100% !important; width: 100% !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; }' +
                      '#mount_0_0, [id^="mount_0_"], section, main { max-height: 100% !important; height: 100% !important; background: #000000 !important; }' +
                      'div[role="dialog"], div[style*="100vh"] { height: 100% !important; max-height: 100% !important; top: 0 !important; bottom: 0 !important; }';
                    head.appendChild(igStyle);
                  }
                } else if (igStyle) {
                  igStyle.remove();
                }

                // 3. Intercept WebAuthn / Passkey / Fingerprint screen-lock failures inside WebView
                if (!window.__nexusWebAuthnHooked) {
                  window.__nexusWebAuthnHooked = true;
                  try {
                    if (navigator.credentials && navigator.credentials.get) {
                      var origGet = navigator.credentials.get.bind(navigator.credentials);
                      navigator.credentials.get = function(opts) {
                        if (opts && opts.publicKey) {
                          if (window.NexusSelBridge) window.NexusSelBridge.notifyPasskeyRequested(location.href);
                        }
                        return origGet(opts).catch(function(err) {
                          if (opts && opts.publicKey && window.NexusSelBridge) {
                            window.NexusSelBridge.notifyPasskeyRequested(location.href);
                          }
                          throw err;
                        });
                      };
                    }
                    if (navigator.credentials && navigator.credentials.create) {
                      var origCreate = navigator.credentials.create.bind(navigator.credentials);
                      navigator.credentials.create = function(opts) {
                        if (opts && opts.publicKey && window.NexusSelBridge) {
                          window.NexusSelBridge.notifyPasskeyRequested(location.href);
                        }
                        return origCreate(opts).catch(function(err) {
                          if (opts && opts.publicKey && window.NexusSelBridge) {
                            window.NexusSelBridge.notifyPasskeyRequested(location.href);
                          }
                          throw err;
                        });
                      };
                    }
                  } catch(e){}
                }

                // 4. Selection listener for Copy / Paste / Dino AI Tools / Deep Research
                if (!window.__nexusSelAttached) {
                  window.__nexusSelAttached = true;
                  var timer = null;
                  function notify(){
                    try{
                      var s = window.getSelection ? window.getSelection().toString() : '';
                      var ae = document.activeElement;
                      var ed = !!(ae && (ae.tagName==='INPUT' || ae.tagName==='TEXTAREA' || ae.isContentEditable));
                      if(window.NexusSelBridge) window.NexusSelBridge.onSelectionChanged(s || '', ed);
                    }catch(e){}
                  }
                  document.addEventListener('selectionchange', function(){
                    clearTimeout(timer);
                    timer = setTimeout(notify, 140);
                  });
                  document.addEventListener('focusin', function(){ setTimeout(notify, 80); });
                }

                // 5. Detect blank Instagram/SPA screen or fingerprint screen-lock warning text
                if ($igHostFlag) {
                  setTimeout(function(){
                    try {
                      var txt = (document.body && document.body.innerText) ? document.body.innerText.trim() : '';
                      var lowTxt = txt.toLowerCase();
                      if (lowTxt.indexOf('fingerprint') !== -1 && (lowTxt.indexOf('not connected') !== -1 || lowTxt.indexOf('screen lock') !== -1)) {
                        if (window.NexusSelBridge) window.NexusSelBridge.notifyPasskeyRequested(location.href);
                      } else if (txt.length === 0 && document.querySelectorAll('input,img,video').length === 0) {
                        if (window.NexusSelBridge) window.NexusSelBridge.notifyBlankPage(location.href);
                      }
                    } catch(e){}
                  }, 1800);
                }
              } catch(e){}
            })();
        """.trimIndent()
        runCatching { wv.evaluateJavascript(js, null) }
    }

    LaunchedEffect(reloadNonce) {
        if (reloadNonce > 0) {
            pageErrorBanner = null
            if (resolvedSite?.host == NexusSiteRegistry.HOST_PERSONALITY) {
                onLoadPersonas("", false)
            } else if (resolvedSite?.host == NexusSiteRegistry.HOST_CONSOLE) {
                onLoadConsoleSites()
                onLoadTrends()
            } else {
                val wv = webViewRef
                if (wv != null) {
                    if (desktopSiteMode) {
                        wv.loadUrl(toDesktopVariantUrl(wv.url ?: addressInput.ifBlank { url }), desktopRequestHeaders())
                    } else {
                        wv.reload()
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                fullscreenCallback?.onCustomViewHidden()
                webViewRef?.stopLoading()
                webViewRef?.removeJavascriptInterface("NexusSelBridge")
                webViewRef?.destroy()
                webViewRef = null
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDarkMediaRoute) Color.Black else Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("in_app_browser_screen")
    ) {
        // Liquid Glass Browser Chrome
        LiquidGlass(
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            useContentLayer = false,
            blurRadius = 22.dp,
            tintAlpha = 0.20f,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GlassIconButton(
                        onClick = {
                            if (resolvedSite == null && webViewRef?.canGoBack() == true) {
                                webViewRef?.goBack()
                            } else {
                                onGoBack()
                            }
                        },
                        size = 38.dp,
                        useContentLayer = false,
                        testTag = "browser_back_btn"
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (canGoBack || (resolvedSite == null && webViewRef?.canGoBack() == true)) colors.textPrimary else colors.textTertiary,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    GlassIconButton(
                        onClick = {
                            if (resolvedSite == null && webViewRef?.canGoForward() == true) {
                                webViewRef?.goForward()
                            } else {
                                onGoForward()
                            }
                        },
                        size = 38.dp,
                        useContentLayer = false,
                        testTag = "browser_forward_btn"
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Forward",
                            tint = if (canGoForward || (resolvedSite == null && webViewRef?.canGoForward() == true)) colors.textPrimary else colors.textTertiary,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = webTitle.ifBlank { "NEXUS Browser" },
                            style = Typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = NexusGoogleGreen, modifier = Modifier.size(10.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = (if (desktopSiteMode) "Desktop • " else "") + NexusSiteRegistry.extractHost(url).ifBlank { url },
                                style = Typography.labelSmall.copy(color = colors.textSecondary, fontSize = 10.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 1st Requirement: Clicking Dino AI directly adds the ENTIRE website to a Dino AI Chat!
                    GlassChip(
                        label = "Dino AI",
                        selected = false,
                        accentColor = NexusVibrantPurple,
                        onClick = {
                            extractFullPageText { fullText ->
                                Toast.makeText(context, "Adding entire page to Dino Chat...", Toast.LENGTH_SHORT).show()
                                onOpenDinoWithFullWebsite(url, webTitle.ifBlank { url }, fullText)
                            }
                        },
                        icon = {
                            Image(
                                painter = painterResource(id = R.drawable.dino_logo),
                                contentDescription = "Ask Dino AI about this website",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                            )
                        },
                        testTag = "browser_dino_ai_btn"
                    )

                    GlassIconButton(
                        onClick = onReload,
                        size = 38.dp,
                        useContentLayer = false,
                        testTag = "browser_reload_btn"
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = NexusGoogleBlue, modifier = Modifier.size(17.dp))
                    }

                    // 2nd Requirement: Chrome-style 3-Dot Overflow Menu
                    Box {
                        GlassIconButton(
                            onClick = { overflowExpanded = true },
                            size = 38.dp,
                            useContentLayer = false,
                            testTag = "browser_more_btn"
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More browser tools", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }

                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false },
                            containerColor = Color.White
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Desktop site", style = Typography.bodyMedium.copy(color = colors.textPrimary))
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Switch(
                                            checked = desktopSiteMode,
                                            onCheckedChange = null
                                        )
                                    }
                                },
                                leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null, tint = NexusGoogleBlue) },
                                onClick = {
                                    desktopSiteMode = !desktopSiteMode
                                    overflowExpanded = false
                                    pageErrorBanner = null
                                    webViewRef?.apply {
                                        val activeUrl = this.url?.takeIf { it.startsWith("http") } ?: addressInput.ifBlank { url }
                                        settings.userAgentString = if (desktopSiteMode) DESKTOP_UA else MOBILE_UA
                                        settings.setSupportZoom(true)
                                        settings.builtInZoomControls = true
                                        settings.displayZoomControls = false
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = desktopSiteMode
                                        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                                        setInitialScale(0)
                                        if (desktopSiteMode) {
                                            loadUrl(toDesktopVariantUrl(activeUrl), desktopRequestHeaders())
                                        } else {
                                            loadUrl(activeUrl)
                                        }
                                    }
                                    Toast.makeText(
                                        context,
                                        if (desktopSiteMode) "Desktop site enabled • Pinch to zoom" else "Mobile site enabled",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (downloadHistory.isNotEmpty()) "Downloads (${downloadHistory.size})" else "Downloads",
                                        style = Typography.bodyMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium)
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null, tint = NexusGoogleBlue) },
                                onClick = {
                                    overflowExpanded = false
                                    downloadsSheetVisible = true
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Add Full Site to Deep Research", style = Typography.bodyMedium.copy(color = NexusVibrantPurple, fontWeight = FontWeight.SemiBold)) },
                                leadingIcon = { Icon(Icons.Default.Science, contentDescription = null, tint = NexusVibrantPurple) },
                                onClick = {
                                    overflowExpanded = false
                                    extractFullPageText { fullText ->
                                        pendingResearchCapture = ResearchEvidenceType.FULL_SITE to Triple(
                                            webTitle.ifBlank { NexusSiteRegistry.extractHost(url) },
                                            url,
                                            fullText
                                        )
                                    }
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Ask Dino About Full Page", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                                leadingIcon = {
                                    Image(
                                        painter = painterResource(id = R.drawable.dino_logo),
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp).clip(CircleShape)
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    extractFullPageText { fullText ->
                                        onOpenDinoWithFullWebsite(url, webTitle.ifBlank { url }, fullText)
                                    }
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Find in page", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textPrimary) },
                                onClick = {
                                    overflowExpanded = false
                                    findInPageVisible = true
                                }
                            )

                            DropdownMenuItem(
                                text = { Text(if (isBookmarked) "Bookmarked (Remove)" else "Bookmark page", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                                leadingIcon = {
                                    Icon(
                                        if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = null,
                                        tint = NexusVibrantOrange
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onToggleBookmark(url, webTitle.ifBlank { url })
                                }
                            )

                            HorizontalDivider()

                            DropdownMenuItem(
                                text = { Text("Verify / Open in Secure Browser", style = Typography.bodyMedium.copy(color = NexusGoogleGreen, fontWeight = FontWeight.Medium)) },
                                leadingIcon = { Icon(Icons.Default.Fingerprint, contentDescription = null, tint = NexusGoogleGreen) },
                                onClick = {
                                    overflowExpanded = false
                                    openInSecureCustomTab(context, webViewRef?.url ?: addressInput.ifBlank { url })
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Share link", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = colors.textSecondary) },
                                onClick = {
                                    overflowExpanded = false
                                    val shareTarget = webViewRef?.url ?: addressInput.ifBlank { url }
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, webTitle)
                                        putExtra(Intent.EXTRA_TEXT, "$webTitle\n$shareTarget")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share website link"))
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Copy URL", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.textSecondary) },
                                onClick = {
                                    overflowExpanded = false
                                    val copyTarget = webViewRef?.url ?: addressInput.ifBlank { url }
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("URL", copyTarget))
                                    Toast.makeText(context, "URL copied", Toast.LENGTH_SHORT).show()
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Open in external browser", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                                leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = colors.textSecondary) },
                                onClick = {
                                    overflowExpanded = false
                                    val extTarget = webViewRef?.url ?: addressInput.ifBlank { url }
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(extTarget)))
                                    }
                                }
                            )
                        }
                    }

                    GlassIconButton(
                        onClick = onCloseBrowser,
                        size = 38.dp,
                        useContentLayer = false,
                        testTag = "browser_close_btn"
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close browser", tint = colors.textPrimary, modifier = Modifier.size(17.dp))
                    }
                }

                // Editable URL Bar
                GlassTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    placeholder = "Enter URL or *.shivonex.com",
                    shape = CircleShape,
                    useContentLayer = false,
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = NexusGoogleGreen, modifier = Modifier.size(15.dp))
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { onNavigateUrl(addressInput) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Go", tint = NexusGoogleBlue, modifier = Modifier.size(16.dp))
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onNavigateUrl(addressInput) }),
                    testTag = "browser_url_input"
                )

                // Find in Page inline toolbar
                AnimatedVisibility(visible = findInPageVisible && resolvedSite == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlassTextField(
                            value = findInPageQuery,
                            onValueChange = { q ->
                                findInPageQuery = q
                                if (q.isBlank()) {
                                    webViewRef?.clearMatches()
                                    findMatchCounter = ""
                                } else {
                                    webViewRef?.findAllAsync(q)
                                }
                            },
                            placeholder = "Find in page...",
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (findMatchCounter.isNotBlank()) {
                            Text(findMatchCounter, style = Typography.labelSmall.copy(color = colors.textSecondary))
                        }
                        IconButton(onClick = { webViewRef?.findNext(false) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match", tint = colors.textPrimary)
                        }
                        IconButton(onClick = { webViewRef?.findNext(true) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match", tint = colors.textPrimary)
                        }
                        IconButton(onClick = {
                            findInPageVisible = false
                            findInPageQuery = ""
                            findMatchCounter = ""
                            webViewRef?.clearMatches()
                        }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close find", tint = colors.textPrimary)
                        }
                    }
                }
            }
        }

        if (webLoading) {
            LinearProgressIndicator(
                progress = { (webProgress / 100f).coerceIn(0.1f, 1f) },
                color = NexusGoogleBlue,
                trackColor = Color(0xFFE2E8F0),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
            )
        }

        // Compact Desktop Zoom Bar (appears smoothly when Desktop site mode is ON)
        AnimatedVisibility(visible = resolvedSite == null && desktopSiteMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF1F5F9))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Default.DesktopWindows, contentDescription = null, tint = NexusGoogleBlue, modifier = Modifier.size(14.dp))
                Text(
                    text = "Desktop mode • Pinch or tap to zoom",
                    style = Typography.labelSmall.copy(color = colors.textSecondary),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = { webViewRef?.zoomOut() },
                    modifier = Modifier.size(34.dp).testTag("desktop_zoom_out_btn")
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { webViewRef?.zoomIn() },
                    modifier = Modifier.size(34.dp).testTag("desktop_zoom_in_btn")
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
                GlassChip(
                    label = "Mobile",
                    selected = false,
                    accentColor = NexusGoogleBlue,
                    onClick = {
                        desktopSiteMode = false
                        webViewRef?.apply {
                            val activeUrl = this.url?.takeIf { it.startsWith("http") } ?: addressInput.ifBlank { url }
                            settings.userAgentString = MOBILE_UA
                            settings.loadWithOverviewMode = false
                            setInitialScale(0)
                            loadUrl(activeUrl)
                        }
                    }
                )
            }
        }

        // Passkey / Fingerprint Screen-Lock Verification Recovery Banner (Requirement #8)
        AnimatedVisibility(visible = resolvedSite == null && passkeyBannerUrl != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFECFDF5))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("passkey_secure_tab_banner")
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = NexusGoogleGreen, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fingerprint / Screen Lock Verification",
                        style = Typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Android requires Chrome Secure Tab for passkey & biometric login.",
                        style = Typography.labelSmall.copy(color = colors.textSecondary)
                    )
                }
                GlassButton(
                    onClick = {
                        val target = passkeyBannerUrl ?: webViewRef?.url ?: addressInput.ifBlank { url }
                        openInSecureCustomTab(context, target)
                    },
                    isPrimary = true,
                    testTag = "open_secure_browser_btn"
                ) {
                    Text("Verify", style = Typography.labelMedium.copy(color = Color.White))
                }
                IconButton(onClick = { passkeyBannerUrl = null }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Blank SPA / Load Error Recovery Banner (prevents stuck white screens like Instagram login)
        AnimatedVisibility(visible = resolvedSite == null && pageErrorBanner != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFF7ED))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = pageErrorBanner.orEmpty(),
                    style = Typography.labelSmall.copy(color = colors.textPrimary),
                    modifier = Modifier.weight(1f)
                )
                GlassChip(
                    label = "Retry",
                    selected = false,
                    accentColor = NexusGoogleBlue,
                    onClick = {
                        pageErrorBanner = null
                        webViewRef?.reload()
                    }
                )
                GlassChip(
                    label = "Secure Tab",
                    selected = true,
                    accentColor = NexusGoogleGreen,
                    onClick = {
                        pageErrorBanner = null
                        openInSecureCustomTab(context, webViewRef?.url ?: addressInput.ifBlank { url })
                    }
                )
                IconButton(onClick = { pageErrorBanner = null }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }

        // Viewport Router: Native *.shivonex.com Site OR Sandboxed Custom WebView
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (isDarkMediaRoute) Color.Black else Color.White)
        ) {
            when (resolvedSite?.host) {
                NexusSiteRegistry.HOST_PERSONALITY -> {
                    PersonalitySiteScreen(
                        currentUser = currentUser,
                        personas = personas,
                        isBusy = personaBusy,
                        statusMessage = personaMessage,
                        pendingClaimName = pendingClaimName,
                        onClearPendingClaim = onClearPendingClaim,
                        onLoadPersonas = onLoadPersonas,
                        onUploadPhoto = onUploadPhoto,
                        onSavePersona = onSavePersona,
                        onVerifyWebsite = onVerifyPersonaWebsite,
                        onSubmitReport = onSubmitPersonaReport,
                        onExportJson = onExportPersonaJson,
                        onDeletePersona = onDeletePersona,
                        onOpenAuth = onOpenAuth,
                        onSearchPersonInNexus = onSearchInNexus,
                        onAssistBio = onAssistPersonaBio,
                        canEditPersona = canEditPersona,
                        isOwnedPersona = isOwnedPersona,
                        onVerifyBadge = onVerifyPersonaBadge
                    )
                }
                NexusSiteRegistry.HOST_CONSOLE -> {
                    ConsoleSiteScreen(
                        currentUser = currentUser,
                        sites = consoleSites,
                        selectedDomain = selectedConsoleDomain,
                        analytics = consoleAnalytics,
                        audit = consoleAudit,
                        moderationQueue = moderationQueue,
                        trends = trendsSummary,
                        isBusy = consoleBusy,
                        statusMessage = consoleMessage,
                        onLoadSites = onLoadConsoleSites,
                        onAddSite = onAddConsoleSite,
                        onVerifySite = onVerifyConsoleSite,
                        onSelectDomain = onSelectConsoleDomain,
                        onRequestCrawl = onRequestConsoleCrawl,
                        onAuditPage = onAuditConsolePage,
                        onLoadModeration = onLoadModeration,
                        onModeratePersona = onModeratePersona,
                        onLoadTrends = onLoadTrends,
                        onOpenAuth = onOpenAuth,
                        indexSummary = indexSummary,
                        aiAuditAdvice = consoleAiAuditAdvice,
                        onLoadIndexSummary = onLoadIndexSummary,
                        onRunAiAudit = onRunConsoleAiAudit
                    )
                }
                else -> {
                    androidx.compose.runtime.key(webViewRecreationKey) {
                    AndroidView(
                        factory = { ctx ->
                            val mainHandler = Handler(Looper.getMainLooper())
                            val cookieMgr = CookieManager.getInstance()
                            cookieMgr.setAcceptCookie(true)

                            NexusActionWebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(if (isDarkMediaRoute) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                                cookieMgr.setAcceptThirdPartyCookies(this, true)
                                setLayerType(View.LAYER_TYPE_HARDWARE, null)

                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.loadsImagesAutomatically = true
                                settings.setSupportZoom(true)
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.useWideViewPort = true
                                // Mobile mode keeps loadWithOverviewMode = false so 100dvh stories & reels fill cleanly without cropping!
                                settings.loadWithOverviewMode = desktopSiteMode
                                settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.setSupportMultipleWindows(true)
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                settings.allowFileAccess = false
                                settings.allowContentAccess = true
                                settings.textZoom = 100
                                settings.userAgentString = if (desktopSiteMode) DESKTOP_UA else MOBILE_UA

                                addJavascriptInterface(
                                    WebSelectionJsBridge(
                                        mainHandler = mainHandler,
                                        onSelectionUpdate = { sel, editable ->
                                            selectedPageText = sel
                                            isSelectionEditable = editable
                                        },
                                        onPasskeyRequested = { pUrl ->
                                            passkeyBannerUrl = pUrl.ifBlank { addressInput.ifBlank { url } }
                                        },
                                        onBlankPageDetected = { _ ->
                                            pageErrorBanner = "Page looks blank? Try Retry or Secure Tab for login."
                                        },
                                        onBlobDataReceived = { dataUrl, fileName, mimeType ->
                                            requestNotifPermissionIfNeeded()
                                            val res = NexusDownloadManager.saveDataOrBlobUrl(ctx, dataUrl, fileName, mimeType)
                                            res.onSuccess {
                                                Toast.makeText(ctx, "Downloaded ${it.fileName}", Toast.LENGTH_SHORT).show()
                                            }.onFailure {
                                                Toast.makeText(ctx, "Blob download failed: ${it.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    ),
                                    "NexusSelBridge"
                                )

                                // Chrome-style Download Listener (HTTP/HTTPS + data: + blob:)
                                setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, _ ->
                                    requestNotifPermissionIfNeeded()
                                    when {
                                        dlUrl.startsWith("http://", true) || dlUrl.startsWith("https://", true) -> {
                                            NexusDownloadManager.startHttpDownload(
                                                context = ctx,
                                                url = dlUrl,
                                                userAgent = userAgent?.ifBlank { settings.userAgentString },
                                                contentDisposition = contentDisposition,
                                                mimeType = mimetype,
                                                refererUrl = this.url
                                            )
                                        }
                                        dlUrl.startsWith("data:", true) -> {
                                            val name = NexusDownloadManager.sanitizeFileName("nexus_file", mimetype)
                                            NexusDownloadManager.saveDataOrBlobUrl(ctx, dlUrl, name, mimetype ?: "application/octet-stream")
                                                .onSuccess { Toast.makeText(ctx, "Saved ${it.fileName}", Toast.LENGTH_SHORT).show() }
                                        }
                                        dlUrl.startsWith("blob:", true) -> {
                                            val safeBlob = dlUrl.replace("'", "")
                                            val safeMime = (mimetype ?: "application/octet-stream").replace("'", "")
                                            val safeName = NexusDownloadManager.sanitizeFileName("nexus_blob", mimetype).replace("'", "")
                                            val blobJs = """
                                                (function(){
                                                  fetch('$safeBlob').then(function(r){ return r.blob(); }).then(function(b){
                                                    var reader = new FileReader();
                                                    reader.onloadend = function(){
                                                      if(window.NexusSelBridge && reader.result){
                                                        window.NexusSelBridge.saveBlobDownload(reader.result, '$safeName', b.type || '$safeMime');
                                                      }
                                                    };
                                                    reader.readAsDataURL(b);
                                                  }).catch(function(){});
                                                })();
                                            """.trimIndent()
                                            evaluateJavascript(blobJs, null)
                                        }
                                    }
                                }

                                // Chrome-style Long-Press Image / Link context menu
                                setOnLongClickListener {
                                    val hit = hitTestResult
                                    val extra = hit.extra?.trim().orEmpty()
                                    if (extra.startsWith("http://", true) || extra.startsWith("https://", true)) {
                                        when (hit.type) {
                                            WebView.HitTestResult.IMAGE_TYPE,
                                            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                                                longPressTarget = extra to true
                                                return@setOnLongClickListener true
                                            }
                                            WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                                                longPressTarget = extra to false
                                                return@setOnLongClickListener true
                                            }
                                        }
                                    }
                                    false
                                }

                                setFindListener { activeOrdinal, count, _ ->
                                    findMatchCounter = if (count > 0) "${activeOrdinal + 1}/$count" else "0/0"
                                }

                                onAiToolsAction = {
                                    fetchCurrentSelectionAndDo { sel ->
                                        aiToolsSheetText = sel
                                        onClearSelectionAiResult()
                                    }
                                }
                                onAddToDeepResearchAction = {
                                    fetchCurrentSelectionAndDo { sel ->
                                        pendingResearchCapture = ResearchEvidenceType.SELECTED_TEXT to Triple(
                                            webTitle.ifBlank { NexusSiteRegistry.extractHost(url) },
                                            url,
                                            sel
                                        )
                                    }
                                }

                                val mainWebView = this
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        webProgress = newProgress
                                        if (newProgress >= 90) {
                                            webLoading = false
                                        }
                                    }

                                    override fun onPermissionRequest(request: PermissionRequest?) {
                                        if (request == null) return
                                        val safeGrants = request.resources.filter {
                                            it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                                        }.toTypedArray()
                                        if (safeGrants.isNotEmpty()) {
                                            request.grant(safeGrants)
                                        } else {
                                            request.deny()
                                        }
                                    }

                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) return
                                        fullscreenCallback?.onCustomViewHidden()
                                        fullscreenVideoView = view
                                        fullscreenCallback = callback
                                    }

                                    override fun onHideCustomView() {
                                        fullscreenVideoView = null
                                        fullscreenCallback?.onCustomViewHidden()
                                        fullscreenCallback = null
                                    }

                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message?
                                    ): Boolean {
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        val popupShim = WebView(ctx).apply {
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.userAgentString = mainWebView.settings.userAgentString
                                            cookieMgr.setAcceptThirdPartyCookies(this, true)
                                            var forwarded = false
                                            fun forwardOnce(target: String?) {
                                                if (forwarded || target.isNullOrBlank()) return
                                                if (target.startsWith("http://", true) || target.startsWith("https://", true)) {
                                                    forwarded = true
                                                    mainHandler.post {
                                                        if (desktopSiteMode) {
                                                            mainWebView.loadUrl(toDesktopVariantUrl(target), desktopRequestHeaders())
                                                        } else {
                                                            mainWebView.loadUrl(target)
                                                        }
                                                        runCatching { stopLoading(); destroy() }
                                                    }
                                                }
                                            }
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    v: WebView?,
                                                    req: WebResourceRequest?
                                                ): Boolean {
                                                    forwardOnce(req?.url?.toString())
                                                    return true
                                                }

                                                override fun onPageStarted(v: WebView?, u: String?, f: Bitmap?) {
                                                    forwardOnce(u)
                                                }
                                            }
                                        }
                                        transport.webView = popupShim
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                        webLoading = true
                                        webProgress = 18
                                        selectedPageText = ""
                                        pageErrorBanner = null
                                        if (!pageUrl.isNullOrBlank() && pageUrl != "about:blank") {
                                            addressInput = pageUrl
                                            val dark = !desktopSiteMode && (
                                                pageUrl.contains("instagram.com/stories", true) ||
                                                    pageUrl.contains("instagram.com/reel", true)
                                                )
                                            view?.setBackgroundColor(if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                                            if (pageUrl.contains("two_factor", true) ||
                                                pageUrl.contains("challenge", true) ||
                                                pageUrl.contains("webauthn", true) ||
                                                pageUrl.contains("passkey", true)
                                            ) {
                                                passkeyBannerUrl = pageUrl
                                            }
                                        }
                                    }

                                    override fun onPageCommitVisible(view: WebView?, pageUrl: String?) {
                                        if (view != null && !pageUrl.isNullOrBlank()) {
                                            injectBrowserEnhancements(view, desktopSiteMode, pageUrl)
                                        }
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, pageUrl: String?, isReload: Boolean) {
                                        if (!pageUrl.isNullOrBlank() && pageUrl != "about:blank") {
                                            addressInput = pageUrl
                                            if (view != null) {
                                                injectBrowserEnhancements(view, desktopSiteMode, pageUrl)
                                            }
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                        webLoading = false
                                        webProgress = 100
                                        val finalUrl = pageUrl ?: url
                                        webTitle = view?.title?.takeIf { it.isNotBlank() && it != "about:blank" }
                                            ?: NexusSiteRegistry.extractHost(finalUrl)
                                        runCatching { CookieManager.getInstance().flush() }
                                        if (view != null) {
                                            injectBrowserEnhancements(view, desktopSiteMode, finalUrl)
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            webLoading = false
                                            pageErrorBanner = "Could not load page cleanly. Tap Retry or open in Secure Tab."
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?
                                    ): Boolean {
                                        // Recover safely without crashing the app
                                        mainHandler.post {
                                            runCatching {
                                                (view?.parent as? ViewGroup)?.removeView(view)
                                                view?.destroy()
                                            }
                                            webViewRef = null
                                            webViewRecreationKey++
                                            Toast.makeText(ctx, "Recovered webpage after low-memory pause", Toast.LENGTH_SHORT).show()
                                        }
                                        return true
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val nextUrl = request?.url?.toString() ?: return false
                                        if (NexusSiteRegistry.isNexusSiteUrl(nextUrl)) {
                                            onNavigateUrl(nextUrl)
                                            return true
                                        }
                                        if (nextUrl.startsWith("http://", true) || nextUrl.startsWith("https://", true)) {
                                            if (desktopSiteMode && nextUrl.contains("://m.", true)) {
                                                val desk = toDesktopVariantUrl(nextUrl)
                                                if (desk != nextUrl) {
                                                    view?.loadUrl(desk, desktopRequestHeaders())
                                                    return true
                                                }
                                            }
                                            return false
                                        }
                                        if (nextUrl.startsWith("intent://", ignoreCase = true)) {
                                            runCatching {
                                                val parsed = Intent.parseUri(nextUrl, Intent.URI_INTENT_SCHEME)
                                                val fallback = parsed.getStringExtra("browser_fallback_url")
                                                if (!fallback.isNullOrBlank() && fallback.startsWith("http", true)) {
                                                    view?.loadUrl(fallback)
                                                } else if (nextUrl.contains("fido", true) || nextUrl.contains("passkey", true) || nextUrl.contains("auth", true)) {
                                                    passkeyBannerUrl = addressInput.ifBlank { url }
                                                }
                                            }
                                            return true
                                        }
                                        if (nextUrl.startsWith("tel:") || nextUrl.startsWith("mailto:")) {
                                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(nextUrl))) }
                                            return true
                                        }
                                        // Block instagram://, fb://, market:// redirects from blanking the WebView
                                        return true
                                    }
                                }
                                lastLoadedComposeUrl = url
                                if (desktopSiteMode) {
                                    loadUrl(toDesktopVariantUrl(url), desktopRequestHeaders())
                                } else {
                                    loadUrl(url)
                                }
                                webViewRef = this
                            }
                        },
                        update = { view ->
                            webViewRef = view
                            view.setBackgroundColor(if (isDarkMediaRoute) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                            if (url.isNotBlank() && url != lastLoadedComposeUrl) {
                                lastLoadedComposeUrl = url
                                passkeyBannerUrl = null
                                pageErrorBanner = null
                                if (desktopSiteMode) {
                                    view.loadUrl(toDesktopVariantUrl(url), desktopRequestHeaders())
                                } else {
                                    view.loadUrl(url)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    }
                }
            }

            // Floating Liquid Glass Selection Action Pill: Copy | Paste | AI Tools | Add to Deep Research
            androidx.compose.animation.AnimatedVisibility(
                visible = resolvedSite == null && (selectedPageText.isNotBlank() || isSelectionEditable),
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                LiquidGlass(
                    shape = RoundedCornerShape(22.dp),
                    useContentLayer = false,
                    blurRadius = 24.dp,
                    tintAlpha = 0.28f,
                    rimBrushOverride = rememberNexusMultiColorBrush(alpha = 0.85f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("webview_selection_toolbar")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        if (selectedPageText.isNotBlank()) {
                            GlassChip(
                                label = "Copy",
                                selected = false,
                                accentColor = NexusGoogleBlue,
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Selected Text", selectedPageText))
                                    Toast.makeText(context, "Copied selected text", Toast.LENGTH_SHORT).show()
                                },
                                icon = { Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = NexusGoogleBlue, modifier = Modifier.size(14.dp)) },
                                testTag = "selection_copy_btn"
                            )
                        }

                        if (isSelectionEditable) {
                            GlassChip(
                                label = "Paste",
                                selected = false,
                                accentColor = NexusGoogleGreen,
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    if (clip.isNotBlank()) {
                                        val escaped = clip.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n")
                                        webViewRef?.evaluateJavascript(
                                            "(function(){var ae=document.activeElement;if(ae&&(ae.tagName==='INPUT'||ae.tagName==='TEXTAREA')){var s=ae.selectionStart||0,e=ae.selectionEnd||0;ae.value=ae.value.slice(0,s)+'$escaped'+ae.value.slice(e);ae.dispatchEvent(new Event('input',{bubbles:true}));}else if(ae&&ae.isContentEditable){document.execCommand('insertText',false,'$escaped');}})()",
                                            null
                                        )
                                    }
                                },
                                icon = { Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = NexusGoogleGreen, modifier = Modifier.size(14.dp)) },
                                testTag = "selection_paste_btn"
                            )
                        }

                        if (selectedPageText.isNotBlank()) {
                            GlassChip(
                                label = "AI Tools",
                                selected = true,
                                accentColor = NexusVibrantPurple,
                                onClick = {
                                    aiToolsSheetText = selectedPageText
                                    onClearSelectionAiResult()
                                    onRunSelectionAiTool(selectedPageText, "SUMMARY", aiToolsLanguage, "", webTitle, url)
                                },
                                icon = {
                                    Image(
                                        painter = painterResource(id = R.drawable.dino_logo),
                                        contentDescription = "Dino AI Tools",
                                        modifier = Modifier.size(15.dp).clip(CircleShape)
                                    )
                                },
                                testTag = "selection_ai_tools_btn"
                            )

                            GlassChip(
                                label = "+ Deep Research",
                                selected = false,
                                accentColor = NexusVibrantOrange,
                                onClick = {
                                    pendingResearchCapture = ResearchEvidenceType.SELECTED_TEXT to Triple(
                                        webTitle.ifBlank { NexusSiteRegistry.extractHost(url) },
                                        url,
                                        selectedPageText
                                    )
                                },
                                icon = { Icon(Icons.Default.Science, contentDescription = "Add to Deep Research", tint = NexusVibrantOrange, modifier = Modifier.size(14.dp)) },
                                testTag = "selection_deep_research_btn"
                            )
                        }
                    }
                }
            }
        }
    }

    // HTML5 Fullscreen Video Overlay (YouTube / Reels / Web videos)
    val fsView = fullscreenVideoView
    if (fsView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            IconButton(
                onClick = {
                    fullscreenVideoView = null
                    fullscreenCallback?.onCustomViewHidden()
                    fullscreenCallback = null
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
            ) {
                Icon(Icons.Default.Close, contentDescription = "Exit fullscreen", tint = Color.White)
            }
        }
    }
    }

    // Chrome-style Downloads History & Notifications Bottom Sheet
    if (downloadsSheetVisible) {
        DownloadsBottomSheet(
            onDismiss = { downloadsSheetVisible = false },
            onRequestNotificationPermission = { requestNotifPermissionIfNeeded() }
        )
    }

    // Chrome-style Long-Press Image / Link Action Sheet
    val lp = longPressTarget
    if (lp != null) {
        val (targetLink, isImg) = lp
        val lpSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { longPressTarget = null },
            sheetState = lpSheetState,
            shape = RoundedCornerShape(topStart = GlassRadius.Sheet, topEnd = GlassRadius.Sheet),
            containerColor = colors.surfaceSheet,
            scrimColor = Color(0x280F172A)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = if (isImg) "Image options" else "Link options",
                    style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = targetLink,
                    style = Typography.labelSmall.copy(color = colors.textSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                GlassButton(
                    onClick = {
                        longPressTarget = null
                        requestNotifPermissionIfNeeded()
                        NexusDownloadManager.startHttpDownload(
                            context = context,
                            url = targetLink,
                            userAgent = webViewRef?.settings?.userAgentString,
                            mimeType = if (isImg) "image/jpeg" else null,
                            refererUrl = webViewRef?.url
                        )
                    },
                    isPrimary = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isImg) "Download image" else "Download link", style = Typography.labelLarge.copy(color = Color.White))
                }
                GlassButton(
                    onClick = {
                        longPressTarget = null
                        webViewRef?.loadUrl(targetLink)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isImg) "Open image" else "Open link", style = Typography.labelMedium.copy(color = colors.textPrimary))
                }
                GlassButton(
                    onClick = {
                        longPressTarget = null
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Link", targetLink))
                        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Copy URL", style = Typography.labelMedium.copy(color = NexusGoogleBlue))
                }
                GlassButton(
                    onClick = {
                        longPressTarget = null
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, targetLink)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Share", style = Typography.labelMedium.copy(color = colors.textSecondary))
                }
            }
        }
    }

    // 5th Requirement: Dino AI Tools Sheet for Selected Text (Short Summary, Translate, Explain, Key Points, Ask)
    val selectedForAi = aiToolsSheetText
    if (selectedForAi != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                aiToolsSheetText = null
                onClearSelectionAiResult()
            },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = GlassRadius.Sheet, topEnd = GlassRadius.Sheet),
            containerColor = colors.surfaceSheet,
            scrimColor = Color(0x280F172A)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.dino_logo),
                        contentDescription = "Dino AI",
                        modifier = Modifier.size(26.dp).clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dino AI Selection Tools", style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                        Text("${selectedForAi.length} chars selected • $webTitle", style = Typography.labelSmall.copy(color = colors.textTertiary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                GlassInsetBox(padding = 10.dp, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "\"${selectedForAi.take(220)}${if (selectedForAi.length > 220) "..." else ""}\"",
                        style = Typography.bodySmall.copy(color = colors.textSecondary),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Quick AI tool chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    GlassChip(
                        label = "Short Summary",
                        selected = false,
                        accentColor = NexusVibrantPurple,
                        onClick = { onRunSelectionAiTool(selectedForAi, "SUMMARY", aiToolsLanguage, "", webTitle, url) },
                        testTag = "ai_tool_summary_btn"
                    )
                    GlassChip(
                        label = "Translate ($aiToolsLanguage)",
                        selected = false,
                        accentColor = NexusGoogleBlue,
                        onClick = { onRunSelectionAiTool(selectedForAi, "TRANSLATE", aiToolsLanguage, "", webTitle, url) },
                        testTag = "ai_tool_translate_btn"
                    )
                    GlassChip(
                        label = "Explain Simply",
                        selected = false,
                        accentColor = NexusGoogleGreen,
                        onClick = { onRunSelectionAiTool(selectedForAi, "EXPLAIN", aiToolsLanguage, "", webTitle, url) },
                        testTag = "ai_tool_explain_btn"
                    )
                    GlassChip(
                        label = "Key Points",
                        selected = false,
                        accentColor = NexusVibrantOrange,
                        onClick = { onRunSelectionAiTool(selectedForAi, "KEY_POINTS", aiToolsLanguage, "", webTitle, url) },
                        testTag = "ai_tool_points_btn"
                    )
                }

                // Target translation language picker
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    Text("Translate to:", style = Typography.labelSmall.copy(color = colors.textTertiary))
                    listOf("Hindi", "Hinglish", "English", "Spanish", "French").forEach { lang ->
                        GlassChip(
                            label = lang,
                            selected = aiToolsLanguage == lang,
                            accentColor = NexusGoogleBlue,
                            onClick = {
                                aiToolsLanguage = lang
                                onRunSelectionAiTool(selectedForAi, "TRANSLATE", lang, "", webTitle, url)
                            }
                        )
                    }
                }

                // Custom question on highlighted text
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassTextField(
                        value = aiToolsCustomQ,
                        onValueChange = { aiToolsCustomQ = it },
                        placeholder = "Ask Dino anything about selected text...",
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        onClick = {
                            val q = aiToolsCustomQ.trim()
                            if (q.isNotBlank()) {
                                onRunSelectionAiTool(selectedForAi, "CUSTOM", aiToolsLanguage, q, webTitle, url)
                            }
                        },
                        enabled = !selectionAiBusy && aiToolsCustomQ.isNotBlank(),
                        isPrimary = true
                    ) {
                        Text("Ask", style = Typography.labelLarge.copy(color = Color.White))
                    }
                }

                // Dino AI Tool Output Card
                GlassInsetBox(padding = 12.dp, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    if (selectionAiBusy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NexusVibrantPurple)
                            Text("Dino AI is processing selection...", style = Typography.bodySmall.copy(color = colors.textSecondary))
                        }
                    } else {
                        Text(
                            text = selectionAiResult ?: "Choose Short Summary, Translate, Explain Simply, or Key Points above.",
                            style = Typography.bodyMedium.copy(color = colors.textPrimary)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GlassButton(
                        onClick = {
                            val txt = selectionAiResult ?: selectedForAi
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Dino AI Result", txt))
                            Toast.makeText(context, "Copied output", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy Output", style = Typography.labelMedium.copy(color = NexusGoogleBlue))
                    }
                    GlassButton(
                        onClick = {
                            aiToolsSheetText = null
                            pendingResearchCapture = ResearchEvidenceType.SELECTED_TEXT to Triple(
                                webTitle.ifBlank { NexusSiteRegistry.extractHost(url) },
                                url,
                                selectionAiResult ?: selectedForAi
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ Deep Research", style = Typography.labelMedium.copy(color = NexusVibrantPurple))
                    }
                }
            }
        }
    }

    // 4th Requirement: Deep Research Project Picker & Inline Create-Project-First Sheet
    val capture = pendingResearchCapture
    if (capture != null) {
        val (evType, evTriple) = capture
        val (evTitle, evUrl, evContent) = evTriple
        val pickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pendingResearchCapture = null },
            sheetState = pickerSheetState,
            shape = RoundedCornerShape(topStart = GlassRadius.Sheet, topEnd = GlassRadius.Sheet),
            containerColor = colors.surfaceSheet,
            scrimColor = Color(0x280F172A)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .padding(bottom = 26.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Science, contentDescription = null, tint = NexusVibrantPurple, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (evType == ResearchEvidenceType.FULL_SITE) "Add Full Website to Deep Research" else "Add Selected Text to Deep Research",
                            style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "$evTitle • ${evContent.length} chars",
                            style = Typography.labelSmall.copy(color = colors.textSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Step 1: Create New Project First + Add immediately
                GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Create New Deep Research Project First", style = Typography.labelLarge.copy(color = NexusVibrantPurple, fontWeight = FontWeight.Bold))
                        GlassTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it },
                            placeholder = "Project Name (e.g., SpaceX Starship Study)",
                            singleLine = true,
                            testTag = "picker_new_project_name"
                        )
                        GlassTextField(
                            value = newProjectTopic,
                            onValueChange = { newProjectTopic = it },
                            placeholder = "Topic / Why are you researching this? (optional)",
                            singleLine = false
                        )
                        GlassButton(
                            onClick = {
                                val created = onCreateResearchProject(newProjectName, newProjectTopic)
                                onAddEvidenceToProject(created.id, evType, evTitle, evUrl, evContent)
                                Toast.makeText(context, "Added to project \"${created.name}\"", Toast.LENGTH_SHORT).show()
                                newProjectName = ""
                                newProjectTopic = ""
                                pendingResearchCapture = null
                            },
                            enabled = newProjectName.isNotBlank(),
                            isPrimary = true,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "picker_create_and_add_btn"
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create Project & Add Data", style = Typography.labelLarge.copy(color = Color.White))
                            }
                        }
                    }
                }

                if (researchProjects.isNotEmpty()) {
                    Text("Or Add to Existing Project (${researchProjects.size})", style = Typography.labelLarge.copy(color = colors.textPrimary))
                    researchProjects.forEach { proj ->
                        val isActive = proj.id == activeResearchProjectId
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddEvidenceToProject(proj.id, evType, evTitle, evUrl, evContent)
                                    Toast.makeText(context, "Added to \"${proj.name}\"", Toast.LENGTH_SHORT).show()
                                    pendingResearchCapture = null
                                }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = proj.name + if (isActive) " (Active)" else "",
                                        style = Typography.titleSmall.copy(color = if (isActive) NexusVibrantPurple else colors.textPrimary, fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${proj.items.size} items saved" + (proj.topicOrWhy.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                                        style = Typography.bodySmall.copy(color = colors.textSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Add", tint = NexusGoogleBlue)
                            }
                        }
                    }
                }

                GlassButton(
                    onClick = {
                        pendingResearchCapture = null
                        onOpenDeepResearchScreen()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Deep Research Studio", style = Typography.labelMedium.copy(color = NexusGoogleBlue))
                }
            }
        }
    }
}

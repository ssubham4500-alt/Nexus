package com.example.nexus.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import com.example.auth.OrbitUser
import com.example.nexus.data.NexusDownloadManager
import com.example.nexus.data.PersonaSuggestionStore
import com.example.nexus.model.PersonaEditSuggestion
import com.example.nexus.model.UserProfile
import com.example.nexus.ui.components.DownloadsBottomSheet
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassGroupDivider
import com.example.ui.theme.GlassGroupedSection
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.GlassToggle
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusGoogleRed
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.NexusVibrantTeal
import com.example.ui.theme.Typography
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfile,
    apiKeyStatus: String?,
    onSaveSettings: (theme: String, safeSearch: Boolean, saveHistory: Boolean, aiSummary: Boolean, resultsPerPage: Int, lang: String, backendUrl: String) -> Unit,
    onGenerateApiKey: () -> Unit,
    onClearAllHistory: () -> Unit,
    currentUser: OrbitUser? = null,
    personaSuggestions: List<PersonaEditSuggestion> = emptyList(),
    onUpdateSuggestionStatus: (String, String) -> Unit = { _, _ -> },
    onDeleteSuggestion: (String) -> Unit = {},
    onOpenSuggestedPerson: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isAdminReviewer = remember(currentUser?.email) {
        currentUser?.email?.trim().equals(PersonaSuggestionStore.ADMIN_SUGGESTIONS_EMAIL, ignoreCase = true)
    }
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val colors = LocalLiquidGlassColors.current

    var safeSearch by remember(profile) { mutableStateOf(profile.safeSearchEnabled) }
    var saveHistory by remember(profile) { mutableStateOf(profile.saveHistory) }
    var aiSummary by remember(profile) { mutableStateOf(profile.aiSummaryEnabled) }
    var backendUrl by remember(profile) { mutableStateOf(profile.backendBaseUrl) }
    var connectionTestStatus by remember { mutableStateOf<String?>(null) }

    var showDownloadsSheet by remember { mutableStateOf(false) }
    val downloadsList by NexusDownloadManager.downloads.collectAsState()
    var hasNotifPermission by remember { mutableStateOf(NexusDownloadManager.hasNotificationPermission(context)) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || NexusDownloadManager.hasNotificationPermission(context)
        Toast.makeText(
            context,
            if (hasNotifPermission) "Download notifications enabled" else "Notification permission denied",
            Toast.LENGTH_SHORT
        ).show()
    }
    LaunchedEffect(Unit) {
        NexusDownloadManager.ensureLoaded(context)
        hasNotifPermission = NexusDownloadManager.hasNotificationPermission(context)
    }

    val publicOrigin = remember(backendUrl) {
        backendUrl.trim().removeSuffix("/").removeSuffix("/api")
    }
    val appDeepLinkSearchUrl = "nexus://search?q=%s"
    val browserSearchUrl = "$publicOrigin/search?q=%s"
    val suggestUrl = "$publicOrigin/suggest?q=%s&format=opensearch"
    val openSearchUrl = "$publicOrigin/opensearch.xml"

    fun commit() {
        onSaveSettings(
            "LIGHT",
            safeSearch,
            saveHistory,
            aiSummary,
            profile.resultsPerPage,
            profile.searchLanguage,
            backendUrl
        )
    }

    fun copyToClipboard(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(modifier = Modifier.height(52.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                tint = NexusVibrantOrange,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "Settings",
                    style = Typography.headlineMedium.copy(color = colors.textPrimary)
                )
                Text(
                    text = "Light Frosted Liquid Glass • NEXUS Search & API",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
        }

        // iOS Grouped Search Preferences
        GlassGroupedSection(title = "Search Experience") {
            SettingToggleRow(
                icon = Icons.Default.AutoAwesome,
                iconTint = NexusVibrantPurple,
                title = "Dino AI Overview",
                subtitle = "Synthesize concise Dino answers grounded in top search results",
                checked = aiSummary,
                onCheckedChange = {
                    aiSummary = it
                    commit()
                }
            )
            GlassGroupDivider()
            SettingToggleRow(
                icon = Icons.Default.Security,
                iconTint = NexusGoogleGreen,
                title = "SafeSearch Filter",
                subtitle = "Filter explicit or spam domains from search rankings",
                checked = safeSearch,
                onCheckedChange = {
                    safeSearch = it
                    commit()
                }
            )
            GlassGroupDivider()
            SettingToggleRow(
                icon = Icons.Default.History,
                iconTint = NexusVibrantOrange,
                title = "Save Search History",
                subtitle = "Keep recent queries locally for fast Safari-style recall",
                checked = saveHistory,
                onCheckedChange = {
                    saveHistory = it
                    commit()
                }
            )
        }

        if (isAdminReviewer) {
            AdminSuggestionsInboxCard(
                suggestions = personaSuggestions,
                onUpdateStatus = onUpdateSuggestionStatus,
                onDelete = onDeleteSuggestion,
                onOpenPerson = onOpenSuggestedPerson
            )
        }

        // Add NEXUS to Your Browser
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Add NEXUS to your browser",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                }

                Text(
                    text = "Connect NEXUS to your own custom Android browser immediately using the on-device link, or connect desktop/web browsers using the hosted OpenSearch URL.",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )

                // 1. Instant On-Device Custom Android Browser Deep Link
                GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Instant Android Browser Link (works offline/on-device)",
                            style = Typography.labelSmall.copy(color = NexusGoogleGreen)
                        )
                        Text(
                            text = appDeepLinkSearchUrl,
                            style = Typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Text(
                            text = "Supports optional &category=Images|Videos|News|Web and &safe=1|0, plus Android ACTION_WEB_SEARCH.",
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            GlassButton(
                                onClick = { copyToClipboard("NEXUS Android search link", appDeepLinkSearchUrl) },
                                isPrimary = true,
                                modifier = Modifier.weight(1f),
                                testTag = "copy_nexus_deeplink_btn"
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Copy link",
                                        style = Typography.labelLarge.copy(color = Color.White)
                                    )
                                }
                            }
                            GlassButton(
                                onClick = {
                                    runCatching {
                                        val testUri = Uri.parse("nexus://search?q=Shivonex")
                                        val testIntent = Intent(Intent.ACTION_VIEW, testUri).apply {
                                            setPackage(context.packageName)
                                        }
                                        context.startActivity(testIntent)
                                    }.onFailure {
                                        Toast.makeText(context, "Unable to launch test link", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "test_nexus_deeplink_btn"
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.OpenInNew,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Test link",
                                        style = Typography.labelLarge.copy(color = colors.accent)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Hosted HTTP / OpenSearch URL
                GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Web / Hosted Search URL (requires backend server)",
                            style = Typography.labelSmall.copy(color = colors.accent)
                        )
                        Text(
                            text = browserSearchUrl,
                            style = Typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Suggestions URL: $suggestUrl",
                            style = Typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = colors.textSecondary
                            )
                        )
                        Text(
                            text = "OpenSearch XML: $openSearchUrl",
                            style = Typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = colors.textSecondary
                            )
                        )
                    }
                }

                GlassButton(
                    onClick = { copyToClipboard("NEXUS web search URL", browserSearchUrl) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "copy_browser_search_url_btn"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Copy Hosted Web Search URL",
                            style = Typography.labelLarge.copy(color = colors.accent)
                        )
                    }
                }

                GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BrowserStepRow("Custom Android Browser", "Paste $appDeepLinkSearchUrl as search template or fire ACTION_VIEW with query encoded in q=")
                        BrowserStepRow("Chrome / Edge", "Settings -> Search engine -> Manage search engines -> Add -> paste $browserSearchUrl")
                        BrowserStepRow("Firefox", "Visit $publicOrigin, tap the address bar menu -> Add Search Engine (auto-detected via OpenSearch)")
                        BrowserStepRow("Safari (macOS / iOS)", "Visit $publicOrigin to search directly or add as a Web App / Quick Website Search bookmark")
                    }
                }
            }
        }

        // Downloads & Notifications Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = NexusGoogleBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Downloads & Notifications",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                }
                Text(
                    text = "View Chrome-style downloaded files, saved images, and Deep Research PDFs stored in Downloads/NEXUS.",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GlassButton(
                        onClick = { showDownloadsSheet = true },
                        isPrimary = true,
                        modifier = Modifier.weight(1f),
                        testTag = "open_downloads_settings_btn"
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (downloadsList.isEmpty()) "Downloads" else "Downloads (${downloadsList.size})",
                                style = Typography.labelLarge.copy(color = Color.White)
                            )
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                        GlassButton(
                            onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.weight(1f),
                            testTag = "enable_download_notifications_btn"
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Enable alerts",
                                    style = Typography.labelLarge.copy(color = colors.accent)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showDownloadsSheet) {
            DownloadsBottomSheet(
                onDismiss = { showDownloadsSheet = false },
                onRequestNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                } else null
            )
        }

        // NEXUS REST API Key Generator
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        tint = NexusVibrantTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "NEXUS Search API Key",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                }

                Text(
                    text = "Generate a rate-limited developer API key for external search clients calling GET /api/search?q=...&page=1.",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )

                if (profile.apiKey.isNotBlank()) {
                    GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Active Key (X-API-Key)",
                                    style = Typography.labelSmall.copy(color = colors.success)
                                )
                                Text(
                                    text = profile.apiKey,
                                    style = Typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        color = colors.textPrimary
                                    )
                                )
                            }
                            GlassButton(
                                onClick = { copyToClipboard("NEXUS API Key", profile.apiKey) },
                                testTag = "copy_api_key_btn"
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy API key",
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                GlassButton(
                    onClick = onGenerateApiKey,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "generate_api_key_btn"
                ) {
                    Text(
                        text = if (profile.apiKey.isBlank()) "Generate NEXUS API Key" else "Regenerate API Key",
                        style = Typography.labelLarge.copy(color = colors.accent)
                    )
                }

                if (!apiKeyStatus.isNullOrBlank()) {
                    Text(
                        text = apiKeyStatus,
                        style = Typography.bodySmall.copy(
                            color = if (apiKeyStatus.contains("active", ignoreCase = true)) colors.success else colors.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }

        // Backend Endpoint & Diagnostics
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Dns,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Search Backend Endpoint",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                }

                Text(
                    text = "Point to your deployed NEXUS backend URL (e.g. https://your-domain.com/api or http://10.0.2.2:8085/api on emulator).",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )

                GlassTextField(
                    value = backendUrl,
                    onValueChange = {
                        backendUrl = it
                        commit()
                    },
                    placeholder = "http://10.0.2.2:8085/api",
                    singleLine = true,
                    testTag = "settings_backend_url_input"
                )

                GlassButton(
                    onClick = {
                        scope.launch {
                            connectionTestStatus = "Pinging $backendUrl/health..."
                            val status = withContext(Dispatchers.IO) {
                                try {
                                    val client = OkHttpClient.Builder()
                                        .connectTimeout(4, TimeUnit.SECONDS)
                                        .readTimeout(4, TimeUnit.SECONDS)
                                        .build()
                                    val req = Request.Builder().url("$backendUrl/health").build()
                                    val res = client.newCall(req).execute()
                                    if (res.isSuccessful) {
                                        "Connected: HTTP 200 OK (${res.body?.string()?.take(90)})"
                                    } else {
                                        "Service responded with HTTP ${res.code}"
                                    }
                                } catch (e: Exception) {
                                    "Unreachable (${e.message}). Local index & web fallback active."
                                }
                            }
                            connectionTestStatus = status
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings_test_connection_btn"
                ) {
                    Text("Test Backend Connection", style = Typography.labelLarge.copy(color = colors.accent))
                }

                if (connectionTestStatus != null) {
                    Text(
                        text = connectionTestStatus!!,
                        style = Typography.bodySmall.copy(
                            color = if (connectionTestStatus!!.startsWith("Connected")) colors.success else colors.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        // Data & Privacy Controls
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Privacy & History",
                    style = Typography.titleMedium.copy(color = colors.textPrimary)
                )
                Text(
                    text = "NEXUS respects user privacy and does not track IP addresses or sell search telemetry.",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )
                GlassButton(
                    onClick = {
                        onClearAllHistory()
                        Toast.makeText(context, "Search history cleared", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings_clear_history_btn"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Clear Saved Search History",
                            style = Typography.labelLarge.copy(color = colors.error)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun BrowserStepRow(browser: String, step: String) {
    val colors = LocalLiquidGlassColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = browser,
            style = Typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
        )
        Text(
            text = step,
            style = Typography.bodySmall.copy(color = colors.textSecondary)
        )
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    iconTint: Color = LocalLiquidGlassColors.current.accent,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = Typography.labelLarge.copy(color = colors.textPrimary)
            )
            Text(
                text = subtitle,
                style = Typography.bodySmall.copy(color = colors.textSecondary)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminSuggestionsInboxCard(
    suggestions: List<PersonaEditSuggestion>,
    onUpdateStatus: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onOpenPerson: (String) -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val pendingCount = suggestions.count { it.status.equals("PENDING", ignoreCase = true) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    GlassCard(
        elevated = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_suggestions_inbox")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(NexusVibrantPurple.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = null,
                        tint = NexusVibrantPurple,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Profile Edit Suggestions",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                    Text(
                        text = "Admin Inbox • ${PersonaSuggestionStore.ADMIN_SUGGESTIONS_EMAIL}",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
                GlassChip(
                    label = if (pendingCount > 0) "$pendingCount Pending" else "${suggestions.size} Total",
                    selected = pendingCount > 0,
                    accentColor = if (pendingCount > 0) NexusVibrantOrange else NexusGoogleGreen,
                    onClick = {}
                )
            }

            if (suggestions.isEmpty()) {
                GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No edit suggestions yet. When users click 'Suggest Edit' on any Knowledge Panel, their suggestions appear here for review.",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    suggestions.forEach { item ->
                        val statusColor = when (item.status.uppercase()) {
                            "REVIEWED" -> NexusGoogleGreen
                            "DISMISSED" -> NexusGoogleRed
                            else -> NexusVibrantOrange
                        }
                        GlassInsetBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_suggestion_item_${item.id}")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = item.personName.ifBlank { item.personId },
                                        style = Typography.labelLarge.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlassChip(
                                        label = item.status,
                                        selected = true,
                                        accentColor = statusColor,
                                        onClick = {}
                                    )
                                }
                                Text(
                                    text = item.reason,
                                    style = Typography.bodyMedium.copy(color = colors.textPrimary)
                                )
                                Text(
                                    text = "From: ${item.reporterEmail} • ${item.type} • ${dateFormatter.format(Date(item.createdAt))}",
                                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GlassChip(
                                        label = "View Profile",
                                        selected = false,
                                        accentColor = NexusGoogleBlue,
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Default.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        },
                                        onClick = {
                                            onOpenPerson(item.personName.ifBlank { item.personId })
                                        }
                                    )
                                    if (!item.status.equals("REVIEWED", ignoreCase = true)) {
                                        GlassChip(
                                            label = "Mark Reviewed",
                                            selected = false,
                                            accentColor = NexusGoogleGreen,
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            },
                                            onClick = { onUpdateStatus(item.id, "REVIEWED") }
                                        )
                                    }
                                    if (!item.status.equals("DISMISSED", ignoreCase = true)) {
                                        GlassChip(
                                            label = "Dismiss",
                                            selected = false,
                                            accentColor = NexusVibrantOrange,
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            },
                                            onClick = { onUpdateStatus(item.id, "DISMISSED") }
                                        )
                                    }
                                    GlassChip(
                                        label = "Delete",
                                        selected = false,
                                        accentColor = NexusGoogleRed,
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        },
                                        onClick = { onDelete(item.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


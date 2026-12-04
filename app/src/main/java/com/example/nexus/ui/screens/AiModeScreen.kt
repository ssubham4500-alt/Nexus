package com.example.nexus.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.auth.OrbitUser
import com.example.nexus.model.AiChatMessage
import com.example.nexus.model.AiChatSession
import com.example.nexus.model.AiCitation
import com.example.nexus.model.groupAiSessionsByDate
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassErrorState
import com.example.ui.theme.GlassIconButton
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LiquidGlass
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusGoogleRed
import com.example.ui.theme.NexusMultiColorStops
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPink
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.NexusVibrantTeal
import com.example.ui.theme.Typography
import com.example.ui.theme.rememberNexusMultiColorBrush
import com.example.ui.theme.rememberReduceMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiModeScreen(
    sessions: List<AiChatSession>,
    activeSessionId: String?,
    messages: List<AiChatMessage>,
    isStreaming: Boolean,
    streamingAnswerText: String,
    chatSearchQuery: String,
    currentUser: OrbitUser?,
    errorMessage: String? = null,
    websiteContext: Triple<String, String, String>? = null, // url, title, fullText
    onClearWebsiteContext: () -> Unit = {},
    onRetry: () -> Unit = {},
    onBack: () -> Unit,
    onStartNewChat: () -> Unit,
    onSelectSession: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onChatSearchQueryChange: (String) -> Unit,
    onVoiceInput: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    val listState = rememberLazyListState()

    var drawerOpen by remember { mutableStateOf(false) }
    var promptInput by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<AiChatSession?>(null) }
    var renameInput by remember { mutableStateOf("") }

    BackHandler(enabled = drawerOpen) {
        drawerOpen = false
    }

    val multiBrush = rememberNexusMultiColorBrush(alpha = 0.88f)
    val softMultiBrush = remember {
        Brush.horizontalGradient(NexusMultiColorStops)
    }

    fun copyText(label: String, content: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, content))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun openCitation(url: String) {
        if (url.isBlank()) return
        onOpenUrl(url)
    }

    LaunchedEffect(messages.size, streamingAnswerText.length, isStreaming) {
        val total = messages.size + if (isStreaming) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val starterPrompts = remember {
        listOf(
            "Explain quantum computing simply" to NexusGoogleBlue,
            "Latest AI breakthroughs in 2026" to NexusVibrantPurple,
            "Compare Python vs Rust for backends" to NexusGoogleGreen,
            "Build a 3-day Kyoto itinerary" to NexusVibrantOrange
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // === AI MODE TOP BAR ===
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                GlassIconButton(
                    onClick = onBack,
                    size = 44.dp,
                    useContentLayer = false,
                    testTag = "ai_mode_back_btn"
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                GlassIconButton(
                    onClick = { drawerOpen = true },
                    size = 44.dp,
                    useContentLayer = false,
                    testTag = "ai_mode_history_drawer_btn"
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Chat history",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                LiquidGlass(
                    shape = CircleShape,
                    useContentLayer = false,
                    blurRadius = 20.dp,
                    tintAlpha = 0.16f,
                    rimWidth = 1.4.dp,
                    rimBrushOverride = multiBrush,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.height(40.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.dino_logo),
                            contentDescription = "Dino AI",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "Dino AI",
                            style = Typography.titleSmall.copy(
                                brush = softMultiBrush,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                GlassIconButton(
                    onClick = { onStartNewChat() },
                    size = 44.dp,
                    useContentLayer = false,
                    testTag = "ai_mode_new_chat_btn"
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New chat",
                        tint = NexusGoogleBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (websiteContext != null) {
                val (siteUrl, siteTitle, siteText) = websiteContext
                val host = runCatching { android.net.Uri.parse(siteUrl).host.orEmpty().removePrefix("www.") }.getOrDefault(siteUrl)
                LiquidGlass(
                    shape = RoundedCornerShape(16.dp),
                    useContentLayer = false,
                    blurRadius = 18.dp,
                    tintAlpha = 0.14f,
                    rimBrushOverride = multiBrush,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("ai_website_context_banner")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data("https://www.google.com/s2/favicons?sz=64&domain=$host")
                                .crossfade(true)
                                .build(),
                            contentDescription = host,
                            modifier = Modifier.size(18.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Website Added: ${siteTitle.ifBlank { host }}",
                                style = Typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$host • ${siteText.length} chars ingested — ask anything about this page",
                                style = Typography.labelSmall.copy(color = colors.textSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onClearWebsiteContext, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Detach website", tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // === MAIN CONVERSATION VIEWPORT ===
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty() && !isStreaming) {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ai_mode_empty_state")
                    ) {
                        item {
                            Spacer(modifier = Modifier.height(14.dp))
                            AiModeSparkleBadge(isThinking = false)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Ask Dino AI",
                                style = Typography.headlineMedium.copy(
                                    brush = softMultiBrush,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Real-time answers grounded in the NEXUS index, live Knowledge Panels, and web citations.",
                                style = Typography.bodyMedium.copy(color = colors.textSecondary),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 460.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        items(starterPrompts) { (prompt, accent) ->
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 560.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable { onSendMessage(prompt) }
                                    .testTag("ai_starter_prompt")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.14f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = prompt,
                                        style = Typography.bodyLarge.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ai_mode_message_list")
                    ) {
                        val lastAssistantIdx = messages.indexOfLast { it.role == "assistant" }

                        items(messages.size, key = { idx -> messages[idx].id }) { idx ->
                            val msg = messages[idx]
                            if (msg.role == "user") {
                                Box(
                                    contentAlignment = Alignment.CenterEnd,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    LiquidGlass(
                                        shape = RoundedCornerShape(22.dp),
                                        cornerRadiusHint = 22.dp,
                                        blurRadius = 18.dp,
                                        tintColor = NexusGoogleBlue,
                                        tintAlpha = 0.14f,
                                        shadowBlur = 16.dp,
                                        shadowAlpha = 0.06f,
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                        modifier = Modifier.widthIn(max = 320.dp)
                                    ) {
                                        Text(
                                            text = msg.content,
                                            style = Typography.bodyLarge.copy(
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        )
                                    }
                                }
                            } else {
                                AiAssistantMessageCard(
                                    content = msg.content,
                                    citations = msg.citations,
                                    followUps = if (idx == lastAssistantIdx && !isStreaming) msg.followUps else emptyList(),
                                    isStreamingBubble = false,
                                    onCopy = { copyText("AI answer", msg.content) },
                                    onCopyCode = { code -> copyText("Code snippet", code) },
                                    onOpenCitation = ::openCitation,
                                    onSelectFollowUp = onSendMessage
                                )
                            }
                        }

                        if (isStreaming) {
                            item(key = "streaming_assistant_bubble") {
                                AiAssistantMessageCard(
                                    content = streamingAnswerText,
                                    citations = emptyList(),
                                    followUps = emptyList(),
                                    isStreamingBubble = true,
                                    onCopy = {
                                        if (streamingAnswerText.isNotBlank()) {
                                            copyText("Dino AI draft", streamingAnswerText)
                                        }
                                    },
                                    onCopyCode = { code -> copyText("Code snippet", code) },
                                    onOpenCitation = ::openCitation,
                                    onSelectFollowUp = {}
                                )
                            }
                        }

                        if (!errorMessage.isNullOrBlank() && !isStreaming) {
                            item(key = "dino_ai_error_banner") {
                                GlassErrorState(
                                    message = errorMessage,
                                    onRetry = onRetry,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // === FLOATING LIQUID GLASS CHAT COMPOSER ===
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                GlassTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = "Ask anything or follow up...",
                    shape = RoundedCornerShape(26.dp),
                    colorfulFocusRing = true,
                    singleLine = false,
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onVoiceInput,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("ai_mode_voice_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "Voice input",
                                    tint = NexusGoogleBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            val canSend = promptInput.isNotBlank() && !isStreaming
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) Brush.horizontalGradient(listOf(NexusGoogleBlue, NexusVibrantPurple))
                                        else Brush.horizontalGradient(listOf(Color(0xFFCBD5E1), Color(0xFFCBD5E1)))
                                    )
                                    .clickable(enabled = canSend) {
                                        val q = promptInput
                                        promptInput = ""
                                        onSendMessage(q)
                                    }
                                    .testTag("ai_mode_send_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send prompt",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (promptInput.isNotBlank() && !isStreaming) {
                                val q = promptInput
                                promptInput = ""
                                onSendMessage(q)
                            }
                        }
                    ),
                    testTag = "ai_mode_composer_input",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // === SLIDE-OVER CHAT HISTORY DRAWER (TODAY / YESTERDAY / EARLIER) ===
        AnimatedVisibility(
            visible = drawerOpen,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(20f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x380F172A))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { drawerOpen = false }
                    )
            )
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it },
            exit = slideOutHorizontally(tween(200)) { -it },
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 315.dp)
                .fillMaxWidth(0.84f)
                .zIndex(21f)
        ) {
            LiquidGlass(
                shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                cornerRadiusHint = 28.dp,
                blurRadius = 26.dp,
                tintAlpha = 0.88f,
                shadowBlur = 32.dp,
                shadowAlpha = 0.16f,
                contentAlignment = Alignment.TopStart,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("ai_mode_history_drawer")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = NexusVibrantPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "AI Chats",
                                style = Typography.titleLarge.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlassChip(
                                label = "New",
                                selected = true,
                                accentColor = NexusGoogleBlue,
                                onClick = {
                                    onStartNewChat()
                                    drawerOpen = false
                                },
                                icon = {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                testTag = "drawer_new_chat_btn"
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(onClick = { drawerOpen = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close drawer", tint = colors.textSecondary)
                            }
                        }
                    }

                    // Account Sync Status Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (currentUser != null) NexusGoogleGreen.copy(alpha = 0.10f)
                                else NexusVibrantOrange.copy(alpha = 0.10f)
                            )
                            .clickable(enabled = currentUser == null) {
                                drawerOpen = false
                                onOpenAuth()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (currentUser != null) Icons.Default.CheckCircle else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (currentUser != null) NexusGoogleGreen else NexusVibrantOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (currentUser != null) {
                                "Synced to ${currentUser.email}"
                            } else {
                                "Saved locally • Sign in to sync chats"
                            },
                            style = Typography.labelSmall.copy(color = colors.textPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    GlassTextField(
                        value = chatSearchQuery,
                        onValueChange = onChatSearchQueryChange,
                        placeholder = "Search chats...",
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        testTag = "ai_drawer_search_input"
                    )

                    val grouped = remember(sessions) { groupAiSessionsByDate(sessions) }
                    if (grouped.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Text(
                                text = "No conversations yet.\nAsk Dino AI to get started.",
                                style = Typography.bodySmall.copy(color = colors.textTertiary),
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            grouped.forEach { (bucket, bucketSessions) ->
                                item(key = "bucket_${bucket.name}") {
                                    Text(
                                        text = bucket.label.uppercase(),
                                        style = Typography.labelSmall.copy(
                                            color = colors.textTertiary,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 6.dp)
                                    )
                                }
                                items(bucketSessions, key = { it.id }) { session ->
                                    val selected = session.id == activeSessionId
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (selected) NexusGoogleBlue.copy(alpha = 0.12f)
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                onSelectSession(session.id)
                                                drawerOpen = false
                                            }
                                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                            .testTag("ai_session_row_${session.id}")
                                    ) {
                                        Text(
                                            text = session.title,
                                            style = Typography.bodyMedium.copy(
                                                color = if (selected) NexusGoogleBlue else colors.textPrimary,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                renameTarget = session
                                                renameInput = session.title
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Rename chat",
                                                tint = colors.textTertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteSession(session.id) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Delete chat",
                                                tint = NexusGoogleRed.copy(alpha = 0.8f),
                                                modifier = Modifier.size(16.dp)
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
    }

    // Rename Dialog
    val editing = renameTarget
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = Color.White,
            title = { Text("Rename Chat", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = {
                GlassTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    placeholder = "Chat title...",
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameSession(editing.id, renameInput)
                        renameTarget = null
                    }
                ) {
                    Text("Save", color = NexusGoogleBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun AiModeSparkleBadge(isThinking: Boolean = false) {
    val reduceMotion = rememberReduceMotion()
    val infinite = rememberInfiniteTransition(label = "aiSparkle")
    val rawPulse by infinite.animateFloat(
        initialValue = 0.95f,
        targetValue = if (isThinking) 1.09f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isThinking) 850 else 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aiPulse"
    )
    val pulse = if (reduceMotion) 1f else rawPulse
    LiquidGlass(
        shape = CircleShape,
        useContentLayer = false,
        blurRadius = 22.dp,
        tintAlpha = 0.16f,
        rimWidth = 1.8.dp,
        rimBrushOverride = rememberNexusMultiColorBrush(alpha = 0.92f),
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(76.dp)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
    ) {
        Image(
            painter = painterResource(id = R.drawable.dino_logo),
            contentDescription = "Dino AI",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiAssistantMessageCard(
    content: String,
    citations: List<AiCitation>,
    followUps: List<String>,
    isStreamingBubble: Boolean,
    onCopy: () -> Unit,
    onCopyCode: (String) -> Unit,
    onOpenCitation: (String) -> Unit,
    onSelectFollowUp: (String) -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val reduceMotion = rememberReduceMotion()
    val multiRim = rememberNexusMultiColorBrush(alpha = 0.60f)
    val accentCycle = remember {
        listOf(NexusGoogleBlue, NexusVibrantPurple, NexusVibrantTeal, NexusGoogleGreen)
    }
    val infinite = rememberInfiniteTransition(label = "dinoLiveBadge")
    val livePulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dinoThinkingPulse"
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        GlassCard(
            elevated = true,
            rimBrushOverride = multiRim,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.dino_logo),
                            contentDescription = "Dino AI",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .graphicsLayer {
                                    if (isStreamingBubble && !reduceMotion) {
                                        scaleX = livePulse
                                        scaleY = livePulse
                                    }
                                }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isStreamingBubble) "Dino AI • Thinking" else "Dino AI",
                            style = Typography.labelLarge.copy(
                                color = NexusGoogleBlue,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    if (!isStreamingBubble && content.isNotBlank()) {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy answer",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (content.isBlank() && isStreamingBubble) {
                    Text(
                        text = "Searching live sources and synthesizing answer...",
                        style = Typography.bodyMedium.copy(
                            color = colors.textSecondary,
                            fontStyle = FontStyle.Italic
                        )
                    )
                } else {
                    MarkdownMessageBody(
                        markdown = if (isStreamingBubble) "$content ▍" else content,
                        onCopyCode = onCopyCode
                    )
                }

                if (citations.isNotEmpty()) {
                    Text(
                        text = "SOURCES",
                        style = Typography.labelSmall.copy(
                            color = colors.textTertiary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(citations.size) { idx ->
                            val citation = citations[idx]
                            CitationFaviconChip(
                                index = idx + 1,
                                citation = citation,
                                accent = accentCycle[idx % accentCycle.size],
                                onClick = { onOpenCitation(citation.url) }
                            )
                        }
                    }
                }

                if (!isStreamingBubble && !content.trim().endsWith("Answered by Dino", ignoreCase = true)) {
                    Text(
                        text = "Answered by Dino",
                        style = Typography.labelSmall.copy(
                            color = colors.textTertiary,
                            fontStyle = FontStyle.Italic
                        )
                    )
                }
            }
        }

        if (followUps.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                followUps.forEachIndexed { idx, followUp ->
                    GlassChip(
                        label = followUp,
                        selected = false,
                        accentColor = accentCycle[idx % accentCycle.size],
                        onClick = { onSelectFollowUp(followUp) },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CitationFaviconChip(
    index: Int,
    citation: AiCitation,
    accent: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    val faviconUrl = citation.faviconUrl.takeIf { it.isNotBlank() }
        ?: "https://www.google.com/s2/favicons?sz=64&domain=${Uri.encode(citation.domain)}"

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.72f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .widthIn(max = 210.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
        ) {
            Text(
                text = "$index",
                style = Typography.labelSmall.copy(
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        AsyncImage(
            model = ImageRequest.Builder(context).data(faviconUrl).crossfade(true).build(),
            contentDescription = citation.domain,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = citation.domain.ifBlank { "source" },
                style = Typography.labelSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (citation.title.isNotBlank()) {
                Text(
                    text = citation.title,
                    style = Typography.labelSmall.copy(
                        color = colors.textTertiary,
                        fontSize = 10.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Default.OpenInBrowser,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
    }
}

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class Bullet(val text: String) : MdBlock()
    data class Numbered(val number: String, val text: String) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
}

@Composable
private fun MarkdownMessageBody(
    markdown: String,
    onCopyCode: (String) -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val blocks = remember(markdown) {
        runCatching { parseMarkdownBlocks(markdown) }.getOrElse { listOf(MdBlock.Paragraph(markdown)) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style: TextStyle = when (block.level) {
                        1 -> Typography.titleLarge
                        2 -> Typography.titleMedium
                        else -> Typography.titleSmall
                    }.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                    Text(
                        text = parseInlineMarkdown(block.text, colors.textPrimary),
                        style = style
                    )
                }
                is MdBlock.Paragraph -> {
                    Text(
                        text = parseInlineMarkdown(block.text, colors.textPrimary),
                        style = Typography.bodyMedium.copy(color = colors.textPrimary, lineHeight = 22.sp)
                    )
                }
                is MdBlock.Bullet -> {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "•",
                            style = Typography.bodyMedium.copy(
                                color = NexusGoogleBlue,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(end = 8.dp, start = 4.dp)
                        )
                        Text(
                            text = parseInlineMarkdown(block.text, colors.textPrimary),
                            style = Typography.bodyMedium.copy(color = colors.textPrimary, lineHeight = 22.sp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MdBlock.Numbered -> {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${block.number}.",
                            style = Typography.bodyMedium.copy(
                                color = NexusVibrantPurple,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(end = 8.dp, start = 2.dp)
                        )
                        Text(
                            text = parseInlineMarkdown(block.text, colors.textPrimary),
                            style = Typography.bodyMedium.copy(color = colors.textPrimary, lineHeight = 22.sp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MdBlock.CodeBlock -> {
                    GlassInsetBox(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = block.language.ifBlank { "code" },
                                    style = Typography.labelSmall.copy(color = NexusVibrantTeal)
                                )
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy code",
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onCopyCode(block.code) }
                                )
                            }
                            Text(
                                text = block.code,
                                style = Typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textPrimary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val out = mutableListOf<MdBlock>()
    var inCode = false
    var codeLang = ""
    val codeBuf = mutableListOf<String>()
    val paraBuf = mutableListOf<String>()

    fun flushPara() {
        if (paraBuf.isNotEmpty()) {
            out.add(MdBlock.Paragraph(paraBuf.joinToString(" ")))
            paraBuf.clear()
        }
    }

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            flushPara()
            if (!inCode) {
                inCode = true
                codeLang = trimmed.removePrefix("```").trim()
                codeBuf.clear()
            } else {
                out.add(MdBlock.CodeBlock(codeLang, codeBuf.joinToString("\n")))
                inCode = false
                codeLang = ""
                codeBuf.clear()
            }
            continue
        }
        if (inCode) {
            codeBuf.add(line)
            continue
        }
        if (trimmed.isBlank()) {
            flushPara()
            continue
        }
        when {
            trimmed.startsWith("### ") -> {
                flushPara()
                out.add(MdBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            }
            trimmed.startsWith("## ") -> {
                flushPara()
                out.add(MdBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            }
            trimmed.startsWith("# ") -> {
                flushPara()
                out.add(MdBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                flushPara()
                out.add(MdBlock.Bullet(trimmed.drop(2).trim()))
            }
            "^\\d+\\.\\s+.*".toRegex().matches(trimmed) -> {
                flushPara()
                val dot = trimmed.indexOf('.')
                out.add(MdBlock.Numbered(trimmed.substring(0, dot), trimmed.substring(dot + 1).trim()))
            }
            else -> paraBuf.add(trimmed)
        }
    }
    if (inCode && codeBuf.isNotEmpty()) {
        out.add(MdBlock.CodeBlock(codeLang, codeBuf.joinToString("\n")))
    }
    flushPara()
    return out
}

private fun parseInlineMarkdown(text: String, defaultColor: Color): AnnotatedString {
    return runCatching {
        val tokenRegex = "(\\*\\*[^*]+\\*\\*|\\*[^*]+\\*|`[^`]+`|\\[\\d+\\])".toRegex()
        buildAnnotatedString {
            var idx = 0
            for (match in tokenRegex.findAll(text)) {
                if (match.range.first > idx) {
                    append(text.substring(idx, match.range.first))
                }
                val tok = match.value
                when {
                    tok.startsWith("**") && tok.endsWith("**") && tok.length > 4 -> {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = defaultColor)) {
                            append(tok.substring(2, tok.length - 2))
                        }
                    }
                    tok.startsWith("*") && tok.endsWith("*") && tok.length > 2 -> {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = defaultColor)) {
                            append(tok.substring(1, tok.length - 1))
                        }
                    }
                    tok.startsWith("`") && tok.endsWith("`") && tok.length > 2 -> {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = Color(0x160F172A),
                                color = NexusVibrantPurple
                            )
                        ) {
                            append(" ${tok.substring(1, tok.length - 1)} ")
                        }
                    }
                    tok.startsWith("[") && tok.endsWith("]") -> {
                        withStyle(
                            SpanStyle(
                                color = NexusGoogleBlue,
                                fontWeight = FontWeight.Bold,
                                background = NexusGoogleBlue.copy(alpha = 0.12f)
                            )
                        ) {
                            append(" $tok ")
                        }
                    }
                    else -> append(tok)
                }
                idx = match.range.last + 1
            }
            if (idx < text.length) {
                append(text.substring(idx))
            }
        }
    }.getOrElse { AnnotatedString(text) }
}

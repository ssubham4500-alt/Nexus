package com.example.nexus.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.nexus.model.Screen
import com.example.nexus.model.SearchHistoryItem
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassGroupDivider
import com.example.ui.theme.GlassGroupedSection
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LiquidGlass
import com.example.ui.theme.LocalAnimatedVisibilityScope
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.LocalSharedTransitionScope
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusMultiColorStops
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.NexusVibrantTeal
import com.example.ui.theme.Typography
import com.example.ui.theme.rememberNexusMultiColorBrush
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    query: String,
    activeCategory: String,
    suggestions: List<String>,
    recentHistory: List<SearchHistoryItem>,
    bookmarksCount: Int = 0,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onSearch: (String?) -> Unit,
    onNavigate: (Screen) -> Unit,
    onOpenAiMode: (String?) -> Unit = {},
    onVoiceSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val colors = LocalLiquidGlassColors.current
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good Morning"
            hour < 17 -> "Good Afternoon"
            else -> "Good Evening"
        }
    }

    val trendingTopics = listOf(
        "Python",
        "Instagram",
        "GitHub",
        "Deep Research AI",
        "OpenRouter",
        "SpaceX"
    )

    var logoEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { logoEntered = true }
    val logoScale by animateFloatAsState(
        targetValue = if (logoEntered) 1f else 0.88f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "homeLogoScale"
    )
    val wordmarkBrush = remember { Brush.horizontalGradient(NexusMultiColorStops) }
    val aiRimBrush = rememberNexusMultiColorBrush(alpha = 0.86f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Leave space for floating NexusHeader at scroll=0 while letting content scroll under it
        Spacer(modifier = Modifier.height(64.dp))

        // Time-based Safari Start Page Greeting
        Text(
            text = greeting,
            style = Typography.labelLarge.copy(
                color = NexusGoogleBlue,
                fontWeight = FontWeight.SemiBold
            ),
            modifier = Modifier.testTag("home_greeting")
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Large Centered NEXUS Official Logo with Multi-Color Glass Halo & Wordmark
        LiquidGlass(
            shape = RoundedCornerShape(28.dp),
            cornerRadiusHint = 28.dp,
            blurRadius = 22.dp,
            saturationBoost = 1.75f,
            tintAlpha = 0.14f,
            refractionStrength = 1.2f,
            zoomFactor = 1.08f,
            shadowBlur = 24.dp,
            shadowAlpha = 0.09f,
            rimBrushOverride = aiRimBrush,
            contentPadding = PaddingValues(14.dp),
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(94.dp)
                .graphicsLayer {
                    scaleX = logoScale
                    scaleY = logoScale
                }
                .testTag("home_official_logo")
        ) {
            Image(
                painter = painterResource(id = R.drawable.nexus_logo),
                contentDescription = "NEXUS Official Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "NEXUS",
            style = Typography.displaySmall.copy(
                brush = wordmarkBrush,
                fontWeight = FontWeight.ExtraBold
            ),
            modifier = Modifier.testTag("home_brand_title")
        )
        Text(
            text = "Independent Search • Dino AI • Deep Research",
            style = Typography.bodyMedium.copy(color = colors.textSecondary),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        // Floating Frosted Glass Search Bar (Shared Element Morph) + Suggestions Dropdown
        val sharedBarModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
            with(sharedTransitionScope) {
                Modifier.sharedElement(
                    rememberSharedContentState(key = "nexus_search_bar"),
                    animatedVisibilityScope = animatedVisibilityScope
                )
            }
        } else {
            Modifier
        }

        var searchLaunchPulse by remember { mutableStateOf(0) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 660.dp)
        ) {
            GlassTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Search NEXUS or enter website...",
                shape = RoundedCornerShape(26.dp),
                colorfulFocusRing = true,
                launchPulse = searchLaunchPulse,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onVoiceSearch,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("home_voice_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice search",
                                tint = NexusGoogleBlue,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        if (query.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(listOf(NexusGoogleBlue, NexusVibrantPurple)))
                                    .clickable {
                                        searchLaunchPulse++
                                        onSearch(null)
                                    }
                                    .testTag("home_submit_search_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Go",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    searchLaunchPulse++
                    onSearch(null)
                }),
                singleLine = true,
                testTag = "home_search_input",
                modifier = sharedBarModifier
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Sparkling Multi-Color "Dino AI" Pill
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                LiquidGlass(
                    shape = CircleShape,
                    blurRadius = 20.dp,
                    saturationBoost = 1.8f,
                    tintAlpha = 0.16f,
                    refractionStrength = 1.15f,
                    zoomFactor = 1.07f,
                    shadowBlur = 22.dp,
                    shadowAlpha = 0.09f,
                    rimWidth = 1.5.dp,
                    rimBrushOverride = aiRimBrush,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 46.dp)
                        .clip(CircleShape)
                        .clickable { onOpenAiMode(query.takeIf { it.isNotBlank() }) }
                        .testTag("home_ai_mode_button")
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
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (query.isBlank()) "Dino AI" else "Ask Dino AI",
                            style = Typography.labelLarge.copy(
                                brush = wordmarkBrush,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            // Live Suggestions & History Dropdown
            AnimatedVisibility(
                visible = suggestions.isNotEmpty() && query.isNotBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                GlassCard(
                    elevated = true,
                    padding = 6.dp,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .testTag("suggestions_container")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        suggestions.forEachIndexed { idx, suggestion ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onQueryChange(suggestion)
                                        onSearch(suggestion)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = NexusGoogleBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = suggestion,
                                    style = Typography.bodyMedium.copy(color = colors.textPrimary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (idx < suggestions.lastIndex) {
                                GlassGroupDivider()
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // iOS Safari Start Page: Quick-Access Glass Favorites Tiles
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 660.dp)
        ) {
            Text(
                text = "Favorites",
                style = Typography.titleMedium.copy(color = colors.textPrimary),
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SafariFavoriteTile(
                    icon = Icons.Default.Bookmark,
                    label = "Saved",
                    badge = if (bookmarksCount > 0) "$bookmarksCount" else null,
                    tint = NexusGoogleBlue,
                    onClick = { onNavigate(Screen.BOOKMARKS) },
                    modifier = Modifier.weight(1f),
                    testTag = "tile_bookmarks"
                )
                SafariFavoriteTile(
                    icon = Icons.Default.History,
                    label = "Recents",
                    badge = if (recentHistory.isNotEmpty()) "${recentHistory.size}" else null,
                    tint = NexusVibrantOrange,
                    onClick = { onNavigate(Screen.HISTORY) },
                    modifier = Modifier.weight(1f),
                    testTag = "tile_history"
                )
                SafariFavoriteTile(
                    icon = Icons.Default.Science,
                    label = "Research",
                    badge = null,
                    tint = NexusVibrantPurple,
                    onClick = { onNavigate(Screen.DEEP_RESEARCH) },
                    modifier = Modifier.weight(1f),
                    testTag = "tile_research"
                )
                SafariFavoriteTile(
                    icon = Icons.Default.Language,
                    label = "Sites",
                    badge = null,
                    tint = NexusVibrantTeal,
                    onClick = { onNavigate(Screen.NEXUS_SITES) },
                    modifier = Modifier.weight(1f),
                    testTag = "tile_nexus_sites"
                )
                SafariFavoriteTile(
                    icon = Icons.Default.Public,
                    label = "Submit",
                    badge = null,
                    tint = NexusGoogleGreen,
                    onClick = { onNavigate(Screen.SUBMIT) },
                    modifier = Modifier.weight(1f),
                    testTag = "tile_submit"
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Trending Searches Glass Pills
        Column(
            horizontalAlignment = Alignment.Start,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 660.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.TrendingUp,
                    contentDescription = null,
                    tint = NexusVibrantTeal,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Trending Now",
                    style = Typography.titleMedium.copy(color = colors.textPrimary)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                trendingTopics.forEachIndexed { idx, topic ->
                    val chipAccent = NexusMultiColorStops[idx % NexusMultiColorStops.size]
                    GlassChip(
                        label = topic,
                        selected = false,
                        accentColor = chipAccent,
                        icon = {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        },
                        onClick = {
                            onQueryChange(topic)
                            onSearch(topic)
                        }
                    )
                }
            }
        }

        // Recent Searches Grouped List
        if (recentHistory.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 660.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Recent Searches",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                    Text(
                        text = "See All",
                        style = Typography.labelMedium.copy(color = colors.accent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNavigate(Screen.HISTORY) }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                GlassGroupedSection {
                    recentHistory.take(4).forEachIndexed { idx, item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    onQueryChange(item.query)
                                    onSearch(item.query)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = item.query,
                                style = Typography.bodyMedium.copy(color = colors.textPrimary),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (idx < recentHistory.take(4).lastIndex) {
                            GlassGroupDivider()
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Clean Frosted Footer Links
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            FooterLink("About NEXUS") { onNavigate(Screen.ABOUT) }
            Text("•", color = colors.textTertiary)
            FooterLink("Settings") { onNavigate(Screen.SETTINGS) }
            Text("•", color = colors.textTertiary)
            FooterLink("Orbit ID") { onNavigate(Screen.PROFILE) }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SafariFavoriteTile(
    icon: ImageVector,
    label: String,
    badge: String?,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val colors = LocalLiquidGlassColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        LiquidGlass(
            shape = RoundedCornerShape(18.dp),
            cornerRadiusHint = 18.dp,
            blurRadius = 18.dp,
            saturationBoost = 1.7f,
            tintAlpha = 0.14f,
            refractionStrength = 1.15f,
            zoomFactor = 1.07f,
            shadowBlur = 20.dp,
            shadowAlpha = 0.08f,
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(62.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (badge != null) "$label ($badge)" else label,
            style = Typography.bodySmall.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FooterLink(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = Typography.bodySmall.copy(color = LocalLiquidGlassColors.current.textSecondary),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

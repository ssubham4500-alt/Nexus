package com.example.nexus.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed as staggeredItemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.nexus.data.ImageSaveHelper
import com.example.nexus.data.OfflineCreatorsAndStarsCatalog
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.ProductItem
import com.example.nexus.model.Screen
import com.example.nexus.model.SearchCategory
import com.example.nexus.model.SearchDocument
import com.example.nexus.model.SearchResponse
import com.example.nexus.model.calculatePersonAge
import com.example.nexus.model.normalizeImageQueryVariants
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassEmptyState
import com.example.ui.theme.GlassErrorState
import com.example.ui.theme.GlassGroupDivider
import com.example.ui.theme.GlassGroupedSection
import com.example.ui.theme.GlassIconButton
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassRadius
import com.example.ui.theme.GlassSkeletonLoader
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.GoogleLinkBlue
import com.example.ui.theme.LiquidGlass
import com.example.ui.theme.LiquidGlassPillGroup
import com.example.ui.theme.LocalAnimatedVisibilityScope
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.LocalSharedTransitionScope
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusGoogleRed
import com.example.ui.theme.NexusMultiColorStops
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPink
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.NexusVibrantTeal
import com.example.ui.theme.Typography
import com.example.ui.theme.liquidGlassSurface
import com.example.ui.theme.rememberNexusMultiColorBrush
import com.example.ui.theme.rememberReduceMotion
import kotlinx.coroutines.launch

@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalSharedTransitionApi::class
)
@Composable
fun ResultsScreen(
    query: String,
    activeCategory: String,
    response: SearchResponse?,
    isSearching: Boolean,
    isLoadingMore: Boolean = false,
    isAiExpanded: Boolean,
    headerCollapseFraction: Float = 0f,
    onHeaderCollapseFractionChange: (Float) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSearch: (String?) -> Unit,
    onCategoryChange: (String) -> Unit,
    onToggleAi: () -> Unit,
    onToggleAdultSafeFilter: (Boolean) -> Unit = {},
    onLoadMore: () -> Unit = {},
    isBookmarked: (String) -> Boolean,
    onToggleBookmark: (SearchDocument) -> Unit,
    onGoHome: () -> Unit,
    onAskAiMode: (String) -> Unit = {},
    onVoiceSearch: () -> Unit = {},
    onResultClick: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onClaimOrEditPerson: (String) -> Unit = {},
    onReportPersonError: (KnowledgePanelPerson, String) -> Unit = { _, _ -> },
    canEditPerson: (KnowledgePanelPerson) -> Boolean = { false },
    onVerifyPersonBadge: (String, String, (Result<KnowledgePanelPerson>) -> Unit) -> Unit = { _, _, _ -> },
    onNavigate: (Screen) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val colors = LocalLiquidGlassColors.current
    val scope = rememberCoroutineScope()
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    val webListState = rememberLazyListState()
    val newsListState = rememberLazyListState()
    val videosListState = rememberLazyListState()
    val imagesStaggeredState = rememberLazyStaggeredGridState()

    val categories = remember { SearchCategory.values().toList() }
    val selectedCategoryIdx = categories.indexOfFirst { it.label == activeCategory }.coerceAtLeast(0)

    // Image viewer & context menu states
    var viewerInitialIndex by remember { mutableStateOf<Int?>(null) }
    var contextMenuImageDoc by remember { mutableStateOf<SearchDocument?>(null) }
    val failedImageIds = remember(response?.query, response?.category, response?.adultSafeFilterActive) {
        mutableStateListOf<String>()
    }

    fun openUrl(url: String, clickReportUrl: String? = url) {
        if (!clickReportUrl.isNullOrBlank()) {
            onResultClick(clickReportUrl)
        }
        if (url.isNotBlank()) {
            onOpenUrl(url)
        }
    }

    fun copyLink(label: String, url: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, url))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun shareLink(title: String, url: String) {
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, if (title.isNotBlank()) "$title\n$url" else url)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share"))
    }

    val imageDocs = remember(response?.results, failedImageIds.size) {
        (response?.results ?: emptyList()).filter { doc ->
            val u = doc.imageUrl ?: doc.thumbnailUrl
            !u.isNullOrBlank() && doc.id !in failedImageIds
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val resultsListPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 12.dp,
        bottom = navBottom + 28.dp
    )

    val isAtTopOfList by remember(activeCategory) {
        derivedStateOf {
            when (activeCategory) {
                "Images" -> imagesStaggeredState.firstVisibleItemIndex == 0 && imagesStaggeredState.firstVisibleItemScrollOffset == 0
                "Videos" -> videosListState.firstVisibleItemIndex == 0 && videosListState.firstVisibleItemScrollOffset == 0
                "News" -> newsListState.firstVisibleItemIndex == 0 && newsListState.firstVisibleItemScrollOffset == 0
                else -> webListState.firstVisibleItemIndex == 0 && webListState.firstVisibleItemScrollOffset == 0
            }
        }
    }

    // Infinite scroll trigger when scrolling near bottom of Images staggered grid
    val shouldLoadMoreImages by remember(imageDocs.size, response?.hasMore) {
        derivedStateOf {
            val lastVisible = imagesStaggeredState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            imageDocs.isNotEmpty() && (response?.hasMore == true) && lastVisible >= (imageDocs.size - 3)
        }
    }
    LaunchedEffect(shouldLoadMoreImages, activeCategory, isLoadingMore) {
        if (activeCategory == "Images" && shouldLoadMoreImages && !isLoadingMore && !isSearching) {
            onLoadMore()
        }
    }

    LaunchedEffect(isAtTopOfList) {
        if (isAtTopOfList && headerCollapseFraction > 0f) {
            onHeaderCollapseFractionChange(0f)
        }
    }

    val nestedScrollConnection = remember(headerCollapseFraction) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < -3f) {
                    val next = (headerCollapseFraction + (-dy / 160f)).coerceIn(0f, 1f)
                    if (next != headerCollapseFraction) onHeaderCollapseFractionChange(next)
                } else if (dy > 4f) {
                    val next = (headerCollapseFraction - (dy / 140f)).coerceIn(0f, 1f)
                    if (next != headerCollapseFraction) onHeaderCollapseFractionChange(next)
                }
                return Offset.Zero
            }
        }
    }

    val topHeaderPadding by animateDpAsState(
        targetValue = (62.dp * (1f - headerCollapseFraction)).coerceAtLeast(8.dp),
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
        label = "resultsTopHeaderGap"
    )

    val multiRimBrush = rememberNexusMultiColorBrush(alpha = 0.72f)
    val aiTitleBrush = remember { Brush.horizontalGradient(NexusMultiColorStops) }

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

    fun categoryAccent(cat: SearchCategory): Color = when (cat) {
        SearchCategory.ALL -> NexusGoogleBlue
        SearchCategory.IMAGES -> NexusVibrantPink
        SearchCategory.NEWS -> NexusGoogleRed
        SearchCategory.VIDEOS -> NexusGoogleGreen
        SearchCategory.WEBSITES -> NexusVibrantTeal
    }

    // Strict Vertical Column Layout: Pinned Search+Tabs on Top, Non-Overlapping Results Viewport Below!
    Column(modifier = modifier.fillMaxSize()) {
        // === PINNED TOP CHROME: SMALL LOGO + SHARED SEARCH BAR + DRAG-TO-SELECT COLORFUL TABS ===
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = topHeaderPadding, start = 16.dp, end = 16.dp, bottom = 10.dp)
                .zIndex(5f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                LiquidGlass(
                    shape = CircleShape,
                    useContentLayer = false,
                    blurRadius = 22.dp,
                    saturationBoost = 1.75f,
                    tintAlpha = 0.14f,
                    refractionStrength = 1.2f,
                    zoomFactor = 1.08f,
                    shadowBlur = 22.dp,
                    shadowAlpha = 0.09f,
                    contentPadding = PaddingValues(10.dp),
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onGoHome
                        )
                        .testTag("results_header_small_logo")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.nexus_logo),
                        contentDescription = "NEXUS Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))
                var resultsSearchPulse by remember { mutableStateOf(0) }

                GlassTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = "Search NEXUS...",
                    shape = CircleShape,
                    useContentLayer = false,
                    colorfulFocusRing = true,
                    launchPulse = resultsSearchPulse,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { onQueryChange("") },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onVoiceSearch,
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("results_voice_search_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "Voice search",
                                    tint = NexusGoogleBlue,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    resultsSearchPulse++
                                    onSearch(null)
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Submit search",
                                    tint = NexusGoogleBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        resultsSearchPulse++
                        onSearch(null)
                    }),
                    singleLine = true,
                    testTag = "results_search_input",
                    modifier = Modifier
                        .weight(1f)
                        .then(sharedBarModifier)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Interactive iOS 26 Drag-to-Select Liquid Glass Tab Pill Group with Google-style Tab Accents
            LiquidGlassPillGroup(
                items = categories,
                selectedIndex = selectedCategoryIdx,
                onItemSelected = { idx ->
                    onCategoryChange(categories[idx].label)
                },
                equalWidth = true,
                shape = CircleShape,
                itemHeight = 38.dp,
                containerPadding = 3.dp,
                useContentLayer = false,
                activeLensTintColor = ::categoryAccent,
                testTag = "results_category_tabs",
                modifier = Modifier.fillMaxWidth()
            ) { _, cat, isFocused ->
                val shortLabel = if (cat == SearchCategory.WEBSITES) "Web" else cat.label
                val tabColor = categoryAccent(cat)
                val icon = when (cat) {
                    SearchCategory.ALL -> Icons.Default.Search
                    SearchCategory.IMAGES -> Icons.Default.Image
                    SearchCategory.NEWS -> Icons.Default.Newspaper
                    SearchCategory.VIDEOS -> Icons.Default.Videocam
                    SearchCategory.WEBSITES -> Icons.Default.Language
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = cat.label,
                        tint = if (isFocused) tabColor else tabColor.copy(alpha = 0.78f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = shortLabel,
                        style = Typography.labelSmall.copy(
                            color = if (isFocused) tabColor else colors.textPrimary,
                            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // === SCROLLABLE RESULTS VIEWPORT (STARTS STRICTLY BELOW PINNED TAB ROW — ZERO OVERLAP) ===
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .nestedScroll(nestedScrollConnection)
        ) {
            Crossfade(
                targetState = Triple(isSearching, response?.errorMessage, activeCategory),
                animationSpec = tween(220),
                label = "resultsTabCrossfade"
            ) { (loading, errMsg, currentTab) ->
                if (loading) {
                LazyColumn(
                    contentPadding = resultsListPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    Text("Dino AI Overview", style = Typography.titleMedium.copy(color = colors.accent))
                                }
                                GlassSkeletonLoader(modifier = Modifier.fillMaxWidth().height(16.dp))
                                GlassSkeletonLoader(modifier = Modifier.fillMaxWidth(0.86f).height(16.dp))
                                GlassSkeletonLoader(modifier = Modifier.fillMaxWidth(0.65f).height(16.dp))
                            }
                        }
                    }
                    items(4) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassSkeletonLoader(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp))
                                GlassSkeletonLoader(modifier = Modifier.fillMaxWidth(0.82f).height(18.dp))
                                GlassSkeletonLoader(modifier = Modifier.fillMaxWidth().height(14.dp))
                                GlassSkeletonLoader(modifier = Modifier.fillMaxWidth(0.88f).height(14.dp))
                            }
                        }
                    }
                }
            } else if (errMsg != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 24.dp)
                ) {
                    GlassErrorState(
                        message = errMsg,
                        onRetry = { onSearch(query) }
                    )
                }
            } else if (
                response == null ||
                (currentTab == "Images" && imageDocs.isEmpty()) ||
                (currentTab != "Images" &&
                    response.results.isEmpty() &&
                    response.knowledgePanel == null &&
                    response.products.isEmpty())
            ) {
                val suggestedQueries = remember(query) {
                    normalizeImageQueryVariants(query).filter { !it.equals(query.trim(), ignoreCase = true) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if ((currentTab == "Images" || currentTab == "Videos") && response != null) {
                        SafeImageFilterBanner(
                            active = response.adultSafeFilterActive,
                            filteredCount = response.safeFilteredCount,
                            onToggle = onToggleAdultSafeFilter
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        GlassEmptyState(
                        title = "No $currentTab results found",
                        subtitle = if (currentTab == "Images") {
                            "Try a suggested query variant, search all web results, or refresh."
                        } else {
                            "Try refining your search terms or switching to another category."
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(30.dp)
                            )
                        },
                        actionButton = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (currentTab == "Images" && suggestedQueries.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        suggestedQueries.take(3).forEach { variant ->
                                            GlassChip(
                                                label = variant,
                                                selected = false,
                                                accentColor = NexusVibrantPink,
                                                onClick = {
                                                    onQueryChange(variant)
                                                    onSearch(variant)
                                                }
                                            )
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (currentTab == "Images") {
                                        GlassButton(onClick = { onCategoryChange("All") }) {
                                            Text("Search the web", style = Typography.labelLarge.copy(color = colors.accent))
                                        }
                                    }
                                    GlassButton(onClick = { onSearch(query) }, isPrimary = true) {
                                        Text("Refresh Search", style = Typography.labelLarge.copy(color = Color.White))
                                    }
                                }
                            }
                        }
                    )
                    }
                }
            } else if (currentTab == "Images") {
                // === IMAGES TAB (STAGGERED MASONRY GRID, NO TEXT UNDER IMAGES, SHIMMER, INFINITE SCROLL, LONG-PRESS -> DOWNLOAD) ===
                LazyVerticalStaggeredGrid(
                    state = imagesStaggeredState,
                    columns = StaggeredGridCells.Fixed(2),
                    contentPadding = resultsListPadding,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("images_results_grid")
                ) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        ResultsMetaBar(response = response)
                    }

                    item(span = StaggeredGridItemSpan.FullLine) {
                        SafeImageFilterBanner(
                            active = response.adultSafeFilterActive,
                            filteredCount = response.safeFilteredCount,
                            onToggle = onToggleAdultSafeFilter
                        )
                    }

                    staggeredItemsIndexed(imageDocs, key = { i, d -> "${d.id}_$i" }) { idx, doc ->
                        val primaryThumb = doc.thumbnailUrl?.takeIf { it.isNotBlank() } ?: doc.imageUrl.orEmpty()
                        val fullFallback = doc.imageUrl?.takeIf { it.isNotBlank() && it != primaryThumb }
                        var useFallback by remember(doc.id, primaryThumb) { mutableStateOf(false) }
                        val activeImgUrl = if (useFallback && fullFallback != null) fullFallback else primaryThumb
                        var loadState by remember(activeImgUrl) { mutableIntStateOf(0) } // 0=loading, 1=ok, 2=err
                        val tileRatio = remember(doc.width, doc.height, idx) {
                            val w = doc.width
                            val h = doc.height
                            if (w != null && h != null && h > 0) {
                                (w.toFloat() / h.toFloat()).coerceIn(0.72f, 1.45f)
                            } else {
                                when (idx % 4) {
                                    0 -> 0.85f
                                    1 -> 1.18f
                                    2 -> 0.98f
                                    else -> 1.26f
                                }
                            }
                        }

                        StaggeredGlassEntrance(index = idx) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(tileRatio)
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(18.dp),
                                        fillColor = colors.surfaceElevated,
                                        shadowElevation = 7.dp
                                    )
                                    .combinedClickable(
                                        onClick = { viewerInitialIndex = idx },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            contextMenuImageDoc = doc
                                        }
                                    )
                                    .testTag("image_card_${doc.id}")
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(activeImgUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = doc.altText ?: doc.title,
                                    contentScale = ContentScale.Crop,
                                    onLoading = { loadState = 0 },
                                    onSuccess = { loadState = 1 },
                                    onError = {
                                        if (!useFallback && fullFallback != null) {
                                            useFallback = true
                                        } else {
                                            loadState = 2
                                            if (doc.id !in failedImageIds) {
                                                failedImageIds.add(doc.id)
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(18.dp))
                                )

                                if (loadState == 0) {
                                    GlassSkeletonLoader(
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }

                    if (isLoadingMore) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            GlassSkeletonLoader(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                            )
                        }
                    }

                    if (response.relatedQueries.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            PeopleAlsoSearchForSection(
                                queries = response.relatedQueries,
                                onSelect = { q ->
                                    onQueryChange(q)
                                    onSearch(q)
                                }
                            )
                        }
                    }
                }
            } else if (currentTab == "Videos") {
                // === VIDEOS TAB (16:9 THUMBNAIL, PLAY PILL, DURATION, CHANNEL & VIEWS, ZERO WIKIPEDIA) ===
                LazyColumn(
                    state = videosListState,
                    contentPadding = resultsListPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("videos_results_list")
                ) {
                    item { ResultsMetaBar(response = response) }

                    item {
                        SafeImageFilterBanner(
                            active = response.adultSafeFilterActive,
                            filteredCount = response.safeFilteredCount,
                            onToggle = onToggleAdultSafeFilter
                        )
                    }

                    itemsIndexed(response.results, key = { i, d -> "${d.id}_$i" }) { idx, doc ->
                        val thumbUrl = doc.thumbnailUrl ?: doc.imageUrl
                        var thumbState by remember(thumbUrl) { mutableIntStateOf(if (thumbUrl.isNullOrBlank()) 2 else 0) }
                        var menuOpen by remember { mutableStateOf(false) }

                        StaggeredGlassEntrance(index = idx) {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openUrl(doc.videoUrl ?: doc.url, doc.url) }
                                    .testTag("video_card_${doc.id}")
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF0F172A))
                                    ) {
                                        if (!thumbUrl.isNullOrBlank() && thumbState != 2) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(thumbUrl)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = doc.title,
                                                contentScale = ContentScale.Crop,
                                                onLoading = { thumbState = 0 },
                                                onSuccess = { thumbState = 1 },
                                                onError = { thumbState = 2 },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            if (thumbState == 0) {
                                                GlassSkeletonLoader(
                                                    shape = RoundedCornerShape(16.dp),
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(Color(0xFF1E293B), Color(0xFF0F172A))
                                                        )
                                                    )
                                            )
                                        }

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .liquidGlassSurface(
                                                    shape = CircleShape,
                                                    fillColor = Color(0xD9FFFFFF),
                                                    shadowElevation = 10.dp
                                                )
                                                .align(Alignment.Center)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Play video",
                                                tint = colors.accent,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }

                                        if (!doc.duration.isNullOrBlank()) {
                                            Text(
                                                text = doc.duration,
                                                style = Typography.labelSmall.copy(
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(8.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xB80F172A))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = doc.title,
                                                style = Typography.titleMedium.copy(
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            val metaParts = listOfNotNull(
                                                doc.channel?.takeIf { it.isNotBlank() } ?: doc.domain,
                                                doc.views?.takeIf { it.isNotBlank() },
                                                doc.publishedAt?.takeIf { it.isNotBlank() }
                                            )
                                            Text(
                                                text = metaParts.joinToString(" • "),
                                                style = Typography.bodySmall.copy(color = colors.textSecondary),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        ResultOverflowMenu(
                                            expanded = menuOpen,
                                            onExpandedChange = { menuOpen = it },
                                            isBookmarked = isBookmarked(doc.url),
                                            onOpen = { openUrl(doc.videoUrl ?: doc.url, doc.url) },
                                            onToggleBookmark = { onToggleBookmark(doc) },
                                            onShare = { shareLink(doc.title, doc.url) },
                                            onCopy = { copyLink("Video link", doc.url) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (response.relatedQueries.isNotEmpty()) {
                        item {
                            PeopleAlsoSearchForSection(
                                queries = response.relatedQueries,
                                onSelect = { q ->
                                    onQueryChange(q)
                                    onSearch(q)
                                }
                            )
                        }
                    }
                }
            } else if (currentTab == "News") {
                // === NEWS TAB (GOOGLE NEWS CARD: FAVICON + SOURCE + RELATIVE TIME, HEADLINE, RIGHT THUMB) ===
                LazyColumn(
                    state = newsListState,
                    contentPadding = resultsListPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("news_results_list")
                ) {
                    item { ResultsMetaBar(response = response) }

                    itemsIndexed(response.results, key = { i, d -> "${d.id}_$i" }) { idx, doc ->
                        var menuOpen by remember { mutableStateOf(false) }
                        val thumbUrl = doc.thumbnailUrl ?: doc.imageUrl
                        var thumbState by remember(thumbUrl) { mutableIntStateOf(if (thumbUrl.isNullOrBlank()) 2 else 0) }

                        StaggeredGlassEntrance(index = idx) {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openUrl(doc.url) }
                                    .testTag("news_card_${doc.id}")
                            ) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        SiteFavicon(
                                            domain = doc.domain,
                                            faviconUrl = doc.faviconUrl,
                                            size = 20.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = doc.publisher?.takeIf { it.isNotBlank() } ?: doc.domain,
                                            style = Typography.labelMedium.copy(
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!doc.publishedAt.isNullOrBlank()) {
                                            Text(
                                                text = " • ${doc.publishedAt}",
                                                style = Typography.bodySmall.copy(color = colors.textTertiary),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                        ResultOverflowMenu(
                                            expanded = menuOpen,
                                            onExpandedChange = { menuOpen = it },
                                            isBookmarked = isBookmarked(doc.url),
                                            onOpen = { openUrl(doc.url) },
                                            onToggleBookmark = { onToggleBookmark(doc) },
                                            onShare = { shareLink(doc.title, doc.url) },
                                            onCopy = { copyLink("Article link", doc.url) }
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = doc.title,
                                                style = Typography.titleMedium.copy(
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (doc.snippet.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = doc.snippet,
                                                    style = Typography.bodySmall.copy(color = colors.textSecondary),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (!thumbUrl.isNullOrBlank() && thumbState != 2) {
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(86.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(thumbUrl)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = doc.title,
                                                    contentScale = ContentScale.Crop,
                                                    onLoading = { thumbState = 0 },
                                                    onSuccess = { thumbState = 1 },
                                                    onError = { thumbState = 2 },
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (thumbState == 0) {
                                                    GlassSkeletonLoader(
                                                        shape = RoundedCornerShape(14.dp),
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (response.relatedQueries.isNotEmpty()) {
                        item {
                            PeopleAlsoSearchForSection(
                                queries = response.relatedQueries,
                                onSelect = { q ->
                                    onQueryChange(q)
                                    onSearch(q)
                                }
                            )
                        }
                    }
                }
            } else {
                // === GOOGLE MOBILE WEB RESULTS (All / Websites) ===
                LazyColumn(
                    state = webListState,
                    contentPadding = resultsListPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("web_results_list")
                ) {
                    item { ResultsMetaBar(response = response) }

                    // 1. Shopping Products Carousel (Google Shopping style)
                    if (response.products.isNotEmpty() && currentTab == "All") {
                        item(key = "shopping_products_carousel") {
                            ProductsCarouselSection(
                                products = response.products,
                                onProductClick = { prod -> openUrl(prod.productUrl, prod.productUrl) }
                            )
                        }
                    }

                    // 2. Knowledge Panel Personality Card (Google Knowledge Panel style)
                    val kp = response.knowledgePanel
                    if (kp != null && currentTab == "All") {
                        item(key = "knowledge_panel_${kp.id}") {
                            KnowledgePanelSection(
                                person = kp,
                                canEdit = canEditPerson(kp),
                                onOpenUrl = { url -> openUrl(url, url) },
                                onSearchRelated = { relQuery ->
                                    onQueryChange(relQuery)
                                    onSearch(relQuery)
                                },
                                onClaimOrEdit = { name -> onClaimOrEditPerson(name) },
                                onVerifyBadge = { onVerifyPersonBadge(kp.id, kp.website) { } },
                                onReportError = { p, reason -> onReportPersonError(p, reason) },
                                onAskDino = { prompt -> onAskAiMode(prompt) }
                            )
                        }
                    }

                    // 3. Expandable Dino AI Overview Card (Multi-Color Rim + Continue in Dino AI CTA)
                    if (response.aiSummary != null) {
                        item {
                            GlassCard(
                                elevated = true,
                                rimBrushOverride = multiRimBrush,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_overview_card")
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 40.dp)
                                            .clickable { onToggleAi() }
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.dino_logo),
                                            contentDescription = "Dino AI",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Dino AI Overview",
                                            style = Typography.titleMedium.copy(
                                                brush = aiTitleBrush,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = if (isAiExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (isAiExpanded) "Collapse overview" else "Expand overview",
                                            tint = colors.textSecondary
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = isAiExpanded,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Column(modifier = Modifier.padding(top = 8.dp)) {
                                            val formattedSummary = remember(response.aiSummary) {
                                                parseAiBoldText(response.aiSummary)
                                            }
                                            Text(
                                                text = formattedSummary,
                                                style = Typography.bodyMedium.copy(color = colors.textPrimary)
                                            )
                                            if (!response.aiSummary.trim().endsWith("Answered by Dino", ignoreCase = true)) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = "Answered by Dino",
                                                    style = Typography.labelSmall.copy(color = colors.textTertiary)
                                                )
                                            }
                                            if (response.citedSources.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(12.dp))
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(response.citedSources.size) { cIdx ->
                                                        val source = response.citedSources[cIdx]
                                                        GlassChip(
                                                            label = source.domain,
                                                            selected = false,
                                                            accentColor = NexusMultiColorStops[cIdx % NexusMultiColorStops.size],
                                                            onClick = { openUrl(source.url) }
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(12.dp))
                                            GlassChip(
                                                label = "Continue in Dino AI",
                                                selected = true,
                                                accentColor = NexusVibrantPurple,
                                                onClick = { onAskAiMode(query) },
                                                icon = {
                                                    Image(
                                                        painter = painterResource(id = R.drawable.dino_logo),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clip(CircleShape)
                                                    )
                                                },
                                                testTag = "results_ask_ai_mode_btn"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Google Mobile Style Web Result Cards
                    itemsIndexed(response.results, key = { i, d -> "${d.id}_$i" }) { idx, doc ->
                        var menuOpen by remember { mutableStateOf(false) }
                        val thumbUrl = doc.thumbnailUrl ?: doc.imageUrl
                        var thumbState by remember(thumbUrl) { mutableIntStateOf(if (thumbUrl.isNullOrBlank()) 2 else 0) }
                        val displaySiteName = doc.source.ifBlank { doc.domain }

                        StaggeredGlassEntrance(index = idx) {
                            GlassCard(
                                elevated = doc.isNavigational,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("result_card_${doc.id}")
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Top Favicon + Site Name + URL Breadcrumb + 3-dot Menu
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        SiteFavicon(
                                            domain = doc.domain,
                                            faviconUrl = doc.faviconUrl,
                                            size = 28.dp
                                        )

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = displaySiteName,
                                                    style = Typography.labelLarge.copy(
                                                        color = colors.textPrimary,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (doc.isNavigational) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        imageVector = Icons.Default.Verified,
                                                        contentDescription = "Official site",
                                                        tint = colors.accent,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = doc.url,
                                                style = Typography.bodySmall.copy(color = colors.textTertiary),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        ResultOverflowMenu(
                                            expanded = menuOpen,
                                            onExpandedChange = { menuOpen = it },
                                            isBookmarked = isBookmarked(doc.url),
                                            onOpen = { openUrl(doc.url) },
                                            onToggleBookmark = { onToggleBookmark(doc) },
                                            onShare = { shareLink(doc.title, doc.url) },
                                            onCopy = { copyLink("Result URL", doc.url) }
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Google Blue Title Link
                                    Text(
                                        text = doc.title,
                                        style = Typography.titleLarge.copy(
                                            color = GoogleLinkBlue,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { openUrl(doc.url) }
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Snippet + Optional Right Rounded Thumbnail
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = highlightQueryTerms(doc.snippet, query),
                                            style = Typography.bodyMedium.copy(color = Color(0xFF4D5156)),
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )

                                        if (!thumbUrl.isNullOrBlank() && thumbState != 2) {
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(thumbUrl)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = doc.title,
                                                    contentScale = ContentScale.Crop,
                                                    onLoading = { thumbState = 0 },
                                                    onSuccess = { thumbState = 1 },
                                                    onError = { thumbState = 2 },
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (thumbState == 0) {
                                                    GlassSkeletonLoader(
                                                        shape = RoundedCornerShape(14.dp),
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Official Sitelinks Grid
                                    if (doc.sitelinks.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            doc.sitelinks.forEach { sl ->
                                                GlassInsetBox(
                                                    padding = 8.dp,
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.clickable { openUrl(sl.url, doc.url) }
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = sl.title,
                                                            style = Typography.labelMedium.copy(color = colors.accent)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Icon(
                                                            imageVector = Icons.Default.OpenInBrowser,
                                                            contentDescription = null,
                                                            tint = colors.accent,
                                                            modifier = Modifier.size(13.dp)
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

                    if (response.hasMore) {
                        item {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                GlassButton(
                                    onClick = onLoadMore,
                                    enabled = !isLoadingMore,
                                    testTag = "load_more_button"
                                ) {
                                    Text("Load More Results", style = Typography.labelLarge)
                                }
                            }
                        }
                    }

                    if (response.relatedQueries.isNotEmpty()) {
                        item {
                            PeopleAlsoSearchForSection(
                                queries = response.relatedQueries,
                                onSelect = { q ->
                                    onQueryChange(q)
                                    onSearch(q)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Top 24.dp vertical white-to-transparent gradient fade at top of scrolling viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.94f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

    // === FULL-SCREEN GOOGLE IMAGES MODAL VIEWER (SWIPEABLE PAGER + DETAILS + RELATED IMAGES) ===
    val startIdx = viewerInitialIndex
    if (startIdx != null && imageDocs.isNotEmpty()) {
        FullScreenImageViewerDialog(
            images = imageDocs,
            initialIndex = startIdx.coerceIn(0, imageDocs.lastIndex),
            onDismiss = { viewerInitialIndex = null },
            onVisit = { doc ->
                viewerInitialIndex = null
                openUrl(doc.url)
            },
            onDownload = { doc ->
                val url = doc.imageUrl ?: doc.thumbnailUrl ?: doc.url
                scope.launch {
                    ImageSaveHelper.saveImageToGallery(context, url, doc.title)
                }
            },
            onShare = { doc ->
                shareLink(doc.title, doc.imageUrl ?: doc.url)
            }
        )
    }

    // === LONG-PRESS iOS LIQUID GLASS IMAGE CONTEXT SHEET ===
    val activeMenuDoc = contextMenuImageDoc
    if (activeMenuDoc != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val imgUrl = activeMenuDoc.imageUrl ?: activeMenuDoc.thumbnailUrl ?: activeMenuDoc.url
        ModalBottomSheet(
            onDismissRequest = { contextMenuImageDoc = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = GlassRadius.Sheet, topEnd = GlassRadius.Sheet),
            containerColor = colors.surfaceSheet,
            scrimColor = Color(0x280F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(imgUrl).crossfade(true).build(),
                        contentDescription = activeMenuDoc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeMenuDoc.title,
                            style = Typography.titleSmall.copy(color = colors.textPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeMenuDoc.domain,
                            style = Typography.bodySmall.copy(color = colors.textTertiary),
                            maxLines = 1
                        )
                    }
                }

                GlassGroupedSection {
                    ImageContextMenuRow(
                        icon = Icons.Default.Download,
                        label = "Download image",
                        tint = colors.accent,
                        onClick = {
                            contextMenuImageDoc = null
                            scope.launch {
                                ImageSaveHelper.saveImageToGallery(context, imgUrl, activeMenuDoc.title)
                            }
                        }
                    )
                    GlassGroupDivider()
                    ImageContextMenuRow(
                        icon = Icons.Default.Share,
                        label = "Share image",
                        tint = colors.textPrimary,
                        onClick = {
                            contextMenuImageDoc = null
                            shareLink(activeMenuDoc.title, imgUrl)
                        }
                    )
                    GlassGroupDivider()
                    ImageContextMenuRow(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy image link",
                        tint = colors.textPrimary,
                        onClick = {
                            contextMenuImageDoc = null
                            copyLink("Image link", imgUrl)
                        }
                    )
                    GlassGroupDivider()
                    ImageContextMenuRow(
                        icon = Icons.Default.OpenInBrowser,
                        label = "Open source page",
                        tint = colors.textPrimary,
                        onClick = {
                            contextMenuImageDoc = null
                            openUrl(activeMenuDoc.url)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FullScreenImageViewerDialog(
    images: List<SearchDocument>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onVisit: (SearchDocument) -> Unit,
    onDownload: (SearchDocument) -> Unit,
    onShare: (SearchDocument) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { images.size })
    val currentDoc = images[pagerState.currentPage.coerceIn(0, images.lastIndex)]

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val modalScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "viewerScale"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFAFFFFFF))
                .graphicsLayer {
                    scaleX = modalScale
                    scaleY = modalScale
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
            ) {
                // Top Glass Bar (Close + Download + Share)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    GlassIconButton(onClick = onDismiss, size = 44.dp, testTag = "image_viewer_close") {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close viewer",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(onClick = { onDownload(currentDoc) }, size = 44.dp, testTag = "image_viewer_download") {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Download image",
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        GlassIconButton(onClick = { onShare(currentDoc) }, size = 44.dp, testTag = "image_viewer_share") {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share image",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Swipeable HorizontalPager for High-Res Images
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .padding(horizontal = 16.dp)
                ) { page ->
                    val doc = images[page]
                    val imgUrl = doc.imageUrl ?: doc.thumbnailUrl ?: ""
                    var loadState by remember(imgUrl) { mutableIntStateOf(0) }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(24.dp),
                                fillColor = colors.surfaceElevated,
                                shadowElevation = 12.dp
                            )
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(imgUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = doc.title,
                            contentScale = ContentScale.Fit,
                            onLoading = { loadState = 0 },
                            onSuccess = { loadState = 1 },
                            onError = { loadState = 2 },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(24.dp))
                        )
                        if (loadState == 0) {
                            GlassSkeletonLoader(
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Title, Source & Primary Actions
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SiteFavicon(domain = currentDoc.domain, faviconUrl = currentDoc.faviconUrl, size = 22.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = currentDoc.domain,
                            style = Typography.labelMedium.copy(color = colors.textSecondary),
                            maxLines = 1
                        )
                    }
                    Text(
                        text = currentDoc.title,
                        style = Typography.titleLarge.copy(color = colors.textPrimary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlassButton(
                            onClick = { onVisit(currentDoc) },
                            isPrimary = true,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Visit", style = Typography.labelLarge.copy(color = Color.White))
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        GlassButton(
                            onClick = { onDownload(currentDoc) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save", style = Typography.labelLarge.copy(color = colors.accent))
                            }
                        }
                    }

                    // Related Images Grid Below
                    val relatedPairs = images.mapIndexed { idx, d -> idx to d }
                        .filter { (idx, _) -> idx != pagerState.currentPage }
                        .take(6)

                    if (relatedPairs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Related images",
                            style = Typography.titleMedium.copy(color = colors.textPrimary)
                        )
                        relatedPairs.chunked(2).forEach { rowItems ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowItems.forEach { (idx, relDoc) ->
                                    val relUrl = relDoc.thumbnailUrl ?: relDoc.imageUrl ?: ""
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1.1f)
                                            .liquidGlassSurface(
                                                shape = RoundedCornerShape(16.dp),
                                                fillColor = colors.surfaceElevated,
                                                shadowElevation = 6.dp
                                            )
                                            .clickable {
                                                scope.launch { pagerState.animateScrollToPage(idx) }
                                            }
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(relUrl).crossfade(true).build(),
                                            contentDescription = relDoc.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(16.dp))
                                        )
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ProductsCarouselSection(
    products: List<ProductItem>,
    onProductClick: (ProductItem) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("products_carousel_section")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ShoppingBag,
                contentDescription = null,
                tint = NexusGoogleBlue,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Products",
                style = Typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(products, key = { i, p -> "${p.id}_$i" }) { _, product ->
                GlassCard(
                    elevated = true,
                    padding = 12.dp,
                    modifier = Modifier
                        .width(196.dp)
                        .clickable { onProductClick(product) }
                        .testTag("product_card_${product.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .padding(8.dp)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(product.imageUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = product.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Text(
                            text = product.title,
                            style = Typography.labelLarge.copy(
                                color = GoogleLinkBlue,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.height(38.dp)
                        )

                        if (product.priceText.isNotBlank()) {
                            Text(
                                text = product.priceText,
                                style = Typography.titleMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                maxLines = 1
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SiteFavicon(
                                domain = product.storeDomain,
                                faviconUrl = product.storeLogoUrl.takeIf { it.isNotBlank() },
                                size = 18.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = product.storeName,
                                style = Typography.bodySmall.copy(color = colors.textSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (product.rating != null || product.deliveryInfo.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (product.rating != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = NexusVibrantOrange,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = String.format(java.util.Locale.US, "%.1f", product.rating),
                                            style = Typography.labelSmall.copy(color = colors.textPrimary)
                                        )
                                    }
                                }
                                if (product.deliveryInfo.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.LocalShipping,
                                            contentDescription = null,
                                            tint = NexusGoogleGreen,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = product.deliveryInfo,
                                            style = Typography.labelSmall.copy(color = NexusGoogleGreen),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        GlassInsetBox(
                            padding = 8.dp,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Shop now",
                                    style = Typography.labelMedium.copy(
                                        color = NexusGoogleBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.OpenInBrowser,
                                    contentDescription = null,
                                    tint = NexusGoogleBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun KnowledgePanelSection(
    person: KnowledgePanelPerson,
    canEdit: Boolean = false,
    onOpenUrl: (String) -> Unit,
    onSearchRelated: (String) -> Unit,
    onClaimOrEdit: (String) -> Unit,
    onVerifyBadge: () -> Unit = {},
    onReportError: (KnowledgePanelPerson, String) -> Unit,
    onAskDino: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    var overviewExpanded by remember(person.id) { mutableStateOf(true) }
    var reportOpen by remember { mutableStateOf(false) }
    var reportText by remember { mutableStateOf("") }
    var fullProfileOpen by remember(person.id) { mutableStateOf(false) }

    val computedAge = remember(person.dob, person.isDeceased, person.dod, person.age) {
        person.age ?: calculatePersonAge(person.dob, person.isDeceased, person.dod)
    }
    val fallbackPortraitUrl = remember(person.fullName, person.category) {
        OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(person.fullName, person.category).url
    }
    val displayPhotos = remember(person.id, person.photos, person.claimed, fallbackPortraitUrl) {
        if (person.photos.isNotEmpty()) person.photos
        else if (!person.claimed) listOf(
            com.example.nexus.model.PersonaPhoto(
                url = fallbackPortraitUrl,
                credit = "NEXUS Visual Index",
                license = "Web Portrait"
            )
        ) else emptyList()
    }

    GlassCard(
        elevated = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("knowledge_panel_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Header: Full name + Verified badge + Subtitle + Owner-only actions
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = person.fullName,
                            style = Typography.headlineSmall.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                        )
                        if (person.verified) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified profile",
                                tint = NexusGoogleBlue,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        val src = person.verificationSource.ifBlank { "NEXUS Verified Profile" }
                                        Toast.makeText(context, "Verified by $src", Toast.LENGTH_SHORT).show()
                                    }
                            )
                        }
                    }
                    if (person.subtitle.isNotBlank()) {
                        Text(
                            text = person.subtitle,
                            style = Typography.bodyMedium.copy(color = colors.textSecondary)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(
                        label = "Profile",
                        selected = true,
                        accentColor = NexusGoogleBlue,
                        onClick = { fullProfileOpen = true }
                    )
                    if (canEdit) {
                        if (!person.verified) {
                            GlassChip(
                                label = "Verify",
                                selected = false,
                                accentColor = NexusGoogleBlue,
                                onClick = {
                                    onVerifyBadge()
                                    Toast.makeText(context, "Applying verified badge...", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                        GlassChip(
                            label = "Edit",
                            selected = false,
                            accentColor = NexusVibrantPurple,
                            onClick = { onClaimOrEdit(person.fullName) }
                        )
                    } else {
                        GlassChip(
                            label = "Suggest Edit",
                            selected = false,
                            accentColor = NexusVibrantOrange,
                            onClick = { reportOpen = true }
                        )
                    }
                }
            }

            // Photos HorizontalPager with bottom-left credit/license scrim + animated pager indicator
            if (displayPhotos.isNotEmpty()) {
                val pagerState = rememberPagerState(pageCount = { displayPhotos.size })
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
                            .clip(RoundedCornerShape(18.dp))
                    ) { page ->
                        val ph = displayPhotos[page]
                        Box(modifier = Modifier.fillMaxSize()) {
                            PersonaPortraitImage(
                                url = ph.url,
                                personName = person.fullName,
                                fallbackUrl = fallbackPortraitUrl,
                                modifier = Modifier.fillMaxSize()
                            )
                            val creditLine = listOf(ph.credit, ph.license)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                            if (creditLine.isNotBlank()) {
                                Text(
                                    text = creditLine,
                                    style = Typography.labelSmall.copy(color = Color.White),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x990F172A))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (displayPhotos.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            repeat(displayPhotos.size) { idx ->
                                val active = idx == pagerState.currentPage
                                val dotWidth by animateDpAsState(
                                    targetValue = if (active) 18.dp else 7.dp,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                                    label = "kpDotWidth"
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(7.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) NexusGoogleBlue
                                            else colors.textTertiary.copy(alpha = 0.35f)
                                        )
                                )
                            }
                        }
                    }
                }
            }

            // 2-Column Key Fact Cards (Age/DOB/DOD, Location, Nationality, Height, Spouse/Family, Known For)
            val facts = buildList {
                if (computedAge != null || person.dob.isNotBlank()) {
                    val mainVal = when {
                        person.isDeceased && person.dod.isNotBlank() -> "Died ${person.dod}"
                        computedAge != null -> "$computedAge years"
                        else -> person.dob
                    }
                    val subVal = when {
                        person.isDeceased && person.dob.isNotBlank() -> "Born ${person.dob}"
                        person.dob.isNotBlank() -> person.dob
                        else -> ""
                    }
                    add(Triple(if (person.isDeceased) "Lifespan" else "Age", mainVal, subVal))
                }
                if (person.spouseOrFamily.isNotBlank()) {
                    add(Triple("Spouse / Family", person.spouseOrFamily, ""))
                }
                if (person.city.isNotBlank()) {
                    add(Triple("Location", person.city, person.nationality))
                } else if (person.nationality.isNotBlank()) {
                    add(Triple("Nationality", person.nationality, ""))
                }
                if (person.height.isNotBlank()) {
                    add(Triple("Height", person.height, ""))
                }
                if (person.knownFor.isNotBlank()) {
                    add(Triple("Known for", person.knownFor, person.category))
                }
            }

            facts.chunked(2).forEach { rowFacts ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rowFacts.forEach { (label, value, sub) ->
                        GlassInsetBox(
                            padding = 10.dp,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = label,
                                    style = Typography.labelSmall.copy(color = colors.textTertiary)
                                )
                                Text(
                                    text = value,
                                    style = Typography.titleSmall.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = Typography.bodySmall.copy(color = colors.textSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (rowFacts.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Collapsible Overview Bio + Clickable Source Link
            if (person.bio.isNotBlank()) {
                GlassInsetBox(padding = 12.dp, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { overviewExpanded = !overviewExpanded }
                        ) {
                            Text(
                                text = "Overview",
                                style = Typography.titleSmall.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (overviewExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle overview",
                                tint = colors.textSecondary
                            )
                        }
                        AnimatedVisibility(visible = overviewExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = person.bio,
                                    style = Typography.bodyMedium.copy(color = Color(0xFF334155))
                                )
                                val srcUrl = person.sourceUrl.ifBlank { person.website }
                                if (srcUrl.isNotBlank()) {
                                    Text(
                                        text = person.sourceLabel.ifBlank { srcUrl },
                                        style = Typography.labelMedium.copy(
                                            color = GoogleLinkBlue,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        modifier = Modifier.clickable { onOpenUrl(srcUrl) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Social Profile Links
            if (person.socialLinks.isNotEmpty() || person.website.isNotBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (person.website.isNotBlank()) {
                        GlassChip(
                            label = "Official Website",
                            selected = false,
                            accentColor = NexusGoogleBlue,
                            onClick = { onOpenUrl(person.website) }
                        )
                    }
                    person.socialLinks.entries.take(5).forEachIndexed { idx, (network, link) ->
                        GlassChip(
                            label = network.replaceFirstChar { it.uppercase() },
                            selected = false,
                            accentColor = NexusMultiColorStops[(idx + 1) % NexusMultiColorStops.size],
                            onClick = { onOpenUrl(link) }
                        )
                    }
                }
            }

            // What people are saying
            if (person.discussions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Forum,
                            contentDescription = null,
                            tint = NexusVibrantTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "What people are saying",
                            style = Typography.labelLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(person.discussions.take(4)) { item ->
                            GlassInsetBox(
                                padding = 10.dp,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .width(230.dp)
                                    .clickable { onOpenUrl(item.url) }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = item.domain,
                                        style = Typography.labelSmall.copy(color = NexusVibrantTeal)
                                    )
                                    Text(
                                        text = item.title,
                                        style = Typography.labelLarge.copy(color = colors.textPrimary),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.snippet.isNotBlank()) {
                                        Text(
                                            text = item.snippet,
                                            style = Typography.bodySmall.copy(color = colors.textSecondary),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Latest News
            if (person.latestNews.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Newspaper,
                            contentDescription = null,
                            tint = NexusGoogleRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Latest news",
                            style = Typography.labelLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    person.latestNews.take(3).forEach { news ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenUrl(news.url) }
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = news.title,
                                    style = Typography.bodyMedium.copy(
                                        color = GoogleLinkBlue,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOf(news.source, news.publishedAt).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = Typography.labelSmall.copy(color = colors.textTertiary)
                                )
                            }
                        }
                    }
                }
            }

            // Related People
            if (person.relatedPeople.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "People also search for",
                        style = Typography.labelLarge.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(person.relatedPeople.take(6)) { rel ->
                            GlassInsetBox(
                                padding = 8.dp,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .width(126.dp)
                                    .clickable { onSearchRelated(rel.query.ifBlank { rel.name }) }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val relFallback = remember(rel.name) {
                                        OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(rel.name, "").url
                                    }
                                    var relStage by remember(rel.photoUrl) { mutableIntStateOf(if (rel.photoUrl.isBlank()) 1 else 0) } // 0=primary, 1=fallback, 2=initials
                                    val relUrl = if (relStage == 0) rel.photoUrl else relFallback
                                    if (relStage != 2 && relUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(relUrl).crossfade(true).build(),
                                            contentDescription = rel.name,
                                            contentScale = ContentScale.Crop,
                                            onError = {
                                                relStage = if (relStage == 0 && relFallback != rel.photoUrl) 1 else 2
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(NexusGoogleBlue.copy(alpha = 0.08f))
                                        )
                                    } else {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(NexusGoogleBlue.copy(alpha = 0.12f))
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = NexusGoogleBlue)
                                        }
                                    }
                                    Text(
                                        text = rel.name,
                                        style = Typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Footer Actions: Ask Dino + Manage on personality.shivonex.com + Report Error
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip(
                        label = "Ask Dino",
                        selected = false,
                        accentColor = NexusVibrantPurple,
                        onClick = { onAskDino("Tell me about ${person.fullName}") }
                    )
                    Text(
                        text = "personality.shivonex.com",
                        style = Typography.labelSmall.copy(color = NexusGoogleBlue, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (canEdit) onClaimOrEdit(person.fullName)
                                else onOpenUrl("https://personality.shivonex.com/")
                            }
                            .padding(vertical = 4.dp, horizontal = 4.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { reportOpen = true }
                        .padding(vertical = 4.dp, horizontal = 6.dp)
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Report error", style = Typography.labelSmall.copy(color = colors.textTertiary))
                }
            }
        }
    }

    if (fullProfileOpen) {
        val profileSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { fullProfileOpen = false },
            sheetState = profileSheetState,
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = person.fullName,
                                style = Typography.headlineSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.ExtraBold)
                            )
                            if (person.verified) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = "Verified",
                                    tint = NexusGoogleBlue,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable {
                                            val src = person.verificationSource.ifBlank { "NEXUS Verified Profile" }
                                            Toast.makeText(context, "Verified by $src", Toast.LENGTH_SHORT).show()
                                        }
                                )
                            }
                        }
                        if (person.subtitle.isNotBlank()) {
                            Text(person.subtitle, style = Typography.bodyMedium.copy(color = colors.textSecondary))
                        }
                    }
                    if (canEdit) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!person.verified) {
                                GlassChip(
                                    label = "Verify Badge",
                                    selected = false,
                                    accentColor = NexusGoogleBlue,
                                    onClick = {
                                        onVerifyBadge()
                                        Toast.makeText(context, "Verified badge applied!", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                            GlassChip(
                                label = "Edit",
                                selected = true,
                                accentColor = NexusVibrantPurple,
                                onClick = {
                                    fullProfileOpen = false
                                    onClaimOrEdit(person.fullName)
                                }
                            )
                        }
                    } else {
                        GlassChip(
                            label = "Suggest Edit",
                            selected = false,
                            accentColor = NexusVibrantOrange,
                            onClick = {
                                fullProfileOpen = false
                                reportOpen = true
                            }
                        )
                    }
                }

                if (displayPhotos.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(displayPhotos) { ph ->
                            PersonaPortraitImage(
                                url = ph.url,
                                personName = person.fullName,
                                fallbackUrl = fallbackPortraitUrl,
                                modifier = Modifier
                                    .size(width = 210.dp, height = 180.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                    }
                }

                if (person.bio.isNotBlank()) {
                    GlassInsetBox(padding = 12.dp, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Biography", style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                            Text(person.bio, style = Typography.bodyMedium.copy(color = colors.textPrimary))
                        }
                    }
                }

                val profileDetails = listOfNotNull(
                    computedAge?.let { "Age" to "$it years" },
                    person.dob.takeIf { it.isNotBlank() }?.let { "Born" to it },
                    person.city.takeIf { it.isNotBlank() }?.let { "City" to it },
                    person.nationality.takeIf { it.isNotBlank() }?.let { "Nationality" to it },
                    person.spouseOrFamily.takeIf { it.isNotBlank() }?.let { "Family" to it },
                    person.height.takeIf { it.isNotBlank() }?.let { "Height" to it },
                    person.knownFor.takeIf { it.isNotBlank() }?.let { "Known for" to it }
                )
                if (profileDetails.isNotEmpty()) {
                    GlassInsetBox(padding = 12.dp, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Profile Attributes", style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                            profileDetails.forEach { (k, v) ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text("$k:", style = Typography.labelMedium.copy(color = colors.textTertiary), modifier = Modifier.width(96.dp))
                                    Text(v, style = Typography.bodySmall.copy(color = colors.textPrimary), modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    GlassButton(
                        onClick = {
                            fullProfileOpen = false
                            onAskDino("Give a detailed overview, career timeline, and latest updates on ${person.fullName}")
                        },
                        isPrimary = true,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ask Dino AI", style = Typography.labelLarge.copy(color = Color.White))
                    }
                    if (person.sourceUrl.isNotBlank() || person.website.isNotBlank()) {
                        val dest = person.website.ifBlank { person.sourceUrl }
                        GlassButton(
                            onClick = {
                                fullProfileOpen = false
                                onOpenUrl(dest)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Official Link", style = Typography.labelLarge.copy(color = NexusGoogleBlue))
                        }
                    }
                }
            }
        }
    }

    if (reportOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { reportOpen = false },
            containerColor = Color.White,
            title = { Text("Report Knowledge Panel Issue", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = {
                GlassTextField(
                    value = reportText,
                    onValueChange = { reportText = it },
                    placeholder = "Describe correction or removal request...",
                    singleLine = false
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (reportText.isNotBlank()) {
                            onReportError(person, reportText)
                            reportText = ""
                            reportOpen = false
                            Toast.makeText(context, "Report sent to moderation queue", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Submit", color = NexusGoogleBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { reportOpen = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun PersonaPortraitImage(
    url: String,
    personName: String,
    fallbackUrl: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    var retryNonce by remember(url) { mutableIntStateOf(0) }
    var useFallback by remember(url, retryNonce) { mutableStateOf(url.isBlank() && !fallbackUrl.isNullOrBlank()) }
    val activeUrl = if (useFallback && !fallbackUrl.isNullOrBlank()) fallbackUrl else url
    var loadState by remember(activeUrl, retryNonce) { mutableIntStateOf(if (activeUrl.isBlank()) 2 else 0) } // 0=loading, 1=success, 2=error
    val initials = remember(personName) {
        personName.trim().split("\\s+".toRegex())
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifBlank { "N" }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(Color(0xFFEFF4FF), Color(0xFFF3E8FF))
            )
        )
    ) {
        if (activeUrl.isNotBlank() && loadState != 2) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(activeUrl)
                    .setParameter("retryNonce", retryNonce)
                    .crossfade(true)
                    .build(),
                contentDescription = personName,
                contentScale = ContentScale.Crop,
                onLoading = { loadState = 0 },
                onSuccess = { loadState = 1 },
                onError = {
                    if (!useFallback && !fallbackUrl.isNullOrBlank() && fallbackUrl != url) {
                        useFallback = true
                        loadState = 0
                    } else {
                        loadState = 2
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        if (loadState == 0) {
            GlassSkeletonLoader(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxSize()
            )
        } else if (loadState == 2) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(NexusGoogleBlue.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = initials,
                        style = Typography.titleLarge.copy(
                            color = NexusGoogleBlue,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
                if (url.isNotBlank()) {
                    GlassChip(
                        label = "Tap to retry photo",
                        selected = false,
                        accentColor = NexusGoogleBlue,
                        onClick = { retryNonce++ },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StaggeredGlassEntrance(
    index: Int,
    content: @Composable () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion) {
        content()
        return
    }
    var visible by remember(index) { mutableStateOf(false) }
    LaunchedEffect(index) { visible = true }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
        label = "card3dReveal"
    )
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Box(
        modifier = Modifier.graphicsLayer {
            cameraDistance = 16f * density
            alpha = progress
            rotationX = (1f - progress) * 14f
            rotationY = (1f - progress) * if (index % 2 == 0) -4.5f else 4.5f
            translationY = (1f - progress) * (20f + (index.coerceAtMost(5) * 6f))
            val sc = 0.94f + 0.06f * progress
            scaleX = sc
            scaleY = sc
        }
    ) {
        content()
    }
}

@Composable
private fun SiteFavicon(
    domain: String,
    faviconUrl: String?,
    size: Dp
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    val cleanDomain = domain.lowercase().trim()
    val useNexusLogo = faviconUrl == "nexus://logo" ||
        cleanDomain.endsWith("shivonex.com") ||
        cleanDomain == "nexus.search"
    val resolvedUrl = faviconUrl?.takeIf { it.isNotBlank() && it != "nexus://logo" }
        ?: "https://www.google.com/s2/favicons?domain=${Uri.encode(domain)}&sz=64"
    var failed by remember(resolvedUrl) { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFFF1F4F9))
            .border(0.75.dp, colors.borderHairline, CircleShape)
    ) {
        if (useNexusLogo) {
            Image(
                painter = painterResource(id = R.drawable.nexus_logo),
                contentDescription = "$domain NEXUS logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else if (!failed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(resolvedUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "$domain icon",
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            Text(
                text = domain.take(1).ifBlank { "N" }.uppercase(),
                style = Typography.labelSmall.copy(
                    color = colors.accent,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun ResultOverflowMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    isBookmarked: Boolean,
    onOpen: () -> Unit,
    onToggleBookmark: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    Box {
        IconButton(
            onClick = { onExpandedChange(true) },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "More options",
                tint = colors.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.background(Color(0xFAFFFFFF))
        ) {
            DropdownMenuItem(
                text = { Text("Open link", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = colors.accent) },
                onClick = {
                    onExpandedChange(false)
                    onOpen()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(
                        if (isBookmarked) "Remove bookmark" else "Save bookmark",
                        style = Typography.bodyMedium.copy(color = colors.textPrimary)
                    )
                },
                leadingIcon = {
                    Icon(
                        if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = null,
                        tint = colors.accent
                    )
                },
                onClick = {
                    onExpandedChange(false)
                    onToggleBookmark()
                }
            )
            DropdownMenuItem(
                text = { Text("Share", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = colors.textSecondary) },
                onClick = {
                    onExpandedChange(false)
                    onShare()
                }
            )
            DropdownMenuItem(
                text = { Text("Copy link", style = Typography.bodyMedium.copy(color = colors.textPrimary)) },
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.textSecondary) },
                onClick = {
                    onExpandedChange(false)
                    onCopy()
                }
            )
        }
    }
}

@Composable
private fun ImageContextMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, style = Typography.bodyLarge.copy(color = LocalLiquidGlassColors.current.textPrimary))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeopleAlsoSearchForSection(
    queries: List<String>,
    onSelect: (String) -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("people_also_search_for")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "People also search for",
                style = Typography.titleMedium.copy(color = colors.textPrimary)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                queries.take(6).forEachIndexed { idx, q ->
                    GlassChip(
                        label = q,
                        selected = false,
                        accentColor = NexusMultiColorStops[idx % NexusMultiColorStops.size],
                        onClick = { onSelect(q) },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ResultsMetaBar(response: SearchResponse) {
    val colors = LocalLiquidGlassColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp, horizontal = 4.dp)
    ) {
        Text(
            text = "About ${response.totalResults} results (${response.executionTimeMs} ms)",
            style = Typography.bodySmall.copy(color = colors.textTertiary)
        )
    }
}

@Composable
private fun SafeImageFilterBanner(
    active: Boolean,
    filteredCount: Int,
    onToggle: (Boolean) -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val accent = if (active) NexusGoogleBlue else NexusVibrantOrange
    GlassCard(
        padding = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .testTag("adult_safe_filter_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.12f))
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "SafeSearch",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (active) "SafeSearch is on" else "SafeSearch is off",
                    style = Typography.labelLarge.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (active) {
                        val suffix = if (filteredCount > 0) " • $filteredCount hidden" else ""
                        "Normal web images only$suffix"
                    } else {
                        "Showing unfiltered web images"
                    },
                    style = Typography.bodySmall.copy(color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            GlassButton(
                onClick = { onToggle(!active) },
                isPrimary = !active,
                testTag = "adult_safe_filter_toggle",
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = if (active) "Filter off" else "Filter on",
                    style = Typography.labelLarge.copy(
                        color = if (active) NexusGoogleBlue else Color.White,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

fun highlightQueryTerms(text: String, query: String): AnnotatedString {
    val terms = query.lowercase().split("\\s+".toRegex()).filter { it.isNotBlank() }
    return buildAnnotatedString {
        val lowerText = text.lowercase()
        val matchIndices = mutableListOf<Pair<Int, Int>>()
        for (term in terms) {
            var index = lowerText.indexOf(term)
            while (index != -1) {
                matchIndices.add(Pair(index, index + term.length))
                index = lowerText.indexOf(term, index + term.length)
            }
        }
        matchIndices.sortBy { it.first }

        val merged = mutableListOf<Pair<Int, Int>>()
        for (range in matchIndices) {
            if (merged.isEmpty()) {
                merged.add(range)
            } else {
                val last = merged.last()
                if (range.first <= last.second) {
                    merged[merged.size - 1] = Pair(last.first, maxOf(last.second, range.second))
                } else {
                    merged.add(range)
                }
            }
        }

        var currentIndex = 0
        for ((start, end) in merged) {
            if (start > currentIndex) {
                append(text.substring(currentIndex, start))
            }
            withStyle(style = SpanStyle(fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2937))) {
                append(text.substring(start, end))
            }
            currentIndex = end
        }
        if (currentIndex < text.length) {
            append(text.substring(currentIndex))
        }
    }
}

private fun parseAiBoldText(raw: String): AnnotatedString {
    val clean = raw.replace("###\\s+".toRegex(), "")
    return buildAnnotatedString {
        var idx = 0
        val boldRegex = "\\*\\*(.+?)\\*\\*".toRegex()
        for (m in boldRegex.findAll(clean)) {
            if (m.range.first > idx) {
                append(clean.substring(idx, m.range.first))
            }
            withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                append(m.groupValues[1])
            }
            idx = m.range.last + 1
        }
        if (idx < clean.length) {
            append(clean.substring(idx))
        }
    }
}


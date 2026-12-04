package com.example.nexus.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.OrbitUser
import com.example.nexus.model.Screen
import com.example.nexus.model.UserProfile
import com.example.ui.theme.GlassAvatar
import com.example.ui.theme.GlassGroupDivider
import com.example.ui.theme.GlassGroupedSection
import com.example.ui.theme.GlassIconButton
import com.example.ui.theme.GlassRadius
import com.example.ui.theme.LiquidGlass
import com.example.ui.theme.LiquidGlassPillGroup
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPink
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.NexusVibrantTeal
import com.example.ui.theme.Typography

private enum class HeaderPillAction(val tag: String) {
    RESEARCH("nav_research_btn"),
    BOOKMARKS("nav_bookmarks_btn"),
    ACCOUNT("nav_menu_btn")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusHeader(
    currentScreen: Screen,
    userProfile: UserProfile,
    activeUser: OrbitUser? = null,
    onNavigate: (Screen) -> Unit,
    onBack: () -> Unit,
    onShowAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sheetVisible by remember { mutableStateOf(false) }
    val colors = LocalLiquidGlassColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isSignedIn = activeUser != null || !userProfile.isGuest
    val displayName = activeUser?.displayName ?: (if (userProfile.isGuest) "Sign in to NEXUS" else userProfile.displayName)
    val avatarInitialSource = activeUser?.displayName ?: (if (userProfile.isGuest) "N" else userProfile.displayName)

    val headerActions = remember { HeaderPillAction.values().toList() }
    val selectedActionIdx = when {
        sheetVisible || currentScreen == Screen.PROFILE || currentScreen == Screen.AUTH -> 2
        currentScreen == Screen.BOOKMARKS -> 1
        currentScreen == Screen.DEEP_RESEARCH -> 0
        else -> 2
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 12.dp, bottom = 6.dp, start = 16.dp, end = 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (currentScreen != Screen.HOME) {
                GlassIconButton(
                    onClick = onBack,
                    size = 44.dp,
                    useContentLayer = true,
                    testTag = "nav_back_button"
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Go Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            // Left Brand Real Liquid Glass Pill (equal padding, single centered Box + clip)
            LiquidGlass(
                shape = CircleShape,
                useContentLayer = true,
                blurRadius = 22.dp,
                saturationBoost = 1.75f,
                tintAlpha = 0.14f,
                refractionStrength = 1.15f,
                zoomFactor = 1.07f,
                shadowBlur = 24.dp,
                shadowAlpha = 0.09f,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onNavigate(Screen.HOME) }
                    )
                    .testTag("brand_header_logo")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.nexus_logo),
                        contentDescription = "NEXUS Official Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "NEXUS",
                        style = Typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Right Interactive iOS 26 Drag-to-Select Liquid Glass Pill (Deep Research | Bookmarks | Account)
            LiquidGlassPillGroup(
                items = headerActions,
                selectedIndex = selectedActionIdx,
                onItemSelected = { idx ->
                    when (headerActions[idx]) {
                        HeaderPillAction.RESEARCH -> onNavigate(Screen.DEEP_RESEARCH)
                        HeaderPillAction.BOOKMARKS -> onNavigate(Screen.BOOKMARKS)
                        HeaderPillAction.ACCOUNT -> sheetVisible = true
                    }
                },
                itemHeight = 38.dp,
                containerPadding = 3.dp,
                useContentLayer = true,
                activeLensTintColor = { action ->
                    when (action) {
                        HeaderPillAction.RESEARCH -> NexusVibrantPurple
                        HeaderPillAction.BOOKMARKS -> NexusGoogleBlue
                        HeaderPillAction.ACCOUNT -> NexusVibrantTeal
                    }
                },
                testTag = "header_grouped_actions_pill"
            ) { _, action, isFocused ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 44.dp, height = 38.dp)
                        .testTag(action.tag)
                ) {
                    when (action) {
                        HeaderPillAction.RESEARCH -> {
                            Icon(
                                imageVector = Icons.Default.Science,
                                contentDescription = "Deep Research Lab",
                                tint = if (isFocused || currentScreen == Screen.DEEP_RESEARCH) NexusVibrantPurple else colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        HeaderPillAction.BOOKMARKS -> {
                            Icon(
                                imageVector = if (currentScreen == Screen.BOOKMARKS || isFocused) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Saved Bookmarks",
                                tint = if (isFocused || currentScreen == Screen.BOOKMARKS) NexusGoogleBlue else colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        HeaderPillAction.ACCOUNT -> {
                            GlassAvatar(
                                name = avatarInitialSource,
                                size = 28.dp
                            )
                        }
                    }
                }
            }
        }
    }

    // iOS 26 Safari Liquid Glass Modal Account & Navigation Sheet (drag-to-dismiss enabled)
    if (sheetVisible) {
        ModalBottomSheet(
            onDismissRequest = { sheetVisible = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = GlassRadius.Sheet, topEnd = GlassRadius.Sheet),
            containerColor = colors.surfaceSheet,
            scrimColor = Color(0x280F172A),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .width(40.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(colors.textTertiary.copy(alpha = 0.35f))
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Account Banner Row
                GlassGroupedSection {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .clickable {
                                sheetVisible = false
                                if (isSignedIn) onNavigate(Screen.PROFILE) else onShowAuth()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("sheet_account_entry")
                    ) {
                        GlassAvatar(name = avatarInitialSource, size = 42.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = Typography.titleMedium.copy(color = colors.textPrimary)
                            )
                            Text(
                                text = if (isSignedIn) (activeUser?.email ?: userProfile.email) else "Sync Orbit Connect & Deep Research",
                                style = Typography.bodySmall.copy(color = colors.textSecondary)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    }
                }

                GlassGroupedSection(title = "NEXUS Workspace") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("menu_ai_mode")
                            .defaultMinSize(minHeight = 52.dp)
                            .clickable {
                                sheetVisible = false
                                onNavigate(Screen.AI_MODE)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.dino_logo),
                            contentDescription = "Dino AI",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Dino AI",
                            style = Typography.bodyLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    GlassGroupDivider()
                    SheetMenuRow(
                        icon = Icons.Default.Language,
                        iconTint = NexusVibrantTeal,
                        title = "NEXUS Sites (*.shivonex.com)",
                        onClick = {
                            sheetVisible = false
                            onNavigate(Screen.NEXUS_SITES)
                        },
                        testTag = "menu_nexus_sites"
                    )
                    GlassGroupDivider()
                    SheetMenuRow(
                        icon = Icons.Default.Science,
                        iconTint = NexusVibrantPurple,
                        title = "Deep Research Engine",
                        onClick = {
                            sheetVisible = false
                            onNavigate(Screen.DEEP_RESEARCH)
                        },
                        testTag = "menu_deep_research"
                    )
                    GlassGroupDivider()
                    SheetMenuRow(
                        icon = Icons.Default.Devices,
                        iconTint = NexusGoogleBlue,
                        title = "Connected Orbit Apps",
                        onClick = {
                            sheetVisible = false
                            onNavigate(Screen.PROFILE)
                        },
                        testTag = "menu_connected_apps"
                    )
                    GlassGroupDivider()
                    SheetMenuRow(
                        icon = Icons.Default.History,
                        iconTint = NexusVibrantTeal,
                        title = "Search History",
                        onClick = {
                            sheetVisible = false
                            onNavigate(Screen.HISTORY)
                        },
                        testTag = "menu_search_history"
                    )
                    GlassGroupDivider()
                    SheetMenuRow(
                        icon = Icons.Default.Public,
                        iconTint = NexusGoogleGreen,
                        title = "Submit URL",
                        onClick = {
                            sheetVisible = false
                            onNavigate(Screen.SUBMIT)
                        },
                        testTag = "menu_submit_url"
                    )
                }

                GlassGroupedSection {
                    SheetMenuRow(
                        icon = Icons.Default.Settings,
                        iconTint = NexusVibrantOrange,
                        title = "Settings",
                        onClick = {
                            sheetVisible = false
                            onNavigate(Screen.SETTINGS)
                        },
                        testTag = "menu_settings"
                    )
                    GlassGroupDivider()
                    SheetMenuRow(
                        icon = Icons.Default.Info,
                        iconTint = NexusGoogleBlue,
                        title = "About NEXUS",
                        onClick = {
                            sheetVisible = false
                            onNavigate(Screen.ABOUT)
                        },
                        testTag = "menu_about_nexus"
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetMenuRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val colors = LocalLiquidGlassColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .defaultMinSize(minHeight = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = Typography.bodyLarge.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            ),
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}

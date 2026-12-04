package com.example.nexus.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassGroupDivider
import com.example.ui.theme.GlassGroupedSection
import com.example.ui.theme.LiquidGlass
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.Typography
import com.example.ui.theme.liquidGlassSurface
import com.example.ui.theme.rememberNexusMultiColorBrush

@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val scrollState = rememberScrollState()
    val colors = LocalLiquidGlassColors.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(modifier = Modifier.height(50.dp))

        // Official NEXUS Logo inside transparent Liquid Glass container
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
            rimBrushOverride = rememberNexusMultiColorBrush(alpha = 0.8f),
            contentPadding = PaddingValues(14.dp),
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(100.dp)
                .testTag("about_official_logo")
        ) {
            Image(
                painter = painterResource(id = R.drawable.nexus_logo),
                contentDescription = "NEXUS Official Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "About NEXUS",
                style = Typography.headlineLarge.copy(color = colors.textPrimary)
            )
            Text(
                text = "Search Beyond Limits • Liquid Glass",
                style = Typography.bodyMedium.copy(color = colors.textSecondary)
            )
        }

        // Architecture Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Platform Overview",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                }
                Text(
                    text = "NEXUS is an independent web search engine, autonomous Deep Research platform, and central Orbit Connect identity hub. Powered by SQLite FTS5 BM25 full-text ranking, PageRank link authority, server-side OpenRouter AI synthesis, and OpenSearch browser integration.",
                    style = Typography.bodyMedium.copy(color = colors.textSecondary)
                )
            }
        }

        // Core Capabilities
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Core Capabilities",
                    style = Typography.titleMedium.copy(color = colors.textPrimary)
                )

                AboutFeatureRow(
                    icon = Icons.Default.Search,
                    iconTint = NexusGoogleBlue,
                    title = "FTS5 BM25 & Navigational Search",
                    description = "Ranks exact domains, verified homepages, and sitelinks alongside PageRank-weighted web documents."
                )

                AboutFeatureRow(
                    icon = Icons.Default.Science,
                    iconTint = NexusVibrantPurple,
                    title = "Deep Research & AI Overview",
                    description = "Multi-stage investigation engine with cross-source discrepancy checks and server-side OpenRouter synthesis."
                )

                AboutFeatureRow(
                    icon = Icons.Default.ManageAccounts,
                    iconTint = NexusVibrantOrange,
                    title = "Orbit Connect Ecosystem Hub",
                    description = "Single sign-on for Dino Intelligence, Prime Browser, and My Lab with cryptographic PKCE handshakes."
                )

                AboutFeatureRow(
                    icon = Icons.Default.Security,
                    iconTint = NexusGoogleGreen,
                    title = "Native App-to-App SSO",
                    description = "Direct SHA-256 package signature checks over Android IPC without browser redirects."
                )
            }
        }

        // System Specs
        GlassGroupedSection(title = "System Specifications") {
            AboutSpecRow(label = "Application", value = "NEXUS v4.0.0")
            GlassGroupDivider()
            AboutSpecRow(label = "Index Engine", value = "SQLite FTS5 BM25 + PageRank")
            GlassGroupDivider()
            AboutSpecRow(label = "AI Synthesis", value = "Server-Side OpenRouter Proxy")
            GlassGroupDivider()
            AboutSpecRow(label = "Identity Protocol", value = "Orbit Connect PKCE IPC")
            GlassGroupDivider()
            AboutSpecRow(label = "Design System", value = "Light Frosted Liquid Glass")
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "© 2026 NEXUS • Orbit Connect Ecosystem",
            style = Typography.bodySmall.copy(color = colors.textTertiary)
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AboutFeatureRow(
    icon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color = LocalLiquidGlassColors.current.accent,
    title: String,
    description: String
) {
    val colors = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    fillColor = colors.surfaceElevated,
                    shadowElevation = 4.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = Typography.labelLarge.copy(color = colors.textPrimary)
            )
            Text(
                text = description,
                style = Typography.bodySmall.copy(color = colors.textSecondary)
            )
        }
    }
}

@Composable
private fun AboutSpecRow(label: String, value: String) {
    val colors = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = Typography.bodySmall.copy(color = colors.textSecondary)
        )
        Text(
            text = value,
            style = Typography.labelSmall.copy(color = colors.textPrimary)
        )
    }
}

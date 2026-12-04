package com.example.nexus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.OrbitUser
import com.example.nexus.model.NexusSiteRegistry
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.LiquidGlass
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.Typography

@Composable
fun NexusSitesScreen(
    currentUser: OrbitUser?,
    onOpenSiteUrl: (String) -> Unit,
    onOpenAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLiquidGlassColors.current
    val scrollState = rememberScrollState()

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("nexus_sites_screen")
    ) {
        Spacer(modifier = Modifier.height(54.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            LiquidGlass(
                shape = CircleShape,
                contentPadding = PaddingValues(10.dp),
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Language,
                    contentDescription = "NEXUS Sites",
                    tint = NexusGoogleBlue,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "NEXUS Sites",
                    style = Typography.headlineMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
                Text(
                    text = "Official *.shivonex.com sites inside NEXUS Browser",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
        }

        // Orbit Connect Status Banner
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (currentUser != null) Icons.Default.CheckCircle else Icons.Default.Person,
                    contentDescription = null,
                    tint = if (currentUser != null) NexusGoogleGreen else NexusVibrantOrange,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentUser != null) {
                            "Signed in as ${currentUser.displayName}"
                        } else {
                            "Guest Mode • Sign in with Orbit Connect"
                        },
                        style = Typography.titleSmall.copy(color = colors.textPrimary)
                    )
                    Text(
                        text = if (currentUser != null) {
                            "Orbit SSO unlocked for claiming profiles and verifying domains."
                        } else {
                            "Browse freely or sign in to create Knowledge Panels & verify domains."
                        },
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
                if (currentUser == null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassButton(onClick = onOpenAuth, isPrimary = true) {
                        Text("Sign In", style = Typography.labelMedium.copy(color = Color.White))
                    }
                }
            }
        }

        // NEXUS Site Cards
        NexusSiteRegistry.sites.forEach { site ->
            val accent = Color(site.accentHex)
            val icon = if (site.host == NexusSiteRegistry.HOST_PERSONALITY) {
                Icons.Default.Badge
            } else {
                Icons.Default.Analytics
            }
            val fullUrl = "https://${site.host}/"

            GlassCard(
                elevated = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSiteUrl(fullUrl) }
                    .testTag("nexus_site_card_${site.host}")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = site.title,
                                tint = accent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = site.title,
                                style = Typography.titleMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = NexusGoogleGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = fullUrl,
                                    style = Typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        color = accent
                                    )
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open ${site.title}",
                            tint = colors.textTertiary
                        )
                    }

                    Text(
                        text = site.tagline,
                        style = Typography.bodyMedium.copy(color = colors.textSecondary)
                    )

                    GlassInsetBox(padding = 10.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (site.host == NexusSiteRegistry.HOST_PERSONALITY) {
                                "Features: Public directory, Knowledge Panel wizard, photo upload, coarse city location, website token verification, DPDP/GDPR JSON export & deletion."
                            } else {
                                "Features: Domain verification (meta / .well-known / DNS TXT), 7d/28d/90d charts, crawl queue, live page audit, moderation & NEXUS Trends."
                            },
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

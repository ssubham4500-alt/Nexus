package com.example.nexus.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.nexus.model.Screen
import com.example.nexus.viewmodel.NexusViewModel
import com.example.ui.theme.GlassAvatar
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusVibrantTeal
import com.example.ui.theme.Typography
import com.example.ui.theme.liquidGlassSurface
import com.example.ui.theme.rememberNexusMultiColorBrush

@Composable
fun ProfileScreen(
    viewModel: NexusViewModel,
    modifier: Modifier = Modifier
) {
    BackHandler { viewModel.navigateBack() }

    val colors = LocalLiquidGlassColors.current
    val currentUser by viewModel.currentUser.collectAsState()

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = statusTop + 68.dp,
            bottom = navBottom + 24.dp
        ),
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Connected Orbit Apps",
                    style = Typography.titleLarge.copy(color = colors.textPrimary)
                )
                Text(
                    text = "NEXUS Ecosystem Identity Hub",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
        }

        if (currentUser == null) {
            item {
                GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No NEXUS Account Signed In",
                            style = Typography.titleMedium.copy(color = colors.textPrimary)
                        )
                        Text(
                            text = "Sign in to NEXUS to manage your connected Orbit Connect apps and synced research sessions.",
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                        GlassButton(
                            onClick = { viewModel.navigateTo(Screen.AUTH) },
                            isPrimary = true,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "profile_sign_in_button"
                        ) {
                            Text(
                                text = "Sign in to NEXUS",
                                style = Typography.labelLarge.copy(color = Color.White)
                            )
                        }
                    }
                }
            }
        } else {
            val user = currentUser!!

            item {
                GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (user.photoUrl.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .liquidGlassSurface(
                                        shape = CircleShape,
                                        fillColor = colors.surfaceElevated,
                                        shadowElevation = 6.dp
                                    )
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = user.photoUrl,
                                    contentDescription = "Avatar",
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                )
                            }
                        } else {
                            GlassAvatar(name = user.displayName, size = 64.dp)
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = user.displayName,
                                    style = Typography.titleLarge.copy(color = colors.textPrimary)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Verified",
                                    tint = colors.success,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = user.email,
                                style = Typography.bodyMedium.copy(color = colors.textSecondary)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Provider: ${user.authProvider} • Role: ${user.role}",
                                style = Typography.bodySmall.copy(color = colors.textTertiary)
                            )
                        }
                    }
                }
            }

            item {
                GlassCard(
                    rimBrushOverride = rememberNexusMultiColorBrush(alpha = 0.52f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = NexusVibrantTeal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Orbit Connect Ecosystem",
                                style = Typography.titleMedium.copy(color = colors.textPrimary)
                            )
                        }
                        Text(
                            text = "NEXUS is the central Identity Provider for Orbit Connect. Companion apps sign in via native PKCE IPC handshakes.",
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                        GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("• Dino Intelligence (AI Chat & Voice): Authorized", style = Typography.bodySmall.copy(color = colors.textPrimary))
                                Text("• Prime Browser (Web Client): Authorized", style = Typography.bodySmall.copy(color = colors.textPrimary))
                                Text("• My Lab (Notes & Vault): Connected for Research Export", style = Typography.bodySmall.copy(color = colors.textPrimary))
                            }
                        }
                    }
                }
            }

            item {
                GlassButton(
                    onClick = {
                        viewModel.signOut()
                        viewModel.navigateBack()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "sign_out_button"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sign Out of NEXUS",
                            style = Typography.labelLarge.copy(color = colors.error)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }
}

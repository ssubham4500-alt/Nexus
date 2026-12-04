package com.example.nexus.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.nexus.model.Screen
import com.example.nexus.viewmodel.NexusViewModel
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.Typography
import com.example.ui.theme.liquidGlassSurface

@Composable
fun AccountHandoffScreen(
    viewModel: NexusViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val colors = LocalLiquidGlassColors.current

    BackHandler {
        val denyIntent = viewModel.denyHandoff()
        activity?.setResult(Activity.RESULT_CANCELED, denyIntent)
        activity?.finish()
    }

    val pendingHandoff by viewModel.pendingHandoff.collectAsState()
    val handoffError by viewModel.handoffError.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 68.dp, bottom = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        if (handoffError != null) {
            GlassCard(
                elevated = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .liquidGlassSurface(shape = CircleShape, fillColor = colors.surfaceElevated, shadowElevation = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Text(
                        text = "Security Verification Failed",
                        style = Typography.titleMedium.copy(color = colors.error)
                    )

                    Text(
                        text = handoffError ?: "The calling application failed cryptographic signature checks.",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )

                    GlassButton(
                        onClick = {
                            val denyIntent = viewModel.denyHandoff()
                            activity?.setResult(Activity.RESULT_CANCELED, denyIntent)
                            activity?.finish()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "dismiss_error_button"
                    ) {
                        Text("Dismiss & Return", style = Typography.labelLarge.copy(color = colors.accent))
                    }
                }
            }
        } else if (pendingHandoff != null) {
            val req = pendingHandoff!!

            GlassCard(
                elevated = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Orbit Connect Handoff",
                                style = Typography.headlineMedium.copy(color = colors.textPrimary)
                            )
                            Text(
                                text = "NEXUS App-to-App Authentication",
                                style = Typography.bodySmall.copy(color = colors.textSecondary)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .liquidGlassSurface(
                                    shape = CircleShape,
                                    fillColor = colors.success.copy(alpha = 0.12f),
                                    borderColor = colors.success.copy(alpha = 0.35f),
                                    shadowElevation = 0.dp
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = colors.success,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Verified",
                                style = Typography.labelSmall.copy(color = colors.success)
                            )
                        }
                    }

                    GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(12.dp),
                                        fillColor = colors.surfaceElevated,
                                        shadowElevation = 4.dp
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = req.appInfo.name,
                                    style = Typography.titleMedium.copy(color = colors.textPrimary)
                                )
                                Text(
                                    text = req.callingPackage,
                                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                        }
                    }

                    Text(
                        text = "${req.appInfo.name} requests permission to connect to your NEXUS Account:",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScopeRow("Access your NEXUS account identity & email")
                        ScopeRow("Enable cross-app Deep Research integration")
                        ScopeRow("Single-use 60-second PKCE token handshake")
                    }

                    if (currentUser == null) {
                        Text(
                            text = "Please sign in to NEXUS first to authorize this app.",
                            style = Typography.bodySmall.copy(color = colors.error)
                        )

                        GlassButton(
                            onClick = { viewModel.navigateTo(Screen.AUTH) },
                            isPrimary = true,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "go_to_login_button"
                        ) {
                            Text(
                                text = "Sign in to NEXUS",
                                style = Typography.labelLarge.copy(color = Color.White)
                            )
                        }
                    } else {
                        val user = currentUser!!
                        Text(
                            text = "Signing in as: ${user.displayName} (${user.email})",
                            style = Typography.labelMedium.copy(color = colors.textPrimary)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassButton(
                                onClick = {
                                    val denyIntent = viewModel.denyHandoff()
                                    activity?.setResult(Activity.RESULT_CANCELED, denyIntent)
                                    activity?.finish()
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "deny_handoff_button"
                            ) {
                                Text("Deny", style = Typography.labelLarge.copy(color = colors.textPrimary))
                            }

                            GlassButton(
                                onClick = {
                                    val successIntent = viewModel.approveHandoff(user.id)
                                    activity?.setResult(Activity.RESULT_OK, successIntent)
                                    activity?.finish()
                                },
                                isPrimary = true,
                                modifier = Modifier.weight(1.4f),
                                testTag = "authorize_handoff_button"
                            ) {
                                Text("Authorize", style = Typography.labelLarge.copy(color = Color.White))
                            }
                        }
                    }
                }
            }
        } else {
            GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No Pending Authorization",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                    Text(
                        text = "Orbit Connect handoff requests start when you tap 'Continue with NEXUS' inside Dino, Prime Browser, or My Lab.",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                    GlassButton(
                        onClick = { viewModel.navigateTo(Screen.HOME) },
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "return_home_button"
                    ) {
                        Text("Return to NEXUS Home", style = Typography.labelLarge.copy(color = Color.White))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeRow(text: String) {
    val colors = LocalLiquidGlassColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = colors.success,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = Typography.bodySmall.copy(color = colors.textPrimary)
        )
    }
}

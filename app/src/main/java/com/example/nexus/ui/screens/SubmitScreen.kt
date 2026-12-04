package com.example.nexus.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.nexus.model.SubmissionStatus
import com.example.nexus.model.WebsiteSubmission
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircularProgressRing
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.Typography
import com.example.ui.theme.liquidGlassSurface

@Composable
fun SubmitScreen(
    submissions: List<WebsiteSubmission>,
    feedbackMessage: String?,
    onSubmit: (url: String, sitemap: String?, desc: String?) -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLiquidGlassColors.current
    var urlInput by remember { mutableStateOf("") }
    var sitemapInput by remember { mutableStateOf("") }
    var descriptionInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 68.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Public,
                contentDescription = null,
                tint = NexusGoogleGreen,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Submit URL to NEXUS",
                style = Typography.titleLarge.copy(color = colors.textPrimary)
            )
        }

        Text(
            text = "Queue your public website or sitemap for NEXUS SQLite FTS5 indexing and discovery.",
            style = Typography.bodySmall.copy(color = colors.textSecondary)
        )

        GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        onClearFeedback()
                    },
                    placeholder = "Website URL (https://example.com) *",
                    singleLine = true,
                    testTag = "submit_url_input"
                )

                GlassTextField(
                    value = sitemapInput,
                    onValueChange = { sitemapInput = it },
                    placeholder = "Optional Sitemap XML URL",
                    singleLine = true
                )

                GlassTextField(
                    value = descriptionInput,
                    onValueChange = { descriptionInput = it },
                    placeholder = "Description & Keywords",
                    singleLine = false
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = colors.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SSRF Safe: Private subnets & localhost strictly blocked",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }

                GlassButton(
                    onClick = {
                        if (urlInput.isNotBlank()) {
                            onSubmit(urlInput, sitemapInput, descriptionInput)
                            urlInput = ""
                            sitemapInput = ""
                            descriptionInput = ""
                        }
                    },
                    enabled = urlInput.isNotBlank(),
                    isPrimary = true,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "submit_website_btn"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Enqueue for Indexing",
                            style = Typography.labelLarge.copy(color = Color.White)
                        )
                    }
                }

                if (feedbackMessage != null) {
                    Text(
                        text = feedbackMessage,
                        style = Typography.bodySmall.copy(
                            color = if (feedbackMessage.startsWith("Error")) colors.error else colors.success
                        )
                    )
                }
            }
        }

        Text(
            text = "Submitted URLs (${submissions.size})",
            style = Typography.titleMedium.copy(color = colors.textPrimary)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(submissions, key = { it.id }) { sub ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sub.url,
                                style = Typography.labelLarge.copy(color = colors.textPrimary)
                            )
                            if (sub.sitemapUrl != null) {
                                Text(
                                    text = "Sitemap: ${sub.sitemapUrl}",
                                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                                )
                            }
                            if (sub.errorMessage != null) {
                                Text(
                                    text = sub.errorMessage,
                                    style = Typography.bodySmall.copy(color = colors.error)
                                )
                            }
                        }

                        SubmissionStatusBadge(sub.status)
                    }
                }
            }
        }
    }
}

@Composable
fun SubmissionStatusBadge(status: SubmissionStatus) {
    val colors = LocalLiquidGlassColors.current
    val (statusColor, label, icon) = when (status) {
        SubmissionStatus.PENDING -> Triple(colors.accent, "PENDING", Icons.Default.HourglassTop)
        SubmissionStatus.QUEUED -> Triple(colors.accent, "QUEUED", Icons.Default.HourglassTop)
        SubmissionStatus.CRAWLING -> Triple(colors.warning, "INDEXING", Icons.Default.Sync)
        SubmissionStatus.INDEXED -> Triple(colors.success, "INDEXED", Icons.Default.CheckCircle)
        SubmissionStatus.FAILED -> Triple(colors.error, "FAILED", Icons.Default.Error)
        SubmissionStatus.REJECTED -> Triple(colors.error, "REJECTED", Icons.Default.Error)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .liquidGlassSurface(
                shape = CircleShape,
                fillColor = colors.surfaceElevated,
                shadowElevation = 2.dp
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        if (status == SubmissionStatus.CRAWLING) {
            GlassCircularProgressRing(progress = 0.5f, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = Typography.labelSmall.copy(color = statusColor)
        )
    }
}

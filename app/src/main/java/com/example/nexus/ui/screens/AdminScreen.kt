package com.example.nexus.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.nexus.model.AdminMetrics
import com.example.nexus.model.CrawlerDiagnostics
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassIconButton
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.Typography

/**
 * Internal system telemetry view (kept unexposed in user menus per product specification).
 */
@Composable
fun AdminScreen(
    metrics: AdminMetrics,
    crawlerDiagnostics: CrawlerDiagnostics,
    onRefreshDiagnostics: () -> Unit,
    onPauseCrawler: () -> Unit,
    onResumeCrawler: () -> Unit,
    onSeedCrawler: (String?) -> Unit,
    onTriggerReindex: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val colors = LocalLiquidGlassColors.current

    LaunchedEffect(Unit) {
        onRefreshDiagnostics()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(52.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Index Telemetry",
                    style = Typography.titleLarge.copy(color = colors.textPrimary)
                )
                Text(
                    text = "NEXUS SQLite FTS5 & Search Metrics",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
            GlassIconButton(
                onClick = onRefreshDiagnostics,
                testTag = "admin_refresh_btn"
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Telemetry",
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Indexed Documents",
                value = "${metrics.totalIndexedDocs}",
                icon = Icons.Default.Storage,
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Avg Latency",
                value = "${metrics.avgResponseTimeMs} ms",
                icon = Icons.Default.Speed,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Discovered URLs",
                value = "${crawlerDiagnostics.discoveredUrls}",
                icon = Icons.Default.Public,
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Backend Status",
                value = metrics.backendStatus,
                icon = Icons.Default.Dns,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val colors = LocalLiquidGlassColors.current
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = value,
                style = Typography.titleLarge.copy(color = colors.textPrimary)
            )
            Text(
                text = title,
                style = Typography.bodySmall.copy(color = colors.textSecondary)
            )
        }
    }
}

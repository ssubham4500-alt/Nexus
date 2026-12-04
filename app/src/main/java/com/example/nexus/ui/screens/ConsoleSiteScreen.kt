package com.example.nexus.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.auth.OrbitUser
import com.example.nexus.model.ConsoleAnalyticsReport
import com.example.nexus.model.ConsoleDailyMetric
import com.example.nexus.model.ConsolePageAudit
import com.example.nexus.model.ConsoleSite
import com.example.nexus.model.IndexDatasetSummary
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.TrendsSummary
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusGoogleRed
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.NexusVibrantTeal
import com.example.ui.theme.Typography

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConsoleSiteScreen(
    currentUser: OrbitUser?,
    sites: List<ConsoleSite>,
    selectedDomain: String?,
    analytics: ConsoleAnalyticsReport?,
    audit: ConsolePageAudit?,
    moderationQueue: Pair<List<KnowledgePanelPerson>, List<Triple<String, String, String>>>,
    trends: TrendsSummary?,
    isBusy: Boolean,
    statusMessage: String?,
    onLoadSites: () -> Unit,
    onAddSite: (String) -> Unit,
    onVerifySite: (String, String) -> Unit,
    onSelectDomain: (String, Int) -> Unit,
    onRequestCrawl: (String, String, String) -> Unit,
    onAuditPage: (String) -> Unit,
    onLoadModeration: () -> Unit,
    onModeratePersona: (String, String) -> Unit,
    onLoadTrends: () -> Unit,
    onOpenAuth: () -> Unit,
    indexSummary: IndexDatasetSummary? = null,
    aiAuditAdvice: String? = null,
    onLoadIndexSummary: () -> Unit = {},
    onRunAiAudit: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalLiquidGlassColors.current
    val scrollState = rememberScrollState()

    var activeTab by remember { mutableIntStateOf(0) } // 0=Analytics, 1=Crawl & Audit, 2=Trends, 3=Moderation, 4=Docs
    var rangeDays by remember { mutableIntStateOf(28) }
    var domainInput by remember { mutableStateOf("") }
    var verifyMethod by remember { mutableStateOf("meta") }
    var crawlUrlInput by remember { mutableStateOf("") }
    var sitemapInput by remember { mutableStateOf("") }
    var auditUrlInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        onLoadSites()
        onLoadTrends()
        onLoadIndexSummary()
        onLoadModeration()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("console_site_screen")
    ) {
        // Header + Sub-nav
        GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Analytics, contentDescription = null, tint = NexusGoogleBlue, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NEXUS Search Console",
                            style = Typography.titleLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.ExtraBold)
                        )
                        Text(
                            text = "Verified Ownership • Real-time Analytics • Indexing • Trends",
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip("Analytics", activeTab == 0, onClick = { activeTab = 0 }, accentColor = NexusGoogleBlue)
                    GlassChip("Crawl & Audit", activeTab == 1, onClick = { activeTab = 1 }, accentColor = NexusVibrantTeal)
                    GlassChip("Trends", activeTab == 2, onClick = {
                        activeTab = 2
                        onLoadTrends()
                        onLoadIndexSummary()
                    }, accentColor = NexusVibrantPurple)
                    GlassChip("Moderation", activeTab == 3, onClick = {
                        activeTab = 3
                        onLoadModeration()
                    }, accentColor = NexusVibrantOrange)
                    GlassChip("API Docs", activeTab == 4, onClick = { activeTab = 4 }, accentColor = NexusGoogleGreen)
                }

                if (!statusMessage.isNullOrBlank()) {
                    GlassInsetBox(padding = 10.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(statusMessage, style = Typography.bodySmall.copy(color = NexusGoogleBlue, fontWeight = FontWeight.Medium))
                    }
                }
            }
        }

        if (activeTab == 0) {
            // === SITES + VERIFICATION + ANALYTICS CHARTS ===
            if (currentUser == null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Orbit Sign-In Required for Domain Ownership", style = Typography.titleSmall.copy(color = colors.textPrimary))
                            Text("Sign in with Orbit Connect to claim your domain and inspect telemetry.", style = Typography.bodySmall.copy(color = colors.textSecondary))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        GlassButton(onClick = onOpenAuth, isPrimary = true) {
                            Text("Sign In", style = Typography.labelMedium.copy(color = Color.White))
                        }
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Claim & Verify a Domain", style = Typography.titleMedium.copy(color = colors.textPrimary))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassTextField(
                            value = domainInput,
                            onValueChange = { domainInput = it },
                            placeholder = "example.com",
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            onClick = {
                                if (domainInput.isNotBlank()) {
                                    onAddSite(domainInput.trim())
                                    domainInput = ""
                                }
                            },
                            enabled = !isBusy,
                            isPrimary = true
                        ) {
                            Text("Add", style = Typography.labelLarge.copy(color = Color.White))
                        }
                    }

                    if (sites.isNotEmpty()) {
                        Text("Your Properties", style = Typography.labelMedium.copy(color = colors.textSecondary))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            sites.forEach { s ->
                                GlassChip(
                                    label = if (s.verified) "${s.domain} ✓" else s.domain,
                                    selected = s.domain == selectedDomain,
                                    accentColor = if (s.verified) NexusGoogleGreen else NexusVibrantOrange,
                                    onClick = { onSelectDomain(s.domain, rangeDays) }
                                )
                            }
                        }

                        val activeSite = sites.firstOrNull { it.domain == selectedDomain } ?: sites.first()
                        if (!activeSite.verified) {
                            GlassInsetBox(padding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Verify ${activeSite.domain}",
                                        style = Typography.labelLarge.copy(color = NexusVibrantOrange, fontWeight = FontWeight.Bold)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("meta" to "Meta Tag", "well-known" to ".well-known", "dns" to "DNS TXT").forEach { (id, label) ->
                                            GlassChip(label, verifyMethod == id, onClick = { verifyMethod = id }, accentColor = NexusGoogleBlue)
                                        }
                                    }
                                    val instruction = when (verifyMethod) {
                                        "well-known" -> "Host https://${activeSite.domain}/.well-known/nexus-verification.txt containing:\n${activeSite.verificationToken}"
                                        "dns" -> "Add TXT record for ${activeSite.domain}:\nnexus-site-verification=${activeSite.verificationToken}"
                                        else -> "Add to <head> of https://${activeSite.domain}/:\n<meta name=\"nexus-site-verification\" content=\"${activeSite.verificationToken}\">"
                                    }
                                    Text(instruction, style = Typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = colors.textPrimary))
                                    GlassButton(
                                        onClick = { onVerifySite(activeSite.id, verifyMethod) },
                                        enabled = !isBusy,
                                        isPrimary = true
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Verify Now", style = Typography.labelLarge.copy(color = Color.White))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Date range selector & KPIs + Chart
            val activeDom = selectedDomain ?: sites.firstOrNull()?.domain
            if (activeDom != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 28, 90).forEach { d ->
                        GlassChip(
                            label = "Last ${d}d",
                            selected = rangeDays == d,
                            accentColor = NexusGoogleBlue,
                            onClick = {
                                rangeDays = d
                                onSelectDomain(activeDom, d)
                            }
                        )
                    }
                }

                if (analytics != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricStatCard("Impressions", "${analytics.totalImpressions}", NexusGoogleBlue, Modifier.weight(1f))
                        MetricStatCard("Clicks", "${analytics.totalClicks}", NexusVibrantPurple, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricStatCard("Avg CTR", String.format("%.1f%%", analytics.avgCtr), NexusGoogleGreen, Modifier.weight(1f))
                        MetricStatCard("Avg Position", String.format("#%.1f", analytics.avgPosition), NexusVibrantOrange, Modifier.weight(1f))
                    }

                    // Dual-Series Line Chart
                    if (analytics.timeseries.isNotEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Performance (${analytics.domain})", style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("● Impressions", style = Typography.labelSmall.copy(color = NexusGoogleBlue))
                                    Text("● Clicks", style = Typography.labelSmall.copy(color = NexusVibrantPurple))
                                }
                                ConsoleTimeseriesChart(series = analytics.timeseries)
                            }
                        }
                    }

                    // Top Queries & Pages & Devices
                    if (analytics.topQueries.isNotEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Top Search Queries", style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                                analytics.topQueries.take(6).forEach { row ->
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(row.label, style = Typography.bodySmall.copy(color = colors.textPrimary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text("${row.clicks} clk / ${row.impressions} imp", style = Typography.labelSmall.copy(color = colors.textSecondary))
                                    }
                                }
                            }
                        }
                    }
                    if (analytics.topPages.isNotEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Top Indexed Pages (${analytics.indexedPages})", style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                                analytics.topPages.take(5).forEach { row ->
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(row.label, style = Typography.bodySmall.copy(color = colors.textPrimary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text("${row.clicks} clk", style = Typography.labelSmall.copy(color = NexusGoogleBlue))
                                    }
                                }
                            }
                        }
                    }
                    if (analytics.countries.isNotEmpty() || analytics.devices.isNotEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Audience Breakdown", style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                                analytics.devices.forEach { d ->
                                    Text("${d.label}: ${d.impressions} imp • ${d.clicks} clk", style = Typography.bodySmall.copy(color = colors.textSecondary))
                                }
                                analytics.countries.take(4).forEach { c ->
                                    Text("Region ${c.label}: ${c.impressions} imp", style = Typography.bodySmall.copy(color = colors.textSecondary))
                                }
                            }
                        }
                    }
                }
            }
        } else if (activeTab == 1) {
            // === COVERAGE, REQUEST CRAWL & LIVE PAGE AUDIT ===
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Request Crawl / Submit Sitemap", style = Typography.titleMedium.copy(color = colors.textPrimary))
                    GlassTextField(value = crawlUrlInput, onValueChange = { crawlUrlInput = it }, placeholder = "https://example.com/page", singleLine = true)
                    GlassTextField(value = sitemapInput, onValueChange = { sitemapInput = it }, placeholder = "Optional sitemap.xml URL", singleLine = true)
                    GlassButton(
                        onClick = {
                            onRequestCrawl(selectedDomain.orEmpty(), crawlUrlInput.trim(), sitemapInput.trim())
                        },
                        enabled = !isBusy && (crawlUrlInput.isNotBlank() || sitemapInput.isNotBlank()),
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Queue Priority Crawl", style = Typography.labelLarge.copy(color = Color.White))
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BugReport, contentDescription = null, tint = NexusVibrantTeal, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Live Page Inspector & Audit", style = Typography.titleMedium.copy(color = colors.textPrimary))
                    }
                    GlassTextField(value = auditUrlInput, onValueChange = { auditUrlInput = it }, placeholder = "https://example.com/article", singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassButton(
                            onClick = { if (auditUrlInput.isNotBlank()) onAuditPage(auditUrlInput.trim()) },
                            enabled = !isBusy && auditUrlInput.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Run Live Audit", style = Typography.labelLarge.copy(color = NexusGoogleBlue))
                        }
                        GlassButton(
                            onClick = { if (auditUrlInput.isNotBlank()) onRunAiAudit(auditUrlInput.trim()) },
                            enabled = !isBusy && auditUrlInput.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.dino_logo),
                                    contentDescription = "Dino AI",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(16.dp).clip(CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dino SEO Advice", style = Typography.labelLarge.copy(color = NexusVibrantPurple))
                            }
                        }
                    }

                    if (audit != null) {
                        GlassInsetBox(padding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("HTTP ${audit.httpStatus} • TTFB ${audit.ttfbMs} ms • Mobile: ${if (audit.mobileFriendly) "OK" else "Needs Viewport"}", style = Typography.labelLarge.copy(color = NexusGoogleBlue))
                                Text("Title: ${audit.title}", style = Typography.bodySmall.copy(color = colors.textPrimary))
                                if (audit.structuredDataTypes.isNotEmpty()) {
                                    Text("JSON-LD Types: ${audit.structuredDataTypes.joinToString(", ")}", style = Typography.labelSmall.copy(color = NexusGoogleGreen))
                                }
                                if (audit.issues.isNotEmpty()) {
                                    audit.issues.forEach { iss ->
                                        Text("• $iss", style = Typography.bodySmall.copy(color = NexusGoogleRed))
                                    }
                                } else {
                                    Text("No critical SEO or schema issues detected.", style = Typography.bodySmall.copy(color = NexusGoogleGreen))
                                }
                            }
                        }
                    }

                    if (!aiAuditAdvice.isNullOrBlank()) {
                        GlassInsetBox(padding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = R.drawable.dino_logo),
                                        contentDescription = "Dino AI",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(18.dp).clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Dino AI SEO Advisor", style = Typography.labelLarge.copy(color = NexusVibrantPurple, fontWeight = FontWeight.Bold))
                                }
                                Text(aiAuditAdvice, style = Typography.bodySmall.copy(color = colors.textPrimary))
                            }
                        }
                    }
                }
            }
        } else if (activeTab == 2) {
            // === PUBLIC NEXUS TRENDS ===
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.TrendingUp, contentDescription = null, tint = NexusVibrantPurple, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Public NEXUS Trends", style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                    }
                    if (trends == null) {
                        Text("Loading live trends from NEXUS index...", style = Typography.bodySmall.copy(color = colors.textSecondary))
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            MetricStatCard("Indexed Pages", "${trends.indexedDocsTotal}", NexusGoogleBlue, Modifier.weight(1f))
                            MetricStatCard("Products", "${trends.productsCount}", NexusGoogleGreen, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            MetricStatCard("Personas", "${trends.personasCount}", NexusVibrantPurple, Modifier.weight(1f))
                            MetricStatCard("Verified Sites", "${trends.verifiedSitesCount}", NexusVibrantOrange, Modifier.weight(1f))
                        }

                        if (trends.trendingQueries.isNotEmpty()) {
                            Text("Rising Queries Worldwide", style = Typography.titleSmall.copy(color = colors.textPrimary))
                            trends.trendingQueries.take(8).forEachIndexed { idx, (q, cnt) ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text("${idx + 1}. $q", style = Typography.bodyMedium.copy(color = colors.textPrimary), modifier = Modifier.weight(1f))
                                    Text("$cnt searches", style = Typography.labelSmall.copy(color = NexusGoogleBlue))
                                }
                            }
                        }
                    }
                }
            }

            // === AUDITED NEXUS DATASET & INDEX SUMMARY ===
            val ds = indexSummary ?: IndexDatasetSummary()
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = NexusGoogleBlue, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("NEXUS Dataset & Index Audit", style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                            Text(
                                text = if (ds.isLiveBackend) "Live Backend Index" else "Audited Embedded Baseline",
                                style = Typography.labelSmall.copy(color = if (ds.isLiveBackend) NexusGoogleGreen else colors.textTertiary)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricStatCard("Live Docs", "${ds.documentsCount}", NexusGoogleBlue, Modifier.weight(1f))
                        MetricStatCard("Unique Domains", "${ds.uniqueDomainsCount}", NexusVibrantTeal, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricStatCard("Curated Brands", "${ds.curatedBrandsCount}", NexusVibrantPurple, Modifier.weight(1f))
                        MetricStatCard("Crawl Queue", "${ds.queueTotal}", NexusVibrantOrange, Modifier.weight(1f))
                    }
                    GlassInsetBox(padding = 10.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Queue Breakdown: ${ds.queuePending} Pending • ${ds.queueDone} Done • ${ds.queueFailed} Failed (${ds.queueUniqueDomainsCount} domains)",
                                style = Typography.bodySmall.copy(color = colors.textPrimary)
                            )
                            Text(
                                "Media & Entities: ${ds.mediaImagesCount} cached images • ${ds.productsCount} indexed products • ${ds.personasCount} notable personas • ${ds.verifiedSitesCount} verified sites",
                                style = Typography.bodySmall.copy(color = colors.textSecondary)
                            )
                            Text(
                                "Pre-seeded Archives: ${ds.preSeededArchiveDocs} search_index docs • ${ds.preSeededArchiveQueue} crawler_queue URLs",
                                style = Typography.bodySmall.copy(color = colors.textTertiary)
                            )
                            if (ds.topDomains.isNotEmpty()) {
                                Text(
                                    "Top Domains: ${ds.topDomains.take(3).joinToString(", ") { "${it.first} (${it.second})" }}",
                                    style = Typography.labelSmall.copy(color = NexusGoogleBlue)
                                )
                            }
                        }
                    }
                }
            }
        } else if (activeTab == 3) {
            // === MODERATION QUEUE ===
            val (pendingPersonas, openReports) = moderationQueue
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Moderation Queue", style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                    if (pendingPersonas.isEmpty() && openReports.isEmpty()) {
                        Text("No pending profiles or error reports right now.", style = Typography.bodySmall.copy(color = colors.textSecondary))
                    }
                    pendingPersonas.forEach { p ->
                        GlassInsetBox(padding = 10.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.fullName, style = Typography.labelLarge.copy(color = colors.textPrimary))
                                    Text("${p.subtitle} (${p.moderationStatus})", style = Typography.bodySmall.copy(color = colors.textSecondary))
                                }
                                GlassChip("Approve", true, onClick = { onModeratePersona(p.id, "APPROVED") }, accentColor = NexusGoogleGreen, icon = {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                })
                                Spacer(modifier = Modifier.width(6.dp))
                                GlassChip("Reject", false, onClick = { onModeratePersona(p.id, "REJECTED") }, accentColor = NexusGoogleRed, icon = {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                })
                            }
                        }
                    }
                    openReports.forEach { (_, targetLabel, reason) ->
                        GlassInsetBox(padding = 10.dp, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text(targetLabel, style = Typography.labelLarge.copy(color = NexusVibrantOrange))
                                Text(reason, style = Typography.bodySmall.copy(color = colors.textSecondary))
                            }
                        }
                    }
                }
            }
        } else {
            // === DEVELOPERS DOCS ===
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, contentDescription = null, tint = NexusGoogleGreen, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("NEXUS Webmaster & Schema Docs", style = Typography.titleMedium.copy(color = colors.textPrimary))
                    }
                    Text("1. OpenSearch Discovery: /opensearch.xml & /search?q=%s", style = Typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = colors.textPrimary))
                    Text("2. Schema.org Product/Offer JSON-LD: Automatically indexed into Shopping Products carousel.", style = Typography.bodySmall.copy(color = colors.textSecondary))
                    Text("3. Schema.org Person / Knowledge Panel: Verified via personality.shivonex.com or <meta name=\"nexus-verify\">.", style = Typography.bodySmall.copy(color = colors.textSecondary))
                    Text("4. Public Search API: GET /api/search?q=...&category=All|Images|News|Videos", style = Typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = colors.textPrimary))
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun MetricStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalLiquidGlassColors.current
    GlassCard(padding = 12.dp, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = Typography.labelSmall.copy(color = colors.textTertiary))
            Text(value, style = Typography.titleLarge.copy(color = accent, fontWeight = FontWeight.ExtraBold))
        }
    }
}

@Composable
private fun ConsoleTimeseriesChart(series: List<ConsoleDailyMetric>) {
    val maxImp = (series.maxOfOrNull { it.impressions } ?: 1).coerceAtLeast(1)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .padding(vertical = 8.dp)
    ) {
        val w = size.width
        val h = size.height
        val count = series.size.coerceAtLeast(2)
        val stepX = w / (count - 1).toFloat()

        // Horizontal gridlines
        for (i in 0..3) {
            val y = h * (i / 3f)
            drawLine(
                color = Color(0x1F64748B),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.5f
            )
        }

        val impPath = Path()
        val clkPath = Path()
        series.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val yImp = h - ((pt.impressions.toFloat() / maxImp.toFloat()) * (h - 16f)) - 8f
            val yClk = h - ((pt.clicks.toFloat() / maxImp.toFloat()) * (h - 16f)) - 8f
            if (idx == 0) {
                impPath.moveTo(x, yImp)
                clkPath.moveTo(x, yClk)
            } else {
                impPath.lineTo(x, yImp)
                clkPath.lineTo(x, yClk)
            }
            drawCircle(color = NexusGoogleBlue, radius = 4f, center = Offset(x, yImp))
            drawCircle(color = NexusVibrantPurple, radius = 4f, center = Offset(x, yClk))
        }
        drawPath(path = impPath, color = NexusGoogleBlue, style = Stroke(width = 4f, cap = StrokeCap.Round))
        drawPath(path = clkPath, color = NexusVibrantPurple, style = Stroke(width = 4f, cap = StrokeCap.Round))
    }
}

package com.example.nexus.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.R

/**
 * Widget B: Responsive Frosted White Glass Quick Hub
 * - Adapts padding, labels, and Trending Now row dynamically to prevent clipping on any launcher grid
 * - Top Search Pill (Search + AI Mode + Mic)
 * - 4 Colorful Rounded Quick Actions: Dino AI, Research, Saved, Recents
 * - Optional "Trending now" clickable topic chips on taller heights
 */
class NexusHubWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT = DpSize(200.dp, 100.dp)
        private val MEDIUM = DpSize(280.dp, 145.dp)
        private val EXPANDED = DpSize(320.dp, 200.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT, MEDIUM, EXPANDED))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val searchIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_SEARCH)
        val aiModeIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_AI_MODE)
        val voiceIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_VOICE)
        val researchIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_DEEP_RESEARCH)
        val savedIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_SAVED)
        val recentsIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_RECENTS)

        val trendingTopics = listOf("Python", "AI News", "GitHub")

        provideContent {
            val size = LocalSize.current
            val isNarrow = size.width < 250.dp
            val showTrending = size.height >= 158.dp
            val cardPad = if (isNarrow) 8.dp else 12.dp
            val gap = if (isNarrow) 6.dp else 9.dp
            val tilePadV = if (showTrending) 7.dp else 9.dp
            val showTileLabels = size.width >= 220.dp

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(ImageProvider(R.drawable.widget_glass_card_bg))
                        .padding(cardPad)
                ) {
                    // Top Embedded Search Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(if (isNarrow) 40.dp else 44.dp)
                            .cornerRadius(22.dp)
                            .background(ImageProvider(R.drawable.widget_glass_pill_bg))
                            .padding(horizontal = if (isNarrow) 10.dp else 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = GlanceModifier
                                .defaultWeight()
                                .clickable(actionStartActivity(searchIntent))
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.nexus_logo),
                                contentDescription = "NEXUS",
                                modifier = GlanceModifier.size(if (isNarrow) 20.dp else 22.dp)
                            )
                            Spacer(modifier = GlanceModifier.width(if (isNarrow) 6.dp else 8.dp))
                            Text(
                                text = if (isNarrow) "Search" else "Search NEXUS",
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFF475569)),
                                    fontSize = if (isNarrow) 13.sp else 14.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = GlanceModifier
                                .size(30.dp)
                                .cornerRadius(15.dp)
                                .clickable(actionStartActivity(aiModeIntent))
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.dino_logo),
                                contentDescription = "Dino AI",
                                modifier = GlanceModifier.size(19.dp)
                            )
                        }
                        if (!isNarrow) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = GlanceModifier
                                    .size(30.dp)
                                    .cornerRadius(15.dp)
                                    .clickable(actionStartActivity(voiceIntent))
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_mic),
                                    contentDescription = "Voice Search",
                                    modifier = GlanceModifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(gap))

                    // 4 Colorful Quick-Action Buttons
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.fillMaxWidth()
                    ) {
                        HubQuickActionTile(
                            label = "Dino AI",
                            iconRes = R.drawable.dino_logo,
                            accent = Color(0xFF8B5CF6),
                            bgTint = Color(0x1F8B5CF6),
                            intent = aiModeIntent,
                            showLabel = showTileLabels,
                            verticalPad = tilePadV,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(if (isNarrow) 4.dp else 6.dp))
                        HubQuickActionTile(
                            label = "Research",
                            iconRes = R.drawable.ic_widget_flask,
                            accent = Color(0xFF0D9488),
                            bgTint = Color(0x1F0D9488),
                            intent = researchIntent,
                            showLabel = showTileLabels,
                            verticalPad = tilePadV,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(if (isNarrow) 4.dp else 6.dp))
                        HubQuickActionTile(
                            label = "Saved",
                            iconRes = R.drawable.ic_widget_bookmark,
                            accent = Color(0xFF1A73E8),
                            bgTint = Color(0x1F1A73E8),
                            intent = savedIntent,
                            showLabel = showTileLabels,
                            verticalPad = tilePadV,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(if (isNarrow) 4.dp else 6.dp))
                        HubQuickActionTile(
                            label = "Recents",
                            iconRes = R.drawable.ic_widget_history,
                            accent = Color(0xFFF97316),
                            bgTint = Color(0x1FF97316),
                            intent = recentsIntent,
                            showLabel = showTileLabels,
                            verticalPad = tilePadV,
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }

                    if (showTrending) {
                        Spacer(modifier = GlanceModifier.height(gap))

                        Text(
                            text = "Trending now",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF64748B)),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.height(5.dp))
                        val visibleTopics = if (isNarrow) trendingTopics.take(2) else trendingTopics
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = GlanceModifier.fillMaxWidth()
                        ) {
                            visibleTopics.forEachIndexed { idx, topic ->
                                val chipIntent = WidgetIntentHelper.buildMainIntent(
                                    context,
                                    WidgetIntentHelper.ACTION_WIDGET_QUERY,
                                    query = topic
                                )
                                val chipTextColor = when (idx) {
                                    0 -> Color(0xFF1A73E8)
                                    1 -> Color(0xFF8B5CF6)
                                    else -> Color(0xFF34A853)
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .height(28.dp)
                                        .cornerRadius(14.dp)
                                        .background(ImageProvider(R.drawable.widget_glass_chip_bg))
                                        .clickable(actionStartActivity(chipIntent))
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = topic,
                                        style = TextStyle(
                                            color = ColorProvider(chipTextColor),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                                if (idx < visibleTopics.lastIndex) {
                                    Spacer(modifier = GlanceModifier.width(6.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubQuickActionTile(
    label: String,
    iconRes: Int,
    accent: Color,
    bgTint: Color,
    intent: Intent,
    showLabel: Boolean,
    verticalPad: androidx.compose.ui.unit.Dp,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .cornerRadius(16.dp)
            .background(ColorProvider(bgTint))
            .clickable(actionStartActivity(intent))
            .padding(vertical = verticalPad, horizontal = 4.dp)
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = label,
            modifier = GlanceModifier.size(20.dp)
        )
        if (showLabel) {
            Spacer(modifier = GlanceModifier.height(3.dp))
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(accent),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}

class NexusHubWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NexusHubWidget()
}

package com.example.nexus.widgets

import android.content.Context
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
 * Widget A: Responsive Translucent White Liquid Glass Search Pill
 * - Adapts cleanly across compact (2x1), medium (3x1), and wide (4x1+) home screen sizes
 * - NEXUS logo + adaptive hint text ("Search" / "Search NEXUS")
 * - Action icons scale smoothly without clipping or overflowing on narrow cells
 */
class NexusSearchWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT = DpSize(140.dp, 50.dp)
        private val MEDIUM = DpSize(220.dp, 54.dp)
        private val WIDE = DpSize(300.dp, 58.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT, MEDIUM, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val searchIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_SEARCH)
        val aiModeIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_AI_MODE)
        val voiceIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_VOICE)
        val researchIntent = WidgetIntentHelper.buildMainIntent(context, WidgetIntentHelper.ACTION_WIDGET_DEEP_RESEARCH)

        provideContent {
            val size = LocalSize.current
            val isCompact = size.width < 200.dp
            val isWide = size.width >= 275.dp
            val pillHeight = if (isCompact) 48.dp else 54.dp
            val hPad = if (isCompact) 10.dp else 14.dp
            val actionSize = if (isWide) 38.dp else 34.dp
            val iconSize = if (isWide) 21.dp else 19.dp

            GlanceTheme {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(pillHeight)
                            .cornerRadius(28.dp)
                            .background(ImageProvider(R.drawable.widget_glass_pill_bg))
                            .padding(horizontal = hPad)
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
                                modifier = GlanceModifier.size(if (isCompact) 24.dp else 28.dp)
                            )
                            Spacer(modifier = GlanceModifier.width(if (isCompact) 6.dp else 10.dp))
                            Text(
                                text = if (isCompact) "Search" else "Search NEXUS",
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFF475569)),
                                    fontSize = if (isCompact) 13.sp else 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = GlanceModifier.width(4.dp))

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = GlanceModifier
                                .size(actionSize)
                                .cornerRadius(19.dp)
                                .clickable(actionStartActivity(aiModeIntent))
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.dino_logo),
                                contentDescription = "Dino AI",
                                modifier = GlanceModifier.size(iconSize)
                            )
                        }

                        if (!isCompact) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = GlanceModifier
                                    .size(actionSize)
                                    .cornerRadius(19.dp)
                                    .clickable(actionStartActivity(voiceIntent))
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_mic),
                                    contentDescription = "Voice Search",
                                    modifier = GlanceModifier.size(iconSize)
                                )
                            }
                        }

                        if (isWide) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = GlanceModifier
                                    .size(actionSize)
                                    .cornerRadius(19.dp)
                                    .clickable(actionStartActivity(researchIntent))
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_flask),
                                    contentDescription = "Deep Research",
                                    modifier = GlanceModifier.size(iconSize)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

class NexusSearchWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NexusSearchWidget()
}

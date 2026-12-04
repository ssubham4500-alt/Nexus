package com.example.nexus.widgets

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri

object WidgetIntentHelper {
    const val ACTION_WIDGET_SEARCH = "com.example.nexus.ACTION_WIDGET_SEARCH"
    const val ACTION_WIDGET_AI_MODE = "com.example.nexus.ACTION_WIDGET_AI_MODE"
    const val ACTION_WIDGET_VOICE = "com.example.nexus.ACTION_WIDGET_VOICE"
    const val ACTION_WIDGET_DEEP_RESEARCH = "com.example.nexus.ACTION_WIDGET_DEEP_RESEARCH"
    const val ACTION_WIDGET_SAVED = "com.example.nexus.ACTION_WIDGET_SAVED"
    const val ACTION_WIDGET_RECENTS = "com.example.nexus.ACTION_WIDGET_RECENTS"
    const val ACTION_WIDGET_QUERY = "com.example.nexus.ACTION_WIDGET_QUERY"
    const val EXTRA_WIDGET_QUERY = "nexus_widget_query"

    fun buildMainIntent(
        context: Context,
        action: String,
        query: String? = null
    ): Intent {
        val encodedTag = if (!query.isNullOrBlank()) Uri.encode(query) else action.lowercase()
        return Intent(action).apply {
            component = ComponentName(context.packageName, "com.example.MainActivity")
            data = Uri.parse("nexus://widget/$encodedTag")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!query.isNullOrBlank()) {
                putExtra(EXTRA_WIDGET_QUERY, query)
            }
        }
    }
}

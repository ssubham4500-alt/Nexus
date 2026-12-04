package com.example.nexus.data

import android.content.Context
import com.example.nexus.model.PersonaEditSuggestion
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

internal class PersonaSuggestionStore(appContext: Context?) {

    private val storeFile: File? = appContext?.filesDir?.let { File(it, "nexus_persona_suggestions.json") }
    private val suggestions = CopyOnWriteArrayList<PersonaEditSuggestion>()

    init {
        load()
    }

    @Synchronized
    private fun load() {
        val f = storeFile ?: return
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            val loaded = mutableListOf<PersonaEditSuggestion>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "").trim()
                val reason = o.optString("reason", "").trim()
                if (id.isNotBlank() && reason.isNotBlank()) {
                    loaded.add(
                        PersonaEditSuggestion(
                            id = id,
                            personId = o.optString("personId", ""),
                            personName = o.optString("personName", "Unknown Profile"),
                            type = o.optString("type", "CORRECTION"),
                            reason = reason,
                            reporterEmail = o.optString("reporterEmail", "guest@nexus.search"),
                            status = o.optString("status", "PENDING"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
            suggestions.clear()
            suggestions.addAll(loaded.sortedByDescending { it.createdAt })
        }
    }

    @Synchronized
    private fun persistLocked() {
        val f = storeFile ?: return
        runCatching {
            val arr = JSONArray()
            suggestions.forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("personId", s.personId)
                        put("personName", s.personName)
                        put("type", s.type)
                        put("reason", s.reason)
                        put("reporterEmail", s.reporterEmail)
                        put("status", s.status)
                        put("createdAt", s.createdAt)
                    }
                )
            }
            f.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    fun listAll(): List<PersonaEditSuggestion> = suggestions.sortedByDescending { it.createdAt }

    @Synchronized
    fun addSuggestion(
        personId: String,
        personName: String,
        type: String,
        reason: String,
        reporterEmail: String
    ): PersonaEditSuggestion {
        val cleanReason = reason.trim()
        val item = PersonaEditSuggestion(
            id = "sug_${UUID.randomUUID().toString().take(12)}",
            personId = personId.trim(),
            personName = personName.trim().ifBlank { "Profile" },
            type = type.trim().ifBlank { "CORRECTION" },
            reason = cleanReason,
            reporterEmail = reporterEmail.trim().ifBlank { "guest@nexus.search" },
            status = "PENDING",
            createdAt = System.currentTimeMillis()
        )
        suggestions.add(0, item)
        persistLocked()
        return item
    }

    @Synchronized
    fun updateStatus(id: String, newStatus: String): List<PersonaEditSuggestion> {
        val idx = suggestions.indexOfFirst { it.id == id }
        if (idx >= 0) {
            suggestions[idx] = suggestions[idx].copy(status = newStatus.uppercase())
            persistLocked()
        }
        return listAll()
    }

    @Synchronized
    fun delete(id: String): List<PersonaEditSuggestion> {
        if (suggestions.removeAll { it.id == id }) {
            persistLocked()
        }
        return listAll()
    }

    companion object {
        const val ADMIN_SUGGESTIONS_EMAIL = "swainom879@gmail.com"
    }
}

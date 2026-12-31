package com.aura.agent.data

import android.content.Context
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.NoteItem
import com.aura.agent.model.VoiceLanguage
import org.json.JSONArray
import org.json.JSONObject

class LocalMemoryStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("veera_memory_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): AgentSettings {
        val langName = prefs.getString("voice_language", VoiceLanguage.AUTO.name) ?: VoiceLanguage.AUTO.name
        val language = runCatching { VoiceLanguage.valueOf(langName) }.getOrDefault(VoiceLanguage.AUTO)
        return AgentSettings(
            speakResponses = prefs.getBoolean("speak_responses", true),
            autoListen = prefs.getBoolean("auto_listen", true),
            speechRate = prefs.getFloat("speech_rate", 1.0f),
            speechPitch = prefs.getFloat("speech_pitch", 1.05f),
            defaultCity = prefs.getString("default_city", "Chennai") ?: "Chennai",
            voiceLanguage = language
        )
    }

    fun saveSettings(settings: AgentSettings) {
        prefs.edit()
            .putBoolean("speak_responses", settings.speakResponses)
            .putBoolean("auto_listen", settings.autoListen)
            .putFloat("speech_rate", settings.speechRate)
            .putFloat("speech_pitch", settings.speechPitch)
            .putString("default_city", settings.defaultCity.trim().ifEmpty { "Chennai" })
            .putString("voice_language", settings.voiceLanguage.name)
            .apply()
    }

    fun addNote(content: String): NoteItem {
        val current = getNotes().toMutableList()
        val item = NoteItem(content = content.trim())
        current.add(0, item)
        saveNotes(current)
        return item
    }

    fun getNotes(): List<NoteItem> {
        val raw = prefs.getString("notes_json", "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        NoteItem(
                            id = obj.optString("id"),
                            content = obj.optString("content"),
                            createdAt = obj.optLong("createdAt")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearNotes() {
        saveNotes(emptyList())
    }

    private fun saveNotes(notes: List<NoteItem>) {
        val array = JSONArray()
        notes.take(100).forEach { note ->
            array.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("content", note.content)
                    put("createdAt", note.createdAt)
                }
            )
        }
        prefs.edit().putString("notes_json", array.toString()).apply()
    }
}

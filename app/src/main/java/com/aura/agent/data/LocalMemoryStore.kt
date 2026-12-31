package com.aura.agent.data

import android.content.Context
import android.net.Uri
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.AiBrainPriority
import com.aura.agent.model.AvatarStyle
import com.aura.agent.model.CloudAiModel
import com.aura.agent.model.GeminiVoice
import com.aura.agent.model.NoteItem
import com.aura.agent.model.VoiceLanguage
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class LocalMemoryStore(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("veera_memory_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): AgentSettings {
        val langName = prefs.getString("voice_language", VoiceLanguage.TAMIL_IN.name) ?: VoiceLanguage.TAMIL_IN.name
        val language = runCatching { VoiceLanguage.valueOf(langName) }.getOrDefault(VoiceLanguage.TAMIL_IN)

        val avatarName = prefs.getString("avatar_style", AvatarStyle.PHOTOREALISTIC.name) ?: AvatarStyle.PHOTOREALISTIC.name
        val avatarStyle = runCatching { AvatarStyle.valueOf(avatarName) }.getOrDefault(AvatarStyle.PHOTOREALISTIC)

        val priorityName = prefs.getString("brain_priority", AiBrainPriority.LOCAL_GEMMA_FIRST.name) ?: AiBrainPriority.LOCAL_GEMMA_FIRST.name
        val brainPriority = runCatching { AiBrainPriority.valueOf(priorityName) }.getOrDefault(AiBrainPriority.LOCAL_GEMMA_FIRST)

        val cloudName = prefs.getString("cloud_model", CloudAiModel.GEMMA_4_26B.name) ?: CloudAiModel.GEMMA_4_26B.name
        val cloudModel = runCatching { CloudAiModel.valueOf(cloudName) }.getOrDefault(CloudAiModel.GEMMA_4_26B)

        val gVoiceName = prefs.getString("gemini_voice", GeminiVoice.CHARON.name) ?: GeminiVoice.CHARON.name
        val geminiVoice = runCatching { GeminiVoice.valueOf(gVoiceName) }.getOrDefault(GeminiVoice.CHARON)

        val savedPhoto = prefs.getString("reference_photo_path", null)
        val validPhoto = savedPhoto?.takeIf { File(it).exists() }

        val savedGemma = prefs.getString("local_gemma_path", null)
        val validGemma = savedGemma?.takeIf { File(it).exists() }

        return AgentSettings(
            speakResponses = prefs.getBoolean("speak_responses", true),
            autoListen = prefs.getBoolean("auto_listen", true),
            speechRate = prefs.getFloat("speech_rate", 0.96f),
            speechPitch = prefs.getFloat("speech_pitch", 0.88f),
            defaultCity = prefs.getString("default_city", "Chennai") ?: "Chennai",
            voiceLanguage = language,
            avatarStyle = avatarStyle,
            referencePhotoPath = validPhoto,
            museTalkServerUrl = prefs.getString("musetalk_server_url", "") ?: "",
            museTalkApiKey = prefs.getString("musetalk_api_key", "") ?: "",
            selectedLocalVoiceName = prefs.getString("local_voice_name", null),
            brainPriority = brainPriority,
            localGemmaPath = validGemma,
            geminiApiKey = prefs.getString("gemini_api_key", "") ?: "",
            cloudModel = cloudModel,
            useGeminiTts = prefs.getBoolean("use_gemini_tts", false),
            geminiVoice = geminiVoice,
            ollamaUrl = prefs.getString("ollama_url", "http://127.0.0.1:11434") ?: "http://127.0.0.1:11434",
            ollamaModel = prefs.getString("ollama_model", "gemma3:4b") ?: "gemma3:4b",
            customMasterPrompt = prefs.getString("custom_master_prompt", "") ?: ""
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
            .putString("avatar_style", settings.avatarStyle.name)
            .putString("reference_photo_path", settings.referencePhotoPath)
            .putString("musetalk_server_url", settings.museTalkServerUrl.trim())
            .putString("musetalk_api_key", settings.museTalkApiKey.trim())
            .putString("local_voice_name", settings.selectedLocalVoiceName)
            .putString("brain_priority", settings.brainPriority.name)
            .putString("local_gemma_path", settings.localGemmaPath)
            .putString("gemini_api_key", settings.geminiApiKey.trim())
            .putString("cloud_model", settings.cloudModel.name)
            .putBoolean("use_gemini_tts", settings.useGeminiTts)
            .putString("gemini_voice", settings.geminiVoice.name)
            .putString("ollama_url", settings.ollamaUrl.trim())
            .putString("ollama_model", settings.ollamaModel.trim().ifEmpty { "gemma3:4b" })
            .putString("custom_master_prompt", settings.customMasterPrompt)
            .apply()
    }

    fun saveReferencePhotoFromUri(uri: Uri): String? {
        return try {
            val dir = File(context.filesDir, "avatar").apply { mkdirs() }
            val dest = File(dir, "veera_ref_photo.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            if (dest.exists() && dest.length() > 0L) dest.absolutePath else null
        } catch (_: Exception) {
            null
        }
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
                    add(NoteItem(obj.optString("id"), obj.optString("content"), obj.optLong("createdAt")))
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
            array.put(JSONObject().apply {
                put("id", note.id)
                put("content", note.content)
                put("createdAt", note.createdAt)
            })
        }
        prefs.edit().putString("notes_json", array.toString()).apply()
    }
}

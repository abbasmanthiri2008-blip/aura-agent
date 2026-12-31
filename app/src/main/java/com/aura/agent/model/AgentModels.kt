package com.aura.agent.model

import java.util.UUID

enum class AgentState(val label: String) {
    IDLE("தயார்"),
    LISTENING("கேட்கிறேன்"),
    THINKING("சிந்திக்கிறேன்"),
    SEARCHING("தேடுகிறேன்"),
    SPEAKING("பேசுகிறேன்"),
    EXECUTING("செயல்படுத்துகிறேன்"),
    AWAITING_APPROVAL("அனுமதி தேவை"),
    ERROR("கவனம்")
}

enum class AvatarEmotion(val label: String, val emoji: String) {
    NEUTRAL("இயல்பு", "😌"),
    HAPPY("மகிழ்ச்சி", "😊"),
    LAUGHING("சிரிப்பு", "😄"),
    THINKING("சிந்தனை", "🤔"),
    SURPRISED("ஆச்சரியம்", "😮"),
    SERIOUS("கவனம் / ஆலோசனை", "🧐")
}

enum class MessageSender {
    USER,
    VEERA,
    SYSTEM
}

enum class VoiceLanguage(val code: String, val label: String, val shortLabel: String) {
    TAMIL_IN("ta-IN", "தமிழ் (Tamil)", "தமிழ்"),
    AUTO("", "Auto (தமிழ் / EN)", "AUTO"),
    ENGLISH_IN("en-IN", "English (India)", "EN")
}

enum class AvatarStyle(val label: String) {
    PHOTOREALISTIC("மனித அவதார்"),
    HOLOGRAM("ஹாலோகிராம்")
}

enum class AiBrainPriority(val label: String) {
    LOCAL_GEMMA_FIRST("போன் Gemma (Offline)"),
    CLOUD_FIRST("Cloud AI (Gemma 4 / Gemini)"),
    OLLAMA_FIRST("Ollama Server")
}

enum class CloudAiModel(val id: String, val label: String) {
    GEMMA_4_26B("gemma-4-26b-a4b-it", "Gemma 4 (26B Fast)"),
    GEMMA_4_31B("gemma-4-31b-it", "Gemma 4 (31B Smart)"),
    GEMINI_HELIUM("gemini-helium", "Gemini Helium (Best)")
}

enum class GeminiVoice(val id: String, val label: String) {
    CHARON("Charon", "Charon — ஆழமான ஆண் குரல்"),
    ORUS("Orus", "Orus — தெளிவான ஆண் குரல்"),
    FENRIR("Fenrir", "Fenrir — வலிமையான ஆண் குரல்"),
    PUCK("Puck", "Puck — நட்பான ஆண் குரல்"),
    KORE("Kore", "Kore — மென்மையான பெண் குரல்")
}

data class PendingSecurityAction(
    val id: String = UUID.randomUUID().toString(),
    val category: String,
    val title: String,
    val detail: String,
    val commandText: String,
    val execute: suspend () -> String
)

data class SearchResultItem(
    val title: String,
    val snippet: String,
    val url: String,
    val source: String = ""
)

data class NetworkProbeResult(
    val name: String,
    val ok: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val detail: String
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val badge: String? = null,
    val reasoningTrace: String? = null,
    val emotion: AvatarEmotion? = null,
    val searchResults: List<SearchResultItem> = emptyList(),
    val actionHint: String? = null
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class NotificationSnapshot(
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long
)

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class AgentSettings(
    val speakResponses: Boolean = true,
    val autoListen: Boolean = true,
    val speechRate: Float = 0.96f,
    val speechPitch: Float = 0.88f,
    val defaultCity: String = "Chennai",
    val voiceLanguage: VoiceLanguage = VoiceLanguage.TAMIL_IN,
    val avatarStyle: AvatarStyle = AvatarStyle.PHOTOREALISTIC,
    val referencePhotoPath: String? = null,
    val museTalkServerUrl: String = "",
    val museTalkApiKey: String = "",
    val selectedLocalVoiceName: String? = null,
    val brainPriority: AiBrainPriority = AiBrainPriority.LOCAL_GEMMA_FIRST,
    val localGemmaPath: String? = null,
    val geminiApiKey: String = "",
    val cloudModel: CloudAiModel = CloudAiModel.GEMMA_4_26B,
    val useGeminiTts: Boolean = false,
    val geminiVoice: GeminiVoice = GeminiVoice.CHARON,
    val ollamaUrl: String = "http://127.0.0.1:11434",
    val ollamaModel: String = "gemma3:4b",
    val customMasterPrompt: String = ""
)

data class PermissionStatus(
    val microphone: Boolean = false,
    val camera: Boolean = false,
    val accessibility: Boolean = false,
    val notifications: Boolean = false,
    val contacts: Boolean = false,
    val phoneCall: Boolean = false
)

enum class ActiveTab {
    CALL,
    CHAT,
    APPS,
    SETTINGS
}

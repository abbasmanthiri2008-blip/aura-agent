package com.aura.agent.model

import java.util.UUID

enum class AgentState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SEARCHING("Searching web"),
    SPEAKING("Speaking"),
    EXECUTING("Controlling phone"),
    ERROR("Attention")
}

enum class MessageSender {
    USER,
    VEERA,
    SYSTEM
}

enum class VoiceLanguage(val code: String, val label: String, val shortLabel: String) {
    AUTO("", "Auto (EN / தமிழ்)", "AUTO"),
    ENGLISH_IN("en-IN", "English (India)", "EN"),
    TAMIL_IN("ta-IN", "தமிழ் (Tamil)", "தமிழ்")
}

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
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.05f,
    val defaultCity: String = "Chennai",
    val voiceLanguage: VoiceLanguage = VoiceLanguage.AUTO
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
    APPS,
    SETTINGS
}

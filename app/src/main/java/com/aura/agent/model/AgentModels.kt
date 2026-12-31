package com.aura.agent.model

import java.util.UUID

enum class AgentState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening..."),
    THINKING("Thinking..."),
    SPEAKING("Speaking"),
    EXECUTING("Controlling phone..."),
    ERROR("Attention")
}

enum class MessageSender {
    USER,
    AURA,
    SYSTEM
}

data class SearchResultItem(
    val title: String,
    val snippet: String,
    val url: String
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
    val autoListen: Boolean = false,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.05f,
    val defaultCity: String = "Mumbai"
)

data class PermissionStatus(
    val microphone: Boolean = false,
    val accessibility: Boolean = false,
    val notifications: Boolean = false,
    val contacts: Boolean = false,
    val phoneCall: Boolean = false
)

enum class ActiveTab {
    AGENT,
    APPS,
    SETTINGS
}

package com.aura.agent.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aura.agent.data.LocalMemoryStore
import com.aura.agent.engine.AgentEngine
import com.aura.agent.model.ActiveTab
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.AgentState
import com.aura.agent.model.ChatMessage
import com.aura.agent.model.InstalledAppInfo
import com.aura.agent.model.MessageSender
import com.aura.agent.model.PermissionStatus
import com.aura.agent.phone.PhoneController
import com.aura.agent.search.WebSearchService
import com.aura.agent.service.AuraAccessibilityService
import com.aura.agent.service.AuraNotificationListener
import com.aura.agent.voice.VoiceEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuraViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    private val memoryStore = LocalMemoryStore(ctx)
    val phoneController = PhoneController(ctx)
    private val searchService = WebSearchService()
    private val agentEngine = AgentEngine(phoneController, searchService, memoryStore)

    private val _agentState = MutableStateFlow(AgentState.IDLE)
    val agentState: StateFlow<AgentState> = _agentState.asStateFlow()

    private val _activeTab = MutableStateFlow(ActiveTab.AGENT)
    val activeTab: StateFlow<ActiveTab> = _activeTab.asStateFlow()

    private val _settings = MutableStateFlow(memoryStore.loadSettings())
    val settings: StateFlow<AgentSettings> = _settings.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionStatus())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                sender = MessageSender.AURA,
                text = "Hello! I'm AURA, your personal Android AI agent. Tap the microphone to talk, type any command, or grant Accessibility & Notification access in Settings for full phone control. Free web search and weather work right out of the box—no API key needed.",
                badge = "ONLINE"
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    val voiceEngine = VoiceEngine(
        context = ctx,
        scope = viewModelScope,
        onRecognizedText = { recognized -> submitCommand(recognized) },
        onSpeechFinished = {
            if (_agentState.value == AgentState.SPEAKING) {
                _agentState.value = AgentState.IDLE
            }
            if (_settings.value.autoListen && _permissions.value.microphone) {
                viewModelScope.launch {
                    delay(450L)
                    if (_agentState.value == AgentState.IDLE) {
                        startVoiceInput()
                    }
                }
            }
        },
        onVoiceError = { errorMsg ->
            _agentState.value = AgentState.ERROR
            appendMessage(ChatMessage(sender = MessageSender.SYSTEM, text = errorMsg, badge = "VOICE"))
            viewModelScope.launch {
                delay(1800L)
                if (_agentState.value == AgentState.ERROR) _agentState.value = AgentState.IDLE
            }
        }
    )

    val audioLevel: StateFlow<Float> = voiceEngine.audioLevel
    val partialTranscript: StateFlow<String> = voiceEngine.partialText
    val isListening: StateFlow<Boolean> = voiceEngine.isListening

    init {
        voiceEngine.updateVoiceTuning(_settings.value.speechRate, _settings.value.speechPitch)
        refreshPermissions()
        refreshApps()
        observeVoiceState()
    }

    private fun observeVoiceState() {
        viewModelScope.launch {
            voiceEngine.isListening.collect { listening ->
                if (listening) {
                    _agentState.value = AgentState.LISTENING
                } else if (_agentState.value == AgentState.LISTENING) {
                    _agentState.value = AgentState.IDLE
                }
            }
        }
        viewModelScope.launch {
            voiceEngine.isSpeaking.collect { speaking ->
                if (speaking) {
                    _agentState.value = AgentState.SPEAKING
                }
            }
        }
        viewModelScope.launch {
            AuraAccessibilityService.isConnected.collect { refreshPermissions() }
        }
        viewModelScope.launch {
            AuraNotificationListener.isConnected.collect { refreshPermissions() }
        }
    }

    fun selectTab(tab: ActiveTab) {
        _activeTab.value = tab
        if (tab == ActiveTab.APPS) refreshApps()
        if (tab == ActiveTab.SETTINGS) refreshPermissions()
    }

    fun updateInputText(text: String) {
        _inputText.value = text
    }

    fun refreshPermissions() {
        val mic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val contacts = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val call = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        _permissions.value = PermissionStatus(
            microphone = mic,
            accessibility = AuraAccessibilityService.isConnected.value || isAccessibilityEnabledInSettings(),
            notifications = AuraNotificationListener.isConnected.value || isNotificationListenerEnabledInSettings(),
            contacts = contacts,
            phoneCall = call
        )
    }

    private fun isAccessibilityEnabledInSettings(): Boolean {
        return try {
            val enabledServices = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabledServices.contains(ctx.packageName, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    private fun isNotificationListenerEnabledInSettings(): Boolean {
        return try {
            val listeners = Settings.Secure.getString(
                ctx.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            listeners.contains(ctx.packageName, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun refreshApps() {
        viewModelScope.launch {
            _installedApps.value = phoneController.getInstalledApps()
        }
    }

    fun launchApp(app: InstalledAppInfo) {
        _agentState.value = AgentState.EXECUTING
        val ok = phoneController.launchAppByPackage(app.packageName)
        appendMessage(
            ChatMessage(
                sender = MessageSender.AURA,
                text = if (ok) "Opening ${app.label}." else "Could not open ${app.label}.",
                badge = "APP LAUNCH"
            )
        )
        viewModelScope.launch {
            delay(900L)
            _agentState.value = AgentState.IDLE
        }
    }

    fun startVoiceInput() {
        refreshPermissions()
        if (!_permissions.value.microphone) {
            appendMessage(
                ChatMessage(
                    sender = MessageSender.SYSTEM,
                    text = "Grant Microphone permission first so I can hear you.",
                    badge = "PERMISSION"
                )
            )
            return
        }
        voiceEngine.startListening()
    }

    fun stopVoiceInput() {
        voiceEngine.stopListening()
        if (_agentState.value == AgentState.LISTENING) {
            _agentState.value = AgentState.IDLE
        }
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
        if (_agentState.value == AgentState.SPEAKING) {
            _agentState.value = AgentState.IDLE
        }
    }

    fun submitCommand(commandText: String) {
        val trimmed = commandText.trim()
        if (trimmed.isEmpty()) return
        _inputText.value = ""
        voiceEngine.stopSpeaking()
        appendMessage(ChatMessage(sender = MessageSender.USER, text = trimmed))
        _agentState.value = AgentState.THINKING

        viewModelScope.launch {
            val reply = try {
                agentEngine.handleCommand(trimmed, _settings.value.defaultCity)
            } catch (e: Exception) {
                _agentState.value = AgentState.ERROR
                appendMessage(
                    ChatMessage(
                        sender = MessageSender.AURA,
                        text = "Something went wrong: ${e.message ?: "unexpected error"}.",
                        badge = "ERROR"
                    )
                )
                delay(1400L)
                _agentState.value = AgentState.IDLE
                return@launch
            }

            if (reply.isPhoneAction) {
                _agentState.value = AgentState.EXECUTING
            }

            appendMessage(
                ChatMessage(
                    sender = MessageSender.AURA,
                    text = reply.text,
                    badge = reply.badge,
                    searchResults = reply.searchResults,
                    actionHint = reply.actionHint
                )
            )

            if (_settings.value.speakResponses) {
                voiceEngine.speak(reply.text)
            } else {
                delay(if (reply.isPhoneAction) 900L else 300L)
                _agentState.value = AgentState.IDLE
            }
        }
    }

    fun updateSettings(transform: (AgentSettings) -> AgentSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        memoryStore.saveSettings(updated)
        voiceEngine.updateVoiceTuning(updated.speechRate, updated.speechPitch)
    }

    fun clearChat() {
        _messages.value = listOf(
            ChatMessage(
                sender = MessageSender.AURA,
                text = "Conversation cleared. What can I help you with next?",
                badge = "READY"
            )
        )
    }

    fun handleActionHint(hint: String) {
        when (hint) {
            "open_accessibility_settings" -> phoneController.openSettingsScreen(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "open_notification_settings" -> phoneController.openSettingsScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    }

    fun openExternalUrl(url: String) {
        phoneController.openUrl(url)
    }

    fun openSystemIntent(action: String) {
        try {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun appendMessage(msg: ChatMessage) {
        _messages.value = (_messages.value + msg).takeLast(60)
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}

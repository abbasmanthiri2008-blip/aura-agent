package com.aura.agent.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aura.agent.ai.HybridAiBrain
import com.aura.agent.ai.LocalGemmaEngine
import com.aura.agent.ai.NeuralVideoAvatarClient
import com.aura.agent.data.LocalMemoryStore
import com.aura.agent.engine.AgentEngine
import com.aura.agent.model.ActiveTab
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.AgentState
import com.aura.agent.model.AvatarEmotion
import com.aura.agent.model.AvatarStyle
import com.aura.agent.model.ChatMessage
import com.aura.agent.model.InstalledAppInfo
import com.aura.agent.model.MessageSender
import com.aura.agent.model.NetworkProbeResult
import com.aura.agent.model.PendingSecurityAction
import com.aura.agent.model.PermissionStatus
import com.aura.agent.model.SearchResultItem
import com.aura.agent.model.VoiceLanguage
import com.aura.agent.phone.PhoneController
import com.aura.agent.search.WebSearchService
import com.aura.agent.service.AuraAccessibilityService
import com.aura.agent.service.AuraNotificationListener
import com.aura.agent.voice.VoiceEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AuraViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    private val memoryStore = LocalMemoryStore(ctx)
    val phoneController = PhoneController(ctx)
    private val searchService = WebSearchService()
    val localGemmaEngine = LocalGemmaEngine(ctx)
    private val hybridBrain = HybridAiBrain(localGemmaEngine)
    private val agentEngine = AgentEngine(phoneController, searchService, memoryStore, hybridBrain)

    private val _agentState = MutableStateFlow(AgentState.IDLE)
    val agentState: StateFlow<AgentState> = _agentState.asStateFlow()

    private val _currentEmotion = MutableStateFlow(AvatarEmotion.HAPPY)
    val currentEmotion: StateFlow<AvatarEmotion> = _currentEmotion.asStateFlow()

    private val _activeTab = MutableStateFlow(ActiveTab.CALL)
    val activeTab: StateFlow<ActiveTab> = _activeTab.asStateFlow()

    private val _settings = MutableStateFlow(memoryStore.loadSettings())
    val settings: StateFlow<AgentSettings> = _settings.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionStatus())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isCallActive = MutableStateFlow(false)
    val isCallActive: StateFlow<Boolean> = _isCallActive.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(true)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _callSeconds = MutableStateFlow(0L)
    val callSeconds: StateFlow<Long> = _callSeconds.asStateFlow()

    private val _latestVeeraCaption = MutableStateFlow("வணக்கம்! பச்சை Call தட்டி வீராவுடன் பேசுங்கள். போனிலேயே Local Gemma 3 1B-ஐ Control tab-இல் install செய்யலாம்!")
    val latestVeeraCaption: StateFlow<String> = _latestVeeraCaption.asStateFlow()

    private val _latestResults = MutableStateFlow<List<SearchResultItem>>(emptyList())
    val latestResults: StateFlow<List<SearchResultItem>> = _latestResults.asStateFlow()

    private val _pendingSecurityAction = MutableStateFlow<PendingSecurityAction?>(null)
    val pendingSecurityAction: StateFlow<PendingSecurityAction?> = _pendingSecurityAction.asStateFlow()

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _networkProbes = MutableStateFlow<List<NetworkProbeResult>>(emptyList())
    val networkProbes: StateFlow<List<NetworkProbeResult>> = _networkProbes.asStateFlow()

    private val _isTestingNetwork = MutableStateFlow(false)
    val isTestingNetwork: StateFlow<Boolean> = _isTestingNetwork.asStateFlow()

    private val _geminiStatus = MutableStateFlow("")
    val geminiStatus: StateFlow<String> = _geminiStatus.asStateFlow()

    private val _ollamaStatus = MutableStateFlow("")
    val ollamaStatus: StateFlow<String> = _ollamaStatus.asStateFlow()

    private val _museTalkStatus = MutableStateFlow("")
    val museTalkStatus: StateFlow<String> = _museTalkStatus.asStateFlow()

    private var callTimerJob: Job? = null

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                sender = MessageSender.VEERA,
                text = "வணக்கம்! நான் வீரா (VEERA) v5.0. உங்கள் போனிலேயே Offline Local Gemma 3 1B (MediaPipe) install பண்ணவும், 10-frame emotional lip-sync avatar பார்க்கவும் **Control** tab-க்குச் செல்லுங்கள்!",
                badge = "வீரா ONLINE",
                emotion = AvatarEmotion.HAPPY
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    val voiceEngine: VoiceEngine = VoiceEngine(
        context = ctx,
        scope = viewModelScope,
        hybridBrain = hybridBrain,
        onRecognizedText = { recognized -> submitCommand(recognized) },
        onSpeechFinished = {
            if (_agentState.value == AgentState.SPEAKING) _agentState.value = AgentState.IDLE
            if ((_isCallActive.value || _settings.value.autoListen) &&
                !_isMicMuted.value &&
                _permissions.value.microphone &&
                _pendingSecurityAction.value == null
            ) {
                viewModelScope.launch {
                    delay(380L)
                    if ((_isCallActive.value || _settings.value.autoListen) &&
                        !_isMicMuted.value &&
                        _agentState.value == AgentState.IDLE &&
                        _pendingSecurityAction.value == null
                    ) {
                        voiceEngine.startListening()
                    }
                }
            }
        },
        onVoiceError = { errorMsg ->
            _agentState.value = AgentState.ERROR
            _currentEmotion.value = AvatarEmotion.SERIOUS
            _latestVeeraCaption.value = errorMsg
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
    val availableLocalVoices: StateFlow<List<String>> = voiceEngine.availableLocalVoices

    // Expose Local On-Device Gemma 3 1B Engine Flows
    val localGemmaStatus: StateFlow<String> = localGemmaEngine.status
    val localGemmaProgress: StateFlow<Float> = localGemmaEngine.downloadProgress
    val isDownloadingGemma: StateFlow<Boolean> = localGemmaEngine.isDownloading
    val isLocalGemmaLoaded: StateFlow<Boolean> = localGemmaEngine.isLoaded
    val localGemmaSizeMb: StateFlow<Long> = localGemmaEngine.installedModelSizeMb

    init {
        pushVoiceConfig(_settings.value)
        refreshPermissions()
        refreshConnectivity()
        refreshApps()
        localGemmaEngine.inspectInstalledModel(_settings.value.localGemmaPath)
        observeVoiceState()
    }

    private fun pushVoiceConfig(s: AgentSettings) {
        voiceEngine.updateVoiceTuning(
            rate = s.speechRate,
            pitch = s.speechPitch,
            language = s.voiceLanguage,
            localVoiceName = s.selectedLocalVoiceName,
            apiKey = s.geminiApiKey,
            geminiTtsEnabled = s.useGeminiTts,
            gVoice = s.geminiVoice
        )
    }

    private fun observeVoiceState() {
        viewModelScope.launch {
            voiceEngine.isListening.collect { listening ->
                if (listening && _pendingSecurityAction.value == null) {
                    _agentState.value = AgentState.LISTENING
                } else if (_agentState.value == AgentState.LISTENING) {
                    _agentState.value = AgentState.IDLE
                }
            }
        }
        viewModelScope.launch {
            voiceEngine.isSpeaking.collect { speaking ->
                if (speaking) _agentState.value = AgentState.SPEAKING
            }
        }
        viewModelScope.launch { AuraAccessibilityService.isConnected.collect { refreshPermissions() } }
        viewModelScope.launch { AuraNotificationListener.isConnected.collect { refreshPermissions() } }
    }

    fun selectTab(tab: ActiveTab) {
        _activeTab.value = tab
        if (tab == ActiveTab.APPS) refreshApps()
        if (tab == ActiveTab.SETTINGS) {
            refreshPermissions()
            refreshConnectivity()
            localGemmaEngine.inspectInstalledModel(_settings.value.localGemmaPath)
        }
    }

    // ---- On-Device Local Gemma 3 1B Actions ----
    fun downloadLocalGemma() {
        viewModelScope.launch {
            localGemmaEngine.downloadGemma3Model { savedPath ->
                if (savedPath != null) {
                    updateSettings { it.copy(localGemmaPath = savedPath) }
                    viewModelScope.launch { localGemmaEngine.loadModel(savedPath) }
                }
            }
        }
    }

    fun cancelLocalGemmaDownload() {
        localGemmaEngine.cancelDownload()
    }

    fun importLocalGemmaUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = localGemmaEngine.importModelFromUri(uri)
            if (savedPath != null) {
                updateSettings { it.copy(localGemmaPath = savedPath) }
                localGemmaEngine.loadModel(savedPath)
            }
        }
    }

    fun loadLocalGemma() {
        viewModelScope.launch {
            val file = localGemmaEngine.inspectInstalledModel(_settings.value.localGemmaPath) ?: return@launch
            localGemmaEngine.loadModel(file.absolutePath)
        }
    }

    fun unloadLocalGemma() {
        localGemmaEngine.unloadModel()
        localGemmaEngine.inspectInstalledModel(_settings.value.localGemmaPath)
    }

    fun deleteLocalGemma() {
        localGemmaEngine.deleteInstalledModel(_settings.value.localGemmaPath)
        updateSettings { it.copy(localGemmaPath = null) }
    }

    // ---- Avatar Emotion Live Preview ----
    fun previewEmotion(emotion: AvatarEmotion) {
        _currentEmotion.value = emotion
        _activeTab.value = ActiveTab.CALL
        val sampleLine = when (emotion) {
            AvatarEmotion.HAPPY -> "வணக்கம்! உங்களோடு பேசுவதில் எனக்கு மிகவும் மகிழ்ச்சி!"
            AvatarEmotion.LAUGHING -> "ஹாஹா! அது உண்மையிலேயே ரொம்ப தமாஷான விஷயம்!"
            AvatarEmotion.THINKING -> "ம்ம்... இதைக் கொஞ்சம் ஆழமாகச் சிந்தித்துப் பார்க்கிறேன்."
            AvatarEmotion.SURPRISED -> "வாவ்! இது நிஜமாகவே ஆச்சரியமான தகவல்!"
            AvatarEmotion.SERIOUS -> "கவனமாகக் கேளுங்கள், பாதுகாப்பு மிகவும் முக்கியம்."
            AvatarEmotion.NEUTRAL -> "நான் தயாராக இருக்கிறேன். என்ன உதவி வேண்டும்?"
        }
        _latestVeeraCaption.value = sampleLine
        if (_settings.value.speakResponses) voiceEngine.speak(sampleLine)
    }

    fun testMuseTalkServer() {
        _museTalkStatus.value = "Testing server..."
        viewModelScope.launch {
            _museTalkStatus.value = NeuralVideoAvatarClient.testServer(
                _settings.value.museTalkServerUrl,
                _settings.value.museTalkApiKey
            )
        }
    }

    fun updateInputText(text: String) { _inputText.value = text }

    fun refreshConnectivity() {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        _isOnline.value = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    fun runInternetTest() {
        if (_isTestingNetwork.value) return
        _isTestingNetwork.value = true
        refreshConnectivity()
        viewModelScope.launch {
            val probes = searchService.runConnectivityDiagnostics()
            _networkProbes.value = probes
            _isOnline.value = probes.any { it.ok }
            _isTestingNetwork.value = false
        }
    }

    fun testGeminiConnection() {
        _geminiStatus.value = "Testing ${_settings.value.cloudModel.id}..."
        viewModelScope.launch {
            _geminiStatus.value = hybridBrain.testCloudModel(_settings.value.geminiApiKey, _settings.value.cloudModel)
        }
    }

    fun testOllamaConnection() {
        _ollamaStatus.value = "Testing Ollama..."
        viewModelScope.launch {
            _ollamaStatus.value = hybridBrain.testOllama(_settings.value.ollamaUrl)
        }
    }

    fun saveReferencePhoto(uri: Uri) {
        viewModelScope.launch {
            val path = memoryStore.saveReferencePhotoFromUri(uri)
            if (path != null) {
                updateSettings { it.copy(referencePhotoPath = path, avatarStyle = AvatarStyle.PHOTOREALISTIC) }
                _latestVeeraCaption.value = "Reference Photo சேமிக்கப்பட்டது!"
            }
        }
    }

    fun resetReferencePhoto() { updateSettings { it.copy(referencePhotoPath = null) } }

    fun toggleAvatarStyle() {
        val next = if (_settings.value.avatarStyle == AvatarStyle.PHOTOREALISTIC) AvatarStyle.HOLOGRAM else AvatarStyle.PHOTOREALISTIC
        updateSettings { it.copy(avatarStyle = next) }
    }

    fun refreshPermissions() {
        val mic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cam = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val contacts = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val call = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        _permissions.value = PermissionStatus(
            microphone = mic,
            camera = cam,
            accessibility = AuraAccessibilityService.isConnected.value || isAccessibilityEnabledInSettings(),
            notifications = AuraNotificationListener.isConnected.value || isNotificationListenerEnabledInSettings(),
            contacts = contacts,
            phoneCall = call
        )
    }

    private fun isAccessibilityEnabledInSettings(): Boolean = runCatching {
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains(ctx.packageName, true)
    }.getOrDefault(false)

    private fun isNotificationListenerEnabledInSettings(): Boolean = runCatching {
        Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty().contains(ctx.packageName, true)
    }.getOrDefault(false)

    fun startCall() {
        refreshPermissions()
        refreshConnectivity()
        if (!_permissions.value.microphone) {
            _latestVeeraCaption.value = "வீராவுடன் பேச Microphone permission தேவை."
            return
        }
        _isCallActive.value = true
        _isMicMuted.value = false
        _currentEmotion.value = AvatarEmotion.HAPPY
        _callSeconds.value = 0L
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (isActive && _isCallActive.value) {
                delay(1000L)
                _callSeconds.value += 1L
            }
        }
        voiceEngine.setCallLoopMode(active = true, muted = false)
        _latestVeeraCaption.value = "நான் கேட்கிறேன்... பேசுங்கள்!"
        voiceEngine.startListening(force = true)
    }

    fun endCall() {
        _isCallActive.value = false
        _isMicMuted.value = false
        callTimerJob?.cancel()
        callTimerJob = null
        _callSeconds.value = 0L
        voiceEngine.setCallLoopMode(active = false, muted = false)
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        _agentState.value = AgentState.IDLE
        _currentEmotion.value = AvatarEmotion.NEUTRAL
        _latestVeeraCaption.value = "அழைப்பு முடிந்தது."
    }

    fun toggleMicMute() {
        if (!_isCallActive.value) { startCall(); return }
        val muted = !_isMicMuted.value
        _isMicMuted.value = muted
        voiceEngine.setCallLoopMode(active = _isCallActive.value, muted = muted)
        if (!muted) {
            _latestVeeraCaption.value = "Mic ஆன் — கேட்கிறேன்."
            voiceEngine.startListening(force = true)
        } else {
            _latestVeeraCaption.value = "Mic mute செய்யப்பட்டது."
            if (_agentState.value == AgentState.LISTENING) _agentState.value = AgentState.IDLE
        }
    }

    fun triggerSingleVoiceTurn() {
        refreshPermissions()
        if (!_permissions.value.microphone) return
        voiceEngine.startListening(force = true)
    }

    fun toggleCamera() { _isCameraEnabled.value = !_isCameraEnabled.value }

    fun toggleSpeaker() {
        val nextSpeak = !_settings.value.speakResponses
        updateSettings { it.copy(speakResponses = nextSpeak) }
        if (!nextSpeak) {
            voiceEngine.stopSpeaking()
            if (_agentState.value == AgentState.SPEAKING) _agentState.value = AgentState.IDLE
        }
    }

    fun cycleLanguage() {
        val next = when (_settings.value.voiceLanguage) {
            VoiceLanguage.TAMIL_IN -> VoiceLanguage.AUTO
            VoiceLanguage.AUTO -> VoiceLanguage.ENGLISH_IN
            VoiceLanguage.ENGLISH_IN -> VoiceLanguage.TAMIL_IN
        }
        updateSettings { it.copy(voiceLanguage = next) }
        _latestVeeraCaption.value = "மொழி: ${next.label}"
        if (_isCallActive.value && !_isMicMuted.value && _agentState.value == AgentState.LISTENING) {
            voiceEngine.stopListening()
            viewModelScope.launch { delay(250L); voiceEngine.startListening(force = true) }
        }
    }

    fun approveSecurityAction() {
        val pending = _pendingSecurityAction.value ?: return
        _pendingSecurityAction.value = null
        _agentState.value = AgentState.EXECUTING
        _currentEmotion.value = AvatarEmotion.HAPPY
        viewModelScope.launch {
            val resultText = try { pending.execute() } catch (e: Exception) { "நடவடிக்கையை நிறைவேற்ற முடியவில்லை: ${e.message ?: "unknown"}." }
            _latestVeeraCaption.value = resultText
            appendMessage(ChatMessage(sender = MessageSender.VEERA, text = resultText, badge = "APPROVED", emotion = AvatarEmotion.HAPPY))
            if (_settings.value.speakResponses) voiceEngine.speak(resultText)
            else _agentState.value = AgentState.IDLE
        }
    }

    fun denySecurityAction() {
        val pending = _pendingSecurityAction.value ?: return
        _pendingSecurityAction.value = null
        _currentEmotion.value = AvatarEmotion.SERIOUS
        val msg = "சரி, \"${pending.commandText}\" ரத்து செய்யப்பட்டது."
        _latestVeeraCaption.value = msg
        appendMessage(ChatMessage(sender = MessageSender.SYSTEM, text = msg, badge = "CANCELLED"))
        _agentState.value = AgentState.IDLE
        if (_settings.value.speakResponses) voiceEngine.speak(msg)
    }

    fun refreshApps() { viewModelScope.launch { _installedApps.value = phoneController.getInstalledApps() } }

    fun launchApp(app: InstalledAppInfo) { submitCommand("open ${app.label}") }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
        if (_agentState.value == AgentState.SPEAKING) _agentState.value = AgentState.IDLE
        if (_isCallActive.value && !_isMicMuted.value) {
            viewModelScope.launch { delay(250L); voiceEngine.startListening(force = true) }
        }
    }

    fun submitCommand(commandText: String) {
        val trimmed = commandText.trim()
        if (trimmed.isEmpty()) return
        _inputText.value = ""
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()

        val historySnapshot = _messages.value
        appendMessage(ChatMessage(sender = MessageSender.USER, text = trimmed))

        refreshConnectivity()
        _agentState.value = AgentState.THINKING
        _currentEmotion.value = AvatarEmotion.THINKING
        _latestVeeraCaption.value = "சிந்திக்கிறேன் (${_settings.value.brainPriority.label})..."

        viewModelScope.launch {
            val reply = try {
                agentEngine.handleCommand(trimmed, historySnapshot, _settings.value, _isOnline.value)
            } catch (e: Exception) {
                _agentState.value = AgentState.ERROR
                _currentEmotion.value = AvatarEmotion.SERIOUS
                val errTxt = "சிக்கல் ஏற்பட்டது: ${e.message ?: "unexpected error"}."
                _latestVeeraCaption.value = errTxt
                appendMessage(ChatMessage(sender = MessageSender.VEERA, text = errTxt, badge = "ERROR"))
                delay(1400L)
                _agentState.value = AgentState.IDLE
                return@launch
            }

            _currentEmotion.value = reply.emotion
            if (reply.pendingSecurityAction != null) {
                _pendingSecurityAction.value = reply.pendingSecurityAction
                _agentState.value = AgentState.AWAITING_APPROVAL
                _currentEmotion.value = AvatarEmotion.SERIOUS
            } else if (reply.isPhoneAction) {
                _agentState.value = AgentState.EXECUTING
            }

            _latestVeeraCaption.value = reply.text
            _latestResults.value = reply.searchResults

            appendMessage(
                ChatMessage(
                    sender = MessageSender.VEERA,
                    text = reply.text,
                    badge = reply.badge,
                    reasoningTrace = reply.reasoningTrace,
                    emotion = reply.emotion,
                    searchResults = reply.searchResults,
                    actionHint = reply.actionHint
                )
            )

            if (_settings.value.speakResponses) {
                voiceEngine.speak(reply.text)
            } else {
                delay(if (reply.isPhoneAction) 900L else 400L)
                if (_pendingSecurityAction.value == null) _agentState.value = AgentState.IDLE
                if (_isCallActive.value && !_isMicMuted.value && _pendingSecurityAction.value == null) {
                    voiceEngine.startListening(force = true)
                }
            }
        }
    }

    fun dismissSearchOverlay() { _latestResults.value = emptyList() }

    fun updateSettings(transform: (AgentSettings) -> AgentSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        memoryStore.saveSettings(updated)
        pushVoiceConfig(updated)
    }

    fun clearChat() {
        _latestResults.value = emptyList()
        _messages.value = listOf(ChatMessage(sender = MessageSender.VEERA, text = "புதிய உரையாடல் தொடங்கியது!", badge = "தயார்", emotion = AvatarEmotion.HAPPY))
    }

    fun handleActionHint(hint: String) {
        when (hint) {
            "open_accessibility_settings" -> phoneController.openSettingsScreen(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "open_notification_settings" -> phoneController.openSettingsScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    }

    fun openExternalUrl(url: String) { phoneController.openUrl(url) }

    fun openSystemIntent(action: String) { runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

    fun onAppPaused() { if (_isCallActive.value) voiceEngine.stopListening() }

    private fun appendMessage(msg: ChatMessage) { _messages.value = (_messages.value + msg).takeLast(60) }

    override fun onCleared() {
        super.onCleared()
        callTimerJob?.cancel()
        voiceEngine.release()
        localGemmaEngine.unloadModel()
    }
}

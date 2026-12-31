package com.aura.agent.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.agent.model.ActiveTab
import com.aura.agent.model.AgentState
import com.aura.agent.model.AvatarStyle
import com.aura.agent.model.ChatMessage
import com.aura.agent.model.MessageSender
import com.aura.agent.model.SearchResultItem
import com.aura.agent.ui.components.AppsTab
import com.aura.agent.ui.components.HologramAvatar
import com.aura.agent.ui.components.PhotoRealisticAvatar
import com.aura.agent.ui.components.SelfCameraPip
import com.aura.agent.ui.components.SettingsTab
import com.aura.agent.ui.theme.AuraColors
import java.util.Locale

private val QuickChips = listOf(
    "வணக்கம்",
    "இன்றைய செய்தி",
    "Chennai weather",
    "வீடியோ ஐடியா கொடு",
    "Open WhatsApp",
    "Flashlight on",
    "Battery level"
)

@Composable
fun AuraScreen(
    viewModel: AuraViewModel,
    onRequestPermissions: () -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val state by viewModel.agentState.collectAsState()
    val audioLevel by viewModel.audioLevel.collectAsState()
    val partialTranscript by viewModel.partialTranscript.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val inputText by viewModel.inputText.collectAsState()
    val apps by viewModel.installedApps.collectAsState()
    val permissions by viewModel.permissions.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val isCallActive by viewModel.isCallActive.collectAsState()
    val isMicMuted by viewModel.isMicMuted.collectAsState()
    val isCameraEnabled by viewModel.isCameraEnabled.collectAsState()
    val callSeconds by viewModel.callSeconds.collectAsState()
    val veeraCaption by viewModel.latestVeeraCaption.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val networkProbes by viewModel.networkProbes.collectAsState()
    val isTestingNetwork by viewModel.isTestingNetwork.collectAsState()
    val pendingSecurity by viewModel.pendingSecurityAction.collectAsState()
    val geminiStatus by viewModel.geminiStatus.collectAsState()
    val ollamaStatus by viewModel.ollamaStatus.collectAsState()
    val availableLocalVoices by viewModel.availableLocalVoices.collectAsState()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.saveReferencePhoto(uri)
    }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF07152E), Color(0xFF040916), Color(0xFF02040B))
    )

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF060E1F),
                tonalElevation = 0.dp,
                modifier = Modifier.navigationBarsPadding()
            ) {
                NavigationBarItem(
                    selected = activeTab == ActiveTab.CALL,
                    onClick = { viewModel.selectTab(ActiveTab.CALL) },
                    icon = { Icon(Icons.Rounded.Videocam, contentDescription = "Call") },
                    label = { Text("Call") },
                    colors = navItemColors()
                )
                NavigationBarItem(
                    selected = activeTab == ActiveTab.CHAT,
                    onClick = { viewModel.selectTab(ActiveTab.CHAT) },
                    icon = { Icon(Icons.Rounded.ChatBubble, contentDescription = "Chat") },
                    label = { Text("Chat") },
                    colors = navItemColors()
                )
                NavigationBarItem(
                    selected = activeTab == ActiveTab.APPS,
                    onClick = { viewModel.selectTab(ActiveTab.APPS) },
                    icon = { Icon(Icons.Rounded.Apps, contentDescription = "Apps") },
                    label = { Text("Apps") },
                    colors = navItemColors()
                )
                NavigationBarItem(
                    selected = activeTab == ActiveTab.SETTINGS,
                    onClick = { viewModel.selectTab(ActiveTab.SETTINGS) },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Control") },
                    label = { Text("Control") },
                    colors = navItemColors()
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(paddingValues)
        ) {
            when (activeTab) {
                ActiveTab.CALL -> DedicatedVideoCallScreen(
                    state = state,
                    avatarStyle = settings.avatarStyle,
                    referencePhotoPath = settings.referencePhotoPath,
                    audioLevel = audioLevel,
                    partialTranscript = partialTranscript,
                    isListening = isListening,
                    isCallActive = isCallActive,
                    isMicMuted = isMicMuted,
                    isCameraEnabled = isCameraEnabled,
                    isSpeakerOn = settings.speakResponses,
                    hasCameraPermission = permissions.camera,
                    hasMicPermission = permissions.microphone,
                    languageLabel = settings.voiceLanguage.shortLabel,
                    modelLabel = settings.cloudModel.label,
                    callSeconds = callSeconds,
                    veeraCaption = veeraCaption,
                    isOnline = isOnline,
                    onStartOrEndCall = {
                        if (isCallActive) viewModel.endCall()
                        else if (!permissions.microphone) onRequestPermissions()
                        else viewModel.startCall()
                    },
                    onToggleMic = {
                        if (!permissions.microphone) onRequestPermissions()
                        else viewModel.toggleMicMute()
                    },
                    onToggleCamera = {
                        if (!permissions.camera) onRequestPermissions()
                        else viewModel.toggleCamera()
                    },
                    onToggleSpeaker = { viewModel.toggleSpeaker() },
                    onJumpToChat = { viewModel.selectTab(ActiveTab.CHAT) },
                    onCycleLanguage = { viewModel.cycleLanguage() },
                    onToggleAvatarStyle = { viewModel.toggleAvatarStyle() },
                    onTapAvatar = {
                        when {
                            state == AgentState.SPEAKING -> viewModel.stopSpeaking()
                            !isCallActive && permissions.microphone -> viewModel.startCall()
                            !permissions.microphone -> onRequestPermissions()
                            else -> viewModel.toggleMicMute()
                        }
                    },
                    onRequestPermissions = onRequestPermissions
                )

                ActiveTab.CHAT -> DedicatedChatScreen(
                    state = state,
                    activeModelLabel = if (settings.geminiApiKey.isNotBlank()) settings.cloudModel.label else "Ollama: ${settings.ollamaModel}",
                    messages = messages,
                    inputText = inputText,
                    isListening = isListening,
                    hasMicPermission = permissions.microphone,
                    onInputChange = { viewModel.updateInputText(it) },
                    onSend = { viewModel.submitCommand(it) },
                    onMicClick = {
                        if (!permissions.microphone) onRequestPermissions()
                        else viewModel.triggerSingleVoiceTurn()
                    },
                    onClear = { viewModel.clearChat() },
                    onActionHint = { viewModel.handleActionHint(it) },
                    onOpenUrl = { viewModel.openExternalUrl(it) }
                )

                ActiveTab.APPS -> Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    AppsTab(
                        apps = apps,
                        onRefresh = { viewModel.refreshApps() },
                        onLaunch = { viewModel.launchApp(it) }
                    )
                }

                ActiveTab.SETTINGS -> Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    SettingsTab(
                        permissions = permissions,
                        settings = settings,
                        isOnline = isOnline,
                        networkProbes = networkProbes,
                        isTestingNetwork = isTestingNetwork,
                        geminiStatus = geminiStatus,
                        ollamaStatus = ollamaStatus,
                        availableLocalVoices = availableLocalVoices,
                        onRunInternetTest = { viewModel.runInternetTest() },
                        onTestGemini = { viewModel.testGeminiConnection() },
                        onTestOllama = { viewModel.testOllamaConnection() },
                        onPickReferencePhoto = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onResetReferencePhoto = { viewModel.resetReferencePhoto() },
                        onRequestRuntimePermissions = onRequestPermissions,
                        onOpenSystemSettings = { action -> viewModel.openSystemIntent(action) },
                        onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                    )
                }
            }
        }
    }

    // Security Human-in-the-Loop Confirmation Dialog
    pendingSecurity?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.denySecurityAction() },
            containerColor = Color(0xFF0A1426),
            titleContentColor = AuraColors.ActionAmber,
            textContentColor = AuraColors.TextPrimary,
            icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = AuraColors.ActionAmber, modifier = Modifier.size(32.dp)) },
            title = {
                Column {
                    Text(action.category, style = MaterialTheme.typography.labelSmall, color = AuraColors.ActionAmber)
                    Spacer(Modifier.height(4.dp))
                    Text(action.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                }
            },
            text = { Text(action.detail, fontSize = 14.sp, lineHeight = 20.sp, color = AuraColors.TextSecondary) },
            confirmButton = {
                Button(
                    onClick = { viewModel.approveSecurityAction() },
                    colors = ButtonDefaults.buttonColors(containerColor = AuraColors.CallGreen),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("அனுமதி & செய்", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { viewModel.denySecurityAction() },
                    border = BorderStroke(1.dp, AuraColors.EndCallRed.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("ரத்து செய்", color = AuraColors.EndCallRed) }
            }
        )
    }
}

@Composable
private fun navItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = AuraColors.DeepSpace,
    selectedTextColor = AuraColors.HologramCyan,
    indicatorColor = AuraColors.HologramCyan,
    unselectedIconColor = AuraColors.TextSecondary,
    unselectedTextColor = AuraColors.TextSecondary
)

@Composable
private fun DedicatedVideoCallScreen(
    state: AgentState,
    avatarStyle: AvatarStyle,
    referencePhotoPath: String?,
    audioLevel: Float,
    partialTranscript: String,
    isListening: Boolean,
    isCallActive: Boolean,
    isMicMuted: Boolean,
    isCameraEnabled: Boolean,
    isSpeakerOn: Boolean,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    languageLabel: String,
    modelLabel: String,
    callSeconds: Long,
    veeraCaption: String,
    isOnline: Boolean,
    onStartOrEndCall: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onJumpToChat: () -> Unit,
    onCycleLanguage: () -> Unit,
    onToggleAvatarStyle: () -> Unit,
    onTapAvatar: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val stateColor = when (state) {
        AgentState.IDLE -> AuraColors.HologramCyan
        AgentState.LISTENING -> AuraColors.NeonEmerald
        AgentState.THINKING -> AuraColors.ThinkViolet
        AgentState.SEARCHING -> AuraColors.ElectricBlue
        AgentState.SPEAKING -> AuraColors.HologramBright
        AgentState.EXECUTING, AgentState.AWAITING_APPROVAL -> AuraColors.ActionAmber
        AgentState.ERROR -> AuraColors.AlertCoral
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // FULL-SCREEN BIG ANIMATED TALKING AVATAR (5-frame lip-sync & blinking!)
        if (avatarStyle == AvatarStyle.PHOTOREALISTIC) {
            PhotoRealisticAvatar(
                state = state,
                audioLevel = audioLevel,
                referencePhotoPath = referencePhotoPath,
                modifier = Modifier.fillMaxSize().clickable { onTapAvatar() }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(stateColor.copy(alpha = 0.22f), Color(0xFF050D1E), Color(0xFF02040A))))
                    .clickable { onTapAvatar() },
                contentAlignment = Alignment.Center
            ) {
                HologramAvatar(state = state, audioLevel = audioLevel, size = 310.dp)
            }
        }

        // Top Floating Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("வீரா", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(modelLabel.take(14), style = MaterialTheme.typography.labelSmall, color = AuraColors.HologramCyan)
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(stateColor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isCallActive) "${state.label} • ${formatCallDuration(callSeconds)}" else state.label,
                        color = stateColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = Color(0xB8081224),
                border = BorderStroke(1.dp, AuraColors.GlassBorder),
                modifier = Modifier.clickable { onToggleAvatarStyle() }
            ) {
                Icon(
                    imageVector = if (avatarStyle == AvatarStyle.PHOTOREALISTIC) Icons.Rounded.Face else Icons.Rounded.AutoAwesome,
                    contentDescription = "Switch avatar",
                    tint = AuraColors.HologramBright,
                    modifier = Modifier.padding(8.dp).size(16.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xB8081224),
                border = BorderStroke(1.dp, AuraColors.GlassBorder),
                modifier = Modifier.clickable { onCycleLanguage() }
            ) {
                Text(languageLabel, color = AuraColors.HologramBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                shape = CircleShape,
                color = Color(0xB8081224),
                border = BorderStroke(1.dp, if (isOnline) AuraColors.NeonEmerald.copy(alpha = 0.5f) else AuraColors.EndCallRed.copy(alpha = 0.65f))
            ) {
                Icon(
                    imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = if (isOnline) AuraColors.NeonEmerald else AuraColors.EndCallRed,
                    modifier = Modifier.padding(7.dp).size(16.dp)
                )
            }
        }

        // Small Draggable Self-View Camera PiP (WhatsApp Video Call style!)
        SelfCameraPip(
            hasCameraPermission = hasCameraPermission,
            isCameraEnabled = isCameraEnabled,
            isMicMuted = isMicMuted,
            isUserSpeaking = isListening && audioLevel > 0.25f,
            onRequestCameraPermission = onRequestPermissions,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 66.dp, end = 14.dp)
        )

        // Minimal Live Captions right above the Call Dock (clean, no chat clutter!)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 94.dp, start = 18.dp, end = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = partialTranscript.isNotBlank() || (isListening && !isMicMuted), enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = AuraColors.NeonEmerald.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, AuraColors.NeonEmerald.copy(alpha = 0.6f)),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = if (partialTranscript.isNotBlank()) "நீங்கள்: $partialTranscript" else "நீங்கள்: கேட்கிறேன்...",
                        color = AuraColors.NeonEmerald,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xC6050D1D),
                border = BorderStroke(1.dp, stateColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = veeraCaption,
                    color = AuraColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // Bottom WhatsApp Call Control Dock
        Surface(
            shape = RoundedCornerShape(34.dp),
            color = Color(0xDC081122),
            border = BorderStroke(1.dp, AuraColors.GlassBorder),
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DockCircleButton(
                    icon = if (isMicMuted || (!hasMicPermission && isCallActive)) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = "Mute",
                    bgColor = if (isMicMuted) Color.White else Color(0xFF1A2A46),
                    iconTint = if (isMicMuted) AuraColors.DeepSpace else Color.White,
                    onClick = onToggleMic
                )
                DockCircleButton(
                    icon = if (isCameraEnabled && hasCameraPermission) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    contentDescription = "Camera",
                    bgColor = if (!isCameraEnabled) Color.White else Color(0xFF1A2A46),
                    iconTint = if (!isCameraEnabled) AuraColors.DeepSpace else Color.White,
                    onClick = onToggleCamera
                )
                Surface(
                    shape = CircleShape,
                    color = if (isCallActive) AuraColors.EndCallRed else AuraColors.CallGreen,
                    modifier = Modifier.size(58.dp).clickable { onStartOrEndCall() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isCallActive) Icons.Rounded.CallEnd else Icons.Rounded.Call,
                            contentDescription = "Call",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                DockCircleButton(
                    icon = if (isSpeakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = "Speaker",
                    bgColor = if (isSpeakerOn) Color(0xFF1A2A46) else Color.White,
                    iconTint = if (isSpeakerOn) Color.White else AuraColors.DeepSpace,
                    onClick = onToggleSpeaker
                )
                DockCircleButton(
                    icon = Icons.Rounded.ChatBubble,
                    contentDescription = "Open Chat tab",
                    bgColor = Color(0xFF1A2A46),
                    iconTint = AuraColors.HologramBright,
                    onClick = onJumpToChat
                )
            }
        }
    }
}

@Composable
private fun DedicatedChatScreen(
    state: AgentState,
    activeModelLabel: String,
    messages: List<ChatMessage>,
    inputText: String,
    isListening: Boolean,
    hasMicPermission: Boolean,
    onInputChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onMicClick: () -> Unit,
    onClear: () -> Unit,
    onActionHint: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        // Dedicated Chat Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF061021))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("வீரா Chat", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                Text("$activeModelLabel • ${state.label}", color = AuraColors.HologramCyan, fontSize = 11.sp)
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear chat", tint = AuraColors.TextSecondary)
            }
        }

        // Quick Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChips.forEach { chip ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = AuraColors.CardElevated,
                    border = BorderStroke(1.dp, AuraColors.CardBorder),
                    modifier = Modifier.clickable { onSend(chip) }
                ) {
                    Text(chip, color = AuraColors.HologramBright, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }

        // Conversation Feed
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(message = msg, onActionHint = onActionHint, onOpenUrl = onOpenUrl)
            }
        }

        // Dedicated Bottom Input Bar
        Surface(
            color = Color(0xFF061021),
            border = BorderStroke(1.dp, AuraColors.CardBorder.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = { Text("வீராவிடம் கேளுங்கள்...", color = AuraColors.TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (inputText.isNotBlank()) onSend(inputText) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AuraColors.CardSurface,
                        unfocusedContainerColor = AuraColors.CardSurface,
                        focusedBorderColor = AuraColors.HologramCyan,
                        unfocusedBorderColor = AuraColors.CardBorder,
                        focusedTextColor = AuraColors.TextPrimary,
                        unfocusedTextColor = AuraColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (inputText.isNotBlank()) {
                    IconButton(
                        onClick = { onSend(inputText) },
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(AuraColors.HologramCyan)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = AuraColors.DeepSpace)
                    }
                } else {
                    IconButton(
                        onClick = onMicClick,
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(
                            if (isListening) AuraColors.NeonEmerald else if (hasMicPermission) AuraColors.HologramCyan else AuraColors.ActionAmber
                        )
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Voice input", tint = AuraColors.DeepSpace)
                    }
                }
            }
        }
    }
}

@Composable
private fun DockCircleButton(
    icon: ImageVector,
    contentDescription: String,
    bgColor: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
    Surface(shape = CircleShape, color = bgColor, modifier = Modifier.size(46.dp).clickable { onClick() }) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    onActionHint: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val isUser = message.sender == MessageSender.USER
    val align = if (isUser) Alignment.End else Alignment.Start
    val bubbleColor = when (message.sender) {
        MessageSender.USER -> AuraColors.ElectricBlue.copy(alpha = 0.28f)
        MessageSender.SYSTEM -> AuraColors.ActionAmber.copy(alpha = 0.14f)
        MessageSender.VEERA -> AuraColors.CardElevated
    }
    val borderColor = when (message.sender) {
        MessageSender.USER -> AuraColors.ElectricBlue.copy(alpha = 0.65f)
        MessageSender.SYSTEM -> AuraColors.ActionAmber.copy(alpha = 0.55f)
        MessageSender.VEERA -> AuraColors.CardBorder
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = bubbleColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(modifier = Modifier.padding(13.dp)) {
                if (!message.badge.isNullOrBlank()) {
                    Text(
                        message.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.sender == MessageSender.SYSTEM) AuraColors.ActionAmber else AuraColors.HologramCyan
                    )
                }
                if (!message.reasoningTrace.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(message.reasoningTrace, color = AuraColors.TextMuted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(message.text, color = AuraColors.TextPrimary, fontSize = 14.sp, lineHeight = 20.sp)

                if (message.actionHint != null) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onActionHint(message.actionHint) },
                        colors = ButtonDefaults.buttonColors(containerColor = AuraColors.HologramCyan),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (message.actionHint == "open_accessibility_settings") "Enable Accessibility" else "Enable Notifications",
                            color = AuraColors.DeepSpace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }

                if (message.searchResults.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        message.searchResults.forEach { item -> SearchResultCard(item = item, onOpenUrl = onOpenUrl) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(item: SearchResultItem, onOpenUrl: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF071326),
        border = BorderStroke(1.dp, AuraColors.HologramCyan.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth().clickable { onOpenUrl(item.url) }
    ) {
        Row(modifier = Modifier.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, color = AuraColors.HologramBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.snippet.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(item.snippet, color = AuraColors.TextSecondary, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open link", tint = AuraColors.HologramCyan, modifier = Modifier.size(15.dp))
        }
    }
}

private fun formatCallDuration(seconds: Long): String = String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)

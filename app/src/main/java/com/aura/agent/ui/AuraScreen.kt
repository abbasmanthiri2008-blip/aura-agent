package com.aura.agent.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.agent.model.ActiveTab
import com.aura.agent.model.AgentState
import com.aura.agent.model.ChatMessage
import com.aura.agent.model.MessageSender
import com.aura.agent.model.SearchResultItem
import com.aura.agent.ui.components.AppsTab
import com.aura.agent.ui.components.HologramAvatar
import com.aura.agent.ui.components.SettingsTab
import com.aura.agent.ui.theme.AuraColors

private val QuickChips = listOf(
    "Open WhatsApp",
    "Read my screen",
    "Weather",
    "Flashlight on",
    "Battery level",
    "Read notifications",
    "Search latest tech news",
    "Take screenshot"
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

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF061126), AuraColors.DeepSpace, Color(0xFF02060E))
    )

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AuraTopBar(
                state = state,
                showClear = activeTab == ActiveTab.AGENT,
                onClear = { viewModel.clearChat() }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF071225),
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = activeTab == ActiveTab.AGENT,
                    onClick = { viewModel.selectTab(ActiveTab.AGENT) },
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = "Agent") },
                    label = { Text("AURA") },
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
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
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
                ActiveTab.AGENT -> AgentMainContent(
                    state = state,
                    audioLevel = audioLevel,
                    partialTranscript = partialTranscript,
                    isListening = isListening,
                    messages = messages,
                    inputText = inputText,
                    hasMicPermission = permissions.microphone,
                    onInputChange = { viewModel.updateInputText(it) },
                    onSend = { viewModel.submitCommand(it) },
                    onToggleMic = {
                        when {
                            state == AgentState.SPEAKING -> viewModel.stopSpeaking()
                            isListening -> viewModel.stopVoiceInput()
                            !permissions.microphone -> onRequestPermissions()
                            else -> viewModel.startVoiceInput()
                        }
                    },
                    onActionHint = { viewModel.handleActionHint(it) },
                    onOpenUrl = { viewModel.openExternalUrl(it) }
                )

                ActiveTab.APPS -> AppsTab(
                    apps = apps,
                    onRefresh = { viewModel.refreshApps() },
                    onLaunch = { viewModel.launchApp(it) }
                )

                ActiveTab.SETTINGS -> SettingsTab(
                    permissions = permissions,
                    settings = settings,
                    onRequestRuntimePermissions = onRequestPermissions,
                    onOpenSystemSettings = { action -> viewModel.openSystemIntent(action) },
                    onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                )
            }
        }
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
private fun AuraTopBar(
    state: AgentState,
    showClear: Boolean,
    onClear: () -> Unit
) {
    val dotColor = when (state) {
        AgentState.IDLE -> AuraColors.HologramCyan
        AgentState.LISTENING -> AuraColors.NeonEmerald
        AgentState.THINKING -> AuraColors.ThinkViolet
        AgentState.SPEAKING -> AuraColors.HologramBright
        AgentState.EXECUTING -> AuraColors.ActionAmber
        AgentState.ERROR -> AuraColors.AlertCoral
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF061126))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("AURA", style = MaterialTheme.typography.headlineSmall, color = AuraColors.HologramBright)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    state.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = dotColor
                )
            }
        }
        if (showClear) {
            IconButton(onClick = onClear) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear chat", tint = AuraColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun AgentMainContent(
    state: AgentState,
    audioLevel: Float,
    partialTranscript: String,
    isListening: Boolean,
    messages: List<ChatMessage>,
    inputText: String,
    hasMicPermission: Boolean,
    onInputChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onToggleMic: () -> Unit,
    onActionHint: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Hologram Avatar Stage
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HologramAvatar(
                state = state,
                audioLevel = audioLevel,
                size = 205.dp,
                modifier = Modifier.clickable { onToggleMic() }
            )
            if (partialTranscript.isNotBlank()) {
                Text(
                    "\"$partialTranscript\"",
                    color = AuraColors.NeonEmerald,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp)
                )
            } else {
                Text(
                    when {
                        state == AgentState.SPEAKING -> "Tap avatar to stop speaking"
                        isListening -> "Speak your command..."
                        !hasMicPermission -> "Tap mic to enable voice access"
                        else -> "Tap avatar or mic to speak"
                    },
                    color = AuraColors.TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }

        // Quick Action Suggestion Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChips.forEach { chip ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AuraColors.CardSurface,
                    border = BorderStroke(1.dp, AuraColors.CardBorder),
                    modifier = Modifier.clickable { onSend(chip) }
                ) {
                    Text(
                        chip,
                        color = AuraColors.HologramBright,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Conversation Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(
                    message = msg,
                    onActionHint = onActionHint,
                    onOpenUrl = onOpenUrl
                )
            }
        }

        // Bottom Voice + Text Input Bar
        Surface(
            color = Color(0xFF071225),
            border = BorderStroke(1.dp, AuraColors.CardBorder.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = { Text("Ask AURA or command phone...", color = AuraColors.TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (inputText.isNotBlank()) onSend(inputText)
                    }),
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
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AuraColors.HologramCyan)
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = "Send", tint = AuraColors.DeepSpace)
                    }
                } else {
                    val micBg = when {
                        state == AgentState.SPEAKING -> AuraColors.ActionAmber
                        isListening -> AuraColors.NeonEmerald
                        else -> AuraColors.HologramCyan
                    }
                    IconButton(
                        onClick = onToggleMic,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(micBg)
                    ) {
                        Icon(
                            imageVector = when {
                                state == AgentState.SPEAKING -> Icons.Rounded.Stop
                                isListening -> Icons.Rounded.MicOff
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = "Voice button",
                            tint = AuraColors.DeepSpace
                        )
                    }
                }
            }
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
        MessageSender.AURA -> AuraColors.CardSurface
    }
    val borderColor = when (message.sender) {
        MessageSender.USER -> AuraColors.ElectricBlue.copy(alpha = 0.65f)
        MessageSender.SYSTEM -> AuraColors.ActionAmber.copy(alpha = 0.55f)
        MessageSender.AURA -> AuraColors.CardBorder
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align
    ) {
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
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    message.text,
                    color = AuraColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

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
                        message.searchResults.forEach { item ->
                            SearchResultCard(item = item, onOpenUrl = onOpenUrl)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultItem,
    onOpenUrl: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF071326),
        border = BorderStroke(1.dp, AuraColors.HologramCyan.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenUrl(item.url) }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.title,
                    color = AuraColors.HologramBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.snippet.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.snippet,
                        color = AuraColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.OpenInNew,
                contentDescription = "Open link",
                tint = AuraColors.HologramCyan,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

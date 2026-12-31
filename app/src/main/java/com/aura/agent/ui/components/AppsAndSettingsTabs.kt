package com.aura.agent.ui.components

import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.agent.engine.VeeraMasterPrompt
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.AvatarStyle
import com.aura.agent.model.CloudAiModel
import com.aura.agent.model.GeminiVoice
import com.aura.agent.model.InstalledAppInfo
import com.aura.agent.model.NetworkProbeResult
import com.aura.agent.model.PermissionStatus
import com.aura.agent.model.VoiceLanguage
import com.aura.agent.ui.theme.AuraColors

@Composable
fun AppsTab(
    apps: List<InstalledAppInfo>,
    onRefresh: () -> Unit,
    onLaunch: (InstalledAppInfo) -> Unit
) {
    var filter by remember { mutableStateOf("") }
    val filtered = remember(apps, filter) {
        if (filter.isBlank()) apps
        else apps.filter {
            it.label.contains(filter, ignoreCase = true) ||
                it.packageName.contains(filter, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Phone Apps (${filtered.size})", style = MaterialTheme.typography.titleMedium, color = AuraColors.TextPrimary)
                Text("Banking/payment apps ask your approval first", fontSize = 12.sp, color = AuraColors.TextSecondary)
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh apps", tint = AuraColors.HologramCyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            placeholder = { Text("Search installed apps...", color = AuraColors.TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AuraColors.HologramCyan) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            items(filtered, key = { it.packageName }) { app ->
                val initial = app.label.firstOrNull()?.uppercaseChar()?.toString() ?: "V"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AuraColors.CardSurface,
                    border = BorderStroke(1.dp, AuraColors.CardBorder),
                    modifier = Modifier.fillMaxWidth().clickable { onLaunch(app) }
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(AuraColors.HologramCyan.copy(alpha = 0.28f), AuraColors.ElectricBlue.copy(alpha = 0.28f))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(initial, color = AuraColors.HologramBright, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, color = AuraColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.packageName, color = AuraColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.AutoMirrored.Rounded.Launch, contentDescription = "Launch", tint = AuraColors.HologramCyan.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTab(
    permissions: PermissionStatus,
    settings: AgentSettings,
    isOnline: Boolean,
    networkProbes: List<NetworkProbeResult>,
    isTestingNetwork: Boolean,
    geminiStatus: String,
    ollamaStatus: String,
    availableLocalVoices: List<String>,
    onRunInternetTest: () -> Unit,
    onTestGemini: () -> Unit,
    onTestOllama: () -> Unit,
    onPickReferencePhoto: () -> Unit,
    onResetReferencePhoto: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onUpdateSettings: ((AgentSettings) -> AgentSettings) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AuraColors.HologramCyan.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, AuraColors.HologramCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = AuraColors.HologramCyan)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("வீரா (VEERA) v3.0 • Master Prompt Edition", color = AuraColors.HologramBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Photo-Realistic Reference Avatar • Deep Tamil Male Voice • Hybrid Gemini + Offline Ollama • Security Approval Gate.",
                            color = AuraColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // AVATAR STUDIO CARD
        item { Text("PHOTO-REALISTIC AVATAR STUDIO", style = MaterialTheme.typography.labelSmall, color = AuraColors.HologramCyan) }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = AuraColors.CardSurface, border = BorderStroke(1.dp, AuraColors.CardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AvatarStyle.entries.forEach { style ->
                            val selected = settings.avatarStyle == style
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) AuraColors.HologramCyan else AuraColors.CardElevated,
                                border = BorderStroke(1.dp, if (selected) AuraColors.HologramCyan else AuraColors.CardBorder),
                                modifier = Modifier.weight(1f).clickable { onUpdateSettings { it.copy(avatarStyle = style) } }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                    Text(style.label, color = if (selected) AuraColors.DeepSpace else AuraColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onPickReferencePhoto,
                            colors = ButtonDefaults.buttonColors(containerColor = AuraColors.ElectricBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Upload Photo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (settings.referencePhotoPath != null) {
                            OutlinedButton(
                                onClick = onResetReferencePhoto,
                                border = BorderStroke(1.dp, AuraColors.CardBorder),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Default", color = AuraColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (settings.referencePhotoPath != null) "Custom reference photo active (stored privately on phone)."
                        else "Using built-in studio portrait. Upload any photo to customize.",
                        color = AuraColors.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // HYBRID AI BRAIN CARD (Gemini Online + Local Offline Ollama + Master Prompt)
        item { Text("HYBRID AI BRAIN (GEMINI + OLLAMA)", style = MaterialTheme.typography.labelSmall, color = AuraColors.HologramCyan) }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = AuraColors.CardSurface, border = BorderStroke(1.dp, AuraColors.CardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = AuraColors.ThinkViolet)
                        Spacer(Modifier.width(8.dp))
                        Text("Google AI Studio (Online Cloud)", color = AuraColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.geminiApiKey,
                        onValueChange = { k -> onUpdateSettings { it.copy(geminiApiKey = k) } },
                        label = { Text("Google AI Studio API Key") },
                        placeholder = { Text("Paste key for Gemma 4 / Gemini Helium", fontSize = 12.sp) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Cloud AI Model (Gemma / Gemini)", color = AuraColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CloudAiModel.entries.forEach { m ->
                            val selected = settings.cloudModel == m
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) AuraColors.ThinkViolet else AuraColors.CardElevated,
                                border = BorderStroke(1.dp, if (selected) AuraColors.ThinkViolet else AuraColors.CardBorder),
                                modifier = Modifier.clickable { onUpdateSettings { it.copy(cloudModel = m) } }
                            ) {
                                Text(
                                    m.label,
                                    color = if (selected) AuraColors.DeepSpace else AuraColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onTestGemini,
                            colors = ButtonDefaults.buttonColors(containerColor = AuraColors.ThinkViolet),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Test Model", color = AuraColors.DeepSpace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (geminiStatus.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Text(geminiStatus, color = AuraColors.TextSecondary, fontSize = 11.sp, maxLines = 2)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Local Offline Model (Ollama)", color = AuraColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.ollamaUrl,
                        onValueChange = { u -> onUpdateSettings { it.copy(ollamaUrl = u) } },
                        label = { Text("Ollama Server URL") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.ollamaModel,
                        onValueChange = { m -> onUpdateSettings { it.copy(ollamaModel = m) } },
                        label = { Text("Ollama Model Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onTestOllama,
                            colors = ButtonDefaults.buttonColors(containerColor = AuraColors.HologramCyan),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Test Ollama", color = AuraColors.DeepSpace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (ollamaStatus.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Text(ollamaStatus, color = AuraColors.TextSecondary, fontSize = 11.sp, maxLines = 2)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = settings.customMasterPrompt.ifEmpty { VeeraMasterPrompt.DEFAULT_SYSTEM_INSTRUCTION },
                        onValueChange = { p -> onUpdateSettings { it.copy(customMasterPrompt = p) } },
                        label = { Text("Master Prompt (Tamil System Instruction)") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // VOICE STUDIO (Male Tamil Voice + Gemini TTS + Local Voice Picker)
        item { Text("VOICE STUDIO (TAMIL MALE VOICE)", style = MaterialTheme.typography.labelSmall, color = AuraColors.HologramCyan) }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = AuraColors.CardSurface, border = BorderStroke(1.dp, AuraColors.CardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Voice Language", color = AuraColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceLanguage.entries.forEach { lang ->
                            val selected = settings.voiceLanguage == lang
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) AuraColors.HologramCyan else AuraColors.CardElevated,
                                border = BorderStroke(1.dp, if (selected) AuraColors.HologramCyan else AuraColors.CardBorder),
                                modifier = Modifier.weight(1f).clickable { onUpdateSettings { it.copy(voiceLanguage = lang) } }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                    Text(lang.shortLabel, color = if (selected) AuraColors.DeepSpace else AuraColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    ToggleRow(
                        title = "Google AI Studio Male Voice",
                        subtitle = "Uses gemini-3.8-flash-lite-tts (needs API key above)",
                        checked = settings.useGeminiTts,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(useGeminiTts = checked) } }
                    )
                    if (settings.useGeminiTts) {
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GeminiVoice.entries.forEach { gv ->
                                val selected = settings.geminiVoice == gv
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) AuraColors.ThinkViolet else AuraColors.CardElevated,
                                    modifier = Modifier.clickable { onUpdateSettings { it.copy(geminiVoice = gv) } }
                                ) {
                                    Text(gv.id, color = if (selected) AuraColors.DeepSpace else AuraColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                                }
                            }
                        }
                    }

                    if (availableLocalVoices.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Phone TTS Voice (Tamil / EN-IN)", color = AuraColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            availableLocalVoices.take(8).forEach { vName ->
                                val selected = settings.selectedLocalVoiceName == vName
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) AuraColors.HologramCyan else AuraColors.CardElevated,
                                    modifier = Modifier.clickable { onUpdateSettings { it.copy(selectedLocalVoiceName = vName) } }
                                ) {
                                    Text(
                                        vName.substringAfterLast('-').take(16),
                                        color = if (selected) AuraColors.DeepSpace else AuraColors.TextPrimary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    ToggleRow("Speak responses aloud", "Voice reply + lip-sync animation", settings.speakResponses) { checked -> onUpdateSettings { it.copy(speakResponses = checked) } }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Auto-listen loop", "Continuous real-time call listening", settings.autoListen) { checked -> onUpdateSettings { it.copy(autoListen = checked) } }
                    Spacer(Modifier.height(12.dp))
                    Text("Speech speed: ${String.format("%.2f", settings.speechRate)}x", color = AuraColors.TextPrimary, fontSize = 13.sp)
                    Slider(settings.speechRate, { r -> onUpdateSettings { it.copy(speechRate = r) } }, valueRange = 0.7f..1.5f, colors = SliderDefaults.colors(thumbColor = AuraColors.HologramCyan, activeTrackColor = AuraColors.HologramCyan))
                    Text("Voice pitch (lower = deeper male): ${String.format("%.2f", settings.speechPitch)}", color = AuraColors.TextPrimary, fontSize = 13.sp)
                    Slider(settings.speechPitch, { p -> onUpdateSettings { it.copy(speechPitch = p) } }, valueRange = 0.65f..1.35f, colors = SliderDefaults.colors(thumbColor = AuraColors.ThinkViolet, activeTrackColor = AuraColors.ThinkViolet))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = settings.defaultCity,
                        onValueChange = { c -> onUpdateSettings { it.copy(defaultCity = c) } },
                        label = { Text("Default Weather City") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // INTERNET DIAGNOSTICS
        item { Text("INTERNET DIAGNOSTICS", style = MaterialTheme.typography.labelSmall, color = AuraColors.HologramCyan) }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AuraColors.CardSurface,
                border = BorderStroke(1.dp, if (isOnline) AuraColors.NeonEmerald.copy(alpha = 0.35f) else AuraColors.EndCallRed.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff, contentDescription = null, tint = if (isOnline) AuraColors.NeonEmerald else AuraColors.EndCallRed)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isOnline) "Internet Connected" else "Check Connection", color = AuraColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Test Wikipedia, Google News, Bing & Weather", color = AuraColors.TextSecondary, fontSize = 12.sp)
                        }
                        Button(
                            onClick = onRunInternetTest,
                            enabled = !isTestingNetwork,
                            colors = ButtonDefaults.buttonColors(containerColor = AuraColors.HologramCyan),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            if (isTestingNetwork) CircularProgressIndicator(color = AuraColors.DeepSpace, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            else Text("Test", color = AuraColors.DeepSpace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    if (networkProbes.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        networkProbes.forEach { probe ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (probe.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, contentDescription = null, tint = if (probe.ok) AuraColors.NeonEmerald else AuraColors.EndCallRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(probe.name, color = AuraColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(probe.detail, color = if (probe.ok) AuraColors.NeonEmerald else AuraColors.EndCallRed, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // PERMISSIONS
        item { Text("PHONE ACCESS PERMISSIONS", style = MaterialTheme.typography.labelSmall, color = AuraColors.HologramCyan) }
        item { PermissionRow(Icons.Rounded.Videocam, "Camera (WhatsApp Self-View)", "Live front camera PiP during calls.", permissions.camera, onRequestRuntimePermissions) }
        item { PermissionRow(Icons.Rounded.Mic, "Microphone (Live Voice)", "Real-time Tamil & English voice calls.", permissions.microphone, onRequestRuntimePermissions) }
        item { PermissionRow(Icons.Rounded.AccessibilityNew, "Accessibility Control", "Read screens, tap, type, scroll, navigate.", permissions.accessibility) { onOpenSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) } }
        item { PermissionRow(Icons.Rounded.NotificationsActive, "Notification Reader", "Read/clear notifications (asks approval first).", permissions.notifications) { onOpenSystemSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) } }
        item { PermissionRow(Icons.Rounded.Contacts, "Contacts Lookup", "Find contacts for calls/SMS/WhatsApp.", permissions.contacts, onRequestRuntimePermissions) }
        item { PermissionRow(Icons.Rounded.Call, "Direct Phone Calls", "Place calls after your confirmation.", permissions.phoneCall, onRequestRuntimePermissions) }

        if (!permissions.microphone || !permissions.camera || !permissions.contacts || !permissions.phoneCall) {
            item {
                Button(onClick = onRequestRuntimePermissions, colors = ButtonDefaults.buttonColors(containerColor = AuraColors.HologramCyan), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("Grant Camera, Mic & Phone Permissions", color = AuraColors.DeepSpace, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = AuraColors.CardElevated,
    unfocusedContainerColor = AuraColors.CardElevated,
    focusedBorderColor = AuraColors.HologramCyan,
    unfocusedBorderColor = AuraColors.CardBorder,
    focusedTextColor = AuraColors.TextPrimary,
    unfocusedTextColor = AuraColors.TextPrimary
)

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AuraColors.CardSurface,
        border = BorderStroke(1.dp, if (enabled) AuraColors.NeonEmerald.copy(alpha = 0.45f) else AuraColors.CardBorder),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (enabled) AuraColors.NeonEmerald else AuraColors.ActionAmber, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = AuraColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(subtitle, color = AuraColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(8.dp))
            Icon(if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, contentDescription = null, tint = if (enabled) AuraColors.NeonEmerald else AuraColors.ActionAmber, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = AuraColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = AuraColors.TextSecondary, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedThumbColor = AuraColors.DeepSpace, checkedTrackColor = AuraColors.HologramCyan))
    }
}

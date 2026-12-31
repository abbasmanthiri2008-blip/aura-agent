package com.aura.agent.ui.components

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Launch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.InstalledAppInfo
import com.aura.agent.model.PermissionStatus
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
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "Phone Apps (${filtered.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = AuraColors.TextPrimary
                )
                Text(
                    "Tap any app to launch or ask AURA by voice",
                    fontSize = 12.sp,
                    color = AuraColors.TextSecondary
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh apps", tint = AuraColors.HologramCyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            placeholder = { Text("Filter installed apps...", color = AuraColors.TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AuraColors.HologramCyan) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AuraColors.CardSurface,
                unfocusedContainerColor = AuraColors.CardSurface,
                focusedBorderColor = AuraColors.HologramCyan,
                unfocusedBorderColor = AuraColors.CardBorder,
                focusedTextColor = AuraColors.TextPrimary,
                unfocusedTextColor = AuraColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(filtered, key = { it.packageName }) { app ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AuraColors.CardSurface,
                    border = BorderStroke(1.dp, AuraColors.CardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onLaunch(app) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AuraColors.HologramCyan.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = AuraColors.HologramCyan,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                app.label,
                                color = AuraColors.TextPrimary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                app.packageName,
                                color = AuraColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Rounded.Launch,
                            contentDescription = "Launch",
                            tint = AuraColors.HologramCyan.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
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
    onRequestRuntimePermissions: () -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onUpdateSettings: ((AgentSettings) -> AgentSettings) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AuraColors.HologramCyan.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, AuraColors.HologramCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = AuraColors.HologramCyan)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "100% Free & On-Device",
                            color = AuraColors.HologramBright,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            "No API keys required. Phone control & notifications stay on your Android device. Web search uses DuckDuckGo, Wikipedia & Open-Meteo.",
                            color = AuraColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        item {
            Text(
                "PHONE ACCESS PERMISSIONS",
                style = MaterialTheme.typography.labelSmall,
                color = AuraColors.HologramCyan
            )
        }

        item {
            PermissionRow(
                icon = Icons.Rounded.AccessibilityNew,
                title = "Accessibility Control (Full Phone)",
                subtitle = "Read screens, tap buttons, type text, scroll, Home/Back/Screenshot/Lock.",
                enabled = permissions.accessibility,
                onClick = { onOpenSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
            )
        }
        item {
            PermissionRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notification Reader",
                subtitle = "Read aloud and clear incoming notifications when you ask.",
                enabled = permissions.notifications,
                onClick = { onOpenSystemSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
            )
        }
        item {
            PermissionRow(
                icon = Icons.Rounded.Mic,
                title = "Microphone (Voice Input)",
                subtitle = "Speak directly to AURA in real time.",
                enabled = permissions.microphone,
                onClick = onRequestRuntimePermissions
            )
        }
        item {
            PermissionRow(
                icon = Icons.Rounded.Contacts,
                title = "Contacts Lookup",
                subtitle = "Find contacts by name for calls, SMS, and WhatsApp.",
                enabled = permissions.contacts,
                onClick = onRequestRuntimePermissions
            )
        }
        item {
            PermissionRow(
                icon = Icons.Rounded.Call,
                title = "Direct Phone Calls",
                subtitle = "Place calls directly (otherwise opens the dialer).",
                enabled = permissions.phoneCall,
                onClick = onRequestRuntimePermissions
            )
        }

        if (!permissions.microphone || !permissions.contacts || !permissions.phoneCall) {
            item {
                Button(
                    onClick = onRequestRuntimePermissions,
                    colors = ButtonDefaults.buttonColors(containerColor = AuraColors.HologramCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Grant Standard Permissions", color = AuraColors.DeepSpace, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                "AVATAR & VOICE",
                style = MaterialTheme.typography.labelSmall,
                color = AuraColors.HologramCyan
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AuraColors.CardSurface,
                border = BorderStroke(1.dp, AuraColors.CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    ToggleRow(
                        title = "Speak responses aloud",
                        subtitle = "Animate hologram mouth & read replies with TTS",
                        checked = settings.speakResponses,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(speakResponses = checked) } }
                    )
                    Spacer(Modifier.height(10.dp))
                    ToggleRow(
                        title = "Hands-free auto-listen",
                        subtitle = "Re-open microphone after AURA finishes speaking",
                        checked = settings.autoListen,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(autoListen = checked) } }
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Speech speed: ${String.format("%.2f", settings.speechRate)}x",
                        color = AuraColors.TextPrimary,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = settings.speechRate,
                        onValueChange = { rate -> onUpdateSettings { it.copy(speechRate = rate) } },
                        valueRange = 0.7f..1.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = AuraColors.HologramCyan,
                            activeTrackColor = AuraColors.HologramCyan
                        )
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Voice pitch: ${String.format("%.2f", settings.speechPitch)}",
                        color = AuraColors.TextPrimary,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = settings.speechPitch,
                        onValueChange = { pitch -> onUpdateSettings { it.copy(speechPitch = pitch) } },
                        valueRange = 0.75f..1.4f,
                        colors = SliderDefaults.colors(
                            thumbColor = AuraColors.ThinkViolet,
                            activeTrackColor = AuraColors.ThinkViolet
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = settings.defaultCity,
                        onValueChange = { city -> onUpdateSettings { it.copy(defaultCity = city) } },
                        label = { Text("Default Weather City") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AuraColors.HologramCyan,
                            unfocusedBorderColor = AuraColors.CardBorder,
                            focusedTextColor = AuraColors.TextPrimary,
                            unfocusedTextColor = AuraColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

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
        border = BorderStroke(
            1.dp,
            if (enabled) AuraColors.NeonEmerald.copy(alpha = 0.45f) else AuraColors.CardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (enabled) AuraColors.NeonEmerald else AuraColors.ActionAmber,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = AuraColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(subtitle, color = AuraColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = if (enabled) "Enabled" else "Needs setup",
                tint = if (enabled) AuraColors.NeonEmerald else AuraColors.ActionAmber,
                modifier = Modifier.size(22.dp)
            )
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = AuraColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = AuraColors.TextSecondary, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AuraColors.DeepSpace,
                checkedTrackColor = AuraColors.HologramCyan
            )
        )
    }
}

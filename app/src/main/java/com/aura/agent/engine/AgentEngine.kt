package com.aura.agent.engine

import android.provider.Settings
import android.view.KeyEvent
import com.aura.agent.data.LocalMemoryStore
import com.aura.agent.model.SearchResultItem
import com.aura.agent.model.VoiceLanguage
import com.aura.agent.phone.PhoneController
import com.aura.agent.search.WebSearchService
import com.aura.agent.service.AuraAccessibilityService
import com.aura.agent.service.AuraNotificationListener
import java.util.Locale

data class AgentReply(
    val text: String,
    val badge: String,
    val isPhoneAction: Boolean = false,
    val searchResults: List<SearchResultItem> = emptyList(),
    val actionHint: String? = null
)

class AgentEngine(
    private val phone: PhoneController,
    private val searchService: WebSearchService,
    private val memoryStore: LocalMemoryStore
) {

    suspend fun handleCommand(
        rawInput: String,
        defaultCity: String,
        voiceLanguage: VoiceLanguage = VoiceLanguage.AUTO
    ): AgentReply {
        val original = rawInput.trim()
        if (original.isEmpty()) {
            return AgentReply("I'm listening. Tell me what you need.", "READY")
        }

        val preferTamil = voiceLanguage == VoiceLanguage.TAMIL_IN ||
            original.any { it in '\u0B80'..'\u0BFF' }

        // Strip wake phrases for VEERA / வீரா (and legacy Aura)
        val cleaned = original
            .replace(Regex("^(hey|hi|hello|ok|okay|ஹே|ஹாய்)\\s+(veera|vira|veeraa|aura|வீரா)[,.\\s]*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(please|can you|could you|would you)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { original }
        val lower = cleaned.lowercase(Locale.getDefault())

        // 1. Greetings / identity
        if (lower in listOf("hi", "hello", "hey", "good morning", "good afternoon", "good evening", "yo", "வணக்கம்", "ஹாய்", "ஹலோ")) {
            return AgentReply(
                if (preferTamil) {
                    "வணக்கம்! நான் வீரா, உங்கள் தனிப்பட்ட AI நண்பன். உங்கள் போன் ஆப்ஸ் திறக்கவும், திரையைக் கட்டுப்படுத்தவும், இணையத்தில் தேடவும், வானிலை சொல்லவும் என்னால் முடியும்!"
                } else {
                    "Hey! I'm VEERA, your personal AI assistant. Talk to me like a live video call — I can open and control your apps, read your screen or notifications, check weather, and search live web news with no API key."
                },
                "வீரா ONLINE"
            )
        }
        if (lower.contains("who are you") || lower.contains("what is your name") || lower.contains("your name") ||
            lower.contains("உன் பெயர்") || lower.contains("நீ யார்") || lower == "help" || lower.contains("what can you do")
        ) {
            return AgentReply(
                if (preferTamil) {
                    "என் பெயர் வீரா! \"WhatsApp திற\", \"இன்றைய செய்தி சொல்\", \"சென்னை வானிலை\", \"டார்ச் ஆன் பண்ணு\", \"பேட்டரி எவ்வளவு\" என்று எளிதாகக் கேளுங்கள்."
                } else {
                    "I'm VEERA (வீரா), running live on your Android phone! Try: \"open WhatsApp\", \"latest tech news\", \"weather in $defaultCity\", \"turn on flashlight\", \"set alarm for 7 AM\", \"read my screen\", \"scroll down\", or \"remember my key is on the desk\"."
                },
                "HELP"
            )
        }

        // 2. Time / Date / Device status
        if ((Regex("\\b(time|what's the time|tell me the time)\\b").containsMatchIn(lower) || lower.contains("நேரம்")) && !lower.contains("timer")) {
            return AgentReply(phone.getCurrentTimeText(), "CLOCK", isPhoneAction = true)
        }
        if (Regex("\\b(date|what day is it|today's date)\\b").containsMatchIn(lower) || lower.contains("தேதி")) {
            return AgentReply(phone.getCurrentDateText(), "DATE", isPhoneAction = true)
        }
        if (lower.contains("battery") || lower.contains("பேட்டரி")) {
            return AgentReply(phone.getBatteryStatus(), "DEVICE", isPhoneAction = true)
        }
        if (lower.contains("storage") || lower.contains("free space")) {
            return AgentReply(phone.getStorageStatus(), "DEVICE", isPhoneAction = true)
        }
        if (lower.contains("internet") || lower.contains("network status") || lower.contains("am i online") || lower == "wifi status") {
            return AgentReply(phone.getNetworkStatus(), "NETWORK", isPhoneAction = true)
        }

        // 3. Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("டார்ச்")) {
            val enable = when {
                lower.contains("off") || lower.contains("disable") || lower.contains("stop") || lower.contains("ஆஃப்") -> false
                lower.contains("on") || lower.contains("enable") || lower.contains("start") || lower.contains("ஆன்") -> true
                else -> null
            }
            val result = phone.setTorch(enable)
            return result.fold(
                onSuccess = { isOn ->
                    AgentReply(
                        if (isOn) {
                            if (preferTamil) "டார்ச் லைட் ஆன் செய்யப்பட்டது." else "Flashlight turned on."
                        } else {
                            if (preferTamil) "டார்ச் லைட் ஆஃப் செய்யப்பட்டது." else "Flashlight turned off."
                        },
                        "FLASHLIGHT",
                        isPhoneAction = true
                    )
                },
                onFailure = { err -> AgentReply(err.message ?: "Could not toggle flashlight.", "ERROR") }
            )
        }

        // 4. Volume & Ringer
        val volumePercentMatch = Regex("volume\\s+(?:to\\s+)?(\\d{1,3})\\s*%?").find(lower)
        if (volumePercentMatch != null) {
            val pct = volumePercentMatch.groupValues[1].toIntOrNull() ?: 50
            return AgentReply(phone.setMediaVolumePercent(pct), "AUDIO", isPhoneAction = true)
        }
        if (lower.contains("volume up") || lower.contains("increase volume") || lower.contains("louder")) {
            return AgentReply(phone.adjustMediaVolume(2), "AUDIO", isPhoneAction = true)
        }
        if (lower.contains("volume down") || lower.contains("decrease volume") || lower.contains("quieter")) {
            return AgentReply(phone.adjustMediaVolume(-2), "AUDIO", isPhoneAction = true)
        }
        if (lower == "mute" || lower.contains("mute phone") || lower.contains("silent mode") || lower.contains("vibrate mode")) {
            return AgentReply(phone.setRingerMute(true), "AUDIO", isPhoneAction = true)
        }
        if (lower == "unmute" || lower.contains("unmute phone") || lower.contains("sound on")) {
            return AgentReply(phone.setRingerMute(false), "AUDIO", isPhoneAction = true)
        }

        // 5. Media playback keys
        if (lower.contains("pause music") || lower.contains("resume music") || lower.contains("play pause") || lower == "pause" || lower == "resume") {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            return AgentReply("Toggled media playback.", "MEDIA", isPhoneAction = true)
        }
        if (lower.contains("next song") || lower.contains("next track") || lower.contains("skip song")) {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            return AgentReply("Skipped to the next track.", "MEDIA", isPhoneAction = true)
        }
        if (lower.contains("previous song") || lower.contains("previous track")) {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            return AgentReply("Returned to the previous track.", "MEDIA", isPhoneAction = true)
        }

        // 6. Accessibility Service: Screen Control & Global Navigation
        handleAccessibilityCommand(cleaned, lower)?.let { return it }

        // 7. Notifications
        if (lower.contains("clear notifications") || lower.contains("dismiss notifications")) {
            val listener = AuraNotificationListener.instance
                ?: return AgentReply(
                    "Enable வீரா Notification Reader in Control tab to manage notifications.",
                    "PERMISSION",
                    actionHint = "open_notification_settings"
                )
            listener.clearAll()
            return AgentReply("Cleared all dismissible notifications.", "NOTIFICATIONS", isPhoneAction = true)
        }
        if (lower.contains("read notification") || lower.contains("my notification") || lower.contains("any new message") || lower == "notifications") {
            val listener = AuraNotificationListener.instance
                ?: return AgentReply(
                    "Enable வீரா Notification Reader in Control tab so I can read your notifications.",
                    "PERMISSION",
                    actionHint = "open_notification_settings"
                )
            listener.refreshNotifications()
            val items = AuraNotificationListener.recentNotifications.value
            if (items.isEmpty()) {
                return AgentReply("You have no active notifications right now.", "NOTIFICATIONS", isPhoneAction = true)
            }
            val spoken = items.take(5).joinToString(" ") { n ->
                val content = listOf(n.title, n.text).filter { it.isNotBlank() }.joinToString(": ")
                "From ${n.appName}: $content."
            }
            return AgentReply("Here are your latest notifications. $spoken", "NOTIFICATIONS", isPhoneAction = true)
        }

        // 8. Notes & Memory (local on-device)
        val rememberMatch = Regex("^(?:remember(?:\\s+that)?|add note|save note|note down|take a note)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (rememberMatch != null) {
            val noteText = rememberMatch.groupValues[1].trim()
            memoryStore.addNote(noteText)
            return AgentReply("Got it, saved to memory: \"$noteText\".", "MEMORY")
        }
        if (lower.contains("clear notes") || lower.contains("delete all notes") || lower.contains("forget notes")) {
            memoryStore.clearNotes()
            return AgentReply("All saved notes have been cleared.", "MEMORY")
        }
        if (lower.contains("show notes") || lower.contains("my notes") || lower.contains("what did i ask you to remember") || lower.contains("read notes")) {
            val notes = memoryStore.getNotes()
            return if (notes.isEmpty()) {
                AgentReply("You don't have any saved notes yet. Say \"remember buy milk\" to save one.", "MEMORY")
            } else {
                val listText = notes.take(6).mapIndexed { i, n -> "${i + 1}. ${n.content}" }.joinToString("\n")
                AgentReply("Here are your saved notes:\n$listText", "MEMORY")
            }
        }

        // 9. Alarms & Timers
        handleAlarmOrTimer(lower)?.let { return it }

        // 10. Calls / SMS / WhatsApp
        handleCommunicationCommand(cleaned, lower)?.let { return it }

        // 11. Maps & YouTube
        val mapsMatch = Regex("^(?:navigate to|directions to|take me to|find on maps|map of)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (mapsMatch != null) {
            val place = mapsMatch.groupValues[1].trim()
            val ok = phone.openMapsSearch(place)
            return AgentReply(
                if (ok) "Opening maps for $place." else "Could not open maps.",
                "MAPS",
                isPhoneAction = true
            )
        }
        val ytMatch = Regex("^(?:play|youtube|search youtube for)\\s+(.+?)(?:\\s+on youtube)?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (ytMatch != null && (lower.contains("youtube") || lower.startsWith("play "))) {
            val song = ytMatch.groupValues[1].trim()
            phone.openYouTubeSearch(song)
            return AgentReply("Searching YouTube for \"$song\".", "YOUTUBE", isPhoneAction = true)
        }

        // 12. Calculator
        evaluateQuickMath(lower)?.let { return AgentReply(it, "CALC") }

        // 13. Live Weather (Open-Meteo verified free API)
        if (lower.contains("weather") || lower.contains("temperature") || lower.contains("forecast") || lower.contains("வானிலை")) {
            val cityMatch = Regex("(?:in|at|for)\\s+([a-zA-Z\\s]{2,40})$").find(lower)
            val city = cityMatch?.groupValues?.get(1)?.trim() ?: defaultCity
            val resp = searchService.getWeather(city, preferTamil)
            return AgentReply(resp.summary, resp.sourceLabel, searchResults = resp.results)
        }

        // 14. Open / Launch Installed Apps or System Settings
        val openMatch = Regex("^(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (openMatch != null) {
            val targetApp = openMatch.groupValues[1]
                .replace(Regex("\\s+app$"), "")
                .trim()
            if (targetApp.equals("notification settings", true)) {
                phone.openSettingsScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                return AgentReply("Opening Notification Access settings.", "SETTINGS", isPhoneAction = true)
            }
            if (targetApp.equals("accessibility settings", true)) {
                phone.openSettingsScreen(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                return AgentReply("Opening Accessibility settings.", "SETTINGS", isPhoneAction = true)
            }
            if (targetApp.startsWith("www.") || targetApp.contains(".com") || targetApp.contains(".org")) {
                phone.openUrl(targetApp)
                return AgentReply("Opening $targetApp.", "BROWSER", isPhoneAction = true)
            }
            val launched = phone.launchAppByName(targetApp)
            return if (launched != null) {
                AgentReply("Opening ${launched.label}.", "APP LAUNCH", isPhoneAction = true)
            } else {
                AgentReply("I couldn't find an installed app matching \"$targetApp\". Check the Apps tab to browse everything.", "APP")
            }
        }

        // 15. Multi-engine Free Web Search (Google News RSS + Wikipedia Extracts + Bing RSS + DDG Instant Answer)
        val searchMatch = Regex("^(?:search(?: the web)?(?: for)?|google|look up|find info(?:rmation)? (?:on|about)|web search|தேடு)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        val query = searchMatch?.groupValues?.get(1)?.trim() ?: cleaned
        val searchResponse = searchService.searchWeb(query, preferTamil)
        return AgentReply(
            text = searchResponse.summary,
            badge = searchResponse.sourceLabel,
            searchResults = searchResponse.results
        )
    }

    private fun handleAccessibilityCommand(cleaned: String, lower: String): AgentReply? {
        val service = AuraAccessibilityService.instance

        fun needsAccessibility(): AgentReply = AgentReply(
            "To control your screen and other apps, enable \"வீரா Phone Control\" in Android Accessibility Settings.",
            "PERMISSION",
            actionHint = "open_accessibility_settings"
        )

        when {
            lower == "go home" || lower == "home screen" || lower == "press home" -> {
                service ?: return needsAccessibility()
                service.performGlobal("home")
                return AgentReply("Went to the home screen.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower == "go back" || lower == "press back" || lower == "back" -> {
                service ?: return needsAccessibility()
                service.performGlobal("back")
                return AgentReply("Pressed Back.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("recents") || lower.contains("recent apps") -> {
                service ?: return needsAccessibility()
                service.performGlobal("recents")
                return AgentReply("Opened recent apps.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("open notifications") || lower.contains("pull down notification") || lower.contains("notification shade") -> {
                service ?: return needsAccessibility()
                service.performGlobal("notifications")
                return AgentReply("Pulled down the notification shade.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("quick settings") -> {
                service ?: return needsAccessibility()
                service.performGlobal("quick_settings")
                return AgentReply("Opened quick settings.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("take screenshot") || lower == "screenshot" || lower.contains("capture screen") -> {
                service ?: return needsAccessibility()
                val ok = service.performGlobal("screenshot")
                return AgentReply(
                    if (ok) "Screenshot captured." else "Screenshot requires Android 9 or newer.",
                    "PHONE CONTROL",
                    isPhoneAction = true
                )
            }
            lower.contains("lock screen") || lower == "lock phone" || lower == "lock my phone" -> {
                service ?: return needsAccessibility()
                val ok = service.performGlobal("lock")
                return AgentReply(
                    if (ok) "Locking your screen." else "Lock screen requires Android 9 or newer.",
                    "PHONE CONTROL",
                    isPhoneAction = true
                )
            }
            lower.contains("power menu") || lower.contains("power dialog") -> {
                service ?: return needsAccessibility()
                service.performGlobal("power_dialog")
                return AgentReply("Opened the power menu.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("read screen") || lower.contains("what's on my screen") || lower.contains("what is on my screen") || lower.contains("read my screen") -> {
                service ?: return needsAccessibility()
                val items = service.readScreenText(18)
                return if (items.isEmpty()) {
                    AgentReply("I couldn't detect readable text on the current screen.", "SCREEN")
                } else {
                    AgentReply("On screen I see: ${items.joinToString(", ")}.", "SCREEN", isPhoneAction = true)
                }
            }
            lower.startsWith("scroll ") || lower.startsWith("swipe ") -> {
                service ?: return needsAccessibility()
                val dir = when {
                    lower.contains("down") -> "down"
                    lower.contains("up") -> "up"
                    lower.contains("left") -> "left"
                    lower.contains("right") -> "right"
                    else -> "down"
                }
                val ok = service.scrollScreen(dir)
                return AgentReply(
                    if (ok) "Scrolled $dir." else "Could not perform scroll gesture.",
                    "GESTURE",
                    isPhoneAction = true
                )
            }
        }

        val tapMatch = Regex("^(?:tap|click|press|select)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (tapMatch != null) {
            service ?: return needsAccessibility()
            val label = tapMatch.groupValues[1].trim()
            val ok = service.clickNodeByText(label)
            return AgentReply(
                if (ok) "Tapped \"$label\"." else "I couldn't find \"$label\" on the current screen.",
                "SCREEN ACTION",
                isPhoneAction = true
            )
        }

        val typeMatch = Regex("^(?:type|enter|write)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (typeMatch != null) {
            service ?: return needsAccessibility()
            val text = typeMatch.groupValues[1].trim()
            val ok = service.typeIntoFocusedField(text)
            return AgentReply(
                if (ok) "Typed \"$text\"." else "Tap an input box first, then ask me to type.",
                "SCREEN ACTION",
                isPhoneAction = true
            )
        }

        return null
    }

    private fun handleAlarmOrTimer(lower: String): AgentReply? {
        val timerMatch = Regex("timer(?:\\s+for)?\\s+(\\d+)\\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr)").find(lower)
        if (timerMatch != null) {
            val amount = timerMatch.groupValues[1].toIntOrNull() ?: 1
            val unit = timerMatch.groupValues[2]
            val seconds = when {
                unit.startsWith("hour") || unit == "hr" -> amount * 3600
                unit.startsWith("min") -> amount * 60
                else -> amount
            }
            val ok = phone.setTimer(seconds, "VEERA Timer")
            return AgentReply(
                if (ok) "Timer set for $amount $unit." else "Could not open the Clock app to set a timer.",
                "TIMER",
                isPhoneAction = true
            )
        }

        val alarmMatch = Regex("alarm(?:\\s+for|\\s+at)?\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?").find(lower)
        if (alarmMatch != null) {
            var hour = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val minute = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            val ampm = alarmMatch.groupValues[3]
            if (ampm.startsWith("p") && hour < 12) hour += 12
            if (ampm.startsWith("a") && hour == 12) hour = 0
            val ok = phone.setAlarm(hour, minute, "VEERA Alarm")
            val displayMin = minute.toString().padStart(2, '0')
            return AgentReply(
                if (ok) "Setting an alarm for $hour:$displayMin." else "Could not open the Clock app to set an alarm.",
                "ALARM",
                isPhoneAction = true
            )
        }
        return null
    }

    private fun handleCommunicationCommand(cleaned: String, lower: String): AgentReply? {
        val callMatch = Regex("^(?:call|dial|phone)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (callMatch != null) {
            val target = callMatch.groupValues[1].trim()
            val digitsOnly = target.replace(Regex("[^0-9+*#]"), "")
            return if (digitsOnly.length >= 3 && digitsOnly.count { it.isDigit() } >= 3) {
                phone.dialOrCall(digitsOnly)
                AgentReply("Calling $target.", "CALL", isPhoneAction = true)
            } else {
                val contact = phone.lookupContactNumber(target)
                if (contact != null) {
                    phone.dialOrCall(contact.second)
                    AgentReply("Calling ${contact.first}.", "CALL", isPhoneAction = true)
                } else {
                    AgentReply("Couldn't find \"$target\" in your contacts. Enable Contacts permission in Control tab.", "CALL")
                }
            }
        }

        val waMatch = Regex("^(?:whatsapp|send whatsapp to)\\s+([^:,]+?)(?:\\s+(?:saying|message|text|:)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (waMatch != null) {
            val target = waMatch.groupValues[1].trim()
            val message = waMatch.groupValues[2].trim().ifEmpty { "Hi!" }
            val digits = target.filter { it.isDigit() }
            val number = if (digits.length >= 8) digits else phone.lookupContactNumber(target)?.second
            phone.openWhatsAppMessage(number, message)
            return AgentReply("Opening WhatsApp for $target.", "WHATSAPP", isPhoneAction = true)
        }

        val smsMatch = Regex("^(?:text|sms|message)\\s+([^:,]+?)(?:\\s+(?:saying|that|:)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (smsMatch != null && !lower.contains("message me")) {
            val target = smsMatch.groupValues[1].trim()
            val body = smsMatch.groupValues[2].trim()
            val contact = phone.lookupContactNumber(target)
            val number = contact?.second ?: target.filter { it.isDigit() }
            if (number.isNotEmpty()) {
                phone.sendSms(number, body)
                return AgentReply("Opening SMS draft for ${contact?.first ?: target}.", "SMS", isPhoneAction = true)
            }
            return AgentReply("Couldn't find a phone number for \"$target\".", "SMS")
        }

        return null
    }

    private fun evaluateQuickMath(lower: String): String? {
        val pctMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*of\\s*(\\d+(?:\\.\\d+)?)").find(lower)
        if (pctMatch != null) {
            val p = pctMatch.groupValues[1].toDoubleOrNull() ?: return null
            val total = pctMatch.groupValues[2].toDoubleOrNull() ?: return null
            val ans = (p / 100.0) * total
            return "$p% of $total is ${formatNumber(ans)}."
        }
        val cleanExpr = lower
            .replace(Regex("^(?:calculate|compute|what is|what's|solve)\\s+"), "")
            .replace("times", "*")
            .replace("multiplied by", "*")
            .replace("x", "*")
            .replace("divided by", "/")
            .replace("plus", "+")
            .replace("minus", "-")
            .trim()
        val exprMatch = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").find(cleanExpr) ?: return null
        val a = exprMatch.groupValues[1].toDoubleOrNull() ?: return null
        val op = exprMatch.groupValues[2]
        val b = exprMatch.groupValues[3].toDoubleOrNull() ?: return null
        val result = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b == 0.0) return "Cannot divide by zero." else a / b
            else -> return null
        }
        return "${formatNumber(a)} $op ${formatNumber(b)} equals ${formatNumber(result)}."
    }

    private fun formatNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toLong().toString()
        else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }
}

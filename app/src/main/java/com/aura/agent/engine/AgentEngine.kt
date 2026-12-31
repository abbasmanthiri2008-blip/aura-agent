package com.aura.agent.engine

import android.provider.Settings
import android.view.KeyEvent
import com.aura.agent.ai.EmotionDetector
import com.aura.agent.ai.HybridAiBrain
import com.aura.agent.data.LocalMemoryStore
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.AvatarEmotion
import com.aura.agent.model.ChatMessage
import com.aura.agent.model.PendingSecurityAction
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
    val reasoningTrace: String? = null,
    val emotion: AvatarEmotion = EmotionDetector.detectFromText(text),
    val isPhoneAction: Boolean = false,
    val searchResults: List<SearchResultItem> = emptyList(),
    val actionHint: String? = null,
    val pendingSecurityAction: PendingSecurityAction? = null
)

class AgentEngine(
    private val phone: PhoneController,
    private val searchService: WebSearchService,
    private val memoryStore: LocalMemoryStore,
    private val hybridBrain: HybridAiBrain
) {

    private val sensitiveAppKeywords = listOf(
        "gpay", "google pay", "phonepe", "paytm", "bhim", "upi", "bank",
        "sbi", "hdfc", "icici", "axis", "kotak", "canara", "indian bank",
        "iob", "yono", "netbanking", "paypal", "cred", "groww", "zerodha",
        "angel", "wallet", "payment", "பணம்", "வங்கி", "கட்டணம்"
    )

    suspend fun handleCommand(
        rawInput: String,
        history: List<ChatMessage>,
        settings: AgentSettings,
        isOnline: Boolean
    ): AgentReply {
        val original = rawInput.trim()
        if (original.isEmpty()) {
            return AgentReply("நான் கேட்கிறேன். என்ன சொல்ல விரும்புகிறீர்கள்?", "தயார்")
        }

        val preferTamil = settings.voiceLanguage != VoiceLanguage.ENGLISH_IN ||
            original.any { it in '\u0B80'..'\u0BFF' }

        val cleaned = original
            .replace(Regex("^(hey|hi|hello|ok|okay|ஹே|ஹாய்)\\s+(veera|vira|veeraa|aura|வீரா)[,.\\s]*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(please|can you|could you|would you)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { original }
        val lower = cleaned.lowercase(Locale.getDefault())

        // 1. Security & Access Protocol (Human-in-the-Loop)
        if (isSensitiveFinancialOrPersonalRequest(lower)) {
            val openMatch = Regex("^(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
            val appTarget = openMatch?.groupValues?.get(1)?.replace(Regex("\\s+app$"), "")?.trim()
            val detail = if (appTarget != null) {
                "\"$appTarget\" ஒரு வங்கி/கட்டண ஆப் ஆகும். இதைத் திறக்க உங்கள் அனுமதி தேவை."
            } else {
                "வங்கி, கட்டணம் அல்லது தனிப்பட்ட விவரங்கள் சம்பந்தப்பட்ட பணி என்பதால் உங்கள் தெளிவான அனுமதி தேவை."
            }
            return AgentReply(
                text = "பாதுகாப்பு சோதனை! \"$cleaned\" செய்ய உங்கள் அனுமதி தேவை. தொடரலாமா?",
                badge = "SECURITY GATE",
                reasoningTrace = "Analyze: Sensitive request • Verify: Human approval required",
                pendingSecurityAction = PendingSecurityAction(
                    category = "வங்கி / கட்டணம் / தனிப்பட்ட பாதுகாப்பு",
                    title = "அனுமதி தேவை: \"$cleaned\"",
                    detail = detail,
                    commandText = cleaned,
                    execute = {
                        if (appTarget != null) {
                            val launched = phone.launchAppByName(appTarget)
                            if (launched != null) "உங்கள் அனுமதியுடன் ${launched.label} திறக்கப்பட்டது."
                            else "\"$appTarget\" ஆப் கிடைக்கவில்லை."
                        } else {
                            "உங்கள் அனுமதி பதிவு செய்யப்பட்டது. பணப் பரிவர்த்தனை மற்றும் OTP-ஐ நீங்களே உறுதிப்படுத்தவும்."
                        }
                    }
                )
            )
        }

        // 2. Device / Hardware Quick Actions (only exact, unmistakable commands!)
        if ((Regex("^(?:what's the time|what time|tell me the time|time now|time|நேரம்)$").containsMatchIn(lower))) {
            return AgentReply(phone.getCurrentTimeText(), "CLOCK", isPhoneAction = true)
        }
        if (Regex("^(?:what's the date|today's date|date|தேதி)$").containsMatchIn(lower)) {
            return AgentReply(phone.getCurrentDateText(), "DATE", isPhoneAction = true)
        }
        if (lower == "battery" || lower == "battery level" || lower == "பேட்டரி") {
            return AgentReply(phone.getBatteryStatus(), "DEVICE", isPhoneAction = true)
        }
        if (lower == "storage" || lower == "free space") {
            return AgentReply(phone.getStorageStatus(), "DEVICE", isPhoneAction = true)
        }
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("டார்ச்")) {
            val enable = when {
                lower.contains("off") || lower.contains("disable") || lower.contains("stop") || lower.contains("ஆஃப்") -> false
                lower.contains("on") || lower.contains("enable") || lower.contains("start") || lower.contains("ஆன்") -> true
                else -> null
            }
            val result = phone.setTorch(enable)
            return result.fold(
                onSuccess = { isOn -> AgentReply(if (isOn) "டார்ச் ஆன் செய்யப்பட்டது." else "டார்ச் ஆஃப் செய்யப்பட்டது.", "FLASHLIGHT", isPhoneAction = true) },
                onFailure = { err -> AgentReply(err.message ?: "டார்ச் கட்டுப்படுத்த முடியவில்லை.", "ERROR") }
            )
        }

        val volumePercentMatch = Regex("volume\\s+(?:to\\s+)?(\\d{1,3})\\s*%?").find(lower)
        if (volumePercentMatch != null) {
            return AgentReply(phone.setMediaVolumePercent(volumePercentMatch.groupValues[1].toIntOrNull() ?: 50), "AUDIO", isPhoneAction = true)
        }
        if (lower.contains("volume up") || lower.contains("increase volume")) return AgentReply(phone.adjustMediaVolume(2), "AUDIO", isPhoneAction = true)
        if (lower.contains("volume down") || lower.contains("decrease volume")) return AgentReply(phone.adjustMediaVolume(-2), "AUDIO", isPhoneAction = true)
        if (lower == "mute" || lower.contains("mute phone") || lower.contains("silent mode")) return AgentReply(phone.setRingerMute(true), "AUDIO", isPhoneAction = true)
        if (lower == "unmute" || lower.contains("unmute phone")) return AgentReply(phone.setRingerMute(false), "AUDIO", isPhoneAction = true)
        if (lower == "pause" || lower == "resume" || lower.contains("pause music")) {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            return AgentReply("இசை play/pause மாற்றப்பட்டது.", "MEDIA", isPhoneAction = true)
        }
        if (lower.contains("next song") || lower.contains("next track")) {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            return AgentReply("அடுத்த பாடலுக்கு மாற்றப்பட்டது.", "MEDIA", isPhoneAction = true)
        }
        if (lower.contains("previous song") || lower.contains("previous track")) {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            return AgentReply("முந்தைய பாடலுக்கு மாற்றப்பட்டது.", "MEDIA", isPhoneAction = true)
        }

        // 3. Accessibility & Screen Actions
        handleAccessibilityCommand(cleaned, lower)?.let { return it }

        // 4. Notifications (with Human-in-the-loop gate)
        if (lower.contains("clear notifications")) {
            val listener = AuraNotificationListener.instance ?: return AgentReply("Control tab-இல் வீரா Notification Reader-ஐ ஆன் செய்யுங்கள்.", "PERMISSION", actionHint = "open_notification_settings")
            listener.clearAll()
            return AgentReply("அனைத்து notifications-உம் நீக்கப்பட்டது.", "NOTIFICATIONS", isPhoneAction = true)
        }
        if (lower.contains("read notification") || lower == "notifications") {
            val listener = AuraNotificationListener.instance ?: return AgentReply("Control tab-இல் வீரா Notification Reader-ஐ ஆன் செய்யுங்கள்.", "PERMISSION", actionHint = "open_notification_settings")
            return AgentReply(
                text = "உங்கள் notifications-ஐ வாசிக்க அனுமதி தருகிறீர்களா?",
                badge = "SECURITY GATE",
                pendingSecurityAction = PendingSecurityAction(
                    category = "தனிப்பட்ட Notifications",
                    title = "Notifications-ஐ வாசிக்கவா?",
                    detail = "சமீபத்திய messages மற்றும் OTP இருக்கலாம்.",
                    commandText = cleaned,
                    execute = {
                        listener.refreshNotifications()
                        val items = AuraNotificationListener.recentNotifications.value
                        if (items.isEmpty()) "தற்போது புதிய notifications இல்லை."
                        else items.take(5).joinToString(" ") { "${it.appName}: ${it.title} ${it.text}." }
                    }
                )
            )
        }

        // 5. Local Notes
        val rememberMatch = Regex("^(?:remember(?:\\s+that)?|add note|save note|நினைவில் கொள்)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (rememberMatch != null) {
            val noteText = rememberMatch.groupValues[1].trim()
            memoryStore.addNote(noteText)
            return AgentReply("நினைவில் சேமித்துக் கொண்டேன்: \"$noteText\".", "MEMORY")
        }
        if (lower == "clear notes" || lower == "delete all notes") {
            memoryStore.clearNotes()
            return AgentReply("சேமித்த குறிப்புகள் நீக்கப்பட்டன.", "MEMORY")
        }
        if (lower == "show notes" || lower == "my notes" || lower == "read notes") {
            val notes = memoryStore.getNotes()
            return if (notes.isEmpty()) AgentReply("குறிப்புகள் எதுவும் இல்லை.", "MEMORY")
            else AgentReply(notes.take(6).mapIndexed { i, n -> "${i + 1}. ${n.content}" }.joinToString("\n"), "MEMORY")
        }

        // 6. Alarms & Timers
        handleAlarmOrTimer(lower)?.let { return it }

        // 7. Calls / SMS / WhatsApp (with Human-in-the-loop gate)
        handleCommunicationWithApproval(cleaned, lower)?.let { return it }

        // 8. Maps & YouTube
        val mapsMatch = Regex("^(?:navigate to|directions to|take me to)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (mapsMatch != null) {
            val place = mapsMatch.groupValues[1].trim()
            phone.openMapsSearch(place)
            return AgentReply("$place இடத்திற்கு Maps திறக்கிறேன்.", "MAPS", isPhoneAction = true)
        }
        val ytMatch = Regex("^(?:play|youtube|search youtube for)\\s+(.+?)(?:\\s+on youtube)?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (ytMatch != null && (lower.contains("youtube") || lower.startsWith("play "))) {
            val song = ytMatch.groupValues[1].trim()
            phone.openYouTubeSearch(song)
            return AgentReply("YouTube-இல் \"$song\" தேடுகிறேன்.", "YOUTUBE", isPhoneAction = true)
        }

        // 9. Exact Quick Math
        evaluateQuickMath(lower)?.let { return AgentReply(it, "CALC") }

        // 10. Explicit Weather
        if (lower.contains("weather") || lower.contains("temperature") || lower.contains("வானிலை")) {
            val cityMatch = Regex("(?:in|at|for)\\s+([a-zA-Z\\s]{2,40})$").find(lower)
            val city = cityMatch?.groupValues?.get(1)?.trim() ?: settings.defaultCity
            val resp = searchService.getWeather(city, preferTamil)
            return AgentReply(resp.summary, resp.sourceLabel, searchResults = resp.results)
        }

        // 11. Open Installed App
        val openMatch = Regex("^(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (openMatch != null) {
            val targetApp = openMatch.groupValues[1].replace(Regex("\\s+app$"), "").trim()
            if (targetApp.startsWith("www.") || targetApp.contains(".com") || targetApp.contains(".org")) {
                phone.openUrl(targetApp)
                return AgentReply("$targetApp திறக்கிறேன்.", "BROWSER", isPhoneAction = true)
            }
            val launched = phone.launchAppByName(targetApp)
            return if (launched != null) {
                AgentReply("${launched.label} திறக்கிறேன்.", "APP LAUNCH", isPhoneAction = true)
            } else {
                AgentReply("\"$targetApp\" ஆப் போனில் கிடைக்கவில்லை.", "APP")
            }
        }

        // 12. ONLY run live web search if user explicitly asks for web/news/live info!
        // Normal speech goes DIRECTLY to Gemma / Gemini / Ollama FAST with conversation history!
        val explicitSearchMatch = Regex("^(?:search(?: the web)?(?: for)?|google|look up|web search|தேடு)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        val needsWebSearch = explicitSearchMatch != null || listOf(
            "news", "latest", "today", "headlines", "price", "score", "match", "செய்தி", "இன்று"
        ).any { lower.contains(it) }

        val webQuery = explicitSearchMatch?.groupValues?.get(1)?.trim() ?: cleaned
        val webResponse = if (isOnline && needsWebSearch) {
            searchService.searchWeb(webQuery, preferTamil)
        } else {
            null
        }
        val webResults = webResponse?.results.orEmpty()

        // 13. Call Gemma / Gemini / Ollama directly with exact conversation history!
        val aiReply = hybridBrain.generateReply(
            userPrompt = webQuery,
            history = history,
            webContext = webResults,
            settings = settings,
            isOnline = isOnline
        )

        if (aiReply.ok) {
            return AgentReply(
                text = aiReply.text,
                badge = aiReply.modelLabel,
                reasoningTrace = if (needsWebSearch) "Gemma/AI + ${webResults.size} live sources" else "Direct ${aiReply.modelLabel} reply",
                searchResults = webResults
            )
        }

        // If web search ran and succeeded, return it directly
        if (webResponse != null && webResponse.results.isNotEmpty()) {
            return AgentReply(
                text = webResponse.summary,
                badge = webResponse.sourceLabel,
                reasoningTrace = "Web fallback (${aiReply.errorDetail?.take(50) ?: "no AI key"})",
                searchResults = webResults
            )
        }

        // Simple Tamil greeting fallback ONLY if user actually greeted and no AI model connected
        if (lower in listOf("hi", "hello", "hey", "வணக்கம்", "ஹாய்", "ஹலோ")) {
            return AgentReply(
                text = "வணக்கம்! நான் வீரா. Control tab-இல் உங்கள் Google AI Studio Key அல்லது Ollama URL இணைத்தால் எல்லாக் கேள்விகளுக்கும் நேரடியாக Gemma AI பதிலளிக்கும்.",
                badge = "தயார்",
                reasoningTrace = aiReply.errorDetail
            )
        }

        // Honest, exact diagnostic instead of making up random canned answers!
        return AgentReply(
            text = "AI மாடல் இன்னும் பதிலளிக்கவில்லை (${aiReply.errorDetail?.take(140) ?: "key/URL தேவை"}). Control tab-இல் உங்கள் Google AI Studio API Key (Gemma 4) அல்லது Ollama URL (gemma3:4b) சரிபார்த்து Test தட்டவும்.",
            badge = "MODEL ERROR",
            reasoningTrace = aiReply.errorDetail
        )
    }

    private fun isSensitiveFinancialOrPersonalRequest(lower: String): Boolean {
        val paymentActions = listOf("send money", "transfer money", "pay ", "payment", "upi", "otp", "bank balance", "password", "pin ", "card number", "aadhaar", "pan card", "வங்கி", "பணம் அனுப்பு", "கட்டணம்")
        if (paymentActions.any { lower.contains(it) }) return true
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("start ")) {
            return sensitiveAppKeywords.any { lower.contains(it) }
        }
        return false
    }

    private fun handleAccessibilityCommand(cleaned: String, lower: String): AgentReply? {
        val service = AuraAccessibilityService.instance
        fun needsAccessibility() = AgentReply("Control tab-இல் \"வீரா Phone Control\" Accessibility-ஐ ஆன் செய்யுங்கள்.", "PERMISSION", actionHint = "open_accessibility_settings")

        when {
            lower == "go home" || lower == "home screen" -> { service ?: return needsAccessibility(); service.performGlobal("home"); return AgentReply("Home திரைக்குச் சென்றேன்.", "PHONE CONTROL", isPhoneAction = true) }
            lower == "go back" || lower == "back" -> { service ?: return needsAccessibility(); service.performGlobal("back"); return AgentReply("பின்னால் சென்றேன்.", "PHONE CONTROL", isPhoneAction = true) }
            lower == "recents" || lower == "recent apps" -> { service ?: return needsAccessibility(); service.performGlobal("recents"); return AgentReply("Recent apps திறந்தேன்.", "PHONE CONTROL", isPhoneAction = true) }
            lower == "take screenshot" || lower == "screenshot" -> { service ?: return needsAccessibility(); return AgentReply(if (service.performGlobal("screenshot")) "Screenshot எடுக்கப்பட்டது." else "Android 9+ தேவை.", "PHONE CONTROL", isPhoneAction = true) }
            lower == "lock screen" || lower == "lock phone" -> { service ?: return needsAccessibility(); return AgentReply(if (service.performGlobal("lock")) "திரை பூட்டப்பட்டது." else "Android 9+ தேவை.", "PHONE CONTROL", isPhoneAction = true) }
            lower == "read screen" || lower == "read my screen" -> {
                service ?: return needsAccessibility()
                val items = service.readScreenText(18)
                return AgentReply(if (items.isEmpty()) "எழுத்துக்கள் இல்லை." else "திரையில்: ${items.joinToString(", ")}.", "SCREEN", isPhoneAction = true)
            }
            lower.startsWith("scroll ") -> {
                service ?: return needsAccessibility()
                val dir = if (lower.contains("up")) "up" else if (lower.contains("left")) "left" else if (lower.contains("right")) "right" else "down"
                service.scrollScreen(dir)
                return AgentReply("$dir பக்கமாக scroll செய்தேன்.", "GESTURE", isPhoneAction = true)
            }
        }
        Regex("^(?:tap|click|press)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)?.let {
            service ?: return needsAccessibility()
            val label = it.groupValues[1].trim()
            return AgentReply(if (service.clickNodeByText(label)) "\"$label\" தட்டப்பட்டது." else "திரையில் \"$label\" கிடைக்கவில்லை.", "SCREEN ACTION", isPhoneAction = true)
        }
        Regex("^(?:type|write)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)?.let {
            service ?: return needsAccessibility()
            val text = it.groupValues[1].trim()
            return AgentReply(if (service.typeIntoFocusedField(text)) "\"$text\" தட்டச்சு செய்தேன்." else "முதலில் ஒரு input box-ஐத் தட்டவும்.", "SCREEN ACTION", isPhoneAction = true)
        }
        return null
    }

    private fun handleAlarmOrTimer(lower: String): AgentReply? {
        Regex("timer(?:\\s+for)?\\s+(\\d+)\\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr)").find(lower)?.let {
            val amount = it.groupValues[1].toIntOrNull() ?: 1
            val unit = it.groupValues[2]
            val sec = when { unit.startsWith("hour") || unit == "hr" -> amount * 3600; unit.startsWith("min") -> amount * 60; else -> amount }
            return AgentReply(if (phone.setTimer(sec, "வீரா Timer")) "$amount $unit டைமர் வைத்தேன்." else "Clock திறக்க முடியவில்லை.", "TIMER", isPhoneAction = true)
        }
        Regex("alarm(?:\\s+for|\\s+at)?\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?").find(lower)?.let {
            var hour = it.groupValues[1].toIntOrNull() ?: 7
            val min = it.groupValues[2].toIntOrNull() ?: 0
            val ampm = it.groupValues[3]
            if (ampm.startsWith("p") && hour < 12) hour += 12
            if (ampm.startsWith("a") && hour == 12) hour = 0
            return AgentReply(if (phone.setAlarm(hour, min, "வீரா Alarm")) "$hour:${min.toString().padStart(2, '0')} அலாரம் வைக்கிறேன்." else "Clock திறக்க முடியவில்லை.", "ALARM", isPhoneAction = true)
        }
        return null
    }

    private fun handleCommunicationWithApproval(cleaned: String, lower: String): AgentReply? {
        Regex("^(?:call|dial|phone)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)?.let {
            val target = it.groupValues[1].trim()
            return AgentReply(
                text = "$target-க்கு அழைப்பு செய்யவா? உறுதிப்படுத்தவும்.",
                badge = "SECURITY GATE",
                pendingSecurityAction = PendingSecurityAction(
                    category = "தொலைபேசி அழைப்பு",
                    title = "$target-ஐ அழைக்கவா?",
                    detail = "உங்கள் அனுமதியுடன் $target எண்ணிற்கு அழைக்கப்படும்.",
                    commandText = cleaned,
                    execute = {
                        val digits = target.replace(Regex("[^0-9+*#]"), "")
                        if (digits.length >= 3 && digits.count { c -> c.isDigit() } >= 3) {
                            phone.dialOrCall(digits); "$target அழைக்கிறேன்."
                        } else {
                            val c = phone.lookupContactNumber(target)
                            if (c != null) { phone.dialOrCall(c.second); "${c.first} அழைக்கிறேன்." }
                            else "\"$target\" contacts-இல் கிடைக்கவில்லை."
                        }
                    }
                )
            )
        }
        Regex("^(?:whatsapp|send whatsapp to)\\s+([^:,]+?)(?:\\s+(?:saying|message|text|:)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(cleaned)?.let {
            val target = it.groupValues[1].trim()
            val message = it.groupValues[2].trim().ifEmpty { "வணக்கம்!" }
            return AgentReply(
                text = "$target-க்கு WhatsApp செய்தி அனுப்பவா?",
                badge = "SECURITY GATE",
                pendingSecurityAction = PendingSecurityAction(
                    category = "WhatsApp செய்தி",
                    title = "$target-க்கு செய்தி தயாரிக்கவா?",
                    detail = "செய்தி: \"$message\"",
                    commandText = cleaned,
                    execute = {
                        val digits = target.filter { c -> c.isDigit() }
                        val num = if (digits.length >= 8) digits else phone.lookupContactNumber(target)?.second
                        phone.openWhatsAppMessage(num, message)
                        "$target-க்காக WhatsApp திறக்கப்பட்டது."
                    }
                )
            )
        }
        Regex("^(?:text|sms)\\s+([^:,]+?)(?:\\s+(?:saying|that|:)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(cleaned)?.let {
            val target = it.groupValues[1].trim()
            val body = it.groupValues[2].trim()
            return AgentReply(
                text = "$target-க்கு SMS அனுப்பவா?",
                badge = "SECURITY GATE",
                pendingSecurityAction = PendingSecurityAction(
                    category = "SMS செய்தி",
                    title = "$target-க்கு SMS திறக்கவா?",
                    detail = "செய்தி: \"$body\"",
                    commandText = cleaned,
                    execute = {
                        val c = phone.lookupContactNumber(target)
                        val num = c?.second ?: target.filter { ch -> ch.isDigit() }
                        if (num.isNotEmpty()) { phone.sendSms(num, body); "SMS திறக்கப்பட்டது." }
                        else "எண் கிடைக்கவில்லை."
                    }
                )
            )
        }
        return null
    }

    private fun evaluateQuickMath(lower: String): String? {
        Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*of\\s*(\\d+(?:\\.\\d+)?)").find(lower)?.let {
            val p = it.groupValues[1].toDoubleOrNull() ?: return null
            val total = it.groupValues[2].toDoubleOrNull() ?: return null
            return "$total-இன் $p% = ${formatNumber((p / 100.0) * total)}."
        }
        val clean = lower.replace(Regex("^(?:calculate|what is|solve)\\s+"), "").replace("times", "*").replace("x", "*").replace("divided by", "/").replace("plus", "+").replace("minus", "-").trim()
        val m = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").find(clean) ?: return null
        val a = m.groupValues[1].toDoubleOrNull() ?: return null
        val b = m.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (m.groupValues[2]) { "+" -> a + b; "-" -> a - b; "*" -> a * b; "/" -> if (b == 0.0) return "பூஜ்ஜியத்தால் வகுக்க முடியாது." else a / b; else -> return null }
        return "${formatNumber(a)} ${m.groupValues[2]} ${formatNumber(b)} = ${formatNumber(res)}."
    }

    private fun formatNumber(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
}

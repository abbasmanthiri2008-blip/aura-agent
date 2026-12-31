package com.aura.agent.engine

import android.provider.Settings
import android.view.KeyEvent
import com.aura.agent.ai.HybridAiBrain
import com.aura.agent.data.LocalMemoryStore
import com.aura.agent.model.AgentSettings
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
        settings: AgentSettings,
        isOnline: Boolean
    ): AgentReply {
        val original = rawInput.trim()
        if (original.isEmpty()) {
            return AgentReply("நான் கேட்டுக்கொண்டிருக்கிறேன். என்ன செய்ய வேண்டும் என்று சொல்லுங்கள்.", "தயார்")
        }

        val preferTamil = settings.voiceLanguage != VoiceLanguage.ENGLISH_IN ||
            original.any { it in '\u0B80'..'\u0BFF' }

        val cleaned = original
            .replace(Regex("^(hey|hi|hello|ok|okay|ஹே|ஹாய்)\\s+(veera|vira|veeraa|aura|வீரா)[,.\\s]*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(please|can you|could you|would you)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { original }
        val lower = cleaned.lowercase(Locale.getDefault())

        // Step 1: Analyze — Check Security & Access Protocol (Human-in-the-Loop) FIRST!
        if (isSensitiveFinancialOrPersonalRequest(lower)) {
            val openMatch = Regex("^(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
            val appTarget = openMatch?.groupValues?.get(1)?.replace(Regex("\\s+app$"), "")?.trim()
            val detail = if (appTarget != null) {
                "\"$appTarget\" ஒரு வங்கி/கட்டண ஆப் ஆகும். உங்கள் தனிப்பட்ட மற்றும் நிதி பாதுகாப்பிற்காக இதைத் திறக்க உங்கள் அனுமதி தேவை."
            } else {
                "வங்கி, கட்டணம் அல்லது தனிப்பட்ட விவரங்கள் (OTP/Password/Personal Details) சம்பந்தப்பட்ட பணி என்பதால் உங்கள் தெளிவான அனுமதி இல்லாமல் நான் தானாகச் செயல்படுத்த மாட்டேன்."
            }
            return AgentReply(
                text = "பாதுகாப்பு சோதனை! இது வங்கி அல்லது தனிப்பட்ட விவரம் சம்பந்தப்பட்ட கோரிக்கை. உங்கள் அனுமதி இல்லாமல் நான் இதைச் செய்ய மாட்டேன். தொடரலாமா?",
                badge = "SECURITY GATE",
                reasoningTrace = "Analyze: Financial/Personal intent • Plan: Request approval • Verify: Human-in-the-Loop gate triggered",
                pendingSecurityAction = PendingSecurityAction(
                    category = "வங்கி / கட்டணம் / தனிப்பட்ட பாதுகாப்பு",
                    title = "அனுமதி தேவை: \"$cleaned\"",
                    detail = detail,
                    commandText = cleaned,
                    execute = {
                        if (appTarget != null) {
                            val launched = phone.launchAppByName(appTarget)
                            if (launched != null) "உங்கள் அனுமதியுடன் ${launched.label} திறக்கப்பட்டது."
                            else "\"$appTarget\" ஆப்பைக் கண்டுபிடிக்க முடியவில்லை."
                        } else {
                            "உங்கள் அனுமதி பதிவு செய்யப்பட்டது. பாதுகாப்புக் காரணங்களுக்காக, பணப் பரிவர்த்தனை மற்றும் OTP-ஐ நீங்களே நேரில் உறுதிப்படுத்தவும்."
                        }
                    }
                )
            )
        }

        // 2. Greetings / Identity
        if (lower in listOf("hi", "hello", "hey", "good morning", "good afternoon", "good evening", "yo", "வணக்கம்", "ஹாய்", "ஹலோ")) {
            return AgentReply(
                text = if (preferTamil) {
                    "வணக்கம்! நான் வீரா, உங்கள் தனிப்பட்ட AI உதவியாளர். ஆழமான தமிழ் ஆண் குரலில் உங்களோடு வீடியோ காலில் பேசத் தயாராக இருக்கிறேன். ஆப்ஸ் திறக்க, படிப்பு சந்தேகங்கள் கேட்க, வீடியோ ஐடியாக்கள் பெற, அல்லது இணையத்தில் தேட எதுவாக இருந்தாலும் சொல்லுங்கள்!"
                } else {
                    "Vanakkam! I'm VEERA, your personal AI companion. I'm ready on video call to control apps, search the web, help with studies, or brainstorm video ideas."
                },
                badge = "வீரா ONLINE",
                reasoningTrace = "Analyze: Greeting • Plan: Introduce VEERA persona • Verify: Safe conversational reply"
            )
        }

        if (lower.contains("who are you") || lower.contains("what is your name") || lower.contains("உன் பெயர்") || lower.contains("நீ யார்") || lower == "help") {
            return AgentReply(
                text = "என் பெயர் வீரா! ஆன்லைனில் Gemini AI & நேரடி வெப் சர்ச், ஆஃப்லைனில் Ollama லோக்கல் மாடல் ஆகிய இரண்டையும் இணைத்துச் செயல்படுவேன். வங்கி மற்றும் தனிப்பட்ட விவரங்களுக்கு எப்போதும் உங்கள் அனுமதி கேட்டுத்தான் செய்வேன்.",
                badge = "வீரா PERSONA",
                reasoningTrace = "Analyze: Identity query • Plan: Explain hybrid capabilities & security protocol"
            )
        }

        // 3. Time / Date / Device status
        if ((Regex("\\b(time|what's the time|tell me the time)\\b").containsMatchIn(lower) || lower.contains("நேரம்")) && !lower.contains("timer")) {
            return AgentReply(phone.getCurrentTimeText(), "CLOCK", "Analyze: Clock query • Plan: Read local system time • Verify: Safe", isPhoneAction = true)
        }
        if (Regex("\\b(date|what day is it|today's date)\\b").containsMatchIn(lower) || lower.contains("தேதி")) {
            return AgentReply(phone.getCurrentDateText(), "DATE", "Analyze: Date query • Plan: Read local calendar • Verify: Safe", isPhoneAction = true)
        }
        if (lower.contains("battery") || lower.contains("பேட்டரி")) {
            return AgentReply(phone.getBatteryStatus(), "DEVICE", "Analyze: Battery query • Plan: Query BatteryManager • Verify: Safe", isPhoneAction = true)
        }
        if (lower.contains("storage") || lower.contains("free space")) {
            return AgentReply(phone.getStorageStatus(), "DEVICE", "Analyze: Storage query • Plan: StatFs check • Verify: Safe", isPhoneAction = true)
        }
        if (lower.contains("internet") || lower.contains("network status") || lower.contains("am i online") || lower == "wifi status") {
            return AgentReply(phone.getNetworkStatus(), "NETWORK", "Analyze: Connectivity query • Plan: Check NetworkCapabilities", isPhoneAction = true)
        }

        // 4. Flashlight / Torch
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
                        if (isOn) "டார்ச் லைட் ஆன் செய்யப்பட்டது." else "டார்ச் லைட் ஆஃப் செய்யப்பட்டது.",
                        "FLASHLIGHT",
                        "Analyze: Hardware torch • Plan: Toggle CameraManager • Verify: Safe",
                        isPhoneAction = true
                    )
                },
                onFailure = { err -> AgentReply(err.message ?: "டார்ச் கட்டுப்படுத்த முடியவில்லை.", "ERROR") }
            )
        }

        // 5. Volume & Ringer / Media
        val volumePercentMatch = Regex("volume\\s+(?:to\\s+)?(\\d{1,3})\\s*%?").find(lower)
        if (volumePercentMatch != null) {
            val pct = volumePercentMatch.groupValues[1].toIntOrNull() ?: 50
            return AgentReply(phone.setMediaVolumePercent(pct), "AUDIO", "Analyze: Volume percent • Plan: AudioManager set", isPhoneAction = true)
        }
        if (lower.contains("volume up") || lower.contains("increase volume") || lower.contains("louder")) {
            return AgentReply(phone.adjustMediaVolume(2), "AUDIO", "Analyze: Volume up • Plan: Raise stream", isPhoneAction = true)
        }
        if (lower.contains("volume down") || lower.contains("decrease volume") || lower.contains("quieter")) {
            return AgentReply(phone.adjustMediaVolume(-2), "AUDIO", "Analyze: Volume down • Plan: Lower stream", isPhoneAction = true)
        }
        if (lower == "mute" || lower.contains("mute phone") || lower.contains("silent mode") || lower.contains("vibrate mode")) {
            return AgentReply(phone.setRingerMute(true), "AUDIO", isPhoneAction = true)
        }
        if (lower == "unmute" || lower.contains("unmute phone") || lower.contains("sound on")) {
            return AgentReply(phone.setRingerMute(false), "AUDIO", isPhoneAction = true)
        }
        if (lower.contains("pause music") || lower.contains("resume music") || lower == "pause" || lower == "resume") {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            return AgentReply("இசை play/pause மாற்றப்பட்டது.", "MEDIA", isPhoneAction = true)
        }
        if (lower.contains("next song") || lower.contains("next track") || lower.contains("skip song")) {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            return AgentReply("அடுத்த பாடலுக்கு மாற்றப்பட்டது.", "MEDIA", isPhoneAction = true)
        }
        if (lower.contains("previous song") || lower.contains("previous track")) {
            phone.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            return AgentReply("முந்தைய பாடலுக்கு மாற்றப்பட்டது.", "MEDIA", isPhoneAction = true)
        }

        // 6. Accessibility Screen Control & Global Navigation
        handleAccessibilityCommand(cleaned, lower)?.let { return it }

        // 7. Notifications (Human-in-the-loop safety check for reading personal notifications!)
        if (lower.contains("clear notifications") || lower.contains("dismiss notifications")) {
            val listener = AuraNotificationListener.instance
                ?: return AgentReply(
                    "Notification-களைக் கட்டுப்படுத்த Control tab-இல் வீரா Notification Reader-ஐ ஆன் செய்யுங்கள்.",
                    "PERMISSION",
                    actionHint = "open_notification_settings"
                )
            listener.clearAll()
            return AgentReply("அனைத்து notifications-உம் நீக்கப்பட்டது.", "NOTIFICATIONS", isPhoneAction = true)
        }
        if (lower.contains("read notification") || lower.contains("my notification") || lower.contains("any new message") || lower == "notifications") {
            val listener = AuraNotificationListener.instance
                ?: return AgentReply(
                    "Notification-களைப் படிக்க Control tab-இல் வீரா Notification Reader-ஐ ஆன் செய்யுங்கள்.",
                    "PERMISSION",
                    actionHint = "open_notification_settings"
                )
            return AgentReply(
                text = "உங்கள் notifications-இல் தனிப்பட்ட செய்திகள் மற்றும் OTP இருக்கலாம். அவற்றை வாசிக்க அனுமதி தருகிறீர்களா?",
                badge = "SECURITY GATE",
                reasoningTrace = "Analyze: Personal data access • Plan: Require confirmation • Verify: Human-in-the-Loop",
                pendingSecurityAction = PendingSecurityAction(
                    category = "தனிப்பட்ட தகவல்கள் (Personal Notifications)",
                    title = "Notifications-ஐ வாசிக்கவா?",
                    detail = "உங்கள் போனில் வந்துள்ள சமீபத்திய messages மற்றும் notifications-ஐ வாசிக்க அனுமதி தேவை.",
                    commandText = cleaned,
                    execute = {
                        listener.refreshNotifications()
                        val items = AuraNotificationListener.recentNotifications.value
                        if (items.isEmpty()) "தற்போது புதிய notifications எதுவும் இல்லை."
                        else {
                            val spoken = items.take(5).joinToString(" ") { n ->
                                val content = listOf(n.title, n.text).filter { it.isNotBlank() }.joinToString(": ")
                                "${n.appName} இல் இருந்து: $content."
                            }
                            "உங்கள் சமீபத்திய notifications: $spoken"
                        }
                    }
                )
            )
        }

        // 8. Notes & Memory (local on-device)
        val rememberMatch = Regex("^(?:remember(?:\\s+that)?|add note|save note|note down|take a note|நினைவில் கொள்)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (rememberMatch != null) {
            val noteText = rememberMatch.groupValues[1].trim()
            memoryStore.addNote(noteText)
            return AgentReply("சரி, நினைவில் சேமித்துக் கொண்டேன்: \"$noteText\".", "MEMORY", "Analyze: Save note • Plan: Local storage • Verify: Private on-device")
        }
        if (lower.contains("clear notes") || lower.contains("delete all notes") || lower.contains("forget notes")) {
            memoryStore.clearNotes()
            return AgentReply("சேமிக்கப்பட்ட அனைத்து குறிப்புகளும் நீக்கப்பட்டன.", "MEMORY")
        }
        if (lower.contains("show notes") || lower.contains("my notes") || lower.contains("what did i ask you to remember") || lower.contains("read notes")) {
            val notes = memoryStore.getNotes()
            return if (notes.isEmpty()) {
                AgentReply("இன்னும் குறிப்புகள் எதுவும் இல்லை. \"remember buy milk\" என்று சொல்லிச் சேமிக்கலாம்.", "MEMORY")
            } else {
                val listText = notes.take(6).mapIndexed { i, n -> "${i + 1}. ${n.content}" }.joinToString("\n")
                AgentReply("உங்கள் சேமித்த குறிப்புகள்:\n$listText", "MEMORY")
            }
        }

        // 9. Alarms & Timers
        handleAlarmOrTimer(lower)?.let { return it }

        // 10. Calls / SMS / WhatsApp — ALWAYS Human-in-the-Loop Confirmation!
        handleCommunicationWithApproval(cleaned, lower)?.let { return it }

        // 11. Maps & YouTube
        val mapsMatch = Regex("^(?:navigate to|directions to|take me to|find on maps|map of)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (mapsMatch != null) {
            val place = mapsMatch.groupValues[1].trim()
            val ok = phone.openMapsSearch(place)
            return AgentReply(
                if (ok) "$place இடத்திற்கு Maps திறக்கிறேன்." else "Maps திறக்க முடியவில்லை.",
                "MAPS",
                isPhoneAction = true
            )
        }
        val ytMatch = Regex("^(?:play|youtube|search youtube for)\\s+(.+?)(?:\\s+on youtube)?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (ytMatch != null && (lower.contains("youtube") || lower.startsWith("play "))) {
            val song = ytMatch.groupValues[1].trim()
            phone.openYouTubeSearch(song)
            return AgentReply("YouTube-இல் \"$song\" தேடுகிறேன்.", "YOUTUBE", isPhoneAction = true)
        }

        // 12. Calculator
        evaluateQuickMath(lower)?.let {
            return AgentReply(it, "CALC", "Analyze: Arithmetic • Plan: Compute locally • Verify: Exact")
        }

        // 13. Weather (Open-Meteo verified free API)
        if (lower.contains("weather") || lower.contains("temperature") || lower.contains("forecast") || lower.contains("வானிலை")) {
            val cityMatch = Regex("(?:in|at|for)\\s+([a-zA-Z\\s]{2,40})$").find(lower)
            val city = cityMatch?.groupValues?.get(1)?.trim() ?: settings.defaultCity
            val resp = searchService.getWeather(city, preferTamil)
            return AgentReply(
                resp.summary,
                resp.sourceLabel,
                "Analyze: Weather query • Plan: Fetch Open-Meteo • Verify: Live API",
                searchResults = resp.results
            )
        }

        // 14. Open / Launch Installed Apps (non-financial — financial apps already caught at step 1!)
        val openMatch = Regex("^(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (openMatch != null) {
            val targetApp = openMatch.groupValues[1].replace(Regex("\\s+app$"), "").trim()
            if (targetApp.equals("notification settings", true)) {
                phone.openSettingsScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                return AgentReply("Notification Access அமைப்புகளைத் திறக்கிறேன்.", "SETTINGS", isPhoneAction = true)
            }
            if (targetApp.equals("accessibility settings", true)) {
                phone.openSettingsScreen(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                return AgentReply("Accessibility அமைப்புகளைத் திறக்கிறேன்.", "SETTINGS", isPhoneAction = true)
            }
            if (targetApp.startsWith("www.") || targetApp.contains(".com") || targetApp.contains(".org")) {
                phone.openUrl(targetApp)
                return AgentReply("$targetApp இணையதளத்தைத் திறக்கிறேன்.", "BROWSER", isPhoneAction = true)
            }
            val launched = phone.launchAppByName(targetApp)
            return if (launched != null) {
                AgentReply(
                    "${launched.label} திறக்கிறேன்.",
                    "APP LAUNCH",
                    "Analyze: App launch • Plan: Resolve PackageManager intent • Verify: Non-financial app",
                    isPhoneAction = true
                )
            } else {
                AgentReply("\"$targetApp\" ஆப் போனில் கிடைக்கவில்லை. Apps tab-இல் பாருங்கள்.", "APP")
            }
        }

        // 15. HYBRID AI + MULTI-ENGINE WEB SEARCH (Online Gemini + Web Search / Offline Ollama / Free Fallback)
        val searchMatch = Regex("^(?:search(?: the web)?(?: for)?|google|look up|find info(?:rmation)? (?:on|about)|web search|தேடு)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        val query = searchMatch?.groupValues?.get(1)?.trim() ?: cleaned

        val webResponse = if (isOnline) {
            searchService.searchWeb(query, preferTamil)
        } else {
            null
        }
        val webResults = webResponse?.results.orEmpty()

        // Try Hybrid AI Brain (Gemini when online + key set, else local Ollama!)
        val brainReply = hybridBrain.generateReply(
            userPrompt = query,
            webContext = webResults,
            settings = settings,
            isOnline = isOnline
        )

        if (brainReply != null && brainReply.ok) {
            return AgentReply(
                text = brainReply.text,
                badge = brainReply.modelLabel,
                reasoningTrace = "Analyze: Knowledge/Creative request • Plan: Hybrid AI (${brainReply.modelLabel}) + ${webResults.size} web sources • Verify: Grounded",
                searchResults = webResults
            )
        }

        // Built-in free video creation partner fallback when no Gemini/Ollama configured
        if (isVideoCreationQuery(lower)) {
            return AgentReply(
                text = buildOfflineVideoIdeaReply(query),
                badge = "CREATIVE PARTNER",
                reasoningTrace = "Analyze: Video creation query • Plan: Structured Tamil script template • Adapt: Add Gemini/Ollama key for unlimited custom scripts",
                searchResults = webResults
            )
        }

        // Final free verified web search reply
        if (webResponse != null) {
            return AgentReply(
                text = webResponse.summary,
                badge = webResponse.sourceLabel,
                reasoningTrace = "Analyze: Web search • Plan: Google News/Wikipedia/Bing RSS • Verify: ${webResults.size} results",
                searchResults = webResults
            )
        }

        return AgentReply(
            text = "தற்போது இணையமும் உள்ளூர் Ollama மாடலும் இணைக்கப்படவில்லை. Control tab-இல் Gemini API key அல்லது Ollama URL சேர்த்தால் ஆஃப்லைனிலும் முழுமையாகப் பேசலாம்.",
            badge = "OFFLINE",
            reasoningTrace = "Analyze: Offline • Adapt: Prompt user to enable Ollama or reconnect internet"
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

    private fun isVideoCreationQuery(lower: String): Boolean {
        return listOf("video idea", "youtube idea", "reels", "shorts", "script", "வீடியோ", "ஸ்கிரிப்ட்", "ஐடியா").any { lower.contains(it) }
    }

    private fun buildOfflineVideoIdeaReply(query: String): String {
        return "உங்கள் \"$query\" வீடியோவுக்கான சிறந்த 3-படி அமைப்பு: முதலில் முதல் 3 வினாடிகளில் ஒரு ஆச்சரியமான கேள்வி (Hook) கேளுங்கள். அடுத்த 30 வினாடிகளில் 3 முக்கியப் பயனுள்ள தகவல்களை வேகமாகச் சொல்லுங்கள். இறுதியில் பார்வையாளர்களிடம் கருத்துக் கேட்டு Subscribe செய்யச் சொல்லுங்கள். முழுமையான script-க்கு Control tab-இல் Gemini API key அல்லது Ollama சேர்க்கலாம்."
    }

    private fun handleAccessibilityCommand(cleaned: String, lower: String): AgentReply? {
        val service = AuraAccessibilityService.instance

        fun needsAccessibility(): AgentReply = AgentReply(
            "திரை மற்றும் மற்ற ஆப்ஸ்களைக் கட்டுப்படுத்த Control tab-இல் \"வீரா Phone Control\" Accessibility-ஐ ஆன் செய்யுங்கள்.",
            "PERMISSION",
            actionHint = "open_accessibility_settings"
        )

        when {
            lower == "go home" || lower == "home screen" || lower == "press home" -> {
                service ?: return needsAccessibility()
                service.performGlobal("home")
                return AgentReply("Home திரைக்குச் சென்றேன்.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower == "go back" || lower == "press back" || lower == "back" -> {
                service ?: return needsAccessibility()
                service.performGlobal("back")
                return AgentReply("பின்னால் சென்றேன்.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("recents") || lower.contains("recent apps") -> {
                service ?: return needsAccessibility()
                service.performGlobal("recents")
                return AgentReply("Recent apps திறந்தேன்.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("open notifications") || lower.contains("notification shade") -> {
                service ?: return needsAccessibility()
                service.performGlobal("notifications")
                return AgentReply("Notifications பகுதியைத் திறந்தேன்.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("quick settings") -> {
                service ?: return needsAccessibility()
                service.performGlobal("quick_settings")
                return AgentReply("Quick settings திறந்தேன்.", "PHONE CONTROL", isPhoneAction = true)
            }
            lower.contains("take screenshot") || lower == "screenshot" || lower.contains("capture screen") -> {
                service ?: return needsAccessibility()
                val ok = service.performGlobal("screenshot")
                return AgentReply(
                    if (ok) "Screenshot எடுக்கப்பட்டது." else "Screenshot-க்கு Android 9 அல்லது அதற்கு மேல் தேவை.",
                    "PHONE CONTROL",
                    isPhoneAction = true
                )
            }
            lower.contains("lock screen") || lower == "lock phone" || lower == "lock my phone" -> {
                service ?: return needsAccessibility()
                val ok = service.performGlobal("lock")
                return AgentReply(
                    if (ok) "போன் திரையைப் பூட்டுகிறேன்." else "Lock screen-க்கு Android 9+ தேவை.",
                    "PHONE CONTROL",
                    isPhoneAction = true
                )
            }
            lower.contains("read screen") || lower.contains("what's on my screen") || lower.contains("read my screen") -> {
                service ?: return needsAccessibility()
                val items = service.readScreenText(18)
                return if (items.isEmpty()) {
                    AgentReply("தற்போதைய திரையில் வாசிக்கக்கூடிய எழுத்துக்கள் கிடைக்கவில்லை.", "SCREEN")
                } else {
                    AgentReply("திரையில் இருப்பவை: ${items.joinToString(", ")}.", "SCREEN", isPhoneAction = true)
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
                return AgentReply(if (ok) "$dir பக்கமாக scroll செய்தேன்." else "Scroll செய்ய முடியவில்லை.", "GESTURE", isPhoneAction = true)
            }
        }

        val tapMatch = Regex("^(?:tap|click|press|select)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (tapMatch != null) {
            service ?: return needsAccessibility()
            val label = tapMatch.groupValues[1].trim()
            val ok = service.clickNodeByText(label)
            return AgentReply(
                if (ok) "\"$label\" தட்டப்பட்டது." else "திரையில் \"$label\" கிடைக்கவில்லை.",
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
                if (ok) "\"$text\" என்று தட்டச்சு செய்தேன்." else "முதலில் ஒரு input box-ஐத் தட்டி விட்டுச் சொல்லுங்கள்.",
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
            val ok = phone.setTimer(seconds, "வீரா Timer")
            return AgentReply(if (ok) "$amount $unit டைமர் வைத்தேன்." else "Clock ஆப் திறக்க முடியவில்லை.", "TIMER", isPhoneAction = true)
        }

        val alarmMatch = Regex("alarm(?:\\s+for|\\s+at)?\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?").find(lower)
        if (alarmMatch != null) {
            var hour = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val minute = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            val ampm = alarmMatch.groupValues[3]
            if (ampm.startsWith("p") && hour < 12) hour += 12
            if (ampm.startsWith("a") && hour == 12) hour = 0
            val ok = phone.setAlarm(hour, minute, "வீரா Alarm")
            val displayMin = minute.toString().padStart(2, '0')
            return AgentReply(if (ok) "$hour:$displayMin மணிக்கு அலாரம் வைக்கிறேன்." else "Clock ஆப் திறக்க முடியவில்லை.", "ALARM", isPhoneAction = true)
        }
        return null
    }

    private fun handleCommunicationWithApproval(cleaned: String, lower: String): AgentReply? {
        val callMatch = Regex("^(?:call|dial|phone)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (callMatch != null) {
            val target = callMatch.groupValues[1].trim()
            return AgentReply(
                text = "$target-க்கு போன் அழைப்பு (Call) செய்யட்டுமா? உறுதிப்படுத்தவும்.",
                badge = "SECURITY GATE",
                reasoningTrace = "Analyze: Outbound call • Plan: Confirm recipient • Verify: Human-in-the-Loop",
                pendingSecurityAction = PendingSecurityAction(
                    category = "தொலைபேசி அழைப்பு (Phone Call)",
                    title = "$target-ஐ அழைக்கவா?",
                    detail = "உங்கள் அனுமதியுடன் $target எண்ணிற்கு அழைப்பு மேற்கொள்ளப்படும்.",
                    commandText = cleaned,
                    execute = {
                        val digitsOnly = target.replace(Regex("[^0-9+*#]"), "")
                        if (digitsOnly.length >= 3 && digitsOnly.count { it.isDigit() } >= 3) {
                            phone.dialOrCall(digitsOnly)
                            "$target எண்ணிற்கு அழைப்பு விடுக்கிறேன்."
                        } else {
                            val contact = phone.lookupContactNumber(target)
                            if (contact != null) {
                                phone.dialOrCall(contact.second)
                                "${contact.first} அவர்களுக்கு அழைப்பு விடுக்கிறேன்."
                            } else {
                                "உங்கள் contacts-இல் \"$target\" கிடைக்கவில்லை."
                            }
                        }
                    }
                )
            )
        }

        val waMatch = Regex("^(?:whatsapp|send whatsapp to)\\s+([^:,]+?)(?:\\s+(?:saying|message|text|:)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (waMatch != null) {
            val target = waMatch.groupValues[1].trim()
            val message = waMatch.groupValues[2].trim().ifEmpty { "வணக்கம்!" }
            return AgentReply(
                text = "$target-க்கு WhatsApp செய்தி அனுப்பத் தயாராக உள்ளேன். உறுதிப்படுத்தவும்.",
                badge = "SECURITY GATE",
                reasoningTrace = "Analyze: WhatsApp message • Plan: Draft message • Verify: User confirmation required",
                pendingSecurityAction = PendingSecurityAction(
                    category = "WhatsApp செய்தி",
                    title = "$target-க்கு செய்தி தயாரிக்கவா?",
                    detail = "செய்தி: \"$message\"",
                    commandText = cleaned,
                    execute = {
                        val digits = target.filter { it.isDigit() }
                        val number = if (digits.length >= 8) digits else phone.lookupContactNumber(target)?.second
                        phone.openWhatsAppMessage(number, message)
                        "$target-க்காக WhatsApp செய்தி திறக்கப்பட்டது."
                    }
                )
            )
        }

        val smsMatch = Regex("^(?:text|sms|message)\\s+([^:,]+?)(?:\\s+(?:saying|that|:)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (smsMatch != null && !lower.contains("message me")) {
            val target = smsMatch.groupValues[1].trim()
            val body = smsMatch.groupValues[2].trim()
            return AgentReply(
                text = "$target-க்கு SMS அனுப்பத் தயாராக உள்ளேன். உறுதிப்படுத்தவும்.",
                badge = "SECURITY GATE",
                reasoningTrace = "Analyze: SMS draft • Plan: Confirm recipient • Verify: User approval required",
                pendingSecurityAction = PendingSecurityAction(
                    category = "SMS செய்தி",
                    title = "$target-க்கு SMS திறக்கவா?",
                    detail = "செய்தி: \"$body\"",
                    commandText = cleaned,
                    execute = {
                        val contact = phone.lookupContactNumber(target)
                        val number = contact?.second ?: target.filter { it.isDigit() }
                        if (number.isNotEmpty()) {
                            phone.sendSms(number, body)
                            "${contact?.first ?: target}-க்காக SMS திறக்கப்பட்டது."
                        } else {
                            "\"$target\" எண்ணைக் கண்டுபிடிக்க முடியவில்லை."
                        }
                    }
                )
            )
        }

        return null
    }

    private fun evaluateQuickMath(lower: String): String? {
        val pctMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*of\\s*(\\d+(?:\\.\\d+)?)").find(lower)
        if (pctMatch != null) {
            val p = pctMatch.groupValues[1].toDoubleOrNull() ?: return null
            val total = pctMatch.groupValues[2].toDoubleOrNull() ?: return null
            val ans = (p / 100.0) * total
            return "$total-இன் $p% என்பது ${formatNumber(ans)}."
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
            "/" -> if (b == 0.0) return "பூஜ்ஜியத்தால் வகுக்க முடியாது." else a / b
            else -> return null
        }
        return "${formatNumber(a)} $op ${formatNumber(b)} = ${formatNumber(result)}."
    }

    private fun formatNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toLong().toString()
        else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }
}

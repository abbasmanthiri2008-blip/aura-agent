package com.aura.agent.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.aura.agent.model.VoiceLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class VoiceEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onRecognizedText: (String) -> Unit,
    private val onSpeechFinished: () -> Unit,
    private val onVoiceError: (String) -> Unit
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lipSyncJob: Job? = null
    private var restartRunnable: Runnable? = null

    private var keepListeningInCall = false
    private var isMicMuted = false
    private var busyRetryCount = 0

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private var speechRate = 1.0f
    private var speechPitch = 1.05f
    private var voiceLanguage: VoiceLanguage = VoiceLanguage.AUTO

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            applyTtsLocale(preferTamil = voiceLanguage == VoiceLanguage.TAMIL_IN)
            tts?.setSpeechRate(speechRate)
            tts?.setPitch(speechPitch)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    startLipSyncPulse()
                }

                override fun onDone(utteranceId: String?) {
                    stopLipSyncPulse()
                    _isSpeaking.value = false
                    mainHandler.post { onSpeechFinished() }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    stopLipSyncPulse()
                    _isSpeaking.value = false
                    mainHandler.post { onSpeechFinished() }
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    _audioLevel.value = Random.nextFloat() * 0.45f + 0.55f
                }
            })
        }
    }

    private fun applyTtsLocale(preferTamil: Boolean) {
        val engine = tts ?: return
        val candidates = if (preferTamil) {
            listOf(Locale("ta", "IN"), Locale("en", "IN"), Locale.US)
        } else {
            listOf(Locale("en", "IN"), Locale.getDefault(), Locale.US)
        }
        for (loc in candidates) {
            val res = engine.setLanguage(loc)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                return
            }
        }
    }

    fun updateVoiceTuning(rate: Float, pitch: Float, language: VoiceLanguage) {
        speechRate = rate.coerceIn(0.6f, 1.8f)
        speechPitch = pitch.coerceIn(0.6f, 1.6f)
        voiceLanguage = language
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
        if (ttsReady) {
            applyTtsLocale(preferTamil = language == VoiceLanguage.TAMIL_IN)
        }
    }

    fun setCallLoopMode(active: Boolean, muted: Boolean) {
        keepListeningInCall = active
        isMicMuted = muted
        if (!active || muted) {
            cancelScheduledRestart()
            stopListeningInternal()
        }
    }

    fun startListening(force: Boolean = false) {
        mainHandler.post {
            if (!force && (isMicMuted || _isSpeaking.value)) return@post
            cancelScheduledRestart()
            stopSpeaking()
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onVoiceError("Speech recognition service is not available on this device.")
                return@post
            }
            if (_isListening.value) return@post

            ensureRecognizer()
            _partialText.value = ""

            val langCode = when (voiceLanguage) {
                VoiceLanguage.TAMIL_IN -> "ta-IN"
                VoiceLanguage.ENGLISH_IN -> "en-IN"
                VoiceLanguage.AUTO -> Locale.getDefault().toLanguageTag()
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langCode)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langCode)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            try {
                speechRecognizer?.startListening(intent)
                _isListening.value = true
                busyRetryCount = 0
            } catch (e: Exception) {
                _isListening.value = false
                if (keepListeningInCall && !isMicMuted) {
                    scheduleRestart(700L)
                } else {
                    onVoiceError("Could not start microphone: ${e.message ?: "unknown error"}")
                }
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            cancelScheduledRestart()
            stopListeningInternal()
        }
    }

    private fun stopListeningInternal() {
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        _isListening.value = false
        _audioLevel.value = 0f
        _partialText.value = ""
    }

    private fun recreateRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun scheduleRestart(delayMs: Long) {
        cancelScheduledRestart()
        val runnable = Runnable {
            if (keepListeningInCall && !isMicMuted && !_isSpeaking.value) {
                startListening()
            }
        }
        restartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelScheduledRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    fun speak(text: String) {
        val cleaned = text.replace(Regex("[*_`#]+"), "").take(900).trim()
        // Never listen while speaking to avoid echo loop
        mainHandler.post {
            cancelScheduledRestart()
            stopListeningInternal()
        }
        if (cleaned.isEmpty() || !ttsReady) {
            mainHandler.post { onSpeechFinished() }
            return
        }
        val containsTamil = cleaned.any { it in '\u0B80'..'\u0BFF' }
        applyTtsLocale(preferTamil = containsTamil || voiceLanguage == VoiceLanguage.TAMIL_IN)
        mainHandler.post {
            val id = UUID.randomUUID().toString()
            tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    fun stopSpeaking() {
        stopLipSyncPulse()
        tts?.stop()
        _isSpeaking.value = false
    }

    private fun startLipSyncPulse() {
        lipSyncJob?.cancel()
        lipSyncJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val target = Random.nextFloat() * 0.6f + 0.35f
                _audioLevel.value = target
                delay(85L)
                _audioLevel.value = target * 0.5f
                delay(65L)
            }
        }
    }

    private fun stopLipSyncPulse() {
        lipSyncJob?.cancel()
        lipSyncJob = null
        _audioLevel.value = 0f
    }

    private fun ensureRecognizer() {
        if (speechRecognizer != null) return
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _audioLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                    _audioLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _audioLevel.value = 0f
                    _partialText.value = ""

                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            // Silence during an active video call: silently keep listening
                            if (keepListeningInCall && !isMicMuted && !_isSpeaking.value) {
                                scheduleRestart(380L)
                            }
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                            if (keepListeningInCall && !isMicMuted && !_isSpeaking.value && busyRetryCount < 4) {
                                busyRetryCount++
                                recreateRecognizer()
                                scheduleRestart(550L)
                            }
                        }
                        SpeechRecognizer.ERROR_CLIENT -> {
                            // Usually caused by intentional cancel()
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            onVoiceError("Microphone permission is required for voice calls.")
                        }
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                            if (voiceLanguage == VoiceLanguage.TAMIL_IN) {
                                onVoiceError("Tamil voice pack is missing on this phone. Switching to Auto language.")
                                voiceLanguage = VoiceLanguage.AUTO
                                if (keepListeningInCall && !isMicMuted) scheduleRestart(600L)
                            }
                        }
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            if (keepListeningInCall && !isMicMuted) {
                                scheduleRestart(1200L)
                            } else {
                                onVoiceError("Speech service had a network timeout. Retrying when you speak.")
                            }
                        }
                        else -> {
                            if (keepListeningInCall && !isMicMuted) {
                                scheduleRestart(900L)
                            } else {
                                onVoiceError("Voice input error ($error).")
                            }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _audioLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val finalText = matches?.firstOrNull()?.trim().orEmpty()
                    _partialText.value = ""
                    if (finalText.isNotEmpty()) {
                        onRecognizedText(finalText)
                    } else if (keepListeningInCall && !isMicMuted && !_isSpeaking.value) {
                        scheduleRestart(380L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    _partialText.value = list?.firstOrNull().orEmpty()
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    fun release() {
        keepListeningInCall = false
        cancelScheduledRestart()
        stopListeningInternal()
        stopSpeaking()
        recreateRecognizer()
        tts?.shutdown()
        tts = null
    }
}

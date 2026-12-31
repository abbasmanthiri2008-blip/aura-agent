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

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val localeResult = engine.setLanguage(Locale.getDefault())
            if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                localeResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                engine.setLanguage(Locale.US)
            }
            engine.setSpeechRate(speechRate)
            engine.setPitch(speechPitch)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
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
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    _audioLevel.value = Random.nextFloat() * 0.45f + 0.55f
                }
            })
            ttsReady = true
        }
    }

    fun updateVoiceTuning(rate: Float, pitch: Float) {
        speechRate = rate.coerceIn(0.6f, 1.8f)
        speechPitch = pitch.coerceIn(0.6f, 1.6f)
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
    }

    fun startListening() {
        mainHandler.post {
            stopSpeaking()
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onVoiceError("Speech recognition service is not available on this device.")
                return@post
            }
            ensureRecognizer()
            _partialText.value = ""
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            try {
                speechRecognizer?.startListening(intent)
                _isListening.value = true
            } catch (e: Exception) {
                _isListening.value = false
                onVoiceError("Could not start microphone: ${e.message ?: "unknown error"}")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _audioLevel.value = 0f
            _partialText.value = ""
        }
    }

    fun speak(text: String) {
        val cleaned = text.replace(Regex("[*_`#]+"), "").take(1000).trim()
        if (cleaned.isEmpty() || !ttsReady) {
            if (!ttsReady) mainHandler.post { onSpeechFinished() }
            return
        }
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
                delay(90L)
                _audioLevel.value = target * 0.55f
                delay(70L)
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
                    if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT &&
                        error != SpeechRecognizer.ERROR_CLIENT
                    ) {
                        val reason = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                            SpeechRecognizer.ERROR_NETWORK -> "Network error during speech recognition."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy."
                            else -> "Voice input error ($error)."
                        }
                        onVoiceError(reason)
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
        stopListening()
        stopSpeaking()
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.shutdown()
        tts = null
    }
}

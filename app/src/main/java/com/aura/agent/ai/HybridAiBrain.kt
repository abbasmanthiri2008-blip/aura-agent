package com.aura.agent.ai

import android.util.Base64
import com.aura.agent.engine.VeeraMasterPrompt
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.ChatMessage
import com.aura.agent.model.CloudAiModel
import com.aura.agent.model.GeminiVoice
import com.aura.agent.model.MessageSender
import com.aura.agent.model.SearchResultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class BrainReply(
    val text: String,
    val modelLabel: String,
    val ok: Boolean,
    val errorDetail: String? = null
)

class HybridAiBrain {

    private val interactionsUrl = "https://generativelanguage.googleapis.com/v1beta/interactions"
    private val defaultTtsModel = "gemini-3.8-flash-lite-tts"

    suspend fun generateReply(
        userPrompt: String,
        history: List<ChatMessage>,
        webContext: List<SearchResultItem>,
        settings: AgentSettings,
        isOnline: Boolean
    ): BrainReply = withContext(Dispatchers.IO) {
        val systemInstruction = settings.customMasterPrompt.trim()
            .ifEmpty { VeeraMasterPrompt.DEFAULT_SYSTEM_INSTRUCTION }

        val contextBlock = if (webContext.isNotEmpty()) {
            val joined = webContext.take(4).joinToString("\n") {
                "- ${it.title}: ${it.snippet}"
            }
            "\n\n[நேரடி இணையத் தகவல்கள்]:\n$joined"
        } else {
            ""
        }

        // Format compact recent conversation history so model ONLY responds to current intent in context
        val recentTurns = history
            .filter { it.sender == MessageSender.USER || it.sender == MessageSender.VEERA }
            .takeLast(8)
        val historyBlock = if (recentTurns.isNotEmpty()) {
            recentTurns.joinToString("\n") { msg ->
                val who = if (msg.sender == MessageSender.USER) "User" else "VEERA"
                "$who: ${msg.text.take(260)}"
            } + "\n"
        } else {
            ""
        }

        val fullPrompt = "${historyBlock}User: $userPrompt$contextBlock\nVEERA:"
        val errors = mutableListOf<String>()

        // 1. Online Cloud AI (User-selected Gemma 4 / Gemini Helium)
        if (isOnline && settings.geminiApiKey.isNotBlank()) {
            val primaryModel = settings.cloudModel.id
            val modelCandidates = listOf(primaryModel, CloudAiModel.GEMINI_HELIUM.id, CloudAiModel.GEMMA_4_26B.id).distinct()
            for (modelId in modelCandidates) {
                val res = callGeminiInteractions(
                    apiKey = settings.geminiApiKey.trim(),
                    modelId = modelId,
                    systemInstruction = systemInstruction,
                    input = fullPrompt
                )
                if (res.ok) return@withContext res
                errors.add("$modelId: ${res.errorDetail ?: res.text}")
            }
        }

        // 2. Local Offline AI (Ollama — e.g. gemma3:4b, gemma3:1b, llama3.2)
        if (settings.ollamaUrl.isNotBlank()) {
            val ollamaRes = callOllama(
                baseUrl = settings.ollamaUrl.trim(),
                model = settings.ollamaModel.trim().ifEmpty { "gemma3:4b" },
                systemInstruction = systemInstruction,
                history = recentTurns,
                latestPrompt = "$userPrompt$contextBlock"
            )
            if (ollamaRes.ok) return@withContext ollamaRes
            errors.add("Ollama: ${ollamaRes.errorDetail ?: ollamaRes.text}")
        }

        BrainReply(
            text = "",
            modelLabel = "NONE",
            ok = false,
            errorDetail = errors.joinToString(" | ").ifBlank { "No AI key or local Ollama server configured." }
        )
    }

    suspend fun synthesizeGeminiSpeech(
        text: String,
        apiKey: String,
        voice: GeminiVoice
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || text.isBlank()) return@withContext null
        val cleaned = text.replace(Regex("[*_`#]+"), "").take(600).trim()
        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("model", defaultTtsModel)
                put("input", cleaned)
                put("response_format", JSONObject().apply { put("type", "audio") })
                put("generation_config", JSONObject().apply {
                    put("speech_config", JSONArray().apply {
                        put(JSONObject().apply { put("voice", voice.id) })
                    })
                })
            }

            conn = (URL(interactionsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 18000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey.trim())
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext null

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val steps = JSONObject(body).optJSONArray("steps") ?: return@withContext null
            for (i in steps.length() - 1 downTo 0) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") != "model_output") continue
                val content = step.optJSONArray("content") ?: continue
                for (j in 0 until content.length()) {
                    val part = content.optJSONObject(j) ?: continue
                    if (part.optString("type") == "audio") {
                        val b64 = part.optString("data")
                        if (b64.isNotBlank()) return@withContext Base64.decode(b64, Base64.DEFAULT)
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun testCloudModel(apiKey: String, model: CloudAiModel): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "Enter your Google AI Studio API key first."
        val res = callGeminiInteractions(apiKey.trim(), model.id, "Reply briefly in Tamil.", "வணக்கம்")
        if (res.ok) "Connected (${model.id}) → ${res.text.take(45)}" else "Error: ${res.errorDetail ?: res.text}"
    }

    suspend fun testOllama(baseUrl: String): String = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isEmpty()) return@withContext "Enter an Ollama URL first."
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$cleanUrl/api/tags").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2500
                readTimeout = 3000
            }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext "HTTP $code from $cleanUrl"
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val models = JSONObject(body).optJSONArray("models")
            val names = buildList {
                if (models != null) {
                    for (i in 0 until minOf(models.length(), 4)) {
                        add(models.getJSONObject(i).optString("name"))
                    }
                }
            }
            if (names.isEmpty()) "Ollama connected (pull a model e.g. ollama pull gemma3:4b)."
            else "Connected! Models: ${names.joinToString(", ")}"
        } catch (e: Exception) {
            "Unreachable (${e.javaClass.simpleName})"
        } finally {
            conn?.disconnect()
        }
    }

    private fun callGeminiInteractions(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        input: String
    ): BrainReply {
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject().apply {
                put("model", modelId)
                put("system_instruction", systemInstruction)
                put("input", input)
            }
            conn = (URL(interactionsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 22000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty().ifBlank { body.take(120) }
                return BrainReply("", modelId, ok = false, errorDetail = "HTTP $code ($errMsg)")
            }
            val text = extractOutputText(JSONObject(body))
            if (text.isNotBlank()) {
                BrainReply(text.replace(Regex("[*_`#]+"), "").trim(), modelId.uppercase(), ok = true)
            } else {
                BrainReply("", modelId, ok = false, errorDetail = "Empty model output")
            }
        } catch (e: Exception) {
            BrainReply("", modelId, ok = false, errorDetail = e.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }

    private fun callOllama(
        baseUrl: String,
        model: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        latestPrompt: String
    ): BrainReply {
        var conn: HttpURLConnection? = null
        val cleanUrl = baseUrl.trimEnd('/')
        return try {
            val msgs = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemInstruction)
                })
                history.takeLast(6).forEach { msg ->
                    put(JSONObject().apply {
                        put("role", if (msg.sender == MessageSender.USER) "user" else "assistant")
                        put("content", msg.text.take(400))
                    })
                }
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", latestPrompt)
                })
            }
            val payload = JSONObject().apply {
                put("model", model)
                put("stream", false)
                put("messages", msgs)
            }
            // Short connectTimeout (1500ms) so offline phone never freezes waiting for localhost Ollama
            conn = (URL("$cleanUrl/api/chat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 1500
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                return BrainReply("", "OLLAMA", ok = false, errorDetail = "HTTP $code")
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val root = JSONObject(body)
            val text = root.optJSONObject("message")?.optString("content")?.trim()
                ?: root.optString("response").trim()
            if (text.isNotBlank()) {
                BrainReply(text.replace(Regex("[*_`#]+"), "").trim(), "OLLAMA • $model", ok = true)
            } else {
                BrainReply("", "OLLAMA", ok = false, errorDetail = "Empty reply from $model")
            }
        } catch (e: Exception) {
            BrainReply("", "OLLAMA", ok = false, errorDetail = e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractOutputText(root: JSONObject): String {
        val steps = root.optJSONArray("steps") ?: return ""
        val chunks = mutableListOf<String>()
        for (i in steps.length() - 1 downTo 0) {
            val step = steps.optJSONObject(i) ?: continue
            if (step.optString("type") == "model_output") {
                val content = step.optJSONArray("content") ?: continue
                for (j in 0 until content.length()) {
                    val part = content.optJSONObject(j) ?: continue
                    if (part.optString("type") == "text") {
                        val txt = part.optString("text").trim()
                        if (txt.isNotEmpty()) chunks.add(txt)
                    }
                }
                if (chunks.isNotEmpty()) break
            }
        }
        return chunks.joinToString("\n").trim()
    }
}

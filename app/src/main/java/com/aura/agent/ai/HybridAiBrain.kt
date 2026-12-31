package com.aura.agent.ai

import com.aura.agent.engine.VeeraMasterPrompt
import com.aura.agent.model.AgentSettings
import com.aura.agent.model.GeminiVoice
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
import android.util.Base64

data class BrainReply(
    val text: String,
    val modelLabel: String,
    val ok: Boolean
)

class HybridAiBrain {

    private val interactionsUrl = "https://generativelanguage.googleapis.com/v1beta/interactions"
    private val defaultChatModel = "gemini-helium"
    private val defaultTtsModel = "gemini-3.8-flash-lite-tts"

    suspend fun generateReply(
        userPrompt: String,
        webContext: List<SearchResultItem>,
        settings: AgentSettings,
        isOnline: Boolean
    ): BrainReply? = withContext(Dispatchers.IO) {
        val systemInstruction = settings.customMasterPrompt.trim()
            .ifEmpty { VeeraMasterPrompt.DEFAULT_SYSTEM_INSTRUCTION }

        val contextBlock = if (webContext.isNotEmpty()) {
            val joined = webContext.take(4).joinToString("\n") {
                "- ${it.title}: ${it.snippet} (${it.source})"
            }
            "\n\n[நேரடி இணையத் தேடல் தகவல்கள் / Live Web Context]:\n$joined"
        } else {
            ""
        }

        val combinedPrompt = "$userPrompt$contextBlock"

        // 1. Online Cloud: Google AI Studio / Gemini (gemini-helium)
        if (isOnline && settings.geminiApiKey.isNotBlank()) {
            val geminiRes = callGeminiText(
                apiKey = settings.geminiApiKey.trim(),
                systemInstruction = systemInstruction,
                input = combinedPrompt
            )
            if (geminiRes.ok) return@withContext geminiRes
        }

        // 2. Offline / Local: Ollama (works over Wi-Fi LAN or on-device Termux!)
        if (settings.ollamaUrl.isNotBlank()) {
            val ollamaRes = callOllama(
                baseUrl = settings.ollamaUrl.trim(),
                model = settings.ollamaModel.trim().ifEmpty { "llama3.2" },
                systemInstruction = systemInstruction,
                prompt = combinedPrompt
            )
            if (ollamaRes.ok) return@withContext ollamaRes
        }

        // Return null so AgentEngine falls back gracefully to built-in free web/templates
        null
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
                put("response_format", JSONObject().apply {
                    put("type", "audio")
                })
                put("generation_config", JSONObject().apply {
                    put("speech_config", JSONArray().apply {
                        put(JSONObject().apply {
                            put("voice", voice.id)
                        })
                    })
                })
            }

            conn = (URL(interactionsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey.trim())
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext null

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val root = JSONObject(body)
            val steps = root.optJSONArray("steps") ?: return@withContext null
            for (i in steps.length() - 1 downTo 0) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") != "model_output") continue
                val content = step.optJSONArray("content") ?: continue
                for (j in 0 until content.length()) {
                    val part = content.optJSONObject(j) ?: continue
                    if (part.optString("type") == "audio") {
                        val b64 = part.optString("data")
                        if (b64.isNotBlank()) {
                            return@withContext Base64.decode(b64, Base64.DEFAULT)
                        }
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

    suspend fun testGemini(apiKey: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "Enter a Gemini API key first."
        val res = callGeminiText(apiKey.trim(), "Reply with one short word: Ready.", "Test")
        if (res.ok) "Connected ($defaultChatModel) — ${res.text.take(40)}" else "Failed: ${res.text}"
    }

    suspend fun testOllama(baseUrl: String): String = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isEmpty()) return@withContext "Enter an Ollama URL first."
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$cleanUrl/api/tags").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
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
            if (names.isEmpty()) "Ollama connected (no models pulled yet)."
            else "Connected! Models: ${names.joinToString(", ")}"
        } catch (e: Exception) {
            "Unreachable (${e.javaClass.simpleName})"
        } finally {
            conn?.disconnect()
        }
    }

    private fun callGeminiText(
        apiKey: String,
        systemInstruction: String,
        input: String
    ): BrainReply {
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject().apply {
                put("model", defaultChatModel)
                put("system_instruction", systemInstruction)
                put("input", input)
            }
            conn = (URL(interactionsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                return BrainReply("HTTP $code", "GEMINI", ok = false)
            }
            val root = JSONObject(body)
            val text = extractOutputText(root)
            if (text.isNotBlank()) {
                BrainReply(text, "GEMINI • $defaultChatModel", ok = true)
            } else {
                BrainReply("Empty response", "GEMINI", ok = false)
            }
        } catch (e: Exception) {
            BrainReply(e.message ?: "Network error", "GEMINI", ok = false)
        } finally {
            conn?.disconnect()
        }
    }

    private fun callOllama(
        baseUrl: String,
        model: String,
        systemInstruction: String,
        prompt: String
    ): BrainReply {
        var conn: HttpURLConnection? = null
        val cleanUrl = baseUrl.trimEnd('/')
        return try {
            val payload = JSONObject().apply {
                put("model", model)
                put("stream", false)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemInstruction)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
            }
            conn = (URL("$cleanUrl/api/chat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2500
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            if (code !in 200..299) return BrainReply("HTTP $code", "OLLAMA", ok = false)
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val root = JSONObject(body)
            val text = root.optJSONObject("message")?.optString("content")?.trim()
                ?: root.optString("response").trim()
            if (text.isNotBlank()) {
                BrainReply(text, "OLLAMA • $model", ok = true)
            } else {
                BrainReply("Empty reply", "OLLAMA", ok = false)
            }
        } catch (e: Exception) {
            BrainReply(e.message ?: "Ollama unreachable", "OLLAMA", ok = false)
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

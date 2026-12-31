package com.aura.agent.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object NeuralVideoAvatarClient {

    /**
     * Checks whether a user-configured external MuseTalk / LivePortrait / D-ID compatible
     * neural lip-sync server URL is reachable.
     */
    suspend fun testServer(serverUrl: String, apiKey: String): String = withContext(Dispatchers.IO) {
        val clean = serverUrl.trim().trimEnd('/')
        if (clean.isEmpty()) return@withContext "Enter a MuseTalk / LivePortrait server URL first."
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$clean/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 5000
                if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }
            val code = conn.responseCode
            val body = runCatching {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()
            }.getOrDefault("")
            if (code in 200..299) "Connected (HTTP $code) ${body.take(40)}"
            else "Server responded HTTP $code (check /health endpoint)"
        } catch (e: Exception) {
            "Unreachable (${e.javaClass.simpleName})"
        } finally {
            conn?.disconnect()
        }
    }
}

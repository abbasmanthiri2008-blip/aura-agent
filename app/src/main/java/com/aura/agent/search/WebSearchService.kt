package com.aura.agent.search

import com.aura.agent.model.SearchResultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WebSearchResponse(
    val summary: String,
    val results: List<SearchResultItem>
)

class WebSearchService {

    suspend fun searchWeb(query: String): WebSearchResponse = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext WebSearchResponse("Please tell me what you want to search for.", emptyList())
        }

        val results = mutableListOf<SearchResultItem>()
        var instantSummary = ""

        // 1. DuckDuckGo Instant Answer API (free, no API key)
        runCatching {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val body = httpGet("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
            if (body.isNotBlank()) {
                val json = JSONObject(body)
                val abstractText = json.optString("AbstractText").trim()
                val abstractUrl = json.optString("AbstractURL").trim()
                val heading = json.optString("Heading").trim()
                if (abstractText.isNotEmpty()) {
                    instantSummary = abstractText
                    if (abstractUrl.isNotEmpty()) {
                        results.add(SearchResultItem(heading.ifEmpty { trimmed }, abstractText, abstractUrl))
                    }
                }
                val topics = json.optJSONArray("RelatedTopics")
                if (topics != null) {
                    for (i in 0 until topics.length()) {
                        if (results.size >= 5) break
                        val topic = topics.optJSONObject(i) ?: continue
                        val text = topic.optString("Text").trim()
                        val firstUrl = topic.optString("FirstURL").trim()
                        if (text.isNotEmpty() && firstUrl.isNotEmpty()) {
                            results.add(
                                SearchResultItem(
                                    title = text.substringBefore(" - ").take(72),
                                    snippet = text.take(180),
                                    url = firstUrl
                                )
                            )
                        }
                    }
                }
            }
        }

        // 2. Wikipedia REST Summary fallback for factual / encyclopedic questions
        if (instantSummary.isEmpty()) {
            runCatching {
                val slug = URLEncoder.encode(trimmed.replace(" ", "_"), "UTF-8")
                val body = httpGet("https://en.wikipedia.org/api/rest_v1/page/summary/$slug")
                if (body.isNotBlank()) {
                    val json = JSONObject(body)
                    val extract = json.optString("extract").trim()
                    val title = json.optString("title").trim()
                    val pageUrl = json.optJSONObject("content_urls")
                        ?.optJSONObject("desktop")
                        ?.optString("page")
                        .orEmpty()
                    if (extract.isNotEmpty() && json.optString("type") != "disambiguation") {
                        instantSummary = extract.take(420)
                        if (pageUrl.isNotEmpty()) {
                            results.add(0, SearchResultItem(title.ifEmpty { trimmed }, extract.take(220), pageUrl))
                        }
                    }
                }
            }
        }

        // 3. DuckDuckGo Lite HTML results for fresh web pages (free, no key)
        if (results.size < 3) {
            runCatching {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val html = httpGet("https://lite.duckduckgo.com/lite/?q=$encoded")
                val parsed = parseDuckDuckGoLite(html)
                parsed.forEach { item ->
                    if (results.size < 5 && results.none { it.url == item.url }) {
                        results.add(item)
                    }
                }
            }
        }

        val spoken = when {
            instantSummary.isNotEmpty() -> instantSummary
            results.isNotEmpty() -> {
                val top = results.first()
                "Here is what I found for $trimmed. ${top.title}: ${top.snippet}"
            }
            else -> "I couldn't retrieve live results for \"$trimmed\" right now. Please check your internet connection."
        }

        WebSearchResponse(summary = spoken, results = results.take(5))
    }

    suspend fun getWeather(city: String): WebSearchResponse = withContext(Dispatchers.IO) {
        val cleanCity = city.trim().ifEmpty { "Mumbai" }
        try {
            val encodedCity = URLEncoder.encode(cleanCity, "UTF-8")
            val geoRaw = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encodedCity&count=1&format=json")
            val geoJson = JSONObject(geoRaw)
            val arr = geoJson.optJSONArray("results")
            if (arr == null || arr.length() == 0) {
                return@withContext WebSearchResponse("I couldn't find weather data for \"$cleanCity\".", emptyList())
            }
            val place = arr.getJSONObject(0)
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")
            val name = place.optString("name", cleanCity)
            val country = place.optString("country", "")

            val weatherRaw = httpGet(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code&timezone=auto"
            )
            val current = JSONObject(weatherRaw).getJSONObject("current")
            val temp = current.optDouble("temperature_2m")
            val humidity = current.optInt("relative_humidity_2m")
            val wind = current.optDouble("wind_speed_10m")
            val code = current.optInt("weather_code")
            val condition = weatherCodeLabel(code)

            val placeLabel = if (country.isNotEmpty()) "$name, $country" else name
            val message = "In $placeLabel it is currently $temp°C with $condition. Humidity is $humidity% and wind speed is $wind km/h."
            WebSearchResponse(
                summary = message,
                results = listOf(
                    SearchResultItem(
                        title = "Weather: $placeLabel",
                        snippet = "$temp°C • $condition • Humidity $humidity% • Wind $wind km/h",
                        url = "https://open-meteo.com/"
                    )
                )
            )
        } catch (_: Exception) {
            WebSearchResponse("Unable to fetch live weather for \"$cleanCity\". Check your internet connection.", emptyList())
        }
    }

    private fun parseDuckDuckGoLite(html: String): List<SearchResultItem> {
        val linkRegex = Regex(
            "<a[^>]*class=['\"]result-link['\"][^>]*href=['\"]([^'\"]+)['\"][^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val snippetRegex = Regex(
            "<td[^>]*class=['\"]result-snippet['\"][^>]*>(.*?)</td>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val links = linkRegex.findAll(html).take(6).toList()
        val snippets = snippetRegex.findAll(html).take(6).toList()

        return links.mapIndexedNotNull { idx, match ->
            val rawUrl = decodeHtml(match.groupValues[1]).trim()
            val title = stripTags(match.groupValues[2]).trim()
            val snippet = snippets.getOrNull(idx)?.let { stripTags(it.groupValues[1]).trim() }.orEmpty()
            if (rawUrl.startsWith("http") && title.isNotEmpty()) {
                SearchResultItem(title = title.take(90), snippet = snippet.take(200), url = rawUrl)
            } else {
                null
            }
        }
    }

    private fun stripTags(input: String): String {
        return decodeHtml(input.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " "))
    }

    private fun decodeHtml(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#x27;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }

    private fun weatherCodeLabel(code: Int): String = when (code) {
        0 -> "clear sky"
        1, 2 -> "partly cloudy skies"
        3 -> "overcast clouds"
        45, 48 -> "fog"
        51, 53, 55 -> "light drizzle"
        61, 63, 65 -> "rain"
        71, 73, 75 -> "snow"
        80, 81, 82 -> "rain showers"
        95, 96, 99 -> "thunderstorms"
        else -> "moderate conditions"
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("User-Agent", "AuraAndroidAgent/1.0")
            setRequestProperty("Accept", "application/json,text/html")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return ""
            BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

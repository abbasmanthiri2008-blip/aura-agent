package com.aura.agent.search

import android.util.Xml
import com.aura.agent.model.NetworkProbeResult
import com.aura.agent.model.SearchResultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

data class WebSearchResponse(
    val summary: String,
    val results: List<SearchResultItem>,
    val sourceLabel: String = "WEB"
)

private data class HttpResult(
    val code: Int,
    val body: String,
    val error: String? = null
)

class WebSearchService {

    private val wikiUserAgent = "VeeraAndroidAgent/2.0 (https://github.com/abbasmanthiri2008-blip/aura-agent)"
    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private fun isTamilQuery(text: String): Boolean {
        return text.any { it in '\u0B80'..'\u0BFF' }
    }

    suspend fun searchWeb(query: String, preferTamil: Boolean = false): WebSearchResponse =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@withContext WebSearchResponse(
                    if (preferTamil) "எதைத் தேட வேண்டும் என்று சொல்லுங்கள்." else "Tell me what you'd like me to search for.",
                    emptyList(),
                    "WEB"
                )
            }

            val useTamil = preferTamil || isTamilQuery(trimmed)
            val lower = trimmed.lowercase()
            val results = mutableListOf<SearchResultItem>()
            var spokenSummary = ""
            var source = "WEB SEARCH"
            val errors = mutableListOf<String>()
            val encoded = URLEncoder.encode(trimmed, "UTF-8")

            val looksLikeNews = lower.contains("news") || lower.contains("latest") ||
                lower.contains("today") || lower.contains("headlines") ||
                lower.contains("breaking") || lower.contains("செய்தி") || lower.contains("இன்று")

            // 1. News-first via Google News RSS (verified free, fast, India EN + Tamil)
            if (looksLikeNews) {
                val gNewsUrl = if (useTamil) {
                    "https://news.google.com/rss/search?q=$encoded&hl=ta&gl=IN&ceid=IN:ta"
                } else {
                    "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
                }
                val newsRes = httpGet(gNewsUrl, browserUserAgent)
                if (newsRes.code in 200..299 && newsRes.body.isNotBlank()) {
                    val items = parseRssItems(newsRes.body, "Google News", maxItems = 5)
                    results.addAll(items)
                    if (items.isNotEmpty()) {
                        source = "LIVE NEWS"
                        spokenSummary = if (useTamil) {
                            "இன்றைய முக்கிய செய்திகள்: ${items.take(3).joinToString(". ") { it.title }}."
                        } else {
                            "Here are the latest headlines. ${items.take(3).joinToString(". ") { it.title }}."
                        }
                    }
                } else {
                    errors.add("Google News HTTP ${newsRes.code}${newsRes.error?.let { " ($it)" } ?: ""}")
                }
            }

            // 2. Wikipedia Generator Search + Extracts API (free, works on natural questions!)
            if (spokenSummary.isEmpty()) {
                val wikiHost = if (useTamil) "ta.wikipedia.org" else "en.wikipedia.org"
                val wikiUrl =
                    "https://$wikiHost/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrlimit=3" +
                        "&prop=extracts|info&exintro=1&explaintext=1&exsentences=3&inprop=url&format=json"
                val wikiRes = httpGet(wikiUrl, wikiUserAgent)
                if (wikiRes.code in 200..299 && wikiRes.body.isNotBlank()) {
                    runCatching {
                        val root = JSONObject(wikiRes.body)
                        val pages = root.optJSONObject("query")?.optJSONObject("pages")
                        if (pages != null) {
                            val pageList = mutableListOf<Pair<Int, JSONObject>>()
                            val keys = pages.keys()
                            while (keys.hasNext()) {
                                val p = pages.optJSONObject(keys.next()) ?: continue
                                pageList.add(p.optInt("index", 99) to p)
                            }
                            pageList.sortBy { it.first }
                            for ((_, page) in pageList) {
                                val title = page.optString("title").trim()
                                val extract = page.optString("extract").replace(Regex("\\s+"), " ").trim()
                                val fullUrl = page.optString("fullurl").trim()
                                if (title.isNotEmpty() && extract.isNotEmpty()) {
                                    results.add(
                                        SearchResultItem(
                                            title = title,
                                            snippet = extract.take(220),
                                            url = fullUrl.ifEmpty { "https://$wikiHost/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}" },
                                            source = if (useTamil) "தமிழ் விக்கி" else "Wikipedia"
                                        )
                                    )
                                }
                            }
                            // Only treat Wikipedia as the spoken summary if query looks factual or top title overlaps
                            if (results.isNotEmpty() && !looksLikeNews) {
                                val first = results.first()
                                spokenSummary = first.snippet
                                source = if (useTamil) "WIKIPEDIA • தமிழ்" else "WIKIPEDIA"
                            }
                        }
                    }.onFailure { errors.add("Wiki parse: ${it.message}") }
                } else {
                    errors.add("Wikipedia HTTP ${wikiRes.code}${wikiRes.error?.let { " ($it)" } ?: ""}")
                }
            }

            // 3. Bing Web Search RSS (free, reliable general web search results!)
            if (results.size < 4) {
                val bingUrl = "https://www.bing.com/search?format=rss&q=$encoded"
                val bingRes = httpGet(bingUrl, browserUserAgent)
                if (bingRes.code in 200..299 && bingRes.body.isNotBlank()) {
                    val bingItems = parseRssItems(bingRes.body, "Bing Web", maxItems = 5)
                    bingItems.forEach { item ->
                        if (results.size < 6 && results.none { it.url == item.url }) {
                            results.add(item)
                        }
                    }
                    if (spokenSummary.isEmpty() && bingItems.isNotEmpty()) {
                        val top = bingItems.first()
                        spokenSummary = if (top.snippet.isNotBlank()) {
                            "${top.title}. ${top.snippet}"
                        } else {
                            "Top result for $trimmed: ${top.title}"
                        }
                        source = "WEB SEARCH"
                    }
                } else {
                    errors.add("Bing HTTP ${bingRes.code}${bingRes.error?.let { " ($it)" } ?: ""}")
                }
            }

            // 4. Google News RSS fallback for non-news queries that had zero web hits
            if (results.isEmpty() && !looksLikeNews) {
                val gNewsUrl = if (useTamil) {
                    "https://news.google.com/rss/search?q=$encoded&hl=ta&gl=IN&ceid=IN:ta"
                } else {
                    "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
                }
                val newsRes = httpGet(gNewsUrl, browserUserAgent)
                if (newsRes.code in 200..299 && newsRes.body.isNotBlank()) {
                    val items = parseRssItems(newsRes.body, "Google News", maxItems = 5)
                    results.addAll(items)
                    if (items.isNotEmpty()) {
                        spokenSummary = "Here is what I found for $trimmed. ${items.first().title}."
                        source = "GOOGLE NEWS"
                    }
                }
            }

            // 5. DuckDuckGo Instant Answer API enrichment (great for definitions / quick facts)
            if (spokenSummary.isEmpty()) {
                val ddgRes = httpGet(
                    "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1",
                    browserUserAgent
                )
                if (ddgRes.code in 200..299 && ddgRes.body.isNotBlank()) {
                    runCatching {
                        val json = JSONObject(ddgRes.body)
                        val abstractText = json.optString("AbstractText").trim()
                        val answer = json.optString("Answer").trim()
                        val abstractUrl = json.optString("AbstractURL").trim()
                        if (answer.isNotEmpty()) {
                            spokenSummary = answer
                            source = "INSTANT ANSWER"
                        } else if (abstractText.isNotEmpty()) {
                            spokenSummary = abstractText.take(360)
                            source = "INSTANT ANSWER"
                            if (abstractUrl.isNotEmpty()) {
                                results.add(0, SearchResultItem(trimmed, abstractText.take(200), abstractUrl, "DuckDuckGo"))
                            }
                        }
                    }
                }
            }

            val finalSpeech = when {
                spokenSummary.isNotEmpty() -> spokenSummary.take(420)
                results.isNotEmpty() -> {
                    val top = results.first()
                    "${top.title}. ${top.snippet}".take(380)
                }
                errors.isNotEmpty() ->
                    "Search services had trouble responding (${errors.joinToString(", ")}). Open Control tab and tap \"Test Internet\" to inspect."
                else -> "I didn't find web matches for \"$trimmed\". Try phrasing it with fewer words."
            }

            WebSearchResponse(summary = finalSpeech, results = results.take(5), sourceLabel = source)
        }

    suspend fun getWeather(city: String, preferTamil: Boolean = false): WebSearchResponse =
        withContext(Dispatchers.IO) {
            val cleanCity = city.trim().ifEmpty { "Chennai" }
            try {
                val encodedCity = URLEncoder.encode(cleanCity, "UTF-8")
                val geoRes = httpGet(
                    "https://geocoding-api.open-meteo.com/v1/search?name=$encodedCity&count=1&format=json",
                    browserUserAgent
                )
                if (geoRes.code !in 200..299 || geoRes.body.isBlank()) {
                    return@withContext WebSearchResponse(
                        "Weather lookup failed (HTTP ${geoRes.code}${geoRes.error?.let { ": $it" } ?: ""}).",
                        emptyList(),
                        "WEATHER"
                    )
                }
                val arr = JSONObject(geoRes.body).optJSONArray("results")
                if (arr == null || arr.length() == 0) {
                    return@withContext WebSearchResponse(
                        "Couldn't find location \"$cleanCity\" for weather.",
                        emptyList(),
                        "WEATHER"
                    )
                }
                val place = arr.getJSONObject(0)
                val lat = place.getDouble("latitude")
                val lon = place.getDouble("longitude")
                val name = place.optString("name", cleanCity)
                val region = place.optString("admin1", "")
                val country = place.optString("country", "")

                val weatherRes = httpGet(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code&timezone=auto",
                    browserUserAgent
                )
                if (weatherRes.code !in 200..299 || weatherRes.body.isBlank()) {
                    return@withContext WebSearchResponse(
                        "Could not load forecast (HTTP ${weatherRes.code}).",
                        emptyList(),
                        "WEATHER"
                    )
                }
                val current = JSONObject(weatherRes.body).getJSONObject("current")
                val temp = current.optDouble("temperature_2m")
                val humidity = current.optInt("relative_humidity_2m")
                val wind = current.optDouble("wind_speed_10m")
                val condition = weatherCodeLabel(current.optInt("weather_code"))
                val locationLabel = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")

                val msg = if (preferTamil) {
                    "$name பகுதியில் தற்போது $temp டிகிரி செல்சியஸ் வெப்பநிலை, $condition. ஈரப்பதம் $humidity%, காற்று வேகம் மணிக்கு $wind கிலோமீட்டர்."
                } else {
                    "Right now in $locationLabel it is $temp°C with $condition. Humidity is $humidity% and wind is $wind km/h."
                }
                WebSearchResponse(
                    summary = msg,
                    results = listOf(
                        SearchResultItem(
                            title = "$locationLabel — $temp°C",
                            snippet = "$condition • Humidity $humidity% • Wind $wind km/h",
                            url = "https://open-meteo.com/",
                            source = "Open-Meteo"
                        )
                    ),
                    sourceLabel = "WEATHER"
                )
            } catch (e: Exception) {
                WebSearchResponse(
                    "Weather error: ${e.message ?: "unknown network error"}.",
                    emptyList(),
                    "WEATHER"
                )
            }
        }

    suspend fun runConnectivityDiagnostics(): List<NetworkProbeResult> = withContext(Dispatchers.IO) {
        val targets = listOf(
            Triple("Wikipedia API (EN)", "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=Chennai&srlimit=1&format=json", wikiUserAgent),
            Triple("Google News RSS (IN)", "https://news.google.com/rss/search?q=India&hl=en-IN&gl=IN&ceid=IN:en", browserUserAgent),
            Triple("Bing Web Search RSS", "https://www.bing.com/search?format=rss&q=Chennai", browserUserAgent),
            Triple("Open-Meteo Weather", "https://geocoding-api.open-meteo.com/v1/search?name=Chennai&count=1&format=json", browserUserAgent)
        )
        targets.map { (name, url, ua) ->
            val start = System.currentTimeMillis()
            val res = httpGet(url, ua, timeoutMs = 6000)
            val elapsed = System.currentTimeMillis() - start
            val ok = res.code in 200..299 && res.body.isNotBlank()
            NetworkProbeResult(
                name = name,
                ok = ok,
                statusCode = res.code,
                latencyMs = elapsed,
                detail = if (ok) "Connected (${elapsed} ms)" else (res.error ?: "HTTP ${res.code}")
            )
        }
    }

    private fun parseRssItems(xml: String, source: String, maxItems: Int): List<SearchResultItem> {
        val out = mutableListOf<SearchResultItem>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var inItem = false
            var title = ""
            var link = ""
            var description = ""
            var currentTag = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && out.size < maxItems) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.lowercase()
                        if (currentTag == "item") {
                            inItem = true
                            title = ""
                            link = ""
                            description = ""
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inItem) {
                            val txt = parser.text ?: ""
                            when (currentTag) {
                                "title" -> title += txt
                                "link" -> link += txt
                                "description" -> description += txt
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val endTag = parser.name.lowercase()
                        if (endTag == "item" && inItem) {
                            val cleanTitle = cleanHtml(title).take(120)
                            val cleanLink = link.trim()
                            val cleanDesc = cleanHtml(description).take(220)
                            if (cleanTitle.isNotEmpty() && cleanLink.startsWith("http")) {
                                out.add(
                                    SearchResultItem(
                                        title = cleanTitle,
                                        snippet = if (cleanDesc == cleanTitle) "" else cleanDesc,
                                        url = cleanLink,
                                        source = source
                                    )
                                )
                            }
                            inItem = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        }
        return out
    }

    private fun cleanHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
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
        else -> "pleasant conditions"
    }

    private fun httpGet(
        urlString: String,
        userAgent: String,
        timeoutMs: Int = 8000,
        redirectsLeft: Int = 4
    ): HttpResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/rss+xml,application/xml,application/json,text/html,*/*")
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("Accept-Language", "en-IN,en;q=0.9,ta;q=0.8")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308) && redirectsLeft > 0) {
                val location = conn.getHeaderField("Location")
                if (!location.isNullOrBlank()) {
                    val resolved = URL(URL(urlString), location).toString()
                    conn.disconnect()
                    return httpGet(resolved, userAgent, timeoutMs, redirectsLeft - 1)
                }
            }
            val rawStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val stream = if (rawStream != null && "gzip".equals(conn.contentEncoding, ignoreCase = true)) {
                GZIPInputStream(rawStream)
            } else {
                rawStream
            }
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            HttpResult(code = code, body = body)
        } catch (e: Exception) {
            HttpResult(code = 0, body = "", error = e.javaClass.simpleName + (e.message?.let { ": $it" } ?: ""))
        } finally {
            conn?.disconnect()
        }
    }
}

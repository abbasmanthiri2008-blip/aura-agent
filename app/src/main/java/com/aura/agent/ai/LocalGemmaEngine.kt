package com.aura.agent.ai

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class LocalGemmaEngine(private val context: Context) {

    companion object {
        // Verified ungated HTTP 200 direct download (~529 MB Gemma 3 1B IT int4 .task)
        const val GEMMA3_1B_URL =
            "https://huggingface.co/aquhm/gemma3-1b-it-int4-litert/resolve/main/gemma3-1b-it-int4.task"
        const val GEMMA3_1B_FILENAME = "gemma3-1b-it-int4.task"
        const val GEMMA3_1B_SIZE_MB = 529
    }

    private var llmInference: LlmInference? = null
    private var loadedModelPath: String? = null
    @Volatile
    private var cancelDownloadFlag = false

    private val _status = MutableStateFlow("Not installed")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private val _installedModelSizeMb = MutableStateFlow(0L)
    val installedModelSizeMb: StateFlow<Long> = _installedModelSizeMb.asStateFlow()

    fun getModelsDir(): File = File(context.filesDir, "gemma_models").apply { mkdirs() }

    fun defaultModelFile(): File = File(getModelsDir(), GEMMA3_1B_FILENAME)

    fun inspectInstalledModel(customPath: String?): File? {
        val candidate = when {
            !customPath.isNullOrBlank() && File(customPath).exists() && File(customPath).length() > 10_000_000L ->
                File(customPath)
            defaultModelFile().exists() && defaultModelFile().length() > 10_000_000L ->
                defaultModelFile()
            else -> null
        }
        _installedModelSizeMb.value = candidate?.let { it.length() / (1024L * 1024L) } ?: 0L
        if (candidate != null && !_isLoaded.value && !_isDownloading.value) {
            _status.value = "Downloaded (${_installedModelSizeMb.value} MB) — Ready to load"
        } else if (candidate == null && !_isDownloading.value) {
            _status.value = "Not installed — Download or Import .task file"
        }
        return candidate
    }

    suspend fun downloadGemma3Model(onComplete: (String?) -> Unit) = withContext(Dispatchers.IO) {
        if (_isDownloading.value) return@withContext
        cancelDownloadFlag = false
        _isDownloading.value = true
        _downloadProgress.value = 0f
        _status.value = "Connecting to Gemma 3 1B download..."

        val target = defaultModelFile()
        val temp = File(getModelsDir(), "$GEMMA3_1B_FILENAME.part")
        var conn: HttpURLConnection? = null

        try {
            var currentUrl = GEMMA3_1B_URL
            var redirects = 0
            while (redirects < 6) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "VeeraAndroidAgent/5.0")
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location") ?: break
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    conn.disconnect()
                    redirects++
                } else {
                    break
                }
            }

            val finalConn = conn ?: throw IllegalStateException("Connection failed")
            val code = finalConn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download failed (HTTP $code)")
            }

            val totalBytes = finalConn.contentLengthLong.takeIf { it > 0 } ?: (554_661_243L)
            var downloaded = 0L
            finalConn.inputStream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelDownloadFlag) {
                            temp.delete()
                            _status.value = "Download cancelled"
                            _isDownloading.value = false
                            _downloadProgress.value = 0f
                            onComplete(null)
                            return@withContext
                        }
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        _downloadProgress.value = pct
                        val mbDone = downloaded / (1024L * 1024L)
                        val mbTotal = totalBytes / (1024L * 1024L)
                        _status.value = "Downloading Gemma 3 1B: $mbDone / $mbTotal MB"
                    }
                }
            }

            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            _installedModelSizeMb.value = target.length() / (1024L * 1024L)
            _downloadProgress.value = 1f
            _isDownloading.value = false
            _status.value = "Installed (${_installedModelSizeMb.value} MB)! Loading..."
            onComplete(target.absolutePath)
        } catch (e: Exception) {
            temp.delete()
            _isDownloading.value = false
            _downloadProgress.value = 0f
            _status.value = "Download error: ${e.message ?: "unknown"}"
            onComplete(null)
        } finally {
            conn?.disconnect()
        }
    }

    fun cancelDownload() {
        cancelDownloadFlag = true
    }

    suspend fun importModelFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            _status.value = "Importing local Gemma model..."
            val dest = File(getModelsDir(), "imported_gemma.task")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        copied += read
                        val mb = copied / (1024L * 1024L)
                        if (mb % 20 == 0L) _status.value = "Importing: $mb MB..."
                    }
                }
            }
            if (dest.exists() && dest.length() > 10_000_000L) {
                _installedModelSizeMb.value = dest.length() / (1024L * 1024L)
                _status.value = "Imported (${_installedModelSizeMb.value} MB) — Ready to load"
                dest.absolutePath
            } else {
                dest.delete()
                _status.value = "Invalid model file (must be a Gemma .task file)"
                null
            }
        } catch (e: Exception) {
            _status.value = "Import error: ${e.message ?: "failed"}"
            null
        }
    }

    suspend fun loadModel(path: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) {
            _status.value = "Model file missing"
            _isLoaded.value = false
            return@withContext false
        }
        if (_isLoaded.value && loadedModelPath == path && llmInference != null) {
            return@withContext true
        }
        try {
            unloadModel()
            _status.value = "Loading Gemma 3 on-device (${file.length() / (1024L * 1024L)} MB)..."
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(file.absolutePath)
                .setMaxTokens(512)
                .build()
            llmInference = LlmInference.createFromOptions(context, options)
            loadedModelPath = path
            _isLoaded.value = true
            _installedModelSizeMb.value = file.length() / (1024L * 1024L)
            _status.value = "READY ON-DEVICE (${_installedModelSizeMb.value} MB Offline)"
            true
        } catch (e: Exception) {
            _isLoaded.value = false
            _status.value = "Load failed: ${e.message ?: e.javaClass.simpleName}"
            false
        }
    }

    suspend fun generate(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        val engine = llmInference
            ?: return@withContext Result.failure(IllegalStateException("Local Gemma model is not loaded yet."))
        try {
            val raw = engine.generateResponse(prompt).orEmpty().trim()
            val cleaned = raw.replace(Regex("[*_`#]+"), "").trim()
            if (cleaned.isNotEmpty()) Result.success(cleaned)
            else Result.failure(IllegalStateException("Gemma returned empty output."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun unloadModel() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedModelPath = null
        _isLoaded.value = false
    }

    fun deleteInstalledModel(customPath: String?) {
        unloadModel()
        runCatching {
            customPath?.let { File(it).delete() }
            defaultModelFile().delete()
            File(getModelsDir(), "imported_gemma.task").delete()
        }
        _installedModelSizeMb.value = 0L
        _downloadProgress.value = 0f
        _status.value = "Model deleted — Not installed"
    }
}

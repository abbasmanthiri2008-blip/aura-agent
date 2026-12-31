package com.aura.agent.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.aura.agent.model.InstalledAppInfo
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class PhoneController(private val context: Context) {

    private var torchEnabled = false

    fun getInstalledApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved
            .map { info ->
                InstalledAppInfo(
                    label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { info.activityInfo.packageName },
                    packageName = info.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    fun launchAppByPackage(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchAppByName(rawQuery: String): InstalledAppInfo? {
        val query = rawQuery.trim().lowercase(Locale.getDefault())
        if (query.isEmpty()) return null

        // Fast built-in system shortcuts
        when {
            query in listOf("camera", "photo", "selfie") -> {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (startSafe(intent)) return InstalledAppInfo("Camera", "camera")
            }
            query in listOf("settings", "phone settings") -> {
                if (openSettingsScreen(Settings.ACTION_SETTINGS)) return InstalledAppInfo("Settings", "settings")
            }
            query in listOf("wifi", "wi-fi", "wifi settings") -> {
                if (openSettingsScreen(Settings.ACTION_WIFI_SETTINGS)) return InstalledAppInfo("Wi-Fi Settings", "wifi")
            }
            query in listOf("bluetooth", "bluetooth settings") -> {
                if (openSettingsScreen(Settings.ACTION_BLUETOOTH_SETTINGS)) return InstalledAppInfo("Bluetooth Settings", "bluetooth")
            }
            query in listOf("display", "brightness", "display settings") -> {
                if (openSettingsScreen(Settings.ACTION_DISPLAY_SETTINGS)) return InstalledAppInfo("Display Settings", "display")
            }
            query in listOf("battery", "battery settings") -> {
                if (openSettingsScreen(Settings.ACTION_BATTERY_SAVER_SETTINGS)) return InstalledAppInfo("Battery Settings", "battery")
            }
        }

        val apps = getInstalledApps()
        val exact = apps.firstOrNull { it.label.lowercase(Locale.getDefault()) == query }
        if (exact != null && launchAppByPackage(exact.packageName)) return exact

        val starts = apps.firstOrNull { it.label.lowercase(Locale.getDefault()).startsWith(query) }
        if (starts != null && launchAppByPackage(starts.packageName)) return starts

        val contains = apps.firstOrNull {
            val l = it.label.lowercase(Locale.getDefault())
            l.contains(query) || it.packageName.lowercase(Locale.getDefault()).contains(query)
        }
        if (contains != null && launchAppByPackage(contains.packageName)) return contains

        // Word-level fallback for slight phrasing variations
        val tokens = query.split(Regex("\\s+")).filter { it.length >= 3 }
        val tokenMatch = apps.firstOrNull { app ->
            val l = app.label.lowercase(Locale.getDefault())
            tokens.any { l.contains(it) }
        }
        if (tokenMatch != null && launchAppByPackage(tokenMatch.packageName)) return tokenMatch

        return null
    }

    fun openSettingsScreen(action: String): Boolean {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startSafe(intent)
    }

    fun setTorch(enable: Boolean?): Result<Boolean> {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return Result.failure(IllegalStateException("No flashlight available on this device."))
            val target = enable ?: !torchEnabled
            cameraManager.setTorchMode(cameraId, target)
            torchEnabled = target
            Result.success(target)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun adjustMediaVolume(deltaSteps: Int): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = if (deltaSteps >= 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        repeat(kotlin.math.abs(deltaSteps).coerceAtMost(5)) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val pct = (current * 100f / max).roundToInt()
        return "Media volume is now at $pct%."
    }

    fun setMediaVolumePercent(percent: Int): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val clamped = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        return "Media volume set to $clamped%."
    }

    fun setRingerMute(mute: Boolean): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            am.ringerMode = if (mute) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
            if (mute) "Switched phone to vibrate mode." else "Phone ringer restored to normal."
        } catch (_: Exception) {
            "Could not change ringer mode without Do Not Disturb access."
        }
    }

    fun sendMediaKey(keyCode: Int): Boolean {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String = "AURA Alarm"): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafe(intent)
    }

    fun setTimer(seconds: Int, label: String = "AURA Timer"): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafe(intent)
    }

    fun lookupContactNumber(nameQuery: String): Pair<String, String>? {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        val target = nameQuery.trim().lowercase(Locale.getDefault())
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                var fallbackMatch: Pair<String, String>? = null
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(0)?.trim().orEmpty()
                    val number = cursor.getString(1)?.trim().orEmpty()
                    val lower = displayName.lowercase(Locale.getDefault())
                    if (lower == target && number.isNotEmpty()) {
                        return displayName to number
                    }
                    if (fallbackMatch == null && lower.contains(target) && number.isNotEmpty()) {
                        fallbackMatch = displayName to number
                    }
                }
                fallbackMatch
            }
        } catch (_: Exception) {
            null
        }
    }

    fun dialOrCall(number: String): Boolean {
        val clean = number.replace(Regex("[^0-9+*#]"), "")
        if (clean.isEmpty()) return false
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startSafe(intent)
    }

    fun sendSms(targetNumber: String, body: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$targetNumber")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafe(intent)
    }

    fun openWhatsAppMessage(phoneDigits: String?, message: String): Boolean {
        val encoded = URLEncoder.encode(message, "UTF-8")
        val url = if (!phoneDigits.isNullOrBlank()) {
            val digits = phoneDigits.filter { it.isDigit() }
            "https://wa.me/$digits?text=$encoded"
        } else {
            "https://wa.me/?text=$encoded"
        }
        return openUrl(url)
    }

    fun openMapsSearch(query: String): Boolean {
        val encoded = Uri.encode(query)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startSafe(intent) || openUrl("https://www.google.com/maps/search/?api=1&query=${URLEncoder.encode(query, "UTF-8")}")
    }

    fun openYouTubeSearch(query: String): Boolean {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.youtube.com/results?search_query=$encoded"
        return openUrl(url)
    }

    fun openUrl(url: String): Boolean {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startSafe(intent)
    }

    fun getBatteryStatus(): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) (level * 100f / scale).roundToInt() else -1
        return if (pct >= 0) {
            "Battery is at $pct%${if (charging) " and charging" else ""}."
        } else {
            "Unable to read battery percentage right now."
        }
    }

    fun getStorageStatus(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
            val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "Storage: %.1f GB free out of %.1f GB total.", freeGb, totalGb)
        } catch (_: Exception) {
            "Could not read storage status."
        }
    }

    fun getNetworkStatus(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "You are currently offline."
        val caps = cm.getNetworkCapabilities(network) ?: return "No active internet connection detected."
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Connected via Wi-Fi."
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Connected via mobile data."
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Connected via Ethernet."
            else -> "Connected to a network."
        }
    }

    fun getCurrentTimeText(): String {
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return "It is ${fmt.format(Date())}."
    }

    fun getCurrentDateText(): String {
        val fmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
        return "Today is ${fmt.format(Date())}."
    }

    private fun startSafe(intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

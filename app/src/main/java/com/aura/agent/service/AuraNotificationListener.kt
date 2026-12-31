package com.aura.agent.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aura.agent.model.NotificationSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AuraNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    fun refreshNotifications() {
        try {
            val active = activeNotifications ?: return
            val pm = packageManager
            val snapshots = active
                .filter { it.packageName != packageName && !it.isOngoing }
                .sortedByDescending { it.postTime }
                .take(12)
                .mapNotNull { sbn ->
                    val extras = sbn.notification.extras
                    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                    if (title.isBlank() && text.isBlank()) return@mapNotNull null
                    val appLabel = try {
                        val ai = pm.getApplicationInfo(sbn.packageName, 0)
                        pm.getApplicationLabel(ai).toString()
                    } catch (_: Exception) {
                        sbn.packageName.substringAfterLast('.')
                    }
                    NotificationSnapshot(
                        packageName = sbn.packageName,
                        appName = appLabel,
                        title = title,
                        text = text,
                        timestamp = sbn.postTime
                    )
                }
            _recentNotifications.value = snapshots
        } catch (_: Exception) {
        }
    }

    fun clearAll() {
        try {
            cancelAllNotifications()
            _recentNotifications.value = emptyList()
        } catch (_: Exception) {
        }
    }

    companion object {
        @Volatile
        var instance: AuraNotificationListener? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<NotificationSnapshot>>(emptyList())
        val recentNotifications: StateFlow<List<NotificationSnapshot>> = _recentNotifications.asStateFlow()
    }
}

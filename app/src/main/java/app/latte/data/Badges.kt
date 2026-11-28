package app.latte.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Unread notification counts keyed by package name, published by [LatteNotificationListener]. */
object Badges {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    internal fun publish(counts: Map<String, Int>) {
        _counts.value = counts
    }

    fun isAccessGranted(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, LatteNotificationListener::class.java)
        return flat.split(':').mapNotNull { ComponentName.unflattenFromString(it) }.any { it == me }
    }
}

class LatteNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() = recompute()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = recompute()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recompute()
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = recompute()

    override fun onListenerDisconnected() {
        Badges.publish(emptyMap())
    }

    private fun recompute() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val ranking = runCatching { currentRanking }.getOrNull()
        val scratch = Ranking()
        val counts = HashMap<String, Int>()
        for (sbn in active) {
            val n = sbn.notification
            if (sbn.isOngoing || !sbn.isClearable) continue
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (ranking != null && ranking.getRanking(sbn.key, scratch) && !scratch.canShowBadge()) continue
            counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + n.number.coerceAtLeast(1)
        }
        Badges.publish(counts)
    }
}

package dev.sifi11.materialisland.service

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.SystemClock
import androidx.core.graphics.drawable.toBitmap
import dev.sifi11.materialisland.island.IslandBus
import dev.sifi11.materialisland.island.IslandEvent
import dev.sifi11.materialisland.media.MediaTracker

/**
 * Turns posted notifications into island events, and hosts the [MediaTracker] (listing media
 * sessions is only allowed for apps with notification-listener access).
 */
class IslandNotificationListener : NotificationListenerService() {

    private var mediaTracker: MediaTracker? = null

    /** key -> (content hash, time) of the last notification we showed, to ignore update spam. */
    private val recentlyShown = HashMap<String, Pair<Int, Long>>()
    private val ranking = Ranking()

    override fun onListenerConnected() {
        mediaTracker = MediaTracker(this, ComponentName(this, IslandNotificationListener::class.java)).also { it.start() }
    }

    override fun onListenerDisconnected() {
        mediaTracker?.stop()
        mediaTracker = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val event = toEvent(sbn) ?: return
        IslandBus.post(event)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        recentlyShown.remove(sbn.key)
    }

    private fun toEvent(sbn: StatusBarNotification): IslandEvent.Notification? {
        val n = sbn.notification
        if (sbn.packageName == packageName) return null
        if (sbn.isOngoing) return null
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (n.category == Notification.CATEGORY_TRANSPORT || isMediaStyle(n)) return null

        // Respect silent channels and Do Not Disturb.
        if (currentRanking?.getRanking(sbn.key, ranking) == true) {
            if (ranking.importance < NotificationManager.IMPORTANCE_DEFAULT) return null
            if (!ranking.matchesInterruptionFilter()) return null
        }

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null

        // Updates to an existing notification (progress, edits) shouldn't pop the island again.
        val hash = (title + "\u0000" + text).hashCode()
        val now = SystemClock.elapsedRealtime()
        val previous = recentlyShown[sbn.key]
        if (previous != null) {
            val onlyAlertOnce = n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0
            if (onlyAlertOnce || previous.first == hash || now - previous.second < 2_000) return null
        }
        recentlyShown[sbn.key] = hash to now
        if (recentlyShown.size > 200) recentlyShown.keys.take(100).forEach(recentlyShown::remove)

        val pm = packageManager
        val appInfo = runCatching { pm.getApplicationInfo(sbn.packageName, 0) }.getOrNull()
        val appLabel = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: sbn.packageName
        val appIcon = appInfo?.let { runCatching { pm.getApplicationIcon(it).toBitmap(96, 96) }.getOrNull() }

        return IslandEvent.Notification(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = appLabel,
            title = title,
            text = text,
            appIcon = appIcon,
            largeIcon = n.getLargeIcon()?.toBitmapOrNull(),
            contentIntent = n.contentIntent,
        )
    }

    private fun isMediaStyle(n: Notification): Boolean {
        val template = n.extras.getString(Notification.EXTRA_TEMPLATE) ?: return false
        return template.contains("MediaStyle")
    }

    private fun Icon.toBitmapOrNull(): Bitmap? =
        runCatching { loadDrawable(this@IslandNotificationListener)?.toBitmap(128, 128) }.getOrNull()
}

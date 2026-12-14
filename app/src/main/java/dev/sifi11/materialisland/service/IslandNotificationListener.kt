package dev.sifi11.materialisland.service

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap
import dev.sifi11.materialisland.island.IslandBus
import dev.sifi11.materialisland.island.IslandEvent
import dev.sifi11.materialisland.island.IslandPrefs
import dev.sifi11.materialisland.island.NotificationAction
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
        mediaTracker = MediaTracker(this, ComponentName(this, IslandNotificationListener::class.java))
            .also(MediaTracker::start)
        SystemPopups.sync(this, IslandPrefs(this), IslandBus.overlayRunning)
    }

    override fun onListenerDisconnected() {
        mediaTracker?.stop()
        mediaTracker = null
        SystemPopups.sync(this, IslandPrefs(this), IslandBus.overlayRunning)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) { toEvent(sbn)?.let(IslandBus::post) }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        recentlyShown.remove(sbn.key)
    }

    private fun toEvent(sbn: StatusBarNotification): IslandEvent.Notification? {
        val n = sbn.notification
        val pkg = sbn.packageName
        if (pkg == packageName || sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (n.category == Notification.CATEGORY_TRANSPORT ||
            n.extras.getString(Notification.EXTRA_TEMPLATE)?.contains("MediaStyle") == true) return null

        // Respect silent channels and Do Not Disturb.
        if (currentRanking?.getRanking(sbn.key, ranking) == true &&
            (ranking.importance < NotificationManager.IMPORTANCE_DEFAULT || !ranking.matchesInterruptionFilter())
        ) return null

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null

        // Updates to an existing notification (progress, edits) shouldn't pop the island again.
        val hash = "$title\u0000$text".hashCode()
        val now = SystemClock.elapsedRealtime()
        val previous = recentlyShown[sbn.key]
        if (previous != null && (n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 ||
                previous.first == hash || now - previous.second < 2_000)) return null
        recentlyShown[sbn.key] = hash to now
        if (recentlyShown.size > 200) recentlyShown.keys.take(100).forEach(recentlyShown::remove)

        val pm = packageManager
        val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
        return IslandEvent.Notification(
            key = sbn.key, packageName = pkg, title = title, text = text,
            appLabel = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: pkg,
            appIcon = appInfo?.let { runCatching { pm.getApplicationIcon(it).toBitmap(96, 96) }.getOrNull() },
            largeIcon = n.getLargeIcon()?.toBitmapOrNull(),
            contentIntent = n.contentIntent,
            // Buttons that need typed input (replies) can't be answered from the island.
            actions = n.actions.orEmpty()
                .filter { it.actionIntent != null && !it.title.isNullOrBlank() && it.remoteInputs.isNullOrEmpty() }
                .take(2)
                .map { NotificationAction(it.title.toString(), it.actionIntent) },
        )
    }

    private fun Icon.toBitmapOrNull() =
        runCatching { loadDrawable(this@IslandNotificationListener)?.toBitmap(128, 128) }.getOrNull()
}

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
import dev.sifi11.materialisland.island.LiveProgress
import dev.sifi11.materialisland.island.NotificationAction
import dev.sifi11.materialisland.island.ReplyAction
import kotlin.math.abs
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

    /** Notifications with a progress bar by key, least to most recently updated; the last one is shown. */
    private val progressing = LinkedHashMap<String, LiveProgress>()

    override fun onListenerConnected() {
        mediaTracker = MediaTracker(this, ComponentName(this, IslandNotificationListener::class.java))
            .also(MediaTracker::start)
        SystemPopups.sync(this, IslandPrefs(this), IslandBus.overlayRunning)
        // Pick up downloads that were already running before the listener (re)connected.
        runCatching { activeNotifications }.getOrNull()?.sortedBy { it.postTime }?.forEach(::trackProgress)
    }

    override fun onListenerDisconnected() {
        mediaTracker?.stop()
        mediaTracker = null
        progressing.clear()
        IslandBus.updateProgress(null)
        SystemPopups.sync(this, IslandPrefs(this), IslandBus.overlayRunning)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (trackProgress(sbn)) return
        toEvent(sbn)?.let(IslandBus::post)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        recentlyShown.remove(sbn.key)
        if (progressing.remove(sbn.key) != null) IslandBus.updateProgress(progressing.values.lastOrNull())
    }

    /**
     * Follows notifications that carry a progress bar (downloads, installs) instead of popping them.
     * Returns true when [sbn] is one, so it isn't also shown as a notification.
     */
    private fun trackProgress(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        val extras = n.extras
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val hasBar = max > 0 || indeterminate
        if (!hasBar || sbn.packageName == packageName || isMedia(n)) {
            // The bar went away (finished, or replaced by a plain notification): stop tracking it.
            if (progressing.remove(sbn.key) != null) IslandBus.updateProgress(progressing.values.lastOrNull())
            return false
        }
        if (!IslandPrefs(this).progress) return true

        val done = !indeterminate && extras.getInt(Notification.EXTRA_PROGRESS, 0) >= max
        if (done) {
            if (progressing.remove(sbn.key) != null) IslandBus.updateProgress(progressing.values.lastOrNull())
            return true
        }
        val fraction = if (indeterminate) null else (extras.getInt(Notification.EXTRA_PROGRESS, 0) / max.toFloat()).coerceIn(0f, 1f)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val previous = progressing[sbn.key]
        if (previous != null && previous.title == title && previous.fraction.isSameAs(fraction)) return true

        val pm = packageManager
        val appInfo = runCatching { pm.getApplicationInfo(sbn.packageName, 0) }.getOrNull()
        progressing.remove(sbn.key)
        progressing[sbn.key] = LiveProgress(
            key = sbn.key, packageName = sbn.packageName, title = title,
            appLabel = previous?.appLabel ?: appInfo?.let { pm.getApplicationLabel(it).toString() } ?: sbn.packageName,
            appIcon = previous?.appIcon ?: appInfo?.let { runCatching { pm.getApplicationIcon(it).toBitmap(96, 96) }.getOrNull() },
            fraction = fraction, contentIntent = n.contentIntent,
        )
        IslandBus.updateProgress(progressing.values.last())
        return true
    }

    /** Whether two progress values are within 1% of each other (or both unknown). */
    private fun Float?.isSameAs(other: Float?) = if (this == null || other == null) this == other else abs(this - other) < 0.01f

    private fun isMedia(n: Notification) = n.category == Notification.CATEGORY_TRANSPORT ||
        n.extras.getString(Notification.EXTRA_TEMPLATE)?.contains("MediaStyle") == true

    private fun toEvent(sbn: StatusBarNotification): IslandEvent.Notification? {
        val n = sbn.notification
        val pkg = sbn.packageName
        if (pkg == packageName || sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (isMedia(n)) return null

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
            // Other buttons that need typed input can't be answered from the island.
            actions = n.actions.orEmpty()
                .filter { it.actionIntent != null && !it.title.isNullOrBlank() && it.remoteInputs.isNullOrEmpty() }
                .take(2)
                .map { NotificationAction(it.title.toString(), it.actionIntent) },
            reply = if (IslandPrefs(this).replies) replyActionOf(n) else null,
        )
    }

    private fun replyActionOf(n: Notification): ReplyAction? {
        for (action in n.actions.orEmpty()) {
            val intent = action.actionIntent ?: continue
            val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput } ?: continue
            return ReplyAction(action.title?.toString().orEmpty().ifBlank { "Reply" }, intent, input)
        }
        return null
    }

    private fun Icon.toBitmapOrNull() =
        runCatching { loadDrawable(this@IslandNotificationListener)?.toBitmap(128, 128) }.getOrNull()
}

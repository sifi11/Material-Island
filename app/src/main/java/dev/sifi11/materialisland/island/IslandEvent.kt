package dev.sifi11.materialisland.island

import android.app.PendingIntent
import android.graphics.Bitmap

/** A short-lived thing the island pops out to show, then shrinks back from. */
sealed interface IslandEvent {
    /** How long the island stays open for this event unless the user dismisses it. */
    val durationMs: Long

    data class Notification(
        val key: String,
        val packageName: String,
        val appLabel: String,
        val title: String,
        val text: String,
        val appIcon: Bitmap?,
        val largeIcon: Bitmap?,
        val contentIntent: PendingIntent?,
        override val durationMs: Long = 5_000,
    ) : IslandEvent

    data class Charging(
        val connected: Boolean,
        val levelPercent: Int,
        override val durationMs: Long = 3_000,
    ) : IslandEvent

    data class Bluetooth(
        val connected: Boolean,
        val deviceName: String,
        val isAudioDevice: Boolean,
        override val durationMs: Long = 3_000,
    ) : IslandEvent

    data class Unlocked(
        override val durationMs: Long = 1_800,
    ) : IslandEvent
}

/** What is currently (or was most recently) playing, from the active media session. */
data class MediaInfo(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val durationMs: Long,
    val positionMs: Long,
    /** SystemClock.elapsedRealtime() at which [positionMs] was sampled. */
    val positionUpdatedAt: Long,
    val playbackSpeed: Float,
)

enum class MediaCommand { PlayPause, Next, Previous, OpenApp }

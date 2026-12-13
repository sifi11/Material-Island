package dev.sifi11.materialisland.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.graphics.scale
import dev.sifi11.materialisland.island.IslandBus
import dev.sifi11.materialisland.island.MediaCommand
import dev.sifi11.materialisland.island.MediaInfo

/**
 * Follows the active media sessions (needs notification-listener access) and publishes the one
 * that is playing to [IslandBus.media]. Also executes play/pause/skip commands from the island.
 */
class MediaTracker(
    private val context: Context,
    private val listenerComponent: ComponentName,
) {
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null
    private var cachedArtKey: Any? = null
    private var cachedArt: Bitmap? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = refresh(sessionManager.getActiveSessions(listenerComponent))
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { refresh(it) }

    fun start() {
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler)
            refresh(sessionManager.getActiveSessions(listenerComponent))
        } catch (e: SecurityException) {
            Log.w(TAG, "No access to media sessions", e)
        }
        IslandBus.mediaCommandHandler = ::execute
    }

    fun stop() {
        sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = emptyList()
        current = null
        IslandBus.mediaCommandHandler = null
        IslandBus.updateMedia(null)
    }

    private fun refresh(sessions: List<MediaController>?) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = sessions.orEmpty()
        controllers.forEach { it.registerCallback(callback, handler) }
        publish()
    }

    private fun publish() {
        val playing = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        // Prefer whatever is playing; otherwise stick with the last session if it is still around
        // (so a paused song keeps its controls for a bit).
        val chosen = playing
            ?: current?.let { cur -> controllers.firstOrNull { it.sessionToken == cur.sessionToken } }
        current = chosen
        IslandBus.updateMedia(chosen?.let(::toInfo))
    }

    private fun toInfo(controller: MediaController): MediaInfo? {
        val metadata = controller.metadata ?: return null
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: return null
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val state = controller.playbackState
        val pm = context.packageManager
        val appLabel = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(controller.packageName, 0)).toString()
        }.getOrDefault(controller.packageName)
        return MediaInfo(
            packageName = controller.packageName,
            appLabel = appLabel,
            title = title,
            artist = artist,
            art = artFor(metadata),
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
            positionMs = state?.position?.coerceAtLeast(0) ?: 0,
            positionUpdatedAt = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            playbackSpeed = state?.playbackSpeed ?: 1f,
        )
    }

    /** Album art, downscaled once per track so we are not shipping huge bitmaps around. */
    private fun artFor(metadata: MediaMetadata): Bitmap? {
        val source = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return null
        if (cachedArtKey === source) return cachedArt
        val maxSide = 192
        val scaled = if (source.width > maxSide || source.height > maxSide) {
            val ratio = maxSide.toFloat() / maxOf(source.width, source.height)
            source.scale((source.width * ratio).toInt().coerceAtLeast(1), (source.height * ratio).toInt().coerceAtLeast(1))
        } else {
            source
        }
        cachedArtKey = source
        cachedArt = scaled
        return scaled
    }

    private fun execute(command: MediaCommand) {
        val controller = current ?: return
        val controls = controller.transportControls
        when (command) {
            MediaCommand.PlayPause ->
                if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause() else controls.play()
            MediaCommand.Next -> controls.skipToNext()
            MediaCommand.Previous -> controls.skipToPrevious()
            MediaCommand.OpenApp -> runCatching {
                val sessionActivity = controller.sessionActivity
                if (sessionActivity != null) {
                    PendingIntents.sendAllowingBackgroundStart(sessionActivity)
                } else {
                    context.packageManager.getLaunchIntentForPackage(controller.packageName)?.let {
                        context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }.onFailure { Log.w(TAG, "Couldn't open media app", it) }
        }
    }

    private companion object {
        const val TAG = "MediaTracker"
    }
}

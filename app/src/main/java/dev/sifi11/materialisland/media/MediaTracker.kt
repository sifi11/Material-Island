package dev.sifi11.materialisland.media

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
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
 * that is playing to [IslandBus.media]; also executes play/pause/skip commands from the island.
 */
class MediaTracker(
    private val context: Context,
    private val listenerComponent: ComponentName,
) {
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null
    private var cachedArt: Pair<Any?, Bitmap?>? = null // source bitmap -> downscaled copy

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
        } catch (e: SecurityException) { Log.w(TAG, "No access to media sessions", e) }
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
        controllers = sessions.orEmpty().onEach { it.registerCallback(callback, handler) }
        publish()
    }

    private fun publish() {
        // Prefer a playing session; otherwise stick with the last active one (a paused song keeps its controls).
        val chosen = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: current?.let { cur -> controllers.firstOrNull { it.sessionToken == cur.sessionToken } }
        current = chosen
        IslandBus.updateMedia(chosen?.let(::toInfo))
    }

    private fun toInfo(controller: MediaController): MediaInfo? {
        val metadata = controller.metadata ?: return null
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val state = controller.playbackState
        val pm = context.packageManager
        val pkg = controller.packageName
        val appLabel = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
            .getOrDefault(pkg)
        return MediaInfo(
            pkg, appLabel, title,
            artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "",
            art = artFor(metadata), isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
            positionMs = state?.position?.coerceAtLeast(0) ?: 0, playbackSpeed = state?.playbackSpeed ?: 1f,
            positionUpdatedAt = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
        )
    }

    /** Album art, downscaled once per track so we are not shipping huge bitmaps around. */
    private fun artFor(metadata: MediaMetadata): Bitmap? {
        val source = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) ?: return null
        cachedArt?.takeIf { it.first === source }?.let { return it.second }
        val scaled = if (source.width <= 192 && source.height <= 192) source else {
            val ratio = 192f / maxOf(source.width, source.height)
            source.scale((source.width * ratio).toInt().coerceAtLeast(1), (source.height * ratio).toInt().coerceAtLeast(1))
        }
        return (source to scaled).also { cachedArt = it }.second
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
                controller.sessionActivity?.also(PendingIntents::sendAllowingBackgroundStart)
                    ?: context.packageManager.getLaunchIntentForPackage(controller.packageName)?.let {
                        context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
            }.onFailure { Log.w(TAG, "Couldn't open media app", it) }
        }
    }

    private companion object { const val TAG = "MediaTracker" }
}

/** Fires [intent] from the island; Android 14+ requires opting in to background activity starts,
 *  which the island may do because it is a visible overlay the user tapped. */
object PendingIntents {
    @Suppress("DEPRECATION")
    fun sendAllowingBackgroundStart(intent: PendingIntent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return intent.send()
        val options = ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        intent.send(null, 0, null, null, null, null, options.toBundle())
    }
}

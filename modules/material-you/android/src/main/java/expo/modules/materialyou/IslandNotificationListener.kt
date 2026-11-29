package expo.modules.materialyou

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * A single notification listener powers three features:
 *  - notification mirroring for the island
 *  - access to the system MediaSessionManager (required by Android)
 *  - the optional Samsung "hide the media notification" mode
 */
class IslandNotificationListener : NotificationListenerService() {

  companion object {
    @Volatile
    var instance: IslandNotificationListener? = null
      private set

    @Volatile
    var isConnected: Boolean = false
      private set

    const val PREFS = "material_island"
    const val KEY_HIDE_MEDIA = "hide_media_notification"
  }

  private val mainHandler = Handler(Looper.getMainLooper())
  private lateinit var mediaSessionManager: MediaSessionManager
  private val listenerComponent by lazy {
    ComponentName(this, IslandNotificationListener::class.java)
  }

  private var controller: MediaController? = null
  private var sessionsListenerRegistered = false
  private var lastMediaSignature: String? = null
  private var lastArtworkKey: String? = null
  private var lastArtworkUri: String? = null
  private var mediaSnapshot: Map<String, Any?> = emptyMap()

  private val iconCache = LruCache<String, String>(24)

  private val sessionsChangedListener =
    MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
      updateControllers(controllers)
    }

  private val controllerCallback = object : MediaController.Callback() {
    override fun onMetadataChanged(metadata: MediaMetadata?) {
      publishMedia()
    }

    override fun onPlaybackStateChanged(state: PlaybackState?) {
      publishMedia()
    }

    override fun onSessionDestroyed() {
      controller = null
      publishEmptyMedia()
    }
  }

  override fun onCreate() {
    super.onCreate()
    instance = this
    mediaSessionManager =
      getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
  }

  override fun onListenerConnected() {
    super.onListenerConnected()
    isConnected = true
    refreshSessions()
    MaterialYouEvents.emit("onListenerStateChanged", mapOf("connected" to true))
  }

  override fun onListenerDisconnected() {
    isConnected = false
    removeSessionsListener()
    detachController()
    publishEmptyMedia()
    MaterialYouEvents.emit("onListenerStateChanged", mapOf("connected" to false))
    super.onListenerDisconnected()
  }

  override fun onDestroy() {
    isConnected = false
    removeSessionsListener()
    detachController()
    instance = null
    super.onDestroy()
  }

  private fun refreshSessions() {
    if (!sessionsListenerRegistered) {
      try {
        mediaSessionManager.addOnActiveSessionsChangedListener(
          sessionsChangedListener,
          listenerComponent
        )
        sessionsListenerRegistered = true
      } catch (_: SecurityException) {
        // Permission revoked while running.
      } catch (_: Exception) {
        // Some OEMs throw for malformed components; fail quietly.
      }
    }
    try {
      updateControllers(mediaSessionManager.getActiveSessions(listenerComponent))
    } catch (_: SecurityException) {
      publishEmptyMedia()
    } catch (_: Exception) {
      publishEmptyMedia()
    }
  }

  private fun removeSessionsListener() {
    if (!sessionsListenerRegistered) return
    try {
      mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsChangedListener)
    } catch (_: Exception) {
    }
    sessionsListenerRegistered = false
  }

  private fun updateControllers(controllers: List<MediaController>?) {
    val list = controllers.orEmpty()
    if (list.isEmpty()) {
      detachController()
      publishEmptyMedia()
      return
    }
    val best = list.firstOrNull {
      it.playbackState?.state == PlaybackState.STATE_PLAYING
    } ?: list.first()

    if (controller?.sessionToken == best.sessionToken) {
      controller = best
      publishMedia()
      return
    }

    detachController()
    controller = best
    try {
      best.registerCallback(controllerCallback, mainHandler)
    } catch (_: Exception) {
      // Controller died between lookup and registration.
    }
    publishMedia()
  }

  private fun detachController() {
    try {
      controller?.unregisterCallback(controllerCallback)
    } catch (_: Exception) {
      // Ignore stale controllers.
    }
    controller = null
  }

  private fun publishEmptyMedia() {
    lastMediaSignature = "empty"
    lastArtworkKey = null
    lastArtworkUri = null
    mediaSnapshot = mapOf("hasMedia" to false)
    MaterialYouEvents.emit("onMediaChanged", mediaSnapshot)
  }

  private fun publishMedia() {
    val c = controller ?: run {
      publishEmptyMedia()
      return
    }
    val metadata = try {
      c.metadata
    } catch (_: Exception) {
      null
    }
    val playback = try {
      c.playbackState
    } catch (_: Exception) {
      null
    }
    if (metadata == null && playback == null) {
      publishEmptyMedia()
      return
    }

    val title = firstNonBlank(
      metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
      metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
      c.packageName
    )
    val artist = firstNonBlank(
      metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
      metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
      metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
      ""
    )
    val album = firstNonBlank(
      metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM),
      metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION),
      ""
    )
    val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    val state = playback?.state ?: PlaybackState.STATE_NONE
    val speed = playback?.playbackSpeed ?: 0f
    var position = playback?.position ?: 0L
    if (state == PlaybackState.STATE_PLAYING) {
      val delta = SystemClock.elapsedRealtime() - (playback?.lastPositionUpdateTime ?: 0L)
      position += (delta * max(0f, speed)).toLong()
    }
    if (duration > 0) position = position.coerceIn(0L, duration)

    val actions = playback?.actions ?: 0L
    val playing = state == PlaybackState.STATE_PLAYING
    val buffering = state == PlaybackState.STATE_BUFFERING ||
      state == PlaybackState.STATE_CONNECTING

    val artworkKey = "$title|$artist|$album|${metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)}"
    if (artworkKey != lastArtworkKey) {
      lastArtworkKey = artworkKey
      lastArtworkUri = try {
        artworkDataUri(metadata)
      } catch (_: Exception) {
        null
      }
    }

    val signature = "$artworkKey|$state|${position / 1000}|${duration / 1000}|$playing"
    val payload = mapOf<String, Any?>(
      "hasMedia" to true,
      "packageName" to c.packageName,
      "appName" to appLabel(c.packageName),
      "title" to title,
      "artist" to artist,
      "album" to album,
      "artwork" to lastArtworkUri,
      "isPlaying" to playing,
      "isBuffering" to buffering,
      "playbackState" to stateName(state),
      "position" to position,
      "duration" to duration,
      "speed" to speed,
      "canPlayPause" to ((actions and PlaybackState.ACTION_PLAY_PAUSE) != 0L ||
        (actions and PlaybackState.ACTION_PLAY) != 0L ||
        (actions and PlaybackState.ACTION_PAUSE) != 0L),
      "canSkipNext" to ((actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L),
      "canSkipPrevious" to ((actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L),
      "canSeek" to ((actions and PlaybackState.ACTION_SEEK_TO) != 0L),
      "updatedAt" to System.currentTimeMillis()
    )

    mediaSnapshot = payload
    if (signature != lastMediaSignature) {
      lastMediaSignature = signature
      MaterialYouEvents.emit("onMediaChanged", payload)
    }
  }

  fun currentMediaMap(): Map<String, Any?> =
    if (controller == null && mediaSnapshot.isEmpty()) mapOf("hasMedia" to false) else mediaSnapshot

  fun mediaPlayPause() {
    val c = controller ?: return
    try {
      if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
        c.transportControls.pause()
      } else {
        c.transportControls.play()
      }
    } catch (_: Exception) {
    }
  }

  fun mediaNext() {
    try {
      controller?.transportControls?.skipToNext()
    } catch (_: Exception) {
    }
  }

  fun mediaPrevious() {
    try {
      controller?.transportControls?.skipToPrevious()
    } catch (_: Exception) {
    }
  }

  fun mediaSeekTo(positionMs: Long) {
    try {
      controller?.transportControls?.seekTo(positionMs)
    } catch (_: Exception) {
    }
  }

  fun mediaStop() {
    try {
      controller?.transportControls?.stop()
    } catch (_: Exception) {
    }
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    val notification = sbn?.notification ?: return
    val extras = notification.extras
    val isMedia = notification.category == Notification.CATEGORY_TRANSPORT ||
      extras.containsKey(Notification.EXTRA_MEDIA_SESSION)

    // Refresh the media session shortly after a media notification arrives so
    // the island picks up apps that register their session lazily.
    if (isMedia) {
      mainHandler.postDelayed({ refreshSessions() }, 250)
      if (isHideMediaEnabled()) {
        // Best effort: Android blocks canceling ongoing media notifications on
        // many builds, but paused/clearable ones are dismissed successfully.
        try {
          cancelNotification(sbn.key)
        } catch (_: Exception) {
        }
      }
    }

    if (sbn.packageName == packageName) return
    if (isMedia) return
    if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
    if (extras.getBoolean("android.support.groupSummary", false)) return

    val title = firstNonBlank(
      extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
      extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
      ""
    )
    val text = firstNonBlank(
      extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
      extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
      extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
      extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
      ""
    )
    if (title.isBlank() && text.isBlank()) return

    val payload = mapOf<String, Any?>(
      "key" to sbn.key,
      "packageName" to sbn.packageName,
      "appName" to appLabel(sbn.packageName),
      "title" to title,
      "text" to text,
      "subText" to (extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""),
      "time" to sbn.postTime,
      "category" to (notification.category ?: ""),
      "channelId" to (if (Build.VERSION.SDK_INT >= 26) notification.channelId else ""),
      "isOngoing" to ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0),
      "isClearable" to sbn.isClearable,
      "priority" to notification.priority,
      "number" to notification.number,
      "color" to colorToHex(notification.color),
      "icon" to notificationIcon(sbn.packageName, notification)
    )
    MaterialYouEvents.emit("onNotificationPosted", payload)
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    val key = sbn?.key ?: return
    MaterialYouEvents.emit("onNotificationRemoved", mapOf("key" to key))
  }

  private fun isHideMediaEnabled(): Boolean =
    getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HIDE_MEDIA, false)

  private fun appLabel(pkg: String): String {
    return try {
      val pm = packageManager
      val info = pm.getApplicationInfo(pkg, 0)
      pm.getApplicationLabel(info).toString()
    } catch (_: Exception) {
      pkg
    }
  }

  private fun notificationIcon(pkg: String, notification: Notification): String? {
    iconCache.get(pkg)?.let { return it }
    val uri = try {
      val large = notification.getLargeIcon()
      val drawable: Drawable? = if (large != null) {
        large.loadDrawable(this)
      } else {
        packageManager.getApplicationIcon(pkg)
      }
      drawable?.let { bitmapToDataUri(drawableToBitmap(it, 96), Bitmap.CompressFormat.PNG) }
    } catch (_: Exception) {
      null
    }
    if (uri != null) iconCache.put(pkg, uri)
    return uri
  }

  private fun artworkDataUri(metadata: MediaMetadata?): String? {
    if (metadata == null) return null
    val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
      ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
      ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
      ?: return null
    return bitmapToDataUri(scaleBitmap(bitmap, 320), Bitmap.CompressFormat.JPEG)
  }

  private fun drawableToBitmap(drawable: Drawable, size: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
      return scaleBitmap(drawable.bitmap, size)
    }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return bitmap
  }

  private fun scaleBitmap(source: Bitmap, maxSize: Int): Bitmap {
    val width = source.width
    val height = source.height
    if (width <= 0 || height <= 0) return source
    val scale = maxSize.toFloat() / max(width, height).toFloat()
    if (scale >= 1f) return source
    return Bitmap.createScaledBitmap(
      source,
      max(1, (width * scale).toInt()),
      max(1, (height * scale).toInt()),
      true
    )
  }

  private fun bitmapToDataUri(bitmap: Bitmap, format: Bitmap.CompressFormat): String {
    val out = ByteArrayOutputStream()
    bitmap.compress(format, if (format == Bitmap.CompressFormat.PNG) 100 else 88, out)
    val mime = if (format == Bitmap.CompressFormat.PNG) "png" else "jpeg"
    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    return "data:image/$mime;base64,$encoded"
  }

  private fun colorToHex(color: Int): String {
    if (color == 0) return ""
    return String.format("#%06X", 0xFFFFFF and color)
  }

  private fun firstNonBlank(vararg values: String?): String =
    values.firstOrNull { !it.isNullOrBlank() } ?: ""

  private fun stateName(state: Int): String = when (state) {
    PlaybackState.STATE_PLAYING -> "playing"
    PlaybackState.STATE_PAUSED -> "paused"
    PlaybackState.STATE_STOPPED -> "stopped"
    PlaybackState.STATE_BUFFERING -> "buffering"
    PlaybackState.STATE_CONNECTING -> "connecting"
    PlaybackState.STATE_ERROR -> "error"
    PlaybackState.STATE_FAST_FORWARDING -> "fast_forwarding"
    PlaybackState.STATE_REWINDING -> "rewinding"
    PlaybackState.STATE_SKIPPING_TO_NEXT -> "skipping_next"
    PlaybackState.STATE_SKIPPING_TO_PREVIOUS -> "skipping_previous"
    else -> "none"
  }
}

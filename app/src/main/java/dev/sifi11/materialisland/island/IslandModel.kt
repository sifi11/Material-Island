package dev.sifi11.materialisland.island

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.runtime.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import design.dither.theme.DitherPalette
import design.dither.theme.ThemeMode
import kotlin.reflect.KProperty
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*

/** A short-lived thing the island pops out to show, then shrinks back from. */
sealed interface IslandEvent {
    /** How long the island stays open for this event unless the user dismisses it. */
    val durationMs: Long

    data class Notification(
        val key: String, val packageName: String, val appLabel: String, val title: String, val text: String,
        val appIcon: Bitmap?, val largeIcon: Bitmap?, val contentIntent: PendingIntent?,
        /** The notification's own buttons (up to two, without reply fields), shown under the text. */
        val actions: List<NotificationAction> = emptyList(),
        /** The notification's reply button, when it has one: answered from a text field in the card. */
        val reply: ReplyAction? = null,
        override val durationMs: Long = 5_000,
    ) : IslandEvent

    data class Charging(val connected: Boolean, val levelPercent: Int, override val durationMs: Long = 3_000) : IslandEvent

    data class Bluetooth(
        val connected: Boolean, val deviceName: String, val isAudioDevice: Boolean, override val durationMs: Long = 3_000,
    ) : IslandEvent

    data class Unlocked(override val durationMs: Long = 1_800) : IslandEvent

    /** The battery dropped past a warning level while not charging. */
    data class LowBattery(val levelPercent: Int, override val durationMs: Long = 4_000) : IslandEvent

    /** The phone switched between ring, vibrate and silent. */
    data class Ringer(val mode: RingerMode, override val durationMs: Long = 2_000) : IslandEvent
}

/** A button from a notification, such as "Mark as read" or "Archive". */
data class NotificationAction(val title: String, val intent: PendingIntent?)

/** A notification's "Reply" button: [intent] is sent with the typed text filled into [remoteInput]. */
data class ReplyAction(val title: String, val intent: PendingIntent, val remoteInput: RemoteInput)

/**
 * Something with progress that stays on the island while it runs: a download, an upload, an app
 * installing. Comes from ongoing notifications that carry a progress bar.
 */
data class LiveProgress(
    val key: String, val packageName: String, val appLabel: String, val title: String,
    val appIcon: Bitmap?,
    /** 0..1, or null when the app doesn't know how far along it is. */
    val fraction: Float?,
    val contentIntent: PendingIntent?,
)

/** What the quick controls card shows and changes. Brightness is null until the app may change it. */
data class QuickControls(
    val volume: Float = 0.5f,
    val brightness: Float? = null,
    val torchAvailable: Boolean = false,
    val torchOn: Boolean = false,
    /** 0..1 torch strength; only adjustable when [torchLevels] > 1. */
    val torchLevel: Float = 1f,
    val torchLevels: Int = 1,
)

/** The cards the island opens on its own, from the resting capsule, rather than for an event. */
enum class IslandPanel { Controls, Shortcuts }

/** An app pinned to the quick launch card. */
data class Shortcut(val packageName: String, val label: String, val icon: Bitmap?)

enum class RingerMode(val label: String) { Ring("Ring"), Vibrate("Vibrate"), Silent("Silent") }

/** What is currently (or was most recently) playing, from the active media session. */
data class MediaInfo(
    val packageName: String, val appLabel: String, val title: String, val artist: String, val art: Bitmap?,
    val isPlaying: Boolean, val durationMs: Long, val positionMs: Long,
    /** SystemClock.elapsedRealtime() at which [positionMs] was sampled. */
    val positionUpdatedAt: Long,
    val playbackSpeed: Float,
)

enum class MediaCommand { PlayPause, Next, Previous, OpenApp }

/**
 * In-process hub between the event sources (notification listener, broadcast receivers, the
 * settings screen's preview buttons) and the overlay that draws the island.
 */
object IslandBus {
    val events = MutableSharedFlow<IslandEvent>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _media = MutableStateFlow<MediaInfo?>(null)
    val media: StateFlow<MediaInfo?> = _media.asStateFlow()
    private val _progress = MutableStateFlow<LiveProgress?>(null)
    /** The running download (or other progress) the island tracks, set by the notification listener. */
    val progress: StateFlow<LiveProgress?> = _progress.asStateFlow()

    /** Set while the overlay is attached, so the app can tell whether previews will show. */
    @Volatile var overlayRunning = false

    /** Installed by the media tracker while the notification listener is connected. */
    @Volatile var mediaCommandHandler: ((MediaCommand) -> Unit)? = null

    fun post(event: IslandEvent) { events.tryEmit(event) }
    fun updateMedia(info: MediaInfo?) { _media.value = info }
    fun updateProgress(info: LiveProgress?) { _progress.value = info }
    fun sendMediaCommand(command: MediaCommand) { mediaCommandHandler?.invoke(command) }
}

/** How much room the compact island takes beside the camera. */
enum class IslandSize(val scale: Float) { Small(0.85f), Medium(1f), Large(1.2f) }

/** How quickly the island springs open and shut: scales the springs' stiffness. */
enum class AnimationSpeed(val stiffness: Float) { Relaxed(0.6f), Normal(1f), Brisk(1.6f) }

/** What a gesture on the resting island opens. */
enum class IdleGesture { Controls, Shortcuts, Nothing }

/**
 * Where the front camera is: the spot the island grows out of.
 *
 * @param xFraction horizontal center of the camera, as a fraction of the screen's width (0 = left edge).
 * @param centerY vertical center of the camera, from the top of the screen.
 */
data class CameraSpot(val xFraction: Float, val centerY: Dp, val width: Dp, val height: Dp = width) {
    companion object {
        val SizeRange = 6f..60f
        val DownRange = 0f..60f

        /** The camera cutout Android reports for the current window, or the middle of the status bar if there is none. */
        fun detect(windowManager: WindowManager, density: Float): CameraSpot {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val cutout = metrics.windowInsets.displayCutout?.boundingRectTop?.takeUnless { it.isEmpty }
            val statusBar = metrics.windowInsets.getInsets(WindowInsets.Type.statusBars()).top
            if (cutout == null) {
                return CameraSpot(0.5f, (statusBar / 2f / density).dp, 16.dp)
            }
            return CameraSpot(
                xFraction = (cutout.exactCenterX() - bounds.left) / bounds.width().coerceAtLeast(1),
                centerY = (cutout.exactCenterY() / density).dp,
                width = (cutout.width() / density).dp,
                height = (cutout.height() / density).dp,
            )
        }
    }
}

/** User settings, shared by the app and the overlay service. */
class IslandPrefs(context: Context) {
    val prefs: SharedPreferences = context.applicationContext.getSharedPreferences("island", Context.MODE_PRIVATE)

    var notifications by Flag(KEY_NOTIFICATIONS)
    var media by Flag(KEY_MEDIA)
    var charging by Flag(KEY_CHARGING)
    var bluetooth by Flag(KEY_BLUETOOTH)
    var unlock by Flag(KEY_UNLOCK)
    var lowBattery by Flag(KEY_LOW_BATTERY)
    var ringer by Flag(KEY_RINGER)
    /** Downloads and other ongoing progress stay on the island while they run. */
    var progress by Flag(KEY_PROGRESS)
    /** Notifications with a reply button can be answered from the island. */
    var replies by Flag(KEY_REPLIES)

    /** The Dither palette for the app and the island's cards. */
    var palette: DitherPalette
        get() = DitherPalette.entries.getOrElse(prefs.getInt(KEY_PALETTE, 0)) { DitherPalette.SLATE }
        set(value) = prefs.edit { putInt(KEY_PALETTE, value.ordinal) }

    /** Light or dark for the app. The island itself is always dark, to blend with the camera. */
    var themeMode: ThemeMode
        get() = ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME_MODE, 0)) { ThemeMode.SYSTEM }
        set(value) = prefs.edit { putInt(KEY_THEME_MODE, value.ordinal) }

    /** 0..1: how strong the pixel (dither) layer is; 0 turns it off. */
    var ditherIntensity: Float
        get() = prefs.getFloat(KEY_DITHER, 1f)
        set(value) = prefs.edit { putFloat(KEY_DITHER, value.coerceIn(0f, 1f)) }

    /** Wear Dither Launcher's theme instead of [ownLook], which is kept for when this is turned off. */
    var matchLauncher by Flag(KEY_MATCH_LAUNCHER)

    /** The launcher's theme when last heard from, so the island opens in it without waiting; null without a launcher. */
    var launcherLook: Look?
        get() = Look.read(prefs.getString(KEY_LAUNCHER_LOOK, null).orEmpty())
        set(value) { if (value != launcherLook) prefs.edit { putString(KEY_LAUNCHER_LOOK, value?.save()) } }

    /** The theme chosen in this app. */
    var ownLook: Look
        get() = Look(palette, themeMode, ditherIntensity)
        set(value) { palette = value.palette; themeMode = value.mode; ditherIntensity = value.dither }

    /** The theme to draw with. */
    val look: Look get() = launcherLook?.takeIf { matchLauncher } ?: ownLook

    var animationSpeed: AnimationSpeed
        get() = AnimationSpeed.entries.getOrElse(prefs.getInt(KEY_ANIMATION_SPEED, 1)) { AnimationSpeed.Normal }
        set(value) = prefs.edit { putInt(KEY_ANIMATION_SPEED, value.ordinal) }

    /** What tapping the resting island opens (it must be always visible to be tapped). */
    var idleTap: IdleGesture
        get() = IdleGesture.entries.getOrElse(prefs.getInt(KEY_IDLE_TAP, 0)) { IdleGesture.Controls }
        set(value) = prefs.edit { putInt(KEY_IDLE_TAP, value.ordinal) }

    /** What long-pressing or double-tapping the resting island opens. */
    var idleLongPress: IdleGesture
        get() = IdleGesture.entries.getOrElse(prefs.getInt(KEY_IDLE_LONG_PRESS, 1)) { IdleGesture.Shortcuts }
        set(value) = prefs.edit { putInt(KEY_IDLE_LONG_PRESS, value.ordinal) }

    /** Package names of the apps on the quick launch card, in order; at most [MaxShortcuts]. */
    var shortcuts: List<String>
        get() = prefs.getString(KEY_SHORTCUTS, null)?.split(',')?.filter { it.isNotBlank() } ?: emptyList()
        set(value) = prefs.edit { putString(KEY_SHORTCUTS, value.distinct().take(MaxShortcuts).joinToString(",")) }

    /** Keep a small black capsule around the camera even when nothing is happening. */
    var alwaysVisible by Flag(KEY_ALWAYS_VISIBLE, default = false)

    /** Hide Android's own notification pop-ups while the island shows notifications instead. */
    var replaceSystemPopups by Flag(KEY_REPLACE_POPUPS, default = false)

    /** Set while this app has turned the system pop-ups off, so they can be turned back on even after a crash. */
    var popupsSuppressed by Flag(KEY_POPUPS_SUPPRESSED, default = false)

    var size: IslandSize
        get() = IslandSize.entries.getOrElse(prefs.getInt(KEY_SIZE, 1)) { IslandSize.Medium }
        set(value) = prefs.edit { putInt(KEY_SIZE, value.ordinal) }

    /** Place the island at [customCamera] instead of the camera cutout Android reports. */
    var cameraCustom by Flag(KEY_CAMERA_CUSTOM, default = false)

    /** The camera position the user set by hand; null until they've set one. */
    var customCamera: CameraSpot?
        get() {
            val x = prefs.getFloat(KEY_CAMERA_X, -1f).takeIf { it >= 0f } ?: return null
            return CameraSpot(x, prefs.getFloat(KEY_CAMERA_Y, 16f).dp, prefs.getFloat(KEY_CAMERA_SIZE, 16f).dp)
        }
        set(value) = prefs.edit {
            if (value == null) {
                remove(KEY_CAMERA_X); remove(KEY_CAMERA_Y); remove(KEY_CAMERA_SIZE)
            } else {
                putFloat(KEY_CAMERA_X, value.xFraction.coerceIn(0f, 1f))
                putFloat(KEY_CAMERA_Y, value.centerY.value)
                putFloat(KEY_CAMERA_SIZE, value.width.value)
            }
        }

    /** Where the island should grow from: the custom spot when it's switched on, otherwise [detected]. */
    fun camera(detected: CameraSpot): CameraSpot = customCamera?.takeIf { cameraCustom } ?: detected

    fun allows(event: IslandEvent): Boolean = when (event) {
        is IslandEvent.Notification -> notifications
        is IslandEvent.Charging -> charging
        is IslandEvent.Bluetooth -> bluetooth
        is IslandEvent.Unlocked -> unlock
        is IslandEvent.LowBattery -> lowBattery
        is IslandEvent.Ringer -> ringer
    }

    private inner class Flag(private val key: String, private val default: Boolean = true) {
        operator fun getValue(owner: IslandPrefs, property: KProperty<*>) = prefs.getBoolean(key, default)
        operator fun setValue(owner: IslandPrefs, property: KProperty<*>, value: Boolean) =
            prefs.edit { putBoolean(key, value) }
    }

    companion object {
        const val KEY_NOTIFICATIONS = "notifications"
        const val KEY_MEDIA = "media"
        const val KEY_CHARGING = "charging"
        const val KEY_BLUETOOTH = "bluetooth"
        const val KEY_UNLOCK = "unlock"
        const val KEY_LOW_BATTERY = "low_battery"
        const val KEY_RINGER = "ringer"
        const val KEY_PROGRESS = "progress"
        const val KEY_REPLIES = "replies"
        const val KEY_PALETTE = "palette"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DITHER = "dither"
        const val KEY_MATCH_LAUNCHER = "match_launcher"
        const val KEY_LAUNCHER_LOOK = "launcher_look"
        /** Everything [look] depends on. */
        val LookKeys = setOf(KEY_PALETTE, KEY_THEME_MODE, KEY_DITHER, KEY_MATCH_LAUNCHER, KEY_LAUNCHER_LOOK)
        const val KEY_ANIMATION_SPEED = "animation_speed"
        const val KEY_IDLE_TAP = "idle_tap"
        const val KEY_IDLE_LONG_PRESS = "idle_long_press"
        const val KEY_SHORTCUTS = "shortcuts"
        const val MaxShortcuts = 6
        /** Kept from the old "show idle pill" switch so existing choices carry over. */
        const val KEY_ALWAYS_VISIBLE = "idle_pill"
        const val KEY_SIZE = "size"
        const val KEY_REPLACE_POPUPS = "replace_popups"
        const val KEY_POPUPS_SUPPRESSED = "popups_suppressed"
        const val KEY_CAMERA_CUSTOM = "camera_custom"
        const val KEY_CAMERA_X = "camera_x"
        const val KEY_CAMERA_Y = "camera_y"
        const val KEY_CAMERA_SIZE = "camera_size"
        val CameraKeys = setOf(KEY_CAMERA_CUSTOM, KEY_CAMERA_X, KEY_CAMERA_Y, KEY_CAMERA_SIZE)
    }
}

/** What the island is showing; also the key for its content cross-fades. */
sealed interface IslandContent {
    data object Idle : IslandContent
    /** [expanded] is set when a notification has been opened from its compact symbols into a card. */
    data class Event(val event: IslandEvent, val expanded: Boolean = false) : IslandContent
    data object MediaCompact : IslandContent
    data object MediaExpanded : IslandContent
    /** A download (or other progress) running: the app's icon and a progress ring. */
    data object Progress : IslandContent
    /** A card opened from the resting island: quick controls or the quick launch apps. */
    data class Panel(val panel: IslandPanel) : IslandContent
}

/** Measurements derived from the device's camera cutout. All x positions are from the screen's left edge. */
data class IslandGeometry(
    /** Width of the camera hole/notch the capsule wraps around. */
    val cameraWidth: Dp,
    /** Horizontal center of the camera. Not always the middle of the screen. */
    val cameraCenterX: Dp,
    /** Height of the resting capsule; also the height of the "camera row" when expanded. */
    val pillHeight: Dp,
    val screenWidth: Dp,
) {
    /** Width of the island when fully expanded: a card, not a banner across the screen. */
    val expandedWidth: Dp get() = minOf(screenWidth - EdgeMargin * 2, screenWidth * 0.8f, MaxExpandedWidth)

    companion object {
        val EdgeMargin = 8.dp
        val MaxExpandedWidth = 320.dp
        val Default = IslandGeometry(cameraWidth = 24.dp, cameraCenterX = 196.dp, pillHeight = 32.dp, screenWidth = 392.dp)

        /** Tallest the resting capsule gets, however tall the camera cutout is. */
        val MaxPillHeight = 40.dp

        /** Sizes the island to wrap around [camera], on screen and in the app's preview alike. */
        fun around(camera: CameraSpot, screenWidth: Dp) = IslandGeometry(
            cameraWidth = camera.width,
            cameraCenterX = screenWidth * camera.xFraction,
            pillHeight = (camera.height + 10.dp).coerceIn(28.dp, MaxPillHeight),
            screenWidth = screenWidth,
        )
    }
}

/** Everything the island composable renders; owned and mutated by the overlay service (or the in-app preview). */
@Stable
class IslandUiState {
    var geometry by mutableStateOf(IslandGeometry.Default)
    var current by mutableStateOf<IslandEvent?>(null)
    var media by mutableStateOf<MediaInfo?>(null)
    var mediaVisible by mutableStateOf(false)
    var mediaExpanded by mutableStateOf(false)
    var alwaysVisible by mutableStateOf(false)
    var size by mutableStateOf(IslandSize.Medium)
    /** The current notification has been opened into a card to read it. */
    var notificationExpanded by mutableStateOf(false)
    /** Briefly set while the camera position is being changed, so the island shows (and is outlined) where it sits. */
    var placing by mutableStateOf(false)
    /** True in landscape, where there is no camera at the top to grow out of. */
    var hidden by mutableStateOf(false)
    /** Bumped when the wallpaper/theme changes so colors are re-read. */
    var themeGeneration by mutableIntStateOf(0)

    var palette by mutableStateOf(DitherPalette.SLATE)
    var ditherIntensity by mutableFloatStateOf(1f)
    /** Puts on [look]; its light or dark mode is for the app only, as the island is always dark. */
    fun wear(look: Look) { palette = look.palette; ditherIntensity = look.dither }
    var animationSpeed by mutableStateOf(AnimationSpeed.Normal)
    /** What tapping, and long-pressing or double-tapping, the resting island opens. */
    var idleTap by mutableStateOf(IdleGesture.Controls)
    var idleLongPress by mutableStateOf(IdleGesture.Shortcuts)
    /** Whether the resting island answers taps (it does when it's always visible and a gesture is set). */
    val idleTouchable: Boolean get() = idleTap != IdleGesture.Nothing || idleLongPress != IdleGesture.Nothing

    /** The running download or other progress, shown when nothing else is. */
    var progress by mutableStateOf<LiveProgress?>(null)
    /** The card opened from the resting island, if any; it gives way to new events. */
    var panel by mutableStateOf<IslandPanel?>(null)
    var controls by mutableStateOf(QuickControls())
    var shortcuts by mutableStateOf(emptyList<Shortcut>())
    /** The reply field of the open notification card is showing (the window takes the keyboard). */
    var replying by mutableStateOf(false)

    val content: IslandContent
        get() = current?.let { IslandContent.Event(it, expanded = notificationExpanded && it is IslandEvent.Notification) }
            ?: panel?.let { IslandContent.Panel(it) }
            ?: when {
                mediaVisible && media != null -> if (mediaExpanded) IslandContent.MediaExpanded else IslandContent.MediaCompact
                progress != null -> IslandContent.Progress
                else -> IslandContent.Idle
            }

    /** Open as a card rather than a capsule. */
    val expanded: Boolean
        get() = content.let {
            it == IslandContent.MediaExpanded || it is IslandContent.Panel || (it as? IslandContent.Event)?.expanded == true
        }

    /** On screen as a capsule that may stay for hours: always visible, or beside music or a download. */
    val resting: Boolean
        get() = !hidden && !placing && !expanded && (content != IslandContent.Idle || alwaysVisible)

    val interactive: Boolean
        get() = !hidden && (content != IslandContent.Idle || (idleTouchable && alwaysVisible))

    /** Whether a gesture on the resting island opens a card for [gesture]: only while it's always visible. */
    fun canOpen(gesture: IdleGesture): Boolean =
        alwaysVisible && gesture != IdleGesture.Nothing && (idleTap == gesture || idleLongPress == gesture)
}

interface IslandActions {
    fun dismissCurrent()
    fun openNotification(event: IslandEvent.Notification)
    fun runNotificationAction(action: NotificationAction)
    fun media(command: MediaCommand)
    fun setMediaExpanded(expanded: Boolean)
    /** Opens the compact notification into a card with its text and buttons. */
    fun expandNotification()

    /** Opens a card from the resting island, or closes the open one with null. */
    fun openPanel(panel: IslandPanel?)
    fun launchShortcut(shortcut: Shortcut)
    fun setVolume(fraction: Float)
    fun setBrightness(fraction: Float)
    fun setTorch(on: Boolean, level: Float = 1f)
    /** Asks for the permission to change brightness (opens Android's settings page for it). */
    fun requestBrightnessAccess()
    /** Shows or hides the reply field; while it shows, the island's window takes the keyboard. */
    fun setReplying(replying: Boolean)
    fun sendReply(event: IslandEvent.Notification, text: String)
    fun openProgress(progress: LiveProgress)
}

package dev.sifi11.materialisland.island

import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the island asks of whatever it runs in: the phone does these for real, the app's preview pretends to. */
interface IslandEffects {
    fun openNotification(event: IslandEvent.Notification)
    fun runNotificationAction(action: NotificationAction)
    fun sendReply(event: IslandEvent.Notification, text: String)
    fun media(command: MediaCommand)
    fun openProgress(progress: LiveProgress)
    fun launchShortcut(shortcut: Shortcut)
    /** What the quick controls are at now, read as their card opens. */
    fun readControls(): QuickControls
    fun setVolume(fraction: Float)
    fun setBrightness(fraction: Float)
    fun setTorch(on: Boolean, level: Float)
    /** Asks for the permission to change brightness (opens Android's settings page for it). */
    fun requestBrightnessAccess()
}

/**
 * Decides what the island shows and for how long, on screen and in the app's preview alike. Events and
 * readings are pushed in, gestures call it, and what has to happen outside the island goes to [effects].
 *
 * It takes what it's given: whether a kind of event is switched on is for the caller to check.
 * Used from one thread, the one [scope] runs on; its timers end with [scope].
 */
@Stable
class IslandBehavior(private val scope: CoroutineScope, private val effects: IslandEffects) {
    var current by mutableStateOf<IslandEvent?>(null); private set
    /** The current notification has been opened into a card to read it. */
    private var notificationExpanded by mutableStateOf(false)
    /** The reply field of the open notification card is showing (the window takes the keyboard). */
    var replying by mutableStateOf(false); private set
    /** The card opened from the resting island, if any; it gives way to new events. */
    var panel by mutableStateOf<IslandPanel?>(null); private set
    var controls by mutableStateOf(QuickControls()); private set
    var media by mutableStateOf<MediaInfo?>(null); private set
    private var mediaVisible by mutableStateOf(false)
    var mediaExpanded by mutableStateOf(false); private set
    /** The running download or other progress, shown when nothing else is. */
    var progress by mutableStateOf<LiveProgress?>(null); private set
    /** Briefly set while the camera position is being changed, so the island shows (and is outlined) where it sits. */
    var placing by mutableStateOf(false); private set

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

    private val waiting = ArrayDeque<IslandEvent>()
    /** Runs from an event popping out until the island is ready for the next one. */
    private var eventJob: Job? = null
    private var panelJob: Job? = null
    private var mediaCollapseJob: Job? = null
    private var mediaHideJob: Job? = null
    private var placingJob: Job? = null

    // Events

    /** Pops out for [event], after the ones before it. */
    fun post(event: IslandEvent) {
        if (waiting.size == MaxWaiting) waiting.removeFirst()
        waiting.addLast(event)
        if (eventJob == null) showNext()
    }

    /** Pops out for [event] at once, in place of the current and waiting ones. */
    fun showNow(event: IslandEvent) {
        clearEvents()
        start(event)
    }

    /** Puts away the event or panel on top and any waiting events; music and downloads carry on underneath. */
    fun clearEvents() {
        waiting.clear()
        eventJob?.cancel()
        eventJob = null
        putAwayEvent()
        openPanel(null)
    }

    private fun showNext() {
        eventJob = null
        waiting.removeFirstOrNull()?.let(::start)
    }

    private fun start(event: IslandEvent) {
        notificationExpanded = false
        openPanel(null)
        current = event
        endEventIn(event.durationMs)
    }

    private fun endEventIn(ms: Long) {
        eventJob?.cancel()
        eventJob = scope.launch {
            delay(ms)
            // Still typing a reply: don't take the card away.
            while (replying) delay(ReplyingMs)
            endEvent()
        }
    }

    private fun endEvent() {
        putAwayEvent()
        eventJob?.cancel()
        eventJob = scope.launch {
            delay(BetweenEventsMs)
            showNext()
        }
    }

    private fun putAwayEvent() {
        replying = false
        current = null
        notificationExpanded = false
    }

    /** Puts away what's on top: the event, else the panel, else the open music card. */
    fun dismissCurrent() {
        if (current != null) endEvent()
        else if (panel != null) openPanel(null)
        else openMedia(false)
    }

    /** A tap anywhere else folds an open music card or panel back up, and puts the keyboard away. */
    fun onOutsideTouch() {
        if (mediaExpanded && current == null) openMedia(false)
        if (replying) showReplyField(false)
        if (panel != null) openPanel(null)
    }

    // Notifications

    /** Opens the compact notification into a card with its text and buttons, and gives it longer to be read. */
    fun expandNotification() {
        if (current !is IslandEvent.Notification) return
        notificationExpanded = true
        endEventIn(ExpandedNotificationMs)
    }

    fun openNotification(event: IslandEvent.Notification) {
        effects.openNotification(event)
        dismissCurrent()
    }

    fun runNotificationAction(action: NotificationAction) {
        effects.runNotificationAction(action)
        dismissCurrent()
    }

    /** Shows or hides the reply field; while it shows, the notification stays. */
    fun showReplyField(show: Boolean) { replying = show }

    fun sendReply(event: IslandEvent.Notification, text: String) {
        effects.sendReply(event, text)
        showReplyField(false)
        dismissCurrent()
    }

    // Music and progress

    /** What's playing now, or null when nothing is or music is switched off. */
    fun onMedia(info: MediaInfo?) {
        val previous = media
        media = info
        if (info == null) {
            mediaHideJob?.cancel()
            mediaVisible = false
            openMedia(false)
        } else if (info.isPlaying) {
            mediaHideJob?.cancel()
            val newTrack = previous == null || previous.title != info.title || previous.packageName != info.packageName
            // Music pops out compact (art beside the camera, equalizer on the other side); tap it for the controls.
            if (newTrack) openMedia(false)
            mediaVisible = true
        } else if (mediaHideJob?.isActive != true) {
            // Keep the paused song around for a while so it can be resumed from the island.
            mediaHideJob = scope.launch {
                delay(PausedMediaMs)
                mediaVisible = false
                openMedia(false)
            }
        }
    }

    fun media(command: MediaCommand) {
        effects.media(command)
        if (command == MediaCommand.OpenApp) openMedia(false)
        else if (mediaExpanded) openMedia(true, MediaUsedMs)
    }

    /** Opens the music card, which folds back up by itself, or folds it. */
    fun openMedia(open: Boolean) = openMedia(open, MediaOpenMs)

    private fun openMedia(open: Boolean, collapseMs: Long) {
        mediaCollapseJob?.cancel()
        mediaExpanded = open
        if (open) mediaCollapseJob = scope.launch { delay(collapseMs); mediaExpanded = false }
    }

    /** The running download (or other progress), or null when there is none or it is switched off. */
    fun onProgress(info: LiveProgress?) { progress = info }

    fun openProgress(progress: LiveProgress) = effects.openProgress(progress)

    // Panels

    /** Opens a card from the resting island, or closes the open one with null. */
    fun openPanel(panel: IslandPanel?) {
        if (panel == IslandPanel.Controls) controls = effects.readControls()
        this.panel = panel
        restartPanelTimer()
    }

    /** A panel closes by itself when left alone; touching a control starts the wait over. */
    private fun restartPanelTimer() {
        panelJob?.cancel()
        if (panel != null) panelJob = scope.launch { delay(PanelIdleMs); panel = null }
    }

    /** The quick controls changed outside the island, such as the flashlight from Android's own switch. */
    fun onControls(controls: QuickControls) { this.controls = controls }

    fun setVolume(fraction: Float) {
        effects.setVolume(fraction)
        controls = controls.copy(volume = fraction.coerceIn(0f, 1f))
        restartPanelTimer()
    }

    fun setBrightness(fraction: Float) {
        effects.setBrightness(fraction)
        controls = controls.copy(brightness = fraction.coerceIn(0f, 1f).takeIf { controls.brightness != null })
        restartPanelTimer()
    }

    fun setTorch(on: Boolean, level: Float = 1f) {
        effects.setTorch(on, level)
        controls = controls.copy(torchOn = on, torchLevel = level.coerceIn(0f, 1f))
        restartPanelTimer()
    }

    fun requestBrightnessAccess() {
        effects.requestBrightnessAccess()
        openPanel(null)
    }

    fun launchShortcut(shortcut: Shortcut) {
        effects.launchShortcut(shortcut)
        openPanel(null)
    }

    // Camera

    /** Shows and outlines the island for a moment, so it can be lined up with the camera while that's being set. */
    fun place() {
        placingJob?.cancel()
        placing = true
        placingJob = scope.launch { delay(PlacingMs); placing = false }
    }

    private companion object {
        const val MaxWaiting = 8
        /** Lets the shrink animation breathe before the next pop. */
        const val BetweenEventsMs = 300L
        const val ExpandedNotificationMs = 8_000L
        /** How often to look again whether a reply is still being typed. */
        const val ReplyingMs = 60_000L
        const val PanelIdleMs = 6_000L
        const val MediaOpenMs = 8_000L
        /** After using a button on the open music card. */
        const val MediaUsedMs = 6_000L
        const val PausedMediaMs = 20_000L
        const val PlacingMs = 2_500L
    }
}

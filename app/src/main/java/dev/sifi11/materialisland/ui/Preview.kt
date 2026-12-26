package dev.sifi11.materialisland.ui

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import design.dither.components.DitherChip
import design.dither.theme.Dither
import design.dither.theme.Radius
import dev.sifi11.materialisland.island.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** The in-app island, which behaves like the real one on pretend music and controls, so everything can be tried before it's enabled. */
@Stable
internal class IslandPreview(private val scope: CoroutineScope, prefs: IslandPrefs) {
    val state = IslandUiState().apply {
        alwaysVisible = prefs.alwaysVisible
        size = prefs.size
        wear(prefs.look)
        animationSpeed = prefs.animationSpeed
        idleTap = prefs.idleTap
        idleLongPress = prefs.idleLongPress
    }
    val island = IslandBehavior(scope, PretendEffects())
    /** The quick launch packages; [state]'s shortcuts are resolved from these (icons load off the main thread). */
    var shortcutPackages by mutableStateOf(prefs.shortcuts)
    /** The camera cutout Android reports, and the user's own camera spot when they've set one. */
    var detectedCamera by mutableStateOf<CameraSpot?>(null)
    var customCamera by mutableStateOf(prefs.customCamera?.takeIf { prefs.cameraCustom })
    /** The camera the real island wraps around, so the preview takes the same shape; null until it's been detected. */
    val camera: CameraSpot? get() = customCamera ?: detectedCamera
    private var songJob: Job? = null
    private var progressJob: Job? = null

    /** Opens a card the way a gesture does: from the resting island, with nothing else on it. */
    fun openFromRest(panel: IslandPanel) {
        island.clearEvents()
        endMusic()
        endDownload()
        island.openPanel(panel)
    }

    fun playMusic() {
        island.clearEvents()
        island.openMedia(false)
        play(
            MediaInfo(
                packageName = "preview", appLabel = "Music", title = "Midnight Drive", artist = "The Placeholders", art = null,
                isPlaying = true, durationMs = 214_000, positionMs = 48_000,
                positionUpdatedAt = SystemClock.elapsedRealtime(), playbackSpeed = 1f,
            ),
        )
    }

    /** Plays (or pauses) the sample song. It ends by itself, but not while its card is open. */
    private fun play(song: MediaInfo) {
        island.onMedia(song)
        songJob?.cancel()
        // Paused, the island puts it away by itself.
        if (song.isPlaying) songJob = scope.launch {
            delay(SampleSongMs)
            if (island.mediaExpanded) {
                snapshotFlow { island.mediaExpanded }.first { !it }
                delay(SampleSongEndMs)
            }
            island.onMedia(null)
        }
    }

    private fun endMusic() {
        songJob?.cancel()
        island.onMedia(null)
    }

    /** A pretend download that fills over a few seconds, then leaves. */
    fun download() {
        island.clearEvents()
        endMusic() // music would cover it
        endDownload()
        progressJob = scope.launch {
            val start = SystemClock.elapsedRealtime()
            while (true) {
                val fraction = ((SystemClock.elapsedRealtime() - start) / 6_000f).coerceAtMost(1f)
                island.onProgress(LiveProgress("preview", "preview", "Downloads", "Photos.zip", null, fraction, null))
                if (fraction >= 1f) break
                delay(100)
            }
            delay(800)
            island.onProgress(null)
        }
    }

    private fun endDownload() {
        progressJob?.cancel()
        island.onProgress(null)
    }

    /** Stands in for the phone: the controls only move here, and nothing is opened or sent. */
    private inner class PretendEffects : IslandEffects {
        private var controls = QuickControls(volume = 0.6f, brightness = 0.5f, torchAvailable = true, torchLevels = 5)

        override fun readControls() = controls
        override fun setVolume(fraction: Float) { controls = controls.copy(volume = fraction) }
        override fun setBrightness(fraction: Float) { controls = controls.copy(brightness = fraction) }
        override fun setTorch(on: Boolean, level: Float) { controls = controls.copy(torchOn = on, torchLevel = level) }

        override fun media(command: MediaCommand) {
            val song = island.media ?: return
            if (command != MediaCommand.PlayPause) return
            val now = SystemClock.elapsedRealtime()
            // Freeze the position where it is when pausing, rather than jumping back to the last sample.
            val position = if (song.isPlaying) song.positionMs + (now - song.positionUpdatedAt) else song.positionMs
            play(song.copy(isPlaying = !song.isPlaying, positionMs = position, positionUpdatedAt = now))
        }

        override fun openProgress(progress: LiveProgress) = endDownload()
        override fun openNotification(event: IslandEvent.Notification) = Unit
        override fun runNotificationAction(action: NotificationAction) = Unit
        override fun sendReply(event: IslandEvent.Notification, text: String) = Unit
        override fun launchShortcut(shortcut: Shortcut) = Unit
        override fun requestBrightnessAccess() = Unit
    }

    private companion object {
        const val SampleSongMs = 10_000L
        /** How much longer the sample song plays after its card has folded. */
        const val SampleSongEndMs = 2_000L
    }
}

/** Resolves package names to labels and icons, off the main thread; apps that were uninstalled are dropped. */
internal suspend fun resolveShortcuts(context: Context, packages: List<String>): List<Shortcut> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    packages.mapNotNull { pkg ->
        runCatching {
            val info = pm.getApplicationInfo(pkg, 0)
            Shortcut(pkg, info.loadLabel(pm).toString(), info.loadIcon(pm).toBitmap(96, 96))
        }.getOrNull()
    }
}

/** A sample Bluetooth pop-out, named after one of the user's own paired headphones when the app may read names. */
internal fun sampleBluetooth(context: Context): IslandEvent.Bluetooth {
    val name = runCatching {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices
            ?.firstOrNull { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
            ?.let { it.alias ?: it.name }
    }.getOrNull()
    return IslandEvent.Bluetooth(true, name ?: "Headphones", isAudioDevice = true)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreviewCard(preview: IslandPreview, onEvent: (IslandEvent) -> Unit) {
    val colors = Dither.colors
    // Here rather than in the settings, so the quick launch card has its apps on the home screen too.
    val context = LocalContext.current
    LaunchedEffect(preview.shortcutPackages) {
        preview.state.shortcuts = resolveShortcuts(context, preview.shortcutPackages)
    }
    val card = RoundedCornerShape(Radius.l)
    Column(Modifier.fillMaxWidth().background(colors.raised, card).border(Dp.Hairline, colors.hairline, card)) {
        val stage = RoundedCornerShape(Radius.m)
        BoxWithConstraints(
            // Tall enough for the tallest card, quick controls with the flashlight row.
            Modifier.fillMaxWidth().padding(12.dp).height(200.dp)
                .background(colors.high, stage).border(Dp.Hairline, colors.hairlineStrong, stage),
        ) {
            val width = maxWidth
            val camera = preview.camera
            LaunchedEffect(width, camera) {
                if (camera != null) preview.state.geometry = IslandGeometry.around(camera, width)
            }
            val cameraX = width * (camera?.xFraction ?: 0.5f)
            val cameraY = (preview.state.geometry.pillHeight - PreviewCamera) / 2
            Box(Modifier.fillMaxSize().padding(top = 8.dp)) {
                Island(preview.state, preview.island)
                // The "camera" the capsule wraps around, placed where the phone's own camera is.
                Box(Modifier.offset(x = cameraX - PreviewCamera / 2, y = cameraY).size(PreviewCamera).background(Color(0xFF0E0E12), RoundedCornerShape(6.dp)))
            }
        }
        Text(
            visibilityHint(preview.state),
            Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp),
            style = Dither.type.small, color = colors.textSecondary,
        )
        FlowRow(
            Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PreviewChip(Icons.Rounded.Notifications, "Notification") {
                onEvent(
                    IslandEvent.Notification(
                        key = "preview", packageName = "preview", appLabel = "Messages", title = "Sam",
                        text = "Are we still on for dinner tonight? I booked the place by the river 🍜",
                        appIcon = null, largeIcon = null, contentIntent = null,
                        actions = listOf(NotificationAction("Mark as read", null), NotificationAction("Reply later", null)),
                    ),
                )
            }
            PreviewChip(Icons.Rounded.MusicNote, "Music", preview::playMusic)
            PreviewChip(Icons.Rounded.BatteryChargingFull, "Charging") { onEvent(IslandEvent.Charging(true, 64)) }
            val context = LocalContext.current
            PreviewChip(Icons.Rounded.Bluetooth, "Bluetooth") { onEvent(sampleBluetooth(context)) }
            PreviewChip(Icons.Rounded.LockOpen, "Unlock") { onEvent(IslandEvent.Unlocked()) }
            PreviewChip(Icons.Rounded.BatteryAlert, "Low battery") { onEvent(IslandEvent.LowBattery(15)) }
            PreviewChip(Icons.Rounded.Vibration, "Vibrate") { onEvent(IslandEvent.Ringer(RingerMode.Vibrate)) }
            PreviewChip(Icons.Rounded.NotificationsActive, "Ring") { onEvent(IslandEvent.Ringer(RingerMode.Ring)) }
            // Only the cards the resting island would open with the current settings.
            if (preview.state.canOpen(IdleGesture.Controls)) {
                PreviewChip(Icons.Rounded.Tune, "Controls") { preview.openFromRest(IslandPanel.Controls) }
            }
            if (preview.state.canOpen(IdleGesture.Shortcuts)) {
                PreviewChip(Icons.Rounded.Apps, "Quick launch") { preview.openFromRest(IslandPanel.Shortcuts) }
            }
            PreviewChip(Icons.Rounded.Download, "Download", preview::download)
        }
    }
}

/** Says what the island does between events, with the current visibility and gestures. */
private fun visibilityHint(state: IslandUiState): String {
    if (!state.alwaysVisible) {
        return "When needed: hidden until something happens. Controls and quick launch need “Always visible” in Settings."
    }
    val gestures = listOf("tap" to state.idleTap, "long-press or double-tap" to state.idleLongPress)
        .filter { it.second != IdleGesture.Nothing }
        .joinToString(", ") { (gesture, opens) -> "$gesture for ${GestureLabels.getValue(opens).lowercase()}" }
    return "Always visible: rests around the camera" + if (gestures.isEmpty()) "." else "; $gestures."
}

private val PreviewCamera: Dp = 12.dp

/** A button that plays a sample, so it is never "selected". */
@Composable
private fun PreviewChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    DitherChip(label, selected = false, onClick = onClick, icon = icon)

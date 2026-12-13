package dev.sifi11.materialisland.island

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class IslandMode { Idle, Compact, Expanded }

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
    }
}

/** Everything the island composable renders; owned and mutated by the overlay service. */
@Stable
class IslandUiState {
    var geometry by mutableStateOf(IslandGeometry.Default)
    var current by mutableStateOf<IslandEvent?>(null)
    var media by mutableStateOf<MediaInfo?>(null)
    var mediaVisible by mutableStateOf(false)
    var mediaExpanded by mutableStateOf(false)
    var showIdlePill by mutableStateOf(false)
    /** True in landscape, where there is no camera at the top to grow out of. */
    var hidden by mutableStateOf(false)
    /** Bumped when the wallpaper/theme changes so dynamic colors are re-read. */
    var themeGeneration by mutableStateOf(0)

    val mode: IslandMode
        get() {
            val event = current
            return when {
                event is IslandEvent.Notification -> IslandMode.Expanded
                event != null -> IslandMode.Compact
                mediaVisible && media != null && mediaExpanded -> IslandMode.Expanded
                mediaVisible && media != null -> IslandMode.Compact
                else -> IslandMode.Idle
            }
        }

    /** Whether the overlay window should accept touches at all. */
    val interactive: Boolean
        get() = !hidden && mode != IslandMode.Idle
}

interface IslandActions {
    fun dismissCurrent()
    fun openNotification(event: IslandEvent.Notification)
    fun media(command: MediaCommand)
    fun setMediaExpanded(expanded: Boolean)
}

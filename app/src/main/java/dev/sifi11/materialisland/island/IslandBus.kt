package dev.sifi11.materialisland.island

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process hub between the event sources (notification listener, broadcast receivers, the
 * settings screen's preview buttons) and the overlay that draws the island.
 */
object IslandBus {
    private val _events = MutableSharedFlow<IslandEvent>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<IslandEvent> = _events.asSharedFlow()

    private val _media = MutableStateFlow<MediaInfo?>(null)
    val media: StateFlow<MediaInfo?> = _media.asStateFlow()

    /** Set while the overlay is attached, so the settings screen can tell whether previews will show. */
    @Volatile
    var overlayRunning: Boolean = false

    /** Installed by the media tracker while the notification listener is connected. */
    @Volatile
    var mediaCommandHandler: ((MediaCommand) -> Unit)? = null

    fun post(event: IslandEvent) {
        _events.tryEmit(event)
    }

    fun updateMedia(info: MediaInfo?) {
        _media.value = info
    }

    fun sendMediaCommand(command: MediaCommand) {
        mediaCommandHandler?.invoke(command)
    }
}

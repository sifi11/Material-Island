package dev.sifi11.materialisland.island

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import design.dither.components.CircleButtonFrame
import design.dither.components.CircleIconButton
import design.dither.components.CircleSize
import design.dither.components.CircleStyle
import design.dither.components.CircleToggle
import design.dither.components.DitherTextField
import design.dither.components.Equalizer
import design.dither.components.Overline
import design.dither.components.PillButton
import design.dither.components.PillStyle
import design.dither.components.PlayPauseIcon
import design.dither.components.SeekBar
import design.dither.components.tappable
import design.dither.dither.DitherProgressBar
import design.dither.dither.ditherReveal
import design.dither.shapes.Shapes
import design.dither.shapes.toShape
import design.dither.theme.Dither
import design.dither.theme.DitherIndication
import design.dither.theme.DitherPalette
import design.dither.theme.DitherType
import design.dither.theme.LocalDither
import design.dither.theme.LocalDitherColors
import design.dither.theme.LocalDitherType
import design.dither.theme.Radius
import design.dither.theme.blackened
import design.dither.theme.variant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A compact island holds just one tiny symbol on each side of the camera, so it stays well clear of
 * the clock and notification icons on the left and the status icons on the right. The size setting
 * scales the symbols (and so the island) up or down.
 */
private val SymbolSize = 16.dp
/** Between a symbol and the island's rounded end. */
private val SymbolPadding = 5.dp
/** Between a symbol and the camera. */
private val SymbolGap = 3.dp
/** Between the two symbols when the camera is too near a screen edge for one on each side. */
private val SymbolsTogether = 4.dp
private val NotificationBodyHeight = 84.dp
/** Extra room under a notification for its buttons, or for the reply field. */
private val NotificationActionsHeight = 46.dp
private val ReplyFieldHeight = 60.dp
private val MediaBodyHeight = 100.dp
private val ControlRowHeight = 44.dp
private val ShortcutsBodyHeight = 72.dp
private val CardCorner = Radius.xl

/** Where the camera's center sits, measured from the island's own left edge. */
private val LocalCameraX = staticCompositionLocalOf { 0.dp }
/** How big the compact symbols are, after the size setting. */
private val LocalSymbolSize = staticCompositionLocalOf { SymbolSize }

private data class IslandBox(val width: Dp, val height: Dp, val centerX: Dp)

/**
 * The island: a black capsule that wraps the front camera and springs open into a card, drawn in
 * the Dither design system: flat true black with a hairline edge (no shadow), the palette's
 * accent, Geist type, and cards that develop in through the dither matrix.
 *
 * @param onBoundsChanged called every frame with the island's animated left edge (from the
 *   screen's left), width and height, so an overlay window can wrap it tightly. When null, the
 *   island offsets itself instead, which is what an in-app preview in a full-width box wants.
 */
@Composable
fun Island(
    state: IslandUiState,
    actions: IslandActions,
    modifier: Modifier = Modifier,
    onBoundsChanged: ((left: Dp, width: Dp, height: Dp) -> Unit)? = null,
) = IslandTheme(state.palette, state.ditherIntensity) {
    val colors = Dither.colors
    val g = state.geometry
    val content = state.content
    val target = boxFor(content, state)

    // One calm spring for the capsule's size and place: it settles without wobbling the camera hole,
    // and the speed setting makes it stiffer or softer. The symbols inside do the bouncing.
    val stiffness = 380f * state.animationSpeed.stiffness
    val spatial = remember(stiffness) { spring<Dp>(dampingRatio = 0.78f, stiffness = stiffness) }
    val width by animateDpAsState(target.width, spatial, label = "width")
    val height by animateDpAsState(target.height, spatial, label = "height")
    val centerX by animateDpAsState(target.centerX, spatial, label = "centerX")
    val expanded = state.expanded
    val corner by animateDpAsState(if (expanded) CardCorner else g.pillHeight / 2, spatial, label = "corner")
    // Depth in Dither is a hairline, not a shadow. While the camera spot is set, the accent outlines it.
    val edge by animateColorAsState(
        when {
            state.placing -> colors.accent
            expanded -> colors.hairlineStrong
            else -> Color.Transparent
        },
        label = "edge",
    )
    val visible = !state.hidden && (content != IslandContent.Idle || state.alwaysVisible || state.placing)
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "alpha")

    val position = if (onBoundsChanged != null) {
        val callback by rememberUpdatedState(onBoundsChanged)
        LaunchedEffect(Unit) {
            snapshotFlow { Triple(centerX - width / 2, width, height) }.collect { (l, w, h) -> callback(l, w, h) }
        }
        // The window has a fixed size; let the card be smaller than it rather than stretched to fill it.
        Modifier.wrapContentSize(Alignment.TopStart)
    } else {
        Modifier.offset { IntOffset((centerX - width / 2).roundToPx(), 0) }
    }

    val shown by rememberUpdatedState(content)
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(corner)
    fun idleGesture(gesture: IdleGesture) {
        val panel = when (gesture) {
            IdleGesture.Controls -> IslandPanel.Controls
            IdleGesture.Shortcuts -> IslandPanel.Shortcuts
            IdleGesture.Nothing -> return
        }
        actions.openPanel(panel)
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
    }
    Box(
        modifier
            .then(position)
            .size(width, height)
            .graphicsLayer { this.alpha = alpha }
            .clip(shape)
            .background(Color.Black)
            .border(Dp.Hairline, edge, shape)
            // No onDoubleTap here: it would hold back every tap, also on music and notifications. Only a tap on the
            // resting island waits for a second one, so a double tap never flashes the card a single tap opens.
            // Hidden, or resting with no gestures set, it lets touches through, as the overlay's window does.
            .pointerInput(state.interactive) {
                if (!state.interactive) return@pointerInput
                val scope = CoroutineScope(currentCoroutineContext())
                var waitingTap: Job? = null
                var second = false
                detectTapGestures(
                    // Touching down again is enough to call off the waiting tap, however long the finger stays.
                    onPress = {
                        second = waitingTap?.isActive == true
                        waitingTap?.cancel()
                    },
                    onTap = {
                        val now = shown
                        when {
                            now != IslandContent.Idle -> onTap(now, state, actions)
                            second -> idleGesture(state.idleLongPress)
                            // Nothing else a second tap could open, so no need to wait for one.
                            state.idleLongPress == IdleGesture.Nothing || state.idleLongPress == state.idleTap ->
                                idleGesture(state.idleTap)
                            else -> waitingTap = scope.launch {
                                delay(viewConfiguration.doubleTapTimeoutMillis)
                                if (shown == IslandContent.Idle) idleGesture(state.idleTap)
                            }
                        }
                    },
                    onLongPress = {
                        when (val now = shown) {
                            IslandContent.Idle -> return@detectTapGestures idleGesture(state.idleLongPress)
                            IslandContent.MediaCompact, IslandContent.MediaExpanded -> actions.media(MediaCommand.OpenApp)
                            IslandContent.Progress -> state.progress?.let(actions::openProgress)
                            is IslandContent.Panel -> actions.openPanel(null)
                            else -> if (now.isCompactNotification) actions.expandNotification() else return@detectTapGestures
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                )
            }
            .pointerInput(state.interactive) {
                if (!state.interactive) return@pointerInput
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDrag = { change, amount -> dx += amount.x; dy += amount.y; change.consume() },
                    onDragEnd = end@{
                        val threshold = 24.dp.toPx()
                        val now = shown
                        val music = now == IslandContent.MediaCompact || now == IslandContent.MediaExpanded
                        when {
                            // Sideways on the music island changes track: left for the next one, right for the previous.
                            music && abs(dx) > abs(dy) && abs(dx) > threshold ->
                                actions.media(if (dx < 0) MediaCommand.Next else MediaCommand.Previous)
                            dy < -threshold -> actions.dismissCurrent()
                            dy > threshold && now == IslandContent.Idle -> idleGesture(state.idleTap)
                            dy > threshold && now == IslandContent.MediaCompact -> actions.setMediaExpanded(true)
                            dy > threshold && now.isCompactNotification -> actions.expandNotification()
                            else -> return@end
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedContent(
            targetState = content,
            contentKey = { it.contentKey },
            transitionSpec = {
                // Cards develop in through the dither matrix (below); compact symbols pop in on their own.
                val enter = if (targetState.isCard) fadeIn(tween(1)) else fadeIn(tween(160, delayMillis = 60))
                (enter togetherWith fadeOut(tween(90))).using(null)
            },
            label = "content",
        ) { shownContent ->
            // Lay content out at its final size so text doesn't reflow while the capsule morphs.
            val box = boxFor(shownContent, state)
            val reveal = if (!shownContent.isCard) null else transition.animateFloat(
                transitionSpec = {
                    if (targetState == EnterExitState.Visible) tween(460, delayMillis = 70, easing = LinearEasing) else tween(90)
                },
                label = "reveal",
            ) { if (it == EnterExitState.Visible) 1f else 0f }
            CompositionLocalProvider(
                LocalCameraX provides g.cameraCenterX - box.centerX + box.width / 2,
                LocalSymbolSize provides SymbolSize * state.size.scale,
            ) {
                val fixedSize = Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize(box.width, box.height)
                val develop = if (reveal != null) Modifier.ditherReveal { reveal.value } else Modifier
                Box(Modifier.fillMaxSize().then(fixedSize).then(develop)) {
                    when (shownContent) {
                        IslandContent.Idle -> Unit
                        is IslandContent.Event -> EventContent(shownContent, state, actions)
                        IslandContent.MediaCompact -> state.media?.let { MediaCompactContent(it, g) }
                        IslandContent.MediaExpanded -> state.media?.let { MediaExpandedContent(it, g, actions) }
                        IslandContent.Progress -> state.progress?.let { ProgressCompactContent(it, g) }
                        is IslandContent.Panel -> when (shownContent.panel) {
                            IslandPanel.Controls -> ControlsContent(state.controls, g, actions)
                            IslandPanel.Shortcuts -> ShortcutsContent(state.shortcuts, g, actions)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dither, dark on true black, for the island alone. It provides Dither's locals directly rather
 * than through DitherTheme, which would also restyle the host activity's status bar icons
 * whenever the in-app preview recomposes.
 */
@Composable
private fun IslandTheme(palette: DitherPalette, intensity: Float, content: @Composable () -> Unit) {
    val colors = remember(palette) { palette.variant(dark = true).blackened() }
    val type = remember { DitherType() }
    val scheme = remember(colors) {
        darkColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent, background = Color.Black, surface = Color.Black,
            onSurface = colors.text, onSurfaceVariant = colors.textSecondary, error = colors.danger,
        )
    }
    CompositionLocalProvider(
        LocalDitherColors provides colors,
        LocalDitherType provides type,
        LocalDither provides intensity.coerceIn(0f, 1f),
    ) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(
                LocalContentColor provides colors.text,
                LocalIndication provides DitherIndication(colors.text),
                content = content,
            )
        }
    }
}

private val IslandContent.isCompactNotification: Boolean
    get() = this is IslandContent.Event && event is IslandEvent.Notification && !expanded

private val IslandContent.isCard: Boolean
    get() = this == IslandContent.MediaExpanded || this is IslandContent.Panel || (this as? IslandContent.Event)?.expanded == true

/** The same event opening into its card swaps content; a progress update or new song doesn't. */
private val IslandContent.contentKey: Any
    get() = when (this) {
        is IslandContent.Event -> event.hashCode() to expanded
        else -> this
    }

/** Size of the island for [content], centered on the camera but kept fully on screen. */
private fun boxFor(content: IslandContent, state: IslandUiState): IslandBox {
    val g = state.geometry
    val (w, h) = when (content) {
        // The idle pill always hugs the camera exactly.
        IslandContent.Idle -> return IslandBox(max(g.pillHeight, g.cameraWidth + 12.dp), g.pillHeight, g.cameraCenterX)
        IslandContent.MediaCompact, IslandContent.Progress -> return compactBox(g, state.size)
        IslandContent.MediaExpanded -> g.expandedWidth to g.pillHeight + MediaBodyHeight
        is IslandContent.Panel -> g.expandedWidth to g.pillHeight + when (content.panel) {
            IslandPanel.Controls -> ControlRowHeight * (if (state.controls.torchAvailable) 3 else 2) + 12.dp
            IslandPanel.Shortcuts -> ShortcutsBodyHeight
        }
        is IslandContent.Event -> {
            if (!content.expanded) return compactBox(g, state.size)
            val event = content.event as? IslandEvent.Notification
            val buttons = event != null && (event.actions.isNotEmpty() || event.reply != null)
            val extra = when {
                state.replying -> ReplyFieldHeight
                buttons -> NotificationActionsHeight
                else -> 0.dp
            }
            g.expandedWidth to g.pillHeight + NotificationBodyHeight + extra
        }
    }
    val minCenter = IslandGeometry.EdgeMargin + w / 2
    val maxCenter = max(minCenter, g.screenWidth - IslandGeometry.EdgeMargin - w / 2)
    return IslandBox(w, h, g.cameraCenterX.coerceIn(minCenter, maxCenter))
}

/**
 * A compact island: one symbol on each side of the camera. If the camera is too close to a screen
 * edge for a symbol to fit on that side, the island grows the other way and both symbols go there.
 */
private fun compactBox(g: IslandGeometry, size: IslandSize): IslandBox {
    val symbol = SymbolSize * size.scale
    val side = symbol + SymbolPadding + SymbolGap
    val minLeft = IslandGeometry.EdgeMargin
    val maxRight = g.screenWidth - IslandGeometry.EdgeMargin
    val cameraLeft = g.cameraCenterX - g.cameraWidth / 2
    val cameraRight = g.cameraCenterX + g.cameraWidth / 2
    // Room for both symbols on one side of the camera.
    val bothSides = side + symbol + SymbolsTogether
    var left = cameraLeft - side
    var right = cameraRight + side
    if (left < minLeft) {
        left = minLeft
        right = max(right, cameraRight + bothSides)
    } else if (right > maxRight) {
        right = maxRight
        left = max(minLeft, min(left, cameraLeft - bothSides))
    }
    return IslandBox(right - left, g.pillHeight, (left + right) / 2)
}

private fun onTap(content: IslandContent, state: IslandUiState, actions: IslandActions) = when (content) {
    is IslandContent.Event -> content.event.let { if (it is IslandEvent.Notification) actions.openNotification(it) else actions.dismissCurrent() }
    IslandContent.MediaCompact -> actions.setMediaExpanded(true)
    IslandContent.MediaExpanded -> actions.setMediaExpanded(false)
    IslandContent.Progress -> state.progress?.let(actions::openProgress) ?: Unit
    // Taps between a card's controls do nothing; swipe up, long-press or tap outside to close it.
    is IslandContent.Panel, IslandContent.Idle -> Unit
}

/**
 * Content split around the camera: something on the left of the lens, something on the right.
 * If the camera is too close to one end of the island (off-center cameras), both go on the other side.
 */
@Composable
private fun SplitAroundCamera(
    geometry: IslandGeometry,
    expanded: Boolean,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit,
) {
    val padding = if (expanded) 18.dp else SymbolPadding
    val gap = if (expanded) 6.dp else SymbolGap
    val minSpace = if (expanded) 16.dp else LocalSymbolSize.current * 0.75f
    val cameraX = LocalCameraX.current
    val modifier = if (expanded) Modifier.fillMaxWidth().height(geometry.pillHeight) else Modifier.fillMaxSize()
    BoxWithConstraints(modifier) {
        val leftSpace = (cameraX - geometry.cameraWidth / 2 - gap - padding).coerceAtLeast(0.dp)
        val rightSpace = (maxWidth - cameraX - geometry.cameraWidth / 2 - gap - padding).coerceAtLeast(0.dp)
        val leftSide = Modifier.align(Alignment.CenterStart).padding(start = padding).width(leftSpace)
        val rightSide = Modifier.align(Alignment.CenterEnd).padding(end = padding).width(rightSpace)
        val together = if (expanded) 8.dp else SymbolsTogether
        // A card's header spreads its two ends apart; compact symbols stay side by side.
        val arrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Start
        when {
            leftSpace >= minSpace && rightSpace >= minSpace -> {
                Box(leftSide, contentAlignment = Alignment.CenterStart) { left() }
                Box(rightSide, contentAlignment = Alignment.CenterEnd) { right() }
            }
            leftSpace < minSpace -> Row(rightSide, horizontalArrangement = arrangement, verticalAlignment = Alignment.CenterVertically) {
                left()
                Spacer(Modifier.width(together))
                Box(Modifier.weight(1f, fill = false)) { right() }
            }
            else -> Row(leftSide, horizontalArrangement = arrangement, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f, fill = false)) { left() }
                Spacer(Modifier.width(together))
                right()
            }
        }
    }
}

/** A card's top row, beside the camera: an overline label on one side, something small on the other. */
@Composable
private fun CardHeader(geometry: IslandGeometry, label: String, right: @Composable () -> Unit = {}) =
    SplitAroundCamera(geometry, expanded = true, left = { Overline(label) }, right = right)

/**
 * Compact events: one tiny animated symbol on each side of the camera, no words. A notification
 * opens into a card with its text when swiped down or long-pressed.
 */
@Composable
private fun EventContent(content: IslandContent.Event, state: IslandUiState, actions: IslandActions) {
    val event = content.event
    val geometry = state.geometry
    if (event is IslandEvent.Notification) {
        return if (content.expanded) NotificationContent(event, geometry, state.replying, actions)
        else NotificationCompactContent(event, geometry)
    }
    val colors = Dither.colors
    val left: @Composable () -> Unit
    val right: @Composable () -> Unit
    when (event) {
        is IslandEvent.Unlocked -> {
            left = { UnlockSymbol(colors.accent) }
            right = { CheckSymbol(colors.accent, delayMs = 480) }
        }
        is IslandEvent.Charging -> if (event.connected) {
            left = { BatterySymbol(event.levelPercent, colors.positive) }
            right = { SymbolIcon(Icons.Rounded.Bolt, colors.positive, delayMs = 140, motion = Motion.Pulse) }
        } else {
            left = { BatterySymbol(event.levelPercent, colors.textSecondary) }
            right = { SymbolIcon(Icons.Rounded.PowerOff, colors.textSecondary, delayMs = 140) }
        }
        is IslandEvent.Bluetooth -> {
            val tint = if (event.connected) colors.accent else colors.textSecondary
            val icon = when {
                !event.connected -> Icons.Rounded.BluetoothDisabled
                event.isAudioDevice -> Icons.Rounded.Headphones
                else -> Icons.Rounded.Bluetooth
            }
            left = { SymbolIcon(icon, tint) }
            right = { CheckSymbol(tint, delayMs = 200, cross = !event.connected) }
        }
        is IslandEvent.LowBattery -> {
            left = { BatterySymbol(event.levelPercent, colors.danger, blink = true) }
            right = { SymbolIcon(Icons.Rounded.PriorityHigh, colors.danger, delayMs = 140, motion = Motion.Pulse) }
        }
        is IslandEvent.Ringer -> when (event.mode) {
            RingerMode.Ring -> {
                left = { SymbolIcon(Icons.Rounded.NotificationsActive, colors.accent, motion = Motion.Swing) }
                right = { SoundWaves(colors.accent) }
            }
            RingerMode.Vibrate -> {
                left = { SymbolIcon(Icons.Rounded.Vibration, colors.accent, motion = Motion.Buzz) }
                right = { BuzzLines(colors.accent) }
            }
            RingerMode.Silent -> {
                left = { SymbolIcon(Icons.Rounded.NotificationsOff, colors.danger) }
                right = { SymbolIcon(Icons.AutoMirrored.Rounded.VolumeOff, colors.danger, delayMs = 140) }
            }
        }
        is IslandEvent.Notification -> return
    }
    SplitAroundCamera(geometry, expanded = false, left = left, right = right)
}

/** A new notification: the app's icon on one side, the sender's picture (or a ringing bell) on the other. */
@Composable
private fun NotificationCompactContent(event: IslandEvent.Notification, geometry: IslandGeometry) {
    val accent = Dither.colors.accent
    SplitAroundCamera(
        geometry, expanded = false,
        left = {
            event.appIcon?.let { BitmapSymbol(it) } ?: SymbolIcon(Icons.Rounded.Notifications, accent)
        },
        right = {
            event.largeIcon?.let { BitmapSymbol(it, delayMs = 140) }
                ?: SymbolIcon(Icons.Rounded.NotificationsActive, accent, delayMs = 140, motion = Motion.Swing)
        },
    )
}

/** One line of text that never wraps. */
@Composable
private fun Line(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1) =
    Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
private fun MediaCompactContent(media: MediaInfo, geometry: IslandGeometry) = SplitAroundCamera(
    geometry, expanded = false,
    left = {
        // A new song pops its cover in again.
        key(media.packageName, media.title) {
            val symbol = LocalSymbolSize.current
            val pop by rememberPop()
            AlbumArt(media.art, size = symbol, corner = symbol * 0.3f, modifier = Modifier.popScale { pop })
        }
    },
    right = { Equalizer(playing = media.isPlaying, size = LocalSymbolSize.current * 0.85f) },
)

/** A download or other progress: the app's icon, and a ring filling up (spinning when it can't tell). */
@Composable
private fun ProgressCompactContent(progress: LiveProgress, geometry: IslandGeometry) = SplitAroundCamera(
    geometry, expanded = false,
    left = {
        key(progress.packageName) {
            progress.appIcon?.let { BitmapSymbol(it) } ?: SymbolIcon(Icons.Rounded.Download, Dither.colors.accent)
        }
    },
    right = { ProgressRing(progress.fraction, Dither.colors.accent) },
)

@Composable
private fun NotificationContent(event: IslandEvent.Notification, geometry: IslandGeometry, replying: Boolean, actions: IslandActions) {
    val colors = Dither.colors
    val type = Dither.type
    Column(Modifier.fillMaxSize()) {
        CardHeader(geometry, event.appLabel) { Text("now", style = type.monoSmall, color = colors.textTertiary) }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 18.dp, top = 6.dp)) {
            // A sender's photo stays round; without one, the app's icon sits in an expressive badge of its own.
            val photo = event.largeIcon
            val badge = remember(event.packageName) { Shapes.mark(event.packageName).toShape() }
            Box(
                Modifier.size(40.dp).clip(if (photo != null) CircleShape else badge).background(colors.accentWash),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    photo != null -> BitmapImage(photo, Modifier.fillMaxSize())
                    event.appIcon != null -> BitmapImage(event.appIcon, Modifier.size(24.dp))
                    else -> Icon(Icons.Rounded.Notifications, null, tint = colors.accent)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (event.title.isNotBlank()) Line(event.title, type.bodyStrong, colors.text)
                if (event.text.isNotBlank()) Line(event.text, type.small, colors.textSecondary, maxLines = 2)
            }
        }
        val indent = Modifier.fillMaxWidth().padding(start = 68.dp, end = 14.dp, top = 8.dp)
        if (replying && event.reply != null) {
            ReplyField(event, actions, indent.padding(end = 2.dp))
        } else if (event.actions.isNotEmpty() || event.reply != null) {
            // Lined up with the text above, past the avatar.
            Row(indent, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                event.reply?.let { reply ->
                    PillButton(
                        reply.title.ifBlank { "Reply" }, { actions.setReplying(true) },
                        icon = Icons.AutoMirrored.Rounded.Reply, compact = true,
                    )
                }
                event.actions.take(if (event.reply != null) 1 else 2).forEach { action ->
                    PillButton(
                        action.title, { actions.runNotificationAction(action) },
                        Modifier.weight(1f, fill = false), style = PillStyle.Secondary, compact = true,
                    )
                }
            }
        }
    }
}

/** Answers a notification from the island; the island's window takes the keyboard while this shows. */
@Composable
private fun ReplyField(event: IslandEvent.Notification, actions: IslandActions, modifier: Modifier) {
    var text by remember(event.key) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        // The window only becomes focusable once the service has seen setReplying, a frame or two later.
        delay(120)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    val send = { if (text.isNotBlank()) actions.sendReply(event, text.trim()) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        DitherTextField(
            text, { text = it }, placeholder = "Reply to ${event.title.ifBlank { event.appLabel }}",
            modifier = Modifier.weight(1f), focusRequester = focus, imeAction = ImeAction.Send, onSubmit = send, height = 42.dp,
        )
        CircleIconButton(
            Icons.AutoMirrored.Rounded.Send, "Send", send,
            size = CircleSize.S, style = CircleStyle.Filled, enabled = text.isNotBlank(),
        )
    }
}

@Composable
private fun MediaExpandedContent(media: MediaInfo, geometry: IslandGeometry, actions: IslandActions) {
    val colors = Dither.colors
    val type = Dither.type
    Column(Modifier.fillMaxSize()) {
        CardHeader(geometry, media.appLabel) { Equalizer(playing = media.isPlaying, size = 14.dp) }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(
                media.art, size = 48.dp, corner = Radius.s,
                modifier = Modifier.tappable({ actions.media(MediaCommand.OpenApp) }, scale = 0.94f),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(media.title, Modifier.basicMarquee(iterations = Int.MAX_VALUE), color = colors.text, style = type.bodyStrong, maxLines = 1)
                if (media.artist.isNotBlank()) Line(media.artist, type.small, colors.textSecondary)
            }
            CircleIconButton(Icons.Rounded.SkipPrevious, "Previous", { actions.media(MediaCommand.Previous) }, size = CircleSize.S)
            // The one filled accent control in the card; it squares off while playing.
            CircleButtonFrame(
                if (media.isPlaying) "Pause" else "Play", { actions.media(MediaCommand.PlayPause) },
                diameter = 40.dp, style = CircleStyle.Filled, active = false,
                modifier = Modifier.size(44.dp),
            ) { tint -> PlayPauseIcon(media.isPlaying, tint, size = 20.dp) }
            CircleIconButton(Icons.Rounded.SkipNext, "Next", { actions.media(MediaCommand.Next) }, size = CircleSize.S)
        }
        MediaProgress(media, Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp))
    }
}

@Composable
private fun MediaProgress(media: MediaInfo, modifier: Modifier = Modifier) {
    if (media.durationMs <= 0) return
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(media.isPlaying, media.positionUpdatedAt) {
        while (media.isPlaying) { now = SystemClock.elapsedRealtime(); delay(500) }
    }
    val elapsed = if (media.isPlaying) ((now - media.positionUpdatedAt) * media.playbackSpeed).toLong() else 0
    val position = (media.positionMs + elapsed).coerceIn(0, media.durationMs)
    val colors = Dither.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(position), style = Dither.type.monoSmall, color = colors.textSecondary)
        // The played part ends in a dithered tail rather than a hard edge.
        DitherProgressBar(
            { position.toFloat() / media.durationMs }, Modifier.weight(1f).padding(horizontal = 10.dp).clip(CircleShape),
            trackColor = colors.high,
        )
        Text(formatTime(media.durationMs), style = Dither.type.monoSmall, color = colors.textSecondary)
    }
}

private fun formatTime(ms: Long) = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }

/**
 * Quick controls, opened from the resting island: media volume, screen brightness and the
 * flashlight, each a Dither slider that changes things as it's dragged.
 */
@Composable
private fun ControlsContent(controls: QuickControls, geometry: IslandGeometry, actions: IslandActions) {
    val colors = Dither.colors
    Column(Modifier.fillMaxSize()) {
        CardHeader(geometry, "Controls")
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 4.dp)) {
            ControlRow(if (controls.volume <= 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Volume") {
                LiveSlider(controls.volume, "Volume", actions::setVolume)
            }
            ControlRow(Icons.Rounded.BrightnessMedium, "Brightness") {
                val brightness = controls.brightness
                if (brightness != null) LiveSlider(brightness, "Brightness", actions::setBrightness)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Brightness needs permission", Modifier.weight(1f), colors.textSecondary, style = Dither.type.small, maxLines = 1)
                    PillButton("Allow", actions::requestBrightnessAccess, style = PillStyle.Secondary, compact = true)
                }
            }
            if (controls.torchAvailable) {
                Row(Modifier.fillMaxWidth().height(ControlRowHeight), verticalAlignment = Alignment.CenterVertically) {
                    CircleToggle(
                        controls.torchOn, "Flashlight", { actions.setTorch(!controls.torchOn, controls.torchLevel) },
                        diameter = 32.dp, modifier = Modifier.size(36.dp),
                    ) { tint ->
                        Icon(if (controls.torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, null, Modifier.size(18.dp), tint)
                    }
                    Spacer(Modifier.width(6.dp))
                    if (controls.torchLevels > 1) {
                        LiveSlider(controls.torchLevel, "Flashlight strength") { actions.setTorch(true, it) }
                    } else {
                        Text(if (controls.torchOn) "Flashlight on" else "Flashlight", color = colors.textSecondary, style = Dither.type.small)
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlRow(icon: ImageVector, description: String, content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().height(ControlRowHeight), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), Dither.colors.textSecondary)
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) { content() }
    }

/** A Dither slider that applies its value while dragging, not just on release. */
@Composable
private fun LiveSlider(value: Float, description: String, onChange: (Float) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    SeekBar(
        fraction = { dragging ?: value }, description = description,
        onSeek = { dragging = null; onChange(it) },
        onScrub = { dragging = it; if (it != null) onChange(it) },
    )
}

/** Up to six pinned apps, opened from the resting island. */
@Composable
private fun ShortcutsContent(shortcuts: List<Shortcut>, geometry: IslandGeometry, actions: IslandActions) {
    Column(Modifier.fillMaxSize()) {
        CardHeader(geometry, "Quick launch")
        if (shortcuts.isEmpty()) {
            Text(
                "Pick apps for quick launch in Dither Island's settings.",
                Modifier.padding(horizontal = 18.dp, vertical = 10.dp), Dither.colors.textSecondary, style = Dither.type.small,
            )
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) {
            shortcuts.forEachIndexed { index, shortcut ->
                // Each icon pops in a beat after the one before it.
                val pop by rememberPop(delayMs = 60L * index)
                Box(
                    Modifier.size(48.dp).popScale { pop }
                        .tappable({ actions.launchShortcut(shortcut) }, scale = 0.86f, onClickLabel = "Open ${shortcut.label}")
                        .semantics { contentDescription = shortcut.label },
                    contentAlignment = Alignment.Center,
                ) {
                    shortcut.icon?.let { BitmapImage(it, Modifier.size(40.dp).clip(CircleShape)) }
                        ?: Box(Modifier.size(40.dp).clip(Shapes.mark(shortcut.packageName).toShape()).background(Dither.colors.accentWash))
                }
            }
        }
    }
}

@Composable
private fun AlbumArt(art: Bitmap?, size: Dp, corner: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(corner)).background(Dither.colors.accentWash),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) BitmapImage(art, Modifier.fillMaxSize())
        else Icon(Icons.Rounded.MusicNote, null, Modifier.size(size * 0.6f), Dither.colors.accent)
    }
}

@Composable
private fun BitmapImage(bitmap: Bitmap, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

// --- Compact symbols: each one is LocalSymbolSize square and pops in, then (some of them) keeps moving. ---

private val PopSpring = spring<Float>(dampingRatio = 0.55f, stiffness = 420f)

/** 0 → 1 with a little overshoot, starting [delayMs] after it enters: how every symbol arrives. */
@Composable
private fun rememberPop(delayMs: Long = 0, spec: AnimationSpec<Float> = PopSpring): State<Float> {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs); pop.animateTo(1f, spec) }
    return pop.asState()
}

/** Grows from 40% to full size as [pop] goes from 0 to 1. */
private fun Modifier.popScale(pop: () -> Float) = graphicsLayer {
    val scale = 0.4f + 0.6f * pop()
    scaleX = scale; scaleY = scale
    alpha = pop().coerceIn(0f, 1f)
}

private enum class Motion { None, Swing, Buzz, Pulse }

/** A repeating 0 → 1 phase for symbols that keep moving, or null for ones that don't. */
@Composable
private fun rememberPhase(periodMs: Int?): State<Float>? = periodMs?.let {
    rememberInfiniteTransition(label = "phase").animateFloat(0f, 1f, infiniteRepeatable(tween(it, easing = LinearEasing)), "phase")
}

/** An icon that pops in, then swings like a ringing bell, buzzes side to side or gently pulses. */
@Composable
private fun SymbolIcon(icon: ImageVector, tint: Color, delayMs: Long = 0, motion: Motion = Motion.None) {
    val pop by rememberPop(delayMs)
    val phase = rememberPhase(
        when (motion) {
            Motion.None -> null
            Motion.Swing -> 700
            Motion.Buzz -> 120
            Motion.Pulse -> 1_100
        },
    )
    Icon(
        icon, contentDescription = null, tint = tint,
        modifier = Modifier.size(LocalSymbolSize.current).popScale { pop }.graphicsLayer {
            val wave = sin((phase?.value ?: 0f) * 2 * PI.toFloat())
            when (motion) {
                Motion.Swing -> { transformOrigin = TransformOrigin(0.5f, 0.1f); rotationZ = wave * 16f }
                Motion.Buzz -> translationX = wave * 1.dp.toPx()
                Motion.Pulse -> { scaleX *= 1f + 0.1f * wave; scaleY *= 1f + 0.1f * wave }
                Motion.None -> Unit
            }
        },
    )
}

/** A picture (app icon, sender, album cover) cropped to a circle that pops in. */
@Composable
private fun BitmapSymbol(bitmap: Bitmap, delayMs: Long = 0) {
    val pop by rememberPop(delayMs)
    BitmapImage(bitmap, Modifier.size(LocalSymbolSize.current).popScale { pop }.clip(CircleShape))
}

/**
 * A padlock that unlocks the way a real one does, in three beats: it pops in closed, the body gives
 * a little click, then the shackle springs up and swings open on its left leg, its right leg
 * lifting clear of the body.
 *
 * It's drawn shorter than the symbol box (about 0.74 of its height, against 0.68 wide), centered,
 * so it sits at the same visual weight as the other symbols instead of towering over them.
 */
@Composable
private fun UnlockSymbol(tint: Color) {
    val pop by rememberPop(spec = spring(dampingRatio = 0.62f, stiffness = 520f))
    val click = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val swing = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(170)
        launch { click.animateTo(1f, tween(80)); click.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 900f)) }
        delay(110)
        launch { lift.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 700f)) }
        delay(70)
        swing.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 300f))
    }
    Canvas(Modifier.size(LocalSymbolSize.current).popScale { pop }) {
        val u = size.width
        val stroke = u * 0.115f
        val bodyWidth = u * 0.68f
        val bodyHeight = u * 0.42f
        val radius = u * 0.17f
        val legAbove = u * 0.07f
        val total = bodyHeight + legAbove + radius + stroke / 2
        val top = (size.height - total) / 2
        val bodyTop = top + total - bodyHeight
        val bodyLeft = (u - bodyWidth) / 2
        val leftLeg = u / 2 - radius
        val rightLeg = u / 2 + radius

        // The shackle: both legs run down into the body, so they stay "in" it until lifted out.
        val legBottom = bodyTop + bodyHeight * 0.3f
        val arcCenterY = bodyTop - legAbove
        val shackle = Path().apply {
            moveTo(leftLeg, legBottom)
            lineTo(leftLeg, arcCenterY)
            arcTo(Rect(leftLeg, arcCenterY - radius, rightLeg, arcCenterY + radius), 180f, 180f, false)
            lineTo(rightLeg, legBottom)
        }
        val raised = lift.value * u * 0.1f
        withTransform({
            translate(top = -raised)
            // Swings open around where the left leg meets the body.
            rotate(-26f * swing.value, Offset(leftLeg, bodyTop))
        }) {
            drawPath(shackle, tint, style = Stroke(stroke, cap = StrokeCap.Round))
        }

        // The body gives a small click (squashes down) as it unlocks.
        val squash = click.value
        withTransform({
            scale(1f + 0.05f * squash, 1f - 0.08f * squash, Offset(u / 2, bodyTop + bodyHeight))
        }) {
            drawRoundRect(tint, Offset(bodyLeft, bodyTop), Size(bodyWidth, bodyHeight), CornerRadius(u * 0.13f))
            val hole = Offset(u / 2, bodyTop + bodyHeight * 0.42f)
            drawCircle(Color.Black, radius = u * 0.065f, center = hole)
            drawRoundRect(Color.Black, Offset(hole.x - u * 0.03f, hole.y), Size(u * 0.06f, bodyHeight * 0.32f), CornerRadius(u * 0.03f))
        }
    }
}

/** A soft disc that pops in, then a check mark (or, with [cross], an X) drawn stroke by stroke. */
@Composable
private fun CheckSymbol(tint: Color, delayMs: Long = 0, cross: Boolean = false) {
    val disc by rememberPop(delayMs)
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs + 120); drawn.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.size(LocalSymbolSize.current)) {
        val w = size.width
        drawCircle(tint.copy(alpha = 0.22f), radius = w / 2 * disc)
        val progress = drawn.value
        if (progress <= 0f) return@Canvas
        val stroke = w * 0.12f
        val marks = if (cross) {
            listOf(
                listOf(Offset(w * 0.33f, w * 0.33f), Offset(w * 0.67f, w * 0.67f)),
                listOf(Offset(w * 0.67f, w * 0.33f), Offset(w * 0.33f, w * 0.67f)),
            )
        } else {
            listOf(listOf(Offset(w * 0.27f, w * 0.52f), Offset(w * 0.43f, w * 0.68f), Offset(w * 0.74f, w * 0.35f)))
        }
        val total = marks.sumOf { it.zipWithNext { a, b -> (b - a).getDistance().toDouble() }.sum() }.toFloat()
        var left = progress * total
        for (mark in marks) {
            if (left <= 0f) break
            val path = Path().apply { moveTo(mark[0].x, mark[0].y) }
            for ((a, b) in mark.zipWithNext()) {
                val length = (b - a).getDistance()
                val end = if (left >= length) b else lerp(a, b, left / length)
                path.lineTo(end.x, end.y)
                left -= length
                if (left <= 0f) break
            }
            drawPath(path, tint, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** A ring that fills to [fraction], or a short arc chasing around it when there's no fraction. */
@Composable
private fun ProgressRing(fraction: Float?, tint: Color) {
    val pop by rememberPop(delayMs = 140)
    val shown by animateFloatAsState(fraction ?: 0f, spring(dampingRatio = 0.9f, stiffness = 200f), label = "ring")
    val spin = if (fraction == null) rememberPhase(900) else null
    Canvas(Modifier.size(LocalSymbolSize.current).popScale { pop }) {
        val stroke = size.width * 0.14f
        val inset = stroke / 2 + size.width * 0.06f
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val topLeft = Offset(inset, inset)
        drawArc(tint.copy(alpha = 0.25f), 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        if (spin != null) {
            drawArc(tint, spin.value * 360f - 90f, 90f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        } else {
            drawArc(tint, -90f, 360f * shown.coerceIn(0f, 1f), false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

/** A battery that fills up to [level] percent; with [blink], the charge left flashes. */
@Composable
private fun BatterySymbol(level: Int, tint: Color, blink: Boolean = false) {
    val pop by rememberPop()
    val fill = remember { Animatable(0f) }
    LaunchedEffect(level) { delay(120); fill.animateTo(level.coerceIn(0, 100) / 100f, tween(700, easing = FastOutSlowInEasing)) }
    val flash = if (!blink) null else rememberInfiniteTransition(label = "blink")
        .animateFloat(1f, 0.25f, infiniteRepeatable(tween(450), RepeatMode.Reverse), "blink")
    Canvas(Modifier.size(LocalSymbolSize.current).popScale { pop }) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        val bodyLeft = w * 0.04f
        val bodyWidth = w * 0.82f
        val bodyHeight = h * 0.52f
        val bodyTop = (h - bodyHeight) / 2
        drawRoundRect(
            tint, Offset(bodyLeft, bodyTop), Size(bodyWidth, bodyHeight), CornerRadius(w * 0.12f), style = Stroke(stroke),
        )
        drawRoundRect(tint, Offset(bodyLeft + bodyWidth + stroke * 0.4f, h * 0.4f), Size(w * 0.08f, h * 0.2f), CornerRadius(w * 0.04f))
        val inset = stroke * 1.6f
        val inner = (bodyWidth - inset * 2) * fill.value
        // Even an empty battery shows a sliver, so there is something to flash.
        drawRoundRect(
            tint.copy(alpha = tint.alpha * (flash?.value ?: 1f)),
            Offset(bodyLeft + inset, bodyTop + inset),
            Size(inner.coerceAtLeast(w * 0.06f), bodyHeight - inset * 2),
            CornerRadius(w * 0.05f),
        )
    }
}

/** Sound waves rippling out, one arc after another: the ringer is on. */
@Composable
private fun SoundWaves(tint: Color) {
    val pop by rememberPop(delayMs = 140)
    val phase = rememberPhase(1_100)
    Canvas(Modifier.size(LocalSymbolSize.current).popScale { pop }) {
        val w = size.width
        val center = Offset(w * 0.18f, size.height / 2)
        drawCircle(tint, radius = w * 0.09f, center = center)
        repeat(3) { i ->
            val lit = (1f - abs((phase?.value ?: 0f) * 4f - (i + 1))).coerceIn(0f, 1f)
            val radius = w * (0.3f + 0.24f * i)
            drawArc(
                tint.copy(alpha = 0.3f + 0.7f * lit), startAngle = -45f, sweepAngle = 90f, useCenter = false,
                topLeft = center - Offset(radius, radius), size = Size(radius * 2, radius * 2),
                style = Stroke(w * 0.1f, cap = StrokeCap.Round),
            )
        }
    }
}

/** Two zigzags shaking in opposite directions: the phone is set to vibrate. */
@Composable
private fun BuzzLines(tint: Color) {
    val pop by rememberPop(delayMs = 140)
    val phase = rememberPhase(140)
    Canvas(Modifier.size(LocalSymbolSize.current).popScale { pop }) {
        val w = size.width
        val h = size.height
        val shake = sin((phase?.value ?: 0f) * 2 * PI.toFloat()) * w * 0.06f
        listOf(w * 0.3f to shake, w * 0.7f to -shake).forEach { (x, dx) ->
            val path = Path().apply {
                moveTo(x + dx, h * 0.12f)
                for (step in 1..4) lineTo(x + dx + (if (step % 2 == 1) w * 0.09f else -w * 0.09f), h * (0.12f + 0.19f * step))
            }
            drawPath(path, tint, style = Stroke(w * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

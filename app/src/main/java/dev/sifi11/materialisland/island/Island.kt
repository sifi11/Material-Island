package dev.sifi11.materialisland.island

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * Room on each side of the camera in a compact island. Kept tight so the capsule stays clear of
 * the clock and notification icons on the left and the status icons on the right.
 */
private val IconSide = 38.dp
/** Compact events with a percentage or device name beside the camera get a little more. */
private val LabelSide = 50.dp
/** Hard cap on the compact island, whatever the size setting, so it never reaches the status bar items. */
private const val CompactMaxFraction = 0.36f
/** Shadow depth of the open card; the overlay window grows by this much around it. */
private val ShadowRoom = 16.dp
private val NotificationBodyHeight = 84.dp
/** Extra room under a notification for its buttons. */
private val NotificationActionsHeight = 40.dp
private val MediaBodyHeight = 100.dp
private val ChargingGreen = Color(0xFF7DDC8E)

/** Where the camera's center sits, measured from the island's own left edge. */
private val LocalCameraX = staticCompositionLocalOf { 0.dp }

private data class IslandBox(val width: Dp, val height: Dp, val centerX: Dp)

/**
 * The island: a capsule that wraps the front camera and springs open into a Material You card.
 * Uses the dark dynamic color scheme so it blends with the black camera hole.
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
) {
    val context = LocalContext.current
    val scheme = remember(state.themeGeneration) { dynamicDarkColorScheme(context) }
    val g = state.geometry
    val content = state.content
    val target = boxFor(content, g, state.size)

    val springDp = spring<Dp>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
    val width by animateDpAsState(target.width, springDp, label = "width")
    val height by animateDpAsState(target.height, springDp, label = "height")
    val centerX by animateDpAsState(target.centerX, springDp, label = "centerX")
    val expanded = state.expanded
    val corner by animateDpAsState(if (expanded) 32.dp else g.pillHeight / 2, springDp, label = "corner")
    val background by animateColorAsState(
        if (expanded) scheme.surfaceContainerHigh else Color.Black, tween(250), label = "background",
    )
    // The open card floats: a soft shadow and a hairline edge so it reads clearly over any wallpaper or app.
    val shadowRoom by animateDpAsState(if (expanded) ShadowRoom else 0.dp, springDp, label = "shadowRoom")
    val edge by animateColorAsState(if (expanded) Color.White.copy(alpha = 0.12f) else Color.Transparent, label = "edge")
    val visible = !state.hidden && (content != IslandContent.Idle || state.alwaysVisible)
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "alpha")

    val position = if (onBoundsChanged != null) {
        val callback by rememberUpdatedState(onBoundsChanged)
        LaunchedEffect(Unit) {
            // The window also covers the shadow beside and below the card, so it isn't cut off.
            snapshotFlow { Triple(centerX - width / 2 - shadowRoom, width + shadowRoom * 2, height + shadowRoom) }
                .collect { (l, w, h) -> callback(l, w, h) }
        }
        // The window has a fixed size; let the card be smaller than it rather than stretched to fill it.
        Modifier.wrapContentSize(Alignment.TopStart).offset { IntOffset(shadowRoom.roundToPx(), 0) }
    } else {
        Modifier.offset { IntOffset((centerX - width / 2).roundToPx(), 0) }
    }

    val shown by rememberUpdatedState(content)
    val haptics = LocalHapticFeedback.current
    MaterialTheme(colorScheme = scheme) {
        Box(
            modifier
                .then(position)
                .size(width, height)
                .graphicsLayer { this.alpha = alpha }
                .shadow(shadowRoom * 0.75f, RoundedCornerShape(corner), clip = true)
                .background(background)
                .border(1.dp, edge, RoundedCornerShape(corner))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTap(shown, actions) },
                        onLongPress = {
                            if (shown == IslandContent.MediaCompact || shown == IslandContent.MediaExpanded) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                actions.media(MediaCommand.OpenApp)
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    var dx = 0f
                    var dy = 0f
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f },
                        onDrag = { change, amount -> dx += amount.x; dy += amount.y; change.consume() },
                        onDragEnd = end@{
                            val threshold = 24.dp.toPx()
                            val music = shown == IslandContent.MediaCompact || shown == IslandContent.MediaExpanded
                            when {
                                // Sideways on the music island changes track: left for the next one, right for the previous.
                                music && abs(dx) > abs(dy) && abs(dx) > threshold ->
                                    actions.media(if (dx < 0) MediaCommand.Next else MediaCommand.Previous)
                                dy < -threshold -> actions.dismissCurrent()
                                dy > threshold && shown == IslandContent.MediaCompact -> actions.setMediaExpanded(true)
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
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(260, delayMillis = 60), initialScale = 0.9f))
                        .togetherWith(fadeOut(tween(90)))
                        .using(null)
                },
                label = "content",
            ) { shownContent ->
                // Lay content out at its final size so text doesn't reflow while the capsule morphs.
                val box = boxFor(shownContent, g, state.size)
                CompositionLocalProvider(LocalCameraX provides g.cameraCenterX - box.centerX + box.width / 2) {
                    val fixedSize = Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize(box.width, box.height)
                    Box(Modifier.fillMaxSize().then(fixedSize)) {
                        when (shownContent) {
                            IslandContent.Idle -> Unit
                            is IslandContent.Event -> EventContent(shownContent.event, g, actions)
                            IslandContent.MediaCompact -> state.media?.let { MediaCompactContent(it, g) }
                            IslandContent.MediaExpanded -> state.media?.let { MediaExpandedContent(it, g, actions) }
                        }
                    }
                }
            }
        }
    }
}

/** Size of the island for [content], centered on the camera but kept fully on screen. */
private fun boxFor(content: IslandContent, g: IslandGeometry, size: IslandSize): IslandBox {
    fun compact(side: Dp) = min(g.cameraWidth + side * 2 * size.scale, g.screenWidth * CompactMaxFraction)
    val (w, h) = when (content) {
        IslandContent.Idle -> max(g.pillHeight, g.cameraWidth + 12.dp) to g.pillHeight
        IslandContent.MediaCompact -> compact(IconSide) to g.pillHeight
        IslandContent.MediaExpanded -> g.expandedWidth to g.pillHeight + MediaBodyHeight
        is IslandContent.Event -> when (content.event) {
            is IslandEvent.Notification -> g.expandedWidth to g.pillHeight + NotificationBodyHeight +
                (if (content.event.actions.isEmpty()) 0.dp else NotificationActionsHeight)
            is IslandEvent.Unlocked -> compact(IconSide) to g.pillHeight
            else -> compact(LabelSide) to g.pillHeight
        }
    }
    // The idle pill always hugs the camera exactly.
    if (content == IslandContent.Idle) return IslandBox(w, h, g.cameraCenterX)
    val minCenter = IslandGeometry.EdgeMargin + w / 2
    val maxCenter = max(minCenter, g.screenWidth - IslandGeometry.EdgeMargin - w / 2)
    return IslandBox(w, h, g.cameraCenterX.coerceIn(minCenter, maxCenter))
}

private fun onTap(content: IslandContent, actions: IslandActions) = when (content) {
    is IslandContent.Event -> content.event.let { if (it is IslandEvent.Notification) actions.openNotification(it) else actions.dismissCurrent() }
    IslandContent.MediaCompact -> actions.setMediaExpanded(true)
    IslandContent.MediaExpanded -> actions.setMediaExpanded(false)
    IslandContent.Idle -> Unit
}

/**
 * Content split around the camera: something on the left of the lens, something on the right.
 * If the camera is too close to the island's left edge (off-center cameras), both go on the right.
 */
@Composable
private fun SplitAroundCamera(
    geometry: IslandGeometry,
    expanded: Boolean,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit,
) {
    val padding = if (expanded) 16.dp else 7.dp
    val gap = if (expanded) 6.dp else 3.dp
    val cameraX = LocalCameraX.current
    val modifier = if (expanded) Modifier.fillMaxWidth().height(geometry.pillHeight) else Modifier.fillMaxSize()
    BoxWithConstraints(modifier) {
        val leftSpace = cameraX - geometry.cameraWidth / 2 - gap - padding
        val rightSpace = (maxWidth - cameraX - geometry.cameraWidth / 2 - gap - padding).coerceAtLeast(0.dp)
        val rightSide = Modifier.align(Alignment.CenterEnd).padding(end = padding).width(rightSpace)
        if (leftSpace >= 16.dp) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = padding).width(leftSpace),
                contentAlignment = Alignment.CenterStart,
            ) { left() }
            Box(rightSide, contentAlignment = Alignment.CenterEnd) { right() }
        } else {
            Row(rightSide, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                left()
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f, fill = false)) { right() }
            }
        }
    }
}

/** Compact events: an icon on the left of the camera and a detail on its right. Notifications open as a card. */
@Composable
private fun EventContent(event: IslandEvent, geometry: IslandGeometry, actions: IslandActions) {
    if (event is IslandEvent.Notification) return NotificationContent(event, geometry, actions)
    val scheme = MaterialTheme.colorScheme
    val (icon, tint) = when (event) {
        is IslandEvent.Charging -> if (event.connected) Icons.Rounded.BatteryChargingFull to ChargingGreen
            else Icons.Rounded.PowerOff to scheme.onSurfaceVariant
        is IslandEvent.Bluetooth -> when {
            !event.connected -> Icons.Rounded.BluetoothDisabled to scheme.onSurfaceVariant
            event.isAudioDevice -> Icons.Rounded.Headphones to scheme.primary
            else -> Icons.Rounded.Bluetooth to scheme.primary
        }
        is IslandEvent.LowBattery -> Icons.Rounded.BatteryAlert to scheme.error
        is IslandEvent.Ringer -> when (event.mode) {
            RingerMode.Ring -> Icons.Rounded.NotificationsActive to scheme.primary
            RingerMode.Vibrate -> Icons.Rounded.Vibration to scheme.primary
            RingerMode.Silent -> Icons.Rounded.NotificationsOff to scheme.error
        }
        else -> Icons.Rounded.LockOpen to scheme.primary
    }
    SplitAroundCamera(geometry, expanded = false, left = { PoppingIcon(icon, tint) }) {
        when (event) {
            is IslandEvent.Charging -> CompactLabel("${event.levelPercent}%", tint)
            is IslandEvent.Bluetooth -> CompactLabel(event.deviceName, Color.White, marquee = true)
            is IslandEvent.LowBattery -> CompactLabel("${event.levelPercent}%", tint)
            is IslandEvent.Ringer -> CompactLabel(event.mode.label, Color.White, marquee = true)
            else -> PoppingIcon(Icons.Rounded.CheckCircle, tint, delayMs = 120)
        }
    }
}

@Composable
private fun CompactLabel(text: String, color: Color, marquee: Boolean = false) = Text(
    text, if (marquee) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier, color, 12.sp,
    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = if (marquee) TextOverflow.Clip else TextOverflow.Ellipsis,
)

/** One line of text that never wraps. */
@Composable
private fun Line(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1) =
    Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** An icon that pops in with a little overshoot. */
@Composable
private fun PoppingIcon(icon: ImageVector, tint: Color, delayMs: Long = 0) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(delayMs); started = true }
    val bounce = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
    val scale by animateFloatAsState(if (started) 1f else 0.4f, bounce, label = "pop")
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp).scale(scale))
}

@Composable
private fun MediaCompactContent(media: MediaInfo, geometry: IslandGeometry) = SplitAroundCamera(
    geometry, expanded = false,
    left = { AlbumArt(media.art, size = 20.dp, corner = 6.dp) },
    right = { Equalizer(playing = media.isPlaying, color = MaterialTheme.colorScheme.primary) },
)

@Composable
private fun NotificationContent(event: IslandEvent.Notification, geometry: IslandGeometry, actions: IslandActions) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize()) {
        SplitAroundCamera(
            geometry, expanded = true,
            left = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    event.appIcon?.let { AlbumArt(it, size = 16.dp, corner = 8.dp) }
                        ?: Icon(Icons.Rounded.Notifications, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Line(event.appLabel, type.labelMedium, scheme.onSurfaceVariant)
                }
            },
            right = { Text("now", style = type.labelMedium, color = scheme.onSurfaceVariant) },
        )
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp, top = 4.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                (event.largeIcon ?: event.appIcon)?.let { BitmapImage(it, Modifier.fillMaxSize()) }
                    ?: Icon(Icons.Rounded.Notifications, null, tint = scheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (event.title.isNotBlank()) Line(event.title, type.titleSmall, scheme.onSurface)
                if (event.text.isNotBlank()) Line(event.text, type.bodyMedium, scheme.onSurfaceVariant, maxLines = 2)
            }
        }
        if (event.actions.isNotEmpty()) {
            // Lined up with the text above, past the avatar.
            Row(Modifier.fillMaxWidth().padding(start = 66.dp, end = 16.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                event.actions.forEach { action ->
                    FilledTonalButton(
                        onClick = { actions.runNotificationAction(action) },
                        modifier = Modifier.weight(1f, fill = false).height(32.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) { Line(action.title, type.labelLarge, scheme.onSecondaryContainer) }
                }
            }
        }
    }
}

@Composable
private fun MediaExpandedContent(media: MediaInfo, geometry: IslandGeometry, actions: IslandActions) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize()) {
        SplitAroundCamera(
            geometry, expanded = true,
            left = { Line(media.appLabel, type.labelMedium, scheme.onSurfaceVariant) },
            right = { Equalizer(playing = media.isPlaying, color = scheme.primary) },
        )
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(
                media.art, size = 48.dp, corner = 14.dp,
                modifier = Modifier.clickable { actions.media(MediaCommand.OpenApp) },
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    media.title, Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    color = scheme.onSurface, style = type.titleSmall, maxLines = 1,
                )
                if (media.artist.isNotBlank()) Line(media.artist, type.bodySmall, scheme.onSurfaceVariant)
            }
            SkipButton(Icons.Rounded.SkipPrevious, "Previous") { actions.media(MediaCommand.Previous) }
            FilledIconButton(
                onClick = { actions.media(MediaCommand.PlayPause) },
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
            ) {
                Icon(
                    if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (media.isPlaying) "Pause" else "Play",
                )
            }
            SkipButton(Icons.Rounded.SkipNext, "Next") { actions.media(MediaCommand.Next) }
        }
        MediaProgress(media, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
    }
}

@Composable
private fun SkipButton(icon: ImageVector, description: String, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(36.dp)) { Icon(icon, description, tint = MaterialTheme.colorScheme.onSurface) }

@Composable
private fun MediaProgress(media: MediaInfo, modifier: Modifier = Modifier) {
    if (media.durationMs <= 0) return
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(media.isPlaying, media.positionUpdatedAt) {
        while (media.isPlaying) { now = SystemClock.elapsedRealtime(); delay(500) }
    }
    val elapsed = if (media.isPlaying) ((now - media.positionUpdatedAt) * media.playbackSpeed).toLong() else 0
    val position = (media.positionMs + elapsed).coerceIn(0, media.durationMs)
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(position), fontSize = 11.sp, color = scheme.onSurfaceVariant)
        LinearProgressIndicator(
            progress = { position.toFloat() / media.durationMs },
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            color = scheme.primary,
            trackColor = scheme.surfaceContainerHighest,
        )
        Text(formatTime(media.durationMs), fontSize = 11.sp, color = scheme.onSurfaceVariant)
    }
}

private fun formatTime(ms: Long) = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }

@Composable
private fun AlbumArt(art: Bitmap?, size: Dp, corner: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) BitmapImage(art, Modifier.fillMaxSize())
        else Icon(Icons.Rounded.MusicNote, null, Modifier.size(size * 0.6f), MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun BitmapImage(bitmap: Bitmap, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

/** Four bouncing bars, the universal "music is playing" sign. Flat (and not animating) when paused. */
@Composable
private fun Equalizer(playing: Boolean, color: Color) {
    val bars = if (!playing) null else rememberInfiniteTransition(label = "equalizer").let { transition ->
        listOf(420, 560, 360, 480).map { duration ->
            transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(duration, easing = FastOutSlowInEasing), RepeatMode.Reverse), "bar")
        }
    }
    Canvas(Modifier.size(width = 20.dp, height = 14.dp)) {
        val barWidth = size.width / 7
        repeat(4) { index ->
            val barHeight = size.height * (bars?.get(index)?.value ?: 0.2f)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * barWidth * 2, (size.height - barHeight) / 2),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}

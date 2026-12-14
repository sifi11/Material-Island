@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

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
/** Shadow depth of the open card; the overlay window grows by this much around it. */
private val ShadowRoom = 16.dp
private val NotificationBodyHeight = 84.dp
/** Extra room under a notification for its buttons. */
private val NotificationActionsHeight = 40.dp
private val MediaBodyHeight = 100.dp
private val ChargingGreen = Color(0xFF7DDC8E)

/** Where the camera's center sits, measured from the island's own left edge. */
private val LocalCameraX = staticCompositionLocalOf { 0.dp }
/** How big the compact symbols are, after the size setting. */
private val LocalSymbolSize = staticCompositionLocalOf { SymbolSize }

private val IslandMotion = MotionScheme.expressive()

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

    // Material 3 Expressive motion: springy spatial changes (the capsule growing and sliding), quick effects (colors, fades).
    val springDp = IslandMotion.defaultSpatialSpec<Dp>()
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
    // While the camera position is being set, the island is outlined so it can be lined up with the lens.
    val edge by animateColorAsState(
        when {
            expanded -> Color.White.copy(alpha = 0.12f)
            state.placing -> scheme.primary
            else -> Color.Transparent
        },
        label = "edge",
    )
    val visible = !state.hidden && (content != IslandContent.Idle || state.alwaysVisible || state.placing)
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
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = IslandMotion) {
        Box(
            modifier
                .then(position)
                .size(width, height)
                .graphicsLayer { this.alpha = alpha }
                .shadow(shadowRoom * 0.75f, RoundedCornerShape(corner), clip = true)
                .background(background)
                .border(1.5.dp, edge, RoundedCornerShape(corner))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTap(shown, actions) },
                        onLongPress = {
                            val now = shown
                            when {
                                now == IslandContent.MediaCompact || now == IslandContent.MediaExpanded -> actions.media(MediaCommand.OpenApp)
                                now.isCompactNotification -> actions.expandNotification()
                                else -> return@detectTapGestures
                            }
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
                                dy > threshold && shown.isCompactNotification -> actions.expandNotification()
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
                CompositionLocalProvider(
                    LocalCameraX provides g.cameraCenterX - box.centerX + box.width / 2,
                    LocalSymbolSize provides SymbolSize * state.size.scale,
                ) {
                    val fixedSize = Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize(box.width, box.height)
                    Box(Modifier.fillMaxSize().then(fixedSize)) {
                        when (shownContent) {
                            IslandContent.Idle -> Unit
                            is IslandContent.Event -> EventContent(shownContent, g, actions)
                            IslandContent.MediaCompact -> state.media?.let { MediaCompactContent(it, g) }
                            IslandContent.MediaExpanded -> state.media?.let { MediaExpandedContent(it, g, actions) }
                        }
                    }
                }
            }
        }
    }
}

private val IslandContent.isCompactNotification: Boolean
    get() = this is IslandContent.Event && event is IslandEvent.Notification && !expanded

/** Size of the island for [content], centered on the camera but kept fully on screen. */
private fun boxFor(content: IslandContent, g: IslandGeometry, size: IslandSize): IslandBox {
    val (w, h) = when (content) {
        // The idle pill always hugs the camera exactly.
        IslandContent.Idle -> return IslandBox(max(g.pillHeight, g.cameraWidth + 12.dp), g.pillHeight, g.cameraCenterX)
        IslandContent.MediaCompact -> return compactBox(g, size)
        IslandContent.MediaExpanded -> g.expandedWidth to g.pillHeight + MediaBodyHeight
        is IslandContent.Event -> {
            if (!content.expanded) return compactBox(g, size)
            val hasActions = (content.event as? IslandEvent.Notification)?.actions?.isNotEmpty() == true
            g.expandedWidth to g.pillHeight + NotificationBodyHeight + (if (hasActions) NotificationActionsHeight else 0.dp)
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

private fun onTap(content: IslandContent, actions: IslandActions) = when (content) {
    is IslandContent.Event -> content.event.let { if (it is IslandEvent.Notification) actions.openNotification(it) else actions.dismissCurrent() }
    IslandContent.MediaCompact -> actions.setMediaExpanded(true)
    IslandContent.MediaExpanded -> actions.setMediaExpanded(false)
    IslandContent.Idle -> Unit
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
    val padding = if (expanded) 16.dp else SymbolPadding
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

/**
 * Compact events: one tiny animated symbol on each side of the camera, no words. A notification
 * opens into a card with its text when swiped down or long-pressed.
 */
@Composable
private fun EventContent(content: IslandContent.Event, geometry: IslandGeometry, actions: IslandActions) {
    val event = content.event
    if (event is IslandEvent.Notification) {
        return if (content.expanded) NotificationContent(event, geometry, actions) else NotificationCompactContent(event, geometry)
    }
    val scheme = MaterialTheme.colorScheme
    val left: @Composable () -> Unit
    val right: @Composable () -> Unit
    when (event) {
        is IslandEvent.Unlocked -> {
            left = { UnlockSymbol(scheme.primary) }
            right = { CheckSymbol(scheme.primary, delayMs = 260) }
        }
        is IslandEvent.Charging -> if (event.connected) {
            left = { BatterySymbol(event.levelPercent, ChargingGreen) }
            right = { SymbolIcon(Icons.Rounded.Bolt, ChargingGreen, delayMs = 140, motion = Motion.Pulse) }
        } else {
            left = { BatterySymbol(event.levelPercent, scheme.onSurfaceVariant) }
            right = { SymbolIcon(Icons.Rounded.PowerOff, scheme.onSurfaceVariant, delayMs = 140) }
        }
        is IslandEvent.Bluetooth -> {
            val tint = if (event.connected) scheme.primary else scheme.onSurfaceVariant
            val icon = when {
                !event.connected -> Icons.Rounded.BluetoothDisabled
                event.isAudioDevice -> Icons.Rounded.Headphones
                else -> Icons.Rounded.Bluetooth
            }
            left = { SymbolIcon(icon, tint) }
            right = { CheckSymbol(tint, delayMs = 200, cross = !event.connected) }
        }
        is IslandEvent.LowBattery -> {
            left = { BatterySymbol(event.levelPercent, scheme.error, blink = true) }
            right = { SymbolIcon(Icons.Rounded.PriorityHigh, scheme.error, delayMs = 140, motion = Motion.Pulse) }
        }
        is IslandEvent.Ringer -> when (event.mode) {
            RingerMode.Ring -> {
                left = { SymbolIcon(Icons.Rounded.NotificationsActive, scheme.primary, motion = Motion.Swing) }
                right = { SoundWaves(scheme.primary) }
            }
            RingerMode.Vibrate -> {
                left = { SymbolIcon(Icons.Rounded.Vibration, scheme.primary, motion = Motion.Buzz) }
                right = { BuzzLines(scheme.primary) }
            }
            RingerMode.Silent -> {
                left = { SymbolIcon(Icons.Rounded.NotificationsOff, scheme.error) }
                right = { SymbolIcon(Icons.AutoMirrored.Rounded.VolumeOff, scheme.error, delayMs = 140) }
            }
        }
        is IslandEvent.Notification -> return
    }
    SplitAroundCamera(geometry, expanded = false, left = left, right = right)
}

/** A new notification: the app's icon on one side, the sender's picture (or a ringing bell) on the other. */
@Composable
private fun NotificationCompactContent(event: IslandEvent.Notification, geometry: IslandGeometry) {
    val scheme = MaterialTheme.colorScheme
    SplitAroundCamera(
        geometry, expanded = false,
        left = {
            event.appIcon?.let { BitmapSymbol(it) } ?: SymbolIcon(Icons.Rounded.Notifications, scheme.primary)
        },
        right = {
            event.largeIcon?.let { BitmapSymbol(it, delayMs = 140) }
                ?: SymbolIcon(Icons.Rounded.NotificationsActive, scheme.primary, delayMs = 140, motion = Motion.Swing)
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
    right = {
        val symbol = LocalSymbolSize.current
        Equalizer(playing = media.isPlaying, color = MaterialTheme.colorScheme.primary, width = symbol, height = symbol * 0.75f)
    },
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
            // A sender's photo stays round; without one, the app's mark sits in a scalloped badge.
            val avatar = event.largeIcon ?: event.appIcon
            val badge = MaterialShapes.Cookie9Sided.toShape()
            Box(
                Modifier.size(40.dp).clip(if (avatar != null) CircleShape else badge).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                avatar?.let { BitmapImage(it, Modifier.fillMaxSize()) }
                    ?: Icon(Icons.Rounded.Notifications, null, tint = scheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (event.title.isNotBlank()) Line(event.title, type.titleSmallEmphasized, scheme.onSurface)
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
                        shapes = ButtonDefaults.shapes(),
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
                    color = scheme.onSurface, style = type.titleSmallEmphasized, maxLines = 1,
                )
                if (media.artist.isNotBlank()) Line(media.artist, type.bodySmall, scheme.onSurfaceVariant)
            }
            SkipButton(Icons.Rounded.SkipPrevious, "Previous") { actions.media(MediaCommand.Previous) }
            // Round while paused, a rounded square while playing, and it squishes when pressed.
            FilledIconToggleButton(
                checked = media.isPlaying,
                onCheckedChange = { actions.media(MediaCommand.PlayPause) },
                modifier = Modifier.size(width = 52.dp, height = 40.dp),
                shapes = IconButtonDefaults.toggleableShapes(),
                colors = IconButtonDefaults.filledIconToggleButtonColors(
                    containerColor = scheme.primary, contentColor = scheme.onPrimary,
                    checkedContainerColor = scheme.primary, checkedContentColor = scheme.onPrimary,
                ),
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
    IconButton(onClick, modifier = Modifier.size(36.dp), shapes = IconButtonDefaults.shapes()) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.onSurface)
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
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(position), fontSize = 11.sp, color = scheme.onSurfaceVariant)
        // Wavy while playing; the wave flattens out when paused.
        val amplitude by animateFloatAsState(if (media.isPlaying) 1f else 0f, IslandMotion.defaultEffectsSpec(), label = "wave")
        LinearWavyProgressIndicator(
            progress = { position.toFloat() / media.durationMs },
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            color = scheme.primary,
            trackColor = scheme.surfaceContainerHighest,
            amplitude = { amplitude },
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
private fun Equalizer(playing: Boolean, color: Color, width: Dp = 20.dp, height: Dp = 14.dp) {
    val bars = if (!playing) null else rememberInfiniteTransition(label = "equalizer").let { transition ->
        listOf(420, 560, 360, 480).map { duration ->
            transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(duration, easing = FastOutSlowInEasing), RepeatMode.Reverse), "bar")
        }
    }
    Canvas(Modifier.size(width = width, height = height)) {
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

// --- Compact symbols: each one is LocalSymbolSize square and pops in, then (some of them) keeps moving. ---

private val PopSpring = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)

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
 * A padlock that pops in, then opens like a real one: the shackle rises just a little and its right
 * leg slips out of the body, leaving a small gap, while the left leg stays in its hole.
 */
@Composable
private fun UnlockSymbol(tint: Color) {
    val pop by rememberPop()
    val open by rememberPop(delayMs = 220, spec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
    Canvas(Modifier.size(LocalSymbolSize.current).popScale { pop }) {
        val w = size.width
        val h = size.height
        val bodyTop = h * 0.46f
        val bodyBottom = h * 0.94f
        val shackleLeft = w * 0.3f
        val shackleRight = w * 0.7f
        val arcTop = h * 0.08f
        val lift = open * h * 0.06f
        val rightLegEnd = bodyTop - open * h * 0.16f
        val arcBox = Rect(shackleLeft, arcTop - lift, shackleRight, arcTop - lift + (shackleRight - shackleLeft))
        val shackle = Path().apply {
            moveTo(shackleLeft, bodyTop)
            arcTo(arcBox, 180f, 180f, false)
            lineTo(shackleRight, rightLegEnd)
        }
        drawPath(shackle, tint, style = Stroke(w * 0.13f, cap = StrokeCap.Round))
        drawRoundRect(tint, Offset(w * 0.16f, bodyTop), Size(w * 0.68f, bodyBottom - bodyTop), CornerRadius(w * 0.14f))
        drawCircle(Color.Black, radius = w * 0.07f, center = Offset(w / 2, (bodyTop + bodyBottom) / 2))
    }
}

/** A soft disc that pops in, then a check mark (or, with [cross], an X) drawn stroke by stroke. */
@Composable
private fun CheckSymbol(tint: Color, delayMs: Long = 0, cross: Boolean = false) {
    val disc by rememberPop(delayMs)
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs + 120); drawn.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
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

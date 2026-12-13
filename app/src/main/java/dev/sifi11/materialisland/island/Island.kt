package dev.sifi11.materialisland.island

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** What the island is showing; used as the key for content cross-fades. */
private sealed interface IslandContent {
    data object Idle : IslandContent
    data class Event(val event: IslandEvent) : IslandContent
    data object MediaCompact : IslandContent
    data object MediaExpanded : IslandContent
}

/** Room on each side of the camera in a compact island: just enough for an icon or a short label. */
private val CompactSideWidth = 52.dp
/** Compact events with a word or a device name on the right get a little more. */
private val CompactLabelSideWidth = 72.dp
private val NotificationBodyHeight = 84.dp
private val MediaBodyHeight = 100.dp
private val ChargingGreen = Color(0xFF7DDC8E)

/**
 * The island: a capsule that wraps the front camera and springs open into a Material You card.
 * Uses the dark dynamic color scheme so it blends with the black camera hole.
 */
/** Where the camera's center sits, measured from the island's own left edge. */
private val LocalCameraX = staticCompositionLocalOf { 0.dp }

private data class IslandBox(val width: Dp, val height: Dp, val centerX: Dp) {
    val left: Dp get() = centerX - width / 2
}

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
    MaterialTheme(colorScheme = scheme) {
        IslandSurface(state, actions, modifier, onBoundsChanged)
    }
}

@Composable
private fun IslandSurface(
    state: IslandUiState,
    actions: IslandActions,
    modifier: Modifier,
    onBoundsChanged: ((left: Dp, width: Dp, height: Dp) -> Unit)?,
) {
    val geometry = state.geometry
    val mode = state.mode
    val content: IslandContent = when {
        state.current != null -> IslandContent.Event(state.current!!)
        mode == IslandMode.Expanded -> IslandContent.MediaExpanded
        mode == IslandMode.Compact -> IslandContent.MediaCompact
        else -> IslandContent.Idle
    }
    val target = boxFor(content, geometry)

    val springDp = spring<Dp>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
    val width by animateDpAsState(target.width, springDp, label = "width")
    val height by animateDpAsState(target.height, springDp, label = "height")
    val centerX by animateDpAsState(target.centerX, springDp, label = "centerX")
    val corner by animateDpAsState(
        if (mode == IslandMode.Expanded) 32.dp else geometry.pillHeight / 2, springDp, label = "corner",
    )
    val background by animateColorAsState(
        if (mode == IslandMode.Expanded) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Black,
        tween(250), label = "background",
    )
    val visible = !state.hidden && (mode != IslandMode.Idle || state.showIdlePill)
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "alpha")

    val left = centerX - width / 2
    val positionModifier = if (onBoundsChanged != null) {
        val callback by rememberUpdatedState(onBoundsChanged)
        LaunchedEffect(Unit) {
            snapshotFlow { Triple(centerX - width / 2, width, height) }
                .collect { (l, w, h) -> callback(l, w, h) }
        }
        Modifier
    } else {
        Modifier.offset { IntOffset(left.roundToPx(), 0) }
    }

    val currentContent by rememberUpdatedState(content)
    Box(
        modifier
            .then(positionModifier)
            .size(width, height)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(corner))
            .background(background)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap(currentContent, actions) },
                    onLongPress = {
                        if (currentContent is IslandContent.MediaCompact || currentContent is IslandContent.MediaExpanded) {
                            actions.media(MediaCommand.OpenApp)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onVerticalDrag = { change, dy -> total += dy; change.consume() },
                    onDragEnd = {
                        val threshold = 24.dp.toPx()
                        when {
                            total < -threshold -> actions.dismissCurrent()
                            total > threshold && currentContent is IslandContent.MediaCompact -> actions.setMediaExpanded(true)
                        }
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
        ) { shown ->
            // Lay content out at its final size so text doesn't reflow while the capsule morphs.
            val box = boxFor(shown, geometry)
            CompositionLocalProvider(LocalCameraX provides geometry.cameraCenterX - box.left) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .wrapContentSize(Alignment.TopCenter, unbounded = true)
                        .requiredSize(box.width, box.height),
                ) {
                    when (shown) {
                        IslandContent.Idle -> Unit
                        is IslandContent.Event -> EventContent(shown.event, geometry)
                        IslandContent.MediaCompact -> state.media?.let { MediaCompactContent(it, geometry) }
                        IslandContent.MediaExpanded -> state.media?.let { MediaExpandedContent(it, geometry, actions) }
                    }
                }
            }
        }
    }
}

/** Size of the island for [content], centered on the camera but kept fully on screen. */
private fun boxFor(content: IslandContent, g: IslandGeometry): IslandBox {
    fun compact(side: Dp) = min(g.cameraWidth + side * 2, g.expandedWidth)
    val (w, h) = when (content) {
        IslandContent.Idle -> max(g.pillHeight, g.cameraWidth + 12.dp) to g.pillHeight
        IslandContent.MediaCompact -> compact(CompactSideWidth) to g.pillHeight
        IslandContent.MediaExpanded -> g.expandedWidth to g.pillHeight + MediaBodyHeight
        is IslandContent.Event -> when (content.event) {
            is IslandEvent.Notification -> g.expandedWidth to g.pillHeight + NotificationBodyHeight
            is IslandEvent.Charging -> compact(CompactSideWidth) to g.pillHeight
            else -> compact(CompactLabelSideWidth) to g.pillHeight
        }
    }
    val minCenter = IslandGeometry.EdgeMargin + w / 2
    val maxCenter = max(minCenter, g.screenWidth - IslandGeometry.EdgeMargin - w / 2)
    // The idle pill always hugs the camera exactly.
    val center = if (content == IslandContent.Idle) g.cameraCenterX else g.cameraCenterX.coerceIn(minCenter, maxCenter)
    return IslandBox(w, h, center)
}

private fun onTap(content: IslandContent, actions: IslandActions) {
    when (content) {
        is IslandContent.Event -> {
            val event = content.event
            if (event is IslandEvent.Notification) actions.openNotification(event) else actions.dismissCurrent()
        }
        IslandContent.MediaCompact -> actions.setMediaExpanded(true)
        IslandContent.MediaExpanded -> actions.setMediaExpanded(false)
        IslandContent.Idle -> Unit
    }
}

// region Compact (pill-sized) content

/**
 * Content split around the camera: something on the left of the lens, something on the right.
 * If the camera is too close to the island's left edge (off-center cameras), both go on the right.
 */
@Composable
private fun CompactRow(
    geometry: IslandGeometry,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit,
) = SplitAroundCamera(geometry, horizontalPadding = 8.dp, gap = 4.dp, left = left, right = right)

@Composable
private fun SplitAroundCamera(
    geometry: IslandGeometry,
    horizontalPadding: Dp,
    gap: Dp,
    modifier: Modifier = Modifier.fillMaxSize(),
    left: @Composable () -> Unit,
    right: @Composable () -> Unit,
) {
    val cameraX = LocalCameraX.current
    BoxWithConstraints(modifier) {
        val cameraLeft = cameraX - geometry.cameraWidth / 2 - gap
        val cameraRight = cameraX + geometry.cameraWidth / 2 + gap
        val leftSpace = cameraLeft - horizontalPadding
        val rightSpace = maxWidth - cameraRight - horizontalPadding
        if (leftSpace >= 20.dp) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = horizontalPadding)
                    .width(leftSpace),
                contentAlignment = Alignment.CenterStart,
            ) { left() }
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = horizontalPadding)
                    .width(rightSpace.coerceAtLeast(0.dp)),
                contentAlignment = Alignment.CenterEnd,
            ) { right() }
        } else {
            Row(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = horizontalPadding)
                    .width(rightSpace.coerceAtLeast(0.dp)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                left()
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f, fill = false)) { right() }
            }
        }
    }
}

@Composable
private fun EventContent(event: IslandEvent, geometry: IslandGeometry) {
    val scheme = MaterialTheme.colorScheme
    when (event) {
        is IslandEvent.Notification -> NotificationContent(event, geometry)
        is IslandEvent.Charging -> {
            val tint = if (event.connected) ChargingGreen else scheme.onSurfaceVariant
            CompactRow(
                geometry,
                left = { PoppingIcon(if (event.connected) Icons.Rounded.BatteryChargingFull else Icons.Rounded.PowerOff, tint) },
                right = { CompactLabel("${event.levelPercent}%", tint) },
            )
        }
        is IslandEvent.Bluetooth -> {
            val tint = if (event.connected) scheme.primary else scheme.onSurfaceVariant
            val icon = when {
                !event.connected -> Icons.Rounded.BluetoothDisabled
                event.isAudioDevice -> Icons.Rounded.Headphones
                else -> Icons.Rounded.Bluetooth
            }
            CompactRow(
                geometry,
                left = { PoppingIcon(icon, tint) },
                right = { CompactLabel(event.deviceName, Color.White, marquee = true) },
            )
        }
        is IslandEvent.Unlocked -> CompactRow(
            geometry,
            left = { PoppingIcon(Icons.Rounded.LockOpen, scheme.primary) },
            right = { CompactLabel("Unlocked", Color.White) },
        )
    }
}

@Composable
private fun CompactLabel(text: String, color: Color, marquee: Boolean = false) {
    Text(
        text = text,
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = if (marquee) TextOverflow.Clip else TextOverflow.Ellipsis,
        modifier = if (marquee) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier,
    )
}

/** An icon that pops in with a little overshoot. */
@Composable
private fun PoppingIcon(icon: ImageVector, tint: Color) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val scale by animateFloatAsState(
        if (started) 1f else 0.4f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "pop",
    )
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp).scale(scale))
}

@Composable
private fun MediaCompactContent(media: MediaInfo, geometry: IslandGeometry) {
    CompactRow(
        geometry,
        left = { AlbumArt(media.art, size = 22.dp, corner = 6.dp) },
        right = { Equalizer(playing = media.isPlaying, color = MaterialTheme.colorScheme.primary) },
    )
}

// endregion

// region Expanded content

/** The top strip of an expanded island, which the camera sits in. */
@Composable
private fun CameraRow(
    geometry: IslandGeometry,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit,
) = SplitAroundCamera(
    geometry,
    horizontalPadding = 16.dp,
    gap = 6.dp,
    modifier = Modifier
        .fillMaxWidth()
        .height(geometry.pillHeight),
    left = left,
    right = right,
)

@Composable
private fun NotificationContent(event: IslandEvent.Notification, geometry: IslandGeometry) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        CameraRow(
            geometry,
            left = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    event.appIcon?.let { AlbumArt(it, size = 16.dp, corner = 8.dp) }
                        ?: Icon(Icons.Rounded.Notifications, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        event.appLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            right = { Text("now", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant) },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            val avatar = event.largeIcon ?: event.appIcon
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (avatar != null) {
                    BitmapImage(avatar, Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.Notifications, null, tint = scheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (event.title.isNotBlank()) {
                    Text(
                        event.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (event.text.isNotBlank()) {
                    Text(
                        event.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaExpandedContent(media: MediaInfo, geometry: IslandGeometry, actions: IslandActions) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        CameraRow(
            geometry,
            left = {
                Text(
                    media.appLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            right = { Equalizer(playing = media.isPlaying, color = scheme.primary) },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(
                media.art,
                size = 48.dp,
                corner = 14.dp,
                modifier = Modifier.clickable { actions.media(MediaCommand.OpenApp) },
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    media.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
                if (media.artist.isNotBlank()) {
                    Text(
                        media.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = { actions.media(MediaCommand.Previous) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = scheme.onSurface)
            }
            FilledIconButton(
                onClick = { actions.media(MediaCommand.PlayPause) },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ),
            ) {
                Icon(
                    if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (media.isPlaying) "Pause" else "Play",
                )
            }
            IconButton(onClick = { actions.media(MediaCommand.Next) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = scheme.onSurface)
            }
        }
        MediaProgress(media, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
    }
}

@Composable
private fun MediaProgress(media: MediaInfo, modifier: Modifier = Modifier) {
    if (media.durationMs <= 0) return
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(media.isPlaying, media.positionUpdatedAt) {
        while (media.isPlaying) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val position = if (media.isPlaying) {
        media.positionMs + ((now - media.positionUpdatedAt) * media.playbackSpeed).toLong()
    } else {
        media.positionMs
    }.coerceIn(0, media.durationMs)
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(position), fontSize = 11.sp, color = scheme.onSurfaceVariant)
        LinearProgressIndicator(
            progress = { position.toFloat() / media.durationMs },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            color = scheme.primary,
            trackColor = scheme.surfaceContainerHighest,
        )
        Text(formatTime(media.durationMs), fontSize = 11.sp, color = scheme.onSurfaceVariant)
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

// endregion

// region Small pieces

@Composable
private fun AlbumArt(art: Bitmap?, size: Dp, corner: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            BitmapImage(art, Modifier.fillMaxSize())
        } else {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.6f),
            )
        }
    }
}

@Composable
private fun BitmapImage(bitmap: Bitmap, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

/** Four bouncing bars, the universal "music is playing" sign. Flat when paused. */
@Composable
private fun Equalizer(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val bars = listOf(420, 560, 360, 480).map { duration ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(duration, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "bar",
        )
    }
    Canvas(modifier.size(width = 20.dp, height = 14.dp)) {
        val count = bars.size
        val barWidth = size.width / (count * 2 - 1)
        bars.forEachIndexed { index, fraction ->
            val barHeight = size.height * (if (playing) fraction.value else 0.2f)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * barWidth * 2, (size.height - barHeight) / 2),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}

// endregion


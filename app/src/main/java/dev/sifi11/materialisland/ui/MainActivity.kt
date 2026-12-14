@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.sifi11.materialisland.ui

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.sifi11.materialisland.island.*
import dev.sifi11.materialisland.service.IslandAccessibilityService
import dev.sifi11.materialisland.service.SystemPopups
import dev.sifi11.materialisland.update.*
import kotlin.math.abs
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    /** Bumped on every resume so permission status is re-read after visiting Settings. */
    private var resumeCount by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) { App(resumeCount) }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeCount++
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(resumeCount: Int) {
    val context = LocalContext.current
    val prefs = remember { IslandPrefs(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var inSettings by rememberSaveable { mutableStateOf(false) }
    BackHandler(inSettings) { inSettings = false }

    val detectedCamera = remember(resumeCount) {
        CameraSpot.detect(context.getSystemService(WindowManager::class.java), context.resources.displayMetrics.density)
    }
    val preview = remember { IslandPreview(scope, prefs) }
    LaunchedEffect(detectedCamera) { preview.detectedCamera = detectedCamera }
    // If the island stopped without cleaning up (crash, force stop), give the system its pop-ups back.
    LaunchedEffect(resumeCount) { if (!IslandBus.overlayRunning) SystemPopups.sync(context, prefs, islandActive = false) }
    fun tryEvent(event: IslandEvent) {
        preview.show(event)
        if (IslandBus.overlayRunning) IslandBus.post(event)
        else scope.launch { snackbar.showSnackbar("Turn on the island service to see this at your camera too") }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(if (inSettings) "Settings" else "Material Island") },
                subtitle = { Text(if (inSettings) "Make the island yours" else "A dynamic island around your camera") },
                navigationIcon = {
                    if (inSettings) {
                        FilledTonalIconButton({ inSettings = false }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    }
                },
                actions = {
                    if (!inSettings) {
                        FilledTonalIconButton({ inSettings = true }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Settings, "Settings")
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        AnimatedContent(
            targetState = inSettings,
            transitionSpec = {
                val direction = if (targetState) 1 else -1
                (slideInHorizontally { it / 4 * direction } + fadeIn())
                    .togetherWith(slideOutHorizontally { -it / 4 * direction } + fadeOut())
            },
            label = "screen",
        ) { settings ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item { PreviewCard(preview, onEvent = ::tryEvent) }
                if (settings) settingsItems(prefs, preview, resumeCount, detectedCamera) else homeItems(resumeCount, snackbar)
            }
        }
    }
}

private fun LazyListScope.homeItems(resumeCount: Int, snackbar: SnackbarHostState) {
    item {
        val context = LocalContext.current
        val accessibilityOn = remember(resumeCount) { isAccessibilityServiceEnabled(context) }
        val listenerOn = remember(resumeCount) {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        }
        val permission = Manifest.permission.BLUETOOTH_CONNECT
        var bluetoothGranted by remember(resumeCount) {
            mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
        }
        val bluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bluetoothGranted = it }
        Section("Setup") {
            SetupRow(
                Icons.Rounded.Accessibility, "Show the island",
                "Turn on Material Island under Accessibility so it can draw around your camera, even on the lock screen. " +
                    "If the switch is greyed out, open App info › ⋮ › Allow restricted settings first.",
                done = accessibilityOn, action = "Open",
            ) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            SetupRow(
                Icons.Rounded.Notifications, "Notifications & music",
                "Notification access lets the island show new notifications and control what's playing.",
                done = listenerOn, action = "Open",
            ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            SetupRow(
                Icons.Rounded.Bluetooth, "Bluetooth device names", "Optional. Shows which headphones or speaker connected.",
                done = bluetoothGranted, action = "Allow",
            ) { bluetoothLauncher.launch(permission) }
        }
    }
    item { UpdatesSection(snackbar) }
    item {
        Text(
            "Tap the island to open what it shows, swipe it up to dismiss, swipe a notification down to read it, " +
                "and long-press music to open the player. Choose where your camera is, when the island shows and how big it gets in Settings.",
            Modifier.padding(horizontal = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** A sample Bluetooth pop-out, named after one of the user's own paired headphones when the app may read names. */
private fun sampleBluetooth(context: Context): IslandEvent.Bluetooth {
    val name = runCatching {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices
            ?.firstOrNull { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
            ?.let { it.alias ?: it.name }
    }.getOrNull()
    return IslandEvent.Bluetooth(true, name ?: "Headphones", isAudioDevice = true)
}

private fun LazyListScope.settingsItems(prefs: IslandPrefs, preview: IslandPreview, resumeCount: Int, detected: CameraSpot) {
    item { CameraSection(prefs, preview, detected) }
    item {
        Section("Island") {
            var alwaysVisible by remember { mutableStateOf(prefs.alwaysVisible) }
            Choice(
                "Visibility",
                if (alwaysVisible) "A small black capsule stays around the camera all the time"
                else "The island hides until there's something to show",
                options = listOf(true, false), selected = alwaysVisible,
                label = { if (it) "Always visible" else "When needed" },
            ) {
                alwaysVisible = it
                prefs.alwaysVisible = it
                preview.state.alwaysVisible = it
            }
            var size by remember { mutableStateOf(prefs.size) }
            val context = LocalContext.current
            Choice(
                "Size",
                "How big the symbols beside the camera are. Pick the largest that stays clear of your clock and status icons.",
                options = IslandSize.entries, selected = size, label = { it.name },
            ) {
                size = it
                prefs.size = it
                preview.state.size = it
                // Show a sample so the fit can be judged at the real camera too.
                val sample = sampleBluetooth(context)
                preview.show(sample)
                if (IslandBus.overlayRunning) IslandBus.post(sample)
            }
        }
    }
    item {
        Section("Pop out for") {
            PrefSwitch(Icons.Rounded.Notifications, "Notifications", prefs.notifications) { prefs.notifications = it }
            PrefSwitch(Icons.Rounded.MusicNote, "Music & media", prefs.media) { prefs.media = it }
            PrefSwitch(Icons.Rounded.BatteryChargingFull, "Charging started or stopped", prefs.charging) { prefs.charging = it }
            PrefSwitch(Icons.Rounded.Bluetooth, "Bluetooth connected or disconnected", prefs.bluetooth) { prefs.bluetooth = it }
            PrefSwitch(Icons.Rounded.LockOpen, "Phone unlocked", prefs.unlock) { prefs.unlock = it }
            PrefSwitch(
                Icons.Rounded.BatteryAlert, "Low battery", prefs.lowBattery,
                subtitle = "At 20%, 10% and 5% while not charging",
            ) { prefs.lowBattery = it }
            PrefSwitch(Icons.Rounded.Vibration, "Ring, vibrate or silent", prefs.ringer) { prefs.ringer = it }
        }
    }
    item {
        Section("System pop-ups") {
            val context = LocalContext.current
            val title = "Hide Android's own pop-ups"
            if (remember(resumeCount) { SystemPopups.canControl(context) }) {
                PrefSwitch(
                    Icons.Rounded.NotificationsOff, title, prefs.replaceSystemPopups,
                    subtitle = "While the island is on, new notifications pop out only from the island; they still go to " +
                        "the notification shade. Incoming calls may show full screen instead of as a pop-up.",
                ) { prefs.replaceSystemPopups = it }
            } else {
                SetupRow(
                    Icons.Rounded.NotificationsOff, title,
                    "Android only lets an app do this after a one-time command from a computer with USB debugging: " +
                        SystemPopups.GRANT_COMMAND,
                    done = false, action = "Copy",
                ) {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("adb command", SystemPopups.GRANT_COMMAND))
                }
            }
        }
    }
}

/**
 * Where the island grows from: the camera cutout Android reports, or a spot set by hand for
 * phones where that's wrong or missing. While a slider moves, the island at the real camera is
 * outlined so it can be lined up with the lens.
 */
@Composable
private fun CameraSection(prefs: IslandPrefs, preview: IslandPreview, detected: CameraSpot) = Section("Camera") {
    var custom by remember { mutableStateOf(prefs.cameraCustom) }
    var spot by remember { mutableStateOf(prefs.customCamera ?: detected) }
    fun save(new: CameraSpot) {
        spot = new
        prefs.customCamera = new
        preview.customCamera = new.takeIf { custom }
        preview.place()
    }
    Choice(
        "Camera position",
        if (custom) "Move the island until it sits right on your front camera"
        else "Uses the camera cutout your phone reports. Pick Custom if the island isn't on your camera.",
        options = listOf(false, true), selected = custom, label = { if (it) "Custom" else "Automatic" },
    ) {
        custom = it
        prefs.cameraCustom = it
        if (it && prefs.customCamera == null) prefs.customCamera = spot
        preview.customCamera = if (it) spot else null
        preview.place()
    }
    AnimatedVisibility(custom) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
            CameraSlider(
                Icons.Rounded.SwapHoriz, "Left to right", "${(spot.xFraction * 100).toInt()}%",
                spot.xFraction, 0f..1f,
            ) { save(spot.copy(xFraction = it)) }
            CameraSlider(
                Icons.Rounded.SwapVert, "From the top", "${spot.centerY.value.toInt()} dp",
                spot.centerY.value, CameraSpot.DownRange,
            ) { save(spot.copy(centerY = it.dp)) }
            CameraSlider(
                Icons.Rounded.CameraFront, "Camera size", "${spot.width.value.toInt()} dp",
                spot.width.value, CameraSpot.SizeRange,
            ) { save(spot.copy(width = it.dp, height = it.dp)) }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val presets = listOf("Left" to 0.12f, "Center" to 0.5f, "Right" to 0.88f)
                ConnectedToggles(
                    presets, selected = presets.firstOrNull { abs(spot.xFraction - it.second) < 0.005f },
                    label = { it.first }, modifier = Modifier.weight(1f), showCheck = false,
                ) { save(spot.copy(xFraction = it.second)) }
                Spacer(Modifier.width(8.dp))
                TextButton({ save(detected) }, shapes = ButtonDefaults.shapes()) { Text("Reset") }
            }
        }
    }
}

@Composable
private fun CameraSlider(
    icon: ImageVector, title: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(current.coerceIn(range.start, range.endInclusive), onChange, valueRange = range)
}

/** Drives the in-app island, so every animation can be tried before anything is enabled. */
private class IslandPreview(private val scope: CoroutineScope, prefs: IslandPrefs) : IslandActions {
    val state = IslandUiState().apply {
        alwaysVisible = prefs.alwaysVisible
        size = prefs.size
    }
    /** The camera cutout Android reports, and the user's own camera spot when they've set one. */
    var detectedCamera by mutableStateOf<CameraSpot?>(null)
    var customCamera by mutableStateOf(prefs.customCamera?.takeIf { prefs.cameraCustom })
    /** Across the preview, where the "camera" sits, mirroring where it is on the phone. */
    val cameraFraction: Float get() = (customCamera ?: detectedCamera)?.xFraction ?: 0.5f
    private var job: Job? = null
    private var placingJob: Job? = null

    fun show(event: IslandEvent) {
        job?.cancel()
        state.notificationExpanded = false
        job = scope.launch { state.current = event; delay(event.durationMs); state.current = null }
    }

    /** Outlines the island for a moment, as the real one is while its camera spot changes. */
    fun place() {
        placingJob?.cancel()
        state.placing = true
        placingJob = scope.launch { delay(2_500); state.placing = false }
    }

    override fun expandNotification() {
        val event = state.current as? IslandEvent.Notification ?: return
        job?.cancel()
        state.notificationExpanded = true
        job = scope.launch { delay(8_000); if (state.current == event) state.current = null }
    }

    fun playMusic() {
        job?.cancel()
        state.current = null
        state.media = MediaInfo(
            packageName = "preview", appLabel = "Music", title = "Midnight Drive", artist = "The Placeholders", art = null,
            isPlaying = true, durationMs = 214_000, positionMs = 48_000,
            positionUpdatedAt = SystemClock.elapsedRealtime(), playbackSpeed = 1f,
        )
        state.mediaVisible = true
        state.mediaExpanded = false
        job = scope.launch {
            delay(10_000)
            state.mediaExpanded = false
            state.mediaVisible = false
        }
    }

    override fun dismissCurrent() {
        state.current = null
        state.mediaExpanded = false
    }

    override fun openNotification(event: IslandEvent.Notification) = dismissCurrent()

    override fun runNotificationAction(action: NotificationAction) = dismissCurrent()

    override fun media(command: MediaCommand) {
        val media = state.media ?: return
        if (command != MediaCommand.PlayPause) return
        val now = SystemClock.elapsedRealtime()
        // Freeze the position where it is when pausing, rather than jumping back to the last sample.
        val position = if (media.isPlaying) media.positionMs + (now - media.positionUpdatedAt) else media.positionMs
        state.media = media.copy(isPlaying = !media.isPlaying, positionMs = position, positionUpdatedAt = now)
    }

    override fun setMediaExpanded(expanded: Boolean) { state.mediaExpanded = expanded }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewCard(preview: IslandPreview, onEvent: (IslandEvent) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(SegmentOuterCorner), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer)) {
        val stage = Modifier.fillMaxWidth().padding(12.dp).height(156.dp)
        BoxWithConstraints(stage.background(scheme.surfaceContainerHighest, RoundedCornerShape(22.dp))) {
            val width = maxWidth
            val cameraX = width * preview.cameraFraction
            LaunchedEffect(width, cameraX) {
                preview.state.geometry =
                    IslandGeometry(cameraWidth = 12.dp, cameraCenterX = cameraX, pillHeight = 30.dp, screenWidth = width)
            }
            Box(Modifier.fillMaxSize().padding(top = 8.dp)) {
                Island(preview.state, preview)
                // The "camera" the capsule wraps around, placed where the phone's own camera is.
                val camera = Modifier.offset(x = cameraX - PreviewCamera / 2, y = 9.dp).size(PreviewCamera)
                Box(camera.background(Color(0xFF0E0E12), RoundedCornerShape(6.dp)))
            }
        }
        FlowRow(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
    }
}

private val PreviewCamera: Dp = 12.dp

@Composable
private fun PreviewChip(icon: ImageVector, label: String, onClick: () -> Unit) = AssistChip(
    onClick = onClick,
    label = { Text(label) },
    leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
)

@Composable
private fun UpdatesSection(snackbar: SnackbarHostState) = Section("Updates") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    val installed = remember { Updater.installedVersion(context) }
    LaunchedEffect(Unit) { Updater.check(context) }
    val check = { scope.launch { Updater.check(context) }; Unit }
    fun install(release: Release) {
        // Android only lets an app install packages once the user allows it for that app.
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            scope.launch { snackbar.showSnackbar("Allow Material Island to install apps, then tap Update again") }
        } else {
            scope.launch { Updater.install(context, release) }
        }
    }

    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                if (state is UpdateState.UpToDate) Icons.Rounded.Check else Icons.Rounded.SystemUpdate,
                highlighted = state is UpdateState.Available || state is UpdateState.UpToDate,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                val title = when (val s = state) {
                    is UpdateState.Available -> "Version ${s.release.version} is available"
                    is UpdateState.Downloading -> "Downloading ${s.release.version}…"
                    is UpdateState.Installing -> "Installing ${s.release.version}…"
                    UpdateState.Checking -> "Checking for updates…"
                    UpdateState.UpToDate -> "You're up to date"
                    else -> "App updates"
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
                val failed = state as? UpdateState.Failed
                val subtitleColor = if (failed != null) scheme.error else scheme.onSurfaceVariant
                Text(failed?.message ?: "Installed: $installed", color = subtitleColor, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(12.dp))
            when (val s = state) {
                is UpdateState.Available -> Button({ install(s.release) }, shapes = ButtonDefaults.shapes()) { Text("Update") }
                UpdateState.Checking -> LoadingIndicator(Modifier.size(40.dp))
                is UpdateState.Failed -> s.release?.let { release ->
                    TextButton({ context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl))) }, shapes = ButtonDefaults.shapes()) {
                        Text("Open page")
                    }
                } ?: TextButton(check, shapes = ButtonDefaults.shapes()) { Text("Retry") }
                UpdateState.Idle, UpdateState.UpToDate -> FilledTonalButton(check, shapes = ButtonDefaults.shapes()) { Text("Check") }
                else -> Unit
            }
        }
        when (val s = state) {
            is UpdateState.Downloading -> {
                Spacer(Modifier.height(12.dp))
                val progress = s.progress
                if (progress != null) LinearWavyProgressIndicator({ progress }, Modifier.fillMaxWidth())
                else LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }
            is UpdateState.Available -> if (s.release.notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    s.release.notes, Modifier.padding(start = 56.dp), scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis,
                )
            }
            else -> Unit
        }
    }
}

/**
 * A titled group of settings in the Material 3 Expressive style: each row is its own surface,
 * separated by a small gap, with large rounded corners at the ends of the group and small ones between.
 */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Column {
    val scheme = MaterialTheme.colorScheme
    Text(
        title, Modifier.padding(start = 12.dp, bottom = 8.dp), scheme.primary,
        style = MaterialTheme.typography.titleMediumEmphasized,
    )
    var rows by remember { mutableStateOf(emptyList<ClosedFloatingPointRange<Float>>()) }
    val color = scheme.surfaceContainer
    Layout(
        content,
        Modifier.fillMaxWidth().drawBehind {
            val outer = CornerRadius(SegmentOuterCorner.toPx())
            val inner = CornerRadius(SegmentInnerCorner.toPx())
            rows.forEachIndexed { index, row ->
                val top = if (index == 0) outer else inner
                val bottom = if (index == rows.lastIndex) outer else inner
                val path = Path().apply {
                    addRoundRect(RoundRect(Rect(0f, row.start, size.width, row.endInclusive), top, top, bottom, bottom))
                }
                drawPath(path, color)
            }
        },
    ) { measurables, constraints ->
        val gap = SegmentGap.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val height = placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0)
        layout(constraints.maxWidth, height) {
            var y = 0
            val placed = placeables.map { placeable ->
                placeable.place(0, y)
                (y.toFloat()..(y + placeable.height).toFloat()).also { y += placeable.height + gap }
            }
            if (placed != rows) rows = placed
        }
    }
}

private val SegmentOuterCorner = 28.dp
private val SegmentInnerCorner = 6.dp
private val SegmentGap = 3.dp

/** A row's icon, set in a soft scalloped shape; filled with the accent color when [highlighted]. */
@Composable
private fun IconBadge(icon: ImageVector, highlighted: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val background by animateColorAsState(if (highlighted) scheme.primaryContainer else scheme.surfaceContainerHighest)
    val tint by animateColorAsState(if (highlighted) scheme.onPrimaryContainer else scheme.onSurfaceVariant)
    val shape = MaterialShapes.Cookie9Sided.toShape()
    Box(Modifier.size(40.dp).clip(shape).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint)
    }
}

@Composable
private fun SetupRow(icon: ImageVector, title: String, body: String, done: Boolean, action: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(if (done) Icons.Rounded.Check else icon, highlighted = done)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        if (done) Text("On", style = MaterialTheme.typography.labelLargeEmphasized, color = scheme.primary)
        else FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) { Text(action) }
    }
}

@Composable
private fun <T> Choice(title: String, subtitle: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) =
    Column(Modifier.padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        ConnectedToggles(options, selected, label, Modifier.fillMaxWidth(), onSelect = onSelect)
    }

/** A connected button group: one choice of a few, where the picked button rounds out fully. */
@Composable
private fun <T> ConnectedToggles(
    options: List<T>, selected: T?, label: (T) -> String, modifier: Modifier = Modifier, showCheck: Boolean = true,
    onSelect: (T) -> Unit,
) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    options.forEachIndexed { index, option ->
        val checked = option == selected
        ToggleButton(
            checked = checked,
            onCheckedChange = { onSelect(option) },
            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            // Unpicked buttons need their own tone to stand out from the settings row behind them.
            colors = ToggleButtonDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 8.dp),
            shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            },
        ) {
            AnimatedVisibility(checked && showCheck) {
                Row {
                    Icon(Icons.Rounded.Check, null, Modifier.size(ToggleButtonDefaults.IconSize))
                    Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                }
            }
            Text(label(option), maxLines = 1)
        }
    }
}

@Composable
private fun PrefSwitch(icon: ImageVector, title: String, initial: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    var checked by remember { mutableStateOf(initial) }
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, role = Role.Switch) { checked = it; onChange(it) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, highlighted = checked)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = null,
            thumbContent = {
                Icon(if (checked) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(SwitchDefaults.IconSize))
            },
        )
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    val ours = ComponentName(context, IslandAccessibilityService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
}

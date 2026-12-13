package dev.sifi11.materialisland.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.sifi11.materialisland.island.Island
import dev.sifi11.materialisland.island.IslandActions
import dev.sifi11.materialisland.island.IslandBus
import dev.sifi11.materialisland.island.IslandEvent
import dev.sifi11.materialisland.island.IslandGeometry
import dev.sifi11.materialisland.island.IslandPrefs
import dev.sifi11.materialisland.island.IslandUiState
import dev.sifi11.materialisland.island.MediaCommand
import dev.sifi11.materialisland.island.MediaInfo
import dev.sifi11.materialisland.service.IslandAccessibilityService
import dev.sifi11.materialisland.ui.theme.MaterialIslandTheme
import dev.sifi11.materialisland.update.UpdateState
import dev.sifi11.materialisland.update.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Bumped on every resume so permission status is re-read after visiting Settings. */
    private var resumeCount by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialIslandTheme { SetupScreen(resumeCount) }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeCount++
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(resumeCount: Int) {
    val context = LocalContext.current
    val prefs = remember { IslandPrefs(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val accessibilityOn = remember(resumeCount) { isAccessibilityServiceEnabled(context) }
    val listenerOn = remember(resumeCount) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
    var bluetoothGranted by remember(resumeCount) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val bluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        bluetoothGranted = it
    }

    val updateState by Updater.state.collectAsState()
    LaunchedEffect(Unit) { Updater.check(context) }
    fun installUpdate(release: dev.sifi11.materialisland.update.Release) {
        // Android only lets an app install packages once the user allows it for that app.
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
            )
            scope.launch { snackbar.showSnackbar("Allow Material Island to install apps, then tap Update again") }
            return
        }
        scope.launch { Updater.install(context, release) }
    }

    // In-app preview of the island, so it can be tried before anything is enabled.
    val preview = remember { IslandUiState() }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    val previewActions = remember {
        object : IslandActions {
            override fun dismissCurrent() {
                preview.current = null
                preview.mediaExpanded = false
            }
            override fun openNotification(event: IslandEvent.Notification) = dismissCurrent()
            override fun media(command: MediaCommand) {
                val media = preview.media ?: return
                if (command == MediaCommand.PlayPause) {
                    preview.media = media.copy(isPlaying = !media.isPlaying, positionUpdatedAt = SystemClock.elapsedRealtime())
                }
            }
            override fun setMediaExpanded(expanded: Boolean) {
                preview.mediaExpanded = expanded
            }
        }
    }

    fun tryEvent(event: IslandEvent) {
        previewJob?.cancel()
        previewJob = scope.launch {
            preview.current = event
            delay(event.durationMs)
            preview.current = null
        }
        if (IslandBus.overlayRunning) {
            IslandBus.post(event)
        } else {
            scope.launch { snackbar.showSnackbar("Turn on the island service to see this at your camera too") }
        }
    }

    fun tryMusic() {
        previewJob?.cancel()
        preview.current = null
        preview.media = sampleMedia()
        preview.mediaVisible = true
        preview.mediaExpanded = true
        previewJob = scope.launch {
            delay(4_000)
            preview.mediaExpanded = false
            delay(6_000)
            preview.mediaVisible = false
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(title = { Text("Material Island") }, scrollBehavior = scrollBehavior)
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                PreviewCard(preview, previewActions, onEvent = ::tryEvent, onMusic = ::tryMusic)
            }
            item {
                Section("Setup") {
                    SetupRow(
                        icon = Icons.Rounded.Accessibility,
                        title = "Show the island",
                        body = "Turn on Material Island under Accessibility so it can draw around your camera, even on the lock screen. " +
                            "If the switch is greyed out, open App info › ⋮ › Allow restricted settings first.",
                        done = accessibilityOn,
                        action = "Open",
                    ) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    HorizontalDivider()
                    SetupRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Notifications & music",
                        body = "Notification access lets the island show new notifications and control what's playing.",
                        done = listenerOn,
                        action = "Open",
                    ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    HorizontalDivider()
                    SetupRow(
                        icon = Icons.Rounded.Bluetooth,
                        title = "Bluetooth device names",
                        body = "Optional. Shows which headphones or speaker connected.",
                        done = bluetoothGranted,
                        action = "Allow",
                    ) {
                        bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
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
                }
            }
            item {
                Section("Appearance") {
                    PrefSwitch(
                        icon = null,
                        title = "Always show the capsule",
                        initial = prefs.showIdlePill,
                        subtitle = "Keep a small black pill around the camera when nothing is happening",
                    ) {
                        prefs.showIdlePill = it
                        preview.showIdlePill = it
                    }
                }
            }
            item {
                Section("Updates") {
                    UpdateRow(
                        state = updateState,
                        installedVersion = remember { Updater.installedVersion(context) },
                        onCheck = { scope.launch { Updater.check(context) } },
                        onInstall = ::installUpdate,
                        onOpenPage = { url -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                    )
                }
            }
            item {
                Text(
                    "Tap the island to open what it shows, swipe it up to dismiss, and long-press music to open the player.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdateRow(
    state: UpdateState,
    installedVersion: String,
    onCheck: () -> Unit,
    onInstall: (dev.sifi11.materialisland.update.Release) -> Unit,
    onOpenPage: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (state is UpdateState.UpToDate) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = if (state is UpdateState.Available) scheme.primary else scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                val title = when (state) {
                    is UpdateState.Available -> "Version ${state.release.version} is available"
                    is UpdateState.Downloading -> "Downloading ${state.release.version}…"
                    is UpdateState.Installing -> "Installing ${state.release.version}…"
                    UpdateState.Checking -> "Checking for updates…"
                    UpdateState.UpToDate -> "You're up to date"
                    else -> "App updates"
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state is UpdateState.Failed) state.message else "Installed: $installedVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state is UpdateState.Failed) scheme.error else scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            when (state) {
                is UpdateState.Available -> FilledTonalButton(onClick = { onInstall(state.release) }) { Text("Update") }
                is UpdateState.Failed -> {
                    val release = state.release
                    if (release != null) {
                        TextButton(onClick = { onOpenPage(release.pageUrl) }) { Text("Open page") }
                    } else {
                        TextButton(onClick = onCheck) { Text("Retry") }
                    }
                }
                UpdateState.Idle, UpdateState.UpToDate -> TextButton(onClick = onCheck) { Text("Check") }
                else -> Unit
            }
        }
        when (state) {
            is UpdateState.Downloading -> {
                Spacer(Modifier.height(12.dp))
                val progress = state.progress
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            is UpdateState.Available -> if (state.release.notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    state.release.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 6,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 40.dp),
                )
            }
            else -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewCard(
    state: IslandUiState,
    actions: IslandActions,
    onEvent: (IslandEvent) -> Unit,
    onMusic: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .height(156.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(22.dp)),
        ) {
            val width = maxWidth
            LaunchedEffect(width) {
                state.geometry = IslandGeometry(
                    cameraWidth = 12.dp,
                    cameraCenterX = width / 2,
                    pillHeight = 30.dp,
                    screenWidth = width,
                )
            }
            Box(Modifier.fillMaxSize().padding(top = 8.dp)) {
                Island(state, actions)
                // The "camera" the capsule wraps around.
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 9.dp)
                        .size(12.dp)
                        .background(Color(0xFF0E0E12), RoundedCornerShape(6.dp)),
                )
            }
        }
        FlowRow(
            Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PreviewChip(Icons.Rounded.Notifications, "Notification") { onEvent(sampleNotification()) }
            PreviewChip(Icons.Rounded.MusicNote, "Music") { onMusic() }
            PreviewChip(Icons.Rounded.BatteryChargingFull, "Charging") { onEvent(IslandEvent.Charging(true, 64)) }
            PreviewChip(Icons.Rounded.Bluetooth, "Bluetooth") { onEvent(IslandEvent.Bluetooth(true, "Pixel Buds Pro", true)) }
            PreviewChip(Icons.Rounded.LockOpen, "Unlock") { onEvent(IslandEvent.Unlocked()) }
        }
    }
}

@Composable
private fun PreviewChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
    )
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
        )
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun SetupRow(
    icon: ImageVector,
    title: String,
    body: String,
    done: Boolean,
    action: String,
    onClick: () -> Unit,
) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (done) Icons.Rounded.CheckCircle else icon,
            contentDescription = null,
            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        if (done) {
            Text("On", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        } else {
            FilledTonalButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun PrefSwitch(
    icon: ImageVector?,
    title: String,
    initial: Boolean,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) {
    var checked by remember { mutableStateOf(initial) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = { checked = it; onChange(it) })
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    val ours = ComponentName(context, IslandAccessibilityService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
}

private fun sampleNotification() = IslandEvent.Notification(
    key = "preview",
    packageName = "preview",
    appLabel = "Messages",
    title = "Sam",
    text = "Are we still on for dinner tonight? I booked the place by the river 🍜",
    appIcon = null,
    largeIcon = null,
    contentIntent = null,
)

private fun sampleMedia() = MediaInfo(
    packageName = "preview",
    appLabel = "Music",
    title = "Midnight Drive",
    artist = "The Placeholders",
    art = null,
    isPlaying = true,
    durationMs = 214_000,
    positionMs = 48_000,
    positionUpdatedAt = SystemClock.elapsedRealtime(),
    playbackSpeed = 1f,
)

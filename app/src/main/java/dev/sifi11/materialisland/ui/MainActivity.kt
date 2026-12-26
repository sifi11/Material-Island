package dev.sifi11.materialisland.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import design.dither.components.*
import design.dither.dither.ditherScrollEdges
import design.dither.theme.Dither
import design.dither.theme.DitherTheme
import design.dither.theme.Motion
import dev.sifi11.materialisland.island.*
import dev.sifi11.materialisland.service.IslandAccessibilityService
import dev.sifi11.materialisland.service.SystemPopups
import dev.sifi11.materialisland.update.LauncherLink
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Bumped on every resume so permission status is re-read after visiting Settings. */
    private var resumeCount by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App(resumeCount) }
    }

    override fun onResume() {
        super.onResume()
        resumeCount++
    }
}

@Composable
private fun App(resumeCount: Int) {
    val context = LocalContext.current
    val prefs = remember { IslandPrefs(context) }
    val scope = rememberCoroutineScope()
    val toasts = remember { ToastState() }
    var inSettings by rememberSaveable { mutableStateOf(false) }
    BackHandler(inSettings) { inSettings = false }

    val detectedCamera = remember(resumeCount) {
        CameraSpot.detect(context.getSystemService(WindowManager::class.java), context.resources.displayMetrics.density)
    }
    val preview = remember { IslandPreview(scope, prefs) }
    val look = remember { AppLook(context, prefs, preview.state) }
    DisposableEffect(look) { look.follow(); onDispose(look::unfollow) }
    // The launcher may have been installed, updated or removed since.
    LaunchedEffect(resumeCount) { LauncherLink.refreshLook(context) }
    LaunchedEffect(detectedCamera) { preview.detectedCamera = detectedCamera }
    // If the island stopped without cleaning up (crash, force stop), give the system its pop-ups back.
    LaunchedEffect(resumeCount) { if (!IslandBus.overlayRunning) SystemPopups.sync(context, prefs, islandActive = false) }
    fun tryEvent(event: IslandEvent) {
        preview.island.showNow(event)
        if (IslandBus.overlayRunning) IslandBus.post(event)
        else toasts.show("Turn on the island service to see this at your camera too")
    }

    DitherTheme(palette = look.current.palette, mode = look.current.mode, ditherIntensity = look.current.dither) {
        OverlayScaffold(
            Modifier.background(Dither.colors.bg),
            foreground = {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp)) { ToastHost(toasts) }
            },
        ) {
            AnimatedContent(
                targetState = inSettings,
                transitionSpec = {
                    val direction = if (targetState) 1 else -1
                    (slideInHorizontally(Motion.snappy()) { it / 4 * direction } + fadeIn(tween(200)))
                        .togetherWith(slideOutHorizontally(Motion.snappy()) { -it / 4 * direction } + fadeOut(tween(120)))
                },
                label = "screen",
            ) { settings ->
                val list = rememberLazyListState()
                LazyColumn(
                    Modifier.fillMaxSize().ditherScrollEdges(list), list,
                    contentPadding = PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        if (settings) ScreenHeader("Settings", onBack = { inSettings = false })
                        else ScreenHeader("Dither Island", large = true) {
                            CircleIconButton(Icons.Rounded.Settings, "Settings", { inSettings = true }, style = CircleStyle.Tonal)
                        }
                    }
                    padded { PreviewCard(preview, onEvent = ::tryEvent) }
                    if (settings) settingsItems(prefs, preview, look, resumeCount, detectedCamera) else homeItems(resumeCount, toasts)
                }
            }
        }
    }
}

/** An item inset from the screen's edges; the header and its back button manage their own. */
internal fun LazyListScope.padded(content: @Composable () -> Unit) = item { Box(Modifier.padding(horizontal = 16.dp)) { content() } }

private fun LazyListScope.homeItems(resumeCount: Int, toasts: ToastState) {
    padded {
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
        Group("Setup") {
            SetupRow(
                Icons.Rounded.Accessibility, "Show the island",
                "Turn on Dither Island under Accessibility so it can draw around your camera, even on the lock screen. " +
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
    padded { UpdatesSection(toasts) }
    padded {
        Text(
            "Tap the island to open what it shows, swipe it up to dismiss, swipe a notification down to read it, " +
                "and long-press music to open the player. Choose where your camera is, when the island shows and how big it gets in Settings.",
            Modifier.padding(horizontal = 8.dp), style = Dither.type.small, color = Dither.colors.textTertiary,
        )
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    val ours = ComponentName(context, IslandAccessibilityService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
}

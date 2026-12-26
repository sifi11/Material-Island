package dev.sifi11.materialisland.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import design.dither.components.*
import design.dither.theme.*
import dev.sifi11.materialisland.island.*
import dev.sifi11.materialisland.service.SystemPopups
import dev.sifi11.materialisland.update.LauncherLink
import dev.sifi11.materialisland.update.LookLink
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The look of the app and its preview, kept in step with the settings so changes show at once, wherever they're made. */
@Stable
internal class AppLook(private val context: Context, private val prefs: IslandPrefs, private val island: IslandUiState) {
    var current by mutableStateOf(prefs.look); private set
    var matching by mutableStateOf(prefs.matchLauncher); private set

    // SharedPreferences only holds its listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key in IslandPrefs.LookKeys) read() }

    private fun read() {
        current = prefs.look
        matching = prefs.matchLauncher
        island.wear(current)
    }

    fun follow() {
        prefs.prefs.registerOnSharedPreferenceChangeListener(listener)
        read()
    }

    fun unfollow() = prefs.prefs.unregisterOnSharedPreferenceChangeListener(listener)

    /** Changes the look, in the launcher too while matching it. */
    fun choose(look: Look) {
        // Its look is known from last time before it has answered.
        val shared = matching && (LauncherLink.look.value == LookLink.Linked || prefs.launcherLook != null)
        if (shared) LauncherLink.pushLook(context, look) else prefs.ownLook = look
    }

    fun match(launcher: Boolean) {
        prefs.matchLauncher = launcher
        if (launcher) LauncherLink.refreshLook(context)
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.settingsItems(
    prefs: IslandPrefs, preview: IslandPreview, look: AppLook, resumeCount: Int, detected: CameraSpot,
) {
    padded { CameraSection(prefs, preview, detected) }
    padded { LookSection(prefs, preview, look) }
    padded { IslandSection(prefs, preview) }
    padded { GesturesSection(prefs, preview) }
    padded { QuickLaunchSection(prefs, preview) }
    padded { QuickControlsSection(resumeCount) }
    padded { PopOutSection(prefs) }
    padded { SystemPopupsSection(prefs, resumeCount) }
}

@Composable
private fun IslandSection(prefs: IslandPrefs, preview: IslandPreview) = Group("Island") {
    Choice(
        "Visibility",
        if (preview.state.alwaysVisible) "A small black capsule stays around the camera all the time"
        else "The island hides until there's something to show",
        options = listOf(true, false), selected = preview.state.alwaysVisible,
        label = { if (it) "Always visible" else "When needed" },
    ) {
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
        preview.island.showNow(sample)
        if (IslandBus.overlayRunning) IslandBus.post(sample)
    }
}

@Composable
private fun PopOutSection(prefs: IslandPrefs) = Group("Pop out for") {
    PrefSwitch(Icons.Rounded.Notifications, "Notifications", prefs.notifications) { prefs.notifications = it }
    PrefSwitch(Icons.Rounded.Reply, "Reply from the island", prefs.replies, "Answer messages from a field in the notification card") { prefs.replies = it }
    PrefSwitch(Icons.Rounded.MusicNote, "Music & media", prefs.media) { prefs.media = it }
    PrefSwitch(Icons.Rounded.Download, "Downloads & progress", prefs.progress, "Stay on the island while a download runs") { prefs.progress = it }
    PrefSwitch(Icons.Rounded.BatteryChargingFull, "Charging started or stopped", prefs.charging) { prefs.charging = it }
    PrefSwitch(Icons.Rounded.Bluetooth, "Bluetooth connected or disconnected", prefs.bluetooth) { prefs.bluetooth = it }
    PrefSwitch(Icons.Rounded.LockOpen, "Phone unlocked", prefs.unlock) { prefs.unlock = it }
    PrefSwitch(Icons.Rounded.BatteryAlert, "Low battery", prefs.lowBattery, "At 20%, 10% and 5% while not charging") { prefs.lowBattery = it }
    PrefSwitch(Icons.Rounded.Vibration, "Ring, vibrate or silent", prefs.ringer) { prefs.ringer = it }
}

@Composable
private fun SystemPopupsSection(prefs: IslandPrefs, resumeCount: Int) = Group("System pop-ups") {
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

/**
 * Where the island grows from: the camera cutout Android reports, or a spot set by hand for
 * phones where that's wrong or missing. While a slider moves, the island at the real camera is
 * outlined so it can be lined up with the lens.
 */
@Composable
private fun CameraSection(prefs: IslandPrefs, preview: IslandPreview, detected: CameraSpot) = Group("Camera") {
    var custom by remember { mutableStateOf(prefs.cameraCustom) }
    var spot by remember { mutableStateOf(prefs.customCamera ?: detected) }
    fun save(new: CameraSpot) {
        spot = new
        prefs.customCamera = new
        preview.customCamera = new.takeIf { custom }
        preview.island.place()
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
        preview.island.place()
    }
    Cell {
        AnimatedVisibility(custom) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                CameraSlider(Icons.Rounded.SwapHoriz, "Left to right", "${(spot.xFraction * 100).toInt()}%", spot.xFraction, 0f..1f) {
                    save(spot.copy(xFraction = it))
                }
                CameraSlider(Icons.Rounded.SwapVert, "From the top", "${spot.centerY.value.toInt()} dp", spot.centerY.value, CameraSpot.DownRange) {
                    save(spot.copy(centerY = it.dp))
                }
                CameraSlider(Icons.Rounded.CameraFront, "Camera size", "${spot.width.value.toInt()} dp", spot.width.value, CameraSpot.SizeRange) {
                    save(spot.copy(width = it.dp, height = it.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val presets = listOf("Left" to 0.12f, "Center" to 0.5f, "Right" to 0.88f)
                    SegmentedTabs(
                        presets.map { it.first }, presets.indexOfFirst { abs(spot.xFraction - it.second) < 0.005f },
                        { save(spot.copy(xFraction = presets[it].second)) }, Modifier.weight(1f), inset = 0.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    PillButton("Reset", { save(detected) }, style = PillStyle.Ghost, compact = true)
                }
            }
        }
    }
}

/** Dither's [SeekBar] mapped onto [range]; it reports every step of a drag through onScrub, so the island follows live. */
@Composable
private fun CameraSlider(
    icon: ImageVector, title: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) = Column {
    val colors = Dither.colors
    val span = range.endInclusive - range.start
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Icon(icon, null, Modifier.size(18.dp), colors.textSecondary)
        Spacer(Modifier.width(8.dp))
        Text(title, Modifier.weight(1f), style = Dither.type.body, color = colors.text)
        Text(value, style = Dither.type.mono, color = colors.textSecondary)
    }
    SeekBar(
        fraction = { ((current - range.start) / span).coerceIn(0f, 1f) },
        onSeek = { onChange(range.start + it * span) },
        description = title,
        onScrub = { if (it != null) onChange(range.start + it * span) },
    )
}

private val ThemeLabels = mapOf(
    ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.SOFT to "Soft",
    ThemeMode.WHITE to "White", ThemeMode.DARK to "Dark", ThemeMode.BLACK to "Black",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookSection(prefs: IslandPrefs, preview: IslandPreview, look: AppLook) = Group("Look") {
    val colors = Dither.colors
    val current = look.current
    val link by LauncherLink.look.collectAsState()
    when (link) {
        LookLink.None -> Unit
        LookLink.TooOld -> InfoRow(Icons.Rounded.Sync, "Match Dither Launcher", "Needs a newer Dither Launcher")
        LookLink.Linked -> SwitchRow(Icons.Rounded.Sync, "Match Dither Launcher", look.matching, "Changing either one changes both", look::match)
    }
    Cell {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text("Palette", style = Dither.type.bodyStrong, color = colors.text)
            Text("The accent for the app and the island. The island itself always stays dark.", style = Dither.type.small, color = colors.textSecondary)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DitherPalette.entries.forEach { palette ->
                    val selected = palette == current.palette
                    Column(
                        Modifier.weight(1f).selectable(selected, role = Role.RadioButton) { look.choose(current.copy(palette = palette)) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val swatch = palette.variant(colors.isDark).accent
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(swatch)
                                .border(if (selected) 2.dp else Dp.Hairline, if (selected) colors.text else colors.hairlineStrong, CircleShape),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(palette.label.uppercase(), style = Dither.type.monoSmall, color = if (selected) colors.text else colors.textTertiary, maxLines = 1)
                    }
                }
            }
        }
    }
    Cell {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text("Theme", style = Dither.type.bodyStrong, color = colors.text)
            Text("Light or dark for the app. Soft and Black ease glare and save power on OLED.", style = Dither.type.small, color = colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeLabels.forEach { (mode, name) -> DitherChip(name, mode == current.mode, { look.choose(current.copy(mode = mode)) }) }
            }
        }
    }
    val levels = listOf(0f to "Off", 0.5f to "Low", 1f to "Full")
    Choice(
        "Pixel layer", "The dithered fades and edges. Off swaps them for flat ones.",
        options = levels, selected = levels.minBy { abs(it.first - current.dither) }, label = { it.second },
    ) { look.choose(current.copy(dither = it.first)) }
    var speed by remember { mutableStateOf(prefs.animationSpeed) }
    Choice("Animation speed", "How quickly the island springs open and shut.", AnimationSpeed.entries, speed, { it.name }) {
        speed = it
        prefs.animationSpeed = it
        preview.state.animationSpeed = it
    }
}

internal val GestureLabels = mapOf(IdleGesture.Controls to "Controls", IdleGesture.Shortcuts to "Quick launch", IdleGesture.Nothing to "Nothing")

@Composable
private fun GesturesSection(prefs: IslandPrefs, preview: IslandPreview) = Group("Gestures") {
    if (!preview.state.alwaysVisible) {
        SetupRow(
            Icons.Rounded.TouchApp, "Needs “Always visible”",
            "The resting island only answers touches while it stays around the camera.",
            done = false, action = "Turn on",
        ) { prefs.alwaysVisible = true; preview.state.alwaysVisible = true }
    }
    var tap by remember { mutableStateOf(prefs.idleTap) }
    var long by remember { mutableStateOf(prefs.idleLongPress) }
    Choice("Tap", "What tapping the resting island opens.", IdleGesture.entries, tap, { GestureLabels.getValue(it) }) {
        tap = it; prefs.idleTap = it; preview.state.idleTap = it
    }
    Choice("Long-press or double-tap", null, IdleGesture.entries, long, { GestureLabels.getValue(it) }) {
        long = it; prefs.idleLongPress = it; preview.state.idleLongPress = it
    }
}

@Composable
private fun QuickLaunchSection(prefs: IslandPrefs, preview: IslandPreview) = Group("Quick launch") {
    fun update(list: List<String>) { prefs.shortcuts = list; preview.shortcutPackages = prefs.shortcuts }
    val colors = Dither.colors
    var sheet by remember { mutableStateOf(false) }
    val chosen = preview.shortcutPackages
    Cell {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row {
                Text("Apps on the card", Modifier.weight(1f), style = Dither.type.bodyStrong, color = colors.text)
                Text("${chosen.size}/${IslandPrefs.MaxShortcuts}", style = Dither.type.mono, color = colors.textSecondary)
            }
            Text(
                if (chosen.isEmpty()) "Pick up to ${IslandPrefs.MaxShortcuts} apps to open from the island."
                else "Tap an app to remove it.",
                style = Dither.type.small, color = colors.textSecondary,
            )
            if (chosen.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    preview.state.shortcuts.forEach { app ->
                        Box(Modifier.size(48.dp).clip(CircleShape).selectable(false, role = Role.Button) { update(chosen - app.packageName) }, contentAlignment = Alignment.Center) {
                            app.icon?.let { Image(it.asImageBitmap(), "Remove ${app.label}", Modifier.size(40.dp)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            PillButton(
                "Add app", { sheet = true }, style = PillStyle.Secondary, icon = Icons.Rounded.Add, compact = true,
                enabled = chosen.size < IslandPrefs.MaxShortcuts,
            )
        }
    }
    if (sheet) {
        DitherSheet({ sheet = false }) { close ->
            AppPicker(exclude = chosen.toSet()) { pkg -> update(chosen + pkg); close {} }
        }
    }
}

private class AppEntry(val packageName: String, val label: String, val icon: androidx.compose.ui.graphics.ImageBitmap)

/** Every launchable app, with a search box. Labels and icons load off the main thread. */
@Composable
private fun AppPicker(exclude: Set<String>, onPick: (String) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.Default) {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, 0)
                .distinctBy { it.activityInfo.packageName }
                .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm).toBitmap(96, 96).asImageBitmap()) }
                .sortedBy { it.label.lowercase() }
        }
    }
    Text("Add an app", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = Dither.type.headline, color = Dither.colors.text)
    DitherTextField(query, { query = it }, "Search apps", Modifier.padding(horizontal = 16.dp).fillMaxWidth(), leading = Icons.Rounded.Search)
    Spacer(Modifier.height(8.dp))
    val list = apps
    if (list == null) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
    } else {
        val shown = list.filter { it.packageName !in exclude && it.label.contains(query.trim(), ignoreCase = true) }
        LazyColumn(Modifier.heightIn(max = 380.dp)) {
            items(shown, key = { it.packageName }) { app ->
                ListRow(app.label, onClick = { onPick(app.packageName) }, leading = { Image(app.icon, null, Modifier.size(40.dp)) })
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun QuickControlsSection(resumeCount: Int) = Group("Quick controls") {
    val context = LocalContext.current
    SetupRow(
        Icons.Rounded.LightMode, "Brightness slider",
        "Lets the controls card change screen brightness. Android asks you to allow “Modify system settings”.",
        done = remember(resumeCount) { Settings.System.canWrite(context) }, action = "Allow",
    ) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
}

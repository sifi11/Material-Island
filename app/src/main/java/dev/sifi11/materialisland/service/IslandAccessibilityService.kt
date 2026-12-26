package dev.sifi11.materialisland.service

import android.accessibilityservice.AccessibilityService
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.*
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.*
import android.view.WindowManager.LayoutParams as WindowParams
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.bundleOf
import androidx.lifecycle.*
import androidx.savedstate.*
import dev.sifi11.materialisland.island.*
import dev.sifi11.materialisland.media.PendingIntents
import dev.sifi11.materialisland.update.LauncherLink
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Hosts the island. An accessibility overlay is the only window type a regular app can place
 * over the status bar and camera cutout (and over the lock screen), which is where the island
 * lives. The service does not inspect any accessibility events.
 */
class IslandAccessibilityService : AccessibilityService(), SavedStateRegistryOwner {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: IslandPrefs
    private val scope = MainScope()
    private val state = IslandUiState()
    private val island = IslandBehavior(scope, PhoneEffects())
    private var root: FrameLayout? = null
    private var layoutParams: WindowParams? = null
    /** The window's true position, before [pixelShift]. */
    private var windowX = 0
    private var windowY = 0
    private lateinit var pixelShift: PixelShift

    // Compose needs a lifecycle and saved-state owner; a window added from a service has neither.
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry get() = savedState.savedStateRegistry

    private val lastBluetoothEvent = HashMap<String, Pair<Boolean, Long>>()
    private var lastBatteryPercent = -1
    private var lastRinger: RingerMode? = null
    private var shortcutsJob: Job? = null
    private lateinit var controls: QuickControlsController

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            IslandPrefs.KEY_ALWAYS_VISIBLE -> state.alwaysVisible = prefs.alwaysVisible
            IslandPrefs.KEY_SIZE -> state.size = prefs.size
            IslandPrefs.KEY_MEDIA -> onMedia(IslandBus.media.value)
            IslandPrefs.KEY_PROGRESS -> onProgress(IslandBus.progress.value)
            in IslandPrefs.LookKeys -> state.wear(prefs.look)
            IslandPrefs.KEY_ANIMATION_SPEED -> state.animationSpeed = prefs.animationSpeed
            IslandPrefs.KEY_IDLE_TAP -> state.idleTap = prefs.idleTap
            IslandPrefs.KEY_IDLE_LONG_PRESS -> state.idleLongPress = prefs.idleLongPress
            IslandPrefs.KEY_SHORTCUTS -> loadShortcuts()
            IslandPrefs.KEY_REPLACE_POPUPS, IslandPrefs.KEY_NOTIFICATIONS -> syncSystemPopups()
            in IslandPrefs.CameraKeys -> {
                // Line it up with the lens from its true position; it drifts on from there.
                pixelShift.reset()
                updateGeometry()
                // Show the island where it now sits while it's being moved, even if it's normally hidden.
                island.place()
            }
        }
    }

    /** Rotation, resolution or cutout changes move the camera, so re-measure. */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) = if (displayId == Display.DEFAULT_DISPLAY) updateGeometry() else Unit
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> IslandBus.post(IslandEvent.Charging(true, batteryLevel()))
                Intent.ACTION_POWER_DISCONNECTED -> IslandBus.post(IslandEvent.Charging(false, batteryLevel()))
                Intent.ACTION_USER_PRESENT -> IslandBus.post(IslandEvent.Unlocked())
                BluetoothDevice.ACTION_ACL_CONNECTED -> onBluetooth(intent, connected = true)
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> onBluetooth(intent, connected = false)
                // Both are sticky: the first delivery is the current state, not a change.
                Intent.ACTION_BATTERY_CHANGED -> onBatteryChanged(intent, initial = isInitialStickyBroadcast)
                AudioManager.RINGER_MODE_CHANGED_ACTION ->
                    onRingerChanged(intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1), initial = isInitialStickyBroadcast)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WindowManager::class.java)
        prefs = IslandPrefs(this)
        pixelShift = PixelShift(resources.displayMetrics.density)
        state.alwaysVisible = prefs.alwaysVisible
        state.size = prefs.size
        state.wear(prefs.look)
        state.animationSpeed = prefs.animationSpeed
        state.idleTap = prefs.idleTap
        state.idleLongPress = prefs.idleLongPress
        loadShortcuts()
        controls = QuickControlsController(this) { island.onControls(controls.read()) }.also(QuickControlsController::start)
        prefs.prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        // From here on the launcher's theme changes reach the island, whether or not the app is open.
        LauncherLink.refreshLook(this)

        attachOverlay()
        val filter = IntentFilter().apply {
            listOf(
                Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_USER_PRESENT,
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED,
                Intent.ACTION_BATTERY_CHANGED, AudioManager.RINGER_MODE_CHANGED_ACTION,
            ).forEach(::addAction)
        }
        ContextCompat.registerReceiver(this, systemReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        scope.launch { IslandBus.events.collect { if (prefs.allows(it)) island.post(it) } }
        scope.launch { shiftPixels() }
        scope.launch { IslandBus.media.collect(::onMedia) }
        scope.launch { IslandBus.progress.collect(::onProgress) }
        scope.launch { snapshotFlow { state.interactive(island) }.distinctUntilChanged().collect(::setTouchable) }
        scope.launch { snapshotFlow { island.replying }.distinctUntilChanged().collect(::setTakesKeyboard) }
        // In landscape the island hides, so the system's own pop-ups come back there.
        scope.launch { snapshotFlow { state.hidden }.distinctUntilChanged().collect { syncSystemPopups() } }
        IslandBus.overlayRunning = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        IslandBus.overlayRunning = false
        scope.cancel()
        if (::controls.isInitialized) controls.stop()
        if (::prefs.isInitialized) SystemPopups.sync(this, prefs, islandActive = false)
        runCatching { unregisterReceiver(systemReceiver) }
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        if (::prefs.isInitialized) prefs.prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGeometry()
        state.themeGeneration++
    }

    private fun attachOverlay() {
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        val container = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked != MotionEvent.ACTION_OUTSIDE) return super.dispatchTouchEvent(ev)
                island.onOutsideTouch()
                return false
            }
        }
        container.addView(ComposeView(this).apply {
            setContent { Island(state, island, onBoundsChanged = ::fitWindowTo) }
        })
        container.setViewTreeLifecycleOwner(this)
        container.setViewTreeSavedStateRegistryOwner(this)

        val lp = WindowParams(
            WindowParams.WRAP_CONTENT,
            WindowParams.WRAP_CONTENT,
            WindowParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowParams.FLAG_NOT_FOCUSABLE or WindowParams.FLAG_NOT_TOUCHABLE or WindowParams.FLAG_LAYOUT_IN_SCREEN or
                WindowParams.FLAG_LAYOUT_NO_LIMITS or WindowParams.FLAG_WATCH_OUTSIDE_TOUCH or
                // Without this, the window would swallow every touch on screen while it's focusable for a reply.
                WindowParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "DitherIsland"
        }
        layoutParams = lp
        updateGeometry(applyLayout = false)
        // The token can already be gone if Android is unbinding the service (app update, permission change);
        // it binds again moments later, so skip this time rather than crash.
        runCatching { windowManager.addView(container, lp) }
            .onSuccess { root = container }
            .onFailure { Log.w(TAG, "Couldn't add the island window", it) }
    }

    /**
     * Centers the island on the camera and sizes it to wrap around it. The camera is the cutout
     * Android reports (or the middle of the status bar without one), unless the user placed it by hand.
     */
    private fun updateGeometry(applyLayout: Boolean = true) {
        val lp = layoutParams ?: return
        val bounds = windowManager.currentWindowMetrics.bounds
        val density = resources.displayMetrics.density
        state.hidden = bounds.width() > bounds.height()

        val camera = prefs.camera(CameraSpot.detect(windowManager, density))
        val screenWidth = (bounds.width() / density).dp
        val geometry = IslandGeometry.around(camera, screenWidth)
        state.geometry = geometry
        windowY = ((camera.centerY - geometry.pillHeight / 2).coerceAtLeast(2.dp).value * density).roundToInt()
        lp.x = windowX + pixelShift.x
        lp.y = windowY + pixelShift.y
        if (applyLayout) relayout()
    }

    /**
     * The window wraps the island exactly (so touches elsewhere on the status bar still work) and
     * follows it as it grows, shrinks and slides. Sizes are explicit rather than WRAP_CONTENT
     * because Android caps wrap-content overlay windows at the 320dp dialog width.
     */
    private fun fitWindowTo(left: Dp, width: Dp, height: Dp) {
        val lp = layoutParams ?: return
        val density = resources.displayMetrics.density
        windowX = (left.value * density).roundToInt()
        val x = windowX + pixelShift.x
        val w = ceil(width.value * density).toInt().coerceAtLeast(1)
        val h = ceil(height.value * density).toInt().coerceAtLeast(1)
        if (lp.x == x && lp.width == w && lp.height == h) return
        lp.x = x; lp.width = w; lp.height = h
        relayout()
    }

    /** Drifts the island by a pixel now and then while it rests on screen, against burn-in (see [PixelShift]). */
    private suspend fun shiftPixels() {
        val power = getSystemService(PowerManager::class.java)
        while (true) {
            delay(PixelShift.StepMs)
            val lp = layoutParams ?: continue
            if (!state.resting(island) || !power.isInteractive) continue
            pixelShift.step()
            lp.x = windowX + pixelShift.x
            lp.y = windowY + pixelShift.y
            relayout()
        }
    }

    private fun setTouchable(touchable: Boolean) {
        val lp = layoutParams ?: return
        val flag = WindowParams.FLAG_NOT_TOUCHABLE
        lp.flags = if (touchable) lp.flags and flag.inv() else lp.flags or flag
        relayout()
    }

    private fun syncSystemPopups() = SystemPopups.sync(this, prefs, islandActive = !state.hidden)

    private fun relayout() {
        val view = root ?: return
        runCatching { windowManager.updateViewLayout(view, layoutParams) }
    }

    /** The island's window is normally not focusable, so it never steals the keyboard; a reply field needs it to. */
    private fun setTakesKeyboard(takes: Boolean) {
        val lp = layoutParams ?: return
        val flag = WindowParams.FLAG_NOT_FOCUSABLE
        lp.flags = if (takes) lp.flags and flag.inv() else lp.flags or flag
        lp.softInputMode = if (takes) {
            WindowParams.SOFT_INPUT_STATE_VISIBLE or WindowParams.SOFT_INPUT_ADJUST_NOTHING
        } else WindowParams.SOFT_INPUT_STATE_UNSPECIFIED
        relayout()
    }

    /** Resolves the pinned apps' names and icons off the main thread; apps that were uninstalled are skipped. */
    private fun loadShortcuts() {
        val packages = prefs.shortcuts
        shortcutsJob?.cancel()
        shortcutsJob = scope.launch {
            val resolved = withContext(Dispatchers.Default) {
                packages.mapNotNull { pkg ->
                    val info = runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
                    Shortcut(
                        pkg, packageManager.getApplicationLabel(info).toString(),
                        runCatching { packageManager.getApplicationIcon(info).toBitmap(96, 96) }.getOrNull(),
                    )
                }
            }
            state.shortcuts = resolved
        }
    }

    private fun onMedia(info: MediaInfo?) = island.onMedia(info.takeIf { prefs.media })

    private fun onProgress(info: LiveProgress?) = island.onProgress(info.takeIf { prefs.progress })

    /** Does what the island asks for on the phone itself. */
    private inner class PhoneEffects : IslandEffects {
        private val service get() = this@IslandAccessibilityService

        override fun openNotification(event: IslandEvent.Notification) = send(event.contentIntent, "open notification")

        override fun runNotificationAction(action: NotificationAction) = send(action.intent, "run notification action")

        override fun openProgress(progress: LiveProgress) = send(progress.contentIntent, "open the download's app")

        private fun send(intent: PendingIntent?, what: String) {
            if (intent == null) return
            runCatching { PendingIntents.sendAllowingBackgroundStart(intent) }.onFailure { Log.w(TAG, "Couldn't $what", it) }
        }

        override fun sendReply(event: IslandEvent.Notification, text: String) {
            val reply = event.reply ?: return
            val fillIn = Intent()
            RemoteInput.addResultsToIntent(arrayOf(reply.remoteInput), fillIn, bundleOf(reply.remoteInput.resultKey to text))
            runCatching { reply.intent.send(service, 0, fillIn) }.onFailure { Log.w(TAG, "Couldn't send the reply", it) }
        }

        override fun media(command: MediaCommand) = IslandBus.sendMediaCommand(command)

        override fun launchShortcut(shortcut: Shortcut) {
            packageManager.getLaunchIntentForPackage(shortcut.packageName)?.let { start(it, "launch ${shortcut.packageName}") }
        }

        override fun readControls() = controls.read()
        override fun setVolume(fraction: Float) = controls.setVolume(fraction)
        override fun setBrightness(fraction: Float) = controls.setBrightness(fraction)
        override fun setTorch(on: Boolean, level: Float) = controls.setTorch(on, level)

        override fun requestBrightnessAccess() =
            start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")), "open the brightness permission page")

        private fun start(intent: Intent, what: String) {
            runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Log.w(TAG, "Couldn't $what", it) }
        }
    }

    private fun batteryLevel(): Int =
        getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)

    /** Warns once each time the battery drops past a [LowBatteryLevels] mark while unplugged. */
    private fun onBatteryChanged(intent: Intent, initial: Boolean) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val percent = level * 100 / scale
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val previous = lastBatteryPercent
        lastBatteryPercent = percent
        if (initial || plugged || previous < 0) return
        if (LowBatteryLevels.any { percent <= it && previous > it }) IslandBus.post(IslandEvent.LowBattery(percent))
    }

    private fun onRingerChanged(value: Int, initial: Boolean) {
        val mode = when (value) {
            AudioManager.RINGER_MODE_NORMAL -> RingerMode.Ring
            AudioManager.RINGER_MODE_VIBRATE -> RingerMode.Vibrate
            AudioManager.RINGER_MODE_SILENT -> RingerMode.Silent
            else -> return
        }
        val previous = lastRinger
        lastRinger = mode
        if (!initial && previous != null && previous != mode) IslandBus.post(IslandEvent.Ringer(mode))
    }

    private fun onBluetooth(intent: Intent, connected: Boolean) {
        val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val now = SystemClock.elapsedRealtime()
        val last = lastBluetoothEvent[device.address]
        if (last != null && last.first == connected && now - last.second < 10_000) return

        val event = try {
            // Only paired devices: unpaired BLE gadgets connect and drop constantly.
            if (device.bondState != BluetoothDevice.BOND_BONDED) return
            val isAudio = device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
            IslandEvent.Bluetooth(connected, device.alias ?: device.name ?: "Bluetooth device", isAudio)
        } catch (e: SecurityException) {
            // BLUETOOTH_CONNECT not granted: still announce it, just without the name.
            IslandEvent.Bluetooth(connected, "Bluetooth device", isAudioDevice = false)
        }
        lastBluetoothEvent[device.address] = connected to now
        IslandBus.post(event)
    }

    private companion object {
        const val TAG = "IslandService"
        val LowBatteryLevels = listOf(20, 10, 5)
    }
}

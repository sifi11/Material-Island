package dev.sifi11.materialisland.service

import android.accessibilityservice.AccessibilityService
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.sifi11.materialisland.island.Island
import dev.sifi11.materialisland.island.IslandActions
import dev.sifi11.materialisland.island.IslandBus
import dev.sifi11.materialisland.island.IslandEvent
import dev.sifi11.materialisland.island.IslandGeometry
import dev.sifi11.materialisland.island.IslandPrefs
import dev.sifi11.materialisland.island.IslandUiState
import dev.sifi11.materialisland.island.MediaCommand
import dev.sifi11.materialisland.island.MediaInfo
import dev.sifi11.materialisland.media.PendingIntents
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Hosts the island. An accessibility overlay is the only window type a regular app can place
 * over the status bar and camera cutout (and over the lock screen), which is where the island
 * lives. The service does not inspect any accessibility events.
 */
class IslandAccessibilityService : AccessibilityService(), IslandActions {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: IslandPrefs
    private val scope = MainScope()
    private val state = IslandUiState()
    private val lifecycleOwner = OverlayLifecycleOwner()
    private var root: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val queue = Channel<IslandEvent>(capacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val dismissSignal = Channel<Unit>(Channel.CONFLATED)
    private var mediaHideJob: Job? = null
    private var mediaCollapseJob: Job? = null
    private val lastBluetoothEvent = HashMap<String, Pair<Boolean, Long>>()

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            IslandPrefs.KEY_IDLE_PILL -> state.showIdlePill = prefs.showIdlePill
            IslandPrefs.KEY_MEDIA -> onMedia(IslandBus.media.value)
        }
    }

    /** Rotation, resolution or cutout changes move the camera, so re-measure. */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) updateGeometry()
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> IslandBus.post(IslandEvent.Charging(true, batteryLevel()))
                Intent.ACTION_POWER_DISCONNECTED -> IslandBus.post(IslandEvent.Charging(false, batteryLevel()))
                Intent.ACTION_USER_PRESENT -> IslandBus.post(IslandEvent.Unlocked())
                BluetoothDevice.ACTION_ACL_CONNECTED -> onBluetooth(intent, connected = true)
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> onBluetooth(intent, connected = false)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WindowManager::class.java)
        prefs = IslandPrefs(this)
        state.showIdlePill = prefs.showIdlePill
        prefs.prefs.registerOnSharedPreferenceChangeListener(prefsListener)

        attachOverlay()
        registerSystemReceiver()
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        scope.launch {
            IslandBus.events.collect { event -> if (prefs.allows(event)) queue.trySend(event) }
        }
        scope.launch { runQueue() }
        scope.launch { IslandBus.media.collect(::onMedia) }
        scope.launch {
            snapshotFlow { state.interactive }.distinctUntilChanged().collect(::setTouchable)
        }
        IslandBus.overlayRunning = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        IslandBus.overlayRunning = false
        scope.cancel()
        runCatching { unregisterReceiver(systemReceiver) }
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        if (::prefs.isInitialized) prefs.prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        lifecycleOwner.destroy()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGeometry()
        state.themeGeneration++
    }

    // region Overlay window

    private fun attachOverlay() {
        lifecycleOwner.start()
        val composeView = ComposeView(this).apply {
            setContent {
                Island(
                    state = state,
                    actions = this@IslandAccessibilityService,
                    onBoundsChanged = ::fitWindowTo,
                )
            }
        }
        val container = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    onTouchOutside()
                    return false
                }
                return super.dispatchTouchEvent(ev)
            }
        }
        container.addView(composeView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        container.setViewTreeLifecycleOwner(lifecycleOwner)
        container.setViewTreeSavedStateRegistryOwner(lifecycleOwner)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "MaterialIsland"
        }
        layoutParams = lp
        root = container
        updateGeometry(applyLayout = false)
        windowManager.addView(container, lp)
    }

    /** Centers the island on the camera cutout and sizes it to wrap around it. */
    private fun updateGeometry(applyLayout: Boolean = true) {
        val lp = layoutParams ?: return
        val metrics = windowManager.currentWindowMetrics
        val bounds = metrics.bounds
        val density = resources.displayMetrics.density
        val insets = metrics.windowInsets
        val statusBarHeight = insets.getInsets(WindowInsets.Type.statusBars()).top
        val cutout = insets.displayCutout?.boundingRectTop?.takeUnless { it.isEmpty }

        val landscape = bounds.width() > bounds.height()
        state.hidden = landscape

        val minPill = 28 * density
        val maxPill = 40 * density
        val cameraWidthPx: Float
        val centerX: Float
        val pillHeightPx: Float
        val pillTopPx: Float
        if (cutout != null) {
            cameraWidthPx = cutout.width().toFloat()
            centerX = cutout.exactCenterX()
            pillHeightPx = (cutout.height() + 10 * density).coerceIn(minPill, maxPill)
            pillTopPx = (cutout.exactCenterY() - pillHeightPx / 2).coerceAtLeast(2 * density)
        } else {
            // No cutout (or emulator): a small capsule in the middle of the status bar.
            cameraWidthPx = 16 * density
            centerX = bounds.exactCenterX()
            pillHeightPx = minPill
            pillTopPx = ((statusBarHeight - pillHeightPx) / 2).coerceAtLeast(4 * density)
        }

        state.geometry = IslandGeometry(
            cameraWidth = (cameraWidthPx / density).dp,
            cameraCenterX = (centerX / density).dp,
            pillHeight = (pillHeightPx / density).dp,
            screenWidth = (bounds.width() / density).dp,
        )
        lp.y = pillTopPx.roundToInt()
        if (applyLayout) root?.let { runCatching { windowManager.updateViewLayout(it, lp) } }
    }

    /**
     * The window wraps the island exactly (so touches elsewhere on the status bar still work) and
     * follows it as it grows, shrinks and slides. Sizes are explicit rather than WRAP_CONTENT
     * because Android caps wrap-content overlay windows at the 320dp dialog width.
     */
    private fun fitWindowTo(left: Dp, width: Dp, height: Dp) {
        val lp = layoutParams ?: return
        val density = resources.displayMetrics.density
        val x = (left.value * density).roundToInt()
        val w = ceil(width.value * density).toInt().coerceAtLeast(1)
        val h = ceil(height.value * density).toInt().coerceAtLeast(1)
        if (lp.x == x && lp.width == w && lp.height == h) return
        lp.x = x
        lp.width = w
        lp.height = h
        root?.let { runCatching { windowManager.updateViewLayout(it, lp) } }
    }

    private fun setTouchable(touchable: Boolean) {
        val lp = layoutParams ?: return
        val flag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        lp.flags = if (touchable) lp.flags and flag.inv() else lp.flags or flag
        root?.let { runCatching { windowManager.updateViewLayout(it, lp) } }
    }

    private fun onTouchOutside() {
        if (state.mediaExpanded && state.current == null) setMediaExpanded(false)
    }

    // endregion

    // region Event queue

    private suspend fun runQueue() {
        for (event in queue) {
            dismissSignal.tryReceive() // drop a stale dismiss (channel is conflated)
            state.current = event
            withTimeoutOrNull(event.durationMs) { dismissSignal.receive() }
            state.current = null
            // Let the shrink animation breathe before the next pop.
            delay(300)
        }
    }

    override fun dismissCurrent() {
        if (state.current != null) dismissSignal.trySend(Unit) else setMediaExpanded(false)
    }

    override fun openNotification(event: IslandEvent.Notification) {
        event.contentIntent?.let { intent ->
            runCatching { PendingIntents.sendAllowingBackgroundStart(intent) }
                .onFailure { Log.w(TAG, "Couldn't open notification", it) }
        }
        dismissCurrent()
    }

    // endregion

    // region Media

    private fun onMedia(info: MediaInfo?) {
        val previous = state.media
        if (info == null || !prefs.media) {
            mediaHideJob?.cancel()
            state.media = null
            state.mediaVisible = false
            state.mediaExpanded = false
            return
        }
        state.media = info
        if (info.isPlaying) {
            mediaHideJob?.cancel()
            val wasVisible = state.mediaVisible
            state.mediaVisible = true
            val newTrack = previous == null || previous.title != info.title || previous.packageName != info.packageName
            if (!wasVisible || newTrack) setMediaExpanded(true, autoCollapseMs = 4_000)
        } else if (mediaHideJob?.isActive != true) {
            // Keep the paused song around for a while so it can be resumed from the island.
            mediaHideJob = scope.launch {
                delay(20_000)
                state.mediaVisible = false
                state.mediaExpanded = false
            }
        }
    }

    override fun media(command: MediaCommand) {
        IslandBus.sendMediaCommand(command)
        if (command == MediaCommand.OpenApp) setMediaExpanded(false)
        else if (state.mediaExpanded) setMediaExpanded(true, autoCollapseMs = 6_000)
    }

    override fun setMediaExpanded(expanded: Boolean) = setMediaExpanded(expanded, autoCollapseMs = 8_000)

    private fun setMediaExpanded(expanded: Boolean, autoCollapseMs: Long) {
        mediaCollapseJob?.cancel()
        state.mediaExpanded = expanded
        if (expanded) {
            mediaCollapseJob = scope.launch {
                delay(autoCollapseMs)
                state.mediaExpanded = false
            }
        }
    }

    // endregion

    // region System events

    private fun registerSystemReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(this, systemReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    private fun batteryLevel(): Int {
        val battery = getSystemService(BatteryManager::class.java)
        return battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    }

    private fun onBluetooth(intent: Intent, connected: Boolean) {
        val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val address = device.address
        val now = SystemClock.elapsedRealtime()
        val last = lastBluetoothEvent[address]
        if (last != null && last.first == connected && now - last.second < 10_000) return

        val event = try {
            // Only paired devices: unpaired BLE gadgets connect and drop constantly.
            if (device.bondState != BluetoothDevice.BOND_BONDED) return
            val name = device.alias ?: device.name ?: "Bluetooth device"
            val isAudio = device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
            IslandEvent.Bluetooth(connected, name, isAudio)
        } catch (e: SecurityException) {
            // BLUETOOTH_CONNECT not granted: still announce it, just without the name.
            IslandEvent.Bluetooth(connected, "Bluetooth device", isAudioDevice = false)
        }
        lastBluetoothEvent[address] = connected to now
        IslandBus.post(event)
    }

    // endregion

    private companion object {
        const val TAG = "IslandService"
    }
}

package dev.sifi11.materialisland.service

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import dev.sifi11.materialisland.island.QuickControls

/** Reads and changes the volume, screen brightness and flashlight behind the island's quick controls card. */
class QuickControlsController(private val context: Context, private val onTorchChanged: () -> Unit) {

    private val audio = context.getSystemService(AudioManager::class.java)
    private val camera = context.getSystemService(CameraManager::class.java)
    private val torchCameraId: String? = findTorchCamera()
    private val torchLevels: Int = torchCameraId?.let(::maxTorchLevel) ?: 1
    private var torchOn = false
    private var torchLevel = 1f

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torchCameraId) return
            torchOn = enabled
            onTorchChanged()
        }
        override fun onTorchModeUnavailable(cameraId: String) = Unit
    }

    fun start() {
        if (torchCameraId != null) camera.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
    }

    fun stop() {
        if (torchCameraId != null) camera.unregisterTorchCallback(torchCallback)
    }

    fun read(): QuickControls {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val brightness = if (Settings.System.canWrite(context)) {
            val value = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            ((value - 1) / 254f).coerceIn(0f, 1f)
        } else null
        return QuickControls(
            volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat(),
            brightness = brightness,
            torchAvailable = torchCameraId != null,
            torchOn = torchOn,
            torchLevel = torchLevel,
            torchLevels = torchLevels,
        )
    }

    fun setVolume(fraction: Float) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        // Flags 0: no system volume panel on top of ours.
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (fraction.coerceIn(0f, 1f) * max).toInt().coerceIn(0, max), 0)
    }

    fun setBrightness(fraction: Float) {
        if (!Settings.System.canWrite(context)) return
        val resolver = context.contentResolver
        // Automatic brightness would immediately override what the user just chose.
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, (1 + fraction.coerceIn(0f, 1f) * 254).toInt())
    }

    fun setTorch(on: Boolean, level: Float) {
        val id = torchCameraId ?: return
        torchLevel = level.coerceIn(0f, 1f)
        runCatching {
            if (on && torchLevels > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                camera.turnOnTorchWithStrengthLevel(id, (1 + torchLevel * (torchLevels - 1)).toInt().coerceIn(1, torchLevels))
            } else {
                camera.setTorchMode(id, on)
            }
        }.onFailure { Log.w(TAG, "Couldn't change the torch", it) }
        torchOn = on
    }

    private fun findTorchCamera(): String? = runCatching {
        camera.cameraIdList.firstOrNull {
            val c = camera.getCameraCharacteristics(it)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()

    private fun maxTorchLevel(id: String): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
            }.getOrNull() ?: 1
        } else 1

    private companion object { const val TAG = "QuickControls" }
}

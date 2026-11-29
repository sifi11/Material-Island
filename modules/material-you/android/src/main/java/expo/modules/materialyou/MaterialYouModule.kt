package expo.modules.materialyou

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

class MaterialYouModule : Module() {

  private val context: Context
    get() = requireNotNull(appContext.reactContext) { "React context is not available" }

  override fun definition() = ModuleDefinition {
    Name("MaterialYou")

    Events(
      "onMediaChanged",
      "onNotificationPosted",
      "onNotificationRemoved",
      "onListenerStateChanged"
    )

    OnCreate {
      MaterialYouEvents.emitter = { name, payload -> sendEvent(name, payload) }
      val listener = IslandNotificationListener.instance
      if (listener != null) {
        sendEvent("onListenerStateChanged", mapOf("connected" to IslandNotificationListener.isConnected))
        sendEvent("onMediaChanged", listener.currentMediaMap())
      }
    }

    OnDestroy {
      MaterialYouEvents.emitter = null
    }

    /**
     * Returns the Android 12+ wallpaper tonal palettes (13 tones per hue)
     * so JS can build a faithful Material 3 scheme.
     */
    Function("getPalettes") {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return@Function mapOf<String, Any?>(
          "dynamic" to false,
          "sdkInt" to Build.VERSION.SDK_INT
        )
      }
      val res = context.resources
      val tones = listOf(0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 95, 99, 100)

      fun palette(prefix: String): List<String> = tones.mapNotNull { tone ->
        val id = res.getIdentifier("system_${prefix}_$tone", "color", "android")
        if (id == 0) {
          null
        } else {
          try {
            String.format("#%06X", 0xFFFFFF and context.getColor(id))
          } catch (_: Exception) {
            null
          }
        }
      }

      val accent1 = palette("accent1")
      val accent2 = palette("accent2")
      val accent3 = palette("accent3")
      val neutral1 = palette("neutral1")
      val neutral2 = palette("neutral2")

      mapOf<String, Any?>(
        "dynamic" to (accent1.size == tones.size && neutral1.size == tones.size),
        "sdkInt" to Build.VERSION.SDK_INT,
        "tones" to tones,
        "accent1" to accent1,
        "accent2" to accent2,
        "accent3" to accent3,
        "neutral1" to neutral1,
        "neutral2" to neutral2,
        "seed" to accent1.getOrNull(5)
      )
    }

    Function("getDeviceInfo") {
      mapOf<String, Any?>(
        "manufacturer" to Build.MANUFACTURER,
        "brand" to Build.BRAND,
        "model" to Build.MODEL,
        "sdkInt" to Build.VERSION.SDK_INT,
        "release" to Build.VERSION.RELEASE
      )
    }

    Function("isNotificationListenerConnected") {
      IslandNotificationListener.isConnected
    }

    AsyncFunction("hasNotificationAccess") {
      try {
        NotificationManagerCompat.getEnabledListenerPackages(context)
          .contains(context.packageName)
      } catch (_: Exception) {
        false
      }
    }

    Function("openNotificationAccessSettings") {
      try {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
      } catch (_: Exception) {
        try {
          context.startActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          )
        } catch (_: Exception) {
        }
      }
    }

    Function("openAppSettings") {
      try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.parse("package:${context.packageName}")
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (_: Exception) {
      }
    }

    Function("openBatteryOptimizationSettings") {
      try {
        context.startActivity(
          Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
      } catch (_: Exception) {
      }
    }

    Function("openApp") { packageName: String ->
      try {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
          intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(intent)
        }
      } catch (_: Exception) {
      }
    }

    Function("dismissNotification") { key: String ->
      try {
        IslandNotificationListener.instance?.cancelNotification(key)
      } catch (_: Exception) {
      }
    }

    Function("setHideMediaNotification") { enabled: Boolean ->
      context.getSharedPreferences(IslandNotificationListener.PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(IslandNotificationListener.KEY_HIDE_MEDIA, enabled)
        .apply()
    }

    Function("getHideMediaNotification") {
      context.getSharedPreferences(IslandNotificationListener.PREFS, Context.MODE_PRIVATE)
        .getBoolean(IslandNotificationListener.KEY_HIDE_MEDIA, false)
    }

    AsyncFunction("getMediaState") {
      IslandNotificationListener.instance?.currentMediaMap()
        ?: mapOf<String, Any?>("hasMedia" to false)
    }

    Function("mediaPlayPause") {
      IslandNotificationListener.instance?.mediaPlayPause()
    }

    Function("mediaNext") {
      IslandNotificationListener.instance?.mediaNext()
    }

    Function("mediaPrevious") {
      IslandNotificationListener.instance?.mediaPrevious()
    }

    Function("mediaSeekTo") { positionMs: Double ->
      IslandNotificationListener.instance?.mediaSeekTo(positionMs.toLong())
    }

    Function("mediaStop") {
      IslandNotificationListener.instance?.mediaStop()
    }
  }
}

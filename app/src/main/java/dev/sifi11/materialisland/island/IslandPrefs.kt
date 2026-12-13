package dev.sifi11.materialisland.island

import android.content.Context
import android.content.SharedPreferences

/** User toggles for which events make the island pop out. */
class IslandPrefs(context: Context) {
    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("island", Context.MODE_PRIVATE)

    var notifications: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATIONS, value).apply()

    var media: Boolean
        get() = prefs.getBoolean(KEY_MEDIA, true)
        set(value) = prefs.edit().putBoolean(KEY_MEDIA, value).apply()

    var charging: Boolean
        get() = prefs.getBoolean(KEY_CHARGING, true)
        set(value) = prefs.edit().putBoolean(KEY_CHARGING, value).apply()

    var bluetooth: Boolean
        get() = prefs.getBoolean(KEY_BLUETOOTH, true)
        set(value) = prefs.edit().putBoolean(KEY_BLUETOOTH, value).apply()

    var unlock: Boolean
        get() = prefs.getBoolean(KEY_UNLOCK, true)
        set(value) = prefs.edit().putBoolean(KEY_UNLOCK, value).apply()

    /** Keep a small black capsule around the camera even when nothing is happening. */
    var showIdlePill: Boolean
        get() = prefs.getBoolean(KEY_IDLE_PILL, false)
        set(value) = prefs.edit().putBoolean(KEY_IDLE_PILL, value).apply()

    fun allows(event: IslandEvent): Boolean = when (event) {
        is IslandEvent.Notification -> notifications
        is IslandEvent.Charging -> charging
        is IslandEvent.Bluetooth -> bluetooth
        is IslandEvent.Unlocked -> unlock
    }

    companion object {
        const val KEY_NOTIFICATIONS = "notifications"
        const val KEY_MEDIA = "media"
        const val KEY_CHARGING = "charging"
        const val KEY_BLUETOOTH = "bluetooth"
        const val KEY_UNLOCK = "unlock"
        const val KEY_IDLE_PILL = "idle_pill"
    }
}

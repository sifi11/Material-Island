package dev.sifi11.materialisland.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import dev.sifi11.materialisland.island.IslandPrefs

/**
 * Turns Android's heads-up notification pop-ups off while the island shows notifications in their
 * place, and back on afterwards. Changing that setting needs WRITE_SECURE_SETTINGS, which only adb
 * can grant (once, with [GRANT_COMMAND]).
 */
object SystemPopups {
    private const val TAG = "SystemPopups"
    private const val HEADS_UP = "heads_up_notifications_enabled"
    const val GRANT_COMMAND = "adb shell pm grant dev.sifi11.materialisland android.permission.WRITE_SECURE_SETTINGS"

    fun canControl(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /**
     * Suppresses the system pop-ups when [islandActive] and the user asked for it, and otherwise
     * restores them, but only if this app was the one that turned them off.
     */
    fun sync(context: Context, prefs: IslandPrefs, islandActive: Boolean) {
        if (!canControl(context)) return
        val listenerOn = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        val suppress = islandActive && listenerOn && prefs.replaceSystemPopups && prefs.notifications
        val resolver = context.contentResolver
        runCatching {
            if (suppress && !prefs.popupsSuppressed) {
                // Already off by the user's own choice: leave it, and never turn it on later.
                if (Settings.Global.getInt(resolver, HEADS_UP, 1) == 0) return
                Settings.Global.putInt(resolver, HEADS_UP, 0)
                prefs.popupsSuppressed = true
            } else if (!suppress && prefs.popupsSuppressed) {
                Settings.Global.putInt(resolver, HEADS_UP, 1)
                prefs.popupsSuppressed = false
            }
        }.onFailure { Log.w(TAG, "Couldn't change the system pop-up setting", it) }
    }
}

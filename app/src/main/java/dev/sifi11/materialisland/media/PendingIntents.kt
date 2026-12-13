package dev.sifi11.materialisland.media

import android.app.ActivityOptions
import android.app.PendingIntent
import android.os.Build

object PendingIntents {
    /**
     * Fires [intent] from the island. Android 14+ blocks background activity starts from
     * PendingIntents unless the sender opts in; the island is a visible overlay the user tapped,
     * so it is allowed to.
     */
    @Suppress("DEPRECATION")
    fun sendAllowingBackgroundStart(intent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            intent.send(null, 0, null, null, null, null, options.toBundle())
        } else {
            intent.send()
        }
    }
}

package dev.sifi11.materialisland.update

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How far Dither Launcher is with updating this app. */
data class LauncherUpdate(
    val state: State,
    val version: String = "",
    val fraction: Float = 0f,
    val size: Long = 0,
    val message: String = "",
) {
    enum class State { Idle, Checking, Current, Available, Downloading, Ready, Installing, Failed }

    companion object {
        /** Null for a state this version doesn't know. */
        fun of(state: String?, version: String?, fraction: Float, size: Long, message: String?): LauncherUpdate? {
            val s = State.entries.firstOrNull { it.name.equals(state, ignoreCase = true) } ?: return null
            return LauncherUpdate(s, version.orEmpty(), fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f, size, message.orEmpty())
        }
    }
}

/**
 * The connection to Dither Launcher, which keeps this app up to date when both are installed, as it does
 * for Dither Keyboard. It is a content provider in the launcher, at `<its package>.link`: its `update` call,
 * with `check`, `download` or nothing, answers with how far it is, and changes are announced on its URI.
 * Without a launcher that has one, [Updater] does the work.
 */
object LauncherLink {
    private const val TAG = "LauncherLink"
    private val candidates = listOf("dev.sifi11.ditherlauncher", "dev.sifi11.ditherlauncher.debug")

    /** One call at a time, so an older answer never replaces a newer one. */
    private val calls = Mutex()
    private val _update = MutableStateFlow<LauncherUpdate?>(null)
    /** Null when there is no launcher that can update this app, or it hasn't said yet. */
    val update: StateFlow<LauncherUpdate?> = _update.asStateFlow()

    /** Reads how far the launcher is, after asking it to do [action] if there is one. */
    private suspend fun ask(context: Context, action: String? = null) = calls.withLock {
        val target = launcher(context)
        _update.value = if (target == null) null else withContext(Dispatchers.IO) { call(context, target, action) }
    }

    suspend fun check(context: Context) = ask(context, "check")
    suspend fun download(context: Context) = ask(context, "download")

    /**
     * Looks for an update through the launcher and keeps [update] current until cancelled.
     * Returns at once when no launcher here can do that.
     */
    suspend fun follow(context: Context) {
        val target = launcher(context) ?: return ask(context)
        val changes = Channel<Unit>(Channel.CONFLATED)
        // No handler: it only passes the news on, which any thread may do.
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { changes.trySend(Unit) }
        }
        val resolver = context.contentResolver
        // Refused when the launcher is too old to have a link.
        if (runCatching { resolver.registerContentObserver(Uri.parse("content://$target.link"), true, observer) }.isFailure) {
            _update.value = null
            return
        }
        try {
            ask(context)
            when (_update.value?.state) {
                null -> return
                // A check would drop an update that is already found or downloaded.
                LauncherUpdate.State.Idle, LauncherUpdate.State.Current, LauncherUpdate.State.Failed -> check(context)
                else -> Unit
            }
            for (change in changes) ask(context)
        } finally {
            resolver.unregisterContentObserver(observer)
        }
    }

    /** What opens the launcher to install the downloaded update. Android's questions appear over its screen. */
    fun installIntent(context: Context): Intent? = launcher(context)
        ?.let { context.packageManager.getLaunchIntentForPackage(it) }
        ?.putExtra("route", "island-update")

    private fun launcher(context: Context) =
        candidates.firstOrNull { runCatching { context.packageManager.getPackageInfo(it, 0) }.isSuccess }

    private fun call(context: Context, target: String, action: String?): LauncherUpdate? = try {
        // Unstable: with a stable client, Android would stop this app when the launcher crashes.
        context.contentResolver.acquireUnstableContentProviderClient("$target.link")?.use { it.call("update", action, null) }?.let(::read)
    } catch (e: Exception) {
        Log.w(TAG, "The launcher didn't answer", e)
        null
    }

    private fun read(from: Bundle) = LauncherUpdate.of(
        from.getString("state"), from.getString("version"), from.getFloat("fraction"), from.getLong("size"), from.getString("message"),
    )
}

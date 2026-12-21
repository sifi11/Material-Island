package dev.sifi11.materialisland.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A release on GitHub with an APK attached. */
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val pageUrl: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    /** [progress] is 0..1, or null while the size is unknown. */
    data class Downloading(val release: Release, val progress: Float?) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

/**
 * Checks GitHub for a newer release and installs its APK with [PackageInstaller], so the app
 * can update itself without a store. Android still asks the user to confirm every install.
 */
object Updater {
    private const val TAG = "Updater"
    /** Called Material-Island up to 0.9.0. Those versions still update through GitHub's redirect, so that name must stay unused. */
    private const val REPO = "sifi11/dither-island"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun installedVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    suspend fun check(context: Context) {
        val busy = _state.value
        if (busy is UpdateState.Checking || busy is UpdateState.Downloading || busy is UpdateState.Installing) return
        _state.value = UpdateState.Checking
        _state.value = try {
            val release = fetchLatest()
            when {
                // No release, or not newer than what is installed, means nothing to show.
                release == null || !isNewer(release.version, installedVersion(context)) -> UpdateState.UpToDate
                else -> UpdateState.Available(release)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Update check failed", e)
            UpdateState.Failed("Couldn't check for updates. Are you online?")
        }
    }

    /** Downloads [release]'s APK straight into an install session and asks Android to install it. */
    suspend fun install(context: Context, release: Release) {
        val app = context.applicationContext
        _state.value = UpdateState.Downloading(release, null)
        val installer = app.packageManager.packageInstaller
        var sessionId = -1
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                if (release.apkSize > 0) setSize(release.apkSize)
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                withContext(Dispatchers.IO) { download(release, session) }
                val pending = PendingIntent.getBroadcast(
                    app, sessionId, Intent(app, InstallStatusReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                _state.value = UpdateState.Installing(release)
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Update download failed", e)
            if (sessionId != -1) runCatching { installer.abandonSession(sessionId) }
            _state.value = UpdateState.Failed("The download didn't finish. Try again.", release)
        }
    }

    private fun download(release: Release, session: PackageInstaller.Session) {
        val connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            session.openWrite("base.apk", 0, total.takeIf { it > 0 } ?: -1).use { out ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        written += read
                        if (total > 0) (written * 100 / total).toInt().takeIf { it != lastReported }?.let { percent ->
                            lastReported = percent
                            _state.value = UpdateState.Downloading(release, written.toFloat() / total)
                        }
                    }
                    session.fsync(out)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun fetchLatest(): Release? = withContext(Dispatchers.IO) {
        val connection = (URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 15_000
            readTimeout = 15_000
        }
        try {
            if (connection.responseCode == 404) return@withContext null
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val assets = json.optJSONArray("assets") ?: return@withContext null
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") } ?: return@withContext null
            Release(
                version = json.getString("tag_name").removePrefix("v"),
                notes = json.optString("body").trim(),
                apkUrl = apk.getString("browser_download_url"),
                apkSize = apk.optLong("size"),
                pageUrl = json.optString("html_url"),
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Compares dotted versions number by number, so 0.10.0 is newer than 0.9.2. */
    fun isNewer(candidate: String, installed: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(installed)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    internal fun onInstallStatus(context: Context, intent: Intent) {
        val release = (_state.value as? UpdateState.Installing)?.release
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            // On success Android restarts the app, so there is nothing more to show.
            PackageInstaller.STATUS_SUCCESS -> _state.value = UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                _state.value = release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                _state.value = UpdateState.Failed(
                    "This update is signed differently from the installed app. Uninstall Dither Island, " +
                        "then install the new version from the release page.",
                    release,
                )
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Log.w(TAG, "Install failed: $status $message")
                _state.value = UpdateState.Failed("The update couldn't be installed${message?.let { ": $it" } ?: "."}", release)
            }
        }
    }
}

/** Receives the install session's result, including the "confirm install" prompt to show. */
class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onInstallStatus(context, intent)
}

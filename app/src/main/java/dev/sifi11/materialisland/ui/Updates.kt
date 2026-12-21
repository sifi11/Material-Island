package dev.sifi11.materialisland.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.dither.components.*
import design.dither.dither.DitherProgressBar
import design.dither.theme.Dither
import dev.sifi11.materialisland.update.*
import dev.sifi11.materialisland.update.LauncherUpdate.State
import kotlinx.coroutines.launch

/** Dither Launcher keeps the app up to date when it is installed and new enough; otherwise the app does it itself. */
@Composable
internal fun UpdatesSection(toasts: ToastState) = Group("Updates") {
    val context = LocalContext.current
    val launcher by LauncherLink.update.collectAsState()
    LaunchedEffect(Unit) {
        LauncherLink.follow(context)
        // Only gets here when no launcher can do it.
        Updater.check(context)
    }
    launcher?.let { LauncherUpdates(it) } ?: OwnUpdates(toasts)
}

@Composable
private fun LauncherUpdates(update: LauncherUpdate) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed = remember { Updater.installedVersion(context) }
    val check = { scope.launch { LauncherLink.check(context) }; Unit }
    val state = update.state
    UpdateCell(
        done = state == State.Current,
        on = state == State.Current || state == State.Available || state == State.Ready,
        title = when (state) {
            State.Idle, State.Failed -> "App updates"
            State.Checking -> "Checking for updates…"
            State.Current -> "You're up to date"
            State.Available -> "Version ${update.version} is available"
            State.Downloading -> "Downloading ${update.version}…"
            State.Ready -> "Ready to install"
            State.Installing -> "Installing…"
        },
        detail = if (state == State.Failed) update.message.ifEmpty { "Something went wrong" } else "Installed: $installed. Updated by Dither Launcher.",
        failed = state == State.Failed,
        action = {
            when (state) {
                State.Idle, State.Current -> PillButton("Check", check, style = PillStyle.Secondary, compact = true)
                State.Checking -> LoadingIndicator(size = 32.dp)
                State.Available -> PillButton("Download", { scope.launch { LauncherLink.download(context) } }, compact = true)
                State.Ready -> PillButton("Install", { LauncherLink.installIntent(context)?.let(context::startActivity) }, compact = true)
                State.Failed -> PillButton("Retry", check, style = PillStyle.Secondary, compact = true)
                State.Downloading, State.Installing -> Unit
            }
        },
    ) {
        if (state == State.Downloading) {
            Spacer(Modifier.height(14.dp))
            val fraction by rememberUpdatedState(update.fraction)
            DitherProgressBar({ fraction })
        }
    }
}

@Composable
private fun OwnUpdates(toasts: ToastState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    val installed = remember { Updater.installedVersion(context) }
    val check = { scope.launch { Updater.check(context) }; Unit }
    fun install(release: Release) {
        // Android only lets an app install packages once the user allows it for that app.
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            toasts.show("Allow Material Island to install apps, then tap Update again")
        } else {
            scope.launch { Updater.install(context, release) }
        }
    }

    val failed = state as? UpdateState.Failed
    UpdateCell(
        done = state is UpdateState.UpToDate,
        on = state is UpdateState.Available || state is UpdateState.UpToDate,
        title = when (val s = state) {
            is UpdateState.Available -> "Version ${s.release.version} is available"
            is UpdateState.Downloading -> "Downloading ${s.release.version}…"
            is UpdateState.Installing -> "Installing ${s.release.version}…"
            UpdateState.Checking -> "Checking for updates…"
            UpdateState.UpToDate -> "You're up to date"
            else -> "App updates"
        },
        detail = failed?.message ?: "Installed: $installed",
        failed = failed != null,
        action = {
            when (val s = state) {
                is UpdateState.Available -> PillButton("Update", { install(s.release) }, compact = true)
                UpdateState.Checking -> LoadingIndicator(size = 32.dp)
                is UpdateState.Failed -> s.release?.let { release ->
                    PillButton("Open page", { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl))) }, style = PillStyle.Secondary, compact = true)
                } ?: PillButton("Retry", check, style = PillStyle.Secondary, compact = true)
                UpdateState.Idle, UpdateState.UpToDate -> PillButton("Check", check, style = PillStyle.Secondary, compact = true)
                else -> Unit
            }
        },
    ) {
        when (val s = state) {
            is UpdateState.Downloading -> {
                Spacer(Modifier.height(14.dp))
                val progress = s.progress
                if (progress != null) DitherProgressBar({ progress }) else DitherProgressBar({ 0f }, indeterminate = true)
            }
            is UpdateState.Available -> if (s.release.notes.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    s.release.notes, Modifier.padding(start = 54.dp), style = Dither.type.small, color = Dither.colors.textSecondary,
                    maxLines = 6, overflow = TextOverflow.Ellipsis,
                )
            }
            else -> Unit
        }
    }
}

/** The row both ways of updating share: what's going on, a button for it, and [below] it anything more. */
@Composable
private fun UpdateCell(
    done: Boolean,
    on: Boolean,
    title: String,
    detail: String,
    failed: Boolean,
    action: @Composable () -> Unit,
    below: @Composable () -> Unit,
) {
    val colors = Dither.colors
    Cell {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(if (done) Icons.Rounded.Check else Icons.Rounded.SystemUpdate, on = on)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = Dither.type.bodyStrong, color = colors.text)
                    Text(detail, style = Dither.type.small, color = if (failed) colors.danger else colors.textSecondary)
                }
                Spacer(Modifier.width(12.dp))
                action()
            }
            below()
        }
    }
}

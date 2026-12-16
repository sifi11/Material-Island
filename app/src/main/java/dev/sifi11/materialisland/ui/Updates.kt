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
import kotlinx.coroutines.launch

@Composable
internal fun UpdatesSection(toasts: ToastState) = Group("Updates") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    val installed = remember { Updater.installedVersion(context) }
    LaunchedEffect(Unit) { Updater.check(context) }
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

    val colors = Dither.colors
    Cell {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    if (state is UpdateState.UpToDate) Icons.Rounded.Check else Icons.Rounded.SystemUpdate,
                    on = state is UpdateState.Available || state is UpdateState.UpToDate,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val title = when (val s = state) {
                        is UpdateState.Available -> "Version ${s.release.version} is available"
                        is UpdateState.Downloading -> "Downloading ${s.release.version}…"
                        is UpdateState.Installing -> "Installing ${s.release.version}…"
                        UpdateState.Checking -> "Checking for updates…"
                        UpdateState.UpToDate -> "You're up to date"
                        else -> "App updates"
                    }
                    Text(title, style = Dither.type.bodyStrong, color = colors.text)
                    val failed = state as? UpdateState.Failed
                    Text(
                        failed?.message ?: "Installed: $installed", style = Dither.type.small,
                        color = if (failed != null) colors.danger else colors.textSecondary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                when (val s = state) {
                    is UpdateState.Available -> PillButton("Update", { install(s.release) }, compact = true)
                    UpdateState.Checking -> LoadingIndicator(size = 32.dp)
                    is UpdateState.Failed -> s.release?.let { release ->
                        PillButton("Open page", { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl))) }, style = PillStyle.Secondary, compact = true)
                    } ?: PillButton("Retry", check, style = PillStyle.Secondary, compact = true)
                    UpdateState.Idle, UpdateState.UpToDate -> PillButton("Check", check, style = PillStyle.Secondary, compact = true)
                    else -> Unit
                }
            }
            when (val s = state) {
                is UpdateState.Downloading -> {
                    Spacer(Modifier.height(14.dp))
                    val progress = s.progress
                    if (progress != null) DitherProgressBar({ progress }) else DitherProgressBar({ 0f }, indeterminate = true)
                }
                is UpdateState.Available -> if (s.release.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        s.release.notes, Modifier.padding(start = 54.dp), style = Dither.type.small, color = colors.textSecondary,
                        maxLines = 6, overflow = TextOverflow.Ellipsis,
                    )
                }
                else -> Unit
            }
        }
    }
}

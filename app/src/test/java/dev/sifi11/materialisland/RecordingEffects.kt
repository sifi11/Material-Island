package dev.sifi11.materialisland

import dev.sifi11.materialisland.island.*

/** Notes down what the island asks for, in place of a phone. */
class RecordingEffects : IslandEffects {
    val asked = mutableListOf<String>()
    var phoneControls = QuickControls(volume = 0.2f, brightness = 0.4f)

    override fun openNotification(event: IslandEvent.Notification) { asked += "open ${event.key}" }
    override fun runNotificationAction(action: NotificationAction) { asked += "run ${action.title}" }
    override fun sendReply(event: IslandEvent.Notification, text: String) { asked += "reply to ${event.key}: $text" }
    override fun media(command: MediaCommand) { asked += "$command" }
    override fun openProgress(progress: LiveProgress) { asked += "open ${progress.key}" }
    override fun launchShortcut(shortcut: Shortcut) { asked += "launch ${shortcut.packageName}" }
    override fun readControls() = phoneControls
    override fun setVolume(fraction: Float) { asked += "volume $fraction" }
    override fun setBrightness(fraction: Float) { asked += "brightness $fraction" }
    override fun setTorch(on: Boolean, level: Float) { asked += "torch $on $level" }
    override fun requestBrightnessAccess() { asked += "brightness access" }
}

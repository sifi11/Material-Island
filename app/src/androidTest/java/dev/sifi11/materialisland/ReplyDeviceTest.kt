package dev.sifi11.materialisland

import android.app.PendingIntent
import android.app.RemoteInput
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Rect
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import dev.sifi11.materialisland.island.IslandBus
import dev.sifi11.materialisland.island.IslandEvent
import dev.sifi11.materialisland.island.ReplyAction
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Replying from the real island's window, which has to tell taps on the keyboard from taps elsewhere. */
@RunWith(AndroidJUnit4::class)
class ReplyDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    // Otherwise Android turns accessibility services, and so the island, off while a test runs.
    private val automation: UiAutomation = run {
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    }
    private val device = UiDevice.getInstance(instrumentation)

    @Before fun turnOnTheIsland() {
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        device.executeShellCommand("settings put global hide_error_dialogs 1")
        device.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1")
        device.executeShellCommand("settings put secure enabled_accessibility_services ${app.packageName}/dev.sifi11.materialisland.service.IslandAccessibilityService")
        device.executeShellCommand("settings put secure accessibility_enabled 1")
        device.pressHome()
        waitFor("the island") { IslandBus.overlayRunning }
    }

    @After fun turnItOff() {
        device.executeShellCommand("settings delete secure enabled_accessibility_services")
        Configurator.getInstance().uiAutomationFlags = 0
    }

    @Test fun typingKeepsTheCardAndATapElsewhereClosesIt() {
        val intent = PendingIntent.getBroadcast(app, 0, Intent("reply").setPackage(app.packageName), PendingIntent.FLAG_MUTABLE)
        IslandBus.post(
            IslandEvent.Notification(
                key = "test", packageName = app.packageName, appLabel = "Messages", title = "Sam", text = "Dinner?",
                appIcon = null, largeIcon = null, contentIntent = null, durationMs = 60_000,
                reply = ReplyAction("Reply", intent, RemoteInput.Builder("text").build()),
            ),
        )
        waitFor("the reply field") {
            if (find("Reply")?.let { device.click(it.x, it.y) } != true && !typing()) {
                // Long-press the island, around the middle of the status bar.
                val y = app.resources.getDimensionPixelSize(app.resources.getIdentifier("status_bar_height", "dimen", "android")) / 2
                device.swipe(device.displayWidth / 2, y, device.displayWidth / 2, y, 200)
            }
            Thread.sleep(500)
            typing()
        }
        waitFor("the keyboard") { keyboard() != null }
        Thread.sleep(1_500) // until it has slid in
        report("keyboard")

        val keys = keyboard()!!
        repeat(3) {
            device.click(keys.centerX(), keys.top + keys.height() / 2)
            Thread.sleep(700)
        }
        report("typed")
        waitFor("the card to still be there with what was typed") { field()?.text.orEmpty().let { it.isNotEmpty() && !it.startsWith("Reply to") } }

        device.click(device.displayWidth / 2, device.displayHeight * 2 / 5)
        waitFor("the card to close") { field() == null && keyboard() == null }
        report("closed")
    }

    private fun field() = fresh().findObject(By.clazz("android.widget.EditText").pkg(app.packageName))
    private fun typing() = field() != null
    private fun find(text: String) = fresh().findObject(By.pkg(app.packageName).text(text))?.visibleCenter
    private fun keyboard(): Rect? = automation.windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        ?.let { window -> Rect().also(window::getBoundsInScreen) }?.takeIf { it.height() > device.displayHeight / 8 }

    /** The screen as it is now; the test's own copy of it can be out of date. */
    private fun fresh() = device.also { automation.clearCache() }

    private fun report(step: String) {
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { device.takeScreenshot(File(it, "reply-$step.png")) }
    }

    private fun waitFor(what: String, met: () -> Boolean) {
        val end = System.currentTimeMillis() + 40_000
        while (!met()) {
            if (System.currentTimeMillis() > end) {
                report("failed")
                throw AssertionError("Waited too long for $what; field=${field()?.text}, keyboard=${keyboard()}")
            }
            Thread.sleep(100)
        }
    }
}

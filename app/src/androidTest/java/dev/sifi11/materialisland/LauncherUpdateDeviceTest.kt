package dev.sifi11.materialisland

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import dev.sifi11.materialisland.ui.MainActivity
import dev.sifi11.materialisland.update.LauncherLink
import dev.sifi11.materialisland.update.LauncherUpdate.State
import java.io.File
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Updating through the real Dither Launcher. Skipped unless one that can update this app is installed. */
@RunWith(AndroidJUnit4::class)
class LauncherUpdateDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val app = instrumentation.targetContext

    @Before fun connect() = assumeTrue("No launcher that updates this app", runCatching { call("update") }.getOrNull() != null)

    @Test fun updatesThroughTheLauncher() {
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue("The app didn't open", device.wait(Until.hasObject(By.pkg(app.packageName).depth(0)), 20_000))
        // Updates is below the setup steps, and only asks once it's on screen.
        waitFor("the Updates section") {
            if (state == null) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 3, 20)
                Thread.sleep(1_000)
            }
            state != null
        }
        // GitHub may refuse a busy test machine, and that has to reach this app too.
        waitFor("an answer from GitHub") { state in setOf(State.Current, State.Available, State.Failed) }
        report("checked")
        if (state != State.Available) return

        // The preview has a Download chip too, above the Updates heading.
        waitFor("the Download button") {
            // Afresh each time: the test's copy of the screen can be from before the button was there.
            instrumentation.uiAutomation.clearCache()
            val heading = device.findObject(By.text("Updates"))?.visibleBounds
            val button = heading?.let { h -> device.findObjects(By.text("Download")).map { it.visibleCenter }.firstOrNull { it.y > h.bottom } }
            button != null && device.click(button.x, button.y)
        }
        // The launcher only takes a release signed like the installed app, which a debug build isn't.
        waitFor("the download") { state in setOf(State.Ready, State.Failed) }
        report("downloaded")
        assertTrue("${LauncherLink.update.value}", state == State.Ready || "signed differently" in LauncherLink.update.value!!.message)
    }

    @Test fun reachesNothingElseInTheLauncher() {
        assertNull(call("theme"))
        assertNull(call("ask", "hello"))
        assertNull(call("run", "nothing"))
    }

    private val state get() = LauncherLink.update.value?.state

    private fun call(method: String, arg: String? = null) =
        app.contentResolver.call(Uri.parse("content://dev.sifi11.ditherlauncher.debug.link"), method, arg, null)

    /** Keeps what it looks like with the test's results. */
    private fun report(step: String) {
        Log.i("LauncherLink", "$step: ${LauncherLink.update.value}")
        device.waitForIdle()
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { device.takeScreenshot(File(it, "$step.png")) }
    }

    private fun waitFor(what: String, met: () -> Boolean) {
        val end = System.currentTimeMillis() + 60_000
        while (!met()) {
            if (System.currentTimeMillis() > end) throw AssertionError("Waited too long for $what; it is at ${LauncherLink.update.value}")
            Thread.sleep(50)
        }
    }
}

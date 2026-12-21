package dev.sifi11.materialisland

import android.net.Uri
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import design.dither.theme.DitherPalette
import design.dither.theme.ThemeMode
import dev.sifi11.materialisland.island.IslandPrefs
import dev.sifi11.materialisland.island.Look
import dev.sifi11.materialisland.update.LauncherLink
import dev.sifi11.materialisland.update.LookLink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Sharing a theme with the real Dither Launcher. Skipped unless one with a link is installed. */
@RunWith(AndroidJUnit4::class)
class LauncherLookDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val prefs = IslandPrefs(app)
    private var before: Look? = null

    @Before fun connect() {
        before = runCatching { launcher() }.getOrNull()
        assumeTrue("No launcher with a link", before != null)
        prefs.matchLauncher = true
        instrumentation.runOnMainSync { LauncherLink.refreshLook(app) }
        waitFor("the link") { LauncherLink.look.value == LookLink.Linked && prefs.look == before }
    }

    @After fun putBack() { before?.let { launcher(it) } }

    @Test fun followsTheLauncher() {
        for (look in listOf(Look(DitherPalette.MOSS, ThemeMode.DARK, 0.5f), Look(DitherPalette.PLUM, ThemeMode.LIGHT, 1f))) {
            launcher(look)
            waitFor("$look to reach the island") { prefs.look == look }
        }
    }

    @Test fun changesTheLauncher() {
        val own = prefs.ownLook
        val look = Look(DitherPalette.HARBOR, ThemeMode.BLACK, 0f)
        instrumentation.runOnMainSync { LauncherLink.pushLook(app, look) }
        assertEquals("shown at once", look, prefs.look)
        waitFor("$look to reach the launcher") { launcher() == look }
        assertEquals("the island's own look is kept", own, prefs.ownLook)
    }

    @Test fun keepsItsOwnLookWhenNotMatching() {
        prefs.matchLauncher = false
        val own = prefs.ownLook
        launcher(Look(DitherPalette.DUNE, ThemeMode.SOFT, 1f))
        waitFor("the launcher's look") { prefs.launcherLook?.palette == DitherPalette.DUNE }
        assertEquals(own, prefs.look)
        prefs.matchLauncher = true
        assertEquals(DitherPalette.DUNE, prefs.look.palette)
    }

    /** The launcher's look, after changing it to [new] if given, without going through [LauncherLink]. */
    private fun launcher(new: Look? = null): Look? {
        val extras = new?.let { Bundle().apply { putString("palette", it.palette.name); putString("mode", it.mode.name); putFloat("dither", it.dither) } }
        val state = app.contentResolver.call(Uri.parse("content://dev.sifi11.ditherlauncher.debug.link"), if (new == null) "state" else "theme", null, extras)
        return state?.let { Look.of(it.getString("palette"), it.getString("mode"), it.getFloat("dither")) }
    }

    private fun waitFor(what: String, met: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!met()) {
            if (System.currentTimeMillis() > end) throw AssertionError("Waited too long for $what; the look is ${prefs.look}, the link ${LauncherLink.look.value}")
            Thread.sleep(50)
        }
    }
}

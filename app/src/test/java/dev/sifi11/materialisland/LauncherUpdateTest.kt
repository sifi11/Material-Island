package dev.sifi11.materialisland

import dev.sifi11.materialisland.update.LauncherUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LauncherUpdateTest {
    @Test fun readsEveryStateTheLauncherSends() {
        for (s in listOf("idle", "checking", "current", "available", "downloading", "ready", "installing", "failed")) {
            assertEquals(s, LauncherUpdate.of(s, null, 0f, 0, null)?.state?.name?.lowercase())
        }
        assertEquals(
            LauncherUpdate(LauncherUpdate.State.Downloading, "0.8.0", 1f),
            LauncherUpdate.of("downloading", "0.8.0", 3f, 0, null),
        )
    }

    @Test fun refusesUnknownStates() {
        assertNull(LauncherUpdate.of(null, null, 0f, 0, null))
        assertNull(LauncherUpdate.of("paused", null, 0f, 0, null))
    }
}

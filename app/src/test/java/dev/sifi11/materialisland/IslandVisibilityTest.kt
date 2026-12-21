package dev.sifi11.materialisland

import dev.sifi11.materialisland.island.*
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the island answers to in each visibility mode, on screen and in the app's preview. */
class IslandVisibilityTest {
    private val state = IslandUiState()

    @Test fun whenNeededOnlyAnswersWhileShowingSomething() {
        state.alwaysVisible = false
        assertFalse(state.interactive)
        assertFalse(state.canOpen(IdleGesture.Controls))
        assertFalse(state.canOpen(IdleGesture.Shortcuts))
        state.current = IslandEvent.Unlocked()
        assertTrue(state.interactive)
    }

    @Test fun alwaysVisibleOpensWhatItsGesturesAreSetTo() {
        state.alwaysVisible = true
        assertTrue(state.interactive)
        assertTrue(state.canOpen(IdleGesture.Controls))
        assertTrue(state.canOpen(IdleGesture.Shortcuts))
        state.idleLongPress = IdleGesture.Nothing
        assertFalse(state.canOpen(IdleGesture.Shortcuts))
        state.idleTap = IdleGesture.Nothing
        assertFalse(state.interactive)
        assertFalse(state.canOpen(IdleGesture.Nothing))
    }
}

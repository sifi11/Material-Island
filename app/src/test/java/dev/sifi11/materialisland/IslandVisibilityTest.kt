package dev.sifi11.materialisland

import dev.sifi11.materialisland.island.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the island answers to in each visibility mode, on screen and in the app's preview. */
class IslandVisibilityTest {
    private val state = IslandUiState()
    private val island = IslandBehavior(CoroutineScope(StandardTestDispatcher()), RecordingEffects())

    @Test fun whenNeededOnlyAnswersWhileShowingSomething() {
        state.alwaysVisible = false
        assertFalse(state.interactive(island))
        assertFalse(state.canOpen(IdleGesture.Controls))
        assertFalse(state.canOpen(IdleGesture.Shortcuts))
        island.post(IslandEvent.Unlocked())
        assertTrue(state.interactive(island))
    }

    @Test fun alwaysVisibleOpensWhatItsGesturesAreSetTo() {
        state.alwaysVisible = true
        assertTrue(state.interactive(island))
        assertTrue(state.canOpen(IdleGesture.Controls))
        assertTrue(state.canOpen(IdleGesture.Shortcuts))
        state.idleLongPress = IdleGesture.Nothing
        assertFalse(state.canOpen(IdleGesture.Shortcuts))
        state.idleTap = IdleGesture.Nothing
        assertFalse(state.interactive(island))
        assertFalse(state.canOpen(IdleGesture.Nothing))
    }
}

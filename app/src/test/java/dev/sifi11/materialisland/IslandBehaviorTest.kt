package dev.sifi11.materialisland

import dev.sifi11.materialisland.island.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the island shows and for how long, on screen and in the app's preview. Time is virtual. */
@OptIn(ExperimentalCoroutinesApi::class)
class IslandBehaviorTest {
    private val effects = RecordingEffects()

    /** The scope's timers are dropped at the end, as when the service stops. */
    private fun island(test: suspend TestScope.(IslandBehavior) -> Unit) =
        runTest { test(IslandBehavior(backgroundScope, effects)) }

    private fun TestScope.pass(ms: Long) { advanceTimeBy(ms); runCurrent() }

    private fun notification(key: String = "n") = IslandEvent.Notification(
        key = key, packageName = "app", appLabel = "App", title = "Sam", text = "Hi",
        appIcon = null, largeIcon = null, contentIntent = null,
    )

    private fun song(title: String = "One", playing: Boolean = true) = MediaInfo(
        packageName = "player", appLabel = "Player", title = title, artist = "", art = null, isPlaying = playing,
        durationMs = 1_000, positionMs = 0, positionUpdatedAt = 0, playbackSpeed = 1f,
    )

    private val unlocked = IslandEvent.Unlocked(durationMs = 1_000)
    private val charging = IslandEvent.Charging(true, 50, durationMs = 2_000)

    // Events

    @Test fun showsEventsOneAfterAnother() = island { island ->
        island.post(unlocked)
        island.post(charging)
        assertEquals(unlocked, island.current)
        pass(999)
        assertEquals(unlocked, island.current)
        pass(1)
        assertNull("a breath in between", island.current)
        pass(299)
        assertNull(island.current)
        pass(1)
        assertEquals(charging, island.current)
        pass(2_300)
        assertEquals(IslandContent.Idle, island.content)
        island.post(unlocked)
        assertEquals("ready for more", unlocked, island.current)
    }

    @Test fun anEventDuringTheBreathWaitsForIt() = island { island ->
        island.post(unlocked)
        pass(1_100)
        island.post(charging)
        assertNull(island.current)
        pass(200)
        assertEquals(charging, island.current)
    }

    @Test fun dropsTheOldestWaitingEvents() = island { island ->
        island.post(unlocked)
        for (level in 1..10) island.post(IslandEvent.LowBattery(level, durationMs = 1_000))
        pass(1_300)
        assertEquals(3, (island.current as IslandEvent.LowBattery).levelPercent)
    }

    @Test fun showNowReplacesCurrentAndWaitingEvents() = island { island ->
        island.post(notification("a"))
        island.expandNotification()
        island.showReplyField(true)
        island.post(charging)
        island.showNow(unlocked)
        assertEquals(IslandContent.Event(unlocked), island.content)
        assertFalse(island.replying)
        pass(1_300)
        assertNull("nothing was left waiting", island.current)
    }

    @Test fun dismissingMovesOnToTheNextEvent() = island { island ->
        island.post(charging)
        island.post(unlocked)
        island.dismissCurrent()
        assertNull(island.current)
        pass(300)
        assertEquals(unlocked, island.current)
        pass(999)
        assertEquals("with its own full time", unlocked, island.current)
    }

    // Notifications

    @Test fun anOpenedNotificationStaysLonger() = island { island ->
        island.post(notification())
        pass(4_000)
        island.expandNotification()
        assertTrue(island.expanded)
        pass(7_999)
        assertTrue(island.expanded)
        pass(1)
        assertNull(island.current)
    }

    @Test fun onlyNotificationsOpen() = island { island ->
        island.post(unlocked)
        island.expandNotification()
        assertFalse(island.expanded)
        pass(1_000)
        assertNull(island.current)
    }

    @Test fun staysAsLongAsAReplyIsTyped() = island { island ->
        island.post(notification())
        island.expandNotification()
        island.showReplyField(true)
        pass(10 * 60_000)
        assertTrue(island.replying)
        assertTrue(island.expanded)
    }

    @Test fun sendingAReplyPutsTheNotificationAway() = island { island ->
        val event = notification()
        island.post(event)
        island.expandNotification()
        island.showReplyField(true)
        island.sendReply(event, "Yes")
        assertEquals(listOf("reply to n: Yes"), effects.asked)
        assertNull(island.current)
        assertFalse(island.replying)
    }

    @Test fun usingANotificationPutsItAway() = island { island ->
        val event = notification()
        island.showNow(event)
        island.openNotification(event)
        assertNull(island.current)
        island.showNow(event)
        island.runNotificationAction(NotificationAction("Archive", null))
        assertNull(island.current)
        assertEquals(listOf("open n", "run Archive"), effects.asked)
    }

    // Music and progress

    @Test fun musicStaysUnderEventsAndOverDownloads() = island { island ->
        island.onProgress(LiveProgress("d", "app", "App", "File", null, 0.5f, null))
        assertEquals(IslandContent.Progress, island.content)
        island.onMedia(song())
        assertEquals(IslandContent.MediaCompact, island.content)
        island.post(unlocked)
        assertEquals(IslandContent.Event(unlocked), island.content)
        pass(1_000)
        assertEquals(IslandContent.MediaCompact, island.content)
        island.onMedia(null)
        assertEquals(IslandContent.Progress, island.content)
    }

    @Test fun theMusicCardFoldsByItself() = island { island ->
        island.onMedia(song())
        island.openMedia(true)
        pass(7_999)
        assertTrue(island.mediaExpanded)
        pass(1)
        assertEquals(IslandContent.MediaCompact, island.content)
    }

    @Test fun usingTheMusicCardKeepsItOpen() = island { island ->
        island.onMedia(song())
        island.openMedia(true)
        pass(7_000)
        island.media(MediaCommand.PlayPause)
        pass(5_999)
        assertTrue(island.mediaExpanded)
        pass(1)
        assertFalse(island.mediaExpanded)
        assertEquals(listOf("PlayPause"), effects.asked)
    }

    @Test fun theMusicCardStaysOpenThroughTrackChanges() = island { island ->
        island.onMedia(song("One"))
        island.openMedia(true)
        pass(5_000)
        island.media(MediaCommand.Next)
        island.onMedia(song("Two"))
        assertEquals(IslandContent.MediaExpanded, island.content)
        pass(5_999)
        island.onMedia(song("Three")) // by itself, which doesn't keep the card open for longer
        assertTrue(island.mediaExpanded)
        pass(1)
        assertEquals(IslandContent.MediaCompact, island.content)
        island.onMedia(song("Four"))
        assertEquals("new music arrives compact", IslandContent.MediaCompact, island.content)
    }

    @Test fun pausedMusicLeavesAfterAWhileUnlessResumed() = island { island ->
        island.onMedia(song())
        island.onMedia(song(playing = false))
        pass(15_000)
        island.onMedia(song())
        pass(60_000)
        assertEquals(IslandContent.MediaCompact, island.content)
        island.onMedia(song(playing = false))
        pass(10_000)
        island.onMedia(song(playing = false)) // another update doesn't start the wait over
        pass(9_999)
        assertEquals(IslandContent.MediaCompact, island.content)
        pass(1)
        assertEquals(IslandContent.Idle, island.content)
    }

    // Panels

    @Test fun aPanelClosesWhenLeftAlone() = island { island ->
        island.openPanel(IslandPanel.Controls)
        assertEquals("read as it opens", effects.phoneControls, island.controls)
        pass(5_000)
        island.setVolume(0.9f)
        assertEquals(0.9f, island.controls.volume)
        pass(5_999)
        assertEquals(IslandPanel.Controls, island.panel)
        pass(1)
        assertNull(island.panel)
        assertEquals(listOf("volume 0.9"), effects.asked)
    }

    @Test fun brightnessStaysUnknownWithoutPermission() = island { island ->
        effects.phoneControls = QuickControls(brightness = null)
        island.openPanel(IslandPanel.Controls)
        island.setBrightness(0.7f)
        assertNull(island.controls.brightness)
    }

    @Test fun aPanelGivesWayToEvents() = island { island ->
        island.openPanel(IslandPanel.Shortcuts)
        island.post(unlocked)
        assertNull(island.panel)
        pass(1_000)
        assertEquals(IslandContent.Idle, island.content)
    }

    @Test fun launchingAnAppClosesThePanel() = island { island ->
        island.openPanel(IslandPanel.Shortcuts)
        island.launchShortcut(Shortcut("maps", "Maps", null))
        assertNull(island.panel)
        assertEquals(listOf("launch maps"), effects.asked)
    }

    // Putting things away

    @Test fun dismissesFromTheTopDown() = island { island ->
        island.onMedia(song())
        island.openMedia(true)
        island.post(charging)
        island.dismissCurrent()
        assertEquals(IslandContent.MediaExpanded, island.content)
        island.openPanel(IslandPanel.Controls)
        island.dismissCurrent()
        assertEquals(IslandContent.MediaExpanded, island.content)
        island.dismissCurrent()
        assertEquals(IslandContent.MediaCompact, island.content)
    }

    @Test fun touchingOutsideFoldsMusicAndPanels() = island { island ->
        island.onMedia(song())
        island.openMedia(true)
        island.onOutsideTouch()
        assertEquals(IslandContent.MediaCompact, island.content)
        island.openPanel(IslandPanel.Controls)
        island.onOutsideTouch()
        assertNull(island.panel)
    }

    @Test fun touchingOutsideClosesAnOpenedNotification() = island { island ->
        island.post(notification())
        island.expandNotification()
        island.onOutsideTouch()
        assertNull(island.current)
    }

    @Test fun touchingOutsideWhileReplyingClosesTheCardAtOnce() = island { island ->
        island.post(notification())
        island.expandNotification()
        island.showReplyField(true)
        pass(20_000) // past the card's usual time
        island.onOutsideTouch()
        assertNull(island.current)
        assertFalse(island.replying)
        assertTrue("nothing is sent", effects.asked.isEmpty())
    }

    @Test fun touchingOutsideClosesOnlyTheCardOnTop() = island { island ->
        island.onMedia(song())
        island.openMedia(true)
        island.post(notification())
        island.expandNotification()
        island.onOutsideTouch()
        assertEquals(IslandContent.MediaExpanded, island.content)
    }

    @Test fun touchingOutsideLeavesACompactEvent() = island { island ->
        island.post(charging)
        island.onOutsideTouch()
        assertEquals(charging, island.current)
    }

    @Test fun placingShowsTheIslandForAMoment() = island { island ->
        island.place()
        pass(2_000)
        island.place()
        pass(2_499)
        assertTrue(island.placing)
        pass(1)
        assertFalse(island.placing)
    }
}

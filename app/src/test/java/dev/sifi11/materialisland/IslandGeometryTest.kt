package dev.sifi11.materialisland

import androidx.compose.ui.unit.dp
import dev.sifi11.materialisland.island.CameraSpot
import dev.sifi11.materialisland.island.IslandGeometry
import org.junit.Assert.assertEquals
import org.junit.Test

/** The capsule's measurements, shared by the island on screen and the app's preview. */
class IslandGeometryTest {
    @Test fun keepsTheCamerasOwnWidthAndPlace() {
        val g = IslandGeometry.around(CameraSpot(0.25f, 20.dp, width = 50.dp, height = 24.dp), 400.dp)
        assertEquals(50.dp, g.cameraWidth)
        assertEquals(100.dp, g.cameraCenterX)
        assertEquals(34.dp, g.pillHeight)
    }

    @Test fun heightStaysWithinTheStatusBar() {
        assertEquals(28.dp, IslandGeometry.around(CameraSpot(0.5f, 20.dp, 6.dp), 400.dp).pillHeight)
        assertEquals(IslandGeometry.MaxPillHeight, IslandGeometry.around(CameraSpot(0.5f, 20.dp, 60.dp), 400.dp).pillHeight)
    }
}

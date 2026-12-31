package cn.edu.xyc.campus.walk

import org.junit.Assert.*
import org.junit.Test

class DemoCameraTest {
    @Test fun allLegsFitBetweenTheTopControlsAndBottomSheetEvenOnShortScreens() {
        for ((w, h) in listOf(360 to 640, 390 to 844, 412 to 915)) {
            val bottom = h - 275f
            val screen = Viewport(w.toFloat(), h.toFloat(), 142f, bottom, 1f)
            for (place in demoPlaces) {
                val trip = demoTrip(null, place)
                val camera = screen.fit(trip.points)
                for (p in trip.points) {
                    assertTrue(camera.x(p) in 32f..(w - 32f))
                    assertTrue(camera.y(p) in 196f..(bottom - 20f))
                }
            }
        }
    }

    @Test fun pinchKeepsPointUnderFingersAndPanCannotLoseTheMap() {
        val screen = Viewport(390f, 844f, 140f, 800f, 1f)
        val center = screen.fit(emptyList())
        val zoom = screen.transform(center, center.x(here), center.y(here), 0f, 0f, 1.4f)
        assertEquals(center.x(here), zoom.x(here), .01f)
        assertEquals(center.y(here), zoom.y(here), .01f)
        val drag = screen.transform(zoom, 0f, 0f, -20000f, 20000f, 1f)
        assertTrue(drag.x(MapPoint(490, 0)) >= 389.9f)
        assertTrue(drag.y(MapPoint(0, -100)) <= .1f)
    }
}

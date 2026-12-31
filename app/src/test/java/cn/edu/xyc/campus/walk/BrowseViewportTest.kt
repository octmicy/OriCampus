package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.amap.BrowseViewport
import cn.edu.xyc.campus.walk.amap.LocationFix
import cn.edu.xyc.campus.walk.amap.MapPoint
import org.junit.Assert.*
import org.junit.Test

class BrowseViewportTest {
    private val fix = LocationFix(MapPoint(28.1, 116.3), 12f)

    @Test fun retryRemovesStaleBlueDotEvenIfNewFixNeverArrives() {
        val located = BrowseViewport().requestFix().receive(fix)
        assertEquals(fix, located.fix)
        assertEquals(fix.point, located.camera?.target)
        assertNull(located.requestFix().fix)
    }

    @Test fun gestureDuringLocationKeepsTheFixButDoesNotPullTheCameraBack() {
        val browsing = BrowseViewport().requestFix().userMoved().receive(fix)
        assertEquals(fix, browsing.fix)
        assertNull(browsing.camera)
    }

    @Test fun manualSelectionWinsOverPendingFixAndOnlyNewActionsMoveCamera() {
        val selected = MapPoint(28.0, 116.0)
        val viewport = BrowseViewport().requestFix().move(selected, 18f)
        val afterFix = viewport.receive(fix)
        assertEquals(selected, afterFix.camera?.target)
        assertSame(viewport.camera, afterFix.camera)
        val recentered = afterFix.requestFix().receive(fix)
        assertEquals(fix.point, recentered.camera?.target)
        assertNotEquals(viewport.camera?.id, recentered.camera?.id)
    }
}

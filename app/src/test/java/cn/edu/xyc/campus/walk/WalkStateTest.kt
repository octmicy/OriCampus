package cn.edu.xyc.campus.walk

import org.junit.Assert.*
import org.junit.Test

class WalkStateTest {
    private val a = WalkPlace("a", "教学楼", "南门", Kind.STUDY, "A305")
    private val b = WalkPlace("b", "图书馆", "正门", Kind.LIBRARY)
    private fun WalkUiState.go(event: WalkEvent) = reduce(this, event).state
    private val planning = WalkUiState().go(WalkEvent.Select(a))
    private val ready = WalkEvent.RouteReady(planning.requestId, 430, 360)
    private val preview = planning.go(ready)

    @Test fun previewNeverStartsByItself() {
        val result = reduce(planning, ready)
        assertEquals(Phase.PREVIEW, result.state.phase)
        assertEquals(430, result.state.route?.meters)
        assertEquals(6, result.state.route?.minutes)
        assertEquals("A305", result.state.destination?.room)
        assertTrue(result.commands.isEmpty())
        assertTrue(reduce(preview, ready).commands.isEmpty())
    }

    @Test fun onlyAnExplicitTapOnAReadyCurrentLocationRouteCanStart() {
        val first = reduce(preview, WalkEvent.StartTapped)
        assertEquals(listOf(WalkCommand.StartGps), first.commands)
        assertEquals(Phase.STARTING, first.state.phase)
        for (s in listOf(WalkUiState(), planning, first.state, preview.go(WalkEvent.Search()),
            planning.go(WalkEvent.RouteFailed(planning.requestId)))) {
            assertTrue(reduce(s, WalkEvent.StartTapped).commands.isEmpty())
        }
    }

    @Test fun changedTargetOrDismissalInvalidatesOldRouteAndLateCallbacks() {
        val changed = preview.go(WalkEvent.Select(b))
        assertNull(changed.route)
        assertEquals(Phase.PLANNING, changed.phase)
        assertEquals(changed, changed.go(ready))
        assertEquals(changed, changed.go(WalkEvent.RouteFailed(planning.requestId)))
        val again = planning.go(WalkEvent.Back).go(WalkEvent.Select(a))
        assertEquals(again, again.go(ready))
    }

    @Test fun deniedLocationAndManualOriginNeverEnableGuidance() {
        val denied = preview.go(WalkEvent.LocationUnavailable)
        assertEquals(Phase.NEED_ORIGIN, denied.phase)
        assertNull(denied.route)
        assertTrue(reduce(denied, WalkEvent.StartTapped).commands.isEmpty())
        val manual = denied.go(WalkEvent.Search(origin = true)).go(WalkEvent.Select(b))
        assertEquals(b, manual.origin)
        assertEquals(a, manual.destination)
        val viewed = manual.go(WalkEvent.RouteReady(manual.requestId, 120, 61))
        assertEquals(2, viewed.route?.minutes)
        assertEquals(Phase.PREVIEW, viewed.phase)
        assertTrue(reduce(viewed, WalkEvent.StartTapped).commands.isEmpty())
        val current = viewed.go(WalkEvent.UseLocation)
        assertNull(current.origin)
        assertNull(current.route)
        assertEquals(Phase.PLANNING, current.phase)
    }

    @Test fun changingDestinationCannotRestoreDeniedLocation() {
        val denied = preview.go(WalkEvent.LocationUnavailable)
        val other = denied.go(WalkEvent.Search()).go(WalkEvent.Select(b))
        assertEquals(Phase.NEED_ORIGIN, other.phase)
        assertEquals(b, other.destination)
        assertEquals(Phase.NEED_ORIGIN, other.go(WalkEvent.Back).go(WalkEvent.Select(a)).phase)
        assertEquals(Phase.PLANNING, other.go(WalkEvent.UseLocation).phase)
    }

    @Test fun retryIsANewRequestNotAResumedNavigation() {
        val failed = planning.go(WalkEvent.RouteFailed(planning.requestId))
        assertEquals(Phase.FAILED, failed.phase)
        val retried = failed.go(WalkEvent.Retry)
        assertEquals(a, retried.destination)
        assertEquals(Phase.PLANNING, retried.phase)
        assertEquals(retried, retried.go(ready))
        assertEquals(Phase.FAILED, retried.go(WalkEvent.RouteReady(retried.requestId, 0, 0)).phase)
    }

    @Test fun searchCancellationRestoresPreviewAndBackFromPreviewClearsTarget() {
        val search = preview.go(WalkEvent.Search())
        assertEquals(preview, search.go(WalkEvent.Back))
        val browse = preview.go(WalkEvent.Back)
        assertEquals(Phase.BROWSE, browse.phase)
        assertNull(browse.destination)
        assertEquals(listOf(WalkCommand.Close), reduce(browse, WalkEvent.Back).commands)
    }

    @Test fun guidanceRequiresConfirmationAndArrivalIsNotAnotherStart() {
        val nav = preview.go(WalkEvent.StartTapped).go(WalkEvent.Started)
        assertEquals(Phase.GUIDING, nav.phase)
        assertEquals(nav, nav.go(WalkEvent.Select(b)))
        val prompt = nav.go(WalkEvent.Back)
        assertTrue(prompt.confirmEnd)
        assertEquals(nav, prompt.go(WalkEvent.Back))
        val ended = prompt.go(WalkEvent.End)
        assertEquals(Phase.PREVIEW, ended.phase)
        assertFalse(ended.confirmEnd)
        val arrived = nav.go(WalkEvent.Arrived)
        assertEquals(Phase.ARRIVED, arrived.phase)
        assertEquals(a, arrived.destination)
        assertTrue(reduce(arrived, WalkEvent.StartTapped).commands.isEmpty())
        assertEquals(Phase.BROWSE, arrived.go(WalkEvent.Back).phase)
    }
}

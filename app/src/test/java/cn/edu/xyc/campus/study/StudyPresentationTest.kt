package cn.edu.xyc.campus.study

import cn.edu.xyc.campus.data.remote.CredentialLauncher
import cn.edu.xyc.campus.data.remote.CredentialTarget
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class StudyPresentationTest {
    @Test fun explicitWidgetRequestsAreDistinctButRecompositionKeepsOneIdentity() {
        fun tap() = CredentialTarget("图书馆电子证", "https://example.invalid/", CredentialLauncher.LIBRARY_ROUTE)
        val arrival = tap()
        assertNotEquals(arrival, tap())
        assertEquals(arrival.openingId, arrival.copy().openingId)
        assertNull(CredentialTarget("别的页面", "https://example.invalid/").openingId)
    }

    @Test fun lateWebRenderCanSucceedAfterFormerPollLimit() = runBlocking {
        var attempts = 0
        awaitStudyDisplay(pause = { yield() }) { ++attempts > 251 }
        assertEquals(252, attempts)
    }

    @Test fun leavingForegroundCancelsDetectionAndResumeChecksAgain() = runBlocking {
        var ready = false
        val first = launch { awaitStudyDisplay(pause = { yield() }) { ready }; fail("未见双码不可计入") }
        yield()
        first.cancelAndJoin()
        var checks = 0
        awaitStudyDisplay(pause = { ready = true }) { checks++; ready }
        assertEquals(2, checks)
    }
}

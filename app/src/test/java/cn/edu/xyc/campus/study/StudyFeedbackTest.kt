package cn.edu.xyc.campus.study

import org.junit.Assert.*
import org.junit.Test

class StudyFeedbackTest {
    private val am = 1_797_552_000_000L
    private val on = StudyState(enabled = true)

    @Test fun homeEntryIsOptInAndCanNeverBeShownForAnExpiredOrClosedVisit() {
        val arrival = on.present(am, "one").state
        assertNull(arrival.homeStart)
        val visible = arrival.copy(homeCard = true)
        assertEquals(am, visible.homeStart)
        assertNull(visible.present(am + 900_000, "two").state.homeStart)
        assertNull(visible.expire(am + 43_200_001).homeStart)
        assertNull(visible.withEnabled(false).homeStart)
    }

    @Test fun noProgressClaimOnDisabledFailedOrUnmatchedPresentations() {
        assertNull(StudyState().present(am, "one").feedback())
        assertTrue((null as StudyChange?).feedback()!!.contains("未记录"))
        val arrival = on.present(am, "one")
        assertTrue(arrival.feedback()!!.contains("08:00"))
        assertTrue(arrival.state.present(am + 119_999, "retry").feedback()!!.contains("合并"))
        assertTrue(arrival.state.present(am + 360_000, "short").feedback()!!.contains("未计入"))
        assertTrue(arrival.state.present(am + 43_200_001, "late").feedback()!!.contains("未计入"))
    }

    @Test fun exitShowsOnlyThisVisitRatherThanTheDailyTotal() {
        val morning = on.present(am,"a").state.present(am + 10_800_000, "b").state
        val entry = morning.present(am + 21_600_000, "c").state
        val exit = entry.present(am + 30_600_000, "d")
        assertTrue(exit.feedback()!!.contains("2 小时 30 分"))
        assertFalse(exit.feedback()!!.contains("5 小时"))
        assertNull(exit.state.present(am + 30_601_000, "e").state.pending)
    }
}

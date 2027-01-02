package cn.edu.xyc.campus.ui.screens

import cn.edu.xyc.campus.data.local.ScheduleCache
import cn.edu.xyc.campus.data.model.GradeItem
import cn.edu.xyc.campus.data.remote.JwxtResult
import cn.edu.xyc.campus.data.remote.TermUtils
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ShortcutGradeTest {
    private val term = TermUtils.of("2001", 1)
    private val key = ScheduleCache.gradeKey(term.xnm, term.xqm)

    @After fun resetTestTerm() {
        ScheduleCache.gradeData.remove(key)
        ScheduleCache.unmark(key)
    }

    @Test fun coldShortcutConsumesAnInFlightPrefetchEvenWhenTheTermIsEmpty() = runBlocking {
        assertTrue(ScheduleCache.tryMark(key)) // MainTabs 正在预取
        val load = async(start = CoroutineStart.UNDISPATCHED) {
            loadTermGrades(term) { error("must not request grades twice") }
        }
        assertFalse(load.isCompleted)
        ScheduleCache.gradeData[key] = emptyList()
        ScheduleCache.unmark(key)
        assertEquals(JwxtResult.Ok(emptyList<GradeItem>()), load.await())
    }

    @Test fun closingThePageWhileLoadingLeavesTheTermAvailableForTheNextOpen() = runBlocking {
        val load = async(start = CoroutineStart.UNDISPATCHED) {
            loadTermGrades(term) { awaitCancellation() }
        }
        assertFalse(ScheduleCache.tryMark(key))
        load.cancelAndJoin()
        assertTrue(ScheduleCache.tryMark(key))
    }

    @Test fun failedLoadCanBeRetriedAndAReopenUsesTheSuccessfulResult() = runBlocking {
        val unavailable = JwxtResult.Failed("暂不可用")
        assertEquals(unavailable, loadTermGrades(term) { unavailable })
        val ok = JwxtResult.Ok(emptyList<GradeItem>())
        assertEquals(ok, loadTermGrades(term) { ok })
        assertEquals(ok, loadTermGrades(term) { error("expected cached result") })
    }
}

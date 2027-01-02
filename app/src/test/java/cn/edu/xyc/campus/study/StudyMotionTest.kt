package cn.edu.xyc.campus.study

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class StudyMotionTest {
    @get:Rule val temp = TemporaryFolder()
    private val day = LocalDate.of(2026, 12, 18)
    private val morning = day.atTime(8, 0).atZone(studyZone).toInstant().toEpochMilli()
    private val hour = 3_600_000L
    private fun disk() = StudyStorage(temp.root, "demo")
    private suspend fun morningVisit(goal: Int = 240): StudyStore {
        val store = StudyStore(disk())
        store.update { it.copy(enabled = true, goalMinutes = goal) }.await()
        store.present(morning, "enter").await()
        store.present(morning + 3 * hour, "leave").await()
        return store
    }

    @Test fun crossingByAnActualPairGivesOneReceiptEvenAfterUndoAndRecrossing() = runBlocking {
        val store = morningVisit()
        assertFalse(store.takeGoalReached(day))
        store.present(morning + 6 * hour, "enter2").await()
        assertFalse(store.takeGoalReached(day))
        val exit = morning + 7 * hour
        val finished = store.present(exit, "leave2").await()!!.state
        assertTrue(store.takeGoalReached(day))
        assertFalse(store.takeGoalReached(day))
        store.update { it.undo(finished.entries.last(), exit)!! }.await()
        store.present(exit + 60_000L, "leave3").await()
        assertFalse(store.takeGoalReached(day))
        val tomorrow = morning + 24 * hour
        store.present(tomorrow, "tomorrow-enter").await()
        store.present(tomorrow + 4 * hour, "tomorrow-exit").await()
        assertTrue(store.takeGoalReached(day.plusDays(1)))
    }

    @Test fun disabledGoalLoweringTheGoalAndLoadingCompletedHistoryDoNotCelebrate() = runBlocking {
        val store = morningVisit(0)
        assertFalse(store.takeGoalReached(day))
        store.update { it.copy(goalMinutes = 120) }.await()
        assertFalse(store.takeGoalReached(day))
        store.present(morning + 6 * hour, "again").await()
        store.present(morning + 7 * hour, "out").await()
        assertFalse(store.takeGoalReached(day))
        val restored = StudyStore(disk())
        restored.refresh(morning + 7 * hour).await()
        assertFalse(restored.takeGoalReached(day))
    }

    @Test fun oldOrInvalidatedMilestonesNeverPlayWhenUserOpensThePageLater() = runBlocking {
        val store = morningVisit(180)
        store.update { it.clearHistory() }.await()
        assertFalse(store.takeGoalReached(day))
        val next = morningVisit(180)
        assertFalse(next.takeGoalReached(day.plusDays(1)))
    }

    @Test fun undoAfterColdStartDoesNotCelebrateTodaysGoalAgain() = runBlocking {
        val reached = morningVisit(180)
        assertTrue(reached.takeGoalReached(day))
        val restored = StudyStore(disk())
        val exit = morning + 3 * hour
        val history = restored.refresh(exit).await()!!.state
        assertFalse(restored.takeGoalReached(day))
        restored.edit(history, exit) { it.undo(history.entries.single(), exit) }.await()
        assertEquals(StudyNotice.FINISH, restored.present(exit + 60_000L, "second-exit").await()!!.notice)
        assertFalse(restored.takeGoalReached(day))
    }

    @Test fun failureToPersistAMilestoneDoesNotAnimate() = runBlocking {
        val store = morningVisit()
        store.present(morning + 6 * hour, "enter2").await()
        val file = temp.root.listFiles()!!.single()
        val tmp = java.io.File(file.parentFile, file.name + ".tmp")
        assertTrue(tmp.mkdir())
        assertNull(store.present(morning + 7 * hour, "leave2").await())
        assertFalse(store.takeGoalReached(day))
    }
}

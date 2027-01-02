package cn.edu.xyc.campus.study

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class StudyLedgerTest {
    private fun at(hour: Int, min: Int = 0) = Instant.parse("2026-12-17T16:00:00Z").toEpochMilli() + (hour * 60 + min) * 60_000L
    private val active = StudyState(enabled = true)
    private fun StudyState.show(t: Long) = present(t, "open:$t").state
    private fun StudyState.total() = entries.sumOf { it.countedMs }

    @Test fun optInIsRequiredAndDisablingOnlyCancelsTheOpenSegment() {
        assertEquals(StudyState(), StudyState().show(at(8)))
        val s = active.show(at(8)).show(at(11)).show(at(14)).withEnabled(false)
        assertNull(s.pending)
        assertEquals(1, s.entries.size)
        assertEquals(10_800_000L, s.show(at(16)).total())
        assertEquals(at(14, 1), s.withEnabled(true).show(at(14, 1)).pending?.startMs)
        assertEquals(s.copy(goalMinutes = 0, entries = emptyList()), s.copy(goalMinutes = 0).clearHistory())
    }

    @Test fun orphanNeverContributesAndDoesNotInvalidateCompletedPairs() {
        val one = active.show(at(8))
        assertEquals(0L, one.expire(at(10)).total())
        val three = one.show(at(11)).show(at(14))
        assertEquals(10_800_000L, three.total())
        assertEquals(at(14), three.pending?.startMs)
        val five = three.show(at(16, 30)).show(at(17))
        assertEquals(19_800_000L, five.total())
        assertEquals(StudyKind.UNPAIRED, five.expire(at(24)).entries.last().kind)
        assertEquals(19_800_000L, five.expire(at(24)).total())
    }

    @Test fun consumeShortPairBeforeNextStartAndPreserveExactThresholds() {
        val expected = mapOf(119_999L to StudyKind.ACTIVE, 120_000L to StudyKind.SHORT,
            899_999L to StudyKind.SHORT, 900_000L to StudyKind.COUNTED,
            43_200_000L to StudyKind.COUNTED, 43_200_001L to StudyKind.EXPIRED)
        for ((gap, kind) in expected) {
            val s = active.show(at(6)).show(at(6) + gap)
            assertEquals("gap=$gap", kind, s.entries.single().kind)
            assertEquals(if (kind == StudyKind.COUNTED) gap else 0L, s.total())
        }
        val s = active.show(at(12)).show(at(12, 6)).show(at(14))
        assertEquals(at(14), s.pending?.startMs)
        assertEquals(0L, s.total())
    }

    @Test fun samePresentationAndRapidRetriesCannotBecomeNewEvents() {
        val one = active.present(at(8), "same").state
        assertEquals(one, one.present(at(11), "same").state)
        val repeat = one.show(at(8, 1))
        assertTrue(repeat.pending!!.quickReopen)
        assertEquals(at(8), repeat.pending!!.startMs)
        val close = repeat.show(at(8, 2))
        assertEquals(StudyKind.SHORT, close.entries.single().kind)
        assertNull(close.show(at(8, 3)).pending)
        assertEquals(at(8, 4), close.show(at(8, 3)).show(at(8, 4)).pending?.startMs)
    }

    @Test fun beijingMidnightDoesNotConsumeTheNextVisitEvenWithinTwoMinutes() {
        val s = active.show(at(23, 59)).show(at(24))
        assertEquals(StudyKind.UNPAIRED, s.entries.first().kind)
        assertNull(s.entries.first().endMs)
        assertEquals(at(24), s.pending?.startMs)
        assertEquals("2026-12-19", s.pending?.date.toString())
    }

    @Test fun overflowOnReadAndThenExitDoesNotReopenTimer() {
        val stale = active.show(at(6)).expire(at(19))
        assertNull(stale.pending)
        val end = stale.show(at(20))
        assertEquals(StudyKind.EXPIRED, end.entries.single().kind)
        assertEquals(at(20), end.entries.single().endMs)
        assertEquals(at(21), end.show(at(21)).pending?.startMs)
    }

    @Test fun turningRecordingOffDiscardsAnUnconsumedTimeoutButKeepsItsHistory() {
        val stale = active.show(at(6)).expire(at(19))
        val resumed = stale.withEnabled(false).withEnabled(true).show(at(20))
        assertEquals(at(20), resumed.pending?.startMs)
        assertEquals(StudyKind.EXPIRED, resumed.entries.first().kind)
        assertNull(resumed.entries.first().endMs)
    }

    @Test fun undoShortStopRestoresOriginalArrivalUntilItsTimeLimit() {
        val short = active.show(at(8)).show(at(8, 6))
        val item = short.entries.single()
        val resumed = short.undo(item, at(8, 6))!!
        assertEquals(at(8), resumed.pending?.startMs)
        assertEquals(900_000L, resumed.show(at(8, 15)).total())
        assertNull(short.undo(item, at(20) + 1L))
        assertNull(short.withEnabled(false).undo(item, at(9)))
    }

    @Test fun clockRollbackDoesNotMakeNegativeDuration() {
        val s = active.show(at(8)).show(at(7))
        assertEquals(StudyKind.CLOCK_ERROR, s.entries.single().kind)
        assertNull(s.pending)
        assertEquals(0L, s.total())
    }

    @Test fun undoResetsDedupAndDoesNotTouchEarlierStudy() {
        val s = active.show(at(8)).show(at(11)).show(at(14)).show(at(16, 30))
        val item = s.entries.last()
        assertNull(s.undo(s.entries.first(), at(16, 30)))
        assertNull(s.show(at(17)).undo(item, at(17)))
        assertNull(s.undo(item, at(24)))
        val resumed = s.undo(item, at(16, 30))!!
        assertEquals(10_800_000L, resumed.total())
        assertEquals(at(14), resumed.pending?.startMs)
        assertEquals(19_860_000L, resumed.show(at(16, 31)).total())
        assertEquals(21_600_000L, resumed.show(at(17)).total())
    }

    @Test fun deleteAndCancelNeverPairSurroundingEntries() {
        val s = active.show(at(8)).show(at(11)).show(at(14))
        val deleted = s.remove(s.entries.first())
        assertEquals(0L, deleted.total())
        assertEquals(at(14), deleted.pending?.startMs)
        val cancelled = s.remove(s.pending!!)
        assertEquals(at(14, 1), cancelled.show(at(14, 1)).pending?.startMs)
        assertNull(cancelled.undo(cancelled.entries.first(), at(14, 2)))
        assertEquals(10_800_000L, cancelled.total())
    }

    @Test fun correctFalseMergeWithOrWithoutLaterOrphan() {
        val wrong = active.show(at(8)).show(at(8, 1)).show(at(14))
        val item = wrong.entries.single()
        val corrected = wrong.restart(item, at(14, 1))!!
        assertEquals(at(14), corrected.pending?.startMs)
        assertEquals(0L, corrected.total())
        val orphan = wrong.show(at(16, 30))
        assertNull(orphan.undo(item, at(16, 31)))
        assertEquals(9_000_000L, orphan.restart(item, at(16, 31))!!.entries.single().countedMs)
        assertNull(orphan.show(at(17)).restart(item, at(17)))
        assertNull(wrong.restart(item, at(26)))
        val normal = active.show(at(8)).show(at(11))
        assertNull(normal.restart(normal.entries.single(), at(12)))
    }
}

package cn.edu.xyc.campus.study

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StudyStorageTest {
    @get:Rule val temp = TemporaryFolder()
    private val start = 1_797_552_000_000L // 2026-12-18 08:00 北京时间
    private fun disk(name: String = "sample-account") = StudyStorage(temp.root, name)

    @Test fun disabledByDefaultDoesNotCreateARecordFile() = runBlocking {
        val store = StudyStore(disk())
        assertNull(store.present(start, "first").await()!!.notice)
        assertTrue(temp.root.listFiles()!!.isEmpty())
    }

    @Test fun coldStartAndImmediateClosePersistOnlyPerAccountTimes() = runBlocking {
        val a = StudyStore(disk())
        a.update { it.copy(enabled = true, homeCard = true, goalMinutes = 0) }.await()
        a.present(start, "first").await()
        val fromDisk = disk().read()
        assertEquals(start, fromDisk.pending?.startMs)
        assertEquals(StudyState(), disk("a/different-account").read())
        assertFalse(temp.root.listFiles()!!.single().readText().contains("sample-account"))
        assertFalse(temp.root.listFiles()!!.single().name.contains("sample-account"))
        val b = StudyStore(disk())
        b.present(start + 60_000L, "reopened").await()
        b.present(start + 10_800_000L, "exit").await()
        val c = disk().read()
        assertTrue(c.homeCard)
        assertEquals(0, c.goalMinutes)
        assertTrue(c.entries.single().quickReopen)
        assertEquals(10_800_000L, c.entries.single().countedMs)
        assertEquals(start, c.undo(c.entries.single(), start + 10_801_000L)?.pending?.startMs)
        assertEquals(StudyState(), disk("a/different-account").read())
        b.update { it.clearHistory() }.await()
        assertTrue(disk().read().entries.isEmpty())
    }

    @Test fun serializedOpeningsNeverCreateTwoVisitsAndDuplicateCallbackIsIgnored() = runBlocking {
        val store = StudyStore(disk())
        store.update { it.withEnabled(true) }.await()
        val open = StudyOpening(store)
        val receipt = open.shown(start)!!
        assertNull(open.shown(start + 900_000L))
        val end = StudyOpening(store).shown(start + 900_000L)!!
        assertEquals(StudyNotice.START, receipt.await()!!.notice)
        assertEquals(StudyNotice.FINISH, end.await()!!.notice)
        assertEquals(900_000L, disk().read().entries.single().countedMs)
    }

    @Test fun corruptHistoryCannotBeReplacedByAnEmptyLedger() = runBlocking {
        disk().write(StudyState(enabled = true))
        val file = temp.root.listFiles()!!.single()
        file.writeText("{broken")
        val store = StudyStore(disk())
        assertNull(store.present(start, "first").await())
        assertNull(store.snapshot.value.state)
        assertTrue(store.snapshot.value.readFailed)
        assertEquals("{broken", file.readText())
        file.delete()
        assertEquals(StudyState(), store.refresh(start).await()!!.state)
    }

    @Test fun webFailureRemainsVisibleWhenProgressIsOpenedLater() = runBlocking {
        val dir = temp.newFolder()
        val store = StudyStore(StudyStorage(dir, "test2"))
        store.update { it.withEnabled(true) }.await()
        val saved = File(temp.root, "original")
        assertTrue(dir.renameTo(saved))
        dir.writeText("unavailable")
        assertNull(store.present(start, "missed").await())
        assertTrue(dir.delete())
        assertTrue(saved.renameTo(dir))
        store.refresh(start).await()
        assertTrue(store.snapshot.value.missedPresentation)
        store.acknowledgeMissed()
        assertFalse(store.snapshot.value.missedPresentation)
    }

    @Test fun asynchronousCloseAndRecreationWithSameOpeningIdCannotFinishTwice() = runBlocking {
        val store = StudyStore(disk())
        store.update { it.withEnabled(true) }.await()
        StudyOpening(store, "widget-1").shown(start)!!.await()
        val restored = StudyStore(disk())
        assertNull(StudyOpening(restored, "widget-1").shown(start + 900_000)!!.await()!!.notice)
        assertEquals(StudyNotice.FINISH, StudyOpening(restored, "widget-2").shown(start + 900_000)!!.await()!!.notice)
    }

    @Test fun staleConfirmationCannotDeleteNewArrivalsOrApplyOutdatedCorrections() = runBlocking {
        val store = StudyStore(disk())
        val before = store.update { it.withEnabled(true) }.await()!!.state
        val arrival = store.present(start, "one").await()!!.state
        val stale = store.edit(before, start) { it.clearHistory() }.await()!!
        assertTrue(stale.conflict)
        assertEquals(arrival, disk().read())
        val invalid = store.edit(arrival, start) { it.undo(arrival.pending!!, start) }.await()!!
        assertTrue(invalid.conflict)
        val cancelled = store.edit(arrival, start) { it.remove(arrival.pending!!) }.await()!!
        assertFalse(cancelled.conflict)
        assertNull(disk().read().pending)
    }

    @Test fun failedWriteDoesNotPublishAnUncommittedStart() = runBlocking {
        val dir = temp.newFolder()
        val store = StudyStore(StudyStorage(dir, "fixture"))
        store.update { it.withEnabled(true) }.await()
        val original = store.snapshot.value.state!!
        val saved = File(temp.root, "old")
        assertTrue(dir.renameTo(saved))
        dir.writeText("not a directory")
        assertNull(store.present(start, "one").await())
        assertEquals(original, store.snapshot.value.state)
        assertEquals(original, StudyStorage(saved, "fixture").read())
    }
}

package cn.edu.xyc.campus.walk.survey

import cn.edu.xyc.campus.walk.amap.MapPoint
import org.junit.Assert.*
import org.junit.Test

class SurveySelectionTest {
    // Synthetic fixtures, not surveyed locations.
    private val a = MapPoint(27.86, 115.0)
    private val b = MapPoint(27.86, 114.99)

    @Test fun neverSavesCameraCenterOrLeavesPreviousPointArmedAfterAnInvalidTap() {
        val empty = SurveySelection(null)
        assertNull(empty.savable)
        val picked = empty.pick(a)
        assertEquals(a, picked.savable)
        assertTrue(picked.changed)
        val invalid = picked.pick(MapPoint(27.0, 114.9))
        assertNull(invalid.savable)
        assertTrue(invalid.outside)
        assertEquals(a, invalid.undo().savable)
    }

    @Test fun untouchedSeedCanBeConfirmedAndAnEditCanBeUndone() {
        val pending = SurveySelection(a)
        assertEquals(a, pending.savable)
        assertFalse(pending.changed)
        val edited = pending.pick(b)
        assertTrue(edited.changed)
        assertEquals(b, edited.savable)
        assertEquals(pending, edited.undo())
        assertFalse(edited.pick(a).changed)
    }

    @Test fun statusFiltersPartitionSeedsAndUntouchedAndSaved() {
        val book = SurveyBook.fromAsset("""[{"id":"a","name":"测试楼甲","group":"示例","lat":27.86,"lng":115.0},
            {"id":"b","name":"测试楼乙","group":"示例"}]""")
        val saved = book.save("a", b)
        fun statuses(source: SurveyBook) = source.places.map { p ->
            SurveyFilter.entries.filter { it != SurveyFilter.ALL }.single { it.accepts(source, p) }
        }
        assertEquals(listOf(SurveyFilter.SEED, SurveyFilter.TODO), statuses(book))
        assertEquals(listOf(SurveyFilter.DONE, SurveyFilter.TODO), statuses(saved))
    }
}

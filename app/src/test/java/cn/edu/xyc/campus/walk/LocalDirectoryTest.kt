package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.amap.MapPin
import cn.edu.xyc.campus.walk.amap.MapPoint
import cn.edu.xyc.campus.walk.amap.markEntrance
import cn.edu.xyc.campus.walk.places.*
import org.junit.Assert.*
import org.junit.Test

class LocalDirectoryTest {
    private val east = Entrance("east", "科学楼", listOf("理科楼", "主楼A"), "科学楼", "东门",
        114.995, 27.858, "GCJ-02", "2026-01-01", false)
    private val west = east.copy(id = "west", gate = "西门", lng = 114.992)

    @Test fun exactRoomAndAliasKeepBothGatesAndRankAheadOfSimilarNames() {
        val other = east.copy(id = "other", building = "新科学楼", name = "新科学楼", aliases = listOf("理科楼北侧"))
        val entries = listOf(other, east, west)
        assertEquals(listOf(east, west), searchLocal("主楼Ａ３０５", entries))
        assertEquals(listOf(east, west, other), searchLocal("理 科楼", entries))
        assertEquals(listOf(east, west, other), searchLocal("科学楼", entries))
        assertEquals(listOf(west), searchLocal("科学楼西门", entries))
        assertTrue(searchLocal("　 ", entries).isEmpty())
        assertTrue(searchLocal("305", entries).isEmpty())
    }

    @Test fun chosenSearchResultHasTheRightGateAndNeverUpgradesDraftOrMarkerOnly() {
        val draft = MapPin(MapPoint(27.858, 114.991), "选点").markEntrance("科学楼", "南门")!!
        val directory = LocalDirectory(listOf(east, west), listOf(draft))
        val rows = directory.results("科学楼")
        assertEquals(3, rows.size)
        val pins = rows.map { directory.pin(it.id)!! }
        assertEquals(listOf("东门", "西门", null), pins.map { it.verified?.gate })
        assertEquals(west.lng, pins[1].point.lng, 0.0)
        assertEquals("南门", pins.last().draftGate)
        assertFalse(pins.any { it.verified?.routingEnabled == true })
        assertNull(directory.pin("unknown"))
    }

    @Test fun sameNamedEntrancesWithSameGateShowTheWingInRowsAndSelectedPins() {
        val a = east.copy(name = "主楼", building = "主楼A座")
        val b = west.copy(name = "主楼", building = "主楼B座", gate = "东门", aliases = emptyList())
        val directory = LocalDirectory(listOf(a, b), emptyList())
        val rows = directory.results("主楼")
        assertEquals(listOf("主楼A座", "主楼B座"), rows.map { it.name })
        assertEquals(listOf("主楼A座 · 东门", "主楼B座 · 东门"), rows.map { directory.pin(it.id)?.title })
    }

    @Test fun campusOverviewDoesNotPinTheSchoolCenterAsAnEntrance() {
        val directory = LocalDirectory(emptyList(), emptyList())
        val row = directory.results("新余学院").single()
        assertEquals(CAMPUS_OVERVIEW, row.id)
        assertNull(directory.pin(row.id))
        assertTrue(directory.results("不存在").isEmpty())
    }
}

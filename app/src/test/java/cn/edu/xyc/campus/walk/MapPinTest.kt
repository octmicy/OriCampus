package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.amap.MapPin
import cn.edu.xyc.campus.walk.amap.MapPoint
import cn.edu.xyc.campus.walk.amap.matchPins
import cn.edu.xyc.campus.walk.amap.rememberPin
import org.junit.Assert.*
import org.junit.Test

class MapPinTest {
    private val east = MapPin(MapPoint(28.01, 114.02), "教学楼 A 座")
    private val west = MapPin(MapPoint(28.01, 114.01), "教学楼 A 座")

    @Test fun selectingTheSamePointAgainMovesItToTheFrontWithoutMergingDifferentEntrances() {
        val pins = rememberPin(listOf(west, east), east.copy(name = "东入口"))
        assertEquals(listOf("东入口", "教学楼 A 座"), pins.map { it.name })
        assertEquals(listOf(east.point, west.point), pins.map { it.point })
    }

    @Test fun selectingTheSamePoiAfterZoomKeepsOnlyTheLatestDisplayedPoint() {
        val first = east.copy(poiId = "school")
        val zoomed = first.copy(point = MapPoint(28.01001, 114.02001))
        val pins = rememberPin(listOf(first, west.copy(poiId = "other")), zoomed)
        assertEquals(2, pins.size)
        assertEquals(zoomed, pins.first())
        assertEquals("114.020010, 28.010010", matchPins(pins, "").first().entrance)
    }

    @Test fun searchesOnlySessionPinsAndKeepsLikeNamedPlacesDistinct() {
        val pins = listOf(east, west)
        val result = matchPins(pins, "  教学楼ａ  ")
        assertEquals(2, result.size)
        assertNotEquals(result[0].id, result[1].id)
        assertTrue(matchPins(pins, "图书馆").isEmpty())
        assertEquals(result, matchPins(pins, ""))
        assertEquals(listOf(result[0]), matchPins(pins, "114.02"))
    }
}

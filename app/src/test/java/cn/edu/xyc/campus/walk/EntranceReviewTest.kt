package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.amap.MapPin
import cn.edu.xyc.campus.walk.amap.MapPoint
import cn.edu.xyc.campus.walk.amap.markEntrance
import cn.edu.xyc.campus.walk.amap.matchPins
import cn.edu.xyc.campus.walk.amap.rememberPin
import cn.edu.xyc.campus.walk.amap.reviewText
import org.junit.Assert.*
import org.junit.Test

class EntranceReviewTest {
    private val pin = MapPin(MapPoint(27.858, 114.995), "地图选点")

    @Test fun onlyManuallyDroppedCampusPinsCanBeMarked() {
        assertNull(pin.copy(poiId = "campus").markEntrance("教学楼", "东门"))
        assertNull(pin.copy(point = MapPoint(28.9, 115.0)).markEntrance("教学楼", "东门"))
        assertNull(pin.markEntrance(" ", "东门"))
        assertNull(pin.markEntrance("教学楼", ""))
        assertNull(pin.markEntrance("教学楼\n其他地点", "东门"))
        assertNull(pin.markEntrance("教学楼", "东门｜南门"))
    }

    @Test fun draftIsSearchableButExportNeverPromotesItToVerifiedOrIncludesOtherPins() {
        val draft = pin.markEntrance(" 教学楼A座 ", " 东门 ")!!
        val pins = listOf(pin.copy(point = MapPoint(27.857, 114.996)), draft)
        assertEquals("教学楼A座 · 东门", matchPins(pins, "Ａ座").single().name)
        assertEquals(draft.id, matchPins(pins, "东门").single().id)
        assertEquals("教学楼A座｜东门｜114.995000, 27.858000｜GCJ-02｜待核对", reviewText(pins))
        assertEquals("", reviewText(listOf(pin)))
    }

    @Test fun originalPinIsReplacedAndDraftSurvivesRecentPointEviction() {
        val draft = pin.markEntrance("测试楼", "南门")!!
        var pins = rememberPin(listOf(pin), draft)
        repeat(25) { pins = rememberPin(pins, MapPin(MapPoint(27.856 + it * .00001, 114.998), "地图选点")) }
        assertEquals(1, pins.count { it.id == pin.id })
        assertTrue(reviewText(pins).startsWith("测试楼｜南门"))
        assertEquals(1, reviewText(rememberPin(pins, draft.markEntrance("测试楼", "北门")!!)).lines().size)
    }
}

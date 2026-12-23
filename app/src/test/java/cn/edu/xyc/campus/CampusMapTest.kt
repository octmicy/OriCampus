package cn.edu.xyc.campus

import cn.edu.xyc.campus.data.map.CampusPlaces
import org.junit.Assert.*
import org.junit.Test

class CampusMapTest {
    @Test fun searchScopesTermsToCampusOnce() {
        assertEquals("新余学院", CampusPlaces.query(""))
        assertEquals("新余学院 食堂", CampusPlaces.query(" 食堂 "))
        assertEquals("新余学院 图书馆", CampusPlaces.query("新余学院 图书馆"))
        assertEquals("新余学院 主教学楼", CampusPlaces.query("主楼"))
    }

    @Test fun courseUsesBuildingAndDropsRoomNumbers() {
        assertEquals("实验楼", CampusPlaces.building("实验楼", "东区 101"))
        assertEquals("理工楼", CampusPlaces.building("理工楼", "理工楼B203"))
        assertEquals("主教学楼A座", CampusPlaces.building("", "主教学楼Ａ座－３０１"))
        assertEquals("主教学楼", CampusPlaces.building("", "主楼B203"))
        assertEquals("附西", CampusPlaces.building("", "附西301"))
        assertNull(CampusPlaces.building("", "301"))
        assertNull(CampusPlaces.building("", "线上教学"))
        assertNull(CampusPlaces.building("待定", ""))
        assertNull(CampusPlaces.building("", "任意私人备注"))
    }

    @Test fun missingKeyOrConsentNeverStartsSdk() {
        assertFalse(CampusPlaces.canEmbed(configured = false, consent = true))
        assertFalse(CampusPlaces.canEmbed(configured = true, consent = false))
        assertTrue(CampusPlaces.canEmbed(configured = true, consent = true))
    }

    @Test fun campusResultsRejectOtherSchoolsAndIrrelevantHits() {
        assertFalse(CampusPlaces.matches("教学楼", "新余职业技术学院"))
        assertFalse(CampusPlaces.matches("教学楼", "新余四中-第1教学楼"))
        assertTrue(CampusPlaces.matches("教学楼", "新余学院-第一教学楼"))
        assertFalse(CampusPlaces.matches("教学楼", "新余学院-第二实验楼地上停车场"))
        assertTrue(CampusPlaces.matches("教学楼", "第二实验楼"))
        assertTrue(CampusPlaces.matches("图书馆", "新余学院图书馆"))
        assertFalse(CampusPlaces.matches("图书馆", "新余学院图书馆公交站"))
        assertTrue(CampusPlaces.matches("食堂", "新余学院二食堂"))
        assertFalse(CampusPlaces.matches("主教学楼A座", "第二教学楼"))
        assertTrue(CampusPlaces.matches("主教学楼A座", "新余学院-主教学楼-A座"))
    }

    @Test fun campusLandmarksCanBeFoundWithoutOnlinePoiResults() {
        assertEquals("图书馆", CampusPlaces.landmarks("图书馆").single().name)
        assertEquals("第一食堂", CampusPlaces.landmarks("一食堂").single().name)
        assertEquals("南门", CampusPlaces.landmarks("校门").single().name)
        assertEquals(2, CampusPlaces.landmarks("教学楼").size)
        assertTrue(CampusPlaces.landmarks("主教学楼").isEmpty())
    }

    @Test fun overviewIncludesInnovationCenterWithoutAdmittingOtherSchools() {
        val place = CampusPlaces.landmarks("创新实践").single()
        assertEquals("大学生创新实践中心", place.name)
        assertTrue(place in CampusPlaces.landmarks(""))
        assertEquals(CampusPlaces.points, CampusPlaces.landmarks(" 新余学院 "))
        assertFalse(CampusPlaces.matches("创新实践", "其他大学创新实践中心"))
    }
}

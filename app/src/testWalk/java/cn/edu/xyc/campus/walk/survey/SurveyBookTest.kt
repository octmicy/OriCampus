package cn.edu.xyc.campus.walk.survey

import cn.edu.xyc.campus.walk.amap.MapPoint
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SurveyBookTest {
    private fun initial() = SurveyBook.fromAsset(File("src/walk/assets/walk/survey.json").readText(),
        File("src/walk/assets/walk/rooms.tsv").readText())
    private val newPoint = MapPoint(27.8587, 114.995)

    @Test fun publicCatalogContainsNamesButNoPrefilledOrConfirmedCoordinates() {
        val book = initial()
        val names = book.places.map { it.name }
        assertEquals(names.size, names.distinct().size)
        assertTrue(names.containsAll((1..14).map { "${it}栋" }))
        assertTrue(names.containsAll(listOf("主A", "主B", "主C", "主D", "主附东", "主附西", "理E机电", "理D建工",
            "理C新能源", "文E文传", "理B数计", "第一实验室", "第二实验楼", "工程实训中心", "图书馆", "后山", "天鹅湖",
            "北操场", "南操场", "体育馆", "东门", "南门", "一食堂", "二食堂", "灯光篮球场", "公交车站")))
        assertFalse(names.contains("产教"))
        assertEquals("第一实验室", book.find("产教").single().name)
        assertEquals("主A", book.find("主Ａ３０５").single().name)
        assertEquals("理C新能源", book.find("新能源").single().name)
        assertTrue(book.places.all { it.seed == null })
        assertEquals(0, book.confirmed.size)
        assertEquals(0, JSONObject(book.export()).getJSONArray("places").length())
    }

    @Test fun savesByIdentityAndRestoresWithoutPromotingOtherSeeds() {
        val book = SurveyBook.fromAsset("""[
            {"id":"a","name":"测试楼甲","group":"示例","lat":27.86,"lng":115.0},
            {"id":"b","name":"测试楼乙","group":"示例","lat":27.86,"lng":114.99}
        ]""")
        val main = book.places.first()
        val saved = book.save(main.id, main.seed!!).save(main.id, newPoint)
        val reload = book.restore(saved.snapshot())
        assertEquals(mapOf(main.id to newPoint), reload.confirmed)
        val doc = JSONObject(reload.export())
        assertEquals("GCJ-02", doc.getString("crs"))
        val rows = doc.getJSONArray("places")
        assertEquals(1, rows.length())
        assertEquals("测试楼甲", rows.getJSONObject(0).getString("name"))
        assertEquals(114.995, rows.getJSONObject(0).getDouble("lng"), 0.0)
        assertEquals(27.8587, rows.getJSONObject(0).getDouble("lat"), 0.0)
        assertTrue(reload.clear(main.id).confirmed.isEmpty())
        assertEquals(main.seed, reload.clear(main.id).position(main))
    }

    @Test fun invalidIdsOutOfCampusPointsAndCorruptProgressFailClosed() {
        val book = initial()
        assertThrows(IllegalArgumentException::class.java) { book.save("not-found", newPoint) }
        assertThrows(IllegalArgumentException::class.java) { book.save(book.places.first().id, MapPoint(27.0, 114.995)) }
        assertTrue(runCatching { book.restore("{}") }.isFailure)
        assertTrue(runCatching { SurveyBook.fromAsset("""[{"id":"a","name":"A","group":"校区","lng":114.99}]""") }.isFailure)
    }

    @Test fun explicitImportsAttachUniqueRoomsAndRetainUnrecognizedNamesAsSeparateTasks() {
        val book = initial()
        val main = book.places.single { it.name == "主A" }
        val known = book.save(main.id, newPoint)
        val added = known.addNames(listOf("主Ａ９８７", "主A987", "主A", "产教", "新地点XYZ", "新地点XYZ"))
        assertEquals(book.places.size + 1, added.places.size)
        val restored = book.restore(added.snapshot())
        assertEquals(newPoint, restored.confirmed[main.id])
        assertEquals(1, restored.find("主A987").single().rooms.count { it.contains("987") || it.contains("９８７") })
        val custom = restored.find("新地点XYZ").single()
        val done = restored.save(custom.id, newPoint)
        val after = done.removeCustom(custom.id)
        assertFalse(custom.id in after.confirmed)
        assertTrue(after.find("新地点XYZ").isEmpty())
        assertThrows(IllegalArgumentException::class.java) { done.removeCustom(main.id) }
    }

    @Test fun officialRoomNamesLeadToOneTaskAndUnspecifiedWingsStaySeparate() {
        val book = initial()
        for ((text, target) in listOf("理B101" to "理B数计", "理E310" to "理E机电", "主教学楼D座六楼机房10" to "主D",
            "理C附东多2" to "理C附东", "文E演播厅" to "文E文传", "主教学楼103教室" to "主教学楼103",
            "医学楼B座301教室" to "医学楼B座", "艺B107演播厅" to "艺B", "网络实验室" to "理B数计")) {
            assertEquals(text, target, book.find(text).single().name)
        }
        assertTrue(book.find("第一实验楼").isEmpty())
        assertTrue(book.places.flatMap { it.rooms }.size >= 50)
        assertTrue(book.find("理E新能源").isEmpty())
    }

    @Test fun addedRoomsSurviveUpdatedAssetsAndAreRemovableWithoutLosingBaseData() {
        val first = """[{"id":"a","name":"主A","group":"教学"}]"""
        val update = """[{"id":"a","name":"主楼A","group":"教学","aliases":["主A"]},{"id":"b","name":"主B","group":"教学"}]"""
        val progress = SurveyBook.fromAsset(first).addNames(listOf("主A987")).save("a", newPoint)
        val book = SurveyBook.fromAsset(update).restore(progress.snapshot())
        assertEquals(2, book.places.size)
        assertEquals(listOf("主A987"), book.places.first().rooms)
        assertEquals("主楼A", book.find("主A987").single().name)
        assertEquals(newPoint, book.confirmed["a"])
        assertTrue(book.removeRoom("a", "主A987").places.first().rooms.isEmpty())
    }

    @Test fun importedBuildingAndItsRoomsCreateOneTaskInAnyOrder() {
        for (names in listOf(listOf("新实验楼301", "新实验楼", "新实验楼302"), listOf("新实验楼", "新实验楼302", "新实验楼301"))) {
            val initial = initial()
            val updated = initial.addNames(names)
            val restored = initial.restore(updated.snapshot())
            assertEquals(1, restored.places.size - initial.places.size)
            val building = restored.find("新实验楼302").single()
            assertEquals("新实验楼", building.name)
            assertEquals(setOf("新实验楼301", "新实验楼302"), building.rooms.toSet())
            assertEquals(building, restored.byId.getValue(building.id))
        }
    }

    @Test fun cachedBuildingsScopeGenericRoomNamesAndConflictingWingsStayUnassigned() {
        val names = cachedRoomNames("""{"days":[{"courses":[{"b":"理C","r":"网络实验室"},{"b":"理B","r":"网络实验室"},
            {"b":"理C","r":"理B101"}]}]}""")
        assertEquals(3, names.size)
        val initial = initial()
        val batch = initial.addNames(names)
        assertEquals("理C新能源", batch.find("理C · 网络实验室").single().name)
        assertEquals("理B数计", batch.find("网络实验室").single().name)
        assertTrue(batch.find("理C · 理B101").single().custom)
    }

    @Test fun scopedSearchDoesNotHideAnnexWhenMainWingIsOutsideFilter() {
        val book = initial()
        assertEquals("理B附东", book.find("理B") { it.group == "官网待辨认" }.single().name)
        assertEquals("理B数计", book.find("理B").single().name)
        assertTrue(book.find("理B") { false }.isEmpty())
    }

    @Test fun keepsDistinctNumberedBuildingsAndRecognizesQualifiedMediaRooms() {
        val original = initial()
        val imported = original.addNames(listOf("教研楼", "教研楼1", "教研楼10", "主D5多媒体20", "理A附东多媒体3教室", "主B机房6"))
        assertEquals(3, imported.places.size - original.places.size)
        assertEquals("主D", imported.find("主D5多媒体20").single().name)
        assertEquals("理A附东", imported.find("理A附东多媒体3教室").single().name)
        assertEquals("主B", imported.find("主B机房6").single().name)
        assertTrue(imported.find("理B附西多媒体1").isEmpty())
    }

    @Test fun labNamesRemainIntactAndLocalDescriptionsRespectTheirExplicitBuilding() {
        val book = initial()
        val cached = cachedRoomNames("""{"term":[{"courses":[{"b":"理C","r":"会议室"},{"b":"理C","r":"AI实验室"}]}]}""")
        val updated = book.addNames(cached + listOf("第一实验室301", "产教302"))
        assertEquals("第一实验室", updated.find("第一实验室301").single().name)
        assertEquals("第一实验室", updated.find("产教302").single().name)
        cached.forEach { assertEquals(it, "理C新能源", updated.find(it).single().name) }
        assertEquals(book.places.size, updated.places.size)
    }

    @Test fun nextWalksFilteredOrderOnceAndNeverReusesTheLastCoordinate() {
        val book = initial()
        val items = book.places.take(3)
        val queue = items.map { it.id }
        val saved = book.save(queue[0], newPoint).save(queue[1], newPoint)
        assertEquals(queue[2], saved.next(queue[0], queue))
        assertNull(saved.save(queue[2], newPoint).next(queue[2], queue))
        assertNull(book.next(queue[0], listOf(queue[0])))
        assertEquals(queue[0], book.next(queue[2], queue))
    }
}

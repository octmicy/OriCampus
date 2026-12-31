package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.places.Entrance
import cn.edu.xyc.campus.walk.places.Match
import cn.edu.xyc.campus.walk.places.normalizePlace
import cn.edu.xyc.campus.walk.places.resolveRoom
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomResolverTest {
    private fun point(id: String, building: String, gate: String, vararg aliases: String) = Entrance(
        id = id, name = building + gate, aliases = aliases.toList(), building = building, gate = gate,
        lng = 114.995, lat = 27.858, crs = "GCJ-02", verifiedOn = "2026-12-29", routingEnabled = true,
    )

    private val a = point("a", "主楼A座", "东门", "主楼A").copy(routingEnabled = false)
    private val b = point("b", "主楼B座", "东门", "主楼B")
    private val main = point("main", "主楼", "正门")
    private val places = listOf(main, b, a)

    @Test fun normalizesCompatibilityCharactersCaseAndWhitespace() {
        assertEquals("主楼a305", normalizePlace("　主 楼\tＡ３\u00a0０５\n"))
    }

    @Test fun confirmedWingWinsOverGenericBuildingEvenWhenRoutingIsDisabled() {
        assertEquals(Match.Exact(a), resolveRoom("", "主楼Ａ３０５", places))
        assertEquals(Match.Exact(a), resolveRoom("主楼 A305", "", places))
        assertEquals(Match.Exact(a), resolveRoom("主楼", "a305", places))
        assertEquals(Match.Exact(a), resolveRoom("主楼A座", "305", places))
        assertEquals(Match.Exact(b), resolveRoom("主楼B", "305", places))
        assertEquals(Match.Exact(main), resolveRoom("主楼", "305", places))
    }

    @Test fun roomThatAlreadyIncludesItsBuildingDoesNotProduceADoubledPrefix() {
        assertEquals(Match.Exact(a), resolveRoom("主楼", "主楼Ａ３０５", places))
        assertEquals(Match.Exact(a), resolveRoom("主楼A座", "主楼A座305", places))
        assertEquals(Match.Exact(a), resolveRoom("主楼A座", "主楼Ａ３０５", places))
        assertEquals(Match.Exact(a), resolveRoom("主楼A", "主楼Ａ座３０５", places))
        assertEquals(Match.Missing, resolveRoom("主楼A座", "主楼Ｂ３０５", places))
        assertEquals(Match.Missing, resolveRoom("主楼A座", "主楼B座305", places))
    }

    @Test fun sharedAliasOrBuildingKeepsBothGatesButExplicitGateNarrowsThem() {
        val west = point("west", "主楼A座", "西门", "主楼A").copy(name = "第一实验入口")
        val gates = listOf(a, west, b)
        assertEquals(Match.Choose(listOf(a, west)), resolveRoom("主楼", "A305", gates))
        assertEquals(Match.Choose(listOf(a, west)), resolveRoom("主楼A座", "", gates))
        assertEquals(Match.Exact(west), resolveRoom("主楼A座", "西门", gates))
        assertEquals(Match.Exact(a), resolveRoom("", "主楼A东门", gates))
        assertEquals(Match.Exact(west), resolveRoom("第一实验入口", "", gates))
    }

    @Test fun wrongWingGateOrUnconfirmedTextNeverFallsBackToShorterBuilding() {
        for (room in listOf("C305", "C座", "南门", "A座西门", "A305西门", "A座旁")) {
            assertEquals(room, Match.Missing, resolveRoom("主楼", room, places))
        }
        assertEquals(Match.Missing, resolveRoom("主楼A座", "B305", places))
        assertEquals(Match.Missing, resolveRoom("副主楼", "A305", places))
        assertEquals(Match.Missing, resolveRoom("主楼", "B305", listOf(a, main)))
    }

    @Test fun roomNumberOrGateAloneCannotIdentifyABuilding() {
        val weak = listOf(a.copy(name = "东门", aliases = listOf("305", "东门")))
        for (text in listOf("", "　", "305", "东门", "东门305")) {
            assertEquals(text, Match.Missing, resolveRoom("", text, weak))
        }
        assertEquals(Match.Missing, resolveRoom("东门", "305", weak))
        assertEquals(Match.Missing, resolveRoom("", "305", emptyList()))
        assertEquals(Match.Missing, resolveRoom("主楼", "A305", emptyList()))
    }

    @Test fun buildingNumbersAreNotPrefixesOfOtherBuildingNumbers() {
        val one = point("one", "1号楼", "东门", "教学楼1")
        val ten = point("ten", "10号楼", "东门", "教学楼10")
        val generic = point("generic", "教学楼", "东门")
        val buildings = listOf(generic, one, ten)
        assertEquals(Match.Exact(ten), resolveRoom("", "10号楼305", buildings))
        assertEquals(Match.Exact(ten), resolveRoom("教学楼10", "305", buildings))
        assertEquals(Match.Exact(one), resolveRoom("教学楼1", "305", buildings))
        assertEquals(Match.Exact(ten), resolveRoom("", "教学楼10", buildings))
        assertEquals(Match.Missing, resolveRoom("教学楼10", "", listOf(generic, one)))
        assertEquals(Match.Missing, resolveRoom("教学楼1", "教学楼10", buildings))
        assertEquals(Match.Missing, resolveRoom("教学楼10305", "", listOf(generic, one)))
    }
}

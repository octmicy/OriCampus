package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.places.PlaceCatalog
import cn.edu.xyc.campus.walk.places.isCampusPoint
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PlaceCatalogTest {
    private val first = """{"id":"library-east","name":"测试书院","aliases":["书苑"],"building":"书院A座",
        "gate":"东门","lng":114.996,"lat":27.857,"crs":"GCJ-02","verifiedOn":"2026-01-01","routingEnabled":false}"""

    @Test fun markerOnlyGateStaysMarkerOnlyAndUsesLongitudeFirst() {
        val gate = PlaceCatalog.parse("[$first]").entries.single()
        assertFalse(gate.routingEnabled)
        assertEquals("东门", gate.gate)
        assertEquals(listOf("书苑"), gate.aliases)
        assertEquals(114.996, gate.lng, 0.0)
        assertEquals(27.857, gate.lat, 0.0)
    }

    @Test fun emptyOfficialCatalogIsValidButInvalidDataCannotMasqueradeAsAnEmptyCatalog() {
        assertTrue(PlaceCatalog.parse("[]").entries.isEmpty())
        for (bad in listOf("", "{}", "[null]", "[{}]", "[$first,$first]")) {
            assertTrue(runCatching { PlaceCatalog.parse(bad) }.isFailure)
        }
    }

    @Test fun unconfirmedCoordinatesAndIdentityMistakesAreRejected() {
        val changes = listOf(
            "library-east" to " ", "东门" to " ", "测试书院" to " ", "书院A座" to " ",
            "GCJ-02" to "BD-09", "GCJ-02" to "WGS84", "GCJ-02" to "",
            "114.996" to "null", "114.996" to "\"114.996\"", "27.857" to "0",
            "114.996" to "115.91", "27.857" to "27.03", "2026-01-01" to "",
            "2026-01-01" to "2026-02-30", "2026-01-01" to "2999-01-01",
            "false" to "\"true\"", "false" to "null", "[\"书苑\"]" to "[false]",
        )
        for ((before, after) in changes) {
            val bad = first.replace(before, after)
            assertTrue("$before changed to $after", runCatching { PlaceCatalog.parse("[$bad]") }.isFailure)
        }
        assertFalse(isCampusPoint(lng = 27.857, lat = 114.996))
        assertFalse(isCampusPoint(lng = Double.NaN, lat = 27.85))
    }

    @Test fun twoGatesWithDifferentIdsAreNotMergedByBuildingName() {
        val west = first.replace("library-east", "library-west").replace("东门", "西门").replace("114.996", "114.993")
        val entries = PlaceCatalog.parse("[$first,$west]").entries
        assertEquals(listOf("东门", "西门"), entries.map { it.gate })
    }

    @Test fun packagedCatalogContainsOnlyValidRecords() {
        val json = File("src/main/assets/walk/entrances.json").readText()
        val catalog = PlaceCatalog.parse(json)
        assertEquals(catalog.entries.size, catalog.entries.distinctBy { it.id }.size)
    }
}

package cn.edu.xyc.campus.walk

import org.junit.Assert.*
import org.junit.Test

class WalkDemoTest {
    @Test fun classroomAliasesAndAmbiguousBuildingNames() {
        assertEquals("A305", demoMatches("主楼 Ａ３０５").single().room)
        assertEquals("A305", demoMatches("a305").single().room)
        assertEquals(2, demoMatches("主楼").size)
        assertEquals(Kind.FOOD, demoMatches("一食").single().kind)
        assertTrue(demoMatches("不存在的地方").isEmpty())
        assertTrue(demoMatches("", excludeId = "library").none { it.id == "library" })
    }

    @Test fun sameNameEntrancesLeadToDifferentPins() {
        val options = demoMatches("图书馆")
        assertEquals(setOf("正门", "北门"), options.map { it.entrance }.toSet())
        assertEquals(2, options.map { demoTrip(null, it).points.last() }.distinct().size)
    }

    @Test fun allExampleLegsEndAtTheCorrectPinAndHaveUsableGuidance() {
        for (end in demoPlaces) {
            for (start in listOf(null) + demoPlaces.filterNot { it.id == end.id }) {
                val trip = demoTrip(start, end)
                assertEquals(start?.let { pointOf(it) } ?: here, trip.points.first())
                assertEquals(pointOf(end), trip.points.last())
                assertTrue(trip.meters > 0)
                assertEquals(trip.points.first(), trip.at(0).position)
                assertEquals(trip.points.last(), trip.at(trip.meters).position)
                for ((p, q) in trip.points.zipWithNext()) assertTrue((p.x == q.x) xor (p.y == q.y))
            }
        }
    }

    @Test fun theArrowAndInstructionAdvanceTogether() {
        val trip = demoTrip(null, demoMatches("A305").single())
        val departure = trip.at(0)
        assertEquals(430, trip.meters)
        assertEquals(360, trip.seconds)
        assertEquals(Turn.RIGHT, departure.turn)
        assertTrue(departure.toTurn in 75..90)
        val afterTurn = trip.at(100)
        assertEquals(Turn.LEFT, afterTurn.turn)
        assertEquals(Turn.FINISH, trip.at(420).turn)
    }
}

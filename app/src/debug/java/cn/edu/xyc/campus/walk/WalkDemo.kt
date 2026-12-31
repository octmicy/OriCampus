package cn.edu.xyc.campus.walk

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.roundToInt

// Illustration units, not geographic coordinates. This dataset exists only in debug builds.
internal data class MapPoint(val x: Int, val y: Int) {
    fun distance(other: MapPoint) = abs(x - other.x) + abs(y - other.y)
}

internal val here = MapPoint(105, 546)
private val junction = MapPoint(105, 475)
private val avenue = MapPoint(174, 475)
private val north = MapPoint(174, 213)

private data class Example(
    val place: WalkPlace,
    val keywords: String,
    val meters: Int,
    val minutes: Int,
    val path: List<MapPoint>,
)

private val samples = listOf(
    Example(WalkPlace("a", "主教学楼 A 座", "南门", Kind.STUDY), "主楼a 主教a a座 a305 教学区", 430, 6,
        listOf(here, junction, avenue, MapPoint(174, 385), MapPoint(260, 385), MapPoint(260, 333))),
    Example(WalkPlace("b", "主教学楼 B 座", "南门", Kind.STUDY), "主楼b 主教b b座 b203 教学区", 500, 7,
        listOf(here, junction, avenue, MapPoint(174, 385), north, MapPoint(151, 213))),
    Example(WalkPlace("library", "图书馆", "正门", Kind.LIBRARY), "图书 书馆 自习 借阅", 210, 3,
        listOf(here, junction, MapPoint(105, 385), MapPoint(85, 385))),
    Example(WalkPlace("library-north", "图书馆", "北门", Kind.LIBRARY), "图书 书馆 图书馆北门", 310, 5,
        listOf(here, junction, MapPoint(105, 385), MapPoint(105, 346), MapPoint(46, 346))),
    Example(WalkPlace("canteen", "第一食堂", "东门", Kind.FOOD), "一食堂 一餐 饭堂 餐厅", 350, 5,
        listOf(here, junction, avenue, MapPoint(285, 475), MapPoint(285, 524))),
    Example(WalkPlace("field", "体育场", "西门", Kind.SPORT), "操场 田径场 足球场", 620, 9,
        listOf(here, junction, avenue, MapPoint(174, 385), north, MapPoint(302, 213))),
    Example(WalkPlace("dorm", "学生公寓 3 栋", "北门", Kind.DORM), "宿舍 3栋 三栋 三号楼", 280, 4,
        listOf(here, MapPoint(105, 607), MapPoint(226, 607), MapPoint(226, 670))),
    Example(WalkPlace("gate", "校园南门", "校门入口", Kind.GATE), "学校南门 南大门", 200, 3,
        listOf(here, MapPoint(105, 607), MapPoint(105, 720))),
)

internal val demoPlaces = samples.map { it.place }
private fun example(place: WalkPlace) = samples.first { it.place.id == place.id }
internal fun pointOf(place: WalkPlace) = example(place).path.last()

private val roomPattern = Regex("(?:主教学楼|主教|主楼)?([ab])座?(\\d{3,4})")
internal fun demoMatches(query: String, excludeId: String? = null): List<WalkPlace> {
    val key = Normalizer.normalize(query, Normalizer.Form.NFKC).lowercase().filterNot { it.isWhitespace() || it == '-' }
    val room = roomPattern.matchEntire(key)
    return samples.mapNotNull { sample ->
        val p = sample.place
        when {
            p.id == excludeId -> null
            room != null -> if (room.groupValues[1] == p.id) {
                p.copy(room = p.id.uppercase() + room.groupValues[2])
            } else null
            p.name.lowercase().replace(" ", "").contains(key) || key in sample.keywords || key in p.entrance -> p
            else -> null
        }
    }
}

internal data class Cue(val position: MapPoint, val angle: Float, val toTurn: Int, val turn: Turn)

internal class DemoTrip(val points: List<MapPoint>, val meters: Int, val seconds: Int) {
    private val legs = points.zipWithNext { a, b -> a.distance(b) }
    private val length = legs.sum()

    fun at(travelled: Int): Cue {
        var along = travelled.coerceIn(0, meters).toFloat() * length / meters
        var i = 0
        while (i < legs.lastIndex && along >= legs[i]) along -= legs[i++]
        val a = points[i]
        val b = points[i + 1]
        val c = points.getOrNull(i + 2)
        val dx = b.x - a.x
        val dy = b.y - a.y
        val turn = when {
            c == null -> Turn.FINISH
            dx * (c.y - b.y) > dy * (c.x - b.x) -> Turn.RIGHT
            else -> Turn.LEFT
        }
        val angle = when { dx > 0 -> 90f; dx < 0 -> -90f; dy > 0 -> 180f; else -> 0f }
        val point = MapPoint(a.x + (dx * along / legs[i]).roundToInt(), a.y + (dy * along / legs[i]).roundToInt())
        return Cue(point, angle, ((legs[i] - along) * meters / length).roundToInt(), turn)
    }
}

/** Join the two branches at their last shared junction. Omit collinear waypoints from turn prompts. */
internal fun demoTrip(start: WalkPlace?, end: WalkPlace): DemoTrip {
    val target = example(end)
    val from = start?.let { example(it).path } ?: listOf(here)
    val to = target.path
    val common = from.zip(to).takeWhile { (a, b) -> a == b }.size
    val path = from.drop(common).asReversed() + to.drop(common - 1)
    val points = path.filterIndexed { i, p ->
        if (i == 0 || i == path.lastIndex) true else {
            val a = path[i - 1]
            val b = path[i + 1]
            !(a.x == p.x && p.x == b.x || a.y == p.y && p.y == b.y)
        }
    }
    if (start == null) return DemoTrip(points, target.meters, target.minutes * 60)
    val meters = (points.zipWithNext { a, b -> a.distance(b) }.sum() * 1.16).roundToInt()
    return DemoTrip(points, meters, (meters * 0.84f).roundToInt())
}

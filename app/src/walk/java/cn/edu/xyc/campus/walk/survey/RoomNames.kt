package cn.edu.xyc.campus.walk.survey

import cn.edu.xyc.campus.walk.places.normalizePlace
import org.json.JSONException
import org.json.JSONObject

private val separator = Regex("(?<=[^0-9])[-·](?=[a-z]座?[0-9]+$|[0-9]+$)")
private val campusPrefix = Regex("^(主楼|主教学楼|理科楼|理工楼|文科楼)(?=[a-z])")
private val wingMarker = Regex("(?<=[a-z])座")
private val numberedRoom = Regex("(?<=[0-9])教室$")
private val roomDescription = Regex("^(多媒体|机房|会议室|实验室|附东|附西)")
private val wingRoom = Regex("[a-z][0-9]+")
private val namedRoom = Regex("(?:[一二三四五六七八九0-9]楼?)?(?:多媒体(?:教室)?|机房|实验室|会议室)[0-9]{0,3}")
private val roomNumber = Regex("[0-9]{3}")

// 仅折叠明确的楼座写法；主教A 等别名由地点提供。
internal fun roomKey(text: String): String = normalizePlace(text)
    .replace(separator, "")
    .replace(campusPrefix) { it.value.take(1) }
    .replace(wingMarker, "")
    .replace(numberedRoom, "")

internal fun matchBuilding(raw: String, places: List<SurveyPlace>): SurveyPlace? {
    val key = roomKey(raw)
    if (key.none(Char::isLetter)) return null
    // Preserve an explicit building even when another building has a room with the same name.
    // If both fields independently specify different wings, leave the conflict for manual review.
    if ('·' in key) {
        val block = key.substringBefore('·')
        val detail = key.substringAfter('·')
        val place = places.singleOrNull { block in it.buildingKeys } ?: return null
        if (places.any { it != place && it.identifiesBuilding(detail) }) return null
        return place
    }
    return places.singleOrNull { it.identifiesBuilding(key) || key in it.roomKeys }
}

// Start from the complete building name: the 实验室 in 第一实验室301 is not a room suffix.
// Never split 教学楼10305 into 教学楼10 + 305 unless there is an explicit separator.
private fun SurveyPlace.identifiesBuilding(key: String) = buildingKeys.any { building ->
    if (!key.startsWith(building)) return@any false
    val suffix = key.substring(building.length)
    suffix.isEmpty() || namedRoom.matches(suffix) ||
        ((!building.last().isDigit() || suffix.startsWith('-')) && roomNumber.matches(suffix.removePrefix("-")))
}

private fun JSONObject.location(field: String) = (opt(field) as? String)?.trim().orEmpty()

private fun courseRoom(course: JSONObject): String? {
    val room = course.location("r")
    val building = course.location("b")
    val key = roomKey(room)
    val base = roomKey(building)
    return when {
        key.isEmpty() -> building.takeIf { base.any(Char::isLetter) && course.opt("r") is String }
        key.all(Char::isDigit) -> when {
            base.none(Char::isLetter) -> null
            base.last().isDigit() -> "$building-$room"
            else -> building + room
        }
        // 只补齐 A305 这样的短房号，不给已有完整名称的教室重复加楼名。
        wingRoom.matches(key) && base.endsWith(key.first()) -> building + key.drop(1)
        key.startsWith(base) || normalizePlace(room).startsWith(normalizePlace(building)) -> room.takeIf { key.any(Char::isLetter) }
        wingRoom.matches(key) || roomDescription.containsMatchIn(key) -> building + room
        key.any(Char::isLetter) -> "$building · $room"
        else -> null
    }
}

internal fun cachedRoomNames(json: String): List<String> {
    val root = try {
        JSONObject(json)
    } catch (_: JSONException) {
        return emptyList()
    }
    val rooms = mutableListOf<String>()
    for (field in listOf("days", "term")) {
        val days = root.optJSONArray(field) ?: continue
        for (i in 0 until days.length()) {
            val courses = days.optJSONObject(i)?.optJSONArray("courses") ?: continue
            for (j in 0 until courses.length()) {
                val course = courses.optJSONObject(j) ?: continue
                rooms.add(courseRoom(course) ?: continue)
            }
        }
    }
    return rooms.distinctBy(::roomKey)
}

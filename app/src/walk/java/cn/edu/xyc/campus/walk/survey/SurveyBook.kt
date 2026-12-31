package cn.edu.xyc.campus.walk.survey

import cn.edu.xyc.campus.walk.amap.MapPoint
import cn.edu.xyc.campus.walk.places.isCampusPoint
import cn.edu.xyc.campus.walk.places.normalizePlace
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

internal data class SurveyPlace(
    val id: String,
    val name: String,
    val group: String,
    val aliases: List<String> = emptyList(),
    val rooms: List<String> = emptyList(),
    val seed: MapPoint? = null,
) {
    val custom get() = id.startsWith("local:")
    val labels = listOf(name) + aliases + rooms
    val searchKeys = labels.map(::normalizePlace)
    val buildingKeys = (listOf(name) + aliases).map(::roomKey)
    val roomKeys = rooms.map(::roomKey)
    init {
        require(id.isNotBlank() && group.isNotBlank() && validLabel(name))
        if (seed != null) require(isCampusPoint(seed.lng, seed.lat))
    }
}

internal fun validLabel(text: String) = text.length in 1..64 && text.any(Char::isLetter) &&
    text.none { it.isISOControl() || it in "|｜\u2028\u2029" }

/** Keep original names separate from local edits so an APK update can supply more labels. */
@ConsistentCopyVisibility
internal data class SurveyBook private constructor(
    private val original: List<SurveyPlace>,
    private val custom: List<SurveyPlace> = emptyList(),
    val addedRooms: Map<String, List<String>> = emptyMap(),
    val confirmed: Map<String, MapPoint> = emptyMap(),
) {
    val places = (original + custom).map { p ->
        val extra = addedRooms[p.id].orEmpty()
        if (extra.isEmpty()) p else p.copy(rooms = (p.rooms + extra).distinctBy(::normalizePlace))
    }
    val byId = places.associateBy { it.id }

    init {
        require(places.all { p -> p.labels.all(::validLabel) })
        require(byId.size == places.size && byId.keys.containsAll(addedRooms.keys))
        require(confirmed.all { (id, point) -> id in byId && isCampusPoint(point.lng, point.lat) })
    }

    fun position(place: SurveyPlace): MapPoint? = confirmed[place.id] ?: place.seed
    fun save(id: String, point: MapPoint) = copy(confirmed = confirmed + (id to point))
    fun clear(id: String) = copy(confirmed = confirmed - id)

    fun find(query: String, include: (SurveyPlace) -> Boolean = { true }): List<SurveyPlace> {
        val candidates = places.filter(include)
        val key = normalizePlace(query)
        if (key.isEmpty()) return candidates
        val exact = candidates.filter { key in it.searchKeys }
        if (exact.isNotEmpty()) return exact
        matchBuilding(query, candidates)?.let { return listOf(it) }
        return candidates.filter { p -> p.searchKeys.any { key in it } || key in normalizePlace(p.group) }
    }

    fun next(current: String, queue: List<String>): String? {
        val start = queue.indexOf(current)
        if (start == -1) return null
        for (offset in 1 until queue.size) {
            val id = queue[(start + offset) % queue.size]
            if (id in byId && id !in confirmed) return id
        }
        return null
    }

    fun addNames(names: List<String>): SurveyBook {
        val newPlaces = mutableListOf<SurveyPlace>()
        val rooms = addedRooms.toMutableMap()
        val seen = places.flatMap { it.labels }.mapTo(mutableSetOf(), ::roomKey)
        // Resolve the explicitly supplied shorter building names before their numbered rooms,
        // even if a pasted schedule listed the rooms first. Don't invent missing parent names.
        val candidates = places.toMutableList()
        val additions = names.map(String::trim).onEach { require(validLabel(it)) }.filter { seen.add(roomKey(it)) }
        for (name in additions.sortedBy { roomKey(it).length }) {
            val match = matchBuilding(name, candidates)
            if (match != null) {
                rooms[match.id] = rooms[match.id].orEmpty() + name
            } else {
                val place = SurveyPlace("local:${UUID.randomUUID()}", name, "我的补充")
                newPlaces += place
                candidates += place
            }
        }
        return copy(custom = custom + newPlaces, addedRooms = rooms)
    }

    fun removeCustom(id: String): SurveyBook {
        require(custom.any { it.id == id })
        return copy(custom = custom.filterNot { it.id == id }, confirmed = confirmed - id, addedRooms = addedRooms - id)
    }

    fun removeRoom(id: String, name: String): SurveyBook {
        val left = addedRooms.getValue(id) - name
        return copy(addedRooms = if (left.isEmpty()) addedRooms - id else addedRooms + (id to left))
    }

    // Local progress is an overlay, not a second copy of the shipped catalog or a routing database.
    fun snapshot(): String = JSONObject().put("version", 1)
        .put("custom", JSONArray(custom.map { JSONObject().put("id", it.id).put("name", it.name) }))
        .put("rooms", JSONObject().apply { addedRooms.forEach { (id, names) -> put(id, JSONArray(names)) } })
        .put("points", JSONObject().apply { confirmed.forEach { (id, point) -> put(id, point.json()) } })
        .toString()

    fun restore(text: String): SurveyBook {
        val root = JSONObject(text)
        require(root.get("version") == 1)
        val extra = root.getJSONArray("custom").objects().map {
            SurveyPlace(it.getString("id"), it.getString("name"), "我的补充").also { p -> require(p.custom) }
        }
        val rooms = root.getJSONObject("rooms")
        val points = root.getJSONObject("points")
        return copy(custom = extra, addedRooms = rooms.keys().asSequence().associateWith { rooms.getJSONArray(it).labels() },
            confirmed = points.keys().asSequence().associateWith { points.getJSONObject(it).point() })
    }

    fun export(): String {
        val rows = places.mapNotNull { p ->
            confirmed[p.id]?.json()?.put("id", p.id)?.put("name", p.name)?.put("group", p.group)
                ?.put("aliases", JSONArray(p.aliases))?.put("rooms", JSONArray(p.rooms))
        }
        return JSONObject().put("kind", "campus-place-review").put("version", 1).put("crs", "GCJ-02")
            .put("routingEnabled", false).put("places", JSONArray(rows)).toString(2)
    }

    companion object {
        fun fromAsset(json: String, sources: String = ""): SurveyBook {
            val rooms = mutableMapOf<String, MutableList<String>>()
            for (line in sources.lineSequence().filter(String::isNotBlank)) {
                val cells = line.split('\t')
                require(cells.size >= 3 && URI(cells[1]).host?.endsWith(".xyc.edu.cn") == true)
                rooms.getOrPut(cells.first()) { mutableListOf() }.addAll(cells.drop(2))
            }
            val places = JSONArray(json).objects().map { row ->
                val id = row.getString("id")
                require(!id.startsWith("local:"))
                SurveyPlace(id, row.getString("name"), row.getString("group"),
                    if (row.has("aliases")) row.getJSONArray("aliases").labels() else emptyList(),
                    rooms[id].orEmpty(), if (row.has("lng") || row.has("lat")) row.point() else null)
            }
            require(places.isNotEmpty() && places.distinctBy { normalizePlace(it.name) }.size == places.size)
            return SurveyBook(places).also { require(it.byId.keys.containsAll(rooms.keys)) }
        }
    }
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
private fun JSONArray.labels() = List(length()) { get(it) as String }
private fun JSONObject.point() = MapPoint((get("lat") as Number).toDouble(), (get("lng") as Number).toDouble())
private fun MapPoint.json() = JSONObject().put("lng", lng).put("lat", lat)

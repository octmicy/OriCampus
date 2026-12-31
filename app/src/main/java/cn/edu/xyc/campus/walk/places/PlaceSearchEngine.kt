package cn.edu.xyc.campus.walk.places

import cn.edu.xyc.campus.walk.Kind
import cn.edu.xyc.campus.walk.WalkPlace
import cn.edu.xyc.campus.walk.amap.MapPin
import cn.edu.xyc.campus.walk.amap.matchPins
import cn.edu.xyc.campus.walk.amap.pin

internal const val CAMPUS_OVERVIEW = "campus:overview"

/** Fuzzy hits are suggestions only. Only resolveRoom can declare a classroom match exact. */
internal fun searchLocal(query: String, places: List<Entrance>): List<Entrance> {
    val key = normalizePlace(query)
    if (key.isEmpty()) return emptyList()
    val exact = when (val match = resolveRoom("", query, places)) {
        is Match.Exact -> setOf(match.entrance.id)
        is Match.Choose -> match.choices.mapTo(mutableSetOf()) { it.id }
        Match.Missing -> emptySet()
    }
    return places.mapNotNull { place ->
        val labels = (listOf(place.name, place.building, place.gate) + place.aliases).map(::normalizePlace)
        val rank = when {
            place.id in exact -> 0
            labels.any { it == key } -> 1
            labels.any { it.startsWith(key) } -> 2
            labels.any { key in it } -> 3
            else -> return@mapNotNull null
        }
        rank to place
    }.sortedBy { it.first }.map { it.second }
}

internal class LocalDirectory(private val entries: List<Entrance>, private val recent: List<MapPin>) {
    private val checked = entries.associateWith { it.pin() }
    private val pins = (checked.values + recent).associateBy { it.id }

    fun pin(id: String): MapPin? = pins[id]

    fun results(query: String): List<WalkPlace> = buildList {
        val key = normalizePlace(query)
        if (key.isEmpty() || key in "新余学院" || key in "校园全图" || key in "阳光大道2666号") {
            add(WalkPlace(CAMPUS_OVERVIEW, "新余学院", "校园全图 · 阳光大道2666号", Kind.STUDY))
        }
        val matches = if (key.isEmpty()) entries else searchLocal(query, entries)
        for (e in matches) {
            val status = if (e.routingEnabled) "已核对" else "仅标注"
            val pin = checked.getValue(e)
            add(WalkPlace(pin.id, pin.name, "${e.gate} · $status", Kind.GATE))
        }
        addAll(matchPins(recent, query))
    }
}

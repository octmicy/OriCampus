package cn.edu.xyc.campus.walk.amap

import cn.edu.xyc.campus.walk.Kind
import cn.edu.xyc.campus.walk.WalkPlace
import cn.edu.xyc.campus.walk.places.Entrance
import cn.edu.xyc.campus.walk.places.isCampusPoint
import cn.edu.xyc.campus.walk.places.normalizePlace

/** The map label, manual draft and verified catalog are separate sources. No draft can be routed. */
internal data class MapPin(
    val point: MapPoint,
    val name: String,
    val poiId: String? = null,
    val draftGate: String? = null,
    val verified: Entrance? = null,
) {
    val coordinates = point.coordinates()
    // AMap may vary the label coordinates slightly between zoom levels.
    val id = when {
        verified != null -> "entrance:${verified.id}"
        !poiId.isNullOrBlank() -> "poi:$poiId"
        poiId != null -> "label:$coordinates"
        else -> "pin:$coordinates"
    }
    val title = (draftGate ?: verified?.gate)?.takeUnless { name.endsWith(it) }?.let { "$name · $it" } ?: name
    val inCampusArea get() = isCampusPoint(point.lng, point.lat)
    val canMark get() = inCampusArea && poiId == null && verified == null
}

internal fun Entrance.pin(): MapPin {
    val label = when {
        name.contains(building) -> name
        building.contains(name) -> building
        else -> "$name · $building"
    }
    return MapPin(MapPoint(lat, lng), label, verified = this)
}

internal fun MapPin.markEntrance(building: String, gate: String): MapPin? {
    fun valid(value: String) = value.isNotBlank() && value.length <= 30 &&
        value.none { it.isISOControl() || it in "|｜\u2028\u2029" }
    if (!canMark || !valid(building) || !valid(gate)) return null
    return copy(name = building.trim(), draftGate = gate.trim())
}

internal fun reviewText(pins: List<MapPin>): String = pins.filter { it.draftGate != null }
    .joinToString("\n") { "${it.name}｜${it.draftGate}｜${it.coordinates}｜GCJ-02｜待核对" }

internal fun rememberPin(previous: List<MapPin>, selected: MapPin): List<MapPin> {
    if (selected.verified != null) return previous
    val ordered = listOf(selected) + previous.filterNot { it.id == selected.id }
    val (drafts, recent) = ordered.partition { it.draftGate != null }
    return drafts + recent.take(20)
}

internal fun matchPins(pins: List<MapPin>, query: String): List<WalkPlace> {
    val key = normalizePlace(query)
    return pins.filter { key in normalizePlace(it.title) || key in normalizePlace(it.coordinates) }
        .map {
            val status = if (it.draftGate == null) "" else "待核对 · "
            WalkPlace(it.id, it.title, status + it.coordinates, Kind.PIN)
        }
}

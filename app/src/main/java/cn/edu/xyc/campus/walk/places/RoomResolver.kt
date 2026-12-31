package cn.edu.xyc.campus.walk.places

import java.text.Normalizer

internal sealed interface Match {
    data class Exact(val entrance: Entrance) : Match
    data class Choose(val choices: List<Entrance>) : Match
    data object Missing : Match
}

internal fun normalizePlace(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase().filterNot { it.isWhitespace() }

internal fun resolveRoom(building: String, room: String, places: List<Entrance>): Match {
    val block = normalizePlace(building)
    val detail = normalizePlace(room)
    // 分栏的纯数字教室号不参与拼接，避免把「教学楼1 / 305」读成另一栋楼。
    val separateNumber = detail.isNotEmpty() && detail.all { it.isDigit() }
    // Some records already contain the building in the room field. A digit boundary
    // matters here: a separate 教学楼1 must not be mistaken for the start of 教学楼10.
    val repeatsBuilding = block.isNotEmpty() && detail.startsWith(block) &&
        !(block.last().isDigit() && detail.getOrNull(block.length)?.isDigit() == true)
    val text = when {
        separateNumber -> block
        repeatsBuilding -> detail
        else -> block + detail
    }
    if (text.all { it.isDigit() }) return Match.Missing

    val gates = places.mapTo(mutableSetOf()) { normalizePlace(it.gate) }
    val matches = places.filter { place ->
        val gate = normalizePlace(place.gate)
        val labels = (place.aliases + place.building + place.name).map(::normalizePlace)
            .filterNot { key -> key in gates || key.all { it.isDigit() } }
        fun identifies(value: String, allowRoom: Boolean): Boolean {
            // 合写仅识别完整的三位教室号，不能把「教学楼10」或「教学楼10305」拆到其他楼。
            val stem = value.dropLastWhile { it.isDigit() }
            fun accepts(key: String) = key == value || (allowRoom && value.length - stem.length == 3 && key == stem)
            return labels.any { accepts(it) || (gate.isNotEmpty() && !it.endsWith(gate) && accepts(it + gate)) }
        }
        // If both fields independently name this entrance via different aliases, intersect
        // them rather than trusting either field alone (e.g. 主楼A座 / 主楼Ａ３０５).
        identifies(text, !separateNumber) || (!separateNumber && block.isNotEmpty() && detail.isNotEmpty() &&
            identifies(block, false) && identifies(detail, true))
    }
    return when (matches.size) {
        0 -> Match.Missing
        1 -> Match.Exact(matches.single())
        else -> Match.Choose(matches)
    }
}

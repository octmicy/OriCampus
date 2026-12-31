package cn.edu.xyc.campus.walk.places

import android.content.res.AssetManager
import cn.edu.xyc.campus.walk.amap.campusArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Only manually verified entrances belong in this asset. A label on the map is not verification. */
internal data class Entrance(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val building: String,
    val gate: String,
    val lng: Double,
    val lat: Double,
    val crs: String,
    val verifiedOn: String,
    val routingEnabled: Boolean,
)

/** Rough 1.5 km sanity check around the campus POI, not a claim about campus boundaries. */
internal fun isCampusPoint(lng: Double, lat: Double): Boolean {
    val eastMeters = (lng - campusArea.lng) * 98_400
    val northMeters = (lat - campusArea.lat) * 111_200
    return eastMeters * eastMeters + northMeters * northMeters <= 1_500.0 * 1_500.0
}

internal class PlaceCatalog private constructor(val entries: List<Entrance>) {
    companion object {
        suspend fun load(assets: AssetManager): Result<PlaceCatalog> = withContext(Dispatchers.IO) {
            try {
                Result.success(assets.open("walk/entrances.json").bufferedReader().use { parse(it.readText()) })
            } catch (e: Exception) {
                // Malformed or missing assets are distinct from a valid, empty catalog.
                Result.failure(e)
            }
        }

        fun parse(json: String): PlaceCatalog {
            val rows = JSONArray(json)
            val ids = mutableSetOf<String>()
            val today = LocalDate.now()
            val entries = List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                val id = row.text("id")
                require(ids.add(id)) { "Duplicate entrance ID at row $index" }
                val lng = (row.get("lng") as Number).toDouble()
                val lat = (row.get("lat") as Number).toDouble()
                require(isCampusPoint(lng, lat)) { "Unexpected campus coordinate at row $index" }
                val crs = row.text("crs")
                require(crs == "GCJ-02")
                val verified = row.text("verifiedOn")
                require(!LocalDate.parse(verified).isAfter(today))
                val aliases = row.getJSONArray("aliases")
                Entrance(
                    id, row.text("name"), List(aliases.length()) { label(aliases.get(it)) },
                    row.text("building"), row.text("gate"), lng, lat, crs, verified,
                    routingEnabled = row.get("routingEnabled") as Boolean,
                )
            }
            return PlaceCatalog(entries)
        }

        private fun JSONObject.text(key: String) = label(get(key))
        private fun label(value: Any): String {
            require(value is String && value.isNotBlank() && value.none { it.isISOControl() })
            return value.trim()
        }
    }
}

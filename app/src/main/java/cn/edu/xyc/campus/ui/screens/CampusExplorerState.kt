package cn.edu.xyc.campus.ui.screens

import android.content.Context
import androidx.compose.runtime.*
import cn.edu.xyc.campus.data.map.*
import com.amap.api.maps.model.LatLng
import com.amap.api.services.core.AMapException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray

private const val ALIAS = "本机标记的教学楼"
private fun CampusPlaces.Landmark.poi() = CampusPoi(name, "新余学院 · 校内地标", LatLng(lat, lon))

@Stable
internal class CampusExplorerState(context: Context, val initial: String) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("campus_map", Context.MODE_PRIVATE)
    private val landmarks = CampusPlaces.points.map { it.poi() }
    val center = LatLng(27.857400, 114.996100)
    var favorites by mutableStateOf(prefs.getStringSet("saved_points", emptySet()).orEmpty().map {
        val item = JSONArray(it)
        CampusPoi(item.getString(0), item.getString(1), LatLng(item.getDouble(2), item.getDouble(3)))
    })
        private set
    var places by mutableStateOf(landmarks)
        private set
    var selected by mutableStateOf<CampusPoi?>(null)
        private set
    var location by mutableStateOf<CampusPoi?>(null)
        private set
    var text by mutableStateOf(initial)
    var term by mutableStateOf(initial)
        private set
    var request by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var recenter by mutableIntStateOf(0)
    var walk by mutableStateOf<CampusWalk?>(null)
        private set
    val picking get() = walk?.picking == true
    val canMark get() = initial.isNotBlank() && initial != "食堂" && selected?.address != ALIAS
    private var manualSelection = false

    fun search(value: String) {
        manualSelection = false
        text = value.trim()
        term = text
        request++
    }

    suspend fun find() {
        if (manualSelection) return
        val searchId = request
        val forStart = picking
        fun stillSearching() = searchId == request && !manualSelection && picking == forStart
        error = null
        val key = term
        val alias = favorites.firstOrNull { it.name == key && it.address == ALIAS }
        val local = when {
            key.isEmpty() -> landmarks
            alias != null -> listOf(alias)
            else -> CampusPlaces.landmarks(key).map { it.poi() } + favorites.filter { CampusPlaces.matches(key, it.name) }
        }.distinctBy { it.point }
        places = local
        if (!forStart) selected = local.firstOrNull().takeUnless { key.isBlank() }
        loading = key.isNotBlank() && alias == null
        if (!loading) return
        try {
            val nearby = AmapService.search(app, key, center)
            currentCoroutineContext().ensureActive()
            if (!stillSearching()) return
            places = (local + nearby).distinctBy { it.point }.sortedBy { if ("店" in it.name) 1 else 0 }
            if (!forStart) selected = places.firstOrNull()
            if (places.isEmpty()) error = "没有找到“$key”，可长按地图选点"
        } catch (e: AMapException) {
            currentCoroutineContext().ensureActive()
            if (stillSearching()) error = "高德搜索失败（${e.errorCode}）"
        } finally {
            if (searchId == request) loading = false
        }
    }

    fun useLocation(poi: CampusPoi) {
        location = poi
        val trip = walk
        if (trip == null) choose(poi) else route(poi, trip.to)
    }

    fun choose(poi: CampusPoi) {
        manualSelection = true
        error = null
        val trip = walk
        if (trip?.picking == true) route(poi, trip.to)
        else if (trip == null) {
            selected = poi
            recenter++
        }
    }

    fun clear() {
        manualSelection = true
        selected = null
        error = null
        recenter++
    }

    fun defaultStart(to: CampusPoi): CampusPoi {
        location?.takeIf { it.point != to.point }?.let { return it }
        val gate = landmarks.first { it.name == "南门" }
        return if (to.point == gate.point || to.name == gate.name) landmarks.first { it.name == "图书馆" } else gate
    }

    fun route(from: CampusPoi, to: CampusPoi) {
        if (from.point == to.point) {
            error = "起点与终点相同，请换一个地点"
            return
        }
        manualSelection = true
        selected = to
        error = null
        walk = CampusWalk(from, to, from == location)
    }

    fun endWalk() {
        val destination = walk?.to ?: return
        walk = null
        choose(destination)
    }

    fun toggleFavorite(poi: CampusPoi) {
        val old = favorites.firstOrNull { it.name == poi.name && it.point == poi.point }
        save(if (old != null) favorites - old else favorites + poi)
    }

    fun mark(poi: CampusPoi) {
        val alias = CampusPoi(initial, ALIAS, poi.point)
        save(favorites.filterNot { it.name == initial && it.address == ALIAS } + alias)
        choose(alias)
    }

    private fun save(points: List<CampusPoi>) {
        favorites = points
        val entries = points.mapTo(mutableSetOf()) {
            JSONArray().put(it.name).put(it.address).put(it.point.latitude).put(it.point.longitude).toString()
        }
        prefs.edit().putStringSet("saved_points", entries).apply()
    }
}

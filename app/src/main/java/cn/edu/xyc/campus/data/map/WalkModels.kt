package cn.edu.xyc.campus.data.map

import com.amap.api.maps.model.LatLng

internal enum class MapLayer(val label: String) { FLAT("平面"), TILT("立体"), SATELLITE("卫星") }

internal data class WalkStep(
    val road: String,
    val meters: Int,
    val icon: Int,
    val point: LatLng,
)

internal data class WalkPlan(
    val line: List<LatLng>,
    val steps: List<WalkStep>,
    val meters: Int,
    val seconds: Int,
)

internal data class WalkProgress(
    val remaining: Int,
    val seconds: Int,
    val turnMeters: Int,
    val icon: Int,
    val road: String,
    val nextRoad: String,
    val position: LatLng?,
)

internal enum class WalkMode { PREVIEW, DEMO, LIVE, DEMO_FINISHED, ARRIVED }

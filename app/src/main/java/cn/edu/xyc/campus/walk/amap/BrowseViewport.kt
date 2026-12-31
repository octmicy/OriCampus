package cn.edu.xyc.campus.walk.amap

// Approximate public campus area in GCJ-02, rounded for the archived demo.
// Camera target only, not a verified building position or route endpoint.
internal val campusArea = MapPoint(27.859, 114.996)
internal const val CAMPUS_ZOOM = 15.65f
internal data class CameraMove(val id: Long, val target: MapPoint, val zoom: Float? = null)
internal data class LocationFix(val point: MapPoint, val accuracyMeters: Float)

/** Only the most recent user intent may move the camera. A late fix may still update the dot. */
internal data class BrowseViewport(
    val camera: CameraMove? = null,
    val fix: LocationFix? = null,
    val centerOnFix: Boolean = false,
) {
    fun move(point: MapPoint, zoom: Float? = null) = copy(
        camera = CameraMove((camera?.id ?: 0) + 1, point, zoom), centerOnFix = false,
    )

    fun requestFix() = copy(fix = null, centerOnFix = true)
    fun userMoved() = if (centerOnFix) copy(centerOnFix = false) else this

    fun receive(result: LocationFix): BrowseViewport {
        val updated = copy(fix = result)
        return if (centerOnFix) updated.move(result.point, if (result.accuracyMeters > 150f) 14f else 17f)
        else updated
    }
}

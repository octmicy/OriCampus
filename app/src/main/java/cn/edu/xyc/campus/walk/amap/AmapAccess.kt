package cn.edu.xyc.campus.walk.amap

import android.content.Context
import com.amap.api.location.AMapLocationClient
import com.amap.api.maps.MapsInitializer
import java.util.Locale

internal enum class Access { UNCONFIGURED, NEED_CONSENT, ALLOWED }

internal fun mapAccess(configured: Boolean, consent: Boolean): Access = when {
    !configured -> Access.UNCONFIGURED
    !consent -> Access.NEED_CONSENT
    else -> Access.ALLOWED
}

internal fun withdrawMapPrivacy(app: Context) {
    // Called only from an already-authorized session, never on an initial refusal.
    runCatching { MapsInitializer.updatePrivacyAgree(app, false) }
    runCatching { AMapLocationClient.updatePrivacyAgree(app, false) }
}

internal fun validPoint(lat: Double, lng: Double): Boolean =
    lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)

/** GCJ-02. The SDK takes latitude first; the coordinate picker displays longitude first. */
internal data class MapPoint(val lat: Double, val lng: Double) {
    init { require(validPoint(lat, lng)) }

    fun coordinates(): String = String.format(Locale.ROOT, "%.6f, %.6f", lng, lat)
}

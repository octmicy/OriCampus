package cn.edu.xyc.campus.walk.amap

import android.annotation.SuppressLint
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.xyc.campus.ui.anim.Motion
import com.amap.api.maps.*
import com.amap.api.maps.model.*

private fun MapPoint.latLng() = LatLng(lat, lng)
private fun mapType(dark: Boolean, satellite: Boolean) = when {
    satellite -> AMap.MAP_TYPE_SATELLITE
    dark -> AMap.MAP_TYPE_NIGHT
    else -> AMap.MAP_TYPE_NORMAL
}

/** Only mounted after explicit consent. Search text and sheet state never enter the SDK. */
@Composable
internal fun MapSurface(
    dark: Boolean,
    camera: CameraMove?,
    selected: MapPoint?,
    pinTint: Int,
    location: LocationFix?,
    logoBottom: Int,
    onSelect: (MapPin?) -> Unit,
    onGesture: () -> Unit,
    onLoaded: () -> Unit,
    onFailure: () -> Unit,
    satellite: Boolean = false,
    pickOnTap: Boolean = false,
) {
    val owner = LocalLifecycleOwner.current
    val saved = rememberSaveable { Bundle() }
    val select by rememberUpdatedState(onSelect)
    val gesture by rememberUpdatedState(onGesture)
    val loaded by rememberUpdatedState(onLoaded)
    val failed by rememberUpdatedState(onFailure)
    val duration = Motion.duration(Motion.STANDARD)
    key(owner) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                MapContainer(context, owner, saved, { select(it) }, { gesture() }, { loaded() }, { failed() })
                    .also { it.open(dark, satellite, pickOnTap) }
            },
            onReset = null,
            onRelease = { it.close() },
            update = { it.render(dark, satellite, camera, selected, pinTint, location, logoBottom, duration) },
        )
    }
}

@SuppressLint("ViewConstructor") // Created only by AndroidView.factory, never inflated from XML.
private class MapContainer(
    context: Context,
    private val owner: LifecycleOwner,
    private val saved: Bundle,
    private val select: (MapPin?) -> Unit,
    private val gesture: () -> Unit,
    private val loaded: () -> Unit,
    private val failure: () -> Unit,
) : FrameLayout(context), DefaultLifecycleObserver {
    private var view: TextureMapView? = null
    private var map: AMap? = null
    private var resumed = false
    private var closed = false
    private var lastMove: Long? = null
    private var lastType = -1
    private var lastMargin = -1
    private var pin: Marker? = null
    private var pinPoint: MapPoint? = null
    private var dot: Marker? = null
    private var ring: Circle? = null
    private var fix: LocationFix? = null
    private val density = resources.displayMetrics.density
    private val markers = MapMarkers(density)
    private var pinColor: Int? = null
    private val memory = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) = Unit
        override fun onLowMemory() { guarded { view?.onLowMemory() } }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!closed && event.actionMasked == MotionEvent.ACTION_DOWN) gesture()
        return super.dispatchTouchEvent(event)
    }

    fun open(dark: Boolean, satellite: Boolean, pickOnTap: Boolean) = guarded {
        val app = context.applicationContext
        MapsInitializer.updatePrivacyShow(app, true, true)
        MapsInitializer.updatePrivacyAgree(app, true)
        lastType = mapType(dark, satellite)
        val options = AMapOptions()
            .camera(CameraPosition.fromLatLngZoom(campusArea.latLng(), CAMPUS_ZOOM))
            .mapType(lastType).compassEnabled(false).zoomControlsEnabled(false)
            .tiltGesturesEnabled(false).rotateGesturesEnabled(false)
        val texture = TextureMapView(context, options)
        view = texture
        addView(texture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        texture.onCreate(saved.takeUnless { it.isEmpty })
        val sdk = checkNotNull(texture.map)
        map = sdk
        sdk.uiSettings.isMyLocationButtonEnabled = false
        sdk.setTouchPoiEnable(!pickOnTap)
        sdk.setOnMapLoadedListener { if (!closed) loaded() }
        if (!pickOnTap) sdk.setOnPOIClickListener { poi -> pick(poi?.coordinate, poi?.name, poi?.poiId.orEmpty()) }
        sdk.setOnMapLongClickListener { pick(it, null, null) }
        sdk.setOnMapClickListener { if (pickOnTap) pick(it, null, null) else if (!closed) select(null) }
        app.registerComponentCallbacks(memory)
        owner.lifecycle.addObserver(this)
    }

    private fun pick(point: LatLng?, name: String?, poiId: String?) {
        if (closed || point == null || !validPoint(point.latitude, point.longitude)) return
        val label = name?.trim()?.takeIf { it.isNotEmpty() } ?: "地图选点"
        select(MapPin(MapPoint(point.latitude, point.longitude), label, poiId))
    }

    fun render(
        dark: Boolean, satellite: Boolean, move: CameraMove?, point: MapPoint?, tint: Int,
        location: LocationFix?, margin: Int, ms: Int,
    ) = guarded {
        val sdk = map ?: return@guarded
        val type = mapType(dark, satellite)
        if (type != lastType) {
            sdk.mapType = type
            lastType = type
        }
        if (margin != lastMargin) {
            sdk.uiSettings.setLogoBottomMargin(margin)
            lastMargin = margin
        }
        if (point != pinPoint) {
            pinPoint = point
            if (point == null) {
                pin?.remove()
                pin = null
            } else if (pin != null) {
                pin?.position = point.latLng()
            } else {
                pin = sdk.addMarker(MarkerOptions().position(point.latLng()).anchor(.5f, 1f)
                    .icon(markers.pin(tint)).zIndex(3f))
                pinColor = tint
                pin?.setClickable(false)
            }
        }
        if (pin != null && pinColor != tint) {
            pin?.setIcon(markers.pin(tint))
            pinColor = tint
        }
        if (location != fix) showLocation(sdk, location)
        if (move != null && move.id != lastMove) {
            lastMove = move.id
            val center = move.target.latLng()
            val update = move.zoom?.let { CameraUpdateFactory.newLatLngZoom(center, it) }
                ?: CameraUpdateFactory.changeLatLng(center)
            if (ms == 0) sdk.moveCamera(update) else sdk.animateCamera(update, ms.toLong(), null)
        }
    }

    // A single-shot result is an overlay, not the SDK's continuous location layer.
    private fun showLocation(sdk: AMap, location: LocationFix?) {
        fix = location
        if (location == null) {
            dot?.remove()
            ring?.remove()
            dot = null
            ring = null
            return
        }
        val center = location.point.latLng()
        val radius = location.accuracyMeters.toDouble()
        if (dot == null) {
            dot = sdk.addMarker(MarkerOptions().position(center).anchor(.5f, .5f).zIndex(2f)
                .icon(markers.location()))
            dot?.setClickable(false)
            ring = sdk.addCircle(CircleOptions().center(center).radius(radius)
                .strokeWidth(density).strokeColor(0x553568E3).fillColor(0x203568E3))
        } else {
            dot?.position = center
            ring?.center = center
            ring?.radius = radius
        }
    }

    override fun onResume(owner: LifecycleOwner) = guarded {
        if (!resumed) {
            view?.onResume()
            resumed = true
        }
    }

    override fun onPause(owner: LifecycleOwner) = guarded {
        if (resumed) {
            view?.onSaveInstanceState(saved)
            resumed = false
            view?.onPause()
        }
    }

    override fun onDestroy(owner: LifecycleOwner) = close()

    fun close() {
        if (closed) return
        closed = true
        // A failing native call must not skip the remaining teardown or be attempted twice.
        owner.lifecycle.removeObserver(this)
        context.applicationContext.unregisterComponentCallbacks(memory)
        map?.apply {
            runCatching { setOnMapLoadedListener(null) }
            runCatching { setOnPOIClickListener(null) }
            runCatching { setOnMapLongClickListener(null) }
            runCatching { setOnMapClickListener(null) }
        }
        map = null
        if (resumed) runCatching { view?.onPause() }
        runCatching { view?.onDestroy() }
        markers.release()
        view = null
        removeAllViews()
    }

    private inline fun guarded(block: () -> Unit) {
        if (closed) return
        try {
            block()
        } catch (_: Exception) {
            close()
            failure()
        } catch (_: LinkageError) {
            // Unsupported ABI or missing native library; never expose SDK diagnostics or keys.
            close()
            failure()
        }
    }
}

package cn.edu.xyc.campus.ui.components

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import cn.edu.xyc.campus.data.map.CampusPoi
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme
import com.amap.api.maps.*
import com.amap.api.maps.model.*

@Composable
internal fun CampusMapView(
    center: LatLng,
    places: List<CampusPoi>,
    selected: CampusPoi?,
    onSelect: (CampusPoi) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dark = isAppDarkTheme()
    val select by rememberUpdatedState(onSelect)
    val view = remember {
        val options = AMapOptions().camera(CameraPosition.fromLatLngZoom(center, 16f))
        TextureMapView(context, options).apply { onCreate(null) }
    }
    val map = view.map
    DisposableEffect(view, lifecycle) {
        map.uiSettings.isZoomControlsEnabled = false
        map.uiSettings.isScaleControlsEnabled = true
        map.setOnPOIClickListener { poi -> select(CampusPoi(poi.name, "高德地图标注", poi.coordinate)) }
        map.setOnMapLongClickListener { point -> select(CampusPoi("手动选点", "地图长按位置", point)) }
        map.setOnMarkerClickListener { marker ->
            val point = marker.getObject() as? CampusPoi
            if (point != null) select(point)
            point != null
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            map.isMyLocationEnabled = false
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            view.onDestroy()
        }
    }
    LaunchedEffect(dark) {
        map.mapType = if (dark) AMap.MAP_TYPE_NIGHT else AMap.MAP_TYPE_NORMAL
    }
    DisposableEffect(places, selected) {
        val points = if (selected == null || selected in places) places else places + selected
        val markers = points.map { poi ->
            val active = poi == selected
            val color = if (active) BitmapDescriptorFactory.HUE_ORANGE else BitmapDescriptorFactory.HUE_AZURE
            map.addMarker(MarkerOptions().position(poi.point).title(poi.name)
                .zIndex(if (active) 2f else 1f).icon(BitmapDescriptorFactory.defaultMarker(color)))
                .apply { setObject(poi) }
        }
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(selected?.point ?: center, 16.5f))
        onDispose { markers.forEach { it.remove() } }
    }
    val locate = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) {
            map.isMyLocationEnabled = false
            map.myLocationStyle = MyLocationStyle().myLocationType(MyLocationStyle.LOCATION_TYPE_LOCATE)
            map.isMyLocationEnabled = true
        } else {
            Toast.makeText(context, "未获位置权限，仍可搜索校园地点", Toast.LENGTH_SHORT).show()
        }
    }
    Box(modifier) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        FilledTonalIconButton(
            onClick = { locate.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)) },
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        ) { Icon(Icons.Rounded.MyLocation, "定位到我的位置") }
    }
}

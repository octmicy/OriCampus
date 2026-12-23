package cn.edu.xyc.campus.ui.screens

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import cn.edu.xyc.campus.data.map.*
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.maps.model.LatLng

@Stable
internal class CampusWalk(val from: CampusPoi, val to: CampusPoi, val fromLocation: Boolean) {
    var plan by mutableStateOf<WalkPlan?>(null)
        private set
    var mode by mutableStateOf(WalkMode.PREVIEW)
        private set
    var progress by mutableStateOf<WalkProgress?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var step by mutableStateOf<Int?>(null)
    var picking by mutableStateOf(false)
    private lateinit var session: WalkSession

    val focus: LatLng?
        get() = when (mode) {
            WalkMode.PREVIEW -> step?.let { plan?.steps?.getOrNull(it)?.point }
            WalkMode.ARRIVED, WalkMode.DEMO_FINISHED -> plan?.line?.last()
            else -> progress?.position
        }

    fun open(context: Context) {
        session = WalkSession(
            context,
            onPlan = { plan = it },
            onProgress = { progress = it },
            onArrive = { mode = if (mode == WalkMode.DEMO) WalkMode.DEMO_FINISHED else WalkMode.ARRIVED },
            onError = {
                mode = WalkMode.PREVIEW
                error = it
            },
        )
        session.plan(from, to)
    }

    fun start(demo: Boolean) {
        if (mode != WalkMode.PREVIEW || plan == null || (!demo && !fromLocation)) return
        step = null
        mode = if (demo) WalkMode.DEMO else WalkMode.LIVE
        session.start(demo)
    }

    fun close() = session.close()
}

/** 只在用户点选位置按钮并授予权限后创建单次定位请求。 */
@Composable
internal fun rememberLocate(onFix: (CampusPoi) -> Unit): () -> Unit {
    val app = LocalContext.current.applicationContext
    var locating by remember { mutableStateOf(false) }
    val fix by rememberUpdatedState(onFix)
    fun explain(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[ACCESS_FINE_LOCATION] == true) locating = true
        else explain("实时导航需要精确位置，仍可手选起点预览步行路线")
    }
    if (locating) {
        DisposableEffect(Unit) {
            var active = true
            val client = AMapLocationClient(app)
            client.setLocationOption(
                AMapLocationClientOption().setOnceLocation(true).setNeedAddress(false).setLocationCacheEnable(false)
            )
            client.setLocationListener { point ->
                if (active) {
                    locating = false
                    if (point.errorCode == 0) {
                        fix(CampusPoi("我的位置", "本次定位", LatLng(point.latitude, point.longitude)))
                    } else explain("定位失败（${point.errorCode}），请检查位置服务")
                }
            }
            client.startLocation()
            onDispose {
                active = false
                client.stopLocation()
                client.onDestroy()
            }
        }
    }
    return {
        if (!locating) {
            if (ContextCompat.checkSelfPermission(app, ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                locating = true
                explain("正在定位…")
            } else request.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
        }
    }
}

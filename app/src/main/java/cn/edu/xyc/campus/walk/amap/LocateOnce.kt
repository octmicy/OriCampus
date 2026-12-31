package cn.edu.xyc.campus.walk.amap

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amap.api.location.AMapLocation
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.location.AMapLocationListener

/** 仅在宿主已取得组合 SDK 隐私同意后组合。 */
@Composable
internal fun rememberLocateOnce(
    onLocated: (point: MapPoint, accuracyMeters: Float) -> Unit,
    onMessage: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val located by rememberUpdatedState(onLocated)
    val message by rememberUpdatedState(onMessage)
    val requests = remember(context, lifecycle) {
        LocateOnceRequests { request ->
            request.start(context, lifecycle, { point, accuracy -> located(point, accuracy) }, { message(it) })
        }
    }
    val permissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        // 不信任回调快照；在前台真正开始时重新检查系统授权。
        requests.permissionResult()
    }
    DisposableEffect(requests) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> requests.resume()
                Lifecycle.Event.ON_PAUSE -> requests.pause()
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> requests.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            requests.stop()
        }
    }
    return {
        requests.click(context.hasLocation()) {
            try {
                permissions.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
            } catch (_: Exception) {
                requests.permissionResult()
            }
        }
    }
}

// 主线程串行处理。系统权限弹窗可导致 PAUSE，只有尚未开始的授权流程能跨过它。
internal class LocateOnceRequests(private val ready: (Request) -> Unit) {
    private enum class Permission { Idle, Asking, Returned, Discard }
    private var permission = Permission.Idle
    private var resumed = false
    private var current: Request? = null

    inner class Request {
        var cleanup: () -> Unit = {}

        fun finish(): Boolean {
            if (current !== this) return false
            current = null
            cleanup()
            return true
        }
    }

    fun click(granted: Boolean, ask: () -> Unit) {
        if (!resumed || current != null || permission == Permission.Asking) return
        // 有授权的新点击不必等旧弹窗；未授权时不叠加第二次申请。
        if (granted) begin() else if (permission == Permission.Idle) {
            permission = Permission.Asking
            ask()
        }
    }

    private fun begin() {
        if (permission != Permission.Discard) permission = Permission.Idle
        ready(Request().also { current = it })
    }

    fun permissionResult() {
        when (permission) {
            Permission.Asking -> if (resumed) begin() else permission = Permission.Returned
            Permission.Discard -> permission = Permission.Idle
            else -> Unit
        }
    }

    fun resume() {
        resumed = true
        if (permission == Permission.Returned) begin()
    }

    fun pause() {
        resumed = false
        current?.finish()
    }

    fun stop() {
        pause()
        // 尚未回来的旧弹窗结果只能消费一次，不能触发下一轮定位。
        if (permission == Permission.Asking) permission = Permission.Discard
        if (permission == Permission.Returned) permission = Permission.Idle
    }
}

private fun Context.granted(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun Context.hasLocation() = granted(ACCESS_FINE_LOCATION) || granted(ACCESS_COARSE_LOCATION)

private fun LocateOnceRequests.Request.start(
    context: Context,
    lifecycle: Lifecycle,
    onLocated: (MapPoint, Float) -> Unit,
    onMessage: (String) -> Unit,
) {
    fun complete(fix: AMapLocation?, failure: String = "定位失败，请重试") {
        if (!finish() || lifecycle.currentState != Lifecycle.State.RESUMED) return
        when {
            !context.hasLocation() -> onMessage("未授权定位，仍可浏览地图")
            fix == null -> onMessage(failure)
            fix.errorCode == AMapLocation.ERROR_CODE_SERVICE_FAIL -> onMessage("定位服务不可用")
            fix.errorCode != AMapLocation.LOCATION_SUCCESS ||
                fix.coordType != AMapLocation.COORD_TYPE_GCJ02 ||
                !validPoint(fix.latitude, fix.longitude) ||
                !fix.accuracy.isFinite() || fix.accuracy < 0f -> onMessage(failure)
            else -> onLocated(MapPoint(fix.latitude, fix.longitude), fix.accuracy)
        }
    }

    if (lifecycle.currentState != Lifecycle.State.RESUMED || !context.hasLocation()) {
        return complete(null)
    }
    val enabled = runCatching {
        context.getSystemService(LocationManager::class.java)?.let {
            LocationManagerCompat.isLocationEnabled(it)
        }
    }.getOrNull()
    if (enabled != true) return complete(null, "请开启系统定位服务")

    val main = Handler(Looper.getMainLooper())
    val listener = AMapLocationListener { fix -> main.post { complete(fix) } }
    runCatching {
        AMapLocationClient.updatePrivacyShow(context, true, true)
        AMapLocationClient.updatePrivacyAgree(context, true)
        val client = AMapLocationClient(context)
        cleanup = {
            main.removeCallbacksAndMessages(null)
            runCatching { client.unRegisterLocationListener(listener) }
            runCatching { client.stopLocation() }
            runCatching { client.onDestroy() }
        }
        client.setLocationOption(AMapLocationClientOption().apply {
            setOnceLocation(true)
            setOffset(true)
            setNeedAddress(false)
            setLocationCacheEnable(false)
        })
        client.setLocationListener(listener)
        main.postDelayed({ complete(null, "定位超时，请重试") }, 12_000L)
        client.startLocation()
    }.onFailure { return complete(null, "定位服务不可用") }
    onMessage(if (context.granted(ACCESS_FINE_LOCATION)) "正在定位…" else "正在获取大致位置…")
}

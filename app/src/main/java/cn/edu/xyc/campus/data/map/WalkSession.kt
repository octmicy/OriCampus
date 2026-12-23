package cn.edu.xyc.campus.data.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.amap.api.maps.AMapException
import com.amap.api.maps.model.LatLng
import com.amap.api.navi.AMapNavi
import com.amap.api.navi.SimpleNaviListener
import com.amap.api.navi.enums.NaviType
import com.amap.api.navi.model.AMapCalcRouteResult
import com.amap.api.navi.model.AMapNaviLocation
import com.amap.api.navi.model.AMapNaviPath
import com.amap.api.navi.model.NaviInfo
import com.amap.api.navi.model.NaviLatLng

// 一组固定起终点的步行导航会话：外层同意隐私后新建，换起终点或退出须先 close 再重建。
internal class WalkSession(
    context: Context,
    private val onPlan: (WalkPlan) -> Unit,
    private val onProgress: (WalkProgress) -> Unit,
    private val onArrive: () -> Unit,
    private val onError: (String) -> Unit,
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var navi: AMapNavi? = null
    private var engineError: String? = null
    private var startPoint: NaviLatLng? = null
    private var endPoint: NaviLatLng? = null
    private var ready = false
    private var asking = false
    private var planned = false
    private var running = false
    private var arrived = false
    private var closed = false
    private var lastInfo: NaviInfo? = null
    private var position: LatLng? = null

    private val timeout = Runnable { if (!closed && !planned) fail("路线规划超时，请检查网络后重试") }

    private val listener = object : SimpleNaviListener() {
        override fun onInitNaviSuccess() {
            ready = true
            request()
        }
        override fun onInitNaviFailure() = fail("导航引擎初始化失败，请检查网络后重试")
        override fun onCalculateRouteSuccess(result: AMapCalcRouteResult) {
            if (closed || arrived || (planned && !running)) return
            asking = false
            main.removeCallbacks(timeout)
            val paths = navi?.naviPaths
            val id = result.routeid?.firstOrNull { paths?.get(it) != null }
            val plan = (id?.let { paths?.get(it) } ?: navi?.naviPath)?.let { toPlan(it) }
                ?: return fail("未获取到有效步行路线")
            planned = true
            ui { onPlan(plan) }
        }
        override fun onCalculateRouteFailure(result: AMapCalcRouteResult) {
            if (closed || arrived || (planned && !running)) return
            fail(result.errorDescription?.takeIf { it.isNotBlank() } ?: "路线规划失败（错误码 ${result.errorCode}）")
        }
        override fun onNaviInfoUpdate(naviInfo: NaviInfo) {
            lastInfo = naviInfo
            publish()
        }
        override fun onLocationChange(location: AMapNaviLocation) {
            location.coord?.let { position = LatLng(it.latitude, it.longitude) }
            publish()
        }
        override fun onUpdateNaviPath() {
            if (closed || arrived || !running) return
            val plan = navi?.naviPath?.let { toPlan(it) } ?: return
            ui { onPlan(plan) }
        }
        override fun onEndEmulatorNavi() = finish()
        override fun onArriveDestination() = finish()
    }

    init {
        navi = try {
            AMapNavi.getInstance(app).also { it.setUseInnerVoice(false) }
        } catch (_: AMapException) {
            engineError = "导航引擎初始化失败，请检查高德 Key 与网络"
            null
        }
        navi?.addAMapNaviListener(listener)
    }

    /** 主线程调用，只规划一次；失败后界面可再次调用重试。 */
    fun plan(from: CampusPoi, to: CampusPoi) {
        if (closed || planned || asking || running || arrived) return
        startPoint = NaviLatLng(from.point.latitude, from.point.longitude)
        endPoint = NaviLatLng(to.point.latitude, to.point.longitude)
        main.removeCallbacks(timeout)
        main.postDelayed(timeout, PLAN_TIMEOUT_MS)
        request()
    }

    /** 主线程调用：demo 只走模拟加速，实走要求外层已授权且精确位置权限已授予。 */
    fun start(demo: Boolean) {
        if (closed || running || arrived) return
        val engine = navi ?: return fail(engineError ?: "导航引擎不可用，请稍后重试")
        if (!planned) return fail("请先规划步行路线")
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION)
        if (!demo && fine != PackageManager.PERMISSION_GRANTED) return fail("未获得精确位置权限，无法开始步行导航")
        if (demo) engine.setEmulatorNaviSpeed(EMULATOR_SPEED)
        running = engine.startNavi(if (demo) NaviType.EMULATOR else NaviType.GPS)
        if (!running) fail("导航启动失败，请稍后重试")
    }

    /** 解绑监听、停止导航并销毁引擎，之后旧回调一律失效。 */
    fun close() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        navi?.let {
            navi = null
            it.removeAMapNaviListener(listener)
            it.stopNavi()
            AMapNavi.destroy()
        }
    }

    private fun request() {
        val engine = navi ?: return fail(engineError ?: "导航引擎不可用，请稍后重试")
        if (closed || planned || asking || running || !ready) return
        val from = startPoint ?: return
        val to = endPoint ?: return
        if (engine.calculateWalkRoute(from, to)) asking = true else fail("路线规划请求未被受理，请稍后重试")
    }

    private fun finish() {
        if (closed || arrived) return
        arrived = true
        navi?.stopNavi()
        ui { onArrive() }
    }

    private fun publish() {
        if (closed || arrived || !running) return
        val info = lastInfo ?: return
        val progress = WalkProgress(
            remaining = info.pathRetainDistance,
            seconds = info.pathRetainTime,
            turnMeters = info.curStepRetainDistance,
            icon = info.iconType,
            road = info.currentRoadName.orEmpty(),
            nextRoad = info.nextRoadName.orEmpty(),
            position = position,
        )
        ui { onProgress(progress) }
    }

    private fun toPlan(path: AMapNaviPath): WalkPlan? {
        val line = path.coordList.orEmpty().map { LatLng(it.latitude, it.longitude) }
        if (line.size < 2) return null
        val steps = path.steps.orEmpty().map { step ->
            WalkStep(
                road = step.links?.firstNotNullOfOrNull { it.roadName?.takeIf { name -> name.isNotBlank() } }.orEmpty(),
                meters = step.length,
                icon = step.iconType,
                point = step.coords?.firstOrNull()?.let { LatLng(it.latitude, it.longitude) } ?: line[step.startIndex.coerceIn(line.indices)],
            )
        }
        return WalkPlan(line = line, steps = steps, meters = path.allLength, seconds = path.allTime)
    }

    private fun fail(text: String) {
        if (closed) return
        ui {
            close()
            onError(text)
        }
    }

    private fun ui(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private companion object {
        const val PLAN_TIMEOUT_MS = 20_000L
        const val EMULATOR_SPEED = 80
    }
}

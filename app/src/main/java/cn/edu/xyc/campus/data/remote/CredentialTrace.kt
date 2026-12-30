package cn.edu.xyc.campus.data.remote

import android.content.Context
import android.os.SystemClock
import android.util.Log
import cn.edu.xyc.campus.BuildConfig
import java.io.File

/**
 * 仅 debug 构建输出的脱敏时延打点。只记录模式、耗时、错误类别，不记录账号、JWT、Cookie、姓名、证件码。
 * 用法：adb logcat -s XycCred:I
 */
object CredentialTrace {
    private const val TAG = "XycCred"
    private var startedAtMono = 0L
    private var traceFile: File? = null

    private fun enabled(): Boolean = BuildConfig.DEBUG
    private fun sinceStart(): Long = SystemClock.elapsedRealtime() - startedAtMono

    fun init(context: Context) {
        if (enabled()) traceFile = File(context.applicationContext.filesDir, "credential_trace.log")
    }

    private fun emit(message: String) {
        if (!enabled()) return
        // 华为真机默认可能过滤 I 级应用日志，W 级可在 logcat 直接观察。
        Log.w(TAG, message)
        runCatching {
            traceFile?.appendText("${SystemClock.elapsedRealtime()} $message\n")
        }
    }

    fun begin(mode: String) {
        if (!enabled()) return
        startedAtMono = SystemClock.elapsedRealtime()
        emit("begin mode=$mode")
    }

    fun markWebStart() {
        emit("web_start at=${sinceStart()}ms")
    }

    fun markWebReady() {
        emit("web_ready at=${sinceStart()}ms")
    }

    fun markNativeFetchStart(refresh: Boolean) {
        emit("native_fetch_start refresh=$refresh at=${sinceStart()}ms")
    }

    fun markNativeReady(refresh: Boolean, durationMs: Long) {
        emit("native_ready refresh=$refresh duration=${durationMs}ms at=${sinceStart()}ms")
    }

    fun markNativeError(kind: String, durationMs: Long) {
        emit("native_error kind=$kind duration=${durationMs}ms at=${sinceStart()}ms")
    }

    fun markFallback(reason: String) {
        emit("fallback reason=$reason at=${sinceStart()}ms")
    }
}

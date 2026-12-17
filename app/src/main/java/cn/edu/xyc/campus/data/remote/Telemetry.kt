package cn.edu.xyc.campus.data.remote

import android.content.Context
import cn.edu.xyc.campus.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 匿名遥测（契约 v2）。
 *
 * 只上报 App 级事件：`app.launch` / `app.background`。
 * **不含任何业务数据**——不碰课程、成绩、学号、天气，也不碰「今天吃什么」的抽取结果。
 *
 * 会话模型（2026-11-03 修正）：
 * - **每进一次前台就是一个新 session**，`app.launch` 永远是该 session 的第一条
 * - `app.background` 收尾，带该次前台停留的秒数
 * - 事件在**创建时**就烙上 session_id，排队补发也不会被后面的会话污染
 */
object Telemetry {

    private const val PREFS = "telemetry"
    private const val KEY_INSTALL = "install_id"
    private const val KEY_CONSENT = "consent_v2"   // 0=没问过 1=允许 2=拒绝
    private const val KEY_LAUNCHED = "launched_once"
    private const val QUEUE_FILE = "telemetry_queue.json"

    private const val MAX_QUEUE = 200
    private const val BATCH = 50
    private const val MAX_ATTEMPTS = 3
    private const val FLUSH_AT = 10

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private class Queued(
        val name: String,
        val ts: Long,
        val sessionId: String,
        val props: JSONObject,
        var attempts: Int = 0,
    )

    private val lock = Any()
    private val queue = ArrayList<Queued>()

    private var appContext: Context? = null
    private var installId: String = ""
    private var appVersion: String = ""
    private var sessionId: String = ""
    private var sessionStart: Long = 0L
    private var inForeground: Boolean = false
    private var keyRejected: Boolean = false
    private var throttledUntil: Long = 0L
    private var flushing: Boolean = false
    private var loaded: Boolean = false

    private val baseUrl: String get() = BuildConfig.TEL_BASE_URL.trim().trimEnd('/')
    private val telKey: String get() = BuildConfig.TEL_KEY.trim()
    private val HEX_ID = Regex("^[a-fA-F0-9]{12,32}$")

    // ───────────────────────── 生命周期 ─────────────────────────

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        appContext = context.applicationContext
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // 旧版本（v1 联调包）可能留下带横线的 UUID，契约要求 12-32 位 hex，不合规就重生成
        val stored = sp.getString(KEY_INSTALL, null)
        installId = if (stored != null && HEX_ID.matches(stored)) {
            stored
        } else {
            newId().also { sp.edit().putString(KEY_INSTALL, it).apply() }
        }
        sessionId = newId()
        sessionStart = System.currentTimeMillis()
        appVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
        loadQueue()
    }

    /** 进前台：开一个新会话，`app.launch` 是该会话的第一条事件 */
    fun onForeground(context: Context) {
        init(context)
        if (!isEnabled(context)) return
        if (inForeground) return   // 同一段前台里重复 onResume（权限框、临时失焦）不重复开会话
        inForeground = true
        sessionId = newId()
        sessionStart = System.currentTimeMillis()

        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val first = !sp.getBoolean(KEY_LAUNCHED, false)
        if (first) sp.edit().putBoolean(KEY_LAUNCHED, true).apply()
        track("app.launch", mapOf("first_launch" to first))
        flush()
    }

    /** 切后台：给当前会话收尾，带这次前台停留的秒数 */
    fun onBackground() {
        val ctx = appContext ?: return
        if (!isEnabled(ctx) || !inForeground) return
        inForeground = false
        val duration = ((System.currentTimeMillis() - sessionStart) / 1000L).coerceAtLeast(0L)
        track("app.background", mapOf("session_duration" to duration))
        flush()
    }

    fun isEnabled(context: Context): Boolean = consent(context) == 1

    /** 是否还没问过（首次启动弹一次说明） */
    fun needsConsent(context: Context): Boolean = consent(context) == 0

    /** 用户明确同意后才开始上报；拒绝会立即清空队列 */
    fun setConsent(context: Context, granted: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_CONSENT, if (granted) 1 else 2).apply()
        if (granted) {
            appContext = context.applicationContext
            init(context)
            if (!inForeground) {
                // 同意时人正停在页面上：直接开一个会话，launch 作为第一条
                inForeground = true
                sessionId = newId()
                sessionStart = System.currentTimeMillis()
                val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val first = !sp.getBoolean(KEY_LAUNCHED, false)
                if (first) sp.edit().putBoolean(KEY_LAUNCHED, true).apply()
                track("app.launch", mapOf("first_launch" to first))
            }
            flush()
        } else {
            inForeground = false
            synchronized(lock) { queue.clear() }
            runCatching { queueFile(context).delete() }
        }
    }

    private fun consent(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_CONSENT, 0)

    // 兼容「我的」页开关的调用名
    fun setEnabled(context: Context, enabled: Boolean) = setConsent(context, enabled)

    // ───────────────────────── 事件 ─────────────────────────

    fun track(name: String, props: Map<String, Any> = emptyMap()) {
        val ctx = appContext ?: return
        if (!isEnabled(ctx)) return
        val obj = JSONObject()
        props.forEach { (k, v) -> obj.put(k, v) }
        // 每条事件都带版本号，看板可直接按 app_version 分组
        if (appVersion.isNotEmpty()) obj.put("app_version", appVersion)
        synchronized(lock) {
            queue.add(Queued(name, System.currentTimeMillis() / 1000, sessionId, obj))
            while (queue.size > MAX_QUEUE) queue.removeAt(0)
        }
        persist()
        if (queue.size >= FLUSH_AT) flush()
    }

    /** 应用宫格 / 首页快捷入口 / 小组件点开某个功能时调用，entry 用稳定英文 key */
    fun entryOpen(entry: String, kind: String, source: String) {
        track(
            "app.entry_open",
            mapOf("entry" to entry, "kind" to kind, "source" to source),
        )
    }

    fun flush() {
        val ctx = appContext ?: return
        if (!isEnabled(ctx) || baseUrl.isEmpty() || telKey.isEmpty() || keyRejected) return
        // 被限流后静默 60s 再来，避免 CGNAT 出口上几个人同时撞 429 时把事件重试耗光
        if (System.currentTimeMillis() < throttledUntil) return
        scope.launch { runFlush() }
    }

    private suspend fun runFlush() {
        synchronized(lock) {
            if (flushing || queue.isEmpty()) return
            flushing = true
        }
        try {
            while (true) {
                // 按发生时间排序再发：离线补发时队列里可能混着不同会话，顺序必须自洽
                val batch = synchronized(lock) { queue.sortedBy { it.ts }.take(BATCH) }
                if (batch.isEmpty()) return
                val payload = JSONObject()
                val arr = JSONArray()
                batch.forEach { q ->
                    arr.put(
                        JSONObject()
                            .put("install_id", installId)
                            .put("session_id", q.sessionId)   // 用事件出生时的会话，不用当前会话
                            .put("event_name", q.name)
                            .put("ts", q.ts)
                            .put("props", q.props),
                    )
                }
                payload.put("events", arr)

                val request = Request.Builder()
                    .url("$baseUrl/v2/events")
                    .header("X-Tel-Key", telKey)
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()

                val code = runCatching { client.newCall(request).execute().use { it.code } }
                    .getOrDefault(-1)
                android.util.Log.d("XycApp", "telemetry flush: ${batch.size} events -> $code")

                when {
                    code == 200 -> {
                        synchronized(lock) { queue.removeAll { q -> batch.any { it === q } } }
                        persist()
                    }

                    code == 401 -> {
                        keyRejected = true
                        return
                    }

                    code == 429 -> {
                        // 限流不是错误：保留队列、不扣重试次数，60s 后再试
                        throttledUntil = System.currentTimeMillis() + 60_000L
                        android.util.Log.w("XycApp", "telemetry throttled (429), retry later")
                        return
                    }

                    else -> {
                        synchronized(lock) {
                            batch.forEach { it.attempts++ }
                            queue.removeAll { it.attempts > MAX_ATTEMPTS }
                        }
                        persist()
                        return
                    }
                }
            }
        } finally {
            synchronized(lock) { flushing = false }
        }
    }

    // ───────────────────────── 持久化 ─────────────────────────

    private fun queueFile(context: Context): File = File(context.filesDir, QUEUE_FILE)

    private fun persist() {
        val ctx = appContext ?: return
        val snapshot = synchronized(lock) { queue.toList() }
        runCatching {
            val arr = JSONArray()
            snapshot.forEach {
                arr.put(
                    JSONObject()
                        .put("n", it.name)
                        .put("t", it.ts)
                        .put("s", it.sessionId)
                        .put("p", it.props)
                        .put("a", it.attempts),
                )
            }
            queueFile(ctx).writeText(arr.toString())
        }
    }

    private fun loadQueue() {
        val ctx = appContext ?: return
        val file = queueFile(ctx)
        if (!file.exists()) return
        runCatching {
            val arr = JSONArray(file.readText())
            synchronized(lock) {
                queue.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    queue.add(
                        Queued(
                            name = o.optString("n"),
                            ts = o.optLong("t"),
                            sessionId = o.optString("s").ifEmpty { sessionId },
                            props = o.optJSONObject("p") ?: JSONObject(),
                            attempts = o.optInt("a"),
                        ),
                    )
                }
            }
        }
    }

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "")
}
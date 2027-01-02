package cn.edu.xyc.campus.data.remote

import android.content.Context
import cn.edu.xyc.campus.BuildConfig
import cn.edu.xyc.campus.data.local.CredStore
import cn.edu.xyc.campus.data.model.ThirdApp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

/**
 * 「图书馆电子证」小组件 → App 的启动事件总线：
 * 小组件点击 → MainActivity（extra）→ request() → AppRoot 收集后弹出应用内 WebView 直达电子证。
 */
object CredentialLauncher {
    const val EXTRA_OPEN_CREDENTIAL = "open_credential"

    /** 图书馆应用在门户 /app/getApplication 返回中的名称（与 AppsScreen 白名单一致） */
    const val LIBRARY_PORTAL_NAME = "我的图书馆"

    /** 电子证 SPA 落地路由（登录链完成后自动跳转） */
    const val LIBRARY_ROUTE = "/credential?from=Home"

    /** 实测验证的官方移动深链：原生登录拿到 CASTGC 后直接走这里，不再经过门户应用列表。 */
    const val LIBRARY_SSO_URL =
        "https://unified-auth.chaoxing.com/login_auth/xyc/init?" +
            "refer=https%3A%2F%2Fmfindxyc.libsp.cn%2Ffind%2Fsso%2Flogin%2Fxyc%2F1%3Fpage%3Dcredential"

    /**
     * 打开电子证的一次性事件（Channel：事件只投递给在场消费者一次，不重放）。
     * 勿改用 StateFlow —— 重放会让每次冷启动都误弹电子证。
     */
    val requests = Channel<CredentialRequest>(Channel.BUFFERED)

    fun request(mode: CredentialRequestMode = CredentialRequestMode.AUTO) {
        requests.trySend(CredentialRequest(mode))
    }

    /**
     * 解析电子证跳转目标：
     * - 未登录时短暂等待自动登录完成（冷启动点小组件的常见场景），超时返回 null 由调用方提示
     * - 原生登录已显式保存 CASTGC 后，只返回固定官方深链；不再依赖 /app/getApplication
     * - 有未过期的 libsp JWT 时附带 nativeAuth，由 CredentialHostDialog 走原生热路径
     */
    suspend fun resolveTarget(
        context: Context,
        mode: CredentialRequestMode = CredentialRequestMode.AUTO,
    ): CredentialTarget? {
        CredentialTrace.begin(mode.name.lowercase())
        // 最多等 5s 自动登录（每 200ms 检查一次门户 token 与 CASTGC）
        var waited = 0L
        while (
            (SessionStore.token.isNullOrEmpty() || SessionStore.castgc.isNullOrEmpty()) &&
            waited < 5_000L
        ) {
            delay(200)
            waited += 200
        }
        if (SessionStore.token.isNullOrEmpty()) return null

        // 极少数旧登录路径可能只让 OkHttp CookieJar 收到了 CASTGC；作为兜底取回并转成显式内存态。
        if (SessionStore.castgc.isNullOrBlank()) {
            SessionStore.castgc = CampusHttp.cookieValue(CampusHttp.PORTAL_HOST, "CASTGC")
        }
        if (SessionStore.castgc.isNullOrBlank()) return null

        var nativeAuth = when (mode) {
            CredentialRequestMode.WEBVIEW -> null
            CredentialRequestMode.NATIVE ->
                CredStore.loadLibraryAuth(SessionStore.account) ?: return null
            CredentialRequestMode.FALLBACK_PROBE -> if (BuildConfig.DEBUG) {
                // 仅 debug 探针：模拟服务端对旧 JWT 返回 data:null，观察自动降级到官方 WebView。
                LibraryAuth("invalid-probe-token", "jwtOpacAuth", System.currentTimeMillis() / 1000L + 3600L)
            } else {
                null
            }
            CredentialRequestMode.AUTO -> CredStore.loadLibraryAuth(SessionStore.account)
        }
        // JWT 约 24h，而门户 token/CASTGC 的登录会话更短。仅在没有可用 JWT、即将走 WebView 引导时，
        // 若上次账密登录已超过 25 分钟则先静默重登换新 CASTGC，避免 24h 后拿着过期票落到登录页。
        if (
            nativeAuth == null &&
            mode != CredentialRequestMode.NATIVE &&
            mode != CredentialRequestMode.FALLBACK_PROBE
        ) {
            val cred = CredStore.load()
            val stalePortal = System.currentTimeMillis() - SessionStore.loginAtWallMs >= 25 * 60_000L
            if (cred != null && stalePortal) {
                when (val r = PortalApi.login(cred.account, cred.password)) {
                    is LoginResult.Success -> {
                        SessionStore.acceptLogin(r, cred.account)
                        if (mode == CredentialRequestMode.AUTO) {
                            nativeAuth = CredStore.loadLibraryAuth(cred.account)
                        }
                    }
                    else -> Unit // 静默刷新失败仍交给官方 WebView，由页面呈现登录/重试
                }
            }
        }
        return CredentialTarget(
            name = "图书馆电子证",
            url = LIBRARY_SSO_URL,
            finalHash = LIBRARY_ROUTE,
            nativeAuth = nativeAuth,
        )
    }
}

/** 电子证跳转目标（应用内 WebView 直达参数） */
data class CredentialTarget(
    val name: String,
    val url: String,
    val finalHash: String? = null,
    val nativeAuth: LibraryAuth? = null,
    // 桌面组件可以在旧弹窗未关闭时再次被点击。主动请求有新身份，重组和回退沿用原身份。
    val openingId: String? = if (finalHash == CredentialLauncher.LIBRARY_ROUTE) java.util.UUID.randomUUID().toString() else null,
)

enum class CredentialRequestMode { AUTO, WEBVIEW, NATIVE, FALLBACK_PROBE }

data class CredentialRequest(val mode: CredentialRequestMode = CredentialRequestMode.AUTO)

/** 按门户 openThirdPage 语义构造跳转地址：hrefType!=5 的应用拼接 ticket 免密登录 */
fun ThirdApp.ticketUrl(): String {
    val sep = if (href.contains("?")) "&" else "?"
    return if (hrefType == 5) href
    else href + sep + "ticket=" + SessionStore.token.orEmpty()
}

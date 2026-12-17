package cn.edu.xyc.campus.ui.screens

import android.os.Handler
import android.webkit.WebView

/** 门户有时落在桌面版首页。用学校的移动端入口完成登录，等待页面自己的路由初始化。 */
internal class LibraryNavigation(
    private val view: WebView,
    private val handler: Handler,
    private val route: String?,
    private val onReady: () -> Unit,
) {
    private var openedMobile = false
    private var finished = false

    fun openMobile() {
        val page = route?.removePrefix("/")?.substringBefore('?') ?: return
        openedMobile = true
        finished = false
        handler.removeCallbacksAndMessages(null)
        view.loadUrl(
            "https://unified-auth.chaoxing.com/login_auth/xyc/init?" +
                "refer=https://mfindxyc.libsp.cn/find/sso/login/xyc/1?page=$page",
        )
    }

    fun onPageFinished(host: String): Boolean {
        if (route == null || host !in setOf("findxyc.libsp.cn", "mfindxyc.libsp.cn")) return false
        if (finished) return true
        handler.removeCallbacksAndMessages(null)
        if (host == "findxyc.libsp.cn" && !openedMobile) {
            openMobile()
        } else {
            checkRoute(0)
        }
        return true
    }

    private fun checkRoute(attempt: Int) {
        handler.postDelayed({
            val current = view.url ?: return@postDelayed
            val target = route ?: return@postDelayed
            view.evaluateJavascript("location.hash.split('?')[0]") { value ->
                if (finished || current != view.url) return@evaluateJavascript
                when {
                    value == "\"#${target.substringBefore('?')}\"" -> {
                        finished = true
                        onReady()
                    }
                    attempt == 2 && !openedMobile -> openMobile()
                    attempt == 3 -> {
                        view.evaluateJavascript("location.hash = '$target'", null)
                        checkRoute(attempt + 1)
                    }
                    attempt < 10 -> checkRoute(attempt + 1)
                    else -> android.widget.Toast.makeText(
                        view.context, "电子证未打开，可从右上角菜单重试", android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }, 600)
    }
}

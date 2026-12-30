package cn.edu.xyc.campus.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.xyc.campus.data.remote.CampusHttp
import cn.edu.xyc.campus.data.remote.CredentialTrace
import cn.edu.xyc.campus.data.remote.LibraryCredentialProtocol
import cn.edu.xyc.campus.data.remote.SessionStore
import cn.edu.xyc.campus.data.local.CredStore
import cn.edu.xyc.campus.ui.components.composeDragScroll
import androidx.compose.runtime.DisposableEffect

/**
 * 应用内打开第三方系统：走门户跳转登录链（Cookie 由 CampusHttp 同步）。
 * finalHash：SPA 登录落地后自动跳目标路由（如图书馆电子证）。
 * 注入带重试——SPA 初始化完成前设置 hash 会被路由重置，故延迟+校验多次。
 * 外壳与 App 品牌统一：渐变顶栏、品牌加载态（网页本体无法主题化）。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun AppWebViewDialog(
    name: String,
    url: String,
    finalHash: String? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var currentHost by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var manualScroll by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val pageBg = MaterialTheme.colorScheme.background

    val webView = remember {
        object : WebView(context) {
            override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN && !manualScroll) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                return super.dispatchTouchEvent(event)
            }
        }.apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = CampusHttp.MOBILE_UA
            // 兼容性修复（成绩等宽表格页面显示不全）：
            // - wideViewPort + overviewMode：按页面 viewport 渲染并自适应屏宽
            // - 混合内容放行：教务老站存在 http 资源，默认阻止会导致内容缺失
            // - 第三方 Cookie 放行：门户 SSO 跨域跳教务域，默认拒绝会丢会话/资源
            // - TEXT_AUTOSIZING：按 viewport 智能调字体，避免固定行高撑破布局
            // - 固定 textZoom=100：系统字体放大时 WebView 文本等比放大易撑破布局
            // - 双指缩放兜底：页面自身超宽时用户可缩放查看
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.layoutAlgorithm = android.webkit.WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
            settings.textZoom = 100
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            setBackgroundColor(AndroidColor.TRANSPARENT)
        }
    }
    val handler = remember { Handler(Looper.getMainLooper()) }

    /** 借阅同步：同源 fetch 借阅列表（jwtOpacAuth 会话）→ 落盘 → 临期通知 */
    fun syncBorrows(view: WebView) {
        view.evaluateJavascript(
            "(function(){try{var h=sessionStorage.getItem('jwtHeader');var hd={};if(h&&sessionStorage.getItem('jwt')){hd[h]=sessionStorage.getItem('jwt')}" +
                "return fetch('/find/loanInfo/loanList',{method:'POST',credentials:'include',headers:Object.assign({'Content-Type':'application/json'},hd),body:JSON.stringify({page:1,rows:50})})" +
                ".then(function(r){return r.text()}).catch(function(e){return 'ERR:'+e.message})}catch(e){return 'CERR:'+e.message}})()",
        ) { v ->
            val text = v?.trim()?.removeSurrounding("\"") ?: return@evaluateJavascript
            if (text.startsWith("ERR") || text.startsWith("CERR")) {
                android.util.Log.d("XycApp", "borrows sync failed: $text")
                return@evaluateJavascript
            }
            cn.edu.xyc.campus.data.local.BorrowStore.save(context, text)
            cn.edu.xyc.campus.data.reminder.BorrowReminder.checkDue(context, text)
        }
    }

    /** 官方 SPA 落地后立即从同源非 HttpOnly cookie 捕获 JWT；只存加密存储，不写日志。 */
    fun captureLibraryAuth(view: WebView) {
        val url = view.url ?: return
        val host = Uri.parse(url).host ?: return
        if (host != "findxyc.libsp.cn" && host != "mfindxyc.libsp.cn") return
        val raw = CookieManager.getInstance().getCookie("https://$host/").orEmpty()
        val auth = LibraryCredentialProtocol.parseLibraryAuthCookies(raw) ?: return
        val account = SessionStore.account
        if (account.isNotBlank()) CredStore.saveLibraryAuth(account, auth)
    }

    /** WebView 的路由先于码图就绪：轮询真实 <img> 的加载状态，只在双码和有效期文案都出现时记时。 */
    fun watchCredentialRendered(view: WebView, attempt: Int = 0) {
        if (attempt > 250) return
        view.evaluateJavascript(
            "(function(){try{var n=0,a=document.images||[];" +
                "for(var i=0;i<a.length;i++){var m=a[i];if(m&&m.naturalWidth>0&&m.naturalHeight>0&&(m.src||'').indexOf('data:image/png;base64,')===0)n++;}" +
                "return n>=2&&!!document.body&&document.body.innerText.indexOf('电子证有效期')>=0;" +
                "}catch(e){return false;}})()",
        ) { value ->
            if (value == "true") {
                CredentialTrace.markWebReady()
            } else {
                view.postDelayed({ watchCredentialRendered(view, attempt + 1) }, 40)
            }
        }
    }

    val library = remember(webView) {
        LibraryNavigation(webView, handler, finalHash) {
            captureLibraryAuth(webView)
            syncBorrows(webView)
            watchCredentialRendered(webView)
        }
    }

    DisposableEffect(webView, library) {
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress = newProgress
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                currentHost = Uri.parse(url.orEmpty()).host.orEmpty()
                handler.removeCallbacksAndMessages(null)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (url == null || url != view.url) return
                val host = Uri.parse(url).host.orEmpty()
                if (library.onPageFinished(host)) return

                // 直接修改视口，重新加载会中断表单和单点登录。
                view.evaluateJavascript(
                    """
                    document.querySelectorAll('meta[name=viewport]').forEach(function(meta) {
                        meta.content = meta.content.replace(/user-scalable\s*=\s*(no|0)/ig, 'user-scalable=yes')
                            .replace(/maximum-scale\s*=\s*[\d.]+/ig, 'maximum-scale=10');
                    });
                    """.trimIndent(), null,
                )
                // 只修复高度确实塌陷的正方页面，保留正常页面的内部滚动区域。
                if (host == CampusHttp.JWXT_HOST) {
                    handler.postDelayed({
                        view.evaluateJavascript(
                            """
                            (function() {
                                var b = document.body, content = document.querySelector('.mui-content');
                                if (!b || !content || (b.offsetHeight && content.offsetHeight)) return;
                                document.documentElement.style.height = b.style.height = content.style.height = 'auto';
                                b.style.overflowY = 'auto';
                                var sc = document.querySelector('.mui-scroll-wrapper');
                                if (sc) sc.style.height = 'auto';
                            })();
                            """.trimIndent(), null,
                        )
                    }, 1200)
                }
            }
        }
        onDispose {
            webView.webViewClient = WebViewClient()
            webView.webChromeClient = null
            handler.removeCallbacksAndMessages(null)
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(Unit) {
        CampusHttp.syncToWebView()
        if (finalHash != null) {
            CredentialTrace.markWebStart()
            // 显式注入唯一必要的 CASTGC，覆盖 CookieJar 未收到或同名 cookie 被覆盖的情况。
            SessionStore.castgc?.takeIf { it.isNotBlank() }?.let {
                CampusHttp.installPortalSsoCookie(it)
            }
        }
        webView.loadUrl(url)
    }

    // 电子证直接关闭，避免返回到中间认证页。
    fun goBackOrClose() {
        if (finalHash == null && webView.canGoBack()) webView.goBack() else onDismiss()
    }

    Dialog(
        onDismissRequest = { goBackOrClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(pageBg),
        ) {
            // 品牌渐变顶栏（与登录页同风格）
            Column(
                Modifier.background(
                    Brush.verticalGradient(listOf(primary, primaryContainer)),
                ),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { goBackOrClose() }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            if (finalHash == null && webView.canGoBack()) "返回上一页" else "关闭",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (currentHost.isNotEmpty()) {
                            Text(
                                currentHost,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                "更多",
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (manualScroll) "恢复原生滚动" else "切换兼容滚动") },
                                onClick = {
                                    menuOpen = false
                                    manualScroll = !manualScroll
                                },
                            )
                            if (finalHash != null) {
                                DropdownMenuItem(
                                    text = { Text("重新打开电子证") },
                                    onClick = {
                                        menuOpen = false
                                        library.openMobile()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("用浏览器打开") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(webView.url ?: url)),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
                if (progress < 100) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f),
                    )
                }
            }

            Box(Modifier.fillMaxSize().then(if (manualScroll) Modifier.composeDragScroll(webView) else Modifier)) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize(),
                )
                // 品牌加载态：首屏较慢时展示（进度过半后淡出交给网页自身）
                if (progress < 25) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(pageBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            cn.edu.xyc.campus.ui.components.ThemeImage(
                                key = "login_logo",
                                resId = cn.edu.xyc.campus.R.drawable.ic_launcher_foreground,
                                modifier = Modifier.size(88.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            CircularProgressIndicator(Modifier.size(24.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

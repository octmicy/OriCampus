package cn.edu.xyc.campus.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.webkit.GeolocationPermissions
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import cn.edu.xyc.campus.data.remote.CampusHttp
import cn.edu.xyc.campus.ui.components.composeDragScroll
import cn.edu.xyc.campus.data.remote.SessionStore
import java.io.File
import kotlin.math.roundToInt

/** 学工系统移动版（SPA hash 路由，从 app.js 逆向） */
// 用 https：学工站点支持，且 WebView 只在安全来源下放行 geolocation（http 会被静默拒绝）
private const val XG_BASE = "https://ssxt.xyc.edu.cn/webApp/xuegong/index.html"
private const val XG_LOGIN_PREFIX = "https://ssxt.xyc.edu.cn/wiseduIndex.jsp?ticket="
private const val XG_HOME_MARK = "https://ssxt.xyc.edu.cn/webApp/xuegong/index.html"
private const val ROUTE_APPLY = "#/qingjia/qj_s_add" // 请假申请表单
private const val ROUTE_RECORD = "#/qingjia/qj_s_index" // 我的请假记录

/**
 * 学工 SPA 的滚动修复。
 *
 * 这类微学位/正方系移动端页面在 WebView 里有两个老毛病：
 * 1. `body` 高度塌陷成 0（或等于视口高），文档 scrollHeight == innerHeight → 整页滚不动；
 * 2. 真正的表单容器（.mui-content / .page-content …）被 `overflow:hidden` 裁掉，
 *    内容比容器高但没有任何滚动条 —— 请假表单的「上传材料」「获取定位」就在裁掉的部分里。
 *
 * 脚本只在**实测发现内容被裁**时动手，正常页面不动，避免出现双层滚动。
 */
private const val SCROLL_FIX_JS = """
(function(){
  try{
    var de=document.documentElement, b=document.body, vh=window.innerHeight;
    // ① body 高度塌陷
    if(b && b.getBoundingClientRect().height === 0){
      de.style.height='auto'; b.style.height='auto'; b.style.overflowY='auto';
    }
    // ② html/body 锁死滚动但内容确实溢出
    [de,b].forEach(function(el){
      if(!el) return;
      var cs=getComputedStyle(el);
      if(el.scrollHeight > el.clientHeight + 8 &&
         cs.overflowY !== 'auto' && cs.overflowY !== 'scroll'){
        el.style.overflowY='auto';
        el.style.webkitOverflowScrolling='touch';
      }
    });
    // ③ 常见表单容器：被裁就打开内部滚动
    var fixed=0;
    ['#app','.app','.container','.content','.page-content','.mui-content',
     '.mui-scroll-wrapper','.weui-page__bd','.van-tab__panel','.am-list-body']
      .forEach(function(sel){
        try{
          document.querySelectorAll(sel).forEach(function(el){
            var cs=getComputedStyle(el);
            if(el.scrollHeight > el.clientHeight + 8 &&
               (cs.overflowY === 'hidden' || cs.overflowY === 'clip')){
              el.style.overflowY='auto';
              el.style.webkitOverflowScrolling='touch';
              fixed++;
            }
          });
        }catch(e){}
      });
    return 'ok:' + de.scrollHeight + '/' + vh + ' fixed:' + fixed;
  }catch(e){ return 'err:' + e.message; }
})()
"""

/**
 * 取整页真实高度（「整页」模式的兜底用）。
 * 取顶层块的最大 scrollHeight —— 被裁容器的 scrollHeight 才是它真正的内容高度。
 */
private const val PAGE_HEIGHT_JS = """
(function(){
  try{
    var h = window.innerHeight, de=document.documentElement, b=document.body;
    if(de) h = Math.max(h, de.scrollHeight);
    if(b){
      h = Math.max(h, b.scrollHeight);
      for(var i=0;i<b.children.length;i++){
        var el=b.children[i];
        h = Math.max(h, el.scrollHeight, el.offsetHeight);
      }
    }
    return Math.round(h);
  }catch(e){ return 0; }
})()
"""

/**
 * 请假申请：WebView 走完整学工登录链（wiseduIndex.jsp?ticket=门户token
 * → casLogin.jsp 种会话 → 落地学工首页），随后跳转请假表单。
 * 直接加载 SPA 页面是"伪登录"——学工的登录态由 casLogin 环节建立。
 *
 * 表单里的三个坑在本页补齐：
 * ① 页面滚不动 → [SCROLL_FIX_JS] 打开被裁容器 + Compose 侧拖动驱动 webView.scrollBy，
 *    另配「整页」模式兜底；
 * ② 上传材料（拍照/相册）→ onShowFileChooser + FileProvider 相机链；
 * ③ 获取定位 → onGeolocationPermissionsShowPrompt + 运行时权限。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LeaveScreen() {
    val context = LocalContext.current
    val density = LocalDensity.current
    var mode by rememberSaveable { mutableStateOf("apply") }
    var loginDone by remember { mutableStateOf(false) }
    var loginFailed by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }

    // 「整页」模式：把 WebView 撑到内容真实高度，外层用 Compose 滚动。
    // 只在页面自身死活滚不动时用，兜底保证提交按钮一定够得着。
    var fitMode by rememberSaveable { mutableStateOf(false) }
    var fitHeightPx by remember { mutableIntStateOf(0) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.userAgentString = CampusHttp.MOBILE_UA
            // 页面是 http，且表单可能引用 http 资源，不拦混合内容
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            // 允许双指缩放：万一排版过高，缩小也能把提交按钮按到
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = false
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            // 定位（学工表单的「获取定位」依赖它）
            settings.setGeolocationEnabled(true)
            isVerticalScrollBarEnabled = true
        }
    }

    // ---- ② 上传材料：拍照 / 相册 / 文件 ----
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun newCameraUri(): Uri? = runCatching {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "leave_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val cb = fileCallback
        fileCallback = null
        if (cb == null) return@rememberLauncherForActivityResult
        val data = result.data
        val uris = when {
            data == null -> {
                // 相机回传：没有 data，文件写在 cameraUri
                if (result.resultCode == android.app.Activity.RESULT_OK && cameraUri != null) {
                    arrayOf(cameraUri!!)
                } else {
                    null
                }
            }
            data.clipData != null -> {
                val n = data.clipData!!.itemCount
                Array(n) { i -> data.clipData!!.getItemAt(i).uri }
            }
            data.data != null -> arrayOf(data.data!!)
            result.resultCode == android.app.Activity.RESULT_OK && cameraUri != null ->
                arrayOf(cameraUri!!)
            else -> null
        }
        cameraUri = null
        cb.onReceiveValue(uris)
    }

    fun launchChooser(params: WebChromeClient.FileChooserParams?) {
        val accepts = params?.acceptTypes?.filter { it.isNotBlank() }.orEmpty()
        val allowImage = accepts.isEmpty() || accepts.any {
            it == "*/*" || it.startsWith("image/")
        }
        val content = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (accepts.size == 1) accepts[0] else "*/*"
            if (accepts.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, accepts.toTypedArray())
            if (params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        val camera = if (allowImage) {
            newCameraUri()?.let { uri ->
                cameraUri = uri
                Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(MediaStore.EXTRA_OUTPUT, uri)
                    addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        } else {
            null
        }
        val chooser = Intent.createChooser(content, "选择材料").apply {
            if (camera != null) putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(camera))
        }
        runCatching { fileLauncher.launch(chooser) }.onFailure {
            fileCallback = null
            cameraUri = null
            Toast.makeText(context, "没有可用的文件选择器", Toast.LENGTH_SHORT).show()
        }
    }

    // ---- ③ 获取定位：运行时权限 + WebView 回调 ----
    var geoPending by remember {
        mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null)
    }
    val geoPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        val pending = geoPending
        geoPending = null
        val ok = granted.values.any { it }
        pending?.second?.invoke(pending.first, ok, false)
        if (!ok) {
            Toast.makeText(context, "未授予定位权限，无法获取当前位置", Toast.LENGTH_SHORT).show()
        }
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            progress = newProgress
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?,
        ): Boolean {
            fileCallback?.onReceiveValue(null)
            fileCallback = filePathCallback
            launchChooser(fileChooserParams)
            return true
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?,
        ) {
            if (origin == null || callback == null) return
            if (hasLocationPermission()) {
                callback.invoke(origin, true, false)
            } else {
                geoPending = origin to callback
                geoPermission.launch(
                    arrayOf(
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
        }
    }

    fun currentUrl(): String = XG_BASE + (if (mode == "apply") ROUTE_APPLY else ROUTE_RECORD)

    /** 页面加载完 / 路由切换后都跑一遍布局修复（延迟到 SPA 自己渲染完） */
    fun applyScrollFix(delayMs: Long = 900) {
        webView.postDelayed({
            runCatching {
                webView.evaluateJavascript(SCROLL_FIX_JS) { v ->
                    android.util.Log.d("XycApp", "leave scroll fix: $v")
                }
            }
        }, delayMs)
    }

    // 登录链落地学工首页后，跳到目标请假路由
    webView.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            url ?: return
            if (!loginDone && url.startsWith(XG_HOME_MARK)) {
                loginDone = true
                val route = if (mode == "apply") ROUTE_APPLY else ROUTE_RECORD
                view.evaluateJavascript(
                    "window.location.hash = '${route.removePrefix("#")}';",
                    null,
                )
            }
            // 学工弹出自身登录页 = 门户会话失效
            if (loginDone && url.contains("login", ignoreCase = true)) {
                loginFailed = true
            }
            applyScrollFix()
        }
    }

    // 进入本页：先同步门户 Cookie，再走完整登录链（casLogin 会给 ssxt 种会话）
    LaunchedEffect(Unit) {
        CampusHttp.syncToWebView()
        val ticket = SessionStore.token
        if (ticket.isNullOrEmpty()) {
            loginFailed = true
        } else {
            webView.loadUrl(XG_LOGIN_PREFIX + ticket)
        }
    }

    // 切换模式：登录完成后在 SPA 内改 hash，不整页刷新
    LaunchedEffect(mode) {
        if (!loginDone) return@LaunchedEffect
        val route = if (mode == "apply") ROUTE_APPLY else ROUTE_RECORD
        webView.evaluateJavascript(
            "if (location.hash != '$route') window.location.hash = '$route';",
            null,
        )
        applyScrollFix(1200)
    }

    // 「整页」模式：先问页面要真实高度，再让外层 Compose 滚动
    LaunchedEffect(fitMode) {
        if (!fitMode) {
            fitHeightPx = 0
        } else {
            webView.evaluateJavascript(PAGE_HEIGHT_JS) { v ->
                val h = v?.trim()?.removeSurrounding("\"")?.toFloatOrNull()?.toInt() ?: 0
                fitHeightPx = if (h > 0) h else 0
                if (h <= 0) {
                    Toast.makeText(context, "没取到页面高度，请先刷新一次", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Text("请假申请", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            // 整页模式开关：页面自身滚不动时，摊平成一整页交给外层滚动
            IconButton(onClick = {
                fitMode = !fitMode
                if (!fitMode) applyScrollFix(200)
            }) {
                Icon(
                    Icons.Rounded.SwapVert,
                    if (fitMode) "恢复页面滚动" else "整页显示",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl())))
                    }
                },
            ) { Icon(Icons.Rounded.OpenInBrowser, "浏览器打开") }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            FilterChip(
                selected = mode == "apply",
                onClick = { mode = "apply" },
                label = { Text("请假申请") },
            )
            FilterChip(
                selected = mode == "record",
                onClick = { mode = "record" },
                label = { Text("请假记录") },
            )
        }
        Text(
            if (mode == "apply") "填写请假事由与时间、上传材料并获取定位后提交，销假也在本页操作"
            else "查看已提交的请假单与审批状态",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (!loginFailed && progress < 100) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }
        Box(Modifier.weight(1f)) {
            if (loginFailed) {
                ErrorPane(
                    "学工系统登录失败，通常是门户会话过期。可重试，或退出 App 重新登录门户。",
                    onRetry = {
                        val ticket = SessionStore.token
                        if (ticket.isNullOrEmpty()) {
                            Toast.makeText(context, "请先退出 App 重新登录门户", Toast.LENGTH_SHORT).show()
                        } else {
                            loginFailed = false
                            loginDone = false
                            progress = 0
                            fitMode = false
                            CampusHttp.syncToWebView()
                            webView.loadUrl(XG_LOGIN_PREFIX + ticket)
                        }
                    },
                )
            } else {
                // 单个 AndroidView 承载 WebView（不要按模式换调用点，
                // 否则同一个 WebView 会在两个父容器间搬运，容易 "already has a parent"）
                val scrollState = rememberScrollState()
                // Compose 侧拖动驱动：实测 WebView 只收到 DOWN 紧接着 CANCEL（一个 MOVE 都收不到），
                // 但网页自身可滚（scrollHeight > innerHeight，window.scrollTo 生效），
                // 所以自己算位移去 webView.scrollBy，不依赖原生 MOVE 派发。
                val dragScroll = Modifier.composeDragScroll(webView)
                Column(
                    Modifier
                        .fillMaxSize()
                        .then(if (fitMode) Modifier.verticalScroll(scrollState) else Modifier)
                        .then(if (fitMode) Modifier else dragScroll),
                ) {
                    AndroidView(
                        factory = { webView },
                        modifier = if (fitMode && fitHeightPx > 0) {
                            Modifier
                                .fillMaxWidth()
                                .height(with(density) { fitHeightPx.toDp() })
                        } else {
                            Modifier.fillMaxSize()
                        },
                    )
                }
            }
        }
    }
}

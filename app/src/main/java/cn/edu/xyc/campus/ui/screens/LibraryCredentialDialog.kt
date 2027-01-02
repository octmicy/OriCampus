package cn.edu.xyc.campus.ui.screens

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import cn.edu.xyc.campus.data.local.BorrowStore
import cn.edu.xyc.campus.data.reminder.BorrowReminder
import cn.edu.xyc.campus.data.remote.CredentialSnapshot
import cn.edu.xyc.campus.data.remote.CredentialTrace
import cn.edu.xyc.campus.data.remote.LibraryApi
import cn.edu.xyc.campus.data.remote.LibraryAuth
import cn.edu.xyc.campus.data.remote.LibraryAuthInvalidException
import cn.edu.xyc.campus.data.remote.LibraryCredentialProtocol
import cn.edu.xyc.campus.data.remote.LibrarySchemaException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 原生热路径：只在这一个 Composable 存活且前台可见时运行一个取码循环。
 * - 55s 发起替换，旧码保留到新码已解码并原子替换；
 * - 到 60s 仍无新码则先清掉旧码，绝不把过期图继续展示成有效码；
 * - 后台（ON_STOP）停止循环，回前台按码龄决定直接显示或先遮旧码再刷新；
 * - LibraryApi 的 Mutex 进一步保证进程内不会并发取码。
 */
@Composable
internal fun LibraryCredentialDialog(
    auth: LibraryAuth,
    onDismiss: () -> Unit,
    onCredentialShown: () -> Unit,
    studyReceipt: @Composable () -> Unit,
    onFallback: (invalidateAuth: Boolean, reason: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var lifecycleState by remember(lifecycle) { mutableStateOf(lifecycle.currentState) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> lifecycleState = lifecycle.currentState }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    var snapshot by remember(auth) { mutableStateOf<CredentialSnapshot?>(null) }
    var errorMessage by remember(auth) { mutableStateOf<String?>(null) }
    var retryNonce by remember(auth) { mutableIntStateOf(0) }
    var tick by remember(auth) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var loansSynced by remember(auth) { mutableStateOf(false) }

    LaunchedEffect(auth, lifecycleState, retryNonce) {
        if (!lifecycleState.isAtLeast(Lifecycle.State.STARTED)) return@LaunchedEffect
        var consecutiveNetworkFailures = 0
        while (currentCoroutineContext().isActive) {
            var current = snapshot
            val now = SystemClock.elapsedRealtime()
            if (
                current != null &&
                now - current.fetchedAtMonoMs >= LibraryCredentialProtocol.CODE_VALID_MS
            ) {
                // 旧码已到有效期：先隐藏，再等待新图，不能继续展示为有效。
                snapshot = null
                current = null
            }
            val age = current?.let { now - it.fetchedAtMonoMs }
            val refreshDue = current == null ||
                age!! >= LibraryCredentialProtocol.CODE_REFRESH_AFTER_MS
            if (!refreshDue) {
                delay((LibraryCredentialProtocol.CODE_REFRESH_AFTER_MS - age!!).coerceAtLeast(25L))
                continue
            }

            val isRefresh = current != null
            errorMessage = null
            CredentialTrace.markNativeFetchStart(isRefresh)
            val started = SystemClock.elapsedRealtime()
            try {
                val fresh = LibraryApi.fetchCredential(auth)
                snapshot = fresh
                errorMessage = null
                consecutiveNetworkFailures = 0
                // 等下一帧把新位图交给 Compose 后再打点，避免只测到网络而漏掉首帧绘制。
                withFrameNanos { }
                val duration = SystemClock.elapsedRealtime() - started
                CredentialTrace.markNativeReady(isRefresh, duration)
                if (!loansSynced) {
                    loansSynced = true
                    scope.launch { syncLoansQuietly(context, auth) }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                val duration = SystemClock.elapsedRealtime() - started
                val invalid = t is LibraryAuthInvalidException || t is LibrarySchemaException
                val kind = if (invalid) t.javaClass.simpleName else "network"
                CredentialTrace.markNativeError(kind, duration)
                if (invalid) {
                    // data:null / 业务拒绝 / 接口结构变化：清 JWT，交给官方页面重新换票。
                    onFallback(true, kind)
                    return@LaunchedEffect
                }

                val stillUsable = snapshot?.let {
                    SystemClock.elapsedRealtime() - it.fetchedAtMonoMs <
                        LibraryCredentialProtocol.CODE_VALID_MS
                } == true
                if (stillUsable) {
                    // 刷新失败但旧码仍在 60s 有效窗口内：保留旧码，短暂退避后重试。
                    consecutiveNetworkFailures += 1
                    delay(if (consecutiveNetworkFailures >= 2) 1_500L else 1_000L)
                    continue
                }
                snapshot = null
                errorMessage = "电子证暂时没有刷新成功，请检查网络后重试。"
                return@LaunchedEffect
            }
        }
    }

    LaunchedEffect(snapshot, lifecycleState) {
        if (snapshot == null || !lifecycleState.isAtLeast(Lifecycle.State.STARTED)) {
            return@LaunchedEffect
        }
        if (lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
            withFrameNanos { }
            val visible = snapshot
            if (visible != null && SystemClock.elapsedRealtime() - visible.fetchedAtMonoMs < LibraryCredentialProtocol.CODE_VALID_MS) {
                onCredentialShown()
            }
        }
        while (currentCoroutineContext().isActive) {
            tick = SystemClock.elapsedRealtime()
            delay(500)
        }
    }

    val remainingSec = snapshot?.let { current ->
        val left = LibraryCredentialProtocol.CODE_VALID_MS -
            (tick - current.fetchedAtMonoMs)
        (left.coerceAtLeast(0L) / 1000L).toInt()
    } ?: 0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(Modifier.fillMaxSize()) {
                NativeHeader(onDismiss)
                when {
                    snapshot != null -> NativeCredentialReady(
                        snapshot = snapshot!!,
                        remainingSec = remainingSec,
                        studyReceipt = studyReceipt,
                    )
                    errorMessage != null -> NativeCredentialError(
                        message = errorMessage!!,
                        onRetry = { retryNonce += 1 },
                        onUseWeb = { onFallback(false, "user_choose_web") },
                    )
                    else -> NativeCredentialLoading()
                }
            }
        }
    }
}

@Composable
private fun NativeHeader(onDismiss: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(primary, primaryContainer)))
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onDismiss) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "关闭",
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Column(Modifier.padding(start = 4.dp)) {
            Text(
                "图书馆电子证",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Text(
                "极速模式 · 自动刷新",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
            )
        }
    }
}

@Composable
private fun NativeCredentialLoading() {
    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(Modifier.size(34.dp))
            Spacer(Modifier.height(16.dp))
            Text("正在生成电子证…", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "直接连接图书馆服务，通常约 1 秒内完成",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NativeCredentialError(
    message: String,
    onRetry: () -> Unit,
    onUseWeb: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "暂未取到电子证",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onRetry) { Text("重试") }
                OutlinedButton(onClick = onUseWeb) { Text("使用官方页面") }
            }
        }
    }
}

@Composable
private fun NativeCredentialReady(
    snapshot: CredentialSnapshot,
    remainingSec: Int,
    studyReceipt: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (snapshot.name.isNotBlank()) {
                Text(
                    snapshot.name,
                    color = Color(0xFF172033),
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
            }

            Image(
                bitmap = snapshot.odBitmap.asImageBitmap(),
                contentDescription = "动态条形码",
                contentScale = ContentScale.FillWidth,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(snapshot.odBitmap.width.toFloat() / snapshot.odBitmap.height),
            )

            Spacer(Modifier.height(18.dp))
            Image(
                bitmap = snapshot.qrBitmap.asImageBitmap(),
                contentDescription = "动态二维码",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(230.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "电子证有效期为 1 分钟，超时自动刷新",
                color = Color(0xFF45536B),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            val urgent = remainingSec <= 10
            Text(
                "约 $remainingSec 秒后刷新",
                color = if (urgent) Color(0xFFB45309) else Color(0xFF2456A6),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "动态码每次刷新都会变化，请直接出示当前页面",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        studyReceipt()
    }
}

/** 原生热路径下也刷新借阅数据；接口失败只忽略，不影响二维码。 */
private suspend fun syncLoansQuietly(context: Context, auth: LibraryAuth) {
    val raw = LibraryApi.fetchLoans(auth).getOrNull() ?: return
    withContext(Dispatchers.IO) { BorrowStore.save(context, raw) }
    BorrowReminder.checkDue(context, raw)
}

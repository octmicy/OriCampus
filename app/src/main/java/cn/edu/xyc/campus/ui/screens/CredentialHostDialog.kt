package cn.edu.xyc.campus.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import cn.edu.xyc.campus.data.local.CredStore
import cn.edu.xyc.campus.data.remote.CredentialTarget
import cn.edu.xyc.campus.data.remote.CredentialTrace

/**
 * 电子证唯一出口：同一时刻只显示原生界面或官方 WebView 之一，避免两个刷新者互相顶码。
 * - 有本地有效 JWT：原生取码；
 * - 无 JWT：官方深链 WebView，落地后捕获新 JWT 供下次使用；
 * - 原生鉴权/结构异常：清掉 JWT 并自动降级官方 WebView；网络暂时失败可在原生界面重试。
 */
@Composable
internal fun CredentialHostDialog(
    target: CredentialTarget,
    onDismiss: () -> Unit,
) {
    val auth = target.nativeAuth
    var webMode by remember(target.url, auth?.jwt, auth?.expiresAtSec) {
        mutableStateOf(auth == null)
    }

    if (webMode) {
        AppWebViewDialog(
            name = target.name,
            url = target.url,
            finalHash = target.finalHash,
            onDismiss = onDismiss,
        )
    } else if (auth != null) {
        LibraryCredentialDialog(
            auth = auth,
            onDismiss = onDismiss,
            onFallback = { invalidateAuth, reason ->
                if (invalidateAuth) CredStore.clearLibraryAuth()
                CredentialTrace.markFallback(reason)
                webMode = true
            },
        )
    }
}

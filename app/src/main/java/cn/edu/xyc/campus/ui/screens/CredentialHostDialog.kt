package cn.edu.xyc.campus.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import cn.edu.xyc.campus.data.local.CredStore
import cn.edu.xyc.campus.data.remote.CredentialLauncher
import cn.edu.xyc.campus.data.remote.CredentialTarget
import cn.edu.xyc.campus.data.remote.CredentialTrace
import cn.edu.xyc.campus.data.remote.SessionStore
import cn.edu.xyc.campus.study.StudyNotice
import cn.edu.xyc.campus.study.StudyOpening
import cn.edu.xyc.campus.study.feedback
import cn.edu.xyc.campus.ui.study.StudyDialog
import cn.edu.xyc.campus.ui.study.StudyReceipt
import cn.edu.xyc.campus.ui.study.rememberStudyStore
import kotlinx.coroutines.launch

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
) = key(target.openingId) {
    val auth = target.nativeAuth
    var webMode by remember(target.url, auth?.jwt, auth?.expiresAtSec) {
        mutableStateOf(auth == null)
    }

    // 同一宿主也承载普通门户应用；只为用户主动打开的电子证创建一次记录机会。
    val library = target.finalHash == CredentialLauncher.LIBRARY_ROUTE
    val account = remember(target) { if (library) SessionStore.account else "" }
    val store = rememberStudyStore(account)
    val opening = remember(target.openingId, store) {
        if (store != null && target.openingId != null) StudyOpening(store, target.openingId) else null
    }
    val scope = rememberCoroutineScope()
    var message by remember(opening) { mutableStateOf<String?>(null) }
    var notice by remember(opening) { mutableStateOf<StudyNotice?>(null) }
    var showStudy by remember(opening) { mutableStateOf(false) }
    val shown: () -> Unit = {
        if (account == SessionStore.account) {
            // 先把保存交给应用级写入者；弹窗关闭时可以丢弃回执，但不能取消保存。
            opening?.shown(System.currentTimeMillis())?.let { submitted ->
                scope.launch {
                    val result = submitted.await()
                    notice = result?.notice
                    message = result.feedback()
                }
            }
        }
    }
    if (webMode) {
        AppWebViewDialog(
            name = target.name,
            url = target.url,
            finalHash = target.finalHash,
            onCredentialShown = if (library) shown else null,
            onDismiss = onDismiss,
        )
    } else if (auth != null) {
        LibraryCredentialDialog(
            auth = auth,
            onDismiss = onDismiss,
            onCredentialShown = shown,
            studyReceipt = {
                message?.let { text ->
                    StudyReceipt(text, notice) { showStudy = true }
                }
            },
            onFallback = { invalidateAuth, reason ->
                if (invalidateAuth) CredStore.clearLibraryAuth()
                CredentialTrace.markFallback(reason)
                webMode = true
            },
        )
    }
    if (showStudy) {
        StudyDialog(focusPending = notice == StudyNotice.MERGED) {
            showStudy = false
            message = null // 用户可能在详情中撤销了刚才的结算。
        }
    }
}

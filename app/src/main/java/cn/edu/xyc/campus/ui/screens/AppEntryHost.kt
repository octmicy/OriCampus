package cn.edu.xyc.campus.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.xyc.campus.data.local.ScheduleCache
import cn.edu.xyc.campus.data.remote.CredentialLauncher
import cn.edu.xyc.campus.data.remote.CredentialTarget
import cn.edu.xyc.campus.data.remote.PortalApi
import cn.edu.xyc.campus.data.remote.Telemetry
import cn.edu.xyc.campus.ui.AppDestination
import cn.edu.xyc.campus.ui.AppEntry
import cn.edu.xyc.campus.ui.study.StudyDialog

/** 只在用户点击时调用；学习足迹和原有的首页计时卡不发送事件。 */
internal fun AppEntry.trackOpen(source: String) {
    destination.telemetryKind?.let { Telemetry.entryOpen(entry = key, kind = it, source = source) }
}

/** 从哪个页面打开就由哪个页面承载，关闭后不改变底栏和滚动位置。 */
@Composable
internal fun AppEntryHost(entry: AppEntry?, onOpenLeave: () -> Unit = {}, onDismiss: () -> Unit) {
    if (entry == null) return
    key(entry.key) {
        when (entry.destination) {
            AppDestination.LEAVE -> LaunchedEffect(Unit) {
                onDismiss()
                onOpenLeave()
            }
            AppDestination.STUDY -> StudyDialog(onDismiss = onDismiss)
            AppDestination.ZONGCE -> ZongceScreen(onDismiss = onDismiss)
            AppDestination.GRADES -> Dialog(onDismissRequest = onDismiss,
                properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    GradeScreen(onDismiss = onDismiss)
                }
            }
            AppDestination.FOOD -> Dialog(onDismissRequest = onDismiss,
                properties = DialogProperties(usePlatformDefaultWidth = false)) {
                FoodPickerScreen(onDismiss = onDismiss)
            }
            AppDestination.LIBRARY, AppDestination.PORTAL -> WebEntry(entry, onDismiss)
        }
    }
}

@Composable
private fun WebEntry(entry: AppEntry, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var target by remember { mutableStateOf<CredentialTarget?>(null) }
    LaunchedEffect(entry) {
        val resolved = entry.resolveWeb(
            cached = ScheduleCache.applications["APPS"].orEmpty(),
            library = { CredentialLauncher.resolveTarget(context) },
            refresh = {
                PortalApi.getApplications().getOrNull()?.also { ScheduleCache.applications["APPS"] = it }
            },
        )
        if (resolved == null) {
            onDismiss()
            Toast.makeText(context, "暂无法打开，请稍后再试", Toast.LENGTH_SHORT).show()
        } else {
            target = resolved
        }
    }
    target?.let { CredentialHostDialog(target = it, onDismiss = onDismiss) }
}

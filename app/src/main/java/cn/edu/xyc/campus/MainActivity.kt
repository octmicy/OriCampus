package cn.edu.xyc.campus

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.lifecycleScope
import cn.edu.xyc.campus.data.local.CredStore
import cn.edu.xyc.campus.data.local.CrashLog
import cn.edu.xyc.campus.data.local.CustomCourseStore
import cn.edu.xyc.campus.data.local.ScheduleCache
import cn.edu.xyc.campus.data.local.ThemeStore
import cn.edu.xyc.campus.data.remote.CredentialLauncher
import cn.edu.xyc.campus.data.remote.CredentialRequestMode
import cn.edu.xyc.campus.data.remote.CredentialTrace
import cn.edu.xyc.campus.data.remote.Telemetry
import cn.edu.xyc.campus.ui.AppRoot
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.TabRequests
import cn.edu.xyc.campus.ui.theme.ThemeModeStore
import cn.edu.xyc.campus.ui.theme.XycCampusTheme
import cn.edu.xyc.campus.widget.TodayWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            // debug 构建允许 chrome://inspect 远程调试 WebView（排障用，release 不启用）
            android.webkit.WebView.setWebContentsDebuggingEnabled(true)
        }
        CredStore.init(this)
        Telemetry.init(this) // 匿名遥测：只上报启动/后台，不含业务数据；「我的」可关
        CrashLog.install(this) // 全局崩溃处理器：未捕获异常落盘本地（不上传），下次启动提示附带反馈
        CredentialTrace.init(this) // debug 构建的脱敏时延打点，release 不写文件
        CustomCourseStore.init(this)
        ThemeStore.init(this)
        ScheduleCache.init(this)
        Motion.refresh(this) // 动效开关：系统「移除动画」/ 用户手动关闭都在这里落地
        if (cn.edu.xyc.campus.data.reminder.ClassReminderManager.isEnabled(this)) {
            cn.edu.xyc.campus.data.reminder.ClassReminderManager.plan(this)
        }
        enableEdgeToEdge()
        // 打开 App 即重渲染小组件（读磁盘缓存，覆盖跨天/静默登录后的数据翻转）
        lifecycleScope.launch {
            runCatching { TodayWidget().updateAll(this@MainActivity) }
        }
        handleCredentialIntent(intent)
        handleScheduleIntent(intent)
        setContent {
            XycCampusTheme {
                // 全局默认内容色：没显式指定颜色的 Text/Icon 跟随主题，
                // 否则 Compose 的 LocalContentColor 默认是纯黑，深色主题下会看不见
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                ) {
                    AppRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTop 复用已开实例：小组件点击走这里触发电子证直达 / 切课表
        handleCredentialIntent(intent)
        handleScheduleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        Motion.refresh(this)
        Telemetry.onForeground(this)
    }

    override fun onStop() {
        Telemetry.onBackground()
        super.onStop()
    }

    private fun handleCredentialIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(CredentialLauncher.EXTRA_OPEN_CREDENTIAL, false) == true) {
            // 一次性消费：立即移除标记，防止系统重放任务 baseIntent（最近任务/桌面恢复）时重复直达电子证
            intent.removeExtra(CredentialLauncher.EXTRA_OPEN_CREDENTIAL)
            val probe = if (BuildConfig.DEBUG) {
                intent.getStringExtra(EXTRA_CREDENTIAL_PROBE)
            } else {
                null
            }
            intent.removeExtra(EXTRA_CREDENTIAL_PROBE)
            val mode = when (probe) {
                "webview" -> CredentialRequestMode.WEBVIEW
                "native" -> CredentialRequestMode.NATIVE
                "fallback" -> CredentialRequestMode.FALLBACK_PROBE
                else -> CredentialRequestMode.AUTO
            }
            CredentialLauncher.request(mode)
        }
    }

    /** 课程小组件点击：直接落到课表页（冷启动与热启动都走这里） */
    private fun handleScheduleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_SCHEDULE, false) == true) {
            intent.removeExtra(EXTRA_OPEN_SCHEDULE)
            TabRequests.openSchedule()
        }
    }

    companion object {
        const val EXTRA_OPEN_SCHEDULE = "cn.edu.xyc.campus.extra.OPEN_SCHEDULE"
        private const val EXTRA_CREDENTIAL_PROBE = "cred_probe"
    }
}

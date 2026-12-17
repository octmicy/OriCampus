package cn.edu.xyc.campus.ui

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 外部入口（桌面小组件、通知等）发起的页内跳转请求。
 * 用自增值做一次性信号：MainTabs 订阅后切页，冷启动/热启动都能生效。
 */
object TabRequests {
    val scheduleTick = MutableStateFlow(0)

    fun openSchedule() {
        scheduleTick.value += 1
    }
}
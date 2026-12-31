package cn.edu.xyc.campus.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import cn.edu.xyc.campus.ui.components.drawStarField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cn.edu.xyc.campus.R
import cn.edu.xyc.campus.data.local.ScheduleCache
import cn.edu.xyc.campus.data.model.ProfileCard
import cn.edu.xyc.campus.data.remote.JwxtApi
import cn.edu.xyc.campus.data.remote.JwxtResult
import cn.edu.xyc.campus.data.remote.TermUtils
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.components.ThemeImage
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme
import cn.edu.xyc.campus.BuildConfig
import cn.edu.xyc.campus.ui.TabRequests
import cn.edu.xyc.campus.walk.WalkEntry
import cn.edu.xyc.campus.walk.WalkDialog

private data class Tab(val key: String, val iconRes: Int, val iconDarkRes: Int, val label: String)

// 5 tab：首页居中（第 3 位）；成绩已移入「应用」宫格，不再占底部导航
private val TABS = listOf(
    Tab("nav_leave", R.drawable.nav_leave, R.drawable.nav_leave_dark, "请假"),
    Tab("nav_schedule", R.drawable.nav_schedule, R.drawable.nav_schedule_dark, "课表"),
    Tab("nav_home", R.drawable.nav_home, R.drawable.nav_home_dark, "首页"),
    Tab("nav_apps", R.drawable.nav_apps, R.drawable.nav_apps_dark, "应用"),
    Tab("nav_profile", R.drawable.nav_profile, R.drawable.nav_profile_dark, "我的"),
)

@Composable
fun MainTabs(onLogout: () -> Unit) {
    val palette = cn.edu.xyc.campus.ui.theme.rememberOrbitPalette()
    val dark = isAppDarkTheme()
    // 默认落在首页（索引 2，居中位）
    var selected by rememberSaveable { mutableStateOf(2) }

    // 懒加载标记：未访问过的 tab 不初始化（避免启动即创建 WebView/发请求）
    // 默认已访问首页（索引 2）；进程内有效即可
    val visited = remember { mutableStateOf(setOf(2)) }

    // 首页「今天吃什么」卡片 → 切到应用 tab 并把转盘页顶出来
    var openFood by remember { mutableStateOf(false) }
    var walkEntry by remember { mutableStateOf<WalkEntry?>(null) }

    // 桌面课程小组件点击 → 直接落到课表页（冷启动/热启动都靠这条信号）
    val scheduleTick by TabRequests.scheduleTick.collectAsState()
    LaunchedEffect(scheduleTick) {
        if (scheduleTick > 0) selected = 1
    }

    LaunchedEffect(selected) {
        // 标记已访问：内容立即初始化渲染并常驻（切换只做透明度过渡，不销毁重建）
        if (selected !in visited.value) visited.value = visited.value + selected
    }

    // 登录成功后后台预取：成绩 + 学籍卡，切 Tab 零等待
    LaunchedEffect(Unit) {
        val term = TermUtils.current()
        // 1) 当前学期成绩
        val gKey = ScheduleCache.gradeKey(term.xnm, term.xqm)
        if (!ScheduleCache.gradeData.containsKey(gKey) && ScheduleCache.tryMark(gKey)) {
            try {
                when (val r = JwxtApi.getGrades(term)) {
                    is JwxtResult.Ok -> ScheduleCache.gradeData[gKey] = r.data
                    else -> Unit
                }
            } finally {
                ScheduleCache.unmark(gKey)
            }
        }
        // 2) 学籍卡（优先复用课表预载的 xsxx）
        if (!ScheduleCache.profileData.containsKey("PROFILE")) {
            val xsxx = ScheduleCache.weekData.values.firstOrNull()?.second
            if (xsxx != null) {
                // 学院取自学籍 xsxx（真实院系，为空则 UI 隐藏该行），不用成绩开课院系冒充
                ScheduleCache.profileData["PROFILE"] = ProfileCard(xsxx, xsxx.college)
            } else if (ScheduleCache.tryMark("PROFILE")) {
                try {
                    when (val r = JwxtApi.getProfile()) {
                        is JwxtResult.Ok -> ScheduleCache.profileData["PROFILE"] = r.data
                        else -> Unit
                    }
                } finally {
                    ScheduleCache.unmark("PROFILE")
                }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(
                containerColor = if (dark) Color(0xFF0C1120) else Color(0xFFF7F9FF),
                contentColor = palette.textPrimary,
            ) {
                TABS.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { NavIcon(tab = tab, selectedNow = selected == index, dark = dark) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = palette.accentStart,
                            selectedTextColor = palette.accentStart,
                            unselectedIconColor = palette.textSecondary,
                            unselectedTextColor = palette.textSecondary,
                            indicatorColor = palette.accentStart.copy(alpha = 0.16f),
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
                .drawBehind {
                    // 深色用白星点，浅色用淡蓝尘点——浅色底上白点看不见
                    drawStarField(0f, if (palette.isDark) Color.White else Color(0xFF7C93C8))
                },
        ) {
            // 页面叠放 + 方向滑动淡入淡出（替代 Pager 滑动：滑动时页面内容持续重排重绘，
            // 实测 50th 帧 25ms / Janky 18%；改为 graphicsLayer 位移+透明的 GPU 合成后不掉帧）
            TABS.indices.forEach { page ->
                if (page in visited.value) {
                    TabPageHost(page = page, selected = selected) {
                        when (page) {
                            0 -> LeaveScreen()
                            1 -> ScheduleScreen()
                            2 -> HomeScreen(
                                onOpenSchedule = { selected = 1 },
                                onOpenLeave = { selected = 0 },
                                onOpenFood = {
                                    selected = 3
                                    openFood = true
                                },
                            )
                            3 -> AppsScreen(
                                openFoodRequest = openFood,
                                onOpenFoodHandled = { openFood = false },
                                onOpenWalk = if (BuildConfig.DEBUG) ({ walkEntry = WalkEntry.Browse }) else null,
                            )
                            else -> ProfileScreen(onLogout = onLogout)
                        }
                    }
                }
            }
        }
    }
    walkEntry?.let { entry -> WalkDialog(entry, onDismiss = { walkEntry = null }) }
}

/**
 * 单个 tab 页宿主：方向滑动 + 淡入淡出过渡（260ms 快停曲线）+ 触摸隔离。
 * - 常驻页面：不销毁重建，remember 状态与滚动位置保留
 * - 新页从点击方向滑入（点右侧 tab 从右滑入，点左侧从左滑入），旧页反向滑出
 * - 仅操作 graphicsLayer 的 alpha/translationX（GPU 合成，不触发重排重绘）
 * - 非当前页消费全部触摸事件，避免透明页被误触
 */
@Composable
private fun TabPageHost(page: Int, selected: Int, content: @Composable () -> Unit) {
    val isActive = page == selected
    val alpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "tabAlpha",
    )
    // 非活动页停在自身所在方向的屏外 12% 处；活动页归位 0
    val slideFraction by animateFloatAsState(
        targetValue = if (isActive) 0f else if (page > selected) 0.12f else -0.12f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "tabSlide",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isActive) 1f else 0f) // 当前页在上层，接收触摸并叠加绘制
            .graphicsLayer {
                this.alpha = alpha
                translationX = slideFraction * size.width
            }
            .then(
                // 非活动页吃掉指针，避免它在下面偷偷响应点击/滚动（活动页在上层，事件不受影响）
                if (isActive) {
                    Modifier
                } else {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                },
            ),
    ) {
        content()
    }
}

/**
 * 底部导航图标：选中项做「光晕呼吸」，未选中压到 0.4 透明度。
 * 只改 alpha，走 GPU 合成；「减少动画」开启时停在最亮，不做循环。
 */
@Composable
private fun NavIcon(tab: Tab, selectedNow: Boolean, dark: Boolean) {
    val alpha = when {
        !selectedNow -> 0.4f
        Motion.reduce -> 1f
        else -> {
            val transition = rememberInfiniteTransition(label = "navGlow")
            val v by transition.animateFloat(
                initialValue = 0.78f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(Motion.GLOW, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "navGlowAlpha",
            )
            v
        }
    }
    ThemeImage(
        key = tab.key,
        resId = if (dark) tab.iconDarkRes else tab.iconRes,
        contentDescription = tab.label,
        modifier = Modifier
            .size(30.dp)
            .padding(top = 2.dp)
            .alpha(alpha),
    )
}

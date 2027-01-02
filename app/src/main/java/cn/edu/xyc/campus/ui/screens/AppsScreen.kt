package cn.edu.xyc.campus.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import cn.edu.xyc.campus.ui.anim.staggeredAppear
import cn.edu.xyc.campus.ui.components.OrbitLoading
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import cn.edu.xyc.campus.data.local.AppGridPrefs
import cn.edu.xyc.campus.data.local.ScheduleCache
import cn.edu.xyc.campus.data.remote.PortalApi
import cn.edu.xyc.campus.ui.AppCatalog
import cn.edu.xyc.campus.ui.AppEntry
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

@Composable
fun AppsScreen(
    active: Boolean,
    openFoodRequest: Boolean = false,
    onOpenFoodHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var loading by rememberSaveable { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableStateOf(0) }
    var opened by remember(active) { mutableStateOf<AppEntry?>(null) }

    // 首页「今天吃什么」卡片：切到应用 tab 后直接把转盘页顶出来
    LaunchedEffect(openFoodRequest) {
        if (openFoodRequest) {
            opened = AppCatalog.food
            onOpenFoodHandled()
        }
    }

    // 宫格偏好：顺序 + 隐藏集合（SharedPreferences 持久化，杀后台后重建进程即恢复）
    var order by remember { mutableStateOf(AppGridPrefs.getOrder(context)) }
    var hidden by remember { mutableStateOf(AppGridPrefs.getHidden(context)) }
    var showVisibility by remember { mutableStateOf(false) }

    LaunchedEffect(reloadKey) {
        ScheduleCache.applications["APPS"]?.let {
            loading = false
            return@LaunchedEffect
        }
        if (!ScheduleCache.tryMark("APPS")) return@LaunchedEffect
        loading = true
        error = null
        try {
            PortalApi.getApplications()
                .onSuccess { ScheduleCache.applications["APPS"] = it }
                .onFailure { error = "加载失败: ${it.message}" }
        } finally {
            ScheduleCache.unmark("APPS")
            loading = false
        }
    }

    val all = ScheduleCache.applications["APPS"].orEmpty()
    // 原生功能和电子证不依赖门户列表，其余入口只展示门户中可用的项目。
    val apps = remember(all) { AppCatalog.availableGrid(all) }

    // 显示列表：过滤隐藏 → 按持久化顺序排（未记录顺序的新应用追加尾部，stable sort 保持相对次序）
    var displayApps by remember(apps, order, hidden) {
        mutableStateOf(
            apps.filter { it.portalName !in hidden }
                .sortedBy { entry -> order?.indexOf(entry.portalName)?.takeIf { it >= 0 } ?: Int.MAX_VALUE },
        )
    }

    // Launcher 式拖拽重排（sh.calvin.reorderable）：拖拽跟手插值 + 其他项 animateItem 让位动画 + 边缘自动滚动
    val lazyGridState = rememberLazyGridState()
    val reorderableLazyGridState = rememberReorderableLazyGridState(lazyGridState) { from, to ->
        displayApps = displayApps.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }

    Column(Modifier.fillMaxSize()) {
        // 标题 + 右上角显隐设置
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "校园应用",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                opened = null
                showVisibility = true
            }) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = "应用显隐设置",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Text(
            "长按应用可拖动排序 · 点右上角可隐藏应用",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        when {
            loading && displayApps.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OrbitLoading(size = 46.dp)
            }
            else -> {
                // 门户加载失败时仅提示，不影响原生入口与已匹配应用展示
                if (error != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Text(
                            error!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { reloadKey++ }) { Text("重试") }
                    }
                }
                if (displayApps.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "应用都已隐藏，点右上角设置恢复",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = lazyGridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                    ) {
                        itemsIndexed(displayApps, key = { _, entry -> entry.portalName }) { index, entry ->
                            ReorderableItem(reorderableLazyGridState, key = entry.portalName) { isDragging ->
                                AppCell(
                                    entry = entry,
                                    isDragging = isDragging,
                                    onClick = {
                                        entry.trackOpen("grid")
                                        opened = entry
                                    },
                                    // 长按启动拖拽；松手时把最终顺序落盘（随进程重建恢复）
                                    modifier = Modifier.staggeredAppear(index).longPressDraggableHandle(
                                        // 门户列表未到齐时可直接点击本地功能，但不能把半份列表存为新顺序。
                                        enabled = !loading,
                                        onDragStarted = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragStopped = {
                                            val updated = displayApps.map { it.portalName }
                                            AppGridPrefs.setOrder(context, updated)
                                            order = updated
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    AppEntryHost(opened) { opened = null }

    if (showVisibility) {
        AppVisibilityDialog(
            entries = apps,
            initiallyHidden = hidden,
            onConfirm = { h ->
                hidden = h
                AppGridPrefs.setHidden(context, h)
                showVisibility = false
            },
            onDismiss = { showVisibility = false },
        )
    }
}

@Composable
private fun AppCell(
    entry: AppEntry,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && !cn.edu.xyc.campus.ui.anim.Motion.reduce) 0.96f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.55f,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "cellPress",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                // 拖拽中轻微放大提层，配合库的跟手插值
                val s = if (isDragging) 1.06f else pressScale
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(4.dp),
    ) {
        // 图标卡片托底：浅色白底 / 深色深灰黑底（贴纸四边透明，底色即观感背景）
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .padding(horizontal = 4.dp)
                .shadow(if (isDragging) 6.dp else 3.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(if (isAppDarkTheme()) Color(0xFF17181A) else Color.White)
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = androidx.compose.ui.res.painterResource(entry.icon(isAppDarkTheme())),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            entry.label,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 应用显隐设置弹窗：勾选 = 显示，取消 = 隐藏；确认后由调用方持久化 */
@Composable
private fun AppVisibilityDialog(
    entries: List<AppEntry>,
    initiallyHidden: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var tempHidden by remember { mutableStateOf(initiallyHidden) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("显示哪些应用") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "取消勾选的应用将从宫格隐藏，随时可以再打开。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                entries.forEach { e ->
                    val shown = e.portalName !in tempHidden
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                tempHidden = if (shown) tempHidden + e.portalName
                                else tempHidden - e.portalName
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = shown,
                            onCheckedChange = { v ->
                                tempHidden = if (v) tempHidden - e.portalName
                                else tempHidden + e.portalName
                            },
                        )
                        Text(e.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(tempHidden) }) { Text("完成") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

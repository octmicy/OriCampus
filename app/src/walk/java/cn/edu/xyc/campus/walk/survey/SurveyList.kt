package cn.edu.xyc.campus.walk.survey

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.places.normalizePlace
import cn.edu.xyc.campus.walk.ui.LocalWalkColors

internal enum class SurveyFilter(val label: String) {
    ALL("全部"), TODO("未标"), SEED("待核对"), DONE("已标");

    fun accepts(book: SurveyBook, place: SurveyPlace) = when (this) {
        ALL -> true
        TODO -> book.position(place) == null
        SEED -> place.seed != null && place.id !in book.confirmed
        DONE -> place.id in book.confirmed
    }
}

@Composable
internal fun SurveyList(
    book: SurveyBook, rows: List<SurveyPlace>, list: LazyListState,
    query: String, filter: SurveyFilter, group: String?,
    setQuery: (String) -> Unit, setFilter: (SurveyFilter) -> Unit, setGroup: (String?) -> Unit,
    onReset: () -> Unit, onTheme: () -> Unit, onAdd: () -> Unit, onExport: () -> Unit,
    onDetails: (SurveyPlace) -> Unit, onPick: (SurveyPlace) -> Unit,
) {
    val c = LocalWalkColors.current
    val focus = LocalFocusManager.current
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val groups = remember(book) { book.places.map { it.group }.distinct() }
    var menu by remember { mutableStateOf(false) }
    fun pick(place: SurveyPlace) { focus.clearFocus(); onPick(place) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.orbit.bgTop, c.orbit.bgBottom)))
        .windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
        val compact = keyboard || maxHeight < 510.dp
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = OrbitTokens.padScreen)) {
            if (!keyboard) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("校园标注", Modifier.weight(1f), fontSize = 23.sp, fontWeight = FontWeight.Bold,
                        color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = onTheme) {
                        Icon(if (c.dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            if (c.dark) "切换浅色" else "切换深色", tint = c.secondary)
                    }
                    TextButton(onClick = onAdd, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(19.dp), tint = c.accent)
                        Text("补充", color = c.accent)
                    }
                    TextButton(onClick = onExport, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Rounded.IosShare, null, Modifier.size(18.dp), tint = c.accent)
                        Text(" 导出", color = c.accent)
                    }
                }
            }
            if (!compact && query.isBlank()) {
                ProgressCard(book, rows.firstOrNull { it.id !in book.confirmed }, ::pick)
                Spacer(Modifier.height(12.dp))
            }
            OutlinedTextField(query, { setQuery(it.take(80)) }, Modifier.fillMaxWidth(), singleLine = true,
                shape = RoundedCornerShape(OrbitTokens.radiusButton),
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.secondary) },
                placeholder = { Text("搜楼名、别名或教室，如理E310", color = c.secondary, fontSize = 14.sp, maxLines = 1) },
                trailingIcon = if (query.isEmpty()) null else ({
                    IconButton(onClick = { setQuery("") }) { Icon(Icons.Rounded.Close, "清空搜索", tint = c.secondary) }
                }),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface, focusedTextColor = c.text, unfocusedTextColor = c.text,
                    cursorColor = c.accent, focusedBorderColor = c.accent, unfocusedBorderColor = Color.Transparent))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box {
                    TextButton(onClick = { menu = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(group ?: "分类", color = if (group == null) c.text else c.accent, fontSize = 13.sp)
                        Icon(Icons.Rounded.ExpandMore, "选择分类", Modifier.size(16.dp), tint = c.secondary)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
                        for (name in listOf(null) + groups) {
                            DropdownMenuItem(text = { Text(name ?: "全部分类", color = if (group == name) c.accent else c.text) },
                                onClick = { menu = false; setGroup(name) })
                        }
                    }
                }
                SurveyFilter.entries.forEach { option ->
                    val selected = option == filter
                    Surface(onClick = { setFilter(option) }, shape = CircleShape,
                        color = if (selected) c.accent else c.surface) {
                        Text(option.label, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 13.sp,
                            color = if (selected) c.onAccent else c.secondary, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (rows.isEmpty()) {
                LazyColumn(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    item {
                        Text("当前筛选下没有地点", Modifier.padding(top = 22.dp), color = c.secondary)
                        TextButton(onClick = onReset) { Text("查看全部地点", color = c.accent) }
                        TextButton(onClick = onAdd) { Text("补充地点", color = c.accent) }
                    }
                }
            } else {
                LazyColumn(state = list, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(rows, key = { _, p -> p.id }) { index, p ->
                        Column {
                            if (index == 0 || rows[index - 1].group != p.group) {
                                Text(p.group, Modifier.padding(start = 4.dp, top = 5.dp, bottom = 8.dp),
                                    fontSize = 13.sp, color = c.secondary, fontWeight = FontWeight.SemiBold)
                            }
                            PlaceRow(p, p.id in book.confirmed, query, onPick = { pick(p) }, onInfo = { onDetails(p) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressCard(book: SurveyBook, next: SurveyPlace?, onPick: (SurveyPlace) -> Unit) {
    val c = LocalWalkColors.current
    val done = book.confirmed.size
    val total = book.places.size
    val seeds = book.places.count { SurveyFilter.SEED.accepts(book, it) }
    Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), color = c.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("新余学院  ·  已标 $done / $total", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("$seeds 个预填待核对 · 本机保存", color = c.secondary, fontSize = 12.sp)
                }
                if (next != null) {
                    Button(onClick = { onPick(next) }, shape = RoundedCornerShape(OrbitTokens.radiusButton),
                        contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.heightIn(min = 46.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
                        Text(if (done == 0) "开始标注" else "继续标注", fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { done.toFloat() / total }, color = c.accent, trackColor = c.soft,
                modifier = Modifier.fillMaxWidth().height(5.dp))
        }
    }
}

private fun groupIcon(group: String): ImageVector = when (group) {
    "宿舍" -> Icons.Rounded.Apartment
    "运动场馆" -> Icons.Rounded.SportsBasketball
    "校园地标" -> Icons.Rounded.Park
    "生活服务" -> Icons.Rounded.Restaurant
    "公共服务" -> Icons.Rounded.AccountBalance
    "官网待辨认" -> Icons.AutoMirrored.Rounded.HelpOutline
    "校门周边", "我的补充" -> Icons.Rounded.Place
    else -> Icons.Rounded.School
}

@Composable
private fun PlaceRow(p: SurveyPlace, done: Boolean, query: String, onPick: () -> Unit, onInfo: () -> Unit) {
    val c = LocalWalkColors.current
    val key = normalizePlace(query)
    val label = when {
        key.isNotEmpty() -> p.labels.drop(1).firstOrNull { key in normalizePlace(it) } ?: query
        p.rooms.isNotEmpty() -> "${p.rooms.size} 个场地写法 · ${p.rooms.first()}"
        p.aliases.isNotEmpty() -> p.aliases.take(3).joinToString(" · ")
        else -> null
    }
    Surface(onClick = onPick, color = c.surface, shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(c.soft, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(if (done) Icons.Rounded.CheckCircle else groupIcon(p.group), null, Modifier.size(21.dp), tint = c.accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (label != null && label != p.name) Text(label, color = c.secondary, fontSize = 12.sp, lineHeight = 18.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(6.dp))
            Text(when { done -> "已标"; p.seed != null -> "待核对"; else -> "选点" }, fontSize = 13.sp,
                color = if (done || p.seed != null) c.accent else c.secondary)
            IconButton(onClick = onInfo) { Icon(Icons.Rounded.MoreHoriz, "${p.name}详情", tint = c.secondary) }
        }
    }
}

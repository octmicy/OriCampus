package cn.edu.xyc.campus.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.data.map.*
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme

private val Forest = Color(0xFF07594F)
private val Highlight = Color(0xFFB9F6D8)
private val tile = RoundedCornerShape(22.dp)
private val ink: Color @Composable get() = if (isAppDarkTheme()) Highlight else Forest

@Composable
internal fun MapSearch(
    state: CampusExplorerState,
    search: (String) -> Unit,
    choose: (CampusPoi) -> Unit,
    back: () -> Unit,
    privacy: () -> Unit,
) {
    Surface(shape = tile, shadowElevation = 6.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", Modifier.size(22.dp)) }
            BasicTextField(
                value = state.text, onValueChange = { state.text = it }, singleLine = true,
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search(state.text) }),
                decorationBox = { field ->
                    if (state.text.isEmpty()) Text(if (state.picking) "搜索步行起点" else "想去哪里？搜楼名或地点",
                        maxLines = 1, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    field()
                },
            )
            if (state.text.isNotEmpty()) {
                IconButton(onClick = { search("") }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Cancel, "清空搜索", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
                }
            }
            IconButton(onClick = { search(state.text) }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Search, "搜索", tint = ink)
            }
            Box(Modifier.size(1.dp, 17.dp).background(MaterialTheme.colorScheme.outlineVariant))
            IconButton(onClick = privacy) {
                Icon(Icons.Rounded.PrivacyTip, "地图隐私", Modifier.size(20.dp), tint = ink)
            }
        }
    }
    MapCategories(state.term, state.favorites, search, choose)
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = ink)
}

@Composable
internal fun MapCategories(
    term: String,
    saved: List<CampusPoi>,
    search: (String) -> Unit,
    choose: (CampusPoi) -> Unit,
) {
    var favorites by remember { mutableStateOf(false) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
        item { Pill("全校", term.isEmpty()) { search("") } }
        if (saved.isNotEmpty()) item {
            Pill("我的收藏", false, true) { favorites = true }
        }
        items(CampusPlaces.categories) { name -> Pill(name, name == term) { search(name) } }
    }
    if (favorites) AlertDialog(
        onDismissRequest = { favorites = false },
        title = { Text("我的收藏") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                saved.forEach { poi ->
                    TextButton(onClick = { favorites = false; choose(poi) }, modifier = Modifier.fillMaxWidth()) {
                        Text(poi.name, Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { favorites = false }) { Text("关闭") } },
    )
}

@Composable
private fun Pill(label: String, active: Boolean, star: Boolean = false, action: () -> Unit) {
    Surface(onClick = action, shape = CircleShape, shadowElevation = 2.dp,
        color = if (active) Forest else MaterialTheme.colorScheme.surface,
        contentColor = if (active) Color.White else MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.padding(horizontal = 15.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (star) Icon(Icons.Rounded.Star, null, Modifier.padding(end = 4.dp).size(15.dp), tint = Color(0xFFD58022))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun PlaceDock(
    state: CampusExplorerState,
    layer: MapLayer,
    onLayerChange: (MapLayer) -> Unit,
    select: (CampusPoi) -> Unit,
    locate: () -> Unit,
    retry: () -> Unit,
    route: () -> Unit,
) {
    val context = LocalContext.current
    val poi = state.selected
    val picking = state.picking
    val error = state.error
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, shadowElevation = 4.dp) {
                Row(Modifier.padding(4.dp)) {
                    MapLayer.entries.forEach { option ->
                        val active = layer == option
                        Surface(onClick = { onLayerChange(option) }, shape = CircleShape,
                            color = if (active) Forest else Color.Transparent,
                            contentColor = if (active) Color.White else MaterialTheme.colorScheme.onSurface) {
                            Text(option.label, Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(shape = CircleShape, shadowElevation = 4.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { state.recenter++ }) {
                        Icon(Icons.Rounded.CenterFocusStrong, "回到地图中心", Modifier.size(22.dp))
                    }
                    Box(Modifier.size(1.dp, 16.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    IconButton(onClick = locate) {
                        Icon(Icons.Rounded.MyLocation, if (picking) "用我的位置作为起点" else "定位到我的位置", Modifier.size(21.dp), tint = ink)
                    }
                }
            }
        }
        if (error != null && (poi == null || picking)) {
            MapMessage(error, retry) { AmapService.externalSearch(context, state.term) }
        }
        if (!picking && state.places.size > 1 && state.term.isNotBlank()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.places) { item -> Pill(item.name.take(18), item == poi) { select(item) } }
            }
        }
        if (picking) {
            Surface(shape = tile, shadowElevation = 6.dp) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("选择去${state.walk?.to?.name}的起点", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("点地图上的地标，或长按任意位置", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { Pill("我的位置", true) { locate() } }
                        items(state.places.filterNot { it.point == state.walk?.to?.point }) { item ->
                            Pill(item.name.take(14), false) { select(item) }
                        }
                    }
                }
            }
        } else if (poi != null) {
            PlaceCard(state, poi, route)
        } else if (error == null) {
            Surface(shape = tile, shadowElevation = 5.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(14.dp), color = Forest) {
                        Icon(Icons.Rounded.School, null, Modifier.padding(10.dp).size(22.dp), tint = Highlight)
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text("新余学院", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("点选楼名或长按地图，查看步行路线", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceCard(state: CampusExplorerState, poi: CampusPoi, route: () -> Unit) {
    val saved = state.favorites.any { it.point == poi.point && it.name == poi.name }
    val current = poi == state.location
    Surface(shape = tile, shadowElevation = 8.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(poi.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (poi.address.isNotBlank()) Text(poi.address, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!current) IconButton(onClick = { state.toggleFavorite(poi) }) {
                    Icon(if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        if (saved) "取消收藏" else "收藏地点", tint = if (saved) Color(0xFFD58022) else ink)
                }
                IconButton(onClick = state::clear, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, "收起地点", Modifier.size(19.dp))
                }
            }
            if (current) {
                Text("点选楼名或搜索目的地，即可从这里出发", style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            if (state.canMark) {
                TextButton(onClick = { state.mark(poi) }) { Text("将此位置记为「${state.initial}」") }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("从${state.defaultStart(poi).name}出发", style = MaterialTheme.typography.titleSmall)
                    Text("可更换起点", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = route, colors = ButtonDefaults.buttonColors(containerColor = Forest, contentColor = Color.White),
                    shape = RoundedCornerShape(15.dp), modifier = Modifier.height(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, Modifier.size(21.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("步行路线", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun MapMessage(message: String, retry: () -> Unit, external: () -> Unit) {
    Surface(shape = tile, shadowElevation = 4.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Row {
                TextButton(onClick = retry) { Text("重试") }
                TextButton(onClick = external) { Text("用高德打开") }
            }
        }
    }
}

@Composable
internal fun RouteLoading() {
    Surface(shape = tile, shadowElevation = 4.dp) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), color = ink, strokeWidth = 2.dp)
            Text("正在规划步行路线…", Modifier.padding(start = 14.dp))
        }
    }
}

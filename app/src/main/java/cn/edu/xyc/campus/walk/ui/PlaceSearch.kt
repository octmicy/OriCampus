package cn.edu.xyc.campus.walk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.*

internal enum class SearchScope(val hint: String, val header: String, val help: String) {
    CAMPUS("搜索教学楼、食堂、宿舍", "校内地点", "试试楼名、简称或教室号"),
    OFFLINE("搜索本地地点", "本地地点", "仅显示已收录的校内地点"),
    LOCAL("搜索校内地点或本次选点", "校内地点与本次选点", "试试楼名或入口；校内点位还在核对中"),
}

@Composable
internal fun PlaceBadge(kind: Kind, modifier: Modifier = Modifier) {
    val (icon, tint) = when (kind) {
        Kind.STUDY -> Icons.Rounded.School to Color(0xFF4865DC)
        Kind.LIBRARY -> Icons.AutoMirrored.Rounded.MenuBook to Color(0xFF117F88)
        Kind.FOOD -> Icons.Rounded.Restaurant to Color(0xFFD76A22)
        Kind.SPORT -> Icons.AutoMirrored.Rounded.DirectionsRun to Color(0xFF16835D)
        Kind.DORM -> Icons.Rounded.Apartment to Color(0xFF8660C5)
        Kind.GATE -> Icons.Rounded.Flag to Color(0xFF586886)
        Kind.PIN -> Icons.Rounded.Place to Color(0xFF4865DC)
    }
    Box(modifier.background(tint, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.fillMaxSize(.62f), tint = Color.White)
    }
}

@Composable
private fun SearchRow(back: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val c = LocalWalkColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = c.text) }
        VerticalDivider(Modifier.height(20.dp), color = c.secondary.copy(alpha = .23f))
        Spacer(Modifier.width(10.dp))
        content()
    }
}

@Composable
internal fun BrowseBar(back: () -> Unit, search: () -> Unit, toggleTheme: () -> Unit, scope: SearchScope) {
    val c = LocalWalkColors.current
    Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), color = c.surface, shadowElevation = 6.dp) {
        SearchRow(back) {
            Row(Modifier.weight(1f).heightIn(min = 52.dp).clickable(onClick = search),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), c.secondary)
                Spacer(Modifier.width(6.dp))
                Text(scope.hint, color = c.secondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = toggleTheme) {
                Icon(if (c.dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    if (c.dark) "切换浅色" else "切换深色", tint = c.accent, modifier = Modifier.size(21.dp))
            }
        }
    }
}

@Composable
internal fun PlaceSearch(
    origin: Boolean,
    state: WalkUiState,
    onEvent: (WalkEvent) -> Unit,
    matches: (String, String?) -> List<WalkPlace>,
    scope: SearchScope,
) {
    val c = LocalWalkColors.current
    var query by rememberSaveable(origin) { mutableStateOf("") }
    val exclude = if (origin) state.destination?.id else state.origin?.id
    val places = remember(query, exclude, matches) { matches(query, exclude) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit(event: WalkEvent) {
        keyboard?.hide()
        onEvent(event)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // Keep attribution visible even when the result list fills the area above the IME.
    val logoSpace = if (scope == SearchScope.LOCAL) 40.dp else 0.dp
    Box(Modifier.fillMaxSize().padding(bottom = logoSpace), contentAlignment = Alignment.TopCenter) {
        Surface(Modifier.widthIn(max = 540.dp).fillMaxWidth(), color = c.surface,
            shape = RoundedCornerShape(OrbitTokens.radiusCard), shadowElevation = 8.dp) {
            Column {
                SearchRow({ submit(WalkEvent.Back) }) {
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            places.singleOrNull()?.let { submit(WalkEvent.Select(it)) } ?: keyboard?.hide()
                        }),
                        decorationBox = { inner ->
                            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text(if (origin) "搜索起点" else scope.hint, color = c.secondary, fontSize = 14.sp)
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Cancel, "清空搜索", tint = c.secondary, modifier = Modifier.size(20.dp))
                    }
                }
                HorizontalDivider(color = c.secondary.copy(alpha = .16f))
                LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(vertical = 8.dp)) {
                    if (origin && query.isBlank()) item {
                        TextButton(onClick = { submit(WalkEvent.UseLocation) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.MyLocation, null, tint = c.accent)
                            Text("  使用我的位置", color = c.accent)
                        }
                    }
                    if (places.isEmpty()) item {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.SearchOff, null, Modifier.size(36.dp), c.secondary)
                            Text("没有找到这个地点", fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(scope.help, color = c.secondary, fontSize = 14.sp)
                        }
                    } else {
                        item { Text(if (query.isBlank()) scope.header else "匹配地点", Modifier.padding(16.dp, 6.dp),
                            color = c.secondary, fontSize = 12.sp) }
                        items(places, key = { it.id }) { p ->
                            Row(Modifier.fillMaxWidth().clickable { submit(WalkEvent.Select(p)) }.padding(16.dp, 10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                PlaceBadge(p.kind, Modifier.size(36.dp))
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(buildAnnotatedString {
                                        append(p.name)
                                        val index = p.name.indexOf(query.trim(), ignoreCase = true)
                                        if (index >= 0 && query.isNotBlank()) {
                                            addStyle(SpanStyle(color = c.accent), index, index + query.trim().length)
                                        }
                                    }, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    Text(p.description, color = c.secondary, fontSize = 13.sp)
                                }
                                Icon(Icons.Rounded.NorthWest, null, Modifier.size(17.dp), c.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val WalkPlace.description: String
    get() = if (kind == Kind.PIN) entrance else room?.let { "$entrance · 教室 $it" } ?: "新余学院 · $entrance"

package cn.edu.xyc.campus.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.xyc.campus.BuildConfig
import cn.edu.xyc.campus.data.map.*
import cn.edu.xyc.campus.ui.components.CampusMapView
import com.amap.api.services.core.AMapException
import com.amap.api.maps.model.LatLng
import org.json.JSONArray

@Composable
internal fun CampusMapDialog(initialTerm: String = "", onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("campus_map", Context.MODE_PRIVATE) }
    var consent by remember { mutableStateOf(prefs.getBoolean("privacy_v1", false)) }
    var policy by remember { mutableStateOf(BuildConfig.HAS_AMAP_KEY && !consent) }
    var ready by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(initialTerm) }
    val embedded = CampusPlaces.canEmbed(BuildConfig.HAS_AMAP_KEY, consent)
    LaunchedEffect(embedded) {
        if (embedded) {
            AmapService.confirmPrivacy(context.applicationContext, true)
            ready = true
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
                    Text("校园地图", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.weight(1f))
                    if (BuildConfig.HAS_AMAP_KEY) {
                        TextButton(onClick = { policy = true }) { Text("地图隐私") }
                    }
                }
                if (embedded && ready) {
                    CampusExplorer(initialTerm, text, { text = it })
                } else if (!embedded) {
                    Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
                        Text("新余学院", style = MaterialTheme.typography.headlineMedium)
                        Text("通过高德地图客户端或网页查找地点，将向高德发送下方搜索词。")
                        SearchBox(text, { text = it }) { AmapService.externalSearch(context, text) }
                        Categories { text = it }
                        Button(onClick = { AmapService.externalSearch(context, text) }) { Text("在高德搜索") }
                    }
                }
            }
        }
        if (policy) {
            AlertDialog(
                onDismissRequest = { policy = false },
                title = { Text("使用高德校园地图") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("内嵌地图使用高德地图、搜索和定位 SDK。高德会处理设备与网络信息、搜索词及地图交互数据，用于地图展示和地点查询。课程入口只搜索楼栋。\n\n点定位并授权后，高德会使用位置信息、附近 Wi-Fi 和基站信息进行定位。步行导航会将目的地交给高德客户端或网页。可随时在这里撤回同意。")
                        TextButton(onClick = { AmapService.openWeb(context, Uri.parse(AmapService.POLICY)) }) {
                            Text("查看高德 SDK 隐私权政策")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        prefs.edit().putBoolean("privacy_v1", true).apply()
                        consent = true
                        policy = false
                    }) { Text(if (consent) "知道了" else "同意并使用") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        if (consent) {
                            prefs.edit().remove("privacy_v1").apply()
                            ready = false
                            consent = false
                            AmapService.confirmPrivacy(context.applicationContext, false)
                        }
                        policy = false
                    }) { Text(if (consent) "撤回同意" else "仅外部搜索") }
                },
            )
        }
    }
}

@Composable
private fun ColumnScope.CampusExplorer(initial: String, text: String, edit: (String) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var term by remember { mutableStateOf(initial) }
    var request by remember { mutableIntStateOf(0) }
    var places by remember { mutableStateOf(emptyList<CampusPoi>()) }
    var selected by remember { mutableStateOf<CampusPoi?>(null) }
    var campusPoints by remember { mutableStateOf(emptyList<CampusPoi>()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val prefs = remember { context.getSharedPreferences("campus_map", Context.MODE_PRIVATE) }
    var favorites by remember {
        mutableStateOf(prefs.getStringSet("saved_points", emptySet()).orEmpty().map {
            val item = JSONArray(it)
            CampusPoi(item.getString(0), item.getString(1), LatLng(item.getDouble(2), item.getDouble(3)))
        })
    }

    fun search(value: String) {
        focus.clearFocus()
        edit(value)
        term = value
        request++
    }
    LaunchedEffect(request) {
        loading = true
        error = null
        selected = null
        places = emptyList()
        val remembered = favorites.filter { it.name == term && it.address == "本机标记的教学楼" }
        val local = remembered + CampusPlaces.landmarks(term).map {
            CampusPoi(it.name, "高德地图标注 · 请以现场入口为准", LatLng(it.lat, it.lon))
        }
        try {
            if (campusPoints.isEmpty()) campusPoints = AmapService.search(context, "")
            val campus = campusPoints.firstOrNull()
            places = when {
                campus == null -> local
                CampusPlaces.query(term) == CampusPlaces.SCHOOL -> listOf(campus) + local
                remembered.isNotEmpty() -> remembered
                else -> {
                    val children = campusPoints.drop(1).filter { CampusPlaces.matches(term, it.name) }
                    val nearby = AmapService.search(context, term, campus.point)
                    val saved = favorites.filter { CampusPlaces.matches(term, it.name) }
                    (local + saved + children + nearby).distinctBy { it.name to it.point }
                        .sortedBy { if (it.name.contains("店")) 1 else 0 }
                }
            }
            selected = places.firstOrNull()
            if (campus == null) error = "未获取到新余学院校区，请重试"
            else if (places.isEmpty()) error = "暂无匹配结果，可点选地标或长按地图选点"
        } catch (e: AMapException) {
            places = local
            selected = local.firstOrNull()
            error = "高德搜索失败（${e.errorCode}）· ${e.errorMessage}"
        }
        loading = false
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        SearchBox(text, edit) { search(text) }
        Categories { search(it) }
        if (favorites.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(favorites) { place ->
                    AssistChip(onClick = {
                        focus.clearFocus()
                        edit(place.name)
                        places = listOf(place)
                        selected = place
                        error = null
                    }, enabled = !loading, label = { Text("★ ${place.name}") })
                }
            }
        }
    }
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    val center = campusPoints.firstOrNull()?.point ?: selected?.point
    if (center != null) {
        CampusMapView(center, places, selected, { selected = it; error = null }, Modifier.weight(1f).fillMaxWidth())
    } else {
        Spacer(Modifier.weight(1f))
    }
    error?.let {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                TextButton(onClick = { search(term) }) { Text("重新搜索") }
                TextButton(onClick = { AmapService.externalSearch(context, term) }) { Text("在高德中打开") }
            }
        }
    }
    if (places.size > 1) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(places) { place ->
                FilterChip(selected = place == selected, onClick = { selected = place }, label = { Text(place.name) })
            }
        }
    }
    selected?.let { poi ->
        fun save(points: List<CampusPoi>) {
            favorites = points
            val entries = points.mapTo(mutableSetOf()) {
                JSONArray().put(it.name).put(it.address).put(it.point.latitude).put(it.point.longitude).toString()
            }
            prefs.edit().putStringSet("saved_points", entries).apply()
        }
        if (initial.isNotBlank() && initial != "食堂" && poi.address != "本机标记的教学楼") {
            TextButton(onClick = {
                val alias = CampusPoi(initial, "本机标记的教学楼", poi.point)
                save(favorites.filterNot { it.name == initial && it.address == alias.address } + alias)
                selected = alias
                places = listOf(alias)
                edit(initial)
            }, modifier = Modifier.padding(horizontal = 10.dp)) { Text("将此位置记为「$initial」") }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(poi.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (poi.address.isNotBlank()) {
                    Text(poi.address, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            val saved = poi in favorites
            IconButton(onClick = {
                save(if (saved) favorites - poi else favorites + poi)
            }) {
                Icon(if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    if (saved) "取消收藏" else "收藏地点", tint = MaterialTheme.colorScheme.primary)
            }
            Button(onClick = { AmapService.walk(context, poi) }) { Text("步行导航") }
        }
    }
}

@Composable
private fun SearchBox(value: String, edit: (String) -> Unit, submit: () -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = edit, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        placeholder = { Text("搜索新余学院及周边") },
        trailingIcon = { IconButton(onClick = submit) { Icon(Icons.Rounded.Search, "搜索") } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
    )
}

@Composable
private fun Categories(onClick: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { AssistChip(onClick = { onClick("") }, label = { Text("全校") }) }
        items(CampusPlaces.categories) { name ->
            AssistChip(onClick = { onClick(name) }, label = { Text(name) })
        }
    }
}

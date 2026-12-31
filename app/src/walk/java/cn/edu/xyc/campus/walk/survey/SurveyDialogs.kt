package cn.edu.xyc.campus.walk.survey

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.walk.ui.LocalWalkColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun NamesEditor(book: SurveyBook, store: SurveyStore, onClose: () -> Unit, onApply: (SurveyBook) -> Unit) {
    val c = LocalWalkColors.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<SurveyBook?>(null) }
    var warning by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun async(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        warning = ""
        scope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) {
                warning = "无法读取，请检查地点名称，或手动粘贴。"
            } finally { busy = false }
        }
    }
    val result = preview
    AlertDialog(onDismissRequest = onClose, containerColor = c.surface,
        title = { Text(if (result == null) "补充地点" else "核对新增内容", color = c.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (result == null) {
                    Text("每行一个楼名或教室，如主A305。能认出楼栋的会归到楼下，其余单独列出。请勿粘贴课程、姓名或学号。",
                        fontSize = 14.sp, lineHeight = 21.sp, color = c.secondary)
                    OutlinedTextField(draft, { draft = it; warning = "" }, Modifier.fillMaxWidth(),
                        enabled = !busy, minLines = 3, maxLines = 6, placeholder = { Text("输入或粘贴地点名称") })
                    if (draft.isBlank()) {
                        TextButton(enabled = !busy, onClick = { async {
                            val names = store.localNames()
                            if (names.isEmpty()) warning = "没有找到已同步的地点。测试版不登录，可直接粘贴地点名称。"
                            else draft = names.joinToString("\n")
                        } }) { Text("从本机已同步课表提取", color = c.accent) }
                        Text("仅在点按后读取原点助手已有的课表缓存，只提取楼栋与教室，不联网。确认前可以修改或删除。",
                            color = c.secondary, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                } else {
                    val added = result.places.drop(book.places.size)
                    if (added.isNotEmpty()) {
                        Text("单独标注 · ${added.size} 处", color = c.accent)
                        Text(added.joinToString("、") { it.name }, color = c.text)
                    }
                    result.addedRooms.forEach { (id, rooms) ->
                        val extra = rooms - book.addedRooms[id].orEmpty().toSet()
                        if (extra.isNotEmpty()) {
                            Text("归入 ${result.byId.getValue(id).name} · ${extra.size} 条", color = c.accent)
                            Text(extra.joinToString("、"), color = c.text)
                        }
                    }
                    Text("已跳过重复名称。只保存在本机，导出时会包含已标地点下的教室名。", color = c.secondary, fontSize = 13.sp)
                }
                if (warning.isNotBlank()) Text(warning, color = c.text, fontSize = 14.sp)
            }
        },
        dismissButton = { TextButton(onClick = { if (result == null) onClose() else preview = null }) {
            Text(if (result == null) "取消" else "返回修改", color = c.secondary)
        } },
        confirmButton = {
            TextButton(enabled = !busy && draft.isNotBlank(), onClick = {
                if (result != null) onApply(result) else async {
                    val names = draft.lines().map(String::trim).filter(String::isNotEmpty)
                    val invalid = names.indexOfFirst { !validLabel(it) }
                    when {
                        names.size > 500 -> warning = "每批最多 500 条，请分批添加。"
                        invalid >= 0 -> warning = "第 ${invalid + 1} 条请写楼名，不能只填数字、含竖线或超过 64 字。"
                        else -> {
                            val updated = withContext(Dispatchers.Default) { book.addNames(names) }
                            if (updated == book) warning = "这些名称已经在清单里了。" else preview = updated
                        }
                    }
                }
            }) { Text(if (busy) "处理中…" else if (result == null) "预览" else "确认添加",
                color = if (busy || draft.isBlank()) c.secondary else c.accent) }
        })
}

@Composable
internal fun PlaceDetails(book: SurveyBook, place: SurveyPlace, onClose: () -> Unit, onChange: (SurveyBook) -> Unit) {
    val c = LocalWalkColors.current
    val id = place.id
    var removal by remember { mutableStateOf<Pair<String, SurveyBook>?>(null) }
    val pending = removal
    if (pending != null) {
        AlertDialog(onDismissRequest = { removal = null }, containerColor = c.surface,
            title = { Text(pending.first, color = c.text) },
            confirmButton = { TextButton(onClick = { onChange(pending.second) }) { Text("确认", color = c.orbit.danger) } },
            dismissButton = { TextButton(onClick = { removal = null }) { Text("取消", color = c.secondary) } })
        return
    }
    AlertDialog(onDismissRequest = onClose, containerColor = c.surface,
        title = { Text(place.name, color = c.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val point = book.position(place)
                Text(when {
                    point == null -> "未标注 · 点清单里的地点开始选点"
                    id in book.confirmed -> "已标注 · 点清单里的地点可以改位置"
                    else -> "预填坐标 · 等你核对，不会直接导出"
                }, color = c.accent)
                if (point != null) Text("${point.coordinates()} · GCJ-02", color = c.text, fontSize = 14.sp)
                if (place.group == "官网待辨认") Text("官网有此写法，但具体楼座或是否单独成楼待确认。不确定时请跳过。", color = c.secondary)
                if (place.aliases.isNotEmpty()) Text("别名：${place.aliases.joinToString("、")}", color = c.secondary)
                if (place.rooms.isNotEmpty()) {
                    Text("关联场地 · ${place.rooms.size} 种写法", color = c.accent)
                    Text(place.rooms.joinToString("、"), color = c.text)
                    Text("来自学校历年公开通知、学院报道或本机补充。不是全校总课表，部分场地可能已更名。", color = c.secondary, fontSize = 13.sp)
                }
                book.addedRooms[id]?.forEach { room ->
                    TextButton(onClick = { removal = "移除补充的「$room」？" to book.removeRoom(id, room) }) {
                        Text("移除补充：$room", color = c.secondary)
                    }
                }
                if (id in book.confirmed) TextButton(onClick = { removal = "撤销「${place.name}」的已标位置？" to book.clear(id) }) {
                    Text("撤销标注", color = c.orbit.danger)
                }
                if (place.custom) TextButton(onClick = { removal = "删除「${place.name}」及其标注？" to book.removeCustom(id) }) {
                    Text("删除补充地点", color = c.orbit.danger)
                }
            }
        }, confirmButton = { TextButton(onClick = onClose) { Text("返回清单", color = c.accent) } })
}

@Composable
internal fun ExportDialog(book: SurveyBook, onClose: () -> Unit, onConfirm: () -> Unit) {
    val c = LocalWalkColors.current
    val count = book.confirmed.size
    AlertDialog(onDismissRequest = onClose, containerColor = c.surface,
        title = { Text("导出已标地点", color = c.text) },
        text = { Text(if (count == 0) "还没有已标地点。预填的坐标也需要你在地图上确认后才能导出。"
            else "将 $count 个已标地点的名称、别名、关联教室及 GCJ-02 经纬度保存为 JSON。未确认的预填点不会导出。可随时分批导出，进度仍在本机。",
            color = c.secondary) },
        dismissButton = { TextButton(onClick = onClose) { Text("返回清单", color = c.secondary) } },
        confirmButton = { if (count > 0) TextButton(onClick = onConfirm) { Text("选择保存位置", color = c.accent) } })
}

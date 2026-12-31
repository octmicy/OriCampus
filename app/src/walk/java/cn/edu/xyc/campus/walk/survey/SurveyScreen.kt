package cn.edu.xyc.campus.walk.survey

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.MapAccessFrame
import cn.edu.xyc.campus.walk.ui.LocalWalkColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class Queue(val ids: List<String>, val current: String)

/** The launcher opens an entirely offline checklist. Only a deliberate selection opens the SDK gate. */
@Composable
internal fun SurveyScreen(toggleTheme: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val store = remember(app) { SurveyStore(app) }
    val c = LocalWalkColors.current
    val scope = rememberCoroutineScope()
    var book by remember { mutableStateOf<SurveyBook?>(null) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var queue by remember { mutableStateOf<Queue?>(null) }
    var filter by rememberSaveable { mutableStateOf(SurveyFilter.ALL) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var add by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var pendingFile by remember { mutableStateOf<Uri?>(null) }
    val list = rememberLazyListState()
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        pendingFile = it
    }
    fun message(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    LaunchedEffect(error) {
        if (!error) try {
            book = store.load()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { error = true }
    }
    val current = book
    if (current == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error) Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("读取地点或进度失败，原文件未覆盖。请重试，不要清除应用数据。", color = c.text)
                TextButton(onClick = { error = false }) { Text("重试", color = c.accent) }
            } else CircularProgressIndicator(color = c.accent)
        }
        return
    }
    fun persist(next: SurveyBook, after: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                store.persist(next)
                book = next
                after()
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                message("未能保存，请检查本机空间后重试")
            } finally { busy = false }
        }
    }
    LaunchedEffect(pendingFile) {
        val uri = pendingFile ?: return@LaunchedEffect
        busy = true
        try {
            store.export(current, uri)
            message("已导出 ${current.confirmed.size} 个地点")
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            message("导出失败，标注仍在本机")
        } finally {
            pendingFile = null
            busy = false
        }
    }
    val active = queue
    if (active == null) {
        val rows = remember(current, query, filter, group) {
            current.find(query) { (group == null || it.group == group) && filter.accepts(current, it) }
        }
        fun resetScroll() { scope.launch { list.scrollToItem(0) } }
        fun resetFilters() { group = null; query = ""; filter = SurveyFilter.ALL; resetScroll() }
        BackHandler(query.isNotBlank() || filter != SurveyFilter.ALL || group != null) { resetFilters() }
        SurveyList(current, rows, list, query, filter, group,
            setQuery = { query = it; resetScroll() }, setFilter = { filter = it; resetScroll() },
            setGroup = { group = it; resetScroll() }, onReset = ::resetFilters, onTheme = toggleTheme,
            onAdd = { add = true }, onExport = { exporting = true }, onDetails = { details = it.id },
            onPick = { place -> queue = Queue(rows.map { it.id }, place.id) })
        if (add) NamesEditor(current, store, onClose = { add = false }, onApply = { result ->
            persist(result) {
                add = false
                resetFilters()
                if (result.places.size > current.places.size) group = "我的补充"
                message("已更新本机地点清单")
            }
        })
        details?.let { current.byId[it] }?.let { place ->
            PlaceDetails(current, place, onClose = { details = null }, onChange = { changed ->
                persist(changed) {
                    details = null
                    if (group != null && changed.places.none { it.group == group }) resetFilters()
                }
            })
        }
        if (exporting) ExportDialog(current, onClose = { exporting = false }, onConfirm = {
            exporting = false
            runCatching { createFile.launch("新余学院-建筑标注.json") }
                .onFailure { message("无法打开文件选择器，标注仍在本机") }
        })
    } else {
        val place = current.byId.getValue(active.current)
        val next = current.next(place.id, active.ids)
        // The user's draft outlives a failed SDK view, retry or consent withdrawal, but never changes buildings.
        var selection by remember(place.id) { mutableStateOf(SurveySelection(current.position(place))) }
        var discard by remember(place.id) { mutableStateOf<(() -> Unit)?>(null) }
        fun leave(action: () -> Unit) {
            if (!busy) {
                if (selection.changed) discard = action else action()
            }
        }
        fun close() = leave { queue = null }
        BackHandler { close() }
        MapAccessFrame(onDismiss = ::close, onLocal = ::close, survey = true) { fail, withdraw ->
            SurveyMap(place, selection, place.id in current.confirmed, next?.let { current.byId[it] },
                onSelection = { selection = it }, onExit = ::close, onFailure = fail, onWithdraw = withdraw,
                onSkip = { leave { queue = next?.let { active.copy(current = it) } } },
                onSave = { point, advance ->
                    persist(current.save(place.id, point)) {
                        queue = next?.takeIf { advance }?.let { active.copy(current = it) }
                        message("已保存 · ${place.name}")
                    }
                })
        }
        discard?.let { action ->
            AlertDialog(onDismissRequest = { discard = null }, containerColor = c.surface,
                title = { Text("放弃本次选点？", color = c.text) },
                text = { Text("${place.name}的新位置还没有保存。已保存的进度不受影响。", color = c.secondary) },
                confirmButton = { TextButton(onClick = { discard = null; action() }) { Text("放弃选点", color = c.orbit.danger) } },
                dismissButton = { TextButton(onClick = { discard = null }) { Text("继续标注", color = c.accent) } })
        }
    }
    if (busy) Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnClickOutside = false)) {
        Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), color = c.surface) {
            CircularProgressIndicator(Modifier.padding(24.dp), color = c.accent)
        }
    }
}

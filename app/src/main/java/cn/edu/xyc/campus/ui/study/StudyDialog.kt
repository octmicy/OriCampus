package cn.edu.xyc.campus.ui.study

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.xyc.campus.study.StudyEntry
import cn.edu.xyc.campus.study.StudyState
import cn.edu.xyc.campus.study.StudyStore
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.ui.theme.rememberOrbitPalette
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class StudyPage(val label: String) {
    TODAY("学习足迹"), HISTORY("全部记录"), CALENDAR("学习月历"), SETTINGS("学习设置"),
}

internal typealias StudyEdit = (StudyState) -> StudyState?

@Composable
internal fun StudyDialog(focusPending: Boolean = false, onDismiss: () -> Unit) {
    val store = rememberStudyStore()
    if (store == null) {
        AlertDialog(onDismissRequest = onDismiss, title = { Text("学习足迹") },
            text = { Text("请先登录，再查看这个账号的学习记录。") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } })
        return
    }
    key(store) { StudyContent(store, focusPending, onDismiss) }
}

@Composable
private fun StudyContent(store: StudyStore, focusPending: Boolean, onDismiss: () -> Unit) {
    val snapshot by store.snapshot.collectAsState()
    val state = snapshot.state
    val today = studyDay(store, state?.pending?.startMs)
    val p = rememberOrbitPalette()
    var page by rememberSaveable { mutableStateOf(StudyPage.TODAY) }
    var from by rememberSaveable { mutableStateOf(StudyPage.TODAY) }
    var selectedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val pages = rememberSaveableStateHolder()
    var selected by remember { mutableStateOf<StudyEntry?>(null) }
    var focus by remember { mutableStateOf(focusPending) }
    LaunchedEffect(state, focus) {
        if (focus && state != null) {
            selected = state.pending
            focus = false
        }
        if (selected != null && state?.entries?.contains(selected) != true) selected = null
    }
    val firstVisit = state != null && !state.enabled && state.entries.isEmpty()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var saving by remember { mutableStateOf(false) }
    val edit: (StudyEdit) -> Unit = { change ->
        if (!saving && state != null) {
            saving = true
            val write = store.edit(state, System.currentTimeMillis(), change)
            scope.launch {
                val result = write.await()
                saving = false
                if (result == null) {
                    Toast.makeText(context, "保存失败，请检查存储空间后重试", Toast.LENGTH_SHORT).show()
                } else if (result.conflict) {
                    selected = null
                    Toast.makeText(context, "记录已变化，请核对后重试", Toast.LENGTH_SHORT).show()
                } else {
                    selected = null
                    if (!result.state.enabled && result.state.entries.isEmpty()) page = StudyPage.TODAY
                }
            }
        }
    }
    val openDay: (LocalDate) -> Unit = { date ->
        from = page
        if (selectedDay != date) pages.removeState(StudyPage.CALENDAR.name)
        selectedDay = date
        page = StudyPage.CALENDAR
    }
    val back: () -> Unit = {
        when (page) {
            StudyPage.TODAY -> onDismiss()
            StudyPage.CALENDAR -> page = from
            else -> page = StudyPage.TODAY
        }
    }
    Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom))).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { StudyIcon(StudyArt.BACK, Modifier.size(28.dp), "返回") }
                Text(page.label, Modifier.weight(1f), fontSize = OrbitTokens.titleSize, lineHeight = 30.sp,
                    color = p.textPrimary, fontWeight = FontWeight.Bold)
                if (page == StudyPage.TODAY && state != null && !firstVisit) {
                    IconButton(onClick = { page = StudyPage.SETTINGS }) {
                        StudyIcon(StudyArt.SETTINGS, Modifier.size(30.dp), "学习设置")
                    }
                }
            }
            if (snapshot.missedPresentation && state != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("有一次亮码未能保存，请核对当日记录。", Modifier.weight(1f), fontSize = 14.sp, color = p.textPrimary)
                    TextButton(onClick = store::acknowledgeMissed) { Text("知道了", color = p.studyAccent) }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    snapshot.readFailed -> Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("暂时无法读取学习记录，原文件已保留。", color = p.textPrimary)
                        TextButton(onClick = { store.refresh(System.currentTimeMillis()) }) { Text("重新读取", color = p.studyAccent) }
                    }
                    state == null -> CircularProgressIndicator(color = p.studyAccent)
                    firstVisit -> StudyWelcome(onEnable = { edit { it.withEnabled(true) } }, onDismiss = onDismiss)
                    else -> Box(Modifier.fillMaxSize().studySlide(page)) {
                        pages.SaveableStateProvider(page.name) {
                            when (page) {
                                StudyPage.TODAY -> StudyDashboard(state, today, snapshot.pendingGoal, store::takeGoalReached,
                                    onDay = { openDay(it ?: calendarDestination(today, selectedDay, null)) },
                                    onHistory = { page = StudyPage.HISTORY }, onEntry = { selected = it })
                                StudyPage.HISTORY -> StudyHistory(state, today,
                                    onMonth = { openDay(calendarDestination(today, selectedDay, it)) }, onEntry = { selected = it })
                                StudyPage.CALENDAR -> StudyCalendar(state, today, selectedDay ?: today,
                                    onSelect = { selectedDay = it }, onEntry = { selected = it })
                                StudyPage.SETTINGS -> StudySettings(state, edit)
                            }
                        }
                    }
                }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = p.studyAccent)
            }
        }
        val entry = selected
        if (entry != null && state != null && entry in state.entries) {
            StudyDetails(state, entry, today, edit) { selected = null }
        }
    }
}

@Composable
internal fun StudyButton(label: String, click: () -> Unit) {
    val color = rememberOrbitPalette().studyAccent
    Button(onClick = click, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = if (color.luminance() > .18f) Color.Black else Color.White,
        )) { Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center) }
}

@Composable
private fun StudyWelcome(onEnable: () -> Unit, onDismiss: () -> Unit) {
    val p = rememberOrbitPalette()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        StudyCard(p, horizontal = 20.dp, vertical = 24.dp) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp).size(156.dp)
                .background(p.accentStart.copy(alpha = .1f), CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(122.dp).background(p.accentStart.copy(alpha = .1f), CircleShape))
                StudyIcon(StudyArt.BOOK, Modifier.size(106.dp))
            }
            Text("两次亮码，记一段自习", Modifier.fillMaxWidth().padding(top = 10.dp), textAlign = TextAlign.Center,
                fontSize = 22.sp, lineHeight = 30.sp, color = p.textPrimary, fontWeight = FontWeight.Bold)
            Text("进出馆时照常出示电子证。\n扫码后可以直接关闭原点助手。", Modifier.fillMaxWidth().padding(vertical = 20.dp),
                textAlign = TextAlign.Center, color = p.studySecondary, fontSize = 14.sp, lineHeight = 23.sp)
            Column(Modifier.fillMaxWidth().background(p.accentStart.copy(alpha = .10f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp)) {
                listOf("08:00" to "首次亮码，开始计时", "11:00" to "再次亮码，计入 3 小时").forEachIndexed { i, (time, label) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StudyIcon(if (i == 0) StudyArt.TIMER else StudyArt.DONE, Modifier.size(26.dp))
                        Text(time, color = p.textPrimary, fontWeight = FontWeight.Bold)
                        Text(label, Modifier.weight(1f), fontSize = 13.sp, color = p.textPrimary)
                    }
                }
            }
            Text("根据当天亮码时间估算，满 15 分钟才计入。\n记录只保存在本机，不使用定位。",
                Modifier.fillMaxWidth().padding(vertical = 24.dp), textAlign = TextAlign.Center, fontSize = 13.sp,
                lineHeight = 22.sp, color = p.studySecondary)
            StudyButton("开启自动记录", onEnable)
        }
        TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 8.dp)) { Text("暂不开启", color = p.studySecondary) }
    }
}

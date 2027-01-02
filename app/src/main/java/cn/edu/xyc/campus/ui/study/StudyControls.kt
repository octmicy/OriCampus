package cn.edu.xyc.campus.ui.study

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.study.*
import cn.edu.xyc.campus.ui.theme.rememberOrbitPalette
import java.time.LocalDate

private data class ConfirmEdit(val title: String, val reason: String, val action: String, val change: StudyEdit)

@Composable
private fun ConfirmStudyEdit(request: ConfirmEdit, dismiss: () -> Unit, edit: (StudyEdit) -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(request.title) }, text = { Text(request.reason) },
        confirmButton = {
            TextButton(onClick = { dismiss(); edit(request.change) }) {
                Text(request.action, color = MaterialTheme.colorScheme.error)
            }
        }, dismissButton = { TextButton(onClick = dismiss) { Text("返回") } })
}

@Composable
private fun SwitchRow(art: StudyArt, title: String, subtitle: String, checked: Boolean, change: (Boolean) -> Unit) {
    val p = rememberOrbitPalette()
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = change)
        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StudyIcon(art, Modifier.size(28.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
            Text(subtitle, Modifier.padding(top = 6.dp), fontSize = 13.sp, color = p.studySecondary)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun StudySettings(state: StudyState, edit: (StudyEdit) -> Unit) {
    val p = rememberOrbitPalette()
    var confirm by remember(state) { mutableStateOf<ConfirmEdit?>(null) }
    var showGoal by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudyCard(p) {
            SwitchRow(StudyArt.BOOK, "自动记录", "按当天两次亮码的间隔估算，不跨天", state.enabled) { enabled ->
                if (!enabled && state.pending != null) {
                    confirm = ConfirmEdit("关闭自动记录？", "正在计时的这段会取消，已结束的记录仍会保留。", "关闭并取消本段") {
                        it.withEnabled(false)
                    }
                } else edit { it.withEnabled(enabled) }
            }
        }
        StudyCard(p) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable { showGoal = true },
                verticalAlignment = Alignment.CenterVertically) {
                StudyIcon(StudyArt.GOAL, Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text("每日目标", Modifier.weight(1f), color = p.textPrimary, fontSize = 15.sp)
                Text(if (state.goalMinutes > 0) studyDuration(state.goalMinutes * 60_000L) else "已关闭",
                    Modifier.weight(1.3f, fill = false), textAlign = TextAlign.End, color = p.studyAccent, fontSize = 14.sp)
                Icon(Icons.Rounded.ChevronRight, null, tint = p.studyAccent)
            }
            HorizontalDivider(color = p.cardBorder)
            SwitchRow(StudyArt.TIMER, "首页计时卡", "打开后，只在计时中显示", state.homeCard) { visible ->
                edit { it.copy(homeCard = visible) }
            }
        }
        Text("计时规则", Modifier.padding(start = 6.dp, top = 12.dp), color = p.studySecondary,
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        StudyCard(p) {
            listOf("重复亮码" to "不足 2 分钟合并", "最短时长" to "15 分钟", "超时处理" to "超过 12 小时整段不计")
                .forEachIndexed { index, (label, value) ->
                    if (index != 0) HorizontalDivider(color = p.cardBorder)
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), color = p.textPrimary, fontSize = 15.sp)
                        Text(value, Modifier.weight(1.65f), color = p.studySecondary, textAlign = TextAlign.End, fontSize = 14.sp)
                    }
                }
        }
        Text("记录按账号分开，只存在这台设备上。\n关闭自动记录后，已经计入的时长仍会保留。",
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = p.studySecondary, fontSize = 13.sp)
        StudyCard(p) {
            TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                confirm = ConfirmEdit("清空学习记录？", "仅删除当前账号的全部学习记录和未结束的计时。此操作无法撤销，也无法从服务器恢复。", "确认清空") {
                    it.clearHistory()
                }
            }) {
                StudyIcon(StudyArt.DELETE, Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("清空当前账号的学习记录", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    confirm?.let { ConfirmStudyEdit(it, { confirm = null }, edit) }
    if (showGoal) GoalPicker(state.goalMinutes, { showGoal = false }) { minutes ->
        edit { it.copy(goalMinutes = minutes) }
        showGoal = false
    }
}

@Composable
private fun GoalPicker(initial: Int, dismiss: () -> Unit, save: (Int) -> Unit) {
    var minutes by remember { mutableIntStateOf(initial.takeIf { it > 0 } ?: 240) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("每日目标") }, text = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = minutes > 30, onClick = { minutes -= 30 }) {
                    Icon(Icons.Rounded.Remove, "减少 30 分钟")
                }
                Text(studyDuration(minutes * 60_000L), Modifier.weight(1f), textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold, fontSize = 18.sp)
                IconButton(enabled = minutes < 720, onClick = { minutes += 30 }) {
                    StudyIcon(StudyArt.ADD, Modifier.size(28.dp).alpha(if (minutes < 720) 1f else .38f), "增加 30 分钟")
                }
            }
            TextButton(onClick = { save(0) }) { Text("关闭目标，隐藏进度环") }
        }
    }, confirmButton = { TextButton(onClick = { save(minutes) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudyDetails(
    state: StudyState,
    entry: StudyEntry,
    today: LocalDate,
    edit: (StudyEdit) -> Unit,
    dismiss: () -> Unit,
) {
    val p = rememberOrbitPalette()
    var confirm by remember(state, entry) { mutableStateOf<ConfirmEdit?>(null) }
    val now = System.currentTimeMillis()
    val undo = state.undo(entry, now)
    val restart = state.restart(entry, now)
    val isActive = entry.kind == StudyKind.ACTIVE
    val start = studyTime(entry.startMs)
    val end = entry.endMs?.let(::studyTime)
    val title = when {
        isActive -> "本段计时中"
        undo != null -> "这次只是借书？"
        entry.kind == StudyKind.COUNTED -> "学习记录"
        else -> "这次没有计入"
    }
    val description = when (entry.kind) {
        StudyKind.ACTIVE -> "下次有效亮码时结算。若只是打开看看，或已经离馆，可以取消本段。"
        StudyKind.COUNTED -> "已计入 ${studyDuration(entry.countedMs)}"
        StudyKind.SHORT -> "停留 ${studyDuration(checkNotNull(entry.endMs) - entry.startMs)}，不足 15 分钟，未计入。"
        StudyKind.UNPAIRED -> "当天没有再次亮码，本段没有结束时间。已完成的时长保留，不会跨天配对。"
        StudyKind.EXPIRED -> "本段超过 12 小时，整段未计入。"
        StudyKind.CLOCK_ERROR -> "设备时间发生倒退，本段未计入。请检查系统时间。"
    }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
            .padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StudyIcon(entry.art, Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, Modifier.weight(1f), color = p.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = dismiss) { StudyIcon(StudyArt.CLOSE, Modifier.size(28.dp), "关闭") }
            }
            val period = if (end == null) "$start 亮码" else "$start 至 $end"
            Text("${entry.date.shortDate}  ·  $period", color = p.studySecondary, fontSize = 14.sp)
            Text(description, color = p.textPrimary, fontSize = 15.sp)
            if (undo != null) {
                val total = state.entries.filter { it.date == today }.sumOf { it.countedMs }
                Column(Modifier.fillMaxWidth().background(p.accentStart.copy(alpha = .12f), RoundedCornerShape(15.dp)).padding(16.dp)) {
                    Text("撤销后，今日已计入", color = p.studySecondary, fontSize = 13.sp)
                    Text("${studyDuration(total)}   →   ${studyDuration(total - entry.countedMs)}",
                        Modifier.padding(top = 6.dp), color = p.studyAccent, fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
                }
                Text("将忽略 $end 这次亮码，继续从 $start 计时。下次出示电子证时再结算。", color = p.studySecondary, fontSize = 14.sp)
                StudyButton("撤销结算，继续计时") { edit { it.undo(entry, System.currentTimeMillis()) } }
            }
            if (restart != null) {
                val corrected = restart.entries.last()
                val preview = if (corrected.endMs == null) "恢复从 $end 开始的计时" else
                    "改为 $end 至 ${studyTime(corrected.endMs)}，计入 ${studyDuration(corrected.countedMs)}"
                OutlinedButton(onClick = {
                    confirm = ConfirmEdit("后一次才是入馆？", "移除 $start 至 $end 的误记，$preview。", "确认更正") {
                        it.restart(entry, System.currentTimeMillis())
                    }
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    StudyIcon(StudyArt.EDIT, Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("后一次才是入馆")
                }
            }
            val action = if (isActive) "取消本段" else "删除这段记录"
            TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                val reason = if (isActive) "取消从 $start 开始的计时，不影响今天已计入的时长。" else
                    "删除 ${entry.date.shortDate} $period 的记录并更新统计。不会重新配对或恢复计时，无法撤销。"
                confirm = ConfirmEdit("$action？", reason, action) { it.remove(entry) }
            }) {
                StudyIcon(StudyArt.DELETE, Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(action, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    confirm?.let { ConfirmStudyEdit(it, { confirm = null }, edit) }
}

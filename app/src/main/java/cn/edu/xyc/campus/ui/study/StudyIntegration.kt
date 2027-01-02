package cn.edu.xyc.campus.ui.study

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.xyc.campus.data.remote.SessionStore
import cn.edu.xyc.campus.study.MAX_STUDY_MS
import cn.edu.xyc.campus.study.StudyNotice
import cn.edu.xyc.campus.study.StudyStore
import cn.edu.xyc.campus.study.studyClock
import cn.edu.xyc.campus.study.studyDate
import cn.edu.xyc.campus.study.studyTime
import cn.edu.xyc.campus.study.studyZone
import cn.edu.xyc.campus.ui.components.OrbitCard
import cn.edu.xyc.campus.ui.theme.rememberOrbitPalette
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
internal fun rememberStudyStore(account: String = SessionStore.account): StudyStore? {
    val app = LocalContext.current.applicationContext
    return remember(app, account) { StudyStore.forAccount(app, account) }
}

/** 只在可见时处理日期与过期。冷启动或从后台回来立即校准，无闹钟、后台计时器或常驻服务。 */
@Composable
internal fun studyDay(store: StudyStore, start: Long?): LocalDate {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val day by produceState(studyDate(System.currentTimeMillis()), store, lifecycle, start) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = System.currentTimeMillis()
                value = studyDate(now)
                val midnight = value.plusDays(1).atStartOfDay(studyZone).toInstant().toEpochMilli()
                val end = start?.let { it + MAX_STUDY_MS + 1 } ?: midnight
                if (start != null && (now < start || now >= end || studyDate(start) != value)) {
                    store.refresh(now).await()
                    delay(60_000)
                } else {
                    // 顺便应对用户修改系统时间；正常路径不读写磁盘。
                    delay(minOf(midnight - now, end - now, 60_000L).coerceAtLeast(1))
                }
            }
        }
    }
    return day
}

@Composable
internal fun StudyHomeCard(start: Long, onOpen: () -> Unit) {
    val palette = rememberOrbitPalette()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(System.currentTimeMillis(), start, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(1000)
            }
        }
    }
    OrbitCard(palette, Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            StudyIcon(StudyArt.TIMER, Modifier.size(30.dp))
            Column(Modifier.weight(1f)) {
                Text("学习足迹 · 计时中  ${studyClock((now - start).coerceAtLeast(0))}",
                    Modifier.clearAndSetSemantics { contentDescription = "学习足迹，计时中" }, color = palette.textPrimary,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
                Text("${studyTime(start)} 开始，本段暂未计入", color = palette.textSecondary, fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "查看学习足迹", tint = palette.textSecondary)
        }
    }
}

@Composable
internal fun StudyReceipt(message: String, notice: StudyNotice?, onOpen: () -> Unit) {
    val palette = rememberOrbitPalette()
    val art = when (notice) {
        StudyNotice.FINISH -> StudyArt.DONE
        StudyNotice.START, StudyNotice.MERGED -> StudyArt.TIMER
        else -> StudyArt.PAUSE
    }
    val counted = notice == StudyNotice.FINISH
    val tint = if (counted) {
        if (palette.isDark) Color(0xFF7CE4BB) else Color(0xFF126543)
    } else palette.textPrimary
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp))
            .background((if (counted) palette.success else palette.accentStart).copy(alpha = 0.13f))
            .clickable(onClick = onOpen).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StudyIcon(art, Modifier.size(26.dp))
        Text(message, modifier = Modifier.weight(1f), fontSize = 14.sp, color = tint, fontWeight = FontWeight.Medium)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "学习足迹", tint = tint)
    }
}

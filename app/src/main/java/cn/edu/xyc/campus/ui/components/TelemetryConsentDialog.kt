package cn.edu.xyc.campus.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 首次启动的遥测同意框：必须由用户明确选一次，选之前一条数据都不发。
 * 拒绝后不再弹；想改可以去「我的 → 匿名统计」。
 */
@Composable
fun TelemetryConsentDialog(onAllow: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        // 点遮罩/返回键不消失：必须给个明确答复，避免"默认算同意"
        onDismissRequest = { },
        title = {
            Text("匿名统计", fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    "为了知道有多少人在用、哪些功能值得继续做，App 会收集以下不含个人信息的数据：",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                Bullet("启动次数与每次使用时长")
                Bullet("点开了哪些功能入口（如图书馆电子证、教务系统）")
                Bullet("App 版本号")
                Spacer(Modifier.height(10.dp))
                Text(
                    "不会上传课程内容、成绩、学号或密码。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "随时可以在「我的 → 匿名统计」关掉，不开启不影响任何功能。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAllow) { Text("允许") }
        },
        dismissButton = {
            TextButton(onClick = onDecline) { Text("暂不开启") }
        },
    )
}

@Composable
private fun Bullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text("·", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
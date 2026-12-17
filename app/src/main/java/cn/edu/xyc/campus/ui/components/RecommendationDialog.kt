package cn.edu.xyc.campus.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import cn.edu.xyc.campus.data.local.Recommendation

private const val message = "在新余学院，我用原点助手查课表、看成绩、算综测。课表还能放到手机桌面，赶课前看一眼就知道去哪间教室。\n安卓下载（CNB）\nhttps://cnb.cool/OriCampus/OriCampus/-/releases"

@Composable
internal fun RecommendationDialog(automatic: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (automatic) "愿意推荐给身边的同学吗？" else "推荐给同学") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message)
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        clipboard.setText(AnnotatedString(message))
                        Toast.makeText(context, "已复制文案和下载链接", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                ) { Text("复制文案和链接") }
                if (automatic) {
                    TextButton(onClick = {
                        Recommendation.mute(context)
                        onDismiss()
                    }) { Text("不再提醒") }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                }
                context.startActivity(Intent.createChooser(share, "推荐给同学"))
                onDismiss()
            }) { Text("分享") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (automatic) "下次再说" else "关闭") }
        },
    )
}

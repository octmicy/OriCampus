package cn.edu.xyc.campus.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import cn.edu.xyc.campus.data.local.Recommendation

private const val message = "叮咚！给你捎来一只新院小助手 🪐\n\n" +
    "早八还在群里翻课表吗？我把「原点助手」放到手机桌面啦，抬眼就知道下一节去哪儿上课～\n" +
    "查成绩、算综测、打开图书馆电子证也都在里面。一起用呀！\n\n" +
    "📲 安卓下载（CNB）\nhttps://cnb.cool/OriCampus/OriCampus/-/releases"

@Composable
internal fun RecommendationDialog(automatic: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (automatic) "喜欢原点助手吗？分享给同学吧" else "邀请好友") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                context.startActivity(Intent.createChooser(share, "邀请好友"))
                onDismiss()
            }) { Text("分享给同学") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (automatic) "下次再说" else "关闭") }
        },
    )
}

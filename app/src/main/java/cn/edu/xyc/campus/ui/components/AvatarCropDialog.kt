package cn.edu.xyc.campus.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 头像裁剪：选定图片后先进入这里，双指缩放 / 单指拖动，圆形取景框内所见即所得。
 *
 * 输出 512×512 正方形位图，由调用方落盘（AvatarStore.saveBitmap）。
 */
@Composable
fun AvatarCropDialog(
    uri: Uri,
    onCancel: () -> Unit,
    onConfirm: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    var source by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 1024 && bounds.outHeight / (sample * 2) >= 1024) {
                    sample *= 2
                }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }.getOrNull()
        }
        failed = bmp == null
        source = bmp
    }

    val viewportDp = 280.dp
    var scale by remember(uri) { mutableStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var viewportPx by remember { mutableStateOf(1f) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("调整头像", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "双指缩放 · 单指拖动",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            val image: ImageBitmap? = source?.asImageBitmap()
            Box(
                Modifier
                    .size(viewportDp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .onSizeChanged { viewportPx = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(source) {
                        if (source == null) return@pointerInput
                        detectTransformGestures { _, pan, zoom, _ ->
                            val bmp = source ?: return@detectTransformGestures
                            val base = maxOf(viewportPx / bmp.width, viewportPx / bmp.height)
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            val total = base * newScale
                            val maxX = ((bmp.width * total - viewportPx) / 2f).coerceAtLeast(0f)
                            val maxY = ((bmp.height * total - viewportPx) / 2f).coerceAtLeast(0f)
                            scale = newScale
                            offset = Offset(
                                (offset.x + pan.x).coerceIn(-maxX, maxX),
                                (offset.y + pan.y).coerceIn(-maxY, maxY),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (image == null) {
                    Text(
                        if (failed) "无法读取这张图片" else "载入中…",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Canvas(Modifier.size(viewportDp)) {
                        val bmp = source ?: return@Canvas
                        val base = maxOf(size.width / bmp.width, size.height / bmp.height)
                        val total = base * scale
                        withTransform({
                            translate(size.width / 2f + offset.x, size.height / 2f + offset.y)
                            scale(total, total, pivot = Offset.Zero)
                        }) {
                            drawImage(image, topLeft = Offset(-bmp.width / 2f, -bmp.height / 2f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("取消") }
                Button(
                    onClick = {
                        val bmp = source ?: return@Button
                        val out = cropSquare(
                            source = bmp,
                            viewportPx = viewportPx,
                            scale = scale,
                            offset = offset,
                            outSize = 512,
                        )
                        if (out != null) onConfirm(out)
                    },
                    enabled = image != null,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("使用")
                }
            }
        }
    }
}

/** 按当前取景框把原图裁成正方形（预览与结果使用同一套变换参数） */
private fun cropSquare(
    source: Bitmap,
    viewportPx: Float,
    scale: Float,
    offset: Offset,
    outSize: Int,
): Bitmap? = runCatching {
    val out = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val k = outSize / viewportPx
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.save()
    canvas.translate((outSize / 2f) + offset.x * k, (outSize / 2f) + offset.y * k)
    val base = maxOf(viewportPx / source.width, viewportPx / source.height)
    canvas.scale(base * scale * k, base * scale * k)
    canvas.drawBitmap(source, -source.width / 2f, -source.height / 2f, null)
    canvas.restore()
    out
}.getOrNull()
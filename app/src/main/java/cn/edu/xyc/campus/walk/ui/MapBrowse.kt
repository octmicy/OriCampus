package cn.edu.xyc.campus.walk.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.amap.MapPin
import cn.edu.xyc.campus.walk.amap.reviewText

@Composable
internal fun CampusMenu(
    draftCount: Int,
    onCopy: () -> Unit,
    onCampus: () -> Unit,
    onHelp: () -> Unit,
    onPrivacy: () -> Unit,
) {
    val c = LocalWalkColors.current
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(onClick = { open = true }, shape = CircleShape, color = c.surface, shadowElevation = 3.dp) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.School, null, Modifier.size(18.dp), tint = c.accent)
                Text(" 新余学院 ", fontSize = 14.sp, color = c.text, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = c.secondary)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.surface) {
            DropdownMenuItem(text = { Text("回到校园周边", color = c.text) }, onClick = { open = false; onCampus() })
            if (draftCount > 0) {
                DropdownMenuItem(text = { Text("复制入口核对单（$draftCount）", color = c.accent) },
                    onClick = { open = false; onCopy() })
            }
            DropdownMenuItem(text = { Text("如何标注入口", color = c.text) }, onClick = { open = false; onHelp() })
            DropdownMenuItem(text = { Text("地图隐私与权限", color = c.text) }, onClick = { open = false; onPrivacy() })
        }
    }
}

@Composable
internal fun PinSheet(pin: MapPin, onClose: () -> Unit, onCopied: () -> Unit, onEdit: () -> Unit, onZoom: () -> Unit) {
    val c = LocalWalkColors.current
    val clipboard = LocalClipboardManager.current
    Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), color = c.surface, shadowElevation = 8.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pin.title, Modifier.weight(1f), color = c.text, fontWeight = FontWeight.Bold,
                    fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "关闭选点", tint = c.secondary) }
            }
            val draft = pin.draftGate != null
            val status = when {
                draft -> "待核对 · "
                pin.verified?.routingEnabled == false -> "仅标注 · "
                pin.verified != null -> "已核对 · "
                else -> ""
            }
            Text("$status${pin.coordinates} · GCJ-02", color = c.secondary, fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (pin.canMark) {
                    TextButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.EditLocationAlt, null, Modifier.size(18.dp), tint = c.accent)
                        Text(if (draft) " 修改标注" else " 标注入口", color = c.accent)
                    }
                } else if (pin.poiId != null && pin.inCampusArea) {
                    TextButton(onClick = onZoom, modifier = Modifier.weight(1f)) {
                        Text("放大找入口", color = c.accent)
                    }
                }
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(if (draft) reviewText(listOf(pin)) else pin.coordinates))
                    onCopied()
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp), tint = c.accent)
                    Text(if (draft) " 复制标注" else " 复制坐标", color = c.accent)
                }
            }
        }
    }
}

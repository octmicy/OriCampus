package cn.edu.xyc.campus.walk.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.Turn

internal data class Guidance(val turn: Turn, val toTurn: Int, val remaining: Int, val minutes: Int)

@Composable
internal fun GuidanceBar(cue: Guidance) {
    val c = LocalWalkColors.current
    val (icon, instruction) = when (cue.turn) {
        Turn.LEFT -> Icons.Rounded.TurnLeft to "向左转"
        Turn.RIGHT -> Icons.Rounded.TurnRight to "向右转"
        Turn.FINISH -> Icons.Rounded.Flag to "到达目的地入口"
    }
    Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), shadowElevation = 6.dp,
        color = if (c.dark) Color(0xFF283962) else Color(0xFF233863), contentColor = Color.White) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(52.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${cue.toTurn}", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
                    Text(" 米后", fontSize = 16.sp)
                }
                Text(instruction, fontWeight = FontWeight.Medium, fontSize = 16.sp, color = Color(0xFFDFE9FE))
            }
        }
    }
}

@Composable
internal fun GuidanceFooter(cue: Guidance, end: () -> Unit) {
    val c = LocalWalkColors.current
    Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), shadowElevation = 6.dp, color = c.surface) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("约 ${cue.minutes} 分钟", color = c.text, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("剩余 ${cue.remaining} 米", color = c.secondary, fontSize = 14.sp)
            }
            FilledTonalButton(onClick = end, modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.soft, contentColor = c.accent),
                shape = RoundedCornerShape(OrbitTokens.radiusButton)) {
                Text("结束导航", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

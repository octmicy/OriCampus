package cn.edu.xyc.campus.walk.amap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory
import kotlin.math.roundToInt

/** Bitmaps belong to one SDK view. Dragging, opening search and changing points reuse them. */
internal class MapMarkers(private val scale: Float) {
    private val pins = mutableMapOf<Int, BitmapDescriptor>()
    private var dot: BitmapDescriptor? = null

    fun pin(tint: Int): BitmapDescriptor = pins.getOrPut(tint) {
        draw(36, 44) { paint ->
            val outline = Path().apply {
                moveTo(18f, 42f)
                cubicTo(14f, 36f, 3f, 26f, 3f, 17f)
                cubicTo(3f, -3f, 33f, -3f, 33f, 17f)
                cubicTo(33f, 26f, 22f, 36f, 18f, 42f)
                close()
            }
            paint.color = tint
            drawPath(outline, paint)
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            paint.strokeJoin = Paint.Join.ROUND
            drawPath(outline, paint)
            paint.style = Paint.Style.FILL
            drawCircle(18f, 17f, 5.5f, paint)
        }
    }

    fun location(): BitmapDescriptor = dot ?: draw(22, 22) { paint ->
        paint.color = Color.WHITE
        drawCircle(11f, 11f, 10f, paint)
        paint.color = 0xFF3568E3.toInt()
        drawCircle(11f, 11f, 7f, paint)
    }.also { dot = it }

    private fun draw(width: Int, height: Int, block: Canvas.(Paint) -> Unit): BitmapDescriptor {
        val bitmap = Bitmap.createBitmap((width * scale).roundToInt(), (height * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        canvas.block(Paint(Paint.ANTI_ALIAS_FLAG))
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    fun release() {
        pins.values.forEach { runCatching { it.recycle() } }
        pins.clear()
        runCatching { dot?.recycle() }
        dot = null
    }
}

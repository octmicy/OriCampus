package cn.edu.xyc.campus.walk

internal data class DemoCamera(val scale: Float, val left: Float, val top: Float) {
    fun x(p: MapPoint) = left + p.x * scale
    fun y(p: MapPoint) = top + p.y * scale
}

/** The painted area extends 100 units beyond each edge of the 390 x 844 illustration. */
internal data class Viewport(
    val width: Float, val height: Float, val top: Float, val bottom: Float, val density: Float,
) {
    private val base = minOf(width / 390, height / 844)

    fun fit(path: List<MapPoint>): DemoCamera {
        if (path.isEmpty()) return DemoCamera(base, (width - 390 * base) / 2, (height - 844 * base) / 2)
        val l = path.minOf { it.x }
        val r = path.maxOf { it.x }
        val t = path.minOf { it.y }
        val b = path.maxOf { it.y }
        val safeTop = top + 60 * density
        val safeBottom = bottom - 30 * density
        val scale = minOf(base * 1.52f, (width - 88 * density) / maxOf(1, r - l),
            (safeBottom - safeTop) / maxOf(1, b - t)).coerceAtLeast(.1f * density)
        return DemoCamera(scale, (width - (l + r) * scale) / 2, (safeTop + safeBottom - (t + b) * scale) / 2)
    }

    fun follow(position: MapPoint): DemoCamera {
        val scale = base * 1.65f
        return DemoCamera(scale, width / 2 - position.x * scale, top + (bottom - top) * .6f - position.y * scale)
    }

    fun transform(cam: DemoCamera, x: Float, y: Float, dx: Float, dy: Float, zoom: Float): DemoCamera {
        val scale = (cam.scale * zoom).coerceIn(minOf(cam.scale, base * .9f), base * 3.5f)
        val k = scale / cam.scale
        // Small viewports may need more space than the illustration to fit the route.
        // In that case let the user drag until the far edge meets the viewport's centre.
        fun constrain(v: Float, size: Float, far: Int): Float {
            val margin = ((size - (far + 100) * scale) / 2).coerceAtLeast(0f)
            return v.coerceIn(size - far * scale - margin - .01f, 100 * scale + margin + .01f)
        }
        return DemoCamera(scale,
            constrain(x + (cam.left - x) * k + dx, width, 490),
            constrain(y + (cam.top - y) * k + dy, height, 944))
    }
}

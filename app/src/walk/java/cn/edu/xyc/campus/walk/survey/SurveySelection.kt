package cn.edu.xyc.campus.walk.survey

import cn.edu.xyc.campus.walk.amap.MapPoint
import cn.edu.xyc.campus.walk.places.isCampusPoint

/** A tap outside the review area must not leave an old coordinate on the save button. */
internal data class SurveySelection(
    private val original: MapPoint?,
    private val point: MapPoint? = original,
    val outside: Boolean = false,
) {
    val savable get() = point.takeUnless { outside }
    val changed get() = point != original
    fun pick(candidate: MapPoint): SurveySelection = if (isCampusPoint(candidate.lng, candidate.lat)) {
        copy(point = candidate, outside = false)
    } else copy(outside = true)

    fun undo() = if (outside) copy(outside = false) else SurveySelection(original)
}

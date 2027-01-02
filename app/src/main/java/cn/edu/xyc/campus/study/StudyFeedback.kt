package cn.edu.xyc.campus.study

internal val StudyState.homeStart: Long?
    get() = if (enabled && homeCard) pending?.startMs else null

/** 只读已经提交的这一段，不把估算说成闸机确认。 */
internal fun StudyChange?.feedback(): String? {
    if (this == null) return "本次未记录，仍可正常使用电子证"
    val entry = state.entries.lastOrNull()
    return when (notice) {
        null -> null
        StudyNotice.START -> "${studyTime(checkNotNull(entry).startMs)} 开始计时"
        StudyNotice.FINISH -> "本次已计入 ${studyDuration(checkNotNull(entry).countedMs)}"
        StudyNotice.SHORT -> {
            val row = checkNotNull(entry)
            "仅 ${studyDuration(checkNotNull(row.endMs) - row.startMs)}，未计入"
        }
        StudyNotice.MERGED -> "已合并重复亮码。已离馆？取消本段"
        StudyNotice.REPEAT_EXIT -> "已合并重复亮码，未重新计时"
        StudyNotice.EXPIRED -> "超过 12 小时，整段未计入"
        StudyNotice.CLOCK_ERROR -> "设备时间异常，本次未计入"
    }
}

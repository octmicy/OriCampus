package cn.edu.xyc.campus.study

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal val studyZone: ZoneId = ZoneId.of("Asia/Shanghai")
internal fun studyDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(studyZone).toLocalDate()

private const val RETRY_MS = 120_000L
private const val MIN_STUDY_MS = 900_000L
internal const val MAX_STUDY_MS = 43_200_000L

internal enum class StudyKind { ACTIVE, COUNTED, SHORT, UNPAIRED, EXPIRED, CLOCK_ERROR }

internal data class StudyEntry(
    val startMs: Long,
    val endMs: Long? = null,
    val kind: StudyKind = StudyKind.ACTIVE,
    val quickReopen: Boolean = false,
) {
    val date: LocalDate get() = studyDate(startMs)
    val countedMs: Long get() = if (kind == StudyKind.COUNTED) checkNotNull(endMs) - startMs else 0L

    fun finish(end: Long): StudyEntry {
        val duration = end - startMs
        return when {
            duration < 0 -> copy(kind = StudyKind.CLOCK_ERROR)
            studyDate(end) != date -> copy(kind = StudyKind.UNPAIRED)
            duration > MAX_STUDY_MS -> copy(kind = StudyKind.EXPIRED, endMs = end)
            duration < MIN_STUDY_MS -> copy(kind = StudyKind.SHORT, endMs = end)
            else -> copy(kind = StudyKind.COUNTED, endMs = end)
        }
    }
}

internal enum class StudyNotice { START, FINISH, SHORT, MERGED, REPEAT_EXIT, EXPIRED, CLOCK_ERROR }
internal data class StudyChange(val state: StudyState, val notice: StudyNotice? = null, val conflict: Boolean = false)

/** 按发生顺序存储；仅最后一行可以是起点。所有统计只取 countedMs，不另存累计值。 */
internal data class StudyState(
    val enabled: Boolean = false,
    val homeCard: Boolean = false,
    val goalMinutes: Int = 240,
    val entries: List<StudyEntry> = emptyList(),
    val lastOpenId: String? = null,
    val lastAcceptedMs: Long? = null,
    val editableStartMs: Long? = null,
) {
    val pending: StudyEntry? get() = entries.lastOrNull()?.takeIf { it.kind == StudyKind.ACTIVE }

    private fun replaceLast(entry: StudyEntry) = entries.dropLast(1) + entry

    fun expire(now: Long): StudyState {
        val start = pending ?: return this
        val kind = when {
            now < start.startMs -> StudyKind.CLOCK_ERROR
            studyDate(now) != start.date -> StudyKind.UNPAIRED
            now - start.startMs > MAX_STUDY_MS -> StudyKind.EXPIRED
            else -> return this
        }
        // 同日超时只停表，保留上次接受的起点，直到出馆或用户主动关闭记录。
        val waitingForExit = if (kind == StudyKind.EXPIRED) start.startMs else null
        return copy(entries = replaceLast(start.copy(kind = kind)), lastAcceptedMs = waitingForExit, editableStartMs = null)
    }

    fun present(now: Long, openId: String): StudyChange {
        if (!enabled || lastOpenId == openId) return StudyChange(this)
        val s = expire(now).copy(lastOpenId = openId)
        if (pending != null && now < pending!!.startMs) return StudyChange(s, StudyNotice.CLOCK_ERROR)
        val last = s.entries.lastOrNull()
        // 查进度时已经超时也要消耗同日的出馆亮码，不能把它当成下一次入馆。
        if (last?.kind == StudyKind.EXPIRED && last.endMs == null &&
            s.lastAcceptedMs == last.startMs && last.date == studyDate(now) && now >= last.startMs) {
            return StudyChange(s.copy(entries = s.replaceLast(last.copy(endMs = now)), lastAcceptedMs = now), StudyNotice.EXPIRED)
        }
        val previous = s.lastAcceptedMs
        val start = s.pending
        if (previous != null && studyDate(previous) == studyDate(now)) {
            if (now < previous) return StudyChange(s.copy(lastAcceptedMs = null, editableStartMs = null), StudyNotice.CLOCK_ERROR)
            if (now - previous < RETRY_MS) {
                if (start == null) return StudyChange(s, StudyNotice.REPEAT_EXIT)
                return StudyChange(s.copy(entries = s.replaceLast(start.copy(quickReopen = true))), StudyNotice.MERGED)
            }
        }
        if (start == null) {
            return StudyChange(s.copy(entries = s.entries + StudyEntry(now), lastAcceptedMs = now), StudyNotice.START)
        }
        val pair = start.finish(now)
        return StudyChange(
            s.copy(entries = s.replaceLast(pair), lastAcceptedMs = now, editableStartMs = pair.startMs),
            if (pair.kind == StudyKind.COUNTED) StudyNotice.FINISH else StudyNotice.SHORT,
        )
    }

    /** 校验用户点开详情时的原记录。后续已经出现新亮码，不用过期的界面覆盖它。 */
    private fun canEdit(pair: StudyEntry, now: Long): Boolean = enabled &&
        pair.startMs == editableStartMs && pair.endMs != null &&
        pair.kind in setOf(StudyKind.COUNTED, StudyKind.SHORT) &&
        pair.date == studyDate(now) && now >= pair.endMs

    fun undo(pair: StudyEntry, now: Long): StudyState? {
        if (!canEdit(pair, now) || entries.lastOrNull() != pair || now - pair.startMs > MAX_STUDY_MS) return null
        val start = pair.copy(kind = StudyKind.ACTIVE, endMs = null)
        return copy(entries = replaceLast(start), lastAcceptedMs = start.startMs, editableStartMs = null)
    }

    /** 快速进出被合并：改用后一张码作为入馆。最多重配紧随其后的一个未结束起点。 */
    fun restart(pair: StudyEntry, now: Long): StudyState? {
        if (!canEdit(pair, now) || !pair.quickReopen) return null
        val next = pending
        val keep = entries.dropLast(if (next == null) 1 else 2)
        if (entries.getOrNull(keep.size) != pair) return null
        val start = StudyEntry(checkNotNull(pair.endMs))
        if (next == null && now - start.startMs > MAX_STUDY_MS) return null
        val fixed = if (next == null) start else start.finish(next.startMs)
        return copy(entries = keep + fixed, lastAcceptedMs = next?.startMs ?: start.startMs, editableStartMs = null)
    }

    fun remove(entry: StudyEntry): StudyState {
        if (entry !in entries) return this
        return copy(entries = entries - entry, editableStartMs = null,
            lastAcceptedMs = if (entries.last() == entry) null else lastAcceptedMs)
    }

    fun clearHistory() = copy(entries = emptyList(), lastOpenId = null, lastAcceptedMs = null, editableStartMs = null)

    fun withEnabled(value: Boolean): StudyState {
        if (enabled == value) return this
        return copy(enabled = value, entries = if (pending != null) entries.dropLast(1) else entries,
            lastOpenId = null, lastAcceptedMs = null, editableStartMs = null)
    }
}

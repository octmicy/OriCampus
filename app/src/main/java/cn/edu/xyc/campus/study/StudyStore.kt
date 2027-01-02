package cn.edu.xyc.campus.study

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.util.UUID

internal data class StudySnapshot(
    val state: StudyState? = null,
    val readFailed: Boolean = false,
    val missedPresentation: Boolean = false,
    val goalReachedOn: LocalDate? = null,
    val pendingGoal: Boolean = false,
) {
    // 仅处理真实亮码结算。读取历史、调整目标、手动纠错都不能生成新的庆祝事件。
    fun after(change: StudyChange): StudySnapshot {
        val next = change.state
        val saved = copy(state = next, readFailed = false)
        val goalMs = next.goalMinutes * 60_000L
        fun totalOn(day: LocalDate?) = next.entries.sumOf { if (it.date == day) it.countedMs else 0L }
        // 冷启动只恢复最近一天的达标基准，不补播历史；随后撤销再结算也不重复提醒。
        if (state == null && change.notice == null && goalMs > 0L) {
            val day = next.entries.lastOrNull()?.date ?: return saved
            return if (totalOn(day) >= goalMs) saved.copy(goalReachedOn = day) else saved
        }
        if (change.notice == StudyNotice.FINISH && goalMs > 0L) {
            val pair = next.entries.last()
            val day = pair.date
            val total = totalOn(day)
            if (day != goalReachedOn && total >= goalMs && total - pair.countedMs < goalMs) {
                return saved.copy(goalReachedOn = day, pendingGoal = true)
            }
        }
        if (pendingGoal && (next.goalMinutes != state?.goalMinutes || !next.enabled || totalOn(goalReachedOn) < goalMs)) {
            return saved.copy(pendingGoal = false)
        }
        return saved
    }
}

/** 每个账号只持有一个实例。写入属于应用而非弹窗；关页面仅停止观察，不取消已经提交的操作。 */
internal class StudyStore(private val disk: StudyStorage) {
    companion object {
        private val stores = mutableMapOf<String, StudyStore>()

        @Synchronized
        fun forAccount(context: Context, account: String): StudyStore? {
            if (account.isBlank()) return null
            return stores.getOrPut(account) {
                StudyStore(StudyStorage(context.applicationContext.noBackupFilesDir, account))
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val committed = MutableStateFlow(StudySnapshot())
    val snapshot = committed.asStateFlow()

    init { update { it } }

    fun present(now: Long, id: String) = transact(presentation = true) { it.present(now, id) }
    fun acknowledgeMissed() = committed.update { it.copy(missedPresentation = false) }

    /** 当前进程内按账号消费一次；不把界面动效写进学习账本。 */
    fun takeGoalReached(today: LocalDate): Boolean {
        val before = committed.getAndUpdate { if (it.pendingGoal) it.copy(pendingGoal = false) else it }
        return before.pendingGoal && before.goalReachedOn == today
    }

    fun refresh(now: Long) = update { it.expire(now) }
    fun update(transform: (StudyState) -> StudyState) = transact { StudyChange(transform(it)) }

    /** 编辑必须与用户确认时的预览一致；后续亮码或过期后，要求重新确认。 */
    fun edit(expected: StudyState, now: Long, transform: (StudyState) -> StudyState?) = transact { current ->
        val latest = current.expire(now)
        val changed = if (latest == expected) transform(latest) else null
        StudyChange(changed ?: latest, conflict = changed == null)
    }

    // 事务内没有挂起点，读、变更、同步写入和发布按提交顺序进行。null 表示未能落盘。
    private fun transact(presentation: Boolean = false, change: (StudyState) -> StudyChange): Deferred<StudyChange?> = writer.async {
        try {
            val old = committed.value.state ?: disk.read()
            val result = change(old)
            if (old != result.state) disk.write(result.state)
            committed.update { it.after(result) }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 文件损坏时不能拿空账本覆盖历史；写入失败也不发布乐观结果。
            committed.update { it.copy(readFailed = it.state == null, missedPresentation = it.missedPresentation || presentation) }
            null
        }
    }
}

/** 同一张电子证的原生首帧、网页回退、自动刷新共用此闸门。 */
internal class StudyOpening(private val store: StudyStore, private val id: String = UUID.randomUUID().toString()) {
    private var consumed = false

    @Synchronized
    fun shown(now: Long): Deferred<StudyChange?>? {
        if (consumed) return null
        consumed = true
        return store.present(now, id)
    }
}

/** 仅由前台生命周期调用。先快后慢，弱网下继续等待；离开页面或进后台时取消。 */
internal suspend fun awaitStudyDisplay(
    pause: suspend (Long) -> Unit = { delay(it) },
    rendered: suspend () -> Boolean,
) {
    var attempts = 0
    while (true) {
        currentCoroutineContext().ensureActive()
        if (rendered()) return
        pause(if (++attempts <= 100) 60L else 500L)
    }
}

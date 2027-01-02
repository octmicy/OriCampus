package cn.edu.xyc.campus.study

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64

/** 目录由 Android 侧传入 noBackupFilesDir。不存学号、姓名、码图或任何登录数据。 */
internal class StudyStorage(dir: File, account: String) {
    private val file: File

    init {
        require(account.isNotBlank())
        val key = MessageDigest.getInstance("SHA-256").digest(account.toByteArray())
        file = File(dir, "study-${Base64.getUrlEncoder().withoutPadding().encodeToString(key)}.json")
    }

    fun read(): StudyState {
        if (Files.notExists(file.toPath())) return StudyState()
        val root = JSONObject(file.readText())
        require(root.getInt("version") == 1)
        val rows = root.getJSONArray("entries")
        return StudyState(
            enabled = root.getBoolean("enabled"),
            homeCard = root.getBoolean("homeCard"),
            goalMinutes = root.getInt("goalMinutes"),
            lastOpenId = if (root.isNull("opening")) null else root.getString("opening"),
            lastAcceptedMs = root.optionalTime("accepted"),
            editableStartMs = root.optionalTime("editable"),
            entries = List(rows.length()) { i ->
                val row = rows.getJSONObject(i)
                val entry = StudyEntry(
                    startMs = row.getLong("start"),
                    endMs = row.optionalTime("end"),
                    kind = StudyKind.valueOf(row.getString("kind")),
                    quickReopen = row.optBoolean("quick"),
                )
                when (entry.kind) {
                    StudyKind.ACTIVE -> require(i == rows.length() - 1 && entry.endMs == null)
                    StudyKind.COUNTED, StudyKind.SHORT -> require(entry.finish(checkNotNull(entry.endMs)) == entry)
                    else -> Unit
                }
                entry
            },
        )
    }

    private fun JSONObject.optionalTime(key: String) = if (isNull(key)) null else getLong(key)

    fun write(state: StudyState) {
        val rows = JSONArray()
        state.entries.forEach { entry ->
            rows.put(JSONObject().apply {
                put("start", entry.startMs)
                put("end", entry.endMs)
                put("kind", entry.kind.name)
                if (entry.quickReopen) put("quick", true)
            })
        }
        val bytes = JSONObject().apply {
            put("version", 1)
            put("enabled", state.enabled)
            put("homeCard", state.homeCard)
            put("goalMinutes", state.goalMinutes)
            put("opening", state.lastOpenId)
            put("accepted", state.lastAcceptedMs)
            put("editable", state.editableStartMs)
            put("entries", rows)
        }.toString().toByteArray()

        // 同一账号只有一个串行写入者。进程中断时，下次读取的是完整的旧文件或新文件。
        val temp = File(file.parentFile, "${file.name}.tmp")
        try {
            FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}

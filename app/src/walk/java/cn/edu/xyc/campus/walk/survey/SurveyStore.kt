package cn.edu.xyc.campus.walk.survey

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** All IO is user initiated apart from loading our own place list and the local survey overlay. */
internal class SurveyStore(private val app: Context) {
    private val progress = AtomicFile(File(app.noBackupFilesDir, "campus-survey-v1.json"))

    suspend fun load(): SurveyBook = withContext(Dispatchers.IO) {
        fun asset(name: String) = app.assets.open("walk/$name").bufferedReader().use { it.readText() }
        val book = SurveyBook.fromAsset(asset("survey.json"), asset("rooms.tsv"))
        val file = progress.baseFile
        if (file.exists() || File("${file.path}.bak").exists()) {
            book.restore(progress.openRead().bufferedReader().use { it.readText() })
        } else book
    }

    suspend fun persist(book: SurveyBook) = withContext(Dispatchers.IO) {
        val bytes = book.snapshot().toByteArray()
        val out = progress.startWrite()
        try {
            out.write(bytes)
            progress.finishWrite(out)
        } catch (error: Exception) {
            progress.failWrite(out)
            throw error
        }
        // Some Android versions only log a failed rename in finishWrite().
        check(progress.readFully().contentEquals(bytes))
    }

    /** No login or sync. Only called after the explicit local-import button. */
    suspend fun localNames(): List<String> = withContext(Dispatchers.IO) {
        val file = File(app.filesDir, "schedule_cache.json")
        if (!file.isFile) return@withContext emptyList()
        require(file.length() <= 8_000_000)
        cachedRoomNames(file.readText()).filter(::validLabel)
    }

    suspend fun export(book: SurveyBook, uri: Uri) = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        checkNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(book.export()) }
    }
}

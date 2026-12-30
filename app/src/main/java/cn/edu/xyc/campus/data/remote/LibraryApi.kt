package cn.edu.xyc.campus.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 原生界面直接持有的两张已解码位图和动态条码文本；只在内存存活，不落盘。 */
data class CredentialSnapshot(
    val name: String,
    val barcodeText: String,
    val qrBitmap: Bitmap,
    val odBitmap: Bitmap,
    val fetchedAtMonoMs: Long,
)

object LibraryApi {
    /**
     * 串行化所有原生取码：任意时刻只有一个 getQrCodeAndOdCode 在飞。
     * 与 WebView 的互斥由 CredentialHostDialog 的单一模式保证（同一时刻只显示其中一种）。
     */
    private val codeMutex = Mutex()

    private val client by lazy {
        CampusHttp.client.newBuilder()
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchCredential(auth: LibraryAuth): CredentialSnapshot = codeMutex.withLock {
        withContext(Dispatchers.IO) {
            val request = LibraryCredentialProtocol.buildCredentialRequest(auth)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 401 || response.code == 403) {
                        throw LibraryAuthInvalidException("http_${response.code}")
                    }
                    throw IOException("http_${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val payload = LibraryCredentialProtocol.parseCredentialResponse(body)
                val qrBytes = LibraryCredentialProtocol.decodePngDataUrl(payload.qrDataUrl)
                val odBytes = LibraryCredentialProtocol.decodePngDataUrl(payload.odDataUrl)
                val qr = BitmapFactory.decodeByteArray(qrBytes, 0, qrBytes.size)
                    ?: throw LibrarySchemaException("qr_png_decode_failed")
                val od = BitmapFactory.decodeByteArray(odBytes, 0, odBytes.size)
                    ?: throw LibrarySchemaException("od_png_decode_failed")
                CredentialSnapshot(
                    name = payload.name,
                    barcodeText = payload.barcodeText,
                    qrBitmap = qr,
                    odBitmap = od,
                    fetchedAtMonoMs = SystemClock.elapsedRealtime(),
                )
            }
        }
    }

    /**
     * 借阅同步不再只能依赖 WebView 里的 JS fetch。失败不影响电子证展示；
     * 首次 WebView 引导仍保留原有同步，作为该接口改版时的兜底。
     */
    suspend fun fetchLoans(auth: LibraryAuth): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val request = LibraryCredentialProtocol.buildLoansRequest(auth)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("http_${response.code}")
                response.body?.string().orEmpty().also {
                    if (it.isBlank()) throw IOException("empty_loans_body")
                }
            }
        }
    }
}

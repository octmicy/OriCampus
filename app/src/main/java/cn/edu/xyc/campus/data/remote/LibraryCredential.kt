package cn.edu.xyc.campus.data.remote

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Base64

/** 图书馆短会话：jwt 由 libsp 落地后下发，约 24 小时有效；headerName 必须使用服务端给出的名字。 */
data class LibraryAuth(
    val jwt: String,
    val headerName: String,
    val expiresAtSec: Long,
) {
    fun isUsableAt(nowSec: Long = System.currentTimeMillis() / 1_000L): Boolean =
        jwt.isNotBlank() && headerName.isNotBlank() && expiresAtSec > nowSec + 30L
}

data class LibraryCredentialPayload(
    val name: String,
    val qrDataUrl: String,
    val odDataUrl: String,
    val barcodeText: String,
)

/** 鉴权被拒、data:null、业务 success=false：这类失败应清掉本地 JWT 并切回官方 WebView。 */
class LibraryAuthInvalidException(message: String) : Exception(message)

/** 接口结构/图片格式与已实测版本不一致：同样交给官方 WebView，避免把异常数据画成坏码。 */
class LibrarySchemaException(message: String) : Exception(message)

/**
 * 电子证原生协议的纯 Kotlin 部分，便于在 JVM 单测覆盖。
 * 这里不执行网络请求，也不接触 Android Keystore / CookieManager。
 */
object LibraryCredentialProtocol {
    const val LIBRARY_HOST = "mfindxyc.libsp.cn"
    const val CODE_URL = "https://$LIBRARY_HOST/find/findConfig/getQrCodeAndOdCode"
    const val LOAN_URL = "https://$LIBRARY_HOST/find/loanInfo/loanList"
    const val PNG_DATA_PREFIX = "data:image/png;base64,"

    /** 官方实测有效约 60 秒；55 秒发起替换，旧码在 60 秒前仍保留到新图可用。 */
    const val CODE_VALID_MS = 60_000L
    const val CODE_REFRESH_AFTER_MS = 55_000L

    private val PNG_MAGIC = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )

    /** 只读取 JWT 载荷里的 exp 做本地过期提示；不验证签名，也不信任它替代服务端鉴权。 */
    fun parseJwtExpirySeconds(jwt: String): Long? = runCatching {
        val parts = jwt.split('.')
        if (parts.size < 2) return@runCatching null
        val raw = parts[1]
        val padded = raw + "=".repeat((4 - raw.length % 4) % 4)
        val bytes = Base64.getUrlDecoder().decode(padded)
        val exp = JSONObject(String(bytes, Charsets.UTF_8)).optLong("exp", 0L)
        exp.takeIf { it > 0L }
    }.getOrNull()

    /** CookieManager.getCookie() 的返回串 → LibraryAuth；缺 jwt/jwtHeader/exp 时返回 null。 */
    fun parseLibraryAuthCookies(raw: String?): LibraryAuth? {
        if (raw.isNullOrBlank()) return null
        val pairs = raw.split(';').mapNotNull { part ->
            val at = part.indexOf('=')
            if (at <= 0) null else part.substring(0, at).trim() to part.substring(at + 1).trim()
        }.toMap()
        val jwt = pairs["jwt"].orEmpty()
        val headerName = pairs["jwtHeader"].orEmpty()
        if (jwt.isBlank() || headerName.isBlank()) return null
        val exp = parseJwtExpirySeconds(jwt) ?: return null
        return LibraryAuth(jwt = jwt, headerName = headerName, expiresAtSec = exp)
    }

    fun buildCredentialRequest(auth: LibraryAuth): Request =
        Request.Builder()
            .url(CODE_URL)
            .header(auth.headerName, auth.jwt)
            .header("Accept", "application/json, text/plain, */*")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()

    fun buildLoansRequest(auth: LibraryAuth): Request =
        Request.Builder()
            .url(LOAN_URL)
            .header(auth.headerName, auth.jwt)
            .header("Accept", "application/json, text/plain, */*")
            .post("{\"page\":1,\"rows\":50}".toRequestBody("application/json".toMediaType()))
            .build()

    fun parseCredentialResponse(body: String): LibraryCredentialPayload {
        val root = try {
            JSONObject(body)
        } catch (t: Throwable) {
            throw LibrarySchemaException("response_not_json")
        }
        if (!root.optBoolean("success", false)) {
            throw LibraryAuthInvalidException("business_rejected_${root.optString("errCode")}")
        }
        val data = root.optJSONObject("data")
            ?: throw LibraryAuthInvalidException("empty_data")
        val qr = data.optString("qrCode").trim()
        val od = data.optString("odCode").trim()
        if (!qr.startsWith(PNG_DATA_PREFIX) || !od.startsWith(PNG_DATA_PREFIX)) {
            throw LibrarySchemaException("missing_png_data")
        }
        return LibraryCredentialPayload(
            name = data.optString("name").trim(),
            qrDataUrl = qr,
            odDataUrl = od,
            barcodeText = data.optString("userBarcodeDyn").trim(),
        )
    }

    /** 解码并验证 PNG 魔数；像素解码由 LibraryApi 在 Android 端继续确认。 */
    fun decodePngDataUrl(dataUrl: String): ByteArray {
        if (!dataUrl.startsWith(PNG_DATA_PREFIX)) {
            throw LibrarySchemaException("not_png_data_url")
        }
        val encoded = dataUrl.removePrefix(PNG_DATA_PREFIX).trim()
        val bytes = try {
            Base64.getMimeDecoder().decode(encoded)
        } catch (t: Throwable) {
            throw LibrarySchemaException("invalid_base64")
        }
        if (bytes.size < PNG_MAGIC.size || !bytes.copyOfRange(0, PNG_MAGIC.size).contentEquals(PNG_MAGIC)) {
            throw LibrarySchemaException("invalid_png_magic")
        }
        return bytes
    }
}

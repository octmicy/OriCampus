package cn.edu.xyc.campus.data.local

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import cn.edu.xyc.campus.data.remote.LibraryAuth

data class StoredCredential(
    val account: String,
    val password: String,
)

/**
 * 加密凭证存储：Android Keystore 主密钥 + EncryptedSharedPreferences。
 * 解决"清理后台后需重新输入账号密码"的问题——启动时静默重登。
 */
object CredStore {

    private const val FILE = "xyc_secure_prefs"
    private const val KEY_ACCOUNT = "account"
    private const val KEY_PASSWORD = "password"
    private const val KEY_LIBRARY_JWT = "library_jwt"
    private const val KEY_LIBRARY_HEADER = "library_jwt_header"
    private const val KEY_LIBRARY_EXP = "library_jwt_exp"
    private const val KEY_LIBRARY_ACCOUNT = "library_account"

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val prefs by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun save(account: String, password: String) {
        prefs.edit()
            .putString(KEY_ACCOUNT, account)
            .putString(KEY_PASSWORD, password)
            .apply()
    }

    fun load(): StoredCredential? {
        val acc = prefs.getString(KEY_ACCOUNT, null) ?: return null
        val pwd = prefs.getString(KEY_PASSWORD, null) ?: return null
        if (acc.isBlank() || pwd.isBlank()) return null
        return StoredCredential(acc, pwd)
    }

    /**
     * JWT 与账号密码同在 Keystore 保护的 EncryptedSharedPreferences 中，退出登录时随 clear() 一起消失。
     * 绑定账号读取，换账号后不会沿用上一人的图书馆会话。
     */
    fun saveLibraryAuth(account: String, auth: LibraryAuth) {
        if (account.isBlank() || !auth.isUsableAt()) return
        prefs.edit()
            .putString(KEY_LIBRARY_ACCOUNT, account)
            .putString(KEY_LIBRARY_JWT, auth.jwt)
            .putString(KEY_LIBRARY_HEADER, auth.headerName)
            .putLong(KEY_LIBRARY_EXP, auth.expiresAtSec)
            .apply()
    }

    fun loadLibraryAuth(account: String): LibraryAuth? {
        if (account.isBlank()) return null
        if (prefs.getString(KEY_LIBRARY_ACCOUNT, null) != account) return null
        val jwt = prefs.getString(KEY_LIBRARY_JWT, null).orEmpty()
        val header = prefs.getString(KEY_LIBRARY_HEADER, null).orEmpty()
        val exp = prefs.getLong(KEY_LIBRARY_EXP, 0L)
        return LibraryAuth(jwt, header, exp).takeIf { it.isUsableAt() }
    }

    fun clearLibraryAuth() {
        prefs.edit()
            .remove(KEY_LIBRARY_JWT)
            .remove(KEY_LIBRARY_HEADER)
            .remove(KEY_LIBRARY_EXP)
            .remove(KEY_LIBRARY_ACCOUNT)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}

package com.looper.music.features.microg

import android.content.Context
import com.looper.music.platform.SecretBox
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One signed-in Google account: `music.youtube.com` cookies obtained via
 * WebView login, microG web sign-in link, or pasted cookie header.
 */
@Serializable
data class AuthSession(
    val cookie: String,
    val accountName: String? = null,
    val avatarUrl: String? = null,
    val microgAccount: String? = null,
) {
    val displayName: String?
        get() = accountName

    /** SAPISID or its `__Secure-3PAPISID` twin. */
    val sapisid: String?
        get() = extractCookie("SAPISID") ?: extractCookie("__Secure-3PAPISID")

    val isValid: Boolean
        get() = !sapisid.isNullOrBlank()

    fun withName(name: String?, avatar: String? = null): AuthSession = copy(
        accountName = name ?: accountName,
        avatarUrl = avatar ?: avatarUrl,
    )

    private fun extractCookie(name: String): String? {
        for (part in cookie.split(';')) {
            val idx = part.indexOf('=')
            if (idx > 0 && part.substring(0, idx).trim() == name) {
                val v = part.substring(idx + 1).trim()
                return v.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    companion object {
        private val COOKIE_PREFIX = Regex("""^cookie:\s*""", RegexOption.IGNORE_CASE)
        private val NEWLINES = Regex("""[\r\n]+""")

        fun fromCookieHeader(
            header: String,
            displayName: String? = null,
            microgAccount: String? = null,
            avatarUrl: String? = null,
        ): AuthSession? {
            val cleaned = header
                .trim()
                .replaceFirst(COOKIE_PREFIX, "")
                .replace(NEWLINES, "")
            val session = AuthSession(
                cookie = cleaned,
                accountName = displayName,
                avatarUrl = avatarUrl,
                microgAccount = microgAccount,
            )
            return if (session.isValid) session else null
        }
    }
}

/**
 * Persists [AuthSession] outside `AppJsonStore` (so secrets never land in backups),
 * sealed with [SecretBox] (`AndroidKeyStore` AES-256-GCM) in `<filesDir>/account_session`.
 */
@Singleton
class AuthStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val sessionFile: File by lazy { File(context.filesDir, "account_session") }
    private val legacySessionFile: File by lazy { File(context.filesDir, "account_session.enc") }

    suspend fun load(): AuthSession? = withContext(Dispatchers.IO) {
        loadFrom(sessionFile) ?: loadFrom(legacySessionFile)?.also { migrated ->
            runCatching {
                save(migrated)
                legacySessionFile.delete()
            }
        }
    }

    fun loadSync(): AuthSession? =
        loadFrom(sessionFile) ?: loadFrom(legacySessionFile)

    private fun loadFrom(file: File): AuthSession? {
        if (!file.exists()) return null
        val sealed = runCatching { file.readText() }.getOrNull() ?: return null
        val plain = SecretBox.open(sealed) ?: return null
        val decoded = runCatching { json.decodeFromString<AuthSession>(plain) }.getOrNull() ?: return null
        return if (decoded.isValid) decoded else null
    }

    suspend fun save(session: AuthSession) = withContext(Dispatchers.IO) {
        saveSync(session)
    }

    fun saveSync(session: AuthSession) {
        runCatching {
            val encoded = json.encodeToString(session)
            sessionFile.writeText(SecretBox.seal(encoded))
            if (legacySessionFile.exists()) legacySessionFile.delete()
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        clearSync()
    }

    fun clearSync() {
        runCatching {
            if (sessionFile.exists()) sessionFile.delete()
            if (legacySessionFile.exists()) legacySessionFile.delete()
        }
    }
}

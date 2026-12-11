package com.looper.music.features.microg

import android.webkit.CookieManager
import com.looper.music.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

enum class AuthStatus {
    SignedOut,
    Authenticating,
    SignedIn,
    Expired,
}

data class AuthState(
    val status: AuthStatus = AuthStatus.SignedOut,
    val session: AuthSession? = null,
    val error: String? = null,
)

/**
 * Manages the active signed-in Google account session that signs `music.youtube.com` calls.
 * Streams (`/player`) never send account credentials.
 */
typealias AuthNotifier = AccountAuth

@Singleton
class AccountAuth @Inject constructor(
    private val authStore: AuthStore,
    private val settingsRepository: SettingsRepository,
) {
    private val _state = MutableStateFlow(initInitialState())
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val _sessionFlow = MutableStateFlow(_state.value.session)
    val sessionFlow: StateFlow<AuthSession?> = _sessionFlow.asStateFlow()

    @Volatile
    private var activeSession: AuthSession? = _state.value.session
    private val restoreMutex = Mutex()
    private val restored = AtomicBoolean(_state.value.session != null)

    val signedIn: Boolean
        get() = _state.value.status == AuthStatus.SignedIn

    val currentSession: AuthSession?
        get() = activeSession

    private fun initInitialState(): AuthState {
        val saved = authStore.loadSync()
        return if (saved != null) {
            AuthState(status = AuthStatus.SignedIn, session = saved)
        } else {
            AuthState(status = AuthStatus.SignedOut)
        }
    }

    /** Loads the persisted session once if not already in memory. */
    suspend fun restore() {
        if (restored.get()) return
        restoreMutex.withLock {
            if (restored.get()) return
            val saved = authStore.load()
            if (saved != null && activeSession == null && _state.value.status == AuthStatus.SignedOut) {
                activeSession = saved
                _sessionFlow.value = saved
                _state.value = AuthState(status = AuthStatus.SignedIn, session = saved)
            }
            restored.set(true)
        }
    }

    /**
     * Headers that sign a `music.youtube.com` call (`Cookie`, `Authorization` `SAPISIDHASH`,
     * `X-Goog-AuthUser`). Returns an empty map when signed out or `useAccount` is disabled.
     */
    suspend fun headers(useAccountOverride: Boolean? = null): Map<String, String> {
        restore()
        val session = activeSession ?: return emptyMap()
        val sid = session.sapisid ?: return emptyMap()
        val useAccount = useAccountOverride ?: settingsRepository.settings.first().useAccount
        if (!useAccount) return emptyMap()
        return mapOf(
            "Cookie" to session.cookie,
            "Authorization" to SapisidHasher.generateHeader(sid),
            "X-Goog-AuthUser" to "0",
        )
    }

    /**
     * Handles HTTP 401 on an authenticated call. Cookie sessions cannot be renewed in the
     * background, so the session transitions to [AuthStatus.Expired].
     */
    suspend fun recover(): Boolean {
        val session = activeSession ?: return false
        activeSession = null
        _sessionFlow.value = null
        _state.value = AuthState(status = AuthStatus.Expired, session = session)
        return false
    }

    /** Temporarily uses [session] for verification before committing it to [AuthStore]. */
    fun trial(session: AuthSession) {
        restored.set(true)
        activeSession = session
        _sessionFlow.value = session
        _state.value = AuthState(status = AuthStatus.Authenticating, session = session)
    }

    /** Persists and activates [session]. */
    suspend fun commit(session: AuthSession) {
        restored.set(true)
        authStore.save(session)
        activeSession = session
        _sessionFlow.value = session
        _state.value = AuthState(status = AuthStatus.SignedIn, session = session)
    }

    /** Synchronous commit helper for callers such as legacy `InnerTubeClient.saveSession`. */
    fun commitSync(session: AuthSession?) {
        restored.set(true)
        if (session == null) {
            authStore.clearSync()
            activeSession = null
            _sessionFlow.value = null
            _state.value = AuthState(status = AuthStatus.SignedOut)
        } else {
            authStore.saveSync(session)
            activeSession = session
            _sessionFlow.value = session
            _state.value = AuthState(status = AuthStatus.SignedIn, session = session)
        }
    }

    /** Reverts a failed sign-in back to the saved session, if any. */
    suspend fun abort(error: String? = null) {
        val saved = authStore.load()
        activeSession = saved
        _sessionFlow.value = saved
        _state.value = if (saved == null) {
            AuthState(status = AuthStatus.SignedOut, error = error)
        } else {
            AuthState(status = AuthStatus.SignedIn, session = saved, error = error)
        }
    }

    /** Clears stored session and WebView cookies. */
    suspend fun signOut() {
        activeSession = null
        _sessionFlow.value = null
        authStore.clear()
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        _state.value = AuthState(status = AuthStatus.SignedOut)
    }
}

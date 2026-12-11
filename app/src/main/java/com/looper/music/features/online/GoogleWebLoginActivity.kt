package com.looper.music.features.online

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import com.looper.music.BuildConfig
import com.looper.music.features.microg.AccountAuth
import com.looper.music.features.microg.AuthSession
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * In-app Google WebView login for YouTube Music (`github` flavor only).
 * Clears cookies before sign-in, watches navigation to `music.youtube.com`,
 * extracts `SAPISID` / `__Secure-3PAPISID` cookies, and persists via [AccountAuth].
 */
@AndroidEntryPoint
class GoogleWebLoginActivity : ComponentActivity() {
    @Inject
    lateinit var accountAuth: AccountAuth

    @Inject
    lateinit var innerTube: InnerTubeClient

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.ENABLE_ONLINE_STREAMING) {
            finish()
            return
        }

        val startUrl = intent.getStringExtra(EXTRA_START_URL)
            ?: DEFAULT_LOGIN_URL
        val microgAccount = intent.getStringExtra(EXTRA_MICROG_ACCOUNT)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = MOBILE_CHROME_UA
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (url != null && (url.contains("music.youtube.com") || url.contains("www.youtube.com"))) {
                        cookieManager.flush()
                        val rawCookies = cookieManager.getCookie("https://music.youtube.com")
                            ?: cookieManager.getCookie(url)
                        if (!rawCookies.isNullOrBlank()) {
                            val session = AuthSession.fromCookieHeader(
                                header = rawCookies,
                                microgAccount = microgAccount,
                            )
                            if (session != null && session.isValid) {
                                innerTube.saveSession(session)
                                setResult(
                                    RESULT_OK,
                                    Intent().putExtra(EXTRA_COOKIE_RESULT, session.cookie),
                                )
                                finish()
                            }
                        }
                    }
                }
            }
        }
        setContentView(webView)

        cookieManager.removeAllCookies {
            cookieManager.flush()
            webView.loadUrl(startUrl)
        }
    }

    companion object {
        const val EXTRA_START_URL = "start_url"
        const val EXTRA_MICROG_ACCOUNT = "microg_account"
        const val EXTRA_COOKIE_RESULT = "cookie_result"
        private const val DEFAULT_LOGIN_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"
        private const val MOBILE_CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}

/**
 * 1:1 port of `WebLoginScreen` (`lib/features/microg/presentation/screens/web_login_screen.dart`).
 */
@Composable
fun WebLoginScreen(
    startUrl: String = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F",
    onCookiesCaptured: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        val cookies = CookieManager.getInstance().getCookie("https://music.youtube.com")
                        if (!cookies.isNullOrBlank() && cookies.contains("SAPISID")) {
                            onCookiesCaptured(cookies)
                        }
                    }
                }
                loadUrl(startUrl)
            }
        },
    )
}

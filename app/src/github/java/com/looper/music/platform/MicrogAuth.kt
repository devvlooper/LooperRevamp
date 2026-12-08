package com.looper.music.platform

import android.accounts.Account
import android.accounts.AccountManager
import android.accounts.AccountManagerCallback
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import java.util.concurrent.atomic.AtomicBoolean

data class MicrogDetection(
    val variant: String,
    val packageName: String? = null,
    val accountType: String? = null,
)

/**
 * Google sign-in for online music (github flavor).
 * Talks to microG / ReVanced GmsCore through AccountManager and reads WebView cookies.
 */
class MicrogAuth(private val activity: Activity) {
    companion object {
        private const val CHOOSE_REQUEST_CODE = 9277
        private val GMS_PACKAGES = listOf(
            "app.revanced.android.gms",
            "com.google.android.gms",
            "com.mgoogle.android.gms",
        )
        private const val YTM_PACKAGE = "com.google.android.apps.youtube.music"
        private const val YTM_CERT =
            "MIIDuzCCAqOgAwIBAgIJAKEkO2fQIFpxMA0GCSqGSIb3DQEBBQUAMHQxCzAJBgNVBAYTAlVTMRMwEQYDVQQIDApDYWxpZm9ybmlh" +
                "MRYwFAYDVQQHDA1Nb3VudGFpbiBWaWV3MRQwEgYDVQQKDAtHb29nbGUgSW5jLjEQMA4GA1UECwwHQW5kcm9pZDEQMA4GA1UEAwwH" +
                "eXRtdXNpYzAeFw0xNDEwMTAxOTE4MTBaFw00MjAyMjUxOTE4MTBaMHQxCzAJBgNVBAYTAlVTMRMwEQYDVQQIDApDYWxpZm9ybmlh" +
                "MRYwFAYDVQQHDA1Nb3VudGFpbiBWaWV3MRQwEgYDVQQKDAtHb29nbGUgSW5jLjEQMA4GA1UECwwHQW5kcm9pZDEQMA4GA1UEAwwH" +
                "eXRtdXNpYzCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAN7ZdAMBV+hqhqAbyQEUKGlsQzy471NGE1LpYeq9rQVbZyBr" +
                "EjcEahgotjB1Dv30cq5J8vBjgkH1MsF4yKHjfqtKTZH0SfxecgFVixinzuiqiE7Y2NhqVy/Dq9BT4NaD0Eae1y3bKoux3Apgnxwc" +
                "NXR0TD7/vKcdxe0jF9PwBAMTdmESXP/oXWwYyxKH0hVjxPdVUUsns3TfBd3Zie//DoSdthYyHZs9pU4ZPARa/SM4VLR1+wnOynl3" +
                "+ODhcxsnvM9J3csBAjIoVSKH2WmoQuZKYz/ef3ran6o5shljJ5RaW3uUsQlmgwFhdsndTL8kFgTtZ6ihp33FQMdjPTkMkWMCAwEA" +
                "AaNQME4wHQYDVR0OBBYEFJIbStuhYWO9Xi9hkfJdPn0gz0dBMB8GA1UdIwQYMBaAFJIbStuhYWO9Xi9hkfJdPn0gz0dBMAwGA1Ud" +
                "EwQFMAMBAf8wDQYJKoZIhvcNAQEFBQADggEBAK/aUW/U2lkTQJDLafac6HkNWWBtSyGTZO2P/mduXudzLBZgTKooKl7FT3EkCFvi" +
                "/vMsakGCwDf/xIg1Glv0PVdx29IzTQzHKRBjpy4eBeD4r0RodvamX/O5w510hDihU5JrO8UsiNWtA6mB0vVSUcFQUSMw5tlqeW3O" +
                "Z0v+gq2kmJKQNBwDoHX9i1tlIPdVKlzXzIMa9rux3U5wNDDTgSdkkaf3gXIB9yr4Z+YPS/WuEAzXCzgEBiayDO/SAObuefIu75BH" +
                "rfEkUIlqsGT764bx2HhrVxI2x3EZcuqvkbfslErKb8mcaBNtapkgFrsd81z/cJ9X3zeq4xYfiaEUEm4="
    }

    private val am = AccountManager.get(activity)
    private val main = Handler(Looper.getMainLooper())
    private var pendingChoose: ((String?) -> Unit)? = null

    fun detect(): MicrogDetection {
        var playServices = false
        for (pkg in GMS_PACKAGES) {
            if (!installed(pkg)) continue
            if (pkg == "com.google.android.gms" && !isMicrog(pkg)) {
                playServices = true
                continue
            }
            val type = am.authenticatorTypes.firstOrNull { it.packageName == pkg }?.type ?: continue
            val variant = when (pkg) {
                "app.revanced.android.gms" -> "revanced"
                "com.mgoogle.android.gms" -> "vanced"
                else -> "microg"
            }
            return MicrogDetection(variant = variant, packageName = pkg, accountType = type)
        }
        return MicrogDetection(variant = if (playServices) "playServices" else "none")
    }

    private fun installed(pkg: String) = try {
        activity.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun isMicrog(pkg: String) = try {
        activity.packageManager.getActivityInfo(ComponentName(pkg, "org.microg.gms.ui.SettingsActivity"), 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun chooseAccount(type: String, onChosen: (String?) -> Unit) {
        pendingChoose?.invoke(null)
        pendingChoose = onChosen
        val intent = AccountManager.newChooseAccountIntent(null, null, arrayOf(type), null, null, null, null)
        try {
            activity.startActivityForResult(intent, CHOOSE_REQUEST_CODE)
        } catch (_: Exception) {
            pendingChoose = null
            onChosen(null)
        }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != CHOOSE_REQUEST_CODE) return false
        val cb = pendingChoose ?: return true
        pendingChoose = null
        cb(if (resultCode == Activity.RESULT_OK) data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME) else null)
        return true
    }

    fun token(name: String, type: String, scope: String, onResult: (Result<String>) -> Unit) {
        val account = Account(name, type)
        val options = Bundle().apply {
            putString("overridePackage", YTM_PACKAGE)
            putByteArray("overrideCertificate", Base64.decode(YTM_CERT, Base64.DEFAULT))
        }
        val replied = AtomicBoolean(false)
        main.postDelayed({
            if (replied.compareAndSet(false, true)) {
                onResult(Result.failure(IllegalStateException("timeout")))
            }
        }, 30_000)
        val callback = AccountManagerCallback<Bundle> { future ->
            val outcome = try {
                val token = future.result.getString(AccountManager.KEY_AUTHTOKEN)
                if (token != null) Result.success(token) else Result.failure(IllegalStateException("no token"))
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (replied.compareAndSet(false, true)) onResult(outcome)
        }
        am.getAuthToken(account, scope, options, activity, callback, main)
    }

    fun webCookies(url: String): String? {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.flush()
        return cm.getCookie(url)
    }

    fun clearWebCookies(onDone: () -> Unit) {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        val replied = AtomicBoolean(false)
        main.postDelayed({ if (replied.compareAndSet(false, true)) onDone() }, 1500)
        cm.removeAllCookies {
            cm.flush()
            if (replied.compareAndSet(false, true)) onDone()
        }
    }
}

package com.looper.music.platform

import android.app.Activity
import android.content.Intent

data class MicrogDetection(
    val variant: String,
    val packageName: String? = null,
    val accountType: String? = null,
)

/** Play build: online music is disabled, so Google sign-in is a no-op. */
@Suppress("UNUSED_PARAMETER")
class MicrogAuth(activity: Activity) {
    fun detect(): MicrogDetection = MicrogDetection(variant = "none")
    fun chooseAccount(type: String, onChosen: (String?) -> Unit) = onChosen(null)
    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean = false
    fun token(name: String, type: String, scope: String, onResult: (Result<String>) -> Unit) =
        onResult(Result.failure(UnsupportedOperationException("Disabled in Play build")))
    fun webCookies(url: String): String? = null
    fun clearWebCookies(onDone: () -> Unit) = onDone()
}

package com.looper.music.features.microg

import java.security.MessageDigest

/**
 * Generates the `Authorization` header required by `music.youtube.com` cookie sessions:
 * `SAPISIDHASH <ts>_<sha1("<ts> <SAPISID> <origin>")>`.
 */
object SapisidHasher {
    const val ORIGIN = "https://music.youtube.com"

    fun generateHeader(sapisid: String, nowMs: Long = System.currentTimeMillis()): String {
        val ts = nowMs / 1000L
        val raw = "$ts $sapisid $ORIGIN"
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$sha1"
    }
}

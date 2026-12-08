package com.looper.music.features.sources

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress

data class UrlValidationResult(
    val allowed: Boolean,
    val isLanCleartext: Boolean,
    val error: String? = null,
)

/**
 * URL validation, LAN/loopback/Tailscale detection, and token redaction.
 * Rejects dangerous schemes (`file`, `fd`, `lavf`, `av`, `memory`, `ytdl`, `edl`, `data`, `javascript`);
 * requires HTTPS on public hosts while allowing HTTP on private LAN / loopback / Tailscale / `*.local`.
 */
object UrlPolicy {
    private val blockedSchemes = setOf(
        "file",
        "fd",
        "lavf",
        "av",
        "memory",
        "ytdl",
        "edl",
        "data",
        "javascript",
    )

    fun redact(rawUrl: String): String {
        val uri = rawUrl.trim().toHttpUrlOrNull() ?: return "***"
        val port = if ((uri.scheme == "https" && uri.port == 443) || (uri.scheme == "http" && uri.port == 80)) {
            ""
        } else {
            ":${uri.port}"
        }
        return "${uri.scheme}://${uri.host}$port/***"
    }

    fun originOf(rawUrl: String): String {
        val uri = rawUrl.trim().toHttpUrlOrNull() ?: return ""
        val port = if ((uri.scheme == "https" && uri.port == 443) || (uri.scheme == "http" && uri.port == 80)) {
            ""
        } else {
            ":${uri.port}"
        }
        return "${uri.scheme.lowercase()}://${uri.host}$port"
    }

    fun validateEndpoint(rawUrl: String): Boolean = validate(rawUrl).allowed

    fun isAllowedStreamUrl(rawUrl: String): Boolean = validate(rawUrl).allowed

    fun validate(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        val scheme = trimmed.substringBefore("://", "").lowercase()
        if (scheme.isEmpty() || !trimmed.contains("://")) {
            return UrlValidationResult(allowed = false, isLanCleartext = false, error = "Invalid URL")
        }
        if (scheme in blockedSchemes) {
            return UrlValidationResult(
                allowed = false,
                isLanCleartext = false,
                error = "Blocked URL scheme: $scheme",
            )
        }
        val uri = trimmed.toHttpUrlOrNull()
            ?: return UrlValidationResult(allowed = false, isLanCleartext = false, error = "Invalid URL")

        if (scheme == "https") {
            return UrlValidationResult(allowed = true, isLanCleartext = false)
        }
        if (scheme == "http") {
            if (isLoopbackOrLan(uri.host)) {
                return UrlValidationResult(allowed = true, isLanCleartext = true)
            }
            return UrlValidationResult(
                allowed = false,
                isLanCleartext = false,
                error = "HTTPS is required for public hosts",
            )
        }
        return UrlValidationResult(
            allowed = false,
            isLanCleartext = false,
            error = "Unsupported URL scheme: $scheme",
        )
    }

    fun isLoopbackOrLan(host: String): Boolean {
        val lower = host.lowercase()
        if (lower == "localhost" || lower == "127.0.0.1" || lower == "::1") return true
        if (lower.endsWith(".local")) return true
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
        if (addr.isLoopbackAddress || addr.isSiteLocalAddress) return true
        val bytes = addr.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 127) return true
            if (b0 == 10) return true
            if (b0 == 192 && b1 == 168) return true
            if (b0 == 172 && b1 in 16..31) return true
            // Tailscale CGNAT 100.64.0.0/10
            if (b0 == 100 && b1 in 64..127) return true
        }
        return false
    }
}

package com.example.data

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/**
 * Pure-Kotlin URL validation, extraction, and privacy-sanitization utilities.
 * Only HTTPS URLs are permitted inside isolated WebView sessions so login cookies never
 * travel over cleartext HTTP.
 */
object UrlValidator {

    private val HTTPS_URL_IN_TEXT_REGEX = Regex("""https://[^\s<>"'\[\]]+""", RegexOption.IGNORE_CASE)

    private val LOGIN_PATH_KEYWORDS = listOf(
        "login",
        "log-in",
        "signin",
        "sign-in",
        "sign_in",
        "auth",
        "oauth",
        "magic",
        "verify",
        "callback",
        "sso",
        "reset-password",
        "forgot-password",
        "authorize",
        "session/new",
    )

    private val SENSITIVE_QUERY_KEYS = setOf(
        "token",
        "access_token",
        "id_token",
        "refresh_token",
        "code",
        "state",
        "nonce",
        "magic",
        "otp",
        "jwt",
        "session",
        "sessionid",
        "sig",
        "signature",
        "key",
        "apikey",
        "api_key",
    )

    fun normalizeAndValidate(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> return null
            trimmed.contains("://") -> return null
            else -> "https://$trimmed"
        }

        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https") return null

        // Never accept embedded credentials (user:pass@host): they leak to logs, history and
        // can be used to disguise the real destination.
        if (uri.rawUserInfo != null || uri.userInfo != null) return null

        val host = uri.host?.trim().orEmpty().trim('[', ']')
        if (!isAllowedHost(host)) return null

        val port = uri.port
        if (port != -1 && port !in 1..65535) return null

        return uri.toASCIIString()
    }

    private val NUMERIC_HOST_LABEL_REGEX = Regex("^(0x[0-9a-f]+|[0-9]+)$")

    private fun isAllowedHost(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.ROOT)
        if (host.isEmpty() || host.contains(' ') || host.contains(':')) return false
        if (!host.contains('.')) return false
        // Reject every IP literal (IPv4 dotted, decimal/octal/hex obfuscated forms) so private
        // addresses such as 127.0.0.1 or 192.168.1.1 cannot be targeted.
        val labels = host.split('.')
        if (labels.any { it.isEmpty() }) return false
        if (labels.all { NUMERIC_HOST_LABEL_REGEX.matches(it) }) return false
        return true
    }

    /**
     * Extracts the first valid HTTPS URL embedded inside a sentence or message,
     * trimming common trailing punctuation like periods, commas, or closing parentheses.
     */
    fun extractFirstHttpsUrl(text: String): String? {
        if (text.isBlank()) return null
        for (match in HTTPS_URL_IN_TEXT_REGEX.findAll(text)) {
            var candidate = match.value.trimEnd('.', ',', ';', ':', '!', '?')
            // Trim unbalanced trailing ')' (common in "(https://example.com)").
            while (candidate.endsWith(')') && candidate.count { it == ')' } > candidate.count { it == '(' }) {
                candidate = candidate.dropLast(1)
            }
            val validated = normalizeAndValidate(candidate)
            if (validated != null) return validated
        }
        return null
    }

    /**
     * Strips query parameters (?...) and fragment (#...) so copied/shared URLs never leak tokens.
     */
    fun stripQueryAndFragment(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
        val path = uri.rawPath.orEmpty()
        return "https://$host$port$path"
    }

    /**
     * Returns true when the URL likely represents a login/magic-link/OAuth callback page so
     * Copy/Share URL controls stay disabled to prevent accidental credential/link leaks.
     */
    fun isLikelyLoginUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return true
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return true
        val path = uri.rawPath.orEmpty().lowercase(Locale.ROOT)
        val segments = path.split('/').filter { it.isNotEmpty() }
        if (LOGIN_PATH_KEYWORDS.any { keyword ->
                if (keyword.contains('/')) {
                    path.contains("/$keyword")
                } else {
                    segments.any { segment -> segmentMatchesLoginKeyword(segment, keyword) }
                }
            }
        ) return true

        val query = uri.rawQuery.orEmpty().lowercase(Locale.ROOT)
        if (query.isNotEmpty()) {
            val keys = query.split('&').map { part ->
                val rawKey = part.substringBefore('=')
                runCatching { URLDecoder.decode(rawKey, "UTF-8") }.getOrDefault(rawKey).lowercase(Locale.ROOT)
            }
            if (keys.any { SENSITIVE_QUERY_KEYS.contains(it) }) return true
        }
        return false
    }

    /**
     * Matches a full path segment such as "login", "login.php", "signin-google" or "oauth2",
     * but NOT unrelated words like "author" (which merely starts with "auth").
     */
    private fun segmentMatchesLoginKeyword(segment: String, keyword: String): Boolean {
        if (!segment.startsWith(keyword)) return false
        if (segment.length == keyword.length) return true
        val next = segment[keyword.length]
        // Allow a digit (oauth2) or separator (login.php, sign-in-help); reject more letters.
        return !next.isLetter()
    }

    fun extractHost(url: String): String {
        return runCatching { URI(url.trim()).host.orEmpty() }
            .getOrDefault("")
            .removePrefix("www.")
    }

    fun isSafeWebUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }

    /**
     * Returns a sanitized HTTPS URL suitable for persisting in last_url, or null if the URL
     * is unsafe, looks like a login/token/OAuth page, or cannot be stripped cleanly.
     */
    fun sanitizeLastUrl(url: String?): String? {
        if (!isSafeWebUrl(url)) return null
        if (isLikelyLoginUrl(url)) return null
        return stripQueryAndFragment(url)
    }

    fun isConfirmableExternalScheme(scheme: String?): Boolean {
        return scheme?.lowercase(Locale.ROOT) in setOf("mailto", "tel", "sms", "http")
    }
}

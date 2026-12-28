package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun normalizeAndValidate_acceptsHttpsAndBareDomains() {
        assertEquals("https://muse.ai", UrlValidator.normalizeAndValidate("muse.ai"))
        assertEquals("https://claude.ai/chats", UrlValidator.normalizeAndValidate("  https://claude.ai/chats  "))
    }

    @Test
    fun normalizeAndValidate_rejectsHttpOtherSchemesAndInvalidHosts() {
        assertNull(UrlValidator.normalizeAndValidate(""))
        assertNull(UrlValidator.normalizeAndValidate("http://example.com"))
        assertNull(UrlValidator.normalizeAndValidate("javascript:alert(1)"))
        assertNull(UrlValidator.normalizeAndValidate("file:///etc/passwd"))
        assertNull(UrlValidator.normalizeAndValidate("localhost"))
        assertNull(UrlValidator.normalizeAndValidate("https://has space.com"))
    }

    @Test
    fun normalizeAndValidate_rejectsEmbeddedCredentialsAndIpLiterals() {
        assertNull(UrlValidator.normalizeAndValidate("https://user:pass@example.com/path"))
        assertNull(UrlValidator.normalizeAndValidate("https://user@example.com"))
        assertNull(UrlValidator.normalizeAndValidate("user:pass@example.com"))
        assertNull(UrlValidator.normalizeAndValidate("https://127.0.0.1/admin"))
        assertNull(UrlValidator.normalizeAndValidate("https://192.168.1.1"))
        assertNull(UrlValidator.normalizeAndValidate("https://10.0.0.5"))
        assertNull(UrlValidator.normalizeAndValidate("https://[::1]/"))
        assertNull(UrlValidator.normalizeAndValidate("https://2130706433"))
        assertNull(UrlValidator.normalizeAndValidate("https://0x7f.1"))
        assertNull(UrlValidator.normalizeAndValidate("https://example.com:99999"))
        assertEquals(
            "https://example.com:8443/path",
            UrlValidator.normalizeAndValidate("https://example.com:8443/path"),
        )
    }

    @Test
    fun extractFirstHttpsUrl_extractsFromSentenceAndTrimsPunctuation() {
        assertEquals(
            "https://muse.ai/login?code=abc123",
            UrlValidator.extractFirstHttpsUrl("Silakan buka tautan ini: https://muse.ai/login?code=abc123."),
        )
        assertEquals(
            "https://example.com/path",
            UrlValidator.extractFirstHttpsUrl("Lihat (https://example.com/path), terima kasih!"),
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Android_(operating_system)",
            UrlValidator.extractFirstHttpsUrl("Baca https://en.wikipedia.org/wiki/Android_(operating_system)!"),
        )
        assertNull(UrlValidator.extractFirstHttpsUrl("Hanya http://insecure.example.com saja"))
        assertNull(UrlValidator.extractFirstHttpsUrl("Tidak ada tautan di sini"))
    }

    @Test
    fun stripQueryAndFragment_removesSensitiveParamsAndHash() {
        assertEquals(
            "https://muse.ai/chat/123",
            UrlValidator.stripQueryAndFragment("https://muse.ai/chat/123?token=secret&utm=1#section"),
        )
        assertEquals(
            "https://example.com:8443/app",
            UrlValidator.stripQueryAndFragment("https://example.com:8443/app?a=b"),
        )
        assertNull(UrlValidator.stripQueryAndFragment("http://example.com/page"))
        assertNull(UrlValidator.stripQueryAndFragment(null))
    }

    @Test
    fun isLikelyLoginUrl_detectsAuthPathsAndSensitiveQueryKeys() {
        assertTrue(UrlValidator.isLikelyLoginUrl("https://muse.ai/login"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://accounts.example.com/oauth/callback"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://claude.ai/magic-link"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/home?access_token=xyz"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/app?code=12345&state=abc"))
        assertTrue(UrlValidator.isLikelyLoginUrl(""))
        assertTrue(UrlValidator.isLikelyLoginUrl(null))

        assertFalse(UrlValidator.isLikelyLoginUrl("https://muse.ai/settings/general"))
        assertFalse(UrlValidator.isLikelyLoginUrl("https://claude.ai/chats?filter=recent"))
    }

    @Test
    fun isLikelyLoginUrl_matchesWholeSegmentsNotSubstrings() {
        assertFalse(UrlValidator.isLikelyLoginUrl("https://example.com/author/profile"))
        assertFalse(UrlValidator.isLikelyLoginUrl("https://example.com/authors"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://accounts.example.com/oauth2/authorize"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://accounts.example.com/signin-google"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/login.php"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/sign_in"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/session/new"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/callback?%61ccess_token=abc"))
        assertFalse(UrlValidator.isLikelyLoginUrl("https://example.com/docs?topic=token"))
    }

    @Test
    fun isConfirmableExternalScheme_matchesOnlyAllowedSchemes() {
        assertTrue(UrlValidator.isConfirmableExternalScheme("mailto"))
        assertTrue(UrlValidator.isConfirmableExternalScheme("TEL"))
        assertTrue(UrlValidator.isConfirmableExternalScheme("sms"))
        assertTrue(UrlValidator.isConfirmableExternalScheme("http"))

        assertFalse(UrlValidator.isConfirmableExternalScheme("https"))
        assertFalse(UrlValidator.isConfirmableExternalScheme("javascript"))
        assertFalse(UrlValidator.isConfirmableExternalScheme("intent"))
        assertFalse(UrlValidator.isConfirmableExternalScheme(null))
    }

    @Test
    fun sanitizeLastUrl_rejectsLoginAndStripsQueryFragment() {
        assertNull(UrlValidator.sanitizeLastUrl(null))
        assertNull(UrlValidator.sanitizeLastUrl(""))
        assertNull(UrlValidator.sanitizeLastUrl("http://muse.ai/home"))
        assertNull(UrlValidator.sanitizeLastUrl("https://muse.ai/login"))
        assertNull(UrlValidator.sanitizeLastUrl("https://muse.ai/callback?code=abc&state=xyz"))
        assertNull(UrlValidator.sanitizeLastUrl("https://muse.ai/home?access_token=secret"))
        assertEquals(
            "https://claude.ai/chats",
            UrlValidator.sanitizeLastUrl("https://claude.ai/chats?filter=recent#top"),
        )
        assertEquals(
            "https://muse.ai/settings/general",
            UrlValidator.sanitizeLastUrl("https://muse.ai/settings/general"),
        )
    }
}

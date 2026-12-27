package com.example.muse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MuseUsageParserTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun parsePanelText_nullOrBlank_returnsUnreadableMetrics() {
        val nullResult = MuseUsageParser.parsePanelText(null, nowMs = 1_000L, timeZone = utc)
        assertNull(nullResult.usedPercent)
        assertNull(nullResult.resetText)
        assertNull(nullResult.resetEpochMs)
        assertNull(nullResult.remainingTokens)

        val blankResult = MuseUsageParser.parsePanelText("   \n\t  ", nowMs = 1_000L, timeZone = utc)
        assertNull(blankResult.usedPercent)
        assertNull(blankResult.resetText)
        assertNull(blankResult.resetEpochMs)
        assertNull(blankResult.remainingTokens)
    }

    @Test
    fun parse_fullUsagePanel_extractsAllMetrics() {
        // Tuesday, Dec 29, 2026 at 10:00 UTC
        val now = utcMillis(2026, Calendar.DECEMBER, 29, 10, 0)
        val panel = """
            Usage
            42% used of your weekly limit
            Resets Thu 9:00 AM
            Remaining tokens: 12,500
        """.trimIndent()

        val result = MuseUsageParser.parse(panel, nowMs = now, timeZone = utc)
        assertEquals(42, result.usedPercent)
        assertEquals("12,500", result.remainingTokens)
        assertEquals("Thu 9:00 AM", result.resetText)
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 31, 9, 0), result.resetEpochMs)
    }

    @Test
    fun parse_indonesianUsagePanel_extractsMetrics() {
        val now = utcMillis(2026, Calendar.DECEMBER, 28, 8, 0) // Monday
        val panel = """
            Penggunaan
            75% terpakai
            Sisa token: 50K
            Reset Kam 09:00
        """.trimIndent()

        val result = MuseUsageParser.parse(panel, nowMs = now, timeZone = utc)
        assertEquals(75, result.usedPercent)
        assertEquals("50K", result.remainingTokens)
        assertEquals("Kam 09:00", result.resetText)
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 31, 9, 0), result.resetEpochMs)
    }

    @Test
    fun parse_resetThu9Am_sameDayBeforeTime_staysToday() {
        // Thursday, Dec 31, 2026 at 08:30 UTC
        val now = utcMillis(2026, Calendar.DECEMBER, 31, 8, 30)
        val result = MuseUsageParser.parse("Resets Thu 9:00 AM", nowMs = now, timeZone = utc)

        assertEquals("Thu 9:00 AM", result.resetText)
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 31, 9, 0), result.resetEpochMs)
    }

    @Test
    fun parse_resetThu9Am_sameDayAtOrAfterTime_movesNextWeek() {
        // Thursday, Dec 31, 2026 at 09:00 UTC -> next Thu is Jan 7, 2027 09:00 UTC
        val nowExact = utcMillis(2026, Calendar.DECEMBER, 31, 9, 0)
        val exactRes = MuseUsageParser.parse("Resets Thu 9:00 AM", nowMs = nowExact, timeZone = utc)
        assertEquals(utcMillis(2027, Calendar.JANUARY, 7, 9, 0), exactRes.resetEpochMs)

        // Friday, Jan 1, 2027 at 15:00 UTC -> next Thu is Jan 7, 2027 09:00 UTC
        val nowFri = utcMillis(2027, Calendar.JANUARY, 1, 15, 0)
        val friRes = MuseUsageParser.parse("Resets on Thu, 9:00 AM", nowMs = nowFri, timeZone = utc)
        assertEquals("Thu, 9:00 AM", friRes.resetText)
        assertEquals(utcMillis(2027, Calendar.JANUARY, 7, 9, 0), friRes.resetEpochMs)
    }

    @Test
    fun parse_resetPmAndMidnight_handles12HourClock() {
        // Tuesday, Dec 29, 2026 at 10:00 UTC
        val now = utcMillis(2026, Calendar.DECEMBER, 29, 10, 0)

        val pm = MuseUsageParser.parse("Resets Wed 12:30 PM", nowMs = now, timeZone = utc)
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 30, 12, 30), pm.resetEpochMs)

        val midnight = MuseUsageParser.parse("Resets Wed 12:00 AM", nowMs = now, timeZone = utc)
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 30, 0, 0), midnight.resetEpochMs)
    }

    @Test
    fun parse_relativeAndAbsoluteDates_supported() {
        val now = utcMillis(2026, Calendar.DECEMBER, 29, 10, 0)

        val rel = MuseUsageParser.parse("Resets in 3 days", nowMs = now, timeZone = utc)
        assertEquals(now + 3L * 86_400_000L, rel.resetEpochMs)

        val iso = MuseUsageParser.parse("Reset 2027-02-01", nowMs = now, timeZone = utc)
        assertEquals("2027-02-01", iso.resetText)
        assertNotNull(iso.resetEpochMs)

        val named = MuseUsageParser.parse("Resets on Jan 15, 2027", nowMs = now, timeZone = utc)
        assertEquals("Jan 15, 2027", named.resetText)
        assertNotNull(named.resetEpochMs)
    }

    @Test
    fun parse_invalidPercentOrUnrelatedNoise_returnsNull() {
        val result = MuseUsageParser.parse(
            "150% used\nRandom sidebar text 100%\nWelcome to Muse!",
            nowMs = 1_000L,
            timeZone = utc,
        )
        assertNull(result.usedPercent)
        assertNull(result.remainingTokens)
        assertNull(result.resetText)
        assertNull(result.resetEpochMs)
    }

    @Test
    fun parse_dateWithTimeFormats_englishAndIndonesian() {
        val now = utcMillis(2026, Calendar.DECEMBER, 29, 10, 0)

        val en = MuseUsageParser.parse("Resets Jan 15, 2027 at 9:00 AM", nowMs = now, timeZone = utc)
        assertEquals("Jan 15, 2027 at 9:00 AM", en.resetText)
        assertEquals(utcMillis(2027, Calendar.JANUARY, 15, 9, 0), en.resetEpochMs)

        val id = MuseUsageParser.parse("Tanggal reset: 15 Januari pukul 09:00", nowMs = now, timeZone = utc)
        assertEquals("15 Januari pukul 09:00", id.resetText)
        assertEquals(utcMillis(2027, Calendar.JANUARY, 15, 9, 0), id.resetEpochMs)

        val isoTime = MuseUsageParser.parse("Reset 2027-02-01 14:30", nowMs = now, timeZone = utc)
        assertEquals("2027-02-01 14:30", isoTime.resetText)
        assertEquals(utcMillis(2027, Calendar.FEBRUARY, 1, 14, 30), isoTime.resetEpochMs)
    }

    @Test
    fun parse_remainingPercent_neverReadAsUsedPercent() {
        val p1 = MuseUsageParser.parse("Usage: 60% remaining", nowMs = 1_000L, timeZone = utc)
        assertNull(p1.usedPercent)

        val p2 = MuseUsageParser.parse("40% of quota remaining", nowMs = 1_000L, timeZone = utc)
        assertNull(p2.usedPercent)

        val p3 = MuseUsageParser.parse("Usage\n35% tersisa", nowMs = 1_000L, timeZone = utc)
        assertNull(p3.usedPercent)

        val p4 = MuseUsageParser.parse("Usage: 25% of limit remaining\n75% used", nowMs = 1_000L, timeZone = utc)
        assertEquals(75, p4.usedPercent)
    }

    @Test
    fun parse_unparseableResetText_keepsLiteralWithoutInventingEpoch() {
        val result = MuseUsageParser.parse("Resets next billing cycle", nowMs = 1_000L, timeZone = utc)
        assertEquals("Resets next billing cycle", result.resetText)
        assertNull(result.resetEpochMs)
    }

    @Test
    fun isMusePageUrl_validatesHostStrictly() {
        assertTrue(MuseUsageParser.isMusePageUrl("https://muse.ai"))
        assertTrue(MuseUsageParser.isMusePageUrl("https://www.muse.ai/settings"))
        assertTrue(MuseUsageParser.isMusePageUrl("https://app.muse.ai/usage"))
        assertFalse(MuseUsageParser.isMusePageUrl("https://fakemuse.ai"))
        assertFalse(MuseUsageParser.isMusePageUrl("https://evil.example/?next=https://muse.ai"))
        assertFalse(MuseUsageParser.isMusePageUrl(""))
        assertFalse(MuseUsageParser.isMusePageUrl(null))
    }

    @Test
    fun parse_decimalPercent_parsesAndRoundsCorrectly() {
        val p1 = MuseUsageParser.parse("Usage: 42.5%", nowMs = 1_000L, timeZone = utc)
        assertEquals(43, p1.usedPercent)

        val p2 = MuseUsageParser.parse("42.4% used of your limit", nowMs = 1_000L, timeZone = utc)
        assertEquals(42, p2.usedPercent)

        val p3 = MuseUsageParser.parse("Terpakai: 12,8%", nowMs = 1_000L, timeZone = utc)
        assertEquals(13, p3.usedPercent)

        val p4 = MuseUsageParser.parse("Usage: 42.5% remaining", nowMs = 1_000L, timeZone = utc)
        assertNull(p4.usedPercent)
    }
}

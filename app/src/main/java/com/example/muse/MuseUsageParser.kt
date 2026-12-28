package com.example.muse

import com.example.data.WebAppEntity
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MuseUsageResult(
    val usedPercent: Int?,
    val resetText: String?,
    val resetEpochMs: Long?,
    val remainingTokens: String?,
    val checkedAtMs: Long,
)

/**
 * Strictly local parser for muse.ai Usage panel/dialog text (from WebView evaluateJavascript).
 * Never reads arbitrary full-page text as a fallback and never guesses: any metric not explicitly
 * present returns null so the UI displays "Tidak terbaca". No data ever leaves the device.
 */
object MuseUsageParser {

    fun isMuseApp(app: WebAppEntity): Boolean = isMusePageUrl(app.url)

    fun isMusePageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching {
            URI(url.trim()).host.orEmpty().lowercase(Locale.ROOT)
        }.getOrDefault("")
            .removePrefix("www.")
        return host == "muse.ai" || host.endsWith(".muse.ai")
    }

    /**
     * Parses text extracted exclusively from a Usage panel or dialog.
     * Returns all-null metrics if the panel was not found (blank or null).
     */
    fun parsePanelText(
        panelText: String?,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): MuseUsageResult {
        if (panelText.isNullOrBlank()) {
            return MuseUsageResult(
                usedPercent = null,
                resetText = null,
                resetEpochMs = null,
                remainingTokens = null,
                checkedAtMs = nowMs,
            )
        }
        return parse(panelText, nowMs, timeZone)
    }

    fun parse(
        rawText: String,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): MuseUsageResult {
        val text = rawText.replace("\r\n", "\n").trim()
        if (text.isEmpty()) {
            return MuseUsageResult(
                usedPercent = null,
                resetText = null,
                resetEpochMs = null,
                remainingTokens = null,
                checkedAtMs = nowMs,
            )
        }

        val usedPercent = parseUsedPercent(text)
        val remainingTokens = parseRemainingTokens(text)
        val (resetText, resetEpochMs) = parseResetInfo(text, nowMs, timeZone)

        return MuseUsageResult(
            usedPercent = usedPercent,
            resetText = resetText,
            resetEpochMs = resetEpochMs,
            remainingTokens = remainingTokens,
            checkedAtMs = nowMs,
        )
    }

    private fun parseUsedPercent(text: String): Int? {
        val remainingAfterRegex = Regex(
            """\A[ \t]*(?:of[ \t]+(?:your[ \t]+)?(?:limit|quota)[ \t]+)?(?:remaining|left|tersisa|sisa)\b""",
            RegexOption.IGNORE_CASE,
        )
        val remainingBeforeRegex = Regex(
            """\b(?:remaining|left|tersisa|sisa)[ \t]*[:\-]?[ \t]*\z""",
            RegexOption.IGNORE_CASE,
        )

        fun isRemainingMatch(match: MatchResult): Boolean {
            val before = text.substring((match.range.first - 20).coerceAtLeast(0), match.range.first)
            val after = text.substring(
                (match.range.last + 1).coerceAtMost(text.length),
                (match.range.last + 36).coerceAtMost(text.length),
            )
            val innerText = text.substring(match.range.first, (match.range.last + 1).coerceAtMost(text.length))
            val innerHasRemaining = Regex("""\b(?:remaining|left|tersisa|sisa)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(innerText)
            return innerHasRemaining || remainingBeforeRegex.containsMatchIn(before) || remainingAfterRegex.containsMatchIn(after)
        }

        // Explicit patterns like "42% used", "42.5% used", "42% terpakai", "75% of limit" (NOT "% of quota remaining")
        val p1 = Regex(
            """\b(\d{1,3}(?:[.,]\d{1,2})?)[ \t]*%[ \t]*(?:used|terpakai|of[ \t]+(?:your[ \t]+)?(?:limit|quota)|kuota|usage)\b""",
            RegexOption.IGNORE_CASE,
        )
        for (m in p1.findAll(text)) {
            if (isRemainingMatch(m)) continue
            parsePercentValue(m.groupValues[1])?.let { return it }
        }

        // Explicit patterns like "Usage: 42%", "Usage: 42.5%", "Used 65%", "Terpakai: 80%" (skip "Usage: 60% remaining")
        val p2 = Regex(
            """\b(?:usage|used|terpakai|pemakaian)\b[^%\n]{0,24}?(\d{1,3}(?:[.,]\d{1,2})?)[ \t]*%""",
            RegexOption.IGNORE_CASE,
        )
        for (m in p2.findAll(text)) {
            if (isRemainingMatch(m)) continue
            parsePercentValue(m.groupValues[1])?.let { return it }
        }

        return null
    }

    private fun parsePercentValue(raw: String): Int? {
        val value = raw.replace(',', '.').toDoubleOrNull() ?: return null
        if (value !in 0.0..100.0) return null
        // Round half up (42.5 -> 43); kotlin.math.round uses ties-to-even and would give 42.
        return (value + 0.5).toInt().coerceIn(0, 100)
    }

    private fun parseRemainingTokens(text: String): String? {
        // e.g. "Remaining tokens: 12,500", "Sisa token: 50K", "Tokens left: 8.4K"
        val p1 = Regex(
            """\b(?:remaining\s+tokens?|tokens?\s+remaining|tokens?\s+left|sisa\s+token|token\s+tersisa)\b\s*[:\-]?\s*([0-9][0-9.,]*\s*[kKmMbB]?)""",
            RegexOption.IGNORE_CASE,
        )
        p1.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        // e.g. "12,500 tokens remaining", "50K tokens left", "10.000 token tersisa"
        val p2 = Regex(
            """\b([0-9][0-9.,]*\s*[kKmMbB]?)\s*(?:tokens?|token)\s*(?:remaining|left|tersisa)\b""",
            RegexOption.IGNORE_CASE,
        )
        p2.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        return null
    }

    private fun parseResetInfo(text: String, nowMs: Long, timeZone: TimeZone): Pair<String?, Long?> {
        // Grab explicit line/segment containing reset keywords.
        val lineRegex = Regex(
            """\b(?:resets?\s+(?:on|at|in)|reset(?:s|ting)?|tanggal\s+reset|di-?reset)\b[^\n]{0,64}""",
            RegexOption.IGNORE_CASE,
        )
        val match = lineRegex.find(text)?.value?.trim() ?: return null to null

        // 1) Relative explicit phrase: "resets in 3 days" / "reset in 5 hours"
        val relativeRegex = Regex(
            """\b(?:in|dalam)\s+(\d{1,3})\s*(day|days|hari|hour|hours|jam|minute|minutes|menit)\b""",
            RegexOption.IGNORE_CASE,
        )
        relativeRegex.find(match)?.let { rel ->
            val amount = rel.groupValues[1].toLongOrNull() ?: 0L
            val unit = rel.groupValues[2].lowercase(Locale.ROOT)
            val deltaMs = when {
                unit.startsWith("day") || unit == "hari" -> amount * 86_400_000L
                unit.startsWith("hour") || unit == "jam" -> amount * 3_600_000L
                unit.startsWith("min") || unit == "menit" -> amount * 60_000L
                else -> 0L
            }
            if (deltaMs > 0L) {
                return match to (nowMs + deltaMs)
            }
        }

        // 2) Weekday + time format: "Thu 9:00 AM", "Thursday 9:00 PM", "Kam 09:00", "Mon 21:30"
        parseNextWeekdayTime(match, nowMs, timeZone)?.let { (label, epoch) ->
            return label to epoch
        }

        // 3) ISO date (+ optional time): "2027-02-01", "2027-02-01 09:00", "2027-02-01 at 9:00 AM"
        val isoRegex = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
        isoRegex.find(match)?.let { m ->
            val parsed = parseDateWithFormats(m.value, listOf("yyyy-MM-dd"), nowMs, timeZone)
            if (parsed != null) {
                return applyOptionalTrailingTime(match, m, parsed, timeZone)
            }
        }

        // 4) English/Indonesian named month formats (+ optional time):
        //    "Jan 15, 2027 at 9:00 AM", "15 Januari pukul 09:00", "15 Jan 2027", "15 Januari"
        val namedDateFormats = listOf(
            "MMM d, yyyy",
            "MMMM d, yyyy",
            "d MMM yyyy",
            "d MMMM yyyy",
            "MMM d",
            "MMMM d",
            "d MMM",
            "d MMMM",
        )
        val dateSubstringRegex = Regex(
            """\b(?:[A-Za-z]{3,12}\s+\d{1,2}(?:,\s*\d{4})?|\d{1,2}\s+[A-Za-z]{3,12}(?:\s+\d{4})?)\b""",
        )
        for (candidate in dateSubstringRegex.findAll(match)) {
            val epoch = parseDateWithFormats(candidate.value, namedDateFormats, nowMs, timeZone)
            if (epoch != null) {
                return applyOptionalTrailingTime(match, candidate, epoch, timeZone)
            }
        }

        // 5) Numeric slash date (+ optional time): "15/01/2027", "15/01/2027 09:00"
        val slashRegex = Regex("""\b(\d{1,2}/\d{1,2}/\d{4})\b""")
        slashRegex.find(match)?.let { m ->
            val parsed = parseDateWithFormats(m.value, listOf("dd/MM/yyyy"), nowMs, timeZone)
            if (parsed != null) {
                return applyOptionalTrailingTime(match, m, parsed, timeZone)
            }
        }

        // Keep exact literal reset text if found, with null epoch (never invent a timestamp!).
        return match to null
    }

    private fun applyOptionalTrailingTime(
        segment: String,
        dateMatch: MatchResult,
        dateEpochMs: Long,
        timeZone: TimeZone,
    ): Pair<String, Long> {
        val after = segment.substring((dateMatch.range.last + 1).coerceAtMost(segment.length))
        val trailingTimeRegex = Regex(
            """^[,\s]+(?:at\s+|pukul\s+)?(\d{1,2}):(\d{2})(?:\s*(AM|PM))?\b|^[,\s]+(?:at\s+|pukul\s+)(\d{1,2})\s*(AM|PM)\b""",
            RegexOption.IGNORE_CASE,
        )
        val timeMatch = trailingTimeRegex.find(after) ?: return dateMatch.value to dateEpochMs

        val rawHour = (timeMatch.groupValues[1].ifEmpty { timeMatch.groupValues[4] }).toIntOrNull()
            ?: return dateMatch.value to dateEpochMs
        val minute = if (timeMatch.groupValues[2].isEmpty()) 0 else {
            timeMatch.groupValues[2].toIntOrNull() ?: return dateMatch.value to dateEpochMs
        }
        val amPm = (timeMatch.groupValues[3].ifEmpty { timeMatch.groupValues[5] }).uppercase(Locale.ROOT)
        if (minute !in 0..59) return dateMatch.value to dateEpochMs

        val hour24 = when (amPm) {
            "AM" -> if (rawHour !in 1..12) return dateMatch.value to dateEpochMs else if (rawHour == 12) 0 else rawHour
            "PM" -> if (rawHour !in 1..12) return dateMatch.value to dateEpochMs else if (rawHour == 12) 12 else rawHour + 12
            else -> if (rawHour !in 0..23) return dateMatch.value to dateEpochMs else rawHour
        }

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = dateEpochMs
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val combinedLabel = (dateMatch.value + timeMatch.value).trim()
        return combinedLabel to cal.timeInMillis
    }

    private fun parseNextWeekdayTime(
        segment: String,
        nowMs: Long,
        timeZone: TimeZone,
    ): Pair<String, Long>? {
        val weekdayRegex = Regex(
            """\b(mon(?:day)?|tue(?:s|sday)?|wed(?:nesday)?|thu(?:r|rs|rsday)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|sen(?:in)?|sel(?:asa)?|rab(?:u)?|kam(?:is)?|jum(?:at)?|sab(?:tu)?|min(?:ggu)?)\b[,\s]+(?:at\s+|pukul\s+)?(\d{1,2})(?::(\d{2}))?\s*(AM|PM)?\b""",
            RegexOption.IGNORE_CASE,
        )
        val found = weekdayRegex.find(segment) ?: return null
        val dayToken = found.groupValues[1].lowercase(Locale.ROOT)
        val rawHour = found.groupValues[2].toIntOrNull() ?: return null
        val minuteStr = found.groupValues[3]
        val amPm = found.groupValues[4].uppercase(Locale.ROOT)

        // Require either ":MM" or "AM/PM" so plain words like "Thu 2" aren't mistaken for times.
        if (minuteStr.isEmpty() && amPm.isEmpty()) return null
        val minute = if (minuteStr.isEmpty()) 0 else minuteStr.toIntOrNull() ?: return null
        if (minute !in 0..59) return null

        val dayOfWeek = mapDayOfWeek(dayToken) ?: return null
        val hour24 = when {
            amPm == "AM" -> {
                if (rawHour !in 1..12) return null
                if (rawHour == 12) 0 else rawHour
            }
            amPm == "PM" -> {
                if (rawHour !in 1..12) return null
                if (rawHour == 12) 12 else rawHour + 12
            }
            else -> {
                if (rawHour !in 0..23) return null
                rawHour
            }
        }

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // Normalize to the strictly nearest future occurrence (next 1..7 days).
        while (cal.timeInMillis <= nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, 7)
        }
        while (cal.timeInMillis - 7L * 86_400_000L > nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, -7)
        }

        return found.value.trim() to cal.timeInMillis
    }

    private fun mapDayOfWeek(token: String): Int? = when {
        token.startsWith("mon") || token.startsWith("sen") -> Calendar.MONDAY
        token.startsWith("tue") || token.startsWith("sel") -> Calendar.TUESDAY
        token.startsWith("wed") || token.startsWith("rab") -> Calendar.WEDNESDAY
        token.startsWith("thu") || token.startsWith("kam") -> Calendar.THURSDAY
        token.startsWith("fri") || token.startsWith("jum") -> Calendar.FRIDAY
        token.startsWith("sat") || token.startsWith("sab") -> Calendar.SATURDAY
        token.startsWith("sun") || token.startsWith("min") -> Calendar.SUNDAY
        else -> null
    }

    private fun parseDateWithFormats(
        value: String,
        patterns: List<String>,
        nowMs: Long,
        timeZone: TimeZone,
    ): Long? {
        val locales = listOf(Locale.US, Locale.forLanguageTag("id-ID"))
        for (pattern in patterns) {
            for (locale in locales) {
                val parsed = runCatching {
                    val sdf = SimpleDateFormat(pattern, locale).apply {
                        isLenient = false
                        this.timeZone = timeZone
                    }
                    sdf.parse(value)
                }.getOrNull() ?: continue

                val cal = Calendar.getInstance(timeZone).apply { time = parsed }
                if (!pattern.contains("yyyy")) {
                    val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
                    cal.set(Calendar.YEAR, nowCal.get(Calendar.YEAR))
                    // If month/day already passed this year, it refers to next year's reset.
                    if (cal.timeInMillis < nowMs - 86_400_000L) {
                        cal.add(Calendar.YEAR, 1)
                    }
                }
                return cal.timeInMillis
            }
        }
        return null
    }

    fun formatCheckedTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("id-ID")).format(Date(epochMs))
    }

    fun formatShortTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(Date(epochMs))
    }
}

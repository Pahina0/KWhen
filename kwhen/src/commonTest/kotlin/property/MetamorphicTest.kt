package ap.panini.kwhen.property

import ap.panini.kwhen.testing.FailureCollector
import ap.panini.kwhen.testing.fixedClock
import ap.panini.kwhen.testing.invariantViolations
import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.configs.ENConfig
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class MetamorphicTest {

    private val utc = TimeZone.UTC

    @Test
    fun test24HourAnchorSweepIn12HourMode() {
        val failures = FailureCollector()
        var totalCases = 0

        // Sweep anchor across all 24 hours of the day (0..23)
        for (anchorHour in 0..23) {
            for (anchorMin in listOf(0, 30)) {
                val anchor = LocalDateTime(2025, 6, 15, anchorHour, anchorMin, 0)
                val anchorInst = anchor.toInstant(utc)
                val config = ENConfig(
                    use24 = false,
                    timeZone = utc
                )
                val parser = TimeParser(config, clock = fixedClock(anchorInst))

                // Test bare hours "at 1" .. "at 12" and colon times "1:15" .. "12:15"
                for (targetHour in 1..12) {
                    for (expr in listOf("at $targetHour", "at $targetHour:15")) {
                        totalCases++
                        val parsed = parser.parse("Meet me $expr")
                        if (parsed.size != 1) {
                            failures += "SIZE MISMATCH at anchor $anchor for '$expr': got ${parsed.size}"
                            continue
                        }

                        val resolved = parsed[0].start
                        val resolvedInst = resolved.toInstant(utc)
                        val diffMinutes = (resolvedInst - anchorInst).inWholeMinutes

                        // In 12h mode without am/pm, resolved time should never be in the past
                        // (except when targetHour == 12 at 12:30 where 12+12=24 wraps to 00:xx next day)
                        if (diffMinutes < 0 || diffMinutes > 24 * 60) {
                            failures += "ROLLOVER INVARIANT VIOLATION at anchor $anchor for '$expr': resolved to $resolved (diff=${diffMinutes}m)"
                        }
                    }
                }
            }
        }

        failures.assertNone("24-hour anchor sweep cases", total = totalCases)
    }

    @Test
    fun testCalendarBoundaryAndLeapYearSweep() {
        val failures = FailureCollector()
        var totalCases = 0

        val boundaryAnchors = listOf(
            LocalDateTime(2024, 2, 28, 12, 0, 0), // day before leap day
            LocalDateTime(2024, 2, 29, 12, 0, 0), // leap day
            LocalDateTime(2025, 2, 28, 12, 0, 0), // non-leap Feb 28
            LocalDateTime(2025, 1, 31, 23, 30, 0), // Jan 31 late night
            LocalDateTime(2025, 4, 30, 23, 30, 0), // Apr 30 late night
            LocalDateTime(2025, 12, 31, 23, 30, 0) // New Year's Eve late night
        )

        val weekdays = listOf(
            "Monday" to kotlinx.datetime.DayOfWeek.MONDAY,
            "Tuesday" to kotlinx.datetime.DayOfWeek.TUESDAY,
            "Wednesday" to kotlinx.datetime.DayOfWeek.WEDNESDAY,
            "Thursday" to kotlinx.datetime.DayOfWeek.THURSDAY,
            "Friday" to kotlinx.datetime.DayOfWeek.FRIDAY,
            "Saturday" to kotlinx.datetime.DayOfWeek.SATURDAY,
            "Sunday" to kotlinx.datetime.DayOfWeek.SUNDAY
        )

        for (anchor in boundaryAnchors) {
            val anchorMillis = anchor.toInstant(utc).toEpochMilliseconds()
            val parser = TimeParser(ENConfig(timeZone = utc), clock = fixedClock(anchorMillis))

            // 1. "tomorrow" -> anchor.date + 1 day
            totalCases++
            val tmrw = parser.parse("See you tomorrow")
            val expectedTmrw = anchor.date.plus(1, DateTimeUnit.DAY)
            if (tmrw.size != 1 || tmrw[0].start.date != expectedTmrw) {
                failures += "TOMORROW MISMATCH at $anchor: expected $expectedTmrw, got ${tmrw.firstOrNull()?.occurrences?.map { it.start }}"
            }

            // 2. "next week" -> anchor.date + 7 days
            totalCases++
            val nextWeek = parser.parse("See you next week")
            val expectedNextWeek = anchor.date.plus(7, DateTimeUnit.DAY)
            if (nextWeek.size != 1 || nextWeek[0].start.date != expectedNextWeek) {
                failures += "NEXT WEEK MISMATCH at $anchor: expected $expectedNextWeek, got ${nextWeek.firstOrNull()?.occurrences?.map { it.start }}"
            }

            // 3. All 7 weekdays
            for ((dayName, expectedDow) in weekdays) {
                totalCases++
                val res = parser.parse("Meeting on $dayName")
                if (res.size != 1) {
                    failures += "WEEKDAY SIZE MISMATCH at $anchor for '$dayName': got ${res.size}"
                    continue
                }
                val actual = res[0].start
                if (actual.dayOfWeek != expectedDow) {
                    failures += "WEEKDAY MISMATCH at $anchor for '$dayName': expected $expectedDow, got ${actual.dayOfWeek} ($actual)"
                }
            }
        }

        failures.assertNone("Calendar Boundary & Leap Year sweep cases", total = totalCases)
    }

    @Test
    fun testDstTransitionSweepAcrossAllWeekdays() {
        val failures = FailureCollector()
        var totalCases = 0
        val zones = listOf(
            TimeZoneContext.System.get("America/New_York"),
            TimeZoneContext.System.get("Europe/Belgrade")
        )
        val weekdays = listOf(
            "Monday" to kotlinx.datetime.DayOfWeek.MONDAY,
            "Tuesday" to kotlinx.datetime.DayOfWeek.TUESDAY,
            "Wednesday" to kotlinx.datetime.DayOfWeek.WEDNESDAY,
            "Thursday" to kotlinx.datetime.DayOfWeek.THURSDAY,
            "Friday" to kotlinx.datetime.DayOfWeek.FRIDAY,
            "Saturday" to kotlinx.datetime.DayOfWeek.SATURDAY,
            "Sunday" to kotlinx.datetime.DayOfWeek.SUNDAY
        )

        // Pre-DST dates in 2025:
        // US Spring-Forward: Mar 9, 2025; US Fall-Back: Nov 2, 2025
        // EU Spring-Forward: Mar 30, 2025; EU Fall-Back: Oct 26, 2025
        val preDstDates = listOf(
            Triple(2025, 3, 8),
            Triple(2025, 11, 1),
            Triple(2025, 3, 29),
            Triple(2025, 10, 25)
        )

        for (zone in zones) {
            for ((y, m, d) in preDstDates) {
                for (hour in listOf(0, 1, 12, 23)) {
                    val anchor = LocalDateTime(y, m, d, hour, 30, 0)
                    val anchorMillis = anchor.toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
                    val parser = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorMillis))

                    for ((dayName, expectedDow) in weekdays) {
                        totalCases++
                        val parsed = parser.parse("Schedule on $dayName")
                        if (parsed.size != 1) {
                            failures += "DST SIZE MISMATCH ($zone, anchor=$anchor, $dayName): got ${parsed.size}"
                            continue
                        }
                        val actual = parsed[0].start
                        if (actual.dayOfWeek != expectedDow) {
                            failures += "DST DOW MISMATCH ($zone, anchor=$anchor, $dayName): expected $expectedDow, got ${actual.dayOfWeek} ($actual)"
                        }
                        if (actual.hour != hour || actual.minute != 30) {
                            failures += "DST HOUR DRIFT ($zone, anchor=$anchor, $dayName): expected ${hour}:30, got ${actual.hour}:${actual.minute} ($actual)"
                        }
                    }
                }
            }
        }

        failures.assertNone("DST Transition sweep cases", total = totalCases)
    }

    @Test
    fun testPaddingAndCasingMetamorphicInvariants() {
        val failures = FailureCollector()
        var totalCases = 0
        val anchorMillis = LocalDateTime(2025, 6, 11, 9, 0, 0).toInstant(utc).toEpochMilliseconds()
        val parser = TimeParser(ENConfig(use24 = true, timeZone = utc), clock = fixedClock(anchorMillis))

        val expressions = listOf(
            "today",
            "tomorrow at 3:15pm",
            "yesterday in the evening",
            "on July 4th, 2026",
            "on the 1st of Feb",
            "on 09/25 at 10:30am",
            "from 8am to 4pm",
            "in 45 minutes",
            "in 3 days",
            "every Monday at 9am",
            "every other Tuesday",
            "biweekly",
            "next month"
        )

        val paddings = listOf(
            "" to "",
            "Please remember: " to "!",
            "Meeting scheduled " to " in the conference room.",
            "Urgent — " to " — do not miss it",
            "İstanbul office sync " to " with the team" // Includes Unicode 'İ'
        )

        fun alternateCase(s: String): String =
            s.mapIndexed { idx, ch -> if (idx % 2 == 0) ch.uppercaseChar() else ch.lowercaseChar() }.joinToString("")

        for (baseExpr in expressions) {
            val baselineList = parser.parse(baseExpr)
            if (baselineList.size != 1) {
                failures += "BASELINE FAILED on '$baseExpr': got ${baselineList.size}"
                continue
            }
            val baseline = baselineList.first()

            val caseVariants = listOf(
                baseExpr,
                baseExpr.lowercase(),
                baseExpr.uppercase(),
                alternateCase(baseExpr)
            )

            for ((prefix, suffix) in paddings) {
                for (casedExpr in caseVariants) {
                    val input = "$prefix$casedExpr$suffix"
                    totalCases++

                    val parsed = try {
                        parser.parse(input)
                    } catch (e: Exception) {
                        failures += "CRASH on '$input': ${e::class.simpleName}: ${e.message}"
                        continue
                    }

                    if (parsed.size != 1) {
                        failures += "METAMORPHIC SIZE MISMATCH on '$input': expected 1, got ${parsed.size} (${parsed.map { it.text }})"
                        continue
                    }

                    val item = parsed.first()
                    if (item.occurrences.map { it.start } != baseline.occurrences.map { it.start }) {
                        failures += "START_TIME INVARIANT VIOLATION on '$input': expected ${baseline.occurrences.map { it.start }}, got ${item.occurrences.map { it.start }}"
                    }
                    if (item.end != baseline.end) {
                        failures += "END_TIME INVARIANT VIOLATION on '$input': expected ${baseline.end}, got ${item.end}"
                    }
                    if (item.specifiedStart != baseline.specifiedStart) {
                        failures += "TAGS INVARIANT VIOLATION on '$input': expected ${baseline.specifiedStart}, got ${item.specifiedStart}"
                    }
                    if (item.recurrence?.unit != baseline.recurrence?.unit || item.recurrence?.interval != baseline.recurrence?.interval) {
                        failures += "REPEAT INVARIANT VIOLATION on '$input': expected (${baseline.recurrence?.unit}, ${baseline.recurrence?.interval}), got (${item.recurrence?.unit}, ${item.recurrence?.interval})"
                    }
                    if (item.text != input.substring(item.range)) {
                        failures += "SUBSTRING MISMATCH on '$input': item.text='${item.text}' != substring='${input.substring(item.range)}'"
                    }
                    if (!item.text.equals(casedExpr.trim(), ignoreCase = true)) {
                        failures += "EXTRACTED TEXT MISMATCH on '$input': expected '$casedExpr', got '${item.text}'"
                    }
                }
            }
        }

        failures.assertNone("Metamorphic Padding & Casing invariant cases", total = totalCases)
    }

    // ---- relations added in the suite overhaul ----

    /** Expressions that each parse to exactly one result on their own. */
    private val corpus = listOf(
        "tomorrow at 4pm", "every Monday and Friday", "from 9am to 5pm", "on the 2nd of July", "in 3 hours",
        "on 04/13/2025", "next week", "yesterday", "every other Tuesday at 10am", "for 3 days",
        "at noon", "tonight", "on Dec 25 at 6am", "until friday", "daily at 9:30am", "in half an hour",
        "this Saturday from 7pm to 11pm", "every 2 weeks", "at 3:15pm", "july 4th, 2026",
    )

    private val anchorPoint = LocalDateTime(2025, 6, 11, 8, 0, 0)

    /** The parts of a result that don't depend on where it sits in the text. */
    private fun ap.panini.kwhen.Parsed.meaning() = listOf(occurrences, specifiedStart, specifiedEnd, recurrence)

    @Test
    fun embeddingInASentenceOnlyShiftsTheRange() {
        val failures = FailureCollector("embedding")
        val parser = TimeParser(ENConfig(timeZone = utc), clock = fixedClock(anchorPoint.toInstant(utc)))
        val frames = listOf(
            "Note: " to ".", "hey team, " to " please", "(" to ")", "... " to "!", "Reminder - " to " ok?",
            "\"" to "\"", "I said " to " and meant it",
        )
        for (expr in corpus) for ((pre, post) in frames) failures.case("'$pre$expr$post'") {
            val alone = parser.parse(expr)
            val embedded = parser.parse(pre + expr + post)
            failures.checkEquals(alone.map { it.meaning() }, embedded.map { it.meaning() }) { "meaning" }
            failures.checkEquals(alone.map { it.range.first + pre.length..it.range.last + pre.length }, embedded.map { it.range }) { "ranges" }
            failures.checkEquals(alone.map { it.text }, embedded.map { it.text }) { "texts" }
        }
        failures.assertNone()
    }

    @Test
    fun synonymsMeanTheSameThing() {
        val failures = FailureCollector("synonyms")
        val parser = TimeParser(ENConfig(timeZone = utc), clock = fixedClock(anchorPoint.toInstant(utc)))
        val groups = listOf(
            listOf("see you tomorrow at 5pm", "see you tmrw at 5pm", "see you tmr at 5pm", "see you 2morrow at 5pm", "see you 2moro at 5pm"),
            listOf("today at 5pm", "tdy at 5pm", "2day at 5pm"),
            listOf("yesterday at noon", "yest at noon", "yd at noon"),
            listOf("on monday", "on mon"),
            listOf("on wednesday at 1pm", "on wed at 1pm"),
            listOf("at 5pm", "at 5 pm", "at 5p.m.", "at 5 p.m.", "at 5PM", "at 5:00pm"),
            listOf("in 5 minutes", "in 5 mins", "in 5 min"),
            listOf("in 2 hours", "in 2 hrs", "in two hours"),
            listOf("on july 4th", "on jul 4th", "on 4th of july", "on the 4th of july", "on 07/04", "on 7/4"),
            listOf("tonight", "tonite", "2nite", "2night"),
            listOf("every week", "weekly"),
            listOf("every day", "daily"),
            listOf("every other week", "biweekly"),
        )
        for (group in groups) failures.case(group.first()) {
            val reference = parser.parse(group.first()).map { it.meaning() }
            failures.check(reference.isNotEmpty()) { "'${group.first()}' found nothing" }
            for (variant in group.drop(1)) {
                failures.checkEquals(reference, parser.parse(variant).map { it.meaning() }) { "'$variant' vs '${group.first()}'" }
            }
        }
        failures.assertNone()
    }

    @Test
    fun shiftingTheReferenceShiftsRelativeResults() {
        val failures = FailureCollector("reference shift")
        // weekday expressions only keep their shape when the shift is a whole number of weeks
        val anyShift = listOf("tomorrow", "yesterday", "in 3 days", "next week", "today at 5pm", "at 3pm tomorrow", "for 2 days", "daily at 9am")
        val weekShift = listOf("on monday", "every friday", "next tuesday at 10am", "from monday to friday")
        val config = ENConfig(timeZone = utc)
        val base = TimeParser(config, clock = fixedClock(anchorPoint.toInstant(utc)))
        for (days in listOf(1, 2, 7, 14, 19, 20, 21, 28, 35, 200, 364)) {
            val shifted = TimeParser(config, clock = fixedClock(anchorPoint.plus(days, DateTimeUnit.DAY).toInstant(utc)))
            for (expr in anyShift + if (days % 7 == 0) weekShift else emptyList()) failures.case("+$days days '$expr'") {
                val before = base.parse(expr).map { p -> p.occurrences.map { o -> o.start to o.end } }
                val after = shifted.parse(expr).map { p -> p.occurrences.map { o -> o.start to o.end } }
                val expected = before.map { occ ->
                    occ.map { (s, e) -> s.plus(days, DateTimeUnit.DAY) to e?.plus(days, DateTimeUnit.DAY) }
                }
                failures.checkEquals(expected, after) { "occurrences" }
            }
        }
        failures.assertNone()
    }

    private fun LocalDateTime.plus(n: Int, unit: DateTimeUnit.DateBased) = LocalDateTime(date.plus(n, unit), time)

    @Test
    fun fixedOffsetZonesGiveTheSameWallClockResults() {
        val failures = FailureCollector("fixed offsets")
        val offsets = listOf(UtcOffset(hours = 5, minutes = 30), UtcOffset(hours = -8), UtcOffset(hours = 14), UtcOffset(hours = -12))
        val inUtc = TimeParser(ENConfig(timeZone = utc), clock = fixedClock(anchorPoint.toInstant(utc)))
        for (offset in offsets) {
            val zone = FixedOffsetTimeZone(offset)
            val local = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorPoint.toInstant(zone)))
            for (expr in corpus) failures.case("$offset '$expr'") {
                failures.checkEquals(inUtc.parse(expr), local.parse(expr)) { "results" }
            }
        }
        failures.assertNone()
    }

    @Test
    fun separateSentencesParseSeparately() {
        val failures = FailureCollector("concatenation")
        val parser = TimeParser(ENConfig(timeZone = utc), clock = fixedClock(anchorPoint.toInstant(utc)))
        val joiner = ". Then we talk "
        for (a in corpus) for (b in corpus.shuffled(kotlin.random.Random(a.hashCode())).take(4)) failures.case("'$a' + '$b'") {
            val left = parser.parse(a)
            val right = parser.parse(b)
            val shift = a.length + joiner.length
            val both = parser.parse(a + joiner + b)
            failures.checkEquals(
                left.map { it.meaning() to it.range } + right.map { it.meaning() to (it.range.first + shift..it.range.last + shift) },
                both.map { it.meaning() to it.range },
            ) { "results" }
        }
        failures.assertNone()
    }

    @Test
    fun europeanModeOnlyChangesNumericDates() {
        val failures = FailureCollector("european toggle")
        val us = TimeParser(ENConfig(timeZone = utc), clock = fixedClock(anchorPoint.toInstant(utc)))
        val eu = TimeParser(ENConfig(useEuropeanDate = true, timeZone = utc), clock = fixedClock(anchorPoint.toInstant(utc)))
        val unaffected = corpus.filter { '/' !in it } + listOf("on 05/05", "on 12/12/2024", "on 3-3-2025")
        for (expr in unaffected) failures.case("'$expr'") {
            failures.checkEquals(us.parse(expr), eu.parse(expr)) { "results" }
        }
        for ((usText, euText) in listOf("on 04/13/2025" to "on 13/04/2025", "on 07/04" to "on 04/07", "on 1-2-2026" to "on 2-1-2026")) {
            failures.case("'$usText' vs '$euText'") {
                failures.checkEquals(us.parse(usText).map { it.meaning() }, eu.parse(euText).map { it.meaning() }) { "swapped" }
            }
        }
        failures.assertNone()
    }
}

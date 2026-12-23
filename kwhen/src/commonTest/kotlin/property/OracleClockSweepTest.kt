package ap.panini.kwhen.property

import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.testing.TIME_FORMATS
import ap.panini.kwhen.testing.collectFailures
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.invariantViolations
import ap.panini.kwhen.testing.pad2
import ap.panini.kwhen.testing.parserAt
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlin.test.Test

/**
 * Clock times checked against an independent model of the rules in AGENTS.md §7.3.
 *
 * - With am/pm, the time is taken as written, on the reference date.
 * - Without am/pm, in 12-hour mode, an hour of 1–12 names a position on a 12-hour dial, and the result is the
 *   first time that dial position comes round strictly after the reference moment. Hours 0 and 13–23 can only
 *   be 24-hour readings, so they come round once a day.
 * - In 24-hour mode, every hour comes round once a day.
 * - The end of a range of bare hours is the first time its reading comes round strictly after the start.
 */
class OracleClockSweepTest {

    /** The first moment after [after] whose clock reads [hour]:[minute], on a 12-hour dial if [twelveHourDial]. */
    private fun nextReading(after: LocalDateTime, hour: Int, minute: Int, twelveHourDial: Boolean): LocalDateTime {
        val hours = if (twelveHourDial) listOf(hour % 12, hour % 12 + 12) else listOf(hour)
        return (0..1).flatMap { offset ->
            val date = after.date.plus(offset, DateTimeUnit.DAY)
            hours.map { LocalDateTime(date, LocalTime(it, minute)) }
        }.filter { it > after }.min()
    }

    /** Fields a resolved start names: the clock, plus any calendar field that moved off the reference. */
    private fun clockTags(reference: LocalDateTime, resolved: LocalDateTime): Set<TimeUnit> = buildSet {
        add(TimeUnit.HOUR); add(TimeUnit.MINUTE)
        if (resolved.date != reference.date) add(TimeUnit.DAY)
        if (resolved.month != reference.month) add(TimeUnit.MONTH)
        if (resolved.year != reference.year) add(TimeUnit.YEAR)
    }

    private val sweepDates = listOf(LocalDate(2025, 6, 11), LocalDate(2025, 12, 31), LocalDate(2024, 2, 28))

    /** Every quarter hour of each sweep date. */
    private val sweepAnchors = sweepDates.flatMap { d ->
        (0 until 24 * 4).map { q -> LocalDateTime(d, LocalTime(q / 4, q % 4 * 15)) }
    }

    @Test
    fun explicitAmPmIsTakenAsWritten() = collectFailures("am/pm") {
        val anchor = LocalDateTime(2025, 6, 11, 8, 0)
        val parser = parserAt(anchor)
        for (hour in 0..23) for (minute in 0..59) for (format in TIME_FORMATS) {
            if (format.name == "ham" && minute != 0) continue
            val text = format.render(LocalTime(hour, minute))
            val input = "call at $text ok"
            case(input) {
                val parsed = parser.parse(input)
                record(invariantViolations(input, parsed))
                check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                val p = parsed.firstOrNull() ?: return@case
                checkEquals("at $text", p.text) { "text" }
                checkEquals(LocalDateTime(anchor.date, LocalTime(hour, minute)), p.start) { "start" }
                checkEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), p.specifiedStart) { "specifiedStart" }
            }
        }
    }

    @Test
    fun bareHoursRollForwardToTheNextReading() = collectFailures("bare hours, 12h mode") {
        for (anchor in sweepAnchors) {
            val parser = parserAt(anchor)
            val inputs = (0..23).map { h -> Triple("at $h", h, 0) } +
                (0..23).flatMap { h -> listOf(0, 15).map { m -> Triple("at $h:${m.pad2()}", h, m) } }
            for ((expr, hour, minute) in inputs) {
                case("$anchor '$expr'") {
                    val parsed = parser.parse("meet $expr")
                    record(invariantViolations("meet $expr", parsed))
                    check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                    val p = parsed.firstOrNull() ?: return@case
                    val expected = nextReading(anchor, hour, minute, twelveHourDial = hour in 1..12)
                    checkEquals(expected, p.start) { "start" }
                    checkEquals(clockTags(anchor, expected), p.specifiedStart) { "specifiedStart" }
                }
            }
        }
    }

    @Test
    fun twentyFourHourModeRollsForwardOncePerDay() = collectFailures("24h mode") {
        for (anchor in sweepAnchors.filterIndexed { i, _ -> i % 2 == 0 }) {
            val parser = parserAt(anchor, en(use24 = true))
            for (hour in 0..23) for (minute in listOf(0, 15, 59)) {
                val expr = "at ${hour.pad2()}:${minute.pad2()}"
                case("$anchor '$expr'") {
                    val parsed = parser.parse("meet $expr")
                    check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                    val p = parsed.firstOrNull() ?: return@case
                    val expected = nextReading(anchor, hour, minute, twelveHourDial = false)
                    checkEquals(expected, p.start) { "start" }
                    checkEquals(clockTags(anchor, expected), p.specifiedStart) { "specifiedStart" }
                }
            }
        }
    }

    @Test
    fun rangesOfBareHoursEndAfterTheyStart() = collectFailures("bare-hour ranges") {
        for (anchor in sweepAnchors.filter { it.minute == 0 || it.minute == 30 }) {
            val parser = parserAt(anchor)
            for (from in 1..12) for (to in 1..12) {
                if (from == to) continue
                val expr = "from $from to $to"
                case("$anchor '$expr'") {
                    val parsed = parser.parse("busy $expr")
                    record(invariantViolations("busy $expr", parsed))
                    check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                    val p = parsed.firstOrNull() ?: return@case
                    val start = nextReading(anchor, from, 0, twelveHourDial = true)
                    checkEquals(start, p.start) { "start" }
                    checkEquals(nextReading(start, to, 0, twelveHourDial = true), p.end) { "end" }
                }
            }
        }
    }

    @Test
    fun untilABareHourEndsAtItsNextReading() = collectFailures("until a bare hour") {
        for (anchor in sweepAnchors) {
            val parser = parserAt(anchor)
            for (to in 1..12) {
                val expr = "until $to"
                case("$anchor '$expr'") {
                    val parsed = parser.parse("busy $expr")
                    record(invariantViolations("busy $expr", parsed))
                    check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                    val p = parsed.firstOrNull() ?: return@case
                    checkEquals(anchor, p.start) { "start" }
                    checkEquals(nextReading(anchor, to, 0, twelveHourDial = true), p.end) { "end" }
                }
            }
        }
    }
}

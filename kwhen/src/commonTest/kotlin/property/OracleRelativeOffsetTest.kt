package ap.panini.kwhen.property

import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.testing.Anchors
import ap.panini.kwhen.testing.Zones
import ap.panini.kwhen.testing.collectFailures
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.instantIn
import ap.panini.kwhen.testing.invariantViolations
import ap.panini.kwhen.testing.parserAt
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * "in N units", "after N units" and "for N units", checked against kotlinx-datetime arithmetic: clock units
 * (seconds, minutes, hours) are elapsed time, so they cross DST changes as real hours; calendar units (days,
 * weeks, months, years) keep the wall-clock time.
 */
class OracleRelativeOffsetTest {

    private data class Unit(val unit: TimeUnit, val singular: String, val plural: String)

    private val units = listOf(
        Unit(TimeUnit.SECOND, "second", "seconds"), Unit(TimeUnit.SECOND, "sec", "secs"),
        Unit(TimeUnit.MINUTE, "minute", "minutes"), Unit(TimeUnit.MINUTE, "min", "mins"),
        Unit(TimeUnit.HOUR, "hour", "hours"), Unit(TimeUnit.HOUR, "hr", "hrs"),
        Unit(TimeUnit.DAY, "day", "days"),
        Unit(TimeUnit.WEEK, "week", "weeks"), Unit(TimeUnit.WEEK, "wk", "wks"),
        Unit(TimeUnit.MONTH, "month", "months"), Unit(TimeUnit.MONTH, "mo", "mos"),
        Unit(TimeUnit.YEAR, "year", "years"), Unit(TimeUnit.YEAR, "yr", "yrs"),
    )

    private val amounts = (1..12).toList() + listOf(15, 24, 30, 31, 45, 59, 60, 100, 365)

    private val anchors: List<Pair<LocalDateTime, TimeZone>> =
        Anchors.calendarEdges.map { it to Zones.UTC } + listOf(
            Anchors.US_SPRING_EVE_2025 to Zones.NEW_YORK,
            Anchors.EU_FALL_EVE_2025 to Zones.BERLIN,
        )

    /** [from] moved on by [n] [unit]s, the way the docs promise. */
    private fun shift(from: LocalDateTime, n: Int, unit: TimeUnit, zone: TimeZone): LocalDateTime {
        fun elapsed(d: Duration) = (from.instantIn(zone) + d).toLocalDateTime(zone)
        fun calendar(u: DateTimeUnit.DateBased) = LocalDateTime(from.date.plus(n, u), from.time)
        return when (unit) {
            TimeUnit.SECOND -> elapsed(n.seconds)
            TimeUnit.MINUTE -> elapsed(n.minutes)
            TimeUnit.HOUR -> elapsed(n.hours)
            TimeUnit.DAY -> calendar(DateTimeUnit.DAY)
            TimeUnit.WEEK -> calendar(DateTimeUnit.WEEK)
            TimeUnit.MONTH -> calendar(DateTimeUnit.MONTH)
            TimeUnit.YEAR -> calendar(DateTimeUnit.YEAR)
        }
    }

    @Test
    fun inAndAfterMoveTheStart() = collectFailures("in/after N units") {
        for ((anchor, zone) in anchors) {
            val parser = parserAt(anchor, en(timeZone = zone))
            for (prep in listOf("in", "after")) for (u in units) for (n in amounts) {
                val expr = "$prep $n ${if (n == 1) u.singular else u.plural}"
                val input = "the alarm goes off $expr"
                case("$anchor $zone '$expr'") {
                    val parsed = parser.parse(input)
                    record(invariantViolations(input, parsed))
                    check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                    val p = parsed.firstOrNull() ?: return@case
                    checkEquals(expr, p.text) { "text" }
                    checkEquals(shift(anchor, n, u.unit, zone), p.start) { "start" }
                    checkEquals(setOf(u.unit), p.specifiedStart) { "specifiedStart" }
                    checkEquals(null, p.end) { "end" }
                }
            }
        }
    }

    @Test
    fun forSetsTheEnd() = collectFailures("for N units") {
        for ((anchor, zone) in anchors) {
            val parser = parserAt(anchor, en(timeZone = zone))
            for (u in units) for (n in amounts) {
                val expr = "for $n ${if (n == 1) u.singular else u.plural}"
                val input = "the sale runs $expr"
                case("$anchor $zone '$expr'") {
                    val parsed = parser.parse(input)
                    record(invariantViolations(input, parsed))
                    check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                    val p = parsed.firstOrNull() ?: return@case
                    checkEquals(expr, p.text) { "text" }
                    checkEquals(anchor, p.start) { "start" }
                    checkEquals(shift(anchor, n, u.unit, zone), p.end) { "end" }
                    checkEquals(emptySet(), p.specifiedStart) { "specifiedStart" }
                    checkEquals(setOf(u.unit), p.specifiedEnd) { "specifiedEnd" }
                }
            }
        }
    }

    @Test
    fun numberWordsMatchDigits() = collectFailures("number words") {
        val words = listOf("a", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
        val parser = parserAt()
        for ((i, word) in words.withIndex()) for (u in units) {
            val n = maxOf(i, 1)
            val unitWord = if (n == 1) u.singular else u.plural
            val article = if (word == "a" && unitWord.first() == 'h') "an" else word
            case("'in $article $unitWord'") {
                val byWord = parser.parse("ping me in $article $unitWord")
                val byDigit = parser.parse("ping me in $n $unitWord")
                check(byWord.size == 1) { "expected one result, got ${byWord.map { it.text }}" }
                checkEquals(byDigit.map { it.occurrences }, byWord.map { it.occurrences }) { "occurrences vs digits" }
                checkEquals(byDigit.map { it.specifiedStart }, byWord.map { it.specifiedStart }) { "specifiedStart vs digits" }
            }
        }
    }

    @Test
    fun halvesAndQuartersAreFixedLengths() = collectFailures("partial units") {
        // a month counts as 30 days and a year as 365 when split into halves and quarters
        val lengths = mapOf(
            "minute" to 1.minutes, "hour" to 1.hours, "day" to 1.days,
            "week" to 7.days, "month" to 30.days, "year" to 365.days,
        )
        for ((anchor, zone) in anchors) {
            val parser = parserAt(anchor, en(timeZone = zone))
            for ((unitWord, length) in lengths) for ((phrase, fraction) in listOf("half a" to 0.5, "a quarter of a" to 0.25, "a quarter" to 0.25)) {
                val expr = "in $phrase $unitWord".replace("a hour", "an hour")
                case("$anchor $zone '$expr'") {
                    val parsed = parser.parse("leave $expr")
                    record(invariantViolations("leave $expr", parsed))
                    check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                    val p = parsed.firstOrNull() ?: return@case
                    checkEquals(expr, p.text) { "text" }
                    val expected = (anchor.instantIn(zone) + length * fraction).toLocalDateTime(zone)
                    checkEquals(expected, p.start) { "start" }
                }
            }
        }
    }
}

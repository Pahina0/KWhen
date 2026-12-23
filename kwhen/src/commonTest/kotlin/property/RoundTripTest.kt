package ap.panini.kwhen.property

import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.testing.Anchors
import ap.panini.kwhen.testing.DATE_FORMATS
import ap.panini.kwhen.testing.TIME_FORMATS
import ap.panini.kwhen.testing.collectFailures
import ap.panini.kwhen.testing.daysIn
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.invariantViolations
import ap.panini.kwhen.testing.parserAt
import ap.panini.kwhen.testing.pick
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.random.Random
import kotlin.test.Test

/**
 * Random date and time → text in a random format → parse → the same date and time again, with exactly the
 * fields the text names reported as specified.
 */
class RoundTripTest {

    private val anchor = Anchors.WED_2025_06_11_0800

    private val templates = listOf(
        "{D} at {T}", "on {D} at {T}", "at {T} on {D}", "{T} on {D}", "{D} {T}", "{T} {D}",
    )

    private fun Random.date(withYear: Boolean): LocalDate {
        val year = if (withYear) nextInt(1951, 2051) else anchor.year
        val month = nextInt(1, 13)
        return LocalDate(year, month, nextInt(1, daysIn(year, month) + 1))
    }

    @Test
    fun dateAndTimeSurviveARoundTrip() = collectFailures("date+time round trip") {
        val rng = Random(seed = 20250611)
        repeat(3000) { iter ->
            val format = rng.pick(DATE_FORMATS)
            val european = format.numeric && rng.nextBoolean()
            val date = rng.date(withYear = TimeUnit.YEAR in format.specifies)
            val time = LocalTime(rng.nextInt(24), rng.pick(listOf(0, rng.nextInt(60))))
            val timeFormat = rng.pick(TIME_FORMATS)
            if (timeFormat.name == "ham" && time.minute != 0) return@repeat
            val expr = rng.pick(templates)
                .replace("{D}", format.render(date, european))
                .replace("{T}", timeFormat.render(time))
            val input = "Reminder: $expr please"
            case("#$iter ${format.name}/${timeFormat.name} eu=$european '$input'") {
                val parsed = parserAt(anchor, en(useEuropeanDate = european)).parse(input)
                record(invariantViolations(input, parsed))
                check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                val p = parsed.firstOrNull() ?: return@case
                checkEquals(expr, p.text) { "text" }
                checkEquals(LocalDateTime(date, time), p.start) { "start" }
                checkEquals(format.specifies + TimeUnit.HOUR + TimeUnit.MINUTE, p.specifiedStart) { "specifiedStart" }
            }
        }
    }

    @Test
    fun datesAloneSurviveARoundTrip() = collectFailures("date round trip") {
        val rng = Random(seed = 7)
        repeat(1500) { iter ->
            val format = rng.pick(DATE_FORMATS)
            val european = format.numeric && rng.nextBoolean()
            val date = rng.date(withYear = TimeUnit.YEAR in format.specifies)
            val prefix = rng.pick(listOf("", "on ", "due "))
            val rendered = format.render(date, european)
            val input = "Ship it $prefix$rendered."
            case("#$iter ${format.name} eu=$european '$input'") {
                val parsed = parserAt(anchor, en(useEuropeanDate = european)).parse(input)
                check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                val p = parsed.firstOrNull() ?: return@case
                checkEquals(if (prefix == "on ") "on $rendered" else rendered, p.text) { "text" }
                checkEquals(LocalDateTime(date, anchor.time), p.start) { "start" }
                checkEquals(format.specifies, p.specifiedStart) { "specifiedStart" }
            }
        }
    }
}

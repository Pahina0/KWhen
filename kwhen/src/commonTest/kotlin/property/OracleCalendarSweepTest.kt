package ap.panini.kwhen.property

import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.testing.DATE_FORMATS
import ap.panini.kwhen.testing.collectFailures
import ap.panini.kwhen.testing.daysIn
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.invariantViolations
import ap.panini.kwhen.testing.parserAt
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlin.test.Test

/**
 * Every month × every day 1–31, in every supported date format, in a common and a leap year, US and European.
 *
 * The oracle is the calendar itself: a real date must come back exactly, with the fields the format names; a date
 * that doesn't exist (31 June, 29 February 2025) must not come back as some other date.
 */
class OracleCalendarSweepTest {

    @Test
    fun everyDayOfEveryMonthInEveryFormat() = collectFailures("calendar sweep") {
        for (year in listOf(2025, 2024)) {
            val anchor = LocalDateTime(year, 6, 11, 8, 0, 0)
            for (european in listOf(false, true)) {
                val parser = parserAt(anchor, en(useEuropeanDate = european))
                for (format in DATE_FORMATS) {
                    if (european && !format.numeric) continue
                    for (month in 1..12) for (day in 1..31) {
                        val valid = day <= daysIn(year, month)
                        // render through a real date where one exists; otherwise build the text by hand
                        val rendered = if (valid) {
                            format.render(LocalDate(year, month, day), european)
                        } else {
                            format.render(LocalDate(year, month, 1), european).replaceDay(format.name, day, european)
                        }
                        val input = "remind me $rendered please"
                        case("$year eu=$european ${format.name} '$input'") {
                            val parsed = parser.parse(input)
                            record(invariantViolations(input, parsed))
                            if (valid) {
                                check(parsed.size == 1) { "expected one result, got ${parsed.map { it.text }}" }
                                val p = parsed.firstOrNull() ?: return@case
                                checkEquals(rendered, p.text) { "text" }
                                checkEquals(LocalDateTime(year, month, day, 8, 0), p.start) { "start" }
                                checkEquals(format.specifies, p.specifiedStart) { "specifiedStart" }
                            } else {
                                val bogus = parsed.filter { TimeUnit.DAY in it.specifiedStart }
                                check(bogus.isEmpty()) {
                                    "$month/$day doesn't exist in $year but came back as " +
                                        bogus.map { "'${it.text}' -> ${it.start}" }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** With `preferFuture`, a date without a year is the first such date from today on; one with a year is as written. */
    @Test
    fun everyDayOfTheYearInTheFuture() = collectFailures("future calendar sweep") {
        for (anchorDate in listOf(LocalDate(2025, 6, 11), LocalDate(2024, 12, 31), LocalDate(2027, 1, 1))) {
            val parser = parserAt(LocalDateTime(anchorDate, LocalTime(8, 0)), en(preferFuture = true))
            for (format in DATE_FORMATS) for (month in 1..12) for (day in 1..daysIn(anchorDate.year, month)) {
                val written = LocalDate(anchorDate.year, month, day)
                val expected = if (TimeUnit.YEAR in format.specifies) written else {
                    generateSequence(anchorDate) { it.plus(1, DateTimeUnit.DAY) }
                        .first { it.month == written.month && it.day == day }
                }
                val input = "remind me ${format.render(written, false)} please"
                case("$anchorDate ${format.name} '$input'") {
                    val parsed = parser.parse(input)
                    record(invariantViolations(input, parsed))
                    checkEquals(listOf(LocalDateTime(expected, LocalTime(8, 0))), parsed.map { it.start }) { "start" }
                    checkEquals(listOf(format.specifies), parsed.map { it.specifiedStart }) { "specifiedStart" }
                }
            }
        }
    }

    /** Swaps the day number into a rendering of the 1st of the month, for days that have no [LocalDate]. */
    private fun String.replaceDay(format: String, day: Int, european: Boolean): String {
        val ord = day.toString() + ap.panini.kwhen.testing.ordinalSuffix(day)
        return when (format) {
            "Month d", "Month d, yyyy" -> replaceFirst(Regex("\\b1\\b"), "$day")
            "Mon dth", "dth of Month", "the dth of Month", "Mon. dth yyyy" -> replaceFirst("1st", ord)
            "d Month yyyy" -> replaceFirst(Regex("^1\\b"), "$day")
            "mm/dd", "mm/dd/yy" -> if (european) replaceFirst(Regex("^01"), day.toString().padStart(2, '0'))
                else replaceFirst(Regex("/01"), "/" + day.toString().padStart(2, '0'))
            "m/d/yyyy" -> if (european) replaceFirst(Regex("^1/"), "$day/") else replaceFirst(Regex("/1/"), "/$day/")
            "m-d-yyyy" -> if (european) replaceFirst(Regex("^1-"), "$day-") else replaceFirst(Regex("-1-"), "-$day-")
            "yyyy-mm-dd" -> replaceFirst(Regex("-01$"), "-" + day.toString().padStart(2, '0'))
            else -> error("no day substitution for $format")
        }
    }
}

package ap.panini.kwhen.en

import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.TimeUnit.DAY
import ap.panini.kwhen.TimeUnit.HOUR
import ap.panini.kwhen.TimeUnit.MINUTE
import ap.panini.kwhen.TimeUnit.MONTH
import ap.panini.kwhen.TimeUnit.WEEK
import ap.panini.kwhen.TimeUnit.YEAR
import ap.panini.kwhen.testing.assertNone
import ap.panini.kwhen.testing.assertSingle
import ap.panini.kwhen.testing.collectFailures
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.invariantViolations
import ap.panini.kwhen.testing.parserAt
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test

/** `ENConfig(preferFuture = true)`: whatever has already passed moves to its next occurrence. */
class PreferFutureTest {

    /** Wednesday 11 June 2025, 12:00. */
    private val noon = at(2025, 6, 11, 12)
    private val parser = future(noon)
    private val current = parserAt(noon)

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0) =
        LocalDateTime(year, month, day, hour, minute)

    private fun future(anchor: LocalDateTime, use24: Boolean = false): TimeParser =
        parserAt(anchor, en(use24 = use24, preferFuture = true))

    @Test
    fun juneSaidInDecember() {
        val december = at(2026, 12, 23)
        parserAt(december).assertSingle("in june") { start(at(2026, 6, 23)); specifiedStart(MONTH) }
        future(december).assertSingle("in june") {
            text("in june"); range(0..6)
            start(at(2027, 6, 23)); end(null)
            specifiedStart(MONTH); specifiedEnd(); noRecurrence()
        }
    }

    @Test
    fun monthsAndDates() {
        parser.assertSingle("in may") { start(at(2026, 5, 11)) }
        parser.assertSingle("in july") { start(at(2025, 7, 11)) }
        for (text in listOf("june 5", "the 5th of june", "6/5")) {
            parser.assertSingle(text) { start(at(2026, 6, 5)); specifiedStart(MONTH, DAY) }
            current.assertSingle(text) { start(at(2025, 6, 5)); specifiedStart(MONTH, DAY) }
        }
        parser.assertSingle("june 20") { start(at(2025, 6, 20)) }
        parser.assertSingle("june 11") { start(noon) }
        parser.assertSingle("june 11 at 7am") { start(at(2026, 6, 11, 7)); specifiedStart(MONTH, DAY, HOUR, MINUTE) }
        parser.assertSingle("june 11 at 5pm") { start(at(2025, 6, 11, 17)) }
        parser.assertSingle("this june") { start(noon) }
    }

    @Test
    fun aMonthHasPassedOnlyOnceItIsOver() {
        parser.assertSingle("in june") { start(noon) }
        parser.assertSingle("in june at 7am") { start(at(2025, 6, 11, 7)) }
        future(at(2025, 7, 1)).assertSingle("in june at 7am") { start(at(2026, 6, 1, 7)) }
    }

    @Test
    fun daysOfTheMonth() {
        parser.assertSingle("on the 3rd") { start(at(2025, 7, 3)); specifiedStart(DAY) }
        current.assertSingle("on the 3rd") { start(at(2025, 6, 3)) }
        parser.assertSingle("on the 11th") { start(noon) }
        parser.assertSingle("on the 20th") { start(at(2025, 6, 20)) }
        future(at(2025, 12, 11)).assertSingle("on the 3rd") { start(at(2026, 1, 3)) }
    }

    @Test
    fun daysThatSomeMonthsAndYearsLack() {
        future(at(2025, 1, 31)).assertSingle("the 31st at 7am") { start(at(2025, 3, 31, 7)) }
        future(at(2024, 6, 11)).assertSingle("feb 29") { start(at(2028, 2, 29)) }
        parser.assertNone("feb 29")

        parser.assertSingle("on the 31st") { start(at(2025, 7, 31)); specifiedStart(DAY) }
        parser.assertSingle("7am on the 31st") { start(at(2025, 7, 31, 7)); specifiedStart(DAY, HOUR, MINUTE) }
        parser.assertSingle("the 31st at 7am") { start(at(2025, 7, 31, 7)) }
        parser.assertNone("june the 31st")
        current.assertNone("on the 31st")
    }

    @Test
    fun weekdays() {
        parser.assertSingle("wednesday at 7am") { start(at(2025, 6, 18, 7)); specifiedStart(WEEK, HOUR, MINUTE) }
        current.assertSingle("wednesday at 7am") { start(at(2025, 6, 11, 7)) }
        parser.assertSingle("wednesday") { start(noon) }
        parser.assertSingle("wednesday at 5pm") { start(at(2025, 6, 11, 17)) }
        parser.assertSingle("monday at 7am") { start(at(2025, 6, 16, 7)) }
        // 16 June 2026 is a Tuesday: the weekday wins, on the closest Monday before it
        future(at(2025, 12, 23)).assertSingle("monday june 16") { start(at(2026, 6, 15)) }
    }

    @Test
    fun clockTimes() {
        parser.assertSingle("at 7am") { start(at(2025, 6, 12, 7)); specifiedStart(HOUR, MINUTE) }
        current.assertSingle("at 7am") { start(at(2025, 6, 11, 7)) }
        parser.assertSingle("at 12pm") { start(noon) }
        parser.assertSingle("at 5pm") { start(at(2025, 6, 11, 17)) }
        parser.assertSingle("in the morning") { start(at(2025, 6, 12, 9)); specifiedStart(HOUR) }
        parser.assertSingle("in the evening") { start(at(2025, 6, 11, 18)) }
        future(noon, use24 = true).assertSingle("at 7") { start(at(2025, 6, 12, 7)) }
        future(at(2025, 12, 31)).assertSingle("at 7am") { start(at(2026, 1, 1, 7)) }
    }

    @Test
    fun relativeWordsAndWrittenYearsNeverMove() {
        for (text in listOf(
            "yesterday", "yesterday at 5pm", "yesterday morning", "today", "today at 7am", "7am today",
            "this morning", "this morning at 8am", "now", "this week", "this month", "this year",
            "june 5 2024", "may 2025", "6/5/2025", "tomorrow", "in 3 days", "next week",
            "from 7am until tomorrow", "june 3 until today", "from june 3 to july 10 2025",
        )) {
            val expected = current.assertSingle(text)
            parser.assertSingle(text) {
                start(expected.start); end(expected.end)
                specifiedStart(*expected.specifiedStart.toTypedArray())
                specifiedEnd(*expected.specifiedEnd.toTypedArray())
            }
        }
        // yesterday names its month here, and must not be read as next year's 31 May
        future(at(2025, 6, 1)).assertSingle("yesterday") { start(at(2025, 5, 31)); specifiedStart(DAY, MONTH) }
        future(at(2025, 6, 11, 22)).assertSingle("tonight") { start(at(2025, 6, 11, 20)) }
    }

    @Test
    fun clockRanges() {
        parser.assertSingle("from 9am to 5pm") {
            start(at(2025, 6, 12, 9)); end(at(2025, 6, 12, 17))
            specifiedStart(HOUR, MINUTE); specifiedEnd(HOUR, MINUTE)
        }
        parser.assertSingle("from 9am to 8am") { start(at(2025, 6, 12, 9)); end(at(2025, 6, 13, 8)) }
        parser.assertSingle("from 1pm to 5pm") { start(at(2025, 6, 11, 13)); end(at(2025, 6, 11, 17)) }
        parser.assertSingle("wednesday from 9am to 5pm") { start(at(2025, 6, 18, 9)); end(at(2025, 6, 18, 17)) }
        parser.assertSingle("june 3 from 9am to 5pm") { start(at(2026, 6, 3, 9)); end(at(2026, 6, 3, 17)) }
        // 3:30 comes round after midnight, so the end names a day of its own
        future(at(2025, 6, 11, 16)).assertSingle("from 3pm to 3:30") {
            start(at(2025, 6, 12, 15)); end(at(2025, 6, 13, 3, 30))
        }
    }

    @Test
    fun datedRanges() {
        parser.assertSingle("from june 3 to june 10") { start(at(2026, 6, 3)); end(at(2026, 6, 10)) }
        parser.assertSingle("from june 3 to july 10") { start(at(2026, 6, 3)); end(at(2026, 7, 10)) }
        parser.assertSingle("from the 3rd to the 5th") { start(at(2025, 7, 3)); end(at(2025, 7, 5)) }
        parser.assertSingle("from 7am until the 15th") { start(at(2025, 6, 12, 7)); end(at(2025, 6, 15)) }
        future(at(2026, 12, 23)).assertSingle("from december 20 to january 5") {
            start(at(2027, 12, 20)); end(at(2028, 1, 5))
        }
        // the end names only its day, so it first goes to the month after the start, then a year on with it
        parser.assertSingle("june 11 at 7am until the 5th") { start(at(2026, 6, 11, 7)); end(at(2026, 7, 5)) }
        // Friday 15 May 2026, not a year after Friday 13 June 2025
        parser.assertSingle("monday in may until friday") { start(at(2026, 5, 11)); end(at(2026, 5, 15)) }
        parser.assertSingle("until may") { start(noon); end(at(2026, 5, 11)) }
    }

    @Test
    fun durations() {
        parser.assertSingle("7am for 2 hours") { start(at(2025, 6, 12, 7)); end(at(2025, 6, 12, 9)) }
        parser.assertSingle("7am for 2 days") { start(at(2025, 6, 12, 7)); end(at(2025, 6, 14, 7)) }
        parser.assertSingle("for 3 days from june 3rd") { start(at(2026, 6, 3)); end(at(2026, 6, 6)) }
        parser.assertSingle("june 5 for 1 year") { start(at(2026, 6, 5)); end(at(2027, 6, 5)); specifiedEnd(YEAR) }
        future(at(2025, 5, 31)).assertSingle("the 30th for 3 days") { start(at(2025, 6, 30)); end(at(2025, 7, 3)) }
    }

    @Test
    fun recurrences() {
        parser.assertSingle("every day at 7am") { start(at(2025, 6, 12, 7)); recurrence(DAY) }
        parser.assertSingle("every wednesday at 7am") { start(at(2025, 6, 18, 7)); recurrence(WEEK) }
        parser.assertSingle("every 5th") { start(at(2025, 7, 5)); recurrence(MONTH) }
        parser.assertSingle("every june 5th") { start(at(2026, 6, 5)); recurrence(YEAR) }
        parser.assertSingle("daily") { start(noon); recurrence(DAY) }
    }

    @Test
    fun eachStartOfAListMovesOnItsOwn() {
        parser.assertSingle("wednesday and friday at 7am") { starts(at(2025, 6, 13, 7), at(2025, 6, 18, 7)) }
        parser.assertSingle("wednesday and friday from 9am to 5pm") {
            occurrences(
                at(2025, 6, 13, 9) to at(2025, 6, 13, 17),
                at(2025, 6, 18, 9) to at(2025, 6, 18, 17),
            )
        }
        parser.assertSingle("june 5 and june 20") { starts(at(2025, 6, 20), at(2026, 6, 5)) }
        parser.assertSingle("yesterday and the 3rd") { starts(at(2025, 6, 10), at(2025, 7, 3)) }
    }

    @Test
    fun combinationsNeverStartInThePastOrEndBeforeTheyStart() = collectFailures("prefer future") {
        val dates = listOf("", "june 5", "july 4", "in may", "the 3rd", "the 31st", "wednesday", "monday", "friday the 13th", "monday in may",
            "june 5 and june 20", "wednesday and friday", "monday in june", "every day", "the 3rd of next month")
        val times = listOf("", "at 7am", "at 3", "in the morning", "at 10:30")
        val ends = listOf("", "to 5pm", "to 9", "to noon", "for 3 hours", "for 2 weeks", "for 1 year", "until friday", "until june 8", "until the 5th",
            "until the 31st", "until june 20", "to 3:30", "for 3 days", "for 2 days until 5pm")
        for (anchor in listOf(noon, at(2024, 2, 29, 23, 30), at(2025, 12, 31, 23, 30), at(2025, 1, 31, 0, 0))) {
            val parser = future(anchor)
            for (d in dates) for (t in times) for (e in ends) {
                for (words in listOf(listOf(d, t, e), listOf(t, d, e), listOf(e, d, t))) {
                    val input = words.filter { it.isNotEmpty() }.joinToString(" ")
                    case("$anchor '$input'") {
                        val parsed = parser.parse(input)
                        record(invariantViolations(input, parsed))
                        val past = parsed.filter { it.start < anchor }
                        check(past.isEmpty()) { "starts in the past: ${past.map { "'${it.text}' -> ${it.start}" }}" }
                    }
                }
            }
        }
    }

    @Test
    fun aTimeBeforeARecurring31stKeepsTheDay() {
        // was 1 July, with or without preferFuture
        current.assertSingle("7am every 31st") { start(at(2025, 7, 31, 7)); recurrence(MONTH) }
        parser.assertSingle("7am every 31st") { start(at(2025, 7, 31, 7)); recurrence(MONTH) }
    }

    @Test
    fun aSharedEndReachesAStartThatMovedAYear() {
        // used to give up after eight months, ending on 25 June 2025, a year before the start
        parser.assertSingle("june 5 and june 20 until the 25th") {
            text("june 5 and june 20 until the 25th"); range(0..32)
            occurrences(
                at(2025, 6, 20) to at(2025, 6, 25),
                at(2026, 6, 5) to at(2026, 6, 25),
            )
            specifiedStart(MONTH, DAY); specifiedEnd(DAY); noRecurrence()
        }
    }

    @Test
    fun aClockEndAfterMidnightDoesNotNameItsDate() {
        // on 31 December "3:30" is next year's, but nobody wrote a year, so the range still moves
        val newYearsEve = future(at(2025, 12, 31, 16))
        newYearsEve.assertSingle("from 3pm to 3:30") {
            text("from 3pm to 3:30"); range(0..15)
            start(at(2026, 1, 1, 15)); end(at(2026, 1, 2, 3, 30))
            specifiedStart(HOUR, MINUTE); noRecurrence()
        }
        newYearsEve.assertSingle("from 9am to 1:30") { start(at(2026, 1, 1, 9)); end(at(2026, 1, 2, 1, 30)) }
        future(at(2025, 6, 11, 16)).assertSingle("wednesday and friday from 3pm to 3:30") {
            occurrences(
                at(2025, 6, 13, 15) to at(2025, 6, 14, 3, 30),
                at(2025, 6, 18, 15) to at(2025, 6, 19, 3, 30),
            )
        }
        newYearsEve.assertSingle("from 3pm to january 5 2026") { start(at(2025, 12, 31, 15)); end(at(2026, 1, 5, 16)) }
    }

    @Test
    fun aWrittenEndDateKeepsItsDate() {
        // the end used to move by the start's period: 8 July, 20 July, 19 June and 12 June
        parser.assertSingle("from the 3rd until june 8") {
            text("from the 3rd until june 8"); range(0..24)
            start(at(2025, 7, 3)); end(at(2026, 6, 8))
            specifiedStart(DAY); specifiedEnd(MONTH, DAY); noRecurrence()
        }
        parser.assertSingle("every 3rd until june 20") { start(at(2025, 7, 3)); end(at(2026, 6, 20)); recurrence(MONTH) }
        parser.assertSingle("wednesday at 7am until the 12th") { start(at(2025, 6, 18, 7)); end(at(2025, 7, 12)) }
        parser.assertSingle("every day at 7am until june 11") { start(at(2025, 6, 12, 7)); end(at(2026, 6, 11)); recurrence(DAY) }
        parser.assertSingle("every day at 7am until june 15") { start(at(2025, 6, 12, 7)); end(at(2025, 6, 15)) }
    }

    @Test
    fun aRangeOfDaysNeedsAMonthThatHasBoth() {
        // the end used to be cut to the last day of a shorter month: 3-30 June, and 28 February to 28 February
        future(at(2025, 5, 11)).assertSingle("from the 3rd to the 31st") {
            text("from the 3rd to the 31st"); range(0..23)
            start(at(2025, 7, 3)); end(at(2025, 7, 31))
            specifiedStart(DAY); specifiedEnd(DAY); noRecurrence()
        }
        future(at(2025, 1, 30)).assertSingle("from the 28th to the 31st") { start(at(2025, 3, 28)); end(at(2025, 3, 31)) }
        // the 28th hasn't passed, but June has no 31st
        parser.assertSingle("from the 28th to the 31st") { start(at(2025, 7, 28)); end(at(2025, 7, 31)) }
        parser.assertSingle("from the 20th to the 5th") { start(at(2025, 6, 20)); end(at(2025, 7, 5)) }
        // a recurrence still begins at its first occurrence
        future(at(2025, 5, 11)).assertSingle("every 3rd until the 31st") { start(at(2025, 6, 3)); end(at(2025, 7, 31)) }
    }

    @Test
    fun aDurationAppliesToEachMovedStart() {
        // Wednesday used to last 28 days
        parser.assertSingle("wednesday and friday at 7am for 3 days") {
            text("wednesday and friday at 7am for 3 days"); range(0..37)
            occurrences(
                at(2025, 6, 13, 7) to at(2025, 6, 16, 7),
                at(2025, 6, 18, 7) to at(2025, 6, 21, 7),
            )
            specifiedStart(WEEK, HOUR, MINUTE); specifiedEnd(DAY); noRecurrence()
        }
        parser.assertSingle("june 5 and june 20 for 3 days") {
            occurrences(at(2025, 6, 20) to at(2025, 6, 23), at(2026, 6, 5) to at(2026, 6, 8))
        }
    }

    @Test
    fun aWrittenEndOutlivesADurationWhenTheStartMoves() {
        // used to end at 9am, two days after the start to the hour
        parser.assertSingle("june 3 at 9am for 2 days until 5pm") {
            text("june 3 at 9am for 2 days until 5pm"); range(0..33)
            start(at(2026, 6, 3, 9)); end(at(2026, 6, 5, 17))
            specifiedStart(MONTH, DAY, HOUR, MINUTE); specifiedEnd(DAY, HOUR, MINUTE); noRecurrence()
        }
        parser.assertSingle("wednesday at 7am for 2 days until 5pm") { start(at(2025, 6, 18, 7)); end(at(2025, 6, 20, 17)) }
        parser.assertSingle("june 3 at 9am for 2 hours until 5pm") { start(at(2026, 6, 3, 9)); end(at(2026, 6, 3, 17)) }
        parser.assertSingle("june 3 for 2 days until june 9") { start(at(2026, 6, 3)); end(at(2026, 6, 9)) }
        parser.assertSingle("wednesday and friday at 7am for 2 days until 5pm") {
            occurrences(
                at(2025, 6, 13, 7) to at(2025, 6, 15, 17),
                at(2025, 6, 18, 7) to at(2025, 6, 20, 17),
            )
        }
    }

    @Test
    fun aWeekdayAndDayIsTheNextDateThatIsBoth() {
        // used to walk back from a month later to the nearest such weekday: Friday 11 July
        future(at(2025, 6, 15)).assertSingle("friday the 13th") {
            text("friday the 13th"); range(0..14)
            start(at(2026, 2, 13)); end(null)
            specifiedStart(WEEK, DAY); specifiedEnd(); noRecurrence()
        }
        future(at(2025, 6, 15)).assertSingle("sunday the 1st") { start(at(2026, 2, 1)) }
        future(at(2025, 6, 30)).assertSingle("monday the 30th at 7am") { start(at(2026, 3, 30, 7)) }
        parser.assertSingle("friday the 13th") { start(at(2025, 6, 13)) }
        parser.assertSingle("saturday the 31st") { start(at(2026, 1, 31)) }

        // 13 July 2025 is a Sunday
        val july = future(at(2025, 7, 11))
        july.assertSingle("friday the 13th") { start(at(2026, 2, 13)) }
        july.assertSingle("friday the 13th for 3 days") { start(at(2026, 2, 13)); end(at(2026, 2, 16)) }
        july.assertSingle("friday the 13th from 9am to 5pm") { start(at(2026, 2, 13, 9)); end(at(2026, 2, 13, 17)) }
        july.assertSingle("friday the 13th until the 15th") { start(at(2026, 2, 13)); end(at(2026, 2, 15)) }
        parserAt(at(2025, 7, 11)).assertSingle("friday the 13th") { start(at(2025, 7, 18)) }

        // "3:30" is tomorrow's here, but that isn't a day anyone named
        future(at(2025, 6, 11, 16)).assertSingle("friday morning at 3:30") { start(at(2025, 6, 13, 3, 30)) }
    }

    @Test
    fun aWeekdayInTheCurrentMonthMovesWithinIt() {
        // used to stay on 11 June at 7am, five hours ago
        parser.assertSingle("wednesday in june at 7am") {
            text("wednesday in june at 7am"); range(0..23)
            start(at(2025, 6, 18, 7)); end(null)
            specifiedStart(WEEK, MONTH, HOUR, MINUTE); specifiedEnd(); noRecurrence()
        }
        parser.assertSingle("wednesday in june") { start(noon) }
        // no Wednesday is left in June 2025
        future(at(2025, 6, 25)).assertSingle("wednesday in june at 7am") { start(at(2026, 6, 24, 7)) }
    }

    @Test
    fun thisWeekMonthOrYearLimitsHowFarAStartMoves() {
        // the whole expression used to stay put, so these began at 7am today, five hours ago
        for (text in listOf("every day at 7am this week", "daily at 7am this week")) {
            parser.assertSingle(text) {
                text(text); range(text.indices)
                start(at(2025, 6, 12, 7)); end(null)
                specifiedStart(WEEK, HOUR, MINUTE); specifiedEnd(); recurrence(DAY)
            }
        }
        parser.assertSingle("wednesday at 7am this month") { start(at(2025, 6, 18, 7)); specifiedStart(WEEK, MONTH, HOUR, MINUTE) }
        parser.assertSingle("the 3rd this year") { start(at(2025, 7, 3)); specifiedStart(DAY, YEAR) }

        future(at(2026, 1, 20)).assertSingle("friday the 13th this year") { start(at(2026, 2, 13)) }

        // the next occurrence would leave the week, month or year
        future(at(2025, 6, 15)).assertSingle("friday the 13th this month") { start(at(2025, 6, 13)) }
        parser.assertSingle("the 3rd this month") { start(at(2025, 6, 3)); specifiedStart(DAY, MONTH) }
        parser.assertSingle("june 5 this year") { start(at(2025, 6, 5)) }
        future(at(2025, 6, 15)).assertSingle("every day at 7am this week") { start(at(2025, 6, 15, 7)) } // a Sunday
        future(at(2025, 6, 30)).assertSingle("7am this month") { start(at(2025, 6, 30, 7)) }
        for (text in listOf("this week", "this month", "this year")) parser.assertSingle(text) { start(noon) }
    }

    @Test
    fun thisBeforeAnExactTimeDoesNotPinIt() {
        // "this" is a pronoun here; the time used to stay on today at 7am
        parser.assertSingle("remind me to do this 7am") {
            text("this 7am"); range(16..23)
            start(at(2025, 6, 12, 7)); end(null)
            specifiedStart(HOUR, MINUTE); specifiedEnd(); noRecurrence()
        }
        parser.assertSingle("this 7:30am") { start(at(2025, 6, 12, 7, 30)) }
        parser.assertSingle("this 5pm") { start(at(2025, 6, 11, 17)) }
        for (text in listOf("this noon", "this morning", "this afternoon")) {
            val evening = at(2025, 6, 11, 21)
            val expected = parserAt(evening).assertSingle(text).start
            future(evening).assertSingle(text) { start(expected) }
        }
    }

    @Test
    fun anImpossibleEndDateGivesNoResult() {
        // used to be a made-up range that began on "the 31st"
        parser.assertNone("until june the 31st")
        current.assertNone("until june the 31st")
        // July and August do have the days named here
        parser.assertSingle("on the 31st until august 5") {
            text("on the 31st until august 5"); range(0..25)
            start(at(2025, 7, 31)); end(at(2025, 8, 5))
            specifiedStart(DAY); specifiedEnd(MONTH, DAY); noRecurrence()
        }
        parser.assertSingle("on the 31st until september") { start(at(2025, 7, 31)); end(at(2025, 9, 11)) }
    }
}

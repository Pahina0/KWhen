package ap.panini.kwhen.en

import ap.panini.kwhen.TimeUnit.DAY
import ap.panini.kwhen.TimeUnit.HOUR
import ap.panini.kwhen.TimeUnit.MINUTE
import ap.panini.kwhen.TimeUnit.MONTH
import ap.panini.kwhen.TimeUnit.WEEK
import ap.panini.kwhen.TimeUnit.YEAR
import ap.panini.kwhen.testing.Anchors
import ap.panini.kwhen.testing.assertNone
import ap.panini.kwhen.testing.assertSingle
import ap.panini.kwhen.testing.assertTexts
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.expectAt
import ap.panini.kwhen.testing.parserAt
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/**
 * Bugs found by the property suites in `property/`, one test each, pinned to Wednesday 11 June 2025 (08:00 unless
 * a test says otherwise, UTC).
 */
class FixedBugsTest {
    private val morning = parserAt(Anchors.WED_2025_06_11_0800)
    private val evening = parserAt(Anchors.WED_2025_06_11_2030)
    private val noon = parserAt(LocalDateTime(2025, 6, 11, 12, 0))

    @Test
    fun datesThatDoNotExistAreRejected() {
        // used to roll over: feb 30 -> 2 March, 31 june -> 1 July, 04/31/2025 -> 1 May
        for (text in listOf("feb 30", "on feb 30th", "31 june", "30th of february", "02/30", "04/31/2025", "june 31st", "feb 29 2025")) {
            morning.assertNone("remind me $text please")
        }
        morning.assertSingle("remind me feb 29 2024 please") {
            text("feb 29 2024"); range(10..20)
            start(LocalDateTime(2024, 2, 29, 8, 0)); end(null)
            specifiedStart(YEAR, MONTH, DAY); specifiedEnd(); noRecurrence()
        }
    }

    @Test
    fun aDayOfTheMonthNeedsAMonthThatHasIt() {
        // June has 30 days: "the 31st" alone used to become 1 July
        morning.assertNone("see you on the 31st")
        morning.assertSingle("see you july the 31st") {
            text("july the 31st"); range(8..20)
            start(LocalDateTime(2025, 7, 31, 8, 0)); specifiedStart(MONTH, DAY); noRecurrence()
        }
        morning.assertSingle("pay rent every 31st") {
            text("every 31st"); start(LocalDateTime(2025, 7, 31, 8, 0)); specifiedStart(DAY); recurrence(MONTH, 1)
        }
    }

    @Test
    fun hourZeroIsMidnight() {
        // "at 0" and "00:30" used to resolve to noon and 12:30
        morning.assertSingle("meet at 0") {
            text("at 0"); range(5..8)
            start(LocalDateTime(2025, 6, 12, 0, 0)); specifiedStart(HOUR, MINUTE, DAY); noRecurrence()
        }
        morning.assertSingle("meet at 00:30") {
            text("at 00:30"); start(LocalDateTime(2025, 6, 12, 0, 30)); specifiedStart(HOUR, MINUTE, DAY)
        }
        // twelve on a 12-hour dial is midnight as well as noon: at 00:00, 12:15 comes round at 00:15
        parserAt(LocalDateTime(2025, 6, 11, 0, 0)).assertSingle("meet at 12:15") {
            text("at 12:15"); start(LocalDateTime(2025, 6, 11, 0, 15)); specifiedStart(HOUR, MINUTE)
        }
    }

    @Test
    fun noonAndMidnightAreExact() {
        // used to keep the reference minute: "at midnight" said at 20:30 gave 00:30
        evening.assertSingle("bed at midnight") {
            text("at midnight"); range(4..14)
            start(LocalDateTime(2025, 6, 12, 0, 0)); specifiedStart(HOUR, MINUTE); noRecurrence()
        }
        evening.assertSingle("lunch tomorrow at noon") {
            text("tomorrow at noon"); start(LocalDateTime(2025, 6, 12, 12, 0)); specifiedStart(DAY, HOUR, MINUTE)
        }
    }

    @Test
    fun wordsForATimeOfDayStartOnTheHour() {
        // used to keep the reference minute: "tomorrow morning" said at 10:17 gave 09:17
        val now = LocalDateTime(2025, 6, 11, 10, 17)
        val parser = parserAt(now)
        fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2025, 6, day, hour, minute)

        for ((word, hour) in listOf("morning" to 9, "afternoon" to 15, "evening" to 18, "night" to 20)) {
            parser.assertSingle("gym $word") { text(word); start(at(11, hour)); specifiedStart(HOUR); noRecurrence() }
            parser.assertSingle("gym tomorrow $word") { start(at(12, hour)); specifiedStart(DAY, HOUR) }
            parser.assertSingle("$word tomorrow") { start(at(12, hour)); specifiedStart(DAY, HOUR) }
            parser.assertSingle("gym friday $word") { start(at(13, hour)); specifiedStart(WEEK, HOUR) }
            parser.assertSingle("gym june 20 in the $word") { start(at(20, hour)); specifiedStart(MONTH, DAY, HOUR) }
            parser.assertSingle("in the $word on june 20") { start(at(20, hour)); specifiedStart(MONTH, DAY, HOUR) }
            parser.assertSingle("closed until $word") { start(now); end(at(if (hour < 10) 12 else 11, hour)); specifiedEnd(HOUR) }
        }
        parser.assertSingle("gym tonight") { start(at(11, 20)); specifiedStart(DAY, HOUR) }
        parser.assertSingle("gym every morning") { start(at(11, 9)); specifiedStart(HOUR) }
        parser.assertSingle("open from morning to evening") { start(at(11, 9)); end(at(11, 18)) }
        parser.assertSingle("open tomorrow from morning to evening") { start(at(12, 9)); end(at(12, 18)) }

        // a written minute still wins, and an offset in hours still counts from now
        parser.assertSingle("tomorrow at 8:30 in the morning") { start(at(12, 8, 30)); specifiedStart(DAY, HOUR, MINUTE) }
        parser.assertSingle("in the morning at 8:30 tomorrow") { start(at(12, 8, 30)) }
        parser.assertSingle("in 3 hours") { start(at(11, 13, 17)) }

        // 09:00 has passed at 09:17
        parserAt(at(11, 9, 17), en(preferFuture = true)).assertSingle("in the morning") { start(at(12, 9)) }
    }

    @Test
    fun anEndNeverComesBeforeItsStart() {
        // "until 3" at 20:30 used to end at 03:00 that morning
        evening.assertSingle("busy until 3") {
            text("until 3"); range(5..11)
            start(LocalDateTime(2025, 6, 11, 20, 30)); end(LocalDateTime(2025, 6, 12, 3, 0))
            specifiedStart(); specifiedEnd(HOUR, MINUTE); noRecurrence()
        }
        noon.assertSingle("closed until morning") {
            text("until morning"); start(LocalDateTime(2025, 6, 11, 12, 0)); end(LocalDateTime(2025, 6, 12, 9, 0))
            specifiedEnd(HOUR)
        }
        noon.assertSingle("away until jan") {
            text("until jan"); end(LocalDateTime(2026, 1, 11, 12, 0)); specifiedEnd(MONTH)
        }
        // an end worked out before a later date moved the start follows the start
        morning.assertSingle("party to 11pm on july 4th") {
            text("to 11pm on july 4th")
            start(LocalDateTime(2025, 7, 4, 8, 0)); end(LocalDateTime(2025, 7, 4, 23, 0))
            specifiedStart(DAY, MONTH); specifiedEnd(HOUR, MINUTE)
        }
        morning.assertSingle("meeting from 3pm to 5pm tomorrow") {
            text("from 3pm to 5pm tomorrow")
            start(LocalDateTime(2025, 6, 12, 15, 0)); end(LocalDateTime(2025, 6, 12, 17, 0))
        }
        morning.assertSingle("bbq at 9am for 2 hours on july 4th") {
            start(LocalDateTime(2025, 7, 4, 9, 0)); end(LocalDateTime(2025, 7, 4, 11, 0))
        }
    }

    @Test
    fun aBareHourEndIsTheFirstSuchTimeAfterTheStart() {
        // "from 1 to 11" at 08:00 used to run from 13:00 to 11:00 the next day
        morning.assertSingle("busy from 1 to 11") {
            text("from 1 to 11"); range(5..16)
            start(LocalDateTime(2025, 6, 11, 13, 0)); end(LocalDateTime(2025, 6, 11, 23, 0))
            specifiedStart(HOUR, MINUTE); specifiedEnd(HOUR, MINUTE); noRecurrence()
        }
        parserAt(LocalDateTime(2025, 6, 11, 0, 0)).assertSingle("busy from 2 to 1") {
            start(LocalDateTime(2025, 6, 11, 2, 0)); end(LocalDateTime(2025, 6, 11, 13, 0))
        }
        morning.assertSingle("busy from 9 to 5") {
            start(LocalDateTime(2025, 6, 11, 9, 0)); end(LocalDateTime(2025, 6, 11, 17, 0))
        }
    }

    @Test
    fun overlappingReadingsAreDedupedAndFast() {
        // used to give 13 overlapping results, with time doubling per extra date
        morning.assertSingle("off 5 may 6 may 7 may 8 may") {
            text("5 may 6 may 7 may 8 may")
            starts(
                LocalDateTime(2025, 5, 5, 8, 0), LocalDateTime(2025, 5, 6, 8, 0),
                LocalDateTime(2025, 5, 7, 8, 0), LocalDateTime(2025, 5, 8, 8, 0),
            )
            specifiedStart(DAY, MONTH)
        }
        // genuinely ambiguous text still gives both readings
        morning.assertTexts("I need to go 2 jul 4th", "2 jul", "jul 4th")
        val chain = List(24) { "2 jul 4th" }.joinToString(" ")
        val took = measureTime { morning.parse(chain) }
        assertTrue(took < 1.seconds, "24 overlapping dates took $took")
    }

    @Test
    fun aRejectedMatchDoesNotHideTheTimeAfterIt() {
        // "06 11" was tried as a time, rejected, and its text skipped, losing "11:33 AM"
        morning.assertSingle("Reminder: 12/06 11:33 AM please") {
            text("12/06 11:33 AM"); range(10..23)
            start(LocalDateTime(2025, 12, 6, 11, 33)); specifiedStart(MONTH, DAY, HOUR, MINUTE)
        }
        // the hour of a clock time isn't a year: "july 10:13" used to be July 2010
        morning.assertSingle("Reminder: the 1st of july 10:13 a.m. please") {
            text("the 1st of july 10:13 a.m."); start(LocalDateTime(2025, 7, 1, 10, 13))
            specifiedStart(MONTH, DAY, HOUR, MINUTE)
        }
        // nor is "5 10pm" five past ten: after a month it is the 5th at 10pm
        morning.assertSingle("Reminder: january 5 10pm please") {
            text("january 5 10pm"); start(LocalDateTime(2025, 1, 5, 22, 0)); specifiedStart(MONTH, DAY, HOUR, MINUTE)
        }
    }

    @Test
    fun aWeekdayEndIgnoresTheNextSentence() {
        // the end of "until friday" used to take its time from "at noon" in the next sentence
        val parsed = morning.parse("until friday. Then we talk at noon")
        parsed.expectAt(0, "until friday") {
            text("until friday"); start(LocalDateTime(2025, 6, 11, 8, 0)); end(LocalDateTime(2025, 6, 13, 8, 0))
            specifiedEnd(WEEK, DAY)
        }
        parsed.expectAt(1, "at noon") { text("at noon"); start(LocalDateTime(2025, 6, 11, 12, 0)) }
    }

    @Test
    fun anEndReachesAStartManyMonthsAhead() {
        // "the 5th" used to give up after eight months and stay on 5 January 2025, before the start
        parserAt(LocalDateTime(2025, 1, 30, 12, 0)).assertSingle("away december 20 until the 5th") {
            text("december 20 until the 5th"); range(5..29)
            start(LocalDateTime(2025, 12, 20, 12, 0)); end(LocalDateTime(2026, 1, 5, 12, 0))
            specifiedStart(MONTH, DAY); specifiedEnd(DAY); noRecurrence()
        }
    }

    @Test
    fun aClockEndAfterMidnightFollowsItsStart() {
        // said at 16:00, "3:30" is tomorrow's; that date was taken as written, so a later start moved the end by a month
        val afternoon = parserAt(LocalDateTime(2025, 6, 11, 16, 0))
        afternoon.assertSingle("open june 20 from 3pm to 3:30") {
            text("june 20 from 3pm to 3:30"); range(5..28)
            start(LocalDateTime(2025, 6, 20, 15, 0)); end(LocalDateTime(2025, 6, 21, 3, 30))
            specifiedStart(MONTH, DAY, HOUR, MINUTE); noRecurrence()
        }
        afternoon.assertSingle("wednesday and friday from 3pm to 3:30") {
            occurrences(
                LocalDateTime(2025, 6, 11, 15, 0) to LocalDateTime(2025, 6, 12, 3, 30),
                LocalDateTime(2025, 6, 13, 15, 0) to LocalDateTime(2025, 6, 14, 3, 30),
            )
        }
    }

    @Test
    fun anEndDayIsNeverCutToAShorterMonth() {
        // "the 31st" after 3 June used to be 30 June
        parserAt(LocalDateTime(2025, 5, 11, 12, 0)).assertSingle("from june 3 to the 31st") {
            text("from june 3 to the 31st"); range(0..22)
            start(LocalDateTime(2025, 6, 3, 12, 0)); end(LocalDateTime(2025, 7, 31, 12, 0))
            specifiedStart(MONTH, DAY); specifiedEnd(DAY); noRecurrence()
        }
        parserAt(LocalDateTime(2024, 6, 11, 12, 0)).assertSingle("july 1 until feb 29") {
            start(LocalDateTime(2024, 7, 1, 12, 0)); end(LocalDateTime(2028, 2, 29, 12, 0))
        }
    }

    @Test
    fun aDurationAppliesToEachStartOfAList() {
        // the end was worked out from the last start and shared: Wednesday lasted 5 days, and 9am lasted 6 hours
        noon.assertSingle("away wednesday and friday at 7am for 3 days") {
            text("wednesday and friday at 7am for 3 days"); range(5..42)
            occurrences(
                LocalDateTime(2025, 6, 11, 7, 0) to LocalDateTime(2025, 6, 14, 7, 0),
                LocalDateTime(2025, 6, 13, 7, 0) to LocalDateTime(2025, 6, 16, 7, 0),
            )
            specifiedStart(WEEK, HOUR, MINUTE); specifiedEnd(DAY); noRecurrence()
        }
        noon.assertSingle("at 9am and 2pm for 1 hour") {
            occurrences(
                LocalDateTime(2025, 6, 11, 9, 0) to LocalDateTime(2025, 6, 11, 10, 0),
                LocalDateTime(2025, 6, 11, 14, 0) to LocalDateTime(2025, 6, 11, 15, 0),
            )
            specifiedEnd(HOUR)
        }
    }

    @Test
    fun aDayThisMonthLacksKeepsItsOwnMonthAfterOtherWords() {
        // June has 30 days: these used to overflow to 1 July
        for (parser in listOf(noon, parserAt(LocalDateTime(2025, 6, 11, 12, 0), en(preferFuture = true)))) {
            for (text in listOf("monthly on the 31st", "every month on the 31st")) {
                parser.assertSingle("pay $text") {
                    text(text); range(4 until 4 + text.length)
                    start(LocalDateTime(2025, 7, 31, 12, 0)); end(null)
                    specifiedStart(DAY); specifiedEnd(); recurrence(MONTH)
                }
            }
        }
        parserAt(LocalDateTime(2025, 6, 11, 12, 0), en(preferFuture = true)).assertSingle("for 3 days on the 31st") {
            start(LocalDateTime(2025, 7, 31, 12, 0)); end(LocalDateTime(2025, 8, 3, 12, 0)); specifiedStart(DAY)
        }
        noon.assertNone("for 3 days on the 31st")
    }

    @Test
    fun aDayOfThisOrNextMonth() {
        // "of" used to split these in two: "the 3rd" and "next month"
        val future = parserAt(LocalDateTime(2025, 6, 11, 12, 0), en(preferFuture = true))
        for (parser in listOf(noon, future)) {
            parser.assertSingle("due on the 3rd of this month") {
                text("on the 3rd of this month"); range(4..27)
                start(LocalDateTime(2025, 6, 3, 12, 0)); end(null)
                specifiedStart(DAY, MONTH); specifiedEnd(); noRecurrence()
            }
            parser.assertSingle("the 3rd of next month at 7am") {
                start(LocalDateTime(2025, 7, 3, 7, 0)); specifiedStart(DAY, MONTH, HOUR, MINUTE)
            }
            parser.assertSingle("the 31st of next month") { start(LocalDateTime(2025, 7, 31, 12, 0)) }
            parser.assertSingle("from the 20th of this month to the 3rd of next month") {
                start(LocalDateTime(2025, 6, 20, 12, 0)); end(LocalDateTime(2025, 7, 3, 12, 0))
            }
            parser.assertSingle("friday the 13th of this month") { start(LocalDateTime(2025, 6, 13, 12, 0)) }
            parser.assertNone("the 31st of this month") // June has 30 days
        }
        val december = LocalDateTime(2025, 12, 31, 16, 0)
        for (parser in listOf(parserAt(december), parserAt(december, en(preferFuture = true)))) {
            for (text in listOf("7am on the 3rd of next month", "the 3rd of next month at 7am")) {
                parser.assertSingle(text) {
                    start(LocalDateTime(2026, 1, 3, 7, 0)); specifiedStart(DAY, MONTH, YEAR, HOUR, MINUTE)
                }
            }
        }
    }

    @Test
    fun weekdayInTheNextYear() {
        // reported from a minified Android app, where the parsers shared one cached pattern (see PatternKeyTest)
        val newYearsEve = LocalDateTime(2026, 12, 31, 12, 0)
        for (parser in listOf(parserAt(newYearsEve), parserAt(newYearsEve, en(preferFuture = true)))) {
            parser.assertSingle("on sunday") {
                text("on sunday"); range(0..8)
                start(LocalDateTime(2027, 1, 3, 12, 0)); end(null)
                specifiedStart(WEEK); specifiedEnd(); noRecurrence()
            }
        }
    }

    private val newYearsEve = LocalDateTime(2026, 12, 31, 12, 0)
    private val onNewYearsEve = listOf(parserAt(newYearsEve), parserAt(newYearsEve, en(preferFuture = true)))

    @Test
    fun aDateOfARelativeYear() {
        for (parser in onNewYearsEve) {
            // used to be two results, "june 5" and "next year"
            parser.assertSingle("party june 5 of next year") {
                text("june 5 of next year"); range(6..24)
                start(LocalDateTime(2027, 6, 5, 12, 0)); end(null)
                specifiedStart(DAY, MONTH, YEAR); specifiedEnd(); noRecurrence()
            }
            parser.assertSingle("the 5th of june of next year at 7am") {
                start(LocalDateTime(2027, 6, 5, 7, 0)); specifiedStart(DAY, MONTH, YEAR, HOUR, MINUTE)
            }
            parser.assertSingle("june of next year") {
                start(LocalDateTime(2027, 6, 30, 12, 0)); specifiedStart(MONTH, YEAR)
            }
            parser.assertSingle("june 5 of this year") { start(LocalDateTime(2026, 6, 5, 12, 0)) }
            parser.assertSingle("from june 5 of next year to june 9 of next year") {
                start(LocalDateTime(2027, 6, 5, 12, 0)); end(LocalDateTime(2027, 6, 9, 12, 0))
            }
        }
        // 2029 has no 29 February
        parserAt(LocalDateTime(2028, 1, 10, 12, 0)).assertNone("feb 29 of next year")
    }

    @Test
    fun aYearAfterIn() {
        for (parser in onNewYearsEve) {
            // used to give nothing; like "next year", it keeps today's day and month
            parser.assertSingle("move house in 2028 maybe") {
                text("in 2028"); range(11..17)
                start(LocalDateTime(2028, 12, 31, 12, 0)); end(null)
                specifiedStart(YEAR); specifiedEnd(); noRecurrence()
            }
            parser.assertSingle("in 1999") { start(LocalDateTime(1999, 12, 31, 12, 0)) }
            for (text in listOf("june 5 in 2027", "in 2027 on june 5")) {
                parser.assertSingle(text) {
                    text(text); start(LocalDateTime(2027, 6, 5, 12, 0)); specifiedStart(DAY, MONTH, YEAR)
                }
            }
            // amounts and other numbers aren't years
            parser.assertSingle("in 2000 hours") {
                text("in 2000 hours"); start(LocalDateTime(2027, 3, 24, 20, 0)); specifiedStart(HOUR)
            }
            for (text in listOf("2027", "room 2027", "in 2027.50", "in 2000,000", "in 20271", "in 3027", "in 2000 half hours", "berlin 2027")) {
                parser.assertNone(text)
            }
        }
    }

    @Test
    fun yearFirstDates() {
        for (parser in onNewYearsEve + parserAt(newYearsEve, en(useEuropeanDate = true))) {
            // used to be "-01-05", an end time today
            parser.assertSingle("taxes 2027-01-05 please") {
                text("2027-01-05"); range(6..15)
                start(LocalDateTime(2027, 1, 5, 12, 0)); end(null)
                specifiedStart(DAY, MONTH, YEAR); specifiedEnd(); noRecurrence()
            }
            for (text in listOf("2027-1-5", "due:2027-01-05", "(2027-01-05)", "in 2027-01-05")) {
                parser.assertSingle(text) { start(LocalDateTime(2027, 1, 5, 12, 0)) }
            }
            for (text in listOf("2027-01-05 at 5pm", "2027-01-05 17:00", "5pm on 2027-01-05")) {
                parser.assertSingle(text) {
                    text(text); start(LocalDateTime(2027, 1, 5, 17, 0)); specifiedStart(DAY, MONTH, YEAR, HOUR, MINUTE)
                }
            }
            for (text in listOf("2027-01-05 to 2027-01-09", "from 2027-01-05 until 2027-01-09", "2027-01-05 - 2027-01-09")) {
                parser.assertSingle(text) {
                    text(text); start(LocalDateTime(2027, 1, 5, 12, 0)); end(LocalDateTime(2027, 1, 9, 12, 0))
                    specifiedStart(DAY, MONTH, YEAR); specifiedEnd(DAY, MONTH, YEAR)
                }
            }
            for (text in listOf("2027-02-29", "2027-13-05", "2027-00-10")) parser.assertNone(text)
        }
    }
}

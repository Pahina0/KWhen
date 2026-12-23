package ap.panini.kwhen.en

import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.testing.Stages
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.fixedClock
import ap.panini.kwhen.testing.parserAt
import ap.panini.kwhen.util.copy
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.time.measureTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/** Calendar dates: month names, numeric dates, ordinals. */
@OptIn(ExperimentalTime::class)
class CalendarDateTest : ENTestBase() {

    @Test
    fun testDayMonthYear() {
        timeParser.parse("12 june 07 was an extremely hot day").let {
            assertEquals("12 june 07", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run {
                    copy(
                        year = 2007,
                        monthNumber = 6,
                        dayOfMonth = 12
                    )
                },
                it[0].startTime
            )
        }

        timeParser.parse("it will be a blast on the 4th of july").let {
            assertEquals("4th of july", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 7, dayOfMonth = 4) },
                it[0].startTime
            )
        }

        timeParser.parse("5 aug. 1448 stuff happened").let {
            assertEquals("5 aug. 1448", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run {
                    copy(
                        year = 1448,
                        monthNumber = 8,
                        dayOfMonth = 5
                    )
                },
                it[0].startTime
            )
        }

        timeParser.parse("18 sep 76 there was (not) a battle").let {
            assertEquals("18 sep 76", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run {
                    copy(
                        year = 1976,
                        monthNumber = 9,
                        dayOfMonth = 18
                    )
                },
                it[0].startTime
            )
        }

        timeParser.parse("a bird crashed on the 1st of    feb").let {
            assertEquals("1st of    feb", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 2, dayOfMonth = 1) },
                it[0].startTime
            )
        }

        timeParser.parse("the event is on the 2nd of july").let {
            assertEquals("2nd of july", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 7, dayOfMonth = 2) },
                it[0].startTime
            )
        }

        timeParser.parse("we graduated on 22nd may 2024").let {
            assertEquals("22nd may 2024", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(year = 2024, monthNumber = 5, dayOfMonth = 22) },
                it[0].startTime
            )
        }
    }

    @Test
    fun testMonthDayYear() {
        timeParser.parse(" june  12 07 was an extremely hot day").let {
            assertEquals("june  12 07", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run {
                    copy(
                        year = 2007,
                        monthNumber = 6,
                        dayOfMonth = 12
                    )
                },
                it[0].startTime
            )
        }

        timeParser.parse("it will be a blast on the jul 4th ").let {
            assertEquals("jul 4th", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 7, dayOfMonth = 4) },
                it[0].startTime
            )
        }

        timeParser.parse("aug. 5 1448 stuff happened").let {
            assertEquals("aug. 5 1448", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run {
                    copy(
                        year = 1448,
                        monthNumber = 8,
                        dayOfMonth = 5
                    )
                },
                it[0].startTime
            )
        }

        timeParser.parse(" sep-18 76 there was (not) a battle").let {
            assertEquals("sep-18 76", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run {
                    copy(
                        year = 1976,
                        monthNumber = 9,
                        dayOfMonth = 18
                    )
                },
                it[0].startTime
            )
        }

        timeParser.parse("a bird crashed on the feb/1").let {
            assertEquals("feb/1", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 2, dayOfMonth = 1) },
                it[0].startTime
            )
        }

        timeParser.parse("04/13/05").let {
            assertEquals("04/13/05", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(dateTime.startTime.run {
                copy(
                    year = 2005,
                    monthNumber = 4, dayOfMonth = 13
                )
            }, it[0].startTime)
        }

        timeParser.parse("4-13-05").let {
            assertEquals("4-13-05", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeStart)
            assertEquals(dateTime.startTime.run {
                copy(
                    year = 2005,
                    monthNumber = 4, dayOfMonth = 13
                )
            }, it[0].startTime)
        }

        timeParser.parse("i'm going to leave in december").let {
            assertEquals("december", it[0].text.trim())
            assertEquals(setOf(TimeUnit.MONTH), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 12) },
                it[0].startTime
            )
        }

    }

    @Test
    fun testNumericOrdinal() {
        timeParser.parse("im going to swim at 3am").let {
            assertEquals("3am", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(hour = 3, minute = 0) },
                it[0].startTime
            )
        }

        timeParser.parse("im going to swim at 03:25pm").let {
            assertEquals("03:25pm", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(hour = 15, minute = 25) },
                it[0].startTime
            )

        }


        Stages(en(use24 = true)).parse("the fourth will be crazy").let {
            assertEquals("fourth", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(dayOfMonth = 4) },
                it[0].startTime
            )

        }
    }

    @Test
    fun testDateFormatEdgeCases() {
        // Start of year MM/DD
        parserFinal.parse("happy new year on 01/01").let {
            assertEquals(1, it.size)
            assertEquals(1, it[0].start.month.number)
            assertEquals(1, it[0].start.day)
        }

        // End of year MM/DD
        parserFinal.parse("celebration is 12/31").let {
            assertEquals(1, it.size)
            assertEquals(12, it[0].start.month.number)
            assertEquals(31, it[0].start.day)
        }

        // Full month name + ordinal suffix
        parserFinal.parse("the party is July 4th").let {
            assertEquals(1, it.size)
            assertEquals(7, it[0].start.month.number)
            assertEquals(4, it[0].start.day)
        }

        // Full month name + 2nd suffix
        parserFinal.parse("it is february 2nd").let {
            assertEquals(1, it.size)
            assertEquals(2, it[0].start.month.number)
            assertEquals(2, it[0].start.day)
        }

        // Day-month format: "1st of january"
        timeParser.parse("party on the 1st of january").let {
            assertEquals(1, it[0].startTime.month.number)
            assertEquals(1, it[0].startTime.day)
        }

        // Day-month format: "31st of december"
        timeParser.parse("celebrate on the 31st of december").let {
            assertEquals(12, it[0].startTime.month.number)
            assertEquals(31, it[0].startTime.day)
        }

        // "sept." with dot abbreviation
        timeParser.parse("school starts sept. 5").let {
            assertEquals(9, it[0].startTime.month.number)
            assertEquals(5, it[0].startTime.day)
        }

        // Reject invalid numeric months (> 12) in default MM/DD mode
        parserFinal.parse("Meeting on 25/08/2024").let {
            assertTrue(it.isEmpty(), "25/08/2024 has month=25 in MM/DD mode and should not parse as a valid date")
        }

        parserFinal.parse("The store is open 24/7").let {
            assertTrue(it.isEmpty(), "'24/7' should not parse as a date")
        }

        parserFinal.parse("She has 20/20 vision").let {
            assertTrue(it.isEmpty(), "'20/20' should not parse as a date")
        }

        // European date configuration (DD/MM/YYYY)
        val euParser = parserAt(anchor, en(useEuropeanDate = true))
        euParser.parse("Meeting on 25/08/2024").let {
            assertEquals(1, it.size, "25/08/2024 should parse in European mode")
            assertEquals(2024, it[0].start.year)
            assertEquals(8, it[0].start.month.number)
            assertEquals(25, it[0].start.day)
        }

        euParser.parse("Holiday on 05/08").let {
            assertEquals(1, it.size, "05/08 should parse as 5 August in European mode")
            assertEquals(8, it[0].start.month.number)
            assertEquals(5, it[0].start.day)
        }

        euParser.parse("Invalid 05/15/2024").let {
            assertTrue(it.isEmpty(), "05/15/2024 has month=15 in DD/MM/YYYY mode and should be rejected")
        }

        // Separator rules (Option 3B-1): 2-part hyphenated "4-6" is a time range when preceded by "from", not April 6th
        parserAt(anchor, en(use24 = true)).parse("I am busy from 4-6").let {
            assertEquals(1, it.size)
            assertEquals("from 4-6", it[0].text)
            assertEquals(4, it[0].start.hour)
            assertEquals(6, it[0].end?.hour)
            assertTrue(TimeUnit.MONTH !in it[0].specifiedStart)
        }

        // Space-separated bare numbers ("10 12") should not parse as October 12th
        parserFinal.parse("Check boxes 10 12 in the warehouse").let {
            assertTrue(it.isEmpty(), "Space-separated bare numbers '10 12' should not parse as October 12th")
        }
    }

    @Test
    fun testOrdinalEdgeCases() {
        // "2nd" suffix
        timeParser.parse("the 2nd will be interesting").let {
            assertEquals("2nd", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(2, it[0].startTime.day)
        }

        // "21st"
        timeParser.parse("the 21st is my birthday").let {
            assertEquals("21st", it[0].text.trim())
            assertEquals(21, it[0].startTime.day)
        }

        // "22nd"
        timeParser.parse("meeting on the 22nd").let {
            assertEquals("22nd", it[0].text.trim())
            assertEquals(22, it[0].startTime.day)
        }

        // "23rd"
        timeParser.parse("the 23rd of december").let {
            assertEquals(23, it[0].startTime.day)
        }

        // "31st"
        timeParser.parse("deadline is the 31st").let {
            assertEquals("31st", it[0].text.trim())
            assertEquals(31, it[0].startTime.day)
        }

        // Word ordinal "first"
        Stages(en(use24 = true)).parse("the first is a holiday").let {
            assertEquals("first", it[0].text.trim())
            assertEquals(1, it[0].startTime.day)
        }

        // "twenty-first"
        Stages(en(use24 = true)).parse("the twenty-first is special").let {
            assertEquals("twenty-first", it[0].text.trim())
            assertEquals(21, it[0].startTime.day)
        }
    }
}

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

/** Recurrences: "every", "every other", "daily", "biweekly". */
@OptIn(ExperimentalTime::class)
class RecurrenceTest : ENTestBase() {

    @Test
    fun testRepeatMerge() {


        timeParser.parseAndMerge("i go to school every day").let {
            assertEquals("every day", it[0].text.trim())
            assertEquals(1.0, it[0].repeatOften)
            assertEquals(TimeUnit.DAY, it[0].repeatTag)
        }

        timeParser.parseAndMerge("i go to school every 4 days").let {
            assertEquals("every 4 days", it[0].text.trim())
            assertEquals(4.0, it[0].repeatOften)
            assertEquals(TimeUnit.DAY, it[0].repeatTag)
        }

        timeParser.parseAndMerge("i go to school every other week").let {
            assertEquals("every other week", it[0].text.trim())
            assertEquals(2.0, it[0].repeatOften)
            assertEquals(TimeUnit.WEEK, it[0].repeatTag)
        }

        timeParser.parseAndMerge("there is something special every 4 months from july 8th").let {
            assertEquals("every 4 months from july 8th", it[0].text.trim())
            assertEquals(4.0, it[0].repeatOften)
            assertEquals(TimeUnit.MONTH, it[0].repeatTag)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 7, dayOfMonth = 8) },
                it[0].startTime
            )
            assertEquals(setOf(TimeUnit.MONTH, TimeUnit.DAY), it[0].tagsTimeStart)

        }
    }

    @Test
    fun testTimeFullWithRepeat() {
        parserFinal.parse("he has school from 4am to 8pm every day").let {
            assertEquals("from 4am to 8pm every day", it[0].text)
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), it[0].specifiedStart)
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), it[0].specifiedEnd)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.DAY, it[0].recurrence?.unit)
        }

        parserFinal.parse("I have a meeting that recurs every other day").let {
            assertEquals("that recurs every other day", it[0].text)
            assertEquals(2, it[0].recurrence?.interval)
            assertEquals(TimeUnit.DAY, it[0].recurrence?.unit)
        }

        parserFinal.parse("there is a big party recurring every month").let {
            assertEquals("recurring every month", it[0].text)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.MONTH, it[0].recurrence?.unit)
        }
    }

    @Test
    fun testRepeatingGeneral() {
        timeParser.parse("Have a meeting daily.").let {
            assertEquals("daily", it[0].text.trim())
            assertEquals(1.0, it[0].repeatOften)
            assertEquals(TimeUnit.DAY, it[0].repeatTag)
        }

        timeParser.parse("Have a meeting everyday").let {
            assertEquals("everyday", it[0].text.trim())
            assertEquals(1.0, it[0].repeatOften)
            assertEquals(TimeUnit.DAY, it[0].repeatTag)
        }

        timeParser.parse("Have a meeting biweekly").let {
            assertEquals("biweekly", it[0].text.trim())
            assertEquals(2.0, it[0].repeatOften)
            assertEquals(TimeUnit.WEEK, it[0].repeatTag)
        }

        parserFinal.parse("Have a meeting bi-monthly").let {
            assertEquals("bi-monthly", it[0].text)
            assertEquals(2, it[0].recurrence?.interval)
            assertEquals(TimeUnit.MONTH, it[0].recurrence?.unit)
        }

    }

    @Test
    fun testRepeatingAndRangeEdgeCases() {
        // "every week"
        timeParser.parseAndMerge("i go swimming every week").let {
            assertEquals("every week", it[0].text.trim())
            assertEquals(1.0, it[0].repeatOften)
            assertEquals(TimeUnit.WEEK, it[0].repeatTag)
        }

        // "every month"
        timeParser.parseAndMerge("rent is due every month").let {
            assertEquals("every month", it[0].text.trim())
            assertEquals(1.0, it[0].repeatOften)
            assertEquals(TimeUnit.MONTH, it[0].repeatTag)
        }

        // "every year"
        timeParser.parseAndMerge("we celebrate every year").let {
            assertEquals("every year", it[0].text.trim())
            assertEquals(1.0, it[0].repeatOften)
            assertEquals(TimeUnit.YEAR, it[0].repeatTag)
        }

        // "every other month"
        timeParser.parseAndMerge("doctor visit every other month").let {
            assertEquals("every other month", it[0].text.trim())
            assertEquals(2.0, it[0].repeatOften)
            assertEquals(TimeUnit.MONTH, it[0].repeatTag)
        }

        // "every 3 months"
        timeParser.parseAndMerge("quarterly review every 3 months").let {
            assertEquals("every 3 months", it[0].text.trim())
            assertEquals(3.0, it[0].repeatOften)
            assertEquals(TimeUnit.MONTH, it[0].repeatTag)
        }

        // "weekly" standalone
        parserFinal.parse("Have a standup weekly").let {
            assertEquals("weekly", it[0].text)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.WEEK, it[0].recurrence?.unit)
        }

        // "monthly" standalone
        parserFinal.parse("There is a review monthly").let {
            assertEquals("monthly", it[0].text)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.MONTH, it[0].recurrence?.unit)
        }

        // "yearly" standalone
        parserFinal.parse("the festival is yearly").let {
            assertEquals("yearly", it[0].text)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.YEAR, it[0].recurrence?.unit)
        }

        // "until midnight"
        timeParser.parseAndMerge("party goes until midnight").let {
            assertEquals(1, it.size)
            assertNotNull(it[0].endTime)
        }
    }

    @Test
    fun testRecurrenceDateTimeUnit() {
        occurrenceParser.parse("every other tuesday").single().let {
            assertEquals(TimeUnit.WEEK, it.recurrence?.unit)
            assertEquals(2, it.recurrence?.interval)
            assertEquals(DateTimeUnit.WEEK * 2, it.recurrence?.dateTimeUnit)
        }
        assertEquals(DateTimeUnit.MINUTE * 15, occurrenceParser.parse("every quarter hour").single().recurrence?.dateTimeUnit)
        assertEquals(DateTimeUnit.DAY, occurrenceParser.parse("daily").single().recurrence?.dateTimeUnit)
    }
}

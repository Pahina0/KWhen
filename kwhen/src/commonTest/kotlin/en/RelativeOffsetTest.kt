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

/** Offsets from the reference moment: "in 3 hours", "next week", halves and quarters. */
@OptIn(ExperimentalTime::class)
class RelativeOffsetTest : ENTestBase() {

    @Test
    fun testRelativeTimes() {
        parserFinal.parse("i will sleep 30 min from 9am").let {
            assertEquals("30 min from 9am", it.first().text)
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), it[0].specifiedStart)
            assertEquals(9, it[0].start.hour)
            assertEquals(30, it[0].start.minute)
        }

        parserFinal.parse("there is a big party 2 days from jul 31st").let {
            assertEquals("2 days from jul 31st", it.first().text)
            assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), it[0].specifiedStart)
            assertEquals(2, it[0].start.day)
            assertEquals(8, it[0].start.month.number)
        }
    }

    @Test
    fun testPartialTime() {
        parserFinal.parse("I gotta leave in half an hour!").also {
            assertEquals("in half an hour", it.first().text)
            assertEquals(setOf(TimeUnit.HOUR), it[0].specifiedStart)
        }

        parserFinal.parse("There is a huge party every quarter year").also {
            assertEquals("every quarter year", it.first().text)
            assertEquals(TimeUnit.MONTH, it[0].recurrence?.unit)
            assertEquals(3, it[0].recurrence?.interval)
        }


        parserFinal.parse("a bit of time passes every half minute.").also {
            assertEquals("every half minute", it.first().text)
            assertEquals(TimeUnit.SECOND, it[0].recurrence?.unit)
            assertEquals(30, it[0].recurrence?.interval)
        }

        val fixedAnchor = LocalDateTime(2025, 6, 11, 10, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
        val fixedParser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(fixedAnchor))

        fixedParser.parse("I will return in half a day").also {
            assertEquals(1, it.size)
            assertEquals(
                LocalDateTime(2025, 6, 11, 22, 0, 0),
                it[0].start,
                "'in half a day' should add 12 hours, not 30 hours"
            )
        }

        fixedParser.parse("I will return in a quarter of a day").also {
            assertEquals(1, it.size)
            assertEquals(
                LocalDateTime(2025, 6, 11, 16, 0, 0),
                it[0].start,
                "'in a quarter of a day' should add 6 hours, not 15 hours"
            )
        }

        fixedParser.parse("I will return in half a week").also {
            assertEquals(1, it.size)
            assertEquals(
                LocalDateTime(2025, 6, 14, 22, 0, 0),
                it[0].start,
                "'in half a week' should add 84 hours (3.5 days), not 210 hours"
            )
        }
    }

    @Test
    fun testNext() {
        parserFinal.parse("I have to go do something next week").let {
            assertEquals("next week", it.first().text)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
            assertEquals(
                listOf(dateTime.startTime.run { copy(date.plus(7, DateTimeUnit.DAY)) }),
                it[0].occurrences.map { it.start }
            )
        }

        parserFinal.parse("Next month there is a big party i have to go to!").let {
            assertEquals("Next month", it.first().text)
            assertEquals(setOf(TimeUnit.MONTH), it[0].specifiedStart)
            assertEquals(
                listOf(dateTime.startTime.run { copy(date.plus(1, DateTimeUnit.MONTH)) }),
                it[0].occurrences.map { it.start }
            )
        }


        parserFinal.parse("the movie coming out next year will be the best").let {
            assertEquals("next year", it.first().text)
            assertEquals(setOf(TimeUnit.YEAR), it[0].specifiedStart)
            assertEquals(
                listOf(dateTime.startTime.run { copy(date.plus(1, DateTimeUnit.YEAR)) }),
                it[0].occurrences.map { it.start }
            )
        }
    }

    @Test
    fun testRelativeTimeEdgeCases() {
        // "in a week" — "a" maps to 1.0
        parserFinal.parse("i have plans in a week").let {
            assertEquals(1, it.size)
            assertEquals("in a week", it[0].text)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
        }

        // "in 1 hour"
        parserFinal.parse("meeting in 1 hour").let {
            assertEquals(1, it.size)
            assertEquals("in 1 hour", it[0].text)
            assertEquals(setOf(TimeUnit.HOUR), it[0].specifiedStart)
        }

        // "in a month"
        parserFinal.parse("moving in a month").let {
            assertEquals(1, it.size)
            assertEquals("in a month", it[0].text)
            assertEquals(setOf(TimeUnit.MONTH), it[0].specifiedStart)
        }

        // "in a year"
        parserFinal.parse("graduating in a year").let {
            assertEquals(1, it.size)
            assertEquals("in a year", it[0].text)
            assertEquals(setOf(TimeUnit.YEAR), it[0].specifiedStart)
        }

        // "in 30 seconds"
        parserFinal.parse("timer set in 30 seconds").let {
            assertEquals(1, it.size)
            assertEquals("in 30 seconds", it[0].text)
            assertEquals(setOf(TimeUnit.SECOND), it[0].specifiedStart)
        }

        // "in 60 minutes"
        parserFinal.parse("back in 60 minutes").let {
            assertEquals(1, it.size)
            assertEquals("in 60 minutes", it[0].text)
            assertEquals(setOf(TimeUnit.MINUTE), it[0].specifiedStart)
        }
    }

    @Test
    fun testComprehensiveRelativeTimes() {
        // 1. Written number words with relative units
        parserFinal.parse("we will meet in two hours").let {
            assertEquals(1, it.size)
            assertEquals("in two hours", it[0].text)
            assertEquals(setOf(TimeUnit.HOUR), it[0].specifiedStart)
        }

        parserFinal.parse("the package arrives in three days").let {
            assertEquals(1, it.size)
            assertEquals("in three days", it[0].text)
            assertEquals(setOf(TimeUnit.DAY), it[0].specifiedStart)
        }

        parserFinal.parse("leave in five minutes").let {
            assertEquals(1, it.size)
            assertEquals("in five minutes", it[0].text)
            assertEquals(setOf(TimeUnit.MINUTE), it[0].specifiedStart)
        }

        parserFinal.parse("trip begins in ten weeks").let {
            assertEquals(1, it.size)
            assertEquals("in ten weeks", it[0].text)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
        }

        parserFinal.parse("return in six months").let {
            assertEquals(1, it.size)
            assertEquals("in six months", it[0].text)
            assertEquals(setOf(TimeUnit.MONTH), it[0].specifiedStart)
        }

        parserFinal.parse("graduate in four years").let {
            assertEquals(1, it.size)
            assertEquals("in four years", it[0].text)
            assertEquals(setOf(TimeUnit.YEAR), it[0].specifiedStart)
        }

        parserFinal.parse("project due in one day").let {
            assertEquals(1, it.size)
            assertEquals("in one day", it[0].text)
            assertEquals(setOf(TimeUnit.DAY), it[0].specifiedStart)
        }

        // 2. Relative time offsets from concrete times
        parserFinal.parse("the meeting starts 15 minutes after 4pm").let {
            assertEquals(1, it.size)
            assertEquals(16, it[0].start.hour)
            assertEquals(15, it[0].start.minute)
            assertContains(it[0].specifiedStart, TimeUnit.HOUR)
            assertContains(it[0].specifiedStart, TimeUnit.MINUTE)
        }

        parserFinal.parse("alarms sound 45 minutes after 2:00am").let {
            assertEquals(1, it.size)
            assertEquals(2, it[0].start.hour)
            assertEquals(45, it[0].start.minute)
        }

        parserFinal.parse("bus arrives 10 mins from 8am").let {
            assertEquals(1, it.size)
            assertEquals(8, it[0].start.hour)
            assertEquals(10, it[0].start.minute)
        }

        parserFinal.parse("lunch is 1 hour after 11am").let {
            assertEquals(1, it.size)
            assertEquals(12, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // 3. Relative date offsets from concrete dates
        parserFinal.parse("the delivery is 3 days from jul 4th").let {
            assertEquals(1, it.size)
            assertEquals(7, it[0].start.month.number)
            assertEquals(7, it[0].start.day)
        }

        parserFinal.parse("review is 10 days from 05/10").let {
            assertEquals(1, it.size)
            assertEquals(5, it[0].start.month.number)
            assertEquals(20, it[0].start.day)
        }

        parserFinal.parse("the checkup is 2 months from Jan 15").let {
            assertEquals(1, it.size)
            assertEquals(3, it[0].start.month.number)
            assertEquals(15, it[0].start.day)
        }

        // 4. Abbreviated unit relative times
        parserFinal.parse("countdown is in 15 secs").let {
            assertEquals(1, it.size)
            assertEquals("in 15 secs", it[0].text)
            assertEquals(setOf(TimeUnit.SECOND), it[0].specifiedStart)
        }

        parserFinal.parse("workout in 3 hrs").let {
            assertEquals(1, it.size)
            assertEquals("in 3 hrs", it[0].text)
            assertEquals(setOf(TimeUnit.HOUR), it[0].specifiedStart)
        }

        parserFinal.parse("vacation in 2 wks").let {
            assertEquals(1, it.size)
            assertEquals("in 2 wks", it[0].text)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
        }

        parserFinal.parse("lease expires in 6 mos").let {
            assertEquals(1, it.size)
            assertEquals("in 6 mos", it[0].text)
            assertEquals(setOf(TimeUnit.MONTH), it[0].specifiedStart)
        }

        parserFinal.parse("warranty valid in 5 yrs").let {
            assertEquals(1, it.size)
            assertEquals("in 5 yrs", it[0].text)
            assertEquals(setOf(TimeUnit.YEAR), it[0].specifiedStart)
        }

        // 5. Prefixes with relative duration
        parserFinal.parse("show starting in 10 minutes").let {
            assertEquals(1, it.size)
            assertEquals("starting in 10 minutes", it[0].text)
            assertEquals(setOf(TimeUnit.MINUTE), it[0].specifiedStart)
        }

        parserFinal.parse("call back after 3 hours").let {
            assertEquals(1, it.size)
            assertEquals("after 3 hours", it[0].text)
            assertContains(it[0].specifiedStart, TimeUnit.HOUR)
        }

        val fixedAnchor = LocalDateTime(2025, 6, 11, 10, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
        val fixedParser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(fixedAnchor))

        fixedParser.parse("The contract expires after 2 years").let {
            assertEquals(1, it.size)
            assertEquals(
                LocalDateTime(2027, 6, 11, 10, 0, 0),
                it[0].start,
                "'after 2 years' should add 2 years (2027), not set absolute year to 0002 AD"
            )
        }

        fixedParser.parse("The package arrives after 2 days").let {
            assertEquals(1, it.size)
            assertEquals(
                LocalDateTime(2025, 6, 13, 10, 0, 0),
                it[0].start,
                "'after 2 days' should add 2 days (June 13), not set day-of-month to June 2nd"
            )
        }

        // 6. Written number words above ten
        fixedParser.parse("alarm in fifteen minutes").let {
            assertEquals(1, it.size)
            assertEquals("in fifteen minutes", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 11, 10, 15, 0), it[0].start)
        }

        fixedParser.parse("meeting in twenty minutes").let {
            assertEquals(1, it.size)
            assertEquals("in twenty minutes", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 11, 10, 20, 0), it[0].start)
        }

        fixedParser.parse("leaves in forty-five minutes").let {
            assertEquals(1, it.size)
            assertEquals("in forty-five minutes", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 11, 10, 45, 0), it[0].start)
        }

        // 7. Relative offset from weekday: "3 days from Monday" -> Thursday
        fixedParser.parse("appointment is 3 days from Monday").let {
            assertEquals(1, it.size)
            assertEquals("3 days from Monday", it[0].text)
            assertEquals(2025, it[0].start.year)
            assertEquals(6, it[0].start.month.number)
            assertEquals(19, it[0].start.day) // June 16 (Mon) + 3 days = June 19 (Thu)
            assertEquals(DayOfWeek.THURSDAY, it[0].start.dayOfWeek)
        }
    }
}

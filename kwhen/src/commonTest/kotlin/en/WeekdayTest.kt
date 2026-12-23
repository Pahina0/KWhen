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

/** Weekdays, alone and in ranges. */
@OptIn(ExperimentalTime::class)
class WeekdayTest : ENTestBase() {

    @Test
    fun testDayOfWeek() {
        Stages(en(use24 = true)).parse("i do it every mon, tues, and friday").let {
            assertEquals("mon", it[0].text.trim())
            assertEquals("tues", it[1].text.trim())
            assertEquals("friday", it[2].text.trim())
            assertEquals(setOf(TimeUnit.WEEK), it[0].tagsTimeStart)
            assertEquals(setOf(DayOfWeek.MONDAY), it[0].tagsDayOfWeek)
            assertEquals(setOf(DayOfWeek.TUESDAY), it[1].tagsDayOfWeek)
            assertEquals(setOf(DayOfWeek.FRIDAY), it[2].tagsDayOfWeek)

        }
    }

    @Test
    fun testDayOfWeekShorthands() {
        for ((abbrev, day) in listOf(
            "mon" to DayOfWeek.MONDAY,
            "tue" to DayOfWeek.TUESDAY,
            "wed" to DayOfWeek.WEDNESDAY,
            "thu" to DayOfWeek.THURSDAY,
            "fri" to DayOfWeek.FRIDAY,
            "sat" to DayOfWeek.SATURDAY,
            "sun" to DayOfWeek.SUNDAY,
        )) {
            timeParser.parse("something on $abbrev").let {
                assertEquals(abbrev, it[0].text, "Failed to parse day shorthand '$abbrev'")
                assertEquals(setOf(day), it[0].tagsDayOfWeek, "Wrong day for '$abbrev'")
                assertEquals(setOf(TimeUnit.WEEK), it[0].tagsTimeStart, "Wrong tags for '$abbrev'")
            }
        }

        // Alternate variants
        timeParser.parse("see you tues").let {
            assertEquals("tues", it[0].text.trim())
            assertEquals(setOf(DayOfWeek.TUESDAY), it[0].tagsDayOfWeek)
        }

        timeParser.parse("dinner on thurs").let {
            assertEquals("thurs", it[0].text.trim())
            assertEquals(setOf(DayOfWeek.THURSDAY), it[0].tagsDayOfWeek)
        }

        timeParser.parse("dinner on thur").let {
            assertEquals("thur", it[0].text.trim())
            assertEquals(setOf(DayOfWeek.THURSDAY), it[0].tagsDayOfWeek)
        }

        timeParser.parse("meeting wens").let {
            assertEquals("wens", it[0].text.trim())
            assertEquals(setOf(DayOfWeek.WEDNESDAY), it[0].tagsDayOfWeek)
        }

        timeParser.parse("free on wen").let {
            assertEquals("wen", it[0].text.trim())
            assertEquals(setOf(DayOfWeek.WEDNESDAY), it[0].tagsDayOfWeek)
        }
    }

    @Test
    fun testWeekdayRangesAndPrefixes() {
        val anchor = LocalDateTime(2025, 6, 11, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        val parser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(anchor))

        // "from Monday to Friday"
        parser.parse("The workshop runs from Monday to Friday").let {
            assertEquals(1, it.size)
            assertEquals("from Monday to Friday", it[0].text)
            assertEquals(DayOfWeek.MONDAY, it[0].start.dayOfWeek)
            assertEquals(DayOfWeek.FRIDAY, it[0].end!!.dayOfWeek)
            assertTrue(it[0].end!! > it[0].start)
        }

        // "starting Monday until Friday"
        parser.parse("Course starting Monday until Friday").let {
            assertEquals(1, it.size)
            assertEquals("starting Monday until Friday", it[0].text)
            assertEquals(DayOfWeek.MONDAY, it[0].start.dayOfWeek)
            assertEquals(DayOfWeek.FRIDAY, it[0].end!!.dayOfWeek)
        }

        // "this Saturday" / "this week"
        parser.parse("Join us this Saturday").let {
            assertEquals(1, it.size)
            assertEquals("this Saturday", it[0].text)
            assertEquals(DayOfWeek.SATURDAY, it[0].start.dayOfWeek)
        }

        parser.parse("Sync this week").let {
            assertEquals(1, it.size)
            assertEquals("this week", it[0].text)
            assertContains(it[0].specifiedStart, TimeUnit.WEEK)
        }

        // "sat." dot notation followed by time
        parser.parse("Meet on sat. at 3pm").let {
            assertEquals(1, it.size)
            assertEquals("on sat. at 3pm", it[0].text)
            assertEquals(15, it[0].start.hour)
            assertEquals(DayOfWeek.SATURDAY, it[0].start.dayOfWeek)
        }
    }

    @Test
    fun testWeekdayEndFollowsEachOccurrence() {
        // the Monday occurrence ends on the Friday after it, not the Friday before
        assertEquals(
            listOf(
                LocalDateTime(2025, 6, 11, 8, 0) to LocalDateTime(2025, 6, 13, 8, 0),
                LocalDateTime(2025, 6, 16, 8, 0) to LocalDateTime(2025, 6, 20, 8, 0),
            ),
            occurrencesOf("monday and wednesday until friday")
        )
    }

    @Test
    fun testClockEndFollowsWeekdayStart() {
        // the reference time is Wednesday 2025-06-11; the end must move to the weekday with the start
        val tuesday = listOf(LocalDateTime(2025, 6, 17, 9, 0) to LocalDateTime(2025, 6, 17, 17, 0))
        assertEquals(tuesday, occurrencesOf("on tuesday from 9am to 5pm"))
        assertEquals(tuesday, occurrencesOf("tuesday 9am to 5pm"))
        assertEquals(tuesday, occurrencesOf("from 9am to 5pm on tuesday"))

        occurrenceParser.parse("every other tuesday from 9am to 5pm").single().let {
            assertEquals(LocalDateTime(2025, 6, 17, 9, 0), it.start)
            assertEquals(LocalDateTime(2025, 6, 17, 17, 0), it.end)
            assertEquals(2, it.recurrence?.interval)
        }

        // overnight: ends early on the day after the weekday
        assertEquals(
            listOf(LocalDateTime(2025, 6, 13, 22, 0) to LocalDateTime(2025, 6, 14, 2, 0)),
            occurrencesOf("on friday from 10pm to 2am")
        )

        // today's weekday does not move
        assertEquals(
            listOf(LocalDateTime(2025, 6, 11, 9, 0) to LocalDateTime(2025, 6, 11, 17, 0)),
            occurrencesOf("on wednesday from 9am to 5pm")
        )

        // durations already counted from the weekday and stay as they were
        assertEquals(
            listOf(LocalDateTime(2025, 6, 13, 9, 0) to LocalDateTime(2025, 6, 13, 11, 0)),
            occurrencesOf("on friday at 9am for 2 hours")
        )
        assertEquals(
            listOf(LocalDateTime(2025, 6, 13, 23, 0) to LocalDateTime(2025, 6, 14, 1, 0)),
            occurrencesOf("friday at 11pm for 2 hours")
        )
    }
}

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

/** "today", "tomorrow", "yesterday" and other words for a day. */
@OptIn(ExperimentalTime::class)
class BasicDateTest : ENTestBase() {

    @Test
    fun testBasicDate() {
        timeParser.parse("today i will go swim").let {
            assertEquals("today", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
        }

        timeParser.parse("it will be a great day tmrw").let {
            assertEquals("tmrw", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.plus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }



        timeParser.parse("it is like yesterday's weather today").let {
            assertEquals("yesterday", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.minus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }
    }

    @Test
    fun testMonthRolloverTomorrowYesterday() {
        // Jan 31 boundary: tomorrow is Feb 1
        val jan31Anchor = LocalDateTime(2025, 1, 31, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        val jan31Parser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(jan31Anchor))

        jan31Parser.parse("meeting at 3pm tomorrow").let {
            assertEquals(1, it.size)
            assertEquals(LocalDateTime(2025, 2, 1, 15, 0, 0), it[0].start)
        }
        jan31Parser.parse("meeting tomorrow at 3pm").let {
            assertEquals(1, it.size)
            assertEquals(LocalDateTime(2025, 2, 1, 15, 0, 0), it[0].start)
        }

        // Mar 1 boundary: yesterday is Feb 28
        val mar1Anchor = LocalDateTime(2025, 3, 1, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        val mar1Parser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(mar1Anchor))

        mar1Parser.parse("happened at 3pm yesterday").let {
            assertEquals(1, it.size)
            assertEquals(LocalDateTime(2025, 2, 28, 15, 0, 0), it[0].start)
        }
        mar1Parser.parse("happened yesterday at 3pm").let {
            assertEquals(1, it.size)
            assertEquals(LocalDateTime(2025, 2, 28, 15, 0, 0), it[0].start)
        }

        // Dec 31 boundary: tomorrow is Jan 1 of next year
        val dec31Anchor = LocalDateTime(2025, 12, 31, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        val dec31Parser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(dec31Anchor))

        dec31Parser.parse("party at 3pm tomorrow").let {
            assertEquals(1, it.size)
            assertEquals(LocalDateTime(2026, 1, 1, 15, 0, 0), it[0].start)
        }
        dec31Parser.parse("party tomorrow at 3pm").let {
            assertEquals(1, it.size)
            assertEquals(LocalDateTime(2026, 1, 1, 15, 0, 0), it[0].start)
        }
    }
}

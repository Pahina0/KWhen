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

/** Lists ("mon, tues and fri") and expressions with several occurrences. */
@OptIn(ExperimentalTime::class)
class ListAndMultiStartTest : ENTestBase() {

    @Test
    fun testProcessList() {
        parserFinal.parse("i will go swim on every other 9th  10th, 12th").let {
            assertEquals("on every other 9th  10th, 12th", it[0].text)
            assertEquals(3, it[0].occurrences.size)
            assertEquals(TimeUnit.MONTH, it[0].recurrence?.unit)
            assertEquals(2, it[0].recurrence?.interval)
        }

        parserFinal.parse("i swim every mon, tues and fri").let {
            assertEquals("every mon, tues and fri", it[0].text)
            assertEquals(3, it[0].occurrences.size)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
            assertEquals(TimeUnit.WEEK, it[0].recurrence?.unit)
            assertEquals(1, it[0].recurrence?.interval)
        }

        parserFinal.parse("the world is boring every june, jul, and aug").let {
            assertEquals("every june, jul, and aug", it[0].text)
            assertEquals(3, it[0].occurrences.size)
            assertEquals(setOf(TimeUnit.MONTH), it[0].specifiedStart)
            assertEquals(TimeUnit.YEAR, it[0].recurrence?.unit)
            assertEquals(1, it[0].recurrence?.interval)
        }

        parserFinal.parse("the 4th, 5th 6th, 19th, and 20th and may").let {
            assertEquals(2, it.size)
            assertEquals(5, it[0].occurrences.size)
            assertEquals(setOf(TimeUnit.DAY), it[0].specifiedStart)
        }
    }

    @Test
    fun testMultiStart() {
        // Wed 11 June 2025 08:00 UTC; occurrences come back earliest first, whatever the order in the text
        val parser = TimeParser(
            en(timeZone = TimeZone.UTC),
            clock = fixedClock(LocalDateTime(2025, 6, 11, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds())
        )

        parser.parse("There is a big event on tues and fri at 6pm")[0].let { parsed ->
            assertEquals("on tues and fri at 6pm", parsed.text)
            assertEquals(
                setOf(
                    TimeUnit.HOUR,
                    TimeUnit.MINUTE,
                    TimeUnit.WEEK,
                ), parsed.specifiedStart
            )
            assertEquals(
                listOf(LocalDateTime(2025, 6, 13, 18, 0), LocalDateTime(2025, 6, 17, 18, 0)),
                parsed.occurrences.map { it.start }
            )
            assertEquals(DayOfWeek.FRIDAY, parsed.start.dayOfWeek)
            assertEquals(DayOfWeek.TUESDAY, parsed.occurrences[1].start.dayOfWeek)
        }

        parser.parse("Every monday and thurs at 9:30pm we have a big dinner!")[0].let { parsed ->
            assertEquals("Every monday and thurs at 9:30pm", parsed.text)
            assertEquals(
                setOf(
                    TimeUnit.HOUR,
                    TimeUnit.MINUTE,
                    TimeUnit.WEEK,
                ), parsed.specifiedStart
            )
            assertEquals(
                listOf(LocalDateTime(2025, 6, 12, 21, 30), LocalDateTime(2025, 6, 16, 21, 30)),
                parsed.occurrences.map { it.start }
            )
            assertEquals(1, parsed.recurrence?.interval)
            assertEquals(TimeUnit.WEEK, parsed.recurrence?.unit)
        }
    }

    @Test
    fun testSingleOccurrenceConvenienceAccessors() {
        occurrenceParser.parse("from 8am to 4pm").single().let {
            assertEquals(1, it.occurrences.size)
            assertEquals(LocalDateTime(2025, 6, 11, 8, 0), it.start)
            assertEquals(LocalDateTime(2025, 6, 11, 16, 0), it.end)
            assertEquals(null, it.recurrence)
        }
    }
}

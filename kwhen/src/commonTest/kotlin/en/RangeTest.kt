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

/** Ranges and durations: "from 4 to 6", "for 3 days", ends of several occurrences. */
@OptIn(ExperimentalTime::class)
class RangeTest : ENTestBase() {

    @Test
    fun testFillerEndMerge() {
        timeParser.parseAndMerge("i will go party from the 4th to 18th").let {
            assertEquals("from the 4th to 18th", it[0].text.trim())
            assertEquals(
                dateTime.startTime.run { copy(dayOfMonth = 4) },
                it[0].startTime
            )
            assertEquals(
                dateTime.startTime.run { copy(dayOfMonth = 18) },
                it[0].endTime
            )
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeEnd)
        }

        timeParser.parseAndMerge("i have nothing to do today till tmrw").let {
            assertEquals("today till tmrw", it[0].text.trim())
            assertEquals(dateTime.startTime, it[0].startTime)
            assertEquals(
                dateTime.startTime.run { copy(date.plus(1, DateTimeUnit.DAY)) },
                it[0].endTime
            )
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeEnd)
        }

        timeParser.parseAndMerge("in the morning i will go eat until the night").let {
            assertEquals("in the morning", it[0].text.trim())
            assertEquals(dateTime.startTime.copy(hour = 9), it[0].startTime)
            assertEquals(setOf(TimeUnit.HOUR), it[0].tagsTimeStart)

            assertEquals("until the night", it[1].text.trim())
            assertEquals(dateTime.startTime.copy(hour = 20), it[1].endTime)
            assertEquals(setOf(TimeUnit.HOUR), it[1].tagsTimeEnd)
        }
    }

    @Test
    fun testGenericAndMerge() {
        Stages(config = en(use24 = true)).parseAndMerge("im busy from 4 to 6").let {
            assertEquals("from 4 to 6", it[0].text.trim())
            assertEquals(
                dateTime.startTime.run { copy(hour = 4, minute = 0) },
                it[0].startTime
            )
            assertEquals(
                dateTime.startTime.run { copy(hour = 6, minute = 0) },
                it[0].endTime
            )
            assertEquals(setOf(TimeUnit.MINUTE, TimeUnit.HOUR), it[0].tagsTimeStart)
            assertEquals(setOf(TimeUnit.MINUTE, TimeUnit.HOUR), it[0].tagsTimeEnd)
        }

        timeParser.parseAndMerge("the diving team will go on a field trip in 18 months").let {
            assertEquals("in 18 months", it[0].text.trim())
            assertEquals(
                ap.panini.kwhen.util.getDateTimeWithGeneral(18.0, TimeUnit.MONTH, dateTime.startTime, config),
                it[0].startTime
            )
            assertEquals(setOf(TimeUnit.MONTH), it[0].tagsTimeStart)
        }

        timeParser.parseAndMerge("im going to japan 06/18 - dec 2025").let {
            assertEquals("06/18 - dec 2025", it[0].text.trim())
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 6, dayOfMonth = 18) },
                it[0].startTime
            )
            assertEquals(
                dateTime.startTime.run { copy(year = 2025, monthNumber = 12) },
                it[0].endTime
            )
            assertEquals(setOf(TimeUnit.MONTH, TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(setOf(TimeUnit.MONTH, TimeUnit.YEAR), it[0].tagsTimeEnd)
        }

    }

    @Test
    fun testRangeDuration() {
        parserFinal.parse("go swim every 8pm for 3 days from the third of jun").let {
            assertEquals("every 8pm for 3 days from the third of jun", it[0].text)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.DAY, it[0].recurrence?.unit)
            it[0].start.let { time ->
                assertEquals(20, time.hour)
                assertEquals(6, time.month.number)
                assertEquals(3, time.day)
            }

            it[0].end!!.let { time ->
                assertEquals(6, time.month.number)
                assertEquals(6, time.day)
            }
        }

        parserFinal.parse("I will go party for a month starting from 04/3").let {
            assertEquals(5, it[0].end!!.month.number)
            assertEquals(4, it[0].start.month.number)
        }

        parserFinal.parse("he had to go to the hospital at 3pm every other day for 2 years from june 2023")
            .let {
                assertEquals("at 3pm every other day for 2 years from june 2023", it[0].text)
                assertEquals(2, it[0].recurrence?.interval)
                assertEquals(TimeUnit.DAY, it[0].recurrence?.unit)
                it[0].start.let { time ->
                    assertEquals(15, time.hour)
                    assertEquals(6, time.month.number)
                    assertEquals(2023, time.year)
                }

                it[0].end!!.let { time ->
                    assertEquals(6, time.month.number)
                    assertEquals(2025, time.year)
                }
            }
    }

    @Test
    fun testNaturalOrderDurationRanges() {
        val anchor = LocalDateTime(2025, 6, 11, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        val parser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(anchor))

        // Natural order: <start> for <duration>
        parser.parse("Vacation from June 3rd for 3 days").let {
            assertEquals(1, it.size)
            assertEquals("from June 3rd for 3 days", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 3, 8, 0, 0), it[0].start)
            assertEquals(LocalDateTime(2025, 6, 6, 8, 0, 0), it[0].end)
        }

        parser.parse("Event tomorrow at 3pm for 2 hours").let {
            assertEquals(1, it.size)
            assertEquals("tomorrow at 3pm for 2 hours", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 12, 15, 0, 0), it[0].start)
            assertEquals(LocalDateTime(2025, 6, 12, 17, 0, 0), it[0].end)
        }

        // Reversed order: for <duration> <start>
        parser.parse("Event for 2 hours tomorrow at 3pm").let {
            assertEquals(1, it.size)
            assertEquals(LocalDateTime(2025, 6, 12, 15, 0, 0), it[0].start)
            assertEquals(LocalDateTime(2025, 6, 12, 17, 0, 0), it[0].end)
        }
    }

    @Test
    fun testEachOccurrenceHasItsOwnEnd() {
        assertEquals(
            listOf(
                LocalDateTime(2025, 6, 11, 9, 0) to LocalDateTime(2025, 6, 11, 17, 0),
                LocalDateTime(2025, 6, 16, 9, 0) to LocalDateTime(2025, 6, 16, 17, 0),
            ),
            occurrencesOf("monday and wednesday from 9am to 5pm")
        )

        // a duration is applied to every start
        assertEquals(
            listOf(
                LocalDateTime(2025, 6, 13, 15, 0) to LocalDateTime(2025, 6, 13, 17, 0),
                LocalDateTime(2025, 6, 16, 15, 0) to LocalDateTime(2025, 6, 16, 17, 0),
            ),
            occurrencesOf("monday and friday at 3pm for 2 hours")
        )
    }

    @Test
    fun testOvernightOccurrencesEndTheNextDay() {
        assertEquals(
            listOf(
                LocalDateTime(2025, 6, 11, 22, 0) to LocalDateTime(2025, 6, 12, 2, 0),
                LocalDateTime(2025, 6, 16, 22, 0) to LocalDateTime(2025, 6, 17, 2, 0),
            ),
            occurrencesOf("monday and wednesday from 10pm to 2am")
        )
    }

    @Test
    fun testInterweavingRanges() {
        // these can create multiple possible times
        // caused crash due to out of bounds of items
        parserFinal.parse("I need to go 2 jul 4th").let {
            it.first().let { parsed ->
                assertEquals("2 jul", parsed.text)
                assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), parsed.specifiedStart)
                parsed.start.let { time ->
                    assertEquals(7, time.month.number)
                    assertEquals(2, time.day)
                }

            }
            it[1].let { parsed ->
                assertEquals("jul 4th", parsed.text)
                assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), parsed.specifiedStart)
                parsed.start.let { time ->
                    assertEquals(7, time.month.number)
                    assertEquals(4, time.day)
                }

            }
        }

        // another out of bounds
        parserFinal.parse("june 9 may was truly a day to remember").let {
            it.first().let { parsed ->
                assertEquals("june 9", parsed.text)
                assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), parsed.specifiedStart)
                parsed.start.let { time ->
                    assertEquals(6, time.month.number)
                    assertEquals(9, time.day)
                }

            }

            it[1].let { parsed ->
                assertEquals("9 may", parsed.text)
                assertEquals(setOf(TimeUnit.DAY, TimeUnit.MONTH), parsed.specifiedStart)
                parsed.start.let { time ->
                    assertEquals(5, time.month.number)
                    assertEquals(9, time.day)
                }

            }
        }

        parserFinal.parse("18:25 9 crashed version 0.0.4").let {
            it.first().let { parsed ->
                assertEquals("18:25", parsed.text)
                assertContains(parsed.specifiedStart, TimeUnit.HOUR)
                assertContains(parsed.specifiedStart, TimeUnit.MINUTE)
                parsed.start.let { time ->
                    assertEquals(18, time.hour)
                    assertEquals(25, time.minute)
                }

            }
        }

    }
}

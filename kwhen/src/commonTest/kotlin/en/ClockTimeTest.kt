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

/** Clock times: am/pm, colons, 24-hour, and rolling bare hours forward. */
@OptIn(ExperimentalTime::class)
class ClockTimeTest : ENTestBase() {

    @Test
    fun testNumericTimeEdgeCases() {
        // Last minute of the day
        timeParser.parse("deadline is 11:59pm").let {
            assertEquals("11:59pm", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), it[0].tagsTimeStart)
            assertEquals(23, it[0].startTime.hour)
            assertEquals(59, it[0].startTime.minute)
        }

        // First hour of the morning
        timeParser.parse("early at 1:00am").let {
            assertEquals("1:00am", it[0].text.trim())
            assertEquals(1, it[0].startTime.hour)
            assertEquals(0, it[0].startTime.minute)
        }

        // Uppercase PM
        timeParser.parse("meeting at 3:05 PM").let {
            assertEquals(15, it[0].startTime.hour)
            assertEquals(5, it[0].startTime.minute)
        }

        // Dot notation p.m.
        timeParser.parse("game starts 3p.m.").let {
            assertEquals(15, it[0].startTime.hour)
        }

        // Dot notation a.m.
        timeParser.parse("wake up at 7a.m.").let {
            assertEquals(7, it[0].startTime.hour)
        }

        // Space between number and am
        timeParser.parse("starts at 9 am").let {
            assertEquals(9, it[0].startTime.hour)
            assertEquals(0, it[0].startTime.minute)
        }

        // Space between number and pm
        timeParser.parse("dinner at 7 pm").let {
            assertEquals(19, it[0].startTime.hour)
            assertEquals(0, it[0].startTime.minute)
        }

        // Reject hours > 12 with pm
        parserFinal.parse("Meet me at 15pm").let {
            assertTrue(
                it.none { p -> p.text.contains("15pm") },
                "'15pm' is invalid and should not be parsed as 27:00"
            )
        }

        parserFinal.parse("Meet me at 13:30pm").let {
            assertTrue(
                it.none { p -> p.text.contains("13:30pm") },
                "'13:30pm' is invalid and should not be parsed"
            )
        }

        // Zero hour in 24-hour colon format
        parserAt(anchor, en(use24 = true)).parse("The train leaves at 00:30").let {
            assertEquals(1, it.size, "'00:30' should be parsed as a valid 24-hour time")
            assertEquals("at 00:30", it[0].text)
            assertEquals(0, it[0].start.hour)
            assertEquals(30, it[0].start.minute)
        }

        // Dotted a.m. merging with adjacent date token
        parserFinal.parse("We have a meeting at 9:00 a.m. today").let {
            assertEquals(
                1,
                it.size,
                "'at 9:00 a.m. today' should merge into 1 Parsed expression, but got: ${it.map { p -> p.text }}"
            )
        }
    }

    @Test
    fun testNextDayHours() {
        // Thu Mar 27 2025 16:46:48.065
        TimeParser(
            en(
                timeZone = TimeZoneContext.System.get("America/New_York")
            ),
            clock = fixedClock(1743108408065)
        ).parse("something is happening at 5").let {
            it.first().let { parsed ->
                assertEquals("at 5", parsed.text)
                assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), parsed.specifiedStart)
                assertEquals(17, parsed.start.hour)
                assertEquals(27, parsed.start.day)
            }
        }

        // Thu Mar 27 2025 16:46:48.065
        TimeParser(
            en(
                timeZone = TimeZoneContext.System.get("America/New_York")
            ),
            clock = fixedClock(1743108408065)
        ).parse("something is happening at 4").let {
            it.first().let { parsed ->
                assertEquals("at 4", parsed.text)
                assertEquals(
                    setOf(TimeUnit.HOUR, TimeUnit.MINUTE, TimeUnit.DAY),
                    parsed.specifiedStart
                )
                assertEquals(4, parsed.start.hour)
                assertEquals(28, parsed.start.day)
            }
        }

        // Thu Mar 27 2025 16:46:48.065
        TimeParser(
            en(
                timeZone = TimeZoneContext.System.get("America/New_York")
            ),
            clock = fixedClock(1743108408065)
        ).parse("something is happening at 4:18").let {
            it.first().let { parsed ->
                assertEquals("at 4:18", parsed.text)
                assertEquals(
                    setOf(TimeUnit.HOUR, TimeUnit.MINUTE, TimeUnit.DAY),
                    parsed.specifiedStart
                )
                assertEquals(4, parsed.start.hour)
                assertEquals(18, parsed.start.minute)
                assertEquals(28, parsed.start.day)
            }
        }

        // Sat Dec 31 2022 23:11:00.000
        TimeParser(
            en(
                timeZone = TimeZoneContext.System.get("America/New_York")
            ),
            clock = fixedClock(1672546260000)
        ).parse("december is no more at 1").let {
            it[1].let { parsed ->
                assertEquals("at 1", parsed.text)
                assertEquals(
                    setOf(
                        TimeUnit.HOUR,
                        TimeUnit.MINUTE,
                        TimeUnit.DAY,
                        TimeUnit.MONTH,
                        TimeUnit.YEAR
                    ), parsed.specifiedStart
                )
                assertEquals(1, parsed.start.hour)
                assertEquals(1, parsed.start.day)
                assertEquals(1, parsed.start.month.number)
                assertEquals(2023, parsed.start.year)
            }
        }

    }

    @Test
    fun testArbitraryNumbersBeforeTime() {
        // "in room 401 at 3am" -> 401 is an arbitrary room number and should NOT corrupt or merge with "at 3am"
        parserFinal.parse("in room 401 at 3am").let {
            assertEquals(1, it.size, "Should only extract 'at 3am' and ignore room 401")
            assertEquals("at 3am", it[0].text)
            assertEquals(3, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
            assertContains(it[0].specifiedStart, TimeUnit.HOUR)
        }

        // "meet on floor 5 at 3pm" -> 5 is a floor number
        parserFinal.parse("meet on floor 5 at 3pm").let {
            assertEquals(1, it.size, "Should only extract 'at 3pm' and ignore floor 5")
            assertEquals("at 3pm", it[0].text)
            assertEquals(15, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // "take bus 42 on Monday" -> 42 is a bus number
        parserFinal.parse("take bus 42 on Monday").let {
            assertEquals(1, it.size, "Should only extract 'on Monday' and ignore bus 42")
            assertEquals("on Monday", it[0].text)
            assertEquals(DayOfWeek.MONDAY, it[0].start.dayOfWeek)
        }

        // "flight 747 on Dec 25 at 6am" -> 747 is a flight number
        parserFinal.parse("flight 747 on Dec 25 at 6am").let {
            assertEquals(1, it.size, "Should only extract 'on Dec 25 at 6am' and ignore flight 747")
            assertEquals(12, it[0].start.month.number)
            assertEquals(25, it[0].start.day)
            assertEquals(6, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // "call 911 tomorrow at noon" -> 911 is an emergency number
        parserFinal.parse("call 911 tomorrow at noon").let {
            assertEquals(1, it.size, "Should only extract 'tomorrow at noon' and ignore 911")
            assertEquals(12, it[0].start.hour)
        }

        val fixedAnchor = LocalDateTime(2025, 6, 11, 10, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
        val fixedParser = TimeParser(en(use24 = true, timeZone = TimeZone.UTC), clock = fixedClock(fixedAnchor))

        // "In 5 minutes a bell rings" -> trailing 'a' must not overwrite '5' in MergerGeneralTags
        fixedParser.parse("In 5 minutes a bell rings").let {
            assertEquals(1, it.size)
            assertEquals("In 5 minutes", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 11, 10, 5, 0), it[0].start)
        }

        // "In 2 hours 3 people arrived" -> trailing '3' must not overwrite '2' in MergerGeneralTags
        fixedParser.parse("In 2 hours 3 people arrived").let {
            assertEquals(1, it.size)
            assertEquals("In 2 hours", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 11, 12, 0, 0), it[0].start)
        }

        // "Table for 2 at 7pm" -> "for 2" without a time unit is not a time
        fixedParser.parse("Table for 2 at 7pm").let {
            assertEquals(1, it.size)
            assertEquals("at 7pm", it[0].text)
            assertEquals(19, it[0].start.hour)
        }

        // "We are in a Friday meeting" -> "in a" before a date is not "in 1 hour"
        fixedParser.parse("We are in a Friday meeting").let {
            assertEquals(1, it.size)
            assertEquals("Friday", it[0].text)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
        }

        // "I have a meeting at 3pm and a call at 5pm" -> "and a" must not be swallowed into "at 3pm"
        fixedParser.parse("I have a meeting at 3pm and a call at 5pm").let {
            assertEquals(2, it.size)
            assertEquals("at 3pm", it[0].text)
            assertEquals("at 5pm", it[1].text)
        }

        // "We studied for 3 hours" -> relative duration (10:00 + 3h = 13:00), not absolute clock hour 3:00
        fixedParser.parse("We studied for 3 hours").let {
            assertEquals(1, it.size)
            assertEquals("for 3 hours", it[0].text)
            assertEquals(LocalDateTime(2025, 6, 11, 13, 0, 0), it[0].end)
        }
    }

    @Test
    fun testSpecificTimeAndVagueTimeOfDayDisambiguation() {
        val anchor = LocalDateTime(2025, 6, 11, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        val parser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(anchor))

        // "at 8am in the morning" -> single expression at 08:00
        parser.parse("flight is at 8am in the morning").let {
            assertEquals(1, it.size)
            assertEquals("at 8am in the morning", it[0].text)
            assertEquals(8, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // "in the morning at 8am" -> single expression at 08:00
        parser.parse("flight is in the morning at 8am").let {
            assertEquals(1, it.size)
            assertEquals("in the morning at 8am", it[0].text)
            assertEquals(8, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // "at 7 in the evening" -> 19:00
        parser.parse("dinner at 7 in the evening").let {
            assertEquals(1, it.size)
            assertEquals("at 7 in the evening", it[0].text)
            assertEquals(19, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // "tomorrow at 11:59pm at night" -> 23:59, does not overwrite with 20:00
        parser.parse("deadline is tomorrow at 11:59pm at night").let {
            assertEquals(1, it.size)
            assertEquals("tomorrow at 11:59pm at night", it[0].text)
            assertEquals(23, it[0].start.hour)
            assertEquals(59, it[0].start.minute)
            assertEquals(LocalDateTime(2025, 6, 12, 23, 59, 0), it[0].start)
        }
    }
}

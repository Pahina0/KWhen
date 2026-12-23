package ap.panini.kwhen.en

import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.testing.Stages
import ap.panini.kwhen.testing.assertNone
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

/** Inputs that once went wrong. Each fix adds its case here. */
@OptIn(ExperimentalTime::class)
class RegressionTest : ENTestBase() {

    @Test
    fun testKnownBugEdgeCases() {
        // Bug 1: 12pm should be noon (12:00), not 24:00
        timeParser.parse("event at 12pm").let {
            assertEquals(12, it[0].startTime.hour, "12pm should resolve to hour 12")
            assertEquals(0, it[0].startTime.minute)
        }

        // Bug 1: 12am should be midnight (0:00), not 12:00
        timeParser.parse("event at 12am").let {
            assertEquals(0, it[0].startTime.hour, "12am should resolve to hour 0")
            assertEquals(0, it[0].startTime.minute)
        }

        // Bug 1: 12:30pm should be 12:30
        timeParser.parse("lunch is at 12:30pm").let {
            assertEquals(12, it[0].startTime.hour, "12:30pm should resolve to hour 12")
            assertEquals(30, it[0].startTime.minute)
        }

        // Bug 1: 12:30am should be 00:30
        timeParser.parse("sleep at 12:30am").let {
            assertEquals(0, it[0].startTime.hour, "12:30am should resolve to hour 0")
            assertEquals(30, it[0].startTime.minute)
        }

        // Bug 2: Midnight should resolve to 0:00
        timeParser.parse("the show ends at midnight").let {
            assertEquals(0, it[0].startTime.hour, "midnight hour should be 0")
        }

        // Bug 3: "second" ambiguity (word "second" as timeunit vs ordinal)
        parserFinal.parse("wait in 30 seconds").let {
            assertEquals(1, it.size, "Should parse as a single relative time")
            assertEquals("in 30 seconds", it[0].text)
        }

        // Bug 4: Invalid dates used to overflow (April 31st -> May 1st); they are now rejected
        parserFinal.assertNone("on april 31st")

        // Bug 5: False positive matching on common words ("day" in "independence day", "years" in "new years eve")
        parserFinal.parse("independence day is July 4th").let {
            assertEquals(1, it.size, "Should only extract 'July 4th' and not treat 'day' as a separate time")
        }

        parserFinal.parse("over the years on 12/31").let {
            assertEquals(1, it.size, "Should only extract '12/31' and not treat 'years' as a separate time")
        }

        // Bug 6: DateTime.compareTo score disambiguation & "in 1 second" vs ordinal "second"
        val lowScore = config.getDateTime(text = "second", range = 0..5, points = 0, tagsTimeStart = emptySet())
        val highScore = config.getDateTime(
            text = "second",
            range = 0..5,
            points = 5,
            tagsTimeStart = setOf(TimeUnit.DAY, TimeUnit.MONTH, TimeUnit.YEAR)
        )
        assertTrue(
            lowScore.compareTo(highScore) != 0,
            "DateTime.compareTo should distinguish tokens with different points/tags at the same range"
        )

        val fixedAnchor = LocalDateTime(2025, 6, 11, 10, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
        val fixedParser = TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(fixedAnchor))

        fixedParser.parse("The alarm will trigger in 1 second").let {
            assertEquals(1, it.size)
            assertEquals(
                LocalDateTime(2025, 6, 11, 10, 0, 1),
                it[0].start,
                "'in 1 second' should add 1 second (10:00:01), not parse as January 2nd"
            )
        }

        // Bug 7: ENBegin preserves existing left.tagsTimeStart
        val enBegin = ap.panini.kwhen.en.mergers.ENBegin(en(use24 = true, timeZone = TimeZone.UTC).withReference(Instant.fromEpochMilliseconds(fixedAnchor)))
        val tokenWithStartTag = config.getDateTime(
            text = "5",
            tagsTimeStart = setOf(TimeUnit.DAY),
            tagsTimeEnd = emptySet(),
            generalNumber = 5.0,
            generalTimeTag = TimeUnit.HOUR
        )
        val mergedBegin = enBegin.onMatch(tokenWithStartTag, null, enBegin.prefixPattern.find(" at "), null)
        assertContains(
            mergedBegin!!.tagsTimeStart,
            TimeUnit.DAY,
            "ENBegin should preserve existing left.tagsTimeStart instead of copying left.tagsTimeEnd"
        )

        // Bug 8: "tomorrow at midnight" and "midnight tomorrow" consistency
        val tmrwMidnight = fixedParser.parse("tomorrow at midnight")
        val midnightTmrw = fixedParser.parse("midnight tomorrow")
        assertEquals(tmrwMidnight[0].start, midnightTmrw[0].start)
        assertEquals(tmrwMidnight[0].specifiedStart, midnightTmrw[0].specifiedStart)

        // Bug 9: MergerConsecutive allows "tomorrow" to merge with rolled-over time ("at 9:30" at 10pm)
        val lateNightAnchor = LocalDateTime(2025, 6, 11, 22, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
        TimeParser(en(timeZone = TimeZone.UTC), clock = fixedClock(lateNightAnchor))
            .parse("See you tomorrow at 9:30").let {
                assertEquals(1, it.size)
                assertEquals("tomorrow at 9:30", it[0].text)
            }

        // Bug 10: Unicode case-folding ('İ') does not shift character ranges or throw StringIndexOutOfBoundsException
        val unicodeInput = "İstanbul İzmir İznik meeting tomorrow at 3pm"
        fixedParser.parse(unicodeInput).let {
            assertEquals(1, it.size)
            assertEquals("tomorrow at 3pm", it[0].text)
            assertEquals(unicodeInput.substring(it[0].range), it[0].text)
        }

        // Bug 11: Dense overlapping numbers do not cause O(2^N) merge blowup
        val denseInput = (1..25).joinToString(" ") { "$it" } + " tomorrow at 5pm"
        val elapsed = measureTime {
            val res = fixedParser.parse(denseInput)
            assertTrue(res.isNotEmpty())
        }
        assertTrue(elapsed < 2.seconds, "Parsing dense number tokens took $elapsed (expected < 2s)")
    }
}

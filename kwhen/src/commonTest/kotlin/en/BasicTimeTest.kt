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

/** Words for a time of day ("afternoon", "tonight", "noon") and texting shorthands. */
@OptIn(ExperimentalTime::class)
class BasicTimeTest : ENTestBase() {

    @Test
    fun testBasicTime() {
        timeParser.parse("i will swim in the afternoon").let {
            assertEquals("afternoon", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR), it[0].tagsTimeStart)
            assertEquals(dateTime.startTime.run {
                copy(
                    hour = 15
                )
            }, it[0].startTime)
        }

        timeParser.parse("the morning was nice and cool").let {
            assertEquals("morning", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR), it[0].tagsTimeStart)
            assertEquals(dateTime.startTime.run {
                copy(
                    hour = 9
                )
            }, it[0].startTime)
        }

        timeParser.parse("tonight was kind of boring").let {
            assertEquals("tonight", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(dateTime.startTime.run {
                copy(
                    hour = 20
                )
            }, it[0].startTime)
        }

        Stages(en(afternoon = 14)).parse("i will go run in the afternoon today").let {
            assertEquals("afternoon", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.HOUR), it[0].tagsTimeStart)
            assertEquals(dateTime.startTime.run {
                copy(
                    hour = 14
                )
            }, it[0].startTime)
        }
    }

    @Test
    fun testTextShorthands() {
        // Tonight shorthands
        parserFinal.parse("see you tn").let {
            assertEquals(1, it.size, "'tn' should parse as a time expression")
            assertEquals("tn", it[0].text)
            assertEquals(config.night, it[0].start.hour)
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.DAY), it[0].specifiedStart)
        }

        parserFinal.parse("party tonite").let {
            assertEquals(1, it.size, "'tonite' should parse as a time expression")
            assertEquals("tonite", it[0].text)
            assertEquals(config.night, it[0].start.hour)
        }

        parserFinal.parse("let's go 2nite").let {
            assertEquals(1, it.size, "'2nite' should parse as a time expression")
            assertEquals("2nite", it[0].text)
            assertEquals(config.night, it[0].start.hour)
        }

        parserFinal.parse("meet me 2night").let {
            assertEquals(1, it.size, "'2night' should parse as a time expression")
            assertEquals("2night", it[0].text)
            assertEquals(config.night, it[0].start.hour)
        }

        // Today shorthands
        timeParser.parse("busy tdy").let {
            assertEquals("tdy", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
        }

        timeParser.parse("free td").let {
            assertEquals("td", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
        }

        timeParser.parse("leaving 2day").let {
            assertEquals("2day", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
        }

        // Tomorrow shorthands
        timeParser.parse("done by 2morrow").let {
            assertEquals("2morrow", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.plus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }

        timeParser.parse("see you 2moro").let {
            assertEquals("2moro", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.plus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }

        timeParser.parse("call me tom").let {
            assertEquals("tom", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.plus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }

        // Yesterday shorthands
        timeParser.parse("saw him yest").let {
            assertEquals("yest", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.minus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }

        timeParser.parse("was there yst").let {
            assertEquals("yst", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.minus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }

        timeParser.parse("happened yd").let {
            assertEquals("yd", it[0].text.trim())
            assertEquals(setOf(TimeUnit.DAY), it[0].tagsTimeStart)
            assertEquals(
                dateTime.startTime.run { copy(date.minus(1, DateTimeUnit.DAY)) },
                it[0].startTime
            )
        }

        // Time of day shorthands
        timeParser.parse("good morn").let {
            assertEquals("morn", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR), it[0].tagsTimeStart)
            assertEquals(config.morning, it[0].startTime.hour)
        }

        timeParser.parse("late eve").let {
            assertEquals("eve", it[0].text.trim())
            assertEquals(setOf(TimeUnit.HOUR), it[0].tagsTimeStart)
            assertEquals(config.evening, it[0].startTime.hour)
        }

        timeParser.parse("meet midnite").let {
            assertEquals("midnite", it[0].text.trim())
            // midnight is an exact time: the minute is specified too
            assertEquals(setOf(TimeUnit.HOUR, TimeUnit.MINUTE), it[0].tagsTimeStart)
        }

        // Relative time unit abbreviations
        parserFinal.parse("in 5 mins").let {
            assertEquals(1, it.size)
            assertEquals("in 5 mins", it[0].text)
            assertEquals(setOf(TimeUnit.MINUTE), it[0].specifiedStart)
        }

        parserFinal.parse("in 2 hrs").let {
            assertEquals(1, it.size)
            assertEquals("in 2 hrs", it[0].text)
            assertEquals(setOf(TimeUnit.HOUR), it[0].specifiedStart)
        }

        parserFinal.parse("in 3 wks").let {
            assertEquals(1, it.size)
            assertEquals("in 3 wks", it[0].text)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
        }

        parserFinal.parse("in 6 mos").let {
            assertEquals(1, it.size)
            assertEquals("in 6 mos", it[0].text)
            assertEquals(setOf(TimeUnit.MONTH), it[0].specifiedStart)
        }

        parserFinal.parse("in 2 yrs").let {
            assertEquals(1, it.size)
            assertEquals("in 2 yrs", it[0].text)
            assertEquals(setOf(TimeUnit.YEAR), it[0].specifiedStart)
        }
    }
}

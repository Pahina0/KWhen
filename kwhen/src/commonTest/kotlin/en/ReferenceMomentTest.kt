package ap.panini.kwhen.en

import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.testing.fixedClock
import ap.panini.kwhen.configs.ENConfig
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The reference moment and the time zone: per-call resolution, explicit `now`, DST. */
class ReferenceMomentTest {

    @OptIn(ExperimentalTime::class)
    @Test
    fun relativeTimeTest() {
        TimeParser(
            ENConfig(
                // Date and time (GMT): Sunday, February 23, 2025 3:34:05 AM
                timeZone = TimeZoneContext.System.get("Europe/Belgrade")
            ),
            clock = fixedClock(1740281640000)
        ).parse(
            "I have to go ski tomorrow"
        ).let {
            assertEquals(
                1740281640000 + 1.days.inWholeMilliseconds,
                it.first().start.toInstant(TimeZoneContext.System.get("Europe/Belgrade"), TransitionHandler.USE_OFFSET_BEFORE)
                    .toEpochMilliseconds()
            )

        }
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun dayOfWeekAcrossDstTransitionsTest() {
        val nyZone = TimeZoneContext.System.get("America/New_York")

        // Saturday, March 8, 2025 00:30 EST (Spring-forward happens Sunday, March 9, 2025 at 02:00)
        val beforeSpringForward = LocalDateTime(2025, 3, 8, 0, 30, 0)
            .toInstant(nyZone, TransitionHandler.USE_OFFSET_BEFORE)
            .toEpochMilliseconds()

        TimeParser(
            ENConfig(
                timeZone = nyZone
            ),
            clock = fixedClock(beforeSpringForward)
        ).parse("We have a meeting on Monday").let {
            assertEquals(1, it.size)
            assertEquals(kotlinx.datetime.DayOfWeek.MONDAY, it[0].start.dayOfWeek)
            assertEquals(
                LocalDateTime(2025, 3, 10, 0, 30, 0),
                it[0].start,
                "Across DST spring-forward, 'on Monday' should keep wall-clock time 00:30 instead of drifting to 01:30"
            )
        }

        // Saturday, November 1, 2025 00:30 EDT (Fall-back happens Sunday, November 2, 2025 at 02:00)
        val beforeFallBack = LocalDateTime(2025, 11, 1, 0, 30, 0)
            .toInstant(nyZone, TransitionHandler.USE_OFFSET_BEFORE)
            .toEpochMilliseconds()

        TimeParser(
            ENConfig(
                timeZone = nyZone
            ),
            clock = fixedClock(beforeFallBack)
        ).parse("We have a meeting on Friday").let {
            assertEquals(1, it.size)
            assertEquals(
                kotlinx.datetime.DayOfWeek.FRIDAY,
                it[0].start.dayOfWeek,
                "Across DST fall-back from 00:30, 'on Friday' should land on Friday, not Thursday 23:30"
            )
            assertEquals(
                LocalDateTime(2025, 11, 7, 0, 30, 0),
                it[0].start
            )
        }
    }

    @Test
    fun longLivedParserResolvesAgainstCallTimeTest() {
        // a clock that the test moves forward, like real time passing while an app keeps one parser
        var current = LocalDateTime(2025, 6, 11, 8, 0, 0).toInstant(TimeZone.UTC)
        val clock = object : Clock {
            override fun now(): Instant = current
        }
        val parser = TimeParser(ENConfig(timeZone = TimeZone.UTC), clock = clock)

        assertEquals(
            LocalDateTime(2025, 6, 12, 8, 0, 0),
            parser.parse("see you tomorrow").first().start
        )

        current = LocalDateTime(2025, 6, 13, 8, 0, 0).toInstant(TimeZone.UTC)
        assertEquals(
            LocalDateTime(2025, 6, 14, 8, 0, 0),
            parser.parse("see you tomorrow").first().start,
            "the same parser instance must resolve 'tomorrow' against the time of the call"
        )
    }

    @Test
    fun explicitNowOverridesClockTest() {
        val parser = TimeParser(
            ENConfig(timeZone = TimeZone.UTC),
            clock = fixedClock(LocalDateTime(2025, 6, 11, 8, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds())
        )
        val now = LocalDateTime(2030, 1, 31, 20, 15, 0).toInstant(TimeZone.UTC)

        assertEquals(
            LocalDateTime(2030, 2, 1, 20, 15, 0),
            parser.parse("see you tomorrow", now = now).first().start
        )
    }

    @Test
    fun preferFutureIsPartOfTheConfigTest() {
        val future = ENConfig(timeZone = TimeZone.UTC, preferFuture = true)

        assertEquals(false, ENConfig(timeZone = TimeZone.UTC).preferFuture)
        assertEquals(ENConfig(timeZone = TimeZone.UTC, preferFuture = true), future)
        assertNotEquals(ENConfig(timeZone = TimeZone.UTC), future)
        assertEquals(future, future.withReference(Instant.fromEpochMilliseconds(0)))
    }

}

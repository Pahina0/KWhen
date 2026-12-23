package ap.panini.kwhen.testing

import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.configs.ENConfig
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Instant

/** A clock that always reports the given epoch millisecond, for deterministic tests. */
internal fun fixedClock(epochMillis: Long): Clock = fixedClock(Instant.fromEpochMilliseconds(epochMillis))

/** A clock that always reports [instant]. */
internal fun fixedClock(instant: Instant): Clock = object : Clock {
    override fun now(): Instant = instant
}

/** Zones the suite uses; looked up once. */
internal object Zones {
    val UTC: TimeZone = TimeZone.UTC
    val NEW_YORK: TimeZone by lazy { TimeZoneContext.System.get("America/New_York") }
    val BERLIN: TimeZone by lazy { TimeZoneContext.System.get("Europe/Berlin") }
    val BELGRADE: TimeZone by lazy { TimeZoneContext.System.get("Europe/Belgrade") }
}

/** Named reference moments, as wall-clock times; pair them with a zone through [instantIn]. */
internal object Anchors {
    /** The suite's default: Wednesday, 11 June 2025, 08:00. */
    val WED_2025_06_11_0800 = LocalDateTime(2025, 6, 11, 8, 0, 0)
    val WED_2025_06_11_2030 = LocalDateTime(2025, 6, 11, 20, 30, 0)
    val JAN_31_2025_2330 = LocalDateTime(2025, 1, 31, 23, 30, 0)
    val APR_30_2025_2330 = LocalDateTime(2025, 4, 30, 23, 30, 0)
    val NEW_YEARS_EVE_2025_2330 = LocalDateTime(2025, 12, 31, 23, 30, 0)
    val FEB_28_2024_1200 = LocalDateTime(2024, 2, 28, 12, 0, 0)
    val LEAP_DAY_2024_1200 = LocalDateTime(2024, 2, 29, 12, 0, 0)
    val FEB_28_2025_1200 = LocalDateTime(2025, 2, 28, 12, 0, 0)

    /** The evening before the 2025 US spring-forward (9 March, 02:00 in New York). */
    val US_SPRING_EVE_2025 = LocalDateTime(2025, 3, 8, 23, 0, 0)

    /** The evening before the 2025 EU fall-back (26 October, 03:00 in Berlin). */
    val EU_FALL_EVE_2025 = LocalDateTime(2025, 10, 25, 23, 0, 0)

    /** Anchors that sit on calendar edges, for sweeps. */
    val calendarEdges = listOf(
        WED_2025_06_11_0800, JAN_31_2025_2330, APR_30_2025_2330, NEW_YEARS_EVE_2025_2330,
        FEB_28_2024_1200, LEAP_DAY_2024_1200, FEB_28_2025_1200,
    )
}

internal fun LocalDateTime.instantIn(zone: TimeZone): Instant =
    toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE)

/** An English config in UTC unless told otherwise; never the system zone, so results don't depend on the machine. */
internal fun en(
    morning: Int = 9,
    afternoon: Int = 15,
    evening: Int = 18,
    night: Int = 20,
    use24: Boolean = false,
    useEuropeanDate: Boolean = false,
    timeZone: TimeZone = Zones.UTC,
    preferFuture: Boolean = false,
): ENConfig = ENConfig(morning, afternoon, evening, night, use24, useEuropeanDate, timeZone, preferFuture)

/** A parser whose clock is stuck at [anchor] read in [config]'s zone. */
internal fun parserAt(
    anchor: LocalDateTime = Anchors.WED_2025_06_11_0800,
    config: ENConfig = en(),
): TimeParser = TimeParser(config, clock = fixedClock(anchor.instantIn(config.timeZone)))

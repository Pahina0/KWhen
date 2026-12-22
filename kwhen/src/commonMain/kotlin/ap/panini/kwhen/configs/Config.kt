package ap.panini.kwhen.configs

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.DayOfWeek
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.Controller
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// for things which are uncertain such as evening being somewhere between 6 - 9pm
sealed class Config @OptIn(ExperimentalTime::class) constructor(
    internal open val timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
    internal open val relativeTo: Long = Clock.System.now().toEpochMilliseconds(),
) {
    abstract fun instance(): Controller

    internal fun getDateTime(
        text: String = "",
        range: IntRange = 0..0,

        startTime: LocalDateTime = nowZeroed(),

        endTime: LocalDateTime? = null,

        tagsDayOfWeek: Set<DayOfWeek> = mutableSetOf(),
        tagsTimeStart: Set<TimeUnit> = mutableSetOf(),
        tagsTimeEnd: Set<TimeUnit> = mutableSetOf(),

        repeatTag: TimeUnit? = null,
        repeatOften: Double? = null,

        generalTimeTag: TimeUnit? = null,
        generalNumber: Double? = null,

        points: Int = 1
    ) = DateTime(
        text,
        range,
        startTime,
        endTime,
        tagsDayOfWeek,
        tagsTimeStart,
        tagsTimeEnd,
        repeatTag,
        repeatOften,
        generalTimeTag,
        generalNumber,
        points
    )

    @OptIn(ExperimentalTime::class)
    internal fun now() =
        Instant.fromEpochMilliseconds(relativeTo).toLocalDateTime(timeZone)

    internal fun nowZeroed() =
        with(now()) {
            LocalDateTime(year, month, day, hour, minute, 0, 0)
        }


}

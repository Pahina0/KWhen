package ap.panini.kwhen.configs

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.Controller
import ap.panini.kwhen.common.PatternCache
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Language-specific parsing settings, such as which hour "evening" refers to.
 *
 * The moment that relative expressions ("tomorrow", "in 2 hours") are resolved against is not part of
 * the config: it is supplied on every [ap.panini.kwhen.TimeParser.parse] call.
 *
 * @property timeZone the time zone results are expressed in and calendar arithmetic is done in
 * @property preferFuture if true, a date or time that has already passed moves to its next occurrence: "in june"
 * said in December is next year's June, "the 3rd" said on the 11th is next month's, and "7am" said at noon is
 * tomorrow's. Relative words ("yesterday", "this morning") and dates with a year never move. If false, each is
 * read in the current year, month or day, even when that has passed
 */
public sealed class Config(
    public val timeZone: TimeZone,
    public val preferFuture: Boolean,
    internal val reference: Instant?,
) {
    /** Shared with every copy made by [withReference], so patterns are compiled once per config, not per parse. */
    internal abstract val patterns: PatternCache

    internal abstract fun instance(): Controller

    /** A copy of this config that resolves relative expressions against [now]. */
    internal abstract fun withReference(now: Instant): Config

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

    internal fun now(): LocalDateTime =
        (reference ?: Clock.System.now()).toLocalDateTime(timeZone)

    internal fun nowZeroed(): LocalDateTime =
        with(now()) {
            LocalDateTime(year, month, day, hour, minute, 0, 0)
        }
}

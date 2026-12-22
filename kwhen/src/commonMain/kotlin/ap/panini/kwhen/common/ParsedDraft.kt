package ap.panini.kwhen.common

import ap.panini.kwhen.Occurrence
import ap.panini.kwhen.Parsed
import ap.panini.kwhen.Recurrence
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.resolveDayOfWeek
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/**
 * The finalizer's working form of a result: all start times share one end time.
 * [toParsed] turns it into the public [Parsed], giving each start its own end.
 */
internal data class ParsedDraft(
    val text: String,
    val range: IntRange,
    val startTime: List<LocalDateTime>,
    val endTime: LocalDateTime? = null,
    val tagsTimeStart: Set<TimeUnit> = emptySet(),
    val tagsTimeEnd: Set<TimeUnit> = emptySet(),
    val repeatTag: TimeUnit? = null,
    val repeatOften: Int? = null,
)

/** End fields that pin an end to a particular date rather than just a time of day. */
private val dateFields = setOf(TimeUnit.DAY, TimeUnit.WEEK, TimeUnit.MONTH, TimeUnit.YEAR)

internal fun ParsedDraft.toParsed(text: String): Parsed {
    val starts = startTime.distinct().sorted()

    val occurrences = starts.map { start -> Occurrence(start, endFor(start, starts.size)) }

    return Parsed(
        text = text,
        range = range,
        occurrences = occurrences,
        specifiedStart = tagsTimeStart,
        specifiedEnd = tagsTimeEnd,
        recurrence = repeatTag?.let { Recurrence(it, repeatOften?.takeIf { n -> n > 0 } ?: 1) },
    )
}

/**
 * The end of the occurrence that begins at [start].
 *
 * With a single start, the end is exactly what the finalizer computed. With several starts and an end that
 * only names a time of day ("monday and wednesday from 9am to 5pm"), that time is applied to each start's own
 * day, moving to the next day when it would not come after the start ("10pm to 2am"). An end that names a
 * date is shared by every occurrence, except that an end given only as a weekday ("monday and wednesday until
 * friday") moves to that weekday's next date after each start, as the finalizer already does for one start.
 */
private fun ParsedDraft.endFor(start: LocalDateTime, startCount: Int): LocalDateTime? {
    val end = endTime ?: return null
    if (startCount == 1) return end

    if (tagsTimeEnd.any { it in dateFields }) {
        if (TimeUnit.WEEK !in tagsTimeEnd || end > start) return end
        val dayAfterStart = start.copy(date = start.date.plus(1, DateTimeUnit.DAY))
        return end.copy(date = resolveDayOfWeek(dayAfterStart, end.dayOfWeek).date)
    }

    val sameDay = start.copy(time = end.time)
    return if (sameDay > start) sameDay else sameDay.copy(date = sameDay.date.plus(1, DateTimeUnit.DAY))
}

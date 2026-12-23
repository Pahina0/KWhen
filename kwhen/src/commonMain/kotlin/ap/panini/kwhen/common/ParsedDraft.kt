package ap.panini.kwhen.common

import ap.panini.kwhen.Occurrence
import ap.panini.kwhen.Parsed
import ap.panini.kwhen.Recurrence
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.resolveDayOfWeek
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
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

/** This range without whitespace at either end, or unchanged if it holds only whitespace. */
private fun IntRange.trimWhitespace(input: String): IntRange {
    var first = first
    var last = last
    while (first <= last && input[first].isWhitespace()) first++
    while (last >= first && input[last].isWhitespace()) last--
    return if (first <= last) first..last else this
}

/** End fields that pin an end to a particular date rather than just a time of day. */
private val dateFields = setOf(TimeUnit.DAY, TimeUnit.WEEK, TimeUnit.MONTH, TimeUnit.YEAR)

/**
 * Builds the public result for this draft, found in [input].
 *
 * Internal ranges can include whitespace that mergers absorbed around connector words (" on", "every ");
 * the public range and text are trimmed of it, keeping `input.substring(range) == text`.
 */
internal fun ParsedDraft.toParsed(input: String): Parsed {
    val starts = startTime.distinct().sorted()

    val occurrences = starts.map { start -> Occurrence(start, endFor(start, starts.size)) }

    val trimmed = range.trimWhitespace(input)

    return Parsed(
        text = input.substring(trimmed),
        range = trimmed,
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
 * friday") moves to that weekday's next date after each start, as the finalizer already does for one start, and
 * a shared end that would come before a later start moves forward for that occurrence ([rollEndForward]).
 */
private fun ParsedDraft.endFor(start: LocalDateTime, startCount: Int): LocalDateTime? {
    val end = endTime ?: return null
    if (startCount == 1) return end

    if (tagsTimeEnd.any { it in dateFields }) {
        if (TimeUnit.WEEK !in tagsTimeEnd || end > start) return rollEndForward(end, start, tagsTimeEnd, start.date)
        val dayAfterStart = start.copy(date = start.date.plus(1, DateTimeUnit.DAY))
        return end.copy(date = resolveDayOfWeek(dayAfterStart, end.dayOfWeek).date)
    }

    val sameDay = start.copy(time = end.time)
    return if (sameDay > start) sameDay else sameDay.copy(date = sameDay.date.plus(1, DateTimeUnit.DAY))
}

/**
 * This draft with its end moved to the first matching moment that doesn't come before its earliest start.
 *
 * An end is worked out where its words are, often before later words move the start ("to 11pm on july 4th"), or
 * against the reference moment when there is no start ("until morning" said at noon). The fields the end names
 * say how far it may move:
 * - a weekday moves to that weekday after the start
 * - a month (and day) moves a year at a time
 * - a day of the month moves a month at a time
 * - a clock time or a duration moves with the start's date (keeping any whole days it spans), then a day at a time
 *
 * An end that names its year is left as written.
 */
internal fun ParsedDraft.withEndAfterStart(referenceDate: LocalDate): ParsedDraft {
    val end = endTime ?: return this
    val start = startTime.minOrNull() ?: return this
    return copy(endTime = rollEndForward(end, start, tagsTimeEnd, referenceDate))
}

/** [end] moved forward as [withEndAfterStart] describes, until it is not before [start]. */
internal fun rollEndForward(end: LocalDateTime, start: LocalDateTime, endFields: Set<TimeUnit>, referenceDate: LocalDate): LocalDateTime {
    if (end >= start || TimeUnit.YEAR in endFields) return end

    fun firstNotBefore(step: (Int) -> LocalDateTime): LocalDateTime =
        (1..LIMIT).asSequence().map(step).firstOrNull { it >= start } ?: end

    return when {
        TimeUnit.WEEK in endFields ->
            end.copy(date = resolveDayOfWeek(start.copy(date = start.date.plus(1, DateTimeUnit.DAY)), end.dayOfWeek).date)
        TimeUnit.MONTH in endFields -> firstNotBefore { n -> end.copy(date = end.date.plus(n, DateTimeUnit.YEAR)) }
        TimeUnit.DAY in endFields -> firstNotBefore { n -> end.copy(date = end.date.plus(n, DateTimeUnit.MONTH)) }
        else -> {
            val days = if (end.date >= referenceDate) referenceDate.daysUntil(start.date) else end.date.daysUntil(start.date)
            val shifted = end.copy(date = end.date.plus(maxOf(days, 0), DateTimeUnit.DAY))
            if (shifted >= start) shifted
            else firstNotBefore { n -> shifted.copy(date = shifted.date.plus(n, DateTimeUnit.DAY)) }
        }
    }
}

private const val LIMIT = 8

/**
 * These results without readings that another result already covers.
 *
 * Overlapping tokens are read several ways ("2 jul 4th" is "2 jul" or "jul 4th"), and each reading can produce the
 * same expression again, or a piece of a longer one. Partly overlapping alternatives are kept; a result whose range
 * lies inside another's (or repeats it) is dropped, the first reading winning.
 */
internal fun List<Parsed>.withoutSubReadings(): List<Parsed> =
    filterIndexed { i, p ->
        withIndex().none { (j, other) ->
            j != i && other.range.first <= p.range.first && p.range.last <= other.range.last &&
                (other.range != p.range || j < i)
        }
    }

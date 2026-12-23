package ap.panini.kwhen.common

import ap.panini.kwhen.Occurrence
import ap.panini.kwhen.Parsed
import ap.panini.kwhen.Recurrence
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.configs.Config
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.daysInMonth
import ap.panini.kwhen.util.getDateTimeWithGeneral
import ap.panini.kwhen.util.resolveDayOfWeek
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.number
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

    /** Dates that were given relative to now ("yesterday"): a start on one of them never moves into the future. */
    val pinnedDates: Set<LocalDate> = emptySet(),

    /** The length, if the end was given as one ("for 2 hours"). */
    val duration: Pair<Double, TimeUnit>? = null,

    /** The end's date was not written: its clock time ("3:30") had passed today, so it is tomorrow's. */
    val endDateFromClock: Boolean = false,

    /** Dates said to be in "this week", "this month" or "this year": a start on one of them never leaves that unit. */
    val windows: Map<LocalDate, TimeUnit> = emptyMap(),

    /** The fields of [tagsTimeStart] that say when a start comes round again. */
    val movingFields: Set<TimeUnit> = tagsTimeStart,
) {
    /** [tagsTimeEnd] without a date that only came from a clock time. */
    val writtenEndFields: Set<TimeUnit> get() = if (endDateFromClock) tagsTimeEnd - dateFields else tagsTimeEnd
}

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
internal fun ParsedDraft.toParsed(input: String, config: Config): Parsed {
    val starts = startTime.distinct().sorted()

    val occurrences = starts.map { start -> Occurrence(start, endFor(start, starts.size, config)) }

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
 * With a single start, the end is exactly what the finalizer computed. With several, an end given as a length
 * ("monday and wednesday for 2 days") is counted from each start. With several starts and an end that
 * only names a time of day ("monday and wednesday from 9am to 5pm"), that time is applied to each start's own
 * day, moving to the next day when it would not come after the start ("10pm to 2am"). An end that names a
 * date is shared by every occurrence, except that an end given only as a weekday ("monday and wednesday until
 * friday") moves to that weekday's next date after each start, as the finalizer already does for one start, and
 * a shared end that would come before a later start moves forward for that occurrence ([rollEndForward]).
 */
private fun ParsedDraft.endFor(start: LocalDateTime, startCount: Int, config: Config): LocalDateTime? {
    val end = endTime ?: return null
    if (startCount == 1) return end
    if (duration != null) return endAfter(start, duration, end, config)

    if (writtenEndFields.any { it in dateFields }) {
        if (TimeUnit.WEEK !in tagsTimeEnd || end > start) return rollEndForward(end, start, writtenEndFields, start.date)
        val dayAfterStart = start.copy(date = start.date.plus(1, DateTimeUnit.DAY))
        return end.copy(date = resolveDayOfWeek(dayAfterStart, end.dayOfWeek).date)
    }

    return clockEndAfter(start, end)
}

/** [start] plus [duration], at the time of day of [end] if that was given as well ("for 2 days until 5pm"). */
private fun ParsedDraft.endAfter(start: LocalDateTime, duration: Pair<Double, TimeUnit>, end: LocalDateTime, config: Config): LocalDateTime {
    val length = getDateTimeWithGeneral(duration.first, duration.second, start, config)
    val clockWritten = duration.second >= TimeUnit.DAY && TimeUnit.HOUR in tagsTimeEnd
    return if (clockWritten) length.copy(time = end.time) else length
}

/** The first moment after [start] that has the time of day of [end]. */
private fun clockEndAfter(start: LocalDateTime, end: LocalDateTime): LocalDateTime {
    val sameDay = start.copy(time = end.time)
    return if (sameDay > start) sameDay else sameDay.copy(date = sameDay.date.plus(1, DateTimeUnit.DAY))
}

/**
 * This draft with every start that has already passed moved to its next occurrence, for [Config.preferFuture].
 *
 * The largest field the text names says how far that is: a month comes round every year, a day of the month every
 * month, a weekday every week, and a time of day every day. A month without a day has passed once it is over,
 * so a weekday in it ("wednesday in june") first moves to a later week of that month.
 * A range of days ("from the 3rd to the 31st") goes to the first month that has both.
 * Nothing moves if the start or a written end names its year, or for a start on one of the [pinnedDates],
 * and a start in one of the [windows] stays put if its next occurrence is outside it.
 *
 * An end given as a length or a time of day moves with the start. One that names a date is left for
 * [withEndAfterStart], which finds that date's next occurrence after the new start.
 */
internal fun ParsedDraft.preferringFuture(config: Config): ParsedDraft {
    if (TimeUnit.YEAR in movingFields || (TimeUnit.YEAR in writtenEndFields && duration == null)) return this
    val period = when {
        TimeUnit.MONTH in movingFields -> DateTimeUnit.YEAR
        TimeUnit.DAY in movingFields -> DateTimeUnit.MONTH
        TimeUnit.WEEK in movingFields -> DateTimeUnit.WEEK
        TimeUnit.HOUR in movingFields || TimeUnit.MINUTE in movingFields -> DateTimeUnit.DAY
        else -> return this
    }

    val now = config.nowZeroed()
    val starts = startTime.map {
        val next = if (it.date in pinnedDates) it else nextOccurrence(it, now, period)
        val window = windows[it.date]
        if (window == null || sameUnit(next.date, now.date, window)) next else it
    }
    val moved = copy(startTime = starts)
    val first = starts.minOrNull() ?: return this
    val end = endTime ?: return moved
    if (duration != null) return moved.copy(endTime = endAfter(first, duration, end, config))

    // when an earlier start stayed put the end already fits it, and later starts get their own end in endFor
    if (first in startTime) return moved

    return if (writtenEndFields.none { it in dateFields }) moved.copy(endTime = clockEndAfter(first, end)) else moved
}

/** Whether [a] and [b] are in the same week (from Monday), month or year. */
internal fun sameUnit(a: LocalDate, b: LocalDate, unit: TimeUnit): Boolean = when (unit) {
    TimeUnit.WEEK -> a.minus(a.dayOfWeek.ordinal, DateTimeUnit.DAY) == b.minus(b.dayOfWeek.ordinal, DateTimeUnit.DAY)
    TimeUnit.MONTH -> a.year == b.year && a.month == b.month
    else -> a.year == b.year
}

private fun ParsedDraft.nextOccurrence(start: LocalDateTime, now: LocalDateTime, period: DateTimeUnit.DateBased): LocalDateTime {
    val dayNamed = TimeUnit.DAY in movingFields
    val monthOnly = TimeUnit.MONTH in movingFields && !dayNamed
    val weekdayWithDate = TimeUnit.WEEK in movingFields && period != DateTimeUnit.WEEK
    if (monthOnly && weekdayWithDate && start < now) {
        val thisMonth = (1..LIMIT).map { start.copy(date = start.date.plus(it, DateTimeUnit.WEEK)) }
            .firstOrNull { it >= now && it.year == start.year && it.month == start.month }
        if (thisMonth != null) return thisMonth
    }
    val lastDay = lastDayOfDayRange(start)
    val monthTooShort = !hasDay(start.date, lastDay)
    val passed = if (monthOnly && !weekdayWithDate) {
        start.year * 12 + start.month.ordinal < now.year * 12 + now.month.ordinal
    } else {
        start < now
    }
    if (!passed && !monthTooShort) return start

    for (n in 1..LIMIT) {
        var date = start.date.plus(n, period)
        if (dayNamed && date.day != start.day) continue // no 31st in this month, no 29 February in this year
        if (!hasDay(date, lastDay)) continue
        if (weekdayWithDate) {
            while (date.dayOfWeek != start.dayOfWeek) date = date.minus(1, DateTimeUnit.DAY)
        }
        val next = start.copy(date = date)
        if (next >= now) return next
    }
    return start
}

/** The end's day, if this is a single range that names nothing but days of the month and stays within one month. */
private fun ParsedDraft.lastDayOfDayRange(start: LocalDateTime): Int? {
    if (repeatTag != null || duration != null) return null
    if (movingFields.filter { it in dateFields } != listOf(TimeUnit.DAY)) return null
    if (writtenEndFields.filter { it in dateFields } != listOf(TimeUnit.DAY)) return null
    return endTime?.day?.takeIf { it >= start.day }
}

private fun hasDay(date: LocalDate, day: Int?): Boolean = day == null || day <= daysInMonth(date.year, date.month.number)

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
 * A month or year without the named day is skipped, so "the 31st" is never the 30th. An end that names its year is
 * left as written.
 */
internal fun ParsedDraft.withEndAfterStart(referenceDate: LocalDate): ParsedDraft {
    val end = endTime ?: return this
    val start = startTime.minOrNull() ?: return this
    return copy(endTime = rollEndForward(end, start, writtenEndFields, referenceDate))
}

/** [end] moved forward as [withEndAfterStart] describes, until it is not before [start]. */
internal fun rollEndForward(end: LocalDateTime, start: LocalDateTime, endFields: Set<TimeUnit>, referenceDate: LocalDate): LocalDateTime {
    if (end >= start || TimeUnit.YEAR in endFields) return end

    fun firstNotBefore(from: Int = 1, step: (Int) -> LocalDateTime): LocalDateTime =
        (from..from + LIMIT).asSequence().map(step)
            .firstOrNull { it >= start && (TimeUnit.DAY !in endFields || it.day == end.day) } ?: end

    // no earlier step can reach the start, however far away it is
    val years = start.year - end.year
    val months = years * 12 + start.month.ordinal - end.month.ordinal

    return when {
        TimeUnit.WEEK in endFields ->
            end.copy(date = resolveDayOfWeek(start.copy(date = start.date.plus(1, DateTimeUnit.DAY)), end.dayOfWeek).date)
        TimeUnit.MONTH in endFields -> firstNotBefore(years) { n -> end.copy(date = end.date.plus(n, DateTimeUnit.YEAR)) }
        TimeUnit.DAY in endFields -> firstNotBefore(months) { n -> end.copy(date = end.date.plus(n, DateTimeUnit.MONTH)) }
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

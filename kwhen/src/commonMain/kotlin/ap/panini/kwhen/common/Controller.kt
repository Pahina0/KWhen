package ap.panini.kwhen.common

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.configs.Config
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.daysInMonth
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus

/**
 * Controller parses, merges, and finalizes times based on parsers and mergers given.
 *
 * @property config
 * @constructor Create empty Controller
 */
internal abstract class Controller(open val config: Config) {
    internal abstract val parsers: List<Parser>
    internal abstract val mergers: List<Merger>


    private fun String.lowercaseLengthPreserving(): String =
        CharArray(length) { this[it].lowercaseChar() }.concatToString()

    internal fun parse(input: String): List<DateTime> {
        val inputLc = input.lowercaseLengthPreserving()
        val parsed = mutableListOf<DateTime>()
        val claimed = mutableListOf<IntRange>()

        parsers.forEach {
            var index = 0

            while (index < inputLc.length) {
                val match = it.pattern.find(inputLc, index) ?: break

                val matchPared = try {
                    it.onMatch(match)
                } catch (_: NotARealDate) {
                    claimed += match.range
                    null
                } catch (_: Exception) {
                    null
                }
                if (matchPared == null) {
                    // a rejected match must not hide a shorter one starting inside it ("06 11" in "12/06 11:33 am")
                    index = match.range.first + 1
                    continue
                }
                index = match.range.last + 1
                parsed += matchPared.copy(text = match.value, range = match.range)
            }
        }

        val kept = parsed.filter { t -> claimed.none { t.range.first >= it.first && t.range.last <= it.last } }
        return mergeRange(kept.sorted())
    }

    private fun mergeRange(parsed: List<DateTime>): List<DateTime> {
        val ret = mutableListOf<DateTime>()
        parsed.forEach { date ->
            if (ret.isNotEmpty() && date.range.last <= ret.last().range.last) return@forEach

            ret += date
        }

        return ret
    }

    /** How many times one parse may split into alternative readings of overlapping tokens. */
    private class SplitBudget(var remaining: Int)

    internal fun merge(input: String, parsed: List<DateTime>): List<List<DateTime>> =
        merge(input, parsed, SplitBudget(MAX_SPLITS))

    private fun merge(input: String, parsed: List<DateTime>, budget: SplitBudget): List<List<DateTime>> {
        var processed = parsed.toMutableList()

        // tries to use every merger to merge 2 date times together
        for (merger in mergers) {
            val toProcess = processed
            processed = mutableListOf()

            // merges using current and next node
            var i = 0
            while (i < toProcess.size) {
                val left = toProcess[i]
                val right = toProcess.getOrNull(i + 1)
                val prevIndex = toProcess.getOrNull(i - 1)?.range?.last ?: -1

                // prevent out of bounds
                if (
                    prevIndex + 1 > left.range.first ||
                    left.range.last + 1 > (right?.range?.first ?: input.length)
                ) {
                    if (right == null) {
                        // this shouldn't happen?
                        ++i
                        processed += left
                        continue
                    }

                    // two tokens overlap: read the text both ways, until the budget runs out; after that, keep the
                    // earlier token, so a long run of overlaps costs linear time instead of doubling per overlap
                    val r = toProcess.toMutableList().apply { removeAt(i + 1) }
                    if (budget.remaining <= 0) return merge(input, r, budget)
                    budget.remaining--
                    val l = toProcess.toMutableList().apply { removeAt(i) }
                    return merge(input, r, budget) + merge(input, l, budget)
                }

                val prefix =
                    merger.prefixPattern.find(
                        input.substring(prevIndex + 1 until left.range.first).lowercaseLengthPreserving()
                    )

                val between = merger.betweenPattern.find(
                    input.substring(
                        left.range.last + 1 until (right?.range?.first ?: input.length)
                    ).lowercaseLengthPreserving()
                )


                // increment to the next merge
                ++i

                // sees if is possible to merge given data
                var merged = try {
                    merger.onMatch(left, right, prefix, between)?.copy(range = left.range)
                } catch (_: Exception) {
                    null
                }

                if (merged == null) {
                    processed += left
                    continue
                }

                if (merger.mergePrefixWithLeft && prefix != null) {
                    val range = merged.range.first - prefix.value.length..merged.range.last
                    merged = merged.copy(
                        range = range, text = input.substring(range)
                    )
                }

                if (merger.mergeRightWithLeft == Merger.BetweenMergeOption.PREFIX_MERGE && between != null && right != null) {
                    val range = merged.range.first until right.range.first
                    merged = merged.copy(
                        range = range, text = input.substring(range)
                    )
                }

                if (merger.mergeRightWithLeft == Merger.BetweenMergeOption.FULL_MERGE && between != null && right != null) {
                    val range = merged.range.first..right.range.last
                    merged = merged.copy(
                        range = range, text = input.substring(range)
                    )
                    toProcess.removeAt(i--)
                    toProcess[i] = merged
                } else {
                    processed += merged
                }

            }
        }

        return listOf(processed)
    }

    /**
     * The only things that should join are those with the same tags
     * */
    internal fun finalize(times: List<List<DateTime>>): List<ParsedDraft> {
        val allRet = mutableListOf<Set<ParsedDraft>>()

        for (curTimes in times) {
            val ret = mutableListOf<ParsedDraft>()

            // "the 31st" in a 30-day month that no month word fixed up, and that doesn't recur, names no real date,
            // unless the next month's will do
            for (date in curTimes.filter {
                val nextMonthWillDo = config.preferFuture && TimeUnit.MONTH !in it.tagsTimeStart && !it.noSuchDate
                it.points != 0 && !(it.dayNeedsMonth && it.repeatTag == null && !nextMonthWillDo)
            }) {
                // random numbers or unmerged general time words with no tags
                if (date.tagsTimeStart.isEmpty() && date.tagsTimeEnd.isEmpty() && date.tagsDayOfWeek.isEmpty() && date.repeatTag == null && (date.generalTimeTag != null || date.generalNumber != null)) continue

                if (ret.isNotEmpty() && date.range.first <= ret.last().range.last + 1) {
                    val mergeTo = ret.removeAt(ret.size - 1)


                    val st = starts(date)


                    // merges the tags, such as if one has hour/minute and the other doesn't
                    var mergedStartTime = mergeTo.startTime
                    for (tag in date.tagsTimeStart) {
                        if (tag !in mergeTo.tagsTimeStart) {
                            mergedStartTime = mergedStartTime.map {
                                when (tag) {
                                    TimeUnit.SECOND -> it.copy(second = date.startTime.second)
                                    TimeUnit.MINUTE -> it.copy(minute = date.startTime.minute)
                                    TimeUnit.HOUR -> it.copy(
                                        hour = date.startTime.hour,
                                        // as in mergeTime: a minute nobody wrote comes with the hour
                                        minute = date.startTime.minute.takeIf { TimeUnit.MINUTE !in mergeTo.tagsTimeStart },
                                    )
                                    TimeUnit.DAY -> it.copy(dayOfMonth = date.startTime.day)
                                    TimeUnit.WEEK -> { it }
                                    TimeUnit.MONTH -> it.copy(monthNumber = date.startTime.month.number)
                                    TimeUnit.YEAR -> it.copy(year = date.startTime.year)
                                }
                            }
                        }
                    }

                    ret += mergeTo.copy(
                        range = mergeTo.range.first..date.range.last,
                        text = mergeTo.text + date.text.substring(mergeTo.range.last - date.range.first + 1),
                        startTime = st + mergedStartTime,
                        endTime = mergeTo.endTime ?: date.endTime,
                        tagsTimeStart = date.tagsTimeStart + mergeTo.tagsTimeStart,
                        tagsTimeEnd = mergeTo.tagsTimeEnd + date.tagsTimeEnd,
                        pinnedDates = mergeTo.pinnedDates + date.pinnedDates(st),
                        windows = mergeTo.windows + date.windows(st),
                        movingFields = mergeTo.movingFields + date.movingFields(),
                        duration = if (mergeTo.endTime != null) mergeTo.duration else date.duration,
                        endDateFromClock = if (mergeTo.endTime != null) mergeTo.endDateFromClock else date.endDateFromClock,
                    )

                } else {
                    val whole = date.repeatTag?.unPartial(date.repeatOften ?: 0.0)
                    val st = starts(date)
                    var et = date.endTime
                    if (et != null && st.isNotEmpty() && st.first() >= et) {
                        if (TimeUnit.WEEK in date.tagsTimeEnd) {
                            val nextStart = st.first().copy(date = st.first().date.plus(1, kotlinx.datetime.DateTimeUnit.DAY))
                            val resolvedEndDateTime = ap.panini.kwhen.util.resolveDayOfWeek(nextStart, et.dayOfWeek)
                            et = et.copy(date = resolvedEndDateTime.date)
                        } else if (date.tagsTimeEnd.none { it in dateFields }) {
                            // A clock end ("to 5pm") was worked out on the reference date, before the weekday moved
                            // the start ("on tuesday from 9am"): move the end by the same number of days.
                            val shift = date.startTime.date.daysUntil(st.first().date)
                            et = et.copy(date = et.date.plus(shift, DateTimeUnit.DAY))
                        }
                    }
                    ret += ParsedDraft(
                        date.text,
                        date.range,
                        st,
                        et,
                        date.tagsTimeStart,
                        date.tagsTimeEnd,
                        whole?.first,
                        whole?.second,
                        date.pinnedDates(st),
                        date.duration,
                        date.endDateFromClock,
                        date.windows(st),
                        date.movingFields())
                }
            }
            val referenceDate = config.now().date
            allRet += ret
                .map { if (config.preferFuture) it.preferringFuture(config) else it }
                .map { it.withEndAfterStart(referenceDate) }
                .toSet()
        }
        return allRet.reduce { l, r -> l union r }.sortedBy { it.range.first }
    }

    private fun DateTime.pinnedDates(starts: List<LocalDateTime>): Set<LocalDate> =
        if (pinned) starts.map { it.date }.toSet() else emptySet()

    private fun DateTime.windows(starts: List<LocalDateTime>): Map<LocalDate, TimeUnit> =
        if (within != null) starts.associate { it.date to within } else emptyMap()

    /** The start fields without the unit of "this week", which limits a move rather than naming a date to move to. */
    private fun DateTime.movingFields(): Set<TimeUnit> = when {
        within == null -> tagsTimeStart
        within == TimeUnit.WEEK && tagsDayOfWeek.isNotEmpty() -> tagsTimeStart
        else -> tagsTimeStart - within
    }

    private companion object {
        const val MAX_SPLITS = 6

        /** Enough for every weekday to fall on any day of the month: a 29th, 30th or 31st can take 20 months. */
        const val MONTHS_TO_SEARCH = 24
    }

    /** End fields that pin an end to a particular date rather than just a time of day. */
    private val dateFields = setOf(TimeUnit.DAY, TimeUnit.WEEK, TimeUnit.MONTH, TimeUnit.YEAR)

    private fun dayOfWeek(start: LocalDateTime, day: DayOfWeek): LocalDateTime =
        ap.panini.kwhen.util.resolveDayOfWeek(start, day)

    /** When [date] starts: once for each weekday it names, if it names any. */
    private fun starts(date: DateTime): List<LocalDateTime> {
        if (date.tagsDayOfWeek.isEmpty()) return listOf(date.startTime)

        val fields = date.movingFields()
        val dayWritten = TimeUnit.DAY in fields && TimeUnit.MONTH !in fields && TimeUnit.YEAR !in fields &&
            !date.pinned && !date.startDateFromClock
        return date.tagsDayOfWeek.map {
            val both = if (config.preferFuture && dayWritten) nextWeekdayOnDay(date.startTime, it) else null
            both?.takeIf { b -> date.within == null || sameUnit(b.date, config.now().date, date.within) }
                ?: dayOfWeek(date.startTime, it)
        }
    }

    /** The first [weekday] from now on that is also the day of the month of [start]: "friday the 13th". */
    private fun nextWeekdayOnDay(start: LocalDateTime, weekday: DayOfWeek): LocalDateTime? {
        val now = config.nowZeroed()
        return (0..MONTHS_TO_SEARCH).asSequence()
            .map { start.copy(date = LocalDate(now.year, now.month, 1).plus(it, DateTimeUnit.MONTH)) }
            .filter { start.day <= daysInMonth(it.year, it.month.number) }
            .map { it.copy(dayOfMonth = start.day) }
            .firstOrNull { it.dayOfWeek == weekday && it >= now }
    }

}
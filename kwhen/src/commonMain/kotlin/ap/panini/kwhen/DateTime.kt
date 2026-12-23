package ap.panini.kwhen

import ap.panini.kwhen.configs.Config
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.daysInMonth
import ap.panini.kwhen.util.getDateTimeWithGeneral
import ap.panini.kwhen.util.mergeTime
import ap.panini.kwhen.util.nextClockReading
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.number
import kotlinx.datetime.plus


/**
 * The result of the parsed string
 * */
internal data class DateTime(
    val text: String,
    val range: IntRange,

    val startTime: LocalDateTime,

    val endTime: LocalDateTime?,

    val tagsDayOfWeek: Set<DayOfWeek>,
    val tagsTimeStart: Set<TimeUnit>,
    val tagsTimeEnd: Set<TimeUnit>,

    val repeatTag: TimeUnit?,
    val repeatOften: Double?,

    val generalTimeTag: TimeUnit?,
    val generalNumber: Double?,

    val points: Int,

    /** A day of the month ("the 31st") that the reference month lacks; it needs a month word to mean a date. */
    val dayNeedsMonth: Boolean = false,

    /** The text gives that day a month that lacks it ("until june the 31st"), so no other month will do. */
    val noSuchDate: Boolean = false,

    /** The end is a bare hour on a 12-hour dial ("to 5"): it is the first such reading after the start. */
    val endOnDial: Boolean = false,

    /** The date is relative to now ("yesterday", "this morning"), so it stays put even if it has passed. */
    val pinned: Boolean = false,

    /** "this week", "this month" or "this year" was said: the date may move, but not out of that unit. */
    val within: TimeUnit? = null,

    /** How long the expression lasts, if its end was given that way ("for 2 hours"). */
    val duration: Pair<Double, TimeUnit>? = null,

    /** The start's date was not written: its clock time ("3:30") had passed today, so it is tomorrow's. */
    val startDateFromClock: Boolean = false,

    /** Like [startDateFromClock], for the end. */
    val endDateFromClock: Boolean = false,
) : Comparable<DateTime> {


    override fun compareTo(other: DateTime): Int = compareValuesBy(
        this, other,
        { it.range.first },
        { it.range.first - it.range.last },
        { -(it.points + it.tagsTimeStart.size + it.tagsTimeEnd.size) }
    )


    /**
     * Merge
     *
     * @param other
     * @param pureMerge takes the other time and combines all values blindly if true
     * @return
     */
    fun merge(other: DateTime, config: Config, pureMerge: Boolean = false): DateTime {
        if (generalNumber != null && generalTimeTag != null && !pureMerge) {
            return merge(other, config, true).let {
                val base = if (other.tagsDayOfWeek.isNotEmpty()) {
                    ap.panini.kwhen.util.resolveDayOfWeek(
                        other.startTime,
                        other.tagsDayOfWeek.first()
                    )
                } else it.startTime

                if (endTime != null) {
                    val isTimeDuration = generalTimeTag in setOf(TimeUnit.HOUR, TimeUnit.MINUTE, TimeUnit.SECOND)
                    val hasExplicitUnit = if (isTimeDuration) {
                        TimeUnit.HOUR in other.tagsTimeStart
                    } else {
                        other.tagsTimeStart.any { it.ordinal >= TimeUnit.DAY.ordinal } || other.tagsDayOfWeek.isNotEmpty()
                    }

                    it.copy(
                        endTime = getDateTimeWithGeneral(
                            generalNumber,
                            generalTimeTag,
                            base,
                            config
                        ),
                        tagsTimeEnd = it.tagsTimeEnd + generalTimeTag,
                        generalNumber = if (hasExplicitUnit) null else generalNumber,
                        generalTimeTag = if (hasExplicitUnit) null else generalTimeTag
                    )
                } else {
                    it.copy(
                        startTime = getDateTimeWithGeneral(
                            generalNumber,
                            generalTimeTag,
                            base,
                            config
                        ),
                        tagsTimeStart = it.tagsTimeStart + generalTimeTag + (if (other.tagsDayOfWeek.isNotEmpty()) setOf(TimeUnit.DAY) else emptySet()),
                        tagsDayOfWeek = if (other.tagsDayOfWeek.isNotEmpty()) emptySet() else it.tagsDayOfWeek,
                        generalNumber = null,
                        generalTimeTag = null
                    )
                }
            }
        }

        if (other.generalNumber != null && other.generalTimeTag != null && other.endTime != null && !pureMerge) {
            val res = merge(other, config, true)
            val base = if (tagsDayOfWeek.isNotEmpty()) {
                ap.panini.kwhen.util.resolveDayOfWeek(
                    startTime,
                    tagsDayOfWeek.first()
                )
            } else res.startTime

            val isTimeDuration = other.generalTimeTag in setOf(TimeUnit.HOUR, TimeUnit.MINUTE, TimeUnit.SECOND)
            val hasExplicitUnit = if (isTimeDuration) {
                TimeUnit.HOUR in tagsTimeStart
            } else {
                tagsTimeStart.any { it.ordinal >= TimeUnit.DAY.ordinal } || tagsDayOfWeek.isNotEmpty()
            }

            return res.copy(
                endTime = getDateTimeWithGeneral(
                    other.generalNumber,
                    other.generalTimeTag,
                    base,
                    config
                ),
                tagsTimeEnd = res.tagsTimeEnd + other.generalTimeTag,
                generalNumber = if (hasExplicitUnit) null else other.generalNumber,
                generalTimeTag = if (hasExplicitUnit) null else other.generalTimeTag
            )
        }


        val thisIsDateOnly = TimeUnit.HOUR !in tagsTimeStart && tagsTimeStart.any { it.ordinal >= TimeUnit.DAY.ordinal }
        val otherIsDateOnly = TimeUnit.HOUR !in other.tagsTimeStart && other.tagsTimeStart.any { it.ordinal >= TimeUnit.DAY.ordinal }
        val thisIsTime = TimeUnit.HOUR in tagsTimeStart && tagsDayOfWeek.isEmpty()
        val otherIsTime = TimeUnit.HOUR in other.tagsTimeStart && other.tagsDayOfWeek.isEmpty()

        val leftHasMinute = TimeUnit.MINUTE in tagsTimeStart
        val rightHasMinute = TimeUnit.MINUTE in other.tagsTimeStart
        val oneIsSpecificTimeAndOtherIsVague = (leftHasMinute && !rightHasMinute && TimeUnit.HOUR in other.tagsTimeStart) ||
                (rightHasMinute && !leftHasMinute && TimeUnit.HOUR in tagsTimeStart)

        val mergedStartTime: LocalDateTime
        val mergedTagsTimeStart: Set<TimeUnit>

        if (oneIsSpecificTimeAndOtherIsVague && !pureMerge) {
            val (specific, vague) = if (leftHasMinute) this to other else other to this
            var specificHour = specific.startTime.hour
            val vagueHour = vague.startTime.hour
            if (vagueHour >= 12 && specificHour in 1..11) {
                specificHour += 12
            } else if (vagueHour < 12 && specificHour in 13..23) {
                specificHour -= 12
            }
            val resolvedTime = specific.startTime.copy(hour = specificHour)
            val dateTagsFromSpecific = specific.tagsTimeStart.filter { it.ordinal >= TimeUnit.DAY.ordinal }.toSet()
            val dateTagsFromVague = vague.tagsTimeStart.filter { it.ordinal >= TimeUnit.DAY.ordinal }.toSet()
            val allDateTags = dateTagsFromSpecific + dateTagsFromVague
            val baseDate = if (dateTagsFromSpecific.isNotEmpty()) specific.startTime else vague.startTime

            mergedStartTime = baseDate.mergeTime(resolvedTime, setOf(TimeUnit.HOUR, TimeUnit.MINUTE))
            mergedTagsTimeStart = tagsTimeStart + other.tagsTimeStart + setOf(TimeUnit.HOUR, TimeUnit.MINUTE) + allDateTags
        } else if (thisIsDateOnly && otherIsTime && !pureMerge) {
            val otherTimeTags = other.tagsTimeStart.filter { it.ordinal <= TimeUnit.HOUR.ordinal }.toSet()
            mergedStartTime = startTime.mergeTime(other.startTime, otherTimeTags)
            mergedTagsTimeStart = tagsTimeStart + otherTimeTags
        } else if (thisIsTime && otherIsDateOnly && !pureMerge) {
            val thisTimeTags = tagsTimeStart.filter { it.ordinal <= TimeUnit.HOUR.ordinal }.toSet()
            // "7am on the 31st" in a 30-day month: the day is already placed in a month that has it, so keep that month
            val base = if (other.dayNeedsMonth) other.startTime else config.nowZeroed()
            mergedStartTime = base.mergeTime(startTime, thisTimeTags).mergeTime(other.startTime, other.tagsTimeStart)
            mergedTagsTimeStart = thisTimeTags + other.tagsTimeStart
        } else {
            // "monthly on the 31st" in a 30-day month: as above, unless this side names the month itself
            val base = if (other.dayNeedsMonth && TimeUnit.MONTH !in tagsTimeStart) {
                startTime.copy(year = other.startTime.year, monthNumber = other.startTime.month.number)
            } else {
                startTime
            }
            mergedStartTime = base.mergeTime(other.startTime, other.tagsTimeStart)
            mergedTagsTimeStart = tagsTimeStart + other.tagsTimeStart
        }

        var finalEndTime = endTime?.mergeTime(other.endTime, other.tagsTimeEnd) ?: other.endTime
        if (finalEndTime != null && mergedStartTime > finalEndTime && !pureMerge) {
            if (other.tagsTimeEnd.isNotEmpty() && other.tagsTimeEnd.all { it.ordinal <= TimeUnit.HOUR.ordinal }) {
                var newEndDate = mergedStartTime.date
                if (finalEndTime.time < mergedStartTime.time) {
                    newEndDate = newEndDate.plus(1, kotlinx.datetime.DateTimeUnit.DAY)
                }
                finalEndTime = finalEndTime.copy(date = newEndDate)
            }
        }

        val onDial = endOnDial || other.endOnDial
        if (onDial && finalEndTime != null && !pureMerge && TimeUnit.HOUR in mergedTagsTimeStart) {
            finalEndTime = nextClockReading(mergedStartTime, finalEndTime.hour, finalEndTime.minute, dial = true)
        }

        // a day the reference month lacks is fine once a month word gives it a month that has it
        val flagged = listOf(this, other).firstOrNull { it.dayNeedsMonth }
        val needsMonth = flagged != null &&
            (TimeUnit.MONTH !in mergedTagsTimeStart || mergedStartTime.day != flagged.startTime.day)

        // "until june" + "the 31st"
        val bareEndMonth = endTime?.takeIf { TimeUnit.MONTH in tagsTimeEnd && TimeUnit.DAY !in tagsTimeEnd && tagsTimeStart.isEmpty() }
        val endMonthTooShort = other.dayNeedsMonth && bareEndMonth != null &&
            other.startTime.day > daysInMonth(bareEndMonth.year, bareEndMonth.month.number)

        val dates = listOf(this, other).filter { TimeUnit.DAY in it.tagsTimeStart }
        val clockStart = dates.isNotEmpty() && dates.all { it.startDateFromClock }

        // a date that either end names outweighs one that only came from a clock time
        val ends = listOf(this, other)
        val clockEnd = ends.any { it.endDateFromClock } &&
            ends.none { !it.endDateFromClock && it.tagsTimeEnd.any { tag -> tag >= TimeUnit.DAY } }

        return copy(
            dayNeedsMonth = needsMonth,
            noSuchDate = noSuchDate || other.noSuchDate || endMonthTooShort,
            startDateFromClock = clockStart,
            endDateFromClock = clockEnd,
            endOnDial = onDial,
            pinned = pinned || other.pinned,
            within = listOfNotNull(within, other.within).minOrNull(),
            duration = durationWith(other) ?: other.durationWith(this),
            startTime = mergedStartTime,
            endTime = finalEndTime,
            tagsDayOfWeek = tagsDayOfWeek + other.tagsDayOfWeek,
            tagsTimeStart = mergedTagsTimeStart,
            tagsTimeEnd = tagsTimeEnd + other.tagsTimeEnd,
            repeatTag = repeatTag ?: other.repeatTag,
            repeatOften = repeatOften ?: other.repeatOften,
            generalTimeTag = generalTimeTag ?: other.generalTimeTag,
            generalNumber = generalNumber ?: other.generalNumber,
            points = points + other.points
        )
    }

    /**
     * [duration], unless [other] gives an end that replaces it. An end that is only a time of day still goes with a
     * number of days ("for 2 days until 5pm"), but not with hours, and one that names a date leaves nothing to count.
     */
    private fun durationWith(other: DateTime): Pair<Double, TimeUnit>? {
        val replaced = duration != null && other.endTime != null && other.duration == null &&
            (duration.second < TimeUnit.DAY || other.tagsTimeEnd.any { it >= TimeUnit.DAY })
        return if (replaced) null else duration
    }

}


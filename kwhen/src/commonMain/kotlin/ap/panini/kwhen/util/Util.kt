package ap.panini.kwhen.util

import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.configs.Config
import kotlinx.datetime.DateTimePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Match any takes a list and turns it into a regex that matches any item in that list
 *
 * @param T the tpe of list
 * @return a regex string that matches any value in the list
 */
internal fun <T> Collection<T>.matchAny(): Regex =
    map { it.toString() }
        .sortedByDescending { it.length }
        .joinToString("|")
        .replace(".", "\\.")
        .toRegex()

internal fun resolveDayOfWeek(start: LocalDateTime, day: kotlinx.datetime.DayOfWeek): LocalDateTime {
    var curDate = start.date
    repeat(7) {
        if (curDate.dayOfWeek == day) return start.copy(date = curDate)
        curDate = curDate.plus(1, kotlinx.datetime.DateTimeUnit.DAY)
    }
    return start.copy(date = curDate)
}

/** Days in [month] of [year] (proleptic Gregorian). */
internal fun daysInMonth(year: Int, month: Int): Int = when (month) {
    2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/**
 * The first moment strictly after [after] whose clock reads [hour]:[minute].
 *
 * On a 12-hour dial ([dial]) the hour names a position on the dial, so 5 matches both 05:00 and 17:00, and 12
 * matches both 00:00 and 12:00. Otherwise the hour is a 24-hour reading (24 meaning 0) and comes round once a day.
 */
internal fun nextClockReading(after: LocalDateTime, hour: Int, minute: Int, dial: Boolean): LocalDateTime {
    val hours = if (dial) listOf(hour % 12, hour % 12 + 12) else listOf(hour % 24)
    return (0..1).flatMap { offset ->
        val date = after.date.plus(offset, kotlinx.datetime.DateTimeUnit.DAY)
        hours.map { LocalDateTime(date, LocalTime(it, minute)) }
    }.filter { it > after }.min()
}

/** The calendar fields of [moved] that differ from [reference]: a clock time that rolled into tomorrow names the day. */
internal fun calendarFieldsMoved(reference: LocalDateTime, moved: LocalDateTime): Set<TimeUnit> = buildSet {
    if (moved.date != reference.date) add(TimeUnit.DAY)
    if (moved.month != reference.month) add(TimeUnit.MONTH)
    if (moved.year != reference.year) add(TimeUnit.YEAR)
}

internal val between31 = "(?<!\\d)(?:0?[1-9]|[12][0-9]|3[01])(?!\\d)".toRegex()

/**
 * Copies a local date time with modified values
 * values can flow over to the next
 *
 * @param year
 * @param monthNumber
 * @param dayOfMonth
 * @param hour
 * @param minute
 * @param second
 * @return The copied date time with the given modifications
 */
@OptIn(ExperimentalTime::class)
internal fun LocalDateTime.copy(
    year: Int? = null,
    monthNumber: Int? = null,
    dayOfMonth: Int? = null,
    hour: Int? = null,
    minute: Int? = null,
    second: Int? = null,
): LocalDateTime {

    val mSec = second ?: this.second

    val mMinute = minute ?: this.minute

    val mHour = hour ?: this.hour

    val mYear = year ?: this.year

    val mMonthNumber = monthNumber ?: month.number

    val targetMonth = if (monthNumber == null) month.number else ((monthNumber - 1) % 12 + 1)
    val targetYear = mYear + (mMonthNumber - 1) / 12

    val maxDays = when (targetMonth) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (targetYear % 4 == 0 && (targetYear % 100 != 0 || targetYear % 400 == 0)) 29 else 28
        else -> 31
    }

    val targetDay = if (dayOfMonth != null) dayOfMonth else minOf(this.day, maxDays)
    val mDayOfMonth = targetDay - 1

    // gets the month and year info
    var inst = LocalDateTime(
        targetYear,
        targetMonth,
        1, // month can't be 0
        0,
        0,
        0,
    ).toInstant(TimeZone.UTC)


    // adds month days years ect.
    inst = inst.plus(mDayOfMonth.days)
    inst = inst.plus(mHour.hours)
    inst = inst.plus(mMinute.minutes)
    inst = inst.plus(mSec.seconds)

    return inst.toLocalDateTime(TimeZone.UTC)

}

/**
 * Copies a date time with only a local date and local time
 *
 * @param date
 * @param time
 * @return The copied date time with given modifications
 */
internal fun LocalDateTime.copy(
    date: LocalDate? = null, time: LocalTime? = null
): LocalDateTime = LocalDateTime(
    date ?: this.date,
    time ?: this.time
)


/**
 * Merge time merges two times together by time units
 *
 * @param other the other time to merge into
 * @param tags any types of tags you want one to merge into the other for
 * @return a merged date time with merged tags
 */
internal fun LocalDateTime.mergeTime(
    other: LocalDateTime?,
    tags: Set<TimeUnit>
): LocalDateTime {
    if (other == null) return this

    var y: Int? = null
    var m: Int? = null
    var d: Int? = null
    var hr: Int? = null
    var min: Int? = null
    var sec: Int? = null

    if (TimeUnit.YEAR in tags) y = other.year
    if (TimeUnit.MONTH in tags) m = other.month.number
    if (TimeUnit.DAY in tags) d = other.day
    if (TimeUnit.HOUR in tags) hr = other.hour
    // an hour without a written minute ("morning") brings its own minute, not the one this time had
    if (TimeUnit.MINUTE in tags || TimeUnit.HOUR in tags) min = other.minute
    if (TimeUnit.SECOND in tags) sec = other.second

    return copy(
        year = y,
        monthNumber = m,
        dayOfMonth = d,
        hour = hr,
        minute = min,
        second = sec
    )
}

/**
 * Get date time with general finds a date that would represent a number and a time unit
 * ex: 3 and hour increases the time relative to by 3 hours
 *
 * @param generalNumber the general number you want to use
 * @param generalTag what time unit you want your general number to change
 * @param relativeTo what time your general number and tag should be based off of
 * @return a time that got changed number and tags off from relative time
 */
internal fun getDateTimeWithGeneral(
    generalNumber: Double,
    generalTag: TimeUnit,
    relativeTo: LocalDateTime?,
    config: Config
): LocalDateTime {
    // decimal is a whole number
    if (generalNumber.rem(1).equals(0.0)) {
        return getDateTimeWithGeneral(generalNumber.toInt(), generalTag, relativeTo, config)
    }

    // finds a whole number time using a partial time
    val (tag, num) = generalTag.partial(generalNumber)

    return getDateTimeWithGeneral(num, tag, relativeTo, config)
}

/**
 * Get date time with general finds the date time based off a general number but only takes in an int
 *
 * @param generalNumber
 * @param generalTag
 * @param relativeTo
 * @return
 */
@OptIn(ExperimentalTime::class)
private fun getDateTimeWithGeneral(
    generalNumber: Int,
    generalTag: TimeUnit,
    relativeTo: LocalDateTime?,
    config: Config
): LocalDateTime {

    val now = config.nowZeroed()

    if (relativeTo == null) {
        return when (generalTag) {
            TimeUnit.SECOND -> now.copy(second = generalNumber)
            TimeUnit.MINUTE -> now.copy(minute = generalNumber)
            TimeUnit.HOUR -> now.copy(hour = generalNumber)
            TimeUnit.DAY -> now.copy(dayOfMonth = generalNumber)
            TimeUnit.MONTH -> now.copy(monthNumber = generalNumber)
            TimeUnit.YEAR -> now.copy(year = generalNumber)
            TimeUnit.WEEK -> now
        }
    }



    return relativeTo
        .toInstant(config.timeZone, TransitionHandler.USE_OFFSET_BEFORE)
        .plus(
            DateTimePeriod(
                seconds = if (generalTag == TimeUnit.SECOND) generalNumber else 0,
                minutes = if (generalTag == TimeUnit.MINUTE) generalNumber else 0,
                hours = if (generalTag == TimeUnit.HOUR) generalNumber else 0,
                days = if (generalTag == TimeUnit.DAY) generalNumber else if (generalTag == TimeUnit.WEEK) 7 * generalNumber else 0,
                months = if (generalTag == TimeUnit.MONTH) generalNumber else 0,
                years = if (generalTag == TimeUnit.YEAR) generalNumber else 0,
            ),
            config.timeZone
        )
        .toLocalDateTime(config.timeZone)

}

internal fun Set<TimeUnit>.getRepeatTime(): TimeUnit? {
    if (contains(TimeUnit.YEAR)) return null // every 1989 won't make sense
    if (contains(TimeUnit.MONTH)) return TimeUnit.YEAR // every april -> repeat once a year
    if (contains(TimeUnit.WEEK)) return TimeUnit.WEEK // every monday -> repeat once a week
    if (contains(TimeUnit.DAY)) return TimeUnit.MONTH // every 5th -> repeat once a month
    if (contains(TimeUnit.HOUR)) return TimeUnit.DAY // every 3am -> repeat once a day
    if (contains(TimeUnit.MINUTE)) return TimeUnit.HOUR // every :03 -> repeat once an hour
    if (contains(TimeUnit.SECOND)) return TimeUnit.MINUTE // every :--:03 -> repeat once an minute

    return null
}
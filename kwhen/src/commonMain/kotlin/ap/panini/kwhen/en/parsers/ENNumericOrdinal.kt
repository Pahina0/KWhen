package ap.panini.kwhen.en.parsers

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.parsers.ParserByWord
import ap.panini.kwhen.configs.ENConfig
import ap.panini.kwhen.en.ordinal
import ap.panini.kwhen.util.between31
import ap.panini.kwhen.util.calendarFieldsMoved
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.daysInMonth
import ap.panini.kwhen.util.nextClockReading
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import ap.panini.kwhen.util.matchAny
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.number
import kotlinx.datetime.plus

/**
 * En numeric ordinal finds time units that only have numbers in them
 * ex:
 * 12th
 * 3:05 am
 *
 * @property config
 * @constructor Create empty E n numeric ordinal
 */
internal class ENNumericOrdinal(override val config: ENConfig) : ParserByWord(config) {
    override val patternKey: String
        get() = "ENNumericOrdinal"

    override val matchPattern: Regex
        get() = "($between31|(?<!\\d)00?(?!\\d))(?:(th|st|rd|nd)|(?:\\s*(:)\\s*(\\d{1,2}))?(?:\\s*([ap](?:\\.m\\.|m)))?)|((?:(?<=\\bthe\\s{1,5})second|${(ordinal.keys - "second").matchAny()}))".toRegex()

    override fun onMatch(match: MatchResult): DateTime? {
        var date = config.getDateTime()


        val amPm: String? = match.groupValues[5].let {
            if (it.isBlank()) null
            else it.replace(".", "")
        }

        val hasColon = match.groupValues[3].isNotBlank()

        val timeHour = match.groupValues[1].lowercase()
        val isOrdinal = match.groupValues[2].isNotBlank()
        val minute = match.groupValues[4].lowercase()
        val timeOrdinal = match.groupValues[6].lowercase()

        date = if (timeOrdinal.isNotBlank() || isOrdinal) { // a day of the month: "on the 3rd", "the fourth"
            val dayOfMonth = (if (timeOrdinal.isNotBlank()) ordinal[timeOrdinal] else timeHour.toIntOrNull())
                ?: return null
            if (dayOfMonth !in 1..31) return null
            dayOfMonthToken(date, dayOfMonth)
        } else {

            val hour = timeHour.toIntOrNull() ?: return null

            // above or equals to 24 hrs
            if (hour >= 24) return null // 13:24am doesn't make sense
            if (amPm == null && !hasColon) return null // remove just numbers
            if (amPm != null && hour !in 1..12) return null

            val min = if (minute.isBlank()) 0 else minute.toIntOrNull() ?: return null
            if (min >= 60) return null

            val now = date.startTime
            val start = when (amPm) {
                "am" -> now.copy(hour = if (hour == 12) 0 else hour, minute = min)
                "pm" -> now.copy(hour = if (hour == 12) 12 else hour + 12, minute = min)
                // no am/pm: the next time the clock shows this, on a 12-hour dial unless the hour only exists on a
                // 24-hour clock (0, 13-23) or the config reads hours as 24-hour
                else -> nextClockReading(now, hour, min, dial = !config.use24 && hour in 1..12)
            }

            return date.copy(
                startTime = start,
                tagsTimeStart = date.tagsTimeStart + TimeUnit.HOUR + TimeUnit.MINUTE + calendarFieldsMoved(now, start),
                startDateFromClock = start.date != now.date,
            )
        }

        return date
    }

    /**
     * "the [day]" in the reference month. A day that month lacks ("the 31st" in June) is placed in the next month
     * that has it and marked, so that it only survives if a month word or a recurrence comes along.
     */
    private fun dayOfMonthToken(date: DateTime, day: Int): DateTime {
        val now = date.startTime
        if (day <= daysInMonth(now.year, now.month.number)) {
            return date.copy(startTime = now.copy(dayOfMonth = day), tagsTimeStart = date.tagsTimeStart + TimeUnit.DAY)
        }
        var first = LocalDate(now.year, now.month, 1)
        do first = first.plus(1, DateTimeUnit.MONTH) while (day > daysInMonth(first.year, first.month.number))
        return date.copy(
            startTime = LocalDateTime(LocalDate(first.year, first.month, day), now.time),
            tagsTimeStart = date.tagsTimeStart + TimeUnit.DAY,
            dayNeedsMonth = true,
        )
    }
}

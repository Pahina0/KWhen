package ap.panini.kwhen.testing

import ap.panini.kwhen.TimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.number
import kotlin.random.Random

internal fun <T> Random.pick(items: List<T>): T = items[nextInt(items.size)]

internal val MONTH_NAMES = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
)

/** The short spellings each month accepts, alongside its full name. */
internal val MONTH_SHORT = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

internal fun ordinalSuffix(day: Int): String = when {
    day in 11..13 -> "th"
    day % 10 == 1 -> "st"
    day % 10 == 2 -> "nd"
    day % 10 == 3 -> "rd"
    else -> "th"
}

internal fun Int.pad2(): String = toString().padStart(2, '0')

/** Days in [month] of [year], worked out independently of the library. */
internal fun daysIn(year: Int, month: Int): Int = when (month) {
    2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/** One way of writing a calendar date, with the fields it names. */
internal data class DateFormat(
    val name: String,
    val specifies: Set<TimeUnit>,
    /** True if the text names the day as a number that a European-mode config would read differently. */
    val numeric: Boolean = false,
    val render: (LocalDate, european: Boolean) -> String,
)

private val YMD = setOf(TimeUnit.YEAR, TimeUnit.MONTH, TimeUnit.DAY)
private val MD = setOf(TimeUnit.MONTH, TimeUnit.DAY)

/** Two-digit years the library reads as 1951..2050. */
internal fun twoDigitYearOk(year: Int) = year in 1951..2050

internal val DATE_FORMATS: List<DateFormat> = listOf(
    DateFormat("Month d", MD) { d, _ -> "${MONTH_NAMES[d.month.number - 1]} ${d.day}" },
    DateFormat("Mon dth", MD) { d, _ -> "${MONTH_SHORT[d.month.number - 1]} ${d.day}${ordinalSuffix(d.day)}" },
    DateFormat("dth of Month", MD) { d, _ -> "${d.day}${ordinalSuffix(d.day)} of ${MONTH_NAMES[d.month.number - 1]}" },
    DateFormat("the dth of Month", MD) { d, _ -> "the ${d.day}${ordinalSuffix(d.day)} of ${MONTH_NAMES[d.month.number - 1]}" },
    DateFormat("d Month yyyy", YMD) { d, _ -> "${d.day} ${MONTH_NAMES[d.month.number - 1]} ${d.year}" },
    DateFormat("Month d, yyyy", YMD) { d, _ -> "${MONTH_NAMES[d.month.number - 1]} ${d.day}, ${d.year}" },
    DateFormat("Mon. dth yyyy", YMD) { d, _ -> "${MONTH_SHORT[d.month.number - 1].let { if (it == "may") it else "$it." }} ${d.day}${ordinalSuffix(d.day)} ${d.year}" },
    DateFormat("mm/dd", MD, numeric = true) { d, eu ->
        if (eu) "${d.day.pad2()}/${d.month.number.pad2()}" else "${d.month.number.pad2()}/${d.day.pad2()}"
    },
    DateFormat("m/d/yyyy", YMD, numeric = true) { d, eu ->
        if (eu) "${d.day}/${d.month.number}/${d.year}" else "${d.month.number}/${d.day}/${d.year}"
    },
    DateFormat("mm/dd/yy", YMD, numeric = true) { d, eu ->
        val yy = (d.year % 100).pad2()
        if (eu) "${d.day.pad2()}/${d.month.number.pad2()}/$yy" else "${d.month.number.pad2()}/${d.day.pad2()}/$yy"
    },
    DateFormat("m-d-yyyy", YMD, numeric = true) { d, eu ->
        if (eu) "${d.day}-${d.month.number}-${d.year}" else "${d.month.number}-${d.day}-${d.year}"
    },
    DateFormat("yyyy-mm-dd", YMD) { d, _ -> "${d.year}-${d.month.number.pad2()}-${d.day.pad2()}" },
)

/** One way of writing a clock time that is unambiguous (it carries am/pm, or is plainly 24-hour). */
internal data class TimeFormat(val name: String, val render: (LocalTime) -> String)

private fun h12(t: LocalTime) = if (t.hour % 12 == 0) 12 else t.hour % 12

internal val TIME_FORMATS: List<TimeFormat> = listOf(
    TimeFormat("ham") { t -> "${h12(t)}${if (t.hour < 12) "am" else "pm"}" },
    TimeFormat("h:mmam") { t -> "${h12(t)}:${t.minute.pad2()}${if (t.hour < 12) "am" else "pm"}" },
    TimeFormat("h:mm a.m.") { t -> "${h12(t)}:${t.minute.pad2()} ${if (t.hour < 12) "a.m." else "p.m."}" },
    TimeFormat("h:mm PM") { t -> "${h12(t)}:${t.minute.pad2()} ${if (t.hour < 12) "AM" else "PM"}" },
)

/** Words and symbols the fuzzers shuffle together. */
internal val FUZZ_VOCAB = listOf(
    "today", "tmrw", "yesterday", "now", "tonight", "morning", "afternoon", "evening",
    "night", "midnight", "noon", "monday", "tues", "fri", "sun", "jan", "feb.", "july",
    "december", "1st", "2nd", "3rd", "4th", "21st", "22nd", "first", "second", "third",
    "twentieth", "a", "an", "one", "two", "three", "half", "quarter", "second", "seconds",
    "minute", "mins", "hour", "hrs", "day", "days", "week", "wks", "month", "mos", "year",
    "yrs", "hourly", "daily", "weekly", "biweekly", "monthly", "yearly", "every",
    "every other", "recurring", "from", "on", "at", "during", "in", "after", "the", "next",
    "for", "to", "till", "until", "ends", "-", "/", ":", ",", "and", "&", "am", "pm",
    "0", "1", "2", "4", "6", "12", "13", "24", "25", "30", "31", "59", "60", "99", "2025",
    "in 2027", "of", "2027-01-05", "2027-02-30",
)

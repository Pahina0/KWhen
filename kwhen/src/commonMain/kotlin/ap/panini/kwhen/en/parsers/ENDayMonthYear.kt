package ap.panini.kwhen.en.parsers

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.NotARealDate
import ap.panini.kwhen.common.parsers.ParserByWord
import ap.panini.kwhen.configs.ENConfig
import ap.panini.kwhen.en.months
import ap.panini.kwhen.en.ordinal
import ap.panini.kwhen.util.between31
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.daysInMonth
import ap.panini.kwhen.util.matchAny

/**
 * En day month year finds a day, month, year sequence
 * for the brits
 * 4th of july, 95
 * 6 May 2019
 *
 * @property config
 * @constructor Create empty En day month year
 */
internal class ENDayMonthYear(override val config: ENConfig) : ParserByWord(config) {
    override val patternKey: String
        get() = "ENDayMonthYear"

    // @formatter:off
    override val matchPattern: Regex
        get() = (
                    "(" +
                        "$between31(?:th|st|rd|nd)?" + // day
                        "|${ordinal.keys.matchAny()}" +
                    ")" +
                    "(?:\\s+(?:of\\s+)?)" +
                    "(${months.keys.matchAny()})" + // months
                    "(?:(?:,|,?\\s+|of)" +
                        "(\\d{2,4})(?!\\d|\\s*(?::|[ap]\\.?m\\b))" + // year, not the hour of "10:13 am"
                    ")?"
                ).toRegex()
    // @formatter:on

    override fun onMatch(match: MatchResult): DateTime? {
        var date = config.getDateTime()

        // no year
        val year = match.groupValues[3].lowercase()
        if (year.isNotBlank()) {

            // only 2 numbers such as for '90
            date = date.run {
                copy(
                    startTime = if (year.length == 2) { // 19th of aug, 98 -> 1998
                        if (year.toInt() > 50) {
                            startTime.copy(year = 1900 + year.toInt())
                        } else { // 19th of july, 04 -> 2004
                            startTime.copy(year = 2000 + year.toInt())
                        }
                    } else {
                        startTime.copy(year = year.toInt())
                    },

                    tagsTimeStart = date.tagsTimeStart + TimeUnit.YEAR
                )
            }
        }

        val month = months[match.groupValues[2].lowercase()] ?: return null
        val day = match.groupValues[1].lowercase().let { ordinal[it] ?: it.replace("th|st|rd|nd".toRegex(), "").toInt() }
        if (day > daysInMonth(date.startTime.year, month)) throw NotARealDate() // "31 june", "29th of february 2025"
        date = date.run {
            copy(
                startTime = startTime.copy(
                    monthNumber = month,
                    dayOfMonth = day
                ), tagsTimeStart = tagsTimeStart + TimeUnit.DAY + TimeUnit.MONTH
            )
        }



        return date
    }
}
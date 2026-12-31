package ap.panini.kwhen.common.parsers

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.NotARealDate
import ap.panini.kwhen.configs.Config
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.daysInMonth
import kotlinx.datetime.LocalDate

/**
 * Parser iso date finds dates written year first, which read the same in every language
 * 2027-01-05
 * 2027-1-5
 *
 * @property config
 * @constructor Create empty Parser iso date
 */
internal class ParserIsoDate(override val config: Config) : ParserByWord(config) {
    override val patternKey: String
        get() = "ParserIsoDate"

    // not part of a longer number, such as a phone number
    override val matchPattern: Regex
        get() = "(?<![-/.])(\\d{4})-(\\d{1,2})-(\\d{1,2})(?![-/]\\d)".toRegex()

    override fun onMatch(match: MatchResult): DateTime {
        val (year, month, day) = match.destructured.toList().map { it.toInt() }
        if (month !in 1..12 || day !in 1..daysInMonth(year, month)) throw NotARealDate() // "2027-02-30"

        val date = config.getDateTime()
        return date.copy(
            startTime = date.startTime.copy(date = LocalDate(year, month, day)),
            tagsTimeStart = setOf(TimeUnit.YEAR, TimeUnit.MONTH, TimeUnit.DAY),
        )
    }
}

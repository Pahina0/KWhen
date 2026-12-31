package ap.panini.kwhen.en.parsers

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.parsers.ParserByWord
import ap.panini.kwhen.configs.ENConfig
import ap.panini.kwhen.en.generalTimes
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.matchAny

/**
 * En year finds a year on its own, which needs an "in" to tell it from any other number
 * in 2027
 *
 * @property config
 * @constructor Create empty En year
 */
internal class ENYear(override val config: ENConfig) : ParserByWord(config) {
    override val patternKey: String
        get() = "ENYear"

    // not an amount ("in 2000 hours"), nor the start of a longer number or date ("in 2027-01")
    override val matchPattern: Regex
        get() = "(?<=\\bin\\s{1,5})(?:19|20)\\d{2}(?![-/.,:]\\d|\\s*(?:half|quarter|${generalTimes.keys.matchAny()})\\b)".toRegex()

    override fun onMatch(match: MatchResult): DateTime {
        val date = config.getDateTime()
        return date.copy(
            startTime = date.startTime.copy(year = match.value.toInt()),
            tagsTimeStart = setOf(TimeUnit.YEAR),
        )
    }
}

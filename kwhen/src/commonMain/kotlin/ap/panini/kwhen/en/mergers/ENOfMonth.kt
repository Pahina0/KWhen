package ap.panini.kwhen.en.mergers

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.mergers.MergerWhitespaceTrimmed
import ap.panini.kwhen.configs.ENConfig
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.daysInMonth
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/**
 * En of month puts a day into a month given relative to now, or a day or month into a year
 * the 3rd of this month
 * the 3rd of next month
 * june 5 of next year
 *
 * A day "of" a month by name is one token already (ENDayMonthYear).
 *
 * @property config
 * @constructor Create empty En of month
 */
internal class ENOfMonth(override val config: ENConfig) : MergerWhitespaceTrimmed(config) {
    override val patternKey: String
        get() = "ENOfMonth"

    override val betweenMatchPattern: Regex
        get() = "of".toRegex()

    override val mergeRightWithLeft = BetweenMergeOption.FULL_MERGE

    override fun onMatch(
        left: DateTime?,
        right: DateTime?,
        prefix: MatchResult?,
        between: MatchResult?
    ): DateTime? {
        if (left == null || right == null || between == null) return null

        if (right.tagsTimeStart == setOf(TimeUnit.YEAR)) return ofYear(left, right)

        // only a day of the month on the left ("today" is pinned), and only a month on the right
        if (left.tagsTimeStart != setOf(TimeUnit.DAY) || left.pinned) return null
        if (right.tagsTimeStart != setOf(TimeUnit.MONTH) || right.tagsDayOfWeek.isNotEmpty()) return null

        val month = right.startTime
        val merged = left.copy(
            tagsTimeStart = left.tagsTimeStart + TimeUnit.MONTH +
                if (month.year != config.now().year) setOf(TimeUnit.YEAR) else emptySet(),
            within = right.within,
        )

        // "the 31st of this month" said in June: no such date
        if (left.startTime.day > daysInMonth(month.year, month.month.number)) {
            return if (left.repeatTag == null) merged.copy(dayNeedsMonth = true, noSuchDate = true) else null
        }

        return merged.copy(
            startTime = left.startTime.copy(date = LocalDate(month.year, month.month, left.startTime.day)),
            dayNeedsMonth = false,
        )
    }

    private fun ofYear(left: DateTime, right: DateTime): DateTime? {
        // "june" or "june 5"; dates relative to now ("tomorrow") are pinned
        if (TimeUnit.MONTH !in left.tagsTimeStart || left.tagsTimeStart.any { it !in monthAndDay } || left.pinned) return null

        val merged = left.merge(right, config)
        // "feb 29 of next year", when that has no such date
        val dayLost = TimeUnit.DAY in left.tagsTimeStart && merged.startTime.day != left.startTime.day
        return if (dayLost) merged.copy(dayNeedsMonth = true, noSuchDate = true) else merged
    }

    private companion object {
        val monthAndDay = setOf(TimeUnit.MONTH, TimeUnit.DAY)
    }
}

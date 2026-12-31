package ap.panini.kwhen.en.mergers

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.mergers.MergerWhitespaceTrimmed
import ap.panini.kwhen.configs.ENConfig
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.getDateTimeWithGeneral
import ap.panini.kwhen.util.nextClockReading

/**
 * En End finds words that usually indicate the end time of a phrase
 * merges phrases such as
 * from 4am to 7pm
 *
 * @property config
 * @constructor Create empty E n end
 * */
internal class ENEnd(override val config: ENConfig) : MergerWhitespaceTrimmed(config) {
    override val patternKey: String
        get() = "ENEnd"

    override val prefixMatchPattern: Regex
        get() = "(for|to|till|ends|ending|^\\s*-|until)".toRegex()

    override val mergePrefixWithLeft: Boolean
        get() = true

    override fun onMatch(
        left: DateTime?,
        right: DateTime?,
        prefix: MatchResult?,
        between: MatchResult?
    ): DateTime? {
        if (left == null || prefix == null) return null

        // has an unknown number
        if (left.generalNumber == null) {
            val resolvedEnd = if (left.tagsDayOfWeek.isNotEmpty()) {
                val dow = left.tagsDayOfWeek.first()
                ap.panini.kwhen.util.resolveDayOfWeek(left.startTime, dow) // not the next token's time: it may be another sentence
            } else {
                left.startTime
            }
            val endTags = if (left.tagsDayOfWeek.isNotEmpty()) {
                left.tagsTimeStart + setOf(TimeUnit.WEEK, TimeUnit.DAY)
            } else {
                left.tagsTimeStart
            }
            return left.copy(
                startTime = config.getDateTime().startTime,
                endTime = resolvedEnd,
                tagsDayOfWeek = setOf(),
                tagsTimeStart = setOf(),
                tagsTimeEnd = left.tagsTimeEnd + endTags,
                startDateFromClock = false,
                endDateFromClock = left.startDateFromClock,
            )
        }

        if (left.text == "a" || left.text == "an") return null

        // relative time duration (go on a trip for 3 days [this ends in 3 days])
        if (prefix.groupValues[1] == "for") {
            if (left.generalTimeTag == null) return null
            return left.copy(
                endTime = getDateTimeWithGeneral(
                    left.generalNumber,
                    left.generalTimeTag,
                    left.startTime,
                    config
                ),
                tagsTimeStart = setOf(),
                tagsTimeEnd = left.tagsTimeEnd + left.generalTimeTag,
                generalTimeTag = left.generalTimeTag,
                generalNumber = left.generalNumber,
                duration = left.generalNumber to left.generalTimeTag,
            )
        }

        if (left.generalTimeTag == TimeUnit.HOUR || left.generalTimeTag == null) {
            val hour = left.generalNumber.toInt()
            if (hour.toDouble() != left.generalNumber || hour !in 0..24) return null
            val now = config.nowZeroed()
            val onDial = !config.use24 && hour in 1..12

            // as for a start: verbatim in 24-hour mode, else the next such reading; a start merged in later moves
            // a dial reading to the first one after the start
            val end = if (config.use24) now.copy(hour = hour, minute = 0) else nextClockReading(now, hour, 0, onDial)

            return left.copy(
                endTime = end,
                tagsTimeStart = setOf(),
                tagsTimeEnd = left.tagsTimeEnd + TimeUnit.HOUR + TimeUnit.MINUTE,
                generalTimeTag = null,
                generalNumber = null,
                endOnDial = onDial,
            )
        }

        return left.copy(
            endTime = getDateTimeWithGeneral(
                left.generalNumber,
                left.generalTimeTag,
                null,
                config
            ),
            tagsTimeStart = setOf(),
            tagsTimeEnd = left.tagsTimeEnd + left.generalTimeTag,
            generalTimeTag = null,
            generalNumber = null,
        )
    }
}

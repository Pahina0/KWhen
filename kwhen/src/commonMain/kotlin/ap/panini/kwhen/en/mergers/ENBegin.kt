package ap.panini.kwhen.en.mergers

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.common.mergers.MergerWhitespaceTrimmed
import ap.panini.kwhen.configs.ENConfig
import ap.panini.kwhen.util.copy
import ap.panini.kwhen.util.calendarFieldsMoved
import ap.panini.kwhen.util.getDateTimeWithGeneral
import ap.panini.kwhen.util.nextClockReading

/**
 * En begin finds words that come before times that can be merged with times
 *
 * @property config
 * @constructor Create empty En begin
 */
internal class ENBegin(override val config: ENConfig) : MergerWhitespaceTrimmed(config) {
    override val patternKey: String
        get() = "ENBegin"

    override val prefixMatchPattern: Regex
        get() = "(?:starting\\s+)?(starting|from|on|at|during|in|after)(?:\\s+the)?|the|next|this".toRegex()

    override val mergePrefixWithLeft: Boolean
        get() = true

    override fun onMatch(
        left: DateTime?,
        right: DateTime?,
        prefix: MatchResult?,
        between: MatchResult?,
    ): DateTime? {
        if (left == null || prefix == null) return null

        val prefixTrimmed = prefix.value.trim().lowercase()

        if (prefixTrimmed == "next" && left.generalTimeTag != null) {

            return left.copy(
                startTime = getDateTimeWithGeneral(
                    left.generalNumber ?: 1.0,
                    left.generalTimeTag,
                    left.startTime,
                    config
                ),
                tagsTimeStart = left.tagsTimeStart + left.generalTimeTag,
                generalTimeTag = null,
                generalNumber = null,
            )
        }

        if (prefixTrimmed == "this" && left.generalTimeTag != null) {
            // "every day at 7am this week" can still move to tomorrow; "this day" can't move at all
            val hasRoom = left.generalTimeTag >= TimeUnit.WEEK
            return left.copy(
                tagsTimeStart = left.tagsTimeStart + left.generalTimeTag,
                generalTimeTag = null,
                generalNumber = null,
                pinned = !hasRoom,
                within = left.generalTimeTag.takeIf { hasRoom },
            )
        }

        if (left.generalNumber == null) {
            // "this morning" is today's, but "this june" and "this monday" can still be the next one, and in "do this
            // 7am" the word doesn't belong to the time
            val timeOnly = TimeUnit.HOUR in left.tagsTimeStart && left.tagsTimeStart.none { it >= TimeUnit.DAY }
            val inWords = left.text.none { it.isDigit() }
            return left.copy(pinned = left.pinned || (prefixTrimmed == "this" && timeOnly && inWords))
        }

        if (left.text == "a" || left.text == "an") return null // "on a boat" / "in a meeting" isn't a time

        val prep = prefix.groupValues[1].lowercase()
        val hasThe = prefix.value.trim().endsWith("the") || prefix.value.trim() == "the"

        if (setOf(
                "from",
                "on",
                "at",
                "during",
                "after"
            ).contains(prep) && !hasThe
        ) {
            // "after 3 hours" / "after 2 days" (with an explicit unit) is a relative offset, not an absolute date/clock-hour
            if (prep == "after" && left.generalTimeTag != null) {
                return left.copy(
                    startTime = getDateTimeWithGeneral(
                        left.generalNumber,
                        left.generalTimeTag,
                        left.endTime ?: left.startTime,
                        config
                    ),
                    tagsTimeStart = left.tagsTimeStart + left.generalTimeTag,
                    generalTimeTag = null,
                    generalNumber = null,
                )
            }

            if (left.generalTimeTag == null) {
                if (prep == "on" || prep == "during") return null
                if (left.generalNumber !in 0.0..24.0) return null
            }

            if (left.generalTimeTag == TimeUnit.HOUR || left.generalTimeTag == null) {
                val hour = left.generalNumber.toInt()
                if (hour.toDouble() != left.generalNumber || hour !in 0..24) return null
                val now = config.nowZeroed()

                // 24-hour mode takes the hour as written, today; otherwise "at 3" is the next 3 o'clock, on a
                // 12-hour dial, and hours that only exist on a 24-hour clock ("at 0", "at 13") come round daily
                val start = if (config.use24) {
                    now.copy(hour = hour, minute = 0)
                } else {
                    nextClockReading(now, hour, 0, dial = hour in 1..12)
                }

                return left.copy(
                    startTime = start,
                    tagsTimeStart = left.tagsTimeStart + TimeUnit.HOUR + TimeUnit.MINUTE +
                        if (config.use24) emptySet() else calendarFieldsMoved(now, start),
                    startDateFromClock = !config.use24 && start.date != now.date,
                    generalTimeTag = null,
                    generalNumber = null,
                )
            }

            return left.copy(
                startTime = getDateTimeWithGeneral(
                    left.generalNumber,
                    left.generalTimeTag,
                    null,
                    config
                ),
                tagsTimeStart = left.tagsTimeStart + left.generalTimeTag,
                generalTimeTag = null,
                generalNumber = null,
            )
        }

        if (prep != "in" || hasThe || left.generalTimeTag == null) return null

        return left.copy(
            startTime = getDateTimeWithGeneral(
                left.generalNumber,
                left.generalTimeTag,
                left.endTime ?: left.startTime,
                config
            ),
            tagsTimeStart = left.tagsTimeStart + left.generalTimeTag,
            generalTimeTag = null,
            generalNumber = null,
        )


    }
}
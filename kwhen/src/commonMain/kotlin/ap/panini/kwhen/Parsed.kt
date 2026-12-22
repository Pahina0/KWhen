package ap.panini.kwhen

import kotlinx.datetime.LocalDateTime

/**
 * One temporal expression found in the text, such as "every other Tuesday at 10am" or
 * "monday and wednesday from 9am to 5pm".
 *
 * @property text the matched part of the input, with its original casing
 * @property range where [text] sits in the input
 * @property occurrences every concrete start (and end) the expression describes, earliest first; never empty.
 * "monday and wednesday from 9am to 5pm" has two occurrences, each ending at 17:00 on its own day
 * @property specifiedStart which fields of the start times were written in the text; fields not listed
 * were filled in from the moment the text was parsed. [TimeUnit.WEEK] means a weekday was named
 * @property specifiedEnd which fields of the end times were written in the text (or implied by a duration)
 * @property recurrence how often the expression repeats, or null if it happens once
 */
public class Parsed internal constructor(
    public val text: String,
    public val range: IntRange,
    public val occurrences: List<Occurrence>,
    public val specifiedStart: Set<TimeUnit>,
    public val specifiedEnd: Set<TimeUnit>,
    public val recurrence: Recurrence?,
) {
    init {
        require(occurrences.isNotEmpty()) { "a Parsed always has at least one occurrence" }
    }

    /** The start of the first (earliest) occurrence. */
    public val start: LocalDateTime get() = occurrences.first().start

    /** The end of the first (earliest) occurrence, or null if the expression has no end. */
    public val end: LocalDateTime? get() = occurrences.first().end

    override fun equals(other: Any?): Boolean =
        this === other || (other is Parsed &&
            text == other.text &&
            range == other.range &&
            occurrences == other.occurrences &&
            specifiedStart == other.specifiedStart &&
            specifiedEnd == other.specifiedEnd &&
            recurrence == other.recurrence)

    override fun hashCode(): Int {
        var result = text.hashCode()
        result = 31 * result + range.hashCode()
        result = 31 * result + occurrences.hashCode()
        result = 31 * result + specifiedStart.hashCode()
        result = 31 * result + specifiedEnd.hashCode()
        result = 31 * result + (recurrence?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "Parsed(text='$text', range=$range, occurrences=$occurrences, specifiedStart=$specifiedStart, " +
            "specifiedEnd=$specifiedEnd, recurrence=$recurrence)"
}

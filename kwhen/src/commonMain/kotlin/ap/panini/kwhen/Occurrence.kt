package ap.panini.kwhen

import kotlinx.datetime.LocalDateTime

/**
 * A single concrete time span described by a [Parsed] expression.
 *
 * Both values are wall-clock times in the parser's [ap.panini.kwhen.configs.Config.timeZone].
 *
 * @property start when the occurrence begins
 * @property end when the occurrence ends, or null if the text gave no end or duration
 */
public class Occurrence internal constructor(
    public val start: LocalDateTime,
    public val end: LocalDateTime?,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is Occurrence && start == other.start && end == other.end)

    override fun hashCode(): Int = 31 * start.hashCode() + (end?.hashCode() ?: 0)

    override fun toString(): String = "Occurrence(start=$start, end=$end)"
}

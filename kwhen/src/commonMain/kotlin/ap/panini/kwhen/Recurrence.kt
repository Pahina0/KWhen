package ap.panini.kwhen

import kotlinx.datetime.DateTimeUnit

/**
 * How often an expression repeats: every [interval] [unit]s.
 *
 * "daily" is `Recurrence(DAY, 1)`, "every other Tuesday" is `Recurrence(WEEK, 2)` and
 * "every quarter hour" is `Recurrence(MINUTE, 15)`.
 *
 * @property unit the calendar unit the expression repeats in
 * @property interval how many [unit]s pass between repetitions; at least 1
 */
public class Recurrence internal constructor(
    public val unit: TimeUnit,
    public val interval: Int,
) {
    /**
     * The step between repetitions as a kotlinx-datetime unit, for date arithmetic, e.g.
     * `instant.plus(1, recurrence.dateTimeUnit, timeZone)` gives the moment of the next repetition.
     */
    public val dateTimeUnit: DateTimeUnit
        get() = when (unit) {
            TimeUnit.SECOND -> DateTimeUnit.SECOND
            TimeUnit.MINUTE -> DateTimeUnit.MINUTE
            TimeUnit.HOUR -> DateTimeUnit.HOUR
            TimeUnit.DAY -> DateTimeUnit.DAY
            TimeUnit.WEEK -> DateTimeUnit.WEEK
            TimeUnit.MONTH -> DateTimeUnit.MONTH
            TimeUnit.YEAR -> DateTimeUnit.YEAR
        } * interval

    override fun equals(other: Any?): Boolean =
        this === other || (other is Recurrence && unit == other.unit && interval == other.interval)

    override fun hashCode(): Int = 31 * unit.hashCode() + interval

    override fun toString(): String = "Recurrence(unit=$unit, interval=$interval)"
}

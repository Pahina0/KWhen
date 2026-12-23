package ap.panini.kwhen.configs

import ap.panini.kwhen.common.Controller
import ap.panini.kwhen.common.PatternCache
import ap.panini.kwhen.en.ENController
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlin.time.Instant

/**
 * Settings for parsing English text.
 *
 * @property morning the hour (0-23) that "morning" refers to
 * @property afternoon the hour (0-23) that "afternoon" refers to
 * @property evening the hour (0-23) that "evening" refers to
 * @property night the hour (0-23) that "night" refers to
 * @property use24 if true, bare hours are read as 24-hour clock times; if false, ambiguous hours
 * such as "at 3" roll forward to the next matching 12-hour time
 * @property useEuropeanDate if true, numeric dates are read as DD/MM/YYYY instead of MM/DD/YYYY
 */
public class ENConfig private constructor(
    public val morning: Int,
    public val afternoon: Int,
    public val evening: Int,
    public val night: Int,
    public val use24: Boolean,
    public val useEuropeanDate: Boolean,
    timeZone: TimeZone,
    preferFuture: Boolean,
    reference: Instant?,
    internal override val patterns: PatternCache,
) : Config(timeZone, preferFuture, reference) {

    /**
     * @param timeZone defaults to the system time zone at the time the config is created
     * @param preferFuture if true, dates and times that have already passed move to their next occurrence; see
     * [Config.preferFuture]
     */
    public constructor(
        morning: Int = 9,
        afternoon: Int = 15,
        evening: Int = 18,
        night: Int = 20,
        use24: Boolean = false,
        useEuropeanDate: Boolean = false,
        timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
        preferFuture: Boolean = false,
    ) : this(morning, afternoon, evening, night, use24, useEuropeanDate, timeZone, preferFuture, null, PatternCache())

    /** The 0.2.0 constructor, kept so that code compiled against it still runs. New code can't call it. */
    @Deprecated("Kept for binary compatibility with 0.2.0", level = DeprecationLevel.HIDDEN)
    public constructor(
        morning: Int = 9,
        afternoon: Int = 15,
        evening: Int = 18,
        night: Int = 20,
        use24: Boolean = false,
        useEuropeanDate: Boolean = false,
        timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
    ) : this(morning, afternoon, evening, night, use24, useEuropeanDate, timeZone, false, null, PatternCache())

    override fun instance(): Controller = ENController(this)

    override fun withReference(now: Instant): ENConfig =
        ENConfig(morning, afternoon, evening, night, use24, useEuropeanDate, timeZone, preferFuture, now, patterns)

    override fun equals(other: Any?): Boolean =
        this === other || (other is ENConfig &&
            morning == other.morning &&
            afternoon == other.afternoon &&
            evening == other.evening &&
            night == other.night &&
            use24 == other.use24 &&
            useEuropeanDate == other.useEuropeanDate &&
            timeZone == other.timeZone &&
            preferFuture == other.preferFuture)

    override fun hashCode(): Int {
        var result = morning
        result = 31 * result + afternoon
        result = 31 * result + evening
        result = 31 * result + night
        result = 31 * result + use24.hashCode()
        result = 31 * result + useEuropeanDate.hashCode()
        result = 31 * result + timeZone.hashCode()
        result = 31 * result + preferFuture.hashCode()
        return result
    }

    override fun toString(): String =
        "ENConfig(morning=$morning, afternoon=$afternoon, evening=$evening, night=$night, " +
            "use24=$use24, useEuropeanDate=$useEuropeanDate, timeZone=$timeZone, preferFuture=$preferFuture)"
}

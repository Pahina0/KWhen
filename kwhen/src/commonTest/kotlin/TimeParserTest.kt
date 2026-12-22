import ap.panini.kwhen.DateTime
import ap.panini.kwhen.configs.ENConfig
import kotlin.time.Clock
import kotlin.time.Instant

/** A clock that always reports the given epoch millisecond, for deterministic tests. */
internal fun fixedClock(epochMillis: Long): Clock = object : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(epochMillis)
}

/** Runs only the parse, or parse + merge, stages of the pipeline. */
internal class TimeParserTest(private val config: ENConfig = ENConfig()) {
    fun parse(input: String, now: Instant = Clock.System.now()): List<DateTime> {
        return config.withReference(now).instance().parse(input)
            .filter { it.generalTimeTag == null && it.generalNumber == null }
    }

    fun parseAndMerge(input: String, now: Instant = Clock.System.now()): List<DateTime> {
        return config.withReference(now).instance()
            .let { it.merge(input, it.parse(input)) }
            .flatten()
            .sortedByDescending { it.points }
    }
}

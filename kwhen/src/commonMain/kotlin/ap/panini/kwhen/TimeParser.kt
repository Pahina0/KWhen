package ap.panini.kwhen

import ap.panini.kwhen.common.toParsed
import ap.panini.kwhen.common.withoutSubReadings
import ap.panini.kwhen.configs.Config
import ap.panini.kwhen.configs.ENConfig
import kotlin.jvm.JvmOverloads
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Finds dates, times, ranges and recurrences in text.
 *
 * A parser is immutable and safe to share. Relative expressions ("tomorrow", "in 2 hours") are resolved
 * against the moment each [parse] call is made, so a long-lived parser never goes stale.
 *
 * @property config language and interpretation settings
 * @param clock where [parse] gets "now" from when no explicit moment is passed; replace it for testing
 */
public class TimeParser @JvmOverloads constructor(
    public val config: Config = ENConfig(),
    private val clock: Clock = Clock.System,
) {

    /**
     * Finds every temporal expression in [input].
     *
     * @param input the text to search
     * @param now the moment relative expressions are resolved against; defaults to the parser's clock
     * @return the expressions found, ordered by their position in [input]
     */
    @JvmOverloads
    public fun parse(input: String, now: Instant = clock.now()): List<Parsed> {
        val controller = config.withReference(now).instance()

        val parsed = controller.parse(input)
        val merged = controller.merge(input, parsed)
        return controller
            .finalize(merged)
            .map { it.toParsed(input, controller.config) }
            .withoutSubReadings()
    }
}

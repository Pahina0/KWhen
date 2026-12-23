package ap.panini.kwhen.en

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.Occurrence
import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.configs.ENConfig
import ap.panini.kwhen.testing.Anchors
import ap.panini.kwhen.testing.Stages
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.instantIn
import ap.panini.kwhen.testing.parserAt
import kotlinx.datetime.LocalDateTime

/**
 * Shared fixtures for the English feature tests. Everything is pinned to [anchor] in UTC, so no test depends on
 * the machine's clock or zone: Wednesday, 11 June 2025, 08:00.
 */
abstract class ENTestBase {
    internal val anchor: LocalDateTime = Anchors.WED_2025_06_11_0800
    internal val config: ENConfig = en()

    /** The parse and merge stages on their own. */
    internal val timeParser: Stages = Stages(config, anchor.instantIn(config.timeZone))

    /** The whole pipeline. */
    internal val parserFinal: TimeParser = parserAt(anchor, config)

    /** The token every parser starts from: the anchor, seconds zeroed. */
    internal val dateTime: DateTime = timeParser.reference

    internal val occurrenceParser: TimeParser get() = parserFinal

    internal fun occurrencesOf(text: String): List<Pair<LocalDateTime, LocalDateTime?>> =
        occurrenceParser.parse(text).single().occurrences.map { it.start to it.end }
}

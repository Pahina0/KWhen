package ap.panini.kwhen.testing

import ap.panini.kwhen.DateTime
import ap.panini.kwhen.common.ParsedDraft
import ap.panini.kwhen.configs.ENConfig
import kotlin.time.Instant

/**
 * Runs single stages of the pipeline at a fixed moment.
 *
 * [parse] gives the parse stage's tokens without unmerged bare numbers and units; [parseAndMerge] runs parse and
 * merge. [reference] is the token a parser starts from (the moment itself, seconds zeroed), so expectations can
 * be written as `reference.startTime.copy(hour = 15)`.
 */
internal class Stages(
    config: ENConfig = en(),
    now: Instant = Anchors.WED_2025_06_11_0800.instantIn(config.timeZone),
) {
    private val pinned = config.withReference(now)

    val reference: DateTime = pinned.getDateTime()

    fun rawParse(input: String): List<DateTime> = pinned.instance().parse(input)

    fun parse(input: String): List<DateTime> =
        rawParse(input).filter { it.generalTimeTag == null && it.generalNumber == null }

    fun mergeBranches(input: String): List<List<DateTime>> =
        pinned.instance().let { it.merge(input, it.parse(input)) }

    fun parseAndMerge(input: String): List<DateTime> =
        mergeBranches(input).flatten().sortedByDescending { it.points }

    fun finalize(input: String): List<ParsedDraft> =
        pinned.instance().let { it.finalize(it.merge(input, it.parse(input))) }
}

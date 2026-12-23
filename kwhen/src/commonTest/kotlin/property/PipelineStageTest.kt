package ap.panini.kwhen.property

import ap.panini.kwhen.testing.FUZZ_VOCAB
import ap.panini.kwhen.testing.Stages
import ap.panini.kwhen.testing.collectFailures
import ap.panini.kwhen.testing.pick
import kotlin.random.Random
import kotlin.test.Test

/** Checks the internal stages one at a time on fuzzed input, so a failure points at the stage that broke. */
class PipelineStageTest {

    private fun inputs(): List<String> {
        val rng = Random(seed = 99)
        return List(600) {
            (0 until rng.nextInt(2, 9)).joinToString("") { i ->
                (if (i > 0) rng.pick(listOf(" ", " ", "-", "/", ", ", " and ")) else "") + rng.pick(FUZZ_VOCAB)
            }
        }
    }

    @Test
    fun parseTokensMatchTheirText() = collectFailures("parse stage") {
        val stages = Stages()
        for (input in inputs()) case("'$input'") {
            val tokens = stages.rawParse(input)
            check(tokens == tokens.sorted()) { "tokens not sorted: ${tokens.map { it.range }}" }
            for (t in tokens) {
                check(t.range.first >= 0 && t.range.last < input.length) { "token ${t.range} outside input" }
                check(t.text == input.lowercase().substring(t.range)) { "token text '${t.text}' != ${t.range}" }
            }
            // a token wholly inside an earlier one is dropped
            tokens.zipWithNext().forEach { (a, b) ->
                check(b.range.last > a.range.last) { "token ${b.range} is inside ${a.range}" }
            }
        }
    }

    @Test
    fun mergedBranchesAreOrderedAndDisjoint() = collectFailures("merge stage") {
        val stages = Stages()
        for (input in inputs()) case("'$input'") {
            for (branch in stages.mergeBranches(input)) {
                for (t in branch) {
                    check(t.range.first >= 0 && t.range.last < input.length) { "merged ${t.range} outside input" }
                    check(t.text == input.substring(t.range)) { "merged text '${t.text}' != substring at ${t.range}" }
                }
                branch.zipWithNext().forEach { (a, b) ->
                    check(b.range.first > a.range.last) { "merged ${a.range} and ${b.range} overlap in one branch" }
                }
            }
        }
    }

    @Test
    fun finalizedDraftsAreOrderedAndInBounds() = collectFailures("finalize stage") {
        val stages = Stages()
        for (input in inputs()) case("'$input'") {
            val drafts = stages.finalize(input)
            for (d in drafts) {
                check(d.startTime.isNotEmpty()) { "draft '${d.text}' has no start" }
                check(d.range.first >= 0 && d.range.last < input.length) { "draft ${d.range} outside input" }
            }
            // drafts from different readings may overlap; TimeParser drops the ones another covers
            check(drafts.map { it.range.first } == drafts.map { it.range.first }.sorted()) { "drafts not sorted" }
        }
    }
}

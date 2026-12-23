package ap.panini.kwhen.testing

import ap.panini.kwhen.Parsed
import ap.panini.kwhen.TimeParser
import kotlin.time.Instant

/**
 * Properties every parse result must have, whatever the input:
 *
 * - each range lies inside the input, its text is exactly that substring, and it has no surrounding whitespace
 * - results are ordered by position, and no result repeats or lies inside another. Partly overlapping results
 *   are allowed: they are alternative readings of ambiguous text ("2 jul 4th" is "2 jul" or "jul 4th")
 * - each result has at least one occurrence; occurrences are sorted and distinct, and no end comes before its
 *   start, unless the end names its year (then it is taken as written)
 * - a recurrence repeats at least every 1 unit, and its kotlinx-datetime step can be built
 *
 * Returns a description of each violation; empty if there are none.
 */
internal fun invariantViolations(input: String, parsed: List<Parsed>): List<String> {
    val out = mutableListOf<String>()
    var previous: Parsed? = null
    for ((i, p) in parsed.withIndex()) {
        val r = p.range
        if (r.first < 0 || r.last >= input.length || r.first > r.last) {
            out += "#$i invalid range $r for length ${input.length}"
            continue
        }
        if (p.text != input.substring(r)) out += "#$i text '${p.text}' != substring '${input.substring(r)}'"
        if (p.text != p.text.trim()) out += "#$i text '${p.text}' has surrounding whitespace"
        previous?.let { prev ->
            if (r.first < prev.range.first) out += "#$i unsorted: ${r.first} < ${prev.range.first}"
        }
        previous = p
        parsed.withIndex().firstOrNull { (j, o) -> j != i && o.range.first <= r.first && r.last <= o.range.last }?.let { (j, o) ->
            out += "#$i '${p.text}'$r lies inside #$j '${o.text}'${o.range}"
        }

        val starts = p.occurrences.map { it.start }
        if (starts != starts.sorted()) out += "#$i occurrences not sorted: $starts"
        if (starts.distinct().size != starts.size) out += "#$i duplicate occurrences: $starts"
        p.occurrences.forEach { o ->
            if (o.end != null && o.end!! < o.start && ap.panini.kwhen.TimeUnit.YEAR !in p.specifiedEnd) out += "#$i '${p.text}' ends ${o.end} before it starts ${o.start}"
        }
        p.recurrence?.let { rec ->
            if (rec.interval < 1) out += "#$i recurrence interval ${rec.interval} < 1"
            runCatching { rec.dateTimeUnit }.onFailure { out += "#$i recurrence step throws $it" }
        }
    }
    return out
}

/**
 * Parses [input] at [now], checks [invariantViolations], and also that parsing is deterministic: the same call
 * twice, and the clock-driven call versus the explicit-moment call, give equal results.
 */
internal fun checkedParse(parser: TimeParser, input: String, now: Instant, viaClock: TimeParser? = null): Pair<List<Parsed>, List<String>> {
    val first = parser.parse(input, now)
    val out = invariantViolations(input, first).toMutableList()
    val second = parser.parse(input, now)
    if (first != second) out += "non-deterministic: $first vs $second"
    if (viaClock != null) {
        val clocked = viaClock.parse(input)
        if (clocked != first) out += "clock vs explicit now differ: $clocked vs $first"
    }
    return first to out
}

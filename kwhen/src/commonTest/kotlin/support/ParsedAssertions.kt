package ap.panini.kwhen.testing

import ap.panini.kwhen.Occurrence
import ap.panini.kwhen.Parsed
import ap.panini.kwhen.Recurrence
import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.TimeUnit
import kotlinx.datetime.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Assertions on one [Parsed], covering the checklist in AGENTS.md §8: text, range, times, specified fields, recurrence. */
internal class ParsedExpectations(private val parsed: Parsed, private val input: String) {
    private fun ctx(what: String) = "$what of '${parsed.text}' in '$input'"

    fun text(expected: String) = assertEquals(expected, parsed.text, ctx("text"))
    fun range(expected: IntRange) = assertEquals(expected, parsed.range, ctx("range"))
    fun start(expected: LocalDateTime) = assertEquals(expected, parsed.start, ctx("start"))
    fun end(expected: LocalDateTime?) = assertEquals(expected, parsed.end, ctx("end"))
    fun starts(vararg expected: LocalDateTime) =
        assertEquals(expected.toList(), parsed.occurrences.map { it.start }, ctx("starts"))
    fun occurrences(vararg expected: Pair<LocalDateTime, LocalDateTime?>) =
        assertEquals(expected.map { Occurrence(it.first, it.second) }, parsed.occurrences, ctx("occurrences"))
    fun specifiedStart(vararg units: TimeUnit) = assertEquals(units.toSet(), parsed.specifiedStart, ctx("specifiedStart"))
    fun specifiedEnd(vararg units: TimeUnit) = assertEquals(units.toSet(), parsed.specifiedEnd, ctx("specifiedEnd"))
    fun recurrence(unit: TimeUnit, interval: Int = 1) =
        assertEquals(Recurrence(unit, interval), parsed.recurrence, ctx("recurrence"))
    fun noRecurrence() = assertNull(parsed.recurrence, ctx("recurrence"))
}

/** Parses [input], asserts exactly one result, runs [expect] on it and returns it. */
internal fun TimeParser.assertSingle(input: String, expect: ParsedExpectations.() -> Unit = {}): Parsed {
    val all = parse(input)
    assertEquals(1, all.size, "expected one result in '$input', got ${all.map { it.text }}")
    ParsedExpectations(all[0], input).expect()
    return all[0]
}

/** Parses [input] and asserts it holds no temporal expression. */
internal fun TimeParser.assertNone(input: String) {
    val all = parse(input)
    assertTrue(all.isEmpty(), "expected nothing in '$input', got ${all.map { it.text }}")
}

/** Parses [input] and asserts the matched texts, in order. */
internal fun TimeParser.assertTexts(input: String, vararg texts: String): List<Parsed> {
    val all = parse(input)
    assertEquals(texts.toList(), all.map { it.text }, "texts in '$input'")
    return all
}

/** Runs [expect] on result [index] of an already-parsed list. */
internal fun List<Parsed>.expectAt(index: Int, input: String, expect: ParsedExpectations.() -> Unit) {
    assertTrue(index < size, "no result #$index in '$input', got ${map { it.text }}")
    ParsedExpectations(this[index], input).expect()
}

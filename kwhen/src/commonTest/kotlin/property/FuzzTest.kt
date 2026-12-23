package ap.panini.kwhen.property

import ap.panini.kwhen.testing.FailureCollector
import ap.panini.kwhen.testing.fixedClock
import ap.panini.kwhen.testing.invariantViolations
import ap.panini.kwhen.testing.FUZZ_VOCAB
import ap.panini.kwhen.testing.checkedParse
import ap.panini.kwhen.testing.pick
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.configs.ENConfig
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class FuzzTest {

    private val zone = TimeZone.UTC
    private val anchorMillis = LocalDateTime(2025, 6, 11, 12, 0, 0)
        .toInstant(zone)
        .toEpochMilliseconds()

    @Test
    fun testFuzzShuffledVocabularyAndNumbers() = fuzzVocabulary(ENConfig(timeZone = zone))

    @Test
    fun testFuzzShuffledVocabularyPreferringFuture() = fuzzVocabulary(ENConfig(timeZone = zone, preferFuture = true))

    private fun fuzzVocabulary(config: ENConfig) {
        val rng = Random(seed = 1337)
        val parser = TimeParser(config, clock = fixedClock(anchorMillis))
        val failures = FailureCollector()
        val totalIterations = 1000

        val vocab = FUZZ_VOCAB

        repeat(totalIterations) { iter ->
            val tokenCount = rng.nextInt(3, 10)
            val separatorPool = listOf(" ", " ", " ", "  ", "-", "/", ":", ", ")
            val builder = StringBuilder()
            repeat(tokenCount) { idx ->
                if (idx > 0) builder.append(separatorPool[rng.nextInt(separatorPool.size)])
                builder.append(vocab[rng.nextInt(vocab.size)])
            }
            val input = builder.toString()

            val parsed = try {
                parser.parse(input)
            } catch (t: Throwable) {
                failures += "[VocabFuzz #$iter] UNHANDLED EXCEPTION on '$input': ${t::class.simpleName}: ${t.message}"
                return@repeat
            }

            invariantViolations(input, parsed).forEach { failures += "[VocabFuzz #$iter] $it on '$input'" }
        }

        failures.assertNone("Vocabulary Fuzz cases", total = totalIterations)
    }

    @Test
    fun testFuzzAdversarialNumericAndBoundaryInputs() {
        val parser = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorMillis))
        val failures = FailureCollector()

        val adversarialInputs = listOf(
            "",
            "   ",
            "---",
            "///",
            ":::",
            "00:00",
            "00:59",
            "23:59",
            "24:00",
            "24:01",
            "25:99",
            "0am",
            "0pm",
            "12am",
            "12pm",
            "13am",
            "13pm",
            "99am",
            "99pm",
            "0/0/0",
            "00/00/00",
            "13/13/13",
            "31/31/31",
            "32/01/2025",
            "02/29/2025",
            "02/30/2024",
            "02/31/2024",
            "04/31/2025",
            "999999999999999999999",
            "in 999999999999999999999 hours",
            "for 999999999999999999999 days",
            "every 999999999999999999999 weeks",
            "every 3 half hours",
            "every other quarter second",
            "in a quarter of a second",
            "in half a second",
            "every 1989",
            "every 2025",
            "on a",
            "at an",
            "from to until",
            "every every other every",
            "and , & and",
            "1st 2nd 3rd 4th 5th 6th 7th 8th 9th 10th",
            "monday, tuesday, wednesday, thursday, friday, saturday, and sunday"
        )

        for ((idx, input) in adversarialInputs.withIndex()) {
            val parsed = try {
                parser.parse(input)
            } catch (t: Throwable) {
                failures += "[Adversarial #$idx] UNHANDLED EXCEPTION on '$input': ${t::class.simpleName}: ${t.message}"
                continue
            }

            invariantViolations(input, parsed).forEach { failures += "[Adversarial #$idx] $it on '$input'" }
        }

        failures.assertNone("Adversarial Boundary cases", total = adversarialInputs.size)
    }

    @Test
    fun testFuzzUnicodeAndWhitespaceMutations() {
        val rng = Random(seed = 2026)
        val parser = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorMillis))
        val failures = FailureCollector()
        val totalIterations = 300

        val unicodePrefixes = listOf(
            "İ",
            "İstanbul ",
            "İzmir İznik ",
            "Straße ",
            "📅⏰ ",
            "日本語テキスト ",
            "العربية ",
            "\t\n\r ",
            "\"'",
            "(([[{{"
        )

        val corePhrases = listOf(
            "tomorrow at 4pm",
            "every Monday and Friday",
            "from 9am to 5pm",
            "on the 2nd of July",
            "in 3 hours",
            "on 04/13/2025"
        )

        repeat(totalIterations) { iter ->
            val prefix = unicodePrefixes[rng.nextInt(unicodePrefixes.size)].repeat(rng.nextInt(1, 4))
            val phrase = corePhrases[rng.nextInt(corePhrases.size)]
            val suffix = unicodePrefixes[rng.nextInt(unicodePrefixes.size)]
            val input = "$prefix $phrase $suffix"

            val parsed = try {
                parser.parse(input)
            } catch (t: Throwable) {
                failures += "[UnicodeFuzz #$iter] UNHANDLED EXCEPTION on '$input': ${t::class.simpleName}: ${t.message}"
                return@repeat
            }

            invariantViolations(input, parsed).forEach { failures += "[UnicodeFuzz #$iter] $it on '$input'" }

            if (parsed.isEmpty()) {
                failures += "[UnicodeFuzz #$iter] FAILED TO PARSE core phrase '$phrase' inside '$input'"
            } else if (!parsed.first().text.equals(phrase, ignoreCase = true)) {
                failures += "[UnicodeFuzz #$iter] CORRUPTED EXTRACTED TEXT on '$input': expected '$phrase', got '${parsed.first().text}'"
            }
        }

        failures.assertNone("Unicode & Whitespace Fuzz cases", total = totalIterations)
    }

    // ---- added in the suite overhaul ----

    @Test
    fun testFuzzDeterminismAndClockAgreement() {
        val rng = Random(seed = 4242)
        val failures = FailureCollector("determinism")
        val now = kotlin.time.Instant.fromEpochMilliseconds(anchorMillis)
        val parser = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorMillis))
        val otherClock = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(0))
        repeat(400) { iter ->
            val input = (0 until rng.nextInt(2, 8)).joinToString(" ") { rng.pick(FUZZ_VOCAB) }
            failures.case("#$iter '$input'") {
                // the clock only matters when no explicit moment is given
                val (_, violations) = checkedParse(otherClock, input, now, viaClock = null)
                failures.record(violations)
                failures.checkEquals(parser.parse(input), otherClock.parse(input, now)) { "explicit now vs clock" }
            }
        }
        failures.assertNone()
    }

    /** Pieces that combine into one expression; at most one piece per slot. */
    private val grammarSlots = listOf(
        listOf("every day", "every other tuesday", "every monday", "weekly", "daily", "every 2 weeks"),
        listOf("tomorrow", "on july 4th", "on monday", "on 09/25", "next friday", "today"),
        listOf("at 9am", "at 3:15pm", "at noon", "in the morning", "at 6:45 p.m."),
        listOf("for 2 hours", "until 5pm", "for 30 minutes", "to 11pm"),
    )

    @Test
    fun testGrammarFuzzGivesOneResultSpanningTheExpression() {
        val rng = Random(seed = 31337)
        val failures = FailureCollector("grammar fuzz")
        val parser = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorMillis))
        repeat(1500) { iter ->
            val pieces = grammarSlots.mapNotNull { slot -> if (rng.nextInt(3) == 0) null else rng.pick(slot) }
            if (pieces.isEmpty()) return@repeat
            val expr = pieces.shuffled(rng).joinToString(" ")
            val input = "We should meet $expr if possible"
            failures.case("#$iter '$expr'") {
                val parsed = parser.parse(input)
                failures.record(invariantViolations(input, parsed))
                failures.checkEquals(listOf(expr), parsed.map { it.text }) { "texts" }
            }
        }
        failures.assertNone()
    }

    @Test
    fun testOverlappingTokensStayFastAndDisjoint() {
        val failures = FailureCollector("overlap stress")
        val parser = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorMillis))
        // "2 jul 4th" can be read as "2 jul" + "4th" or "2" + "jul 4th"; chains of them overlap pairwise
        for ((name, unit) in listOf("dmd" to "2 jul 4th", "dm" to "5 may", "md" to "may 5", "num" to "3/4/5")) {
            // sizes grow until one is too slow; the larger ones are skipped so a regression can't hang the build
            var tooSlow = false
            for (k in listOf(4, 8, 12, 16, 24)) {
                if (tooSlow) break
                val input = List(k) { unit }.joinToString(" ")
                failures.case("$name x$k") {
                    val took = measureTime { failures.record(invariantViolations(input, parser.parse(input))) }
                    tooSlow = took >= 1.seconds
                    failures.check(!tooSlow) { "took $took" }
                }
            }
        }
        failures.assertNone()
    }

    @Test
    fun testLongInputsStayFast() {
        val rng = Random(seed = 77)
        val failures = FailureCollector("long inputs")
        val parser = TimeParser(ENConfig(timeZone = zone), clock = fixedClock(anchorMillis))
        repeat(20) { iter ->
            val input = (0 until 300).joinToString(" ") { rng.pick(FUZZ_VOCAB) }
            failures.case("#$iter") {
                val took = measureTime { failures.record(invariantViolations(input, parser.parse(input))) }
                failures.check(took < 2.seconds) { "took $took on '${input.take(120)}…'" }
            }
        }
        failures.assertNone()
    }
}

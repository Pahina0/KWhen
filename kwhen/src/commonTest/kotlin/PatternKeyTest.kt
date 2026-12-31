package ap.panini.kwhen

import ap.panini.kwhen.common.mergers.MergerWhitespaceTrimmed
import ap.panini.kwhen.common.parsers.ParserByWord
import ap.panini.kwhen.en.ENController
import ap.panini.kwhen.testing.en
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Compiled patterns are shared through a cache, so two classes with one key would get each other's pattern.
 *
 * Minified Android apps hit this when the key was the class, because R8 merges the parsers into one class. That can't
 * be reproduced here; these tests check the hand-written keys that replaced it.
 */
class PatternKeyTest {
    private fun parsers(controller: ENController) = controller.parsers.map { it as ParserByWord }
    private fun mergers(controller: ENController) = controller.mergers.map { it as MergerWhitespaceTrimmed }

    @Test
    fun everyParserAndMergerHasItsOwnKey() {
        val controller = ENController(en())
        for (keys in listOf(parsers(controller).map { it.patternKey }, mergers(controller).map { it.patternKey })) {
            assertEquals(keys.distinct(), keys)
        }
    }

    @Test
    fun sharingTheCacheDoesNotChangeAnyPattern() {
        val shared = ENController(en())

        parsers(shared).forEachIndexed { i, parser ->
            val alone = parsers(ENController(en()))[i] // a new config has an empty cache
            assertEquals(alone.pattern.pattern, parser.pattern.pattern, parser.patternKey)
        }
        mergers(shared).forEachIndexed { i, merger ->
            val alone = mergers(ENController(en()))[i]
            assertEquals(alone.prefixPattern.pattern, merger.prefixPattern.pattern, merger.patternKey)
            assertEquals(alone.betweenPattern.pattern, merger.betweenPattern.pattern, merger.patternKey)
        }
    }
}

package ap.panini.kwhen.common.parsers

import ap.panini.kwhen.common.Parser
import ap.panini.kwhen.configs.Config


/**
 * Parser by word is a parser which finds words surrounded by spaces
 *
 * The compiled pattern is cached under [patternKey], so [matchPattern] must not depend on the config's settings.
 *
 * @property config
 * @constructor Create empty Parser by word
 */
internal abstract class ParserByWord(override val config: Config) : Parser(config) {

    /**
     * Names this class in the pattern cache. Every concrete class needs its own, including one that extends another
     * concrete class. It is written out because class identity can't be trusted, see
     * [ap.panini.kwhen.common.PatternCache].
     */
    internal abstract val patternKey: String

    @Suppress("RegExpUnnecessaryNonCapturingGroup")
    final override val pattern: Regex by lazy {
        config.patterns.getOrCompile(patternKey) { "\\b(?:$matchPattern)(?:\\b|(?<=\\.)(?!\\w))".toRegex() }
    }
}
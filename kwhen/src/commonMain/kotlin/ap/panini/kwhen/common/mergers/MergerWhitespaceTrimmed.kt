package ap.panini.kwhen.common.mergers

import ap.panini.kwhen.common.Merger
import ap.panini.kwhen.configs.Config

/**
 * Merger whitespace trimmed is a merger that ignores whitespace
 *
 * Compiled patterns are cached under [patternKey], so the match patterns must not depend on the config's settings.
 *
 * @property config
 * @constructor Create empty Merger whitespace trimmed
 */
internal abstract class MergerWhitespaceTrimmed(override val config: Config) : Merger(config) {

    /**
     * Names this class in the pattern cache. Every concrete class needs its own, including one that extends another
     * concrete class. It is written out because class identity can't be trusted, see
     * [ap.panini.kwhen.common.PatternCache].
     */
    internal abstract val patternKey: String

    /**
     * Prefix pattern ignores nearby spaces or word borders
     */
    @Suppress("RegExpUnnecessaryNonCapturingGroup")
    final override val prefixPattern: Regex by lazy {
        config.patterns.getOrCompile(patternKey to "prefix") {
            "(?:^|\\b|\\s+)(?:$prefixMatchPattern)\\s*$".toRegex()
        }
    }

    /**
     * Between pattern ignores nearby spaces or word borders
     */
    @Suppress("RegExpUnnecessaryNonCapturingGroup")
    final override val betweenPattern: Regex by lazy {
        config.patterns.getOrCompile(patternKey to "between") {
            "^\\s*(?:$betweenMatchPattern)\\s*$".toRegex()
        }
    }
}
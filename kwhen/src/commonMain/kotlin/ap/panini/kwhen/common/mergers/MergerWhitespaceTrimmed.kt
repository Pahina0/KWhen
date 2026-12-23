package ap.panini.kwhen.common.mergers

import ap.panini.kwhen.common.Merger
import ap.panini.kwhen.configs.Config

/**
 * Merger whitespace trimmed is a merger that ignores whitespace
 *
 * Compiled patterns are cached per class, so the match patterns must not depend on the config's settings.
 *
 * @property config
 * @constructor Create empty Merger whitespace trimmed
 */
internal abstract class MergerWhitespaceTrimmed(override val config: Config) : Merger(config) {

    /**
     * Prefix pattern ignores nearby spaces or word borders
     */
    @Suppress("RegExpUnnecessaryNonCapturingGroup")
    final override val prefixPattern: Regex by lazy {
        config.patterns.getOrCompile(this::class to "prefix") {
            "(?:^|\\b|\\s+)(?:$prefixMatchPattern)\\s*$".toRegex()
        }
    }

    /**
     * Between pattern ignores nearby spaces or word borders
     */
    @Suppress("RegExpUnnecessaryNonCapturingGroup")
    final override val betweenPattern: Regex by lazy {
        config.patterns.getOrCompile(this::class to "between") {
            "^\\s*(?:$betweenMatchPattern)\\s*$".toRegex()
        }
    }
}
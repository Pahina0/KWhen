package ap.panini.kwhen.common

import kotlin.concurrent.Volatile

/**
 * Compiled patterns, kept across parse calls. Parsers and mergers are created anew for every call, and compiling
 * their patterns costs far more than running them on Kotlin/Native.
 *
 * Keys must be written out by hand, never taken from a class (`this::class`, `simpleName`): R8 merges similar classes
 * into one in minified Android apps, so parsers would share a key and all get the pattern that was compiled first.
 *
 * Safe to share between threads: the map is never modified, only replaced. Two threads that miss at the same time
 * may both compile a pattern, and one may drop the other's entry, which only means it is compiled again.
 */
internal class PatternCache {
    @Volatile
    private var patterns: Map<Any, Regex> = emptyMap()

    fun getOrCompile(key: Any, compile: () -> Regex): Regex =
        patterns[key] ?: compile().also { patterns = patterns + (key to it) }
}

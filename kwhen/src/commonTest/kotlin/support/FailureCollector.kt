package ap.panini.kwhen.testing

import kotlin.test.fail

/**
 * Gathers failures across many generated cases so one run reports all of them, not just the first.
 *
 * Inside [case], [check] records a failure under that case's label and carries on; an exception thrown by the
 * case (an assertion or a crash in the library) is recorded too.
 */
internal class FailureCollector(private val name: String = "cases") {
    private val failures = mutableListOf<String>()
    private var label = ""
    var cases = 0
        private set

    fun case(label: String, block: () -> Unit) {
        cases++
        this.label = label
        try {
            block()
        } catch (e: AssertionError) {
            failures += "[$label] ${e.message}"
        } catch (t: Throwable) {
            failures += "[$label] CRASH ${t::class.simpleName}: ${t.message}"
        }
    }

    fun check(condition: Boolean, message: () -> String) {
        if (!condition) failures += "[$label] ${message()}"
    }

    fun <T> checkEquals(expected: T, actual: T, what: () -> String) =
        check(expected == actual) { "${what()}: expected <$expected>, got <$actual>" }

    fun record(messages: List<String>) {
        messages.forEach { failures += "[$label] $it" }
    }

    /** Records a failure outside any [case]; the message should say which input it was. */
    operator fun plusAssign(message: String) {
        failures += message
    }

    val size: Int get() = failures.size

    /**
     * Fails the test if anything was recorded. [total] is the number of cases tried, when they weren't counted
     * through [case].
     */
    fun assertNone(title: String = name, total: Int = cases, shown: Int = 40) {
        if (failures.isEmpty()) return
        fail(
            "$title: ${failures.size} failure(s) over $total case(s):\n" +
                failures.take(shown).joinToString("\n") +
                if (failures.size > shown) "\n… and ${failures.size - shown} more" else ""
        )
    }
}

/** Runs [block] with a fresh collector and fails the test if anything was recorded. */
internal fun collectFailures(name: String, block: FailureCollector.() -> Unit) {
    FailureCollector(name).apply(block).assertNone()
}

package orrery.app

import android.app.Application
import java.lang.reflect.Method
import kotlin.test.assertTrue
import org.robolectric.RuntimeEnvironment
import org.robolectric.TestLifecycleApplication

/** What the pictures of the running test are at fault for. */
private val faults = mutableListOf<String>()

/** Fails the test when it ends and not here, so that one run renders and reports every picture of it. */
internal fun failAtEnd(found: List<String>) {
    check(RuntimeEnvironment.getApplication() is TestApplication) { "without TestApplication no fault is reported" }
    faults += found
}

/** The same for what [assertion] finds wrong. */
internal fun failAtEnd(assertion: () -> Unit) = failAtEnd(
    try {
        assertion()
        emptyList()
    } catch (wrong: AssertionError) {
        listOf(wrong.message ?: wrong.toString())
    },
)

/**
 * The application of every Robolectric test (robolectric.properties). It fails a test for its [faults]; when the test
 * already failed by itself, that failure stands first and this one is listed under it as suppressed.
 */
class TestApplication :
    Application(),
    TestLifecycleApplication {
    override fun beforeTest(method: Method) = faults.clear()

    override fun prepareTest(test: Any) = Unit

    override fun afterTest(method: Method) {
        val found = faults.distinct()
        faults.clear()
        assertTrue(found.isEmpty(), found.joinToString("\n", prefix = "\n"))
    }
}

package orrery.app

import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class FaultsTest {
    private val method = javaClass.methods.first()

    @Test
    fun `every fault of a test fails it at its end, once`() {
        failAtEnd { fail("a picture") }
        failAtEnd { fail("another picture") }
        failAtEnd(listOf("a small target"))

        val application = RuntimeEnvironment.getApplication() as TestApplication
        val message = assertFailsWith<AssertionError> { application.afterTest(method) }.message!!
        listOf("a picture", "another picture", "a small target").forEach { assertContains(message, it) }
        application.afterTest(method)
    }

    @Test
    @Config(application = android.app.Application::class)
    fun `an application that would not report a fault is refused`() {
        assertFailsWith<IllegalStateException> { failAtEnd(emptyList()) }
    }
}

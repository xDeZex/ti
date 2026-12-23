package orrery.app.platform

import android.content.pm.PackageInstaller
import kotlin.test.assertEquals
import org.junit.Test

class InstallFailureTest {
    @Test
    fun `every failure Android names has its own reason`() {
        val named = listOf(
            PackageInstaller.STATUS_FAILURE_ABORTED,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE,
            PackageInstaller.STATUS_FAILURE_TIMEOUT,
            PackageInstaller.STATUS_FAILURE,
        )
        assertEquals(named.size, named.map { installFailure(it, null) }.toSet().size)
    }

    @Test
    fun `any other failure passes on what Android said`() {
        assertEquals("The installation failed: odd.", installFailure(PackageInstaller.STATUS_FAILURE, "odd"))
        assertEquals("The installation failed: Android gave no reason.", installFailure(99, null))
    }
}

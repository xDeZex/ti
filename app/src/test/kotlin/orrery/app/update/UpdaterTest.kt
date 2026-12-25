package orrery.app.update

import java.net.UnknownHostException
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import okio.ForwardingSource
import okio.Path
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import org.junit.After
import org.junit.Test
import orrery.app.SETTINGS
import orrery.store.Http
import orrery.store.SettingsFile
import orrery.testkit.FakeClock
import orrery.testkit.FakeHttp

private const val HOUR = 60 * 60 * 1000L
private const val INSTALLED = 56

@OptIn(ExperimentalCoroutinesApi::class)
class UpdaterTest {
    private val clock = FakeClock(time = 1000 * HOUR)
    private val http = FakeHttp()
    private val files = FakeFileSystem()
    private val directory = "/cache/update".toPath()
    private val settings = SettingsFile(files, SETTINGS)
    private val installer = FakeInstaller()

    private inner class FakeInstaller : Installer {
        var allowed = true
        var settingsOpened = false
        var failure: String? = null
        val installed = mutableListOf<ByteString>()

        override fun mayInstall() = allowed

        override fun openSettings() {
            settingsOpened = true
        }

        override val awaitingUser = MutableStateFlow(false)

        /** Android says nothing until [report] is completed. */
        var silent = false
        var report = CompletableDeferred<String?>()

        override suspend fun install(apk: Path): String? {
            installed += files.read(apk) { readByteString() }
            if (!silent) return failure
            report = CompletableDeferred()
            return report.await()
        }
    }

    /** A new one is a restarted app. */
    private fun updater(
        installed: Int = INSTALLED,
        http: Http = this.http,
        mayClose: suspend (evenShared: Boolean) -> Boolean = { true },
        io: CoroutineContext = EmptyCoroutineContext,
    ) = Updater(installed, http, clock, settings, files, directory, installer, mayClose, io)

    private fun publish(release: Release, apk: ByteString = APK) {
        http.respond(LATEST_RELEASE_URL, Json.encodeToString(release).encodeUtf8())
        http.respond(release.apkUrl, apk)
    }

    private fun goOffline() = http.fail(LATEST_RELEASE_URL, UnknownHostException("github.com"))

    @After
    fun closesEveryFile() = files.checkNoOpenFiles()

    // Checking

    @Test
    fun `offers a newer release`() = runTest {
        publish(release(57))
        val updater = updater()
        updater.check()
        assertEquals(UpdateState.Available(release(57)), updater.state.value)
    }

    @Test
    fun `is up to date with the same or an older release`() = runTest {
        for (version in listOf(INSTALLED, INSTALLED - 1)) {
            publish(release(version))
            val updater = updater()
            updater.check()
            assertEquals(UpdateState.UpToDate, updater.state.value)
        }
    }

    @Test
    fun `an asked check offline gives the reason and does not count as a check`() = runTest {
        goOffline()
        val updater = updater()
        updater.check()
        assertEquals(UpdateState.Failed("The check failed: no connection to GitHub.", null), updater.state.value)
        assertEquals(0, settings.read().lastUpdateCheck)
    }

    @Test
    fun `an asked check that fails takes back an earlier up to date`() = runTest {
        publish(release(INSTALLED))
        val updater = updater()
        updater.check()
        goOffline()
        updater.check()
        assertIs<UpdateState.Failed>(updater.state.value)
    }

    @Test
    fun `an asked check that fails leaves the offer standing`() = runTest {
        publish(release(57))
        val updater = updater()
        updater.check()
        goOffline()
        repeat(2) {
            updater.check()
            val failed = assertIs<UpdateState.Failed>(updater.state.value)
            assertEquals("The check failed: no connection to GitHub.", failed.reason)
            assertEquals(release(57), failed.release)
            assertEquals(UpdateState.Available(release(57)), failed.still)
        }
        updater.update()
        assertEquals(listOf(APK), installer.installed)
    }

    @Test
    fun `an asked check leaves the download as it is, offline and when it finds the same release`() = runTest {
        publish(release(57))
        val updater = updater(mayClose = { false })
        updater.check()
        updater.update()
        goOffline()
        updater.check()
        assertEquals(
            UpdateState.ReadyToInstall(release(57)),
            assertIs<UpdateState.Failed>(updater.state.value).still,
        )
        publish(release(57))
        updater.check()
        assertEquals(UpdateState.ReadyToInstall(release(57)), updater.state.value)
    }

    @Test
    fun `an asked check says when the description is malformed`() = runTest {
        http.respond(LATEST_RELEASE_URL, "{\"versionCode\":".encodeUtf8())
        val updater = updater()
        updater.check()
        assertEquals(
            UpdateState.Failed("The check failed: the release description is unreadable.", null),
            updater.state.value,
        )
    }

    @Test
    fun `an unforeseen failure is a reason and never a crash`() = runTest {
        val updater = updater(http = { throw SecurityException("no network for you") })
        updater.start()
        assertEquals(UpdateState.Idle, updater.state.value)
        updater.check()
        assertEquals(UpdateState.Failed("The check failed: no network for you.", null), updater.state.value)
    }

    // Starting

    @Test
    fun `a start offline tries three times, stays silent, and the next start tries again`() = runTest {
        goOffline()
        val updater = updater()
        updater.start()
        assertEquals(UpdateState.Idle, updater.state.value)
        assertEquals(3, http.requests.size)
        updater.start()
        assertEquals(6, http.requests.size)
    }

    @Test
    fun `a start whose network comes up late still finds the release`() = runTest {
        goOffline()
        val updater = updater()
        val start = launch { updater.start() }
        runCurrent()
        assertEquals(1, http.requests.size)
        publish(release(57))
        start.join()
        assertEquals(UpdateState.Available(release(57)), updater.state.value)
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `a check asked for between two tries is answered at once and ends them`() = runTest {
        goOffline()
        val updater = updater()
        val start = launch { updater.start() }
        runCurrent()
        publish(release(INSTALLED))
        updater.check()
        assertEquals(UpdateState.UpToDate, updater.state.value)
        start.join()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `a start checks again only when the last check is over 24 hours old`() = runTest {
        publish(release(INSTALLED))
        updater().start()
        assertEquals(clock.time, settings.read().lastUpdateCheck)

        clock.time += 24 * HOUR
        updater().start()
        assertEquals(1, http.requests.size)

        clock.time += 1
        updater().start()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `a start checks when the clock was set back`() = runTest {
        publish(release(INSTALLED))
        updater().start()
        clock.time -= HOUR
        updater().start()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `an asked check does not wait 24 hours`() = runTest {
        publish(release(INSTALLED))
        val updater = updater()
        updater.start()
        updater.check()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `a restarted app still shows the offer, also offline`() = runTest {
        publish(release(57))
        updater().start()
        goOffline()
        clock.time += 25 * HOUR
        val restarted = updater()
        restarted.start()
        assertEquals(UpdateState.Available(release(57)), restarted.state.value)
    }

    @Test
    fun `the updated app forgets the offer and its files`() = runTest {
        publish(release(57))
        updater().start()
        val updated = updater(installed = 57)
        updated.start()
        assertEquals(UpdateState.Idle, updated.state.value)
        assertFalse(files.exists(directory))
    }

    @Test
    fun `a check asked for during a silent one gets its answer`() = runTest {
        goOffline()
        val updater = updater(io = StandardTestDispatcher(testScheduler))
        val start = launch { updater.start() }
        val check = launch { updater.check() }
        start.join()
        check.join()
        assertIs<UpdateState.Failed>(updater.state.value)
        assertEquals(1, http.requests.size)
    }

    // Updating

    @Test
    fun `installs the verified download and removes it`() = runTest {
        publish(release(57))
        val updater = updater()
        updater.check()
        updater.update()
        assertEquals(listOf(APK), installer.installed)
        assertEquals(UpdateState.Installing(release(57)), updater.state.value)
        assertNoApkLeft()
    }

    @Test
    fun `an update that ends while something is open waits for another tap`() = runTest {
        publish(release(57))
        var open = true
        val updater = updater(mayClose = { !open })
        updater.check()
        updater.update()
        assertEquals(UpdateState.ReadyToInstall(release(57)), updater.state.value)

        open = false
        testScheduler.advanceUntilIdle()
        assertEquals(emptyList(), installer.installed)

        updater.update()
        assertEquals(listOf(APK), installer.installed)
        assertEquals(1, http.requests.count { it == release(57).apkUrl })
    }

    @Test
    fun `a tap while something is open installs nothing`() = runTest {
        publish(release(57))
        val updater = updater(mayClose = { false })
        updater.check()
        updater.update()
        updater.update()
        assertEquals(UpdateState.ReadyToInstall(release(57)), updater.state.value)
        assertEquals(emptyList(), installer.installed)
    }

    @Test
    fun `a shared game holds up the download's end but not a tap on Install`() = runTest {
        publish(release(57))
        val updater = updater(mayClose = { evenShared -> evenShared })
        updater.check()
        updater.update()
        assertEquals(UpdateState.ReadyToInstall(release(57)), updater.state.value)
        assertEquals(emptyList(), installer.installed)

        updater.update()
        assertEquals(listOf(APK), installer.installed)
    }

    @Test
    fun `a tap on Install after a failed check installs although a game is shared`() = runTest {
        publish(release(57))
        val updater = updater(mayClose = { evenShared -> evenShared })
        updater.check()
        updater.update()
        goOffline()
        updater.check()
        updater.update()
        assertEquals(listOf(APK), installer.installed)
    }

    @Test
    fun `a downloaded file that changed is downloaded again`() = runTest {
        publish(release(57))
        var open = true
        val updater = updater(mayClose = { !open })
        updater.check()
        updater.update()
        files.write(directory / "update.apk") { writeUtf8("x".repeat(APK.size)) }
        open = false
        updater.update()
        assertEquals(listOf(APK), installer.installed)
        assertEquals(2, http.requests.count { it == release(57).apkUrl })
    }

    @Test
    fun `the daily check keeps a downloaded offer ready`() = runTest {
        publish(release(57))
        val updater = updater(mayClose = { false })
        updater.check()
        updater.update()
        clock.time += 25 * HOUR
        updater.start()
        assertEquals(UpdateState.ReadyToInstall(release(57)), updater.state.value)
    }

    @Test
    fun `installs the offered release although a newer one is out`() = runTest {
        publish(release(57))
        val updater = updater()
        updater.check()
        publish(release(58, "even newer".encodeUtf8()), "even newer".encodeUtf8())
        updater.update()
        assertEquals(listOf(APK), installer.installed)
    }

    @Test
    fun `reports progress`() = runTest {
        val apk = ByteArray(256 * 1024) { it.toByte() }.toByteString()
        publish(release(57, apk), apk)
        lateinit var updater: Updater
        val seen = mutableListOf<UpdateState>()
        val watched = Http { url ->
            object : ForwardingSource(http.get(url)) {
                override fun read(sink: Buffer, byteCount: Long): Long {
                    seen += updater.state.value
                    return super.read(sink, byteCount)
                }
            }
        }
        updater = updater(http = watched)
        updater.check()
        updater.update()
        val percents = seen.filterIsInstance<UpdateState.Downloading>().map { it.percent }
        assertEquals(0, percents.first())
        assertEquals(100, percents.last())
        assertEquals(percents.sorted(), percents)
        assertTrue(percents.any { it in 1..99 }, "$percents")
    }

    @Test
    fun `refuses a download with the wrong hash`() = runTest {
        refuses("not the new one".encodeUtf8(), "The download failed: the file is not the published one.")
    }

    @Test
    fun `refuses a download that is too short or too long`() = runTest {
        refuses(APK.substring(1), "The download failed: the file has the wrong size.")
        refuses((APK.utf8() + "!").encodeUtf8(), "The download failed: the file has the wrong size.")
    }

    private suspend fun refuses(apk: ByteString, reason: String) {
        publish(release(57), apk)
        val updater = updater()
        updater.check()
        updater.update()
        assertEquals(UpdateState.Failed(reason, release(57)), updater.state.value)
        assertEquals(emptyList(), installer.installed)
        assertNoApkLeft()
    }

    @Test
    fun `a failed download can be tried again`() = runTest {
        publish(release(57))
        http.fail(release(57).apkUrl, UnknownHostException("github.com"))
        val updater = updater()
        updater.check()
        updater.update()
        assertEquals(
            UpdateState.Failed("The download failed: no connection to GitHub.", release(57)),
            updater.state.value,
        )

        publish(release(57))
        updater.update()
        assertEquals(listOf(APK), installer.installed)
    }

    @Test
    fun `a failed installation gives Android's reason and can be tried again`() = runTest {
        publish(release(57))
        installer.failure = "The installation was cancelled."
        val updater = updater()
        updater.check()
        updater.update()
        assertEquals(UpdateState.Failed("The installation was cancelled.", release(57)), updater.state.value)
        assertNoApkLeft()

        installer.failure = null
        updater.update()
        assertEquals(UpdateState.Installing(release(57)), updater.state.value)
    }

    @Test
    fun `an installation Android never reports on ends with a reason and can be tried again`() = runTest {
        publish(release(57))
        installer.silent = true
        val updater = updater()
        updater.check()
        updater.update() // virtual time runs on until the limit
        assertEquals(INSTALL_LIMIT.inWholeMilliseconds, testScheduler.currentTime)
        val failed = UpdateState.Failed("Android did not finish the installation.", release(57))
        assertEquals(failed, updater.state.value)
        assertNoApkLeft()

        installer.report.complete(null)
        testScheduler.advanceUntilIdle()
        assertEquals(failed, updater.state.value)

        installer.silent = false
        updater.update()
        assertEquals(UpdateState.Installing(release(57)), updater.state.value)
    }

    @Test
    fun `the limit does not run while Android asks the user`() = runTest {
        publish(release(57))
        installer.silent = true
        val updater = updater()
        updater.check()
        val update = launch { updater.update() }
        runCurrent()
        installer.awaitingUser.value = true
        advanceTimeBy(1.hours)
        assertEquals(UpdateState.Installing(release(57)), updater.state.value)

        installer.awaitingUser.value = false
        advanceTimeBy(INSTALL_LIMIT - 1.seconds)
        assertEquals(UpdateState.Installing(release(57)), updater.state.value)
        update.join()
        assertIs<UpdateState.Failed>(updater.state.value)
    }

    @Test
    fun `Android's report after the user answered is taken`() = runTest {
        publish(release(57))
        installer.silent = true
        val updater = updater()
        updater.check()
        val update = launch { updater.update() }
        runCurrent()
        installer.awaitingUser.value = true
        advanceTimeBy(1.hours)
        installer.awaitingUser.value = false
        installer.report.complete("The installation was cancelled.")
        update.join()
        assertEquals(UpdateState.Failed("The installation was cancelled.", release(57)), updater.state.value)
    }

    @Test
    fun `without permission to install it opens the setting before downloading`() = runTest {
        publish(release(57))
        installer.allowed = false
        val updater = updater()
        updater.check()
        updater.update()
        assertTrue(installer.settingsOpened)
        assertEquals(release(57), assertIs<UpdateState.Failed>(updater.state.value).release)
        assertFalse(release(57).apkUrl in http.requests)

        installer.allowed = true
        updater.update()
        assertEquals(listOf(APK), installer.installed)
    }

    private fun assertNoApkLeft() = assertEquals(emptyList(), files.list(directory).filter { it.name.endsWith(".apk") })
}

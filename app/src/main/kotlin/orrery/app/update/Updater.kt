package orrery.app.update

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.blackholeSink
import okio.buffer
import orrery.store.Clock
import orrery.store.Http
import orrery.store.SettingsFile

private const val CHECK_INTERVAL = 24 * 60 * 60 * 1000L

/** Android can still block the network while an app starts. */
private val RETRY_AFTER = listOf(5.seconds, 30.seconds)
private const val CHUNK = 64 * 1024L

/** How long Android may take over an installation while it is not asking the user anything. */
internal val INSTALL_LIMIT = 2.minutes

/**
 * Finds, downloads and installs newer releases.
 *
 * Call it from one thread; blocking work moves to [io].
 *
 * @param mayClose whether the app may close now, as installing makes it do; `evenShared` when somebody asked for it who
 *   was told that this disconnects a shared game
 * @param directory holds only the updater's files and is deleted when there is nothing to offer
 */
class Updater(
    private val installedVersion: Int,
    private val http: Http,
    private val clock: Clock,
    private val settings: SettingsFile,
    private val fileSystem: FileSystem,
    private val directory: Path,
    private val installer: Installer,
    private val mayClose: suspend (evenShared: Boolean) -> Boolean,
    private val io: CoroutineContext,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** The offer survives a restart, which the daily check alone would hide until the next day. */
    private val offer = directory / "offer.json"
    private val apk = directory / "update.apk"

    private var looking = false

    /** What stood when somebody asked for the check that runs, whose failure must be told; null while nobody waits. */
    private var asked: UpdateState? = null

    /** For every app start: shows the known offer and checks once a day. Tries again when that fails, then is silent. */
    suspend fun start() {
        if (startOnce()) return
        for (wait in RETRY_AFTER) {
            delay(wait)
            if (startOnce()) return
        }
    }

    /** False when a check nobody asked for failed. */
    private suspend fun startOnce(): Boolean {
        if (looking || installingOrDownloading()) return true
        looking = true
        return try {
            val (known, due) = withContext(io) { knownOffer() to checkIsDue() }
            if (known != null && _state.value == UpdateState.Idle) _state.value = UpdateState.Available(known)
            if (known != null && asked == UpdateState.Idle) asked = UpdateState.Available(known)
            if (due || asked != null) look() else true
        } finally {
            looking = false
            asked = null
        }
    }

    /** For the user's request: always ends in an answer or a reason. */
    suspend fun check() {
        if (installingOrDownloading()) return
        if (asked == null) asked = _state.value
        _state.value = UpdateState.Checking
        if (looking) return // the running check now answers the user
        looking = true
        try {
            look()
        } finally {
            looking = false
            asked = null
        }
    }

    /**
     * Downloads the release on offer, unless that is done, and installs it. When the app may not close by then,
     * it waits for the next call: an installation never starts on its own. That call is the answer to
     * [UpdateState.ReadyToInstall], which says what becomes of a shared game, so sharing holds it up no more.
     */
    suspend fun update() {
        val release = _state.value.release ?: return
        if (installingOrDownloading()) return
        val wasReady = _state.value.offer() is UpdateState.ReadyToInstall
        if (!installer.mayInstall()) {
            _state.value =
                UpdateState.Failed("Allow this app to install apps in Android's settings, then try again.", release)
            installer.openSettings()
            return
        }
        _state.value = UpdateState.Downloading(release, 0)
        val failure = try {
            withContext(io) { if (!isDownloaded(release)) download(release) }
            if (!mayClose(wasReady)) {
                _state.value = UpdateState.ReadyToInstall(release)
                return
            }
            _state.value = UpdateState.Installing(release)
            installInTime()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // see look()
            "The download failed: ${reason(e)}."
        }
        withContext(io) { discard(apk) }
        if (failure != null) _state.value = UpdateState.Failed(failure, release)
    }

    /** Android does not always report back, and [UpdateState.Installing] keeps every game closed until it does. */
    private suspend fun installInTime(): String? = coroutineScope {
        val installation = async { installer.install(apk) }
        val limit = launch {
            installer.awaitingUser.collectLatest { awaiting ->
                if (awaiting) return@collectLatest
                delay(INSTALL_LIMIT)
                installation.cancel()
            }
        }
        try {
            installation.await()
        } catch (_: CancellationException) {
            ensureActive() // else it was the limit
            "Android did not finish the installation."
        } finally {
            limit.cancel()
        }
    }

    private fun installingOrDownloading() =
        _state.value is UpdateState.Downloading || _state.value is UpdateState.Installing

    /** False when it failed and nobody was told. */
    private suspend fun look(): Boolean {
        val start = _state.value
        val result = try {
            withContext(io) { fetchOffer() }?.let(UpdateState::Available) ?: UpdateState.UpToDate
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Whatever it is: an app that crashes while it looks for its update can never be repaired by one.
            val still = asked?.offer()
            UpdateState.Failed("The check failed: ${reason(e)}.", still?.release, still)
        }
        val silent = asked == null && result is UpdateState.Failed
        val overtaken = asked == null && _state.value != start
        // The same offer again does not undo the download.
        val downloaded = ((asked ?: start).offer() as? UpdateState.ReadyToInstall)
            ?.takeIf { result == UpdateState.Available(it.release) }
        if (!silent && !overtaken) _state.value = downloaded ?: result
        return !silent
    }

    private fun checkIsDue(): Boolean =
        clock.now() - settings.read().lastUpdateCheck !in 0..CHECK_INTERVAL // below 0 the clock was set back

    /** The newest release if it is newer than this app. */
    private fun fetchOffer(): Release? {
        val text = http.get(LATEST_RELEASE_URL).buffer().use { it.readUtf8() }
        val release = Release.parse(text)
        if (release.versionCode > installedVersion) {
            fileSystem.createDirectories(directory)
            fileSystem.write(offer) { writeUtf8(text) }
        } else {
            fileSystem.deleteRecursively(directory)
        }
        settings.update { it.copy(lastUpdateCheck = clock.now()) }
        return release.takeIf { it.versionCode > installedVersion }
    }

    private fun knownOffer(): Release? = try {
        val known = Release.parse(fileSystem.read(offer) { readUtf8() })
        if (known.versionCode > installedVersion) {
            known
        } else { // this app is the update
            fileSystem.deleteRecursively(directory)
            null
        }
    } catch (_: IOException) { // none, or damaged: the next check writes it again
        null
    }

    /** What cannot be deleted now is overwritten or deleted later. */
    private fun discard(path: Path) {
        try {
            fileSystem.delete(path)
        } catch (_: IOException) {
        }
    }

    /** Whether an earlier call left the whole, unchanged file behind. */
    private fun isDownloaded(release: Release): Boolean = try {
        fileSystem.metadataOrNull(apk)?.size == release.size &&
            HashingSource.sha256(fileSystem.source(apk)).use { file ->
                file.buffer().readAll(blackholeSink())
                file.hash.hex() == release.sha256.lowercase()
            }
    } catch (_: IOException) { // download it again
        false
    }

    private fun download(release: Release) {
        fileSystem.createDirectories(directory)
        val body = HashingSource.sha256(http.get(release.apkUrl))
        var size = 0L
        body.use {
            fileSystem.write(apk) {
                while (size <= release.size) {
                    val count = body.read(buffer, CHUNK)
                    if (count == -1L) break
                    emitCompleteSegments()
                    size += count
                    val percent = (size * 100 / release.size).toInt().coerceAtMost(100)
                    _state.value = UpdateState.Downloading(release, percent)
                }
            }
        }
        if (size != release.size) throw IOException("the file has the wrong size")
        if (body.hash.hex() != release.sha256.lowercase()) throw IOException("the file is not the published one")
    }
}

/** What is on offer, whatever has become of a check since. */
private fun UpdateState.offer(): UpdateState? = (this as? UpdateState.Failed)?.still ?: takeIf { it.release != null }

private fun reason(e: Exception): String = when (e) {
    is UnknownHostException, is ConnectException, is NoRouteToHostException, is SocketTimeoutException ->
        "no connection to GitHub"

    else -> e.message ?: "unknown error"
}

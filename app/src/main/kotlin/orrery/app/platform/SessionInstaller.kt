package orrery.app.platform

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.IntentCompat
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okio.Path
import orrery.app.App
import orrery.app.update.Installer

/** Installs through a [PackageInstaller] session, silently where Android allows it. Call it from the main thread. */
class SessionInstaller(private val context: Context) : Installer {
    private class Waiting(val sessionId: Int) {
        val outcome = CompletableDeferred<String?>()
    }

    private val sessions get() = context.packageManager.packageInstaller
    private var waiting: Waiting? = null

    private val _confirmation = MutableStateFlow<Intent?>(null)

    /** Android's question to the user, for the activity to start; it then calls [confirmationShown]. */
    val confirmation: StateFlow<Intent?> = _confirmation.asStateFlow()

    fun confirmationShown() {
        _confirmation.value = null
    }

    private val _awaitingUser = MutableStateFlow(false)
    override val awaitingUser: StateFlow<Boolean> = _awaitingUser.asStateFlow()

    /**
     * For when the activity is in front, so no confirmation is over it: it was answered, or left in a way that
     * Android does not report. One that is still to be shown keeps the user awaited.
     */
    fun confirmationClosed() {
        if (_confirmation.value == null) _awaitingUser.value = false
    }

    override fun mayInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    override fun openSettings() {
        val page =
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
        try {
            context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // The updater's message already names the setting.
        }
    }

    override suspend fun install(apk: Path): String? = try {
        val current = Waiting(withContext(Dispatchers.IO) { stage(apk.toFile()) })
        waiting = current
        withContext(Dispatchers.IO) { commit(current.sessionId) }
        current.outcome.await()
    } catch (e: IOException) {
        refusal(e)
    } catch (e: SecurityException) {
        refusal(e)
    } catch (e: CancellationException) { // is an IllegalStateException too
        throw e
    } catch (e: IllegalStateException) {
        refusal(e)
    } finally {
        // Without an outcome it was given up, and must not happen later, in the middle of a game.
        waiting?.takeUnless { it.outcome.isCompleted }?.let { abandon(it.sessionId) }
        waiting = null
        _confirmation.value = null
        _awaitingUser.value = false
    }

    private fun abandon(sessionId: Int) {
        try {
            sessions.abandonSession(sessionId)
        } catch (_: SecurityException) {
            // Android has already closed it.
        }
    }

    private fun stage(apk: File): Int {
        // What an earlier, unfinished try left behind.
        sessions.mySessions.forEach { sessions.abandonSession(it.sessionId) }

        val params = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = sessions.createSession(params)
        sessions.openSession(id).use { session ->
            session.openWrite("update.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
        }
        return id
    }

    private fun commit(sessionId: Int) {
        // Mutable, because Android adds the status to it.
        val status = PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(context, InstallStatusReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        sessions.openSession(sessionId).use { it.commit(status.intentSender) }
    }

    internal fun onStatus(report: Intent) {
        val current = waiting ?: return
        if (report.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != current.sessionId) return
        val message = report.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (val status = report.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> current.outcome.complete(null)

            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val question = IntentCompat.getParcelableExtra(report, Intent.EXTRA_INTENT, Intent::class.java)
                if (question !=
                    null
                ) {
                    _awaitingUser.value = true
                    _confirmation.value = question
                } else {
                    current.outcome.complete(installFailure(status, message))
                }
            }

            else -> current.outcome.complete(installFailure(status, message))
        }
    }
}

/** Not exported: only Android reaches it, through the session's PendingIntent. */
class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as App).graph.installer.onStatus(intent)
    }
}

private fun refusal(e: Exception) = "Android refused the installation: ${e.message ?: e.javaClass.simpleName}."

internal fun installFailure(status: Int, message: String?): String = when (status) {
    PackageInstaller.STATUS_FAILURE_ABORTED -> "The installation was cancelled."
    PackageInstaller.STATUS_FAILURE_BLOCKED -> "This device blocked the installation."
    PackageInstaller.STATUS_FAILURE_CONFLICT -> "The update is signed differently or clashes with another app."
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "The update does not run on this device."
    PackageInstaller.STATUS_FAILURE_INVALID -> "Android could not read the update."
    PackageInstaller.STATUS_FAILURE_STORAGE -> "There is not enough free storage."
    PackageInstaller.STATUS_FAILURE_TIMEOUT -> "Android took too long to install the update."
    else -> "The installation failed: ${message ?: "Android gave no reason"}."
}

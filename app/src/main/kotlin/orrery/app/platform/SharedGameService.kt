package orrery.app.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import java.util.logging.Level
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import orrery.app.App
import orrery.app.Keep
import orrery.app.MainActivity
import orrery.app.Notices
import orrery.app.R
import orrery.app.logger
import orrery.app.quit

private const val ONGOING = 1
private const val CALL = 2
private const val ONGOING_CHANNEL = "shared"
private const val CALL_CHANNEL = "turn"
private const val QUIT = "orrery.app.QUIT"

/** Longer than an evening. The service releases the lock; this is for a fault that keeps it from doing so. */
private val LONGEST = 12.hours

/** The app takes the call away; this is for one that Android has ended. */
private val STALE = 30.minutes

/** Milliseconds off and on, in turn. */
private val BUZZ = longArrayOf(0, 250, 150, 250)

/** In case the reason to run has gone before Android got to start the service, which then has to show something. */
private val ENDING = Keep("Shared game", "Ending.", "Disconnect", 0.hours)

class AndroidNotices(private val context: Context) : Notices {
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    override fun serve() {
        try {
            context.startForegroundService(Intent(context, SharedGameService::class.java))
        } catch (e: IllegalStateException) { // The app went out of sight just now.
            logger.log(Level.WARNING, "The shared game is not kept running", e)
        }
    }

    override fun ring(words: String, alert: Boolean) {
        // Felt and not heard: the app makes no sound (docs/UX.md). Made at the first call, not before.
        val channel = NotificationChannel(CALL_CHANNEL, "Your turn", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = BUZZ
        }
        notifications.createNotificationChannel(channel)
        val open = Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN_GAME)
        val notification = context.notification(CALL_CHANNEL, words, open)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setSilent(!alert)
            .setTimeoutAfter(STALE.inWholeMilliseconds)
            .build()
        // Without the permission Android drops it.
        notifications.notify(CALL, notification)
    }

    override fun hush() = notifications.cancel(CALL)
}

/** What both notifications share: a tap opens the app, and the lock screen shows what the table may know. */
private fun Context.notification(channel: String, title: String, open: Intent): NotificationCompat.Builder =
    NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

/**
 * Keeps the process of a shared game running while the app is out of sight (docs/SYNC.md). What it shows, and when it
 * ends, [orrery.app.Background] decides.
 */
class SharedGameService : Service() {
    private val graph get() = (application as App).graph
    private var watching: Job? = null
    private var awake: PowerManager.WakeLock? = null

    /** Of the last start that has come. Stopping by it leaves one alone that is still on its way, which must be answered. */
    private var latest = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latest = startId
        if (intent?.action == QUIT) {
            graph.scope.launch { graph.app.await().sharing.quit() }
            // From a notification that outlived its service, or one that is ending: this must not leave it running.
            if (watching == null || graph.background.keep.value == null) stopSelfResult(latest)
            return START_NOT_STICKY
        }
        startForeground(
            ONGOING,
            ongoing(graph.background.keep.value ?: ENDING),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        if (watching == null) {
            watching = graph.scope.launch { watch() }
        } else if (graph.background.keep.value == null) {
            // It was on its way when the watch stopped the service, which therefore still runs.
            stopSelfResult(latest)
        }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        val sharing = graph.app.await().sharing
        sharing.keep(true)
        combine(graph.background.keep, sharing.seen, ::Pair).collect { (keep, seen) ->
            if (keep == null) {
                stopSelfResult(latest)
            } else {
                getSystemService(NotificationManager::class.java).notify(ONGOING, ongoing(keep))
            }
            // While the app is visible the screen is on, and so is the processor.
            stayAwake(keep != null && !seen)
        }
    }

    private fun ongoing(keep: Keep): Notification {
        val channel = NotificationChannel(ONGOING_CHANNEL, "Shared game", NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val quit = Intent(this, SharedGameService::class.java).setAction(QUIT)
        // The launcher's own intent: the app comes back as it was left, table view and an open sheet included.
        val back = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return notification(ONGOING_CHANNEL, keep.title, back)
            .setContentText(keep.text)
            .addAction(0, keep.action, PendingIntent.getService(this, 0, quit, PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /**
     * Without this the processor sleeps with the screen off: the beats that show the host that this device is there
     * stop, and it counts as gone after a few seconds.
     */
    private fun stayAwake(wanted: Boolean) {
        val lock = awake ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "orrery:shared-game")
            .apply { setReferenceCounted(false) }
            .also { awake = it }
        if (wanted) {
            lock.acquire(LONGEST.inWholeMilliseconds)
        } else if (lock.isHeld) {
            lock.release()
        }
    }

    override fun onDestroy() {
        watching?.cancel()
        stayAwake(false)
        graph.scope.launch { graph.app.await().sharing.keep(false) }
        super.onDestroy()
    }
}

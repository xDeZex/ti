package orrery.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.logging.Level
import orrery.game.SeatId

private const val PREFERENCES = "calls"
private const val ASKED = "asked"

/**
 * For the moment a player claims a seat: the returned function asks Android to let the app call them outside of it.
 * It asks once on a device; a refusal, or a question swiped away, costs only those calls and is left at that.
 */
@Composable
fun rememberCallPermission(): () -> Unit {
    val context = LocalContext.current
    // Whatever the answer: the app is the same, and Android keeps it.
    val question = rememberLauncherForActivityResult(RequestPermission()) {}
    return remember(context, question) {
        {
            // Android 12 has no such question: notifications are on.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && context.isToBeAsked()) {
                question.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

/** [claim], and with the first seat that is claimed the question whether the app may call its player. */
@Composable
internal fun askingToCall(claim: (Set<SeatId>) -> Unit): (Set<SeatId>) -> Unit {
    val ask = rememberCallPermission()
    return { seats ->
        claim(seats)
        if (seats.isNotEmpty()) ask()
    }
}

/**
 * Leads to the settings where the app may be allowed to call its players outside of it; null while it is. Looked at again
 * whenever the app comes to the front, as after the question or those settings.
 */
@Composable
internal fun wayToAllowCalls(): (() -> Unit)? {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(context) {
        allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose {}
    }
    if (allowed) return null
    return {
        val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        try {
            context.startActivity(settings)
        } catch (e: ActivityNotFoundException) {
            logger.log(Level.WARNING, "This device has no settings for notifications", e)
        }
    }
}

/** True the first time only, unless the permission is there already. */
private fun Context.isToBeAsked(): Boolean {
    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return false
    val preferences = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    if (preferences.getBoolean(ASKED, false)) return false
    preferences.edit { putBoolean(ASKED, true) }
    return true
}

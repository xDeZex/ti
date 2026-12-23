package orrery.app.update

import kotlinx.coroutines.flow.StateFlow
import okio.Path

interface Installer {
    /** Whether the user lets this app install apps. */
    fun mayInstall(): Boolean

    /** Opens the Android setting behind [mayInstall]. */
    fun openSettings()

    /** Whether [install] is waiting for the user to answer Android's own question, which may take any time. */
    val awaitingUser: StateFlow<Boolean>

    /**
     * Replaces this app with [apk]. Returns why that failed, as a sentence, or null when it did not.
     * Cancelling it takes the installation back, as far as Android still allows.
     */
    suspend fun install(apk: Path): String?
}

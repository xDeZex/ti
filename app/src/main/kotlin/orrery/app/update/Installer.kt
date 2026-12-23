package orrery.app.update

import okio.Path

interface Installer {
    /** Whether the user lets this app install apps. */
    fun mayInstall(): Boolean

    /** Opens the Android setting behind [mayInstall]. */
    fun openSettings()

    /** Replaces this app with [apk]. Returns why that failed, as a sentence, or null when it did not. */
    suspend fun install(apk: Path): String?
}

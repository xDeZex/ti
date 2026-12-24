package orrery.app.update

sealed interface UpdateState {
    /** The release on offer, as long as there is one. */
    val release: Release? get() = null

    data object Idle : UpdateState

    data object Checking : UpdateState

    data object UpToDate : UpdateState

    data class Available(override val release: Release) : UpdateState

    data class Downloading(override val release: Release, val percent: Int) : UpdateState

    /** Downloaded while something was open on the screen or a game was shared, so installing needs another tap. */
    data class ReadyToInstall(override val release: Release) : UpdateState

    /** Android has the APK. It ends this process when it replaces the app, so success is never seen here. */
    data class Installing(override val release: Release) : UpdateState

    /**
     * [reason] is a sentence for the user. When it was a check that failed, [still] is the offer from before it, which
     * stands; without one there is no [release].
     */
    data class Failed(val reason: String, override val release: Release?, val still: UpdateState? = null) : UpdateState
}

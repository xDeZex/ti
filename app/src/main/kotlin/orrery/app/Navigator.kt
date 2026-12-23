package orrery.app

import androidx.compose.runtime.mutableStateListOf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Saved by name, so a start after an update may meet a name it does not know; it then begins at home. */
@Serializable
sealed interface Screen {
    @Serializable
    @SerialName("home")
    data object Home : Screen

    @Serializable
    @SerialName("about")
    data object About : Screen

    @Serializable
    @SerialName("setup")
    data object Setup : Screen

    @Serializable
    @SerialName("archive")
    data object Archive : Screen

    @Serializable
    @SerialName("galaxy")
    data object Galaxy : Screen

    /** The reference, opened from home, outside any game. */
    @Serializable
    @SerialName("library")
    data object Library : Screen

    /** The combat odds, opened from home, outside any game. */
    @Serializable
    @SerialName("battle")
    data object Battle : Screen

    /** Shows the open game. */
    @Serializable
    sealed interface InGame : Screen

    @Serializable
    @SerialName("now")
    data object Now : InGame

    @Serializable
    @SerialName("score")
    data object Score : InGame

    @Serializable
    @SerialName("players")
    data object Players : InGame

    @Serializable
    @SerialName("tools")
    data object Tools : InGame

    @Serializable
    @SerialName("seats")
    data object Seats : InGame

    @Serializable
    @SerialName("table")
    data object Table : InGame

    @Serializable
    @SerialName("combat")
    data object Combat : InGame

    @Serializable
    @SerialName("reference")
    data object Reference : InGame

    @Serializable
    @SerialName("laws")
    data object Laws : InGame

    @Serializable
    @SerialName("frontier")
    data object Frontier : InGame

    @Serializable
    @SerialName("timeline")
    data object Timeline : InGame
}

/** The back stack: home at the bottom, the visible screen on top. [onChange] hears of every move. */
class Navigator(start: List<Screen> = listOf(Screen.Home), private val onChange: (List<Screen>) -> Unit = {}) {
    private val stack = mutableStateListOf<Screen>().apply { addAll(start.ifEmpty { listOf(Screen.Home) }) }

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun open(screen: Screen) = change { stack.add(screen) }

    fun back() = change {
        // Not removeLast(): with JDK 21 that compiles to a List method Android has only since API 35.
        if (canGoBack) stack.removeAt(stack.lastIndex)
    }

    fun home() = change { stack.removeRange(1, stack.size) }

    /** One of the four destinations of a game. Back leads from it to Now, and from Now home. */
    fun switchTo(destination: Screen.InGame) = change {
        stack.removeRange(1, stack.size)
        stack.add(Screen.Now)
        if (destination != Screen.Now) stack.add(destination)
    }

    private fun change(move: () -> Unit) {
        move()
        onChange(stack.toList())
    }

    companion object {
        fun write(screens: List<Screen>): String = Json.encodeToString(screens)

        /** Null when [text] names a screen this app does not have. */
        fun read(text: String): List<Screen>? = try {
            Json.decodeFromString<List<Screen>>(text)
        } catch (_: SerializationException) {
            null
        }
    }
}

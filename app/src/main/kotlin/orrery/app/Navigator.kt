package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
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

    /** The sides of a fight, opened from home, outside any game. */
    @Serializable
    @SerialName("battle")
    data object Battle : Screen

    /** What is likely for the sides opened from home. A start never returns here, so it is not saved. */
    @Serializable
    @SerialName("home-odds")
    data object HomeOdds : Screen

    /** Joining a game that another device shares. */
    @Serializable
    @SerialName("join")
    data object Join : Screen

    /** A battle played out, over the sides opened from home. */
    @Serializable
    @SerialName("skirmish")
    data object Skirmish : Screen

    /** Shows the open game. */
    @Serializable
    sealed interface InGame : Screen

    /** One of the four places of a game that are always a tap away. Every other screen of it is a tool. */
    @Serializable
    sealed interface Destination : InGame

    @Serializable
    @SerialName("now")
    data object Now : Destination

    @Serializable
    @SerialName("score")
    data object Score : Destination

    @Serializable
    @SerialName("players")
    data object Players : Destination

    @Serializable
    @SerialName("tools")
    data object Tools : Destination

    @Serializable
    @SerialName("seats")
    data object Seats : InGame

    @Serializable
    @SerialName("table")
    data object Table : InGame

    @Serializable
    @SerialName("combat")
    data object Combat : InGame

    /** What is likely for the sides of a game. A start never returns here either. */
    @Serializable
    @SerialName("odds")
    data object Odds : InGame

    /** A battle played out, over the sides of a game. */
    @Serializable
    @SerialName("fight")
    data object Fight : InGame

    @Serializable
    @SerialName("reference")
    data object Reference : InGame

    /**
     * The reference open on the entry of the faction that [seat] plays, reached from that seat's sheet. A screen of its
     * own, so that [Reference] is saved as it always was; an app without it starts at home.
     */
    @Serializable
    @SerialName("faction-entry")
    data class FactionEntry(val faction: String, val seat: Int) : InGame

    @Serializable
    @SerialName("laws")
    data object Laws : InGame

    @Serializable
    @SerialName("frontier")
    data object Frontier : InGame

    @Serializable
    @SerialName("timeline")
    data object Timeline : InGame

    @Serializable
    @SerialName("devices")
    data object Devices : InGame

    @Serializable
    @SerialName("timer")
    data object Timer : InGame
}

/** The back stack: home at the bottom, the visible screen on top. [onChange] hears of every move. */
class Navigator(start: List<Screen> = listOf(Screen.Home), private val onChange: (List<Screen>) -> Unit = {}) {
    private val stack = mutableStateListOf<Screen>().apply { addAll(start.ifEmpty { listOf(Screen.Home) }) }

    /** From home to the visible screen. */
    val screens: List<Screen> get() = stack

    /** How often a destination was gone to: each time its screen and those over it start afresh. */
    var visits by mutableIntStateOf(0)
        private set

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    /** The destination the visible screen of a game belongs to: the one it is, or the one it was opened from. */
    val destination: Screen.Destination get() = stack.filterIsInstance<Screen.Destination>().lastOrNull() ?: Screen.Now

    fun open(screen: Screen) = change { stack.add(screen) }

    /** To [screen]: back to it where it lies right under this one, so that the two do not pile up. */
    fun openOrReturn(screen: Screen) = if (stack.getOrNull(stack.lastIndex - 1) == screen) back() else open(screen)

    fun back() = change {
        // Not removeLast(): with JDK 21 that compiles to a List method Android has only since API 35.
        if (canGoBack) stack.removeAt(stack.lastIndex)
    }

    fun home() = change { stack.removeRange(1, stack.size) }

    /** To a destination of a game. Back leads from it to Now, and from Now home. */
    fun switchTo(destination: Screen.InGame) = change {
        visits++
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

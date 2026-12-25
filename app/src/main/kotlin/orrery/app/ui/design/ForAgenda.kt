package orrery.app.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import orrery.game.agenda.onTable
import orrery.game.log.GameState

/**
 * What is open or typed over the agenda on the table, there again after a kill. It starts over with another agenda and
 * whenever a vote or a rider changes; what is saved says what it belongs to, as it is brought back whatever the inputs.
 */
@Composable
inline fun <reified T> rememberForAgenda(state: GameState, initial: T): MutableState<T> =
    rememberForAgenda(state, initial, serializer<T>())

@Composable
fun <T> rememberForAgenda(state: GameState, initial: T, serializer: KSerializer<T>): MutableState<T> {
    val agenda = listOf(state.onTable(), state.agenda.open).toString()
    val saver = listSaver<MutableState<T>, String>(
        save = { listOf(agenda, Json.encodeToString(serializer, it.value)) },
        restore = { (of, value) ->
            if (of == agenda) mutableStateOf(Json.decodeFromString(serializer, value)) else null
        },
    )
    return rememberSaveable(agenda, saver = saver) { mutableStateOf(initial) }
}

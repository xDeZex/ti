package orrery.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import orrery.app.ui.combat.due
import orrery.game.SeatId
import orrery.game.agenda.voter
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.pickingSeat
import orrery.game.round.secondariesOwed
import orrery.game.round.turnId
import orrery.game.score.isOver
import orrery.game.setup.nameOf

/**
 * The game waits for a player of this device.
 *
 * @property key another one for each new call; the same for as long as one holds, though its [words] may change
 * @property words whom, and for what: "Ben: your turn"
 */
data class Call(val key: String, val words: String)

/** Something the game waits for [seat] to do. [what] tells it from everything it waited for before. */
internal data class Ask(val seat: SeatId, val what: String)

/** All that the game waits for from a particular player now; several only for a secondary. */
internal fun GameState.asks(): List<Ask> {
    if (isOver()) return emptyList()
    val turn = turnId().run { "$round.$ended" }
    val action = round.strategicAction
    return when (round.phase) {
        Phase.Strategy -> listOfNotNull(pickingSeat()).map { Ask(it, "pick ${round.number}.${round.picks.size}") }

        // While others answer a card, its player waits for them, and has the turn anew once they are done.
        Phase.Action -> if (action == null) {
            listOfNotNull(activeSeat()).map { Ask(it, "turn $turn") }
        } else {
            secondariesOwed().map { Ask(it, "secondary $turn ${action.card.value}") }
        }

        Phase.Status -> emptyList()

        Phase.Agenda -> listOfNotNull(voter()).map { Ask(it, "vote ${agenda.resolved.size} ${agenda.open?.name}") }
    }
}

/** What [asks] are, for whoever reads it without the game in sight. */
private fun GameState.words(asks: List<Ask>): String {
    val played = round.strategicAction?.card
    val agenda = agenda.open?.name.orEmpty()
    val what = when (round.phase) {
        Phase.Strategy -> "pick a strategy card"

        Phase.Action, Phase.Status -> if (played == null) {
            "your turn"
        } else {
            "the secondary of ${setup.ruleset.strategyCard(played)?.name ?: "a strategy card"}"
        }

        Phase.Agenda -> if (agenda.isBlank()) "your vote" else "your vote on $agenda"
    }
    return "${asks.joinToString { nameOf(it.seat) }}: $what"
}

/**
 * The call that holds [after] a change, given the one that was [standing]. Only what the game did not wait for [before]
 * is a new call, and none if the change was made [here], by somebody who has this device in hand.
 *
 * @param before null when the game was not open before
 * @param claims the seats whose players play on this device; without any, nobody is called
 * @param moment which change it is, so that the same turn is another call when it comes back after an undo
 */
internal fun callAfter(
    standing: Call?,
    before: GameState?,
    after: GameState,
    claims: Set<SeatId>,
    here: Boolean,
    moment: Int,
): Call? {
    val asks = after.asks().filter { it.seat in claims }
    val known = before?.asks().orEmpty().toSet()
    return when {
        asks.isEmpty() -> null
        asks.all { it in known } -> standing?.copy(words = after.words(asks))
        here -> null
        else -> Call("${asks.first().what} @$moment", after.words(asks))
    }
}

/**
 * As [callAfter], for the battle [now]. It calls only for what a player alone knows about their ships ([due]); it is one
 * call for as long as that is so, whatever else is done meanwhile.
 */
internal fun battleCallAfter(
    standing: Call?,
    before: SharedBattles.Shown?,
    now: SharedBattles.Shown?,
    game: GameState,
    claims: Set<SeatId>,
): Call? {
    fun asked(shown: SharedBattles.Shown?) = shown?.course?.now?.let { fight ->
        fight.due(game)?.takeIf { it.seat.id in claims }?.let { due ->
            due to
                "battle ${fight.seed} ${fight.round} ${fight.salvos.size} ${due.side} ${fight.step?.let { it::class }}"
        }
    }

    val (due, what) = asked(now) ?: return null
    val words = "${due.seat.name}: ${due.words} in the battle"
    return when {
        asked(before)?.second == what -> standing?.copy(words = words)

        // It has waited since before this device had the game open, and has called then.
        now?.here == true || now?.kept == true -> null

        else -> Call("$what @${now?.id}", words)
    }
}

/**
 * The one call of a device that both the game and the battle in it may wait for. The newer one is said; when it is over
 * the other is still there, but has been felt already.
 *
 * @param last what this gave for the calls before, [lastGame] and [lastBattle]
 */
internal fun oneCall(last: Call?, lastGame: Call?, lastBattle: Call?, game: Call?, battle: Call?): Call? = when {
    battle != null && battle.key != lastBattle?.key -> battle
    game != null && game.key != lastGame?.key -> game
    else -> (battle ?: game)?.let { it.copy(key = last?.key ?: it.key) }
}

/**
 * Follows the open game and the battle in it ([battles], null where none is ever shared), and says when they call. A game that takes no acts, as one that is cut off from its host, starts
 * no call and ends none: what it shows may be long past.
 */
internal fun callsOf(
    session: StateFlow<SessionState?>,
    claims: StateFlow<Claims>,
    battles: SharedBattles?,
    scope: CoroutineScope,
): StateFlow<Call?> {
    val call = MutableStateFlow<Call?>(null)
    scope.launch {
        var before: SessionState? = null
        var battleBefore: SharedBattles.Shown? = null
        var gameCall: Call? = null
        var battleCall: Call? = null
        combine(session, claims, battles?.now ?: flowOf(null)) { state, who, fought ->
            Triple(state, who.mine, fought)
        }.collect { (state, mine, fought) ->
            val last = before?.takeIf { it.id == state?.id }
            val now = state?.takeUnless { it.readOnly } ?: last
            val nextGame = now?.let {
                callAfter(gameCall.takeIf { last != null }, last?.game, it.game, mine, it.here, it.log.records.size)
            }
            val foughtBefore = battleBefore?.takeIf { it.game == now?.id }
            // As with the game, what may be long past changes nothing.
            val isKnown = state?.readOnly == false && battles?.takesActs == true
            val foughtNow = if (!isKnown) foughtBefore else fought?.takeIf { it.game == now?.id }
            val nextBattle = now?.let { battleCallAfter(battleCall, foughtBefore, foughtNow, it.game, mine) }
            call.value = oneCall(call.value, gameCall, battleCall, nextGame, nextBattle)
            gameCall = nextGame
            battleCall = nextBattle
            battleBefore = foughtNow
            before = now
        }
    }
    return call.asStateFlow()
}

package orrery.game.round

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.NaaluTokenSet
import orrery.game.event.Passed
import orrery.game.event.PassedSet
import orrery.game.event.PhaseEntered
import orrery.game.event.RoundEvent
import orrery.game.event.SecondariesClosed
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.event.StatusStepDone
import orrery.game.event.StrategyCardPicked
import orrery.game.event.StrategyCardPlayed
import orrery.game.event.StrategyCardUnplayed
import orrery.game.event.StrategyCardsRenamed
import orrery.game.event.StrategyCardsReturned
import orrery.game.event.StrategyCardsSet
import orrery.game.event.TurnEnded
import orrery.game.event.TurnKept
import orrery.game.log.GameState
import orrery.game.score.isOver
import orrery.game.setup.isEliminated
import orrery.game.setup.seat

@Serializable
enum class Phase {
    @SerialName("strategy")
    Strategy,

    @SerialName("action")
    Action,

    @SerialName("status")
    Status,

    @SerialName("agenda")
    Agenda,
}

/**
 * @property picks who took which strategy card this round
 * @property pickers who picked a card of [picks] for another seat; whoever holds any other card counts as its picker
 * @property tradeGoods what lies on strategy cards nobody took; carried from round to round
 * @property taken what lay on a strategy card before it was taken this round, for putting a pick right
 * @property played the strategy cards used this round
 * @property strategicAction the strategy card being played, until everyone has answered
 * @property playedThisTurn the active seat has taken its strategic action
 * @property turnCard the card of that action, where [playedThisTurn]
 * @property unplayed how many cards played this round a correction has taken back
 * @property lastTurn the seat whose turn ended last in this round; whose turn it is now is the query `activeSeat()`
 * @property turnsEnded how many turns of this round are over
 * @property turn the seat a correction has given the turn to, or left it with, until that turn ends
 * @property speaker null while the first speaker still holds the token; the query is `speaker()`
 * @property orders every seat by initiative as each phase of the game ended, for the ties of that phase
 * @property zeroToken who was given the token with initiative 0; the query is `zeroToken()`
 */
data class RoundState(
    val number: Int = 1,
    val phase: Phase = Phase.Strategy,
    val picks: Map<StrategyCardId, SeatId> = emptyMap(),
    val pickers: Map<StrategyCardId, SeatId> = emptyMap(),
    val tradeGoods: Map<StrategyCardId, Int> = emptyMap(),
    val taken: Map<StrategyCardId, Int> = emptyMap(),
    val played: Set<StrategyCardId> = emptySet(),
    val strategicAction: StrategicAction? = null,
    val playedThisTurn: Boolean = false,
    val turnCard: StrategyCardId? = null,
    val unplayed: Int = 0,
    val lastTurn: SeatId? = null,
    val turnsEnded: Int = 0,
    val turn: SeatId? = null,
    val passed: Set<SeatId> = emptySet(),
    val stepsDone: Set<StatusStep> = emptySet(),
    val speaker: SeatId? = null,
    val zeroToken: SeatId? = null,
    val orders: Map<PhaseOfRound, List<SeatId>> = emptyMap(),
)

data class PhaseOfRound(val round: Int, val phase: Phase)

/** [seat] plays [card]. [answers] says for each follower who has spoken whether they used the secondary. */
data class StrategicAction(
    val seat: SeatId,
    val card: StrategyCardId,
    val answers: Map<SeatId, Boolean> = emptyMap(),
    val speakerGiven: Boolean = false,
)

internal fun reduce(state: GameState, event: RoundEvent, at: Long): RoundState {
    val round = state.round
    // A game that is over stands still, so that reopening it simply continues. Its cards still follow the boxes.
    if (state.isOver() && event !is StrategyCardsRenamed) return round
    return when (event) {
        is StrategyCardPicked -> if (state.mayPick(event)) {
            val goods = round.tradeGoods[event.card]
            round.copy(
                picks = round.picks + (event.card to event.seat),
                pickers = event.by?.takeIf { state.seat(it) != null }
                    ?.let { round.pickers + (event.card to it) } ?: round.pickers,
                tradeGoods = round.tradeGoods - event.card,
                taken = if (goods == null) round.taken else round.taken + (event.card to goods),
            )
        } else {
            round
        }

        is StrategyCardsRenamed -> round.renamed(event.names)

        // The cards are back on the table in the agenda phase.
        is StrategyCardsSet -> if (round.phase != Phase.Agenda) {
            state.cardsSet(event.holders).copy(turn = null)
        } else {
            round
        }

        is StrategyCardsReturned -> if (round.phase == Phase.Strategy) {
            val held = round.picks.filterValues { it == event.seat }.keys
            round.copy(picks = round.picks - held, pickers = round.pickers - held, taken = round.taken - held)
        } else {
            round
        }

        is StrategyCardPlayed -> if (state.mayPlay(event)) {
            round.copy(
                played = round.played + event.card,
                strategicAction = StrategicAction(event.seat, event.card),
                playedThisTurn = true,
                turnCard = event.card,
            )
        } else {
            round
        }

        is StrategyCardUnplayed -> if (event.card in round.played) round.without(event.card) else round

        is SecondaryAnswered -> if (state.mayAnswer(event.seat)) {
            state.goOn { it.copy(answers = it.answers + (event.seat to event.used)) }
        } else {
            round
        }

        is SecondariesClosed -> round.copy(strategicAction = null)

        is TurnEnded -> if (state.mayAct(event.seat)) round.turnOver(event.seat) else round

        is Passed -> if (state.mayAct(event.seat)) {
            round.turnOver(event.seat).copy(passed = round.passed + event.seat)
        } else {
            round
        }

        is PhaseEntered -> when (event.phase) {
            Phase.Strategy -> RoundState(
                number = round.number + 1,
                tradeGoods = round.tradeGoods,
                speaker = round.speaker,
                zeroToken = round.zeroToken.takeIf { state.zeroTokenOwner() == null },
            )

            Phase.Action -> round.copy(phase = Phase.Action, tradeGoods = state.tradeGoodsAfterPicks())

            // The strategy cards are back on the table, so the speaker's order counts again.
            Phase.Agenda -> round.copy(
                phase = Phase.Agenda,
                strategicAction = null,
                picks = emptyMap(),
                pickers = emptyMap(),
                taken = emptyMap(),
            )

            // Passing was about turns, and there are none now.
            Phase.Status -> round.copy(phase = Phase.Status, strategicAction = null, passed = emptySet())
        }.copy(orders = round.orders + (PhaseOfRound(round.number, round.phase) to state.turnOrder()))

        is StatusStepDone -> if (event.step in state.stepsToDo()) {
            round.copy(stepsDone = round.stepsDone + event.step)
        } else {
            round
        }

        is SpeakerSet -> when {
            state.seat(event.seat) == null -> round

            // The token leaving an eliminated seat is not the choice a strategy card asks for.
            state.isEliminated(state.speaker()) -> round.copy(speaker = event.seat)

            else -> state.goOn { it.copy(speakerGiven = true) }.copy(speaker = event.seat)
        }

        is NaaluTokenSet -> if (event.seat == null || state.seat(event.seat) != null) {
            round.copy(zeroToken = event.seat)
        } else {
            round
        }

        is ActiveSeatSet -> if (state.mayAct(event.seat)) {
            round.copy(turn = event.seat, strategicAction = null, playedThisTurn = false)
        } else {
            round
        }

        is TurnKept -> if (state.mayAct(event.seat)) round.copy(turn = event.seat) else round

        is PassedSet -> when {
            round.phase != Phase.Action || state.seat(event.seat) == null -> round

            event.passed -> round.copy(
                passed = round.passed + event.seat,
                turn = round.turn.takeIf { it != event.seat },
            )

            else -> round.copy(passed = round.passed - event.seat)
        }
    }
}

private fun RoundState.renamed(names: Map<StrategyCardId, StrategyCardId>): RoundState {
    fun new(card: StrategyCardId) = names[card] ?: card
    return copy(
        picks = picks.mapKeys { new(it.key) },
        pickers = pickers.mapKeys { new(it.key) },
        tradeGoods = tradeGoods.mapKeys { new(it.key) },
        taken = taken.mapKeys { new(it.key) },
        played = played.map(::new).toSet(),
        turnCard = turnCard?.let(::new),
        strategicAction = strategicAction?.let { it.copy(card = new(it.card)) },
    )
}

private fun RoundState.without(card: StrategyCardId) = copy(
    played = played - card,
    unplayed = unplayed + 1,
    strategicAction = strategicAction?.takeIf { it.card != card },
    playedThisTurn = playedThisTurn && turnCard != card,
)

private fun RoundState.turnOver(seat: SeatId) = copy(
    lastTurn = seat,
    turnsEnded = turnsEnded + 1,
    turn = null,
    strategicAction = null,
    playedThisTurn = false,
)

/** The strategic action after [change]; it is over once nothing about it is open. */
private fun GameState.goOn(change: (StrategicAction) -> StrategicAction): RoundState {
    val action = round.strategicAction ?: return round
    val changed = copy(round = round.copy(strategicAction = change(action)))
    val over = changed.secondariesOwed().isEmpty() && !changed.speakerOwed()
    return if (over) round.copy(strategicAction = null) else changed.round
}

private fun GameState.mayPlay(play: StrategyCardPlayed) =
    play.seat == activeSeat() && unplayedCards(play.seat).any { it.id == play.card }

private fun GameState.mayPick(pick: StrategyCardPicked) = round.phase == Phase.Strategy &&
    seat(pick.seat) != null &&
    pick.card !in round.picks &&
    setup.ruleset.strategyCards().any { it.id == pick.card }

private fun GameState.mayAct(seat: SeatId) = round.phase == Phase.Action && seat(seat) != null && seat !in round.passed

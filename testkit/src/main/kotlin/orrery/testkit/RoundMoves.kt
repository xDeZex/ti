package orrery.testkit

import kotlin.random.Random
import orrery.catalog.StrategyCardId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.NaaluTokenSet
import orrery.game.event.Passed
import orrery.game.event.PassedSet
import orrery.game.event.PhaseEntered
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
import orrery.game.log.setPassed
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.answerSecondary
import orrery.game.round.closeSecondaries
import orrery.game.round.endTurn
import orrery.game.round.finishStatus
import orrery.game.round.finishStep
import orrery.game.round.giveCard
import orrery.game.round.giveSpeaker
import orrery.game.round.giveZeroToken
import orrery.game.round.nextRound
import orrery.game.round.pass
import orrery.game.round.pick
import orrery.game.round.pickTakers
import orrery.game.round.play
import orrery.game.round.putCardBack
import orrery.game.round.startActionPhase
import orrery.game.round.startStatusPhase
import orrery.game.round.swapCards
import orrery.game.round.unplay

/** The trade goods lying on strategy cards, by initiative. */
fun Script.goods() = state.setup.ruleset.strategyCards()
    .mapNotNull { card -> state.round.tradeGoods[card.id]?.let { card.initiative to it } }.toMap()

internal val roundMoves = Moves(
    sensible = listOf(
        { random -> pick(anyCard(random), to = pickTakers().randomOrNull(random)) },
        { startActionPhase() },
        { random -> giveCard(anyCard(random), anySeat(random)) },
        { random -> putCardBack(anyCard(random)) },
        { random -> swapCards(anyCard(random), anyCard(random)) },
        { random -> play(anyCard(random)) },
        { random -> unplay(anyCard(random)) },
        { random -> answerSecondary(anySeat(random), random.nextBoolean()) },
        { closeSecondaries() },
        { random -> giveSpeaker(anySeat(random)) },
        { random -> giveZeroToken(anySeat(random).takeIf { random.nextBoolean() }) },
        { random -> listOf(ActiveSeatSet(anySeat(random))) },
        { random -> setPassed(anySeat(random), random.nextBoolean()) },
        { endTurn() },
        { pass() },
        { startStatusPhase() },
        { random -> finishStep(StatusStep.entries.random(random)) },
        { finishStatus() },
        { nextRound() },
    ),
    senseless = listOf(
        { random -> listOf(StrategyCardPicked(strangeSeat(random), StrategyCardId("none"))) },
        { random -> listOf(StrategyCardPicked(strangeSeat(random), anyCard(random))) },
        { random -> listOf(StrategyCardPlayed(strangeSeat(random), anyCard(random))) },
        { random -> listOf(SecondaryAnswered(strangeSeat(random), random.nextBoolean())) },
        { listOf(SecondariesClosed) },
        { random -> listOf(StrategyCardUnplayed(anyCard(random))) },
        { random -> listOf(StrategyCardsRenamed(mapOf(anyCard(random) to anyCard(random)))) },
        { random -> listOf(StrategyCardsReturned(strangeSeat(random))) },
        { random ->
            val holder = strangeSeat(random).takeIf { random.nextBoolean() }
            listOf(StrategyCardsSet(mapOf(anyCard(random) to holder)))
        },
        { random -> listOf(StatusStepDone(StatusStep.entries.random(random))) },
        { random -> listOf(SpeakerSet(strangeSeat(random))) },
        { random -> listOf(NaaluTokenSet(strangeSeat(random).takeIf { random.nextBoolean() })) },
        { random -> listOf(ActiveSeatSet(strangeSeat(random))) },
        { random -> listOf(TurnKept(strangeSeat(random))) },
        { random -> listOf(PassedSet(strangeSeat(random), random.nextBoolean())) },
        { random -> listOf(TurnEnded(strangeSeat(random))) },
        { random -> listOf(Passed(strangeSeat(random))) },
        { random -> listOf(PhaseEntered(Phase.entries.random(random))) },
    ),
)

private fun GameState.anyCard(random: Random) = setup.ruleset.strategyCards().random(random).id

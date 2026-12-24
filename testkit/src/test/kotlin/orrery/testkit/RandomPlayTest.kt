package orrery.testkit

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.log.Act

class RandomPlayTest {
    @Test
    fun `random play draws the events of every family that has any`() {
        val drawn = (1..200).flatMap { randomGame(it).log.records }
            .filterIsInstance<Act>()
            .flatMap { it.events }
            .mapTo(mutableSetOf()) { it::class.simpleName }
        assertEquals(
            setOf<String?>("GameCreated", "TurnEnded", "Passed", "PhaseEntered", "VpGranted", "VpRevoked") +
                setOf("StrategyCardPicked", "StrategyCardPlayed", "SecondaryAnswered", "SecondariesClosed") +
                setOf("StrategyCardUnplayed") +
                setOf("StrategyCardsSet", "StrategyCardsRenamed", "StrategyCardsReturned") +
                setOf("SpeakerSet", "NaaluTokenSet", "ActiveSeatSet", "TurnKept", "PassedSet", "StatusStepDone") +
                setOf("GameEnded", "GameReopened", "ObjectiveRevealed", "ObjectiveRemoved", "SecretCountSet") +
                setOf(
                    "AgendaOpened",
                    "VoteCast",
                    "VoteChanged",
                    "AgendaResolved",
                    "RiderPlayed",
                    "LawEnacted",
                    "LawRemoved",
                ) +
                setOf("CounterSet", "TechGained", "TechLost", "LeaderSet", "NoteSet") +
                setOf("PlanetGained", "PlanetLost", "PlanetExhaustedSet", "RelicGained", "RelicLost") +
                setOf("SliceClaimed", "BreakthroughSet", "FractureRolled", "FractureOpenSet") +
                setOf("ClockPaused", "ClockResumed", "TimeAway") +
                setOf("TimerSet", "BankChanged", "BanksToppedUp", "DecisionRestarted") +
                setOf("SeatEdited", "RulesetEdited", "EliminatedSet"),
            drawn,
        )
    }
}

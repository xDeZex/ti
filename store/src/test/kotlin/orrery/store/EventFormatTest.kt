package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.catalog.ObjectiveId
import orrery.catalog.StrategyCardId
import orrery.game.GameId
import orrery.game.GrantId
import orrery.game.agenda.Choice
import orrery.game.clock.TimerRules
import orrery.game.event.BankChanged
import orrery.game.event.BanksToppedUp
import orrery.game.event.DecisionRestarted
import orrery.game.event.GameEvent
import orrery.game.event.PassedSet
import orrery.game.event.RiderPlayed
import orrery.game.event.StrategyCardPicked
import orrery.game.event.StrategyCardUnplayed
import orrery.game.event.StrategyCardsRenamed
import orrery.game.event.StrategyCardsReturned
import orrery.game.event.StrategyCardsSet
import orrery.game.event.TimerSet
import orrery.game.event.TurnKept
import orrery.game.event.VoteChanged
import orrery.game.event.VpGranted
import orrery.game.log.Act
import orrery.game.log.Record
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.score.VpSource
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

/** What events look like on disk; a released name or field never changes. */
class EventFormatTest {
    private val fileSystem = FakeFileSystem()
    private val files = GameFiles(fileSystem, "/games".toPath())
    private val id = GameId("one")

    private fun assertSaved(event: GameEvent, json: String) {
        val first = game(seats = 3).log.records.first() as Act
        val act = Act(1, listOf(event))
        files.create(id, first)
        files.append(id, act)
        val line = fileSystem.read("/games/one.jsonl".toPath()) { readUtf8() }.trimEnd().lines().last()
        assertEquals("""{"t":"act","at":1,"events":[$json]}""", line)
        assertEquals(listOf(first, act), files.load(id).log.records)
    }

    @Test
    fun `a changed vote`() = assertSaved(
        VoteChanged(BEN, Choice.Against, 6),
        """{"t":"voteChanged","seat":1,"choice":{"t":"against"},"votes":6}""",
    )

    @Test
    fun `a rider that keeps from voting says so`() = assertSaved(
        RiderPlayed(BEN, Choice.For, barsVote = true),
        """{"t":"riderPlayed","seat":1,"prediction":{"t":"for"},"barsVote":true}""",
    )

    @Test
    fun `a turn kept names its seat`() = assertSaved(TurnKept(BEN), """{"t":"turnKept","seat":1}""")

    @Test
    fun `a strategy card taken back as used names the card`() = assertSaved(
        StrategyCardUnplayed(StrategyCardId("leadership")),
        """{"t":"strategyCardUnplayed","card":"leadership"}""",
    )

    @Test
    fun `a picked strategy card names the picker only where that is another seat`() {
        val card = StrategyCardId("leadership")
        assertSaved(StrategyCardPicked(BEN, card), """{"t":"strategyCardPicked","seat":1,"card":"leadership"}""")
        fileSystem.delete("/games/one.jsonl".toPath())
        assertSaved(
            StrategyCardPicked(BEN, card, by = ANNA),
            """{"t":"strategyCardPicked","seat":1,"card":"leadership","by":0}""",
        )
    }

    @Test
    fun `a point names a round only where it is put right from an earlier one`() {
        val grant = VpGranted(GrantId(2), BEN, VpSource.Objective(ObjectiveId("corner")), 1, capped = true)
        val source = """{"t":"objective","id":"corner"}"""
        val saved = """{"t":"vpGranted","grant":2,"seat":1,"source":$source,"points":1,"capped":true"""
        assertSaved(grant, "$saved}")
        fileSystem.delete("/games/one.jsonl".toPath())
        assertSaved(grant.copy(round = 1), """$saved,"round":1}""")
    }

    @Test
    fun `an undo and a redo say only what differs from a plain one`() {
        val lines = listOf(Undo(1), Undo(1, 3, counted = true), Redo(1), Redo(1, 3)).map(::line)
        val saved = listOf(
            """{"t":"undo","at":1}""",
            """{"t":"undo","at":1,"acts":3,"counted":true}""",
            """{"t":"redo","at":1}""",
            """{"t":"redo","at":1,"acts":3}""",
        )
        assertEquals(saved, lines)
    }

    private fun line(record: Record): String {
        files.create(id, game(seats = 3).log.records.first() as Act)
        return files.append(id, record).also { fileSystem.delete("/games/one.jsonl".toPath()) }
    }

    @Test
    fun `corrected strategy cards name the new holders`() = assertSaved(
        StrategyCardsSet(mapOf(StrategyCardId("trade-pok") to BEN, StrategyCardId("leadership") to null)),
        """{"t":"strategyCardsSet","holders":{"trade-pok":1,"leadership":null}}""",
    )

    @Test
    fun `renamed strategy cards name the old and the new`() = assertSaved(
        StrategyCardsRenamed(mapOf(StrategyCardId("warfare-original") to StrategyCardId("warfare-te"))),
        """{"t":"strategyCardsRenamed","names":{"warfare-original":"warfare-te"}}""",
    )

    @Test
    fun `returned strategy cards name the seat`() = assertSaved(
        StrategyCardsReturned(BEN),
        """{"t":"strategyCardsReturned","seat":1}""",
    )

    @Test
    fun `a seat set as passed is saved as it always was`() = assertSaved(
        PassedSet(BEN, false),
        """{"t":"passedSet","seat":1,"passed":false}""",
    )

    @Test
    fun `the timer set names all it allows`() = assertSaved(
        TimerSet(TimerRules(turn = 1, choice = 2, table = 3, bank = 4, roundBonus = 5)),
        """{"t":"timerSet","rules":{"turn":1,"choice":2,"table":3,"bank":4,"roundBonus":5}}""",
    )

    @Test
    fun `the timer switched off`() = assertSaved(TimerSet(null), """{"t":"timerSet","rules":null}""")

    @Test
    fun `a bank changed`() = assertSaved(BankChanged(BEN, -60_000), """{"t":"bankChanged","seat":1,"millis":-60000}""")

    @Test
    fun `banks topped up`() = assertSaved(BanksToppedUp(60_000), """{"t":"banksToppedUp","millis":60000}""")

    @Test
    fun `a decision started again, of a seat or of the table`() {
        assertSaved(DecisionRestarted(BEN), """{"t":"decisionRestarted","seat":1}""")
        fileSystem.delete("/games/one.jsonl".toPath())
        assertSaved(DecisionRestarted(null), """{"t":"decisionRestarted","seat":null}""")
    }
}

package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.catalog.StrategyCardId
import orrery.game.GameId
import orrery.game.event.GameEvent
import orrery.game.event.PassedSet
import orrery.game.event.StrategyCardsRenamed
import orrery.game.event.StrategyCardsSet
import orrery.game.event.TurnKept
import orrery.game.log.Act
import orrery.testkit.BEN
import orrery.testkit.game

/** What the round's events look like on disk; a released name or field never changes. */
class RoundEventFormatTest {
    private val fileSystem = FakeFileSystem()
    private val files = GameFiles(fileSystem, "/games".toPath())
    private val id = GameId("one")

    /** The line an act of [event] is saved as, after checking that it is read back equal. */
    private fun saved(event: GameEvent): String {
        files.create(id, game(seats = 3).log.records.first() as Act)
        val act = Act(1, listOf(event))
        files.append(id, act)
        assertEquals(act, files.load(id).log.records.last())
        return fileSystem.read("/games/one.jsonl".toPath()) { readUtf8() }.trimEnd().lines().last()
    }

    private fun line(event: String) = """{"t":"act","at":1,"events":[$event]}"""

    @Test
    fun `a turn kept names its seat`() = assertEquals(line("""{"t":"turnKept","seat":1}"""), saved(TurnKept(BEN)))

    @Test
    fun `corrected strategy cards name the new holders`() = assertEquals(
        line("""{"t":"strategyCardsSet","holders":{"trade-pok":1,"leadership":null}}"""),
        saved(StrategyCardsSet(mapOf(StrategyCardId("trade-pok") to BEN, StrategyCardId("leadership") to null))),
    )

    @Test
    fun `renamed strategy cards name the old and the new`() = assertEquals(
        line("""{"t":"strategyCardsRenamed","names":{"warfare-original":"warfare-te"}}"""),
        saved(StrategyCardsRenamed(mapOf(StrategyCardId("warfare-original") to StrategyCardId("warfare-te")))),
    )

    @Test
    fun `a seat set as passed is saved as it always was`() = assertEquals(
        line("""{"t":"passedSet","seat":1,"passed":false}"""),
        saved(PassedSet(BEN, false)),
    )
}

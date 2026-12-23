package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId
import orrery.game.agenda.Choice
import orrery.game.event.GameEvent
import orrery.game.event.RiderPlayed
import orrery.game.event.VoteChanged
import orrery.game.log.Act
import orrery.testkit.BEN
import orrery.testkit.game

/** What the agenda's later events and fields look like in a saved game. */
class AgendaFormatTest {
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
}

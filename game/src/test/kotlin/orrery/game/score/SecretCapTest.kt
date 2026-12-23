package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.ObjectiveId
import orrery.catalog.RelicId
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.log.advise
import orrery.game.sheet.gainRelic
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.game

private val POK = BASE_GAME.copy(pok = true)
private val SECRETS = listOf("fsn", "sar", "csl", "ctr", "ans").map(::ObjectiveId)

class SecretCapTest {
    private fun GameState.codes(command: GameState.() -> List<GameEvent>) =
        advise(this, setup.ruleset, command()).map { it.code }

    @Test
    fun `The Obsidian lets its holder have one secret more`() {
        val play = game(seats = 3, ruleset = POK) {
            act { gainRelic(BEN, RelicId("obsidian")) }
            SECRETS.take(3).forEach { score(BEN, it) }
        }
        assertEquals(emptyList(), play.state.codes { toggleScore(BEN, SECRETS[3]) })
        assertEquals(emptyList(), play.state.codes { setSecretCount(BEN, 4) })
        assertEquals(listOf("secret-cap"), play.state.codes { setSecretCount(BEN, 5) })
        play.score(BEN, SECRETS[3])
        assertEquals(listOf("secret-cap"), play.state.codes { toggleScore(BEN, SECRETS[4]) })
        assertEquals(listOf("secret-cap"), play.state.codes { setSecretCount(ANNA, 4) })
    }
}

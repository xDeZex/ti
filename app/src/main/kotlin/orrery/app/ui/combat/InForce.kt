package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import orrery.catalog.Catalog
import orrery.combat.under
import orrery.combat.unitLaws
import orrery.game.agenda.Choice
import orrery.game.agenda.laws
import orrery.game.log.GameState

private fun GameState.eventsInForce(): Set<String> = setup.ruleset.galacticEventsInPlay().map { it.id.value }.toSet()

private fun GameState.lawsInForce(): Set<String> =
    laws().filter { it.elected != Choice.Against }.mapNotNull { it.card?.value }.toSet()

/** What a fight in [game] is worked out from: the cards as its galactic events and laws have them now. */
internal fun Catalog.atTable(game: GameState?): Catalog =
    if (game == null) this else under(game.eventsInForce(), game.lawsInForce())

/** The same, made once for as long as the events and laws of the [game] stay. */
@Composable
internal fun Catalog.rememberAtTable(game: GameState?): Catalog =
    remember(this, game?.eventsInForce(), game?.lawsInForce()) { atTable(game) }

/**
 * The cards that a battle of [game] may have been begun with, the likeliest first: as the table has them now, as printed
 * (a device whose app knows nothing of events and laws), and as under other unit laws, since these may have changed
 * since the battle began.
 */
internal fun Catalog.tables(game: GameState?): Sequence<Catalog> = sequence {
    yield(atTable(game))
    if (game == null) return@sequence
    yield(this@tables)
    val events = game.eventsInForce()
    val others = game.lawsInForce() - unitLaws
    unitLaws.fold(listOf(emptySet<String>())) { sets, law -> sets + sets.map { it + law } }
        .forEach { yield(under(events, others + it)) }
}

/** What [read] makes of the first of these that it does not fail with; else what the first one failed with. */
internal fun <T> Sequence<Catalog>.firstThatReads(read: (Catalog) -> T): T {
    var failure: RuntimeException? = null
    for (catalog in this) {
        try {
            return read(catalog)
        } catch (e: RuntimeException) {
            if (failure == null) failure = e
        }
    }
    throw checkNotNull(failure)
}

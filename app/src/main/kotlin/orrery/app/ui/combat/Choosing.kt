package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.Padded
import orrery.app.ui.design.Section
import orrery.catalog.RollType
import orrery.combat.Aftermath
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.choosable

/** What the owner of the choice does to the ships. */
internal fun Aftermath.verb(): String = when (this) {
    Aftermath.Repair, Aftermath.SelfRepair -> "Repair"
    Aftermath.Raid -> "Damage"
    Aftermath.Explosion, Aftermath.Barrage -> "Destroy"
}

/** What a roll is for, where it is not the round's own. */
internal fun RollType.said(): String = if (this == RollType.AntiFighterBarrage) " of barrage" else ""

internal fun shipsText(ships: Int) = if (ships == 1) "1 ship" else "$ships ships"

/** The ships that [due] is about, for its side to choose from. Where one is asked for, a tap takes the other's place. */
@Composable
internal fun Choosing(fight: Fight, due: FightStep.Choose, chosen: Set<Int>, onChosen: (Set<Int>) -> Unit) {
    val able = fight.choosable().map { it.id }
    Section("${due.effect.verb()} ${shipsText(due.ships)}") {
        Padded {
            fight.squads(due.on).forEach { squad ->
                squad.ships.forEachIndexed { index, ship ->
                    if (ship.id in able) {
                        ChoiceTile(
                            "${squad.card.name} ${index + 1}",
                            {
                                onChosen(
                                    when {
                                        ship.id in chosen -> chosen - ship.id
                                        due.ships == 1 -> setOf(ship.id)
                                        else -> chosen + ship.id
                                    },
                                )
                            },
                            support = due.on.label,
                            selected = ship.id in chosen,
                        )
                    }
                }
            }
        }
    }
}

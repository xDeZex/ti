package orrery.combat

import orrery.catalog.RollType

/** Whether an owner says which ship Assault Cannon takes. It is no part of any roll. */
private val Fight.isChoosingAssault: Boolean get() = (step as? FightStep.Choose)?.effect == Aftermath.Assault

/** The kind of roll that is due, or else the one whose dice lie there and what comes of them. */
val Fight.rollType: RollType
    get() = when {
        isChoosingAssault -> steps.filterIsInstance<FightStep.Roll>()
            .firstOrNull { toRoll(it.side, it.roll).isNotEmpty() }?.roll ?: RollType.Combat

        // Before the first dice of the round: what fired before it has nothing to do with it any more.
        step !is FightStep.Roll && field == Battlefield.Ground && hasBegun && exchange.round == 0 -> RollType.Combat

        else -> (step as? FightStep.Roll)?.roll ?: salvos.lastOrNull()?.roll ?: RollType.Combat
    }

/** The kind of roll whose hits cards can work on: before a bombardment at the end of a round still those of the round. */
val Fight.rollOfHits: RollType
    get() = if (rollType == RollType.Bombardment && step is FightStep.Roll && hasBegun) RollType.Combat else rollType

/** The kind of roll that cards can work on. Nothing modifies an ambush, so there they are for the round. */
val Fight.changeableRoll: RollType get() = rollOfHits.takeUnless { it == RollType.Ambush } ?: RollType.Combat

/** Nobody has rolled in this round, which is not the first. */
val Fight.isBetweenRounds: Boolean get() = round > 1 && isBeforeRolls

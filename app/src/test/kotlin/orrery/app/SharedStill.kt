package orrery.app

import orrery.game.log.Command

/** A game among several devices in which nothing is heard of the others. */
internal class SharedStill(override val elsewhere: Boolean) : Shared {
    override fun perform(command: Command) = Unit

    override fun undo(acts: Int) = Unit

    override fun redo() = Unit

    override fun saved(line: String) = Unit

    override fun left() = Unit
}

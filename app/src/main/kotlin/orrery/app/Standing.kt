package orrery.app

import orrery.game.GameId
import orrery.store.Membership

/** What this device is to the game [id], and how far that game's time is ahead of this device's. */
internal class Standing(val id: GameId, var member: Membership, var offset: Long = member.offset)

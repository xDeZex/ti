@file:Suppress("ktlint:standard:filename") // The family will grow; its file keeps the name.

package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.PlanetId
import orrery.catalog.RelicId
import orrery.catalog.TechId
import orrery.game.SeatId
import orrery.game.sheet.Counter
import orrery.game.sheet.LeaderStatus

@Serializable
sealed interface SheetEvent : GameEvent

/** The count itself, not the change, so that it also serves as a correction. */
@Serializable
@SerialName("counterSet")
data class CounterSet(val seat: SeatId, val counter: Counter, val value: Int) : SheetEvent

@Serializable
@SerialName("techGained")
data class TechGained(val seat: SeatId, val tech: TechId) : SheetEvent

@Serializable
@SerialName("techLost")
data class TechLost(val seat: SeatId, val tech: TechId) : SheetEvent

/** A planet has one holder: gaining it takes it from whoever had it. */
@Serializable
@SerialName("planetGained")
data class PlanetGained(val seat: SeatId, val planet: PlanetId) : SheetEvent

@Serializable
@SerialName("planetLost")
data class PlanetLost(val seat: SeatId, val planet: PlanetId) : SheetEvent

@Serializable
@SerialName("planetExhausted")
data class PlanetExhaustedSet(val seat: SeatId, val planet: PlanetId, val exhausted: Boolean) : SheetEvent

/** [leader] is the leader's id on the faction sheet. */
@Serializable
@SerialName("leaderSet")
data class LeaderSet(val seat: SeatId, val leader: String, val status: LeaderStatus) : SheetEvent

/** A relic has one holder, like a planet. */
@Serializable
@SerialName("relicGained")
data class RelicGained(val seat: SeatId, val relic: RelicId) : SheetEvent

@Serializable
@SerialName("relicLost")
data class RelicLost(val seat: SeatId, val relic: RelicId) : SheetEvent

/** The whole note; empty removes it. */
@Serializable
@SerialName("noteSet")
data class NoteSet(val seat: SeatId, val text: String) : SheetEvent

package orrery.catalog

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class FactionId(val value: String)

@Serializable
@JvmInline
value class TechId(val value: String)

@Serializable
@JvmInline
value class UnitId(val value: String)

@Serializable
@JvmInline
value class ObjectiveId(val value: String)

@Serializable
@JvmInline
value class VpSourceId(val value: String)

@Serializable
@JvmInline
value class PlanetId(val value: String)

/** A system tile, by the number printed on it. */
@Serializable
@JvmInline
value class TileId(val value: String)

@Serializable
@JvmInline
value class CombatModifierId(val value: String)

@Serializable
@JvmInline
value class AgendaId(val value: String)

@Serializable
@JvmInline
value class RelicId(val value: String)

@Serializable
@JvmInline
value class BreakthroughId(val value: String)

@Serializable
@JvmInline
value class GalacticEventId(val value: String)

@Serializable
@JvmInline
value class ExpeditionSliceId(val value: String)

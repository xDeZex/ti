package orrery.game.event

import kotlinx.serialization.Serializable

/**
 * One fact inside an act. Each family has its file in this package and is changed by its own package's `reduce`.
 *
 * Every event carries a `@SerialName`. Once released, that name and the meaning stay for ever: a new field needs a
 * default, a default never changes, and a different meaning is a new event.
 */
@Serializable
sealed interface GameEvent

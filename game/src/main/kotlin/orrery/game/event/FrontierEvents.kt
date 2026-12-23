@file:Suppress("ktlint:standard:filename") // The family will grow; its file keeps the name.

package orrery.game.event

import kotlinx.serialization.Serializable

@Serializable
sealed interface FrontierEvent : GameEvent

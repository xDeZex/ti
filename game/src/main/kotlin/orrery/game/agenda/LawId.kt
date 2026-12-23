package orrery.game.agenda

import kotlinx.serialization.Serializable

/** A law in play, numbered from 1 within its game. */
@Serializable
@JvmInline
value class LawId(val number: Int)

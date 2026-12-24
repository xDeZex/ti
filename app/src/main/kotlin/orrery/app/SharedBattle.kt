package orrery.app

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import orrery.sync.Reign

/** No table acts more often than this in one battle after another. There is room behind it, so that acts still follow. */
private const val MOST_TURNS = 1_000_000_000
private const val LONGEST_ID = 64

/**
 * Which state of the battle in a game it is.
 *
 * @property reign whose order it is in
 * @property turn counts the states of all battles of the game, also those a step back leads to. So of two devices the
 *   one with the greater stamp knows more, whoever hosts
 * @property id tells the state from every other one, also from one that another device made at the same time. What
 *   somebody does is meant for the state of one id, and so for one line of play
 */
@Serializable
internal data class Stamp(val reign: Reign, val turn: Int, val id: String) : Comparable<Stamp> {
    val sound: Boolean get() = turn >= 1 && id.length in 1..LONGEST_ID

    /** Whether a device can have come by it that is not the one to order. */
    val plausible: Boolean get() = sound && turn <= MOST_TURNS

    /** The id says nothing about which came later. */
    override fun compareTo(other: Stamp): Int = compareValuesBy(this, other, { it.reign }, { it.turn })
}

/**
 * The battle of a shared game as devices tell it each other, and as each keeps it in its file.
 *
 * @property version of the [battle], for a device whose app cannot go on with it. It is ordered, kept and passed on there
 *   all the same
 * @property battle as text, which only an app of this [version] reads; null when there is none
 */
@Serializable
internal data class SharedBattle(val stamp: Stamp, val version: Int, val battle: String? = null) {
    companion object {
        /** Before the first battle of a game. Everything comes after it. */
        val None = SharedBattle(Stamp(Reign(0, ""), 0, ""), version = 0)
    }
}

/**
 * What a joined device tells the host.
 *
 * @property after the id of the state that somebody acted on, which led to [battle]; its stamp is for the host to give,
 *   but for the id. Null when nobody did anything: the device just knows of a later state than the host
 */
@Serializable
internal data class BattleWord(val battle: SharedBattle, val after: String? = null)

private val json = Json { ignoreUnknownKeys = true }

internal fun SharedBattle.encode(): String = json.encodeToString(this)

internal fun BattleWord.encode(): String = json.encodeToString(this)

/** Null when it cannot be read, or cannot have come about. One that says it is later than any can be is the last. */
internal fun readSharedBattle(text: String): SharedBattle? =
    read<SharedBattle>(text)?.takeIf { it == SharedBattle.None || it.stamp.sound }?.capped()

internal fun SharedBattle.capped() = copy(stamp = stamp.copy(turn = minOf(stamp.turn, MOST_TURNS)))

/** As [readSharedBattle]. */
internal fun readBattleWord(text: String): BattleWord? = read<BattleWord>(text)?.takeIf { word ->
    if (word.after == null) word.battle.stamp.plausible else word.battle.stamp.id.length in 1..LONGEST_ID
}

private inline fun <reified T> read(text: String): T? = try {
    json.decodeFromString<T>(text)
} catch (_: IllegalArgumentException) { // SerializationException is one.
    null
}

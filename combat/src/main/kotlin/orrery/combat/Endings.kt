package orrery.combat

import kotlin.random.Random

/** Fights still open below this chance count as undecided. */
private const val NEGLIGIBLE = 1e-12

/** Outcomes this rare are left out; with every outcome the limit allows, they would still not show. */
private const val IGNORED = 1e-16

/** Only sides that hardly ever hit, or repair as fast as they are hit, get this far. */
private const val MAX_ROUNDS = 1000

private fun Battle.round(number: Int) = if (number == 1) firstRound else laterRounds

/** Nobody can hit any more and nothing else changes. */
private fun Battle.isStuck(standing: Standing) = laterRounds.all { step ->
    val onDefender = step.attackerRolls(standing)
    val onAttacker = step.defenderRolls(standing)
    onDefender.misses && onAttacker.misses && step.settle(standing, onAttacker.hits[0], onDefender.hits[0]) == standing
}

/** The chance of every way the battle can end, or null when that takes more than [limit] outcomes. */
internal fun Battle.exactEndings(rounds: Int?, limit: Int): Map<Standing, Double>? {
    val endings = HashMap<Standing, Double>()
    var open: Map<Standing, Double> = mapOf(start to 1.0)
    var work = 0

    fun advance(step: Step): Boolean {
        val next = HashMap<Standing, Double>()
        for ((standing, chance) in open) {
            val onDefender = step.attackerRolls(standing)
            val onAttacker = step.defenderRolls(standing)
            work += onDefender.size * onAttacker.size
            if (work > limit) return false
            for (i in 0 until onDefender.size) {
                for (j in 0 until onAttacker.size) {
                    val share = chance * onDefender.chances[i] * onAttacker.chances[j]
                    if (share < IGNORED) continue
                    next.merge(step.settle(standing, onAttacker.hits[j], onDefender.hits[i]), share, Double::plus)
                }
            }
        }
        open = next
        return true
    }

    fun close(isClosed: (Standing) -> Boolean) {
        val (closed, still) = open.entries.partition { isClosed(it.key) }
        closed.forEach { (standing, chance) -> endings.merge(standing, chance, Double::plus) }
        open = still.associate { it.toPair() }
    }

    for (step in opening) if (!advance(step)) return null
    close(::isOver)
    for (number in 1..(rounds ?: MAX_ROUNDS)) {
        for (step in round(number)) if (!advance(step)) return null
        close(::isOver)
        close(::isStuck)
        if (open.values.sum() < NEGLIGIBLE) break
    }
    close { true }
    val total = endings.values.sum()
    return endings.mapValues { (_, chance) -> chance / total }
}

/** How [trials] battles ended. */
internal fun Battle.simulatedEndings(rounds: Int?, trials: Int, random: Random): Map<Standing, Double> {
    fun play(step: Step, standing: Standing): Standing {
        val onDefender = step.attackerRolls(standing).sample(random)
        val onAttacker = step.defenderRolls(standing).sample(random)
        return step.settle(standing, onAttacker, onDefender)
    }

    fun fight(): Standing {
        var standing = opening.fold(start) { now, step -> play(step, now) }
        for (number in 1..(rounds ?: MAX_ROUNDS)) {
            // What is spent in the first round can still hit when nothing can later.
            if (isOver(standing) || (number > 1 && isStuck(standing))) break
            standing = round(number).fold(standing) { now, step -> play(step, now) }
        }
        return standing
    }

    val endings = HashMap<Standing, Int>()
    repeat(trials) { endings.merge(fight(), 1, Int::plus) }
    return endings.mapValues { (_, count) -> count.toDouble() / trials }
}

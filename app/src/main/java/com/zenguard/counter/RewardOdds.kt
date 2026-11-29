package com.zenguard.counter

import kotlin.random.Random

/** Tokens needed for one spin. One token is earned per completed mala. */
const val SPIN_COST = 10

/**
 * Spin odds live only in this file (tuned quietly on purpose).
 * pick() returns a tier (0 = small, 1 = medium, 2 = jackpot) or -1 for "no win this time".
 */
object RewardOdds {
    private const val WIN_CHANCE = 0.80
    private const val GUARANTEE_AFTER = 2          // dry spins before a win is guaranteed
    private val tierWeights = doubleArrayOf(0.62, 0.30, 0.08)

    fun pick(dryCount: Int, rng: Random = Random.Default): Int {
        if (dryCount < GUARANTEE_AFTER && rng.nextDouble() >= WIN_CHANCE) return -1
        val r = rng.nextDouble()
        var sum = 0.0
        for (i in tierWeights.indices) {
            sum += tierWeights[i]
            if (r < sum) return i
        }
        return 0
    }
}

/**
 * Picks a random reward from the wanted tier. If that tier is empty, falls back to the
 * nearest tier that has rewards (lower tiers first, then higher). Null only if there are no rewards at all.
 */
fun rewardForTier(rewards: List<Reward>, tier: Int): Reward? {
    val order = listOf(tier) + (tier - 1 downTo 0) + (tier + 1..2)
    for (t in order) {
        val candidates = rewards.filter { it.tier == t }
        if (candidates.isNotEmpty()) return candidates.random()
    }
    return null
}
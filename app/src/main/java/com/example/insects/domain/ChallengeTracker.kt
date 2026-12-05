package com.example.insects.domain

class ChallengeTracker(private val type: ChallengeType) {
    private val recentKills = mutableListOf<Long>()

    private var hits = 0
    private var misses = 0
    private var spawnedBugs = 0

    private var maxBugLifetimeMs = 0L

    private var isFailed = false

    fun onBugSpawned() {
        spawnedBugs++
    }

    fun onBugKilled(timestampMs: Long) {
        hits++

        if (type == ChallengeType.KILL_6_IN_2500_MS) {
            recentKills.add(timestampMs)
            if (recentKills.size > 6) {
                recentKills.removeAt(0)
            }
        }
    }

    fun onMiss() {
        misses++
        if (type == ChallengeType.ACCURACY_MAX_2_MISSES && misses > 2) {
            isFailed = true
        }
    }

    fun onBugKilledAfterLifetime(lifetimeMs: Long) {
        if (lifetimeMs > maxBugLifetimeMs) {
            maxBugLifetimeMs = lifetimeMs
        }
        if (type == ChallengeType.NO_BUG_LIVES_OVER_4_SEC && lifetimeMs > 4000) {
            isFailed = true
        }
    }

    fun isFailed(): Boolean = isFailed

    fun isCompleted(): Boolean {
        if (isFailed) return false

        return when (type) {
            ChallengeType.KILL_150_PER_DAY -> {
                false
            }

            ChallengeType.KILL_6_IN_2500_MS -> {
                if (recentKills.size < 6) return false
                (recentKills.last() - recentKills.first()) <= 2500
            }

            ChallengeType.NO_BUG_LIVES_OVER_4_SEC -> {
                hits > 0 && maxBugLifetimeMs <= 4000
            }

            ChallengeType.ACCURACY_MAX_2_MISSES -> {
                (hits + misses) > 0 && misses <= 2 && hits >= (spawnedBugs - 2)
            }
        }
    }

    fun getHits() = hits
    fun getMisses() = misses
    fun getSpawnedBugs() = spawnedBugs
}
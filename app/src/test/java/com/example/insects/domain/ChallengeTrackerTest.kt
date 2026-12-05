package com.example.insects.domain

import org.junit.Assert.*
import org.junit.Test

class ChallengeTrackerTest {

    @Test
    fun `KILL_6_IN_2500_MS - 6 kills within 2500ms should pass`() {
        val tracker = ChallengeTracker(ChallengeType.KILL_6_IN_2500_MS)

        val baseTime = 1000000L
        tracker.onBugKilled(baseTime)
        tracker.onBugKilled(baseTime + 500)
        tracker.onBugKilled(baseTime + 1000)
        tracker.onBugKilled(baseTime + 1500)
        tracker.onBugKilled(baseTime + 2000)
        tracker.onBugKilled(baseTime + 2400)

        assertTrue("Испытание должно быть выполнено", tracker.isCompleted())
    }

    @Test
    fun `KILL_6_IN_2500_MS - 6 kills spread over 3000ms should fail`() {
        val tracker = ChallengeTracker(ChallengeType.KILL_6_IN_2500_MS)

        val baseTime = 1000000L
        tracker.onBugKilled(baseTime)
        tracker.onBugKilled(baseTime + 500)
        tracker.onBugKilled(baseTime + 1000)
        tracker.onBugKilled(baseTime + 1500)
        tracker.onBugKilled(baseTime + 2000)
        tracker.onBugKilled(baseTime + 3000)

        assertFalse("Испытание не должно быть выполнено", tracker.isCompleted())
    }

    @Test
    fun `NO_BUG_LIVES_OVER_4_SEC - bug living 5000ms should fail`() {
        val tracker = ChallengeTracker(ChallengeType.NO_BUG_LIVES_OVER_4_SEC)

        tracker.onBugSpawned()
        tracker.onBugKilledAfterLifetime(5000)

        assertTrue("Испытание должно быть провалено", tracker.isFailed())
        assertFalse("isCompleted должен вернуть false", tracker.isCompleted())
    }

    @Test
    fun `ACCURACY_MAX_2_MISSES - 3 misses should fail`() {
        val tracker = ChallengeTracker(ChallengeType.ACCURACY_MAX_2_MISSES)

        tracker.onMiss()
        tracker.onMiss()
        tracker.onMiss()

        assertTrue("Испытание должно быть провалено", tracker.isFailed())
    }

    @Test
    fun `ACCURACY_MAX_2_MISSES - 2 misses and all bugs killed should pass`() {
        val tracker = ChallengeTracker(ChallengeType.ACCURACY_MAX_2_MISSES)

        tracker.onBugSpawned()
        tracker.onBugSpawned()
        tracker.onBugSpawned()
        tracker.onBugKilled(1000)
        tracker.onBugKilled(1001)
        tracker.onMiss()
        tracker.onMiss()

        assertFalse("Не должно быть провала", tracker.isFailed())
        assertTrue("Испытание должно быть выполнено", tracker.isCompleted())
    }
}
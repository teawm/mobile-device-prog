package com.example.insects

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface DailyChallengeDao {

    @Query(
        "SELECT COUNT(*) FROM daily_challenge_history " +
                "WHERE playerId = :playerId AND challengeDate = :date AND challengeType = :type"
    )
    suspend fun isChallengeCompleted(playerId: Int, date: String, type: String): Int

    @Insert
    suspend fun insertCompletion(completion: DailyChallengeHistoryEntity)

    @Query(
        "SELECT * FROM daily_challenge_history " +
                "WHERE playerId = :playerId ORDER BY completedAt DESC LIMIT 30"
    )
    suspend fun getRecentCompletions(playerId: Int): List<DailyChallengeHistoryEntity>

    @Query(
        "SELECT COALESCE(SUM(hits), 0) FROM sessions " +
                "WHERE playerId = :playerId " +
                "AND date(timestamp / 1000, 'unixepoch', 'localtime') = :date"
    )
    suspend fun getTotalKillsForDate(playerId: Int, date: String): Long
}
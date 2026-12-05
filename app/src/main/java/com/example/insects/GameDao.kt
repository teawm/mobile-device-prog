package com.example.insects

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Insert
    suspend fun insertPlayer(player: PlayerEntity): Long

    @Insert
    suspend fun insertSession(session: GameSessionEntity)

    @Query("SELECT * FROM sessions WHERE playerId = :playerId AND difficulty = :difficulty ORDER BY score DESC LIMIT 1")
    suspend fun getSessionByPlayerAndDifficulty(playerId: Int, difficulty: String): GameSessionEntity?

    @Update
    suspend fun updateSession(session: GameSessionEntity)

    @Query("SELECT * FROM players WHERE name = :normalizedName LIMIT 1")
    suspend fun getPlayerByName(normalizedName: String): PlayerEntity?

    @Query("SELECT * FROM players ORDER BY name ASC")
    suspend fun getAllPlayersList(): List<PlayerEntity>

    @Query("DELETE FROM sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Int)

    @Query("""
        SELECT s.id as sessionId, p.displayName as playerName, s.score, s.difficulty, 
               s.hits, s.misses, s.timestamp, s.hasDailyChallenge
        FROM sessions s 
        INNER JOIN players p ON s.playerId = p.id 
        WHERE (:playerId IS NULL OR s.playerId = :playerId)
        ORDER BY 
            CASE WHEN s.hasDailyChallenge = 1 THEN 0 ELSE 1 END,
            CASE WHEN s.hasDailyChallenge = 1 THEN s.timestamp ELSE 0 END ASC,
            s.score DESC,
            s.timestamp DESC,
            s.id DESC
    """)
    fun getRecords(playerId: Int? = null): Flow<List<RecordDto>>
}
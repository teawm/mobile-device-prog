package com.example.insects

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_challenge_history")
data class DailyChallengeHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playerId: Int,
    val challengeDate: String,
    val challengeType: String,
    val completedAt: Long,
    val reward: Int
)
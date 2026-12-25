package com.example.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AimDrillSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: AimDrillSessionEntity): Long

    @Query("SELECT * FROM aim_drill_sessions ORDER BY timestampMs DESC")
    fun getAllSessions(): Flow<List<AimDrillSessionEntity>>

    @Query("SELECT MAX(score) FROM aim_drill_sessions WHERE drillMode = :drillMode")
    suspend fun getBestScoreForMode(drillMode: String): Int?

    @Query("DELETE FROM aim_drill_sessions")
    suspend fun clearAllSessions()
}

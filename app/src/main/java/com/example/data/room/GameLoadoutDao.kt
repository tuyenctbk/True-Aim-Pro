package com.example.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameLoadoutDao {
    @Query("SELECT * FROM game_loadouts ORDER BY isStarter ASC, updatedAtMs DESC")
    fun getAllLoadouts(): Flow<List<GameLoadoutEntity>>

    @Query("SELECT * FROM game_loadouts ORDER BY isStarter ASC, updatedAtMs DESC")
    suspend fun getAllLoadoutsSnapshot(): List<GameLoadoutEntity>

    @Query("SELECT COUNT(*) FROM game_loadouts")
    suspend fun getLoadoutCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoadout(loadout: GameLoadoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(loadouts: List<GameLoadoutEntity>)

    @Query("DELETE FROM game_loadouts WHERE id = :id")
    suspend fun deleteLoadoutById(id: String)
}

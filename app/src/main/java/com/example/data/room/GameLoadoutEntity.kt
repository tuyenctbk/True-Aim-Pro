package com.example.data.room

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local on-device Game Loadout profile storing 4 weapon-class crosshair configurations
 * (Assault Rifle, Sniper, SMG, Shotgun) as self-contained JSON payloads for instant offline switching.
 */
@Entity(tableName = "game_loadouts")
data class GameLoadoutEntity(
    @PrimaryKey val id: String,
    val gameName: String,
    val tag: String,
    val isStarter: Boolean = false,
    val arConfigJson: String,
    val sniperConfigJson: String,
    val smgConfigJson: String,
    val shotgunConfigJson: String,
    val updatedAtMs: Long
)

package com.example.data.room

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local on-device record of a completed Aim Trainer drill session.
 * Persists drill mode, difficulty, performance telemetry, and local calendar date
 * for daily streak tracking, personal bests, and progress trend charts.
 */
@Entity(tableName = "aim_drill_sessions")
data class AimDrillSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val drillMode: String,
    val difficulty: String,
    val score: Int,
    val targetsHit: Int,
    val totalTargets: Int,
    val accuracyPercent: Int,
    val avgReactionTimeMs: Long,
    val headshots: Int,
    val bestStreak: Int,
    val dateIso: String,
    val timestampMs: Long
)

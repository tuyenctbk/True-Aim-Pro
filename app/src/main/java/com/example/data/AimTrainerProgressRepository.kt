package com.example.data

import com.example.data.room.AimDrillSessionDao
import com.example.data.room.AimDrillSessionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class AimModePersonalBest(
    val modeKey: String,
    val bestScore: Int,
    val fastestReactionMs: Long,
    val bestAccuracyPercent: Int,
    val runsCount: Int
)

data class AimProgressSummary(
    val dailyStreakDays: Int = 0,
    val trainedToday: Boolean = false,
    val totalDrillsCompleted: Int = 0,
    val overallBestScore: Int = 0,
    val bestByMode: Map<String, AimModePersonalBest> = emptyMap(),
    val recentSessions: List<AimDrillSessionEntity> = emptyList()
)

class AimTrainerProgressRepository(
    private val dao: AimDrillSessionDao
) {
    val progressSummaryFlow: Flow<AimProgressSummary> = dao.getAllSessions().map { sessions ->
        buildSummary(sessions)
    }

    /**
     * Records a completed Aim Trainer drill to local Room storage.
     * @return true if this run achieved a new personal best score for [drillMode].
     */
    suspend fun recordCompletedDrill(
        drillMode: String,
        difficulty: String,
        score: Int,
        targetsHit: Int,
        totalTargets: Int,
        accuracyPercent: Int,
        avgReactionTimeMs: Long,
        headshots: Int,
        bestStreak: Int
    ): Boolean {
        val previousBest = dao.getBestScoreForMode(drillMode)
        val nowMs = System.currentTimeMillis()
        val dateIso = formatIsoDate(Calendar.getInstance().apply { timeInMillis = nowMs })

        dao.insertSession(
            AimDrillSessionEntity(
                drillMode = drillMode,
                difficulty = difficulty,
                score = score,
                targetsHit = targetsHit,
                totalTargets = totalTargets,
                accuracyPercent = accuracyPercent,
                avgReactionTimeMs = avgReactionTimeMs,
                headshots = headshots,
                bestStreak = bestStreak,
                dateIso = dateIso,
                timestampMs = nowMs
            )
        )

        return score > 0 && (previousBest == null || score > previousBest)
    }

    suspend fun clearHistory() {
        dao.clearAllSessions()
    }

    private fun buildSummary(sessions: List<AimDrillSessionEntity>): AimProgressSummary {
        if (sessions.isEmpty()) {
            return AimProgressSummary()
        }

        val distinctDates = sessions.map { it.dateIso }.toSet()
        val (streakDays, trainedToday) = computeDailyStreak(distinctDates, Calendar.getInstance())
        val overallBest = sessions.maxOfOrNull { it.score } ?: 0

        val bestByMode = sessions.groupBy { it.drillMode }.mapValues { (modeKey, modeSessions) ->
            val validReactionTimes = modeSessions.map { it.avgReactionTimeMs }.filter { it > 0L }
            AimModePersonalBest(
                modeKey = modeKey,
                bestScore = modeSessions.maxOfOrNull { it.score } ?: 0,
                fastestReactionMs = validReactionTimes.minOrNull() ?: 0L,
                bestAccuracyPercent = modeSessions.maxOfOrNull { it.accuracyPercent } ?: 0,
                runsCount = modeSessions.size
            )
        }

        return AimProgressSummary(
            dailyStreakDays = streakDays,
            trainedToday = trainedToday,
            totalDrillsCompleted = sessions.size,
            overallBestScore = overallBest,
            bestByMode = bestByMode,
            recentSessions = sessions.take(30)
        )
    }

    private fun computeDailyStreak(
        distinctDateIsos: Set<String>,
        todayCalendar: Calendar
    ): Pair<Int, Boolean> {
        val cursor = (todayCalendar.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val todayIso = formatIsoDate(cursor)
        val trainedToday = distinctDateIsos.contains(todayIso)

        if (!trainedToday) {
            cursor.add(Calendar.DAY_OF_YEAR, -1)
            if (!distinctDateIsos.contains(formatIsoDate(cursor))) {
                return 0 to false
            }
        }

        var streak = 0
        while (distinctDateIsos.contains(formatIsoDate(cursor))) {
            streak++
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak to trainedToday
    }

    private fun formatIsoDate(calendar: Calendar): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(calendar.time)
    }
}

package com.example.data.ai

import com.example.data.AimProgressSummary
import com.example.data.room.AimDrillSessionEntity
import com.example.ui.AimDifficulty
import com.example.ui.AimDrillMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

enum class DailyDrillRole {
    WARMUP,
    WEAKNESS_FOCUS,
    SPEED_CHALLENGE
}

enum class FocusReasonType {
    NO_HISTORY,
    UNTESTED_MODE,
    LOW_ACCURACY,
    SLOW_REACTION,
    LOWEST_SCORE,
    BALANCED_PUSH
}

data class AimTrendInsight(
    val weakestMode: AimDrillMode,
    val strongestMode: AimDrillMode?,
    val recentAvgScore: Int,
    val scoreDeltaVsPrev: Int?,
    val recentAvgReactionMs: Long,
    val reactionDeltaMs: Long?,
    val recentAvgAccuracy: Int,
    val totalRunsAnalyzed: Int,
    val hasHistory: Boolean,
    val recommendedDifficulty: AimDifficulty,
    val focusReason: FocusReasonType
)

data class DailyPlanDrill(
    val stepNumber: Int,
    val role: DailyDrillRole,
    val mode: AimDrillMode,
    val difficulty: AimDifficulty,
    val targetScoreGoal: Int,
    val completedToday: Boolean
)

data class DailyTrainingPlan(
    val insight: AimTrendInsight,
    val drills: List<DailyPlanDrill>,
    val completedCount: Int,
    val isAllComplete: Boolean
) {
    val nextIncompleteDrill: DailyPlanDrill?
        get() = drills.firstOrNull { !it.completedToday }
}

/**
 * Pure-Kotlin analyzer that derives trend deltas, detects the player's weakest Aim Trainer mode,
 * and builds a personalized 3-drill Daily Training Plan checked off live against today's Room runs.
 */
object DailyTrainingPlanBuilder {

    fun build(
        summary: AimProgressSummary,
        todayIso: String = currentTodayIso()
    ): DailyTrainingPlan {
        val sessions = summary.recentSessions
        val hasHistory = sessions.isNotEmpty()

        val recentWindow = sessions.take(5)
        val prevWindow = sessions.drop(5).take(5)

        val recentAvgScore = if (recentWindow.isNotEmpty()) {
            recentWindow.map { it.score }.average().roundToInt()
        } else 0
        val prevAvgScore = if (prevWindow.isNotEmpty()) {
            prevWindow.map { it.score }.average().roundToInt()
        } else null
        val scoreDeltaVsPrev = prevAvgScore?.let { recentAvgScore - it }

        val recentValidReactions = recentWindow.map { it.avgReactionTimeMs }.filter { it > 0L }
        val prevValidReactions = prevWindow.map { it.avgReactionTimeMs }.filter { it > 0L }
        val recentAvgReactionMs = if (recentValidReactions.isNotEmpty()) {
            recentValidReactions.average().toLong()
        } else 0L
        val reactionDeltaMs = if (recentAvgReactionMs > 0L && prevValidReactions.isNotEmpty()) {
            recentAvgReactionMs - prevValidReactions.average().toLong()
        } else null

        val recentAvgAccuracy = if (recentWindow.isNotEmpty()) {
            recentWindow.map { it.accuracyPercent }.average().roundToInt()
        } else 0

        val recommendedDifficulty = resolveDifficulty(
            totalRuns = summary.totalDrillsCompleted,
            recentAvgAccuracy = recentAvgAccuracy,
            recentAvgReactionMs = recentAvgReactionMs
        )

        val (weakestMode, strongestMode, focusReason) = detectWeakestAndStrongest(
            summary = summary,
            sessions = sessions
        )

        val insight = AimTrendInsight(
            weakestMode = weakestMode,
            strongestMode = strongestMode,
            recentAvgScore = recentAvgScore,
            scoreDeltaVsPrev = scoreDeltaVsPrev,
            recentAvgReactionMs = recentAvgReactionMs,
            reactionDeltaMs = reactionDeltaMs,
            recentAvgAccuracy = recentAvgAccuracy,
            totalRunsAnalyzed = summary.totalDrillsCompleted,
            hasHistory = hasHistory,
            recommendedDifficulty = recommendedDifficulty,
            focusReason = focusReason
        )

        // Pick 3 complementary modes for the daily routine: Warmup, Weakness Focus, Peak Challenge
        val warmupMode = when {
            strongestMode != null && strongestMode != weakestMode -> strongestMode
            weakestMode != AimDrillMode.PRECISION_FLICK -> AimDrillMode.PRECISION_FLICK
            else -> AimDrillMode.GRIDSHOT_3
        }
        val challengeMode = AimDrillMode.entries.firstOrNull {
            it != warmupMode && it != weakestMode
        } ?: AimDrillMode.MOVING_TRACKER

        val warmupDifficulty = when (recommendedDifficulty) {
            AimDifficulty.APEX_PREDATOR -> AimDifficulty.OPERATOR
            else -> AimDifficulty.CASUAL
        }
        val challengeDifficulty = when {
            focusReason == FocusReasonType.BALANCED_PUSH && recentAvgAccuracy >= 78 -> AimDifficulty.APEX_PREDATOR
            else -> recommendedDifficulty
        }

        // Count how many sessions were completed today per drill mode so each run checks off at most 1 step
        val remainingTodayCounts = sessions
            .filter { it.dateIso == todayIso }
            .groupingBy { it.drillMode }
            .eachCount()
            .toMutableMap()

        fun consumeCompletionFor(mode: AimDrillMode): Boolean {
            val count = remainingTodayCounts[mode.name] ?: 0
            return if (count > 0) {
                remainingTodayCounts[mode.name] = count - 1
                true
            } else {
                false
            }
        }

        val draftDrills = listOf(
            Triple(DailyDrillRole.WARMUP, warmupMode, warmupDifficulty),
            Triple(DailyDrillRole.WEAKNESS_FOCUS, weakestMode, recommendedDifficulty),
            Triple(DailyDrillRole.SPEED_CHALLENGE, challengeMode, challengeDifficulty)
        )

        val drills = draftDrills.mapIndexed { idx, (role, mode, diff) ->
            DailyPlanDrill(
                stepNumber = idx + 1,
                role = role,
                mode = mode,
                difficulty = diff,
                targetScoreGoal = computeTargetScore(summary, mode, role),
                completedToday = consumeCompletionFor(mode)
            )
        }

        val completedCount = drills.count { it.completedToday }

        return DailyTrainingPlan(
            insight = insight,
            drills = drills,
            completedCount = completedCount,
            isAllComplete = completedCount == drills.size
        )
    }

    private fun resolveDifficulty(
        totalRuns: Int,
        recentAvgAccuracy: Int,
        recentAvgReactionMs: Long
    ): AimDifficulty = when {
        totalRuns < 3 || recentAvgAccuracy < 65 -> AimDifficulty.CASUAL
        totalRuns >= 6 && recentAvgAccuracy >= 82 && recentAvgReactionMs in 1L..460L -> AimDifficulty.APEX_PREDATOR
        else -> AimDifficulty.OPERATOR
    }

    private fun detectWeakestAndStrongest(
        summary: AimProgressSummary,
        sessions: List<AimDrillSessionEntity>
    ): Triple<AimDrillMode, AimDrillMode?, FocusReasonType> {
        if (sessions.isEmpty()) {
            return Triple(AimDrillMode.PRECISION_FLICK, null, FocusReasonType.NO_HISTORY)
        }

        val modeStats = AimDrillMode.entries.map { mode ->
            val modeSessions = sessions.filter { it.drillMode == mode.name }
            val pb = summary.bestByMode[mode.name]
            ModeEval(
                mode = mode,
                runs = pb?.runsCount ?: modeSessions.size,
                bestScore = pb?.bestScore ?: 0,
                avgScore = if (modeSessions.isNotEmpty()) modeSessions.map { it.score }.average() else 0.0,
                avgAccuracy = if (modeSessions.isNotEmpty()) modeSessions.map { it.accuracyPercent }.average() else 0.0,
                avgReactionMs = modeSessions.map { it.avgReactionTimeMs }.filter { it > 0L }.average().let {
                    if (it.isNaN()) 0.0 else it
                }
            )
        }

        // First prioritize untested blind-spot modes
        val untested = modeStats.firstOrNull { it.runs == 0 }
        val tested = modeStats.filter { it.runs > 0 }
        if (untested != null) {
            val strongest = tested.maxByOrNull { it.bestScore }?.mode
            return Triple(untested.mode, strongest, FocusReasonType.UNTESTED_MODE)
        }

        // All 3 modes have runs — score each mode relative to the player's own max
        val maxBest = modeStats.maxOf { it.bestScore }.coerceAtLeast(1).toDouble()
        val scored = modeStats.map { eval ->
            val normScore = (eval.bestScore / maxBest) * 100.0
            val speedComponent = if (eval.avgReactionMs > 0.0) {
                (1000.0 - eval.avgReactionMs).coerceIn(0.0, 900.0) / 9.0
            } else 50.0
            val composite = (normScore * 0.45) + (eval.avgAccuracy * 0.35) + (speedComponent * 0.20)
            eval to composite
        }

        val weakestPair = scored.minByOrNull { it.second } ?: return Triple(
            AimDrillMode.PRECISION_FLICK, null, FocusReasonType.BALANCED_PUSH
        )
        val strongestPair = scored.maxByOrNull { it.second }

        val weakestEval = weakestPair.first
        val strongestEval = strongestPair?.first

        val reason = when {
            weakestEval.avgAccuracy < 70.0 -> FocusReasonType.LOW_ACCURACY
            weakestEval.avgReactionMs > 580.0 -> FocusReasonType.SLOW_REACTION
            strongestEval != null && weakestEval.bestScore < (strongestEval.bestScore * 0.85) -> {
                FocusReasonType.LOWEST_SCORE
            }
            else -> FocusReasonType.BALANCED_PUSH
        }

        val strongestMode = strongestEval?.mode?.takeIf { it != weakestEval.mode }
        return Triple(weakestEval.mode, strongestMode, reason)
    }

    private fun computeTargetScore(
        summary: AimProgressSummary,
        mode: AimDrillMode,
        role: DailyDrillRole
    ): Int {
        val pb = summary.bestByMode[mode.name]?.bestScore ?: 0
        val baseline = when (mode) {
            AimDrillMode.PRECISION_FLICK -> 900
            AimDrillMode.GRIDSHOT_3 -> 1600
            AimDrillMode.MOVING_TRACKER -> 1100
        }
        val raw = when {
            pb <= 0 -> baseline
            role == DailyDrillRole.WARMUP -> (pb * 0.80f).roundToInt().coerceAtLeast(600)
            role == DailyDrillRole.WEAKNESS_FOCUS -> (pb * 1.08f).roundToInt()
            else -> (pb * 1.12f).roundToInt()
        }
        // Round neatly to nearest 50 points for clean esports targets
        return ((raw + 25) / 50) * 50
    }

    fun currentTodayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)

    private data class ModeEval(
        val mode: AimDrillMode,
        val runs: Int,
        val bestScore: Int,
        val avgScore: Double,
        val avgAccuracy: Double,
        val avgReactionMs: Double
    )
}

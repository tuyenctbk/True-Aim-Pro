package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ai.DailyDrillRole
import com.example.data.ai.DailyPlanDrill
import com.example.data.ai.DailyTrainingPlan
import com.example.data.ai.FocusReasonType
import com.example.ui.AimDifficulty
import com.example.ui.AimDrillMode
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.SolarYellow

/**
 * Full interactive Daily Training Plan card shown inside AI Lab -> AI Coach tab.
 * Auto-detects the player's weakest mode, displays trend deltas, and lets players
 * 1-tap launch each recommended drill straight into the Aim Trainer Arena.
 */
@Composable
fun DailyTrainingPlanCard(
    plan: DailyTrainingPlan,
    dailyStreakDays: Int,
    onLaunchDrill: (AimDrillMode, AimDifficulty) -> Unit,
    modifier: Modifier = Modifier
) {
    val insight = plan.insight
    val weakestTitle = stringResource(insight.weakestMode.titleRes)
    val animatedProgress by animateFloatAsState(
        targetValue = plan.completedCount.toFloat() / plan.drills.size.coerceAtLeast(1).toFloat(),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "daily_plan_progress"
    )
    val animatedAccent by animateColorAsState(
        targetValue = if (plan.isAllComplete) NeonGreen else MaterialTheme.colorScheme.primary,
        animationSpec = tween(durationMillis = 280),
        label = "daily_plan_accent"
    )
    val animatedBorder by animateColorAsState(
        targetValue = if (plan.isAllComplete) NeonGreen.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline,
        animationSpec = tween(durationMillis = 280),
        label = "daily_plan_border"
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (plan.isAllComplete) 1.5.dp else 1.dp,
            color = animatedBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_daily_plan_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row + X/3 completion badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (plan.isAllComplete) NeonGreen.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.primaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (plan.isAllComplete) Icons.Default.CheckCircle else Icons.Default.Psychology,
                            contentDescription = null,
                            tint = if (plan.isAllComplete) NeonGreen else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.daily_plan_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (plan.isAllComplete) {
                                stringResource(R.string.daily_plan_all_done_subtitle)
                            } else {
                                stringResource(R.string.daily_plan_subtitle)
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (plan.isAllComplete) NeonGreen.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        )
                        .border(
                            1.dp,
                            if (plan.isAllComplete) NeonGreen else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.daily_plan_progress_badge, plan.completedCount, plan.drills.size),
                        fontFamily = MonoFontFamily,
                        color = if (plan.isAllComplete) NeonGreen else MaterialTheme.colorScheme.primary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // Progress bar
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = animatedAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )

            // Auto-detected weakest mode insight banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.daily_plan_weakness_label, weakestTitle).uppercase(),
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.secondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = focusReasonText(insight.focusReason, weakestTitle),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            // Trend delta chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val scoreDelta = insight.scoreDeltaVsPrev
                if (scoreDelta != null) {
                    val sign = if (scoreDelta > 0) "+" else ""
                    TrendDeltaChip(
                        label = stringResource(R.string.daily_plan_trend_score_label),
                        value = stringResource(R.string.aim_trend_delta_pts_format, "$sign$scoreDelta"),
                        accent = if (scoreDelta >= 0) NeonGreen else LaserCrimson,
                        icon = if (scoreDelta >= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown
                    )
                }
                val rxDelta = insight.reactionDeltaMs
                if (rxDelta != null) {
                    val sign = if (rxDelta > 0) "+" else ""
                    TrendDeltaChip(
                        label = stringResource(R.string.daily_plan_trend_reaction_label),
                        value = stringResource(R.string.aim_trend_delta_ms_format, "$sign$rxDelta"),
                        accent = if (rxDelta <= 0) NeonGreen else LaserCrimson,
                        icon = if (rxDelta <= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown
                    )
                }
                TrendDeltaChip(
                    label = stringResource(R.string.stat_accuracy),
                    value = if (insight.hasHistory) {
                        stringResource(R.string.percent_format, insight.recentAvgAccuracy)
                    } else {
                        stringResource(R.string.stat_empty_placeholder)
                    },
                    accent = MaterialTheme.colorScheme.primary
                )
                TrendDeltaChip(
                    label = stringResource(R.string.daily_plan_streak_label),
                    value = stringResource(R.string.daily_plan_streak_value, dailyStreakDays),
                    accent = if (dailyStreakDays > 0) SolarYellow else MaterialTheme.colorScheme.onSurfaceVariant,
                    icon = Icons.Default.LocalFireDepartment
                )
            }

            // 3 Interactive Checklist Drill Rows
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.drills.forEach { drill ->
                    DailyPlanDrillRow(
                        drill = drill,
                        onLaunch = { onLaunchDrill(drill.mode, drill.difficulty) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyPlanDrillRow(
    drill: DailyPlanDrill,
    onLaunch: () -> Unit
) {
    val isDone = drill.completedToday
    val roleLabel = when (drill.role) {
        DailyDrillRole.WARMUP -> stringResource(R.string.daily_plan_role_warmup)
        DailyDrillRole.WEAKNESS_FOCUS -> stringResource(R.string.daily_plan_role_weakness)
        DailyDrillRole.SPEED_CHALLENGE -> stringResource(R.string.daily_plan_role_challenge)
    }
    val roleAccent = when (drill.role) {
        DailyDrillRole.WARMUP -> MaterialTheme.colorScheme.primary
        DailyDrillRole.WEAKNESS_FOCUS -> SolarYellow
        DailyDrillRole.SPEED_CHALLENGE -> MaterialTheme.colorScheme.secondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isDone) NeonGreen.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
            .border(
                width = 1.dp,
                color = if (isDone) NeonGreen.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (isDone) NeonGreen.copy(alpha = 0.18f)
                        else roleAccent.copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isDone) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = stringResource(R.string.daily_plan_completed_cd),
                        tint = NeonGreen,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = drillModeIcon(drill.mode),
                        contentDescription = null,
                        tint = roleAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = roleLabel,
                    fontFamily = MonoFontFamily,
                    color = if (isDone) NeonGreen else roleAccent,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = stringResource(drill.mode.titleRes),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.daily_plan_drill_meta_format,
                        stringResource(drill.difficulty.titleRes),
                        drill.targetScoreGoal
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Button(
            onClick = onLaunch,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isDone) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                contentColor = if (isDone) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .height(48.dp)
                .testTag("daily_plan_launch_btn_${drill.stepNumber}")
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = if (isDone) {
                    stringResource(R.string.daily_plan_replay_btn)
                } else {
                    stringResource(R.string.daily_plan_launch_btn)
                },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/**
 * Compact AI Coach tip card shown on the Aim Trainer Progress tab with 1-tap Launch Drill.
 */
@Composable
fun CompactCoachTipCard(
    plan: DailyTrainingPlan,
    onLaunchDrill: (AimDrillMode, AimDifficulty) -> Unit,
    onOpenAiCoach: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val nextDrill = plan.nextIncompleteDrill ?: plan.drills.first()
    val weakestTitle = stringResource(plan.insight.weakestMode.titleRes)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (plan.isAllComplete) NeonGreen.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("progress_compact_coach_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (plan.isAllComplete) Icons.Default.CheckCircle else Icons.Default.Psychology,
                        contentDescription = null,
                        tint = if (plan.isAllComplete) NeonGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.progress_coach_tip_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = stringResource(R.string.daily_plan_progress_badge, plan.completedCount, plan.drills.size),
                    fontFamily = MonoFontFamily,
                    color = if (plan.isAllComplete) NeonGreen else MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
            }

            Text(
                text = if (plan.isAllComplete) {
                    stringResource(R.string.progress_coach_all_done_tip)
                } else {
                    stringResource(
                        R.string.progress_coach_next_drill_tip,
                        weakestTitle,
                        stringResource(nextDrill.mode.shortLabelRes),
                        nextDrill.targetScoreGoal
                    )
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onLaunchDrill(nextDrill.mode, nextDrill.difficulty) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("progress_coach_launch_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (plan.isAllComplete) {
                            stringResource(R.string.daily_plan_replay_btn)
                        } else {
                            stringResource(R.string.progress_coach_launch_next_btn)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onOpenAiCoach != null) {
                    TextButton(
                        onClick = onOpenAiCoach,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("progress_open_ai_coach_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.progress_coach_open_lab_btn),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendDeltaChip(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun focusReasonText(reason: FocusReasonType, weakestTitle: String): String = when (reason) {
    FocusReasonType.NO_HISTORY -> stringResource(R.string.daily_plan_reason_no_history)
    FocusReasonType.UNTESTED_MODE -> stringResource(R.string.daily_plan_reason_untested, weakestTitle)
    FocusReasonType.LOW_ACCURACY -> stringResource(R.string.daily_plan_reason_low_accuracy, weakestTitle)
    FocusReasonType.SLOW_REACTION -> stringResource(R.string.daily_plan_reason_slow_reaction, weakestTitle)
    FocusReasonType.LOWEST_SCORE -> stringResource(R.string.daily_plan_reason_lowest_score, weakestTitle)
    FocusReasonType.BALANCED_PUSH -> stringResource(R.string.daily_plan_reason_balanced, weakestTitle)
}

private fun drillModeIcon(mode: AimDrillMode): ImageVector = when (mode) {
    AimDrillMode.PRECISION_FLICK -> Icons.Default.MyLocation
    AimDrillMode.GRIDSHOT_3 -> Icons.Default.GridView
    AimDrillMode.MOVING_TRACKER -> Icons.Default.TrackChanges
}

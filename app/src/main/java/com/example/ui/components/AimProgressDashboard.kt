package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AimProgressSummary
import com.example.data.ai.DailyTrainingPlanBuilder
import com.example.data.room.AimDrillSessionEntity
import com.example.ui.AimDifficulty
import com.example.ui.AimDrillMode
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.SolarYellow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class TrendMetric {
    SCORE, REACTION_MS
}

@Composable
fun AimProgressDashboard(
    summary: AimProgressSummary,
    selectedDrillMode: AimDrillMode,
    onSelectModeToPlay: (AimDrillMode) -> Unit,
    onClearHistory: () -> Unit,
    onLaunchDrill: ((AimDrillMode, AimDifficulty) -> Unit)? = null,
    onOpenAiCoach: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var filterMode by remember { mutableStateOf<AimDrillMode?>(null) }
    var selectedMetric by remember { mutableStateOf(TrendMetric.SCORE) }
    var showClearDialog by remember { mutableStateOf(false) }

    val dailyPlan = remember(summary) {
        DailyTrainingPlanBuilder.build(summary)
    }

    val filteredChronological = remember(summary.recentSessions, filterMode) {
        summary.recentSessions
            .filter { filterMode == null || it.drillMode == filterMode?.name }
            .take(15)
            .reversed()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("aim_progress_dashboard"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Daily Streak & Overview Hero Card
        item(key = "streak_hero") {
            DailyStreakOverviewCard(summary = summary)
        }

        // 1b. Compact AI Coach Tip & 1-Tap Launch Next Drill Card
        item(key = "compact_coach_tip") {
            CompactCoachTipCard(
                plan = dailyPlan,
                onLaunchDrill = { mode, diff ->
                    if (onLaunchDrill != null) {
                        onLaunchDrill(mode, diff)
                    } else {
                        onSelectModeToPlay(mode)
                    }
                },
                onOpenAiCoach = onOpenAiCoach
            )
        }

        // 2. Per-Mode Personal Bests Section
        item(key = "mode_pbs") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.aim_progress_mode_bests_title),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AimDrillMode.entries.forEach { mode ->
                        val best = summary.bestByMode[mode.name]
                        ModePersonalBestCard(
                            mode = mode,
                            isSelected = mode == selectedDrillMode,
                            bestScore = best?.bestScore ?: 0,
                            fastestReactionMs = best?.fastestReactionMs ?: 0L,
                            runsCount = best?.runsCount ?: 0,
                            onClick = { onSelectModeToPlay(mode) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. Performance Trend Chart Card
        item(key = "trend_chart") {
            PerformanceTrendChartCard(
                sessionsChronological = filteredChronological,
                filterMode = filterMode,
                onFilterModeChanged = { filterMode = it },
                selectedMetric = selectedMetric,
                onMetricChanged = { selectedMetric = it }
            )
        }

        // 4. Recent History Header
        item(key = "recent_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.aim_progress_recent_title),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                if (summary.recentSessions.isNotEmpty()) {
                    TextButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("aim_clear_history_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.aim_progress_clear_btn),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 5. Recent History Items or Empty State
        if (summary.recentSessions.isEmpty()) {
            item(key = "empty_history") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ShowChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.aim_progress_no_runs_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.aim_progress_no_runs_desc),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = summary.recentSessions.take(12),
                key = { it.id }
            ) { session ->
                RecentDrillSessionRow(session = session)
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = {
                Text(text = stringResource(R.string.aim_clear_history_dialog_title))
            },
            text = {
                Text(text = stringResource(R.string.aim_clear_history_dialog_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearHistory()
                    },
                    modifier = Modifier.testTag("aim_clear_history_confirm_btn")
                ) {
                    Text(
                        text = stringResource(R.string.aim_progress_clear_btn),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(text = stringResource(R.string.aim_clear_cancel_btn))
                }
            }
        )
    }
}

@Composable
private fun DailyStreakOverviewCard(summary: AimProgressSummary) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (summary.trainedToday) NeonGreen.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("aim_daily_streak_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (summary.dailyStreakDays > 0) SolarYellow.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (summary.dailyStreakDays > 0) SolarYellow else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (summary.dailyStreakDays > 0) {
                                stringResource(R.string.aim_streak_days_format, summary.dailyStreakDays)
                            } else {
                                stringResource(R.string.aim_streak_start_title)
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black
                        )
                        if (summary.trainedToday) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = stringResource(R.string.aim_streak_done_today),
                                tint = NeonGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            summary.trainedToday -> stringResource(R.string.aim_streak_subtitle_done)
                            summary.dailyStreakDays > 0 -> stringResource(R.string.aim_streak_subtitle_keep)
                            else -> stringResource(R.string.aim_streak_subtitle_start)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniOverviewPill(
                    label = stringResource(R.string.aim_progress_best_label),
                    value = if (summary.overallBestScore > 0) "${summary.overallBestScore}" else stringResource(R.string.stat_empty_placeholder),
                    accentColor = MaterialTheme.colorScheme.primary
                )
                MiniOverviewPill(
                    label = stringResource(R.string.aim_progress_drills_label),
                    value = "${summary.totalDrillsCompleted}",
                    accentColor = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun MiniOverviewPill(
    label: String,
    value: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ModePersonalBestCard(
    mode: AimDrillMode,
    isSelected: Boolean,
    bestScore: Int,
    fastestReactionMs: Long,
    runsCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("mode_pb_card_${mode.name.lowercase(Locale.ROOT)}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = modeIcon(mode),
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(mode.shortLabelRes),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (bestScore > 0) "$bestScore" else stringResource(R.string.stat_empty_placeholder),
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = if (fastestReactionMs > 0L) {
                    stringResource(R.string.unit_ms_format, fastestReactionMs)
                } else {
                    stringResource(R.string.stat_empty_placeholder)
                },
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.secondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.aim_runs_count_format, runsCount),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun PerformanceTrendChartCard(
    sessionsChronological: List<AimDrillSessionEntity>,
    filterMode: AimDrillMode?,
    onFilterModeChanged: (AimDrillMode?) -> Unit,
    selectedMetric: TrendMetric,
    onMetricChanged: (TrendMetric) -> Unit
) {
    val lineColor = if (selectedMetric == TrendMetric.SCORE) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    val values = remember(sessionsChronological, selectedMetric) {
        sessionsChronological.map { session ->
            when (selectedMetric) {
                TrendMetric.SCORE -> session.score.toFloat()
                TrendMetric.REACTION_MS -> session.avgReactionTimeMs.toFloat()
            }
        }.filter { selectedMetric == TrendMetric.SCORE || it > 0f }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("aim_trend_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = lineColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.aim_trend_chart_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Metric switcher
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactFilterChip(
                        label = stringResource(R.string.aim_trend_metric_score),
                        selected = selectedMetric == TrendMetric.SCORE,
                        onClick = { onMetricChanged(TrendMetric.SCORE) },
                        testTag = "trend_metric_score"
                    )
                    CompactFilterChip(
                        label = stringResource(R.string.aim_trend_metric_reaction),
                        selected = selectedMetric == TrendMetric.REACTION_MS,
                        onClick = { onMetricChanged(TrendMetric.REACTION_MS) },
                        testTag = "trend_metric_reaction"
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Mode filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactFilterChip(
                    label = stringResource(R.string.aim_filter_all),
                    selected = filterMode == null,
                    onClick = { onFilterModeChanged(null) },
                    testTag = "trend_filter_all"
                )
                AimDrillMode.entries.forEach { mode ->
                    CompactFilterChip(
                        label = stringResource(mode.shortLabelRes),
                        selected = filterMode == mode,
                        onClick = { onFilterModeChanged(mode) },
                        testTag = "trend_filter_${mode.name.lowercase(Locale.ROOT)}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (values.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.aim_trend_chart_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            } else {
                val minVal = values.minOrNull() ?: 0f
                val maxVal = values.maxOrNull() ?: 1f
                val avgVal = values.average().toFloat()
                val latestVal = values.last()
                val previousVal = values[values.lastIndex - 1]
                val delta = (latestVal - previousVal).toInt()
                val isImproved = if (selectedMetric == TrendMetric.SCORE) delta >= 0 else delta <= 0

                // Latest vs Previous delta banner
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.aim_trend_last_runs_format, values.size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                    val deltaSign = if (delta > 0) "+" else ""
                    val deltaText = if (selectedMetric == TrendMetric.SCORE) {
                        stringResource(R.string.aim_trend_delta_pts_format, "$deltaSign$delta")
                    } else {
                        stringResource(R.string.aim_trend_delta_ms_format, "$deltaSign$delta")
                    }
                    Text(
                        text = deltaText,
                        fontFamily = MonoFontFamily,
                        color = if (isImproved) NeonGreen else LaserCrimson,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Responsive DrawScope-derived Trend Chart
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    val padH = 16.dp.toPx()
                    val padV = 18.dp.toPx()
                    val chartW = (size.width - padH * 2f).coerceAtLeast(1f)
                    val chartH = (size.height - padV * 2f).coerceAtLeast(1f)

                    // Horizontal guide lines
                    for (step in 0..2) {
                        val y = padV + (chartH * step / 2f)
                        drawLine(
                            color = gridColor,
                            start = Offset(padH, y),
                            end = Offset(size.width - padH, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val range = (maxVal - minVal).takeIf { it > 0.01f } ?: 1f
                    val points = values.mapIndexed { idx, value ->
                        val x = padH + (idx.toFloat() / (values.size - 1).toFloat()) * chartW
                        val normY = ((value - minVal) / range).coerceIn(0f, 1f)
                        val y = padV + chartH - (normY * chartH)
                        Offset(x, y)
                    }

                    // Gradient area fill
                    val fillPath = Path().apply {
                        moveTo(points.first().x, size.height - padV)
                        points.forEach { pt -> lineTo(pt.x, pt.y) }
                        lineTo(points.last().x, size.height - padV)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                            startY = padV,
                            endY = size.height - padV
                        )
                    )

                    // Polyline stroke
                    val linePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            lineTo(points[i].x, points[i].y)
                        }
                    }
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Data points
                    points.forEachIndexed { idx, pt ->
                        val isLatest = idx == points.lastIndex
                        if (isLatest) {
                            drawCircle(
                                color = lineColor.copy(alpha = 0.28f),
                                radius = 7.dp.toPx(),
                                center = pt
                            )
                        }
                        drawCircle(
                            color = surfaceColor,
                            radius = if (isLatest) 4.5.dp.toPx() else 3.2.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = lineColor,
                            radius = if (isLatest) 3.dp.toPx() else 2.2.dp.toPx(),
                            center = pt
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Summary Footer (Min / Avg / Latest)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val unitSuffix = if (selectedMetric == TrendMetric.SCORE) {
                        R.string.trainer_score_pts_format
                    } else {
                        R.string.unit_ms_format
                    }
                    TrendStatFootnote(
                        label = stringResource(R.string.aim_trend_min_label),
                        value = stringResource(unitSuffix, minVal.toInt())
                    )
                    TrendStatFootnote(
                        label = stringResource(R.string.aim_trend_avg_label),
                        value = stringResource(unitSuffix, avgVal.toInt())
                    )
                    TrendStatFootnote(
                        label = stringResource(R.string.aim_trend_latest_label),
                        value = stringResource(unitSuffix, latestVal.toInt()),
                        highlightColor = lineColor
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendStatFootnote(
    label: String,
    value: String,
    highlightColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            color = highlightColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CompactFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun RecentDrillSessionRow(session: AimDrillSessionEntity) {
    val mode = remember(session.drillMode) {
        AimDrillMode.entries.firstOrNull { it.name == session.drillMode } ?: AimDrillMode.PRECISION_FLICK
    }
    val difficulty = remember(session.difficulty) {
        AimDifficulty.entries.firstOrNull { it.name == session.difficulty } ?: AimDifficulty.OPERATOR
    }
    val formattedTime = remember(session.timestampMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(session.timestampMs))
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = modeIcon(mode),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(mode.titleRes),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.aim_history_meta_format,
                            stringResource(difficulty.titleRes),
                            formattedTime
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.trainer_score_pts_format, session.score),
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = stringResource(
                        R.string.aim_history_metrics_format,
                        session.accuracyPercent,
                        session.avgReactionTimeMs
                    ),
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.5.sp
                )
            }
        }
    }
}

@Composable
fun AimNewPersonalBestBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(SolarYellow.copy(alpha = 0.18f))
            .border(1.dp, SolarYellow, RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = SolarYellow,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = stringResource(R.string.aim_new_personal_best_badge),
            color = SolarYellow,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp
        )
    }
}

private fun modeIcon(mode: AimDrillMode): ImageVector = when (mode) {
    AimDrillMode.PRECISION_FLICK -> Icons.Default.MyLocation
    AimDrillMode.GRIDSHOT_3 -> Icons.Default.GridView
    AimDrillMode.MOVING_TRACKER -> Icons.Default.TrackChanges
}

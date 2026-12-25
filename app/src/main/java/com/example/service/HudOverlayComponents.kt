package com.example.service

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CrosshairConfig
import com.example.model.GameLoadoutProfile
import com.example.model.PredefinedCrosshairCatalog
import com.example.model.WeaponClass
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NeonGreen
import java.util.Locale

private enum class QuickPillMode {
    LOCKED,
    MINIMIZED,
    EXPANDED
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PersistentFloatingQuickToggle(
    isCrosshairVisible: Boolean,
    hasCustomPresets: Boolean,
    activeWeaponClass: WeaponClass,
    activeWeaponColorHex: Long,
    isMinimized: Boolean,
    isLocked: Boolean,
    dockedRight: Boolean,
    onExpand: () -> Unit,
    onToggle: () -> Unit,
    onCycleWeapon: () -> Unit,
    onCyclePreset: () -> Unit,
    onToggleControls: () -> Unit,
    onLockHud: () -> Unit,
    onUnlockHud: () -> Unit
) {
    val mode = when {
        isLocked -> QuickPillMode.LOCKED
        isMinimized -> QuickPillMode.MINIMIZED
        else -> QuickPillMode.EXPANDED
    }

    val edgeShape = if (dockedRight) {
        AbsoluteRoundedCornerShape(topLeft = 18.dp, bottomLeft = 18.dp, topRight = 0.dp, bottomRight = 0.dp)
    } else {
        AbsoluteRoundedCornerShape(topLeft = 0.dp, bottomLeft = 0.dp, topRight = 18.dp, bottomRight = 18.dp)
    }

    AnimatedContent(
        targetState = mode,
        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(140)) },
        label = "hud_quick_pill_mode"
    ) { currentMode ->
        when (currentMode) {
            QuickPillMode.LOCKED -> {
                Surface(
                    shape = edgeShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.46f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                    ),
                    shadowElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .combinedClickable(
                                onClick = { /* Intentionally ignored in Match Lock Mode to prevent mis-taps */ },
                                onLongClick = onUnlockHud
                            )
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("hud_locked_edge_tab"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCrosshairVisible) NeonGreen.copy(alpha = 0.85f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    )
                            )
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = stringResource(R.string.cd_hud_locked_long_press),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            QuickPillMode.MINIMIZED -> {
                Surface(
                    shape = edgeShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    border = BorderStroke(
                        1.2.dp,
                        if (isCrosshairVisible) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                    ),
                    shadowElevation = 4.dp
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onExpand() }
                            .padding(horizontal = 7.dp, vertical = 10.dp)
                            .testTag("hud_minimized_edge_tab"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCrosshairVisible) NeonGreen
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                            )
                            Icon(
                                imageVector = if (dockedRight) {
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft
                                } else {
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                                },
                                contentDescription = stringResource(R.string.cd_expand_hud_pill),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            QuickPillMode.EXPANDED -> {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    border = BorderStroke(
                        1.5.dp,
                        if (isCrosshairVisible) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                    ),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onToggle() }
                                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                                .testTag("hud_quick_visibility_btn"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCrosshairVisible) NeonGreen
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (isCrosshairVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = stringResource(R.string.cd_quick_toggle_hud),
                                tint = if (isCrosshairVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isCrosshairVisible) stringResource(R.string.hud_on) else stringResource(R.string.hud_off),
                                color = if (isCrosshairVisible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        PillDivider()

                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onCycleWeapon() }
                                .padding(horizontal = 9.dp, vertical = 8.dp)
                                .testTag("hud_quick_weapon_cycle_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(activeWeaponColorHex or 0xFF000000L))
                            )
                            Text(
                                text = stringResource(activeWeaponClass.shortCodeRes),
                                fontFamily = MonoFontFamily,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        PillDivider()

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onToggleControls() }
                                .padding(horizontal = 9.dp, vertical = 8.dp)
                                .testTag("hud_quick_tune_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = stringResource(R.string.cd_calibrate_hud_toggle),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        if (hasCustomPresets) {
                            PillDivider()

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onCyclePreset() }
                                    .padding(horizontal = 9.dp, vertical = 8.dp)
                                    .testTag("hud_quick_cycle_preset_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = stringResource(R.string.cd_quick_switch_preset),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        PillDivider()

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onLockHud() }
                                .padding(start = 8.dp, end = 11.dp, top = 8.dp, bottom = 8.dp)
                                .testTag("hud_quick_lock_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = stringResource(R.string.cd_lock_hud_match_mode),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(18.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    )
}

@Composable
internal fun CalibrateFloatingWidget(
    config: CrosshairConfig,
    savedPresets: List<CrosshairConfig>,
    activeLoadout: GameLoadoutProfile?,
    hasMultipleLoadouts: Boolean,
    activeWeaponClass: WeaponClass,
    onSelectWeapon: (WeaponClass) -> Unit,
    onCycleGameLoadout: (Int) -> Unit,
    onSelectPreset: (CrosshairConfig) -> Unit,
    onNudge: (dx: Int, dy: Int) -> Unit,
    onReset: () -> Unit,
    onScaleChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onRotationChange: (Float) -> Unit,
    onLockHud: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activeReticleName = PredefinedCrosshairCatalog.resolveDisplayName(context, config)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Draggable Header Bar (top touch region intercepts drag gestures cleanly)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .width(204.dp)
                    .testTag("hud_calibrate_drag_header")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = stringResource(R.string.cd_drag_calibrate_panel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.hud_offset_compact, config.offsetX, config.offsetY),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = activeReticleName,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 9.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("hud_close_calibrate_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close_hud),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Live Game & 4-Slot Weapon Loadout Bar for instant mid-match weapon switching
            if (activeLoadout != null) {
                Column(
                    modifier = Modifier
                        .width(204.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("hud_weapon_loadout_bar"),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.width(192.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (hasMultipleLoadouts) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCycleGameLoadout(-1) }
                                    .padding(4.dp)
                                    .testTag("hud_prev_game_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_hud_prev_game_loadout),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = activeLoadout.gameName,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                        )
                        if (hasMultipleLoadouts) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCycleGameLoadout(1) }
                                    .padding(4.dp)
                                    .testTag("hud_next_game_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_hud_next_game_loadout),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.width(192.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WeaponClass.entries.forEach { weapon ->
                            val isSelected = weapon == activeWeaponClass
                            val slotColor = Color(activeLoadout.configFor(weapon).primaryColorHex or 0xFF000000L)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .border(
                                        width = if (isSelected) 1.2.dp else 0.8.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(9.dp)
                                    )
                                    .clickable { onSelectWeapon(weapon) }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                    .testTag("hud_weapon_slot_${weapon.name.lowercase(Locale.ROOT)}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(slotColor)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = stringResource(weapon.shortCodeRes),
                                    fontFamily = MonoFontFamily,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            MiniNudgeButton(icon = Icons.Default.KeyboardArrowUp) { onNudge(0, -1) }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniNudgeButton(icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft) { onNudge(-1, 0) }
                IconButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("hud_reset_center_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = stringResource(R.string.cd_reset_center),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                MiniNudgeButton(icon = Icons.AutoMirrored.Filled.KeyboardArrowRight) { onNudge(1, 0) }
            }
            Spacer(modifier = Modifier.height(2.dp))
            MiniNudgeButton(icon = Icons.Default.KeyboardArrowDown) { onNudge(0, 1) }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(204.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ZoomOutMap,
                    contentDescription = stringResource(R.string.overlay_scale_label),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Slider(
                    value = config.sizeDp.coerceIn(14f, 90f),
                    onValueChange = onScaleChange,
                    valueRange = 14f..90f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hud_scale_slider")
                )
                Text(
                    text = stringResource(R.string.unit_dp_int, config.sizeDp.toInt()),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(204.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Opacity,
                    contentDescription = stringResource(R.string.overlay_opacity_label),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Slider(
                    value = config.opacity.coerceIn(0.10f, 1.00f),
                    onValueChange = onOpacityChange,
                    valueRange = 0.10f..1.00f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hud_opacity_slider")
                )
                Text(
                    text = stringResource(
                        R.string.percent_format,
                        (config.opacity.coerceIn(0.10f, 1.00f) * 100).toInt()
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(204.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.RotateRight,
                    contentDescription = stringResource(R.string.overlay_rotation_label),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Slider(
                    value = config.rotationDeg.coerceIn(0f, 360f),
                    onValueChange = onRotationChange,
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hud_rotation_slider")
                )
                Text(
                    text = stringResource(R.string.unit_deg_int, config.rotationDeg.toInt()),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (savedPresets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(modifier = Modifier.width(204.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = stringResource(R.string.hud_presets_label),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        modifier = Modifier
                            .width(204.dp)
                            .horizontalScroll(rememberScrollState())
                            .testTag("hud_presets_quick_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        savedPresets.forEach { preset ->
                            val isSelected = config.id == preset.id
                            val displayName = PredefinedCrosshairCatalog.resolveDisplayName(context, preset)
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectPreset(preset) }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                                    .testTag("hud_preset_chip_${preset.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.primaryColorHex or 0xFF000000L))
                                        .border(0.6.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                )
                                Text(
                                    text = displayName,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onLockHud,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .width(204.dp)
                    .height(48.dp)
                    .testTag("hud_lock_match_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = stringResource(R.string.cd_lock_hud_match_mode),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.btn_lock_hud_match),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MiniNudgeButton(
    icon: ImageVector,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.cd_nudge_aim),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

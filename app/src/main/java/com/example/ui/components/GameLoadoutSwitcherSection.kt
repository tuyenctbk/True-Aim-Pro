package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CrosshairConfig
import com.example.model.GameLoadoutProfile
import com.example.model.WeaponClass
import com.example.ui.theme.ArenaDarkCanvas
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NeonGreen
import java.util.Locale

@Composable
fun GameLoadoutSwitcherSection(
    loadouts: List<GameLoadoutProfile>,
    activeLoadoutId: String,
    activeWeaponClass: WeaponClass,
    activeConfig: CrosshairConfig,
    onSelectLoadout: (String) -> Unit,
    onSelectWeapon: (WeaponClass) -> Unit,
    onBindActiveToSlot: () -> Unit,
    onShareLoadout: (GameLoadoutProfile) -> Unit,
    onCreateLoadout: (name: String, tag: String) -> Unit,
    onRenameLoadout: (id: String, newName: String, newTag: String) -> Unit,
    onDeleteLoadout: (id: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLoadout = remember(loadouts, activeLoadoutId) {
        loadouts.firstOrNull { it.id == activeLoadoutId } ?: loadouts.firstOrNull()
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingLoadout by remember { mutableStateOf<GameLoadoutProfile?>(null) }
    var deletingLoadout by remember { mutableStateOf<GameLoadoutProfile?>(null) }

    val activeSlotConfig = activeLoadout?.configFor(activeWeaponClass)
    val isSlotSynced = activeSlotConfig != null && activeConfig.matchesVisualSettings(activeSlotConfig)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("game_loadout_switcher_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header Row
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
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SportsEsports,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.loadout_section_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = stringResource(R.string.loadout_section_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Share / Edit / Delete active loadout & Create New button
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activeLoadout != null) {
                        IconButton(
                            onClick = { onShareLoadout(activeLoadout) },
                            modifier = Modifier.testTag("loadout_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.cd_share_game_loadout),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { editingLoadout = activeLoadout },
                            modifier = Modifier.testTag("loadout_edit_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.cd_edit_game_loadout),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (loadouts.size > 1) {
                            IconButton(
                                onClick = { deletingLoadout = activeLoadout },
                                modifier = Modifier.testTag("loadout_delete_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_game_loadout),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("loadout_new_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.cd_create_game_loadout),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Horizontal Game Profile Switcher Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                loadouts.forEach { loadout ->
                    val isSelected = loadout.id == activeLoadout?.id
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainer,
                        animationSpec = tween(200),
                        label = "loadout_chip_bg_${loadout.id}"
                    )
                    val chipBorder by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                        animationSpec = tween(200),
                        label = "loadout_chip_border_${loadout.id}"
                    )
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(chipBg)
                            .border(width = 1.dp, color = chipBorder, shape = RoundedCornerShape(12.dp))
                            .clickable { onSelectLoadout(loadout.id) }
                            .testTag("loadout_game_chip_${loadout.id}")
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = loadout.gameName,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = loadout.tag,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4-Slot Weapon Class Quick Switch Grid
            if (activeLoadout != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeaponClass.entries.forEach { weapon ->
                        val slotConfig = activeLoadout.configFor(weapon)
                        val isWeaponSelected = weapon == activeWeaponClass
                        WeaponSlotTile(
                            weapon = weapon,
                            config = slotConfig,
                            isSelected = isWeaponSelected,
                            onClick = { onSelectWeapon(weapon) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 1-Tap Save Current Reticle to Active Weapon Slot
                val weaponShort = stringResource(activeWeaponClass.shortCodeRes)
                AnimatedContent(
                    targetState = isSlotSynced,
                    transitionSpec = {
                        (fadeIn(tween(200)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(150))
                    },
                    label = "loadout_sync_cta"
                ) { synced ->
                    if (synced) {
                        OutlinedButton(
                            onClick = onBindActiveToSlot,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("loadout_bind_slot_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = NeonGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.loadout_slot_synced_label,
                                    activeLoadout.gameName,
                                    weaponShort
                                ),
                                color = NeonGreen,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Button(
                            onClick = onBindActiveToSlot,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("loadout_bind_slot_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Save,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.loadout_bind_current_btn,
                                    weaponShort,
                                    activeLoadout.gameName
                                ),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        GameLoadoutEditorDialog(
            title = stringResource(R.string.loadout_create_dialog_title),
            initialName = "",
            initialTag = stringResource(R.string.loadout_tag_battle_royale),
            confirmLabel = stringResource(R.string.loadout_create_confirm_btn),
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, tag ->
                showCreateDialog = false
                onCreateLoadout(name, tag)
            }
        )
    }

    editingLoadout?.let { target ->
        GameLoadoutEditorDialog(
            title = stringResource(R.string.loadout_edit_dialog_title),
            initialName = target.gameName,
            initialTag = target.tag,
            confirmLabel = stringResource(R.string.loadout_save_changes_btn),
            onDismiss = { editingLoadout = null },
            onConfirm = { name, tag ->
                editingLoadout = null
                onRenameLoadout(target.id, name, tag)
            }
        )
    }

    deletingLoadout?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingLoadout = null },
            title = {
                Text(text = stringResource(R.string.loadout_delete_dialog_title, target.gameName))
            },
            text = {
                Text(text = stringResource(R.string.loadout_delete_dialog_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingLoadout = null
                        onDeleteLoadout(target.id)
                    },
                    modifier = Modifier.testTag("loadout_delete_confirm_btn")
                ) {
                    Text(
                        text = stringResource(R.string.loadout_delete_confirm_btn),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingLoadout = null }) {
                    Text(text = stringResource(R.string.aim_clear_cancel_btn))
                }
            }
        )
    }
}

@Composable
private fun WeaponSlotTile(
    weapon: WeaponClass,
    config: CrosshairConfig,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileBg by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(200),
        label = "weapon_bg_${weapon.name}"
    )
    val tileBorder by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outline,
        animationSpec = tween(200),
        label = "weapon_border_${weapon.name}"
    )
    val tileBorderW by animateDpAsState(
        targetValue = if (isSelected) 1.5.dp else 1.dp,
        animationSpec = tween(180),
        label = "weapon_bw_${weapon.name}"
    )
    val reticleScale by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "weapon_scale_${weapon.name}"
    )

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .background(tileBg)
            .border(width = tileBorderW, color = tileBorder, shape = RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("loadout_weapon_${weapon.name.lowercase(Locale.ROOT)}")
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .graphicsLayer {
                    scaleX = reticleScale
                    scaleY = reticleScale
                }
                .clip(RoundedCornerShape(9.dp))
                .background(ArenaDarkCanvas)
                .border(
                    width = 0.8.dp,
                    color = Color(config.primaryColorHex or 0xFF000000L).copy(alpha = 0.65f),
                    shape = RoundedCornerShape(9.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            CrosshairView(
                config = config,
                overrideSize = 22.dp
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = stringResource(weapon.shortCodeRes),
            fontFamily = MonoFontFamily,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
        Text(
            text = stringResource(weapon.labelRes),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GameLoadoutEditorDialog(
    title: String,
    initialName: String,
    initialTag: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, tag: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedTag by remember { mutableStateOf(initialTag) }
    val presetTags = listOf(
        stringResource(R.string.loadout_tag_battle_royale),
        stringResource(R.string.loadout_tag_tactical),
        stringResource(R.string.loadout_tag_arena),
        stringResource(R.string.loadout_tag_extraction),
        stringResource(R.string.loadout_tag_custom)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(28) },
                    label = { Text(stringResource(R.string.loadout_game_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("loadout_dialog_name_input")
                )
                Text(
                    text = stringResource(R.string.loadout_genre_tag_label),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presetTags.forEach { tag ->
                        val isTagSelected = selectedTag == tag
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isTagSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { selectedTag = tag }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tag,
                                color = if (isTagSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = if (isTagSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, selectedTag) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("loadout_dialog_save_btn")
            ) {
                Text(text = confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.aim_clear_cancel_btn))
            }
        }
    )
}

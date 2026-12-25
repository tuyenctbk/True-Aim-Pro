package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CrosshairConfig
import com.example.model.DecodedSharePayload
import com.example.model.GameLoadoutProfile
import com.example.model.PredefinedCrosshairCatalog
import com.example.model.ShareCodeCodec
import com.example.model.WeaponClass
import com.example.ui.theme.ArenaDarkCanvas
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NeonGreen
import com.example.util.ShareCardGenerator
import com.example.util.SystemIntentHelper
import java.util.Locale

@Composable
fun ShareCrosshairCardDialog(
    config: CrosshairConfig,
    shortCode: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var isSharingCard by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Visual Card, 1 = Short Code, 2 = JSON
    val jsonString = remember(config) { config.toJson() }
    val displayName = PredefinedCrosshairCatalog.resolveDisplayName(context, config)
    val accentColor = Color(config.primaryColorHex or 0xFF000000L)

    val shareErrorMsg = stringResource(R.string.share_card_error_toast)
    val codeCopiedMsg = stringResource(R.string.code_copied_toast)
    val jsonCopiedMsg = stringResource(R.string.json_copied_toast)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)
    val shareMsgShort = stringResource(R.string.share_preset_message, shortCode)
    val shareMsgJson = stringResource(R.string.share_preset_message, jsonString)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.export_share_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // 3-Mode Tab Bar: Card PNG | Short Code | JSON
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ShareTabChip(
                        label = stringResource(R.string.share_tab_card_png),
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        testTag = "share_tab_card",
                        modifier = Modifier.weight(1f)
                    )
                    ShareTabChip(
                        label = stringResource(R.string.compact_code),
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        testTag = "share_tab_code",
                        modifier = Modifier.weight(1f)
                    )
                    ShareTabChip(
                        label = stringResource(R.string.json_preset),
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        testTag = "share_tab_json",
                        modifier = Modifier.weight(0.85f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Live Visual Card Preview
                ReticleShareCardPreview(
                    config = config,
                    displayName = displayName,
                    shortCode = shortCode,
                    accentColor = accentColor
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Code / JSON Copy Box
                val activeText = if (selectedTab == 2) jsonString else shortCode
                val copyLabel = if (selectedTab == 2) jsonCopiedMsg else codeCopiedMsg
                CodeCopyBox(
                    text = activeText,
                    maxLines = if (selectedTab == 2) 4 else 2,
                    onCopy = {
                        clipboardManager.setText(AnnotatedString(activeText))
                        Toast.makeText(context, copyLabel, Toast.LENGTH_SHORT).show()
                    },
                    testTag = "share_copy_code_btn"
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSharingCard,
                onClick = {
                    when (selectedTab) {
                        0 -> {
                            scope.launch {
                                isSharingCard = true
                                try {
                                    val ok = ShareCardGenerator.shareReticleCardAsync(context, config, shortCode)
                                    if (!ok) {
                                        Toast.makeText(context, shareErrorMsg, Toast.LENGTH_SHORT).show()
                                    }
                                } finally {
                                    isSharingCard = false
                                }
                            }
                        }

                        1 -> {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareMsgShort)
                            }
                            SystemIntentHelper.launchChooserSafely(context, sendIntent, shareChooserTitle)
                        }

                        else -> {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareMsgJson)
                            }
                            SystemIntentHelper.launchChooserSafely(context, sendIntent, shareChooserTitle)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("share_confirm_action_btn")
            ) {
                Icon(
                    imageVector = if (selectedTab == 0) Icons.Default.Image else Icons.Default.IosShare,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when (selectedTab) {
                        0 -> stringResource(R.string.share_card_png_btn)
                        1 -> stringResource(R.string.share_code_btn)
                        else -> stringResource(R.string.share_json_btn)
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_done),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
fun ShareLoadoutCardDialog(
    loadout: GameLoadoutProfile,
    shareCode: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var isSharingCard by remember { mutableStateOf(false) }
    val copiedMsg = stringResource(R.string.loadout_code_copied_toast)
    val shareErrorMsg = stringResource(R.string.share_card_error_toast)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)
    val shareTextCaption = stringResource(R.string.share_card_loadout_caption, loadout.gameName, shareCode)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SportsEsports,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.share_loadout_dialog_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.share_loadout_dialog_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )

                // Live 2x2 Squad Loadout Preview Card
                LoadoutShareCardPreview(loadout = loadout)

                // Copyable TL1 Squad Code
                CodeCopyBox(
                    text = shareCode,
                    maxLines = 2,
                    onCopy = {
                        clipboardManager.setText(AnnotatedString(shareCode))
                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                    },
                    testTag = "share_loadout_copy_btn"
                )

                OutlinedButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareTextCaption)
                        }
                        SystemIntentHelper.launchChooserSafely(context, sendIntent, shareChooserTitle)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_loadout_text_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.IosShare,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.share_loadout_code_only_btn),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSharingCard,
                onClick = {
                    scope.launch {
                        isSharingCard = true
                        try {
                            val ok = ShareCardGenerator.shareLoadoutCardAsync(context, loadout, shareCode)
                            if (!ok) {
                                Toast.makeText(context, shareErrorMsg, Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isSharingCard = false
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("share_loadout_card_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.share_card_png_btn),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_done),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
fun ImportSharePayloadDialog(
    onDismiss: () -> Unit,
    onImportCode: (rawInput: String) -> DecodedSharePayload?
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var inputCode by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    val defaultImportedName = stringResource(R.string.default_imported_reticle_name)
    val defaultLoadoutTag = stringResource(R.string.loadout_tag_custom)

    val livePreview = remember(inputCode, defaultImportedName, defaultLoadoutTag) {
        if (inputCode.isBlank()) null
        else ShareCodeCodec.decodeAny(
            rawInput = inputCode,
            defaultReticleName = defaultImportedName,
            defaultLoadoutTag = defaultLoadoutTag
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.import_code_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.import_code_v2_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )

                OutlinedTextField(
                    value = inputCode,
                    onValueChange = {
                        inputCode = it
                        isError = false
                    },
                    singleLine = false,
                    maxLines = 3,
                    label = { Text(stringResource(R.string.import_code_v2_hint)) },
                    isError = isError,
                    supportingText = if (isError) {
                        {
                            Text(
                                text = stringResource(R.string.invalid_code_v2_error),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 11.sp
                            )
                        }
                    } else null,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_code_input")
                )

                // 1-Tap Paste from Clipboard button
                OutlinedButton(
                    onClick = {
                        val pasted = clipboardManager.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) {
                            inputCode = pasted.trim()
                            isError = false
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.import_clipboard_empty_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("import_paste_clipboard_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.import_paste_clipboard_btn),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Instant Live Preview Card (Reticle OR 4-Slot Loadout)
                when (livePreview) {
                    is DecodedSharePayload.Reticle -> {
                        val cfg = livePreview.config
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_preview_reticle")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ArenaDarkCanvas),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CrosshairView(config = cfg, overrideSize = 34.dp)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.import_detected_reticle_badge),
                                        color = NeonGreen,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.6.sp
                                    )
                                    Text(
                                        text = cfg.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.import_reticle_preview_meta,
                                            stringResource(cfg.style.nameRes),
                                            cfg.sizeDp.toInt(),
                                            cfg.rotationDeg.toInt()
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    is DecodedSharePayload.Loadout -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_preview_loadout"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.import_detected_loadout_badge),
                                color = NeonGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.6.sp
                            )
                            LoadoutShareCardPreview(loadout = livePreview.profile)
                        }
                    }

                    DecodedSharePayload.Invalid -> {
                        Text(
                            text = stringResource(R.string.invalid_code_v2_error),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.sp
                        )
                    }

                    null -> Unit
                }
            }
        },
        confirmButton = {
            val invalidCodeMsg = stringResource(R.string.invalid_code_toast)
            val reticleSuccessMsg = stringResource(R.string.import_success_toast)
            Button(
                onClick = {
                    val result = onImportCode(inputCode)
                    when (result) {
                        is DecodedSharePayload.Reticle -> {
                            Toast.makeText(context, reticleSuccessMsg, Toast.LENGTH_SHORT).show()
                        }

                        is DecodedSharePayload.Loadout -> {
                            Toast.makeText(
                                context,
                                context.getString(R.string.import_loadout_success_toast, result.profile.gameName),
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        else -> {
                            isError = true
                            Toast.makeText(context, invalidCodeMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("import_code_confirm_btn")
            ) {
                Text(
                    text = if (livePreview is DecodedSharePayload.Loadout) {
                        stringResource(R.string.btn_import_loadout)
                    } else {
                        stringResource(R.string.btn_import_equip)
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun ReticleShareCardPreview(
    config: CrosshairConfig,
    displayName: String,
    shortCode: String,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0A1019), Color(0xFF122033), Color(0xFF080D14))
                )
            )
            .border(1.2.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.app_name).uppercase(Locale.ROOT),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(0.8.dp, accentColor, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.share_card_reticle_badge),
                    fontFamily = MonoFontFamily,
                    color = accentColor,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = displayName,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(config.style.nameRes),
            color = Color(0xFFB0BEC5),
            fontSize = 10.5.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ArenaDarkCanvas)
                .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            CrosshairView(config = config, overrideSize = 54.dp)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MiniSpecChip(
                label = stringResource(R.string.share_card_spec_size),
                value = stringResource(R.string.unit_dp_int, config.sizeDp.toInt()),
                accent = accentColor
            )
            MiniSpecChip(
                label = stringResource(R.string.share_card_spec_opacity),
                value = stringResource(R.string.percent_format, (config.opacity * 100).toInt()),
                accent = accentColor
            )
            MiniSpecChip(
                label = stringResource(R.string.share_card_spec_angle),
                value = stringResource(R.string.unit_deg_int, config.rotationDeg.toInt()),
                accent = accentColor
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = shortCode.take(28) + if (shortCode.length > 28) "..." else "",
            fontFamily = MonoFontFamily,
            color = accentColor.copy(alpha = 0.9f),
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LoadoutShareCardPreview(loadout: GameLoadoutProfile) {
    val accentColor = Color(loadout.arConfig.primaryColorHex or 0xFF000000L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0A1019), Color(0xFF122033), Color(0xFF080D14))
                )
            )
            .border(1.2.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = loadout.gameName,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.share_card_loadout_subtitle_format, loadout.tag),
                    color = accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(0.8.dp, accentColor, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.share_card_loadout_badge),
                    fontFamily = MonoFontFamily,
                    color = accentColor,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 2x2 weapon grid
        val rows = listOf(
            WeaponClass.ASSAULT_RIFLE to WeaponClass.SNIPER,
            WeaponClass.SMG to WeaponClass.SHOTGUN
        )
        rows.forEach { (leftW, rightW) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(leftW, rightW).forEach { weapon ->
                    val cfg = loadout.configFor(weapon)
                    val slotColor = Color(cfg.primaryColorHex or 0xFF000000L)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ArenaDarkCanvas)
                            .border(0.8.dp, slotColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(weapon.shortCodeRes),
                            fontFamily = MonoFontFamily,
                            color = slotColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        CrosshairView(config = cfg, overrideSize = 28.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSpecChip(label: String, value: String, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, color = Color(0xFF90A4AE), fontSize = 8.5.sp)
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            color = accent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ShareTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CodeCopyBox(
    text: String,
    maxLines: Int,
    onCopy: () -> Unit,
    testTag: String
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 10.5.sp,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag(testTag)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_code),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

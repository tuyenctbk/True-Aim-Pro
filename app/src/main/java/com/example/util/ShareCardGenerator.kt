package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.CrosshairConfig
import com.example.model.CrosshairStyle
import com.example.model.GameLoadoutProfile
import com.example.model.PredefinedCrosshairCatalog
import com.example.model.WeaponClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates crisp 1080x1350 PNG squad share cards completely offline and shares them
 * via FileProvider with zero storage permissions required.
 */
object ShareCardGenerator {
    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val CACHE_DIR_NAME = "shared_cards"

    fun shareReticleCard(
        context: Context,
        config: CrosshairConfig,
        shareCode: String
    ): Boolean {
        return runCatching {
            val bitmap = renderReticleCardBitmap(context, config, shareCode)
            val uri = try {
                saveBitmapToCache(context, bitmap, "trueaim_reticle.png")
            } finally {
                bitmap.recycle()
            }
            val caption = context.getString(R.string.share_card_reticle_caption, shareCode)
            launchImageShareSheet(context, uri, caption)
        }.getOrDefault(false)
    }

    suspend fun shareReticleCardAsync(
        context: Context,
        config: CrosshairConfig,
        shareCode: String
    ): Boolean {
        val uri = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = renderReticleCardBitmap(context, config, shareCode)
                try {
                    saveBitmapToCache(context, bitmap, "trueaim_reticle.png")
                } finally {
                    bitmap.recycle()
                }
            }.getOrNull()
        } ?: return false
        return withContext(Dispatchers.Main) {
            val caption = context.getString(R.string.share_card_reticle_caption, shareCode)
            launchImageShareSheet(context, uri, caption)
        }
    }

    fun shareLoadoutCard(
        context: Context,
        loadout: GameLoadoutProfile,
        shareCode: String
    ): Boolean {
        return runCatching {
            val bitmap = renderLoadoutCardBitmap(context, loadout, shareCode)
            val uri = try {
                saveBitmapToCache(context, bitmap, "trueaim_loadout.png")
            } finally {
                bitmap.recycle()
            }
            val caption = context.getString(
                R.string.share_card_loadout_caption,
                loadout.gameName,
                shareCode
            )
            launchImageShareSheet(context, uri, caption)
        }.getOrDefault(false)
    }

    suspend fun shareLoadoutCardAsync(
        context: Context,
        loadout: GameLoadoutProfile,
        shareCode: String
    ): Boolean {
        val uri = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = renderLoadoutCardBitmap(context, loadout, shareCode)
                try {
                    saveBitmapToCache(context, bitmap, "trueaim_loadout.png")
                } finally {
                    bitmap.recycle()
                }
            }.getOrNull()
        } ?: return false
        return withContext(Dispatchers.Main) {
            val caption = context.getString(
                R.string.share_card_loadout_caption,
                loadout.gameName,
                shareCode
            )
            launchImageShareSheet(context, uri, caption)
        }
    }

    private fun saveBitmapToCache(context: Context, bitmap: Bitmap, fileName: String): Uri {
        val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun launchImageShareSheet(context: Context, uri: Uri, caption: String): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_chooser_title)
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun renderReticleCardBitmap(
        context: Context,
        config: CrosshairConfig,
        shareCode: String
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accentColor = (config.primaryColorHex or 0xFF000000L).toInt()

        drawCardBackdrop(canvas, accentColor)

        // Brand Header
        drawBrandHeader(
            canvas = canvas,
            appName = context.getString(R.string.app_name),
            badgeText = context.getString(R.string.share_card_reticle_badge),
            accentColor = accentColor
        )

        // Reticle Title & Style
        val title = PredefinedCrosshairCatalog.resolveDisplayName(context, config).take(26)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 62f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(title, CARD_WIDTH / 2f, 250f, titlePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB0BEC5.toInt()
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(context.getString(config.style.nameRes), CARD_WIDTH / 2f, 298f, subtitlePaint)

        // Hero Preview Frame
        val frameRect = RectF(150f, 345f, CARD_WIDTH - 150f, 895f)
        val frameBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B111A.toInt() }
        val frameBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentColor, 150)
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(frameRect, 48f, 48f, frameBgPaint)
        drawSubtleReticleGrid(canvas, frameRect)
        canvas.drawRoundRect(frameRect, 48f, 48f, frameBorderPaint)

        // Draw faithful reticle geometry inside hero frame
        val reticleCx = frameRect.centerX()
        val reticleCy = frameRect.centerY()
        drawCrosshairGeometry(
            canvas = canvas,
            config = config,
            cx = reticleCx,
            cy = reticleCy,
            targetRadiusPx = 185f
        )

        // Spec Chips Row
        val hexStr = String.format(Locale.US, "#%06X", config.primaryColorHex and 0xFFFFFFL)
        val specs = listOf(
            context.getString(R.string.share_card_spec_size) to context.getString(R.string.unit_dp_int, config.sizeDp.toInt()),
            context.getString(R.string.share_card_spec_opacity) to context.getString(R.string.percent_format, (config.opacity * 100).toInt()),
            context.getString(R.string.share_card_spec_angle) to context.getString(R.string.unit_deg_int, config.rotationDeg.toInt()),
            context.getString(R.string.share_card_spec_color) to hexStr
        )
        drawSpecChipsRow(canvas, specs, yTop = 940f, accentColor = accentColor)

        // Share Code Pill
        drawShareCodeFooter(
            canvas = canvas,
            codeLabel = context.getString(R.string.share_card_code_label),
            shareCode = shareCode,
            hintText = context.getString(R.string.share_card_import_hint),
            accentColor = accentColor
        )

        return bitmap
    }

    private fun renderLoadoutCardBitmap(
        context: Context,
        loadout: GameLoadoutProfile,
        shareCode: String
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accentColor = (loadout.arConfig.primaryColorHex or 0xFF000000L).toInt()

        drawCardBackdrop(canvas, accentColor)

        drawBrandHeader(
            canvas = canvas,
            appName = context.getString(R.string.app_name),
            badgeText = context.getString(R.string.share_card_loadout_badge),
            accentColor = accentColor
        )

        // Game Loadout Title & Genre Tag
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 62f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(loadout.gameName.take(22), CARD_WIDTH / 2f, 250f, titlePaint)

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            context.getString(R.string.share_card_loadout_subtitle_format, loadout.tag),
            CARD_WIDTH / 2f,
            298f,
            tagPaint
        )

        // 2x2 Weapon Class Grid (AR, Sniper, SMG, Shotgun)
        val weapons = WeaponClass.entries
        val gridLeft = 90f
        val gridTop = 345f
        val gap = 36f
        val cellW = (CARD_WIDTH - gridLeft * 2f - gap) / 2f
        val cellH = 310f

        weapons.forEachIndexed { index, weapon ->
            val col = index % 2
            val row = index / 2
            val left = gridLeft + col * (cellW + gap)
            val top = gridTop + row * (cellH + gap)
            val rect = RectF(left, top, left + cellW, top + cellH)
            val slotConfig = loadout.configFor(weapon)
            val slotColor = (slotConfig.primaryColorHex or 0xFF000000L).toInt()

            val cellBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B111A.toInt() }
            val cellBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(slotColor, 130)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRoundRect(rect, 34f, 34f, cellBg)
            drawSubtleReticleGrid(canvas, rect)
            canvas.drawRoundRect(rect, 34f, 34f, cellBorder)

            // Weapon Badge Top-Left
            val shortCode = context.getString(weapon.shortCodeRes)
            val labelText = context.getString(weapon.labelRes)
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slotColor
                textSize = 28f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
            }
            canvas.drawText(shortCode, left + 28f, top + 46f, badgePaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB0BEC5.toInt()
                textSize = 22f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(labelText, rect.right - 28f, top + 45f, labelPaint)

            // Reticle Geometry Centered in Slot
            drawCrosshairGeometry(
                canvas = canvas,
                config = slotConfig,
                cx = rect.centerX(),
                cy = rect.centerY() + 14f,
                targetRadiusPx = 74f
            )

            // Bottom style name
            val stylePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF90A4AE.toInt()
                textSize = 20f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                context.getString(slotConfig.style.nameRes),
                rect.centerX(),
                rect.bottom - 22f,
                stylePaint
            )
        }

        drawShareCodeFooter(
            canvas = canvas,
            codeLabel = context.getString(R.string.share_card_loadout_code_label),
            shareCode = shareCode,
            hintText = context.getString(R.string.share_card_import_hint),
            accentColor = accentColor
        )

        return bitmap
    }

    private fun drawCardBackdrop(canvas: Canvas, accentColor: Int) {
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f,
                0f,
                CARD_WIDTH.toFloat(),
                CARD_HEIGHT.toFloat(),
                intArrayOf(0xFF0A1019.toInt(), 0xFF101B2B.toInt(), 0xFF080D14.toInt()),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // Subtle outer border accent
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentColor, 90)
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(
            RectF(28f, 28f, CARD_WIDTH - 28f, CARD_HEIGHT - 28f),
            44f,
            44f,
            borderPaint
        )
    }

    private fun drawBrandHeader(
        canvas: Canvas,
        appName: String,
        badgeText: String,
        accentColor: Int
    ) {
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText(appName.uppercase(Locale.ROOT), 90f, 128f, brandPaint)

        val pillRect = RectF(CARD_WIDTH - 390f, 84f, CARD_WIDTH - 90f, 142f)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accentColor, 40) }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(pillRect, 29f, 29f, pillBg)
        canvas.drawRoundRect(pillRect, 29f, 29f, pillBorder)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(badgeText, pillRect.centerX(), pillRect.centerY() + 8f, badgePaint)
    }

    private fun drawSubtleReticleGrid(canvas: Canvas, rect: RectF) {
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x16FFFFFF
            strokeWidth = 1.5f
        }
        canvas.drawLine(rect.centerX(), rect.top + 24f, rect.centerX(), rect.bottom - 24f, gridPaint)
        canvas.drawLine(rect.left + 24f, rect.centerY(), rect.right - 24f, rect.centerY(), gridPaint)
    }

    private fun drawSpecChipsRow(
        canvas: Canvas,
        specs: List<Pair<String, String>>,
        yTop: Float,
        accentColor: Int
    ) {
        val sidePad = 90f
        val gap = 22f
        val chipW = (CARD_WIDTH - sidePad * 2f - gap * (specs.size - 1)) / specs.size
        val chipH = 112f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF141E2C.toInt() }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF28384E.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8FA3B8.toInt()
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        specs.forEachIndexed { i, (label, value) ->
            val left = sidePad + i * (chipW + gap)
            val rect = RectF(left, yTop, left + chipW, yTop + chipH)
            canvas.drawRoundRect(rect, 22f, 22f, bgPaint)
            canvas.drawRoundRect(rect, 22f, 22f, borderPaint)
            canvas.drawText(label, rect.centerX(), yTop + 42f, labelPaint)
            canvas.drawText(value, rect.centerX(), yTop + 86f, valuePaint)
        }
    }

    private fun drawShareCodeFooter(
        canvas: Canvas,
        codeLabel: String,
        shareCode: String,
        hintText: String,
        accentColor: Int
    ) {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF90A4AE.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(codeLabel, CARD_WIDTH / 2f, 1118f, labelPaint)

        val codeRect = RectF(90f, 1138f, CARD_WIDTH - 90f, 1230f)
        val codeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A1018.toInt() }
        val codeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentColor, 180)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(codeRect, 24f, 24f, codeBg)
        canvas.drawRoundRect(codeRect, 24f, 24f, codeBorder)

        val displayCode = if (shareCode.length > 36) {
            shareCode.take(33) + "..."
        } else shareCode

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = if (displayCode.length > 28) 28f else 33f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(displayCode, codeRect.centerX(), codeRect.centerY() + 11f, codePaint)

        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF78909C.toInt()
            textSize = 23f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(hintText, CARD_WIDTH / 2f, 1286f, hintPaint)
    }

    private fun drawCrosshairGeometry(
        canvas: Canvas,
        config: CrosshairConfig,
        cx: Float,
        cy: Float,
        targetRadiusPx: Float
    ) {
        val alphaInt = (config.opacity.coerceIn(0.10f, 1.0f) * 255f).toInt()
        val mainColor = withAlpha((config.primaryColorHex or 0xFF000000L).toInt(), alphaInt)
        val outlineColor = withAlpha((config.outlineColorHex or 0xFF000000L).toInt(), alphaInt)
        val scale = (targetRadiusPx * 2f / config.sizeDp.coerceAtLeast(14f)).coerceIn(1.5f, 14f)

        val thickness = (config.thicknessDp * scale).coerceAtLeast(3f)
        val outlinePad = (config.outlineThicknessDp * scale).coerceAtLeast(2f)
        val outlineThickness = thickness + outlinePad * 2f
        val gap = (config.gapDp * scale).coerceIn(0f, targetRadiusPx * 0.72f)
        val dotR = (config.centerDotSizeDp * scale / 2f).coerceAtMost(targetRadiusPx * 0.4f)

        fun strokePaint(color: Int, width: Float, cap: Paint.Cap = Paint.Cap.ROUND) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.style = Paint.Style.STROKE
            this.strokeWidth = width
            this.strokeCap = cap
            this.strokeJoin = Paint.Join.ROUND
        }

        fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.style = Paint.Style.FILL
        }

        fun drawArms(radius: Float, g: Float, paint: Paint, skipTop: Boolean) {
            if (g >= radius) return
            canvas.drawLine(cx + g, cy, cx + radius, cy, paint)
            canvas.drawLine(cx - g, cy, cx - radius, cy, paint)
            canvas.drawLine(cx, cy + g, cx, cy + radius, paint)
            if (!skipTop) canvas.drawLine(cx, cy - g, cx, cy - radius, paint)
        }

        canvas.save()
        canvas.rotate(config.rotationDeg, cx, cy)

        when (config.style) {
            CrosshairStyle.CLASSIC_CROSS, CrosshairStyle.T_SHAPE -> {
                val isT = config.tStyle || config.style == CrosshairStyle.T_SHAPE
                if (config.outlineEnabled) drawArms(targetRadiusPx, gap, strokePaint(outlineColor, outlineThickness), isT)
                drawArms(targetRadiusPx, gap, strokePaint(mainColor, thickness), isT)
            }

            CrosshairStyle.PRECISION_DOT -> {
                val ringR = (targetRadiusPx * 0.68f).coerceAtLeast(dotR + thickness)
                if (config.outlineEnabled) canvas.drawCircle(cx, cy, ringR, strokePaint(outlineColor, outlineThickness))
                canvas.drawCircle(cx, cy, ringR, strokePaint(mainColor, thickness))
            }

            CrosshairStyle.TACTICAL_CIRCLE -> {
                val r = targetRadiusPx * 0.52f
                val armStart = (r + gap * 0.45f).coerceAtMost(targetRadiusPx)
                if (config.outlineEnabled) {
                    canvas.drawCircle(cx, cy, r, strokePaint(outlineColor, outlineThickness))
                    drawArms(targetRadiusPx, armStart, strokePaint(outlineColor, outlineThickness), config.tStyle)
                }
                canvas.drawCircle(cx, cy, r, strokePaint(mainColor, thickness))
                drawArms(targetRadiusPx, armStart, strokePaint(mainColor, thickness), config.tStyle)
            }

            CrosshairStyle.MIL_DOT_SNIPER -> {
                if (config.outlineEnabled) drawArms(targetRadiusPx, gap, strokePaint(outlineColor, outlineThickness), false)
                drawArms(targetRadiusPx, gap, strokePaint(mainColor, thickness), false)
                val milR = thickness * 0.85f
                for (i in 1..3) {
                    val d = gap + i * (targetRadiusPx - gap) / 4f
                    if (d < targetRadiusPx - milR) {
                        val pts = listOf(cx + d to cy, cx - d to cy, cx to cy + d, cx to cy - d)
                        if (config.outlineEnabled) pts.forEach { (px, py) -> canvas.drawCircle(px, py, milR + outlinePad * 0.7f, fillPaint(outlineColor)) }
                        pts.forEach { (px, py) -> canvas.drawCircle(px, py, milR, fillPaint(mainColor)) }
                    }
                }
            }

            CrosshairStyle.CYBER_HEX -> {
                val hexR = targetRadiusPx * 0.62f
                val path = Path()
                for (i in 0 until 6) {
                    val a = Math.toRadians((i * 60 - 90).toDouble())
                    val px = cx + (hexR * cos(a)).toFloat()
                    val py = cy + (hexR * sin(a)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                if (config.outlineEnabled) canvas.drawPath(path, strokePaint(outlineColor, outlineThickness))
                canvas.drawPath(path, strokePaint(mainColor, thickness))
            }

            CrosshairStyle.CHEVRON_ARROW -> {
                val path = Path().apply {
                    moveTo(cx - targetRadiusPx * 0.5f, cy + targetRadiusPx * 0.35f)
                    lineTo(cx, cy - targetRadiusPx * 0.35f)
                    lineTo(cx + targetRadiusPx * 0.5f, cy + targetRadiusPx * 0.35f)
                }
                if (config.outlineEnabled) {
                    canvas.drawPath(path, strokePaint(outlineColor, outlineThickness))
                    canvas.drawLine(cx, cy + targetRadiusPx * 0.45f, cx, cy + targetRadiusPx * 0.92f, strokePaint(outlineColor, outlineThickness))
                }
                canvas.drawPath(path, strokePaint(mainColor, thickness))
                canvas.drawLine(cx, cy + targetRadiusPx * 0.45f, cx, cy + targetRadiusPx * 0.92f, strokePaint(mainColor, thickness))
            }

            CrosshairStyle.SHOTGUN_BOX -> {
                val extent = (targetRadiusPx * 0.52f + gap * 0.35f).coerceAtMost(targetRadiusPx * 0.92f)
                val len = targetRadiusPx * 0.25f
                fun drawCorner(x: Float, y: Float, dx: Float, dy: Float, paint: Paint) {
                    val p = Path().apply {
                        moveTo(x, y + dy * len)
                        lineTo(x, y)
                        lineTo(x + dx * len, y)
                    }
                    canvas.drawPath(p, paint)
                }
                if (config.outlineEnabled) {
                    val op = strokePaint(outlineColor, outlineThickness, Paint.Cap.SQUARE)
                    drawCorner(cx - extent, cy - extent, 1f, 1f, op)
                    drawCorner(cx + extent, cy - extent, -1f, 1f, op)
                    drawCorner(cx + extent, cy + extent, -1f, -1f, op)
                    drawCorner(cx - extent, cy + extent, 1f, -1f, op)
                }
                val mp = strokePaint(mainColor, thickness, Paint.Cap.SQUARE)
                drawCorner(cx - extent, cy - extent, 1f, 1f, mp)
                drawCorner(cx + extent, cy - extent, -1f, 1f, mp)
                drawCorner(cx + extent, cy + extent, -1f, -1f, mp)
                drawCorner(cx - extent, cy + extent, 1f, -1f, mp)
            }

            CrosshairStyle.DYNAMIC_RING -> {
                val arcR = targetRadiusPx * 0.7f
                val oval = RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
                val gapAngle = 24f
                val sweep = (360f - gapAngle * 4f) / 4f
                for (i in 0 until 4) {
                    val start = i * (sweep + gapAngle) + gapAngle / 2f
                    if (config.outlineEnabled) canvas.drawArc(oval, start, sweep, false, strokePaint(outlineColor, outlineThickness * 1.15f))
                    canvas.drawArc(oval, start, sweep, false, strokePaint(mainColor, thickness * 1.15f))
                }
            }

            CrosshairStyle.TRI_BLADE -> {
                for (i in 0 until 3) {
                    val a = Math.toRadians((i * 120 - 90).toDouble())
                    val x1 = cx + (gap * cos(a)).toFloat()
                    val y1 = cy + (gap * sin(a)).toFloat()
                    val x2 = cx + (targetRadiusPx * cos(a)).toFloat()
                    val y2 = cy + (targetRadiusPx * sin(a)).toFloat()
                    if (config.outlineEnabled) canvas.drawLine(x1, y1, x2, y2, strokePaint(outlineColor, outlineThickness))
                    canvas.drawLine(x1, y1, x2, y2, strokePaint(mainColor, thickness))
                }
            }

            CrosshairStyle.HOLLOW_DIAMOND -> {
                val extent = (targetRadiusPx * 0.56f + gap * 0.3f).coerceAtMost(targetRadiusPx * 0.92f)
                val p = Path().apply {
                    moveTo(cx, cy - extent)
                    lineTo(cx + extent, cy)
                    lineTo(cx, cy + extent)
                    lineTo(cx - extent, cy)
                    close()
                }
                if (config.outlineEnabled) canvas.drawPath(p, strokePaint(outlineColor, outlineThickness))
                canvas.drawPath(p, strokePaint(mainColor, thickness))
            }

            CrosshairStyle.CROSS_CIRCLE -> {
                val r = targetRadiusPx * 0.5f
                if (config.outlineEnabled) {
                    canvas.drawCircle(cx, cy, r, strokePaint(outlineColor, outlineThickness))
                    drawArms(targetRadiusPx, 0f, strokePaint(outlineColor, outlineThickness), false)
                }
                canvas.drawCircle(cx, cy, r, strokePaint(mainColor, thickness))
                drawArms(targetRadiusPx, 0f, strokePaint(mainColor, thickness), false)
            }

            CrosshairStyle.CORNER_BRACKETS -> {
                val len = targetRadiusPx * 0.35f
                val dist = targetRadiusPx * 0.7f
                fun drawBracket(x: Float, y: Float, dx: Float, dy: Float, paint: Paint) {
                    val p = Path().apply {
                        moveTo(x, y - dy * len)
                        lineTo(x, y)
                        lineTo(x - dx * len, y)
                    }
                    canvas.drawPath(p, paint)
                }
                if (config.outlineEnabled) {
                    val op = strokePaint(outlineColor, outlineThickness)
                    drawBracket(cx - dist, cy - dist, -1f, -1f, op)
                    drawBracket(cx + dist, cy - dist, 1f, -1f, op)
                    drawBracket(cx + dist, cy + dist, 1f, 1f, op)
                    drawBracket(cx - dist, cy + dist, -1f, 1f, op)
                }
                val mp = strokePaint(mainColor, thickness)
                drawBracket(cx - dist, cy - dist, -1f, -1f, mp)
                drawBracket(cx + dist, cy - dist, 1f, -1f, mp)
                drawBracket(cx + dist, cy + dist, 1f, 1f, mp)
                drawBracket(cx - dist, cy + dist, -1f, 1f, mp)
            }

            CrosshairStyle.SONAR_RADAR -> {
                val r1 = targetRadiusPx * 0.35f
                val r2 = targetRadiusPx * 0.75f
                if (config.outlineEnabled) {
                    canvas.drawCircle(cx, cy, r2, strokePaint(outlineColor, outlineThickness))
                    drawArms(targetRadiusPx, r1, strokePaint(outlineColor, outlineThickness), false)
                }
                canvas.drawCircle(cx, cy, r1, strokePaint(withAlpha(mainColor, (alphaInt * 0.55f).toInt()), thickness * 0.8f))
                canvas.drawCircle(cx, cy, r2, strokePaint(mainColor, thickness))
                drawArms(targetRadiusPx, r1, strokePaint(mainColor, thickness), false)
            }

            CrosshairStyle.MICRO_PLUS -> {
                val microLen = targetRadiusPx * 0.45f
                if (config.outlineEnabled) drawArms(microLen, 0f, strokePaint(outlineColor, outlineThickness), false)
                drawArms(microLen, 0f, strokePaint(mainColor, thickness), false)
            }

            CrosshairStyle.HEARTBEAT -> {
                val p = Path().apply {
                    moveTo(cx - targetRadiusPx, cy)
                    lineTo(cx - targetRadiusPx * 0.4f, cy)
                    lineTo(cx - targetRadiusPx * 0.2f, cy - targetRadiusPx * 0.45f)
                    lineTo(cx, cy + targetRadiusPx * 0.45f)
                    lineTo(cx + targetRadiusPx * 0.2f, cy - targetRadiusPx * 0.3f)
                    lineTo(cx + targetRadiusPx * 0.4f, cy)
                    lineTo(cx + targetRadiusPx, cy)
                }
                if (config.outlineEnabled) canvas.drawPath(p, strokePaint(outlineColor, outlineThickness))
                canvas.drawPath(p, strokePaint(mainColor, thickness))
            }
        }

        if (config.centerDot && dotR > 0f) {
            if (config.outlineEnabled) canvas.drawCircle(cx, cy, dotR + outlinePad, fillPaint(outlineColor))
            canvas.drawCircle(cx, cy, dotR, fillPaint(mainColor))
        }

        canvas.restore()
    }

    private fun withAlpha(argb: Int, alpha: Int): Int {
        return (alpha.coerceIn(0, 255) shl 24) or (argb and 0x00FFFFFF)
    }
}

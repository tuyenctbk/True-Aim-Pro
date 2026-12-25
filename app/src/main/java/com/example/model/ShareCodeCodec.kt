package com.example.model

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlin.math.roundToInt

sealed interface DecodedSharePayload {
    data class Reticle(val config: CrosshairConfig) : DecodedSharePayload
    data class Loadout(val profile: GameLoadoutProfile) : DecodedSharePayload
    data object Invalid : DecodedSharePayload
}

/**
 * Compact URL-safe share code encoder/decoder for both single reticles (`TA2-...`)
 * and full 4-slot game weapon loadouts (`TL1-...`), with full backward compatibility
 * for legacy semicolon codes (`TA;...`) and raw JSON presets.
 */
object ShareCodeCodec {
    const val PREFIX_RETICLE_V2 = "TA2-"
    const val PREFIX_LOADOUT_V1 = "TL1-"
    const val PREFIX_RETICLE_LEGACY = "TA;"

    private const val BINARY_RETICLE_VERSION: Int = 1
    private const val BINARY_LOADOUT_VERSION: Int = 1
    private const val MAX_NAME_LEN = 28
    private const val MAX_TAG_LEN = 18

    private const val FLAG_CENTER_DOT = 1 shl 0
    private const val FLAG_OUTLINE_ENABLED = 1 shl 1
    private const val FLAG_T_STYLE = 1 shl 2

    fun encodeReticleShortCode(config: CrosshairConfig): String {
        val normalized = config.normalizedForPreset()
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeByte(BINARY_RETICLE_VERSION)
            writeCompactReticle(out, normalized)
        }
        val b64 = Base64.encodeToString(
            baos.toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$PREFIX_RETICLE_V2$b64"
    }

    fun encodeLoadoutShortCode(profile: GameLoadoutProfile): String {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeByte(BINARY_LOADOUT_VERSION)
            writeBoundedUtf8(out, profile.gameName, MAX_NAME_LEN)
            writeBoundedUtf8(out, profile.tag, MAX_TAG_LEN)
            writeCompactReticle(out, profile.arConfig.normalizedForPreset())
            writeCompactReticle(out, profile.sniperConfig.normalizedForPreset())
            writeCompactReticle(out, profile.smgConfig.normalizedForPreset())
            writeCompactReticle(out, profile.shotgunConfig.normalizedForPreset())
        }
        val b64 = Base64.encodeToString(
            baos.toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$PREFIX_LOADOUT_V1$b64"
    }

    fun encodeLoadoutJson(profile: GameLoadoutProfile): String {
        return JSONObject().apply {
            put("type", "trueaim_loadout")
            put("version", 1)
            put("gameName", profile.gameName)
            put("tag", profile.tag)
            put("ar", JSONObject(profile.arConfig.toJson()))
            put("sniper", JSONObject(profile.sniperConfig.toJson()))
            put("smg", JSONObject(profile.smgConfig.toJson()))
            put("shotgun", JSONObject(profile.shotgunConfig.toJson()))
        }.toString(2)
    }

    fun decodeAny(
        rawInput: String,
        defaultReticleName: String = "Imported Reticle",
        defaultLoadoutTag: String = "Custom"
    ): DecodedSharePayload {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return DecodedSharePayload.Invalid

        // Extract code token if user pasted an entire chat message containing a TA2-/TL1- code
        val extractedV2 = extractPrefixedToken(trimmed, PREFIX_RETICLE_V2)
        if (extractedV2 != null) {
            decodeReticleV2(extractedV2, defaultReticleName)?.let {
                return DecodedSharePayload.Reticle(it)
            }
        }

        val extractedLoadout = extractPrefixedToken(trimmed, PREFIX_LOADOUT_V1)
        if (extractedLoadout != null) {
            decodeLoadoutV1(extractedLoadout, defaultReticleName, defaultLoadoutTag)?.let {
                return DecodedSharePayload.Loadout(it)
            }
        }

        if (trimmed.contains(PREFIX_RETICLE_LEGACY)) {
            val startIdx = trimmed.indexOf(PREFIX_RETICLE_LEGACY)
            val legacyLine = trimmed.substring(startIdx).lineSequence().first().trim()
            decodeLegacyReticle(legacyLine, defaultReticleName)?.let {
                return DecodedSharePayload.Reticle(it)
            }
        }

        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            decodeJsonPayload(trimmed, defaultReticleName, defaultLoadoutTag)?.let {
                return it
            }
        }

        return DecodedSharePayload.Invalid
    }

    private fun extractPrefixedToken(text: String, prefix: String): String? {
        val idx = text.indexOf(prefix)
        if (idx < 0) return null
        val sub = text.substring(idx)
        val token = sub.takeWhile { ch ->
            ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '='
        }
        return token.takeIf { it.length > prefix.length }
    }

    private fun writeCompactReticle(out: DataOutputStream, c: CrosshairConfig) {
        out.writeByte(c.style.ordinal)
        out.writeByte(c.sizeDp.coerceIn(14f, 90f).roundToInt())
        out.writeByte((c.thicknessDp.coerceIn(1f, 12f) * 10f).roundToInt().coerceIn(10, 120))
        out.writeByte(c.gapDp.coerceIn(0f, 40f).roundToInt())
        var flags = 0
        if (c.centerDot) flags = flags or FLAG_CENTER_DOT
        if (c.outlineEnabled) flags = flags or FLAG_OUTLINE_ENABLED
        if (c.tStyle) flags = flags or FLAG_T_STYLE
        out.writeByte(flags)
        out.writeByte((c.centerDotSizeDp.coerceIn(1f, 15f) * 10f).roundToInt().coerceIn(10, 150))
        val rot = (((c.rotationDeg % 360f) + 360f) % 360f).roundToInt().coerceIn(0, 359)
        out.writeShort(rot)
        out.writeByte((c.opacity.coerceIn(0.10f, 1.00f) * 100f).roundToInt().coerceIn(10, 100))
        writeRgb(out, c.primaryColorHex)
        writeRgb(out, c.outlineColorHex)
        out.writeByte((c.outlineThicknessDp.coerceIn(0.5f, 6f) * 10f).roundToInt().coerceIn(5, 60))
        out.writeByte(c.offsetX.coerceIn(-120, 120))
        out.writeByte(c.offsetY.coerceIn(-120, 120))
        writeBoundedUtf8(out, c.name, MAX_NAME_LEN)
    }

    private fun readCompactReticle(
        input: DataInputStream,
        id: String,
        defaultName: String
    ): CrosshairConfig {
        val styles = CrosshairStyle.entries
        val styleOrd = input.readUnsignedByte().coerceIn(0, styles.lastIndex)
        val sizeDp = input.readUnsignedByte().toFloat().coerceIn(14f, 90f)
        val thicknessDp = (input.readUnsignedByte() / 10f).coerceIn(1f, 12f)
        val gapDp = input.readUnsignedByte().toFloat().coerceIn(0f, 40f)
        val flags = input.readUnsignedByte()
        val centerDotSizeDp = (input.readUnsignedByte() / 10f).coerceIn(1f, 15f)
        val rotationDeg = input.readUnsignedShort().toFloat().coerceIn(0f, 359f)
        val opacity = (input.readUnsignedByte() / 100f).coerceIn(0.10f, 1.00f)
        val primaryRgb = readRgb(input)
        val outlineRgb = readRgb(input)
        val outlineThicknessDp = (input.readUnsignedByte() / 10f).coerceIn(0.5f, 6f)
        val offsetX = input.readByte().toInt()
        val offsetY = input.readByte().toInt()
        val rawName = readBoundedUtf8(input, MAX_NAME_LEN).trim().ifBlank { defaultName }

        return CrosshairConfig(
            id = id,
            name = rawName,
            style = styles[styleOrd],
            sizeDp = sizeDp,
            thicknessDp = thicknessDp,
            gapDp = gapDp,
            centerDot = (flags and FLAG_CENTER_DOT) != 0,
            centerDotSizeDp = centerDotSizeDp,
            rotationDeg = rotationDeg,
            opacity = opacity,
            primaryColorHex = primaryRgb,
            outlineEnabled = (flags and FLAG_OUTLINE_ENABLED) != 0,
            outlineColorHex = outlineRgb,
            outlineThicknessDp = outlineThicknessDp,
            tStyle = (flags and FLAG_T_STYLE) != 0,
            offsetX = offsetX,
            offsetY = offsetY,
            isCustom = true,
            category = CrosshairConfig.CATEGORY_CUSTOM
        ).normalizedForPreset()
    }

    private fun decodeReticleV2(token: String, defaultName: String): CrosshairConfig? {
        return runCatching {
            val payload = token.removePrefix(PREFIX_RETICLE_V2)
            val bytes = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readUnsignedByte()
                if (version != BINARY_RETICLE_VERSION) return null
                readCompactReticle(
                    input = input,
                    id = "imported_${System.currentTimeMillis()}",
                    defaultName = defaultName
                )
            }
        }.getOrNull()
    }

    private fun decodeLoadoutV1(
        token: String,
        defaultReticleName: String,
        defaultTag: String
    ): GameLoadoutProfile? {
        return runCatching {
            val payload = token.removePrefix(PREFIX_LOADOUT_V1)
            val bytes = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readUnsignedByte()
                if (version != BINARY_LOADOUT_VERSION) return null
                val gameName = readBoundedUtf8(input, MAX_NAME_LEN).trim().ifBlank { defaultReticleName }
                val tag = readBoundedUtf8(input, MAX_TAG_LEN).trim().ifBlank { defaultTag }
                val id = "loadout_imp_${UUID.randomUUID()}"
                val ar = readCompactReticle(input, "${id}_ar", "$gameName • AR")
                val sniper = readCompactReticle(input, "${id}_sniper", "$gameName • SNP")
                val smg = readCompactReticle(input, "${id}_smg", "$gameName • SMG")
                val shotgun = readCompactReticle(input, "${id}_shotgun", "$gameName • SHG")
                GameLoadoutProfile(
                    id = id,
                    gameName = gameName,
                    tag = tag,
                    isStarter = false,
                    arConfig = ar,
                    sniperConfig = sniper,
                    smgConfig = smg,
                    shotgunConfig = shotgun,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        }.getOrNull()
    }

    private fun decodeLegacyReticle(code: String, defaultName: String): CrosshairConfig? {
        return runCatching {
            if (!code.startsWith(PREFIX_RETICLE_LEGACY)) return null
            val parts = code.split(";")
            if (parts.size < 12) return null

            val style = CrosshairStyle.valueOf(parts[1])
            val sizeDp = parts[2].toFloat().coerceIn(10f, 100f)
            val thicknessDp = parts[3].toFloat().coerceIn(1f, 12f)
            val gapDp = parts[4].toFloat().coerceIn(0f, 40f)
            val centerDot = parts[5] == "1"
            val centerDotSizeDp = parts[6].toFloat().coerceIn(1f, 15f)
            val rotationDeg = parts[7].toFloat().coerceIn(0f, 360f)
            val opacity = parts[8].toFloat().coerceIn(0.1f, 1.0f)
            val colorHex = parts[9].toLong(16)
            val outlineEnabled = parts[10] == "1"
            val tStyle = parts[11] == "1"
            val name = if (parts.size > 12) {
                parts.drop(12).joinToString(";").trim().ifBlank { defaultName }
            } else {
                defaultName
            }

            CrosshairConfig(
                id = "imported_${System.currentTimeMillis()}",
                name = name,
                style = style,
                sizeDp = sizeDp,
                thicknessDp = thicknessDp,
                gapDp = gapDp,
                centerDot = centerDot,
                centerDotSizeDp = centerDotSizeDp,
                rotationDeg = rotationDeg,
                opacity = opacity,
                primaryColorHex = colorHex,
                outlineEnabled = outlineEnabled,
                tStyle = tStyle,
                isCustom = true,
                category = CrosshairConfig.CATEGORY_CUSTOM
            ).normalizedForPreset()
        }.getOrNull()
    }

    private fun decodeJsonPayload(
        rawJson: String,
        defaultReticleName: String,
        defaultTag: String
    ): DecodedSharePayload? {
        return runCatching {
            val obj = JSONObject(rawJson)
            if (obj.optString("type") == "trueaim_loadout") {
                val id = "loadout_imp_${UUID.randomUUID()}"
                val gameName = obj.optString("gameName", defaultReticleName).trim().ifBlank { defaultReticleName }
                val tag = obj.optString("tag", defaultTag).trim().ifBlank { defaultTag }
                val ar = parseReticleJson(obj.getJSONObject("ar"), "${id}_ar", "$gameName • AR")
                val sniper = parseReticleJson(obj.getJSONObject("sniper"), "${id}_sniper", "$gameName • SNP")
                val smg = parseReticleJson(obj.getJSONObject("smg"), "${id}_smg", "$gameName • SMG")
                val shotgun = parseReticleJson(obj.getJSONObject("shotgun"), "${id}_shotgun", "$gameName • SHG")
                DecodedSharePayload.Loadout(
                    GameLoadoutProfile(
                        id = id,
                        gameName = gameName,
                        tag = tag,
                        isStarter = false,
                        arConfig = ar,
                        sniperConfig = sniper,
                        smgConfig = smg,
                        shotgunConfig = shotgun,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            } else {
                val hasRecognizedKey = obj.has("style") ||
                    obj.has("sizeDp") ||
                    obj.has("primaryColorHex") ||
                    obj.has("thicknessDp") ||
                    obj.has("gapDp")
                if (!hasRecognizedKey) return null
                DecodedSharePayload.Reticle(
                    parseReticleJson(obj, "imported_${System.currentTimeMillis()}", defaultReticleName)
                )
            }
        }.getOrNull()
    }

    private fun parseReticleJson(obj: JSONObject, id: String, fallbackName: String): CrosshairConfig {
        val styleName = obj.optString("style", CrosshairStyle.CLASSIC_CROSS.name)
        val style = runCatching { CrosshairStyle.valueOf(styleName) }.getOrDefault(CrosshairStyle.CLASSIC_CROSS)
        return CrosshairConfig(
            id = id,
            name = obj.optString("name", fallbackName).trim().ifBlank { fallbackName },
            style = style,
            sizeDp = obj.optDouble("sizeDp", 36.0).toFloat(),
            thicknessDp = obj.optDouble("thicknessDp", 3.0).toFloat(),
            gapDp = obj.optDouble("gapDp", 8.0).toFloat(),
            centerDot = obj.optBoolean("centerDot", true),
            centerDotSizeDp = obj.optDouble("centerDotSizeDp", 4.0).toFloat(),
            rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat(),
            opacity = obj.optDouble("opacity", 1.0).toFloat(),
            primaryColorHex = obj.optLong("primaryColorHex", 0xFF00E676),
            outlineEnabled = obj.optBoolean("outlineEnabled", true),
            outlineColorHex = obj.optLong("outlineColorHex", 0xFF000000),
            outlineThicknessDp = obj.optDouble("outlineThicknessDp", 1.5).toFloat(),
            tStyle = obj.optBoolean("tStyle", false),
            offsetX = obj.optInt("offsetX", 0),
            offsetY = obj.optInt("offsetY", 0),
            isCustom = true,
            category = CrosshairConfig.CATEGORY_CUSTOM
        ).normalizedForPreset()
    }

    private fun writeRgb(out: DataOutputStream, argb: Long) {
        out.writeByte(((argb shr 16) and 0xFFL).toInt())
        out.writeByte(((argb shr 8) and 0xFFL).toInt())
        out.writeByte((argb and 0xFFL).toInt())
    }

    private fun readRgb(input: DataInputStream): Long {
        val r = input.readUnsignedByte().toLong()
        val g = input.readUnsignedByte().toLong()
        val b = input.readUnsignedByte().toLong()
        return 0xFF000000L or (r shl 16) or (g shl 8) or b
    }

    private fun writeBoundedUtf8(out: DataOutputStream, value: String, maxChars: Int) {
        val trimmed = value.trim().take(maxChars)
        val sb = StringBuilder()
        var i = 0
        while (i < trimmed.length) {
            val cp = trimmed.codePointAt(i)
            val charCount = Character.charCount(cp)
            val candidate = String(Character.toChars(cp))
            val nextLen = (sb.toString() + candidate).toByteArray(StandardCharsets.UTF_8).size
            if (nextLen > 96) break
            sb.append(candidate)
            i += charCount
        }
        val bounded = sb.toString().toByteArray(StandardCharsets.UTF_8)
        out.writeByte(bounded.size)
        out.write(bounded, 0, bounded.size)
    }

    private fun readBoundedUtf8(input: DataInputStream, maxChars: Int): String {
        val len = input.readUnsignedByte().coerceIn(0, 96)
        val buf = ByteArray(len)
        input.readFully(buf)
        return String(buf, StandardCharsets.UTF_8).take(maxChars)
    }
}

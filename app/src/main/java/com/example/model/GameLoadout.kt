package com.example.model

import android.content.Context
import androidx.annotation.StringRes
import com.example.R

enum class WeaponClass(
    @param:StringRes val labelRes: Int,
    @param:StringRes val shortCodeRes: Int
) {
    ASSAULT_RIFLE(
        labelRes = R.string.weapon_class_ar_label,
        shortCodeRes = R.string.weapon_class_ar_short
    ),
    SNIPER(
        labelRes = R.string.weapon_class_sniper_label,
        shortCodeRes = R.string.weapon_class_sniper_short
    ),
    SMG(
        labelRes = R.string.weapon_class_smg_label,
        shortCodeRes = R.string.weapon_class_smg_short
    ),
    SHOTGUN(
        labelRes = R.string.weapon_class_shotgun_label,
        shortCodeRes = R.string.weapon_class_shotgun_short
    );

    fun next(): WeaponClass {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

data class GameLoadoutProfile(
    val id: String,
    val gameName: String,
    val tag: String,
    val isStarter: Boolean = false,
    val arConfig: CrosshairConfig,
    val sniperConfig: CrosshairConfig,
    val smgConfig: CrosshairConfig,
    val shotgunConfig: CrosshairConfig,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun configFor(weapon: WeaponClass): CrosshairConfig = when (weapon) {
        WeaponClass.ASSAULT_RIFLE -> arConfig
        WeaponClass.SNIPER -> sniperConfig
        WeaponClass.SMG -> smgConfig
        WeaponClass.SHOTGUN -> shotgunConfig
    }

    fun withWeaponConfig(weapon: WeaponClass, config: CrosshairConfig): GameLoadoutProfile = when (weapon) {
        WeaponClass.ASSAULT_RIFLE -> copy(arConfig = config, updatedAtMs = System.currentTimeMillis())
        WeaponClass.SNIPER -> copy(sniperConfig = config, updatedAtMs = System.currentTimeMillis())
        WeaponClass.SMG -> copy(smgConfig = config, updatedAtMs = System.currentTimeMillis())
        WeaponClass.SHOTGUN -> copy(shotgunConfig = config, updatedAtMs = System.currentTimeMillis())
    }
}

object StarterGameLoadouts {
    const val ID_BATTLE_ROYALE = "starter_battle_royale"
    const val ID_TACTICAL_SHOOTER = "starter_tactical_shooter"
    const val ID_ARENA_FPS = "starter_arena_fps"

    fun createDefaults(context: Context): List<GameLoadoutProfile> {
        val now = System.currentTimeMillis()
        val brName = context.getString(R.string.loadout_starter_br_name)
        val brTag = context.getString(R.string.loadout_tag_battle_royale)

        val tacName = context.getString(R.string.loadout_starter_tactical_name)
        val tacTag = context.getString(R.string.loadout_tag_tactical)

        val arenaName = context.getString(R.string.loadout_starter_arena_name)
        val arenaTag = context.getString(R.string.loadout_tag_arena)

        val arShort = context.getString(WeaponClass.ASSAULT_RIFLE.shortCodeRes)
        val snpShort = context.getString(WeaponClass.SNIPER.shortCodeRes)
        val smgShort = context.getString(WeaponClass.SMG.shortCodeRes)
        val shgShort = context.getString(WeaponClass.SHOTGUN.shortCodeRes)

        val battleRoyale = GameLoadoutProfile(
            id = ID_BATTLE_ROYALE,
            gameName = brName,
            tag = brTag,
            isStarter = true,
            arConfig = CrosshairConfig(
                id = "${ID_BATTLE_ROYALE}_ar",
                name = "$brName • $arShort",
                style = CrosshairStyle.CLASSIC_CROSS,
                sizeDp = 32f,
                thicknessDp = 2.5f,
                gapDp = 6f,
                centerDot = true,
                centerDotSizeDp = 3f,
                primaryColorHex = 0xFF00E676,
                outlineEnabled = true,
                outlineThicknessDp = 1.4f,
                category = CrosshairConfig.CATEGORY_CLASSIC
            ),
            sniperConfig = CrosshairConfig(
                id = "${ID_BATTLE_ROYALE}_sniper",
                name = "$brName • $snpShort",
                style = CrosshairStyle.MIL_DOT_SNIPER,
                sizeDp = 48f,
                thicknessDp = 1.6f,
                gapDp = 4f,
                centerDot = true,
                centerDotSizeDp = 2.5f,
                primaryColorHex = 0xFF00E5FF,
                outlineEnabled = true,
                outlineThicknessDp = 1.2f,
                category = CrosshairConfig.CATEGORY_SNIPER
            ),
            smgConfig = CrosshairConfig(
                id = "${ID_BATTLE_ROYALE}_smg",
                name = "$brName • $smgShort",
                style = CrosshairStyle.T_SHAPE,
                sizeDp = 28f,
                thicknessDp = 2.8f,
                gapDp = 7f,
                centerDot = true,
                centerDotSizeDp = 3.5f,
                primaryColorHex = 0xFFFFEA00,
                outlineEnabled = true,
                tStyle = true,
                category = CrosshairConfig.CATEGORY_CLASSIC
            ),
            shotgunConfig = CrosshairConfig(
                id = "${ID_BATTLE_ROYALE}_shotgun",
                name = "$brName • $shgShort",
                style = CrosshairStyle.SHOTGUN_BOX,
                sizeDp = 44f,
                thicknessDp = 2.4f,
                gapDp = 12f,
                centerDot = true,
                centerDotSizeDp = 3.5f,
                primaryColorHex = 0xFFFF1744,
                outlineEnabled = true,
                category = CrosshairConfig.CATEGORY_TACTICAL
            ),
            updatedAtMs = now + 300L
        )

        val tacticalShooter = GameLoadoutProfile(
            id = ID_TACTICAL_SHOOTER,
            gameName = tacName,
            tag = tacTag,
            isStarter = true,
            arConfig = CrosshairConfig(
                id = "${ID_TACTICAL_SHOOTER}_ar",
                name = "$tacName • $arShort",
                style = CrosshairStyle.MICRO_PLUS,
                sizeDp = 24f,
                thicknessDp = 2.0f,
                gapDp = 4f,
                centerDot = true,
                centerDotSizeDp = 3f,
                primaryColorHex = 0xFF00E5FF,
                outlineEnabled = true,
                outlineThicknessDp = 1.2f,
                category = CrosshairConfig.CATEGORY_DOT
            ),
            sniperConfig = CrosshairConfig(
                id = "${ID_TACTICAL_SHOOTER}_sniper",
                name = "$tacName • $snpShort",
                style = CrosshairStyle.PRECISION_DOT,
                sizeDp = 20f,
                thicknessDp = 1.8f,
                gapDp = 2f,
                centerDot = true,
                centerDotSizeDp = 4f,
                primaryColorHex = 0xFFFFFFFF,
                outlineEnabled = true,
                outlineThicknessDp = 1.5f,
                category = CrosshairConfig.CATEGORY_DOT
            ),
            smgConfig = CrosshairConfig(
                id = "${ID_TACTICAL_SHOOTER}_smg",
                name = "$tacName • $smgShort",
                style = CrosshairStyle.HOLLOW_DIAMOND,
                sizeDp = 26f,
                thicknessDp = 2.2f,
                gapDp = 5f,
                centerDot = true,
                centerDotSizeDp = 3f,
                primaryColorHex = 0xFFFF00E5,
                outlineEnabled = true,
                category = CrosshairConfig.CATEGORY_DOT
            ),
            shotgunConfig = CrosshairConfig(
                id = "${ID_TACTICAL_SHOOTER}_shotgun",
                name = "$tacName • $shgShort",
                style = CrosshairStyle.CORNER_BRACKETS,
                sizeDp = 42f,
                thicknessDp = 2.6f,
                gapDp = 10f,
                centerDot = true,
                centerDotSizeDp = 3f,
                primaryColorHex = 0xFF00E676,
                outlineEnabled = true,
                category = CrosshairConfig.CATEGORY_TACTICAL
            ),
            updatedAtMs = now + 200L
        )

        val arenaFps = GameLoadoutProfile(
            id = ID_ARENA_FPS,
            gameName = arenaName,
            tag = arenaTag,
            isStarter = true,
            arConfig = CrosshairConfig(
                id = "${ID_ARENA_FPS}_ar",
                name = "$arenaName • $arShort",
                style = CrosshairStyle.DYNAMIC_RING,
                sizeDp = 34f,
                thicknessDp = 2.4f,
                gapDp = 8f,
                centerDot = true,
                centerDotSizeDp = 3.5f,
                primaryColorHex = 0xFF00E676,
                outlineEnabled = true,
                category = CrosshairConfig.CATEGORY_TACTICAL
            ),
            sniperConfig = CrosshairConfig(
                id = "${ID_ARENA_FPS}_sniper",
                name = "$arenaName • $snpShort",
                style = CrosshairStyle.CHEVRON_ARROW,
                sizeDp = 30f,
                thicknessDp = 2.5f,
                gapDp = 5f,
                centerDot = false,
                primaryColorHex = 0xFFFFEA00,
                outlineEnabled = true,
                category = CrosshairConfig.CATEGORY_TACTICAL
            ),
            smgConfig = CrosshairConfig(
                id = "${ID_ARENA_FPS}_smg",
                name = "$arenaName • $smgShort",
                style = CrosshairStyle.CROSS_CIRCLE,
                sizeDp = 30f,
                thicknessDp = 2.2f,
                gapDp = 6f,
                centerDot = true,
                centerDotSizeDp = 3f,
                primaryColorHex = 0xFF00E5FF,
                outlineEnabled = true,
                category = CrosshairConfig.CATEGORY_CLASSIC
            ),
            shotgunConfig = CrosshairConfig(
                id = "${ID_ARENA_FPS}_shotgun",
                name = "$arenaName • $shgShort",
                style = CrosshairStyle.TACTICAL_CIRCLE,
                sizeDp = 46f,
                thicknessDp = 2.8f,
                gapDp = 12f,
                centerDot = true,
                centerDotSizeDp = 4f,
                primaryColorHex = 0xFFFF5252,
                outlineEnabled = true,
                category = CrosshairConfig.CATEGORY_TACTICAL
            ),
            updatedAtMs = now + 100L
        )

        return listOf(battleRoyale, tacticalShooter, arenaFps)
    }
}

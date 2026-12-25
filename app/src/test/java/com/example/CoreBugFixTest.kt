package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CrosshairRepository
import com.example.data.ai.UsageQuotaManager
import com.example.model.CrosshairConfig
import com.example.model.CrosshairStyle
import com.example.model.DecodedSharePayload
import com.example.model.ShareCodeCodec
import com.example.model.StarterGameLoadouts
import com.example.ui.CrosshairViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoreBugFixTest {

    private lateinit var app: Application
    private lateinit var viewModel: CrosshairViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("crosshair_pro_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        viewModel = CrosshairViewModel(app)
    }

    @Test
    fun aimTrainerAccuracyReaches100PercentWhenAllShotsHit() {
        viewModel.startAimTrainer()
        assertEquals(0, viewModel.gameState.value.totalTargets)

        viewModel.onTargetHit(isHeadshot = false)
        viewModel.onTargetHit(isHeadshot = true)
        viewModel.onTargetHit(isHeadshot = false)

        val stats = viewModel.gameState.value
        assertEquals(3, stats.targetsHit)
        assertEquals(3, stats.totalTargets)
        val accuracy = (stats.targetsHit * 100) / stats.totalTargets
        assertEquals(100, accuracy)
    }

    @Test
    fun parseAndApplyHexStringForcesOpaqueAlphaForEightCharInput() {
        val applied = viewModel.parseAndApplyHexString("#0000E5FF")
        assertTrue(applied)
        assertEquals(0xFF00E5FFL, viewModel.activeConfig.value.primaryColorHex)
    }

    @Test
    fun encodeAndImportCrosshairCodePreservesSemicolonsInNameAndNormalizesColor() {
        val original = CrosshairConfig(
            id = "test_semi",
            name = "CQB; Rush Pro",
            style = CrosshairStyle.CYBER_HEX,
            sizeDp = 38f,
            thicknessDp = 3f,
            gapDp = 6f,
            centerDot = true,
            centerDotSizeDp = 4f,
            rotationDeg = 45f,
            opacity = 0.85f,
            primaryColorHex = 0xFF00E5FFL,
            outlineEnabled = true,
            tStyle = false,
            isCustom = true
        )

        val code = viewModel.encodeCrosshairCode(original)
        val imported = viewModel.importCrosshairCode(code)

        assertTrue(imported)
        assertEquals("CQB; Rush Pro", viewModel.activeConfig.value.name)
        assertEquals(CrosshairStyle.CYBER_HEX, viewModel.activeConfig.value.style)
        assertEquals(0xFF00E5FFL, viewModel.activeConfig.value.primaryColorHex)
    }

    @Test
    fun deletingActiveCustomPresetDetachesDeletedIdWhileKeepingVisualSettings() {
        val saved = viewModel.saveConfigAsPreset(name = "Delete Me")
        assertEquals(saved.id, viewModel.activeConfig.value.id)

        viewModel.confirmDeletePreset(saved)

        assertNotEquals(saved.id, viewModel.activeConfig.value.id)
        assertEquals(saved.style, viewModel.activeConfig.value.style)
        assertEquals(saved.primaryColorHex, viewModel.activeConfig.value.primaryColorHex)
    }

    @Test
    fun shareCodeCodecRejectsEmptyOrUnrelatedJson() {
        assertEquals(DecodedSharePayload.Invalid, ShareCodeCodec.decodeAny("{}"))
        assertEquals(DecodedSharePayload.Invalid, ShareCodeCodec.decodeAny("{\"foo\":\"bar\"}"))
    }

    @Test
    fun shareCodeCodecRoundTripsLoadoutAndUnicodeReticleName() {
        val starters = StarterGameLoadouts.createDefaults(app)
        val originalLoadout = starters.first().copy(gameName = "Squad 🎯 Pro 越南")
        val loadoutCode = ShareCodeCodec.encodeLoadoutShortCode(originalLoadout)
        val decodedLoadout = ShareCodeCodec.decodeAny(loadoutCode)
        assertTrue(decodedLoadout is DecodedSharePayload.Loadout)
        val profile = (decodedLoadout as DecodedSharePayload.Loadout).profile
        assertEquals(originalLoadout.gameName, profile.gameName)
        assertEquals(originalLoadout.arConfig.style, profile.arConfig.style)
        assertEquals(originalLoadout.sniperConfig.style, profile.sniperConfig.style)
        assertEquals(originalLoadout.smgConfig.style, profile.smgConfig.style)
        assertEquals(originalLoadout.shotgunConfig.style, profile.shotgunConfig.style)

        val unicodeName = "🎯🔥🇻🇳ĐỉnhCao狙撃テスト日本語한국어"
        val reticle = CrosshairConfig(
            id = "uni_1",
            name = unicodeName,
            style = CrosshairStyle.CYBER_HEX,
            sizeDp = 40f,
            primaryColorHex = 0xFF00E5FFL,
            isCustom = true
        )
        val code = ShareCodeCodec.encodeReticleShortCode(reticle)
        val decodedReticle = ShareCodeCodec.decodeAny(code)
        assertTrue(decodedReticle is DecodedSharePayload.Reticle)
        val decodedName = (decodedReticle as DecodedSharePayload.Reticle).config.name
        assertTrue(decodedName.isNotBlank())
        assertTrue(!decodedName.contains('\uFFFD'))
    }

    @Test
    fun normalizedForPresetClampsExtremeGeometryAndOffsets() {
        val extreme = CrosshairConfig(
            sizeDp = 999f,
            thicknessDp = 50f,
            gapDp = -10f,
            centerDotSizeDp = 99f,
            outlineThicknessDp = 0.01f,
            offsetX = 500,
            offsetY = -500,
            opacity = 0.0f,
            rotationDeg = -45f
        )
        val normalized = extreme.normalizedForPreset()
        assertEquals(90f, normalized.sizeDp, 0.001f)
        assertEquals(12f, normalized.thicknessDp, 0.001f)
        assertEquals(0f, normalized.gapDp, 0.001f)
        assertEquals(15f, normalized.centerDotSizeDp, 0.001f)
        assertEquals(0.5f, normalized.outlineThicknessDp, 0.001f)
        assertEquals(120, normalized.offsetX)
        assertEquals(-120, normalized.offsetY)
        assertEquals(0.10f, normalized.opacity, 0.001f)
        assertEquals(315f, normalized.rotationDeg, 0.001f)
    }

    @Test
    fun usageQuotaManagerInitializesSafelyWithoutFirebaseApp() {
        val manager = UsageQuotaManager.getInstance(app)
        assertTrue(manager.quota.value.effectiveDailyLimit > 0)
        assertEquals(false, manager.quota.value.isSignedIn)
    }

    @Test
    fun renameGameLoadoutUpdatesActiveConfigNameWhenActiveSlotMatches() {
        val repo = CrosshairRepository.getInstance(app)
        val activeLoadout = repo.getActiveLoadoutProfile()!!
        val activeWeapon = repo.activeWeaponClass.value
        val activeSlot = activeLoadout.configFor(activeWeapon)
        repo.updateActiveConfig(activeSlot)

        val renamed = repo.renameGameLoadout(activeLoadout.id, "RenamedFPS", "Tactical")
        assertTrue(renamed)
        assertTrue(repo.activeConfig.value.name.startsWith("RenamedFPS"))
    }
}

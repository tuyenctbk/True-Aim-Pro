package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.R
import com.example.data.analytics.AppEventTracker
import com.example.data.analytics.AppEventType
import com.example.data.room.AppDatabase
import com.example.data.room.GameLoadoutEntity
import com.example.data.room.PresetEntity
import com.example.model.CrosshairConfig
import com.example.model.CrosshairStyle
import com.example.model.GameLoadoutProfile
import com.example.model.StarterGameLoadouts
import com.example.model.WeaponClass
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject

data class UsageStats(
    val totalActiveTimeSeconds: Long = 0L,
    val totalSessionsCount: Int = 0,
    val currentSessionDurationSeconds: Long = 0L,
    val averageSessionDurationSeconds: Long = 0L,
    val shakeAutoToggleEnabled: Boolean = true,
    val autoLightOpacityEnabled: Boolean = true,
    val proximityAutoHideEnabled: Boolean = true
)

data class HudPreferences(
    val autoMinimizeEnabled: Boolean = true,
    val edgeSnapEnabled: Boolean = true,
    val isHudLocked: Boolean = false,
    val quickPillDockedRight: Boolean = false,
    val quickPillY: Int = 260
)

class CrosshairRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("crosshair_pro_prefs", Context.MODE_PRIVATE)

    private val database = AppDatabase.getDatabase(appContext)
    private val presetDao = database.presetDao()
    private val gameLoadoutDao = database.gameLoadoutDao()
    private val eventTracker = AppEventTracker.getInstance(appContext)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val presetWriteDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val presetStateLock = Any()
    private var localPresetVersion = 0L
    private val loadoutStateLock = Any()
    private var localLoadoutVersion = 0L
    @Volatile
    private var loadoutsSeeded = false
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var sessionTimerJob: Job? = null
    private var currentSessionStartTimeMs: Long = 0L
    private var lastCompletedSessionDurationSec: Long = 0L

    private val _activeConfig = MutableStateFlow(loadActiveConfig())
    val activeConfig: StateFlow<CrosshairConfig> = _activeConfig.asStateFlow()

    // Always reflects actual live service state rather than stale preference across process death
    private val _isOverlayActive = MutableStateFlow(false)
    val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

    private val _isDarkMode = MutableStateFlow(prefs.getBoolean("is_dark_mode", true))
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(prefs.getBoolean("has_completed_onboarding", false))
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    private val _savedPresets = MutableStateFlow<List<CrosshairConfig>>(emptyList())
    val savedPresets: StateFlow<List<CrosshairConfig>> = _savedPresets.asStateFlow()

    private val _gameLoadouts = MutableStateFlow(StarterGameLoadouts.createDefaults(appContext))
    val gameLoadouts: StateFlow<List<GameLoadoutProfile>> = _gameLoadouts.asStateFlow()

    private val _activeLoadoutId = MutableStateFlow(
        prefs.getString("active_loadout_id", StarterGameLoadouts.ID_BATTLE_ROYALE)
            ?: StarterGameLoadouts.ID_BATTLE_ROYALE
    )
    val activeLoadoutId: StateFlow<String> = _activeLoadoutId.asStateFlow()

    private val _activeWeaponClass = MutableStateFlow(loadActiveWeaponClass())
    val activeWeaponClass: StateFlow<WeaponClass> = _activeWeaponClass.asStateFlow()

    private val _usageStats = MutableStateFlow(loadUsageStats())
    val usageStats: StateFlow<UsageStats> = _usageStats.asStateFlow()

    private val _recentCustomColors = MutableStateFlow(loadRecentCustomColors())
    val recentCustomColors: StateFlow<List<Long>> = _recentCustomColors.asStateFlow()

    private val _favoriteIds = MutableStateFlow(loadFavoriteIds())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _hudPreferences = MutableStateFlow(loadHudPreferences())
    val hudPreferences: StateFlow<HudPreferences> = _hudPreferences.asStateFlow()

    init {
        repositoryScope.launch {
            presetDao.getAllPresets().collectLatest { entities ->
                synchronized(presetStateLock) {
                    if (localPresetVersion == 0L) {
                        _savedPresets.value = entities.map { it.toCrosshairConfig() }
                    }
                }
            }
        }
        repositoryScope.launch(presetWriteDispatcher) {
            ensureLoadoutsSeeded()
        }
        repositoryScope.launch {
            gameLoadoutDao.getAllLoadouts().collectLatest { entities ->
                val profiles = entities.map { it.toDomain() }
                if (profiles.isNotEmpty()) {
                    synchronized(loadoutStateLock) {
                        if (localLoadoutVersion == 0L) {
                            _gameLoadouts.value = profiles
                            if (profiles.none { it.id == _activeLoadoutId.value }) {
                                val fallbackId = profiles.first().id
                                _activeLoadoutId.value = fallbackId
                                prefs.edit().putString("active_loadout_id", fallbackId).apply()
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun ensureLoadoutsSeeded() {
        if (!loadoutsSeeded) {
            if (gameLoadoutDao.getLoadoutCount() == 0) {
                val starters = StarterGameLoadouts.createDefaults(appContext)
                gameLoadoutDao.upsertAll(starters.map { it.toEntity() })
            }
            loadoutsSeeded = true
        }
    }

    private fun applyOptimisticPresetWrite(
        optimisticUpdate: (List<CrosshairConfig>) -> List<CrosshairConfig>,
        dbWrite: suspend () -> Unit
    ) {
        val writeVersion = synchronized(presetStateLock) {
            val nextVersion = ++localPresetVersion
            _savedPresets.value = optimisticUpdate(_savedPresets.value)
            nextVersion
        }
        repositoryScope.launch(presetWriteDispatcher) {
            ensureLoadoutsSeeded()
            dbWrite()
            val snapshot = presetDao.getAllPresetsSnapshot().map { it.toCrosshairConfig() }
            synchronized(presetStateLock) {
                if (localPresetVersion == writeVersion) {
                    _savedPresets.value = snapshot
                }
            }
        }
    }

    private fun loadUsageStats(): UsageStats {
        val totalSec = prefs.getLong("total_active_time_sec", 0L)
        val sessions = prefs.getInt("total_sessions_count", 0)
        val shake = prefs.getBoolean("shake_auto_toggle_enabled", true)
        val light = prefs.getBoolean("auto_light_opacity_enabled", true)
        val prox = prefs.getBoolean("proximity_auto_hide_enabled", true)
        val avgSec = if (sessions > 0) totalSec / sessions else 0L

        return UsageStats(
            totalActiveTimeSeconds = totalSec,
            totalSessionsCount = sessions,
            currentSessionDurationSeconds = 0L,
            averageSessionDurationSeconds = avgSec,
            shakeAutoToggleEnabled = shake,
            autoLightOpacityEnabled = light,
            proximityAutoHideEnabled = prox
        )
    }

    private fun startSessionTimer() {
        currentSessionStartTimeMs = System.currentTimeMillis()
        val baseTotalSec = prefs.getLong("total_active_time_sec", 0L)
        val newSessions = prefs.getInt("total_sessions_count", 0) + 1
        prefs.edit().putInt("total_sessions_count", newSessions).apply()

        _usageStats.value = _usageStats.value.copy(
            totalSessionsCount = newSessions,
            currentSessionDurationSeconds = 0L,
            averageSessionDurationSeconds = if (newSessions > 0) baseTotalSec / newSessions else 0L
        )

        launchSessionTimerLoop(baseTotalSec = baseTotalSec, sessionsCount = newSessions)
    }

    private fun launchSessionTimerLoop(baseTotalSec: Long, sessionsCount: Int) {
        sessionTimerJob?.cancel()
        sessionTimerJob = repositoryScope.launch {
            var tickCount = 0
            while (true) {
                delay(1000L)
                tickCount++
                val elapsedSec = ((System.currentTimeMillis() - currentSessionStartTimeMs) / 1000L).coerceAtLeast(0L)
                val liveTotalSec = baseTotalSec + elapsedSec

                // Persist to disk every 10s to minimize flash I/O
                if (tickCount % 10 == 0) {
                    prefs.edit().putLong("total_active_time_sec", liveTotalSec).apply()
                }

                val avgSec = if (sessionsCount > 0) liveTotalSec / sessionsCount else 0L
                _usageStats.value = _usageStats.value.copy(
                    totalActiveTimeSeconds = liveTotalSec,
                    totalSessionsCount = sessionsCount,
                    currentSessionDurationSeconds = elapsedSec,
                    averageSessionDurationSeconds = avgSec
                )
            }
        }
    }

    /**
     * Synchronizes live overlay state. Returns the completed session duration (in seconds)
     * when transitioning from active -> inactive, or 0L otherwise.
     */
    fun setOverlayActive(active: Boolean): Long {
        if (_isOverlayActive.value == active) return 0L
        _isOverlayActive.value = active

        if (active) {
            eventTracker.logEvent(AppEventType.OVERLAY_STARTED, "overlay")
            startSessionTimer()
            return 0L
        } else {
            sessionTimerJob?.cancel()
            sessionTimerJob = null

            val elapsedSec = if (currentSessionStartTimeMs > 0L) {
                ((System.currentTimeMillis() - currentSessionStartTimeMs) / 1000L).coerceAtLeast(0L)
            } else {
                _usageStats.value.currentSessionDurationSeconds
            }
            currentSessionStartTimeMs = 0L
            lastCompletedSessionDurationSec = elapsedSec

            val finalTotalSec = maxOf(
                prefs.getLong("total_active_time_sec", 0L),
                _usageStats.value.totalActiveTimeSeconds
            )
            prefs.edit().putLong("total_active_time_sec", finalTotalSec).apply()

            val sessions = _usageStats.value.totalSessionsCount
            _usageStats.value = _usageStats.value.copy(
                totalActiveTimeSeconds = finalTotalSec,
                currentSessionDurationSeconds = 0L,
                averageSessionDurationSeconds = if (sessions > 0) finalTotalSec / sessions else 0L
            )

            eventTracker.logEvent(
                AppEventType.OVERLAY_STOPPED,
                "overlay",
                mapOf("duration_sec" to elapsedSec)
            )
            if (elapsedSec > 0L) {
                eventTracker.logOverlaySessionCompleted(elapsedSec)
            }
            return elapsedSec
        }
    }

    fun consumeLastCompletedSessionDuration(): Long {
        val value = lastCompletedSessionDurationSec
        lastCompletedSessionDurationSec = 0L
        return value
    }

    fun setShakeAutoToggleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("shake_auto_toggle_enabled", enabled).apply()
        _usageStats.value = _usageStats.value.copy(shakeAutoToggleEnabled = enabled)
    }

    fun setAutoLightOpacityEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_light_opacity_enabled", enabled).apply()
        _usageStats.value = _usageStats.value.copy(autoLightOpacityEnabled = enabled)
    }

    fun setProximityAutoHideEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("proximity_auto_hide_enabled", enabled).apply()
        _usageStats.value = _usageStats.value.copy(proximityAutoHideEnabled = enabled)
    }

    private fun loadHudPreferences(): HudPreferences {
        return HudPreferences(
            autoMinimizeEnabled = prefs.getBoolean("hud_auto_minimize_enabled", true),
            edgeSnapEnabled = prefs.getBoolean("hud_edge_snap_enabled", true),
            isHudLocked = prefs.getBoolean("hud_locked", false),
            quickPillDockedRight = prefs.getBoolean("hud_pill_docked_right", false),
            quickPillY = prefs.getInt("hud_pill_y", 260)
        )
    }

    fun setHudAutoMinimizeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("hud_auto_minimize_enabled", enabled).apply()
        _hudPreferences.value = _hudPreferences.value.copy(autoMinimizeEnabled = enabled)
    }

    fun setHudEdgeSnapEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("hud_edge_snap_enabled", enabled).apply()
        _hudPreferences.value = _hudPreferences.value.copy(edgeSnapEnabled = enabled)
    }

    fun setHudLocked(locked: Boolean) {
        prefs.edit().putBoolean("hud_locked", locked).apply()
        _hudPreferences.value = _hudPreferences.value.copy(isHudLocked = locked)
    }

    fun saveQuickPillPosition(dockedRight: Boolean, y: Int) {
        val clampedY = y.coerceAtLeast(48)
        prefs.edit()
            .putBoolean("hud_pill_docked_right", dockedRight)
            .putInt("hud_pill_y", clampedY)
            .apply()
        _hudPreferences.value = _hudPreferences.value.copy(
            quickPillDockedRight = dockedRight,
            quickPillY = clampedY
        )
    }

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean("is_dark_mode", enabled).apply()
        _isDarkMode.value = enabled
        eventTracker.logEvent(
            AppEventType.THEME_CHANGED,
            "settings",
            mapOf("dark_mode" to enabled)
        )
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean("has_completed_onboarding", completed).apply()
        _hasCompletedOnboarding.value = completed
        if (completed) {
            eventTracker.logEvent(AppEventType.ONBOARDING_COMPLETE, "onboarding")
        }
    }

    fun reopenOnboarding() {
        prefs.edit().putBoolean("has_completed_onboarding", false).apply()
        _hasCompletedOnboarding.value = false
    }

    fun resetUsageStats() {
        val wasActive = _isOverlayActive.value
        val nextSessions = if (wasActive) 1 else 0
        if (wasActive) {
            currentSessionStartTimeMs = System.currentTimeMillis()
        }
        prefs.edit()
            .putLong("total_active_time_sec", 0L)
            .putInt("total_sessions_count", nextSessions)
            .apply()
        _usageStats.value = _usageStats.value.copy(
            totalActiveTimeSeconds = 0L,
            totalSessionsCount = nextSessions,
            currentSessionDurationSeconds = 0L,
            averageSessionDurationSeconds = 0L
        )
        if (wasActive) {
            launchSessionTimerLoop(baseTotalSec = 0L, sessionsCount = 1)
        }
        eventTracker.logEvent(AppEventType.SETTINGS_RESET, "settings", mapOf("target" to "usage_stats"))
    }

    fun updateActiveConfig(config: CrosshairConfig) {
        _activeConfig.value = config
        saveConfigToPrefs(config)
    }

    fun recordRecentCustomColor(hexColor: Long) {
        val opaqueHex = hexColor or 0xFF000000L
        val updated = buildList {
            add(opaqueHex)
            _recentCustomColors.value.forEach { existing ->
                if (existing != opaqueHex && size < 8) {
                    add(existing)
                }
            }
        }
        _recentCustomColors.value = updated
        prefs.edit().putString("recent_custom_colors", updated.joinToString(",") { it.toString(16) }).apply()
    }

    private fun loadRecentCustomColors(): List<Long> {
        val raw = prefs.getString("recent_custom_colors", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { token ->
                token.trim().toLongOrNull(16)?.let { it or 0xFF000000L }
            }
            .distinct()
            .take(8)
    }

    fun saveCustomPreset(preset: CrosshairConfig): CrosshairConfig {
        val normalized = preset.normalizedForPreset()
        val updatedPreset = normalized.copy(
            isCustom = true,
            category = if (normalized.category.isNotBlank() && normalized.category != CrosshairConfig.CATEGORY_CUSTOM) {
                normalized.category
            } else {
                CrosshairConfig.CATEGORY_CUSTOM
            }
        )
        applyOptimisticPresetWrite(
            optimisticUpdate = { current ->
                listOf(updatedPreset) + current.filterNot { it.id == updatedPreset.id }
            },
            dbWrite = {
                presetDao.insertPreset(PresetEntity.fromCrosshairConfig(updatedPreset))
            }
        )
        return updatedPreset
    }

    fun renameCustomPreset(id: String, newName: String): Boolean {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return false
        if (_activeConfig.value.id == id) {
            updateActiveConfig(_activeConfig.value.copy(name = cleanName))
        }
        applyOptimisticPresetWrite(
            optimisticUpdate = { current ->
                current.map { preset ->
                    if (preset.id == id) preset.copy(name = cleanName) else preset
                }
            },
            dbWrite = {
                presetDao.updatePresetName(id, cleanName)
            }
        )
        return true
    }

    fun switchToNextCustomPreset(): CrosshairConfig? {
        val presets = _savedPresets.value
        if (presets.isEmpty()) return null
        val currentIndex = presets.indexOfFirst { it.id == _activeConfig.value.id }
        val nextPreset = if (currentIndex == -1) {
            presets.first()
        } else {
            presets[(currentIndex + 1) % presets.size]
        }
        updateActiveConfig(nextPreset)
        return nextPreset
    }

    fun toggleFavorite(id: String): Boolean {
        val current = _favoriteIds.value
        val added = id !in current
        val next = if (added) current + id else current - id
        _favoriteIds.value = next
        prefs.edit().putStringSet("favorite_crosshair_ids", next.toSet()).apply()
        eventTracker.logEvent(
            AppEventType.PRESET_FAVORITED,
            "favorites",
            mapOf("preset_id" to id, "favorited" to added)
        )
        return added
    }

    fun isFavorite(id: String): Boolean = id in _favoriteIds.value

    private fun loadFavoriteIds(): Set<String> {
        return prefs.getStringSet("favorite_crosshair_ids", null)?.toSet() ?: emptySet()
    }

    fun deleteCustomPreset(id: String) {
        applyOptimisticPresetWrite(
            optimisticUpdate = { current -> current.filterNot { it.id == id } },
            dbWrite = { presetDao.deletePresetById(id) }
        )
        if (_activeConfig.value.id == id) {
            updateActiveConfig(
                _activeConfig.value.copy(
                    id = "detached_${System.currentTimeMillis()}"
                )
            )
        }
        if (id in _favoriteIds.value) {
            val next = _favoriteIds.value - id
            _favoriteIds.value = next
            prefs.edit().putStringSet("favorite_crosshair_ids", next.toSet()).apply()
        }
        eventTracker.logEvent(AppEventType.PRESET_DELETED, "gallery", mapOf("preset_id" to id))
    }

    // --- Game & Weapon Loadout Profiles ---

    private fun loadActiveWeaponClass(): WeaponClass {
        val raw = prefs.getString("active_weapon_class", WeaponClass.ASSAULT_RIFLE.name)
        return runCatching { WeaponClass.valueOf(raw ?: WeaponClass.ASSAULT_RIFLE.name) }
            .getOrDefault(WeaponClass.ASSAULT_RIFLE)
    }

    fun getActiveLoadoutProfile(): GameLoadoutProfile? {
        val list = _gameLoadouts.value
        return list.firstOrNull { it.id == _activeLoadoutId.value } ?: list.firstOrNull()
    }

    fun selectGameLoadout(loadoutId: String, equipCurrentWeapon: Boolean = true): GameLoadoutProfile? {
        val target = _gameLoadouts.value.firstOrNull { it.id == loadoutId } ?: return null
        _activeLoadoutId.value = target.id
        prefs.edit().putString("active_loadout_id", target.id).apply()
        if (equipCurrentWeapon) {
            updateActiveConfig(target.configFor(_activeWeaponClass.value))
        }
        return target
    }

    fun selectWeaponSlot(weapon: WeaponClass): CrosshairConfig? {
        _activeWeaponClass.value = weapon
        prefs.edit().putString("active_weapon_class", weapon.name).apply()
        val profile = getActiveLoadoutProfile() ?: return null
        val slotConfig = profile.configFor(weapon)
        updateActiveConfig(slotConfig)
        return slotConfig
    }

    fun cycleNextWeaponSlot(): WeaponClass? {
        val nextWeapon = _activeWeaponClass.value.next()
        selectWeaponSlot(nextWeapon)
        return nextWeapon
    }

    fun cycleGameLoadout(step: Int): GameLoadoutProfile? {
        val list = _gameLoadouts.value
        if (list.size <= 1) return list.firstOrNull()
        val currentIdx = list.indexOfFirst { it.id == _activeLoadoutId.value }.coerceAtLeast(0)
        val nextIdx = ((currentIdx + step) % list.size + list.size) % list.size
        return selectGameLoadout(list[nextIdx].id, equipCurrentWeapon = true)
    }

    fun bindActiveConfigToWeaponSlot(loadoutId: String, weapon: WeaponClass): Boolean {
        val existing = _gameLoadouts.value.firstOrNull { it.id == loadoutId } ?: return false
        val weaponShort = appContext.getString(weapon.shortCodeRes)
        val boundConfig = _activeConfig.value.normalizedForPreset().copy(
            id = "${existing.id}_${weapon.name.lowercase(Locale.ROOT)}",
            name = "${existing.gameName} • $weaponShort"
        )
        val updated = existing.withWeaponConfig(weapon, boundConfig)
        applyOptimisticLoadoutWrite(
            optimisticUpdate = { current -> current.map { if (it.id == loadoutId) updated else it } },
            dbWrite = { gameLoadoutDao.upsertLoadout(updated.toEntity()) }
        )
        updateActiveConfig(boundConfig)
        return true
    }

    fun createGameLoadout(
        gameName: String,
        tag: String,
        cloneFrom: GameLoadoutProfile? = getActiveLoadoutProfile()
    ): GameLoadoutProfile? {
        val cleanName = gameName.trim().take(28)
        if (cleanName.isBlank()) return null
        val cleanTag = tag.trim().ifBlank { appContext.getString(R.string.loadout_tag_custom) }.take(18)
        val id = "loadout_${UUID.randomUUID()}"
        val activeNow = _activeConfig.value.normalizedForPreset()
        val base = cloneFrom ?: StarterGameLoadouts.createDefaults(appContext).first()

        val arShort = appContext.getString(WeaponClass.ASSAULT_RIFLE.shortCodeRes)
        val snpShort = appContext.getString(WeaponClass.SNIPER.shortCodeRes)
        val smgShort = appContext.getString(WeaponClass.SMG.shortCodeRes)
        val shgShort = appContext.getString(WeaponClass.SHOTGUN.shortCodeRes)

        val currentWeapon = _activeWeaponClass.value
        val newProfile = GameLoadoutProfile(
            id = id,
            gameName = cleanName,
            tag = cleanTag,
            isStarter = false,
            arConfig = (if (currentWeapon == WeaponClass.ASSAULT_RIFLE) activeNow else base.arConfig)
                .copy(id = "${id}_ar", name = "$cleanName • $arShort"),
            sniperConfig = (if (currentWeapon == WeaponClass.SNIPER) activeNow else base.sniperConfig)
                .copy(id = "${id}_sniper", name = "$cleanName • $snpShort"),
            smgConfig = (if (currentWeapon == WeaponClass.SMG) activeNow else base.smgConfig)
                .copy(id = "${id}_smg", name = "$cleanName • $smgShort"),
            shotgunConfig = (if (currentWeapon == WeaponClass.SHOTGUN) activeNow else base.shotgunConfig)
                .copy(id = "${id}_shotgun", name = "$cleanName • $shgShort"),
            updatedAtMs = System.currentTimeMillis()
        )

        applyOptimisticLoadoutWrite(
            optimisticUpdate = { current -> listOf(newProfile) + current.filterNot { it.id == newProfile.id } },
            dbWrite = { gameLoadoutDao.upsertLoadout(newProfile.toEntity()) }
        )
        _activeLoadoutId.value = newProfile.id
        prefs.edit().putString("active_loadout_id", newProfile.id).apply()
        updateActiveConfig(newProfile.configFor(currentWeapon))
        return newProfile
    }

    fun importGameLoadout(imported: GameLoadoutProfile): GameLoadoutProfile {
        val currentWeapon = _activeWeaponClass.value
        val persisted = imported.copy(
            id = if (imported.id.isBlank()) "loadout_imp_${UUID.randomUUID()}" else imported.id,
            isStarter = false,
            updatedAtMs = System.currentTimeMillis()
        )
        applyOptimisticLoadoutWrite(
            optimisticUpdate = { current -> listOf(persisted) + current.filterNot { it.id == persisted.id } },
            dbWrite = { gameLoadoutDao.upsertLoadout(persisted.toEntity()) }
        )
        _activeLoadoutId.value = persisted.id
        prefs.edit().putString("active_loadout_id", persisted.id).apply()
        updateActiveConfig(persisted.configFor(currentWeapon))
        return persisted
    }

    fun renameGameLoadout(loadoutId: String, newName: String, newTag: String): Boolean {
        val cleanName = newName.trim().take(28)
        if (cleanName.isBlank()) return false
        val existing = _gameLoadouts.value.firstOrNull { it.id == loadoutId } ?: return false
        val cleanTag = newTag.trim().ifBlank { existing.tag }.take(18)
        val arShort = appContext.getString(WeaponClass.ASSAULT_RIFLE.shortCodeRes)
        val snpShort = appContext.getString(WeaponClass.SNIPER.shortCodeRes)
        val smgShort = appContext.getString(WeaponClass.SMG.shortCodeRes)
        val shgShort = appContext.getString(WeaponClass.SHOTGUN.shortCodeRes)
        val updated = existing.copy(
            gameName = cleanName,
            tag = cleanTag,
            arConfig = existing.arConfig.copy(name = "$cleanName • $arShort"),
            sniperConfig = existing.sniperConfig.copy(name = "$cleanName • $snpShort"),
            smgConfig = existing.smgConfig.copy(name = "$cleanName • $smgShort"),
            shotgunConfig = existing.shotgunConfig.copy(name = "$cleanName • $shgShort"),
            updatedAtMs = System.currentTimeMillis()
        )
        applyOptimisticLoadoutWrite(
            optimisticUpdate = { current -> current.map { if (it.id == loadoutId) updated else it } },
            dbWrite = { gameLoadoutDao.upsertLoadout(updated.toEntity()) }
        )
        if (_activeLoadoutId.value == loadoutId) {
            val activeWeapon = _activeWeaponClass.value
            if (_activeConfig.value.id == existing.configFor(activeWeapon).id) {
                updateActiveConfig(_activeConfig.value.copy(name = updated.configFor(activeWeapon).name))
            }
        }
        return true
    }

    fun deleteGameLoadout(loadoutId: String): Boolean {
        val currentList = _gameLoadouts.value
        if (currentList.size <= 1) return false
        val remaining = currentList.filterNot { it.id == loadoutId }
        if (remaining.size == currentList.size) return false

        applyOptimisticLoadoutWrite(
            optimisticUpdate = { current -> current.filterNot { it.id == loadoutId } },
            dbWrite = { gameLoadoutDao.deleteLoadoutById(loadoutId) }
        )
        if (_activeLoadoutId.value == loadoutId) {
            val fallback = remaining.first()
            _activeLoadoutId.value = fallback.id
            prefs.edit().putString("active_loadout_id", fallback.id).apply()
            updateActiveConfig(fallback.configFor(_activeWeaponClass.value))
        }
        return true
    }

    private fun applyOptimisticLoadoutWrite(
        optimisticUpdate: (List<GameLoadoutProfile>) -> List<GameLoadoutProfile>,
        dbWrite: suspend () -> Unit
    ) {
        val writeVersion = synchronized(loadoutStateLock) {
            val nextVersion = ++localLoadoutVersion
            _gameLoadouts.value = optimisticUpdate(_gameLoadouts.value)
            nextVersion
        }
        repositoryScope.launch(presetWriteDispatcher) {
            ensureLoadoutsSeeded()
            dbWrite()
            val snapshot = gameLoadoutDao.getAllLoadoutsSnapshot().map { it.toDomain() }
            synchronized(loadoutStateLock) {
                if (localLoadoutVersion == writeVersion && snapshot.isNotEmpty()) {
                    _gameLoadouts.value = snapshot
                }
            }
        }
    }

    private fun GameLoadoutProfile.toEntity(): GameLoadoutEntity = GameLoadoutEntity(
        id = id,
        gameName = gameName,
        tag = tag,
        isStarter = isStarter,
        arConfigJson = configToJson(arConfig).toString(),
        sniperConfigJson = configToJson(sniperConfig).toString(),
        smgConfigJson = configToJson(smgConfig).toString(),
        shotgunConfigJson = configToJson(shotgunConfig).toString(),
        updatedAtMs = updatedAtMs
    )

    private fun GameLoadoutEntity.toDomain(): GameLoadoutProfile = GameLoadoutProfile(
        id = id,
        gameName = gameName,
        tag = tag,
        isStarter = isStarter,
        arConfig = parseLoadoutConfigOrFallback(arConfigJson),
        sniperConfig = parseLoadoutConfigOrFallback(sniperConfigJson),
        smgConfig = parseLoadoutConfigOrFallback(smgConfigJson),
        shotgunConfig = parseLoadoutConfigOrFallback(shotgunConfigJson),
        updatedAtMs = updatedAtMs
    )

    private fun parseLoadoutConfigOrFallback(rawJson: String): CrosshairConfig {
        return try {
            jsonToConfig(JSONObject(rawJson))
        } catch (_: Exception) {
            com.example.model.PredefinedCrosshairCatalog.defaultConfig(appContext)
        }
    }

    private fun saveConfigToPrefs(config: CrosshairConfig) {
        val json = configToJson(config)
        prefs.edit().putString("active_crosshair_config", json.toString()).apply()
    }

    private fun loadActiveConfig(): CrosshairConfig {
        val jsonStr = prefs.getString("active_crosshair_config", null)
            ?: return com.example.model.PredefinedCrosshairCatalog.defaultConfig(appContext)
        return try {
            jsonToConfig(JSONObject(jsonStr))
        } catch (_: Exception) {
            com.example.model.PredefinedCrosshairCatalog.defaultConfig(appContext)
        }
    }

    private fun configToJson(c: CrosshairConfig): JSONObject {
        return JSONObject().apply {
            put("id", c.id)
            put("name", c.name)
            put("style", c.style.name)
            put("sizeDp", c.sizeDp.toDouble())
            put("thicknessDp", c.thicknessDp.toDouble())
            put("gapDp", c.gapDp.toDouble())
            put("centerDot", c.centerDot)
            put("centerDotSizeDp", c.centerDotSizeDp.toDouble())
            put("rotationDeg", c.rotationDeg.toDouble())
            put("opacity", c.opacity.toDouble())
            put("primaryColorHex", c.primaryColorHex)
            put("outlineEnabled", c.outlineEnabled)
            put("outlineColorHex", c.outlineColorHex)
            put("outlineThicknessDp", c.outlineThicknessDp.toDouble())
            put("tStyle", c.tStyle)
            put("offsetX", c.offsetX)
            put("offsetY", c.offsetY)
            put("isCustom", c.isCustom)
            put("category", c.category)
        }
    }

    private fun jsonToConfig(obj: JSONObject): CrosshairConfig {
        val styleName = obj.optString("style", CrosshairStyle.CLASSIC_CROSS.name)
        val style = try {
            CrosshairStyle.valueOf(styleName)
        } catch (_: Exception) {
            CrosshairStyle.CLASSIC_CROSS
        }
        val id = obj.optString("id", System.currentTimeMillis().toString())
        val fallbackName = com.example.model.PredefinedCrosshairCatalog.resolveTitleResById(id)
            ?.let { appContext.getString(it) }
            ?: appContext.getString(R.string.default_custom_crosshair_name)

        return CrosshairConfig(
            id = id,
            name = obj.optString("name", fallbackName).ifBlank { fallbackName },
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
            isCustom = obj.optBoolean("isCustom", false),
            category = obj.optString("category", CrosshairConfig.CATEGORY_CUSTOM)
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: CrosshairRepository? = null

        fun getInstance(context: Context): CrosshairRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CrosshairRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}


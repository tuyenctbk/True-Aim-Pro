package com.example.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.data.CrosshairRepository
import com.example.model.PredefinedCrosshairCatalog

/**
 * Android Quick Settings Tile allowing competitive players to toggle the TrueAim crosshair overlay
 * on or off in one tap directly from the notification shade without leaving their match.
 */
class CrosshairTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileState()
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val repo = CrosshairRepository.getInstance(applicationContext)

        if (!Settings.canDrawOverlays(this)) {
            openAppForPermission()
            syncTileState()
            return
        }

        val isRunning = CrosshairOverlayService.isServiceRunning || repo.isOverlayActive.value
        if (isRunning) {
            repo.setOverlayActive(false)
            CrosshairOverlayService.stop(this)
        } else {
            repo.setOverlayActive(true)
            CrosshairOverlayService.start(this)
        }
        syncTileState()
    }

    private fun openAppForPermission() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_OPEN_APP,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val repo = CrosshairRepository.getInstance(applicationContext)
        val hasPermission = Settings.canDrawOverlays(this)
        val isActive = hasPermission && (CrosshairOverlayService.isServiceRunning || repo.isOverlayActive.value)

        tile.label = getString(R.string.qs_tile_label)
        tile.state = when {
            !hasPermission -> Tile.STATE_INACTIVE
            isActive -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !hasPermission -> getString(R.string.qs_tile_subtitle_permission)
                isActive -> PredefinedCrosshairCatalog.resolveDisplayName(this, repo.activeConfig.value)
                else -> getString(R.string.qs_tile_subtitle_off)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = if (isActive) {
                getString(R.string.hud_on)
            } else {
                getString(R.string.hud_off)
            }
        }

        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_OPEN_APP = 2048

        fun requestTileRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, CrosshairTileService::class.java)
                )
            }
        }
    }
}

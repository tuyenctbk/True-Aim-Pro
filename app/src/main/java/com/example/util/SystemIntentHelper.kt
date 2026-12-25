package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.example.R

/**
 * Safe wrappers for Android system intents that may be missing on Android TV or restricted OEM builds.
 */
object SystemIntentHelper {

    fun openOverlayPermissionSettings(context: Context) {
        val packageUri = Uri.parse("package:${context.packageName}")
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return
            }
        }
        Toast.makeText(
            context,
            context.getString(R.string.overlay_permission_desc),
            Toast.LENGTH_LONG
        ).show()
    }

    fun launchChooserSafely(context: Context, intent: Intent, chooserTitle: String): Boolean {
        return runCatching {
            val chooser = Intent.createChooser(intent, chooserTitle)
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}

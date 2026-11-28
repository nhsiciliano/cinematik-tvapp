package com.cinematik.app.providers

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

sealed interface LaunchResult {
    data class Opened(val service: StreamingService) : LaunchResult
    data class OpenedStore(val service: StreamingService) : LaunchResult
    data class Failed(val serviceName: String) : LaunchResult
}

/**
 * Opens a streaming app's home screen, or its Play Store page when it is not installed.
 * Title-level deep links are not wired yet: they need per-service title ids and a test
 * on a real device. TV apps must never fall back to a web browser (Play rule TV-WB).
 */
object AppLauncher {

    private const val PLAY_STORE = "com.android.vending"

    fun open(context: Context, service: StreamingService): LaunchResult {
        val packageManager = context.packageManager
        for (pkg in service.packages) {
            val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                ?: packageManager.getLaunchIntentForPackage(pkg)
                ?: continue
            if (start(context, intent)) return LaunchResult.Opened(service)
        }

        val storeIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=${service.packages.first()}"),
        ).setPackage(PLAY_STORE)
        return if (start(context, storeIntent)) {
            LaunchResult.OpenedStore(service)
        } else {
            LaunchResult.Failed(service.name)
        }
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

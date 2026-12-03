package com.cinematik.app.providers

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

sealed interface LaunchResult {
    data class Opened(val service: StreamingService, val atTitle: Boolean = false) : LaunchResult
    data class OpenedStore(val service: StreamingService) : LaunchResult
    data class Failed(val serviceName: String) : LaunchResult
}

/**
 * Opens a streaming app on the given title when we have a link for it, otherwise on its
 * home screen, or its Play Store page when it is not installed. TV apps must never fall
 * back to a web browser (Play rule TV-WB).
 */
object AppLauncher {

    private const val PLAY_STORE = "com.android.vending"
    private const val TAG = "CinematikNet"

    fun open(context: Context, service: StreamingService, titleUrl: String? = null): LaunchResult {
        val packageManager = context.packageManager
        // Makes "opened the home screen" explainable: no id for this title, or a failed lookup.
        Log.d(TAG, "open ${service.name} link=${titleUrl ?: "none"}")
        if (titleUrl != null) {
            for (pkg in service.packages) {
                // Pinned to the service's own package so the link can never reach a browser.
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(titleUrl)).setPackage(pkg)
                // Netflix's TV app only follows links that carry this extra.
                if (pkg.startsWith("com.netflix")) intent.putExtra("source", "30")
                if (start(context, intent)) return LaunchResult.Opened(service, atTitle = true)
            }
        }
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

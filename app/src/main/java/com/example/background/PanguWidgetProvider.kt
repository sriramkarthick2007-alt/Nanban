package com.example.background

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import android.widget.Toast
import com.example.MainActivity
import com.example.R
import com.example.voice.WiZController
import com.example.voice.WiZResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Sleek dark 4x1 Home Screen Mini Widget for Pangu with 3 one-tap actions:
 * - Mic: launches Pangu straight into Listening mode.
 * - Camera: launches Pangu straight into Camera Vision.
 * - Light: toggles the saved Philips WiZ Smart Bulb directly in the background.
 */
class PanguWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_WIZ_LIGHT) {
            val pendingResult = goAsync()
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                val message = try {
                    val controller = WiZController(appContext)
                    when (val res = controller.toggleTestLight()) {
                        is WiZResult.Success -> "Pangu: Light ${res.detail}"
                        WiZResult.MissingIp, WiZResult.InvalidIp ->
                            "Save WiZ Bulb IP in Pangu Preferences first"
                        is WiZResult.Failed ->
                            "Couldn't reach WiZ bulb — check Wi-Fi & IP"
                    }
                } catch (e: Exception) {
                    "WiZ toggle failed"
                } finally {
                    pendingResult.finish()
                }
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_pangu_mini)

        val micIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(VoiceWakeService.EXTRA_START_LISTENING, true)
        }
        val micPending = PendingIntent.getActivity(
            context,
            101,
            micIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cameraIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(EXTRA_OPEN_CAMERA_VISION, true)
        }
        val cameraPending = PendingIntent.getActivity(
            context,
            102,
            cameraIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lightIntent = Intent(context, PanguWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_WIZ_LIGHT
        }
        val lightPending = PendingIntent.getBroadcast(
            context,
            103,
            lightIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        views.setOnClickPendingIntent(R.id.widget_btn_mic, micPending)
        views.setOnClickPendingIntent(R.id.widget_btn_camera, cameraPending)
        views.setOnClickPendingIntent(R.id.widget_btn_light, lightPending)
        views.setOnClickPendingIntent(R.id.widget_title, micPending)

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    companion object {
        const val ACTION_TOGGLE_WIZ_LIGHT = "com.sriram.pangu.ACTION_TOGGLE_WIZ_LIGHT"
        const val EXTRA_OPEN_CAMERA_VISION = "extra_open_camera_vision"
    }
}

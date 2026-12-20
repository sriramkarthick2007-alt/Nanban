package com.example.voice

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.webkit.JavascriptInterface
import com.example.data.RoutedCommand
import org.json.JSONObject

private const val TAG = "ActionExecutor"

/**
 * Executes real Android system actions parsed by the Gemini Smart Action Router.
 * Works directly from native Kotlin/Compose AND exposes `@JavascriptInterface`
 * so it can also be attached to a WebView via:
 *   webView.addJavascriptInterface(ActionExecutor(context), "AndroidActions")
 */
class ActionExecutor(
    private val context: Context,
    private val onReadNotifications: () -> Unit = {}
) {
    private val appPackageMap = mapOf(
        "youtube" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "whatsapp business" to "com.whatsapp.w4b",
        "instagram" to "com.instagram.android",
        "spotify" to "com.spotify.music",
        "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "telegram" to "org.telegram.messenger"
    )

    /**
     * WebView JavaScript bridge entry point.
     * Example JS call:
     *   window.AndroidActions.executeAction(JSON.stringify(routerResponse))
     */
    @JavascriptInterface
    fun executeAction(jsonString: String): String {
        return try {
            val json = JSONObject(jsonString)
            val command = RoutedCommand(
                type = json.optString("type", "chat"),
                action = json.optString("action", "none"),
                target = json.optString("target", ""),
                spokenReply = json.optString("spoken_reply", ""),
                rawJson = json.toString(2)
            )
            execute(command) ?: "No device action executed."
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse JSON command from bridge", e)
            "Invalid JSON command."
        }
    }

    /**
     * Native Kotlin entry point used by AssistantViewModel.
     * Returns a concise log string describing the result, or null for non-action chat turns.
     */
    fun execute(command: RoutedCommand): String? {
        if (command.type != "action" || command.action == "none") return null

        val target = command.target.trim().lowercase()
        return when (command.action) {
            "open_app" -> openApp(target)
            "set_alarm" -> setAlarm(target)
            "toggle_torch" -> toggleTorch(target)
            "volume" -> adjustVolume(target)
            "read_notifications" -> {
                onReadNotifications()
                "Action executed: read_notifications"
            }
            else -> "Action ignored: ${command.action}"
        }
    }

    private fun openApp(target: String): String {
        if ("camera" in target) {
            return launchIntentSafely(
                intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                label = "open_app → camera"
            )
        }
        if ("settings" in target) {
            return launchIntentSafely(
                intent = Intent(Settings.ACTION_SETTINGS),
                label = "open_app → settings"
            )
        }
        if ("phone" in target || "dialer" in target) {
            return launchIntentSafely(
                intent = Intent(Intent.ACTION_DIAL),
                label = "open_app → phone"
            )
        }

        val packageName = appPackageMap.entries.firstOrNull { (key, _) ->
            key in target || target in key
        }?.value ?: return "Action parsed: open_app → $target (app not mapped)"

        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return "Action parsed: open_app → $target (not installed)"

        return launchIntentSafely(
            intent = launchIntent,
            label = "open_app → $target"
        )
    }

    private fun setAlarm(target: String): String {
        val parts = target.split(":")
        val hour = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val minute = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        if (hour == null || hour !in 0..23 || minute !in 0..59) {
            return "Action parsed: set_alarm → $target (invalid HH:mm)"
        }

        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return launchIntentSafely(
            intent = intent,
            label = "set_alarm → %02d:%02d".format(hour, minute)
        )
    }

    private fun toggleTorch(target: String): String {
        val turnOn = target !in listOf("off", "false", "0", "disable", "close")
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return "Action parsed: toggle_torch → ${if (turnOn) "on" else "off"} (no camera service)"

        return try {
            val flashCameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (flashCameraId != null) {
                cameraManager.setTorchMode(flashCameraId, turnOn)
                "Action executed: toggle_torch → ${if (turnOn) "on" else "off"}"
            } else {
                "Action parsed: toggle_torch → ${if (turnOn) "on" else "off"} (no flash unit)"
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Camera permission denied for torch", e)
            "Action parsed: toggle_torch → ${if (turnOn) "on" else "off"} (permission denied)"
        } catch (e: Exception) {
            Log.w(TAG, "Torch toggle failed", e)
            "Action parsed: toggle_torch → ${if (turnOn) "on" else "off"} (unavailable)"
        }
    }

    private fun adjustVolume(target: String): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "Action parsed: volume → $target (no audio service)"

        val isRingStream = "ring" in target || "call" in target || "ringer" in target
        val streamType = if (isRingStream) AudioManager.STREAM_RING else AudioManager.STREAM_MUSIC
        val streamLabel = if (isRingStream) "ring" else "media"

        val (direction, actionLabel) = when {
            "unmute" in target -> AudioManager.ADJUST_UNMUTE to "unmute"
            "mute" in target || "silent" in target -> AudioManager.ADJUST_MUTE to "mute"
            "down" in target || "low" in target || "kammi" in target || "decrease" in target ->
                AudioManager.ADJUST_LOWER to "down"
            else -> AudioManager.ADJUST_RAISE to "up"
        }

        return try {
            audioManager.adjustStreamVolume(
                streamType,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            "Action executed: volume ($streamLabel) → $actionLabel"
        } catch (e: SecurityException) {
            Log.w(TAG, "Volume adjustment blocked by Do Not Disturb policy", e)
            "Action parsed: volume ($streamLabel) → $actionLabel (blocked by DND)"
        } catch (e: Exception) {
            Log.w(TAG, "Volume adjustment failed", e)
            "Action parsed: volume ($streamLabel) → $actionLabel (unavailable)"
        }
    }

    private fun launchIntentSafely(intent: Intent, label: String): String {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Action executed: $label"
        } catch (e: Exception) {
            Log.w(TAG, "Failed to handle intent for $label", e)
            "Action parsed: $label (no handler available)"
        }
    }
}

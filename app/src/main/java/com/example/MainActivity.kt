package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.example.background.PanguWidgetProvider
import com.example.background.VoiceWakeService
import com.example.ui.AssistantScreen
import com.example.ui.AssistantViewModel
import com.example.ui.theme.PersonalAiTheme

class MainActivity : ComponentActivity() {

    private val assistantViewModel: AssistantViewModel by viewModels()

    private val wakePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            hasPermission(Manifest.permission.RECORD_AUDIO)
        if (micGranted) {
            VoiceWakeService.start(this)
        } else {
            assistantViewModel.onPermissionDenied()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Allow the wake word service to briefly illuminate the screen on wake.
        configureWakeScreenFlags()

        // STEP 3: Full-bleed dark edge-to-edge obsidian canvas.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        // STEP 4: Render Compose UI.
        setContent {
            PersonalAiTheme {
                AssistantScreen(
                    viewModel = assistantViewModel,
                    onRequestStartWakeService = ::requestPermissionsAndStartWakeService,
                    onStopWakeService = { VoiceWakeService.stop(this) }
                )
            }
        }

        handleWakeLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeLaunchIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        assistantViewModel.refreshAudioRoute()
    }

    override fun onResume() {
        super.onResume()
        assistantViewModel.refreshGreeting()
    }

    private fun handleWakeLaunchIntent(intent: Intent?) {
        if (intent == null) return

        // 1. Android Share Sheet (ACTION_SEND text/plain) -> summarize & speak aloud
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
            intent.removeExtra(Intent.EXTRA_TEXT)
            intent.action = null
            if (sharedText.isNotEmpty()) {
                assistantViewModel.summarizeSharedText(sharedText)
            }
            return
        }

        // 2. Home Screen Widget Camera Vision 1-tap button
        if (intent.getBooleanExtra(PanguWidgetProvider.EXTRA_OPEN_CAMERA_VISION, false)) {
            intent.removeExtra(PanguWidgetProvider.EXTRA_OPEN_CAMERA_VISION)
            assistantViewModel.requestCameraVisionFromWidget()
            return
        }

        // 3. Wake word / Quick Settings Tile / Home Widget Mic button
        if (intent.getBooleanExtra(VoiceWakeService.EXTRA_START_LISTENING, false)) {
            val trailingCommand = intent.getStringExtra(VoiceWakeService.EXTRA_WAKE_COMMAND).orEmpty().trim()
            intent.removeExtra(VoiceWakeService.EXTRA_START_LISTENING)
            intent.removeExtra(VoiceWakeService.EXTRA_WAKE_COMMAND)
            if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                assistantViewModel.startListeningFromWake(trailingCommand)
            } else {
                assistantViewModel.onPermissionDenied()
            }
        }
    }

    private fun requestPermissionsAndStartWakeService() {
        val needed = buildList {
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) {
            VoiceWakeService.start(this)
        } else {
            wakePermissionsLauncher.launch(needed.toTypedArray())
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun configureWakeScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }
}

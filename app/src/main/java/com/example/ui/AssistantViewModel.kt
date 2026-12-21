package com.example.ui

import android.Manifest
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.background.LocalReminder
import com.example.background.NotificationStore
import com.example.background.NotificationSummary
import com.example.background.ReminderManager
import com.example.background.VoiceWakeService
import com.example.data.ApiKeyStorage
import com.example.data.AssistantAiRepository
import com.example.data.DailyHabitSnapshot
import com.example.data.ExpenseEntry
import com.example.data.ExpenseHabitCommand
import com.example.data.ExpenseHabitParser
import com.example.data.ExpenseHabitStore
import com.example.data.GeminiVoice
import com.example.data.MemoryVaultStore
import com.example.data.MissingApiKeyException
import com.example.data.PanguBackupManager
import com.example.data.PanguPersona
import com.example.data.QuickNotesStore
import com.example.data.RoutedCommand
import com.example.data.SpeechLanguage
import com.example.data.TimeGreeting
import com.example.data.VaultNoteEntry
import com.example.data.VaultNotesCommand
import com.example.data.VaultNotesParser
import com.example.data.VoicePreferences
import com.example.data.VoicePreferencesRepository
import com.example.data.VoiceStyle
import com.example.data.resolveDisplayNameForLanguage
import com.example.ui.components.DailyBriefUiData
import com.example.ui.components.OrbMode
import com.example.ui.components.TranscriptEntry
import com.example.ui.components.TranscriptRole
import com.example.ui.components.VaultScreenType
import android.os.Build
import android.view.KeyEvent
import com.example.voice.ActionExecutor
import com.example.voice.AmbientSoundPlayer
import com.example.voice.AudioRouteChecker
import com.example.voice.CompoundCommandParser
import com.example.voice.CompoundStep
import com.example.voice.ContactLookup
import com.example.voice.DEFAULT_SLEEP_TIMER_MINUTES
import com.example.voice.DailyToolCommand
import com.example.voice.DailyToolsParser
import com.example.voice.EceMaduraiUtils
import com.example.voice.GeminiLiveAudioPlayer
import com.example.voice.ImageVisionHelper
import com.example.voice.MediaControlExecutor
import com.example.voice.MusicFunCommand
import com.example.voice.MusicFunParser
import com.example.voice.SpeechRecognitionManager
import com.example.voice.TextToSpeechManager
import com.example.voice.VoiceCuePlayer
import com.example.voice.WeatherController
import com.example.voice.WiZCommand
import com.example.voice.WiZCommandParser
import com.example.voice.WiZController
import com.example.voice.WiZResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AssistantViewModel"

enum class CommsPermissionType {
    READ_CONTACTS,
    CALL_PHONE,
    POST_NOTIFICATIONS
}

private data class PendingCommsAction(
    val action: String,
    val contactOrNumber: String,
    val message: String,
    val spokenReply: String,
    val resolvedNumber: String? = null,
    val resolvedDisplayName: String = ""
)

data class AssistantUiState(
    val orbMode: OrbMode = OrbMode.IDLE,
    val audioLevel: Float = 0f,
    val speechBeat: Int = 0,
    val liveTranscript: String = "",
    val assistantText: String = "",
    val noticeText: String = "",
    val errorMessage: String = "",
    val preferences: VoicePreferences = VoicePreferences(),
    val showSettings: Boolean = false,
    val earphonesConnected: Boolean = false,
    val transcriptEntries: List<TranscriptEntry> = emptyList(),
    val isTranscriptExpanded: Boolean = false,
    val latestRoutedCommand: RoutedCommand? = null,
    val isDebugPillExpanded: Boolean = false,
    val notificationSummary: NotificationSummary = NotificationSummary(),
    val notificationAccessGranted: Boolean = false,
    val wakeServiceRunning: Boolean = false,
    val userApiKeyMasked: String = "",
    val hasBuildConfigApiKey: Boolean = false,
    val apiKeyFeedback: String = "",
    val isMissingApiKeyError: Boolean = false,
    val showWelcomeDialog: Boolean = false,
    val welcomeErrorMessage: String = "",
    val pendingPermissionType: CommsPermissionType? = null,
    val permissionRequestNonce: Int = 0,
    val wizBulbIp: String = "",
    val wizFeedback: String = "",
    val isAmbientRainPlaying: Boolean = false,
    val sleepTimerMinutes: Int = DEFAULT_SLEEP_TIMER_MINUTES,
    val activeReminders: List<LocalReminder> = emptyList(),
    val memoryItems: List<VaultNoteEntry> = emptyList(),
    val quickNotes: List<VaultNoteEntry> = emptyList(),
    val activeVaultScreen: VaultScreenType? = null,
    val attachedImageBitmap: Bitmap? = null,
    val attachedImageBase64: String? = null,
    val isAnalyzingImage: Boolean = false,
    val backupFeedback: String = "",
    val expenses: List<ExpenseEntry> = emptyList(),
    val todayExpenseTotal: Double = 0.0,
    val weekExpenseTotal: Double = 0.0,
    val todayHabits: DailyHabitSnapshot = DailyHabitSnapshot(""),
    val showExpensesScreen: Boolean = false,
    val cameraLaunchNonce: Int = 0,
    val showHistoryModal: Boolean = false,
    val showDailyBrief: Boolean = false,
    val dailyBriefData: DailyBriefUiData = DailyBriefUiData(),
    val speakingEntryId: String? = null,
    val currentHourOfDay: Int = TimeGreeting.currentHour()
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = VoicePreferencesRepository(application)
    private val apiKeyStorage = ApiKeyStorage(application)
    private val wizController = WiZController(application)
    private val mediaControlExecutor = MediaControlExecutor(application)
    private val reminderManager = ReminderManager(application)
    private val memoryVaultStore = MemoryVaultStore(application)
    private val quickNotesStore = QuickNotesStore(application)
    private val expenseHabitStore = ExpenseHabitStore(application)
    private val ambientSoundPlayer = AmbientSoundPlayer { playing, timerMinutes ->
        _uiState.update {
            it.copy(
                isAmbientRainPlaying = playing,
                sleepTimerMinutes = timerMinutes
            )
        }
    }
    private val aiRepository = AssistantAiRepository(
        apiKeyProvider = { apiKeyStorage.resolveActiveApiKey() }
    )
    private val cuePlayer = VoiceCuePlayer(application)
    private val actionExecutor by lazy {
        ActionExecutor(
            context = getApplication(),
            onReadNotifications = { playMorningBriefing() }
        )
    }

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var activeReplyJob: Job? = null
    private var activeAudioJob: Job? = null
    private var autoListenJob: Job? = null
    @Volatile
    private var shouldAutoResumeListening = false
    private var hasAutoGreetedThisSession = false
    private var hasAlertedLowBattery = false
    private var hasAlertedFullBattery = false
    private var batteryReceiverRegistered = false
    private var pendingCommsAction: PendingCommsAction? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            handleBatteryChanged(intent)
        }
    }

    private fun handleSpeakingStateChanged(speaking: Boolean) {
        val app = getApplication<Application>()
        var finishedNaturally = false
        _uiState.update { state ->
            val wasSpeaking = state.orbMode == OrbMode.SPEAKING
            val nextMode = when {
                speaking -> OrbMode.SPEAKING
                wasSpeaking -> OrbMode.IDLE
                else -> state.orbMode
            }
            if (!speaking && wasSpeaking) {
                finishedNaturally = true
            }
            state.copy(
                orbMode = nextMode,
                audioLevel = if (speaking) state.audioLevel else 0f,
                speakingEntryId = if (speaking) state.speakingEntryId else null
            )
        }
        if (finishedNaturally) {
            val shouldLoop = shouldAutoResumeListening && _uiState.value.preferences.liveConversationMode
            shouldAutoResumeListening = false
            if (shouldLoop) {
                scheduleAutoListenAfterPause()
            } else {
                VoiceWakeService.resume(app)
            }
        }
    }

    private fun handleSpeechPulse(strength: Float) {
        _uiState.update { state ->
            if (strength > 0f) {
                state.copy(
                    audioLevel = strength,
                    speechBeat = state.speechBeat + 1
                )
            } else {
                state.copy(audioLevel = 0f)
            }
        }
    }

    private val ttsManager = TextToSpeechManager(
        context = application,
        onSpeakingChanged = ::handleSpeakingStateChanged,
        onSpeechPulse = ::handleSpeechPulse
    )

    private val geminiAudioPlayer = GeminiLiveAudioPlayer(
        apiKeyProvider = { apiKeyStorage.resolveActiveApiKey() },
        onSpeakingChanged = ::handleSpeakingStateChanged,
        onSpeechPulse = ::handleSpeechPulse
    )

    private fun stopAllSpeech() {
        activeAudioJob?.cancel()
        activeAudioJob = null
        geminiAudioPlayer.stop()
        ttsManager.stop()
    }

    private fun speakWithSelectedVoice(text: String, prefs: VoicePreferences) {
        stopAllSpeech()
        val app = getApplication<Application>()
        if (prefs.voiceStyle == VoiceStyle.GEMINI_LIVE) {
            activeAudioJob = viewModelScope.launch {
                val played = geminiAudioPlayer.speakOrFallback(
                    text = text,
                    voice = prefs.geminiVoice,
                    language = prefs.speechLanguage
                )
                if (!played) {
                    _uiState.update {
                        it.copy(noticeText = app.getString(R.string.gemini_voice_fallback_notice))
                    }
                    ttsManager.speak(text, prefs.speechLanguage)
                }
            }
        } else {
            ttsManager.speak(text, prefs.speechLanguage)
        }
    }

    private val speechManager = SpeechRecognitionManager(
        context = application,
        onReady = {
            cuePlayer.playStartListeningCue()
            _uiState.update {
                it.copy(
                    orbMode = OrbMode.LISTENING,
                    liveTranscript = "",
                    errorMessage = "",
                    noticeText = ""
                )
            }
        },
        onSpeechEnded = {
            cuePlayer.playStopListeningCue()
        },
        onRmsNormalized = { level ->
            _uiState.update { it.copy(audioLevel = level) }
        },
        onPartialText = { partial ->
            _uiState.update {
                it.copy(
                    orbMode = OrbMode.LISTENING,
                    liveTranscript = partial
                )
            }
        },
        onFinalText = { finalText ->
            handleFinalTranscript(finalText, emptyList())
        },
        onFinalCandidates = { primary, alternatives ->
            handleFinalTranscript(primary, alternatives)
        },
        onErrorMessage = { message ->
            _uiState.update {
                it.copy(
                    orbMode = OrbMode.ERROR,
                    audioLevel = 0f,
                    errorMessage = message
                )
            }
            appendTranscriptEntry(
                role = TranscriptRole.LOG,
                text = message,
                isError = true
            )
        }
    )

    private fun handleFinalTranscript(finalText: String, alternatives: List<String>) {
        _uiState.update {
            it.copy(
                liveTranscript = finalText,
                audioLevel = 0f
            )
        }
        appendTranscriptEntry(
            role = TranscriptRole.USER,
            text = finalText,
            languageLabel = _uiState.value.preferences.speechLanguage.label
        )
        if (_uiState.value.attachedImageBase64 != null &&
            !isConversationStopPhrase(finalText, alternatives) &&
            !CompoundCommandParser.isDailyBriefTrigger(finalText, alternatives) &&
            parsePersonaSwitch(finalText, alternatives) == null &&
            parseLocalTorchTarget(finalText, alternatives) == null &&
            WiZCommandParser.parse(finalText, alternatives) == null
        ) {
            analyzeAttachedImage(finalText)
            return
        }
        sendVoiceCommandToAi(finalText, alternatives)
    }

    init {
        val app = getApplication<Application>()
        val initialSummary = NotificationStore.hydrate(app)
        val savedKey = apiKeyStorage.loadSavedApiKey()
        val hasBuildKey = apiKeyStorage.hasBuildConfigKey()
        if (savedKey.isNotEmpty() || hasBuildKey) {
            aiRepository.prewarmConnection()
        }
        _uiState.update {
            it.copy(
                notificationSummary = initialSummary,
                notificationAccessGranted = NotificationStore.isNotificationAccessGranted(app),
                earphonesConnected = AudioRouteChecker.areEarphonesConnected(app),
                userApiKeyMasked = apiKeyStorage.maskKey(savedKey),
                hasBuildConfigApiKey = hasBuildKey,
                wizBulbIp = wizController.loadBulbIp(),
                activeReminders = reminderManager.getActiveReminders(),
                memoryItems = memoryVaultStore.loadAll(),
                quickNotes = quickNotesStore.loadAll(),
                expenses = expenseHabitStore.loadExpenses(),
                todayExpenseTotal = expenseHabitStore.totalToday(),
                weekExpenseTotal = expenseHabitStore.totalThisWeek(),
                todayHabits = expenseHabitStore.loadTodayHabits()
            )
        }

        viewModelScope.launch {
            NotificationStore.summaryFlow.collect { summary ->
                _uiState.update { it.copy(notificationSummary = summary) }
            }
        }

        viewModelScope.launch {
            VoiceWakeService.isRunningFlow.collect { running ->
                _uiState.update { it.copy(wakeServiceRunning = running) }
            }
        }

        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                NotificationStore.syncPreferences(
                    context = app,
                    autoGreet = prefs.autoGreetOnUnlock,
                    readNotifications = prefs.readNotificationsAloud,
                    privacyMode = prefs.privacyModeEarphonesOnly,
                    language = prefs.speechLanguage,
                    userName = prefs.userName,
                    announceCalls = prefs.announceIncomingCalls,
                    speechRate = prefs.speechRate,
                    speechPitch = prefs.speechPitch
                )
                ttsManager.applyVoiceTuning(prefs.speechRate, prefs.speechPitch)
                _uiState.update {
                    it.copy(
                        preferences = prefs,
                        earphonesConnected = AudioRouteChecker.areEarphonesConnected(app),
                        notificationAccessGranted = NotificationStore.isNotificationAccessGranted(app)
                    )
                }
            }
        }

        // Honor Auto-greet on Unlock once per day after 5:00 AM, check onboarding, then watch battery levels.
        viewModelScope.launch {
            val initialPrefs = prefsRepo.preferences.first()
            NotificationStore.syncPreferences(
                context = app,
                autoGreet = initialPrefs.autoGreetOnUnlock,
                readNotifications = initialPrefs.readNotificationsAloud,
                privacyMode = initialPrefs.privacyModeEarphonesOnly,
                language = initialPrefs.speechLanguage,
                userName = initialPrefs.userName,
                announceCalls = initialPrefs.announceIncomingCalls,
                speechRate = initialPrefs.speechRate,
                speechPitch = initialPrefs.speechPitch
            )
            ttsManager.applyVoiceTuning(initialPrefs.speechRate, initialPrefs.speechPitch)
            val needsWelcome = !initialPrefs.isOnboardingDone || apiKeyStorage.resolveActiveApiKey().isBlank()
            _uiState.update {
                it.copy(
                    preferences = initialPrefs,
                    showWelcomeDialog = needsWelcome
                )
            }
            if (!needsWelcome && NotificationStore.shouldTriggerUnlockBriefingNow(app) && !hasAutoGreetedThisSession) {
                hasAutoGreetedThisSession = true
                NotificationStore.markGreetedToday(app)
                delay(180L)
                playMorningBriefing()
            }
            if (!batteryReceiverRegistered) {
                try {
                    ContextCompat.registerReceiver(
                        app,
                        batteryReceiver,
                        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    batteryReceiverRegistered = true
                } catch (e: Exception) {
                    Log.w(TAG, "Unable to register battery receiver", e)
                }
            }
        }
    }

    fun refreshAudioRoute() {
        val app = getApplication<Application>()
        _uiState.update {
            it.copy(
                earphonesConnected = AudioRouteChecker.areEarphonesConnected(app),
                notificationAccessGranted = NotificationStore.isNotificationAccessGranted(app)
            )
        }
    }

    fun openSettings() {
        refreshAudioRoute()
        val savedKey = apiKeyStorage.loadSavedApiKey()
        _uiState.update {
            it.copy(
                showSettings = true,
                userApiKeyMasked = apiKeyStorage.maskKey(savedKey),
                hasBuildConfigApiKey = apiKeyStorage.hasBuildConfigKey(),
                apiKeyFeedback = "",
                wizBulbIp = wizController.loadBulbIp(),
                wizFeedback = "",
                activeReminders = reminderManager.getActiveReminders(),
                memoryItems = memoryVaultStore.loadAll(),
                quickNotes = quickNotesStore.loadAll(),
                expenses = expenseHabitStore.loadExpenses(),
                todayExpenseTotal = expenseHabitStore.totalToday(),
                weekExpenseTotal = expenseHabitStore.totalThisWeek(),
                todayHabits = expenseHabitStore.loadTodayHabits()
            )
        }
    }

    fun closeSettings() {
        _uiState.update {
            it.copy(showSettings = false, apiKeyFeedback = "", wizFeedback = "", backupFeedback = "")
        }
    }

    fun openMemoryVault() {
        _uiState.update {
            it.copy(
                showSettings = false,
                memoryItems = memoryVaultStore.loadAll(),
                activeVaultScreen = VaultScreenType.MEMORY_VAULT
            )
        }
    }

    fun openQuickNotes() {
        _uiState.update {
            it.copy(
                showSettings = false,
                quickNotes = quickNotesStore.loadAll(),
                activeVaultScreen = VaultScreenType.QUICK_NOTES
            )
        }
    }

    fun closeVaultScreen() {
        _uiState.update { it.copy(activeVaultScreen = null) }
    }

    fun addMemory(fact: String) {
        _uiState.update { it.copy(memoryItems = memoryVaultStore.add(fact)) }
    }

    fun updateMemory(id: String, newFact: String) {
        _uiState.update { it.copy(memoryItems = memoryVaultStore.update(id, newFact)) }
    }

    fun deleteMemory(id: String) {
        _uiState.update { it.copy(memoryItems = memoryVaultStore.delete(id)) }
    }

    fun addQuickNote(note: String) {
        _uiState.update { it.copy(quickNotes = quickNotesStore.add(note)) }
    }

    fun updateQuickNote(id: String, newNote: String) {
        _uiState.update { it.copy(quickNotes = quickNotesStore.update(id, newNote)) }
    }

    fun deleteQuickNote(id: String) {
        _uiState.update { it.copy(quickNotes = quickNotesStore.delete(id)) }
    }

    fun cancelReminder(id: Int) {
        reminderManager.cancelReminder(id)
        _uiState.update { it.copy(activeReminders = reminderManager.getActiveReminders()) }
    }

    fun onImageBitmapCaptured(bitmap: Bitmap) {
        viewModelScope.launch {
            val prepared = ImageVisionHelper.prepareBitmap(bitmap)
            _uiState.update {
                it.copy(
                    attachedImageBitmap = prepared.previewBitmap,
                    attachedImageBase64 = prepared.base64Jpeg,
                    errorMessage = "",
                    isMissingApiKeyError = false
                )
            }
        }
    }

    fun onImageUriSelected(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val prepared = ImageVisionHelper.prepareFromUri(app, uri)
            if (prepared != null) {
                _uiState.update {
                    it.copy(
                        attachedImageBitmap = prepared.previewBitmap,
                        attachedImageBase64 = prepared.base64Jpeg,
                        errorMessage = "",
                        isMissingApiKeyError = false
                    )
                }
            }
        }
    }

    fun clearAttachedImage() {
        _uiState.update {
            it.copy(
                attachedImageBitmap = null,
                attachedImageBase64 = null,
                isAnalyzingImage = false
            )
        }
    }

    fun onCameraPermissionDenied() {
        val app = getApplication<Application>()
        val msg = app.getString(R.string.camera_permission_denied)
        _uiState.update {
            it.copy(
                orbMode = OrbMode.ERROR,
                errorMessage = msg
            )
        }
        appendTranscriptEntry(TranscriptRole.LOG, msg, isError = true)
    }

    fun analyzeAttachedImage(questionPrompt: String) {
        val base64 = _uiState.value.attachedImageBase64 ?: return
        val cleanPrompt = questionPrompt.trim()
        speechManager.stop()
        stopAllSpeech()
        activeReplyJob?.cancel()
        autoListenJob?.cancel()
        shouldAutoResumeListening = false

        val app = getApplication<Application>()
        val prefs = _uiState.value.preferences
        _uiState.update {
            it.copy(
                orbMode = OrbMode.THINKING,
                isAnalyzingImage = true,
                liveTranscript = cleanPrompt,
                assistantText = "",
                errorMessage = "",
                isMissingApiKeyError = false
            )
        }
        appendTranscriptEntry(
            role = TranscriptRole.USER,
            text = "📷 $cleanPrompt",
            languageLabel = prefs.speechLanguage.label
        )

        activeReplyJob = viewModelScope.launch {
            if (!isInternetAvailable(app)) {
                val offlineMsg = formatOfflineFallbackReply(app, prefs.speechLanguage)
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.IDLE,
                        isAnalyzingImage = false,
                        assistantText = offlineMsg,
                        noticeText = offlineMsg
                    )
                }
                appendTranscriptEntry(TranscriptRole.ASSISTANT, offlineMsg, prefs.speechLanguage.label)
                appendTranscriptEntry(TranscriptRole.LOG, "Offline: skipped Gemini Vision API", isError = true)
                speakWithSelectedVoice(offlineMsg, prefs)
                return@launch
            }
            try {
                val reply = aiRepository.analyzeImage(
                    base64Jpeg = base64,
                    question = cleanPrompt,
                    language = prefs.speechLanguage,
                    userName = prefs.userName
                )
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.IDLE,
                        isAnalyzingImage = false,
                        assistantText = reply
                    )
                }
                appendTranscriptEntry(TranscriptRole.ASSISTANT, reply, prefs.speechLanguage.label)
                shouldAutoResumeListening = prefs.liveConversationMode
                speakWithSelectedVoice(reply, prefs)
            } catch (e: MissingApiKeyException) {
                val msg = app.getString(R.string.error_missing_api_key)
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.ERROR,
                        isAnalyzingImage = false,
                        errorMessage = msg,
                        isMissingApiKeyError = true
                    )
                }
                appendTranscriptEntry(TranscriptRole.LOG, msg, isError = true)
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Couldn't analyze image."
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.ERROR,
                        isAnalyzingImage = false,
                        errorMessage = msg
                    )
                }
                appendTranscriptEntry(TranscriptRole.LOG, msg, isError = true)
            }
        }
    }

    fun saveWizBulbIp(rawIp: String) {
        val app = getApplication<Application>()
        val clean = rawIp.trim()
        if (clean.isEmpty()) {
            wizController.saveBulbIp("")
            _uiState.update {
                it.copy(
                    wizBulbIp = "",
                    wizFeedback = app.getString(R.string.wiz_ip_cleared_feedback)
                )
            }
            return
        }
        val ok = wizController.saveBulbIp(clean)
        _uiState.update {
            if (ok) {
                it.copy(
                    wizBulbIp = clean,
                    wizFeedback = app.getString(R.string.wiz_ip_saved_feedback, clean)
                )
            } else {
                it.copy(
                    wizFeedback = app.getString(R.string.wiz_ip_invalid_feedback)
                )
            }
        }
    }

    fun testWizLight() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            when (val res = wizController.toggleTestLight()) {
                is WiZResult.Success -> _uiState.update {
                    it.copy(wizFeedback = app.getString(R.string.wiz_test_success, res.detail))
                }
                WiZResult.MissingIp -> _uiState.update {
                    it.copy(wizFeedback = app.getString(R.string.wiz_test_missing_ip))
                }
                WiZResult.InvalidIp -> _uiState.update {
                    it.copy(wizFeedback = app.getString(R.string.wiz_ip_invalid_feedback))
                }
                is WiZResult.Failed -> _uiState.update {
                    it.copy(wizFeedback = app.getString(R.string.wiz_test_failed, res.reason))
                }
            }
        }
    }

    fun toggleAmbientRain() {
        if (ambientSoundPlayer.isPlaying.value) {
            ambientSoundPlayer.stop()
        } else {
            ambientSoundPlayer.startRain(_uiState.value.sleepTimerMinutes)
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        ambientSoundPlayer.setTimerMinutes(minutes)
    }

    fun saveApiKey(rawKey: String) {
        val app = getApplication<Application>()
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey()
            return
        }
        val ok = apiKeyStorage.saveApiKey(trimmed)
        if (ok) {
            _uiState.update { state ->
                state.copy(
                    userApiKeyMasked = apiKeyStorage.maskKey(trimmed),
                    apiKeyFeedback = app.getString(R.string.api_key_saved_feedback),
                    isMissingApiKeyError = false,
                    errorMessage = if (state.isMissingApiKeyError) "" else state.errorMessage,
                    orbMode = if (state.isMissingApiKeyError && state.orbMode == OrbMode.ERROR) {
                        OrbMode.IDLE
                    } else {
                        state.orbMode
                    }
                )
            }
        } else {
            _uiState.update {
                it.copy(apiKeyFeedback = app.getString(R.string.api_key_save_failed))
            }
        }
    }

    fun clearApiKey() {
        val app = getApplication<Application>()
        apiKeyStorage.clearApiKey()
        _uiState.update {
            it.copy(
                userApiKeyMasked = "",
                apiKeyFeedback = app.getString(R.string.api_key_cleared_feedback)
            )
        }
    }

    fun completeWelcomeSetup(rawName: String, rawApiKey: String) {
        val app = getApplication<Application>()
        val cleanName = rawName.trim()
        val trimmedKey = rawApiKey.trim()
        if (trimmedKey.isEmpty()) {
            _uiState.update {
                it.copy(welcomeErrorMessage = app.getString(R.string.welcome_api_key_required_warning))
            }
            return
        }
        val saved = apiKeyStorage.saveApiKey(trimmedKey)
        if (!saved) {
            _uiState.update {
                it.copy(welcomeErrorMessage = app.getString(R.string.api_key_save_failed))
            }
            return
        }

        aiRepository.prewarmConnection()
        NotificationStore.syncPreferences(app, userName = cleanName)
        viewModelScope.launch {
            prefsRepo.setUserName(cleanName)
            prefsRepo.setOnboardingDone(true)
        }

        val language = _uiState.value.preferences.speechLanguage
        val greetingHead = TimeGreeting.headline(
            hourOfDay = TimeGreeting.currentHour(),
            language = language,
            rawUserName = cleanName
        )
        val welcomeSpeech = when (language) {
            SpeechLanguage.TAMIL_IN -> "$greetingHead சொல்லுங்க, என்ன உதவி வேணும்?"
            SpeechLanguage.TANGLISH -> "$greetingHead Sollunga, enna help venum?"
            SpeechLanguage.ENGLISH_IN -> "$greetingHead How can I help you?"
        }

        _uiState.update { state ->
            state.copy(
                preferences = state.preferences.copy(
                    userName = cleanName,
                    isOnboardingDone = true
                ),
                userApiKeyMasked = apiKeyStorage.maskKey(trimmedKey),
                isMissingApiKeyError = false,
                errorMessage = "",
                showWelcomeDialog = false,
                welcomeErrorMessage = "",
                assistantText = welcomeSpeech,
                orbMode = if (state.orbMode == OrbMode.ERROR) OrbMode.IDLE else state.orbMode
            )
        }
        appendTranscriptEntry(
            role = TranscriptRole.ASSISTANT,
            text = welcomeSpeech,
            languageLabel = language.label
        )
        shouldAutoResumeListening = false
        speakWithSelectedVoice(welcomeSpeech, _uiState.value.preferences.copy(speechLanguage = language))
    }

    fun toggleTranscriptSheet() {
        _uiState.update { it.copy(isTranscriptExpanded = !it.isTranscriptExpanded) }
    }

    fun expandTranscriptSheet() {
        _uiState.update { it.copy(isTranscriptExpanded = true) }
    }

    fun collapseTranscriptSheet() {
        _uiState.update { it.copy(isTranscriptExpanded = false) }
    }

    fun toggleDebugPill() {
        _uiState.update { it.copy(isDebugPillExpanded = !it.isDebugPillExpanded) }
    }

    fun collapseDebugPill() {
        _uiState.update { it.copy(isDebugPillExpanded = false) }
    }

    fun submitTextCommand(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        speechManager.stop()
        stopAllSpeech()
        _uiState.update {
            it.copy(
                liveTranscript = text,
                audioLevel = 0f,
                errorMessage = "",
                noticeText = ""
            )
        }
        appendTranscriptEntry(
            role = TranscriptRole.USER,
            text = text,
            languageLabel = _uiState.value.preferences.speechLanguage.label
        )
        if (_uiState.value.attachedImageBase64 != null) {
            analyzeAttachedImage(text)
            return
        }
        sendVoiceCommandToAi(text)
    }

    fun clearTranscript() {
        aiRepository.clearHistory()
        _uiState.update {
            it.copy(
                transcriptEntries = emptyList(),
                liveTranscript = "",
                assistantText = "",
                latestRoutedCommand = null
            )
        }
    }

    fun replayTranscriptEntry(entry: TranscriptEntry) {
        if (entry.role == TranscriptRole.ASSISTANT || entry.role == TranscriptRole.BRIEFING) {
            speechManager.stop()
            stopAllSpeech()
            speakRespectingPrivacy(entry.text, _uiState.value.preferences)
        }
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    private fun appendTranscriptEntry(
        role: TranscriptRole,
        text: String,
        languageLabel: String = "",
        isError: Boolean = false
    ): String {
        val id = UUID.randomUUID().toString()
        val entry = TranscriptEntry(
            id = id,
            role = role,
            text = text,
            timestampLabel = currentTimeLabel(),
            languageLabel = languageLabel,
            isError = isError
        )
        _uiState.update { state ->
            state.copy(transcriptEntries = (state.transcriptEntries + entry).takeLast(50))
        }
        return id
    }

    fun setAutoGreet(enabled: Boolean) {
        NotificationStore.syncPreferences(getApplication(), autoGreet = enabled)
        viewModelScope.launch { prefsRepo.setAutoGreet(enabled) }
    }

    fun setReadNotificationsAloud(enabled: Boolean) {
        NotificationStore.syncPreferences(getApplication(), readNotifications = enabled)
        viewModelScope.launch { prefsRepo.setReadNotificationsAloud(enabled) }
    }

    fun setPrivacyMode(enabled: Boolean) {
        NotificationStore.syncPreferences(getApplication(), privacyMode = enabled)
        viewModelScope.launch {
            prefsRepo.setPrivacyMode(enabled)
            refreshAudioRoute()
        }
    }

    fun setLiveConversationMode(enabled: Boolean) {
        if (!enabled) {
            shouldAutoResumeListening = false
            autoListenJob?.cancel()
        }
        viewModelScope.launch { prefsRepo.setLiveConversationMode(enabled) }
    }

    fun setBriefModeEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBriefModeEnabled(enabled) }
    }

    fun exportBackup(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                val stats = PanguBackupManager.exportToUri(
                    context = app,
                    uri = uri,
                    preferences = _uiState.value.preferences,
                    memoryVaultStore = memoryVaultStore,
                    quickNotesStore = quickNotesStore,
                    reminderManager = reminderManager,
                    wizController = wizController
                )
                val msg = app.getString(
                    R.string.backup_export_success,
                    stats.memoryCount,
                    stats.notesCount,
                    stats.remindersCount
                )
                _uiState.update { it.copy(backupFeedback = msg) }
                appendTranscriptEntry(TranscriptRole.LOG, msg)
            } catch (e: Exception) {
                val msg = app.getString(R.string.backup_export_failed, e.localizedMessage ?: "error")
                _uiState.update { it.copy(backupFeedback = msg) }
                appendTranscriptEntry(TranscriptRole.LOG, msg, isError = true)
            }
        }
    }

    fun importBackup(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                val stats = PanguBackupManager.importFromUri(
                    context = app,
                    uri = uri,
                    currentPreferences = _uiState.value.preferences,
                    prefsRepo = prefsRepo,
                    memoryVaultStore = memoryVaultStore,
                    quickNotesStore = quickNotesStore,
                    reminderManager = reminderManager,
                    wizController = wizController
                )
                val msg = app.getString(
                    R.string.backup_import_success,
                    stats.memoryCount,
                    stats.notesCount,
                    stats.remindersCount
                )
                _uiState.update {
                    it.copy(
                        backupFeedback = msg,
                        memoryItems = memoryVaultStore.loadAll(),
                        quickNotes = quickNotesStore.loadAll(),
                        activeReminders = reminderManager.getActiveReminders(),
                        wizBulbIp = wizController.loadBulbIp()
                    )
                }
                appendTranscriptEntry(TranscriptRole.LOG, msg)
            } catch (e: Exception) {
                val msg = app.getString(R.string.backup_import_failed, e.localizedMessage ?: "invalid JSON")
                _uiState.update { it.copy(backupFeedback = msg) }
                appendTranscriptEntry(TranscriptRole.LOG, msg, isError = true)
            }
        }
    }

    fun setSpeechLanguage(language: SpeechLanguage) {
        NotificationStore.syncPreferences(getApplication(), language = language)
        ttsManager.applyLanguage(language)
        viewModelScope.launch { prefsRepo.setSpeechLanguage(language) }
    }

    fun setVoiceStyle(style: VoiceStyle) {
        _uiState.update { it.copy(preferences = it.preferences.copy(voiceStyle = style), noticeText = "") }
        viewModelScope.launch { prefsRepo.setVoiceStyle(style) }
    }

    fun setGeminiVoice(voice: GeminiVoice) {
        _uiState.update { it.copy(preferences = it.preferences.copy(geminiVoice = voice)) }
        viewModelScope.launch { prefsRepo.setGeminiVoice(voice) }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.8f, 1.3f)
        ttsManager.applyVoiceTuning(clamped, _uiState.value.preferences.speechPitch)
        NotificationStore.syncPreferences(getApplication(), speechRate = clamped)
        _uiState.update { it.copy(preferences = it.preferences.copy(speechRate = clamped)) }
        viewModelScope.launch { prefsRepo.setSpeechRate(clamped) }
    }

    fun setSpeechPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.8f, 1.2f)
        ttsManager.applyVoiceTuning(_uiState.value.preferences.speechRate, clamped)
        NotificationStore.syncPreferences(getApplication(), speechPitch = clamped)
        _uiState.update { it.copy(preferences = it.preferences.copy(speechPitch = clamped)) }
        viewModelScope.launch { prefsRepo.setSpeechPitch(clamped) }
    }

    fun testTamilVoice() {
        val app = getApplication<Application>()
        speechManager.stop()
        stopAllSpeech()
        shouldAutoResumeListening = false
        val sample = app.getString(R.string.test_tamil_voice_sample)
        _uiState.update { it.copy(assistantText = sample, noticeText = "") }
        ttsManager.speak(sample, SpeechLanguage.TAMIL_IN)
    }

    fun setPersona(persona: PanguPersona) {
        _uiState.update { it.copy(preferences = it.preferences.copy(persona = persona)) }
        viewModelScope.launch { prefsRepo.setPersona(persona) }
    }

    fun setWeatherCity(city: String) {
        val clean = city.trim().ifEmpty { "Madurai" }
        _uiState.update { it.copy(preferences = it.preferences.copy(weatherCity = clean)) }
        viewModelScope.launch { prefsRepo.setWeatherCity(clean) }
    }

    fun openExpensesScreen() {
        val list = expenseHabitStore.loadExpenses()
        _uiState.update {
            it.copy(
                expenses = list,
                todayExpenseTotal = expenseHabitStore.totalToday(list),
                weekExpenseTotal = expenseHabitStore.totalThisWeek(list),
                todayHabits = expenseHabitStore.loadTodayHabits(),
                showExpensesScreen = true
            )
        }
    }

    fun closeExpensesScreen() {
        _uiState.update { it.copy(showExpensesScreen = false) }
    }

    fun addManualExpense(amount: Double, category: String, note: String) {
        if (amount <= 0.0) return
        val updated = expenseHabitStore.addExpense(amount, category, note)
        _uiState.update {
            it.copy(
                expenses = updated,
                todayExpenseTotal = expenseHabitStore.totalToday(updated),
                weekExpenseTotal = expenseHabitStore.totalThisWeek(updated)
            )
        }
    }

    fun deleteExpense(id: String) {
        val updated = expenseHabitStore.deleteExpense(id)
        _uiState.update {
            it.copy(
                expenses = updated,
                todayExpenseTotal = expenseHabitStore.totalToday(updated),
                weekExpenseTotal = expenseHabitStore.totalThisWeek(updated)
            )
        }
    }

    fun adjustWater(delta: Int) {
        val habits = expenseHabitStore.adjustWater(delta)
        _uiState.update { it.copy(todayHabits = habits) }
    }

    fun adjustStudyHours(delta: Float) {
        val habits = expenseHabitStore.adjustStudyHours(delta)
        _uiState.update { it.copy(todayHabits = habits) }
    }

    fun requestCameraVisionFromWidget() {
        _uiState.update { it.copy(cameraLaunchNonce = it.cameraLaunchNonce + 1) }
    }

    fun openHistoryModal() {
        _uiState.update { it.copy(showHistoryModal = true, isTranscriptExpanded = true) }
    }

    fun closeHistoryModal() {
        _uiState.update { it.copy(showHistoryModal = false, isTranscriptExpanded = false) }
    }

    fun saveEntryToNote(entry: TranscriptEntry) {
        val app = getApplication<Application>()
        val updated = quickNotesStore.add(entry.text.take(400))
        _uiState.update {
            it.copy(
                quickNotes = updated,
                noticeText = app.getString(R.string.rich_note_saved_toast)
            )
        }
    }

    fun toggleSpeakEntry(entry: TranscriptEntry) {
        if (_uiState.value.speakingEntryId == entry.id && _uiState.value.orbMode == OrbMode.SPEAKING) {
            stopAllSpeech()
            _uiState.update { it.copy(speakingEntryId = null, orbMode = OrbMode.IDLE) }
            return
        }
        speechManager.stop()
        stopAllSpeech()
        shouldAutoResumeListening = false
        _uiState.update { it.copy(speakingEntryId = entry.id, assistantText = entry.text) }
        speakRespectingPrivacy(entry.text, _uiState.value.preferences)
    }

    fun refreshGreeting() {
        val hour = TimeGreeting.currentHour()
        _uiState.update { state ->
            val updatedBrief = if (state.showDailyBrief) {
                state.dailyBriefData.copy(
                    greeting = TimeGreeting.headline(
                        hourOfDay = hour,
                        language = state.preferences.speechLanguage,
                        rawUserName = state.preferences.userName
                    )
                )
            } else {
                state.dailyBriefData
            }
            state.copy(
                currentHourOfDay = hour,
                dailyBriefData = updatedBrief
            )
        }
    }

    fun triggerDailyBrief(speak: Boolean = true) {
        val app = getApplication<Application>()
        val prefs = _uiState.value.preferences
        val city = prefs.weatherCity.trim().ifEmpty { "Madurai" }
        val battery = NotificationStore.readBatteryPercent(app)
        val reminders = reminderManager.getActiveReminders()
        val notes = quickNotesStore.loadAll()
        val hour = TimeGreeting.currentHour()
        val greeting = TimeGreeting.headline(
            hourOfDay = hour,
            language = prefs.speechLanguage,
            rawUserName = prefs.userName
        )
        _uiState.update {
            it.copy(
                currentHourOfDay = hour,
                showDailyBrief = true,
                dailyBriefData = DailyBriefUiData(
                    greeting = greeting,
                    city = city,
                    weatherLine = "",
                    isWeatherLoading = isInternetAvailable(app),
                    batteryPercent = battery ?: 100,
                    activeReminders = reminders,
                    latestNotes = notes.take(2)
                )
            )
        }
        viewModelScope.launch {
            val report = if (isInternetAvailable(app)) WeatherController.fetchWeather(city) else null
            val weatherLine = report?.let {
                "${it.city} ${it.temperatureC}°C • Rain ${it.rainChancePercent}%"
            }.orEmpty()
            _uiState.update { state ->
                state.copy(
                    dailyBriefData = state.dailyBriefData.copy(
                        weatherLine = weatherLine,
                        isWeatherLoading = false
                    )
                )
            }
            if (speak) {
                val spoken = buildString {
                    append(greeting).append(" ")
                    if (report != null) {
                        append(WeatherController.formatSpokenReport(report, prefs.speechLanguage)).append(" ")
                    }
                    append("Battery $battery percent. ")
                    if (reminders.isNotEmpty()) {
                        append("You have ${reminders.size} active reminders.")
                    }
                }
                _uiState.update { it.copy(assistantText = spoken) }
                appendTranscriptEntry(TranscriptRole.BRIEFING, spoken, prefs.speechLanguage.label)
                shouldAutoResumeListening = prefs.liveConversationMode
                speakWithSelectedVoice(spoken, prefs)
            }
        }
    }

    fun dismissDailyBrief() {
        _uiState.update { it.copy(showDailyBrief = false) }
    }

    fun toggleWizFromBrief() {
        viewModelScope.launch {
            val result = wizController.toggleTestLight()
            val app = getApplication<Application>()
            val feedback = when (result) {
                is WiZResult.Success -> app.getString(
                    R.string.wiz_test_success,
                    if (result.detail == "ON") "ON" else "OFF"
                )
                WiZResult.MissingIp, WiZResult.InvalidIp -> app.getString(R.string.wiz_test_missing_ip)
                is WiZResult.Failed -> app.getString(R.string.wiz_test_failed, result.reason)
            }
            _uiState.update { it.copy(noticeText = feedback, wizFeedback = feedback) }
        }
    }

    fun summarizeSharedText(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        val app = getApplication<Application>()
        val prefs = _uiState.value.preferences
        speechManager.stop()
        stopAllSpeech()
        activeReplyJob?.cancel()
        shouldAutoResumeListening = false

        _uiState.update {
            it.copy(
                orbMode = OrbMode.THINKING,
                liveTranscript = clean.take(120),
                assistantText = "",
                errorMessage = "",
                isMissingApiKeyError = false
            )
        }
        appendTranscriptEntry(TranscriptRole.USER, "Shared: ${clean.take(200)}", prefs.speechLanguage.label)

        activeReplyJob = viewModelScope.launch {
            if (!isInternetAvailable(app)) {
                val offlineMsg = formatOfflineFallbackReply(app, prefs.speechLanguage)
                _uiState.update { it.copy(orbMode = OrbMode.IDLE, assistantText = offlineMsg) }
                appendTranscriptEntry(TranscriptRole.ASSISTANT, offlineMsg, prefs.speechLanguage.label)
                speakWithSelectedVoice(offlineMsg, prefs)
                return@launch
            }
            try {
                val summary = aiRepository.summarizeText(
                    sharedText = clean,
                    language = prefs.speechLanguage,
                    persona = prefs.persona
                )
                _uiState.update { it.copy(orbMode = OrbMode.IDLE, assistantText = summary) }
                appendTranscriptEntry(TranscriptRole.ASSISTANT, summary, prefs.speechLanguage.label)
                speakWithSelectedVoice(summary, prefs)
            } catch (e: MissingApiKeyException) {
                val msg = app.getString(R.string.error_missing_api_key)
                _uiState.update { it.copy(orbMode = OrbMode.ERROR, errorMessage = msg, isMissingApiKeyError = true) }
                appendTranscriptEntry(TranscriptRole.LOG, msg, isError = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Couldn't summarize shared text."
                _uiState.update { it.copy(orbMode = OrbMode.ERROR, errorMessage = msg) }
                appendTranscriptEntry(TranscriptRole.LOG, msg, isError = true)
            }
        }
    }

    fun setUserName(name: String) {
        val clean = name.trim()
        NotificationStore.syncPreferences(getApplication(), userName = clean)
        viewModelScope.launch { prefsRepo.setUserName(clean) }
    }

    fun setBatteryAlertsEnabled(enabled: Boolean) {
        if (!enabled) {
            hasAlertedLowBattery = false
            hasAlertedFullBattery = false
        }
        viewModelScope.launch { prefsRepo.setBatteryAlertsEnabled(enabled) }
    }

    fun setAnnounceIncomingCalls(enabled: Boolean) {
        NotificationStore.syncPreferences(getApplication(), announceCalls = enabled)
        viewModelScope.launch { prefsRepo.setAnnounceIncomingCalls(enabled) }
    }

    fun onPermissionPromptLaunched() {
        _uiState.update { it.copy(pendingPermissionType = null) }
    }

    fun onContactsPermissionResult(granted: Boolean) {
        val pending = pendingCommsAction ?: return
        pendingCommsAction = null
        val app = getApplication<Application>()
        val prefs = _uiState.value.preferences
        if (!granted) {
            val deniedMsg = when (prefs.speechLanguage) {
                SpeechLanguage.TAMIL_IN -> app.getString(R.string.contacts_permission_needed_ta)
                SpeechLanguage.TANGLISH -> app.getString(R.string.contacts_permission_needed_tanglish)
                SpeechLanguage.ENGLISH_IN -> app.getString(R.string.contacts_permission_needed_en)
            }
            _uiState.update { it.copy(assistantText = deniedMsg, orbMode = OrbMode.IDLE) }
            appendTranscriptEntry(TranscriptRole.LOG, deniedMsg, isError = true)
            speakWithSelectedVoice(deniedMsg, prefs)
            return
        }
        viewModelScope.launch {
            executeCommsAction(pending.action, pending.contactOrNumber, pending.message, pending.spokenReply)
        }
    }

    fun onCallPhonePermissionResult(granted: Boolean) {
        val pending = pendingCommsAction ?: return
        pendingCommsAction = null
        val number = pending.resolvedNumber ?: return
        val prefs = _uiState.value.preferences
        viewModelScope.launch {
            // Execute direct call if granted; otherwise ActionExecutor falls back to ACTION_DIAL.
            val spoken = pending.spokenReply.ifBlank {
                if (granted) "Calling ${pending.resolvedDisplayName.ifBlank { number }}."
                else "Opening dialer for ${pending.resolvedDisplayName.ifBlank { number }}."
            }
            _uiState.update { it.copy(assistantText = spoken) }
            appendTranscriptEntry(TranscriptRole.ASSISTANT, spoken, prefs.speechLanguage.label)
            shouldAutoResumeListening = false
            speakWithSelectedVoice(spoken, prefs)
            delay(550L)
            val log = actionExecutor.placePhoneCall(number, pending.resolvedDisplayName)
            appendTranscriptEntry(TranscriptRole.LOG, log)
        }
    }

    private suspend fun executeCommsAction(
        action: String,
        contactOrNumber: String,
        message: String,
        spokenReply: String
    ) {
        val app = getApplication<Application>()
        val prefs = _uiState.value.preferences
        val directNumber = ContactLookup.extractDirectPhoneNumber(contactOrNumber)
        val resolvedPair: Pair<String, String>? = if (directNumber != null) {
            contactOrNumber to directNumber
        } else {
            if (!ContactLookup.hasReadContactsPermission(app)) {
                pendingCommsAction = PendingCommsAction(
                    action = action,
                    contactOrNumber = contactOrNumber,
                    message = message,
                    spokenReply = spokenReply
                )
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.IDLE,
                        pendingPermissionType = CommsPermissionType.READ_CONTACTS,
                        permissionRequestNonce = it.permissionRequestNonce + 1
                    )
                }
                return
            }
            ContactLookup.findPhoneNumberByName(app, contactOrNumber)
        }

        if (resolvedPair == null) {
            val notFoundMsg = when (prefs.speechLanguage) {
                SpeechLanguage.TAMIL_IN -> app.getString(R.string.contact_not_found_ta)
                SpeechLanguage.TANGLISH -> app.getString(R.string.contact_not_found_tanglish)
                SpeechLanguage.ENGLISH_IN -> app.getString(R.string.contact_not_found_en)
            }
            _uiState.update { it.copy(assistantText = notFoundMsg, orbMode = OrbMode.IDLE) }
            appendTranscriptEntry(TranscriptRole.ASSISTANT, notFoundMsg, prefs.speechLanguage.label)
            shouldAutoResumeListening = false
            speakWithSelectedVoice(notFoundMsg, prefs)
            return
        }

        val (displayName, phoneNumber) = resolvedPair
        if (action == "call") {
            val hasCallPerm = ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasCallPerm) {
                pendingCommsAction = PendingCommsAction(
                    action = action,
                    contactOrNumber = contactOrNumber,
                    message = message,
                    spokenReply = spokenReply,
                    resolvedNumber = phoneNumber,
                    resolvedDisplayName = displayName
                )
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.IDLE,
                        pendingPermissionType = CommsPermissionType.CALL_PHONE,
                        permissionRequestNonce = it.permissionRequestNonce + 1
                    )
                }
                return
            }
        }

        val reply = spokenReply.ifBlank {
            when (action) {
                "call" -> "Calling $displayName."
                "whatsapp" -> "Opening WhatsApp for $displayName."
                else -> "Opening SMS for $displayName."
            }
        }
        _uiState.update { it.copy(assistantText = reply) }
        appendTranscriptEntry(TranscriptRole.ASSISTANT, reply, prefs.speechLanguage.label)
        shouldAutoResumeListening = false
        speakWithSelectedVoice(reply, prefs)
        delay(650L)

        val log = when (action) {
            "call" -> actionExecutor.placePhoneCall(phoneNumber, displayName)
            "whatsapp" -> actionExecutor.openWhatsAppChat(phoneNumber, message, displayName)
            "sms" -> actionExecutor.openSmsComposer(phoneNumber, message, displayName)
            else -> null
        }
        if (log != null) {
            appendTranscriptEntry(TranscriptRole.LOG, log)
        }
    }

    private fun handleBatteryChanged(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        val percent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        if (percent >= 25 || isCharging) hasAlertedLowBattery = false
        if (percent <= 95 || !isCharging) hasAlertedFullBattery = false

        val state = _uiState.value
        val prefs = state.preferences
        if (!prefs.batteryAlertsEnabled || state.orbMode != OrbMode.IDLE) return

        val app = getApplication<Application>()
        val name = resolveDisplayNameForLanguage(prefs.userName, prefs.speechLanguage)
        val alertText: String? = when {
            percent < 20 && !isCharging && !hasAlertedLowBattery -> {
                hasAlertedLowBattery = true
                when (prefs.speechLanguage) {
                    SpeechLanguage.TAMIL_IN -> if (name.isNotEmpty()) {
                        app.getString(R.string.battery_low_alert_named_ta, name, percent)
                    } else {
                        app.getString(R.string.battery_low_alert_ta, percent)
                    }
                    SpeechLanguage.TANGLISH -> if (name.isNotEmpty()) {
                        app.getString(R.string.battery_low_alert_named_tanglish, name, percent)
                    } else {
                        app.getString(R.string.battery_low_alert_tanglish, percent)
                    }
                    SpeechLanguage.ENGLISH_IN -> if (name.isNotEmpty()) {
                        app.getString(R.string.battery_low_alert_named_en, name, percent)
                    } else {
                        app.getString(R.string.battery_low_alert_en, percent)
                    }
                }
            }
            percent >= 100 && isCharging && !hasAlertedFullBattery -> {
                hasAlertedFullBattery = true
                when (prefs.speechLanguage) {
                    SpeechLanguage.TAMIL_IN -> if (name.isNotEmpty()) {
                        app.getString(R.string.battery_full_alert_named_ta, name)
                    } else {
                        app.getString(R.string.battery_full_alert_ta)
                    }
                    SpeechLanguage.TANGLISH -> if (name.isNotEmpty()) {
                        app.getString(R.string.battery_full_alert_named_tanglish, name)
                    } else {
                        app.getString(R.string.battery_full_alert_tanglish)
                    }
                    SpeechLanguage.ENGLISH_IN -> if (name.isNotEmpty()) {
                        app.getString(R.string.battery_full_alert_named_en, name)
                    } else {
                        app.getString(R.string.battery_full_alert_en)
                    }
                }
            }
            else -> null
        }

        if (!alertText.isNullOrBlank()) {
            _uiState.update { it.copy(assistantText = alertText) }
            appendTranscriptEntry(
                role = TranscriptRole.ASSISTANT,
                text = alertText,
                languageLabel = prefs.speechLanguage.label
            )
            shouldAutoResumeListening = false
            speakWithSelectedVoice(alertText, prefs)
        }
    }

    private fun scheduleAutoListenAfterPause() {
        val app = getApplication<Application>()
        autoListenJob?.cancel()
        autoListenJob = viewModelScope.launch {
            delay(500L)
            if (!_uiState.value.preferences.liveConversationMode) return@launch
            val currentMode = _uiState.value.orbMode
            if (currentMode != OrbMode.IDLE) return@launch
            val hasMic = ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                VoiceWakeService.pause(app)
                speechManager.startListening(_uiState.value.preferences.speechLanguage)
            } else {
                VoiceWakeService.resume(app)
            }
        }
    }

    fun bargeInAndListen(hasAudioPermission: Boolean) {
        val app = getApplication<Application>()
        shouldAutoResumeListening = false
        autoListenJob?.cancel()
        activeReplyJob?.cancel()
        stopAllSpeech()
        speechManager.stop()
        if (!hasAudioPermission) {
            onPermissionDenied()
            return
        }
        VoiceWakeService.pause(app)
        if (apiKeyStorage.resolveActiveApiKey().isNotEmpty()) {
            aiRepository.prewarmConnection()
        }
        speechManager.startListening(_uiState.value.preferences.speechLanguage)
    }

    fun onMicPillTapped(hasAudioPermission: Boolean) {
        val current = _uiState.value
        shouldAutoResumeListening = false
        autoListenJob?.cancel()
        when (current.orbMode) {
            OrbMode.LISTENING -> {
                speechManager.stop()
                _uiState.update { it.copy(orbMode = OrbMode.IDLE, audioLevel = 0f) }
                VoiceWakeService.resume(getApplication())
            }
            OrbMode.SPEAKING -> {
                // Barge-in: immediately interrupt TTS and start listening again!
                bargeInAndListen(hasAudioPermission)
            }
            OrbMode.THINKING -> {
                activeReplyJob?.cancel()
                stopAllSpeech()
                _uiState.update { it.copy(orbMode = OrbMode.IDLE) }
                VoiceWakeService.resume(getApplication())
            }
            OrbMode.IDLE, OrbMode.ERROR -> {
                if (!hasAudioPermission) {
                    onPermissionDenied()
                    return
                }
                VoiceWakeService.pause(getApplication())
                stopAllSpeech()
                activeReplyJob?.cancel()
                if (apiKeyStorage.resolveActiveApiKey().isNotEmpty()) {
                    aiRepository.prewarmConnection()
                }
                speechManager.startListening(current.preferences.speechLanguage)
            }
        }
    }

    fun startListeningFromWake(trailingCommand: String = "") {
        val app = getApplication<Application>()
        VoiceWakeService.pause(app)
        stopAllSpeech()
        activeReplyJob?.cancel()
        val cleanCmd = trailingCommand.trim()
        if (cleanCmd.isNotEmpty()) {
            appendTranscriptEntry(
                role = TranscriptRole.LOG,
                text = "Wake phrase + command detected"
            )
            submitTextCommand(cleanCmd)
        } else {
            appendTranscriptEntry(
                role = TranscriptRole.LOG,
                text = "Wake word detected — listening"
            )
            speechManager.startListening(_uiState.value.preferences.speechLanguage)
        }
    }

    fun onPermissionDenied() {
        val app = getApplication<Application>()
        val msg = app.getString(R.string.mic_permission_denied)
        _uiState.update {
            it.copy(
                orbMode = OrbMode.ERROR,
                errorMessage = msg
            )
        }
        appendTranscriptEntry(
            role = TranscriptRole.LOG,
            text = msg,
            isError = true
        )
    }

    fun playMorningBriefing(autoResumeAfter: Boolean = false) {
        val app = getApplication<Application>()
        activeReplyJob?.cancel()
        autoListenJob?.cancel()
        shouldAutoResumeListening = false
        speechManager.stop()
        stopAllSpeech()

        val prefs = _uiState.value.preferences
        val earphonesConnected = AudioRouteChecker.areEarphonesConnected(app)
        val summary = NotificationStore.hydrate(app)
        val batteryPercent = NotificationStore.readBatteryPercent(app)
        val nowTimeLabel = NotificationStore.formatCurrentTime()
        val briefingText = NotificationStore.buildMorningBriefingText(
            summary = summary,
            language = prefs.speechLanguage,
            includeNotifications = prefs.readNotificationsAloud,
            earphonesConnected = earphonesConnected,
            privacyModeEnabled = prefs.privacyModeEarphonesOnly,
            batteryPercent = batteryPercent,
            nowTimeLabel = nowTimeLabel,
            userName = prefs.userName
        )

        _uiState.update {
            it.copy(
                liveTranscript = "",
                assistantText = briefingText,
                errorMessage = "",
                noticeText = if (prefs.privacyModeEarphonesOnly && !earphonesConnected) {
                    app.getString(R.string.earphones_only_whisper)
                } else {
                    ""
                },
                earphonesConnected = earphonesConnected
            )
        }
        appendTranscriptEntry(
            role = TranscriptRole.BRIEFING,
            text = briefingText,
            languageLabel = prefs.speechLanguage.label
        )
        shouldAutoResumeListening = autoResumeAfter && prefs.liveConversationMode
        // Morning briefing is already privacy-aware (count-only on speaker when Privacy Mode is on).
        speakWithSelectedVoice(briefingText, prefs)
    }

    private fun sendVoiceCommandToAi(spokenText: String, sttAlternatives: List<String> = emptyList()) {
        // If a photo is currently attached, answer the spoken question directly with Gemini Vision.
        if (!_uiState.value.attachedImageBase64.isNullOrEmpty()) {
            analyzeAttachedImage(spokenText)
            return
        }
        activeReplyJob?.cancel()
        autoListenJob?.cancel()
        shouldAutoResumeListening = false
        val app = getApplication<Application>()
        val prefs = _uiState.value.preferences
        _uiState.update {
            it.copy(
                orbMode = OrbMode.THINKING,
                assistantText = "",
                errorMessage = "",
                noticeText = "",
                isMissingApiKeyError = false
            )
        }

        activeReplyJob = viewModelScope.launch {
            try {
                // -1. Clean exit phrase for continuous Hands-Free Mode.
                if (isConversationStopPhrase(spokenText, sttAlternatives)) {
                    shouldAutoResumeListening = false
                    autoListenJob?.cancel()
                    val byeText = when (prefs.speechLanguage) {
                        SpeechLanguage.TAMIL_IN -> "சரி பங்கு, எப்ப வேணும்னாலும் கூப்பிடு!"
                        SpeechLanguage.TANGLISH -> "Sari pangu, eppa venumnaalum koopidu!"
                        SpeechLanguage.ENGLISH_IN -> "Got it, talk to you later!"
                    }
                    _uiState.update { it.copy(orbMode = OrbMode.IDLE, assistantText = byeText) }
                    appendTranscriptEntry(TranscriptRole.ASSISTANT, byeText, prefs.speechLanguage.label)
                    appendTranscriptEntry(TranscriptRole.LOG, "Hands-free session ended by voice")
                    if (prefs.briefModeEnabled) {
                        cuePlayer.playStopListeningCue()
                        VoiceWakeService.resume(app)
                    } else {
                        speakWithSelectedVoice(byeText, prefs)
                    }
                    return@launch
                }

                // -0.5. Voice Persona switching ("Study mode podu", "Mass mode", "Normal mode") before WiZ/Gemini.
                parsePersonaSwitch(spokenText, sttAlternatives)?.let { targetPersona ->
                    setPersona(targetPersona)
                    val reply = formatPersonaSwitchReply(targetPersona, prefs.speechLanguage)
                    finishLocalActionReply(reply, "Persona switched: ${targetPersona.label}", prefs, isBriefEligible = true)
                    return@launch
                }

                // -0.4. Proactive Daily Brief trigger ("daily brief", "good morning", "kaalai vanakkam").
                if (CompoundCommandParser.isDailyBriefTrigger(spokenText, sttAlternatives)) {
                    triggerDailyBrief(speak = true)
                    return@launch
                }

                // -0.35. Multi-step compound commands executed sequentially (e.g. "light off and timer 10m and note: sleep early").
                CompoundCommandParser.parseCompoundSteps(spokenText) { clause ->
                    parseLocalTorchTarget(clause, emptyList())
                }?.let { steps ->
                    val doneLabels = mutableListOf<String>()
                    steps.forEach { step ->
                        when (step) {
                            is CompoundStep.WiZ -> {
                                val res = wizController.execute(step.command)
                                if (res is WiZResult.Success) {
                                    doneLabels.add(
                                        when (step.command) {
                                            WiZCommand.TurnOn -> "WiZ Light ON"
                                            WiZCommand.TurnOff -> "WiZ Light OFF"
                                            else -> "WiZ Light Updated"
                                        }
                                    )
                                }
                            }
                            is CompoundStep.Torch -> {
                                val torchRouted = RoutedCommand("action", "toggle_torch", step.target, "", "", "")
                                actionExecutor.execute(torchRouted)
                                doneLabels.add("Torch ${step.target.uppercase(Locale.ROOT)}")
                            }
                            is CompoundStep.DailyTool -> when (val cmd = step.command) {
                                is DailyToolCommand.SetTimer -> {
                                    actionExecutor.setTimer(cmd.seconds, cmd.label)
                                    val mins = (cmd.seconds / 60).coerceAtLeast(1)
                                    doneLabels.add("Timer ${mins}m")
                                }
                                is DailyToolCommand.SetAlarm -> {
                                    actionExecutor.setAlarmWithLabel(cmd.hour, cmd.minute, cmd.label)
                                    doneLabels.add(String.format(Locale.US, "Alarm %02d:%02d", cmd.hour, cmd.minute))
                                }
                                is DailyToolCommand.AddReminder -> {
                                    reminderManager.scheduleReminder(cmd.message, cmd.delayMinutes)
                                    _uiState.update { it.copy(activeReminders = reminderManager.getActiveReminders()) }
                                    doneLabels.add("Reminder Saved")
                                }
                                is DailyToolCommand.SetVolumePercent -> {
                                    val pct = actionExecutor.setMediaVolumePercent(cmd.percent)
                                    doneLabels.add("Volume $pct%")
                                }
                                else -> Unit
                            }
                            is CompoundStep.Vault -> when (val cmd = step.command) {
                                is VaultNotesCommand.SaveNote -> {
                                    val updated = quickNotesStore.add(cmd.text)
                                    _uiState.update { it.copy(quickNotes = updated) }
                                    doneLabels.add("Note Saved")
                                }
                                is VaultNotesCommand.SaveMemory -> {
                                    val updated = memoryVaultStore.add(cmd.fact)
                                    _uiState.update { it.copy(memoryItems = updated) }
                                    doneLabels.add("Memory Saved")
                                }
                                else -> Unit
                            }
                            is CompoundStep.ExpenseHabit -> when (val cmd = step.command) {
                                is ExpenseHabitCommand.AddExpense -> {
                                    val updated = expenseHabitStore.addExpense(cmd.amount, cmd.category, cmd.note)
                                    _uiState.update {
                                        it.copy(
                                            expenses = updated,
                                            todayExpenseTotal = expenseHabitStore.totalToday(updated),
                                            weekExpenseTotal = expenseHabitStore.totalThisWeek(updated)
                                        )
                                    }
                                    doneLabels.add("Expense ₹${cmd.amount.toInt()}")
                                }
                                is ExpenseHabitCommand.AddWater -> {
                                    val h = expenseHabitStore.adjustWater(cmd.glasses)
                                    _uiState.update { it.copy(todayHabits = h) }
                                    doneLabels.add("Water ${h.waterGlasses}gl")
                                }
                                is ExpenseHabitCommand.AddStudyHours -> {
                                    val h = expenseHabitStore.adjustStudyHours(cmd.hours)
                                    _uiState.update { it.copy(todayHabits = h) }
                                    doneLabels.add("Study ${h.studyHours}h")
                                }
                                else -> Unit
                            }
                            is CompoundStep.Music -> when (val cmd = step.command) {
                                MusicFunCommand.PlayPause -> {
                                    mediaControlExecutor.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                                    doneLabels.add("Play/Pause")
                                }
                                MusicFunCommand.NextTrack -> {
                                    mediaControlExecutor.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                                    doneLabels.add("Next Track")
                                }
                                MusicFunCommand.PreviousTrack -> {
                                    mediaControlExecutor.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                                    doneLabels.add("Previous Track")
                                }
                                MusicFunCommand.VolumeUp -> {
                                    val pct = mediaControlExecutor.adjustMediaVolume(up = true)
                                    doneLabels.add("Volume $pct%")
                                }
                                MusicFunCommand.VolumeDown -> {
                                    val pct = mediaControlExecutor.adjustMediaVolume(up = false)
                                    doneLabels.add("Volume $pct%")
                                }
                                is MusicFunCommand.SearchAndPlay -> {
                                    mediaControlExecutor.playSongByQuery(cmd.query)
                                    doneLabels.add("Playing ${cmd.query}")
                                }
                                is MusicFunCommand.StartRain -> {
                                    ambientSoundPlayer.startRain(cmd.timerMinutes ?: _uiState.value.sleepTimerMinutes)
                                    doneLabels.add("Rain Sounds ON")
                                }
                                MusicFunCommand.StopAmbientSound -> {
                                    ambientSoundPlayer.stop()
                                    doneLabels.add("Rain Sounds OFF")
                                }
                                else -> Unit
                            }
                        }
                    }
                    if (doneLabels.isNotEmpty()) {
                        val summaryLine = "Done: " + doneLabels.joinToString(" • ")
                        appendTranscriptEntry(TranscriptRole.AGENT_STEPS, summaryLine)
                        val spoken = when (prefs.speechLanguage) {
                            SpeechLanguage.TAMIL_IN -> "சரி பங்கு! " + doneLabels.joinToString(", ") + " முடிச்சுட்டேன்!"
                            SpeechLanguage.TANGLISH -> "Done pangu! " + doneLabels.joinToString(", ") + " mudichitten!"
                            SpeechLanguage.ENGLISH_IN -> "All set! " + doneLabels.joinToString(", ") + "."
                        }
                        finishLocalActionReply(spoken, summaryLine, prefs, isBriefEligible = true)
                        return@launch
                    }
                }

                // -0.25. Offline Expenses & Habits Tracker (tea-ku 20 rooba selavu, weekly total, water/study check-in).
                ExpenseHabitParser.parse(spokenText, sttAlternatives)?.let { expCmd ->
                    when (expCmd) {
                        is ExpenseHabitCommand.AddExpense -> {
                            val updated = expenseHabitStore.addExpense(expCmd.amount, expCmd.category, expCmd.note)
                            _uiState.update {
                                it.copy(
                                    expenses = updated,
                                    todayExpenseTotal = expenseHabitStore.totalToday(updated),
                                    weekExpenseTotal = expenseHabitStore.totalThisWeek(updated)
                                )
                            }
                            val reply = ExpenseHabitParser.formatAddedReply(expCmd, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Expense logged: ₹${expCmd.amount} (${expCmd.note})", prefs, isBriefEligible = true)
                            return@launch
                        }
                        is ExpenseHabitCommand.QueryTotal -> {
                            val list = expenseHabitStore.loadExpenses()
                            val total = if (expCmd.weekly) expenseHabitStore.totalThisWeek(list) else expenseHabitStore.totalToday(list)
                            val reply = ExpenseHabitParser.formatTotalReply(total, expCmd.weekly, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Expense total queried (weekly=${expCmd.weekly}): ₹$total", prefs)
                            return@launch
                        }
                        is ExpenseHabitCommand.AddWater -> {
                            val habits = expenseHabitStore.adjustWater(expCmd.glasses)
                            _uiState.update { it.copy(todayHabits = habits) }
                            val reply = when (prefs.speechLanguage) {
                                SpeechLanguage.TAMIL_IN -> "சூப்பர் பங்கு! இன்னைக்கு மொத்தம் ${habits.waterGlasses} கிளாஸ் தண்ணி குடிச்சிருக்கீங்க."
                                SpeechLanguage.TANGLISH -> "Super pangu! Innaiku total ${habits.waterGlasses} glass water kudichirukeenga."
                                SpeechLanguage.ENGLISH_IN -> "Nice! You're at ${habits.waterGlasses} glasses of water today."
                            }
                            finishLocalActionReply(reply, "Water habit updated: ${habits.waterGlasses} gl", prefs, isBriefEligible = true)
                            return@launch
                        }
                        is ExpenseHabitCommand.AddStudyHours -> {
                            val habits = expenseHabitStore.adjustStudyHours(expCmd.hours)
                            _uiState.update { it.copy(todayHabits = habits) }
                            val reply = when (prefs.speechLanguage) {
                                SpeechLanguage.TAMIL_IN -> "செம்ம பங்கு! இன்னைக்கு மொத்தம் ${habits.studyHours} மணி நேரம் படிச்சிருக்கீங்க."
                                SpeechLanguage.TANGLISH -> "Semma pangu! Innaiku total ${habits.studyHours} hours padichirukeenga."
                                SpeechLanguage.ENGLISH_IN -> "Great focus! You've logged ${habits.studyHours} study hours today."
                            }
                            finishLocalActionReply(reply, "Study habit updated: ${habits.studyHours} h", prefs, isBriefEligible = true)
                            return@launch
                        }
                    }
                }

                // -0.1. Instant offline ECE Lab & Madurai shortcuts.
                EceMaduraiUtils.tryAnswerLocally(spokenText, sttAlternatives, prefs.speechLanguage)?.let { utilReply ->
                    finishLocalActionReply(utilReply, "Local utility / ECE shortcut", prefs)
                    return@launch
                }

                // 0. Intercept offline Personal Memory Vault & Quick Notes (works 100% offline without API key).
                val vaultCommand = VaultNotesParser.parse(spokenText, sttAlternatives)
                if (vaultCommand != null) {
                    when (vaultCommand) {
                        is VaultNotesCommand.SaveMemory -> {
                            val updated = memoryVaultStore.add(vaultCommand.fact)
                            _uiState.update { it.copy(memoryItems = updated) }
                            val reply = VaultNotesParser.formatMemorySavedReply(prefs.speechLanguage)
                            finishLocalActionReply(reply, "Memory saved: ${vaultCommand.fact}", prefs, isBriefEligible = true)
                            return@launch
                        }
                        is VaultNotesCommand.SaveNote -> {
                            val updated = quickNotesStore.add(vaultCommand.text)
                            _uiState.update { it.copy(quickNotes = updated) }
                            val reply = VaultNotesParser.formatNoteSavedReply(prefs.speechLanguage)
                            finishLocalActionReply(reply, "Note saved: ${vaultCommand.text}", prefs, isBriefEligible = true)
                            return@launch
                        }
                        VaultNotesCommand.ShowAndReadNotes -> {
                            val allNotes = quickNotesStore.loadAll()
                            _uiState.update {
                                it.copy(
                                    quickNotes = allNotes,
                                    activeVaultScreen = VaultScreenType.QUICK_NOTES
                                )
                            }
                            val reply = VaultNotesParser.formatReadNotesReply(allNotes, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Opened Quick Notes (${allNotes.size})", prefs, autoResume = false)
                            return@launch
                        }
                    }
                }

                // 0.5. Intercept safe daily tools: Timers, Alarms, Local Reminders, Volume %, Good Morning/Night routines.
                val dailyCommand = DailyToolsParser.parse(spokenText, sttAlternatives)
                if (dailyCommand != null) {
                    when (dailyCommand) {
                        is DailyToolCommand.SetTimer -> {
                            val log = actionExecutor.setTimer(dailyCommand.seconds, dailyCommand.label)
                            val reply = DailyToolsParser.formatTimerReply(dailyCommand.seconds, prefs.speechLanguage)
                            finishLocalActionReply(reply, log, prefs, autoResume = false)
                            return@launch
                        }
                        is DailyToolCommand.SetAlarm -> {
                            val log = actionExecutor.setAlarmWithLabel(dailyCommand.hour, dailyCommand.minute, dailyCommand.label)
                            val reply = DailyToolsParser.formatAlarmReply(dailyCommand.hour, dailyCommand.minute, prefs.speechLanguage)
                            finishLocalActionReply(reply, log, prefs, autoResume = false)
                            return@launch
                        }
                        is DailyToolCommand.AddReminder -> {
                            val needsNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            val scheduled = reminderManager.scheduleReminder(dailyCommand.message, dailyCommand.delayMinutes)
                            _uiState.update {
                                it.copy(
                                    activeReminders = reminderManager.getActiveReminders(),
                                    pendingPermissionType = if (needsNotifPerm) CommsPermissionType.POST_NOTIFICATIONS else it.pendingPermissionType,
                                    permissionRequestNonce = if (needsNotifPerm) it.permissionRequestNonce + 1 else it.permissionRequestNonce
                                )
                            }
                            val reply = DailyToolsParser.formatReminderAddedReply(scheduled.message, dailyCommand.delayMinutes, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Reminder set for ${scheduled.formattedTime()}: ${scheduled.message}", prefs)
                            return@launch
                        }
                        DailyToolCommand.ListReminders -> {
                            val list = reminderManager.getActiveReminders()
                            _uiState.update { it.copy(activeReminders = list) }
                            val preview = list.take(3).joinToString(", ") { "${it.message} (${it.formattedTime()})" }
                            val reply = DailyToolsParser.formatRemindersListReply(list.size, preview, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Listed ${list.size} reminders", prefs)
                            return@launch
                        }
                        is DailyToolCommand.SetVolumePercent -> {
                            val pct = actionExecutor.setMediaVolumePercent(dailyCommand.percent)
                            val reply = mediaControlExecutor.formatReply(
                                if (pct >= 50) MusicFunCommand.VolumeUp else MusicFunCommand.VolumeDown,
                                prefs.speechLanguage,
                                volumePercent = pct
                            )
                            finishLocalActionReply(reply, "Media volume set to $pct%", prefs, isBriefEligible = true)
                            return@launch
                        }
                        DailyToolCommand.GoodMorning -> {
                            val wizOn = if (wizController.loadBulbIp().isNotBlank()) {
                                wizController.execute(WiZCommand.TurnOn) is WiZResult.Success
                            } else false
                            val reply = DailyToolsParser.formatGoodMorningReply(
                                rawName = prefs.userName,
                                language = prefs.speechLanguage,
                                timeLabel = NotificationStore.formatCurrentTime(),
                                batteryPercent = NotificationStore.readBatteryPercent(app),
                                wizTurnedOn = wizOn
                            )
                            finishLocalActionReply(reply, "Routine: Good Morning (WiZ on=$wizOn)", prefs)
                            return@launch
                        }
                        DailyToolCommand.GoodNight -> {
                            val wizOff = if (wizController.loadBulbIp().isNotBlank()) {
                                wizController.execute(WiZCommand.TurnOff) is WiZResult.Success
                            } else false
                            actionExecutor.setMediaVolumePercent(25)
                            val reply = DailyToolsParser.formatGoodNightReply(
                                rawName = prefs.userName,
                                language = prefs.speechLanguage,
                                wizTurnedOff = wizOff
                            )
                            finishLocalActionReply(reply, "Routine: Good Night (WiZ off=$wizOff, vol=25%)", prefs, autoResume = false)
                            return@launch
                        }
                    }
                }

                // 0.75. Intercept phone flashlight/torch commands locally so they work 100% offline & in Brief Mode.
                val torchTarget = parseLocalTorchTarget(spokenText, sttAlternatives)
                if (torchTarget != null) {
                    val torchRouted = RoutedCommand(
                        type = "action",
                        action = "toggle_torch",
                        target = torchTarget,
                        spokenReply = "",
                        rawJson = ""
                    )
                    val torchLog = actionExecutor.execute(torchRouted) ?: "Torch toggled: $torchTarget"
                    val isTurningOn = torchTarget == "on"
                    val reply = when (prefs.speechLanguage) {
                        SpeechLanguage.TAMIL_IN -> if (isTurningOn) "டார்ச் ஆன் பண்ணிட்டேன் பங்கு!" else "டார்ச் ஆஃப் பண்ணிட்டேன் பங்கு!"
                        SpeechLanguage.TANGLISH -> if (isTurningOn) "Done pangu, torch on pannitten!" else "Done pangu, torch off pannitten!"
                        SpeechLanguage.ENGLISH_IN -> if (isTurningOn) "Flashlight turned on!" else "Flashlight turned off!"
                    }
                    finishLocalActionReply(reply, torchLog, prefs, isBriefEligible = true)
                    return@launch
                }

                // 1. Intercept local Philips WiZ Smart Bulb UDP commands before calling Gemini.
                val wizCommand = WiZCommandParser.parse(spokenText, sttAlternatives)
                if (wizCommand != null) {
                    val wizResult = wizController.execute(wizCommand)
                    val reply = when (wizResult) {
                        is WiZResult.Success -> WiZCommandParser.formatSuccessReply(wizCommand, prefs.speechLanguage)
                        WiZResult.MissingIp, WiZResult.InvalidIp -> WiZCommandParser.formatMissingIpReply(prefs.speechLanguage)
                        is WiZResult.Failed -> WiZCommandParser.formatFailedReply(prefs.speechLanguage)
                    }
                    _uiState.update {
                        it.copy(
                            orbMode = if (wizResult is WiZResult.Success) OrbMode.IDLE else OrbMode.ERROR,
                            assistantText = reply,
                            noticeText = if (wizResult is WiZResult.Failed) wizResult.reason else ""
                        )
                    }
                    appendTranscriptEntry(TranscriptRole.ASSISTANT, reply, prefs.speechLanguage.label)
                    appendTranscriptEntry(
                        TranscriptRole.LOG,
                        when (wizResult) {
                            is WiZResult.Success -> "WiZ UDP: $wizCommand"
                            WiZResult.MissingIp -> "WiZ: No bulb IP configured"
                            WiZResult.InvalidIp -> "WiZ: Invalid bulb IP"
                            is WiZResult.Failed -> "WiZ error: ${wizResult.reason}"
                        },
                        isError = wizResult !is WiZResult.Success
                    )
                    if (wizResult is WiZResult.Success && prefs.briefModeEnabled) {
                        cuePlayer.playBriefSuccessChime()
                        if (prefs.liveConversationMode) {
                            scheduleAutoListenAfterPause()
                        } else {
                            VoiceWakeService.resume(app)
                        }
                    } else {
                        shouldAutoResumeListening = prefs.liveConversationMode
                        speakWithSelectedVoice(reply, prefs)
                    }
                    return@launch
                }

                // 2. Intercept local Music, Media Volume, Song Search & Offline Sleep Sounds commands.
                val musicFunCommand = MusicFunParser.parse(spokenText, sttAlternatives)
                var funModeHint = ""
                if (musicFunCommand != null) {
                    when (musicFunCommand) {
                        MusicFunCommand.TellJoke -> funModeHint = "joke"
                        MusicFunCommand.TellRiddle -> funModeHint = "riddle"
                        MusicFunCommand.PlayPause -> {
                            mediaControlExecutor.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Media: Play/Pause", prefs)
                            return@launch
                        }
                        MusicFunCommand.NextTrack -> {
                            mediaControlExecutor.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Media: Next track", prefs)
                            return@launch
                        }
                        MusicFunCommand.PreviousTrack -> {
                            mediaControlExecutor.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Media: Previous track", prefs)
                            return@launch
                        }
                        MusicFunCommand.VolumeUp -> {
                            val pct = mediaControlExecutor.adjustMediaVolume(up = true)
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage, volumePercent = pct)
                            finishLocalActionReply(reply, "Media volume: $pct%", prefs, isBriefEligible = true)
                            return@launch
                        }
                        MusicFunCommand.VolumeDown -> {
                            val pct = mediaControlExecutor.adjustMediaVolume(up = false)
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage, volumePercent = pct)
                            finishLocalActionReply(reply, "Media volume: $pct%", prefs, isBriefEligible = true)
                            return@launch
                        }
                        is MusicFunCommand.SearchAndPlay -> {
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Searching song: ${musicFunCommand.query}", prefs, autoResume = false)
                            delay(500L)
                            val launchLog = mediaControlExecutor.playSongByQuery(musicFunCommand.query)
                            appendTranscriptEntry(TranscriptRole.LOG, launchLog)
                            return@launch
                        }
                        is MusicFunCommand.StartRain -> {
                            val mins = musicFunCommand.timerMinutes ?: _uiState.value.sleepTimerMinutes.let {
                                if (it <= 0) DEFAULT_SLEEP_TIMER_MINUTES else it
                            }
                            ambientSoundPlayer.startRain(mins)
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage, timerMin = mins)
                            finishLocalActionReply(reply, "Ambient rain started (${mins}m timer)", prefs, autoResume = false)
                            return@launch
                        }
                        MusicFunCommand.StopAmbientSound -> {
                            ambientSoundPlayer.stop()
                            val reply = mediaControlExecutor.formatReply(musicFunCommand, prefs.speechLanguage)
                            finishLocalActionReply(reply, "Ambient rain stopped", prefs, isBriefEligible = true)
                            return@launch
                        }
                    }
                }

                // Smart offline fallback before calling Gemini API.
                if (!isInternetAvailable(app)) {
                    val offlineReply = formatOfflineFallbackReply(app, prefs.speechLanguage)
                    _uiState.update {
                        it.copy(
                            orbMode = OrbMode.IDLE,
                            assistantText = offlineReply,
                            noticeText = offlineReply
                        )
                    }
                    appendTranscriptEntry(TranscriptRole.ASSISTANT, offlineReply, prefs.speechLanguage.label)
                    appendTranscriptEntry(TranscriptRole.LOG, "Offline: skipped Gemini API", isError = true)
                    shouldAutoResumeListening = prefs.liveConversationMode
                    speakWithSelectedVoice(offlineReply, prefs)
                    return@launch
                }

                // 3. Keyless Open-Meteo Live Weather query (no GPS required, defaults to saved city / Madurai).
                val weatherCity = WeatherController.parseWeatherCityQuery(spokenText, sttAlternatives, prefs.weatherCity)
                if (weatherCity != null) {
                    val report = WeatherController.fetchWeather(weatherCity)
                    if (report != null) {
                        val weatherReply = WeatherController.formatSpokenReport(report, prefs.speechLanguage)
                        finishLocalActionReply(weatherReply, "Open-Meteo weather: ${report.city} ${report.temperatureC}°C", prefs)
                        return@launch
                    }
                }

                // 4. Live Search-grounded Gemini query (news, gold rate, cricket scores, current events).
                if (aiRepository.isLiveSearchQuery(spokenText, sttAlternatives)) {
                    val (liveReply, grounded) = aiRepository.answerLiveQueryWithGrounding(
                        userText = spokenText,
                        language = prefs.speechLanguage,
                        persona = prefs.persona,
                        userName = prefs.userName
                    )
                    finishLocalActionReply(
                        reply = liveReply,
                        logMessage = if (grounded) "Gemini live search grounding" else "Live search grounding unavailable on key",
                        prefs = prefs
                    )
                    return@launch
                }

                val batteryPercent = NotificationStore.readBatteryPercent(app)
                val nowTimeLabel = NotificationStore.formatCurrentTime()
                val unreadCount = _uiState.value.notificationSummary.totalCount
                val routed = aiRepository.routeCommand(
                    userText = spokenText,
                    language = prefs.speechLanguage,
                    includeNotificationsContext = prefs.readNotificationsAloud,
                    batteryPercent = batteryPercent,
                    nowTimeLabel = nowTimeLabel,
                    unreadCount = unreadCount,
                    userName = prefs.userName,
                    sttAlternatives = sttAlternatives,
                    funModeHint = funModeHint,
                    memoryVaultContext = memoryVaultStore.buildPromptContext(),
                    persona = prefs.persona,
                    weatherCity = prefs.weatherCity
                )

                val replyToSpeak = routed.spokenReply
                _uiState.update {
                    it.copy(
                        latestRoutedCommand = routed,
                        assistantText = replyToSpeak
                    )
                }

                // If Gemini asks to read notifications, deliver the full briefing cleanly without cutting off TTS.
                if (routed.type == "action" && routed.action == "read_notifications") {
                    appendTranscriptEntry(
                        role = TranscriptRole.LOG,
                        text = "Action: read_notifications"
                    )
                    playMorningBriefing(autoResumeAfter = true)
                    return@launch
                }

                // Quick missed call summary from existing NotificationListenerService captures (no Call Log permission).
                if (routed.type == "action" && routed.action == "missed_calls") {
                    val earphones = AudioRouteChecker.areEarphonesConnected(app)
                    val summary = NotificationStore.hydrate(app)
                    val missedText = NotificationStore.buildMissedCallSummaryText(
                        summary = summary,
                        language = prefs.speechLanguage,
                        earphonesConnected = earphones,
                        privacyModeEnabled = prefs.privacyModeEarphonesOnly
                    )
                    _uiState.update { it.copy(assistantText = missedText, earphonesConnected = earphones) }
                    appendTranscriptEntry(TranscriptRole.ASSISTANT, missedText, prefs.speechLanguage.label)
                    shouldAutoResumeListening = prefs.liveConversationMode
                    speakWithSelectedVoice(missedText, prefs)
                    return@launch
                }

                // Voice-initiated Call / WhatsApp / SMS using ContactsContract + standard Android Intents.
                if (routed.type == "action" && routed.action in listOf("call", "whatsapp", "sms")) {
                    val contactOrNumber = routed.contactName.ifBlank { routed.target }
                    executeCommsAction(
                        action = routed.action,
                        contactOrNumber = contactOrNumber,
                        message = routed.message,
                        spokenReply = replyToSpeak
                    )
                    return@launch
                }

                // Immediately speak Gemini's natural spoken_reply (respecting Privacy Mode).
                if (replyToSpeak.isNotBlank()) {
                    appendTranscriptEntry(
                        role = TranscriptRole.ASSISTANT,
                        text = replyToSpeak,
                        languageLabel = prefs.speechLanguage.label
                    )
                    shouldAutoResumeListening = prefs.liveConversationMode
                    speakRespectingPrivacy(replyToSpeak, prefs)
                } else {
                    val emptyMsg = "Router returned an empty spoken reply."
                    _uiState.update {
                        it.copy(
                            orbMode = OrbMode.ERROR,
                            errorMessage = emptyMsg
                        )
                    }
                    appendTranscriptEntry(
                        role = TranscriptRole.LOG,
                        text = emptyMsg,
                        isError = true
                    )
                }

                // Execute device action safely if Gemini routed a hardware/app action.
                val actionLog = actionExecutor.execute(routed)
                if (actionLog != null) {
                    appendTranscriptEntry(
                        role = TranscriptRole.LOG,
                        text = actionLog
                    )
                }
            } catch (e: MissingApiKeyException) {
                val app = getApplication<Application>()
                val msg = app.getString(R.string.error_missing_api_key)
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.ERROR,
                        errorMessage = msg,
                        isMissingApiKeyError = true
                    )
                }
                appendTranscriptEntry(
                    role = TranscriptRole.LOG,
                    text = msg,
                    isError = true
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI router timed out", e)
                val msg = "Response timed out. Please try again."
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.ERROR,
                        errorMessage = msg,
                        isMissingApiKeyError = false
                    )
                }
                appendTranscriptEntry(
                    role = TranscriptRole.LOG,
                    text = msg,
                    isError = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini REST router failed", e)
                val msg = e.localizedMessage ?: "Assistant request failed."
                _uiState.update {
                    it.copy(
                        orbMode = OrbMode.ERROR,
                        errorMessage = msg,
                        isMissingApiKeyError = false
                    )
                }
                appendTranscriptEntry(
                    role = TranscriptRole.LOG,
                    text = msg,
                    isError = true
                )
            }
        }
    }

    private fun speakRespectingPrivacy(text: String, prefs: VoicePreferences) {
        val app = getApplication<Application>()
        val earphonesConnected = AudioRouteChecker.areEarphonesConnected(app)
        _uiState.update { it.copy(earphonesConnected = earphonesConnected) }

        if (prefs.privacyModeEarphonesOnly && !earphonesConnected) {
            val notice = app.getString(R.string.earphones_only_whisper)
            _uiState.update {
                it.copy(noticeText = notice)
            }
            appendTranscriptEntry(
                role = TranscriptRole.LOG,
                text = notice
            )
            // Count-only announcement on speaker instead of silent drop when a briefing or reply is triggered.
            val summary = NotificationStore.hydrate(app)
            val safeSpeakerText = if (summary.totalCount > 0) {
                "You have ${summary.totalCount} unread updates."
            } else {
                "Earphones not connected. Full details are shown on screen."
            }
            speakWithSelectedVoice(safeSpeakerText, prefs)
            return
        }

        speakWithSelectedVoice(text, prefs)
    }

    private fun finishLocalActionReply(
        reply: String,
        logMessage: String,
        prefs: VoicePreferences,
        autoResume: Boolean = prefs.liveConversationMode,
        isBriefEligible: Boolean = false
    ) {
        _uiState.update { it.copy(orbMode = OrbMode.IDLE, assistantText = reply) }
        appendTranscriptEntry(TranscriptRole.ASSISTANT, reply, prefs.speechLanguage.label)
        appendTranscriptEntry(TranscriptRole.LOG, logMessage)
        if (isBriefEligible && prefs.briefModeEnabled) {
            cuePlayer.playBriefSuccessChime()
            if (autoResume) {
                scheduleAutoListenAfterPause()
            } else {
                VoiceWakeService.resume(getApplication())
            }
            return
        }
        shouldAutoResumeListening = autoResume
        speakWithSelectedVoice(reply, prefs)
    }

    private fun isInternetAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }
    }

    private fun formatOfflineFallbackReply(context: Context, language: SpeechLanguage): String = when (language) {
        SpeechLanguage.TAMIL_IN -> context.getString(R.string.offline_fallback_ta)
        SpeechLanguage.TANGLISH -> context.getString(R.string.offline_fallback_tanglish)
        SpeechLanguage.ENGLISH_IN -> context.getString(R.string.offline_fallback_en)
    }

    private fun isConversationStopPhrase(primary: String, alternatives: List<String>): Boolean {
        val stopWords = setOf(
            "stop",
            "stop listening",
            "podhum",
            "pothum",
            "podum",
            "bye",
            "goodbye",
            "ok bye",
            "okay bye",
            "bye pangu",
            "போதும்",
            "நிறுத்து",
            "பை"
        )
        return (listOf(primary) + alternatives).any { candidate ->
            val norm = candidate.trim().lowercase(Locale.ROOT).trim('.', ',', '!', '?')
            norm in stopWords
        }
    }

    private fun parseLocalTorchTarget(primary: String, alternatives: List<String>): String? {
        val candidates = (listOf(primary) + alternatives).map { it.trim().lowercase(Locale.ROOT) }
        for (text in candidates) {
            val mentionsTorch = text.contains("torch") || text.contains("flashlight") ||
                text.contains("flash light") || text.contains("டார்ச்")
            if (!mentionsTorch) continue
            val isOff = text.contains("off") || text.contains("anai") ||
                text.contains("அணை") || text.contains("ஆஃப்") || text.contains("ஆப்")
            if (isOff) return "off"
            val isOn = Regex("""\bon\b""").containsMatchIn(text) || text.contains("podu") ||
                text.contains("போடு") || text.contains("ஆன்") || text.contains("turn on")
            if (isOn) return "on"
        }
        return null
    }

    private fun parsePersonaSwitch(primary: String, alternatives: List<String>): PanguPersona? {
        val candidates = (listOf(primary) + alternatives).map { it.trim().lowercase(Locale.ROOT) }
        for (text in candidates) {
            // Leave light-specific phrases like "study light" for WiZ smart bulb.
            if (text.contains("light") || text.contains("bulb") || text.contains("lamp") || text.contains("vilakku")) {
                continue
            }
            if (text.contains("study mentor") || text.contains("mentor mode") ||
                text.contains("study mode") || text.contains("teacher mode") ||
                text.contains("படிப்பு மோட்")
            ) {
                return PanguPersona.STUDY_MENTOR
            }
            if (text.contains("mass mode") || text.contains("punch mode") || text.contains("மாஸ் மோட்")) {
                return PanguPersona.MASS_MODE
            }
            if (text.contains("normal mode") || text.contains("normal pangu") || text.contains("நார்மல் மோட்")) {
                return PanguPersona.NORMAL
            }
        }
        return null
    }

    private fun formatPersonaSwitchReply(persona: PanguPersona, language: SpeechLanguage): String = when (persona) {
        PanguPersona.NORMAL -> when (language) {
            SpeechLanguage.TAMIL_IN -> "சரி பங்கு, நார்மல் மோடுக்கு வந்தாச்சு!"
            SpeechLanguage.TANGLISH -> "Done pangu, Normal Pangu mode-ku vandhaachu!"
            SpeechLanguage.ENGLISH_IN -> "Switched back to Normal Pangu mode!"
        }
        PanguPersona.STUDY_MENTOR -> when (language) {
            SpeechLanguage.TAMIL_IN -> "சரி, Study Mentor மோட் ஆன் பண்ணிட்டேன்! எந்த டாபிக் அல்லது சர்க்யூட் டவுட் கேக்கலாம்."
            SpeechLanguage.TANGLISH -> "Study Mentor mode ON! ECE circuits, C, Python, MATLAB edhu venumnaalum kelunga."
            SpeechLanguage.ENGLISH_IN -> "Study Mentor mode enabled. Ask me any engineering or coding question!"
        }
        PanguPersona.MASS_MODE -> when (language) {
            SpeechLanguage.TAMIL_IN -> "இனிமே ஆட்டம் ஆரம்பம் பங்கு! மாஸ் மோட் ஆன் ஆயிடுச்சு!"
            SpeechLanguage.TANGLISH -> "Aattam aarambam pangu! Mass Mode ON aayiduchu, sollunga enna scene?"
            SpeechLanguage.ENGLISH_IN -> "Mass Mode is ON! Let's roll!"
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (batteryReceiverRegistered) {
            try {
                getApplication<Application>().unregisterReceiver(batteryReceiver)
            } catch (_: Exception) {
            }
            batteryReceiverRegistered = false
        }
        shouldAutoResumeListening = false
        autoListenJob?.cancel()
        activeReplyJob?.cancel()
        activeAudioJob?.cancel()
        speechManager.stop()
        ambientSoundPlayer.release()
        geminiAudioPlayer.shutdown()
        ttsManager.shutdown()
        cuePlayer.release()
    }
}

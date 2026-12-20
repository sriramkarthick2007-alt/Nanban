package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.background.NotificationStore
import com.example.background.NotificationSummary
import com.example.background.VoiceWakeService
import com.example.data.ApiKeyStorage
import com.example.data.AssistantAiRepository
import com.example.data.MemoryItem
import com.example.data.MemoryManager
import com.example.data.MissingApiKeyException
import com.example.data.RoutedCommand
import com.example.data.SpeechLanguage
import com.example.data.VoicePreferences
import com.example.data.VoicePreferencesRepository
import com.example.ui.components.OrbMode
import com.example.ui.components.TranscriptEntry
import com.example.ui.components.TranscriptRole
import com.example.voice.ActionExecutor
import com.example.voice.AudioRouteChecker
import com.example.voice.SpeechRecognitionManager
import com.example.voice.TextToSpeechManager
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
    val savedMemories: List<MemoryItem> = emptyList(),
    val userApiKeyMasked: String = "",
    val hasBuildConfigApiKey: Boolean = false,
    val apiKeyFeedback: String = "",
    val isMissingApiKeyError: Boolean = false
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = VoicePreferencesRepository(application)
    private val apiKeyStorage = ApiKeyStorage(application)
    private val aiRepository = AssistantAiRepository(
        apiKeyProvider = { apiKeyStorage.resolveActiveApiKey() }
    )
    private val memoryManager = MemoryManager(application)
    private val actionExecutor by lazy {
        ActionExecutor(
            context = getApplication(),
            onReadNotifications = { playMorningBriefing() }
        )
    }

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var activeReplyJob: Job? = null
    private var hasAutoGreetedThisSession = false

    private val ttsManager = TextToSpeechManager(
        context = application,
        onSpeakingChanged = { speaking ->
            _uiState.update { state ->
                val nextMode = when {
                    speaking -> OrbMode.SPEAKING
                    state.orbMode == OrbMode.SPEAKING -> OrbMode.IDLE
                    else -> state.orbMode
                }
                if (nextMode == OrbMode.IDLE) {
                    VoiceWakeService.resume(application)
                }
                state.copy(
                    orbMode = nextMode,
                    audioLevel = if (speaking) state.audioLevel else 0f
                )
            }
        },
        onSpeechPulse = { strength ->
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
    )

    private val speechManager = SpeechRecognitionManager(
        context = application,
        onReady = {
            _uiState.update {
                it.copy(
                    orbMode = OrbMode.LISTENING,
                    liveTranscript = "",
                    errorMessage = "",
                    noticeText = ""
                )
            }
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
            sendVoiceCommandToAi(finalText)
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

    init {
        val app = getApplication<Application>()
        val initialSummary = NotificationStore.hydrate(app)
        val savedKey = apiKeyStorage.loadSavedApiKey()
        _uiState.update {
            it.copy(
                notificationSummary = initialSummary,
                notificationAccessGranted = NotificationStore.isNotificationAccessGranted(app),
                earphonesConnected = AudioRouteChecker.areEarphonesConnected(app),
                userApiKeyMasked = apiKeyStorage.maskKey(savedKey),
                hasBuildConfigApiKey = apiKeyStorage.hasBuildConfigKey()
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
            memoryManager.memoriesFlow.collect { memories ->
                _uiState.update { it.copy(savedMemories = memories) }
            }
        }

        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                NotificationStore.syncPreferences(
                    context = app,
                    autoGreet = prefs.autoGreetOnUnlock,
                    readNotifications = prefs.readNotificationsAloud,
                    privacyMode = prefs.privacyModeEarphonesOnly,
                    language = prefs.speechLanguage
                )
                _uiState.update {
                    it.copy(
                        preferences = prefs,
                        earphonesConnected = AudioRouteChecker.areEarphonesConnected(app),
                        notificationAccessGranted = NotificationStore.isNotificationAccessGranted(app)
                    )
                }
            }
        }

        // Honor Auto-greet on Unlock once per day after 5:00 AM.
        viewModelScope.launch {
            val initialPrefs = prefsRepo.preferences.first()
            NotificationStore.syncPreferences(
                context = app,
                autoGreet = initialPrefs.autoGreetOnUnlock,
                readNotifications = initialPrefs.readNotificationsAloud,
                privacyMode = initialPrefs.privacyModeEarphonesOnly,
                language = initialPrefs.speechLanguage
            )
            if (NotificationStore.shouldTriggerUnlockBriefingNow(app) && !hasAutoGreetedThisSession) {
                hasAutoGreetedThisSession = true
                NotificationStore.markGreetedToday(app)
                delay(450L)
                playMorningBriefing()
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
                apiKeyFeedback = ""
            )
        }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false, apiKeyFeedback = "") }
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
        ttsManager.stop()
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
            ttsManager.stop()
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

    fun setSpeechLanguage(language: SpeechLanguage) {
        NotificationStore.syncPreferences(getApplication(), language = language)
        viewModelScope.launch { prefsRepo.setSpeechLanguage(language) }
    }

    fun deleteMemory(id: String) {
        memoryManager.deleteMemory(id)
    }

    fun onMicPillTapped(hasAudioPermission: Boolean) {
        val current = _uiState.value
        when (current.orbMode) {
            OrbMode.LISTENING -> {
                speechManager.stop()
                _uiState.update { it.copy(orbMode = OrbMode.IDLE, audioLevel = 0f) }
                VoiceWakeService.resume(getApplication())
            }
            OrbMode.SPEAKING -> {
                ttsManager.stop()
                _uiState.update { it.copy(orbMode = OrbMode.IDLE) }
                VoiceWakeService.resume(getApplication())
            }
            OrbMode.THINKING -> {
                activeReplyJob?.cancel()
                _uiState.update { it.copy(orbMode = OrbMode.IDLE) }
                VoiceWakeService.resume(getApplication())
            }
            OrbMode.IDLE, OrbMode.ERROR -> {
                if (!hasAudioPermission) {
                    onPermissionDenied()
                    return
                }
                VoiceWakeService.pause(getApplication())
                ttsManager.stop()
                activeReplyJob?.cancel()
                speechManager.startListening(current.preferences.speechLanguage)
            }
        }
    }

    fun startListeningFromWake() {
        val app = getApplication<Application>()
        VoiceWakeService.pause(app)
        ttsManager.stop()
        activeReplyJob?.cancel()
        appendTranscriptEntry(
            role = TranscriptRole.LOG,
            text = "Wake word detected — listening"
        )
        speechManager.startListening(_uiState.value.preferences.speechLanguage)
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

    fun playMorningBriefing() {
        val app = getApplication<Application>()
        activeReplyJob?.cancel()
        speechManager.stop()
        ttsManager.stop()

        val prefs = _uiState.value.preferences
        val earphonesConnected = AudioRouteChecker.areEarphonesConnected(app)
        val summary = NotificationStore.hydrate(app)
        val briefingText = NotificationStore.buildMorningBriefingText(
            summary = summary,
            language = prefs.speechLanguage,
            includeNotifications = prefs.readNotificationsAloud,
            earphonesConnected = earphonesConnected,
            privacyModeEnabled = prefs.privacyModeEarphonesOnly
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
        // Morning briefing is already privacy-aware (count-only on speaker when Privacy Mode is on).
        ttsManager.speak(briefingText, prefs.speechLanguage)
    }

    private fun sendVoiceCommandToAi(spokenText: String) {
        activeReplyJob?.cancel()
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
                var routed = aiRepository.routeCommand(
                    userText = spokenText,
                    language = prefs.speechLanguage,
                    includeNotificationsContext = prefs.readNotificationsAloud
                )

                // Handle persistent Personal Memory actions (save_memory / recall_memory).
                when (routed.action) {
                    "save_memory" -> {
                        val key = routed.memoryKey.ifBlank { routed.target }.ifBlank { "note" }
                        val value = routed.memoryValue.ifBlank { spokenText }
                        val saved = memoryManager.saveMemoryItem(rawKey = key, rawValue = value)
                        appendTranscriptEntry(
                            role = TranscriptRole.LOG,
                            text = "Memory saved: ${saved.key} → ${saved.value}"
                        )
                    }
                    "recall_memory" -> {
                        val query = routed.memoryKey.ifBlank { routed.target }.ifBlank { spokenText }
                        val matches = memoryManager.search(query)
                        appendTranscriptEntry(
                            role = TranscriptRole.LOG,
                            text = "Recalling memory for \"$query\" (${matches.size} checked)"
                        )
                        routed = if (matches.isNotEmpty()) {
                            aiRepository.formulateMemoryAnswer(
                                userQuestion = spokenText,
                                matches = matches,
                                language = prefs.speechLanguage
                            )
                        } else {
                            routed.copy(
                                spokenReply = "Sorry, adha pathi en kitta edhuvum save aagala."
                            )
                        }
                    }
                }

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
                    playMorningBriefing()
                    return@launch
                }

                // Immediately speak Gemini's natural Tanglish spoken_reply (respecting Privacy Mode).
                if (replyToSpeak.isNotBlank()) {
                    appendTranscriptEntry(
                        role = TranscriptRole.ASSISTANT,
                        text = replyToSpeak,
                        languageLabel = prefs.speechLanguage.label
                    )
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
                if (routed.action != "save_memory" && routed.action != "recall_memory") {
                    val actionLog = actionExecutor.execute(routed)
                    if (actionLog != null) {
                        appendTranscriptEntry(
                            role = TranscriptRole.LOG,
                            text = actionLog
                        )
                    }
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
            ttsManager.speak(safeSpeakerText, prefs.speechLanguage)
            return
        }

        ttsManager.speak(text, prefs.speechLanguage)
    }

    override fun onCleared() {
        super.onCleared()
        activeReplyJob?.cancel()
        speechManager.stop()
        ttsManager.shutdown()
    }
}

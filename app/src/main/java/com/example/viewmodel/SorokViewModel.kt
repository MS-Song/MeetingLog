package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.DiscoveredFreeModel
import com.example.ai.EndpointSecurityValidator
import com.example.ai.FreeApiCatalog
import com.example.ai.FreeApiDiscoveryService
import com.example.ai.FreeApiProviderId
import com.example.ai.HybridMeetingSummarizer
import com.example.ai.LocalOfflineSummarizer
import com.example.ai.ProviderScanItem
import com.example.audio.AcousticVoiceProfileEngine
import com.example.audio.LiveMeetingRecorder
import com.example.audio.MeetingRecordingService
import com.example.audio.SpeakerEnrollmentRecorder
import com.example.calendar.CalendarRoutineManager
import com.example.data.local.AppSettings
import com.example.data.local.SorokDatabase
import com.example.data.local.SorokPreferences
import com.example.data.local.SorokRepository
import com.example.data.model.ActionItem
import com.example.data.model.AiProviderMode
import com.example.data.model.CalendarEventMatch
import com.example.data.model.CalendarRule
import com.example.data.model.GlossaryTerm
import com.example.data.model.Meeting
import com.example.data.model.MeetingCategory
import com.example.data.model.SearchResultItem
import com.example.data.model.SpeakerProfile
import com.example.data.model.StyleSample
import com.example.data.model.SummaryStatus
import com.example.data.model.ThemePreference
import com.example.data.model.TranscriptSegment
import com.example.security.CryptoManager
import com.example.util.NetworkMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "SorokViewModel"

sealed interface AiEnhancementState {
    data object Idle : AiEnhancementState
    data class Running(val meetingId: Long, val streamedChars: Int = 0) : AiEnhancementState
    data class Success(val meetingId: Long) : AiEnhancementState
    data class Error(val meetingId: Long, val message: String) : AiEnhancementState
}

data class RecordingSessionState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val title: String = "",
    val categoryId: Long? = null,
    val calendarEventId: String? = null,
    val startedFromAutoRoutine: Boolean = false,
    val startedAtMillis: Long = 0L,
    val elapsedSeconds: Int = 0,
    val engineStatus: String = "대기 중",
    val partialCaption: String = "",
    val waveformHistory: List<Float> = List(36) { 0.08f },
    val segments: List<TranscriptSegment> = emptyList(),
    val activeSpeakerId: Long? = null,
    val nextHighlightArmed: Boolean = false,
    val isSaving: Boolean = false
)

data class SpeakerEnrollmentUiState(
    val isRecordingSample: Boolean = false,
    val targetSpeakerId: Long? = null,
    val progress: Float = 0f,
    val level: Float = 0f,
    val feedbackMessage: String? = null,
    val isError: Boolean = false
)

data class GeminiSetupTestState(
    val isTesting: Boolean = false,
    val message: String? = null,
    val isSuccess: Boolean = false
)

data class FreeApiDiscoveryUiState(
    val isScanningProviders: Boolean = false,
    val scanItems: List<ProviderScanItem> = emptyList(),
    val isLoadingModels: Boolean = false,
    val discoveredModelsForProvider: FreeApiProviderId? = null,
    val discoveredModels: List<DiscoveredFreeModel> = emptyList(),
    val statusMessage: String? = null,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class SorokViewModel(application: Application) : AndroidViewModel(application) {

    private val cryptoManager = CryptoManager()
    private val database = SorokDatabase.getInstance(application)
    val repository = SorokRepository(application, database.sorokDao(), cryptoManager)
    private val preferences = SorokPreferences(application, cryptoManager)
    private val calendarManager = CalendarRoutineManager(application)
    private val networkMonitor = NetworkMonitor(application)
    private val hybridSummarizer = HybridMeetingSummarizer()
    private val freeApiDiscoveryService = FreeApiDiscoveryService()
    private val speakerEnrollmentRecorder = SpeakerEnrollmentRecorder()

    val isHardwareEncrypted: Boolean get() = cryptoManager.isHardwareKeystoreActive

    val settings: StateFlow<AppSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), networkMonitor.isOnlineNow())

    val categories: StateFlow<List<MeetingCategory>> = repository.categoriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val speakers: StateFlow<List<SpeakerProfile>> = repository.speakersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val glossary: StateFlow<List<GlossaryTerm>> = repository.glossaryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val styleSamples: StateFlow<List<StyleSample>> = repository.styleSamplesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val calendarRules: StateFlow<List<CalendarRule>> = repository.calendarRulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val meetings: StateFlow<List<Meeting>> = repository.meetingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allActionItems: StateFlow<List<ActionItem>> = repository.allActionItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _onlyDecisions = MutableStateFlow(false)
    val onlyDecisions: StateFlow<Boolean> = _onlyDecisions.asStateFlow()

    val searchResults: StateFlow<List<SearchResultItem>> =
        combine(_searchQuery, _onlyDecisions) { q, dec -> q to dec }
            .flatMapLatest { (q, dec) -> repository.searchMeetingsFlow(q, dec) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Calendar upcoming matched events
    private val _hasCalendarPermission = MutableStateFlow(calendarManager.hasCalendarPermission())
    val hasCalendarPermission: StateFlow<Boolean> = _hasCalendarPermission.asStateFlow()

    private val _upcomingCalendarEvents = MutableStateFlow<List<CalendarEventMatch>>(emptyList())
    val upcomingCalendarEvents: StateFlow<List<CalendarEventMatch>> = _upcomingCalendarEvents.asStateFlow()

    private val _pendingAutoStartEvent = MutableStateFlow<CalendarEventMatch?>(null)
    val pendingAutoStartEvent: StateFlow<CalendarEventMatch?> = _pendingAutoStartEvent.asStateFlow()

    private val triggeredCalendarEventIds = mutableSetOf<String>()

    // Recording session
    private val _recordingState = MutableStateFlow(RecordingSessionState())
    val recordingState: StateFlow<RecordingSessionState> = _recordingState.asStateFlow()

    // AI Enhancement Status
    private val _aiState = MutableStateFlow<AiEnhancementState>(AiEnhancementState.Idle)
    val aiState: StateFlow<AiEnhancementState> = _aiState.asStateFlow()

    // Speaker enrollment state
    private val _enrollmentState = MutableStateFlow(SpeakerEnrollmentUiState())
    val enrollmentState: StateFlow<SpeakerEnrollmentUiState> = _enrollmentState.asStateFlow()

    // External AI API setup verification state
    private val _geminiTestState = MutableStateFlow(GeminiSetupTestState())
    val geminiTestState: StateFlow<GeminiSetupTestState> = _geminiTestState.asStateFlow()

    // Live Free API discovery state
    private val _freeApiDiscoveryState = MutableStateFlow(FreeApiDiscoveryUiState())
    val freeApiDiscoveryState: StateFlow<FreeApiDiscoveryUiState> = _freeApiDiscoveryState.asStateFlow()

    // Transient banner message
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var liveRecorder: LiveMeetingRecorder? = null
    private var timerJob: Job? = null
    private var tempSegmentId = -1L

    init {
        viewModelScope.launch {
            repository.ensureInitialDefaults()
            refreshCalendarMatches()
        }
        startCalendarRoutineMonitor()
        observeNetworkForQueuedMeetings()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setOnlyDecisions(only: Boolean) {
        _onlyDecisions.value = only
    }

    // --- Calendar Automation Routine ---
    fun onCalendarPermissionResult(granted: Boolean) {
        _hasCalendarPermission.value = granted || calendarManager.hasCalendarPermission()
        if (_hasCalendarPermission.value) {
            refreshCalendarMatches()
        }
    }

    fun refreshCalendarMatches() {
        viewModelScope.launch {
            _hasCalendarPermission.value = calendarManager.hasCalendarPermission()
            if (!_hasCalendarPermission.value) {
                _upcomingCalendarEvents.value = emptyList()
                return@launch
            }
            val rules = calendarRules.value
            val matches = calendarManager.findUpcomingMatchingEvents(rules)
            _upcomingCalendarEvents.value = matches
            evaluateAutoStartTrigger(matches)
        }
    }

    private fun startCalendarRoutineMonitor() {
        viewModelScope.launch {
            while (isActive) {
                delay(25_000L)
                if (settings.value.calendarAutoRoutineEnabled && calendarManager.hasCalendarPermission()) {
                    val matches = calendarManager.findUpcomingMatchingEvents(calendarRules.value)
                    _upcomingCalendarEvents.value = matches
                    evaluateAutoStartTrigger(matches)
                }
            }
        }
    }

    private fun evaluateAutoStartTrigger(matches: List<CalendarEventMatch>) {
        if (!settings.value.calendarAutoRoutineEnabled) return
        if (_recordingState.value.isActive) return
        val trigger = calendarManager.findAutoStartTriggerEvent(matches, triggeredCalendarEventIds)
        if (trigger != null) {
            _pendingAutoStartEvent.value = trigger
        }
    }

    fun dismissAutoStartPrompt(eventId: String) {
        triggeredCalendarEventIds.add(eventId)
        _pendingAutoStartEvent.value = null
    }

    fun markCalendarEventTriggered(eventId: String) {
        triggeredCalendarEventIds.add(eventId)
        if (_pendingAutoStartEvent.value?.eventId == eventId) {
            _pendingAutoStartEvent.value = null
        }
    }

    // --- Live Recording Session ---
    fun startRecordingSession(
        title: String,
        categoryId: Long?,
        calendarEventId: String? = null,
        fromAutoRoutine: Boolean = false
    ) {
        if (_recordingState.value.isActive) return
        if (calendarEventId != null) {
            markCalendarEventTriggered(calendarEventId)
        }
        val effectiveTitle = title.trim().ifEmpty { "새 회의록" }
        val effectiveCat = categoryId ?: categories.value.firstOrNull()?.id
        val startMillis = System.currentTimeMillis()

        _recordingState.value = RecordingSessionState(
            isActive = true,
            isPaused = false,
            title = effectiveTitle,
            categoryId = effectiveCat,
            calendarEventId = calendarEventId,
            startedFromAutoRoutine = fromAutoRoutine,
            startedAtMillis = startMillis,
            elapsedSeconds = 0,
            engineStatus = "마이크 및 온디바이스 인식 준비 중…",
            activeSpeakerId = speakers.value.firstOrNull()?.id
        )

        runCatching { MeetingRecordingService.start(getApplication(), effectiveTitle) }

        liveRecorder = LiveMeetingRecorder(
            context = getApplication(),
            onPartialResult = { partial ->
                _recordingState.update { it.copy(partialCaption = partial) }
            },
            onFinalUtterance = { capture ->
                appendSpokenUtterance(capture.text, capture.avgRmsDb, capture.peakRmsDb)
            },
            onAmplitudeChanged = { level ->
                _recordingState.update { state ->
                    val nextWave = (state.waveformHistory.drop(1) + level.coerceIn(0.05f, 1f))
                    state.copy(waveformHistory = nextWave)
                }
            },
            onEngineStatus = { statusText ->
                _recordingState.update { it.copy(engineStatus = statusText) }
            }
        ).also {
            it.start(
                preferOfflineMode = settings.value.offlineFirstSpeech,
                languageTag = settings.value.speechLocaleTag
            )
        }

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                _recordingState.update { state ->
                    if (state.isActive && !state.isPaused) {
                        state.copy(elapsedSeconds = state.elapsedSeconds + 1)
                    } else state
                }
            }
        }
    }

    private fun appendSpokenUtterance(rawText: String, avgRmsDb: Float, peakRmsDb: Float) {
        val normalized = repository.applyGlossaryNormalization(rawText, glossary.value)
        val currentState = _recordingState.value
        val offset = (System.currentTimeMillis() - currentState.startedAtMillis).coerceAtLeast(0L)
        val match = AcousticVoiceProfileEngine.matchSpeakerByRmsCadence(
            avgRmsDb = avgRmsDb,
            peakRmsDb = peakRmsDb,
            registeredSpeakers = speakers.value,
            activeSpeakerId = currentState.activeSpeakerId
        )

        val newSeg = TranscriptSegment(
            id = tempSegmentId--,
            meetingId = 0L,
            offsetMillis = offset,
            speakerId = match.speakerId,
            speakerName = match.speakerName,
            confidence = match.confidence,
            text = normalized,
            isBookmarked = false,
            isHighlighted = currentState.nextHighlightArmed
        )
        _recordingState.update { state ->
            state.copy(
                segments = state.segments + newSeg,
                partialCaption = "",
                nextHighlightArmed = false
            )
        }
    }

    fun addManualLiveNote(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val normalized = repository.applyGlossaryNormalization(trimmed, glossary.value)
        val state = _recordingState.value
        val offset = (System.currentTimeMillis() - state.startedAtMillis).coerceAtLeast(0L)
        val speaker = speakers.value.firstOrNull { it.id == state.activeSpeakerId }
        val seg = TranscriptSegment(
            id = tempSegmentId--,
            meetingId = 0L,
            offsetMillis = offset,
            speakerId = speaker?.id,
            speakerName = speaker?.name ?: "참석자",
            confidence = 1f,
            text = normalized,
            isBookmarked = false,
            isHighlighted = state.nextHighlightArmed
        )
        _recordingState.update {
            it.copy(segments = it.segments + seg, nextHighlightArmed = false)
        }
    }

    fun updateRecordingTitle(newTitle: String) {
        _recordingState.update { it.copy(title = newTitle) }
    }

    fun updateRecordingCategory(categoryId: Long?) {
        _recordingState.update { it.copy(categoryId = categoryId) }
    }

    fun selectActiveSpeaker(speakerId: Long?) {
        _recordingState.update { it.copy(activeSpeakerId = speakerId) }
    }

    fun togglePauseRecording() {
        val paused = _recordingState.value.isPaused
        if (paused) {
            liveRecorder?.resume()
            _recordingState.update { it.copy(isPaused = false) }
        } else {
            liveRecorder?.pause()
            _recordingState.update { it.copy(isPaused = true) }
        }
    }

    fun addTimestampBookmark() {
        val state = _recordingState.value
        if (!state.isActive) return
        val last = state.segments.lastOrNull()
        if (last != null && !last.isBookmarked) {
            val updated = state.segments.dropLast(1) + last.copy(isBookmarked = true)
            _recordingState.update { it.copy(segments = updated) }
            showMessage("현재 발화 구간에 북마크를 추가했습니다.")
        } else {
            val offset = (System.currentTimeMillis() - state.startedAtMillis).coerceAtLeast(0L)
            val speaker = speakers.value.firstOrNull { it.id == state.activeSpeakerId }
            val marker = TranscriptSegment(
                id = tempSegmentId--,
                meetingId = 0L,
                offsetMillis = offset,
                speakerId = speaker?.id,
                speakerName = speaker?.name ?: "북마크",
                confidence = 1f,
                text = "타임스탬프 북마크 지점",
                isBookmarked = true,
                isHighlighted = false
            )
            _recordingState.update { it.copy(segments = it.segments + marker) }
            showMessage("타임스탬프 북마크를 기록했습니다.")
        }
    }

    fun toggleNextHighlight() {
        val state = _recordingState.value
        val armed = !state.nextHighlightArmed
        _recordingState.update { it.copy(nextHighlightArmed = armed) }
    }

    fun toggleLiveSegmentFlag(segmentId: Long, toggleBookmark: Boolean = false, toggleHighlight: Boolean = false) {
        _recordingState.update { state ->
            val updated = state.segments.map { seg ->
                if (seg.id == segmentId) {
                    seg.copy(
                        isBookmarked = if (toggleBookmark) !seg.isBookmarked else seg.isBookmarked,
                        isHighlighted = if (toggleHighlight) !seg.isHighlighted else seg.isHighlighted
                    )
                } else seg
            }
            state.copy(segments = updated)
        }
    }

    fun reassignLiveSegmentSpeaker(segmentId: Long, speaker: SpeakerProfile) {
        _recordingState.update { state ->
            val updated = state.segments.map { seg ->
                if (seg.id == segmentId) {
                    seg.copy(speakerId = speaker.id, speakerName = speaker.name, confidence = 1f)
                } else seg
            }
            state.copy(segments = updated)
        }
    }

    fun stopAndSaveRecording(onSaved: (Long) -> Unit) {
        val state = _recordingState.value
        if (!state.isActive || state.isSaving) return
        _recordingState.update { it.copy(isSaving = true) }

        timerJob?.cancel()
        val rawAudioBytes = liveRecorder?.stopAndExtractPcmBytes() ?: ByteArray(0)
        liveRecorder = null
        MeetingRecordingService.stop(getApplication())

        viewModelScope.launch {
            val endMillis = System.currentTimeMillis()
            val encryptedAudioPath = repository.saveEncryptedAudioBytes(state.startedAtMillis, rawAudioBytes)
            val category = categories.value.firstOrNull { it.id == state.categoryId }
            val currentGlossary = repository.getGlossaryOnce()
            val currentStyles = repository.getStyleSamplesOnce()

            val segmentsToSave = state.segments.map { it.copy(id = 0L) }
            val localSummary = LocalOfflineSummarizer.summarizeLocally(
                meetingId = 0L,
                title = state.title,
                category = category,
                segments = segmentsToSave,
                glossary = currentGlossary,
                styleSamples = currentStyles
            )

            val onlineNow = networkMonitor.isOnlineNow()
            val currentSettings = settings.value
            val canUseAiNow = currentSettings.aiProviderMode != AiProviderMode.LOCAL_ONLY &&
                (currentSettings.aiProviderMode == AiProviderMode.FIREBASE_AI || currentSettings.hasActiveExternalKey)
            val shouldQueueOrRunAi = segmentsToSave.isNotEmpty() && currentSettings.autoEnhanceWhenOnline && canUseAiNow
            val initialStatus = when {
                !shouldQueueOrRunAi -> SummaryStatus.LOCAL_ONLY
                else -> SummaryStatus.QUEUED_FOR_AI
            }

            val meeting = Meeting(
                title = state.title,
                categoryId = state.categoryId,
                startedAt = state.startedAtMillis,
                endedAt = endMillis,
                durationSeconds = state.elapsedSeconds,
                calendarEventId = state.calendarEventId,
                audioFilePath = encryptedAudioPath,
                summaryStatus = initialStatus,
                summaryText = localSummary.summaryText,
                decisions = localSummary.decisions,
                keywords = localSummary.keywords,
                isEncrypted = true
            )

            val savedId = repository.saveCompleteMeeting(
                meeting = meeting,
                segments = segmentsToSave,
                actionItems = localSummary.actionItems
            )

            _recordingState.value = RecordingSessionState()
            onSaved(savedId)

            if (onlineNow && shouldQueueOrRunAi) {
                enhanceMeetingWithGemini(savedId)
            } else if (!onlineNow && segmentsToSave.isNotEmpty()) {
                showMessage("오프라인 로컬 암호화 요약 완료 · 연결 시 Gemini AI로 정교화할 수 있습니다.")
            } else {
                showMessage("암호화된 로컬 회의록이 저장되었습니다.")
            }
        }
    }

    // --- Hybrid AI Enhancement ---
    private fun observeNetworkForQueuedMeetings() {
        viewModelScope.launch {
            isOnline.collect { online ->
                val currentSettings = settings.value
                val aiReady = currentSettings.aiProviderMode != AiProviderMode.LOCAL_ONLY &&
                    (currentSettings.aiProviderMode == AiProviderMode.FIREBASE_AI || currentSettings.hasActiveExternalKey)
                if (online && currentSettings.autoEnhanceWhenOnline && aiReady) {
                    val queued = repository.getQueuedAiMeetingsOnce()
                    if (queued.isNotEmpty() && _aiState.value !is AiEnhancementState.Running) {
                        val nextMeeting = queued.first()
                        enhanceMeetingWithGemini(nextMeeting.id)
                    }
                }
            }
        }
    }

    fun enhanceMeetingWithGemini(meetingId: Long) {
        val currentSettings = settings.value
        if (currentSettings.aiProviderMode == AiProviderMode.LOCAL_ONLY) {
            _aiState.value = AiEnhancementState.Error(
                meetingId,
                "현재 '오프라인 로컬 전용' 모드입니다. 자동화·보안 탭의 Gemini AI 연동 설정에서 모드를 변경해 주세요."
            )
            return
        }
        if (!networkMonitor.isOnlineNow()) {
            _aiState.value = AiEnhancementState.Error(
                meetingId,
                "오프라인 상태입니다. 네트워크 연결 후 다시 시도하거나 온디바이스 로컬 요약을 이용해 주세요."
            )
            return
        }

        viewModelScope.launch {
            _aiState.value = AiEnhancementState.Running(meetingId, 0)
            try {
                val pair = repository.getMeetingWithSegmentsOnce(meetingId)
                    ?: throw IllegalStateException("회의록을 찾을 수 없습니다.")
                val (meeting, segments) = pair
                if (segments.isEmpty()) {
                    throw IllegalStateException("요약할 대화 텍스트가 없습니다. 대화 전문을 추가한 뒤 시도해 주세요.")
                }
                val category = categories.value.firstOrNull { it.id == meeting.categoryId }
                val glossaryTerms = repository.getGlossaryOnce()
                val styles = repository.getStyleSamplesOnce()

                val aiResult = when (currentSettings.aiProviderMode) {
                    AiProviderMode.CUSTOM_API_KEY -> {
                        val providerId = currentSettings.externalProviderId
                        val providerSpec = FreeApiCatalog.getSpec(providerId)
                        val savedKey = preferences.getDecryptedProviderApiKey(providerId)
                            ?: throw IllegalStateException(
                                "저장된 ${providerSpec.shortName} API 키가 없습니다. 자동화·보안 탭에서 무료 API 키를 등록해 주세요."
                            )
                        hybridSummarizer.enhanceWithExternalProvider(
                            providerId = providerId,
                            apiKey = savedKey,
                            modelName = currentSettings.activeExternalModel,
                            customEndpointUrl = currentSettings.customOpenAiEndpoint,
                            meetingId = meetingId,
                            title = meeting.title,
                            category = category,
                            segments = segments,
                            glossary = glossaryTerms,
                            styleSamples = styles,
                            onStreamingChars = { chars ->
                                _aiState.value = AiEnhancementState.Running(meetingId, chars)
                            }
                        )
                    }
                    AiProviderMode.FIREBASE_AI -> {
                        hybridSummarizer.enhanceWithGemini(
                            meetingId = meetingId,
                            title = meeting.title,
                            category = category,
                            segments = segments,
                            glossary = glossaryTerms,
                            styleSamples = styles,
                            onStreamingChars = { chars ->
                                _aiState.value = AiEnhancementState.Running(meetingId, chars)
                            }
                        )
                    }
                    AiProviderMode.LOCAL_ONLY -> return@launch
                }

                repository.updateMeetingSummary(
                    meetingId = meetingId,
                    summaryText = aiResult.summaryText,
                    decisions = aiResult.decisions,
                    keywords = aiResult.keywords,
                    status = SummaryStatus.AI_ENHANCED,
                    newActionItems = aiResult.actionItems
                )
                _aiState.value = AiEnhancementState.Success(meetingId)
                val label = if (currentSettings.aiProviderMode == AiProviderMode.CUSTOM_API_KEY) {
                    val spec = FreeApiCatalog.getSpec(currentSettings.externalProviderId)
                    "${spec.shortName}(${currentSettings.activeExternalModel})"
                } else {
                    "무료 Gemini AI"
                }
                showMessage("${label}가 내 문체와 사전을 반영해 회의록을 정교화했습니다.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini enhancement timed out", e)
                _aiState.value = AiEnhancementState.Error(
                    meetingId,
                    "AI 요약 요청 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini enhancement failed", e)
                _aiState.value = AiEnhancementState.Error(
                    meetingId,
                    e.localizedMessage ?: "AI 요약 중 오류가 발생했습니다. 로컬 요약본은 안전하게 보존됩니다."
                )
            }
        }
    }

    fun regenerateLocalSummary(meetingId: Long) {
        viewModelScope.launch {
            val pair = repository.getMeetingWithSegmentsOnce(meetingId) ?: return@launch
            val (meeting, segments) = pair
            val category = categories.value.firstOrNull { it.id == meeting.categoryId }
            val result = LocalOfflineSummarizer.summarizeLocally(
                meetingId = meetingId,
                title = meeting.title,
                category = category,
                segments = segments,
                glossary = repository.getGlossaryOnce(),
                styleSamples = repository.getStyleSamplesOnce()
            )
            repository.updateMeetingSummary(
                meetingId = meetingId,
                summaryText = result.summaryText,
                decisions = result.decisions,
                keywords = result.keywords,
                status = SummaryStatus.LOCAL_ONLY,
                newActionItems = result.actionItems
            )
            _aiState.value = AiEnhancementState.Idle
            showMessage("온디바이스 로컬 요약을 새로 생성했습니다.")
        }
    }

    fun clearAiState() {
        _aiState.value = AiEnhancementState.Idle
    }

    // --- Meeting Detail Mutations ---
    fun toggleSegmentBookmark(segment: TranscriptSegment) {
        viewModelScope.launch {
            repository.updateSegment(segment.copy(isBookmarked = !segment.isBookmarked))
        }
    }

    fun toggleSegmentHighlight(segment: TranscriptSegment) {
        viewModelScope.launch {
            repository.updateSegment(segment.copy(isHighlighted = !segment.isHighlighted))
        }
    }

    fun reassignSegmentSpeaker(segment: TranscriptSegment, speaker: SpeakerProfile) {
        viewModelScope.launch {
            repository.updateSegment(
                segment.copy(speakerId = speaker.id, speakerName = speaker.name, confidence = 1f)
            )
        }
    }

    fun updateSegmentMemo(segment: TranscriptSegment, memo: String) {
        viewModelScope.launch {
            repository.updateSegment(segment.copy(memo = memo.trim()))
        }
    }

    fun toggleActionItem(item: ActionItem) {
        viewModelScope.launch { repository.toggleActionItem(item) }
    }

    fun addActionItem(meetingId: Long, task: String, assignee: String, dueDate: String) {
        if (task.isBlank()) return
        viewModelScope.launch {
            repository.addActionItem(meetingId, task, assignee, dueDate)
        }
    }

    fun deleteActionItem(id: Long) {
        viewModelScope.launch { repository.deleteActionItem(id) }
    }

    fun deleteMeeting(meetingId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteMeeting(meetingId)
            showMessage("회의록과 암호화된 로컬 데이터가 삭제되었습니다.")
            onDeleted()
        }
    }

    // --- Knowledge Hub: Categories, Glossary, Style Samples, Speakers ---
    fun addCategory(name: String, colorHex: Long, sectionsRaw: String) {
        if (name.isBlank()) return
        val sections = sectionsRaw.split(",", "\n", "|").map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf("핵심 안건", "주요 결정사항", "액션 아이템") }
        viewModelScope.launch {
            repository.addCategory(name, colorHex, sections)
            showMessage("'$name' 카테고리가 추가되었습니다.")
        }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch { repository.deleteCategory(id) }
    }

    fun addGlossaryTerm(term: String, aliasesRaw: String, description: String) {
        if (term.isBlank()) return
        val aliases = aliasesRaw.split(",", "|").map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            repository.addGlossaryTerm(term, aliases, description)
            showMessage("용어 '$term'이 사전에 등록되었습니다.")
        }
    }

    fun deleteGlossaryTerm(id: Long) {
        viewModelScope.launch { repository.deleteGlossaryTerm(id) }
    }

    fun importStyleSample(title: String, rawMinutesText: String) {
        if (rawMinutesText.isBlank()) return
        viewModelScope.launch {
            repository.importExistingMinutesStyle(title, rawMinutesText)
            showMessage("기존 회의록의 문체와 섹션 패턴이 학습 등록되었습니다.")
        }
    }

    fun deleteStyleSample(id: Long) {
        viewModelScope.launch { repository.deleteStyleSample(id) }
    }

    fun addSpeakerProfile(name: String, role: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.upsertSpeaker(
                SpeakerProfile(name = name, role = role, colorHex = colorHex)
            )
            showMessage("화자 '$name' 프로필이 등록되었습니다. 음성 샘플을 학습시켜 주세요.")
        }
    }

    fun deleteSpeakerProfile(id: Long) {
        viewModelScope.launch { repository.deleteSpeaker(id) }
    }

    fun recordSpeakerVoiceSample(speaker: SpeakerProfile) {
        if (_enrollmentState.value.isRecordingSample) return
        viewModelScope.launch {
            _enrollmentState.value = SpeakerEnrollmentUiState(
                isRecordingSample = true,
                targetSpeakerId = speaker.id,
                progress = 0f,
                level = 0f,
                feedbackMessage = "3.5초 동안 평소 말투로 자연스럽게 말씀해 주세요…"
            )
            val result = speakerEnrollmentRecorder.recordVoiceSample(
                durationMillis = 3_500L,
                onProgress = { prog, lvl ->
                    _enrollmentState.update { it.copy(progress = prog, level = lvl) }
                }
            )
            result.onSuccess { vector ->
                val merged = AcousticVoiceProfileEngine.mergeVectors(
                    existing = speaker.voiceVector,
                    existingCount = speaker.sampleCount,
                    incoming = vector
                )
                repository.upsertSpeaker(
                    speaker.copy(
                        sampleCount = speaker.sampleCount + 1,
                        voiceVector = merged
                    )
                )
                _enrollmentState.value = SpeakerEnrollmentUiState(
                    isRecordingSample = false,
                    targetSpeakerId = speaker.id,
                    progress = 1f,
                    feedbackMessage = "${speaker.name} 화자 음성 학습 완료 (샘플 ${speaker.sampleCount + 1}회 누적)",
                    isError = false
                )
            }.onFailure { err ->
                _enrollmentState.value = SpeakerEnrollmentUiState(
                    isRecordingSample = false,
                    targetSpeakerId = speaker.id,
                    feedbackMessage = err.localizedMessage ?: "음성 샘플 추출에 실패했습니다.",
                    isError = true
                )
            }
        }
    }

    fun clearEnrollmentFeedback() {
        _enrollmentState.value = SpeakerEnrollmentUiState()
    }

    // --- Calendar Rules & Preferences ---
    fun addCalendarRule(keyword: String, categoryId: Long?) {
        if (keyword.isBlank()) return
        viewModelScope.launch {
            repository.addCalendarRule(keyword, categoryId, autoStart = true)
            refreshCalendarMatches()
            showMessage("캘린더 자동 인식 키워드 '$keyword'가 추가되었습니다.")
        }
    }

    fun toggleCalendarRule(rule: CalendarRule, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleCalendarRule(rule, enabled)
            refreshCalendarMatches()
        }
    }

    fun deleteCalendarRule(id: Long) {
        viewModelScope.launch {
            repository.deleteCalendarRule(id)
            refreshCalendarMatches()
        }
    }

    fun setOfflineFirstSpeech(enabled: Boolean) {
        viewModelScope.launch { preferences.setOfflineFirstSpeech(enabled) }
    }

    fun setAutoEnhanceWhenOnline(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoEnhanceWhenOnline(enabled) }
    }

    fun setCalendarAutoRoutineEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setCalendarAutoRoutineEnabled(enabled) }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch { preferences.setThemePreference(pref) }
    }

    fun setAiProviderMode(mode: AiProviderMode) {
        viewModelScope.launch {
            preferences.setAiProviderMode(mode)
            _geminiTestState.value = GeminiSetupTestState()
        }
    }

    fun selectExternalProvider(providerId: FreeApiProviderId) {
        viewModelScope.launch {
            preferences.setExternalProvider(providerId)
            _geminiTestState.value = GeminiSetupTestState()
            if (_freeApiDiscoveryState.value.discoveredModelsForProvider != providerId) {
                _freeApiDiscoveryState.update {
                    it.copy(
                        discoveredModelsForProvider = null,
                        discoveredModels = emptyList(),
                        statusMessage = null,
                        isError = false
                    )
                }
            }
        }
    }

    fun setModelForProvider(providerId: FreeApiProviderId, modelId: String) {
        val spec = FreeApiCatalog.getSpec(providerId)
        val validation = runCatching {
            EndpointSecurityValidator.validateModelId(modelId, spec.protocol)
        }
        if (validation.isFailure) {
            _geminiTestState.value = GeminiSetupTestState(
                isTesting = false,
                message = validation.exceptionOrNull()?.localizedMessage ?: "모델 ID 형식을 확인해 주세요.",
                isSuccess = false
            )
            return
        }
        viewModelScope.launch {
            preferences.setModelForProvider(providerId, validation.getOrThrow())
            _geminiTestState.value = GeminiSetupTestState()
        }
    }

    fun saveExternalProviderConfig(
        providerId: FreeApiProviderId,
        rawKey: String,
        modelId: String,
        customEndpointUrl: String = ""
    ) {
        val spec = FreeApiCatalog.getSpec(providerId)
        val trimmedKey = rawKey.trim()
        val trimmedModel = modelId.trim().ifEmpty { spec.defaultModel }
        val trimmedEndpoint = customEndpointUrl.trim()

        val validatedModel = runCatching {
            EndpointSecurityValidator.validateModelId(trimmedModel, spec.protocol)
        }.getOrElse { err ->
            _geminiTestState.value = GeminiSetupTestState(
                isTesting = false,
                message = err.localizedMessage ?: "모델 ID 형식이 올바르지 않습니다.",
                isSuccess = false
            )
            return
        }

        val normalizedEndpoint = if (providerId == FreeApiProviderId.CUSTOM_OPENAI) {
            runCatching {
                EndpointSecurityValidator.validateAndNormalizeChatEndpoint(trimmedEndpoint)
            }.getOrElse { err ->
                _geminiTestState.value = GeminiSetupTestState(
                    isTesting = false,
                    message = err.localizedMessage ?: "HTTPS 엔드포인트 주소를 확인해 주세요.",
                    isSuccess = false
                )
                return
            }
        } else {
            ""
        }

        viewModelScope.launch {
            runCatching {
                if (providerId == FreeApiProviderId.CUSTOM_OPENAI) {
                    preferences.setCustomOpenAiEndpoint(normalizedEndpoint)
                }
                if (trimmedKey.isNotEmpty()) {
                    preferences.saveProviderApiKey(
                        providerId = providerId,
                        rawApiKey = trimmedKey,
                        modelId = validatedModel,
                        customEndpointUrl = if (providerId == FreeApiProviderId.CUSTOM_OPENAI) normalizedEndpoint else null
                    )
                } else {
                    preferences.setExternalProvider(providerId)
                    preferences.setModelForProvider(providerId, validatedModel)
                }
            }.onSuccess {
                val msg = if (trimmedKey.isNotEmpty()) {
                    "${spec.shortName} API 키가 기기 내 Android Keystore AES-256-GCM으로 암호화 저장되었습니다."
                } else {
                    "${spec.shortName} 설정(${validatedModel})이 저장되었습니다."
                }
                _geminiTestState.value = GeminiSetupTestState(
                    isTesting = false,
                    message = msg,
                    isSuccess = true
                )
                showMessage(msg)
            }.onFailure { err ->
                Log.e(TAG, "Failed to save encrypted API key", err)
                _geminiTestState.value = GeminiSetupTestState(
                    isTesting = false,
                    message = err.localizedMessage ?: "API 설정 저장에 실패했습니다.",
                    isSuccess = false
                )
            }
        }
    }

    fun clearExternalProviderKey(providerId: FreeApiProviderId) {
        val spec = FreeApiCatalog.getSpec(providerId)
        viewModelScope.launch {
            preferences.clearProviderApiKey(providerId)
            _geminiTestState.value = GeminiSetupTestState(
                isTesting = false,
                message = "저장된 ${spec.shortName} API 키를 기기에서 삭제했습니다.",
                isSuccess = true
            )
            showMessage("${spec.shortName} API 키가 삭제되었습니다.")
        }
    }

    fun testExternalProviderConnection(
        providerId: FreeApiProviderId,
        draftKey: String,
        modelId: String,
        customEndpointUrl: String = ""
    ) {
        val spec = FreeApiCatalog.getSpec(providerId)
        if (!networkMonitor.isOnlineNow()) {
            _geminiTestState.value = GeminiSetupTestState(
                isTesting = false,
                message = "오프라인 상태입니다. 네트워크 연결 후 테스트해 주세요.",
                isSuccess = false
            )
            return
        }
        viewModelScope.launch {
            _geminiTestState.value = GeminiSetupTestState(
                isTesting = true,
                message = "${spec.shortName} 연결 확인 중…"
            )
            val keyToUse = draftKey.trim().ifEmpty {
                preferences.getDecryptedProviderApiKey(providerId).orEmpty()
            }
            if (keyToUse.isEmpty()) {
                _geminiTestState.value = GeminiSetupTestState(
                    isTesting = false,
                    message = "먼저 ${spec.shortName} 무료 API 키를 입력하거나 저장해 주세요.",
                    isSuccess = false
                )
                return@launch
            }
            val effectiveEndpoint = if (providerId == FreeApiProviderId.CUSTOM_OPENAI) {
                customEndpointUrl.trim().ifEmpty { settings.value.customOpenAiEndpoint }
            } else {
                spec.baseEndpointUrl
            }
            val result = hybridSummarizer.testExternalProvider(
                providerId = providerId,
                apiKey = keyToUse,
                modelName = modelId.trim().ifEmpty { spec.defaultModel },
                customEndpointUrl = effectiveEndpoint
            )
            result.onSuccess { msg ->
                _geminiTestState.value = GeminiSetupTestState(
                    isTesting = false,
                    message = msg,
                    isSuccess = true
                )
            }.onFailure { err ->
                _geminiTestState.value = GeminiSetupTestState(
                    isTesting = false,
                    message = err.localizedMessage ?: "연결 테스트에 실패했습니다.",
                    isSuccess = false
                )
            }
        }
    }

    fun scanFreeApiProviders() {
        if (!networkMonitor.isOnlineNow()) {
            _freeApiDiscoveryState.update {
                it.copy(
                    isScanningProviders = false,
                    statusMessage = "오프라인 상태입니다. 네트워크에 연결된 뒤 무료 API를 탐색해 주세요.",
                    isError = true
                )
            }
            return
        }
        viewModelScope.launch {
            _freeApiDiscoveryState.update {
                it.copy(
                    isScanningProviders = true,
                    statusMessage = "사용 가능한 무료 LLM API 서버와 $0 모델을 탐색하는 중…",
                    isError = false
                )
            }
            val results = freeApiDiscoveryService.scanFreeProviders()
            val reachableCount = results.count { it.isReachable }
            val openRouterCount = results
                .firstOrNull { it.providerId == FreeApiProviderId.OPENROUTER_FREE }
                ?.liveFreeModelCount
            val summary = buildString {
                append("무료 API 제공자 ${reachableCount}/${results.size}곳 연결 가능")
                if (openRouterCount != null && openRouterCount > 0) {
                    append(" · OpenRouter 실시간 $0 모델 ${openRouterCount}개 발견")
                }
            }
            _freeApiDiscoveryState.update {
                it.copy(
                    isScanningProviders = false,
                    scanItems = results,
                    statusMessage = summary,
                    isError = reachableCount == 0
                )
            }
        }
    }

    fun discoverModelsForProvider(
        providerId: FreeApiProviderId,
        draftKey: String = "",
        customEndpointUrl: String = ""
    ) {
        val spec = FreeApiCatalog.getSpec(providerId)
        if (!networkMonitor.isOnlineNow()) {
            _freeApiDiscoveryState.update {
                it.copy(
                    isLoadingModels = false,
                    statusMessage = "오프라인 상태입니다. 네트워크 연결 후 모델을 탐색해 주세요.",
                    isError = true
                )
            }
            return
        }
        viewModelScope.launch {
            _freeApiDiscoveryState.update {
                it.copy(
                    isLoadingModels = true,
                    discoveredModelsForProvider = providerId,
                    statusMessage = "${spec.shortName} 무료 모델을 실시간 조회 중…",
                    isError = false
                )
            }
            val keyToUse = draftKey.trim().ifEmpty {
                preferences.getDecryptedProviderApiKey(providerId).orEmpty()
            }
            val effectiveEndpoint = if (providerId == FreeApiProviderId.CUSTOM_OPENAI) {
                customEndpointUrl.trim().ifEmpty { settings.value.customOpenAiEndpoint }
            } else {
                ""
            }
            val result = freeApiDiscoveryService.discoverFreeModels(
                providerId = providerId,
                apiKey = keyToUse.ifEmpty { null },
                customEndpointUrl = effectiveEndpoint
            )
            result.onSuccess { models ->
                val isLive = models.any { it.isLiveDiscovered }
                val msg = when {
                    models.isEmpty() -> "조회된 모델이 없습니다. 모델 ID를 직접 입력해 주세요."
                    isLive -> "${spec.shortName}에서 사용 가능한 모델 ${models.size}개를 실시간으로 찾았습니다. 아래에서 눌러 바로 선택하세요."
                    else -> "${spec.shortName} 추천 무료 모델 ${models.size}개입니다. 무료 키를 입력하고 다시 조회하면 계정에서 사용 가능한 최신 목록을 실시간으로 불러옵니다."
                }
                _freeApiDiscoveryState.update {
                    it.copy(
                        isLoadingModels = false,
                        discoveredModelsForProvider = providerId,
                        discoveredModels = models,
                        statusMessage = msg,
                        isError = false
                    )
                }
            }.onFailure { err ->
                _freeApiDiscoveryState.update {
                    it.copy(
                        isLoadingModels = false,
                        discoveredModelsForProvider = providerId,
                        statusMessage = err.localizedMessage ?: "무료 모델 조회에 실패했습니다.",
                        isError = true
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        liveRecorder?.stopAndExtractPcmBytes()
        MeetingRecordingService.stop(getApplication())
    }
}

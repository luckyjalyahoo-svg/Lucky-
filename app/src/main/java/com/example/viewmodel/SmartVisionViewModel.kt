package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.VisionAiService
import com.example.data.ImageStorageHelper
import com.example.data.PreferencesManager
import com.example.data.ScanRepository
import com.example.model.AppLanguage
import com.example.model.FollowUpMessage
import com.example.model.LiveDetection
import com.example.model.ScanAnalysisState
import com.example.model.ScanRecord
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SmartVisionVM"
private const val STOP_TIMEOUT_MS = 5000L

class SmartVisionViewModel(
    private val repository: ScanRepository,
    private val aiService: VisionAiService,
    private val preferences: PreferencesManager,
    private val currentUserId: String
) : ViewModel() {

    private val _language = MutableStateFlow(preferences.getLanguage())
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _autoScanEnabled = MutableStateFlow(preferences.getAutoScanEnabled())
    val autoScanEnabled: StateFlow<Boolean> = _autoScanEnabled.asStateFlow()

    private val _speechRate = MutableStateFlow(preferences.getSpeechRate())
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _analysisState = MutableStateFlow<ScanAnalysisState>(ScanAnalysisState.Idle)
    val analysisState: StateFlow<ScanAnalysisState> = _analysisState.asStateFlow()

    private val _liveDetection = MutableStateFlow<LiveDetection?>(null)
    val liveDetection: StateFlow<LiveDetection?> = _liveDetection.asStateFlow()

    private val _isLiveDetecting = MutableStateFlow(false)
    val isLiveDetecting: StateFlow<Boolean> = _isLiveDetecting.asStateFlow()

    private val _selectedScan = MutableStateFlow<ScanRecord?>(null)
    val selectedScan: StateFlow<ScanRecord?> = _selectedScan.asStateFlow()

    private val _messages = MutableStateFlow<List<FollowUpMessage>>(emptyList())
    val messages: StateFlow<List<FollowUpMessage>> = _messages.asStateFlow()

    private val _streamingAnswer = MutableStateFlow<String?>(null)
    val streamingAnswer: StateFlow<String?> = _streamingAnswer.asStateFlow()

    private val _isAskingFollowUp = MutableStateFlow(false)
    val isAskingFollowUp: StateFlow<Boolean> = _isAskingFollowUp.asStateFlow()

    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private var messagesJob: Job? = null
    private var liveDetectJob: Job? = null
    private var lastLiveDetectMs: Long = 0L

    val scansState: StateFlow<UiState<List<ScanRecord>>> =
        repository.observeScans(currentUserId)
            .map<List<ScanRecord>, UiState<List<ScanRecord>>> { list ->
                // Keep currently selected scan synchronized with live Firestore updates (pin/translation)
                val currentSel = _selectedScan.value
                if (currentSel != null && currentSel.id.isNotBlank()) {
                    list.firstOrNull { it.id == currentSel.id }?.let { latest ->
                        _selectedScan.value = latest
                    }
                }
                UiState.Success(list)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing scans", root)
                emit(UiState.Error(root.message ?: "Failed to load scan history."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    fun setLanguage(newLanguage: AppLanguage) {
        _language.value = newLanguage
        preferences.setLanguage(newLanguage)
        _liveDetection.value = null
    }

    fun toggleLanguage() {
        val next = if (_language.value == AppLanguage.ENGLISH) AppLanguage.HINDI else AppLanguage.ENGLISH
        setLanguage(next)
    }

    fun setAutoScanEnabled(enabled: Boolean) {
        _autoScanEnabled.value = enabled
        preferences.setAutoScanEnabled(enabled)
        if (!enabled) {
            liveDetectJob?.cancel()
            _isLiveDetecting.value = false
            _liveDetection.value = null
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.5f)
        _speechRate.value = clamped
        preferences.setSpeechRate(clamped)
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun clearAnalysisError() {
        if (_analysisState.value is ScanAnalysisState.Error) {
            _analysisState.value = ScanAnalysisState.Idle
        }
    }

    fun openScan(scan: ScanRecord) {
        _selectedScan.value = scan
        _streamingAnswer.value = null
        messagesJob?.cancel()
        if (scan.id.isNotBlank()) {
            messagesJob = viewModelScope.launch {
                repository.observeMessages(currentUserId, scan.id)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Failed to observe follow-up messages", firestoreError ?: error)
                    }
                    .collect { list ->
                        _messages.value = list
                    }
            }
        } else {
            _messages.value = emptyList()
        }
    }

    fun closeScanDetail() {
        messagesJob?.cancel()
        messagesJob = null
        _selectedScan.value = null
        _messages.value = emptyList()
        _streamingAnswer.value = null
    }

    fun onLiveFrameAvailable(bitmap: Bitmap) {
        if (!_autoScanEnabled.value || _analysisState.value is ScanAnalysisState.Analyzing) {
            bitmap.recycle()
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastLiveDetectMs < 4500L || _isLiveDetecting.value) {
            bitmap.recycle()
            return
        }
        lastLiveDetectMs = now
        _isLiveDetecting.value = true
        liveDetectJob = viewModelScope.launch {
            try {
                val scaled = ImageStorageHelper.scaleDown(bitmap, 640)
                val detection = aiService.quickDetectFrame(scaled, _language.value)
                if (scaled !== bitmap) scaled.recycle()
                if (detection != null && _autoScanEnabled.value) {
                    _liveDetection.value = detection
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Live frame detection error", e)
            } finally {
                bitmap.recycle()
                _isLiveDetecting.value = false
            }
        }
    }

    fun analyzeAndSaveBitmap(
        appContext: Context,
        bitmap: Bitmap,
        hintName: String? = null,
        onComplete: (ScanRecord) -> Unit
    ) {
        if (_analysisState.value is ScanAnalysisState.Analyzing) return
        liveDetectJob?.cancel()
        _isLiveDetecting.value = false

        val activeLang = _language.value
        _analysisState.value = ScanAnalysisState.Analyzing(
            if (activeLang == AppLanguage.HINDI) "वस्तु की पहचान हो रही है…" else "Identifying subject…"
        )

        viewModelScope.launch {
            try {
                val scaled = ImageStorageHelper.scaleDown(bitmap, 1024)
                val scanId = repository.newScanId(currentUserId)

                _analysisState.value = ScanAnalysisState.Analyzing(
                    if (activeLang == AppLanguage.HINDI) "विज्ञान, तकनीक और इतिहास विश्लेषण…" else "Generating science, tech & history report…"
                )
                val aiRecord = aiService.analyzeImageDetailed(
                    bitmap = scaled,
                    language = activeLang,
                    hintObjectName = hintName
                )

                val thumbPath = ImageStorageHelper.saveThumbnail(appContext, scanId, scaled)
                val toSave = aiRecord.copy(localImagePath = thumbPath)

                val saveResult = repository.saveScan(scanId, toSave)
                val finalRecord = saveResult.getOrElse { err ->
                    _bannerMessage.value = "Analyzed locally, cloud save failed: ${err.localizedMessage}"
                    toSave.copy(id = "")
                }

                _analysisState.value = ScanAnalysisState.Idle
                openScan(finalRecord)
                onComplete(finalRecord)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Scan analysis timed out", e)
                _analysisState.value = ScanAnalysisState.Error(
                    if (activeLang == AppLanguage.HINDI) {
                        "विश्लेषण का समय समाप्त हो गया। कृपया पुनः प्रयास करें।"
                    } else {
                        "Analysis timed out. Please check your connection and try again."
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scan analysis failed", e)
                _analysisState.value = ScanAnalysisState.Error(
                    e.localizedMessage ?: "Could not analyze this image. Please try again."
                )
            }
        }
    }

    fun togglePin(scan: ScanRecord) {
        if (scan.id.isBlank()) return
        val newPinned = !scan.pinned
        viewModelScope.launch {
            val result = repository.togglePin(scan.id, newPinned)
            result.onSuccess {
                if (_selectedScan.value?.id == scan.id) {
                    _selectedScan.value = _selectedScan.value?.copy(pinned = newPinned)
                }
                _bannerMessage.value = if (newPinned) {
                    if (_language.value == AppLanguage.HINDI) "स्कैन पिन किया गया" else "Saved to Pinned"
                } else {
                    if (_language.value == AppLanguage.HINDI) "पिन हटाया गया" else "Removed from Pinned"
                }
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Could not update pin status."
            }
        }
    }

    fun deleteScan(scan: ScanRecord, onDeleted: () -> Unit = {}) {
        if (scan.id.isBlank()) return
        viewModelScope.launch {
            val result = repository.deleteScan(scan.id, scan.localImagePath)
            result.onSuccess {
                if (_selectedScan.value?.id == scan.id) {
                    closeScanDetail()
                }
                _bannerMessage.value = if (_language.value == AppLanguage.HINDI) {
                    "स्कैन हटाया गया"
                } else {
                    "Scan deleted"
                }
                onDeleted()
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Could not delete scan."
            }
        }
    }

    fun translateSelectedScan(targetLanguage: AppLanguage) {
        val current = _selectedScan.value ?: return
        if (_isTranslating.value || current.appLanguage == targetLanguage) return
        _isTranslating.value = true
        viewModelScope.launch {
            try {
                val translated = aiService.translateScanRecord(current, targetLanguage)
                _selectedScan.value = translated
                _language.value = targetLanguage
                preferences.setLanguage(targetLanguage)
                if (current.id.isNotBlank()) {
                    repository.updateExplanation(current.id, translated)
                }
            } catch (e: TimeoutCancellationException) {
                _bannerMessage.value = "Translation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Translation failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Could not translate scan."
            } finally {
                _isTranslating.value = false
            }
        }
    }

    fun askFollowUp(questionText: String) {
        val scan = _selectedScan.value ?: return
        val trimmed = questionText.trim()
        if (trimmed.isEmpty() || _isAskingFollowUp.value) return

        val activeLang = scan.appLanguage
        val priorHistory = _messages.value

        _isAskingFollowUp.value = true
        _streamingAnswer.value = ""

        viewModelScope.launch {
            try {
                if (scan.id.isNotBlank()) {
                    repository.addMessage(scan.id, "user", trimmed, activeLang.code)
                } else {
                    _messages.value = _messages.value + FollowUpMessage(
                        role = "user",
                        text = trimmed,
                        language = activeLang.code
                    )
                }

                val answer = aiService.askFollowUpStreaming(
                    scan = scan,
                    history = priorHistory,
                    question = trimmed,
                    language = activeLang,
                    onPartialText = { partial ->
                        _streamingAnswer.value = partial
                    }
                )

                _streamingAnswer.value = null
                if (scan.id.isNotBlank()) {
                    repository.addMessage(scan.id, "model", answer, activeLang.code)
                } else {
                    _messages.value = _messages.value + FollowUpMessage(
                        role = "model",
                        text = answer,
                        language = activeLang.code
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Follow-up question timed out", e)
                _streamingAnswer.value = null
                _bannerMessage.value = "AI answer timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Follow-up question failed", e)
                _streamingAnswer.value = null
                _bannerMessage.value = e.localizedMessage ?: "Failed to answer question."
            } finally {
                _isAskingFollowUp.value = false
            }
        }
    }
}

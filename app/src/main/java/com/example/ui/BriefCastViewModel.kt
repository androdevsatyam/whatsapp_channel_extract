package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.CaptureCoordinator
import com.example.accessibility.SystemPermissionHelper
import com.example.data.BriefCastDatabase
import com.example.data.DigestEntity
import com.example.data.DigestRepository
import com.example.data.SettingsRepository
import com.example.model.CaptureSettings
import com.example.model.CaptureState
import com.example.overlay.FloatingTrackballService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionReadiness(
    val canDrawOverlays: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isOverlayActive: Boolean = false
) {
    val isFullyReady: Boolean get() = canDrawOverlays && isAccessibilityEnabled
}

class BriefCastViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val digestRepository = DigestRepository(
        BriefCastDatabase.getInstance(appContext).digestDao()
    )
    private val settingsRepository = SettingsRepository(appContext)
    private val digestProcessor = com.example.pdf.BroadcastDigestProcessor(appContext)

    private val _retryingDigestId = MutableStateFlow<Long?>(null)
    val retryingDigestId: StateFlow<Long?> = _retryingDigestId.asStateFlow()

    private val _retryErrorMessage = MutableStateFlow<String?>(null)
    val retryErrorMessage: StateFlow<String?> = _retryErrorMessage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _canDrawOverlays = MutableStateFlow(SystemPermissionHelper.canDrawOverlays(appContext))
    private val _accessibilitySettingsEnabled = MutableStateFlow(
        SystemPermissionHelper.isAccessibilityServiceEnabled(appContext)
    )

    val captureState: StateFlow<CaptureState> = CaptureCoordinator.captureState

    val readiness: StateFlow<PermissionReadiness> = combine(
        _canDrawOverlays,
        _accessibilitySettingsEnabled,
        CaptureCoordinator.isAccessibilityConnected,
        CaptureCoordinator.isOverlayActive
    ) { overlayPerm, settingsA11y, connectedA11y, overlayActive ->
        PermissionReadiness(
            canDrawOverlays = overlayPerm,
            isAccessibilityEnabled = settingsA11y || connectedA11y,
            isOverlayActive = overlayActive
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PermissionReadiness(
            canDrawOverlays = SystemPermissionHelper.canDrawOverlays(appContext),
            isAccessibilityEnabled = SystemPermissionHelper.isAccessibilityServiceEnabled(appContext),
            isOverlayActive = CaptureCoordinator.isOverlayActive.value
        )
    )

    val allDigests: StateFlow<List<DigestEntity>> = digestRepository.allDigests
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val filteredDigests: StateFlow<List<DigestEntity>> = combine(
        allDigests,
        _searchQuery
    ) { list, query ->
        val q = query.trim().lowercase()
        if (q.isBlank()) {
            list
        } else {
            list.filter { item ->
                item.digestTitle.lowercase().contains(q) ||
                    item.channelTitle.lowercase().contains(q) ||
                    item.executiveSummary.lowercase().contains(q) ||
                    item.attachmentsJson.lowercase().contains(q)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val settings: StateFlow<CaptureSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CaptureSettings()
        )

    fun observeDigest(id: Long): Flow<DigestEntity?> = digestRepository.observeDigest(id)

    fun refreshPermissions() {
        _canDrawOverlays.value = SystemPermissionHelper.canDrawOverlays(appContext)
        _accessibilitySettingsEnabled.value = SystemPermissionHelper.isAccessibilityServiceEnabled(appContext)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleFloatingTrackball(enable: Boolean): Boolean {
        refreshPermissions()
        if (enable) {
            if (!_canDrawOverlays.value) {
                return false
            }
            FloatingTrackballService.start(appContext)
            return true
        } else {
            FloatingTrackballService.stop(appContext)
            return true
        }
    }

    fun stopScrollingAndBuildPdf() {
        CaptureCoordinator.stopScrollingAndGeneratePdf()
    }

    fun cancelActiveCapture() {
        CaptureCoordinator.cancelActiveCapture()
    }

    fun resetCaptureState() {
        CaptureCoordinator.resetToIdle()
    }

    fun deleteDigest(digest: DigestEntity) {
        viewModelScope.launch {
            digestRepository.deleteDigest(digest)
        }
    }

    fun retryAiSummary(digest: DigestEntity) {
        if (_retryingDigestId.value != null) return
        viewModelScope.launch {
            _retryingDigestId.value = digest.id
            _retryErrorMessage.value = null
            val result = digestProcessor.retryAiSummarization(digest)
            result.onFailure { err ->
                _retryErrorMessage.value = err.localizedMessage ?: "AI summarization failed."
            }
            _retryingDigestId.value = null
        }
    }

    fun updateScrollDelay(delayMs: Long) {
        viewModelScope.launch { settingsRepository.updateScrollDelay(delayMs) }
    }

    fun updateMaxScrollSteps(steps: Int) {
        viewModelScope.launch { settingsRepository.updateMaxScrollSteps(steps) }
    }

    fun updateIncludeRawTranscript(include: Boolean) {
        viewModelScope.launch { settingsRepository.updateIncludeRawTranscript(include) }
    }

    fun updateSaveCopyToDownloads(save: Boolean) {
        viewModelScope.launch { settingsRepository.updateSaveCopyToDownloads(save) }
    }

    fun updateTrackballOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepository.updateTrackballOpacity(opacity) }
    }
}

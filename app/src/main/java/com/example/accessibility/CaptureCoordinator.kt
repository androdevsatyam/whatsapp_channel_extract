package com.example.accessibility

import com.example.model.CaptureState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface CaptureCommandTarget {
    fun beginCapture(autoScrollToTop: Boolean)
    fun stopScrollAndGenerateNow()
    fun cancelCapture()
}

object CaptureCoordinator {

    private val _captureState = MutableStateFlow<CaptureState>(CaptureState.Idle)
    val captureState: StateFlow<CaptureState> = _captureState.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _isOverlayActive = MutableStateFlow(false)
    val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

    @Volatile
    private var commandTarget: CaptureCommandTarget? = null

    fun attachAccessibilityService(target: CaptureCommandTarget) {
        commandTarget = target
        _isAccessibilityConnected.value = true
    }

    fun detachAccessibilityService(target: CaptureCommandTarget) {
        if (commandTarget === target) {
            commandTarget = null
        }
        _isAccessibilityConnected.value = false
    }

    fun setOverlayActive(active: Boolean) {
        _isOverlayActive.value = active
    }

    fun updateState(state: CaptureState) {
        _captureState.value = state
    }

    fun resetToIdle() {
        _captureState.value = CaptureState.Idle
    }

    fun triggerAutoScrollExtract(): Boolean {
        val target = commandTarget
        if (target == null) {
            _captureState.value = CaptureState.Error(
                "Accessibility service is not enabled yet. Enable BriefCast Screen Extractor in Android Accessibility Settings to capture and scroll."
            )
            return false
        }
        target.beginCapture(autoScrollToTop = true)
        return true
    }

    fun triggerSingleScreenExtract(): Boolean {
        val target = commandTarget
        if (target == null) {
            _captureState.value = CaptureState.Error(
                "Accessibility service is not enabled yet. Enable BriefCast Screen Extractor first."
            )
            return false
        }
        target.beginCapture(autoScrollToTop = false)
        return true
    }

    fun stopScrollingAndGeneratePdf() {
        commandTarget?.stopScrollAndGenerateNow()
    }

    fun cancelActiveCapture() {
        commandTarget?.cancelCapture()
        _captureState.value = CaptureState.Idle
    }
}

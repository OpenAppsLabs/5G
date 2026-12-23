package com.openappslabs.fiveg.shizuku

import android.os.SystemClock
import android.telephony.ServiceState
import com.openappslabs.fiveg.data.model.LiveNetworkStatus
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.data.model.SimNetworkConfig
import com.openappslabs.fiveg.data.model.TargetSim
import com.openappslabs.fiveg.data.model.UserPreferences
import com.openappslabs.fiveg.data.preferences.AppPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class SafetyRecoveryController(
    private val scope: CoroutineScope,
    private val shizukuManager: ShizukuManager,
    private val preferencesRepository: AppPreferencesRepository,
    private val onActiveModeUpdated: (NetworkMode) -> Unit,
    private val onLiveStatusUpdated: (LiveNetworkStatus?) -> Unit,
    private val onMessage: (String) -> Unit,
) {
    private val _safetyBannerText = MutableStateFlow<String?>(null)
    val safetyBannerText: StateFlow<String?> = _safetyBannerText.asStateFlow()

    private var safetyJob: Job? = null
    private var previousModeForRevert: NetworkMode? = null
    private var previousSubIdForRevert: Int = -1
    private var revertSlotIndex: Int = 0
    private var defaultFallbackForRevert: NetworkMode = NetworkMode.PREFERRED_5G
    private var remoteWatchdogArmed = false

    val isActive: Boolean
        get() = safetyJob?.isActive == true

    fun startVerification(
        subId: Int,
        slotIndex: Int,
        otherCycleMode: NetworkMode,
        revertMode: NetworkMode,
        defaultFallback: NetworkMode,
        targetMode: NetworkMode,
    ) {
        clearLocalState()
        val nextTryMode = if (otherCycleMode != targetMode) otherCycleMode else defaultFallback
        previousModeForRevert = if (revertMode != targetMode) revertMode else nextTryMode
        previousSubIdForRevert = subId
        revertSlotIndex = slotIndex
        defaultFallbackForRevert = defaultFallback
        _safetyBannerText.value = "Verifying ${targetMode.label} (${UserPreferences.SAFETY_TIMEOUT_SECONDS}s)…"

        safetyJob = scope.launch {
            armRemoteWatchdog(
                subId = subId,
                nextTryBitmask = nextTryMode.bitmask,
                defaultFallbackBitmask = defaultFallback.bitmask,
                delayMs = (UserPreferences.SAFETY_TIMEOUT_SECONDS + REMOTE_WATCHDOG_GRACE_SECONDS) * 1000L,
            )

            when (
                val pollResult = pollUntilHealthyOrTimeout(
                    subId = subId,
                    totalSeconds = UserPreferences.SAFETY_TIMEOUT_SECONDS,
                    bannerPrefix = "Verifying ${targetMode.label}",
                    airplaneAbortMessage = "Airplane Mode on — verification skipped",
                    radioOffAbortMessage = "Radio off — verification paused",
                )
            ) {
                is PollResult.Healthy -> {
                    disarmRemoteWatchdog()
                    resetBannerAndState()
                    onLiveStatusUpdated(shizukuManager.getLiveStatus(subId))
                    onMessage("Signal OK · ${targetMode.label}")
                    safetyJob = null
                    return@launch
                }
                is PollResult.Aborted -> {
                    safetyJob = null
                    return@launch
                }
                is PollResult.TimedOut -> {
                    val finalState = if (pollResult.lastKnownState == -1) {
                        shizukuManager.getServiceState(subId)
                    } else {
                        pollResult.lastKnownState
                    }
                    if (finalState == ServiceState.STATE_IN_SERVICE) {
                        disarmRemoteWatchdog()
                        resetBannerAndState()
                        onLiveStatusUpdated(shizukuManager.getLiveStatus(subId))
                        onMessage("Signal OK · ${targetMode.label}")
                        safetyJob = null
                        return@launch
                    }
                    if (finalState == ServiceState.STATE_POWER_OFF || finalState == -1) {
                        disarmRemoteWatchdog()
                        resetBannerAndState()
                        safetyJob = null
                        return@launch
                    }
                }
            }

            recoverFromNoService(
                subId = subId,
                failedModeLabel = targetMode.label,
                nextTryMode = nextTryMode,
                defaultFallback = defaultFallback,
            )
            safetyJob = null
        }
    }

    fun startLaunchNoServiceRecovery(
        subId: Int,
        slotIndex: Int,
        currentMode: NetworkMode?,
        simConfig: SimNetworkConfig,
    ) {
        if (currentMode == simConfig.defaultMode) return
        if (currentMode != null && currentMode == simConfig.keptMode) return
        clearLocalState()

        val (nextTryMode, failedLabel) = resolveRecoveryTarget(currentMode, simConfig)
        previousModeForRevert = nextTryMode
        previousSubIdForRevert = subId
        revertSlotIndex = slotIndex
        defaultFallbackForRevert = simConfig.defaultMode

        safetyJob = scope.launch {
            disarmRemoteWatchdog()
            recoverFromNoService(
                subId = subId,
                failedModeLabel = failedLabel,
                nextTryMode = nextTryMode,
                defaultFallback = simConfig.defaultMode,
            )
        }
    }

    fun scheduleDataSimHealthCheck(
        slotIndex: Int,
        isSwitching: () -> Boolean,
        resolveViewedSlot: () -> Int,
    ) {
        if (!preferencesRepository.preferences.value.safetyLockEnabled) return
        clearLocalState()

        val target = if (slotIndex == 1) TargetSim.SIM_2 else TargetSim.SIM_1
        safetyJob = scope.launch {
            delay(DATA_SWITCH_SETTLE_DELAY_MS)
            if (shizukuManager.status.value != ShizukuStatus.Ready ||
                isSwitching() ||
                shizukuManager.isAirplaneModeOn()
            ) {
                return@launch
            }

            val simInfo = shizukuManager.resolveSim(target) ?: return@launch
            val resolvedSlot = if (simInfo.slotIndex in 0..1) simInfo.slotIndex else slotIndex
            val isViewedSlot = resolvedSlot == resolveViewedSlot()
            val serviceState = shizukuManager.getServiceState(simInfo.subId)
            if (!isNoService(serviceState)) {
                if (isViewedSlot) {
                    onLiveStatusUpdated(shizukuManager.getLiveStatus(simInfo.subId))
                }
                return@launch
            }

            val simConfig = preferencesRepository.preferences.value.configForSlot(resolvedSlot)
            val currentMode = shizukuManager.getCurrentNetworkMode(simInfo.subId)
            if (currentMode != null && isViewedSlot) {
                onActiveModeUpdated(currentMode)
            }
            if (currentMode == simConfig.defaultMode) return@launch
            if (currentMode != null && currentMode == simConfig.keptMode) return@launch

            val (nextTryMode, failedLabel) = resolveRecoveryTarget(currentMode, simConfig)
            previousModeForRevert = nextTryMode
            previousSubIdForRevert = simInfo.subId
            revertSlotIndex = resolvedSlot
            defaultFallbackForRevert = simConfig.defaultMode

            recoverFromNoService(
                subId = simInfo.subId,
                failedModeLabel = failedLabel,
                nextTryMode = nextTryMode,
                defaultFallback = simConfig.defaultMode,
                updateActiveUi = isViewedSlot,
            )
        }
    }

    fun keepCurrent(slotIndex: Int, currentMode: NetworkMode?) {
        val hadWatchdog = remoteWatchdogArmed
        remoteWatchdogArmed = false
        clearLocalState()
        if (currentMode != null) {
            preferencesRepository.setKeptMode(slotIndex, currentMode)
            onMessage("Locked on ${currentMode.label}")
        }
        if (hadWatchdog) {
            scope.launch { shizukuManager.cancelSafetyFallback() }
        }
    }

    fun revertNow() {
        val revertTarget = previousModeForRevert ?: defaultFallbackForRevert
        val subId = previousSubIdForRevert
        val slot = revertSlotIndex
        val hadWatchdog = remoteWatchdogArmed
        remoteWatchdogArmed = false
        clearLocalState()
        preferencesRepository.setKeptMode(slot, null)
        if (subId <= 0) {
            if (hadWatchdog) scope.launch { shizukuManager.cancelSafetyFallback() }
            return
        }

        scope.launch {
            if (hadWatchdog) shizukuManager.cancelSafetyFallback()
            val ok = applyWithRetry(subId, revertTarget)
            if (ok) {
                delay(150L)
                onActiveModeUpdated(shizukuManager.getCurrentNetworkMode(subId) ?: revertTarget)
                onLiveStatusUpdated(shizukuManager.getLiveStatus(subId))
                onMessage("Reverted to ${revertTarget.label}")
            } else {
                onMessage("Could not revert to ${revertTarget.label}")
            }
        }
    }

    fun cancel() {
        val hadWatchdog = remoteWatchdogArmed
        remoteWatchdogArmed = false
        clearLocalState()
        if (hadWatchdog) {
            scope.launch { shizukuManager.cancelSafetyFallback() }
        }
    }

    private fun clearLocalState() {
        safetyJob?.cancel()
        safetyJob = null
        resetBannerAndState()
    }

    private fun resetBannerAndState() {
        _safetyBannerText.value = null
        previousModeForRevert = null
        previousSubIdForRevert = -1
    }

    private suspend fun armRemoteWatchdog(
        subId: Int,
        nextTryBitmask: Long,
        defaultFallbackBitmask: Long,
        delayMs: Long,
    ) {
        remoteWatchdogArmed = true
        shizukuManager.scheduleSafetyFallback(
            subId = subId,
            nextTryBitmask = nextTryBitmask,
            defaultFallbackBitmask = defaultFallbackBitmask,
            delayMs = delayMs,
        )
    }

    private suspend fun disarmRemoteWatchdog() {
        if (!remoteWatchdogArmed) return
        remoteWatchdogArmed = false
        shizukuManager.cancelSafetyFallback()
    }

    private fun resolveRecoveryTarget(
        currentMode: NetworkMode?,
        simConfig: SimNetworkConfig,
    ): Pair<NetworkMode, String> {
        val rawNext = when (currentMode) {
            simConfig.cycleModeA -> simConfig.cycleModeB
            simConfig.cycleModeB -> simConfig.cycleModeA
            else -> simConfig.defaultMode
        }
        val nextTryMode = if (rawNext != currentMode) rawNext else simConfig.defaultMode
        val failedLabel = currentMode?.label ?: "Current mode"
        return nextTryMode to failedLabel
    }

    private suspend fun recoverFromNoService(
        subId: Int,
        failedModeLabel: String,
        nextTryMode: NetworkMode,
        defaultFallback: NetworkMode,
        updateActiveUi: Boolean = true,
    ) {
        val triedSecondDistinctMode = nextTryMode != defaultFallback
        if (triedSecondDistinctMode) {
            previousModeForRevert = defaultFallback
            armRemoteWatchdog(
                subId = subId,
                nextTryBitmask = -1L,
                defaultFallbackBitmask = defaultFallback.bitmask,
                delayMs = (SECOND_MODE_VERIFY_SECONDS + REMOTE_WATCHDOG_GRACE_SECONDS) * 1000L,
            )

            val triedSecond = applyWithRetry(subId, nextTryMode)
            if (triedSecond) {
                delay(200L)
                if (updateActiveUi) {
                    onActiveModeUpdated(shizukuManager.getCurrentNetworkMode(subId) ?: nextTryMode)
                    onLiveStatusUpdated(shizukuManager.getLiveStatus(subId))
                }
            }

            when (
                val pollResult = pollUntilHealthyOrTimeout(
                    subId = subId,
                    totalSeconds = SECOND_MODE_VERIFY_SECONDS,
                    bannerPrefix = "Trying ${nextTryMode.label}",
                )
            ) {
                is PollResult.Healthy -> {
                    disarmRemoteWatchdog()
                    resetBannerAndState()
                    if (updateActiveUi) {
                        onLiveStatusUpdated(shizukuManager.getLiveStatus(subId))
                    }
                    onMessage("$failedModeLabel failed — switched to ${nextTryMode.label}")
                    return
                }
                is PollResult.Aborted -> return
                is PollResult.TimedOut -> {
                    if (pollResult.lastKnownState == ServiceState.STATE_IN_SERVICE) {
                        disarmRemoteWatchdog()
                        resetBannerAndState()
                        if (updateActiveUi) {
                            onLiveStatusUpdated(shizukuManager.getLiveStatus(subId))
                        }
                        onMessage("$failedModeLabel failed — switched to ${nextTryMode.label}")
                        return
                    }
                }
            }
        }

        disarmRemoteWatchdog()
        val defaultApplied = applyWithRetry(subId, defaultFallback)
        if (defaultApplied) {
            delay(250L)
            if (updateActiveUi) {
                onActiveModeUpdated(shizukuManager.getCurrentNetworkMode(subId) ?: defaultFallback)
            }
        }
        resetBannerAndState()
        if (updateActiveUi) {
            onLiveStatusUpdated(shizukuManager.getLiveStatus(subId))
        }
        val msg = when {
            !defaultApplied -> "Signal lost — could not apply ${defaultFallback.label}"
            triedSecondDistinctMode -> "Both modes failed — setting default (${defaultFallback.label})"
            else -> "$failedModeLabel failed — reverted to ${defaultFallback.label}"
        }
        onMessage(msg)
    }

    private sealed interface PollResult {
        data object Healthy : PollResult
        data object Aborted : PollResult
        data class TimedOut(val lastKnownState: Int) : PollResult
    }

    private suspend fun pollUntilHealthyOrTimeout(
        subId: Int,
        totalSeconds: Int,
        bannerPrefix: String,
        airplaneAbortMessage: String? = null,
        radioOffAbortMessage: String? = null,
    ): PollResult {
        var consecutiveHealthy = 0
        var lastKnownState = -1
        var nextStepDelayMs = 1000L

        for (remaining in totalSeconds downTo 1) {
            _safetyBannerText.value = "$bannerPrefix (${remaining}s)…"
            delay(nextStepDelayMs)

            val checkStartMs = SystemClock.elapsedRealtime()
            if (shizukuManager.isAirplaneModeOn()) {
                disarmRemoteWatchdog()
                resetBannerAndState()
                if (airplaneAbortMessage != null) onMessage(airplaneAbortMessage)
                return PollResult.Aborted
            }

            val elapsedSeconds = totalSeconds - remaining + 1
            if (elapsedSeconds <= INITIAL_SETTLE_SECONDS) {
                nextStepDelayMs = 1000L
                continue
            }

            val state = shizukuManager.getServiceState(subId)
            if (state == ServiceState.STATE_POWER_OFF) {
                disarmRemoteWatchdog()
                resetBannerAndState()
                if (radioOffAbortMessage != null) onMessage(radioOffAbortMessage)
                return PollResult.Aborted
            }

            if (state == -1) {
                consecutiveHealthy = 0
            } else {
                lastKnownState = state
                if (state == ServiceState.STATE_IN_SERVICE) {
                    consecutiveHealthy++
                    if (consecutiveHealthy >= REQUIRED_HEALTHY_CHECKS) {
                        return PollResult.Healthy
                    }
                } else {
                    consecutiveHealthy = 0
                }
            }

            val checkDurationMs = SystemClock.elapsedRealtime() - checkStartMs
            nextStepDelayMs = (1000L - checkDurationMs).coerceIn(50L, 1000L)
        }

        return PollResult.TimedOut(lastKnownState = lastKnownState)
    }

    private suspend fun applyWithRetry(subId: Int, mode: NetworkMode): Boolean {
        if (shizukuManager.setNetworkMode(subId, mode)) return true
        delay(500L)
        return shizukuManager.setNetworkMode(subId, mode)
    }

    private fun isNoService(state: Int): Boolean =
        state == ServiceState.STATE_OUT_OF_SERVICE ||
            state == ServiceState.STATE_EMERGENCY_ONLY

    companion object {
        private const val INITIAL_SETTLE_SECONDS = 2
        private const val REQUIRED_HEALTHY_CHECKS = 2
        private const val SECOND_MODE_VERIFY_SECONDS = 8
        private const val REMOTE_WATCHDOG_GRACE_SECONDS = 8L
        private const val DATA_SWITCH_SETTLE_DELAY_MS = 1500L
    }
}

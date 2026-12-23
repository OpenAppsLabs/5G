package com.openappslabs.fiveg.shizuku

import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Immutable
import com.openappslabs.fiveg.data.model.AppControlMode
import com.openappslabs.fiveg.data.model.LiveNetworkStatus
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.data.model.ResolvedSim
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.data.model.TargetSim
import com.openappslabs.fiveg.data.model.UserPreferences
import com.openappslabs.fiveg.data.preferences.AppPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SimResolutionStatus {
    LOADING,
    READY,
    NO_SIM,
}

@Immutable
data class NetworkSessionState(
    val activeSimCount: Int = 1,
    val activeMode: NetworkMode? = null,
    val simSubtitle: String = "Auto",
    val liveStatus: LiveNetworkStatus? = null,
    val safetyBannerText: String? = null,
    val isSwitching: Boolean = false,
    val simResolutionStatus: SimResolutionStatus = SimResolutionStatus.LOADING,
    val dataSimSlotIndex: Int = 0,
    val sim1CarrierName: String = "",
    val sim2CarrierName: String = "",
    val isDataSimSwitching: Boolean = false,
)

class NetworkController(
    private val preferencesRepository: AppPreferencesRepository,
    private val shizukuManager: ShizukuManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val activeModeFlow = MutableStateFlow<NetworkMode?>(null)
    private val simSubtitleFlow = MutableStateFlow(
        initialSimSubtitle(preferencesRepository.preferences.value, shizukuManager.initialModemCount)
    )
    private val activeSimCountFlow = MutableStateFlow(shizukuManager.initialModemCount)
    private val liveStatusFlow = MutableStateFlow<LiveNetworkStatus?>(null)
    private val isSwitchingFlow = MutableStateFlow(false)
    private val simResolutionStatusFlow = MutableStateFlow(SimResolutionStatus.LOADING)
    private val dataSimStateFlow = MutableStateFlow(
        DataSimState(slotIndex = shizukuManager.readDefaultDataSlotFromApp())
    )

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var refreshJob: Job? = null
    private var liveStatusJob: Job? = null
    private var switchJob: Job? = null
    private var dataSimJob: Job? = null
    private var resolvedSubId: Int = -1
    private var resolvedSlotIndex: Int = -1
    private var didRunLaunchNetworkCheck = false

    private val safetyRecovery = SafetyRecoveryController(
        scope = scope,
        shizukuManager = shizukuManager,
        preferencesRepository = preferencesRepository,
        onActiveModeUpdated = { activeModeFlow.value = it },
        onLiveStatusUpdated = { liveStatusFlow.value = it },
        onMessage = { _messages.trySend(it) },
    )

    private data class DataSimState(
        val slotIndex: Int = 0,
        val sim1Carrier: String = "",
        val sim2Carrier: String = "",
        val isSwitching: Boolean = false,
    )

    private data class SimHeaderState(
        val activeMode: NetworkMode?,
        val simSubtitle: String,
        val activeSimCount: Int,
        val dataSim: DataSimState,
    )

    private data class SwitchStatusState(
        val liveStatus: LiveNetworkStatus?,
        val safetyBannerText: String?,
        val isSwitching: Boolean,
        val simResolutionStatus: SimResolutionStatus,
    )

    val sessionState: StateFlow<NetworkSessionState> = combine(
        combine(activeModeFlow, simSubtitleFlow, activeSimCountFlow, dataSimStateFlow) { mode, sub, count, dataSim ->
            SimHeaderState(mode, sub, count, dataSim)
        },
        combine(
            liveStatusFlow,
            safetyRecovery.safetyBannerText,
            isSwitchingFlow,
            simResolutionStatusFlow,
        ) { liveStat, banner, switching, simStatus ->
            SwitchStatusState(liveStat, banner, switching, simStatus)
        }
    ) { simData, statusData ->
        NetworkSessionState(
            activeSimCount = simData.activeSimCount,
            activeMode = simData.activeMode,
            simSubtitle = simData.simSubtitle,
            liveStatus = statusData.liveStatus,
            safetyBannerText = statusData.safetyBannerText,
            isSwitching = statusData.isSwitching,
            simResolutionStatus = statusData.simResolutionStatus,
            dataSimSlotIndex = simData.dataSim.slotIndex,
            sim1CarrierName = simData.dataSim.sim1Carrier,
            sim2CarrierName = simData.dataSim.sim2Carrier,
            isDataSimSwitching = simData.dataSim.isSwitching,
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = NetworkSessionState(
            activeSimCount = shizukuManager.initialModemCount,
            simSubtitle = initialSimSubtitle(preferencesRepository.preferences.value, shizukuManager.initialModemCount),
            dataSimSlotIndex = dataSimStateFlow.value.slotIndex,
        ),
    )

    init {
        refreshState()
        scope.launch {
            shizukuManager.airplaneMode.drop(1).collect { isOn ->
                if (isOn) {
                    safetyRecovery.cancel()
                    delay(400L)
                    refreshLiveStatus()
                } else {
                    delay(1500L)
                    refreshLiveStatus()
                }
            }
        }
    }

    fun refreshState() {
        val detectedSlot = shizukuManager.readDefaultDataSlotFromApp()
        dataSimStateFlow.update { it.copy(slotIndex = detectedSlot) }
        val prefs = preferencesRepository.preferences.value
        if (effectiveTargetSim(prefs.targetSim, activeSimCountFlow.value) == TargetSim.AUTO) {
            preferencesRepository.setLastAutoSlotIndex(detectedSlot)
        }

        val status = shizukuManager.refreshStatus()
        if (status == ShizukuStatus.Ready) {
            refreshActiveModeAndSim()
        } else {
            liveStatusJob?.cancel()
            resolvedSubId = -1
            resolvedSlotIndex = -1
            simResolutionStatusFlow.value = SimResolutionStatus.LOADING
            activeModeFlow.value = null
            liveStatusFlow.value = null
            simSubtitleFlow.value = initialSimSubtitle(
                preferencesRepository.preferences.value,
                activeSimCountFlow.value,
            )
        }
    }

    fun refreshLiveStatus() {
        if (shizukuManager.status.value != ShizukuStatus.Ready) return
        liveStatusJob?.cancel()
        liveStatusJob = scope.launch {
            val prefs = preferencesRepository.preferences.value
            val effectiveTarget = effectiveTargetSim(prefs.targetSim, activeSimCountFlow.value)
            val cachedSubId = resolvedSubId
            val autoDefaultSubId = if (effectiveTarget == TargetSim.AUTO) {
                SubscriptionManager.getDefaultDataSubscriptionId()
            } else {
                -1
            }

            if (simResolutionStatusFlow.value == SimResolutionStatus.READY &&
                cachedSubId > 0 &&
                (autoDefaultSubId <= 0 || autoDefaultSubId == cachedSubId)
            ) {
                val status = shizukuManager.getLiveStatus(cachedSubId)
                if (status != null) {
                    liveStatusFlow.value = status
                    return@launch
                }
            }

            syncSimSlotSummary()
            val simInfo = resolveAndApplySim(effectiveTarget) ?: return@launch
            if (activeModeFlow.value == null) {
                shizukuManager.getCurrentNetworkMode(simInfo.subId)?.let { mode ->
                    activeModeFlow.value = mode
                }
            }
            simResolutionStatusFlow.value = SimResolutionStatus.READY
            liveStatusFlow.value = shizukuManager.getLiveStatus(simInfo.subId)
        }
    }

    fun selectControlMode(mode: AppControlMode) {
        if (!shizukuManager.isSupported && mode == AppControlMode.SHIZUKU) return
        safetyRecovery.cancel()
        preferencesRepository.setControlMode(mode)
        if (mode == AppControlMode.SHIZUKU) {
            refreshState()
        }
    }

    fun selectTargetSim(sim: TargetSim) {
        safetyRecovery.cancel()
        liveStatusJob?.cancel()
        resolvedSubId = -1
        resolvedSlotIndex = -1
        simResolutionStatusFlow.value = SimResolutionStatus.LOADING
        preferencesRepository.setTargetSim(sim)
        activeModeFlow.value = null
        liveStatusFlow.value = null
        simSubtitleFlow.value = sim.label
        if (shizukuManager.status.value == ShizukuStatus.Ready) {
            refreshActiveModeAndSim()
        }
    }

    fun selectDataSim(slotIndex: Int) {
        val targetSlot = if (slotIndex == 1) 1 else 0
        if (targetSlot == dataSimStateFlow.value.slotIndex || dataSimStateFlow.value.isSwitching) return
        if (shizukuManager.refreshStatus() != ShizukuStatus.Ready) {
            _messages.trySend("Authorize Shizuku first")
            return
        }

        val previousSlot = dataSimStateFlow.value.slotIndex
        safetyRecovery.cancel()
        liveStatusJob?.cancel()
        dataSimStateFlow.update { it.copy(slotIndex = targetSlot, isSwitching = true) }
        dataSimJob?.cancel()
        dataSimJob = scope.launch {
            try {
                val ok = shizukuManager.setDefaultDataSlot(targetSlot)
                if (!ok) {
                    dataSimStateFlow.update { it.copy(slotIndex = previousSlot) }
                    _messages.trySend("Could not switch mobile data SIM")
                    return@launch
                }
                delay(250L)
                syncSimSlotSummary()
                val newSlot = dataSimStateFlow.value.slotIndex
                if (preferencesRepository.preferences.value.targetSim == TargetSim.AUTO) {
                    preferencesRepository.setLastAutoSlotIndex(newSlot)
                }
                refreshActiveModeAndSim()
                _messages.trySend("Mobile data switched to SIM ${newSlot + 1}")
                safetyRecovery.scheduleDataSimHealthCheck(
                    slotIndex = newSlot,
                    isSwitching = { isSwitchingFlow.value },
                    resolveViewedSlot = { resolveEffectiveSlot(preferencesRepository.preferences.value) },
                )
            } finally {
                dataSimStateFlow.update { it.copy(isSwitching = false) }
            }
        }
    }

    fun selectNetworkMode(mode: NetworkMode) {
        if (mode == activeModeFlow.value) return
        if (simResolutionStatusFlow.value != SimResolutionStatus.READY || isSwitchingFlow.value) return
        if (shizukuManager.refreshAirplaneMode()) {
            _messages.trySend("Turn off Airplane Mode first")
            return
        }
        if (shizukuManager.refreshStatus() != ShizukuStatus.Ready) {
            simResolutionStatusFlow.value = SimResolutionStatus.LOADING
            _messages.trySend("Authorize Shizuku first")
            return
        }

        safetyRecovery.cancel()
        liveStatusJob?.cancel()
        val previousUiMode = activeModeFlow.value
        activeModeFlow.value = mode

        switchJob?.cancel()
        switchJob = scope.launch {
            isSwitchingFlow.value = true
            try {
                val prefs = preferencesRepository.preferences.value
                val effectiveTarget = effectiveTargetSim(prefs.targetSim, activeSimCountFlow.value)
                val cachedSubId = resolvedSubId
                val cachedSlot = resolvedSlotIndex
                val autoDefaultSubId = if (effectiveTarget == TargetSim.AUTO) {
                    SubscriptionManager.getDefaultDataSubscriptionId()
                } else {
                    -1
                }
                val canUseCached = cachedSubId > 0 &&
                    cachedSlot in 0..1 &&
                    (autoDefaultSubId <= 0 || autoDefaultSubId == cachedSubId)

                val targetSubId: Int
                val actualSlot: Int
                if (canUseCached) {
                    targetSubId = cachedSubId
                    actualSlot = cachedSlot
                } else {
                    val simInfo = shizukuManager.resolveSim(effectiveTarget)
                    if (simInfo == null) {
                        resolvedSubId = -1
                        resolvedSlotIndex = -1
                        simResolutionStatusFlow.value = SimResolutionStatus.NO_SIM
                        activeModeFlow.value = previousUiMode
                        _messages.trySend("No active SIM found for ${effectiveTarget.label}")
                        return@launch
                    }
                    targetSubId = simInfo.subId
                    resolvedSubId = simInfo.subId
                    activeSimCountFlow.value = simInfo.activeSimCount
                    actualSlot = if (simInfo.slotIndex in 0..1) {
                        if (effectiveTarget == TargetSim.AUTO) {
                            preferencesRepository.setLastAutoSlotIndex(simInfo.slotIndex)
                        }
                        simInfo.slotIndex
                    } else {
                        resolveEffectiveSlot(prefs)
                    }
                    resolvedSlotIndex = actualSlot
                    updateSimLabel(effectiveTarget, simInfo.carrierName, simInfo.activeSimCount)
                }

                val simConfig = preferencesRepository.preferences.value.configForSlot(actualSlot)
                val otherCycleMode = if (mode == simConfig.cycleModeA) {
                    simConfig.cycleModeB
                } else {
                    simConfig.cycleModeA
                }

                val success = shizukuManager.setNetworkMode(targetSubId, mode)
                if (!success) {
                    if (canUseCached) {
                        resolvedSubId = -1
                        resolvedSlotIndex = -1
                    }
                    activeModeFlow.value = previousUiMode
                    _messages.trySend("Failed to apply ${mode.label}")
                    return@launch
                }

                preferencesRepository.setKeptMode(actualSlot, null)
                val airplaneModeOn = shizukuManager.isAirplaneModeOn()

                if (prefs.safetyLockEnabled && !airplaneModeOn) {
                    safetyRecovery.startVerification(
                        subId = targetSubId,
                        slotIndex = actualSlot,
                        otherCycleMode = otherCycleMode,
                        revertMode = previousUiMode ?: simConfig.defaultMode,
                        defaultFallback = simConfig.defaultMode,
                        targetMode = mode,
                    )
                } else {
                    _messages.trySend(
                        if (airplaneModeOn) {
                            "Switched to ${mode.label} (Airplane Mode)"
                        } else {
                            "Switched to ${mode.label}"
                        }
                    )
                    launch {
                        delay(150L)
                        shizukuManager.getCurrentNetworkMode(targetSubId)?.let { actual ->
                            activeModeFlow.value = actual
                        }
                        liveStatusFlow.value = shizukuManager.getLiveStatus(targetSubId)
                    }
                }
            } finally {
                isSwitchingFlow.value = false
            }
        }
    }

    fun keepCurrentMode() {
        safetyRecovery.keepCurrent(
            slotIndex = resolveEffectiveSlot(),
            currentMode = activeModeFlow.value,
        )
    }

    fun revertSafetyMode() {
        safetyRecovery.revertNow()
    }

    fun setSafetyLockEnabled(enabled: Boolean) {
        preferencesRepository.setSafetyLockEnabled(enabled)
        if (!enabled) safetyRecovery.cancel()
    }

    fun resolveEffectiveSlot(
        prefs: UserPreferences = preferencesRepository.preferences.value,
        simCount: Int = activeSimCountFlow.value,
    ): Int = when {
        simCount <= 1 -> prefs.lastAutoSlotIndex
        prefs.targetSim == TargetSim.SIM_1 -> 0
        prefs.targetSim == TargetSim.SIM_2 -> 1
        else -> prefs.lastAutoSlotIndex
    }

    private suspend fun syncSimSlotSummary() {
        shizukuManager.getSimSlotSummary()?.let { summary ->
            activeSimCountFlow.value = summary.activeSimCount
            dataSimStateFlow.update {
                it.copy(
                    slotIndex = summary.defaultDataSlot,
                    sim1Carrier = summary.sim1Label,
                    sim2Carrier = summary.sim2Label,
                )
            }
        }
    }

    private fun refreshActiveModeAndSim() {
        liveStatusJob?.cancel()
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val prefs = preferencesRepository.preferences.value
            val effectiveTarget = effectiveTargetSim(prefs.targetSim, activeSimCountFlow.value)
            syncSimSlotSummary()
            val simInfo = resolveAndApplySim(effectiveTarget) ?: return@launch
            val currentMode = shizukuManager.getCurrentNetworkMode(simInfo.subId)?.also { mode ->
                activeModeFlow.value = mode
            }
            simResolutionStatusFlow.value = SimResolutionStatus.READY
            liveStatusFlow.value = shizukuManager.getLiveStatus(simInfo.subId)

            val slot = if (simInfo.slotIndex in 0..1) simInfo.slotIndex else resolveEffectiveSlot(prefs)
            val simConfig = preferencesRepository.preferences.value.configForSlot(slot)
            if (currentMode != null && simConfig.keptMode != null && currentMode != simConfig.keptMode) {
                preferencesRepository.setKeptMode(slot, null)
            }

            if (!didRunLaunchNetworkCheck &&
                prefs.controlMode == AppControlMode.SHIZUKU &&
                prefs.safetyLockEnabled &&
                !safetyRecovery.isActive &&
                !isSwitchingFlow.value &&
                !shizukuManager.isAirplaneModeOn()
            ) {
                val latestConfig = preferencesRepository.preferences.value.configForSlot(slot)
                val serviceState = shizukuManager.getServiceState(simInfo.subId)
                didRunLaunchNetworkCheck = true
                if (serviceState == ServiceState.STATE_OUT_OF_SERVICE ||
                    serviceState == ServiceState.STATE_EMERGENCY_ONLY
                ) {
                    safetyRecovery.startLaunchNoServiceRecovery(
                        subId = simInfo.subId,
                        slotIndex = slot,
                        currentMode = currentMode,
                        simConfig = latestConfig,
                    )
                }
            }
        }
    }

    private suspend fun resolveAndApplySim(effectiveTarget: TargetSim): ResolvedSim? {
        val simInfo = shizukuManager.resolveSim(effectiveTarget) ?: run {
            resolvedSubId = -1
            resolvedSlotIndex = -1
            simResolutionStatusFlow.value = SimResolutionStatus.NO_SIM
            activeModeFlow.value = null
            liveStatusFlow.value = null
            return null
        }
        resolvedSubId = simInfo.subId
        activeSimCountFlow.value = simInfo.activeSimCount
        resolvedSlotIndex = if (simInfo.slotIndex in 0..1) {
            simInfo.slotIndex
        } else {
            resolveEffectiveSlot(preferencesRepository.preferences.value, simInfo.activeSimCount)
        }
        if (effectiveTarget == TargetSim.AUTO && simInfo.slotIndex in 0..1) {
            preferencesRepository.setLastAutoSlotIndex(simInfo.slotIndex)
        }
        updateSimLabel(effectiveTarget, simInfo.carrierName, simInfo.activeSimCount)
        return simInfo
    }

    private fun effectiveTargetSim(targetSim: TargetSim, activeCount: Int): TargetSim =
        if (activeCount <= 1) TargetSim.AUTO else targetSim

    private fun initialSimSubtitle(prefs: UserPreferences, activeCount: Int): String =
        if (activeCount <= 1) {
            val slot = shizukuManager.readDefaultDataSlotFromApp()
            shizukuManager.readInitialCarrierNameFromApp().ifBlank { "SIM ${slot + 1}" }
        } else {
            prefs.targetSim.label
        }

    private fun updateSimLabel(targetSim: TargetSim, carrierName: String, activeCount: Int) {
        simSubtitleFlow.value = when {
            activeCount <= 1 -> carrierName.ifBlank {
                "SIM ${resolveEffectiveSlot(preferencesRepository.preferences.value) + 1}"
            }
            carrierName.isNotBlank() -> "${targetSim.label} · $carrierName"
            else -> targetSim.label
        }
    }
}

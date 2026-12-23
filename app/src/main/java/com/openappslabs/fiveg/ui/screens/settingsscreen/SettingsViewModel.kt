package com.openappslabs.fiveg.ui.screens.settingsscreen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.openappslabs.fiveg.FiveGApplication
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.data.model.SimNetworkConfig
import com.openappslabs.fiveg.data.model.TargetSim
import com.openappslabs.fiveg.data.preferences.AppPreferencesRepository
import com.openappslabs.fiveg.shizuku.NetworkController
import com.openappslabs.fiveg.shizuku.ShizukuManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
data class SettingsUiState(
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NotRunning,
    val isShizukuSupported: Boolean = true,
    val activeSimCount: Int = 1,
    val effectiveSlotIndex: Int = 0,
    val targetSim: TargetSim = TargetSim.AUTO,
    val currentSimConfig: SimNetworkConfig = SimNetworkConfig(),
    val safetyLockEnabled: Boolean = true,
    val dataSimSlotIndex: Int = 0,
    val isDataSimSwitching: Boolean = false,
)

class SettingsViewModel(
    private val preferencesRepository: AppPreferencesRepository,
    shizukuManager: ShizukuManager,
    private val networkController: NetworkController,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferences,
        shizukuManager.status,
        networkController.sessionState,
    ) { prefs, status, session ->
        val effectiveSlot = networkController.resolveEffectiveSlot(prefs, session.activeSimCount)
        SettingsUiState(
            shizukuStatus = status,
            isShizukuSupported = shizukuManager.isSupported,
            activeSimCount = session.activeSimCount,
            effectiveSlotIndex = effectiveSlot,
            targetSim = prefs.targetSim,
            currentSimConfig = prefs.configForSlot(effectiveSlot),
            safetyLockEnabled = prefs.safetyLockEnabled,
            dataSimSlotIndex = session.dataSimSlotIndex,
            isDataSimSwitching = session.isDataSimSwitching,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = run {
            val prefs = preferencesRepository.preferences.value
            val session = networkController.sessionState.value
            val slot = networkController.resolveEffectiveSlot(prefs, session.activeSimCount)
            SettingsUiState(
                shizukuStatus = shizukuManager.status.value,
                isShizukuSupported = shizukuManager.isSupported,
                activeSimCount = session.activeSimCount,
                effectiveSlotIndex = slot,
                targetSim = prefs.targetSim,
                currentSimConfig = prefs.configForSlot(slot),
                safetyLockEnabled = prefs.safetyLockEnabled,
                dataSimSlotIndex = session.dataSimSlotIndex,
            )
        },
    )

    fun selectTargetSim(sim: TargetSim) = networkController.selectTargetSim(sim)

    fun selectDataSim(slotIndex: Int) = networkController.selectDataSim(slotIndex)

    fun updateCyclePair(modeA: NetworkMode, modeB: NetworkMode) {
        val slot = networkController.resolveEffectiveSlot()
        preferencesRepository.setCycleModes(slot, modeA, modeB)
    }

    fun setDefaultNetworkMode(mode: NetworkMode) {
        val slot = networkController.resolveEffectiveSlot()
        preferencesRepository.setDefaultMode(slot, mode)
    }

    fun setSafetyLockEnabled(enabled: Boolean) = networkController.setSafetyLockEnabled(enabled)

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as FiveGApplication
                return SettingsViewModel(
                    preferencesRepository = app.preferencesRepository,
                    shizukuManager = app.shizukuManager,
                    networkController = app.networkController,
                ) as T
            }
        }
    }
}

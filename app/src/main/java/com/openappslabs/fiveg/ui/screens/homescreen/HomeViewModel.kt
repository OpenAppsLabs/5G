package com.openappslabs.fiveg.ui.screens.homescreen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.openappslabs.fiveg.FiveGApplication
import com.openappslabs.fiveg.data.model.AppControlMode
import com.openappslabs.fiveg.data.model.LiveNetworkStatus
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.data.model.SimNetworkConfig
import com.openappslabs.fiveg.data.model.TargetSim
import com.openappslabs.fiveg.data.preferences.AppPreferencesRepository
import com.openappslabs.fiveg.shizuku.NetworkController
import com.openappslabs.fiveg.shizuku.ShizukuManager
import com.openappslabs.fiveg.shizuku.SimResolutionStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
data class HomeUiState(
    val controlMode: AppControlMode = AppControlMode.DEFAULT,
    val targetSim: TargetSim = TargetSim.AUTO,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NotRunning,
    val isShizukuSupported: Boolean = true,
    val currentSimConfig: SimNetworkConfig = SimNetworkConfig(),
    val activeMode: NetworkMode? = null,
    val simSubtitle: String = "Auto",
    val liveStatus: LiveNetworkStatus? = null,
    val safetyBannerText: String? = null,
    val isModesReady: Boolean = false,
    val hasNoActiveSim: Boolean = false,
    val isAirplaneModeOn: Boolean = false,
)

class HomeViewModel(
    preferencesRepository: AppPreferencesRepository,
    shizukuManager: ShizukuManager,
    private val networkController: NetworkController,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        preferencesRepository.preferences,
        shizukuManager.status,
        networkController.sessionState,
        shizukuManager.airplaneMode,
    ) { prefs, status, session, airplaneOn ->
        val effectiveSlot = networkController.resolveEffectiveSlot(prefs, session.activeSimCount)
        HomeUiState(
            controlMode = if (shizukuManager.isSupported) prefs.controlMode else AppControlMode.DEFAULT,
            targetSim = prefs.targetSim,
            shizukuStatus = status,
            isShizukuSupported = shizukuManager.isSupported,
            currentSimConfig = prefs.configForSlot(effectiveSlot),
            activeMode = session.activeMode,
            simSubtitle = session.simSubtitle,
            liveStatus = session.liveStatus,
            safetyBannerText = session.safetyBannerText,
            isModesReady = status.isReady && session.simResolutionStatus == SimResolutionStatus.READY && !session.isSwitching,
            hasNoActiveSim = status.isReady && session.simResolutionStatus == SimResolutionStatus.NO_SIM,
            isAirplaneModeOn = airplaneOn,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = run {
            val prefs = preferencesRepository.preferences.value
            val status = shizukuManager.status.value
            val session = networkController.sessionState.value
            val slot = networkController.resolveEffectiveSlot(prefs, session.activeSimCount)
            HomeUiState(
                controlMode = if (shizukuManager.isSupported) prefs.controlMode else AppControlMode.DEFAULT,
                targetSim = prefs.targetSim,
                shizukuStatus = status,
                isShizukuSupported = shizukuManager.isSupported,
                currentSimConfig = prefs.configForSlot(slot),
                simSubtitle = session.simSubtitle,
                isModesReady = status.isReady && session.simResolutionStatus == SimResolutionStatus.READY && !session.isSwitching,
                hasNoActiveSim = status.isReady && session.simResolutionStatus == SimResolutionStatus.NO_SIM,
                isAirplaneModeOn = shizukuManager.airplaneMode.value,
            )
        },
    )

    fun refreshLiveStatus() = networkController.refreshLiveStatus()

    fun selectControlMode(mode: AppControlMode) = networkController.selectControlMode(mode)

    fun selectNetworkMode(mode: NetworkMode) = networkController.selectNetworkMode(mode)

    fun keepCurrentMode() = networkController.keepCurrentMode()

    fun revertSafetyMode() = networkController.revertSafetyMode()

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as FiveGApplication
                return HomeViewModel(
                    preferencesRepository = app.preferencesRepository,
                    shizukuManager = app.shizukuManager,
                    networkController = app.networkController,
                ) as T
            }
        }
    }
}

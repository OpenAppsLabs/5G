package com.openappslabs.fiveg.data.model

import androidx.compose.runtime.Immutable

enum class AppControlMode {
    DEFAULT,
    SHIZUKU
}

enum class TargetSim(val index: Int, val label: String) {
    AUTO(0, "Auto"),
    SIM_1(1, "SIM 1"),
    SIM_2(2, "SIM 2");

    companion object {
        fun fromIndex(index: Int): TargetSim =
            entries.firstOrNull { it.index == index } ?: AUTO
    }
}

@Immutable
sealed interface ShizukuStatus {
    data object Unsupported : ShizukuStatus
    data object NotInstalled : ShizukuStatus
    data object NotRunning : ShizukuStatus
    data object NeedsPermission : ShizukuStatus
    data object Ready : ShizukuStatus

    val isReady: Boolean
        get() = this is Ready

    val isInstalled: Boolean
        get() = this is NotRunning || this is NeedsPermission || this is Ready

    val isRunning: Boolean
        get() = this is NeedsPermission || this is Ready
}

@Immutable
data class ResolvedSim(
    val subId: Int,
    val slotIndex: Int,
    val carrierName: String,
    val activeSimCount: Int = 1,
)

@Immutable
data class LiveNetworkStatus(
    val isInService: Boolean = false,
    val connectionType: String = "—",
    val signalDbm: Int? = null,
    val signalLevel: Int = -1,
    val operatorName: String = "",
) {
    val signalQualityLabel: String
        get() = when {
            !isInService -> "No Signal"
            signalLevel >= 4 -> "Excellent"
            signalLevel == 3 -> "Good"
            signalLevel == 2 -> "Fair"
            signalLevel == 1 -> "Weak"
            signalLevel == 0 -> "Poor"
            else -> "Connected"
        }
}

@Immutable
data class SimNetworkConfig(
    val cycleModeA: NetworkMode = NetworkMode.FIVE_G_ONLY,
    val cycleModeB: NetworkMode = NetworkMode.PREFERRED_5G,
    val defaultMode: NetworkMode = NetworkMode.PREFERRED_5G,
    val keptMode: NetworkMode? = null,
)

@Immutable
data class UserPreferences(
    val controlMode: AppControlMode = AppControlMode.DEFAULT,
    val targetSim: TargetSim = TargetSim.AUTO,
    val sim1Config: SimNetworkConfig = SimNetworkConfig(),
    val sim2Config: SimNetworkConfig = SimNetworkConfig(),
    val lastAutoSlotIndex: Int = 0,
    val safetyLockEnabled: Boolean = true,
) {
    fun configForSlot(slotIndex: Int): SimNetworkConfig =
        if (slotIndex == 1) sim2Config else sim1Config

    companion object {
        const val SAFETY_TIMEOUT_SECONDS = 10
    }
}

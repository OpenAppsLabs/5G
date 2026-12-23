package com.openappslabs.fiveg.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.openappslabs.fiveg.data.model.AppControlMode
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.data.model.SimNetworkConfig
import com.openappslabs.fiveg.data.model.TargetSim
import com.openappslabs.fiveg.data.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class AppPreferencesRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(readPreferences())
    val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    fun setControlMode(mode: AppControlMode) {
        update { copy(controlMode = mode) }
        prefs.edit { putString(KEY_CONTROL_MODE, mode.name) }
    }

    fun setTargetSim(sim: TargetSim) {
        update { copy(targetSim = sim) }
        prefs.edit { putInt(KEY_TARGET_SIM, sim.index) }
    }

    fun setLastAutoSlotIndex(slotIndex: Int) {
        val normalized = if (slotIndex == 1) 1 else 0
        if (_preferences.value.lastAutoSlotIndex == normalized) return
        update { copy(lastAutoSlotIndex = normalized) }
        prefs.edit { putInt(KEY_LAST_AUTO_SLOT, normalized) }
    }

    fun setCycleModes(slotIndex: Int, modeA: NetworkMode, modeB: NetworkMode) {
        val slot = if (slotIndex == 1) 1 else 0
        update {
            if (slot == 1) {
                copy(sim2Config = sim2Config.copy(cycleModeA = modeA, cycleModeB = modeB))
            } else {
                copy(sim1Config = sim1Config.copy(cycleModeA = modeA, cycleModeB = modeB))
            }
        }
        prefs.edit {
            putString(slotKey(slot, SUFFIX_CYCLE_A), modeA.id)
            putString(slotKey(slot, SUFFIX_CYCLE_B), modeB.id)
        }
    }

    fun setDefaultMode(slotIndex: Int, mode: NetworkMode) {
        val slot = if (slotIndex == 1) 1 else 0
        update {
            if (slot == 1) {
                copy(sim2Config = sim2Config.copy(defaultMode = mode))
            } else {
                copy(sim1Config = sim1Config.copy(defaultMode = mode))
            }
        }
        prefs.edit {
            putString(slotKey(slot, SUFFIX_DEFAULT), mode.id)
        }
    }

    fun setKeptMode(slotIndex: Int, mode: NetworkMode?) {
        val slot = if (slotIndex == 1) 1 else 0
        val current = _preferences.value.configForSlot(slot).keptMode
        if (current == mode) return
        update {
            if (slot == 1) {
                copy(sim2Config = sim2Config.copy(keptMode = mode))
            } else {
                copy(sim1Config = sim1Config.copy(keptMode = mode))
            }
        }
        prefs.edit {
            if (mode != null) {
                putString(slotKey(slot, SUFFIX_KEPT_MODE), mode.id)
            } else {
                remove(slotKey(slot, SUFFIX_KEPT_MODE))
            }
        }
    }

    fun setSafetyLockEnabled(enabled: Boolean) {
        update { copy(safetyLockEnabled = enabled) }
        prefs.edit { putBoolean(KEY_SAFETY_LOCK, enabled) }
    }

    private fun update(transform: UserPreferences.() -> UserPreferences) {
        _preferences.update(transform)
    }

    private fun readPreferences(): UserPreferences {
        val modeName = prefs.getString(KEY_CONTROL_MODE, AppControlMode.DEFAULT.name)
        val controlMode = runCatching { AppControlMode.valueOf(modeName ?: "") }
            .getOrDefault(AppControlMode.DEFAULT)

        val simIndex = prefs.getInt(KEY_TARGET_SIM, TargetSim.AUTO.index)
        val lastAutoSlot = prefs.getInt(KEY_LAST_AUTO_SLOT, 0).let { if (it == 1) 1 else 0 }

        val legacyA = prefs.getString(LEGACY_KEY_CYCLE_A, null)
        val legacyB = prefs.getString(LEGACY_KEY_CYCLE_B, null)

        val sim1Config = readSlotConfig(slot = 0, fallbackA = legacyA, fallbackB = legacyB)
        val sim2Config = readSlotConfig(slot = 1, fallbackA = legacyA, fallbackB = legacyB)

        val safetyEnabled = prefs.getBoolean(KEY_SAFETY_LOCK, true)

        return UserPreferences(
            controlMode = controlMode,
            targetSim = TargetSim.fromIndex(simIndex),
            sim1Config = sim1Config,
            sim2Config = sim2Config,
            lastAutoSlotIndex = lastAutoSlot,
            safetyLockEnabled = safetyEnabled,
        )
    }

    private fun readSlotConfig(
        slot: Int,
        fallbackA: String?,
        fallbackB: String?,
    ): SimNetworkConfig {
        val modeA = NetworkMode.fromId(prefs.getString(slotKey(slot, SUFFIX_CYCLE_A), fallbackA))
            ?: NetworkMode.FIVE_G_ONLY
        val modeB = NetworkMode.fromId(prefs.getString(slotKey(slot, SUFFIX_CYCLE_B), fallbackB))
            ?: NetworkMode.PREFERRED_5G
        val defaultMode = NetworkMode.fromId(prefs.getString(slotKey(slot, SUFFIX_DEFAULT), null))
            ?: NetworkMode.PREFERRED_5G
        val keptMode = NetworkMode.fromId(prefs.getString(slotKey(slot, SUFFIX_KEPT_MODE), null))
        return SimNetworkConfig(
            cycleModeA = modeA,
            cycleModeB = modeB,
            defaultMode = defaultMode,
            keptMode = keptMode,
        )
    }

    private fun slotKey(slot: Int, suffix: String): String = "sim${slot}_$suffix"

    private companion object {
        const val PREFS_NAME = "fiveg_user_prefs"
        const val KEY_CONTROL_MODE = "control_mode"
        const val KEY_TARGET_SIM = "target_sim"
        const val KEY_LAST_AUTO_SLOT = "last_auto_slot"
        const val KEY_SAFETY_LOCK = "safety_lock_enabled"

        const val LEGACY_KEY_CYCLE_A = "cycle_mode_a"
        const val LEGACY_KEY_CYCLE_B = "cycle_mode_b"

        const val SUFFIX_CYCLE_A = "cycle_a"
        const val SUFFIX_CYCLE_B = "cycle_b"
        const val SUFFIX_DEFAULT = "default_mode"
        const val SUFFIX_KEPT_MODE = "kept_mode"
    }
}

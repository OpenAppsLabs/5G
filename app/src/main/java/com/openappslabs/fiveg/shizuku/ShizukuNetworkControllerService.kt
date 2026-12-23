package com.openappslabs.fiveg.shizuku

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.telephony.ServiceState
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import com.openappslabs.fiveg.INetworkController
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class ShizukuNetworkControllerService(
    private val context: Context
) : INetworkController.Stub() {

    private val watchdogLock = Any()
    private val watchdogExecutor = Executors.newSingleThreadScheduledExecutor()
    private var pendingWatchdog: ScheduledFuture<*>? = null

    override fun getAllowedNetworkTypes(subId: Int): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            TelephonyBridge.getAllowedNetworkTypes(context, subId)
        } else {
            -1L
        }

    override fun setAllowedNetworkTypes(subId: Int, bitmask: Long): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            TelephonyBridge.setAllowedNetworkTypes(context, subId, bitmask)
        } else {
            false
        }

    override fun resolveSimInfo(targetSimIndex: Int): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            TelephonyBridge.resolveSimInfo(context, targetSimIndex)
        } else {
            ""
        }

    override fun getSimSlotSummary(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            TelephonyBridge.getSimSlotSummary(context)
        } else {
            ""
        }

    override fun setDefaultDataSlot(slotIndex: Int): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            TelephonyBridge.setDefaultDataSlot(context, slotIndex)
        } else {
            false
        }

    override fun getServiceState(subId: Int): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            TelephonyBridge.getServiceState(context, subId)
        } else {
            -1
        }

    override fun getLiveStatus(subId: Int): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            TelephonyBridge.getLiveStatus(subId)
        } else {
            ""
        }

    override fun scheduleSafetyFallback(
        subId: Int,
        nextTryBitmask: Long,
        defaultFallbackBitmask: Long,
        delayMs: Long,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || subId <= 0) return
        synchronized(watchdogLock) {
            pendingWatchdog?.cancel(true)
            pendingWatchdog = watchdogExecutor.schedule(
                { runWatchdogRecovery(subId, nextTryBitmask, defaultFallbackBitmask) },
                delayMs.coerceAtLeast(1000L),
                TimeUnit.MILLISECONDS,
            )
        }
    }

    override fun cancelSafetyFallback() {
        synchronized(watchdogLock) {
            pendingWatchdog?.cancel(true)
            pendingWatchdog = null
        }
    }

    override fun destroy() {
        synchronized(watchdogLock) {
            pendingWatchdog?.cancel(true)
            pendingWatchdog = null
        }
        watchdogExecutor.shutdownNow()
        exitProcess(0)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun runWatchdogRecovery(
        subId: Int,
        nextTryBitmask: Long,
        defaultFallbackBitmask: Long,
    ) {
        try {
            if (isAirplaneModeOn()) return
            val initialState = TelephonyBridge.getServiceState(context, subId)
            if (!isNoService(initialState)) return

            if (nextTryBitmask > 0L && nextTryBitmask != defaultFallbackBitmask) {
                if (applyBitmaskWithRetry(subId, nextTryBitmask)) {
                    Thread.sleep(REMOTE_SETTLE_DELAY_MS)
                    repeat(REMOTE_POLL_ATTEMPTS) {
                        if (Thread.currentThread().isInterrupted || isAirplaneModeOn()) return
                        if (TelephonyBridge.getServiceState(context, subId) == ServiceState.STATE_IN_SERVICE) {
                            return
                        }
                        Thread.sleep(REMOTE_POLL_INTERVAL_MS)
                    }
                }
                if (isAirplaneModeOn()) return
                val midState = TelephonyBridge.getServiceState(context, subId)
                if (!isNoService(midState)) return
            }

            if (defaultFallbackBitmask > 0L && !Thread.currentThread().isInterrupted && !isAirplaneModeOn()) {
                applyBitmaskWithRetry(subId, defaultFallbackBitmask)
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun isAirplaneModeOn(): Boolean = runCatching {
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0,
        ) != 0
    }.getOrDefault(false)

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyBitmaskWithRetry(subId: Int, bitmask: Long): Boolean {
        if (TelephonyBridge.setAllowedNetworkTypes(context, subId, bitmask)) return true
        Thread.sleep(500L)
        return TelephonyBridge.setAllowedNetworkTypes(context, subId, bitmask)
    }

    private fun isNoService(state: Int): Boolean =
        state == ServiceState.STATE_OUT_OF_SERVICE ||
            state == ServiceState.STATE_EMERGENCY_ONLY

    private companion object {
        const val REMOTE_SETTLE_DELAY_MS = 2000L
        const val REMOTE_POLL_INTERVAL_MS = 1000L
        const val REMOTE_POLL_ATTEMPTS = 6
    }
}

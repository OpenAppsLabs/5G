package com.openappslabs.fiveg.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.net.toUri
import com.openappslabs.fiveg.BuildConfig
import com.openappslabs.fiveg.INetworkController
import com.openappslabs.fiveg.data.model.LiveNetworkStatus
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.data.model.ResolvedSim
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.data.model.TargetSim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

data class SimSlotSummary(
    val defaultDataSlot: Int,
    val activeSimCount: Int,
    val sim1Label: String,
    val sim2Label: String,
)

class ShizukuManager(context: Context) {

    private val appContext = context.applicationContext
    private val bindMutex = Mutex()
    private val watchdogDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var controller: INetworkController? = null

    val isSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val initialModemCount: Int = runCatching {
        val tm = appContext.getSystemService(TelephonyManager::class.java) ?: return@runCatching 1
        val modems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tm.activeModemCount
        } else {
            1
        }
        if (modems <= 1) {
            1
        } else {
            val presentSims = (0 until modems).count { slot ->
                val state = tm.getSimState(slot)
                state != TelephonyManager.SIM_STATE_ABSENT &&
                    state != TelephonyManager.SIM_STATE_UNKNOWN
            }
            presentSims.coerceAtLeast(1)
        }
    }.getOrDefault(1)

    private val _status = MutableStateFlow(computeStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _airplaneMode = MutableStateFlow(isAirplaneModeOn())
    val airplaneMode: StateFlow<Boolean> = _airplaneMode.asStateFlow()

    private val airplaneModeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            _airplaneMode.value = isAirplaneModeOn()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        controller = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_CODE) {
                if (grantResult != PackageManager.PERMISSION_GRANTED) {
                    controller = null
                }
                refreshStatus()
            }
        }

    init {
        if (isSupported) {
            try {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
            } catch (_: Throwable) {
            }
        }
        try {
            appContext.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.AIRPLANE_MODE_ON),
                false,
                airplaneModeObserver,
            )
        } catch (_: Throwable) {
        }
        refreshStatus()
    }

    fun refreshStatus(): ShizukuStatus {
        refreshAirplaneMode()
        val current = computeStatus()
        _status.value = current
        return current
    }

    fun refreshAirplaneMode(): Boolean {
        val current = isAirplaneModeOn()
        _airplaneMode.value = current
        return current
    }

    fun requestPermission(): Boolean {
        if (!isSupported) return false
        return try {
            if (!Shizuku.pingBinder()) {
                refreshStatus()
                return false
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                refreshStatus()
                return true
            }
            Shizuku.requestPermission(SHIZUKU_PERMISSION_CODE)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openShizukuApp(): Boolean {
        return try {
            val intent = appContext.packageManager
                .getLaunchIntentForPackage(SHIZUKU_PACKAGE)
                ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                ?: return false
            appContext.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openShizukuPlayStore() {
        openWithFallback(
            primary = Intent(Intent.ACTION_VIEW, "market://details?id=$SHIZUKU_PACKAGE".toUri()),
            fallbackUri = "https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE".toUri(),
        )
    }

    fun openShizukuGitHub() {
        val uri = SHIZUKU_GITHUB_REPO.toUri()
        openWithFallback(
            primary = Intent(Intent.ACTION_VIEW, uri).setPackage(GITHUB_PACKAGE),
            fallbackUri = uri,
        )
    }

    private fun openWithFallback(primary: Intent, fallbackUri: Uri) {
        primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(primary)
        } catch (_: Throwable) {
            val webIntent = Intent(Intent.ACTION_VIEW, fallbackUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                appContext.startActivity(webIntent)
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun resolveSim(targetSim: TargetSim): ResolvedSim? = withContext(Dispatchers.IO) {
        val service = ensureService() ?: return@withContext null
        val raw = runCatching { service.resolveSimInfo(targetSim.index) }.getOrNull().orEmpty()
        val parts = raw.split('|')
        val subId = parts.getOrNull(0)?.toIntOrNull() ?: return@withContext null
        if (subId <= 0) return@withContext null
        val slotIndex = parts.getOrNull(1)?.toIntOrNull() ?: -1
        val carrier = parts.getOrNull(2).orEmpty()
        val activeSimCount = parts.getOrNull(3)?.toIntOrNull() ?: initialModemCount
        ResolvedSim(
            subId = subId,
            slotIndex = slotIndex,
            carrierName = carrier,
            activeSimCount = activeSimCount,
        )
    }

    fun readDefaultDataSlotFromApp(): Int = runCatching {
        val subId = SubscriptionManager.getDefaultDataSubscriptionId()
        if (subId > 0) {
            SubscriptionManager.getSlotIndex(subId).takeIf { it in 0..1 }?.let { return@runCatching it }
        }
        val tm = appContext.getSystemService(TelephonyManager::class.java) ?: return@runCatching 0
        val modems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) tm.activeModemCount else 1
        (0 until modems).firstOrNull { slot ->
            val state = tm.getSimState(slot)
            state != TelephonyManager.SIM_STATE_ABSENT && state != TelephonyManager.SIM_STATE_UNKNOWN
        } ?: 0
    }.getOrDefault(0)

    fun readInitialCarrierNameFromApp(): String = runCatching {
        val tm = appContext.getSystemService(TelephonyManager::class.java) ?: return@runCatching ""
        val subId = SubscriptionManager.getDefaultDataSubscriptionId()
        val subTm = if (subId > 0) tm.createForSubscriptionId(subId) else tm
        subTm.simOperatorName?.trim().orEmpty()
            .ifBlank { subTm.networkOperatorName?.trim().orEmpty() }
    }.getOrDefault("")

    suspend fun getSimSlotSummary(): SimSlotSummary? = withContext(Dispatchers.IO) {
        val service = ensureService() ?: return@withContext null
        val raw = runCatching { service.getSimSlotSummary() }.getOrNull().orEmpty()
        val parts = raw.split('|')
        if (parts.size < 4) return@withContext null
        val defaultSlot = parts[0].toIntOrNull()?.takeIf { it in 0..1 } ?: 0
        val count = parts[1].toIntOrNull() ?: initialModemCount
        SimSlotSummary(
            defaultDataSlot = defaultSlot,
            activeSimCount = count,
            sim1Label = parts[2],
            sim2Label = parts[3],
        )
    }

    suspend fun setDefaultDataSlot(slotIndex: Int): Boolean = withContext(Dispatchers.IO) {
        val service = ensureService() ?: return@withContext false
        runCatching { service.setDefaultDataSlot(slotIndex) }.getOrDefault(false)
    }

    suspend fun getCurrentNetworkMode(subId: Int): NetworkMode? = withContext(Dispatchers.IO) {
        val service = ensureService() ?: return@withContext null
        val bitmask = runCatching { service.getAllowedNetworkTypes(subId) }.getOrDefault(-1L)
        NetworkMode.fromBitmask(bitmask)
    }

    suspend fun setNetworkMode(subId: Int, mode: NetworkMode): Boolean = withContext(Dispatchers.IO) {
        val service = ensureService() ?: return@withContext false
        runCatching { service.setAllowedNetworkTypes(subId, mode.bitmask) }.getOrDefault(false)
    }

    suspend fun getServiceState(subId: Int): Int = withContext(Dispatchers.IO) {
        val service = ensureService() ?: return@withContext -1
        runCatching { service.getServiceState(subId) }.getOrDefault(-1)
    }

    suspend fun scheduleSafetyFallback(
        subId: Int,
        nextTryBitmask: Long,
        defaultFallbackBitmask: Long,
        delayMs: Long,
    ): Unit = withContext(watchdogDispatcher) {
        val service = ensureService() ?: return@withContext
        try {
            service.scheduleSafetyFallback(subId, nextTryBitmask, defaultFallbackBitmask, delayMs)
        } catch (_: Throwable) {
        }
    }

    suspend fun cancelSafetyFallback(): Unit = withContext(watchdogDispatcher) {
        val existing = controller ?: return@withContext
        try {
            existing.cancelSafetyFallback()
        } catch (_: Throwable) {
        }
    }

    fun isAirplaneModeOn(): Boolean = runCatching {
        Settings.Global.getInt(
            appContext.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0,
        ) != 0
    }.getOrDefault(false)

    suspend fun getLiveStatus(subId: Int): LiveNetworkStatus? = withContext(Dispatchers.IO) {
        val service = ensureService() ?: return@withContext null
        val raw = runCatching { service.getLiveStatus(subId) }.getOrNull().orEmpty()
        val parts = raw.split('|')
        if (parts.size < 4) return@withContext null
        val isInService = parts[0].toBooleanStrictOrNull() ?: false
        val connectionType = parts[1].ifBlank { "—" }
        val dbmRaw = parts[2].toIntOrNull()
        val signalDbm = if (dbmRaw != null && dbmRaw in -150..-30) dbmRaw else null
        val level = parts[3].toIntOrNull() ?: -1
        val operator = parts.getOrNull(4).orEmpty()
        LiveNetworkStatus(
            isInService = isInService,
            connectionType = connectionType,
            signalDbm = signalDbm,
            signalLevel = level,
            operatorName = operator,
        )
    }

    private suspend fun ensureService(): INetworkController? = bindMutex.withLock {
        if (computeStatus() != ShizukuStatus.Ready) {
            controller = null
            return@withLock null
        }

        val existing = controller
        if (existing != null && runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
            return@withLock existing
        }

        withTimeoutOrNull(BIND_TIMEOUT_MS) {
            suspendCancellableCoroutine<INetworkController?> { cont ->
                val args = Shizuku.UserServiceArgs(
                    ComponentName(appContext, ShizukuNetworkControllerService::class.java)
                )
                    .daemon(true)
                    .processNameSuffix("telephony_service")
                    .debuggable(BuildConfig.DEBUG)
                    .version(BuildConfig.VERSION_CODE)

                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        val svc = if (binder != null && binder.pingBinder()) {
                            INetworkController.Stub.asInterface(binder)
                        } else null
                        controller = svc
                        if (cont.isActive) cont.resume(svc)
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        controller = null
                    }
                }

                try {
                    Shizuku.bindUserService(args, connection)
                } catch (_: Throwable) {
                    controller = null
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private fun computeStatus(): ShizukuStatus {
        if (!isSupported) return ShizukuStatus.Unsupported

        val installed = try {
            appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Throwable) {
            false
        }
        if (!installed) return ShizukuStatus.NotInstalled

        val running = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!running) return ShizukuStatus.NotRunning

        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        return if (granted) ShizukuStatus.Ready else ShizukuStatus.NeedsPermission
    }

    companion object {
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val GITHUB_PACKAGE = "com.github.android"
        private const val SHIZUKU_GITHUB_REPO = "https://github.com/RikkaApps/Shizuku"
        private const val SHIZUKU_PERMISSION_CODE = 5001
        private const val BIND_TIMEOUT_MS = 5000L
    }
}

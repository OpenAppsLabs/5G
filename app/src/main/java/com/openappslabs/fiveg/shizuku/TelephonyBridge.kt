package com.openappslabs.fiveg.shizuku

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.IBinder
import android.telephony.AccessNetworkConstants
import android.telephony.NetworkRegistrationInfo
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.annotation.RequiresApi
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Method

@RequiresApi(Build.VERSION_CODES.S)
internal object TelephonyBridge {

    private const val TAG = "FiveGTelephony"
    private const val SHELL_PACKAGE = "com.android.shell"
    private const val REASON_USER = 0

    private val hiddenApiExempted: Boolean by lazy {
        try {
            HiddenApiBypass.addHiddenApiExemptions(
                "Landroid/telephony/",
                "Lcom/android/internal/telephony/",
            )
            true
        } catch (t: Throwable) {
            Log.w(TAG, "HiddenApiBypass failed", t)
            false
        }
    }

    @SuppressLint("PrivateApi")
    private fun getSystemServiceBinder(serviceName: String, stubClassName: String): Any? = try {
        hiddenApiExempted
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java)
            .invoke(null, serviceName) as? IBinder
        if (binder == null) null
        else Class.forName(stubClassName)
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to obtain $serviceName", e)
        null
    }

    private fun getITelephony(): Any? = getSystemServiceBinder(
        serviceName = Context.TELEPHONY_SERVICE,
        stubClassName = "com.android.internal.telephony.ITelephony\$Stub",
    )

    private fun getISub(): Any? = getSystemServiceBinder(
        serviceName = "isub",
        stubClassName = "com.android.internal.telephony.ISub\$Stub",
    )

    private fun shellTelephonyManager(context: Context, subId: Int): TelephonyManager? {
        hiddenApiExempted
        val shellCtx = context.createPackageContext(SHELL_PACKAGE, 0)
        return shellCtx.getSystemService(TelephonyManager::class.java)?.createForSubscriptionId(subId)
    }

    fun getAllowedNetworkTypes(context: Context, subId: Int): Long {
        val iTelephony = getITelephony()
        if (iTelephony != null) {
            for (m in iTelephony.javaClass.methods.named("getAllowedNetworkTypesForReason")) {
                try {
                    return when {
                        m.parameterCount == 2 ->
                            m.invoke(iTelephony, subId, REASON_USER) as Long
                        m.parameterCount == 3 && m.parameterTypes[2] == String::class.java ->
                            m.invoke(iTelephony, subId, REASON_USER, SHELL_PACKAGE) as Long
                        else -> continue
                    }
                } catch (_: Exception) {}
            }
        }

        return try {
            val tm = shellTelephonyManager(context, subId)
            val method = tm?.javaClass?.methods?.firstOrNull {
                it.name == "getAllowedNetworkTypesForReason" && it.parameterCount == 1
            }
            if (method != null) return method.invoke(tm, REASON_USER) as Long
            TelephonyDumpParser.readAllowedTypesFromDumpsys(subId)
        } catch (_: Exception) {
            TelephonyDumpParser.readAllowedTypesFromDumpsys(subId)
        }
    }

    fun setAllowedNetworkTypes(context: Context, subId: Int, bitmask: Long): Boolean {
        val iTelephony = getITelephony()
        if (iTelephony != null) {
            for (m in iTelephony.javaClass.methods.named("setAllowedNetworkTypesForReason")) {
                try {
                    val result = when {
                        m.parameterCount == 3 ->
                            m.invoke(iTelephony, subId, REASON_USER, bitmask)
                        m.parameterCount == 4 && m.parameterTypes[3] == String::class.java ->
                            m.invoke(iTelephony, subId, REASON_USER, bitmask, SHELL_PACKAGE)
                        else -> continue
                    }
                    if (result !is Boolean || result) return true
                } catch (_: Exception) {}
            }
        }

        return try {
            val tm = shellTelephonyManager(context, subId)
            val method = tm?.javaClass?.methods?.firstOrNull {
                it.name == "setAllowedNetworkTypesForReason" && it.parameterCount == 2
            }
            if (method != null) {
                method.invoke(tm, REASON_USER, bitmask)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun resolveSimInfo(context: Context, targetSimIndex: Int): String {
        val snapshot = loadSubscriptionSnapshot(context)
        if (snapshot.subs.isEmpty()) return ""
        val chosen = when (targetSimIndex) {
            1 -> snapshot.subs.firstOrNull { it.slotIndex == 0 }
            2 -> snapshot.subs.firstOrNull { it.slotIndex == 1 }
            else -> snapshot.subs.firstOrNull { it.subId == snapshot.defaultDataSubId } ?: snapshot.subs.firstOrNull()
        } ?: return ""
        return "${chosen.subId}|${chosen.slotIndex}|${chosen.label}|${snapshot.subs.size}"
    }

    fun getSimSlotSummary(context: Context): String {
        val snapshot = loadSubscriptionSnapshot(context)
        if (snapshot.subs.isEmpty()) return ""
        val defaultSub = snapshot.subs.firstOrNull { it.subId == snapshot.defaultDataSubId }
            ?: snapshot.subs.firstOrNull()
        val defaultSlot = defaultSub?.slotIndex ?: 0
        val sim1Label = snapshot.subs.firstOrNull { it.slotIndex == 0 }?.label.orEmpty()
        val sim2Label = snapshot.subs.firstOrNull { it.slotIndex == 1 }?.label.orEmpty()
        return "$defaultSlot|${snapshot.subs.size}|$sim1Label|$sim2Label"
    }

    fun setDefaultDataSlot(context: Context, slotIndex: Int): Boolean {
        val targetSlot = if (slotIndex == 1) 1 else 0
        val snapshot = loadSubscriptionSnapshot(context)
        val targetSub = snapshot.subs.firstOrNull { it.slotIndex == targetSlot } ?: return false

        val iSub = getISub()
        if (iSub != null) {
            for (m in iSub.javaClass.methods.named("setDefaultDataSubId")) {
                try {
                    if (m.parameterCount == 1) {
                        m.invoke(iSub, targetSub.subId)
                        return true
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "ISub.setDefaultDataSubId failed", e)
                }
            }
        }

        return try {
            hiddenApiExempted
            val shellCtx = context.createPackageContext(SHELL_PACKAGE, 0)
            val sm = shellCtx.getSystemService(SubscriptionManager::class.java) ?: return false
            val method = sm.javaClass.methods.firstOrNull {
                it.name == "setDefaultDataSubId" && it.parameterCount == 1
            } ?: return false
            method.invoke(sm, targetSub.subId)
            true
        } catch (e: Exception) {
            Log.e(TAG, "SubscriptionManager.setDefaultDataSubId failed", e)
            false
        }
    }

    fun getServiceState(context: Context, subId: Int): Int {
        try {
            val ss = shellTelephonyManager(context, subId)?.let {
                @SuppressLint("MissingPermission")
                it.serviceState
            }
            if (ss != null) return evaluateServiceState(ss)
        } catch (_: Exception) {}

        val slotIndex = resolveSlotIndex(subId)
        if (slotIndex >= 0) {
            val dump = TelephonyDumpParser.readRegistryHeaderForSlot(slotIndex)
            val parsed = TelephonyDumpParser.parsePhoneServiceState(dump, slotIndex)
            if (parsed != -1) return parsed
        }

        return -1
    }

    fun getLiveStatus(subId: Int): String {
        val slotIndex = resolveSlotIndex(subId)
        if (slotIndex < 0) return ""
        val dump = TelephonyDumpParser.readRegistryHeaderForSlot(slotIndex)
        return TelephonyDumpParser.parseLiveStatus(dump, slotIndex)
    }

    @SuppressLint("MissingPermission")
    private fun loadSubscriptionSnapshot(context: Context): SubscriptionSnapshot {
        val directDefaultSubId = SubscriptionManager.getDefaultDataSubscriptionId()
        val shellInfos = runCatching {
            val shellCtx = context.createPackageContext(SHELL_PACKAGE, 0)
            val sm = shellCtx.getSystemService(SubscriptionManager::class.java)
            sm?.activeSubscriptionInfoList?.filter { it.simSlotIndex >= 0 }
        }.getOrNull().orEmpty()

        if (shellInfos.isNotEmpty()) {
            val defaultSubId = if (directDefaultSubId > 0) {
                directDefaultSubId
            } else {
                TelephonyDumpParser.readDefaultDataSubIdFromDumpsys()
            }
            val subs = shellInfos.map { info ->
                ActiveSub(
                    subId = info.subscriptionId,
                    slotIndex = info.simSlotIndex,
                    label = TelephonyDumpParser.formatSubLabel(
                        carrier = info.carrierName?.toString()?.trim().orEmpty(),
                        display = info.displayName?.toString()?.trim().orEmpty(),
                    ),
                )
            }
            return SubscriptionSnapshot(defaultDataSubId = defaultSubId, subs = subs)
        }

        return TelephonyDumpParser.parseAllSubsFromDumpsys(directDefaultSubId)
    }

    private fun evaluateServiceState(ss: ServiceState): Int {
        val voice = ss.state
        if (voice == ServiceState.STATE_POWER_OFF) return ServiceState.STATE_POWER_OFF

        val wwanInfos = ss.networkRegistrationInfoList.filter {
            it.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WWAN
        }
        if (wwanInfos.isNotEmpty()) {
            val psInfos = wwanInfos.filter { (it.domain and NetworkRegistrationInfo.DOMAIN_PS) != 0 }
            val hasWwanRegistered = wwanInfos.any { it.isWwanRegistered() }
            val hasPsRegistered = psInfos.isEmpty() || psInfos.any { it.isWwanRegistered() }
            if (hasWwanRegistered && hasPsRegistered) {
                return ServiceState.STATE_IN_SERVICE
            }
            return if (voice == ServiceState.STATE_EMERGENCY_ONLY) {
                ServiceState.STATE_EMERGENCY_ONLY
            } else {
                ServiceState.STATE_OUT_OF_SERVICE
            }
        }

        val data = runCatching {
            val m = ss.javaClass.getMethod("getDataRegistrationState")
            m.invoke(ss) as Int
        }.getOrDefault(voice)
        return if (voice == ServiceState.STATE_IN_SERVICE && data == ServiceState.STATE_IN_SERVICE) {
            ServiceState.STATE_IN_SERVICE
        } else {
            listOf(voice, data).firstOrNull { it > 0 } ?: ServiceState.STATE_OUT_OF_SERVICE
        }
    }

    @Suppress("DEPRECATION")
    private fun NetworkRegistrationInfo.isWwanRegistered(): Boolean =
        if (Build.VERSION.SDK_INT >= 35) isNetworkRegistered else isRegistered

    private fun resolveSlotIndex(subId: Int): Int {
        if (subId > 0) {
            val direct = runCatching { SubscriptionManager.getSlotIndex(subId) }.getOrDefault(-1)
            if (direct >= 0) return direct
        }
        return TelephonyDumpParser.parseSlotIndexFromDumpsys(subId)
    }

    private fun Array<Method>.named(name: String) = filter { it.name == name }
}

package com.openappslabs.fiveg.shizuku

import android.telephony.ServiceState
import android.telephony.SubscriptionManager

internal data class ActiveSub(
    val subId: Int,
    val slotIndex: Int,
    val label: String,
)

internal data class SubscriptionSnapshot(
    val defaultDataSubId: Int,
    val subs: List<ActiveSub>,
)

internal object TelephonyDumpParser {

    fun formatSubLabel(carrier: String, display: String): String {
        val raw = if (carrier.isNotBlank() && !carrier.startsWith("No service", ignoreCase = true)) {
            carrier
        } else {
            display.ifBlank { carrier }
        }
        return raw.replace('|', ' ').trim()
    }

    fun readAllowedTypesFromDumpsys(subId: Int): Long = runCatching {
        val output = runShellCommand("dumpsys isub")
        val regex = Regex("""\bid=$subId\b.*?allowedNetworkTypesForReasons=[^\n]*?user=(\d+)""")
        regex.find(output)?.groupValues?.get(1)?.toLongOrNull() ?: -1L
    }.getOrDefault(-1L)

    fun readDefaultDataSubIdFromDumpsys(): Int = runCatching {
        val output = runShellCommand("dumpsys isub | grep -m1 defaultDataSubId=")
        Regex("""defaultDataSubId=(\d+)""").find(output)?.groupValues?.get(1)?.toIntOrNull()
            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }.getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)

    fun parseSlotIndexFromDumpsys(subId: Int): Int = try {
        val output = runShellCommand("dumpsys isub")
        val regex = Regex("""\bid=$subId\b.*?\bsimSlotIndex=(\d+)""")
        var resolved = 0
        for (line in output.lineSequence()) {
            val match = regex.find(line) ?: continue
            val slot = match.groupValues[1].toIntOrNull()
            if (slot != null && slot >= 0) {
                resolved = slot
                break
            }
        }
        resolved
    } catch (_: Exception) {
        0
    }

    fun parseAllSubsFromDumpsys(fallbackDefaultSubId: Int): SubscriptionSnapshot {
        return try {
            val output = runShellCommand("dumpsys isub")
            val defaultSubMatch = Regex("""defaultDataSubId=(\d+)""").find(output)
            val defaultSubId = defaultSubMatch?.groupValues?.get(1)?.toIntOrNull()
                ?: fallbackDefaultSubId

            val idRegex = Regex("""\bid=(\d+)""")
            val slotRegex = Regex("""\bsimSlotIndex=(\d+)""")
            val displayRegex = Regex("""\bdisplayName=(.*?)\s+carrierName=""")
            val carrierRegex = Regex("""\bcarrierName=(.*?)\s+isOpportunistic=""")

            val activeSubs = linkedMapOf<Int, ActiveSub>()
            for (line in output.lineSequence()) {
                if (!line.contains("simSlotIndex=")) continue
                val slot = slotRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                if (slot < 0) continue
                val id = idRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: continue

                val display = displayRegex.find(line)?.groupValues?.get(1)?.trim().orEmpty()
                val carrier = carrierRegex.find(line)?.groupValues?.get(1)?.trim().orEmpty()
                activeSubs.putIfAbsent(
                    id,
                    ActiveSub(
                        subId = id,
                        slotIndex = slot,
                        label = formatSubLabel(carrier = carrier, display = display),
                    ),
                )
            }

            SubscriptionSnapshot(defaultDataSubId = defaultSubId, subs = activeSubs.values.toList())
        } catch (_: Exception) {
            SubscriptionSnapshot(defaultDataSubId = fallbackDefaultSubId, subs = emptyList())
        }
    }

    fun readRegistryHeaderForSlot(slotIndex: Int): String {
        val headerRegex = Regex("""^\s*Phone Id=(\d+)\b""")
        val lines = readProcessLinesUntil("dumpsys telephony.registry") { line, acc ->
            if (line.trimStart().startsWith("Local logs:")) return@readProcessLinesUntil true
            val header = headerRegex.find(line)
            header != null && acc.any { it.contains("Phone Id=$slotIndex") }
        }
        return lines.joinToString("\n")
    }

    fun parseLiveStatus(registryDump: String, slotIndex: Int): String {
        if (registryDump.isBlank()) return ""
        val phoneHeaderRegex = Regex("""^\s*Phone Id=(\d+)\b""")
        val voiceRegex = Regex("""mVoiceRegState=(\d+)""")
        val dataRegex = Regex("""mDataRegState=(\d+)""")
        val techRegex = Regex("""getRilDataRadioTechnology=\d+\(([^)]+)\)""")
        val wwanPsTechRegex = Regex(
            """domain=PS\s+transportType=WWAN\s+registrationState=(?:HOME|ROAMING)\b[^}]*?accessNetworkTechnology=([A-Z0-9_]+)"""
        )
        val wwanCsTechRegex = Regex(
            """domain=CS\s+transportType=WWAN\s+registrationState=(?:HOME|ROAMING)\b[^}]*?accessNetworkTechnology=([A-Z0-9_]+)"""
        )
        val operatorRegex = Regex("""mOperatorAlphaShort=([^,\s}][^,}]*)""")

        var inTargetPhone = false
        var voiceState = -1
        var dataState = -1
        var radioTech = ""
        var nrConnected = false
        var operator = ""
        var signalDbm = Int.MAX_VALUE
        var signalLevel = -1

        for (line in registryDump.lineSequence()) {
            if (line.trimStart().startsWith("Local logs:")) break

            val headerMatch = phoneHeaderRegex.find(line)
            if (headerMatch != null) {
                if (inTargetPhone) break
                inTargetPhone = headerMatch.groupValues[1].toIntOrNull() == slotIndex
                continue
            }

            if (!inTargetPhone) continue

            if (line.contains("mServiceState=")) {
                voiceState = voiceRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: -1
                dataState = dataRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: -1
                val rawTech = techRegex.find(line)?.groupValues?.get(1)?.trim().orEmpty()
                radioTech = if (rawTech.equals("IWLAN", ignoreCase = true)) {
                    wwanPsTechRegex.find(line)?.groupValues?.get(1)?.trim()
                        ?: wwanCsTechRegex.find(line)?.groupValues?.get(1)?.trim()
                        ?: rawTech
                } else {
                    rawTech
                }
                nrConnected = line.contains("nrState=CONNECTED")
                operator = operatorRegex.find(line)?.groupValues?.get(1)?.trim().orEmpty()
            } else if (line.contains("mSignalStrength=")) {
                val (dbm, level) = parseSignalValues(line)
                signalDbm = dbm
                signalLevel = level
            }
        }

        if (voiceState == -1 && dataState == -1) return ""
        val isInService = voiceState == ServiceState.STATE_IN_SERVICE &&
            dataState == ServiceState.STATE_IN_SERVICE

        val connectionType = mapConnectionType(
            isInService = isInService,
            radioTech = radioTech,
            nrConnected = nrConnected,
        )

        val cleanDbm = if (isInService && signalDbm in -150..-30) signalDbm else Int.MIN_VALUE
        val cleanLevel = if (isInService) signalLevel else -1
        return "$isInService|$connectionType|$cleanDbm|$cleanLevel|$operator"
    }

    fun parsePhoneServiceState(registryDump: String, slotIndex: Int): Int {
        if (registryDump.isBlank()) return -1
        val phoneHeaderRegex = Regex("""^\s*Phone Id=(\d+)\b""")
        val voiceRegex = Regex("""mVoiceRegState=(\d+)""")
        val dataRegex = Regex("""mDataRegState=(\d+)""")

        var inTargetPhone = false
        for (line in registryDump.lineSequence()) {
            if (line.trimStart().startsWith("Local logs:")) break

            val headerMatch = phoneHeaderRegex.find(line)
            if (headerMatch != null) {
                val phoneId = headerMatch.groupValues[1].toIntOrNull()
                inTargetPhone = (phoneId == slotIndex)
                continue
            }

            if (inTargetPhone && line.contains("mServiceState=")) {
                val voice = voiceRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: -1
                val data = dataRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: -1
                if (voice == -1 && data == -1) return -1
                if (voice == ServiceState.STATE_POWER_OFF || data == ServiceState.STATE_POWER_OFF) {
                    return ServiceState.STATE_POWER_OFF
                }
                if (line.contains("transportType=WWAN")) {
                    val hasPsEntry = Regex("""domain=PS\s+transportType=WWAN\b""").containsMatchIn(line)
                    val hasPsHome = Regex("""domain=PS\s+transportType=WWAN\s+registrationState=(?:HOME|ROAMING)\b""").containsMatchIn(line)
                    val hasAnyWwanHome = Regex("""transportType=WWAN\s+registrationState=(?:HOME|ROAMING)\b""").containsMatchIn(line)
                    if (hasAnyWwanHome && (!hasPsEntry || hasPsHome)) {
                        return ServiceState.STATE_IN_SERVICE
                    }
                    return if (line.contains("mIsEmergencyOnly=true") || line.contains("emergencyEnabled=true")) {
                        ServiceState.STATE_EMERGENCY_ONLY
                    } else {
                        ServiceState.STATE_OUT_OF_SERVICE
                    }
                }
                if (voice == ServiceState.STATE_IN_SERVICE && data == ServiceState.STATE_IN_SERVICE) {
                    return ServiceState.STATE_IN_SERVICE
                }
                return listOf(voice, data).firstOrNull { it > 0 } ?: ServiceState.STATE_OUT_OF_SERVICE
            }
        }
        return -1
    }

    private fun mapConnectionType(
        isInService: Boolean,
        radioTech: String,
        nrConnected: Boolean,
    ): String = when {
        !isInService -> "No Service"
        radioTech.equals("NR", ignoreCase = true) ||
            radioTech.contains("NR_SA", ignoreCase = true) -> "5G Only"
        radioTech.contains("LTE", ignoreCase = true) && nrConnected -> "5G NSA"
        radioTech.contains("LTE", ignoreCase = true) -> "4G LTE"
        radioTech.contains("HSPA", ignoreCase = true) ||
            radioTech.equals("HSDPA", ignoreCase = true) ||
            radioTech.equals("HSUPA", ignoreCase = true) ||
            radioTech.contains("UMTS", ignoreCase = true) ||
            radioTech.contains("TD_SCDMA", ignoreCase = true) ||
            radioTech.contains("EVDO", ignoreCase = true) ||
            radioTech.equals("EHRPD", ignoreCase = true) -> "3G"
        radioTech.equals("EDGE", ignoreCase = true) ||
            radioTech.equals("GPRS", ignoreCase = true) ||
            radioTech.equals("GSM", ignoreCase = true) ||
            radioTech.contains("CDMA", ignoreCase = true) ||
            radioTech.contains("1xRTT", ignoreCase = true) ||
            radioTech.contains("IS95", ignoreCase = true) -> "2G"
        radioTech.equals("IWLAN", ignoreCase = true) -> "Wi-Fi Calling"
        radioTech.isNotBlank() && !radioTech.equals("UNKNOWN", ignoreCase = true) -> radioTech
        else -> "Connected"
    }

    private fun parseSignalValues(signalLine: String): Pair<Int, Int> {
        val primary = Regex("""primary=(\w+)""").find(signalLine)?.groupValues?.get(1).orEmpty()
        val dbm = when {
            primary.contains("Nr") ->
                Regex("""ssRsrp\s*=\s*(-?\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
                    ?: Regex("""csiRsrp\s*=\s*(-?\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            primary.contains("Lte") ->
                Regex("""mLte=.*?rsrp=(-?\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            primary.contains("Wcdma") ->
                Regex("""mWcdma=.*?rscp=(-?\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            primary.contains("Gsm") ->
                Regex("""mGsm=.*?rssi=(-?\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            else -> null
        } ?: Int.MAX_VALUE

        val level = when {
            primary.contains("Nr") ->
                Regex("""mNr=.*?level\s*=\s*(\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            primary.contains("Lte") ->
                Regex("""mLte=.*?level=(\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            primary.contains("Wcdma") ->
                Regex("""mWcdma=.*?level=(\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            primary.contains("Gsm") ->
                Regex("""mGsm=.*?mLevel=(\d+)""").find(signalLine)?.groupValues?.get(1)?.toIntOrNull()
            else -> null
        } ?: -1

        return dbm to level
    }

    private fun readProcessLinesUntil(
        command: String,
        shouldStop: (line: String, collected: List<String>) -> Boolean,
    ): List<String> {
        val collected = ArrayList<String>(24)
        var process: Process? = null
        try {
            process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            process.inputStream.bufferedReader().useLines { seq ->
                for (line in seq) {
                    if (shouldStop(line, collected)) break
                    collected.add(line)
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                process?.destroy()
            } catch (_: Throwable) {
            }
        }
        return collected
    }

    private fun runShellCommand(command: String): String {
        val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
        val output = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        return output
    }
}

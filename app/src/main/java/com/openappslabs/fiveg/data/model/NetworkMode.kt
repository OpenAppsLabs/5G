package com.openappslabs.fiveg.data.model

import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable

private object NetworkBitmasks {
    val NR: Long = TelephonyManager.NETWORK_TYPE_BITMASK_NR
    val LTE: Long = TelephonyManager.NETWORK_TYPE_BITMASK_LTE
    val UMTS_ALL: Long =
        TelephonyManager.NETWORK_TYPE_BITMASK_UMTS or
            TelephonyManager.NETWORK_TYPE_BITMASK_HSDPA or
            TelephonyManager.NETWORK_TYPE_BITMASK_HSUPA or
            TelephonyManager.NETWORK_TYPE_BITMASK_HSPA or
            TelephonyManager.NETWORK_TYPE_BITMASK_HSPAP
    val GSM_ALL: Long =
        TelephonyManager.NETWORK_TYPE_BITMASK_GSM or
            TelephonyManager.NETWORK_TYPE_BITMASK_GPRS or
            TelephonyManager.NETWORK_TYPE_BITMASK_EDGE
}

@Immutable
enum class NetworkMode(
    val id: String,
    val label: String,
    val subtitle: String,
    val badge: String,
    val bitmask: Long,
) {
    PREFERRED_5G(
        id = "preferred_5g",
        label = "Preferred 5G",
        subtitle = "5G + 4G / 3G / 2G",
        badge = "5G",
        bitmask = NetworkBitmasks.NR or NetworkBitmasks.LTE or NetworkBitmasks.UMTS_ALL or NetworkBitmasks.GSM_ALL,
    ),
    FIVE_G_ONLY(
        id = "five_g_only",
        label = "5G Only",
        subtitle = "NR only",
        badge = "5G Only",
        bitmask = NetworkBitmasks.NR,
    ),
    PREFERRED_4G(
        id = "preferred_4g",
        label = "Preferred 4G",
        subtitle = "4G + 3G / 2G",
        badge = "4G+",
        bitmask = NetworkBitmasks.LTE or NetworkBitmasks.UMTS_ALL or NetworkBitmasks.GSM_ALL,
    ),
    FOUR_G_ONLY(
        id = "four_g_only",
        label = "4G Only",
        subtitle = "LTE only",
        badge = "LTE",
        bitmask = NetworkBitmasks.LTE,
    ),
    PREFERRED_3G(
        id = "preferred_3g",
        label = "Preferred 3G",
        subtitle = "3G + 2G",
        badge = "3G",
        bitmask = NetworkBitmasks.UMTS_ALL or NetworkBitmasks.GSM_ALL,
    ),
    TWO_G_ONLY(
        id = "two_g_only",
        label = "2G Only",
        subtitle = "GSM only",
        badge = "2G",
        bitmask = NetworkBitmasks.GSM_ALL,
    );

    companion object {
        fun fromId(id: String?): NetworkMode? =
            entries.firstOrNull { it.id == id }

        fun fromBitmask(bitmask: Long): NetworkMode? {
            if (bitmask <= 0L) return null
            val hasNr = (bitmask and NetworkBitmasks.NR) != 0L
            val hasLte = (bitmask and NetworkBitmasks.LTE) != 0L
            val has3g = (bitmask and NetworkBitmasks.UMTS_ALL) != 0L
            val has2g = (bitmask and NetworkBitmasks.GSM_ALL) != 0L

            return when {
                hasNr && hasLte -> PREFERRED_5G
                hasNr -> FIVE_G_ONLY
                hasLte && (has3g || has2g) -> PREFERRED_4G
                hasLte -> FOUR_G_ONLY
                has3g -> PREFERRED_3G
                has2g -> TWO_G_ONLY
                else -> null
            }
        }
    }
}

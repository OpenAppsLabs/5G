package com.openappslabs.fiveg.ui.screens.homescreen.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.ui.components.InfoCard
import com.openappslabs.fiveg.ui.components.ModeTile

@Composable
fun ShizukuModeCard(
    activeMode: NetworkMode?,
    simSubtitle: String,
    modeA: NetworkMode,
    modeB: NetworkMode,
    safetyBannerText: String?,
    isModesReady: Boolean,
    onSelectMode: (NetworkMode) -> Unit,
    onKeepMode: () -> Unit,
    onRevertMode: () -> Unit,
    modifier: Modifier = Modifier,
    hasNoActiveSim: Boolean = false,
    isAirplaneModeOn: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val modes = if (modeA == modeB) listOf(modeA) else listOf(modeA, modeB)
    var lastSafetyBannerText by remember { mutableStateOf("") }
    if (safetyBannerText != null) {
        lastSafetyBannerText = safetyBannerText
    }

    val headerTitle = when {
        isAirplaneModeOn -> "Airplane Mode On"
        activeMode != null -> activeMode.label
        hasNoActiveSim -> "No active SIM"
        !isModesReady -> "Checking mode…"
        else -> "Select Network Mode"
    }
    val effectiveModesReady = isModesReady && !isAirplaneModeOn

    InfoCard(
        label = simSubtitle.uppercase(),
        title = headerTitle,
        icon = painterResource(id = R.drawable.signal),
        modifier = modifier,
        contentSpacing = 12.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            modes.forEach { mode ->
                val isSelected = mode == activeMode
                ModeTile(
                    mode = mode,
                    isSelected = isSelected,
                    isReady = effectiveModesReady,
                    clickable = effectiveModesReady && !isSelected,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectMode(mode)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        AnimatedVisibility(
            visible = safetyBannerText != null,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically(),
        ) {
            SafetyLockBanner(
                statusText = lastSafetyBannerText,
                onKeepClick = onKeepMode,
                onRevertClick = onRevertMode,
            )
        }
    }
}

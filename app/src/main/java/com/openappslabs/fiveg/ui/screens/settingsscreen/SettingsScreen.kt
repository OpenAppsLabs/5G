package com.openappslabs.fiveg.ui.screens.settingsscreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.data.model.TargetSim
import com.openappslabs.fiveg.data.model.UserPreferences
import com.openappslabs.fiveg.ui.components.Header
import com.openappslabs.fiveg.ui.components.SectionCard
import com.openappslabs.fiveg.ui.components.SectionDivider
import com.openappslabs.fiveg.ui.components.ThreeOptionItem
import com.openappslabs.fiveg.ui.components.TwoOptionItem
import com.openappslabs.fiveg.ui.components.shizukuStatusColor
import com.openappslabs.fiveg.ui.screens.settingsscreen.components.CyclePairSheet
import com.openappslabs.fiveg.ui.screens.settingsscreen.components.DefaultModeSheet
import com.openappslabs.fiveg.ui.screens.settingsscreen.components.SettingsItemArrow
import com.openappslabs.fiveg.ui.screens.settingsscreen.components.SettingsItemSwitch
import com.openappslabs.fiveg.ui.screens.settingsscreen.components.SettingsItemThreeOption
import com.openappslabs.fiveg.ui.screens.settingsscreen.components.SettingsItemTwoOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onSetupShizukuClick: () -> Unit,
    onAboutClick: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showCycleSheet by remember { mutableStateOf(false) }
    var showDefaultModeSheet by remember { mutableStateOf(false) }

    val simAutoIcon = painterResource(id = R.drawable.sim_auto)
    val simOneIcon = painterResource(id = R.drawable.sim_one)
    val simTwoIcon = painterResource(id = R.drawable.sim_two)
    val simOptions = remember(simAutoIcon, simOneIcon, simTwoIcon) {
        listOf(
            ThreeOptionItem(label = TargetSim.AUTO.label, icon = simAutoIcon),
            ThreeOptionItem(label = TargetSim.SIM_1.label, icon = simOneIcon),
            ThreeOptionItem(label = TargetSim.SIM_2.label, icon = simTwoIcon),
        )
    }
    val dataSimOptions = remember(simOneIcon, simTwoIcon) {
        listOf(
            TwoOptionItem(label = TargetSim.SIM_1.label, icon = simOneIcon),
            TwoOptionItem(label = TargetSim.SIM_2.label, icon = simTwoIcon),
        )
    }

    val shizukuStatusText = when (uiState.shizukuStatus) {
        ShizukuStatus.Unsupported -> "Requires Android 12 or above"
        ShizukuStatus.NotInstalled -> "Not installed · Tap to set up"
        ShizukuStatus.NotRunning -> "Off · Tap to set up"
        ShizukuStatus.NeedsPermission -> "Needs permission · Tap to set up"
        ShizukuStatus.Ready -> "Connected & ready"
    }
    val shizukuDotColor = shizukuStatusColor(
        status = uiState.shizukuStatus,
        fallback = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
    )
    val canOpenSetup = uiState.isShizukuSupported && !uiState.shizukuStatus.isReady
    val isDualSim = uiState.activeSimCount > 1
    val simTag = if (isDualSim) " (SIM ${uiState.effectiveSlotIndex + 1})" else ""
    val simConfig = uiState.currentSimConfig
    val dataSimSubtitle = if (uiState.shizukuStatus.isReady) {
        "Choose which SIM to use for mobile data"
    } else {
        "Start Shizuku to switch data SIM"
    }
    val defaultModeSubtitle = if (uiState.safetyLockEnabled) {
        "${simConfig.defaultMode.label} · Fallback if signal drops"
    } else {
        "${simConfig.defaultMode.label} · Safety lock is off"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Header(
                title = stringResource(R.string.settings_header_title),
                actionIcon = painterResource(id = R.drawable.chevron_left),
                onActionClick = onBackClick,
                actionContentDescription = stringResource(R.string.action_back),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SectionCard {
                    SettingsItemArrow(
                        icon = painterResource(id = R.drawable.terminal),
                        title = "Shizuku",
                        subtitle = shizukuStatusText,
                        statusDotColor = shizukuDotColor,
                        showArrow = canOpenSetup,
                        enabled = canOpenSetup,
                        onClick = onSetupShizukuClick,
                    )
                }
            }

            if (uiState.isShizukuSupported) {
                item {
                    SectionCard {
                        if (isDualSim) {
                            SettingsItemTwoOption(
                                icon = painterResource(id = R.drawable.sim_card),
                                title = "Mobile data SIM",
                                subtitle = dataSimSubtitle,
                                selectedIndex = uiState.dataSimSlotIndex.coerceIn(0, 1),
                                options = dataSimOptions,
                                enabled = uiState.shizukuStatus.isReady && !uiState.isDataSimSwitching,
                                onOptionSelected = viewModel::selectDataSim,
                            )

                            SectionDivider()

                            SettingsItemThreeOption(
                                icon = painterResource(id = R.drawable.sim_card),
                                title = "Target SIM",
                                subtitle = "Choose which SIM to set modes for",
                                selectedIndex = uiState.targetSim.index,
                                options = simOptions,
                                onOptionSelected = { index ->
                                    viewModel.selectTargetSim(TargetSim.fromIndex(index))
                                },
                            )

                            SectionDivider()
                        }

                        SettingsItemArrow(
                            icon = painterResource(id = R.drawable.swap),
                            title = "Quick toggle pair$simTag",
                            subtitle = "${simConfig.cycleModeA.label} ⇄ ${simConfig.cycleModeB.label}",
                            onClick = { showCycleSheet = true },
                        )

                        SectionDivider()

                        SettingsItemArrow(
                            icon = painterResource(id = R.drawable.signal),
                            title = "Default network mode$simTag",
                            subtitle = defaultModeSubtitle,
                            onClick = { showDefaultModeSheet = true },
                        )
                    }
                }

                item {
                    SectionCard {
                        SettingsItemSwitch(
                            icon = painterResource(id = R.drawable.shield),
                            title = "Safety lock",
                            subtitle = "Auto-revert after ${UserPreferences.SAFETY_TIMEOUT_SECONDS}s if signal drops",
                            checked = uiState.safetyLockEnabled,
                            onCheckedChange = viewModel::setSafetyLockEnabled,
                        )
                    }
                }
            }

            item {
                SectionCard {
                    SettingsItemArrow(
                        icon = painterResource(id = R.drawable.info),
                        title = stringResource(R.string.about_header_title),
                        subtitle = "Info & support",
                        onClick = onAboutClick,
                    )
                }
            }
        }
    }

    if (showCycleSheet) {
        CyclePairSheet(
            initialModeA = simConfig.cycleModeA,
            initialModeB = simConfig.cycleModeB,
            onDismiss = { showCycleSheet = false },
            onSave = { modeA, modeB ->
                viewModel.updateCyclePair(modeA, modeB)
                showCycleSheet = false
            },
        )
    }

    if (showDefaultModeSheet) {
        DefaultModeSheet(
            currentDefaultMode = simConfig.defaultMode,
            onSelectDefaultMode = viewModel::setDefaultNetworkMode,
            onDismiss = { showDefaultModeSheet = false },
        )
    }
}

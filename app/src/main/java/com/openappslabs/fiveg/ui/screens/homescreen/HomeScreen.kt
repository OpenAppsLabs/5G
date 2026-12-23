package com.openappslabs.fiveg.ui.screens.homescreen

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.data.model.AppControlMode
import com.openappslabs.fiveg.services.FiveGTileService
import com.openappslabs.fiveg.ui.components.BottomBar
import com.openappslabs.fiveg.ui.components.ControlModeToggle
import com.openappslabs.fiveg.ui.components.Header
import com.openappslabs.fiveg.ui.components.InfoCard
import com.openappslabs.fiveg.ui.components.NetworkSettingsButton
import com.openappslabs.fiveg.ui.components.StepItem
import com.openappslabs.fiveg.ui.screens.homescreen.components.NetworkStatusCard
import com.openappslabs.fiveg.ui.screens.homescreen.components.ShizukuModeCard
import com.openappslabs.fiveg.ui.screens.homescreen.components.ShizukuPromptCard
import com.openappslabs.fiveg.utils.RadioInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSettingsClick: () -> Unit,
    onSetupShizukuClick: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val appName = stringResource(R.string.app_name)
    val tileComponent = remember(context) { ComponentName(context, FiveGTileService::class.java) }

    val isShizukuTab = uiState.isShizukuSupported &&
        uiState.controlMode == AppControlMode.SHIZUKU
    val isShizukuReady = isShizukuTab && uiState.shizukuStatus.isReady

    LaunchedEffect(isShizukuReady, uiState.targetSim, lifecycle, viewModel) {
        if (isShizukuReady) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    delay(4000L)
                    viewModel.refreshLiveStatus()
                }
            }
        }
    }

    val onOpenRadioInfoClick = remember(context) {
        { RadioInfo.openRadioInfo(context) }
    }

    val onAddTileClick: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = context.getSystemService<StatusBarManager>()
            statusBarManager?.requestAddTileService(
                tileComponent,
                appName,
                Icon.createWithResource(context, R.drawable.app_icon),
                context.mainExecutor
            ) { _ -> }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Header(
                title = stringResource(R.string.home_header_title),
                actionIcon = painterResource(id = R.drawable.settings),
                onActionClick = onSettingsClick,
                actionContentDescription = stringResource(R.string.home_header_settings_cd),
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = !isShizukuTab,
                enter = slideInVertically { it } + expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = slideOutVertically { it } + shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                BottomBar(
                    onAddTileClick = onAddTileClick,
                    onOpenSettingsClick = onOpenRadioInfoClick,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.isShizukuSupported) {
                ControlModeToggle(
                    selectedMode = uiState.controlMode,
                    shizukuStatus = uiState.shizukuStatus,
                    onModeSelected = viewModel::selectControlMode,
                )

                Spacer(modifier = Modifier.height(16.dp))
            }

            if (!isShizukuTab) {
                InfoCard(
                    label = stringResource(R.string.guide_label),
                    title = stringResource(R.string.guide_title),
                    icon = painterResource(id = R.drawable.badge_info),
                ) {
                    StepItem(number = "1", text = stringResource(R.string.guide_step_1))
                    StepItem(number = "2", text = stringResource(R.string.guide_step_2))
                    StepItem(number = "3", text = stringResource(R.string.guide_step_3))
                }

                Spacer(modifier = Modifier.height(16.dp))

                InfoCard(
                    label = stringResource(R.string.notice_label),
                    title = stringResource(R.string.notice_title),
                    icon = painterResource(id = R.drawable.alert),
                    accentColor = MaterialTheme.colorScheme.error,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.notice_content),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        NetworkSettingsButton(
                            onClick = { RadioInfo.openNetworkSettings(context) },
                        )
                    }
                }
            } else if (!uiState.shizukuStatus.isReady) {
                ShizukuPromptCard(
                    status = uiState.shizukuStatus,
                    onOpenSetupClick = onSetupShizukuClick,
                )
            } else {
                NetworkStatusCard(
                    simSubtitle = uiState.simSubtitle,
                    liveStatus = uiState.liveStatus,
                )

                Spacer(modifier = Modifier.height(16.dp))

                ShizukuModeCard(
                    activeMode = uiState.activeMode,
                    simSubtitle = uiState.simSubtitle,
                    modeA = uiState.currentSimConfig.cycleModeA,
                    modeB = uiState.currentSimConfig.cycleModeB,
                    safetyBannerText = uiState.safetyBannerText,
                    isModesReady = uiState.isModesReady,
                    hasNoActiveSim = uiState.hasNoActiveSim,
                    isAirplaneModeOn = uiState.isAirplaneModeOn,
                    onSelectMode = viewModel::selectNetworkMode,
                    onKeepMode = viewModel::keepCurrentMode,
                    onRevertMode = viewModel::revertSafetyMode,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

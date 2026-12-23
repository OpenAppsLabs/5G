package com.openappslabs.fiveg.ui.screens.shizukuscreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.ui.components.Header
import com.openappslabs.fiveg.ui.components.InfoCard
import com.openappslabs.fiveg.ui.components.SectionCard
import com.openappslabs.fiveg.ui.components.SectionDivider
import com.openappslabs.fiveg.ui.components.ToastEffect
import com.openappslabs.fiveg.ui.screens.shizukuscreen.components.SetupStepRow
import com.openappslabs.fiveg.ui.screens.shizukuscreen.components.ShizukuInstallSheet
import kotlinx.coroutines.flow.mapNotNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizukuScreen(
    onBackClick: () -> Unit,
    viewModel: ShizukuScreenViewModel = viewModel(factory = ShizukuScreenViewModel.Factory),
) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val toastMessages = remember(viewModel) {
        viewModel.effects.mapNotNull { (it as? ShizukuScreenEffect.ShowMessage)?.message }
    }
    var showInstallSheet by remember { mutableStateOf(false) }

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshStatus()
        onPauseOrDispose { }
    }

    ToastEffect(toastMessages)

    val statusHeadline = when (status) {
        ShizukuStatus.Unsupported -> "Android 12+ Required"
        ShizukuStatus.NotInstalled -> "Shizuku Not Installed"
        ShizukuStatus.NotRunning -> "Shizuku Is Off"
        ShizukuStatus.NeedsPermission -> "Permission Required"
        ShizukuStatus.Ready -> "Connected & Ready"
    }
    val statusSummary = when (status) {
        ShizukuStatus.Unsupported ->
            "Direct network switching via Shizuku is supported on Android 12 and newer."
        ShizukuStatus.NotInstalled ->
            "Install Shizuku first so 5G can switch network modes directly without opening hidden menus."
        ShizukuStatus.NotRunning ->
            "Open Shizuku and start the service via Wireless Debugging (or Root), then return here."
        ShizukuStatus.NeedsPermission ->
            "Shizuku service is running. Tap Authorize below to grant permission."
        ShizukuStatus.Ready ->
            "Everything is configured. You can now switch network modes in 1 tap."
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Header(
                title = stringResource(R.string.shizuku_header_title),
                actionIcon = painterResource(id = R.drawable.chevron_left),
                onActionClick = onBackClick,
                actionContentDescription = stringResource(R.string.action_back),
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = status.isReady,
                enter = slideInVertically { it } + expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = slideOutVertically { it } + shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.activateShizukuControlMode()
                            onBackClick()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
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
                InfoCard(
                    label = "STATUS",
                    title = statusHeadline,
                    icon = painterResource(id = R.drawable.terminal),
                ) {
                    Text(
                        text = statusSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            item {
                SectionCard(title = "Setup Steps") {
                    SetupStepRow(
                        stepLabel = "STEP 1",
                        title = "Install Shizuku",
                        subtitle = "System bridge app (no root required)",
                        actionLabel = "Install",
                        isCompleted = status.isInstalled,
                        isEnabled = !status.isInstalled,
                        onActionClick = { showInstallSheet = true },
                    )

                    SectionDivider()

                    SetupStepRow(
                        stepLabel = "STEP 2",
                        title = "Start Shizuku Service",
                        subtitle = "Open Shizuku → Wireless Debugging → Start",
                        actionLabel = "Open App",
                        isCompleted = status.isRunning,
                        isEnabled = status.isInstalled && !status.isRunning,
                        onActionClick = viewModel::openShizukuApp,
                    )

                    SectionDivider()

                    SetupStepRow(
                        stepLabel = "STEP 3",
                        title = "Grant Permission",
                        subtitle = "Allow 5G to switch cellular modes",
                        actionLabel = "Authorize",
                        isCompleted = status.isReady,
                        isEnabled = status.isRunning && !status.isReady,
                        onActionClick = viewModel::requestPermission,
                    )
                }
            }

            item {
                Text(
                    text = "Tip: On non-rooted devices, Shizuku stops when the phone reboots. Re-open Shizuku once to start it again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    if (showInstallSheet) {
        ShizukuInstallSheet(
            onDismiss = { showInstallSheet = false },
            onPlayStoreClick = viewModel::installShizukuFromPlayStore,
            onGitHubClick = viewModel::installShizukuFromGitHub,
        )
    }
}

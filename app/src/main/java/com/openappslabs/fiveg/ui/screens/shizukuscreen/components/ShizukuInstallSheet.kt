package com.openappslabs.fiveg.ui.screens.shizukuscreen.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.ui.components.BottomSheet
import com.openappslabs.fiveg.ui.components.IconBox

@Composable
fun ShizukuInstallSheet(
    onDismiss: () -> Unit,
    onPlayStoreClick: () -> Unit,
    onGitHubClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    BottomSheet(
        title = "Install Shizuku",
        subtitle = "Choose where to download Shizuku from",
        onDismiss = onDismiss,
    ) { dismissWithAction ->
        InstallSourceRow(
            iconRes = R.drawable.play_store,
            iconTint = Color.Unspecified,
            title = "Google Play",
            subtitle = "Recommended · Auto-updates",
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                dismissWithAction(onPlayStoreClick)
            },
        )

        InstallSourceRow(
            iconRes = R.drawable.github,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "GitHub",
            subtitle = "Official repo · Manual APK",
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                dismissWithAction(onGitHubClick)
            },
        )
    }
}

@Composable
private fun InstallSourceRow(
    @DrawableRes iconRes: Int,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBox(
                painter = painterResource(id = iconRes),
                tint = iconTint,
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Icon(
                painter = painterResource(id = R.drawable.chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

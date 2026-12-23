package com.openappslabs.fiveg.ui.screens.homescreen.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.ui.components.InfoCard

@Composable
fun ShizukuPromptCard(
    status: ShizukuStatus,
    onOpenSetupClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (title, description) = when (status) {
        ShizukuStatus.Unsupported ->
            "Android 12+ Required" to "Shizuku network switching requires Android 12 or newer."
        ShizukuStatus.NotInstalled ->
            "Shizuku Not Installed" to "Install and start Shizuku to switch 5G/4G modes directly without hidden menus."
        ShizukuStatus.NotRunning ->
            "Shizuku Is Off" to "Start the Shizuku service once via Wireless Debugging to unlock direct switching."
        ShizukuStatus.NeedsPermission ->
            "Permission Needed" to "Shizuku is running. Grant permission to allow 5G to change network modes."
        ShizukuStatus.Ready -> "Shizuku Ready" to ""
    }

    InfoCard(
        label = "SHIZUKU",
        title = title,
        icon = painterResource(id = R.drawable.terminal),
        modifier = modifier,
        contentSpacing = 12.dp,
    ) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
        Button(
            onClick = onOpenSetupClick,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(
                text = "Set Up Shizuku",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

package com.openappslabs.fiveg.ui.screens.homescreen.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.data.model.LiveNetworkStatus
import com.openappslabs.fiveg.ui.components.InfoCard
import com.openappslabs.fiveg.ui.theme.StatusGreen

@Composable
fun NetworkStatusCard(
    simSubtitle: String,
    liveStatus: LiveNetworkStatus?,
    modifier: Modifier = Modifier,
) {
    val isInService = liveStatus?.isInService == true
    val accentColor = if (liveStatus != null && !isInService) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val statusDotColor = when {
        liveStatus == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isInService -> StatusGreen
        else -> MaterialTheme.colorScheme.error
    }
    val badgeText = liveStatus?.connectionType ?: "—"
    val signalText = when {
        liveStatus == null -> "—"
        !isInService -> "No Signal"
        liveStatus.signalDbm != null -> "${liveStatus.signalDbm} dBm · ${liveStatus.signalQualityLabel}"
        else -> liveStatus.signalQualityLabel
    }

    InfoCard(
        label = "STATUS",
        title = "Live Network",
        icon = painterResource(id = R.drawable.activity),
        modifier = modifier,
        accentColor = accentColor,
        contentSpacing = 10.dp,
        headerTrailing = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (liveStatus != null && !isInService) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (liveStatus != null && !isInService) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        maxLines = 1,
                    )
                }
            }
        },
    ) {
        StatusDetailRow(label = "SIM", value = simSubtitle)
        StatusDetailRow(label = "Network", value = badgeText)
        StatusDetailRow(label = "Signal", value = signalText)
    }
}

@Composable
private fun StatusDetailRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

package com.openappslabs.fiveg.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.openappslabs.fiveg.data.model.AppControlMode
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.ui.theme.StatusAmber
import com.openappslabs.fiveg.ui.theme.StatusGreen
import kotlin.math.roundToInt

fun shizukuStatusColor(status: ShizukuStatus, fallback: Color): Color = when (status) {
    ShizukuStatus.Ready -> StatusGreen
    ShizukuStatus.NeedsPermission -> StatusAmber
    ShizukuStatus.Unsupported,
    ShizukuStatus.NotRunning,
    ShizukuStatus.NotInstalled -> fallback
}

@Composable
fun ControlModeToggle(
    selectedMode: AppControlMode,
    shizukuStatus: ShizukuStatus,
    onModeSelected: (AppControlMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val selectedIndex = if (selectedMode == AppControlMode.DEFAULT) 0 else 1
    val springSpec = remember { spring<Float>(stiffness = 300f) }

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = springSpec,
        label = "ControlModeIndicatorIndex",
    )

    val dotColor = shizukuStatusColor(
        status = shizukuStatus,
        fallback = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
    )

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        content = {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppControlMode.entries.forEach { mode ->
                    val isSelected = mode == selectedMode
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "ControlModeTextColor",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = {
                                    if (!isSelected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onModeSelected(mode)
                                    }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (mode == AppControlMode.SHIZUKU) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = if (mode == AppControlMode.DEFAULT) "Default" else "Shizuku",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) null else FontWeight.SemiBold,
                                color = textColor,
                            )
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val outerPad = 4.dp.roundToPx()
        val gap = 4.dp.roundToPx()
        val totalWidth = constraints.maxWidth
        val totalHeight = constraints.maxHeight
        val itemWidth = ((totalWidth - outerPad * 2 - gap) / 2).coerceAtLeast(0)
        val pillHeight = (totalHeight - outerPad * 2).coerceAtLeast(0)

        val pillPlaceable = measurables[0].measure(Constraints.fixed(itemWidth, pillHeight))
        val rowPlaceable = measurables[1].measure(Constraints.fixed(totalWidth, totalHeight))

        layout(totalWidth, totalHeight) {
            val x = outerPad + ((itemWidth + gap) * animatedIndex).roundToInt()
            pillPlaceable.placeRelative(x = x, y = outerPad)
            rowPlaceable.placeRelative(x = 0, y = 0)
        }
    }
}

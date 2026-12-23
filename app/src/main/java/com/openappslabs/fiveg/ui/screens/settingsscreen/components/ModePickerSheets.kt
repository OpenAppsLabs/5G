package com.openappslabs.fiveg.ui.screens.settingsscreen.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.openappslabs.fiveg.data.model.NetworkMode
import com.openappslabs.fiveg.ui.components.BottomSheet
import com.openappslabs.fiveg.ui.components.ModeTile

@Composable
fun CyclePairSheet(
    initialModeA: NetworkMode,
    initialModeB: NetworkMode,
    onDismiss: () -> Unit,
    onSave: (NetworkMode, NetworkMode) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var modeA by remember { mutableStateOf(initialModeA) }
    var modeB by remember { mutableStateOf(initialModeB) }
    var editingSlotA by remember { mutableStateOf(true) }

    BottomSheet(
        title = "Quick Toggle Pair",
        subtitle = "Choose two modes for quick switching",
        onDismiss = onDismiss,
    ) { dismissWithAction ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PairSlotTab(
                slotTag = "FIRST",
                label = modeA.label,
                selected = editingSlotA,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    editingSlotA = true
                },
                modifier = Modifier.weight(1f),
            )
            PairSlotTab(
                slotTag = "SECOND",
                label = modeB.label,
                selected = !editingSlotA,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    editingSlotA = false
                },
                modifier = Modifier.weight(1f),
            )
        }

        ModeGrid(
            modes = NetworkMode.entries,
            selectedMode = if (editingSlotA) modeA else modeB,
            secondaryBadgeFor = { mode ->
                when {
                    editingSlotA && mode == modeB -> "2nd"
                    !editingSlotA && mode == modeA -> "1st"
                    else -> null
                }
            },
            onModeClick = { picked ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (editingSlotA) {
                    modeA = picked
                    editingSlotA = false
                } else {
                    modeB = picked
                }
            },
        )

        val canSave = modeA != modeB
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                dismissWithAction {
                    onSave(modeA, modeB)
                }
            },
            enabled = canSave,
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
                text = if (canSave) "Save" else "Select 2 different modes",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun DefaultModeSheet(
    currentDefaultMode: NetworkMode,
    onSelectDefaultMode: (NetworkMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    BottomSheet(
        title = "Default Network Mode",
        subtitle = "Fallback mode used when switching loses signal",
        onDismiss = onDismiss,
    ) { dismissWithAction ->
        ModeGrid(
            modes = NetworkMode.entries,
            selectedMode = currentDefaultMode,
            secondaryBadgeFor = { null },
            onModeClick = { mode ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                dismissWithAction {
                    onSelectDefaultMode(mode)
                }
            },
        )
    }
}

@Composable
private fun PairSlotTab(
    slotTag: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "PairSlotContainer",
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = slotTag,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            },
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ModeGrid(
    modes: List<NetworkMode>,
    selectedMode: NetworkMode?,
    secondaryBadgeFor: (NetworkMode) -> String?,
    onModeClick: (NetworkMode) -> Unit,
) {
    val rows = remember(modes) { modes.chunked(2) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { mode ->
                    ModeTile(
                        mode = mode,
                        isSelected = mode == selectedMode,
                        secondaryTag = secondaryBadgeFor(mode),
                        onClick = { onModeClick(mode) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

package com.openappslabs.fiveg.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val DefaultThreeOptionHeight = 44.dp

@Immutable
data class ThreeOptionItem(
    val label: String,
    val icon: Painter? = null,
)

@Composable
fun ThreeOptionButton(
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    options: List<ThreeOptionItem>,
    modifier: Modifier = Modifier,
    height: Dp = DefaultThreeOptionHeight,
    enabled: Boolean = true,
) {
    require(options.size == 3) { "ThreeOptionButton requires exactly 3 options" }
    SegmentedOptionButton(
        selectedIndex = selectedIndex,
        onOptionSelected = onOptionSelected,
        options = options,
        modifier = modifier,
        height = height,
        enabled = enabled,
    )
}

@Composable
internal fun SegmentedOptionButton(
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    options: List<ThreeOptionItem>,
    modifier: Modifier = Modifier,
    height: Dp = DefaultThreeOptionHeight,
    enabled: Boolean = true,
) {
    require(options.isNotEmpty()) { "SegmentedOptionButton requires at least 1 option" }

    val haptics = LocalHapticFeedback.current
    val count = options.size
    val clampedIndex = selectedIndex.coerceIn(0, count - 1)
    val springSpec = remember { spring<Float>(stiffness = 300f) }
    val iconSpringSpec = remember { spring<androidx.compose.ui.unit.IntSize>(stiffness = 300f) }
    val scaleSpringSpec = remember { spring<Float>(stiffness = 300f) }

    val containerAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.55f,
        animationSpec = tween(durationMillis = 200),
        label = "ThreeOptionEnabledAlpha",
    )

    val animatedIndex by animateFloatAsState(
        targetValue = clampedIndex.toFloat(),
        animationSpec = springSpec,
        label = "ThreeOptionIndicatorIndex",
    )

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { alpha = containerAlpha }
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
                options.forEachIndexed { index, option ->
                    val isSelected = clampedIndex == index
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "ThreeOptionContentColor",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                enabled = enabled,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = {
                                    if (enabled && !isSelected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOptionSelected(index)
                                    }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            if (option.icon != null) {
                                AnimatedVisibility(
                                    visible = isSelected,
                                    enter = fadeIn() +
                                        scaleIn(scaleSpringSpec) +
                                        expandHorizontally(animationSpec = iconSpringSpec),
                                    exit = fadeOut() +
                                        scaleOut(scaleSpringSpec) +
                                        shrinkHorizontally(animationSpec = iconSpringSpec),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            painter = option.icon,
                                            contentDescription = null,
                                            tint = contentColor,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                }
                            }

                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) null else FontWeight.SemiBold,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
        val itemWidth = ((totalWidth - outerPad * 2 - gap * (count - 1)) / count).coerceAtLeast(0)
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
